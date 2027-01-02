package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DailyActivationStore
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.GroupStateBus
import com.jdene.riderremote.data.KeyDiagnostics
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.KeyPressPolicy
import com.jdene.riderremote.data.LastKeyReport
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.OwnAppState
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.RemoteKeyFilter
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.data.VoiceTogglePolicy
import com.jdene.riderremote.ui.*

/**
 * 블루투스 리모콘 키를 필터링하여 매크로를 실행하는 접근성 서비스.
 */
class RiderAccessibilityService : AccessibilityService() {

    private lateinit var store: MacroStore
    private val handler = Handler(Looper.getMainLooper())

    /**
     * 1.2.8: 키마다 누름 상태를 따로 가집니다.
     *
     * 예전에는 `isDown: Boolean` 하나만 있어 첫 키가 올라가기 전에 다른 키를 누르면 그 DOWN이
     * 무시됐습니다. 이제 눌린 키 집합(`downKeys`)과 키별 상태(`keyStates`)로 동시 입력을 받으면서
     * 키 하나의 한 번·두 번·세 번·길게 누르기 판정은 예전과 똑같이 유지합니다.
     */
    private class KeyPressState(val keyCode: Int) {
        var tapCount = 0
        var longPressFired = false

        /** 1.2.9: 두 번·세 번 누르기 매크로가 있는 키인지 — 없으면 280ms 기다리지 않고 한 번 누르기를 바로 실행합니다. */
        var waitForMultiTap = false
        var hasTripleBinding = false

        /** 1.2.9: 길게 누르기 매크로가 있는 키인지 — 없으면 420ms 타이머를 걸지 않아 길게 눌러도 입력이 사라지지 않습니다. */
        var hasLongBinding = false

        /** 1.2.14: 이 키의 한 번 누르기(SINGLE) 동작이 VOICE 인지 — 길게 누르기 타이머를 아예 걸지 않습니다. */
        var singleIsVoice = false
        var longPressRunnable: Runnable? = null
        var resolveRunnable: Runnable? = null

        /** 1.2.9: UP 이벤트가 오지 않은 채 남은 눌림 상태를 일정 시간 뒤 정리하는 안전 타이머. */
        var staleRunnable: Runnable? = null
    }

    private val downKeys = mutableSetOf<Int>()
    private val keyStates = mutableMapOf<Int, KeyPressState>()

