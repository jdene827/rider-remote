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
    BACK("Back"),

    /** 1.2.14: 버튼을 누르면 정해진 시간 동안 듣고, 말한 글자를 화면에서 찾아 누르거나 밀기 */
    VOICE("Voice")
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
    val extraTargetLabels: List<String> = emptyList(),
    /**
     * 1.2.5: 글자 인식(`AUTO_TEXT`)에서 글자를 찾은 뒤 그 자리에서 밀 방향.
     *
     * null 이면 예전처럼 찾은 글자를 누르고(탭), 값이 있으면 글자 노드의 위치를 기준으로
     * 그 방향으로 스와이프합니다(예: 쿠팡이츠 `수락` 슬라이더를 오른쪽으로 밀기).
     */
    val autoTextSwipeDirection: SwipeDirection? = null,
    /**
     * 1.2.14 v19: `글자 찾은 뒤 동작 = 자동(밀어서면 밀기)`.
     *
     * true 이면 글자를 찾은 뒤 주변(자기 글자·부모 최대 4단계·같은 행 형제)에
     * `밀어서`·`슬라이드`·`밀기` 문구가 있을 때만 오른쪽으로 밀고, 없으면 누릅니다.
     * 예전 저장 매크로에는 이 값이 없어 `false` → 그대로 탭/방향 스와이프로 동작합니다(하위 호환).
     */
    val autoTextSwipeAuto: Boolean = false,
    /**
     * 1.2.14 v17: 이 매크로를 말로 실행하는 음성 명령어(선택).
     *
     * 쉼표(,)로 별칭을 여러 개 넣을 수 있습니다(예: `"지도, 네이버"`).
     * 공백·대소문자는 정규화해 비교하며(`MacroVoiceTriggerPolicy`), `ActionType.VOICE`
     * 매크로에는 붙이지 않습니다(음성 명령이 다시 듣기를 시작하는 재귀 실행 방지).
     */
    val voiceTrigger: String? = null
) {
    val launchDisplayName: String
        get() = launchLabel?.takeIf { it.isNotBlank() }
            ?: launchPackage?.takeIf { it.isNotBlank() }
            ?: "No app selected"

    val allTargetPackages: List<String>
        get() = buildList {
            targetPackage?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.let { add(it) }
            extraTargetPackages.forEach { pkg ->
                val cleaned = pkg.trim()
                if (cleaned.isNotEmpty() && cleaned != "null") add(cleaned)
            }
        }.distinct()

    val isAllApps: Boolean
        get() = allTargetPackages.isEmpty()

    fun matchesForeground(pkg: String?): Boolean {
        val targets = allTargetPackages
        if (targets.isEmpty()) return true
        val current = pkg?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return current in targets
    }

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
        put("autoTextSwipeDirection", autoTextSwipeDirection?.name ?: JSONObject.NULL)
        // 1.2.14 v19: 자동(밀어서면 밀기) — 예전 저장 JSON에는 없어 false 로 읽힙니다.
        put("autoTextSwipeAuto", autoTextSwipeAuto)
        // 1.2.14 v17: 매크로 음성 명령어 — 없으면 null 로 저장해 예전 JSON과 같은 모양을 유지합니다.
        put("voiceTrigger", voiceTrigger ?: JSONObject.NULL)
        if (extraTargetPackages.isNotEmpty()) {
            put("extraTargetPackages", JSONArray(extraTargetPackages))
        }
        if (extraTargetLabels.isNotEmpty()) {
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
                    keywordsArray.optString(index).trim().takeIf { it.isNotEmpty() }
                }
            } else {
                emptyList()
            }

            val rawExtraPackages = readStringList(json.optJSONArray("extraTargetPackages"))
            val rawExtraLabels = readStringList(json.optJSONArray("extraTargetLabels"))
            val hasExtraLabels = json.has("extraTargetLabels") && !json.isNull("extraTargetLabels")
            val pairedCount = if (hasExtraLabels) {
                minOf(rawExtraPackages.size, rawExtraLabels.size)
            } else {
                rawExtraPackages.size
            }
            val extraPackages = rawExtraPackages.take(pairedCount)
            val extraLabels = if (hasExtraLabels) rawExtraLabels.take(pairedCount) else emptyList()
            val actionType = runCatching { ActionType.valueOf(json.optString("actionType")) }
                .getOrDefault(ActionType.TAP)

            return MacroBinding(
                id = json.optString("id"),
                button = button,
                pressType = runCatching { PressType.valueOf(json.optString("pressType")) }
                    .getOrDefault(PressType.SINGLE),
                targetPackage = json.optString("targetPackage")
                    .takeIf { it.isNotBlank() && it != "null" },
                targetLabel = json.optString("targetLabel")
                    .takeIf { it.isNotBlank() && it != "null" },
                actionType = actionType,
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
                extraTargetPackages = extraPackages,
                extraTargetLabels = extraLabels,
                // 1.2.5: 이 값이 없는 예전 매크로는 그대로 `누르기`로 읽습니다.
                autoTextSwipeDirection = json.optString("autoTextSwipeDirection")
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?.let { raw -> runCatching { SwipeDirection.valueOf(raw) }.getOrNull() },
                // 1.2.14 v19: 이 값이 없는 예전 매크로는 false → 기존처럼 누르기/방향 스와이프.
                autoTextSwipeAuto = json.optBoolean("autoTextSwipeAuto", false),
                // 1.2.14 v17: 예전 저장 JSON·백업에는 이 값이 없어 `optString("voiceTrigger", "")` → null 로 읽힙니다.
                // `ActionType.VOICE` 는 음성 명령어를 보관하지 않습니다(재귀 실행 방지).
                voiceTrigger = if (actionType == ActionType.VOICE) {
                    null
                } else {
                    MacroVoiceTriggerPolicy.fromJsonField(json.optString("voiceTrigger", ""))
                }
            )
        }

        private fun readStringList(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            return (0 until array.length()).mapNotNull { index ->
                if (array.isNull(index)) return@mapNotNull null
                array.optString(index).trim().takeIf { it.isNotEmpty() && it != "null" }
            }
        }
    }
}