package com.jdene.riderremote.data

/**
 * 1.2.14 v8: 음성인식 시작 "띠링" 비프음을 줄이기 위한 **순수 판정 규칙**.
 *
 * 안드로이드 `SpeechRecognizer` 에는 비프음을 끄는 공식 옵션이 없습니다. 비프음이
 * `AudioManager.STREAM_SYSTEM` 으로 울리는 기기에서만, 인식 세션 시작 직전 ~ `onReadyForSpeech`
 * 직후의 아주 짧은 구간 동안 `STREAM_SYSTEM` 하나만 음소거했다가 **반드시 원래 상태로** 되돌립니다.
 *
 * 절대 건드리면 안 되는 스트림 (배달 콜 알림 보호 — 라이더 안전):
 *  - `STREAM_NOTIFICATION` (배달 콜 알림음)
 *  - `STREAM_RING` (벨소리)
 *  - `STREAM_ALARM` (알람)
 *  - `STREAM_MUSIC` (음악 — 기존 오디오 포커스 덕킹만 유지)
 *
 * Android 상수는 `AudioManager` 에서 오지만 JVM 단위 테스트를 위해 정수 값으로 다룹니다.
 */
object VoiceBeepMutePolicy {

    /** `AudioManager.STREAM_SYSTEM` */
    const val STREAM_SYSTEM = 1

    /** 절대 음소거 금지 스트림: RING(2) · MUSIC(3) · ALARM(4) · NOTIFICATION(5) */
    val PROTECTED_STREAMS: Set<Int> = setOf(2, 3, 4, 5)

    /** 음소거를 시도해도 되는 유일한 스트림인지 (STREAM_SYSTEM 하나뿐) */
    fun isAllowedStream(streamType: Int): Boolean =
        streamType == STREAM_SYSTEM && streamType !in PROTECTED_STREAMS

    /**
     * 지금 이 스트림을 잠시 음소거할지.
     * STREAM_SYSTEM 이고, 사용자가 이미 음소거(무음)해 둔 상태가 아닐 때만 true 입니다.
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
