package com.jdene.riderremote.data

/**
 * 1.2.14: 보이스 터치(VOICE) 1차 — 음성 인식 문장을 화면 노드 글자와 대조하는 **순수 판정 로직**.
 *
 * 안드로이드 API 를 쓰지 않아 JVM 단위 테스트로 모든 규칙을 검증합니다.
 * (실제 노드 탐색·클릭·스와이프는 `VoiceActionEngine` 이 맡습니다.)
 *
 * 규칙 요약
 *  - 공백·문장부호를 지우고 소문자로 맞춘 뒤 비교합니다(`normalize`).
 *  - 말한 문장이 "밀어서 / 슬라이드 / 밀기"로 시작하거나 그 안에 들어 있으면 **오른쪽 밀기**로 표시합니다.
 *  - "배달을 수락하세요" 같은 **안내 문구(헤더)** 는 포함 일치에서 제외합니다.
 *  - 정확 일치 → 짧은 글자 포함 → 긴 글자 포함 순으로 점수를 매기고, 같은 등급에서 **서로 다른 영역**이
 *    2개 이상이면 중복 선택(`하나 / 둘 / 셋`) 대상으로 돌려줍니다.
 *  - 중복 선택은 `하나 / 둘 / 셋`, `첫번째 / 두번째 / 세번째`(첫째/둘째/셋째 포함)만 받습니다.
 *    `일번 / 이번` 은 도로 소음에서 구분이 어려워 일부러 받지 않습니다.
 */
object VoiceMatchPolicy {

    const val MAX_CANDIDATES = 5
    const val MAX_DUPLICATE_CHOICES = 3

    /** 중복 선택 배지에 쓰는 말 (순서 고정: 하나 → 0, 둘 → 1, 셋 → 2) */
    val CHOICE_LABELS: List<String> = listOf("하나", "둘", "셋")

    /** 화면 노드 하나의 순수 데이터. */
    data class Node(
        val text: String,
        val bounds: IntRect,
        val clickableLike: Boolean = false,
        val isButtonClass: Boolean = false,
        /** 화면 위쪽 0f ~ 아래쪽 1f */
        val bottomRatio: Float = 0f,
        val packageName: String = ""
    )

