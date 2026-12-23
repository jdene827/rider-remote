package com.jdene.riderremote.data

import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 1.2.14 v9: 기본 내장 스와이프 4종(`위로`·`아래로`·`왼쪽`·`오른쪽`)의 좌표를 사용자가 바꿔 저장한 값.
 *
 * - 좌표는 커스텀 음성 명령과 같은 **0~1000 천분율(per-mille)** 입니다.
 *   (`(500, 720)` = 가로 50%, 세로 72%)
 * - 저장된 오버라이드가 없으면 기존 기본값(세로 72%↔28%, 가로 72%↔28%)을 그대로 씁니다.
 * - `전역 동작`(뒤로·홈·최근 앱·알림창)은 스와이프가 아니므로 오버라이드 대상이 아닙니다.
 * - 저장은 [MacroStore] SharedPreferences JSON 안에서만 합니다(외부 전송 없음).
 */
data class VoiceBuiltinSwipeOverride(
    val action: VoiceMatchPolicy.VoiceBuiltin,
    /** 시작 좌표 — 0~1000 천분율 */
    val start: ScreenPoint,
    /** 도착 좌표 — 0~1000 천분율 */
    val end: ScreenPoint,
    /** 좌표를 저장할 때의 화면 크기(px). 0 이면 기록 안 함. */
    val screenWidth: Int = 0,
    val screenHeight: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("action", action.name)
        put("startX", start.x.toDouble())
        put("startY", start.y.toDouble())
        put("endX", end.x.toDouble())
        put("endY", end.y.toDouble())
        put("screenWidth", screenWidth)
        put("screenHeight", screenHeight)
    }

    companion object {
        /** 좌표를 바꿀 수 있는 내장 스와이프 동작(순서 고정: 위로 → 아래로 → 왼쪽 → 오른쪽). */
        val OVERRIDABLE_ACTIONS: List<VoiceMatchPolicy.VoiceBuiltin> = listOf(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT,
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT
        )

        fun isOverridable(action: VoiceMatchPolicy.VoiceBuiltin): Boolean =
            action in OVERRIDABLE_ACTIONS

        private fun perMille(ratio: Float): Float = (ratio * 1000f).roundToInt().coerceIn(0, 1000).toFloat()

        private val VERTICAL_START_Y = perMille(VoiceMatchPolicy.BUILTIN_SCROLL_START_Y)
        private val VERTICAL_END_Y = perMille(VoiceMatchPolicy.BUILTIN_SCROLL_END_Y)
        private val SIDEWAYS_START_X = perMille(VoiceMatchPolicy.BUILTIN_SIDEWAYS_START_X)
        private val SIDEWAYS_END_X = perMille(VoiceMatchPolicy.BUILTIN_SIDEWAYS_END_X)
        private const val CENTER = 500f

        /** 그 방향의 기본 시작 좌표(천분율). 전역 동작이면 null. */
        fun defaultStart(action: VoiceMatchPolicy.VoiceBuiltin): ScreenPoint? = when (action) {
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP -> ScreenPoint(CENTER, VERTICAL_START_Y)
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN -> ScreenPoint(CENTER, VERTICAL_END_Y)
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT -> ScreenPoint(SIDEWAYS_START_X, CENTER)
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT -> ScreenPoint(SIDEWAYS_END_X, CENTER)
            else -> null
        }

        /** 그 방향의 기본 도착 좌표(천분율). 전역 동작이면 null. */
        fun defaultEnd(action: VoiceMatchPolicy.VoiceBuiltin): ScreenPoint? = when (action) {
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP -> ScreenPoint(CENTER, VERTICAL_END_Y)
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN -> ScreenPoint(CENTER, VERTICAL_START_Y)
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT -> ScreenPoint(SIDEWAYS_END_X, CENTER)
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT -> ScreenPoint(SIDEWAYS_START_X, CENTER)
            else -> null
        }

        /** 편집기를 열 때 기본값으로 채워 넣을 오버라이드 초안(저장 전). 전역 동작이면 null. */
        fun defaultDraft(action: VoiceMatchPolicy.VoiceBuiltin): VoiceBuiltinSwipeOverride? {
            val s = defaultStart(action) ?: return null
            val e = defaultEnd(action) ?: return null
            return VoiceBuiltinSwipeOverride(action, s, e)
        }

        fun fromJson(json: JSONObject): VoiceBuiltinSwipeOverride? {
            val rawAction = json.optString("action").trim()
            val action = runCatching { VoiceMatchPolicy.VoiceBuiltin.valueOf(rawAction) }.getOrNull()
                ?: return null
            if (!isOverridable(action)) return null
            val sxRaw = json.optDouble("startX", Double.NaN)
            val syRaw = json.optDouble("startY", Double.NaN)
            val exRaw = json.optDouble("endX", Double.NaN)
            val eyRaw = json.optDouble("endY", Double.NaN)
            if (sxRaw.isNaN() || syRaw.isNaN() || exRaw.isNaN() || eyRaw.isNaN()) return null
            val start = ScreenPoint(clampPerMille(sxRaw.toFloat()), clampPerMille(syRaw.toFloat()))
            val end = ScreenPoint(clampPerMille(exRaw.toFloat()), clampPerMille(eyRaw.toFloat()))
            if (kotlin.math.abs(end.x - start.x) < 1f && kotlin.math.abs(end.y - start.y) < 1f) return null
            return VoiceBuiltinSwipeOverride(
                action = action,
                start = start,
                end = end,
                screenWidth = json.optInt("screenWidth", 0).coerceAtLeast(0),
                screenHeight = json.optInt("screenHeight", 0).coerceAtLeast(0)
            )
        }
    }
}

/** 이 동작의 오버라이드(마지막 저장분 우선). 없으면 null → 기본 좌표를 씁니다. */
fun List<VoiceBuiltinSwipeOverride>.overrideFor(
    action: VoiceMatchPolicy.VoiceBuiltin
): VoiceBuiltinSwipeOverride? = lastOrNull { it.action == action }

/** 같은 동작의 기존 오버라이드를 새 값으로 바꿔 끼운 목록. */
fun List<VoiceBuiltinSwipeOverride>.upsertOverride(
    override: VoiceBuiltinSwipeOverride
): List<VoiceBuiltinSwipeOverride> =
    filterNot { it.action == override.action } + override

/** 이 동작의 오버라이드를 지워 기본값으로 되돌린 목록. */
fun List<VoiceBuiltinSwipeOverride>.removeOverride(
    action: VoiceMatchPolicy.VoiceBuiltin
): List<VoiceBuiltinSwipeOverride> = filterNot { it.action == action }
