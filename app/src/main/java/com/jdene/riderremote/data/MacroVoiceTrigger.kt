package com.jdene.riderremote.data

/**
 * 1.2.14 v17: **매크로 음성 명령어(`MacroBinding.voiceTrigger`)** 순수 판정 로직.
 *
 * 기존에는 보드 매크로를 실행하려면 물리 리모콘 버튼을 눌러야 했다. 이제 매크로마다
 * 말로 부를 이름(예: `"지도"`, `"배민켜"`, `"수락하기"`)을 붙여 두면, 보이스 터치가 듣는 동안
 * 그 말을 했을 때 물리 버튼과 **같은 매크로 실행 경로**(`GestureRunner.run` — TAP·SWIPE·
 * AUTO_TEXT·LAUNCH_APP·BACK)를 그대로 실행합니다.
 *
 * 규칙
 *  - 여러 별칭은 쉼표(`,`, 전각 `，`, 줄바꿈)로 구분합니다. 예: `"지도, 네이버"`.
 *  - 비교는 [VoiceMatchPolicy.normalize] 와 같은 규칙 — **공백·문장부호 제거 + 소문자**
 *    (정확 일치, 예: `"지 도"` → `"지도"`, `"NAVER"` → `"naver"`).
 *  - 꺼 둔 매크로(`enabled == false`)와 `ActionType.VOICE` 매크로는 절대 매칭하지 않습니다
 *    (`VOICE` 는 다시 듣기를 시작하는 동작이라 음성으로 부르면 무한 루프가 됩니다).
 *  - 화면 앱 범위: 지금 화면 패키지와 대상 앱이 맞는 매크로를 먼저, 없으면 모든 앱 공통
 *    (`isAllApps`) 매크로를 씁니다. 그 밖의 앱 전용 매크로는 실행하지 않습니다.
 *  - 최종 인식 결과(`isFinal == true`)에서만 실행합니다(`VoiceMatchPolicy.requiresFinalResult`).
 */
object MacroVoiceTriggerPolicy {

    /** 매크로 하나에 붙일 수 있는 별칭 최대 개수 */
    const val MAX_ALIASES_PER_MACRO = 10

    /** 이 값이 JSON 에 `null` 로 저장됐을 때 org.json `optString` 이 돌려주는 문자열 */
    private const val JSON_NULL_TEXT = "null"

    /**
     * JSON 필드(`voiceTrigger`)를 읽어 저장용 문자열로 다듬습니다.
     *
     * 예전 저장 JSON·백업에는 이 필드가 없어 `optString("voiceTrigger", "")` → `""` 이고,
     * `JSONObject.NULL` 은 `"null"` 로 읽히므로 둘 다 `null` 로 돌려줍니다(하위 호환).
     */
    fun fromJsonField(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == JSON_NULL_TEXT) return null
        return sanitize(value)
    }

    /** 저장용으로 다듬은 문자열 — 별칭을 정리하고 `", "` 로 잇습니다. 별칭이 없으면 `null`. */
    fun sanitize(raw: String?): String? {
        val aliases = rawAliases(raw)
        return if (aliases.isEmpty()) null else aliases.joinToString(", ")
    }

    /**
     * 입력 원문에서 별칭 목록만 정리합니다.
     *  - 쉼표·줄바꿈으로 나누고 앞뒤 공백 제거·연속 공백 1칸으로 축소
     *  - 정규화 결과가 빈 별칭(문장부호만) 제외
     *  - 정규화 결과가 같은 중복 별칭 제거(먼저 적은 것 유지)
     *  - [MAX_ALIASES_PER_MACRO] 개까지
     */
    fun rawAliases(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val separators = Regex("[,，\\n]")
        return raw.split(separators)
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() && VoiceMatchPolicy.normalize(it).isNotEmpty() }
            .distinctBy { VoiceMatchPolicy.normalize(it) }
            .take(MAX_ALIASES_PER_MACRO)
    }

    /** 매칭에 쓰는 정규화 별칭 목록. `VOICE` 매크로·꺼 둔 매크로는 빈 목록입니다. */
    fun normalizedAliases(binding: MacroBinding): List<String> {
        if (binding.actionType == ActionType.VOICE) return emptyList()
        if (!binding.enabled) return emptyList()
        return rawAliases(binding.voiceTrigger)
            .map { VoiceMatchPolicy.normalize(it) }
            .filter { it.isNotEmpty() }
    }

    /** 말한 문장이 이 매크로의 음성 명령어 중 하나와 정규화 정확 일치하는지. */
    fun matches(heard: String, binding: MacroBinding): Boolean {
        if (binding.actionType == ActionType.VOICE) return false
        val n = VoiceMatchPolicy.normalize(heard)
        if (n.isEmpty()) return false
        return normalizedAliases(binding).any { it == n }
    }

    /** 매칭 결과 — 어떤 매크로가 어느 별칭으로 불렸는지. */
    data class Match(
        val binding: MacroBinding,
        /** 매크로에 적어 둔 별칭 원문(예: `"지도"`) */
        val alias: String,
        /** 인식된 말 원문 */
        val heard: String
    )

    /**
     * 말한 문장과 일치하는 매크로를 고릅니다.
     *
     *  - 꺼 둔 매크로·`VOICE` 매크로는 건너뜁니다.
     *  - `activePackage` 가 있으면: 지금 앱이 대상인 매크로 → 모든 앱 공통 매크로 순으로 고르고,
     *    둘 다 없으면 `null`(다른 앱 전용 매크로는 실행하지 않음).
     *  - `activePackage` 가 비어 있으면(활성 창을 모를 때): 모든 앱 공통 매크로 → 아무 매칭 매크로 순.
     */
    fun match(
        heard: String,
        bindings: List<MacroBinding>,
        activePackage: String?
    ): Match? {
        val n = VoiceMatchPolicy.normalize(heard)
        if (n.isEmpty()) return null
        val matched = bindings.filter { binding ->
            binding.enabled &&
                binding.actionType != ActionType.VOICE &&
                rawAliases(binding.voiceTrigger).any { VoiceMatchPolicy.normalize(it) == n }
        }
        if (matched.isEmpty()) return null

        val active = activePackage?.trim().orEmpty()
        val chosen: MacroBinding = if (active.isEmpty()) {
            matched.firstOrNull { it.isAllApps } ?: matched.first()
        } else {
            matched.firstOrNull { !it.isAllApps && active in it.allTargetPackages }
                ?: matched.firstOrNull { it.isAllApps }
        } ?: return null

        val alias = rawAliases(chosen.voiceTrigger)
            .firstOrNull { VoiceMatchPolicy.normalize(it) == n }
            ?: heard.trim()
        return Match(chosen, alias, heard)
    }
}
