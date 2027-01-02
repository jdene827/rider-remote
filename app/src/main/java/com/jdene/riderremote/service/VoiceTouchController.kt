package com.jdene.riderremote.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.jdene.riderremote.R
import com.jdene.riderremote.data.DailyActivationStore
import com.jdene.riderremote.data.KeyDiagnostics
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.VoiceAlwaysPolicy
import com.jdene.riderremote.data.VoiceBeepMutePolicy
import com.jdene.riderremote.data.VoiceBluetoothMicPolicy
import com.jdene.riderremote.data.VoiceFailureStage
import com.jdene.riderremote.data.VoiceMatchPolicy
import com.jdene.riderremote.data.VoicePartialCommitPolicy
import com.jdene.riderremote.data.VoiceReadyTimingPolicy
import com.jdene.riderremote.data.VoiceStateBus
import com.jdene.riderremote.data.VoiceTelemetry
import com.jdene.riderremote.data.VoiceV16Policy

/**
 * 1.2.14: 보이스 터치(VOICE) — 한 번의 "듣기 세션"을 관리합니다.
 *
 * 핵심 규칙 (Galaxy S24 Ultra / Android 14+ One UI 실기기에서 확인된 것)
 *  1. SpeechRecognizer 는 **반드시 메인 루퍼(Handler(Looper.getMainLooper()))** 에서 생성·호출합니다.
 *     접근성 서비스 백그라운드 콜백에서 바로 부르면 반응이 0 이었습니다.
 *  2. 듣는 동안만 `VoiceMicForegroundService`(`foregroundServiceType="microphone"`)를 띄워
 *     Android 14+ 백그라운드 마이크 차단을 피합니다.
 *  3. 오디오 포커스는 **아예 요청하지 않습니다**(1.2.14 v11). 일부 음악 앱·삼성 기기는
 *     `MAY_DUCK` 같은 임시 포커스에도 음악을 일시 정지하기 때문입니다.
 *     `SpeechRecognizer` 는 마이크만 쓰므로 포커스 없이도 음악과 동시에 재생됩니다.
 *  4. 인식 시간은 `MacroStore.voiceListenSeconds`(기본 6초, 3~10초). 말소리가 멈추면
 *     남은 시간과 상관없이 **무음 조기 종료**합니다.
 *  5. 자유 인식: 글자 수 제한 없음, `EXTRA_MAX_RESULTS=5`, `EXTRA_PARTIAL_RESULTS=true`,
 *     `EXTRA_PREFER_OFFLINE=false`.
 *  6. 권한이 없거나 인식기를 못 찾아도 크래시 없이 결과만 돌려줍니다.
 *
 * 결과 전달: [SessionListener.onHeard] 가 `true` 를 돌려주면 그 세션은 이미 처리된 것으로 보고
 * 어떤 정리도 더 하지 않습니다(호출자가 [stopNow] 로 이미 정리했기 때문입니다).
 */
object VoiceTouchController {

    private const val TAG = "VoiceTouch"

    const val MIN_LISTEN_SECONDS = MacroStore.MIN_VOICE_LISTEN_SECONDS
    const val MAX_LISTEN_SECONDS = MacroStore.MAX_VOICE_LISTEN_SECONDS
    const val DEFAULT_LISTEN_SECONDS = MacroStore.DEFAULT_VOICE_LISTEN_SECONDS

    /** 말소리로 보는 RMS dB 최소값(RecognizerListener 의 onRmsChanged 는 0~10 값) */
    private const val SPEECH_RMS_THRESHOLD = 1.2f
    /** 말소리가 시작된 뒤 이만큼 조용하면 조기 종료 */
    private const val SILENCE_AFTER_SPEECH_MS = 1200L
    /** 부분 결과가 나온 뒤 이만큼 조용하면 조기 종료 */
    private const val SILENCE_AFTER_PARTIAL_MS = 800L
    /** 조기 종료를 요청한 뒤 결과가 이만큼 오지 않으면 세션을 끝냄 */
    private const val STOP_RESULT_GRACE_MS = 1800L
    private const val WATCHDOG_MS = 150L
    /** 마이크 포그라운드 서비스가 시작(포그라운드 전환)을 알려 줄 때까지 기다리는 최대 시간 */
    private const val MIC_SERVICE_START_TIMEOUT_MS = 1800L

    /** 1.2.14: 마이크 포그라운드 서비스 시작 실패 오류 코드 */
    const val ERROR_MIC_SERVICE = -102

    enum class StartResult { STARTED, CANCELLED, NO_PERMISSION, UNAVAILABLE, FAILED }

    interface SessionListener {
        /**
         * 부분 결과(부분 문장 포함) 또는 최종 결과.
         * 매칭해서 실행했거나 중복 선택으로 넘어갔으면 `true` 를 돌려줍니다.
         */
        fun onHeard(candidates: List<String>, isFinal: Boolean): Boolean

        /** 매칭 없이(시간 초과·오류·취소·인식 종료) 세션이 끝났을 때 */
        fun onFinished(reason: String, lastHeard: String)
    }

    private val main = Handler(Looper.getMainLooper())

    private var appCtx: Context? = null
    private var recognizer: SpeechRecognizer? = null
    private var activeListener: SessionListener? = null

    private var sessionId = 0
    private var listening = false
    private var testMode = false
    private var sessionStartElapsed = 0L
    private var speechStarted = false
    private var stopRequested = false
    private var stopRequestedAt = 0L
    private var lastVoiceAt = 0L
    private var lastPartialAt = 0L
    private var lastHeard = ""

    /** 1.2.20: 이번 세션에서 `onReadyForSpeech()` 준비 완료 진동을 이미 울렸/처리했는지 (세션 시작 시 초기화) */
    private var sessionReadyVibrated = false

    /** 1.2.20: 구간별 진단용 시각 — 모두 `SystemClock.elapsedRealtime()` 절대 ms, 미기록은 0 */
    private var micServiceReadyElapsed = 0L
    private var btRouteDoneElapsed = 0L
    private var startListeningElapsed = 0L

    private var timeoutRunnable: Runnable? = null
    private var watchdogRunnable: Runnable? = null
    /** 1.2.14 v15: 내장 명령 중간 인식 뒤 `0.4초` 침묵 확정 실행 타이머 */
    private var partialCommitRunnable: Runnable? = null
    /** 1.2.14 v16: 대기 중인 0.4초 확정 예약의 단어와 후보 전체(취소 로그용) */
    private var pendingCommitWord: String = ""
    private var pendingCommitCandidates: List<String> = emptyList()
    private var pendingStartRunnable: Runnable? = null
    private var pendingStartSession = -1
    private var micServiceReady = false
    private var micServiceRequested = false
    private var sessionService: AccessibilityService? = null
    private var sessionListenSeconds = DEFAULT_LISTEN_SECONDS

    // ------------------------------------------------------------------ 1.2.14: 상시 듣기(계속 듣기)

    /** 상시 듣기 루프가 켜져 있는지 (런타임 상태 — 저장값은 MacroStore.voiceAlwaysListen) */
    private var alwaysOn = false
    private var alwaysListener: SessionListener? = null
    private var alwaysService: AccessibilityService? = null
    private var alwaysListenSeconds = DEFAULT_LISTEN_SECONDS
    private var restartScheduled = false
    private var restartRunnable: Runnable? = null
    private var consecutiveErrors = 0
    private var sessionSpeechSeen = false

    /** 1.2.14 v8: 이번 세션이 상시 듣기 자동 재시작으로 시작된 세션인지 */
    private var sessionIsRestart = false

    /** 1.2.14 v8: 상시 듣기 중 반복되는 무음 종료 횟수 — 로그 도배 방지용 */
    private var silentAlwaysCycles = 0

    // 1.2.14 v10: "띠링" 비프음 항상 자동 음소거 상태 — 우리가 음소거한 스트림들 / 원래 음소거였는지(스트림별)
    private val beepMutedByUs = HashSet<Int>()
    private val beepWasMutedBefore = HashMap<Int, Boolean>()
    private var beepRestoreRunnable: Runnable? = null

    /** 1.2.14 v11: 안전 최대치(12초) 원복 타이머 — 어떤 이유로 원복 예약을 놓쳐도 무조건 원복합니다. */
    private var beepSafetyRunnable: Runnable? = null

    /** 1.2.14 v19: 이번 세션에서 블루투스 헤드셋 마이크로 라우팅했는지 (원복 판단용) */
    private var bluetoothMicActive = false

