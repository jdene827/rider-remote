package com.jdene.riderremote.data

/**
 * 1.2.14 v15: 내장 명령 **`0.4초(400ms) 침묵 확정 실행`** 정책 (순수 판정 로직, `#38751`·`#38756`·`#38770`).
 *
 * S24 Ultra 실기기에서 `홈으로`·`뒤로`는 바로 실행되는데 `위로`·`아래로`·`왼쪽`·`오른쪽`은
 * 중간 인식(`onPartialResults`)으로 정확히 들어온 뒤에도 구글 `SpeechRecognizer` 가 다음 말을
 * 기다리느라 최종 결과(`onResults(isFinal=true)`)를 한참 뒤에 보내거나 보내지 않아
 * 듣기 시간이 끝나고 말았습니다.
 *
 * 해결: 중간 인식 후보 중 **정확 일치 내장 명령**(`VoiceMatchPolicy.builtinFor != null` —
 * 내장 스와이프 4종·전역 4종·`INSPECT_BUTTONS`)이 있으면 [PARTIAL_BUILTIN_COMMIT_MS] 동안
 * 아무 새 중간 인식·최종 결과가 없을 때 `isFinal = true` 로 간주해 그 세션을 1회 확정 실행합니다.
 *
 * 안전 규칙
 *  - 일반 화면 버튼 클릭(`Resolution.Match`/`Duplicate`, 예: `"신규배차"`)은 절대 조기 확정하지 않습니다.
 *    `shouldSchedulePartialBuiltinCommit` 이 `builtinFor != null` 인 후보만 허용하므로
 *    v12 의 중간 인식 오클릭 차단은 그대로 유지됩니다.
 *  - 400ms 안에 새 중간 인식이 들어오면 이전 타이머를 취소합니다
 *    (`"위로"` → `"위로 가는 길"` 로 이어지면 자동 취소 — 오작동 0%).
 *  - 최종 결과(`onResults`)가 먼저 오면 타이머를 취소하고 기존 `isFinal = true` 경로로 즉시 실행합니다
 *    (중복 실행 0%).
 */
object VoicePartialCommitPolicy {

    /**
     * 내장 명령 중간 인식 뒤 이만큼 조용하면 확정 실행합니다.
     * 1.2.14 v15: 0.7초 → **0.4초** (`#38770` "인식 시간 더 줄여 어짜치 단어로만 얘기하니까").
     */
    const val PARTIAL_BUILTIN_COMMIT_MS = 400L

    /**
     * 중간 인식 후보 목록에 **확정 실행을 예약할 내장 명령**이 있는지 봅니다.
     *
     * - 후보를 앞뒤 공백만 지우고 검사합니다(`builtinFor` 가 내부에서 공백·문장부호·대소문자를 정규화).
     * - 하나라도 `VoiceMatchPolicy.builtinFor(candidate) != null` 이면 `true`.
     * - 내장 명령이 아닌 일반 단어·문장(`"신규배차"`, `"버튼"`, `"위로 가는 길"`)만 있으면 `false`.
     */
    fun shouldSchedulePartialBuiltinCommit(candidates: List<String>): Boolean {
        for (candidate in candidates) {
            val trimmed = candidate.trim()
            if (trimmed.isEmpty()) continue
            if (VoiceMatchPolicy.builtinFor(trimmed) != null) return true
        }
        return false
    }
}
