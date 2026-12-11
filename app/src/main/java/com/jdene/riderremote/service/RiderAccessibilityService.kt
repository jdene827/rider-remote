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

    /**
     * 0.2.7: 지금 버튼을 누르고 있는 중인지.
     *
     * 블루투스 리모콘은 누르고 있는 동안 `ACTION_DOWN`을 `repeatCount = 0`으로 **반복**해서 보내는
     * 경우가 있습니다. 예전에는 그때마다 길게 누르기 타이머를 취소하고 다시 걸어서, 아무리 오래
     * 눌러도 `LONG`이 실행되지 않았습니다. 이제 DOWN이 반복되면 처음 잡은 타이머를 그대로 둡니다.
     */
    private var isDown = false

    private val longPressTask = Runnable {
        pressedButton?.let { button ->
            longPressFired = true
            fire(button.keyCode, PressType.LONG)
        }
    }

    private val resolveTask = Runnable {
        val button = pressedButton
        if (button != null && !longPressFired) {
            // 0.2.7: 세 번까지 셉니다.
            val type = when {
                tapCount >= 3 -> PressType.TRIPLE
                tapCount == 2 -> PressType.DOUBLE
                else -> PressType.SINGLE
            }
            if (!fire(button.keyCode, type)) reportMissing(button, type)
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
                // 누르고 있는 중에 들어온 반복 DOWN(리모콘에 따라 repeatCount가 0으로 옵니다).
                // 길게 누르기 타이머는 처음 누른 순간 잡은 것을 그대로 두어야 LONG이 실행됩니다.
                if (isDown) return true

                isDown = true
                handler.removeCallbacks(resolveTask)

                if (pressedButton?.keyCode != button.keyCode) {
                    // 다른 버튼으로 넘어갔습니다. 이전 버튼의 대기 중이던 누름은 버립니다.
                    handler.removeCallbacks(longPressTask)
                    pressedButton = button
                    tapCount = 0
                    longPressFired = false
                } else if (longPressFired) {
                    // 길게 누르기가 이미 실행된 뒤 같은 버튼을 다시 눌렀다면 새 누름으로 셉니다.
                    tapCount = 0
                    longPressFired = false
                }

                tapCount += 1
                handler.removeCallbacks(longPressTask)
                handler.postDelayed(longPressTask, LONG_PRESS_MS)
                return true
            }

            KeyEvent.ACTION_UP -> {
                // 이미 정리된 누름의 UP(리모콘 중복 UP)은 조용히 넘깁니다.
                if (!isDown) return pressedButton?.keyCode == button.keyCode

                isDown = false
                handler.removeCallbacks(longPressTask)
                if (pressedButton?.keyCode != button.keyCode) {
                    return false
                }
                if (longPressFired) {
                    resetPress()
                    return true
                }

                // 0.2.7: 세 번 누르기 매크로가 없는 버튼은 두 번째에서 바로 실행해 기다림을 줄입니다.
                if (tapCount >= 2 && !store.hasTripleBinding(button.keyCode, foregroundPackage())) {
                    if (!fire(button.keyCode, PressType.DOUBLE)) {
                        reportMissing(button, PressType.DOUBLE)
                    }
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

    /** @return 그 누름 방식의 매크로를 찾아 실행했는지 */
    private fun fire(keyCode: Int, pressType: PressType): Boolean {
        if (!this::store.isInitialized) return false
        val binding = store.find(keyCode, pressType, foregroundPackage()) ?: return false
        GestureRunner.run(this, binding)
        KeyDiagnostics.updateVerdict("실행 — ${pressType.label} · ${actionText(binding)}")
        return true
    }

    /**
     * 0.2.7: 그 누름 방식에 매크로가 없을 때 이유를 진단 카드에 남깁니다.
     *
     * 길게 누르기 매크로만 있는 버튼을 0.4초보다 짧게 눌렀다면, 아무 일도 일어나지 않은 것처럼
     * 보이지 않게 그 사실을 바로 알려 줍니다.
     */
    private fun reportMissing(button: TriggerButton, pressType: PressType) {
        if (!this::store.isInitialized) return
        val foreground = foregroundPackage()
        val otherTypes = PressType.entries.filter {
            it != pressType && store.hasPressBinding(button.keyCode, it, foreground)
        }
        val verdict = when {
            pressType != PressType.LONG && otherTypes == listOf(PressType.LONG) ->
                "차단 — 길게(0.4초 이상) 눌러야 실행됩니다"
            otherTypes.isNotEmpty() ->
                "차단 — ${pressType.label} 매크로가 없습니다 · 이 버튼은 ${otherTypes.joinToString("·") { it.label }}에 매크로가 있습니다"
            else -> "차단 — ${pressType.label} 매크로가 없습니다 · 매크로 편집에서 '${pressType.label}'를 고르세요"
        }
        KeyDiagnostics.updateVerdict(verdict)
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
        isDown = false
        handler.removeCallbacks(longPressTask)
        handler.removeCallbacks(resolveTask)
    }

    companion object {
        /** '지금 실행' 시험 버튼이 접근성 서비스를 직접 부르기 위한 참조 */
        var instance: RiderAccessibilityService? = null
            private set

        /** 두 번째·세 번째 탭을 기다리는 시간 */
        private const val DOUBLE_TAP_WAIT_MS = 280L

        /**
         * 0.2.7: 550ms → 420ms.
         *
         * 리모콘 자체 타임아웃(약 300~500ms)으로 UP이 일찍 끊기는 기기가 있어, 0.5초를 채 누르지
         * 못하면 SINGLE로 빠져 길게 누르기 매크로가 실행되지 않았습니다.
         */
        private const val LONG_PRESS_MS = 420L
    }
}
