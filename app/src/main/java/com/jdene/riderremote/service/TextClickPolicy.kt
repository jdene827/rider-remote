package com.jdene.riderremote.service

/**
 * 1.2.11: 글자 인식 버튼 판정의 순수 규칙(안드로이드 API 없음).
 *
 * [TextButtonClicker] 가 화면 노드에서 읽은 값만 이 규칙에 넘기고, 여기서는 "누를 수 있는
 * 글자인지"만 판단합니다. 그래서 판정 로직을 단위 테스트(`TextClickPolicyTest`)로 직접 검증할 수 있습니다.
 *
 * 1차(버튼 모양 노드)는 1.2.8 규칙 그대로:
 *  - 글자 노드 자신이 클릭 가능하거나 Button 클래스이면 버튼.
 *  - 조상 3단계 안의 클릭 가능한 컨테이너는 글자가 컨테이너 높이의 32%·면적의 8% 이상일 때만 버튼.
 *
 * 2차(클릭 가능한 컨테이너 글자 폴백)와 3차(글자 중심 직접 탭 폴백)는 1차에서 클릭이 한 번도 없었을 때만 씁니다:
 *  - 1.2.13: 2차 — 조상 6단계 안에 클릭 가능·사용 가능한 컨테이너가 있으면 팝업·일반 창을 가리지 않고,
 *    키워드(2자 이상)를 포함한 짧은 글자(키워드 + 16자 이하)라면 그 컨테이너를 누릅니다.
 *  - 1.2.13: 3차 — 2차에서도 클릭이 없으면, 클릭 가능한 조상이 없는 보이는 글자 노드의 중심을 직접 탭합니다.
 *    정확 일치이거나, 키워드(2자 이상)를 포함한 짧은 글자(키워드 + 16자 이하)이고 경고·안내 문구가 아닐 때만입니다.
 *  - 포함 일치에서는 경고·안내 문구([WARNING_TEXT_MARKERS])를 거부합니다(정확 일치는 사용자가 그 글자를
 *    직접 등록한 것이므로 허용).
 *  - 보이지 않는 노드·자기 앱 노드·화면 절반을 넘는 큰 노드는 제외합니다. 숨은 메타데이터(node.extras)는
 *    [TextButtonClicker] 가 뺍니다.
 */
object TextClickPolicy {

    /** 1차: 클릭 가능한 버튼을 찾기 위해 거슬러 올라가는 최대 조상 단계. */
    const val MAX_BUTTON_ANCESTOR_STEPS = 3

    /** 2차: 클릭 가능한 컨테이너를 찾기 위해 거슬러 올라가는 최대 조상 단계. */
    const val MAX_FALLBACK_ANCESTOR_STEPS = 6

    /** 1차: 글자 노드 높이가 클릭 가능한 조상 높이의 이 비율보다 작으면 리스트 항목 내부 글자로 봅니다. */
    const val MIN_BUTTON_LABEL_HEIGHT_RATIO = 0.32f

    /** 1차: 글자 노드 면적이 클릭 가능한 조상 면적의 이 비율보다 작아도 리스트 항목 내부 글자로 봅니다. */
    const val MIN_BUTTON_LABEL_AREA_RATIO = 0.08f

    /** 1차와 마찬가지로 2·3차 포함 일치는 두 글자 이상 키워드에만 허용합니다. */
    const val MIN_CONTAINS_KEYWORD_LENGTH = 2

    /**
     * 2·3차(1.2.13): 짧은 문구는 키워드 길이 + 이 값 이하일 때만 허용합니다.
     * 예: 키워드 "수락"(2자) → "신규 배달 1건을 수락해주세요."(14자), "배달을 수락하세요"(8자),
     *     "12,500원 수락하기"(11자)까지 통과(최대 18자).
     */
    const val MAX_FALLBACK_EXTRA_CHARS = 16

    /** 2차·3차: 폴백으로 누를 글자 노드 영역의 최대 화면 면적 비율(이보다 큰 노드는 제외). */
    const val MAX_FALLBACK_NODE_SCREEN_AREA_RATIO = 0.5f

