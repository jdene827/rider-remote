package com.jdene.riderremote.data

/**
 * 1.2.20: 보이스 터치 `마이크 준비 완료` 진동과 구간별 소요 시간(ms) 진단의 **순수 판정 규칙**.
 *
 *  - `onReadyForSpeech()` 에서 실제 마이크가 열리면 버튼 누름(1회 진동)과 구분되는 **2회 톡톡 진동**을
 *    1회 울립니다. 같은 세션에서 중복 호출돼도 한 번만, 상시 듣기 자동 재시작에서는 울리지 않습니다.
 *  - `시작 → 마이크 서비스 준비 → 헤드셋 라우팅 → startListening → onReadyForSpeech` 의 각 시점을
 *    세션 시작 기준 경과 ms 로 한 줄에 남겨, 어느 구간에서 시간이 걸리는지 최근 기록에서 바로 보게 합니다.
 *
 * Android API 를 쓰지 않아 JVM 단위 테스트로 확인합니다.
 * (실제 진동·시각 기록은 `VoiceTouchController` 가 맡습니다.)
 */
object VoiceReadyTimingPolicy {

    /** 최근 기록(`VoiceTelemetry.publishInfo`)에 남길 진단 줄의 동작 이름 */
    const val LOG_ACTION = "마이크 준비"

    /** 진단 한 줄의 머리말 */
    const val READY_PREFIX = "마이크 열림"

    /**
     * 1.2.20: `onReadyForSpeech()` '지금 말하세요' 진동 패턴 — 대기 0ms → 35ms → 쉼 55ms → 35ms, 1회.
     * 버튼을 누른 순간의 시작 진동(`beginListening`, 28ms 1회)과 손끝에서 확실히 구분됩니다.
     */
    val READY_VIBRATION_PATTERN_MS: LongArray = longArrayOf(0L, 35L, 55L, 35L)

    /** 파형 진동을 지원하지 않거나 실패했을 때 대신 울릴 1회 진동 길이(ms) */
    const val READY_VIBRATION_FALLBACK_MS = 70L

    /**
     * 구간별 시각 — 모두 `SystemClock.elapsedRealtime()` 기준 절대 밀리초.
     * 0 이하는 "아직 기록하지 않음"으로 봅니다.
     */
    data class Timeline(
        /** 세션 시작(`startSession`) 시각 */
        val sessionStartElapsed: Long,
        /** 마이크 전경 서비스가 준비 완료를 알린 시각 */
        val micServiceReadyElapsed: Long = 0L,
        /** `applyBluetoothMicRouting()` 이 끝난 시각 */
        val btRouteDoneElapsed: Long = 0L,
        /** `rec.startListening(...)` 호출이 돌아온 직후 시각 */
        val startListeningElapsed: Long = 0L,
        /** `onReadyForSpeech()` 가 도착한 시각 */
        val onReadyForSpeechElapsed: Long = 0L
    )

    /**
     * 1.2.20: `onReadyForSpeech()` 진동을 지금 울릴지.
     *
     * 같은 세션에서 이미 울렸으면(`alreadyVibrated`) 다시 울리지 않고,
     * 상시 듣기 자동 재시작(`alwaysOn && isRestart`) 중에는 매 사이클 울리지 않습니다
     * (시작 피드백과 같은 기준 [VoiceAlwaysPolicy.shouldShowSessionStartFeedback]).
     */
    fun shouldVibrateOnReady(
        alwaysOn: Boolean,
        isRestart: Boolean,
        alreadyVibrated: Boolean
    ): Boolean = !alreadyVibrated && VoiceAlwaysPolicy.shouldShowSessionStartFeedback(alwaysOn, isRestart)

    /**
     * 1.2.20: 구간별 시간을 진단 한 줄로 만듭니다.
     *
     * 예: `마이크 열림 3420ms (서비스 210 · BT 340 · 인식기 2870)`
     *  - 서비스: 세션 시작 → 마이크 서비스 준비 완료
     *  - BT: 마이크 서비스 준비 완료 → 헤드셋 라우팅 완료·`startListening()` 호출 시점
     *    (`startListening` 시각이 없으면 `applyBluetoothMicRouting()` 완료 시각을 경계로 씀)
     *  - 인식기: `startListening()` 호출 → `onReadyForSpeech()` 도착
     *
     * 기록되지 않았거나(0 이하) 순서가 뒤집힌 값은 음수 없이 `-` 또는 `0`으로 표시합니다.
     * 머리말의 합계(`마이크 열림 Nms`)도 음수가 되지 않습니다.
     */
    fun format(timeline: Timeline): String {
        val start = timeline.sessionStartElapsed
        val micOffset = offsetFrom(start, timeline.micServiceReadyElapsed)
        val listenOffset = offsetFrom(start, timeline.startListeningElapsed)
        val btDoneOffset = offsetFrom(start, timeline.btRouteDoneElapsed)
        val readyOffset = offsetFrom(start, timeline.onReadyForSpeechElapsed)

        val total = readyOffset?.let { "${it}ms" } ?: "-"
        val service = micOffset?.let { "$it" } ?: "-"

        // BT 구간의 끝 = startListening 호출 시각(있으면), 없으면 라우팅 완료 시각.
        val boundary = listenOffset ?: btDoneOffset
        val bt = if (boundary != null) {
            val from = micOffset ?: 0L
            "${(boundary - from).coerceAtLeast(0L)}"
        } else {
            "-"
        }

        val recognizer = if (readyOffset != null) {
            val from = listenOffset ?: btDoneOffset ?: micOffset ?: 0L
            "${(readyOffset - from).coerceAtLeast(0L)}"
        } else {
            "-"
        }

        return "$READY_PREFIX $total (서비스 $service · BT $bt · 인식기 $recognizer)"
    }

    /** 절대 시각이 세션 시작 이후 몇 ms 인지. 세션 시작·시각이 없거나 0 이하면 null. 시작보다 앞서면 0. */
    private fun offsetFrom(start: Long, at: Long): Long? {
        if (start <= 0L || at <= 0L) return null
        return (at - start).coerceAtLeast(0L)
    }
}
