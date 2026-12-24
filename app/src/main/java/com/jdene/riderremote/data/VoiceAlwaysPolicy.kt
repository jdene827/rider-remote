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

    /**
     * 정상 종료(무음·일치 없음·실행 완료) 뒤 다음 세션까지 쉬는 시간.
     * 1.2.14 v8: 600 → 1200ms — 자동 재시작이 너무 잦아 "띠링" 비프음과 배터리 소모가 커지지 않게 늘렸습니다.
     */
    const val RESTART_DELAY_MS = 1200L

    /** 연속 오류 1회마다 더 쉬는 시간 */
    const val ERROR_BACKOFF_STEP_MS = 400L

    /** 연속 오류가 이어져도 이보다 오래 쉬지는 않습니다. */
    const val MAX_BACKOFF_MS = 2400L

    /** 오류 횟수 상한 — 아주 오래 오류가 이어져도 계산이 넘치지 않게 합니다. */
    const val MAX_ERROR_COUNT = 8

    /** 상시 듣기 중 반복되는 무음 종료 로그를 남길 주기 — 첫 번째와 이후 이 횟수마다 한 번만 남깁니다. */
    const val SILENT_ALWAYS_LOG_EVERY = 10

    /** SpeechRecognizer 코드 중 "말이 없었음/알아듣지 못함" — 오류 루프로 세지 않는 정상 무음 종료 */
    const val SPEECH_TIMEOUT_CODE = 6
    const val NO_MATCH_CODE = 7

    /** 다음 세션까지 기다릴 시간(ms). 연속 오류가 있으면 1,600 → 2,000 → 2,400ms 로 늘어납니다. */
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

    /**
     * 1.2.14 v16: 상시 듣기 중 **무음 종료**(`ERROR_NO_MATCH`·`ERROR_SPEECH_TIMEOUT`)인지 봅니다.
     *
     * 이 경우는 최근 기록에 `publishMiss` 를 남기지 않고 [VoiceTelemetry.publishSilentAlways] 로
     * 같은 note 를 연속 합칩니다(`무음 종료 x3`). 상시 듣기가 아닐 때의 무음 종료는 그대로
     * `인식 실패` 로 남깁니다.
     */
    fun isSilentAlwaysError(alwaysOn: Boolean, errorCode: Int): Boolean =
        alwaysOn && !countsAsError(errorCode)

    /** 1.2.14 v16: 이 인식기 오류를 세션 종료 리스너(`onFinished` → `publishMiss`)로 알릴지. */
    fun shouldNotifyMiss(alwaysOn: Boolean, errorCode: Int): Boolean =
        !isSilentAlwaysError(alwaysOn, errorCode)

    /**
     * 1.2.14 v8: 세션 시작 때 `듣는 중` 알약·진동 같은 시작 피드백을 띄울지 봅니다.
     *
     * 상시 듣기의 **자동 재시작**(`alwaysOn && isRestart`)에서는 화면 위 알약·진동·토스트를
     * 절대 띄우지 않습니다. 최초 ON(`isRestart == false`)과 일반 듣기(VOICE 버튼)만 띄웁니다.
     */
    fun shouldShowSessionStartFeedback(alwaysOn: Boolean, isRestart: Boolean): Boolean =
        !(alwaysOn && isRestart)

    /**
     * 1.2.14 v8: 상시 듣기 중 조용히 반복되는 무음 종료(`ERROR_SPEECH_TIMEOUT`/`ERROR_NO_MATCH`)
     * 로그를 지금 남길지 봅니다. 첫 번째와 [SILENT_ALWAYS_LOG_EVERY]회마다만 남겨 로그 도배를 막습니다.
     * 실제 오류(권한·네트워크 등)는 그대로 매번 남깁니다.
     */
    fun shouldLogSilentAlwaysCycle(silentCycles: Int): Boolean {
        val n = silentCycles.coerceAtLeast(0)
        if (n <= 1) return true
        return n % SILENT_ALWAYS_LOG_EVERY == 0
    }
}
