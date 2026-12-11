package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryApps
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.KeyDiagnostics
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LastKeyReport
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.RemoteKeyFilter
import com.jdene.riderremote.data.TriggerButton

/**
 * 리모콘 키를 골라 매크로를 실행하는 접근성 서비스.
 *
 * 핵심 규칙
 *  - 어떤 키를 받을지는 [RemoteKeyFilter]가 [MacroStore.keyFilterMode]로 판단합니다.
 *    0.2.5 기본값은 '가상·미디어 포함'이라, 갤럭시에서 기기 정보 없이 들어오는 리모콘 키도 받습니다.
 *  - 폰 본체 볼륨·측면 버튼은 이벤트를 소비하지 않고 그대로 통과시킵니다(return false).
 *  - 같은 버튼도 한 번/두 번/길게에 따라 다른 매크로를 실행합니다.
 *  - 화면 앞에 있는 앱(배민커넥트 · 쿠팡이츠 등)에 따라 다른 매크로를 실행합니다.
 *  - 받은 키는 매크로 실행 여부와 상관없이 [KeyDiagnostics]에 남겨 홈 화면에서 볼 수 있게 합니다.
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
        val startOfPress = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0

        if (KeyLearn.isActive) {
            if (startOfPress) {
                val device = event.device
                KeyLearn.publish(
                    LearnedKey(
                        keyCode = event.keyCode,
                        deviceName = device?.name,
                        isExternal = RemoteKeyFilter.isExternal(event)
                    )
                )
                publishReport(event, passed = true, verdict = "자동 인식 중 — 이 키를 매크로 버튼으로 잡았습니다")
            }
            return true
        }

        if (!this::store.isInitialized) {
            if (startOfPress) {
                publishReport(event, passed = false, verdict = "차단 — 설정을 아직 읽지 못했습니다(서비스 다시 켜기)")
            }
            return false
        }

        val decision = RemoteKeyFilter.decide(event, store.keyFilterMode, store.remoteDeviceName)
        if (!decision.passed) {
            if (startOfPress) {
                publishReport(event, passed = false, verdict = "차단 — ${decision.reason}")
            }
            return false
        }

        if (!store.enabled) {
            if (startOfPress) {
                publishReport(event, passed = false, verdict = "차단 — '리모콘 매크로 사용'이 꺼져 있습니다")
            }
            return false
        }

        if (!store.hasBindingFor(event.keyCode, foregroundPackage())) {
            if (startOfPress) {
                publishReport(event, passed = false, verdict = "차단 — ${decision.reason} · ${noBindingText()}")
            }
            return false
        }

        if (startOfPress) {
            publishReport(event, passed = true, verdict = "통과 — ${decision.reason} · 매크로 있음")
        }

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
        // 서비스가 꺼질 때 화면에 남아 있는 시각화 창도 같이 정리합니다. (0.2.6)
        ExecutionVisual.dismissAll()
        super.onDestroy()
    }

    /**
     * 저장된 매크로를 접근성 제스처로 실행합니다.
     */
    fun executeBinding(binding: MacroBinding): Boolean {
        return GestureRunner.run(this, binding)
    }

    /** 지금 화면 맨 앞에 있는 앱의 패키지 이름 (앱별 자동 분기에 사용) */
    private fun foregroundPackage(): String? = try {
        rootInActiveWindow?.packageName?.toString()
    } catch (_: Exception) {
        null
    }

    /** 매크로를 못 찾았을 때 진단 줄에 붙일 설명 (어느 앱 앞이었는지) */
    private fun noBindingText(): String {
        val packageName = foregroundPackage()
        val appName = DeliveryApps.labelOf(packageName) ?: packageName ?: "앱 확인 불가"
        return "이 버튼에 맞는 매크로가 없습니다 · 화면 앞 앱: $appName"
    }

    /** 지금 받은 키 한 건을 홈 화면 진단 줄에 남깁니다. */
    private fun publishReport(event: KeyEvent, passed: Boolean, verdict: String) {
        val device = event.device
        KeyDiagnostics.publish(
            LastKeyReport(
                keyName = TriggerButton.keyCodeName(event.keyCode).removePrefix("KEYCODE_"),
                deviceName = device?.name,
                external = RemoteKeyFilter.isExternal(event),
                virtualDevice = device?.isVirtual == true,
                passed = passed,
                verdict = verdict,
                atMillis = System.currentTimeMillis()
            )
        )
    }

    private fun fire(keyCode: Int, pressType: PressType) {
        if (!this::store.isInitialized) return
        val binding = store.find(keyCode, pressType, foregroundPackage()) ?: return
        GestureRunner.run(this, binding)
        KeyDiagnostics.updateVerdict("실행 — ${pressType.label} · ${actionText(binding)}")
    }

    private fun actionText(binding: MacroBinding): String {
        val presetLabel = DeliveryPreset.labelOf(binding.preset)
        return when (binding.actionType) {
            ActionType.AUTO_TEXT -> presetLabel ?: "화면 버튼 자동"
            ActionType.LAUNCH_APP -> "앱 켜기 · ${binding.launchDisplayName}"
            ActionType.TAP, ActionType.SWIPE, ActionType.BACK -> presetLabel ?: binding.actionType.label
        }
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