    /** 1.1.5: 마지막으로 본 화면(TYPE_WINDOW_STATE_CHANGED)의 앱 패키지. rootInActiveWindow 가 비는 순간을 메웁니다. */
    private var lastForegroundPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        store = MacroStore(this)
        // 1.2.14: 상시 듣기 스위치가 켜져 있고 보이스 터치가 켜져 있으면 접근성 서비스가 연결될 때 자동으로 시작합니다.
        // 1.2.14 v7 수정: 미신뢰 발신의 토글(VoiceToggleReceiver)로 voiceEnabled 만 켜진 상태
        // (voiceAlwaysAutoResumeAllowed == false)에서는 서비스 재연결로 상시 듣기가 자동 시작되지 않게 막습니다.
        if (VoiceTogglePolicy.shouldAutoStartAlwaysOnServiceConnected(
                store.voiceEnabled,
                store.voiceAlwaysListen,
                store.voiceAlwaysAutoResumeAllowed
            )
        ) {
            startAlwaysListen()
        }
        // 1.2.14: 플로팅 ON/OFF 버튼 표시 스위치가 켜져 있으면 접근성 오버레이로 띄웁니다.
        if (store.voiceFloatingButton && Settings.canDrawOverlays(this)) {
            VoiceFloatingButton.show(this)
        }
    }

    /**
     * 1.2.14: 상시 듣기(계속 듣기)를 시작합니다.
     * 보이스 터치가 꺼져 있으면 시작하지 않습니다.
     */
    fun startAlwaysListen(): VoiceTouchController.StartResult {
        if (!this::store.isInitialized || !store.voiceEnabled) {
            return VoiceTouchController.StartResult.CANCELLED
        }
        return VoiceTouchController.startAlways(
            context = this,
            service = this,
            listenSeconds = store.voiceListenSeconds,
            listener = NormalVoiceSession(this)
        )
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
                val blockedVerdict = getString(R.string.diag_verdict_blocked_reason, decision.reasonText(this))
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
                val noMacroVerdict = getString(
                    R.string.diag_verdict_blocked_no_macro,
                    decision.reasonText(this),
                    noBindingText()
                )
                publishReport(event, passed = false, verdict = noMacroVerdict)
            }
            return false
        }

        if (startOfPress) {
            val passedVerdict = getString(R.string.diag_verdict_passed_has_macro, decision.reasonText(this))
            publishReport(event, passed = true, verdict = passedVerdict)
        }

        val keyCode = event.keyCode
        val button = TriggerButton.of(keyCode)

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // 1.2.9: 같은 키의 반복 DOWN(repeatCount > 0)은 무시합니다.
                if (event.repeatCount > 0) return true

                // 1.2.9: UP 이벤트가 누락돼 downKeys 에 남아 있는 키라면, 이전 눌림 상태와
                // 예약된 타이머를 먼저 정리하고 이번 DOWN 을 새 누름으로 처리합니다.
                if (keyCode in downKeys) {
                    clearState(keyCode)
                }

                val state = keyStates.getOrPut(keyCode) { KeyPressState(keyCode) }
                // 두 번·세 번 누르기를 기다리는 중이었다면 이번 DOWN으로 이어 갑니다.
                cancelResolve(state)

                if (state.longPressFired) {
                    state.tapCount = 0
                    state.longPressFired = false
                }
                state.tapCount += 1

                if (state.tapCount == 1) {
                    // 1.2.9: 이 키에 두 번·세 번·길게 누르기 매크로가 있는지 한 번만 확인합니다.
                    val fg = foregroundPackage()
                    val hasDouble = store.hasPressBinding(keyCode, PressType.DOUBLE, fg)
                    state.hasTripleBinding = store.hasPressBinding(keyCode, PressType.TRIPLE, fg)
                    state.hasLongBinding = store.hasPressBinding(keyCode, PressType.LONG, fg)
                    state.singleIsVoice = store.find(keyCode, PressType.SINGLE, fg)?.actionType == ActionType.VOICE
                    state.waitForMultiTap = hasDouble || state.hasTripleBinding
                    // 길게 누르기 매크로가 없는 키는 420ms 타이머를 걸지 않습니다.
                    // (예전에는 420ms가 지나면 fire(LONG) 실패와 함께 longPressFired 가 서서
                    //  UP 때 한 번 누르기가 사라졌습니다.)
                }

                downKeys.add(keyCode)
                // 1.2.14 검토 수정: SINGLE 이 VOICE 인 키는 LONG 매크로가 함께 있어도 타이머 자체를 걸지 않습니다.
                // 첫 누름이 420ms 를 넘으면 LONG 이 먼저 실행되고 UP 에서 VOICE 가 지워지던 문제를 막습니다.
                if (KeyPressPolicy.shouldScheduleLongPress(state.hasLongBinding, state.singleIsVoice)) {
                    scheduleLongPress(state)
                } else {
                    cancelLongPress(state)
                }
                scheduleStaleCleanup(state)
                return true
            }

            KeyEvent.ACTION_UP -> {
                if (!downKeys.remove(keyCode)) {
                    return keyStates.containsKey(keyCode)
                }
                val state = keyStates[keyCode] ?: return false
                cancelLongPress(state)
                cancelStale(state)
                when (KeyPressPolicy.upAction(
                    tapCount = state.tapCount,
                    hasTripleBinding = state.hasTripleBinding,
                    waitForMultiTap = state.waitForMultiTap,
                    longPressFired = state.longPressFired
                )) {
                    KeyPressPolicy.UpAction.CONSUMED_BY_LONG -> {
                        clearState(keyCode)
                        return true
                    }

                    KeyPressPolicy.UpAction.DOUBLE -> {
                        if (!fire(keyCode, PressType.DOUBLE)) {
                            reportMissing(button, PressType.DOUBLE)
                        }
                        clearState(keyCode)
                        return true
                    }

                    // 1.2.9: 두 번·세 번 누르기 매크로가 없는 키는 280ms 기다리지 않고
                    // UP 에서 한 번 누르기를 바로 실행합니다.
                    KeyPressPolicy.UpAction.SINGLE -> {
                        if (!fire(keyCode, PressType.SINGLE)) {
                            reportMissing(button, PressType.SINGLE)
                        }
                        clearState(keyCode)
                        return true
                    }

                    KeyPressPolicy.UpAction.WAIT_RESOLVE -> {
                        scheduleResolve(state)
                        return true
                    }
                }
            }
        }
        return false
    }

    /** 1.2.8: 이 키의 길게 누르기 타이머를 다시 겁니다. 다른 키의 타이머는 건드리지 않습니다. */
    private fun scheduleLongPress(state: KeyPressState) {
        cancelLongPress(state)
        val runnable = Runnable {
            val current = keyStates[state.keyCode]
            if (current !== state) return@Runnable
            current.longPressRunnable = null
            if (current.keyCode !in downKeys) return@Runnable
            // 1.2.14: 이 키의 바로 누르기 동작이 VOICE(보이스 터치)이고 이미 듣고 있다면
            // 길게 누르기 타이머(longPressTask)를 건너뜁니다 — 같은 버튼에서 VOICE 가 두 번 실행되는 것을 막습니다.
            // (보통은 DOWN 에서 KeyPressPolicy 로 타이머 자체를 걸지 않지만, 방어적으로 한 번 더 확인합니다.)
            val singleIsVoice = this@RiderAccessibilityService.store.find(
                current.keyCode, PressType.SINGLE, foregroundPackage()
            )?.actionType == ActionType.VOICE
            if (KeyPressPolicy.shouldSkipLongPressAtFire(singleIsVoice, VoiceTouchController.isListening)) {
                return@Runnable
            }
            // 1.2.9: 길게 누르기 매크로가 실제로 실행됐을 때만 길게 누르기로 소비합니다.
            // 실행되지 않았으면(매크로가 없어졌거나 실행할 수 없으면) UP 에서 한 번 누르기로 처리됩니다.
            if (fire(current.keyCode, PressType.LONG)) {
                current.longPressFired = true
            }
        }
        state.longPressRunnable = runnable
        handler.postDelayed(runnable, LONG_PRESS_MS)
    }

    /** 1.2.8: 이 키의 두 번·세 번 누르기 판정을 잠시 기다립니다. */
    private fun scheduleResolve(state: KeyPressState) {
        cancelResolve(state)
        val runnable = Runnable {
            val current = keyStates[state.keyCode]
            if (current !== state) return@Runnable
            current.resolveRunnable = null
            if (!current.longPressFired) {
                val type = when {
                    current.tapCount >= 3 -> PressType.TRIPLE
                    current.tapCount == 2 -> PressType.DOUBLE
                    else -> PressType.SINGLE
                }
                val button = TriggerButton.of(current.keyCode)
                if (!fire(current.keyCode, type)) reportMissing(button, type)
            }
            clearState(current.keyCode)
        }
        state.resolveRunnable = runnable
        handler.postDelayed(runnable, DOUBLE_TAP_WAIT_MS)
    }

    private fun cancelLongPress(state: KeyPressState) {
        state.longPressRunnable?.let { handler.removeCallbacks(it) }
        state.longPressRunnable = null
    }

    private fun cancelResolve(state: KeyPressState) {
        state.resolveRunnable?.let { handler.removeCallbacks(it) }
        state.resolveRunnable = null
    }

    /** 1.2.9: UP 이벤트가 끝내 오지 않은 키를 일정 시간 뒤 정리하는 안전 타이머. */
    private fun scheduleStaleCleanup(state: KeyPressState) {
        cancelStale(state)
        val runnable = Runnable {
            val current = keyStates[state.keyCode]
            if (current !== state) return@Runnable
            current.staleRunnable = null
            if (current.keyCode in downKeys) {
                clearState(current.keyCode)
            }
        }
        state.staleRunnable = runnable
        handler.postDelayed(runnable, STALE_PRESS_TIMEOUT_MS)
    }

    private fun cancelStale(state: KeyPressState) {
        state.staleRunnable?.let { handler.removeCallbacks(it) }
        state.staleRunnable = null
    }

    private fun clearState(keyCode: Int) {
        val state = keyStates.remove(keyCode) ?: return
        cancelLongPress(state)
        cancelResolve(state)
        cancelStale(state)
        downKeys.remove(keyCode)
    }

    /**
     * 1.2.9: 눌림 상태와 예약된 대기 타이머를 모두 정리합니다.
     * UP 이벤트 누락 · 서비스 해제(onUnbind/onDestroy) · 창 전환에서 사용합니다.
     */
    private fun resetPressState() {
        handler.removeCallbacksAndMessages(null)
        keyStates.values.forEach { state ->
            cancelLongPress(state)
            cancelResolve(state)
            cancelStale(state)
        }
        keyStates.clear()
        downKeys.clear()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !this::store.isInitialized) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return
        lastForegroundPackage = pkg
        // 1.2.9: 창이 바뀌면 이전 창에서 남은 눌림 상태와 예약된 대기 타이머를 정리합니다.
        resetPressState()
        runCatching {
            if (store.applyForegroundPackage(pkg)) {
                GroupStateBus.publish()
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        // 1.2.9: 접근성 서비스가 꺼지거나 연결이 해제되면 남은 눌림 상태와 대기 타이머를 정리합니다.
        resetPressState()
        // 1.2.14: 듣던 보이스 터치 세션과 플로팅 버튼 창을 정리합니다.
        VoiceTouchController.release()
        VoiceFloatingButton.hide()
        // 1.2.14 v10: `화면 버튼 이름 보기` 예약·태그 오버레이도 정리합니다.
        VoiceButtonInspector.cancelAll()
        if (instance == this) {
            instance = null
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        resetPressState()
        // 1.2.14: 듣던 세션·오버레이·마이크 알림 서비스를 정리합니다.
        VoiceTouchController.release()
        VoiceFloatingButton.hide()
        VoiceOverlay.hide()
        VoiceButtonInspector.cancelAll()
        ExecutionVisual.dismissAll()
        super.onDestroy()
    }

    fun executeBinding(binding: MacroBinding): Boolean {
        // 1.2.14: 보이스 터치(VOICE)는 '지금 실행'에서도 듣기 세션을 시작합니다.
        if (binding.actionType == ActionType.VOICE) {
            if (!this::store.isInitialized || !store.voiceEnabled) return false
            val started = VoiceTouchController.start(
                context = this,
                service = this,
                listenSeconds = store.voiceListenSeconds,
                testMode = false,
                listener = NormalVoiceSession(this)
            )
            return started == VoiceTouchController.StartResult.STARTED
        }
        // 1.2.8: 제스처가 시스템에 받아들여졌으면(완료 또는 대기 중) true.
        return GestureRunner.run(this, binding).accepted
    }

    private fun isOwnAppForeground(): Boolean = OwnAppState.isForeground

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
        if (!DailyActivationStore.isActive(this)) {
            val msg = getString(R.string.daily_activation_required_toast)
            KeyDiagnostics.updateVerdict(msg)
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            return false
        }
        val binding = store.find(keyCode, pressType, foregroundPackage()) ?: return false
        // 1.2.14: VOICE(보이스 터치)는 제스처가 아니라 듣기 세션입니다.
        if (binding.actionType == ActionType.VOICE) {
            // 듣기 실행 뒤에는 이 키의 길게 누르기 타이머를 남기지 않습니다(이중 트리거 방지).
            keyStates[keyCode]?.let { cancelLongPress(it) }
            return fireVoice(binding, pressType)
        }
        val pLabel = getString(pressLabelRes(pressType))
        val action = actionText(binding)
        // 1.2.8: 진단 카드에는 이번 키 입력 기록이 그대로 떠 있을 때만 결과를 덮어씁니다.
        val reportAtMillis = KeyDiagnostics.last.value?.atMillis
        val result = GestureRunner.run(this, binding) { asyncResult ->
            val verdict = executionVerdict(pLabel, action, asyncResult)
            if (reportAtMillis != null) {
                KeyDiagnostics.updateVerdictIf(reportAtMillis, verdict)
            } else {
                KeyDiagnostics.updateVerdict(verdict)
            }
        }
        KeyDiagnostics.updateVerdict(executionVerdict(pLabel, action, result))
        GestureRunner.lastAutoTextNote = null
        return true
    }

    /** 1.2.8: 실제 실행 결과(완료·대기·실패·취소)와 사유를 진단 카드 문구로 만듭니다. */
    private fun executionVerdict(
        pressLabel: String,
        action: String,
        result: GestureRunner.ExecutionResult
    ): String {
        val base = when (result.status) {
            GestureRunner.Status.EXECUTED ->
                getString(R.string.diag_verdict_executed_format, pressLabel, action)
            GestureRunner.Status.PENDING ->
                getString(R.string.diag_verdict_pending_format, pressLabel, action)
            GestureRunner.Status.FAILED ->
                getString(
                    R.string.diag_verdict_failed_format,
                    pressLabel,
                    action,
                    result.reason ?: result.note ?: getString(R.string.diag_reason_unknown)
                )
            GestureRunner.Status.CANCELLED ->
                getString(
                    R.string.diag_verdict_cancelled_format,
                    pressLabel,
                    action,
                    result.reason ?: getString(R.string.diag_reason_gesture_cancelled)
                )
        }
        val note = result.note
        return if (!note.isNullOrBlank() &&
            result.status != GestureRunner.Status.FAILED &&
            result.status != GestureRunner.Status.CANCELLED
        ) {
            "$base · $note"
        } else {
            base
        }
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

    /**
     * 1.2.14: VOICE(보이스 터치) 버튼 실행.
     * 마스터 스위치가 꺼져 있으면 차단 문구만 남기고, 켜져 있으면 듣기 세션을 시작합니다.
     * 듣는 중에 다시 누르면 취소됩니다.
     */
    private fun fireVoice(binding: MacroBinding, pressType: PressType): Boolean {
        if (!DailyActivationStore.isActive(this)) {
            val msg = getString(R.string.daily_activation_required_toast)
            KeyDiagnostics.updateVerdict(msg)
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            return false
        }
        val pLabel = getString(pressLabelRes(pressType))
        val action = getString(R.string.action_voice)
        val reportAtMillis = KeyDiagnostics.last.value?.atMillis
        val result: VoiceTouchController.StartResult? = if (!store.voiceEnabled) {
            null
        } else {
            VoiceTouchController.start(
                context = this,
                service = this,
                listenSeconds = store.voiceListenSeconds,
                testMode = false,
                listener = NormalVoiceSession(this)
            )
        }
        val verdict = when (result) {
            null -> getString(R.string.diag_voice_off)
            VoiceTouchController.StartResult.STARTED ->
                if (VoiceTouchController.isAlwaysActive) {
                    getString(R.string.diag_voice_always_started, store.voiceListenSeconds)
                } else {
                    getString(R.string.diag_voice_verdict_started, pLabel, action,
                        getString(R.string.diag_voice_listening, store.voiceListenSeconds))
                }
            VoiceTouchController.StartResult.CANCELLED -> getString(R.string.diag_voice_cancelled)
            VoiceTouchController.StartResult.NO_PERMISSION -> getString(R.string.diag_voice_no_permission)
            VoiceTouchController.StartResult.UNAVAILABLE -> getString(R.string.diag_voice_unavailable)
            VoiceTouchController.StartResult.FAILED -> {
                val reason = VoiceTouchController.lastFailureReason
                if (reason.isNullOrBlank()) {
                    getString(R.string.diag_voice_failed)
                } else {
                    getString(R.string.diag_voice_failed_reason, reason)
                }
            }
        }
        if (reportAtMillis != null) {
            KeyDiagnostics.updateVerdictIf(reportAtMillis, verdict)
        } else {
            KeyDiagnostics.updateVerdict(verdict)
        }
        return true
    }

    private fun actionText(binding: MacroBinding): String {
        val presetRes = presetLabelRes(DeliveryPreset.fromName(binding.preset))
        val presetText = if (presetRes != 0) getString(presetRes) else null
        return when (binding.actionType) {
            ActionType.AUTO_TEXT -> presetText ?: getString(actionLabelRes(binding.actionType))
            ActionType.LAUNCH_APP -> getString(R.string.diag_action_launch_format, binding.launchDisplayName)
            ActionType.VOICE -> getString(actionLabelRes(ActionType.VOICE))
            ActionType.TAP, ActionType.SWIPE, ActionType.BACK -> presetText ?: getString(actionLabelRes(binding.actionType))
        }
    }

    companion object {
        var instance: RiderAccessibilityService? = null
            private set

        private const val DOUBLE_TAP_WAIT_MS = 280L
        private const val LONG_PRESS_MS = 420L

        /** 1.2.9: UP 이벤트가 오지 않은 키의 눌림 상태를 정리하는 최대 대기 시간. */
        private const val STALE_PRESS_TIMEOUT_MS = 10_000L
    }
}