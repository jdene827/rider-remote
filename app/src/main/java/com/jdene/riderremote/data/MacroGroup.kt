package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject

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

            val pkgArray = json.optJSONArray("packageNames")
            val pkgs = mutableListOf<String>()
            if (pkgArray != null) {
                for (i in 0 until pkgArray.length()) {
                    val p = pkgArray.optString(i).trim()
                    if (p.isNotEmpty() && p != "null") pkgs.add(p)
                }
            }

            val lblArray = json.optJSONArray("packageLabels")
            val lbls = mutableListOf<String>()
            if (lblArray != null) {
                for (i in 0 until lblArray.length()) {
                    val l = lblArray.optString(i).trim()
                    if (l.isNotEmpty() && l != "null") lbls.add(l)
                }
            }

            return MacroGroup(
                id = id,
                name = name,
                enabled = json.optBoolean("enabled", true),
                packageNames = pkgs,
                packageLabels = lbls,
                autoToggleByApp = json.optBoolean("autoToggleByApp", false)
            )
        }
    }
}