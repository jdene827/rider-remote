package com.jdene.riderremote.data

import android.content.Context

/**
 * 1.2.26 (#120): 앱 본체 마지막 접속 시각 저장소.
 */
object DailyActivationStore {
    private const val PREFS_NAME = "daily_activation"
    private const val KEY_LAST_OPENED_AT_MS = "last_opened_at_ms"
    private const val KEY_MANUAL_ENABLED = "manual_enabled"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun recordAppOpened(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_OPENED_AT_MS, nowMs).apply()
    }

    fun lastOpenedAtMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_OPENED_AT_MS, 0L)

    fun isManualEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MANUAL_ENABLED, true)

    fun setManualEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MANUAL_ENABLED, enabled).apply()
    }

    fun isActive(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        DailyActivationPolicy.isActive(lastOpenedAtMs(context), nowMs, isManualEnabled(context))

    fun remainingMillis(context: Context, nowMs: Long = System.currentTimeMillis()): Long =
        DailyActivationPolicy.remainingMillis(lastOpenedAtMs(context), nowMs)
}
