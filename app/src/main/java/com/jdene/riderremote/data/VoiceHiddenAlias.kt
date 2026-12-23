package com.jdene.riderremote.data

import org.json.JSONObject
import java.util.UUID

/**
 * 1.2.14 v13: **숨은 이름 → 별칭 연결**.
 *
 * 배민처럼 글씨 없이 아이콘으로만 보이는 버튼은 화면에 보이는 글자가 없어서 말로 찾기 어렵습니다.
 * `화면 버튼 이름 보기`로 스캔한 숨은 이름(`contentDescription`, 예: `button-base`,
 * `신규배차_켜기버튼`, `배차대기중_상단_마이페이지`)을 좌표를 찍지 않고도 **말하기 편한 짧은 단어**
 * (`spokenPhrase`, 예: `"메뉴"`, `"신규배차"`, `"마이"`)로 누를 수 있게 연결해 둡니다.
 *
 * - [packageName] 이 빈 문자열이면 **모든 앱 공통**, 값이 있으면 그 패키지의 화면
 *   (`activePkg == packageName`)에서만 우선 적용됩니다.
 * - 말한 단어([spokenPhrase])는 [VoiceMatchPolicy.normalize] 기준 **정확 일치**만 받습니다.
 * - 저장은 [MacroStore] SharedPreferences JSON(`voice_hidden_aliases`) 안에서만 합니다(외부 전송 없음).
 */
data class VoiceHiddenAlias(
    val id: String,
    /** 빈 문자열이면 모든 앱 공통, 값이 있으면 그 앱 화면에서만 */
    val packageName: String,
    /** 스캔된 숨은 이름(또는 화면 글자) — 화면에서 이 글자를 가진 노드를 찾아 누릅니다. */
    val targetHiddenName: String,
    /** 사용자가 말할 짧은 단어 (예: "메뉴") */
    val spokenPhrase: String,
    val enabled: Boolean = true
) {
    /** 매칭에 쓰는 정규화 문장 — [VoiceMatchPolicy.normalize] 와 같은 규칙(공백·문장부호 제거, 소문자). */
    val normalizedPhrase: String get() = VoiceMatchPolicy.normalize(spokenPhrase)

    /** 화면 노드 글자와 대조할 정규화 대상 이름. */
    val normalizedTarget: String get() = VoiceMatchPolicy.normalize(targetHiddenName)

    /** 앱 제한이 없는(모든 앱 공통) 별칭인지. */
    val isAllApps: Boolean get() = packageName.trim().isEmpty()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("packageName", packageName)
        put("targetHiddenName", targetHiddenName)
        put("spokenPhrase", spokenPhrase)
        put("enabled", enabled)
    }

    companion object {
        /** 새 별칭을 만들 때 쓰는 기본값 — [id] 는 무작위 UUID. */
        fun create(
            packageName: String,
            targetHiddenName: String,
            spokenPhrase: String,
            enabled: Boolean = true
        ): VoiceHiddenAlias = VoiceHiddenAlias(
            id = UUID.randomUUID().toString(),
            packageName = packageName.trim(),
            targetHiddenName = targetHiddenName.trim(),
            spokenPhrase = spokenPhrase.trim(),
            enabled = enabled
        )

        fun fromJson(json: JSONObject): VoiceHiddenAlias? {
            val target = json.optString("targetHiddenName").trim()
            val phrase = json.optString("spokenPhrase").trim()
            if (target.isEmpty() || phrase.isEmpty()) return null
            val id = json.optString("id").trim().ifEmpty { UUID.randomUUID().toString() }
            return VoiceHiddenAlias(
                id = id,
                packageName = json.optString("packageName").trim(),
                targetHiddenName = target,
                spokenPhrase = phrase,
                enabled = json.optBoolean("enabled", true)
            )
        }
    }
}
