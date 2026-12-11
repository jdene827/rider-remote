package com.jdene.riderremote.data

import org.json.JSONObject

/** 리모콘 버튼 하나에 대응하는 안드로이드 키 코드 */
enum class TriggerButton(val keyCode: Int, val label: String) {
    MEDIA_PLAY(85, "재생/일시정지"),
    MEDIA_NEXT(87, "다음"),
    MEDIA_PREVIOUS(88, "이전"),
    VOLUME_UP(24, "볼륨 업"),
    VOLUME_DOWN(25, "볼륨 다운");

    companion object {
        fun fromKeyCode(keyCode: Int): TriggerButton? = TriggerButton.entries.firstOrNull { it.keyCode == keyCode }
    }
}

/** 같은 버튼을 어떻게 눌렀는지 */
enum class PressType(val label: String) {
    SINGLE("한 번"),
    DOUBLE("두 번"),
    LONG("길게")
}

/** 매크로가 하는 동작 */
enum class ActionType(val label: String) {
    TAP("탭"),
    SWIPE("스와이프")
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
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("button", button.name)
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
    }

    companion object {
        fun fromJson(json: JSONObject): MacroBinding = MacroBinding(
            id = json.optString("id"),
            button = runCatching { TriggerButton.valueOf(json.optString("button")) }
                .getOrDefault(TriggerButton.MEDIA_PLAY),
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
            enabled = json.optBoolean("enabled", true)
        )
    }
}
