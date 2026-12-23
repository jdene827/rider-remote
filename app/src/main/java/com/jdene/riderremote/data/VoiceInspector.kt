package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 1.2.14 v10: `화면 버튼 이름 보기` — 화면에 글씨 없이 아이콘으로만 보이는 버튼의 **숨은 이름**
 * (`contentDescription`)을 엿보기 위한 최근 스캔 기록 1건(앱 1개분).
 *
 * 저장은 [MacroStore] SharedPreferences JSON 안에서만 합니다(외부 전송 없음).
 */
data class VoiceInspectorScan(
    val packageName: String,
    val appLabel: String,
    val scannedAtMillis: Long,
    /** 스캔된 버튼의 숨은 이름 목록(최대 [VoiceButtonInspectorPolicy.MAX_BUTTONS]개) */
    val buttons: List<String>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("appLabel", appLabel)
        put("scannedAt", scannedAtMillis)
        put("buttons", JSONArray(buttons))
    }

    companion object {
        fun fromJson(json: JSONObject): VoiceInspectorScan? {
            val pkg = json.optString("packageName").trim()
            if (pkg.isEmpty()) return null
            val arr = json.optJSONArray("buttons") ?: JSONArray()
            val buttons = (0 until arr.length())
                .mapNotNull { i -> arr.optString(i).trim().takeIf { it.isNotEmpty() } }
                .distinct()
                .take(VoiceButtonInspectorPolicy.MAX_BUTTONS)
            return VoiceInspectorScan(
                packageName = pkg,
                appLabel = json.optString("appLabel").trim().ifEmpty { pkg },
                scannedAtMillis = json.optLong("scannedAt", 0L),
                buttons = buttons
            )
        }
    }
}

/**
 * 1.2.14 v10: `화면 버튼 이름 보기` 의 순수 판정 규칙.
 *
 * - 대상은 **클릭 가능한 아이콘**: 화면에 보이는 글씨(`node.text`)가 비어 있고 숨은 이름
 *   (`contentDescription`)이 있는 노드.
 * - 자사 앱 화면은 스캔하지 않습니다.
 * - 최대 30개, 3초 뒤 스캔, 태그 오버레이 5초 표시.
 */
object VoiceButtonInspectorPolicy {

    const val MAX_BUTTONS = 30

    /** 버튼을 누른 뒤 다른 앱으로 전환할 여유 시간 */
    const val DELAY_MS = 3000L

    /** 아이콘 위 이름 태그를 보여 주는 시간 */
    const val OVERLAY_DURATION_MS = 5000L

    /** 이 패키지를 스캔해도 되는지 (비어 있지 않고 자사 앱이 아닐 때) */
    fun isScannablePackage(packageName: String?, ownPackage: String?): Boolean {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return false
        return pkg != ownPackage?.trim().orEmpty()
    }

    /**
     * 이 노드를 "이름을 보여 줄 아이콘" 후보로 볼지.
     *
     * @param hasVisibleText `node.text` 가 비어 있지 않은지 (보이는 글씨가 있으면 아이콘 전용이 아님)
     * @param description `contentDescription`
     * @param clickableLike 자기 자신이나 가까운 부모가 클릭 가능한지(또는 Button 클래스·ACTION_CLICK)
     */
    fun isInspectable(
        isVisible: Boolean,
        boundsEmpty: Boolean,
        staleBounds: Boolean,
        hasVisibleText: Boolean,
        description: String,
        clickableLike: Boolean
    ): Boolean {
        if (!isVisible || boundsEmpty || staleBounds) return false
        if (hasVisibleText) return false
        if (description.trim().isEmpty()) return false
        return clickableLike
    }

    /** 태그·목록에 보여 줄 이름 — 줄바꿈·연속 공백을 하나로 줄이고 너무 길면 자릅니다. */
    fun displayLabel(description: String, maxLength: Int = 40): String {
        val compact = description.trim().replace(Regex("\\s+"), " ")
        if (compact.length <= maxLength) return compact
        return compact.take(maxLength - 1).trimEnd() + "…"
    }
}
