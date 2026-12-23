package com.jdene.riderremote.data

/**
 * 1.2.14 v8 → v10: 음성인식 시작 "띠링" 비프음을 줄이기 위한 **순수 판정 규칙**.
 *
 * 안드로이드 `SpeechRecognizer` 에는 비프음을 끄는 공식 옵션이 없습니다. 기기에 따라 비프음이
 * `AudioManager.STREAM_SYSTEM` 또는 `AudioManager.STREAM_NOTIFICATION` 으로 울리므로,
 * 인식 세션 시작 직전 ~ `onReadyForSpeech` 직후의 아주 짧은 구간 동안 이 **두 스트림만**
 * 사용자가 원래 음소거해 두지 않았을 때 음소거했다가 **반드시 원래 상태로** 되돌립니다.
 *
 * 1.2.14 v10: 제이든 님 요청(`"소리는 그냥 꺼버려"` · `"온오프도 필요없어"`)으로 별도 스위치 없이
 * 항상 자동으로 동작하며, `STREAM_NOTIFICATION` 도 음소거 허용 스트림에 포함합니다.
 *
 * 1.2.14 v11: v10 은 `onReadyForSpeech` + 350ms 뒤에 풀어서 **시작** 비프음만 덮었고
 * **종료** 비프음(`onEndOfSpeech` · `onError` · `onResults` · `stopListening` · `cancel`)은
 * 다시 들렸습니다(`#38368` `"보이스 켤때는 소리안나는데 꺼질땐 소리남"`). 이제는
 *  - 세션이 진행 중(듣는 중 ~ 종료)일 때는 음소거를 **계속 유지**하고,
 *  - 종료 이벤트마다 **[END_HOLD_MS] (450ms)** 뒤에 원복을 예약하며,
 *  - 어떤 이유로 원복 예약을 놓쳐도 **[MAX_MUTE_MS] (12초)** 안전 타이머가 무조건 원복합니다.
 *  - 새 `startListening` 이 들어오면 이전 원복 예약을 취소해 재시작 사이에 풀리지 않게 합니다.
 *
 * 1.2.14 v11: **오디오 포커스는 아예 요청하지 않습니다**([REQUESTS_AUDIO_FOCUS] = false).
 * 일부 음악 앱·삼성 기기는 `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` 에도 음악을 일시 정지해
 * `"보이스 키면 음악 멈춤"`(`#38368`)이 생겼습니다. `SpeechRecognizer` 는 마이크만 쓰므로
 * 포커스 없이도 음악과 동시에 재생됩니다.
 *
 * 절대 건드리면 안 되는 스트림 (배달 콜 알림 보호 — 라이더 안전):
 *  - `STREAM_RING` (벨소리)
 *  - `STREAM_MUSIC` (음악 — 오디오 포커스도 요청하지 않고 스트림도 건드리지 않음)
 *  - `STREAM_ALARM` (알람)
 *
 * Android 상수는 `AudioManager` 에서 오지만 JVM 단위 테스트를 위해 정수 값으로 다룹니다.
 */
object VoiceBeepMutePolicy {

    /** `AudioManager.STREAM_SYSTEM` */ const val STREAM_SYSTEM = 1

    /** `AudioManager.STREAM_NOTIFICATION` */ const val STREAM_NOTIFICATION = 5

    /** 1.2.14 v11: 종료 이벤트(onEndOfSpeech · onError · onResults · stopListening · cancel) 뒤
     *  종료 비프음을 덮기 위해 음소거를 더 유지하는 시간(450ms). */
    const val END_HOLD_MS = 450L

    /** 1.2.14 v11: 안전 최대치(12초) — 듣는 중(최대 10초 창)에는 음소거를 유지하되, 어떤 이유로
     *  원복 예약을 놓쳐도 이 시간 뒤에는 무조건 원복합니다. */
    const val MAX_MUTE_MS = 12_000L

    /** 1.2.14 v11: 오디오 포커스를 아예 요청하지 않습니다 — 음악 앱이 `MAY_DUCK` 에도 멈추는 문제 방지. */
    const val REQUESTS_AUDIO_FOCUS = false