    data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        val area: Long
            get() = width.toLong().coerceAtLeast(0L) * height.toLong().coerceAtLeast(0L)
        val usable: Boolean get() = width > 0 && height > 0
        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f
    }

    /** 조상 하나의 정보. [clickable]·[enabled]·[bounds] 만 판정에 씁니다. */
    data class Ancestor(
        val className: String?,
        val clickable: Boolean,
        val enabled: Boolean,
        val bounds: IntRect?
    )

    /**
     * 판정에 필요한 노드 정보.
     *
     * @param ancestors [0] 이 부모, [1] 이 조부모 … 최대 6단계까지 채웁니다.
     * @param inPopupWindow 팝업·다이얼로그·오버레이·작은 창 안의 노드인지(1.2.13부터 일치 규칙에는 쓰지 않음).
     */
    data class Node(
        val visible: Boolean,
        val ownPackage: Boolean = false,
        val texts: List<String> = emptyList(),
        val className: String? = null,
        val clickable: Boolean = false,
        val enabled: Boolean = true,
        val bounds: IntRect? = null,
        val ancestors: List<Ancestor> = emptyList(),
        val inPopupWindow: Boolean = false
    )

    data class Screen(val width: Float, val height: Float) {
        val area: Float get() = width * height
    }

    /** 2·3차 폴백 판정 결과. */
    data class FallbackDecision(
        /** 일치한 키워드(원문). */
        val keyword: String,
        /** 공백·대소문자 제거 후 글자가 키워드와 정확히 같은지. */
        val exact: Boolean,
        /** 누를 클릭 가능한 조상의 [Node.ancestors] 인덱스. null이면 글자 중심 직접 탭(3차). */
        val clickableAncestorIndex: Int?,
        /** 누를 글자 노드 영역. */
        val anchorBounds: IntRect
    )

    enum class Verdict {
        /** 1차 버튼 모양 노드에서 누를 대상 선택. */
        PRIMARY,
        /** 2차 폴백: 클릭 가능한 조상 컨테이너를 누를 대상으로 선택. */
        FALLBACK,
        /** 3차 폴백: 클릭 가능한 조상이 없는 글자 노드 중심을 직접 탭할 대상으로 선택. */
        FALLBACK_TEXT,
        /** 글자는 찾았지만 버튼 판정·폴백 조건을 모두 통과하지 못함. */
        TEXT_FOUND_NOT_CLICKABLE,
        /** 글자 자체를 찾지 못함. */
        TEXT_NOT_FOUND
    }

    data class Selection(
        val verdict: Verdict,
        /** 선택된 노드의 [nodes] 인덱스. 선택이 없으면 -1. */
        val nodeIndex: Int = -1,
        val fallback: FallbackDecision? = null
    )

    fun normalize(raw: String): String = raw.filterNot { it.isWhitespace() }.lowercase()

    /**
     * 1.2.13: 포함 일치에서 오클릭을 막기 위해 거부하는 경고·안내 문구 표시(공백 제거·소문자 기준, 특정 앱 이름 없음).
     * 정확 일치(`t == k`)에는 적용하지 않습니다.
     */
    val WARNING_TEXT_MARKERS: List<String> = listOf(
        "취소할 수 없습니다",
        "불가",
        "실패",
        "오류",
        "안내",
        "cannot",
        "unavailable",
        "failed"
    ).map { normalize(it) }

    /** 1.2.13: 정규화된 글자에 경고·안내 문구 표시가 들어 있는지. */
    fun hasWarningMarker(normalizedText: String): Boolean =
        WARNING_TEXT_MARKERS.any { normalizedText.contains(it) }

    fun cleanedKeywords(keywords: List<String>): List<String> =
        keywords.map { it.trim() }.filter { it.isNotEmpty() }

    /** 1차 글자 일치: 두 글자 이상 키워드는 포함, 한 글자 키워드는 정확 일치. */
    fun matchesPrimaryText(texts: List<String>, keywords: List<String>): Boolean {
        val normTexts = texts.map { normalize(it) }.filter { it.isNotEmpty() }
        if (normTexts.isEmpty()) return false
        return keywords.any { keyword ->
            val k = normalize(keyword)
            if (k.isEmpty()) {
                false
            } else {
                normTexts.any { t -> if (k.length < MIN_CONTAINS_KEYWORD_LENGTH) t == k else t.contains(k) }
            }
        }
    }

    fun isButtonClass(className: String?): Boolean =
        className?.contains("Button", ignoreCase = true) == true

    /** 1차 버튼 모양 판정(1.2.8 규칙 유지). */
    fun isButtonLike(node: Node): Boolean {
        if (node.clickable || isButtonClass(node.className)) return true

        val nodeBounds = node.bounds
        val hasNodeBounds = nodeBounds != null && nodeBounds.usable
        for (step in 1..MAX_BUTTON_ANCESTOR_STEPS) {
            val ancestor = node.ancestors.getOrNull(step - 1) ?: break
            if (isButtonClass(ancestor.className)) return true
            if (ancestor.clickable) {
                if (!hasNodeBounds || nodeBounds == null) return false
                val parentBounds = ancestor.bounds
                if (parentBounds == null || !parentBounds.usable) return false
                val heightRatio = nodeBounds.height.toFloat() / parentBounds.height.toFloat()
                val areaRatio = nodeBounds.area.toFloat() / parentBounds.area.toFloat()
                return heightRatio >= MIN_BUTTON_LABEL_HEIGHT_RATIO &&
                    areaRatio >= MIN_BUTTON_LABEL_AREA_RATIO
            }
        }
        return false
    }

    /**
     * 2·3차 글자 일치. 일치한 원문 키워드를 돌려주고, 없으면 null.
     *  - 정확 일치(`t == k`)는 경고 문구라도 언제나 허용합니다(사용자가 그 글자 자체를 등록한 경우).
     *  - 포함 일치는 두 글자 이상 키워드이고, 글자 길이가 키워드 + [MAX_FALLBACK_EXTRA_CHARS] 이하이며,
     *    경고·안내 문구([WARNING_TEXT_MARKERS])가 없을 때만 허용합니다.
     */
    fun fallbackTextMatch(texts: List<String>, keywords: List<String>): String? {
        val normTexts = texts.map { normalize(it) }.filter { it.isNotEmpty() }
        if (normTexts.isEmpty()) return null
        for (rawKeyword in keywords) {
            val k = normalize(rawKeyword)
            if (k.isEmpty()) continue
            for (t in normTexts) {
                if (t == k) return rawKeyword
                if (k.length < MIN_CONTAINS_KEYWORD_LENGTH || !t.contains(k)) continue
                if (hasWarningMarker(t)) continue
                if (t.length - k.length <= MAX_FALLBACK_EXTRA_CHARS) return rawKeyword
            }
        }
        return null
    }

    fun isExactTextMatch(texts: List<String>, keyword: String): Boolean {
        val k = normalize(keyword)
        if (k.isEmpty()) return false
        return texts.any { normalize(it) == k }
    }

    /**
     * 2차: 누를 수 있는 클릭 가능·사용 가능한 조상 컨테이너의 [Node.ancestors] 인덱스.
     * 조상 6단계 안에서 찾고, 없으면 -1을 돌려줍니다.
     */
    fun findClickableAncestorIndex(ancestors: List<Ancestor>): Int =
        ancestors
            .take(MAX_FALLBACK_ANCESTOR_STEPS)
            .indexOfFirst { it.clickable && it.enabled && it.bounds != null && it.bounds.usable }

    private fun passesFallbackGuards(node: Node, screen: Screen): Boolean {
        if (!node.visible || node.ownPackage) return false
        val bounds = node.bounds ?: return false
        if (!bounds.usable) return false
        // 화면 절반을 넘는 큰 글자 노드는 폴백 대상에서 제외합니다.
        if (screen.area > 0f && bounds.area.toFloat() > screen.area * MAX_FALLBACK_NODE_SCREEN_AREA_RATIO) {
            return false
        }
        return true
    }

    /**
     * 2차 폴백 판정: 조상 [MAX_FALLBACK_ANCESTOR_STEPS]단계 안에 클릭 가능·사용 가능한 컨테이너가 있을 때
     * 그 컨테이너를 누를 판정을 돌려줍니다. 없으면 null.
     */
    fun containerFallbackDecision(node: Node, keywords: List<String>, screen: Screen): FallbackDecision? {
        if (!passesFallbackGuards(node, screen)) return null
        val bounds = node.bounds ?: return null
        val clickableAncestorIndex = findClickableAncestorIndex(node.ancestors)
        if (clickableAncestorIndex < 0) return null
        val keyword = fallbackTextMatch(node.texts, keywords) ?: return null
        val exact = isExactTextMatch(node.texts, keyword)
        return FallbackDecision(keyword, exact, clickableAncestorIndex, bounds)
    }

    /**
     * 3차 폴백 판정(1.2.13): 클릭 가능한 조상이 없는 보이는 글자 노드의 중심을 직접 탭할 판정을 돌려줍니다.
     * 클릭 가능한 조상이 있으면 2차 폴백이 맡으므로 null.
     */
    fun textCenterFallbackDecision(node: Node, keywords: List<String>, screen: Screen): FallbackDecision? {
        if (!passesFallbackGuards(node, screen)) return null
        val bounds = node.bounds ?: return null
        if (findClickableAncestorIndex(node.ancestors) >= 0) return null
        val keyword = fallbackTextMatch(node.texts, keywords) ?: return null
        val exact = isExactTextMatch(node.texts, keyword)
        return FallbackDecision(keyword, exact, null, bounds)
    }

    /** 2차(클릭 가능한 조상 컨테이너) 우선, 없으면 3차(글자 중심 직접 탭) 판정을 돌려줍니다. */
    fun fallbackDecision(node: Node, keywords: List<String>, screen: Screen): FallbackDecision? =
        containerFallbackDecision(node, keywords, screen) ?: textCenterFallbackDecision(node, keywords, screen)

    /**
     * 화면 순서대로 나열한 노드들에 전체 판정 순서를 적용합니다.
     * 1차(버튼 모양 노드) → 2차(클릭 가능한 조상 컨테이너) → 3차(글자 중심 직접 탭) 순서로 찾습니다.
     * 실제 안드로이드 탐색([TextButtonClicker])과 같은 규칙([matchesPrimaryText]·[isButtonLike]·
     * [containerFallbackDecision]·[textCenterFallbackDecision])을 씁니다.
     */
    fun selectTarget(nodes: List<Node>, keywords: List<String>, screen: Screen): Selection {
        val cleaned = cleanedKeywords(keywords)
        if (cleaned.isEmpty()) return Selection(Verdict.TEXT_NOT_FOUND)

        var sawText = false
        nodes.forEachIndexed { index, node ->
            if (!node.visible || node.ownPackage) return@forEachIndexed
            if (!matchesPrimaryText(node.texts, cleaned)) return@forEachIndexed
            sawText = true
            if (isButtonLike(node)) {
                return Selection(Verdict.PRIMARY, nodeIndex = index)
            }
        }

        nodes.forEachIndexed { index, node ->
            val decision = containerFallbackDecision(node, cleaned, screen) ?: return@forEachIndexed
            return Selection(Verdict.FALLBACK, nodeIndex = index, fallback = decision)
        }

        nodes.forEachIndexed { index, node ->
            val decision = textCenterFallbackDecision(node, cleaned, screen) ?: return@forEachIndexed
            return Selection(Verdict.FALLBACK_TEXT, nodeIndex = index, fallback = decision)
        }

        return if (sawText) {
            Selection(Verdict.TEXT_FOUND_NOT_CLICKABLE)
        } else {
            Selection(Verdict.TEXT_NOT_FOUND)
        }
    }
}