    /**
     * 1.2.18: 통화 모드(`MODE_IN_COMMUNICATION`)로 바꾸기 전의 `AudioManager.mode`.
     * null 이면 우리가 아직 모드를 바꾸지 않았습니다. 원복 때 한 번만 되돌리고 null 로 지웁니다.
     */
    private var previousAudioMode: Int? = null

    val isListening: Boolean get() = listening

    /** 1.2.14: 상시 듣기 루프가 돌고 있는지 */
    val isAlwaysActive: Boolean get() = alwaysOn

    /**
     * 1.2.14 v7: 런타임 상시 듣기 상태를 [VoiceStateBus] 에 반영하고 플로팅 버튼 표시도 갱신합니다.
     * 상시 듣기 중 `VOICE` 버튼으로 일시 취소(일시 정지)되면 저장값은 그대로지만
     * `alwaysActive` 가 false 가 되어 플로팅 버튼·설정 화면이 대기(일시 정지) 상태를 보여 줍니다.
     */
    private fun syncAlwaysActiveState() {
        val active = alwaysOn || restartScheduled
        VoiceStateBus.updateAlwaysActive(active)
        VoiceFloatingButton.refresh()
    }

    /** 1.2.14: 마지막 시작 실패 사유(`StartResult.FAILED` 일 때). 성공하면 null 로 지워집니다. */
    var lastFailureReason: String? = null
        private set

