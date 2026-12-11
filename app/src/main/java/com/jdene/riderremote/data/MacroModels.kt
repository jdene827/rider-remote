package com.jdene.riderremote.data

import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

/** 리모콘 버튼 하나에 대응하는 안드로이드 키 코드와 표시 이름 */
data class TriggerButton(val keyCode: Int, val label: String) {
    companion object {
        val MEDIA_PLAY = TriggerButton(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "재생/일시정지")
        val MEDIA_NEXT = TriggerButton(KeyEvent.KEYCODE_MEDIA_NEXT, "다음")
        val MEDIA_PREVIOUS = TriggerButton(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "이전")
        val VOLUME_UP = TriggerButton(KeyEvent.KEYCODE_VOLUME_UP, "볼륨 업")
        val VOLUME_DOWN = TriggerButton(KeyEvent.KEYCODE_VOLUME_DOWN, "볼륨 다운")

        val presets: List<TriggerButton> = listOf(
            MEDIA_PLAY,
            MEDIA_NEXT,
            MEDIA_PREVIOUS,
            VOLUME_UP,
            VOLUME_DOWN
        )

        fun of(keyCode: Int): TriggerButton =
            fromKeyCode(keyCode) ?: TriggerButton(keyCode, keyCodeName(keyCode))

        fun fromKeyCode(keyCode: Int): TriggerButton? =
            presets.firstOrNull { it.keyCode == keyCode }

        fun labelFor(keyCode: Int): String =
            fromKeyCode(keyCode)?.label ?: keyCodeName(keyCode)

        fun keyCodeName(keyCode: Int): String =
            KeyEvent.keyCodeToString(keyCode)

        fun fromLegacyName(name: String): TriggerButton? = when (name) {
            "MEDIA_PLAY" -> MEDIA_PLAY
            "MEDIA_NEXT" -> MEDIA_NEXT
            "MEDIA_PREVIOUS" -> MEDIA_PREVIOUS
            "VOLUME_UP" -> VOLUME_UP
            "VOLUME_DOWN" -> VOLUME_DOWN
            else -> null
        }
    }
}

/** 같은 버튼을 어떻게 눌렀는지 */
enum class PressType(val label: String) {
    SINGLE("한 번"),
    DOUBLE("두 번"),

    /** 0.2.7: 두 번 대신 쓰는 세 번 누르기 */
    TRIPLE("세 번"),
    LONG("길게")
}

/** 매크로가 하는 동작 */
enum class ActionType(val label: String) {
    TAP("탭"),
    SWIPE("스와이프"),
    AUTO_TEXT("화면 버튼 자동"),

    /** 저장해 둔 앱(배민커넥트·티맵 등)을 바로 화면에 띄웁니다. */
    LAUNCH_APP("앱 켜기"),

    /**
     * 안드로이드 시스템 뒤로가기. 좌표를 쓰지 않고 어느 앱에서든 동작합니다.
     * (배달앱의 안내·팝업 닫기, 화면 되돌리기에 씁니다)
     */
    BACK("뒤로가기")
}

/** 화면 좌표(픽셀). 배달앱 화면을 캡처하지 않고 조준점으로 찍은 값입니다. */
data class ScreenPoint(val x: Float, val y: Float)

/**
 * 리모콘 버튼 → 매크로 한 건.
 *
 * @param targetPackage null 이면 모든 앱에서 동작, 값이 있으면 그 앱이 화면 앞에 있을 때만 동작
 */
data class MacroBinding(
    val id: String,
    val button: TriggerButton,
    val pressType: PressType,
    val targetPackage: String?,
    val targetLabel: String?,
    val actionType: ActionType,
    val start: ScreenPoint,
    val end: ScreenPoint,
    val durationMs: Int = 60,
    val enabled: Boolean = true,
    val keywords: List<String> = emptyList(),
    val fallbackToCoordinate: Boolean = true,
    /** 배달 동작 프리셋(수락·거절·배차받기 등)으로 만든 매크로면 그 이름 */
    val preset: String? = null,
    /** LAUNCH_APP에서 실행할 앱의 패키지 이름 */
    val launchPackage: String? = null,
    /** LAUNCH_APP에서 실행할 앱의 표시 이름 (화면 표시용) */
    val launchLabel: String? = null
) {
    /** 화면에 보여 줄 '앱 켜기' 대상 이름 (없으면 패키지 이름, 그것도 없으면 안내 문구) */
    val launchDisplayName: String
        get() = launchLabel?.takeIf { it.isNotBlank() }
            ?: launchPackage?.takeIf { it.isNotBlank() }
            ?: "앱 미지정"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("keyCode", button.keyCode)
        put("buttonLabel", button.label)
        put("pressType", pressType.name)
        put("targetPackage", targetPackage ?: JSONObject.NULL)
        put("targetLabel", targetLabel ?: JSONObject.NULL)
        put("actionType", actionType.name)
        put("startX", start.x.toDouble())
        put("startY", start.y.toDouble())
        put("endX", end.x.toDouble())
        put("endY", end.y.toDouble())
        put("durationMs", durationMs)
        put("enabled", enabled)
        put("keywords", JSONArray(keywords))
        put("fallbackToCoordinate", fallbackToCoordinate)
        put("preset", preset ?: JSONObject.NULL)
        put("launchPackage", launchPackage ?: JSONObject.NULL)
        put("launchLabel", launchLabel ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(json: JSONObject): MacroBinding {
            val button = if (json.has("keyCode")) {
                val code = json.optInt("keyCode", TriggerButton.MEDIA_PLAY.keyCode)
                val label = json.optString("buttonLabel")
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?: TriggerButton.labelFor(code)
                TriggerButton(code, label)
            } else {
                TriggerButton.fromLegacyName(json.optString("button"))
                    ?: TriggerButton.MEDIA_PLAY
            }

            val keywordsArray = json.optJSONArray("keywords")
            val keywords = if (keywordsArray != null) {
                (0 until keywordsArray.length()).mapNotNull { index ->
                    keywordsArray.optString(index).trim().takeIf { it.isNotEmpty() }
                }
            } else {
                emptyList()
            }

            return MacroBinding(
                id = json.optString("id"),
                button = button,
                pressType = runCatching { PressType.valueOf(json.optString("pressType")) }
                    .getOrDefault(PressType.SINGLE),
                targetPackage = json.optString("targetPackage")
                    .takeIf { it.isNotBlank() && it != "null" },
                targetLabel = json.optString("targetLabel")
                    .takeIf { it.isNotBlank() && it != "null" },
                actionType = runCatching { ActionType.valueOf(json.optString("actionType")) }
                    .getOrDefault(ActionType.TAP),
                start = ScreenPoint(
                    json.optDouble("startX", 0.0).toFloat(),
                    json.optDouble("startY", 0.0).toFloat()
                ),
                end = ScreenPoint(
                    json.optDouble("endX", 0.0).toFloat(),
                    json.optDouble("endY", 0.0).toFloat()
                ),
                durationMs = json.optInt("durationMs", 60),
                enabled = json.optBoolean("enabled", true),
                keywords = keywords,
                fallbackToCoordinate = json.optBoolean("fallbackToCoordinate", true),
                preset = json.optString("preset")
                    .takeIf { it.isNotBlank() && it != "null" },
                // 0.2.1까지 저장한 JSON에는 이 두 키가 없습니다. 없으면 null로 읽혀 그대로 동작합니다.
                launchPackage = json.optString("launchPackage")
                    .takeIf { it.isNotBlank() && it != "null" },
                launchLabel = json.optString("launchLabel")
                    .takeIf { it.isNotBlank() && it != "null" }
            )
        }
    }
}
