package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.TriggerButton

/**
 * 외부 블루투스 리모콘 키만 골라 매크로를 실행하는 접근성 서비스.
 *
 * 핵심 규칙
 *  - event.device?.isExternal == true (외부 입력 장치) 인 키만 처리합니다.
 *  - 스마트폰 본체 볼륨·측면 버튼은 이벤트를 소비하지 않고 그대로 통과시킵니다(return false).
 *  - 같은 버튼도 한 번/두 번/길게에 따라 다른 매크로를 실행합니다.
 *  - 화면 앞에 있는 앱(배민커넥트 · 쿠팡이츠 등)에 따라 다른 매크로를 실행합니다.
 */
class RiderAccessibilityService : AccessibilityService() {

    private lateinit var store: MacroStore
    private val handler = Handler(Looper.getMainLooper())

    private var pressedButton: TriggerButton? = null
    private var tapCount = 0
    private var longPressFired = false

    private val longPressTask = Runnable {
        pressedButton?.let { button ->
            longPressFired = true
            fire(button.keyCode, PressType.LONG)
        }
    }

    private val resolveTask = Runnable {
        val button = pressedButton
        if (button != null && !longPressFired) {
            if (tapCount >= 2) {
                fire(button.keyCode, PressType.DOUBLE)
            } else {
                fire(button.keyCode, PressType.SINGLE)
            }
        }
        resetPress()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        store = MacroStore(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (KeyLearn.isActive) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val device = event.device
                KeyLearn.publish(
                    LearnedKey(
                        keyCode = event.keyCode,
                        deviceName = device?.name,
                        isExternal = isExternalDevice(event)
                    )
                )
            }
            return true
        }

        if (!isFromRemote(event)) return false
        if (!this::store.isInitialized || !store.enabled) return false
        if (!store.hasBindingFor(event.keyCode, foregroundPackage())) return false

        val button = TriggerButton.of(event.keyCode)

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    handler.removeCallbacks(resolveTask)
                    if (pressedButton?.keyCode != button.keyCode) {
                        handler.removeCallbacks(longPressTask)
                        pressedButton = button
                        tapCount = 0
                    }
                    tapCount += 1
                    longPressFired = false
                    handler.removeCallbacks(longPressTask)
                    handler.postDelayed(longPressTask, LONG_PRESS_MS)
                }
                return true
            }

            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressTask)
                if (pressedButton?.keyCode != button.keyCode) {
                    return false
                }
                if (longPressFired) {
                    resetPress()
                    return true
                }
                handler.removeCallbacks(resolveTask)
                handler.postDelayed(resolveTask, DOUBLE_TAP_WAIT_MS)
                return true
            }
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /**
     * 저장된 매크로를 접근성 제스처로 실행합니다.
     */
    fun executeBinding(binding: MacroBinding): Boolean {
        return GestureRunner.run(this, binding)
    }

    @Suppress("DEPRECATION")
    private fun isExternalDevice(event: KeyEvent): Boolean {
        val device = event.device ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            device.isExternal
        } else {
            device.id != 0
        }
    }

    /**
     * 외부 입력 장치(블루투스 리모콘)에서 온 키인지 확인합니다.
     * 사용자가 특정 리모콘 이름을 골라 두었다면 그 이름과 일치할 때만 처리합니다.
     */
    private fun isFromRemote(event: KeyEvent): Boolean {
        val device = event.device ?: return false
        if (!isExternalDevice(event)) return false

        val wantedName = if (this::store.isInitialized) store.remoteDeviceName else ""
        if (wantedName.isNotBlank() && device.name != wantedName) return false
        return true
    }

    /** 지금 화면 맨 앞에 있는 앱의 패키지 이름 (앱별 자동 분기에 사용) */
    private fun foregroundPackage(): String? = try {
        rootInActiveWindow?.packageName?.toString()
    } catch (_: Exception) {
        null
    }

    private fun fire(keyCode: Int, pressType: PressType) {
        if (!this::store.isInitialized) return
        val binding = store.find(keyCode, pressType, foregroundPackage()) ?: return
        GestureRunner.run(this, binding)
    }

    private fun resetPress() {
        pressedButton = null
        tapCount = 0
        longPressFired = false
        handler.removeCallbacks(longPressTask)
        handler.removeCallbacks(resolveTask)
    }

    companion object {
        /** '지금 실행' 시험 버튼이 접근성 서비스를 직접 부르기 위한 참조 */
        var instance: RiderAccessibilityService? = null
            private set

        private const val DOUBLE_TAP_WAIT_MS = 280L
        private const val LONG_PRESS_MS = 550L
    }
}
