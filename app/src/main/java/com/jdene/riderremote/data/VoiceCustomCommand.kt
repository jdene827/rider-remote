package com.jdene.riderremote.data

import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt

/**
 * 1.2.14: 보이스 터치 사용자 커스텀 명령 — 호출 단어(phrase) → 정해진 좌표 탭 / 좌표 스와이프.
 *
 * 좌표는 화면 크기가 달라도 그대로 쓸 수 있도록 **0~1000 천분율(per-mille)** 로 저장합니다.
 * (1000 = 화면 가로/세로 끝). 실행할 때 [android.view.WindowManager] 기준 화면 픽셀 크기
 * (`DisplayGeometry.sizeOf`)를 곱해 실제 픽셀 좌표로 바꿉니다.
 *
 *  - `(500, 720)` = 가로 50%, 세로 72%
 *  - `(500, 280)` = 가로 50%, 세로 28%
 *
 * 저장은 [MacroStore] SharedPreferences JSON 안에서만 합니다(외부 전송 없음).
 */
enum class VoiceCommandKind(val storageValue: String) {
    TAP("TAP"),
    SWIPE("SWIPE");

    companion object {
        fun fromStorage(raw: String?): VoiceCommandKind? {
            val value = raw?.trim()?.uppercase() ?: return null
            return entries.firstOrNull { it.storageValue == value }
        }
    }
}

data class VoiceCustomCommand(
    val id: String,
    val phrase: String,
    val kind: VoiceCommandKind,
    /** 시작 좌표(탭이면 누를 곳) — 0~1000 천분율 */
    val start: ScreenPoint,
    /** 스와이프 도착 좌표 — 0~1000 천분율 (TAP 이면 start 와 같게 둡니다) */
    val end: ScreenPoint,
    val enabled: Boolean = true,
    /**
     * 1.2.14 v6: 저장 당시 화면 너비(px). 0 이하면 화면 크기를 기록하지 않은 예전 저장분입니다.
     * 1.2.14 v7부터는 이 값이 비어 있는 예전 좌표를 자동 실행하지 않고 다시 저장하도록 안내합니다
     * ([VoiceMatchPolicy.checkCustomCommandScreen] · `CustomScreenCheck.LEGACY_UNSPECIFIED`).
     */
    val screenWidth: Int = 0,
    /** 1.2.14 v6: 저장 당시 화면 높이(px). 0 이하면 예전 저장분(1.2.14 v7부터 실행 거부). */
    val screenHeight: Int = 0
) {
    /** 매칭에 쓰는 정규화 문장 — [VoiceMatchPolicy.normalize] 와 같은 규칙(공백·문장부호 제거, 소문자). */
    val normalizedPhrase: String get() = VoiceMatchPolicy.normalize(phrase)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("phrase", phrase)
        put("kind", kind.storageValue)
        put("startX", start.x.toDouble())
        put("startY", start.y.toDouble())
        put("endX", end.x.toDouble())
        put("endY", end.y.toDouble())
        put("enabled", enabled)
        put("screenWidth", screenWidth)
        put("screenHeight", screenHeight)
    }

    companion object {
        const val DEFAULT_TAP_X = 500f
        const val DEFAULT_TAP_Y = 500f
        const val DEFAULT_SWIPE_START_X = 500f
        const val DEFAULT_SWIPE_START_Y = 720f
        const val DEFAULT_SWIPE_END_X = 500f
        const val DEFAULT_SWIPE_END_Y = 280f

        /** 새 명령을 만들 때의 기본값. 화면에서는 사용자가 조준점으로 찍거나 숫자로 고칩니다. */
        fun newTemplate(kind: VoiceCommandKind = VoiceCommandKind.TAP): VoiceCustomCommand =
            if (kind == VoiceCommandKind.SWIPE) {
                VoiceCustomCommand(
                    id = UUID.randomUUID().toString(),
                    phrase = "",
                    kind = kind,
                    start = ScreenPoint(DEFAULT_SWIPE_START_X, DEFAULT_SWIPE_START_Y),
                    end = ScreenPoint(DEFAULT_SWIPE_END_X, DEFAULT_SWIPE_END_Y)
                )
            } else {
                VoiceCustomCommand(
                    id = UUID.randomUUID().toString(),
                    phrase = "",
                    kind = kind,
                    start = ScreenPoint(DEFAULT_TAP_X, DEFAULT_TAP_Y),
                    end = ScreenPoint(DEFAULT_TAP_X, DEFAULT_TAP_Y)
                )
            }

        fun fromJson(json: JSONObject): VoiceCustomCommand? {
            val phrase = json.optString("phrase").trim()
            if (phrase.isEmpty()) return null
            val id = json.optString("id").trim().ifEmpty { UUID.randomUUID().toString() }
            val kind = VoiceCommandKind.fromStorage(json.optString("kind")) ?: VoiceCommandKind.TAP
            val start = ScreenPoint(
                clampPerMille(json.optDouble("startX", DEFAULT_TAP_X.toDouble()).toFloat()),
                clampPerMille(json.optDouble("startY", DEFAULT_TAP_Y.toDouble()).toFloat())
            )
            val end = ScreenPoint(
                clampPerMille(json.optDouble("endX", start.x.toDouble()).toFloat()),
                clampPerMille(json.optDouble("endY", start.y.toDouble()).toFloat())
            )
            return VoiceCustomCommand(
                id = id,
                phrase = phrase,
                kind = kind,
                start = start,
                end = end,
                enabled = json.optBoolean("enabled", true),
                // 1.2.14 v6: 예전 저장분에는 이 값이 없어 0으로 읽히며, v7부터는 다시 저장하도록 안내합니다.
                screenWidth = json.optInt("screenWidth", 0).coerceAtLeast(0),
                screenHeight = json.optInt("screenHeight", 0).coerceAtLeast(0)
            )
        }
    }
}

/** 0~1000 천분율로 자릅니다. NaN 은 0. */
fun clampPerMille(value: Float): Float =
    if (value.isNaN()) 0f else value.coerceIn(0f, 1000f)

/** 천분율 좌표 → 화면 픽셀 좌표 (화면 밖을 넘지 않게 0 ~ 크기-1 로 자름). */
fun ScreenPoint.perMilleToPx(screenWidth: Float, screenHeight: Float): ScreenPoint {
    if (screenWidth <= 0f || screenHeight <= 0f) return ScreenPoint(0f, 0f)
    return ScreenPoint(
        (x.coerceIn(0f, 1000f) / 1000f * screenWidth)
            .coerceIn(0f, (screenWidth - 1f).coerceAtLeast(0f)),
        (y.coerceIn(0f, 1000f) / 1000f * screenHeight)
            .coerceIn(0f, (screenHeight - 1f).coerceAtLeast(0f))
    )
}

/** 화면 픽셀 좌표 → 천분율 좌표(0~1000 반올림). */
fun ScreenPoint.pxToPerMille(screenWidth: Float, screenHeight: Float): ScreenPoint {
    if (screenWidth <= 0f || screenHeight <= 0f) return ScreenPoint(0f, 0f)
    return ScreenPoint(
        (x / screenWidth * 1000f).roundToInt().coerceIn(0, 1000).toFloat(),
        (y / screenHeight * 1000f).roundToInt().coerceIn(0, 1000).toFloat()
    )
}
