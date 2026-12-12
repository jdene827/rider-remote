package com.jdene.riderremote.data

import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

data class TriggerButton(val keyCode: Int, val label: String) {
    companion object {
        val MEDIA_PLAY = TriggerButton(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pause")
        val MEDIA_NEXT = TriggerButton(KeyEvent.KEYCODE_MEDIA_NEXT, "Next")
        val MEDIA_PREVIOUS = TriggerButton(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous")
        val VOLUME_UP = TriggerButton(KeyEvent.KEYCODE_VOLUME_UP, "Volume Up")
        val VOLUME_DOWN = TriggerButton(KeyEvent.KEYCODE_VOLUME_DOWN, "Volume Down")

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

enum class PressType(val label: String) {
    SINGLE("Single"),
    DOUBLE("Double"),
    TRIPLE("Triple"),
    LONG("Long")
}

enum class ActionType(val label: String) {
    TAP("Tap"),
    SWIPE("Swipe"),
    AUTO_TEXT("Auto Button Click"),
    LAUNCH_APP("Launch App"),
    BACK("Back")
}

data class ScreenPoint(val x: Float, val y: Float)

/**
 * 1.1.1: 실제로 쓸 수 있는 "저장된 좌표"인지.
 *
 * 예전 버전에서 남은 (0, 0) 이나 화면 크기를 벗어난 좌표는 좌표를 저장한 적이 없는 것으로 보고
 * 조준점·좌표 칸이 기본값(화면 중앙)에서 시작하게 합니다.
 */
fun ScreenPoint.isUsableOnScreen(width: Float, height: Float): Boolean =
    width > 0f && height > 0f &&
        x > 0f && y > 0f && x <= width && y <= height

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
    val preset: String? = null,
    val launchPackage: String? = null,
    val launchLabel: String? = null,
    val groupId: String = MacroGroup.DEFAULT_ID,
    val extraTargetPackages: List<String> = emptyList(),
    val extraTargetLabels: List<String> = emptyList()
) {
    val allTargetPackages: List<String>
        get() = buildList {
            targetPackage?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.let { add(it) }
            extraTargetPackages.forEach { raw ->
                val pkg = raw.trim()
                if (pkg.isNotEmpty() && pkg != "null" && pkg !in this) {
                    add(pkg)
                }
            }
        }

    val isAllApps: Boolean
        get() = allTargetPackages.isEmpty()

    val firstTargetLabel: String?
        get() = targetLabel?.takeIf { it.isNotBlank() && it != "null" }
            ?: targetPackage?.takeIf { it.isNotBlank() && it != "null" }

    val targetSummary: String
        get() {
            val pkgs = allTargetPackages
            if (pkgs.isEmpty()) return "모든 앱"
            val first = firstTargetLabel ?: pkgs.first()
            val extraCount = pkgs.size - 1
            return if (extraCount <= 0) first else "$first 외 ${extraCount}개"
        }

    fun matchesForeground(pkg: String?): Boolean =
        isAllApps || (pkg != null && allTargetPackages.contains(pkg))

    val launchDisplayName: String
        get() = launchLabel?.takeIf { it.isNotBlank() }
            ?: launchPackage?.takeIf { it.isNotBlank() }
            ?: "No app selected"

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
        put("groupId", groupId)
        if (extraTargetPackages.isNotEmpty()) {
            put("extraTargetPackages", JSONArray(extraTargetPackages))
            put("extraTargetLabels", JSONArray(extraTargetLabels))
        }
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
                    keywordsArray.optString(index).trim().takeIf { it.isNotEmpty() && it != "null" }
                }
            } else {
                emptyList()
            }

            val rawExtraPkgs = readStringArray(json.optJSONArray("extraTargetPackages"))
            val rawExtraLabels = readStringArray(json.optJSONArray("extraTargetLabels"))
            val pairCount = minOf(rawExtraPkgs.size, rawExtraLabels.size)
            val extraPkgs = ArrayList<String>(pairCount)
            val extraLabels = ArrayList<String>(pairCount)
            for (i in 0 until pairCount) {
                val pkg = rawExtraPkgs[i].trim()
                val lbl = rawExtraLabels[i].trim()
                if (pkg.isNotEmpty() && pkg != "null") {
                    extraPkgs.add(pkg)
                    extraLabels.add(if (lbl.isEmpty() || lbl == "null") pkg else lbl)
                }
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
                launchPackage = json.optString("launchPackage")
                    .takeIf { it.isNotBlank() && it != "null" },
                launchLabel = json.optString("launchLabel")
                    .takeIf { it.isNotBlank() && it != "null" },
                groupId = json.optString("groupId")
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?: MacroGroup.DEFAULT_ID,
                extraTargetPackages = extraPkgs,
                extraTargetLabels = extraLabels
            )
        }

        private fun readStringArray(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            return (0 until array.length()).map { index ->
                if (array.isNull(index)) "" else array.optString(index, "")
            }
        }
    }
}