    fun elapsedMs(): Long {
        if (!listening || sessionStartElapsed == 0L) return 0L
        return (SystemClock.elapsedRealtime() - sessionStartElapsed).coerceAtLeast(0L)
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    // ------------------------------------------------------------------ 시작

    /**
     * 듣기 세션을 시작합니다. 이미 듣고 있으면 그 세션을 취소하고 [StartResult.CANCELLED] 를 돌려줍니다
     * (버튼을 다시 누르면 취소되는 토글 동작).
     */
    fun start(
        context: Context,
        service: AccessibilityService?,
        listenSeconds: Int,
        testMode: Boolean,
        listener: SessionListener
    ): StartResult {
        if (!testMode && !DailyActivationStore.isActive(context)) {
            val app = context.applicationContext
            main.post {
                Toast.makeText(
                    app,
                    app.getString(R.string.daily_activation_required_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
            return StartResult.FAILED
        }
        // 1.2.14: 테스트 듣기는 상시 듣기 루프를 잠시 멈춥니다(저장된 스위치는 그대로 — 화면을 닫으면 다시 시작).
        if (testMode && (alwaysOn || restartScheduled)) {
            stopAlwaysInternal()
        }
        if (listening) {
            cancelInternal("취소")
            return StartResult.CANCELLED
        }
        cancelRestartSchedule()
        return startSession(context, service, listenSeconds, testMode, listener)
    }

    /**
     * 1.2.14: 상시 듣기(계속 듣기) 시작.
     *
     * 인식 세션이 끝날 때마다(무음 시간 초과·일치 없음·오류·실행 완료 포함) 짧은 간격을 두고
     * 다시 들어 계속 듣습니다. 마이크 포그라운드 서비스는 세션 사이에도 유지합니다.
     * 중지: [stopAlways] · [cancel] · [release] · `MacroStore.voiceEnabled=false`.
     */
    fun startAlways(
        context: Context,
        service: AccessibilityService?,
        listenSeconds: Int,
        listener: SessionListener
    ): StartResult {
        if (!DailyActivationStore.isActive(context)) {
            val app = context.applicationContext
            main.post {
                Toast.makeText(
                    app,
                    app.getString(R.string.daily_activation_required_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
            return StartResult.FAILED
        }
        val ctx = context.applicationContext
        appCtx = ctx
        alwaysListener = listener
        alwaysService = service
        alwaysListenSeconds = listenSeconds.coerceIn(MIN_LISTEN_SECONDS, MAX_LISTEN_SECONDS)
        consecutiveErrors = 0
        silentAlwaysCycles = 0
        alwaysOn = true
        cancelRestartSchedule()
        if (listening) {
            // 남아 있던 일반 세션은 조용히 정리합니다(상시 듣기 루프는 계속).
            finishWith(sessionId, "상시 듣기 준비", notifyListener = false)
            cancelRestartSchedule()
        }
        val result = startSession(ctx, service, alwaysListenSeconds, testMode = false, listener = listener)
        if (result != StartResult.STARTED) {
            // 시작하지 못했으면 상시 루프를 멈춥니다(무한 재시도 방지).
            // 1.2.14 v6 수정: FGS 시작 실패로 사용자가 켜 둔 저장값(voiceAlwaysListen)을 억지로 지우지 않습니다.
            // 저장값은 사용자가 스위치를 끌 때만 바뀝니다.
            alwaysOn = false
            alwaysListener = null
            cancelRestartSchedule()
        }
        syncAlwaysActiveState()
        return result
    }

    /** 1.2.14: 상시 듣기 중지 — 스위치를 끄거나 보이스 터치를 끌 때 부릅니다. */
    fun stopAlways() {
        runOnMain { stopAlwaysInternal() }
    }

    private fun stopAlwaysInternal() {
        val wasActive = alwaysOn || restartScheduled
        alwaysOn = false
        // 1.2.14 v19: 상시 듣기 종료 — 통화 모드(HFP)를 원복합니다.
        clearBluetoothMicRouting()
        cancelRestartSchedule()
        consecutiveErrors = 0
        alwaysListener = null
        alwaysService = null
        // 1.2.14 v7: 저장값(voiceAlwaysListen)은 건드리지 않고 런타임 상태만 대기로 반영합니다.
        syncAlwaysActiveState()
        if (listening) {
            finishWith(sessionId, "상시 듣기 중지", notifyListener = true)
            return
        }
        if (wasActive) {
            // 세션 사이(재시작 대기 중)면 남아 있는 마이크 알림 서비스와 오버레이를 정리합니다.
            cleanupResources(keepMicService = false)
            VoiceOverlay.hide()
            val ctx = appCtx
            if (ctx != null) {
                VoiceTelemetry.setSession(false, testMode)
                VoiceTelemetry.setRms(0f)
                stopMicService(ctx)
            }
        }
    }

    /**
     * 실제 듣기 세션 하나를 시작합니다. (이미 듣고 있을 때의 토글 취소는 [start] 가 처리합니다.)
     * @param isRestart 1.2.14 v8: 상시 듣기의 자동 재시작 세션이면 true — 시작 알약·진동을 띄우지 않습니다.
     */
    private fun startSession(
        context: Context,
        service: AccessibilityService?,
        listenSeconds: Int,
        testMode: Boolean,
        listener: SessionListener,
        isRestart: Boolean = false
    ): StartResult {
        val ctx = context.applicationContext
        appCtx = ctx
        lastFailureReason = null

        val seconds = listenSeconds.coerceIn(MIN_LISTEN_SECONDS, MAX_LISTEN_SECONDS)
        val micGranted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        VoiceTelemetry.setMicGranted(micGranted)
        if (!micGranted) {
            VoiceTelemetry.setError(-100, "마이크 권한 없음(RECORD_AUDIO)")
            return StartResult.NO_PERMISSION
        }

        val available = runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false)
        VoiceTelemetry.setRecognitionAvailable(available)
        if (!available) {
            VoiceTelemetry.setError(-101, "음성인식 서비스 없음")
            return StartResult.UNAVAILABLE
        }

        sessionId++
        val mySession = sessionId
        listening = true
        this.testMode = testMode
        activeListener = listener
        sessionService = service
        sessionListenSeconds = seconds
        sessionIsRestart = isRestart
        speechStarted = false
        stopRequested = false
        stopRequestedAt = 0L
        lastVoiceAt = 0L
        lastPartialAt = 0L
        lastHeard = ""
        sessionSpeechSeen = false
        sessionStartElapsed = SystemClock.elapsedRealtime()
        // 1.2.20: 준비 완료 진동·구간별 시간 기록을 새 세션마다 초기화합니다.
        sessionReadyVibrated = false
        micServiceReadyElapsed = 0L
        btRouteDoneElapsed = 0L
        startListeningElapsed = 0L
        micServiceReady = false
        pendingStartSession = mySession

        VoiceTelemetry.clearError()
        VoiceTelemetry.setSession(true, testMode)
        VoiceTelemetry.setKind(VoiceTelemetry.KIND_STARTING, "시작 중…")
        VoiceTelemetry.setHeard("")

        // 1.2.14 검토 수정: 마이크 포그라운드 서비스 시작이 성공한 것으로 확인된 뒤에만
        // '듣는 중' 오버레이와 음성 인식을 시작합니다. 시작이 실패하면(호출 예외 또는
        // 서비스 onStartCommand 의 startForeground 실패) 즉시 실패 사유를 알리고 세션을 끝냅니다.
        val immediateFailure = startMicService(ctx, mySession)
        if (immediateFailure != null) {
            failStart(mySession, immediateFailure)
            return StartResult.FAILED
        }
        val pendingTimeout = Runnable {
            if (sessionId == mySession && !micServiceReady) {
                failStart(mySession, "마이크 서비스 응답 시간 초과")
            }
        }
        pendingStartRunnable = pendingTimeout
        main.postDelayed(pendingTimeout, MIC_SERVICE_START_TIMEOUT_MS)
        return StartResult.STARTED
    }

    /** 서비스가 준비를 알려 오면(성공) 실제 듣기 — 오버레이·타이머·인식기 — 를 시작합니다. */
    private fun beginListening(mySession: Int) {
        if (!listening || sessionId != mySession) return
        val ctx = appCtx ?: return
        val seconds = sessionListenSeconds
        // 1.2.14 v11: 오디오 포커스를 요청하지 않습니다 — 음악 앱이 MAY_DUCK 에도 멈추는 문제 해결.
        // 1.2.14 v10: `듣는 중…` 알약 제거 — 시작 피드백은 짧은 진동(최초 ON·일반 VOICE 듣기)과
        // 플로팅 아이콘의 숨쉬기(Breathing) 애니메이션으로만 보여 줍니다.
        if (VoiceAlwaysPolicy.shouldShowSessionStartFeedback(alwaysOn, sessionIsRestart)) {
            vibrate(ctx, 28L)
        }
        // 1.2.14 v10: 듣기 시작을 플로팅 아이콘 상태(숨쉬기)에 바로 반영합니다.
        VoiceFloatingButton.refresh()

        scheduleWatchdog(mySession)
        val remaining = (sessionStartElapsed + seconds * 1000L - SystemClock.elapsedRealtime())
            .coerceAtLeast(300L)
        val timeout = Runnable {
            if (listening && sessionId == mySession) {
                // 1.2.14 v15: 타임아웃 시점에도 침묵 확정 타이머가 대기 중이었다면 취소 후 종료합니다.
                // 1.2.14 v16: 취소 사유(`타임아웃`)를 최근 기록에 남깁니다.
                cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_TIMEOUT)
                finishWith(mySession, "⏱ ${seconds}초 동안 듣고 종료(일치 없음)", notifyListener = true)
            }
        }
        timeoutRunnable = timeout
        main.postDelayed(timeout, remaining)

        // 1.2.14: SpeechRecognizer 는 반드시 메인 루퍼에서 생성·호출
        // (살짝 늦춰 알림 서비스가 먼저 뜨게)
        val begin = Runnable {
            if (listening && sessionId == mySession) beginRecognition(ctx, mySession)
        }
        main.postDelayed(begin, 80L)
    }

    private fun handleMicServiceStart(session: Int, started: Boolean, reason: String) {
        runOnMain {
            if (session != pendingStartSession || !listening) return@runOnMain
            if (started) {
                pendingStartRunnable?.let { main.removeCallbacks(it) }
                pendingStartRunnable = null
                pendingStartSession = -1
                micServiceReady = true
                // 1.2.20: 시작 → 마이크 서비스 준비 완료 구간 시각.
                micServiceReadyElapsed = SystemClock.elapsedRealtime()
                VoiceTelemetry.setKind(VoiceTelemetry.KIND_STARTING, "마이크 준비 완료 · 듣는 중…")
                beginListening(session)
            } else {
                failStart(session, reason)
            }
        }
    }

    /**
     * 1.2.14 검토 수정: 서비스 시작 실패를 정직하게 처리합니다.
     * '듣는 중' 오버레이를 띄우거나 인식을 시작하지 않고, 실패 이유를 로그·오버레이·진단 상태에 남깁니다.
     */
    private fun failStart(mySession: Int, reason: String) {
        if (sessionId != mySession) return
        val wasListening = listening
        val cb = activeListener
        val svc = sessionService
        val ctx = appCtx
        listening = false
        sessionId++
        activeListener = null
        lastFailureReason = reason
        // 1.2.14: 상시 듣기 중 시작 실패가 나면 무한 재시도하지 않도록 상시 루프를 끕니다.
        // 1.2.14 v6 수정: FGS 시작 실패로 저장값(voiceAlwaysListen)은 지우지 않습니다.
        if (alwaysOn) {
            alwaysOn = false
            alwaysListener = null
            cancelRestartSchedule()
            syncAlwaysActiveState()
        }
        cleanupResources()
        VoiceFloatingButton.refresh()
        VoiceTelemetry.setSession(false, testMode)
        VoiceTelemetry.setRms(0f)
        val label = ctx?.getString(com.jdene.riderremote.R.string.voice_mic_service_failed, reason)
            ?: "마이크 서비스 시작 실패: $reason"
        val short = if (reason.length > 48) reason.take(45) + "…" else reason
        val overlay = ctx?.getString(com.jdene.riderremote.R.string.voice_overlay_mic_failed, short)
            ?: "마이크 서비스 시작 실패: $short"
        Log.w(TAG, label)
        if (wasListening) runCatching { cb?.onFinished(label, lastHeard) }
        // 실제 모드에서는 리모콘 진단 카드(마지막 키 기록)에도 실패 이유를 남깁니다.
        if (!testMode) runCatching { KeyDiagnostics.updateVerdict(label) }
        // 리스너의 onFinished(publishMiss) 가 지운 오류 상태를 다시 남깁니다.
        VoiceTelemetry.setFgsNote(label)
        VoiceTelemetry.setError(ERROR_MIC_SERVICE, label)
        if (ctx != null) {
            vibrate(ctx, 90L)
            VoiceOverlay.showNotice(svc, overlay, 2600L)
        }
    }

    private fun beginRecognition(ctx: Context, mySession: Int) {
        if (!listening || sessionId != mySession) return
        try {
            val rec = SpeechRecognizer.createSpeechRecognizer(ctx)
            recognizer = rec
            rec.setRecognitionListener(listenerFor(mySession))
            // 1.2.14 v19: 헤드셋 마이크 사용 ON 이면 `startListening()` 전에 블루투스 헤드셋 마이크로
            // 라우팅합니다(상시 듣기 자동 재시작 포함). 실패·미연결·권한 없음이면 조용히 폰 마이크로 대체합니다.
            applyBluetoothMicRouting(ctx)
            // 1.2.20: 헤드셋 라우팅 완료 시각 (startListening 시각이 없을 때 구간 경계로 씀)
            btRouteDoneElapsed = SystemClock.elapsedRealtime()
            // 1.2.14 v9: 현재 `STREAM_SYSTEM`·`STREAM_NOTIFICATION` 중 허용된 스트림만 아주 짧게 음소거합니다.
            // (RING·ALARM·MUSIC 은 절대 건드리지 않습니다)
            muteBeepStreams(ctx)
            rec.startListening(buildIntent(ctx))
            // 1.2.20: 인식기 대기 시작 시각 — onReadyForSpeech 까지의 시간을 재는 기준
            startListeningElapsed = SystemClock.elapsedRealtime()
        } catch (t: Throwable) {
            restoreBeepStreams()
            Log.w(TAG, "SpeechRecognizer start failed: ${t.javaClass.simpleName}: ${t.message}")
            VoiceTelemetry.setError(-2, "시작 실패: ${t.javaClass.simpleName}")
            finishWith(mySession, "음성인식 시작 실패: ${t.message ?: t.javaClass.simpleName}", notifyListener = true)
        }
    }

    private fun buildIntent(ctx: Context): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, VoiceMatchPolicy.MAX_CANDIDATES)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
            // 오프라인 강제 안 함 — 기기가 최적 인식기를 고르게 합니다.
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }

    // ------------------------------------------------------------------ 인식기 콜백

    private fun listenerFor(mySession: Int): RecognitionListener = object : RecognitionListener {

        private fun alive(): Boolean = listening && sessionId == mySession
        private fun ctx(): Context? = appCtx

        override fun onReadyForSpeech(params: Bundle?) {
            if (!alive()) return
            VoiceTelemetry.setKind(VoiceTelemetry.KIND_READY, "준비됨 · 말하세요")
            // 1.2.14 v11: v10 처럼 350ms 만에 풀지 않고 세션이 진행되는 동안 음소거를 유지합니다.
            // 시작 비프음뿐 아니라 종료 비프음까지 덮기 위해서입니다(원복은 종료 이벤트 + 450ms / 12초 안전망).
            // 1.2.20: 실제 마이크가 열린 순간 1회만 — '지금 말하세요' 2회 톡톡 진동 + 구간별 시간 진단 한 줄.
            // 같은 세션에서 onReadyForSpeech() 가 두 번 와도 sessionReadyVibrated 로 1회만 처리합니다.
            if (sessionReadyVibrated) return
            val shouldVibrate = VoiceReadyTimingPolicy.shouldVibrateOnReady(
                alwaysOn = alwaysOn,
                isRestart = sessionIsRestart,
                alreadyVibrated = sessionReadyVibrated
            )
            sessionReadyVibrated = true
            val now = SystemClock.elapsedRealtime()
            val c = ctx()
            if (shouldVibrate && c != null) vibrateReady(c)
            VoiceTelemetry.publishInfo(
                VoiceReadyTimingPolicy.LOG_ACTION,
                VoiceReadyTimingPolicy.format(
                    VoiceReadyTimingPolicy.Timeline(
                        sessionStartElapsed = sessionStartElapsed,
                        micServiceReadyElapsed = micServiceReadyElapsed,
                        btRouteDoneElapsed = btRouteDoneElapsed,
                        startListeningElapsed = startListeningElapsed,
                        onReadyForSpeechElapsed = now
                    )
                )
            )
        }

        override fun onBeginningOfSpeech() {
            if (!alive()) return
            speechStarted = true
            sessionSpeechSeen = true
            silentAlwaysCycles = 0
            lastVoiceAt = SystemClock.elapsedRealtime()
            VoiceTelemetry.setKind(VoiceTelemetry.KIND_SPEECH, "말소리 감지 중")
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!alive()) return
            VoiceTelemetry.setRms(rmsdB)
            if (rmsdB >= SPEECH_RMS_THRESHOLD) {
                if (!speechStarted) {
                    speechStarted = true
                    VoiceTelemetry.setKind(VoiceTelemetry.KIND_SPEECH, "말소리 감지 중")
                }
                lastVoiceAt = SystemClock.elapsedRealtime()
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            if (!alive()) return
            VoiceTelemetry.setKind(VoiceTelemetry.KIND_PROCESSING, "인식 중…")
            // 1.2.14 v11: 말소리 종료 비프음을 덮기 위해 450ms 뒤 원복을 예약합니다.
            scheduleBeepRestoreAfterEvent(VoiceBeepMutePolicy.BeepEvent.END_OF_SPEECH)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            if (!alive()) return
            val cands = allCandidates(partialResults)
            if (cands.isEmpty()) return
            sessionSpeechSeen = true
            lastHeard = cands.first()
            lastPartialAt = SystemClock.elapsedRealtime()
            VoiceTelemetry.setHeard(cands.first(), cands)
            // 1.2.14 v15: 새 중간 인식이 오면 이전 0.4초 침묵 확정 타이머를 취소합니다.
            // ("위로" → "위로 가는 길" 로 이어지면 자동 취소 — 오작동 0%)
            // 1.2.14 v16: 취소 사유(`새 인식 도착`)를 최근 기록에 남깁니다(대기 중이었을 때만).
            cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_NEW_PARTIAL)
            val consumed = runCatching { activeListener?.onHeard(cands, false) == true }.getOrDefault(false)
            if (!alive()) return
            if (consumed) {
                finishWith(mySession, "인식 완료", notifyListener = false)
                return
            }
            // 1.2.14 v15: 정확 일치 내장 명령만 0.4초 침묵 확정 실행을 예약합니다.
            // 일반 화면 버튼(Resolution.Match/Duplicate)은 절대 조기 확정하지 않습니다(v12 가드 유지).
            if (VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(cands)) {
                schedulePartialCommit(mySession, cands)
            }
        }

        override fun onResults(results: Bundle?) {
            if (!alive()) return
            // 1.2.14 v15: 최종 결과가 0.4초보다 먼저 오면 침묵 확정 타이머를 취소하고
            // 기존 isFinal=true 경로로 즉시 실행합니다(중복 실행 0%).
            // 1.2.14 v16: 취소 사유(`최종 결과 도착`)를 최근 기록에 남깁니다.
            cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_FINAL_RESULT)
            // 1.2.14 v11: 인식 결과 종료 비프음을 덮기 위해 450ms 뒤 원복을 예약합니다.
            scheduleBeepRestoreAfterEvent(VoiceBeepMutePolicy.BeepEvent.RESULTS)
            val cands = allCandidates(results)
            if (cands.isNotEmpty()) sessionSpeechSeen = true
            if (cands.isEmpty()) {
                finishWith(mySession, "인식 결과 없음", notifyListener = true)
                return
            }
            lastHeard = cands.first()
            VoiceTelemetry.setHeard(cands.first(), cands)
            val consumed = runCatching { activeListener?.onHeard(cands, true) == true }.getOrDefault(false)
            if (!alive()) return
            if (consumed) {
                finishWith(mySession, "인식 완료", notifyListener = false)
            } else {
                finishWith(mySession, "인식 종료(일치 없음): ${lastHeard.ifBlank { "-" }}", notifyListener = true)
            }
        }

        override fun onError(error: Int) {
            if (!alive()) return
            // 1.2.14 v15: 오류로 세션이 끝나므로 침묵 확정 타이머를 취소합니다.
            // 1.2.14 v16: 취소 사유에 `onError(<코드>): <라벨>` 을 남깁니다.
            val label = errorLabel(error)
            cancelPartialCommit(VoiceV16Policy.cancelReasonOnError(error, label))
            // 1.2.14 v11: 오류 종료 비프음을 덮기 위해 450ms 뒤 원복을 예약합니다.
            scheduleBeepRestoreAfterEvent(VoiceBeepMutePolicy.BeepEvent.ERROR)
            // 1.2.14 v8: 상시 듣기의 반복 무음 종료(ERROR_SPEECH_TIMEOUT/ERROR_NO_MATCH)는
            // 로그를 도배하지 않도록 첫 번째와 10회마다만 남깁니다. 실제 오류는 그대로 매번 남깁니다.
            val silentError = !VoiceAlwaysPolicy.countsAsError(error)
            val silentAlwaysError = VoiceAlwaysPolicy.isSilentAlwaysError(alwaysOn, error)
            if (alwaysOn && silentError) {
                silentAlwaysCycles++
                if (VoiceAlwaysPolicy.shouldLogSilentAlwaysCycle(silentAlwaysCycles)) {
                    Log.w(TAG, "SpeechRecognizer onError(always silent #$silentAlwaysCycles): $label (session=$mySession)")
                }
            } else {
                Log.w(TAG, "SpeechRecognizer onError: $label (session=$mySession)")
            }
            ctx()?.let { VoiceTelemetry.setError(error, label) }
            finishWith(
                mySession,
                "음성인식 종료: $label",
                notifyListener = VoiceAlwaysPolicy.shouldNotifyMiss(alwaysOn, error),
                countAsError = VoiceAlwaysPolicy.countsAsError(error)
            )
            // 1.2.14 v16: 상시 듣기 중 무음 종료는 publishMiss 대신 횟수를 합쳐 한 줄로 남깁니다.
            if (silentAlwaysError) VoiceTelemetry.publishSilentAlways()
        }
    }

    private fun allCandidates(bundle: Bundle?): List<String> {
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return emptyList()
        val out = ArrayList<String>()
        val seen = HashSet<String>()
        for (s in list) {
            val t = s?.trim().orEmpty()
            if (t.isEmpty()) continue
            val key = VoiceMatchPolicy.normalize(t)
            if (key.isEmpty()) continue
            if (seen.add(key)) out.add(t)
            if (out.size >= VoiceMatchPolicy.MAX_CANDIDATES) break
        }
        return out
    }

    // ------------------------------------------------------------------ 무음 조기 종료 감시

    private fun scheduleWatchdog(mySession: Int) {
        val runnable = object : Runnable {
            override fun run() {
                if (!listening || sessionId != mySession) return
                val now = SystemClock.elapsedRealtime()
                if (speechStarted && !stopRequested) {
                    val ref = maxOf(lastVoiceAt, lastPartialAt)
                    val limit = if (lastPartialAt > 0L) SILENCE_AFTER_PARTIAL_MS else SILENCE_AFTER_SPEECH_MS
                    if (ref > 0L && now - ref >= limit) {
                        stopRequested = true
                        stopRequestedAt = now
                        runCatching { recognizer?.stopListening() }
                        // 1.2.14 v19: 듣기 중지를 요청한 순간에도 통화 모드(HFP)가 남지 않도록 바로 원복합니다.
                        clearBluetoothMicRouting()
                        // 1.2.14 v11: stopListening() 종료 비프음을 덮기 위해 450ms 뒤 원복을 예약합니다.
                        scheduleBeepRestoreAfterEvent(VoiceBeepMutePolicy.BeepEvent.STOP_LISTENING)
                        VoiceTelemetry.setKind(VoiceTelemetry.KIND_PROCESSING, "무음 조기 종료 · 인식 중…")
                    }
                } else if (stopRequested && stopRequestedAt > 0L && now - stopRequestedAt >= STOP_RESULT_GRACE_MS) {
                    finishWith(mySession, "무음 조기 종료(결과 없음)", notifyListener = true)
                    return
                }
                main.postDelayed(this, WATCHDOG_MS)
            }
        }
        watchdogRunnable = runnable
        main.postDelayed(runnable, WATCHDOG_MS)
    }

    // ------------------------------------------------------------------ 정리

    /** 매칭 직후 호출: 세션을 조용히 정리합니다(리스너에 onFinished 를 부르지 않음). */
    fun stopNow() {
        runOnMain {
            if (!listening) {
                cleanupResources()
                return@runOnMain
            }
            val my = sessionId
            // 1.2.14 v16: stopNow 로 0.4초 확정 예약이 취소되면 사유(`stopNow`)를 최근 기록에 남깁니다.
            cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_STOP_NOW)
            finishWith(my, "정리", notifyListener = false)
        }
    }

