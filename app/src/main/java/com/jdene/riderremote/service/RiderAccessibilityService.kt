package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.GroupStateBus
import com.jdene.riderremote.data.KeyDiagnostics
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LastKeyReport
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.RemoteKeyFilter
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.ui.*

/**
 * 블루투스 리모콘 키를 필터링하여 매크로를 실행하는 접근성 서비스.
 */
class RiderAccessibilityService : AccessibilityService() {

    private lateinit var store: MacroStore
    private val handler = Handler(Looper.getMainLooper())

    private var pressedButton: TriggerButton? = null
    private var tapCount = 0
    private var longPressFired = false

    private var isDown = false

    /** 1.1.5: 마지막으로 본 화면(TYPE_WINDOW_STATE_CHANGED)의 앱 패키지. rootInActiveWindow 가 비는 순간을 메웁니다. */
    private var lastForegroundPackage: String? = null

    private val longPressTask = Runnable {
        pressedButton?.let { button ->
            longPressFired = true
            fire(button.keyCode, PressType.LONG)
        }
    }

    private val resolveTask = Runnable {
        val button = pressedButton
        if (button != null && !longPressFired) {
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
                val learningVerdict = getString(R.string.diag_verdict_learning)
                publishReport(event, passed = true, verdict = learningVerdict)
            }
            return true
        }

        if (!this::store.isInitialized) {
            if (startOfPress) {
                val errVerdict = getString(R.string.diag_verdict_not_initialized)
                publishReport(event, passed = false, verdict = errVerdict)
            }
            return false
        }

        val decision = RemoteKeyFilter.decide(event, store.keyFilterMode, store.remoteDeviceName)
        if (!decision.passed) {
            if (startOfPress) {
                val blockedVerdict = getString(R.string.diag_verdict_blocked_reason, decision.reason)
                publishReport(event, passed = false, verdict = blockedVerdict)
            }
            return false
        }

        if (!store.enabled) {
            if (startOfPress) {
                val disabledVerdict = getString(R.string.diag_verdict_remote_disabled)
                publishReport(event, passed = false, verdict = disabledVerdict)
            }
            return false
        }

        if (isOwnAppForeground()) {
            if (startOfPress) {
                val ownAppVerdict = getString(R.string.diag_verdict_blocked_own_app)
                publishReport(event, passed = false, verdict = ownAppVerdict)
            }
            return false
        }

        if (!store.hasBindingFor(event.keyCode, foregroundPackage())) {
            if (startOfPress) {
                val noMacroVerdict = getString(R.string.diag_verdict_blocked_no_macro, decision.reason, noBindingText())
                publishReport(event, passed = false, verdict = noMacroVerdict)
            }
            return false
        }

        if (startOfPress) {
            val passedVerdict = getString(R.string.diag_verdict_passed_has_macro, decision.reason)
            publishReport(event, passed = true, verdict = passedVerdict)
        }

        val button = TriggerButton.of(event.keyCode)

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (isDown) return true

                isDown = true
                handler.removeCallbacks(resolveTask)

                if (pressedButton?.keyCode != button.keyCode) {
                    handler.removeCallbacks(longPressTask)
                    pressedButton = button
                    tapCount = 0
                    longPressFired = false
                } else if (longPressFired) {
                    tapCount = 0
                    longPressFired = false
                }

                tapCount += 1
                handler.removeCallbacks(longPressTask)
                handler.postDelayed(longPressTask, LONG_PRESS_MS)
                return true
            }

            KeyEvent.ACTION_UP -> {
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !this::store.isInitialized) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return
        lastForegroundPackage = pkg
        runCatching {
            if (store.applyForegroundPackage(pkg)) {
                GroupStateBus.publish()
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        handler.removeCallbacksAndMessages(null)
        ExecutionVisual.dismissAll()
        super.onDestroy()
    }

    fun executeBinding(binding: MacroBinding): Boolean {
        return GestureRunner.run(this, binding)
    }

    private fun isOwnAppForeground(): Boolean {
        if (lastForegroundPackage == packageName) return true
        return try {
            rootInActiveWindow?.packageName?.toString() == packageName
        } catch (_: Exception) {
            false
        }
    }

    private fun foregroundPackage(): String? {
        val cached = lastForegroundPackage
        if (cached != null && cached.isNotBlank() && cached != packageName) return cached
        return try {
            rootInActiveWindow?.packageName?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() && it != packageName }
        } catch (_: Exception) {
            null
        }
    }

    private fun noBindingText(): String {
        val packageName = foregroundPackage()
        val appName = packageName ?: getString(R.string.diag_app_unknown)
        return getString(R.string.diag_no_binding_format, appName)
    }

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

    private fun fire(keyCode: Int, pressType: PressType): Boolean {
        if (!this::store.isInitialized) return false
        if (isOwnAppForeground()) return false
        val binding = store.find(keyCode, pressType, foregroundPackage()) ?: return false
        GestureRunner.run(this, binding)
        val pLabel = getString(pressLabelRes(pressType))
        val note = GestureRunner.lastAutoTextNote
        var execVerdict = getString(R.string.diag_verdict_executed_format, pLabel, actionText(binding))
        if (!note.isNullOrBlank()) execVerdict = "$execVerdict · $note"
        GestureRunner.lastAutoTextNote = null
        KeyDiagnostics.updateVerdict(execVerdict)
        return true
    }

    private fun reportMissing(button: TriggerButton, pressType: PressType) {
        if (!this::store.isInitialized) return
        val foreground = foregroundPackage()
        val otherTypes = PressType.entries.filter {
            it != pressType && store.hasPressBinding(button.keyCode, it, foreground)
        }
        val pLabel = getString(pressLabelRes(pressType))
        val verdict = when {
            pressType != PressType.LONG && otherTypes == listOf(PressType.LONG) ->
                getString(R.string.diag_missing_long_required)
            otherTypes.isNotEmpty() -> {
                val otherLabels = otherTypes.joinToString("·") { getString(pressLabelRes(it)) }
                getString(R.string.diag_missing_other_types_format, pLabel, otherLabels)
            }
            else -> getString(R.string.diag_missing_none_format, pLabel, pLabel)
        }
        KeyDiagnostics.updateVerdict(verdict)
    }

    private fun actionText(binding: MacroBinding): String {
        val presetRes = presetLabelRes(DeliveryPreset.fromName(binding.preset))
        val presetText = if (presetRes != 0) getString(presetRes) else null
        return when (binding.actionType) {
            ActionType.AUTO_TEXT -> presetText ?: getString(actionLabelRes(binding.actionType))
            ActionType.LAUNCH_APP -> getString(R.string.diag_action_launch_format, binding.launchDisplayName)
            ActionType.TAP, ActionType.SWIPE, ActionType.BACK -> presetText ?: getString(actionLabelRes(binding.actionType))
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
        var instance: RiderAccessibilityService? = null
            private set

        private const val DOUBLE_TAP_WAIT_MS = 280L
        private const val LONG_PRESS_MS = 420L
    }
}