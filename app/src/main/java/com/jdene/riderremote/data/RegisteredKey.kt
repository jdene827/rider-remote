package com.jdene.riderremote.data

import org.json.JSONObject

data class RegisteredKey(
    val keyCode: Int,
    val label: String,          // 사용자가 붙인 이름(비어 있으면 keyCode 이름)
    val deviceName: String?,    // 마지막으로 감지된 기기 이름
    val isExternal: Boolean,
    val registeredAt: Long
) {
    val displayLabel: String
        get() = label.ifBlank { TriggerButton.labelFor(keyCode) }

    fun toJson(): JSONObject = JSONObject().apply {
        put("keyCode", keyCode)
        put("label", label)
        put("deviceName", deviceName ?: JSONObject.NULL)
        put("isExternal", isExternal)
        put("registeredAt", registeredAt)
    }

    companion object {
        fun fromJson(json: JSONObject): RegisteredKey? {
            val code = json.optInt("keyCode", 0)
            if (code <= 0) return null
            val rawLabel = if (json.isNull("label")) "" else json.optString("label", "")
            val rawDevice = if (json.isNull("deviceName")) null else json.optString("deviceName", null)
            return RegisteredKey(
                keyCode = code,
                label = if (rawLabel == "null") "" else rawLabel,
                deviceName = if (rawDevice == "null") null else rawDevice,
                isExternal = json.optBoolean("isExternal", false),
                registeredAt = json.optLong("registeredAt", System.currentTimeMillis())
            )
        }
    }
}