    /** 사용자가 중지(또는 두 번 눌러 취소): 리스너에 onFinished 를 알립니다. 상시 듣기 루프도 즉시 멈춥니다. */
    fun cancel() {
        runOnMain {
            clearBluetoothMicRouting()
            if (alwaysOn || restartScheduled) {
                // 1.2.14 v6 수정: 일시 정지는 상시 듣기 루프만 멈추고 저장값(voiceAlwaysListen)은 유지합니다.
                // 저장값을 끄는 것은 사용자가 상시 듣기 스위치를 OFF 할 때뿐입니다.
                alwaysOn = false
                cancelRestartSchedule()
                consecutiveErrors = 0
                alwaysListener = null
                alwaysService = null
                if (!listening) {
                    cleanupResources(keepMicService = false)
                    VoiceOverlay.hide()
                    val ctx = appCtx
                    if (ctx != null) {
                        VoiceTelemetry.setSession(false, testMode)
                        VoiceTelemetry.setRms(0f)
                        stopMicService(ctx)
                    }
                    syncAlwaysActiveState()
                    return@runOnMain
                }
                syncAlwaysActiveState()
            }
            if (!listening) return@runOnMain
            val my = sessionId
            finishWith(my, "중지됨", notifyListener = true)
        }
    }

    /** 접근성 서비스가 꺼지거나 앱이 정리될 때 — 조용히 세션과 자원을 해제합니다. */
    fun release() {
        runOnMain {
            alwaysOn = false
            cancelRestartSchedule()
            alwaysListener = null
            alwaysService = null
            consecutiveErrors = 0
            syncAlwaysActiveState()
            if (listening) {
                val my = sessionId
                finishWith(my, "해제", notifyListener = false)
            } else {
                cleanupResources(keepMicService = false)
            }
            VoiceOverlay.hide()
            // 1.2.14 v11: 접근성 서비스 해제·앱 종료 시에는 누수 방지를 위해 예약(450ms)을 기다리지 않고
            // 즉시 원복합니다. (사용자가 원래 음소거해 둔 스트림은 restoreBeepStreams 가 풀지 않습니다)
            restoreBeepStreams()
            // 1.2.14 v19: 접근성 서비스 해제·앱 종료 시에도 통화 모드(HFP)를 반드시 원복합니다.
            clearBluetoothMicRouting()
        }
    }