    /** 화면 픽셀 영역. */
    data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f
        val isEmpty: Boolean get() = width <= 0 || height <= 0
    }

    enum class Tier { EXACT, CONTAINS_SHORT, CONTAINS_LONG }

    data class NodeMatch(
        /** [rankMatches] 에 넘긴 nodes 목록에서의 위치 */
        val index: Int,
        val node: Node,
        val score: Double,
        val tier: Tier,
        val queryNorm: String
    )

    sealed interface Resolution {
        data object NoMatch : Resolution
        data class Match(
            val match: NodeMatch,
            val forceSwipe: Boolean,
            val heard: String
        ) : Resolution

        data class Duplicate(
            val choices: List<NodeMatch>,
            val forceSwipe: Boolean,
            val heard: String
        ) : Resolution
    }

    // ------------------------------------------------------------------ 글자

    /** 공백·문장부호를 지우고 소문자로 (한글·영문·숫자만 남김) */
    fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase()) {
            if (ch.isLetterOrDigit()) sb.append(ch)
        }
        return sb.toString()
    }

    /** "배달을 수락하세요" 같은 안내 문구(헤더) 판별 */
    fun isInstructional(s: String): Boolean {
        val t = s.trim().trimEnd('.', '!', '?', '~', ',', '…')
        return t.endsWith("하세요") || t.endsWith("해주세요") || t.endsWith("하십시오") ||
            t.endsWith("하시오") || t.endsWith("바랍니다") || t.endsWith("해주세여") ||
            t.endsWith("하기")
    }

    /** 글자에 "밀어서 / 슬라이드 / 밀기" 가 들어 있는지 */
    fun hasSlideKeyword(text: String): Boolean {
        val raw = text.trim()
        if (raw.isEmpty()) return false
        if (raw.contains("밀어서") || raw.contains("슬라이드") || raw.contains("밀기")) return true
        val n = normalize(raw)
        return n.contains("밀어서") || n.contains("슬라이드") || n.contains("밀기") ||
            n.startsWith("밀어")
    }

    data class SlideParse(val forceSwipe: Boolean, val query: String)

    /**
     * "밀어서 수락" → (forceSwipe=true, query="수락")
     * "수락" → (forceSwipe=false, query="수락")
     * "밀어" → (forceSwipe=true, query="")
     * 띄어쓰기 없이 인식된 "밀어수락" / "슬라이드수락" 도 같게 처리합니다.
     */
    fun parseSlideCommand(heard: String): SlideParse {
        var q = heard.trim()
        val spaced = listOf("밀어서 ", "밀어 ", "슬라이드로 ", "슬라이드 ", "밀기 ")
        for (p in spaced) {
            if (q.startsWith(p)) {
                return SlideParse(forceSwipe = true, query = q.removePrefix(p).trim())
            }
        }
        if (q == "밀어" || q == "밀어서" || q == "슬라이드" || q == "슬라이드로" || q == "밀기") {
            return SlideParse(forceSwipe = true, query = "")
        }
        val n = normalize(heard)
        val glued = listOf("밀어서", "슬라이드로", "슬라이드", "밀어", "밀기")
        for (p in glued) {
            if (n == p) return SlideParse(forceSwipe = true, query = "")
            if (n.startsWith(p) && n.length > p.length) {
                return SlideParse(forceSwipe = true, query = heard.trim().let { if (it.startsWith(p)) it.removePrefix(p) else n.removePrefix(p) })
            }
        }
        return SlideParse(forceSwipe = false, query = q)
    }

    /** 말한 문장 안에 슬라이드 의도가 있는지(접두어·내포 모두) */
    fun hasSlideIntent(heard: String): Boolean {
        if (parseSlideCommand(heard).forceSwipe) return true
        val n = normalize(heard)
        return n.contains("밀어서") || n.contains("슬라이드") || n.startsWith("밀어")
    }

    // ------------------------------------------------------------------ 점수

    private fun scoreNode(queryNorm: String, node: Node): Pair<Double, Tier>? {
        val raw = node.text
        if (raw.isBlank()) return null
        val nt = normalize(raw)
        if (nt.isEmpty()) return null
        val rawLen = raw.trim().length
        val click = node.clickableLike
        val button = node.isButtonClass

        if (nt == queryNorm) {
            val score = 1000.0 +
                (if (click) 120.0 else 0.0) +
                (if (button) 40.0 else 0.0) +
                node.bottomRatio * 20.0
            return score to Tier.EXACT
        }

        if (queryNorm.length >= 2 && nt.contains(queryNorm)) {
            if (isInstructional(raw)) return null
            return if (rawLen <= 10) {
                val score = 500.0 +
                    (if (click) 100.0 else 0.0) +
                    (if (button) 30.0 else 0.0) -
                    rawLen * 1.0 +
                    node.bottomRatio * 30.0
                score to Tier.CONTAINS_SHORT
            } else {
                val score = 200.0 +
                    (if (click) 50.0 else 0.0) -
                    minOf(nt.length, 80) * 2.0 +
                    node.bottomRatio * 40.0
                score to Tier.CONTAINS_LONG
            }
        }

        // 말한 문장이 더 길고 그 안에 짧은 버튼 글자가 들어 있는 경우 (예: "네 수락할게" → 노드 "수락")
        if (nt.length in 2..10 && queryNorm.length > nt.length && queryNorm.contains(nt)) {
            return (470.0 +
                (if (click) 90.0 else 0.0) +
                (if (button) 25.0 else 0.0) -
                rawLen * 1.0 +
                node.bottomRatio * 25.0) to Tier.CONTAINS_SHORT
        }
        return null
    }

    private fun sameRegion(a: IntRect, b: IntRect): Boolean {
        val dx = kotlin.math.abs(a.centerX - b.centerX)
        val dy = kotlin.math.abs(a.centerY - b.centerY)
        return dx < 24f && dy < 24f
    }

    /**
     * 말한 글자(query)와 맞는 노드를 점수 높은 순서로 돌려줍니다.
     * 같은 글자·같은 자리에서 나온 중복 항목(text 와 contentDescription 등)은 하나로 합칩니다.
     */
    fun rankMatches(query: String, nodes: List<Node>): List<NodeMatch> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val raw = ArrayList<NodeMatch>()
        nodes.forEachIndexed { index, node ->
            val scored = scoreNode(q, node) ?: return@forEachIndexed
            raw.add(NodeMatch(index, node, scored.first, scored.second, q))
        }
        raw.sortWith(
            compareByDescending<NodeMatch> { it.score }
                .thenBy { if (it.tier == Tier.EXACT) 0 else if (it.tier == Tier.CONTAINS_SHORT) 1 else 2 }
                .thenByDescending { it.node.bottomRatio }
        )
        // 같은 자리에서 같은 글자가 겹쳐 나온 것(text + contentDescription)은 하나만 남깁니다.
        val kept = ArrayList<NodeMatch>(raw.size)
        for (m in raw) {
            if (kept.any { sameRegion(it.node.bounds, m.node.bounds) && normalize(it.node.text) == normalize(m.node.text) }) {
                continue
            }
            kept.add(m)
        }
        return kept
    }

    /**
     * 최상위 후보와 **같은 등급**이면서 서로 다른 영역인 항목이 2개 이상이면 중복 선택 대상(최대 3개)으로 돌려줍니다.
     * 서로 다른 영역이 하나뿐이면 빈 목록(중복 없음).
     */
    fun duplicateChoices(matches: List<NodeMatch>, max: Int = MAX_DUPLICATE_CHOICES): List<NodeMatch> {
        if (matches.isEmpty()) return emptyList()
        val best = matches.first()
        val distinct = ArrayList<NodeMatch>()
        for (m in matches) {
            if (m.tier != best.tier) continue
            if (distinct.none { sameRegion(it.node.bounds, m.node.bounds) }) {
                distinct.add(m)
                if (distinct.size >= max) break
            }
        }
        return if (distinct.size >= 2) distinct else emptyList()
    }

    /** `하나 / 둘 / 셋`, `첫번째 / 두번째 / 세번째`(첫째·둘째·셋째 포함) → 0-based 위치. 아니면 null */
    fun parseChoiceIndex(heard: String): Int? {
        val n = normalize(heard)
        if (n.isEmpty()) return null
        val words = listOf(
            0 to listOf("하나", "첫번째", "첫째", "한번째"),
            1 to listOf("둘", "두번째", "둘째"),
            2 to listOf("셋", "세번째", "셋째")
        )
        for ((index, tokens) in words) {
            if (n in tokens) return index
        }
        for ((index, tokens) in words) {
            if (tokens.any { token ->
                    if (token.length >= 2) n.contains(token) else n.startsWith(token)
                }
            ) return index
        }
        return null
    }

    /** 넓고 낮은 가로 슬라이더 영역인지 (문구 없이도 밀기 대상으로 볼지) */
    fun isHorizontalSliderArea(bounds: IntRect, screenWidth: Float, screenHeight: Float): Boolean {
        if (screenWidth <= 0f || screenHeight <= 0f || bounds.isEmpty) return false
        return bounds.width >= screenWidth * 0.45f &&
            bounds.height in 1..(screenHeight * 0.30f).toInt().coerceAtLeast(1)
    }

    // ------------------------------------------------------------------ 후보 해석

    private fun buildQueries(candidate: String, slide: SlideParse): List<String> {
        val out = ArrayList<String>()
        val q = slide.query.trim()
        if (q.isNotEmpty() && normalize(q).isNotEmpty()) out.add(q)
        if (slide.forceSwipe && q.isEmpty()) {
            out.addAll(listOf("밀어서", "슬라이드", "밀기"))
        }
        return out
    }

    /**
     * 인식 후보 목록(최대 5개)을 순서대로 화면 노드와 대조해 결과 하나를 고릅니다.
     * 후보는 인식기가 가장 자신 있는 순서로 옵니다.
     */
    fun resolve(candidates: List<String>, nodes: List<Node>): Resolution {
        val cleaned = candidates.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { normalize(it) }
        for (candidate in cleaned) {
            val slide = parseSlideCommand(candidate)
            for (q in buildQueries(candidate, slide)) {
                val matches = rankMatches(q, nodes)
                if (matches.isEmpty()) continue
                val dups = duplicateChoices(matches)
                if (dups.size >= 2) {
                    return Resolution.Duplicate(dups, slide.forceSwipe, candidate)
                }
                return Resolution.Match(matches.first(), slide.forceSwipe, candidate)
            }
        }
        return Resolution.NoMatch
    }
}
