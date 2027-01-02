package com.jdene.riderremote.data

/**
 * 1.2.26 (#120): 광고 시청 없이 하루에 한 번 앱 본체를 열면 24시간 동안 기능이 활성화되는 순수 정책.
 *
 * - 미기록(`lastOpenedAtMs <= 0L`) → 비활성
 * - 시계 역행(`nowMs < lastOpenedAtMs`) → 비활성
 * - `0 <= nowMs - lastOpenedAtMs < 24h` → 활성
 */
object DailyActivationPolicy {
    const val ACTIVATION_DURATION_MS: Long = 24L * 60L * 60L * 1000L

    fun isActive(lastOpenedAtMs: Long, nowMs: Long, manualEnabled: Boolean = true): Boolean {
        if (!manualEnabled) return false
        if (lastOpenedAtMs <= 0L) return false
        val elapsed = nowMs - lastOpenedAtMs
        return elapsed in 0L until ACTIVATION_DURATION_MS
    }

    fun remainingMillis(lastOpenedAtMs: Long, nowMs: Long): Long {
        if (!isActive(lastOpenedAtMs, nowMs)) return 0L
        return (ACTIVATION_DURATION_MS - (nowMs - lastOpenedAtMs)).coerceAtLeast(0L)
    }

    fun remainingHours(lastOpenedAtMs: Long, nowMs: Long): Int {
        val rem = remainingMillis(lastOpenedAtMs, nowMs)
        return (rem / (60L * 60L * 1000L)).toInt()
    }

    fun remainingMinutes(lastOpenedAtMs: Long, nowMs: Long): Int {
        val rem = remainingMillis(lastOpenedAtMs, nowMs)
        return ((rem % (60L * 60L * 1000L)) / (60L * 1000L)).toInt()
    }
}