    private fun cancelInternal(reason: String) {
        clearBluetoothMicRouting()
        if (alwaysOn || restartScheduled) {
            // 1.2.14 v6 수정: 상시 듣기 중 VOICE 버튼을 눌러 취소해도(일시 정지)
            // 저장값(voiceAlwaysListen)을 영구히 false 로 덮어쓰지 않습니다.
            // 저장값은 사용자가 상시 듣기 스위치를 OFF 할 때(applyAlwaysListen(false))만 꺼집니다.
            alwaysOn = false
            cancelRestartSchedule()
            consecutiveErrors = 0
            alwaysListener = null
            alwaysService = null
            // 1.2.14 v7: VOICE 버튼으로 일시 취소된 상태를 플로팅 버튼·설정 화면에 대기로 반영합니다.
            syncAlwaysActiveState()
        }
        if (!listening) return
        val my = sessionId
        finishWith(my, reason, notifyListener = true)
    }

    private fun finishWith(
        mySession: Int,
        reason: String,
        notifyListener: Boolean,
        countAsError: Boolean = false
    ) {
        if (sessionId != mySession) return
        val wasListening = listening
        listening = false
        sessionId++
        val cb = activeListener
        activeListener = null
        val wasTestMode = testMode
        // 1.2.14: 상시 듣기 루프에서는 세션 사이에도 마이크 포그라운드 서비스를 유지합니다.
        val keepService = alwaysOn && !wasTestMode
        cleanupResources(keepMicService = keepService)
        // 1.2.14 v10: 듣기 종료를 플로팅 아이콘 상태(정지 링)에 바로 반영합니다.
        VoiceFloatingButton.refresh()
        val ctx = appCtx
        if (ctx != null) {
            VoiceTelemetry.setSession(false, testMode)
            VoiceTelemetry.setRms(0f)
        }
        if (wasListening && notifyListener) {
            runCatching { cb?.onFinished(reason, lastHeard) }
        }
        if (keepService) {
            if (countAsError) {
                consecutiveErrors = VoiceAlwaysPolicy.nextErrorCount(consecutiveErrors)
            } else if (sessionSpeechSeen) {
                consecutiveErrors = 0
            }
            scheduleNextAlwaysSession()
        }
    }

    /**
     * 1.2.14: 상시 듣기 다음 세션을 예약합니다.
     * 정상 종료 퍴음 600ms, 연속 오류면 최대 2,000ms 까지 간격을 늘려 과도한 재시작 루프를 막습니다.
     */
    private fun scheduleNextAlwaysSession() {
        if (!alwaysOn || restartScheduled) return
        val ctx = appCtx
        if (ctx == null) {
            alwaysOn = false
            syncAlwaysActiveState()
            return
        }
        if (!MacroStore(ctx).voiceEnabled) {
            // voiceEnabled=false 면 즉시 중지 — 저장된 상시 듣기 설정값(voiceAlwaysListen)은 그대로 둡니다.
            alwaysOn = false
            alwaysListener = null
            syncAlwaysActiveState()
            cleanupResources(keepMicService = false)
            VoiceOverlay.hide()
            stopMicService(ctx)
            return
        }
        val delayMs = VoiceAlwaysPolicy.restartDelayMs(consecutiveErrors)
        restartScheduled = true
        syncAlwaysActiveState()
        val runnable = Runnable {
            restartScheduled = false
            restartRunnable = null
            if (!alwaysOn) {
                syncAlwaysActiveState()
                return@Runnable
            }
            val ctxNow = appCtx
            if (ctxNow == null) {
                syncAlwaysActiveState()
                return@Runnable
            }
            val store = MacroStore(ctxNow)
            if (!store.voiceEnabled) {
                // 1.2.14 수정: 멈추되 저장된 상시 듣기 설정값은 유지합니다(다시 켜면 함께 재개).
                alwaysOn = false
                alwaysListener = null
                syncAlwaysActiveState()
                cleanupResources(keepMicService = false)
                VoiceOverlay.hide()
                stopMicService(ctxNow)
                return@Runnable
            }
            val listener = alwaysListener ?: return@Runnable
            val result = startSession(
                context = ctxNow,
                service = alwaysService,
                listenSeconds = alwaysListenSeconds,
                testMode = false,
                listener = listener,
                isRestart = true
            )
            if (result != StartResult.STARTED) {
                // 시작하지 못한 상태로 계속 돌면 무한 루프가 되므로 상시 듣기를 멈춥니다.
                // 1.2.14 v6 수정: 저장값(voiceAlwaysListen)은 사용자가 스위치를 끌 때만 지웁니다.
                alwaysOn = false
                alwaysListener = null
                syncAlwaysActiveState()
            }
        }
        restartRunnable = runnable
        main.postDelayed(runnable, delayMs)
    }

    private fun cancelRestartSchedule() {
        restartRunnable?.let { main.removeCallbacks(it) }
        restartRunnable = null
        restartScheduled = false
    }