    /** 절대 음소거 금지 스트림: RING(2) · MUSIC(3) · ALARM(4) */
    val PROTECTED_STREAMS: Set<Int> = setOf(2, 3, 4)

    /** 1.2.14 v10: "띠링" 비프음을 덮기 위해 잠시 음소거해도 되는 스트림 — SYSTEM + NOTIFICATION 뿐 */
    val ALLOWED_STREAMS: List<Int> = listOf(STREAM_SYSTEM, STREAM_NOTIFICATION)

    /** 1.2.14 v11: 비프음 음소거 창에서 원복을 결정하는 이벤트 종류. */
    enum class BeepEvent {
        /** 시작 준비 완료 — 세션 진행 중이므로 **복원하지 않고 유지**합니다(null). */
        READY_FOR_SPEECH,
        /** 말소리 끝 — 450ms 뒤 원복 */
        END_OF_SPEECH,
        /** 인식 오류 — 450ms 뒤 원복 */
        ERROR,
        /** 인식 결과 — 450ms 뒤 원복 */
        RESULTS,
        /** `stopListening()` 호출 — 450ms 뒤 원복 */
        STOP_LISTENING,
        /** 사용자 취소 — 450ms 뒤 원복 */
        CANCEL,
        /** 세션 정리(cleanupResources) — 450ms 뒤 원복 */
        CLEANUP
    }

    /**
     * 1.2.14 v11: 이벤트 뒤에 음소거를 얼마나 더 유지할지(ms). `null` 이면 복원 예약을 하지 않고
     * 세션이 진행되는 동안 음소거를 그대로 유지합니다.
     *
     * - `READY_FOR_SPEECH`: `null` — v10 처럼 350ms 만에 풀지 않고 듣는 동안 계속 묵음을 유지합니다.
     * - 종료 이벤트들: [END_HOLD_MS] (450ms) — 종료 비프음이 지나갈 시간을 줍니다.
     */
    fun restoreDelayMsAfter(event: BeepEvent): Long? = when (event) {
        BeepEvent.READY_FOR_SPEECH -> null
        BeepEvent.END_OF_SPEECH, BeepEvent.ERROR, BeepEvent.RESULTS,
        BeepEvent.STOP_LISTENING, BeepEvent.CANCEL, BeepEvent.CLEANUP -> END_HOLD_MS
    }

    /** 1.2.14 v11: 새 `startListening` 이 들어올 때 이전 세션의 지연 원복 예약이 있으면 취소해야 합니다. */
    fun shouldCancelPendingRestoreOnNewSession(hasPendingRestore: Boolean): Boolean = hasPendingRestore

    /** 1.2.14 v11: 안전 최대치(12초) 타이머를 걸어야 하는지 — 우리가 음소거 중인 스트림이 있을 때만. */
    fun shouldScheduleSafetyRestore(mutedStreamCount: Int): Boolean = mutedStreamCount > 0

    /** 음소거를 시도해도 되는 스트림인지 (STREAM_SYSTEM · STREAM_NOTIFICATION 만, 보호 스트림 제외) */
    fun isAllowedStream(streamType: Int): Boolean =
        streamType in ALLOWED_STREAMS && streamType !in PROTECTED_STREAMS

    /**
     * 지금 이 스트림을 잠시 음소거할지.
     * 허용 스트림이고, 사용자가 이미 음소거(무음)해 둔 상태가 아닐 때만 true 입니다.
     */
    fun shouldMute(streamType: Int, alreadyMuted: Boolean): Boolean =
        isAllowedStream(streamType) && !alreadyMuted

    /**
     * 원복할 때 음소거를 풀지.
     * 우리가 음소거했고(`mutedByUs`), 사용자가 원래 음소거해 둔 상태가 아니었을 때만 해제합니다.
     * 사용자가 직접 무음으로 해 둔 볼륨은 절대 풀지 않습니다.
     */
    fun shouldUnmute(mutedByUs: Boolean, wasMutedBefore: Boolean): Boolean =
        mutedByUs && !wasMutedBefore
}
