package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 1.1.2: 매크로 그룹(프로필).
 * 1.1.3: 그룹에 연결된 앱(`packageNames`·`packageLabels`)과 앱 자동 ON/OFF(`autoToggleByApp`) 추가.
 * 1.2.4: 앱 칩(탭)마다 색을 정합니다(`colorArgb`). 그 앱 전용 매크로 슬롯에 이 색이 보입니다.
 *
 * 기본 그룹([DEFAULT_ID])은 항상 존재하며 삭제할 수 없습니다.
 * 기본 그룹의 초기 `name` 은 빈 문자열로 두고, 화면에서 `R.string.group_name_default` 로 보여 줍니다.
 */
data class MacroGroup(
    val id: String,
    val name: String = "",
    val enabled: Boolean = true,
    val packageNames: List<String> = emptyList(),
    val packageLabels: List<String> = emptyList(),
    val autoToggleByApp: Boolean = false,
    /** 1.2.4: 앱 칩 색(ARGB). null 이면 아직 색을 정하지 않은 칩입니다. */
    val colorArgb: Int? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("packageNames", JSONArray(packageNames))
        put("packageLabels", JSONArray(packageLabels))
        put("autoToggleByApp", autoToggleByApp)
        put("color", colorArgb ?: JSONObject.NULL)
    }

    companion object {
        const val DEFAULT_ID = "default"

        fun default(): MacroGroup = MacroGroup(id = DEFAULT_ID, name = "", enabled = true)

        fun fromJson(json: JSONObject): MacroGroup? {
            val id = json.optString("id").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: return null
            val rawName = if (json.isNull("name")) "" else json.optString("name", "")
            val name = if (rawName == "null") "" else rawName

            val rawPkgs = readStringList(json.optJSONArray("packageNames"))
            val rawLabels = readStringList(json.optJSONArray("packageLabels"))
            val hasLabels = json.has("packageLabels") && !json.isNull("packageLabels")
            val pairedCount = if (hasLabels) minOf(rawPkgs.size, rawLabels.size) else rawPkgs.size

            return MacroGroup(
                id = id,
                name = name,
                enabled = json.optBoolean("enabled", true),
                packageNames = rawPkgs.take(pairedCount),
                packageLabels = if (hasLabels) rawLabels.take(pairedCount) else emptyList(),
                autoToggleByApp = json.optBoolean("autoToggleByApp", false),
                colorArgb = if (json.has("color") && !json.isNull("color")) {
                    json.optInt("color", 0).takeIf { it != 0 }
                } else {
                    null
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