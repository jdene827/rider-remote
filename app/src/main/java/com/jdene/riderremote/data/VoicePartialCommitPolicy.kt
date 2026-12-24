package com.jdene.riderremote.data

/**
 * 1.2.14 v15 → v16: 내장 명령 **`0.4초(400ms) 침묵 확정 실행`** 정책 (순수 판정 로직, `#38751`·`#38756`·`#38770`).
 *
 * S24 Ultra 실기기에서 짧은 내장 명령(`뒤로`·`홈으로` 등)은 중간 인식(`onPartialResults`)으로
 * 정확히 들어온 뒤에도 구글 `SpeechRecognizer` 가 다음 말을 기다리느라 최종 결과
 * (`onResults(isFinal=true)`)를 한참 뒤에 보내거나 보내지 않아 듣기 시간이 끝나고 말았습니다.
 *
 * 해결: 중간 인식 후보 **1순위**가 **정확 일치 내장 명령**(`VoiceMatchPolicy.builtinFor != null` —
 * 전역 4종(뒤로·홈·최근 앱·알림창)·`INSPECT_BUTTONS`)이면 [PARTIAL_BUILTIN_COMMIT_MS] 동안
 * 아무 새 중간 인식·최종 결과가 없을 때 `isFinal = true` 로 간주해 그 세션을 1회 확정 실행합니다.
 * (1.2.14 v18: 동작하지 않던 내장 스와이프 4종은 내장 명령에서 제거되어 이 예약 대상에서도 빠집니다.)
 *
 * 1.2.14 v16 변경 (`#2351`·`#2358`·`#2362` 팀 교차 검토 취합)
 *  - 예전에는 후보 목록(최대 5개) 중 **하나라도** 내장 명령이면 예약했습니다.
 *  - 이제는 **1순위 후보**(`candidates.firstOrNull { it.isNotBlank() }`)가 내장 명령과 정확 일치할 때만
 *    예약합니다. 2~5순위 후보에 우연히 내장 명령(`뒤로` 등)이 섞여 있어도 오작동하지 않게 하기 위해서입니다.
 *    (예: `["뒤로 가는 길", "뒤로"]` → 예약 안 함, `["신규배차", "뒤로"]` → 예약 안 함)
 *
 * 안전 규칙
 *  - 일반 화면 버튼 클릭(`Resolution.Match`/`Duplicate`, 예: `"신규배차"`)은 절대 조기 확정하지 않습니다.
 *    `shouldSchedulePartialBuiltinCommit` 이 `builtinFor != null` 인 후보만 허용하므로
 *    v12 의 중간 인식 오클릭 차단은 그대로 유지됩니다.
 *  - 400ms 안에 새 중간 인식이 들어오면 이전 타이머를 취소합니다
 *    (`"뒤로"` → `"뒤로 가는 길"` 로 이어지면 자동 취소 — 오작동 0%).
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
     * 1.2.14 v16: 확정 예약 판정에 쓰는 **1순위 후보** — 앞뒤 공백을 뺀 첫 번째 비어 있지 않은 후보.
     * 후보가 비어 있으면 null.
     */
    fun firstCommitCandidate(candidates: List<String>): String? =
        candidates.firstOrNull { it.isNotBlank() }?.trim()

    /**
     * 1.2.14 v16: 중간 인식 후보의 **1순위**가 확정 실행 예약 대상(정확 일치 내장 명령)인지 봅니다.
     *
     * - `candidates.firstOrNull { it.isNotBlank() }` 가 `cand` 이고
     *   `VoiceMatchPolicy.builtinFor(cand) != null` 일 때만 `true`.
     * - 2순위 이하에만 내장 명령이 있으면 `false` (v16 축소 — 우연히 섞인 내장 명령으로 오작동 방지).
     * - 내장 명령이 아닌 일반 단어·문장(`"신규배차"`, `"버튼"`, `"뒤로 가는 길"`)만 있으면 `false`.
     */
    fun shouldSchedulePartialBuiltinCommit(candidates: List<String>): Boolean {
        val first = firstCommitCandidate(candidates) ?: return false
        return VoiceMatchPolicy.builtinFor(first) != null
    }
}
