package com.jdene.riderremote.data

import org.json.JSONObject

/**
 * 1.1.2: 매크로 그룹(프로필).
 *
 * 기본 그룹([DEFAULT_ID])은 항상 존재하며 삭제할 수 없습니다.
 * 기본 그룹의 초기 `name` 은 빈 문자열로 두고, 화면에서 `R.string.group_name_default` 로 보여 줍니다.
 */
data class MacroGroup(
    val id: String,
    val name: String = "",
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
    }

    companion object {
        const val DEFAULT_ID = "default"

        fun default(): MacroGroup = MacroGroup(id = DEFAULT_ID, name = "", enabled = true)

        fun fromJson(json: JSONObject): MacroGroup? {
            val id = json.optString("id").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: return null
            val rawName = if (json.isNull("name")) "" else json.optString("name", "")
            val name = if (rawName == "null") "" else rawName
            return MacroGroup(
                id = id,
                name = name,
                enabled = json.optBoolean("enabled", true)
            )
        }
    }
}