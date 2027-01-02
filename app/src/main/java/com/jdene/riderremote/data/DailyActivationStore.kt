package com.jdene.riderremote.data

import android.content.Context
import android.content.SharedPreferences

/**
 * [1.2.26] 하루 1회 앱 접속 시각을 저장하고 활성화 상태를 관리하는 스토어.
 */
object DailyActivationStore {
    private const val PREFS_NAME = "daily_activation_prefs"
    private const val KEY_LAST_OPENED_AT = "last_opened_at_millis"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 앱이 열릴 때 호출하여 마지막 접속 시각을 현재 시각으로 갱신합니다. */
    fun recordAppOpened(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_OPENED_AT, nowMs).apply()
    }

    /** 마지막으로 앱을 연 시각(ms). 없으면 0L. */
    fun lastOpenedAt(context: Context): Long =
        prefs(context).getLong(KEY_LAST_OPENED_AT, 0L)

    /** 지금 기능이 활성화 상태인지 (24시간 이내) */
    fun isActive(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        DailyActivationPolicy.isActive(lastOpenedAt(context), nowMs)

    /** 남은 밀리초 */
    fun remainingMillis(context: Context, nowMs: Long = System.currentTimeMillis()): Long =
        DailyActivationPolicy.remainingMillis(lastOpenedAt(context), nowMs)
}