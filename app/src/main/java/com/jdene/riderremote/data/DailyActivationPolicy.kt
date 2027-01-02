package com.jdene.riderremote.data

/**
 * [1.2.26] 광고 없이 하루 1회 앱 접속 시 24시간 활성화 정책 (순수 로직).
 *
 * - `ACTIVATION_DURATION_MS = 24L * 60L * 60L * 1000L` (24시간)
 * - `isActive(lastOpenedAtMs, nowMs)`: `lastOpenedAtMs > 0L`이고 `nowMs >= lastOpenedAtMs`이며
 *   `(nowMs - lastOpenedAtMs) < ACTIVATION_DURATION_MS`일 때 `true` (시계 역행 방어).
 * - `remainingMillis(lastOpenedAtMs, nowMs)`: 남은 밀리초 계산.
 */
object DailyActivationPolicy {
    /** 24시간 (밀리초) */
    const val ACTIVATION_DURATION_MS = 24L * 60L * 60L * 1000L

    /**
     * 마지막으로 앱을 연 시각([lastOpenedAtMs])부터 지금([nowMs])까지 24시간 이내인지 판정.
     * 시계 역행(`nowMs < lastOpenedAtMs`)이나 미기록(`lastOpenedAtMs <= 0L`)은 안전하게 `false`.
     */
    fun isActive(lastOpenedAtMs: Long, nowMs: Long): Boolean {
        if (lastOpenedAtMs <= 0L || nowMs < lastOpenedAtMs) return false
        return (nowMs - lastOpenedAtMs) < ACTIVATION_DURATION_MS
    }

    /**
     * 활성화가 끝날 때까지 남은 밀리초 (만료되었거나 미기록이면 0L).
     */
    fun remainingMillis(lastOpenedAtMs: Long, nowMs: Long): Long {
        if (!isActive(lastOpenedAtMs, nowMs)) return 0L
        val elapsed = nowMs - lastOpenedAtMs
        return (ACTIVATION_DURATION_MS - elapsed).coerceAtLeast(0L)
    }
}