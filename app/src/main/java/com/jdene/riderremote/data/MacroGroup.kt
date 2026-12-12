package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 1.1.2: 매크로 그룹(프로필).
 * 1.1.3: 그룹별 앱 인식 자동 ON/OFF (`packageNames`, `packageLabels`, `autoToggleByApp`).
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
    val autoToggleByApp: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("packageNames", JSONArray(packageNames))
        put("packageLabels", JSONArray(packageLabels))
        put("autoToggleByApp", autoToggleByApp)
    }

    companion object {
        const val DEFAULT_ID = "default"

        fun default(): MacroGroup = MacroGroup(id = DEFAULT_ID, name = "", enabled = true)

        fun fromJson(json: JSONObject): MacroGroup? {
            val id = json.optString("id").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: return null
            val rawName = if (json.isNull("name")) "" else json.optString("name", "")
            val name = if (rawName == "null") "" else rawName

            val rawPkgs = readStringArray(json.optJSONArray("packageNames"))
            val rawLabels = readStringArray(json.optJSONArray("packageLabels"))
            val pairCount = minOf(rawPkgs.size, rawLabels.size)
            val pkgs = ArrayList<String>(pairCount)
            val labels = ArrayList<String>(pairCount)
            for (i in 0 until pairCount) {
                val pkg = rawPkgs[i].trim()
                val lbl = rawLabels[i].trim()
                if (pkg.isNotEmpty() && pkg != "null") {
                    pkgs.add(pkg)
                    labels.add(if (lbl.isEmpty() || lbl == "null") pkg else lbl)
                }
            }

            return MacroGroup(
                id = id,
                name = name,
                enabled = json.optBoolean("enabled", true),
                packageNames = pkgs,
                packageLabels = labels,
                autoToggleByApp = json.optBoolean("autoToggleByApp", false)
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