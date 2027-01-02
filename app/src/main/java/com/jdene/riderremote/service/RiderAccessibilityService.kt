package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.jdene.riderremote.R
import com.jdene.riderremote.data.*

class RiderAccessibilityService : AccessibilityService() {

    companion object {
        var instance: RiderAccessibilityService? = null
            private set
    }

    private lateinit var store: MacroStore
    private var lastForegroundPackage: String? = null
    private var keyPressState = 0
    private var keyPressHandler: android.os.Handler? = null
    private var keyPressRunnable: Runnable? = null
    private var lastDownKeyCode = 0
    private var lastDownTime = 0L
    private var tapCount = 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = MacroStore(this)
        keyPressHandler = android.os.Handler(mainLooper)
    }

    override fun onDestroy() {
        instance = null
        KeyLearn.stop()
        VoiceTouchController.stopAlways()
        VoiceTouchController.cancel()
        super.onDestroy()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        if (store.voiceEnabled && store.voiceAlwaysListen && store.voiceAlwaysAutoResumeAllowed) {
            startAlwaysListen()
        }
    }

    fun startAlwaysListen(): VoiceTouchController.StartResult {
        return VoiceTouchController.start(
            context = this,
            service = this,
            listenSeconds = store.voiceListenSeconds,
            testMode = false,
            listener = null
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank()) {
                lastForegroundPackage = pkg
                store.applyForegroundPackage(pkg)
                GroupStateBus.publish()
            }
        }
    }

    override fun onInterrupt() {}

    private fun foregroundPackage(): String? {
        val rootPkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            rootInActiveWindow?.packageName?.toString()
        } else {
            null
        }
        if (!rootPkg.isNullOrBlank()) {
            lastForegroundPackage = rootPkg
            return rootPkg
        }
        return lastForegroundPackage
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (KeyLearn.isActive) {
            return super.onKeyEvent(event)
        }

        val action = event.action
        val keyCode = event.keyCode
        val repeatCount = event.repeatCount

        val filterMode = store.keyFilterMode
        val wantedDeviceName = store.remoteDeviceName
        val decision = RemoteKeyFilter.decide(event, filterMode, wantedDeviceName)

        val device = event.device
        val deviceName = device?.name
        val isExternal = RemoteKeyFilter.isExternal(event)
        val isVirtual = device?.isVirtual ?: false

        if (action == KeyEvent.ACTION_DOWN && repeatCount == 0) {
            KeyDiagnostics.publish(
                LastKeyReport(
                    keyName = TriggerButton.keyCodeName(keyCode),
                    deviceName = deviceName,
                    external = isExternal,
                    virtualDevice = isVirtual,
                    passed = decision.passed,
                    verdict = if (decision.passed) getString(R.string.diag_verdict_passing) else decision.reasonText(this),
                    atMillis = System.currentTimeMillis()
                )
            )
        }

        if (!decision.passed) {
            return super.onKeyEvent(event)
        }

        if (!store.enabled) {
            return super.onKeyEvent(event)
        }

        // [1.2.26] 24시간 활성화 체크: 만료된 경우 매크로 실행 대신 안내 토스트 표시 및 차단
        if (!DailyActivationStore.isActive(this)) {
            if (action == KeyEvent.ACTION_DOWN && repeatCount == 0) {
                Toast.makeText(this, getString(R.string.toast_daily_activation_expired), Toast.LENGTH_SHORT).show()
                KeyDiagnostics.updateVerdict(getString(R.string.diag_verdict_expired))
            }
            return super.onKeyEvent(event)
        }

        val pkg = foregroundPackage()
        if (isOwnAppForeground()) {
            if (action == KeyEvent.ACTION_DOWN && repeatCount == 0) {
                KeyDiagnostics.updateVerdict(getString(R.string.diag_verdict_blocked_own_app))
            }
            return super.onKeyEvent(event)
        }

        if (!store.hasBindingFor(keyCode, pkg)) {
            return super.onKeyEvent(event)
        }

        if (action == KeyEvent.ACTION_DOWN) {
            if (repeatCount == 0) {
                handleActionDown(keyCode, pkg)
            }
            return true
        } else if (action == KeyEvent.ACTION_UP) {
            handleActionUp(keyCode, pkg)
            return true
        }

        return super.onKeyEvent(event)
    }

    private fun isOwnAppForeground(): String? {
        val active = foregroundPackage()
        val own = packageName
        if (OwnAppState.isForeground && (active.isNullOrBlank() || active == own)) {
            return own
        }
        if (!active.isNullOrBlank() && active == own) {
            return own
        }
        return null
    }

    private fun handleActionDown(keyCode: Int, pkg: String?) {
        val now = System.currentTimeMillis()
        if (keyCode != lastDownKeyCode || now - lastDownTime > 600) {
            tapCount = 1
        } else {
            tapCount++
        }
        lastDownKeyCode = keyCode
        lastDownTime = now

        keyPressHandler?.removeCallbacksAndMessages(null)

        val hasLong = store.hasPressBinding(keyCode, PressType.LONG, pkg)
        val singleBinding = store.find(keyCode, PressType.SINGLE, pkg)
        val singleIsVoice = singleBinding?.actionType == ActionType.VOICE

        if (KeyPressPolicy.shouldScheduleLongPress(hasLong, singleIsVoice)) {
            val runnable = Runnable {
                if (lastDownKeyCode == keyCode && store.hasPressBinding(keyCode, PressType.LONG, pkg)) {
                    keyPressState = 2 // LONG fired
                    fire(keyCode, PressType.LONG, pkg)
                }
            }
            keyPressRunnable = runnable
            keyPressHandler?.postDelayed(runnable, 420L)
        }
    }

    private fun handleActionUp(keyCode: Int, pkg: String?) {
        keyPressHandler?.removeCallbacksAndMessages(null)
        val longFired = (keyPressState == 2 && lastDownKeyCode == keyCode)
        keyPressState = 0

        if (longFired) return

        val hasTriple = store.hasTripleBinding(keyCode, pkg)
        val hasDouble = store.hasPressBinding(keyCode, PressType.DOUBLE, pkg)
        val waitForMulti = hasDouble || hasTriple

        if (tapCount >= 2 && !hasTriple) {
            fire(keyCode, PressType.DOUBLE, pkg)
            tapCount = 0
            return
        }

        if (!waitForMulti) {
            fire(keyCode, PressType.SINGLE, pkg)
            tapCount = 0
            return
        }

        val reportAt = System.currentTimeMillis()
        keyPressHandler?.postDelayed({
            if (lastDownKeyCode == keyCode) {
                val type = when (tapCount) {
                    3 -> PressType.TRIPLE
                    2 -> PressType.DOUBLE
                    else -> PressType.SINGLE
                }
                fire(keyCode, type, pkg, reportAt)
                tapCount = 0
            }
        }, 280L)
    }

    private fun fire(keyCode: Int, pressType: PressType, pkg: String?, reportAt: Long = System.currentTimeMillis()) {
        if (isOwnAppForeground() != null) {
            KeyDiagnostics.updateVerdictIf(reportAt, getString(R.string.diag_verdict_blocked_own_app))
            return
        }
        val binding = store.find(keyCode, pressType, pkg)
        if (binding != null) {
            executeBinding(binding, reportAt)
        }
    }

    fun executeBinding(binding: MacroBinding, reportAt: Long = System.currentTimeMillis()): Boolean {
        if (isOwnAppForeground() != null) {
            KeyDiagnostics.updateVerdictIf(reportAt, getString(R.string.diag_verdict_blocked_own_app))
            return false
        }
        val success = GestureRunner.run(this, binding, store.visualStyle)
        val label = binding.button.label
        val pressLabel = binding.pressType.label
        val note = GestureRunner.lastAutoTextNote
        val verdict = if (success) {
            if (!note.isNullOrBlank()) "$label ($pressLabel) · $note" else "$label ($pressLabel)"
        } else {
            getString(R.string.toast_run_failed)
        }
        KeyDiagnostics.updateVerdictIf(reportAt, verdict)
        return success
    }
}