package com.jdene.riderremote.data

/**
 * 1.2.14: 보이스 터치 `상시 듣기(계속 듣기)` 루프의 **순수 판정 규칙**.
 *
 * 상시 듣기는 인식 세션이 끝날 때마다(무음 시간 초과·일치 없음·오류·실행 완료 포함)
 * 짧은 간격을 두고 다시 듣습니다. 연속으로 오류가 나면 간격을 늘려 과도한 재시작 루프를 막습니다.
 *
 * Android API 를 쓰지 않아 JVM 단위 테스트로 확인합니다.
 * (실제 타이머·서비스 재시작은 `VoiceTouchController` 가 맡습니다.)
 */
object VoiceAlwaysPolicy {

    /** 정상 종료(무음·일치 없음·실행 완료) 뒤 다음 세션까지 쉬는 시간 */
    const val RESTART_DELAY_MS = 600L

    /** 연속 오류 1회마다 더 쉬는 시간 */
    const val ERROR_BACKOFF_STEP_MS = 500L

    /** 연속 오류가 이어져도 이보다 오래 쉬지는 않습니다. */
    const val MAX_BACKOFF_MS = 2000L

    /** 오류 횟수 상한 — 아주 오래 오류가 이어져도 계산이 넘치지 않게 합니다. */
    const val MAX_ERROR_COUNT = 8

    /** SpeechRecognizer 코드 중 "말이 없었음/알아듣지 못함" — 오류 루프로 세지 않는 정상 무음 종료 */
    const val SPEECH_TIMEOUT_CODE = 6
    const val NO_MATCH_CODE = 7

    /** 다음 세션까지 기다릴 시간(ms). 연속 오류가 있으면 1,100 → 1,600 → 2,000ms 로 늘어납니다. */
    fun restartDelayMs(consecutiveErrors: Int): Long {
        val errors = consecutiveErrors.coerceAtLeast(0)
        if (errors == 0) return RESTART_DELAY_MS
        return (RESTART_DELAY_MS + ERROR_BACKOFF_STEP_MS * errors).coerceAtMost(MAX_BACKOFF_MS)
    }

    /** 연속 오류 횟수를 하나 늘립니다(상한 [MAX_ERROR_COUNT]). */
    fun nextErrorCount(previous: Int): Int =
        (previous.coerceAtLeast(0) + 1).coerceAtMost(MAX_ERROR_COUNT)

    /**
     * 인식기 오류 코드가 "반복 오류"로 셀 오류인지.
     * 무음 시간 초과(6)·일치 없음(7)은 말하지 않았을 때 흔히 나오는 정상 종료라 세지 않습니다.
     */
    fun countsAsError(errorCode: Int): Boolean =
        errorCode != SPEECH_TIMEOUT_CODE && errorCode != NO_MATCH_CODE
}
