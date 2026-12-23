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
 * 절대 건드리면 안 되는 스트림 (배달 콜 알림 보호 — 라이더 안전):
 *  - `STREAM_RING` (벨소리)
 *  - `STREAM_MUSIC` (음악 — 기존 오디오 포커스 덕킹만 유지)
 *  - `STREAM_ALARM` (알람)
 *
 * Android 상수는 `AudioManager` 에서 오지만 JVM 단위 테스트를 위해 정수 값으로 다룹니다.
 */
object VoiceBeepMutePolicy {

    /** `AudioManager.STREAM_SYSTEM` */ const val STREAM_SYSTEM = 1

    /** `AudioManager.STREAM_NOTIFICATION` */ const val STREAM_NOTIFICATION = 5

    /** 절대 음소거 금지 스트림: RING(2) · MUSIC(3) · ALARM(4) */
    val PROTECTED_STREAMS: Set<Int> = setOf(2, 3, 4)

    /** 1.2.14 v10: "띠링" 비프음을 덮기 위해 잠시 음소거해도 되는 스트림 — SYSTEM + NOTIFICATION 뿐 */
    val ALLOWED_STREAMS: List<Int> = listOf(STREAM_SYSTEM, STREAM_NOTIFICATION)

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
