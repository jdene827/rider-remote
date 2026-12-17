package com.jdene.riderremote.data

import org.json.JSONObject

/**
 * 1.2.3: 슬롯에 붙일 리모콘 키 선택 결과.
 *
 * 보드에서 빈 슬롯을 눌렀을 때 목록에서 고르거나 리모콘 버튼을 직접 눌러 인식한 값을
 * 그대로 담아 저장소로 넘깁니다.
 */
data class SlotKeyChoice(
    val keyCode: Int,
    val label: String? = null,
    val deviceName: String? = null,
    val isExternal: Boolean = true
)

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