    private fun cleanupResources(keepMicService: Boolean = false) {
        timeoutRunnable?.let { main.removeCallbacks(it) }
        timeoutRunnable = null
        watchdogRunnable?.let { main.removeCallbacks(it) }
        watchdogRunnable = null
        // 1.2.14 v15: stopNow() · cancel() · onError · release() 등 모든 세션 정리 경로에서
        // 침묵 확정 타이머를 무조건 취소합니다.
        // 1.2.14 v16: 정리 경로에서 취소되면 사유(`cleanup`)를 최근 기록에 남깁니다.
        cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_CLEANUP)
        pendingStartRunnable?.let { main.removeCallbacks(it) }
        pendingStartRunnable = null
        pendingStartSession = -1
        micServiceReady = false
        sessionService = null
        val rec = recognizer
        recognizer = null
        if (rec != null) {
            runCatching { rec.stopListening() }
            runCatching { rec.cancel() }
            runCatching { rec.destroy() }
        }
        // 1.2.14 v19: 세션 정리 때는 반드시 통화 모드(HFP)·통화 장치를 원복합니다.
        clearBluetoothMicRouting()
        // 1.2.14 v11: 오디오 포커스는 요청하지 않았으므로 반납할 것도 없습니다.
        // 세션 정리 때도 즉시 풀지 않고 450ms 뒤 원복을 예약해 종료 비프음을 덮습니다.
        // (접근성 서비스 해제·앱 종료 경로는 [release] 가 즉시 원복합니다.)
        scheduleBeepRestoreAfterEvent(VoiceBeepMutePolicy.BeepEvent.CLEANUP)
        val ctx = appCtx
        if (ctx != null && !keepMicService) stopMicService(ctx)
        VoiceOverlay.hide()
    }

    // ------------------------------------------------------------------ 1.2.14 v15: 내장 명령 0.4초 침묵 확정 실행

    /**
     * 1.2.14 v15: 정확 일치 내장 명령의 중간 인식 뒤 [VoicePartialCommitPolicy.PARTIAL_BUILTIN_COMMIT_MS]
     * (400ms) 타이머를 예약합니다. 새 중간 인식·최종 결과·오류·세션 정리 중 하나라도 먼저 오면
     * [cancelPartialCommit] 으로 취소되어 중복 실행이 없습니다.
     *
     * 1.2.14 v16: 예약할 때 최근 기록에 `<단어> → (0.4초 확정 대기)` + 후보 전체를 남깁니다.
     */
    private fun schedulePartialCommit(mySession: Int, cands: List<String>) {
        cancelPartialCommit(null)
        val word = VoicePartialCommitPolicy.firstCommitCandidate(cands) ?: cands.first()
        pendingCommitWord = word
        pendingCommitCandidates = cands.toList()
        VoiceTelemetry.publishCommitPending(word, cands)
        val r = Runnable {
            partialCommitRunnable = null
            pendingCommitWord = ""
            pendingCommitCandidates = emptyList()
            if (!listening || sessionId != mySession) return@Runnable
            commitPartialBuiltin(mySession, cands)
        }
        partialCommitRunnable = r
        main.postDelayed(r, VoicePartialCommitPolicy.PARTIAL_BUILTIN_COMMIT_MS)
    }

    /**
     * 1.2.14 v15: 대기 중인 침묵 확정 타이머를 취소합니다. 여러 번 불러도 안전합니다.
     * 1.2.14 v16: [reason] 이 있으면 대기 중이던 예약의 취소 사유를 최근 기록에
     * `확정 취소: <사유>` 로 남깁니다. 대기 중인 타이머가 없으면 아무것도 남기지 않습니다.
     */
    private fun cancelPartialCommit(reason: String?) {
        val r = partialCommitRunnable ?: return
        main.removeCallbacks(r)
        partialCommitRunnable = null
        if (reason != null) {
            VoiceTelemetry.publishCommitCancelled(pendingCommitWord, reason, pendingCommitCandidates)
        }
        pendingCommitWord = ""
        pendingCommitCandidates = emptyList()
    }

    /**
     * 1.2.14 v15: 400ms 동안 새 중간 인식도 최종 결과도 없었으므로 이 중간 인식 후보를
     * `isFinal = true` 로 간주해 세션을 **1회** 확정 실행합니다.
     *
     * - 실행 직후 `stopNow()`(구현에서 이미 호출)로 세션이 소비되며, 그 뒤 뒤늦게 오는 `onResults` 는
     *   `alive()` 세션 번호 검사에서 무시됩니다.
     * - 매칭이 없으면 기존 `onResults` 의 일치 없음 종료와 같은 방식으로 세션을 정리합니다.
     */
    private fun commitPartialBuiltin(mySession: Int, cands: List<String>) {
        if (!listening || sessionId != mySession) return
        val listener = activeListener ?: return
        lastHeard = cands.first()
        VoiceTelemetry.setHeard(cands.first(), cands)
        VoiceTelemetry.setKind(VoiceTelemetry.KIND_PROCESSING, "0.4초 침묵 · 확정 실행")
        val consumed = runCatching { listener.onHeard(cands, true) == true }.getOrDefault(false)
        // 실행 중 stopNow() 등으로 이미 세션이 정리됐으면 중복 정리·중복 실행하지 않습니다.
        if (!listening || sessionId != mySession) return
        if (consumed) {
            finishWith(mySession, "인식 완료", notifyListener = false)
        } else {
            finishWith(
                mySession,
                "인식 종료(일치 없음): ${lastHeard.ifBlank { "-" }}",
                notifyListener = true
            )
        }
    }

    // ------------------------------------------------------------------ 진동·마이크 서비스

    // ------------------------------------------------------------------ 1.2.14 v19: 블루투스 헤드셋 마이크 라우팅

    private fun bluetoothConnectGranted(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            // API 30 이하의 BLUETOOTH 는 설치 시 부여되는 일반 권한입니다.
            true
        }

    /**
     * 1.2.14 v19: `헤드셋 마이크 사용` ON 이면 `startListening()` 전에 연결된 블루투스 헤드셋 마이크로
     * 라우팅합니다(상시 듣기 자동 재시작 포함). 권한 없음·미연결·실패는 모두 조용히 폰 마이크로 대체합니다.
     */
    @SuppressLint("MissingPermission")
    private fun applyBluetoothMicRouting(ctx: Context) {
        val useBluetoothMic = runCatching { MacroStore(ctx).voiceUseBluetoothMic }.getOrDefault(false)
        val granted = bluetoothConnectGranted(ctx)
        val apiLevel = Build.VERSION.SDK_INT
        val mode = VoiceBluetoothMicPolicy.routingMode(useBluetoothMic, apiLevel, granted)
        if (mode == VoiceBluetoothMicPolicy.RoutingMode.NONE) {
            if (useBluetoothMic) {
                // 1.2.18: 권한이 거부된 경우도 진단 로그에 남깁니다(BT_CONNECT=거부).
                reportBluetoothMicOutcome(
                    VoiceBluetoothMicPolicy.RouteOutcome.NO_PERMISSION,
                    diag = VoiceBluetoothMicPolicy.RoutingDiagnostics(
                        apiLevel = apiLevel,
                        useBluetoothMic = useBluetoothMic,
                        bluetoothConnectGranted = granted,
                        routingMode = mode,
                        outcome = VoiceBluetoothMicPolicy.RouteOutcome.NO_PERMISSION,
                        audioModeBefore = null,
                        audioModeAfter = null
                    )
                )
            }
            return
        }
        val am = try {
            ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } catch (_: Throwable) {
            null
        }
        if (am == null) {
            reportBluetoothMicOutcome(
                VoiceBluetoothMicPolicy.RouteOutcome.FAILED,
                diag = VoiceBluetoothMicPolicy.RoutingDiagnostics(
                    apiLevel = apiLevel,
                    useBluetoothMic = useBluetoothMic,
                    bluetoothConnectGranted = granted,
                    routingMode = mode,
                    outcome = VoiceBluetoothMicPolicy.RouteOutcome.FAILED
                )
            )
            return
        }

        // 1.2.18 (`#41382`): API 31+ · legacy SCO 공통으로 먼저 통화 모드로 전환합니다.
        // 갤럭시 S24 울트라(One UI)는 MODE_NORMAL 인 채로 setCommunicationDevice 만 부르면
        // SpeechRecognizer 가 HFP 헤드셋 마이크로 넘어가지 않고 폰 마이크를 잡았습니다.
        val modeBefore = runCatching { am.mode }.getOrNull()
        if (previousAudioMode == null) previousAudioMode = modeBefore
        if (modeBefore != AudioManager.MODE_IN_COMMUNICATION) {
            val switched = runCatching { am.mode = AudioManager.MODE_IN_COMMUNICATION }.isSuccess
            if (!switched) {
                Log.i(TAG, "audio mode switch skipped: ${modeBefore} → IN_COMMUNICATION")
            }
        }
        val modeAfter = runCatching { am.mode }.getOrNull() ?: modeBefore

        var candidateTypes: List<Int> = emptyList()
        var selectedType: Int? = null
        var setResult: Boolean? = null
        var commType: Int? = null
        var commId: Int? = null
        var deviceName: String? = null
        var outcome: VoiceBluetoothMicPolicy.RouteOutcome = VoiceBluetoothMicPolicy.RouteOutcome.FAILED
        try {
            when (mode) {
                VoiceBluetoothMicPolicy.RoutingMode.COMMUNICATION_DEVICE -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val devices = am.availableCommunicationDevices
                        // 1.2.18: 시도한 장치 목록 타입 전체를 진단 로그용으로 남깁니다(A2DP 등 미지원 타입 포함).
                        candidateTypes = devices.map { it.type }
                        val candidates = devices.map {
                            VoiceBluetoothMicPolicy.Device(type = it.type, id = it.id)
                        }
                        val picked = VoiceBluetoothMicPolicy.selectDevice(candidates)
                        if (picked == null) {
                            outcome = VoiceBluetoothMicPolicy.RouteOutcome.NO_DEVICE
                        } else {
                            selectedType = picked.type
                            val device = devices.firstOrNull { it.id == picked.id }
                                ?: devices.firstOrNull { it.type == picked.type }
                            if (device == null) {
                                outcome = VoiceBluetoothMicPolicy.RouteOutcome.NO_DEVICE
                            } else {
                                deviceName = runCatching { device.productName?.toString() }.getOrNull()
                                val accepted = am.setCommunicationDevice(device)
                                setResult = accepted
                                // 1.2.18: 실제로 잡힌 통화 장치도 확인해 로그에 남깁니다.
                                val comm = runCatching { am.communicationDevice }.getOrNull()
                                commType = comm?.type
                                commId = comm?.id
                                if (accepted) {
                                    bluetoothMicActive = true
                                    outcome = VoiceBluetoothMicPolicy.routedOutcome(device.type)
                                } else {
                                    bluetoothMicActive = false
                                    outcome = VoiceBluetoothMicPolicy.RouteOutcome.FAILED
                                }
                            }
                        }
                    }
                }
                VoiceBluetoothMicPolicy.RoutingMode.LEGACY_SCO -> {
                    @Suppress("DEPRECATION")
                    am.startBluetoothSco()
                    @Suppress("DEPRECATION")
                    am.isBluetoothScoOn = true
                    bluetoothMicActive = true
                    outcome = VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_SCO
                }
                else -> {}
            }
        } catch (t: Throwable) {
            bluetoothMicActive = false
            Log.i(TAG, "bluetooth mic routing skipped: ${t.javaClass.simpleName}: ${t.message}")
            outcome = VoiceBluetoothMicPolicy.RouteOutcome.FAILED
        }
        if (!VoiceBluetoothMicPolicy.isRouted(outcome)) {
            // 1.2.18: 라우팅 실패면 통화 모드도 즉시 되돌립니다(원복 누락 방지).
            restoreAudioMode(am)
        }
        reportBluetoothMicOutcome(
            outcome,
            deviceName,
            diag = VoiceBluetoothMicPolicy.RoutingDiagnostics(
                apiLevel = apiLevel,
                useBluetoothMic = useBluetoothMic,
                bluetoothConnectGranted = granted,
                routingMode = mode,
                outcome = outcome,
                candidateTypes = candidateTypes,
                selectedType = selectedType,
                audioModeBefore = modeBefore,
                audioModeAfter = modeAfter,
                setCommunicationDeviceResult = setResult,
                communicationDeviceType = commType,
                communicationDeviceId = commId,
                deviceName = deviceName
            )
        )
    }

    private fun reportBluetoothMicOutcome(
        outcome: VoiceBluetoothMicPolicy.RouteOutcome,
        deviceName: String? = null,
        diag: VoiceBluetoothMicPolicy.RoutingDiagnostics? = null
    ) {
        val base = VoiceBluetoothMicPolicy.logNote(outcome, deviceName)
        val note = if (diag != null) "$base · ${VoiceBluetoothMicPolicy.diagnosticNote(diag)}" else base
        VoiceTelemetry.publishInfo(VoiceBluetoothMicPolicy.LOG_ACTION, note)
        Log.i(TAG, "bluetooth mic: $note")
    }

    /** 1.2.18: 저장해 둔 이전 `am.mode` 로 한 번만 되돌립니다. 예외가 나도 앱은 계속 동작합니다. */
    private fun restoreAudioMode(am: AudioManager) {
        val restore = previousAudioMode ?: return
        previousAudioMode = null
        runCatching { am.mode = restore }
            .onFailure { Log.i(TAG, "audio mode restore skipped: ${it.javaClass.simpleName}: ${it.message}") }
    }

    /**
     * 1.2.14 v19: 블루투스 헤드셋 마이크 라우팅을 원복합니다.
     * API 31+ 는 `clearCommunicationDevice()`, 이하는 `stopBluetoothSco()` + `isBluetoothScoOn = false`.
     * 1.2.18: 통화 모드 전환 전 저장해 둔 `previousAudioMode` 로 반드시 되돌립니다(중복 호출은 no-op).
     * 모든 호출을 try/catch 로 감싸 앱이 절대 죽지 않게 합니다.
     */
    private fun clearBluetoothMicRouting(context: Context? = null) {
        val ctx = appCtx ?: context?.applicationContext ?: return
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { am.clearCommunicationDevice() }
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { am.stopBluetoothSco() }
                    @Suppress("DEPRECATION")
                    runCatching { am.isBluetoothScoOn = false }
                }
                // 1.2.18: 통화 모드도 저장해 둔 이전 모드로 원복합니다.
                restoreAudioMode(am)
            } else {
                previousAudioMode = null
            }
        } catch (t: Throwable) {
            Log.i(TAG, "bluetooth mic clear skipped: ${t.javaClass.simpleName}: ${t.message}")
        }
        if (bluetoothMicActive) Log.i(TAG, "bluetooth mic routing cleared")
        bluetoothMicActive = false
    }

    /** 1.2.14 v19: 설정을 OFF 로 바꿈 등 외부에서 즉시 라우팅을 원복할 때 부릅니다. */
    fun clearBluetoothRouting(context: Context? = null) {
        val ctx = context?.applicationContext
        runOnMain {
            if (appCtx == null && ctx != null) appCtx = ctx
            clearBluetoothMicRouting(ctx)
        }
    }

    // ------------------------------------------------------------------ 1.2.14 v10 → v11: "띠링" 비프음 항상 자동 음소거

    /**
     * 1.2.14 v11: 인식 세션 시작 직전에 "띠링" 비프음이 울리는 스트림(`STREAM_SYSTEM` · `STREAM_NOTIFICATION`)을
     * 세션 내내 음소거해 둡니다. **별도 스위치 없이 항상 동작합니다.**
     *
     * - `SpeechRecognizer` 에는 비프음을 끄는 공식 옵션이 없고, 기기에 따라 비프음이 `SYSTEM` 또는
     *   `NOTIFICATION` 스트림으로 울립니다(시작 비프음 + 종료 비프음 둘 다).
     * - **절대 금지**: `STREAM_RING`(벨소리) · `STREAM_ALARM`(알람) · `STREAM_MUSIC`(음악) 은 건드리지 않습니다.
     *   오디오 포커스도 요청하지 않습니다(1.2.14 v11).
     * - 이미 사용자가 음소거해 둔 스트림은 `isStreamMute` 로 확인해 건드리지 않고, 원복 시에도 풀지 않습니다.
     * - **새 `startListening` 이 들어오면 이전 세션의 지연 원복 예약을 취소**하고, 이미 우리가 음소거 중인
     *   스트림은 그대로 유지해 재시작 사이에 음소거가 풀리지 않게 합니다.
     * - 원복은 종료 이벤트(450ms, [VoiceBeepMutePolicy.END_HOLD_MS]) 또는 안전 최대치
     *   (12초, [VoiceBeepMutePolicy.MAX_MUTE_MS]) 뒤에 무조건 합니다.
     * - Android 13+/DND 설정에서 `adjustStreamVolume` 이 `SecurityException` 을 낼 수 있어
     *   모든 `AudioManager` 호출을 try/catch(Throwable) 로 감싸고, 실패해도 앱은 정상 동작합니다.
     */
    private fun muteBeepStreams(ctx: Context) {
        // 1.2.14 v11: 새 startListening 이 들어오면 이전 세션의 지연 원복 예약을 취소 — 재시작 틈에 풀리지 않게.
        cancelPendingBeepRestores()
        val am = try {
            ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } catch (_: Throwable) {
            null
        }
        if (am != null) {
            for (stream in VoiceBeepMutePolicy.ALLOWED_STREAMS) {
                // 이전 세션(상시 듣기 재시작 등)에서 이미 우리가 음소거 중이면 그대로 유지합니다.
                if (stream in beepMutedByUs) continue
                try {
                    if (!VoiceBeepMutePolicy.isAllowedStream(stream)) continue
                    val alreadyMuted = runCatching { am.isStreamMute(stream) }.getOrDefault(false)
                    if (!VoiceBeepMutePolicy.shouldMute(stream, alreadyMuted)) continue
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
                    beepMutedByUs.add(stream)
                    beepWasMutedBefore[stream] = alreadyMuted
                } catch (t: Throwable) {
                    // SecurityException(알림 정책 권한 없음) 등 — 조용히 건너뛰고 앱은 계속 동작합니다.
                    Log.i(TAG, "beep mute skipped stream=$stream: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
        }
        scheduleBeepSafetyRestore()
    }

    /**
     * 1.2.14 v11: 종료 이벤트(`onEndOfSpeech` · `onError` · `onResults` · `stopListening` · `cancel` ·
     * `cleanupResources`) 뒤 [VoiceBeepMutePolicy.END_HOLD_MS](450ms) 만큼 더 음소거를 유지한 뒤 원복을 예약합니다.
     * 이벤트가 연달아 오면 이전 예약을 취소하고 다시 450ms 를 셉니다.
     */
    private fun scheduleBeepRestoreAfterEvent(event: VoiceBeepMutePolicy.BeepEvent) {
        val delay = VoiceBeepMutePolicy.restoreDelayMsAfter(event) ?: return
        if (beepMutedByUs.isEmpty()) return
        beepRestoreRunnable?.let { main.removeCallbacks(it) }
        val r = Runnable { restoreBeepStreams() }
        beepRestoreRunnable = r
        main.postDelayed(r, delay)
    }

    /** 1.2.14 v11: 12초 안전 최대치 타이머 — 어떤 이유로 원복 예약을 놓쳐도 반드시 원복합니다. */
    private fun scheduleBeepSafetyRestore() {
        beepSafetyRunnable?.let { main.removeCallbacks(it) }
        beepSafetyRunnable = null
        if (!VoiceBeepMutePolicy.shouldScheduleSafetyRestore(beepMutedByUs.size)) return
        val r = Runnable { restoreBeepStreams() }
        beepSafetyRunnable = r
        main.postDelayed(r, VoiceBeepMutePolicy.MAX_MUTE_MS)
    }

    /** 1.2.14 v11: 예약된 지연 원복 타이머(450ms)와 안전 최대치 타이머(12초)를 모두 취소합니다. */
    private fun cancelPendingBeepRestores() {
        beepRestoreRunnable?.let { main.removeCallbacks(it) }
        beepRestoreRunnable = null
        beepSafetyRunnable?.let { main.removeCallbacks(it) }
        beepSafetyRunnable = null
    }

    /**
     * 1.2.14 v11: 우리가 음소거한 허용 스트림들을 원래 상태로 되돌립니다.
     * 사용자가 원래 음소거해 둔 스트림은 풀지 않습니다. 여러 번 불러도 안전합니다.
     * (예약된 450ms · 12초 타이머도 함께 취소합니다)
     */
    private fun restoreBeepStreams() {
        cancelPendingBeepRestores()
        if (beepMutedByUs.isEmpty()) return
        val ctx = appCtx ?: return
        val am = try {
            ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } catch (_: Throwable) {
            null
        } ?: return
        for (stream in beepMutedByUs.toList()) {
            val wasMutedBefore = beepWasMutedBefore[stream] ?: false
            if (!VoiceBeepMutePolicy.shouldUnmute(true, wasMutedBefore)) {
                beepMutedByUs.remove(stream)
                beepWasMutedBefore.remove(stream)
                continue
            }
            try {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
                beepMutedByUs.remove(stream)
                beepWasMutedBefore.remove(stream)
            } catch (t: Throwable) {
                // 원복 실패 — 플래그를 남겨 다음 세션 시작·종료에서 다시 시도합니다. 앱은 계속 동작합니다.
                Log.i(TAG, "beep unmute skipped stream=$stream: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    /**
     * 1.2.14 v16: 실패 3단계 진동 패턴 — 인식 실패(1번) · 제스처 거부(2번) · 제스처 취소(3번).
     * 파형을 지원하지 않는 기기·권한 오류면 90ms 1회 진동으로 대체합니다.
     */
    @SuppressLint("MissingPermission")
    fun vibrateFailure(ctx: Context, stage: VoiceFailureStage) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null) return
            vibrator.vibrate(VibrationEffect.createWaveform(stage.vibratePatternMs, -1))
        } catch (_: Throwable) {
            runCatching { vibrate(ctx, 90L) }
        }
    }

    /**
     * 1.2.20: `onReadyForSpeech()` 준비 완료 진동 — 짧은 2회 톡톡(35ms · 55ms 쉼 · 35ms).
     * 버튼을 누른 순간의 28ms 1회 시작 진동과 손끝에서 구분됩니다.
     * 파형 진동이 실패하면 [VoiceReadyTimingPolicy.READY_VIBRATION_FALLBACK_MS] 1회 진동으로 대체합니다.
     */
    @SuppressLint("MissingPermission")
    private fun vibrateReady(ctx: Context) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        VoiceReadyTimingPolicy.READY_VIBRATION_PATTERN_MS,
                        -1
                    )
                )
                return
            }
        } catch (_: Throwable) {
        }
        runCatching { vibrate(ctx, VoiceReadyTimingPolicy.READY_VIBRATION_FALLBACK_MS) }
    }

    @SuppressLint("MissingPermission")
    fun vibrate(ctx: Context, ms: Long) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(
                VibrationEffect.createOneShot(ms.coerceIn(10L, 200L), VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (_: Throwable) {
        }
    }

    /**
     * 마이크 포그라운드 서비스를 시작합니다.
     * @return 즉시 예외가 나면 실패 사유 문자열, 호출이 받아들여지면 null (이후 서비스가 콜백으로 결과를 알림)
     */
    private fun startMicService(ctx: Context, mySession: Int): String? {
        VoiceMicForegroundService.setStartListener { session, started, reason ->
            handleMicServiceStart(session, started, reason)
        }
        return try {
            val intent = Intent(ctx, VoiceMicForegroundService::class.java)
                .putExtra(VoiceMicForegroundService.EXTRA_SESSION, mySession)
            ContextCompat.startForegroundService(ctx, intent)
            micServiceRequested = true
            VoiceTelemetry.setFgsNote("마이크 알림 서비스 시작 요청")
            null
        } catch (t: Throwable) {
            micServiceRequested = false
            VoiceMicForegroundService.setStartListener(null)
            val reason = VoiceMicForegroundService.describeFailure(t)
            Log.w(TAG, "Could not start VoiceMicForegroundService: $reason")
            reason
        }
    }

    private fun stopMicService(ctx: Context) {
        VoiceMicForegroundService.setStartListener(null)
        if (!micServiceRequested) return
        runCatching { ctx.stopService(Intent(ctx, VoiceMicForegroundService::class.java)) }
        micServiceRequested = false
        VoiceTelemetry.setFgsNote("마이크 알림 서비스 OFF")
    }

    // ------------------------------------------------------------------ 오류 코드 이름

    fun errorLabel(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO · 오디오 기록 오류"
        SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT · 인식기 클라이언트 오류"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "ERROR_INSUFFICIENT_PERMISSIONS · 마이크 권한 없음"
        SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK · 네트워크 오류"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT · 네트워크 시간 초과"
        SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH · 일치하는 말 없음"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY · 인식기 사용 중"
        SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER · 서버 오류"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT · 말소리 없음(시간 초과)"
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "ERROR_TOO_MANY_REQUESTS · 요청 과다"
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "ERROR_SERVER_DISCONNECTED · 서버 연결 끊김"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "ERROR_LANGUAGE_NOT_SUPPORTED · 언어 미지원"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "ERROR_LANGUAGE_UNAVAILABLE · 언어 사용 불가"
        else -> "ERROR_$error"
    }
}
