package com.jdene.riderremote.data

import kotlin.math.roundToInt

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

    /**
     * 1.2.14 v10: 중복 항목(`하나`/`둘`/`셋`) 선택을 기다리는 시간 — `5초` (`#38317` → `#38328` 정정).
     * `취소`/`닫기`/`그만`/`아니` 라고 하면 기다리지 않고 바로 닫습니다.
     */
    const val CHOICE_LISTEN_SECONDS = 5

    /** 중복 선택 배지에 쓰는 말 (순서 고정: 하나 → 0, 둘 → 1, 셋 → 2) */
    val CHOICE_LABELS: List<String> = listOf("하나", "둘", "셋")

    // ------------------------------------------------------------------ SystemUI 중복 우선순위

    /**
     * 1.2.14 수정: 삼성 갤럭시 상태바·알림·퀵패널을 그리는 시스템 UI 패키지인지 봅니다.
     *
     * 손전등이 켜져 있으면 `com.android.systemui` 가 상단 상태바에 `손전등` 아이콘/알림을 띄워서,
     * 플로팅 버튼(`app.baro.test`)과 함께 `손전등` 이 2개(`하나/둘`)로 잡히는 문제가 있었습니다.
     * 같은 등급(tier) 안에 비-SystemUI 노드가 1개 이상 있으면 SystemUI 노드를 후보에서 제외하고,
     * 비-SystemUI 노드가 0개일 때(퀵패널을 직접 내린 경우 등)만 SystemUI 노드를 그대로 씁니다.
     */
    fun isSystemUiPackage(pkg: String): Boolean =
        pkg == "com.android.systemui" || pkg.startsWith("com.android.systemui.")

    /**
     * 같은 매칭 등급(tier) 안에 비-SystemUI 노드가 1개 이상 있으면 그 등급의 SystemUI 노드를 제거합니다.
     * 비-SystemUI 노드가 없는 등급(퀵패널만 열린 화면 등)은 SystemUI 노드를 그대로 둡니다(폴백).
     */
    private fun dropSystemUiWhenOtherInSameTier(matches: List<NodeMatch>): List<NodeMatch> {
        if (matches.isEmpty()) return matches
        val tiersWithOther = HashSet<Tier>()
        for (m in matches) {
            if (!isSystemUiPackage(m.node.packageName)) tiersWithOther.add(m.tier)
        }
        if (tiersWithOther.isEmpty()) return matches
        return matches.filter { m ->
            !(isSystemUiPackage(m.node.packageName) && m.tier in tiersWithOther)
        }
    }

    /** 화면 노드 하나의 순수 데이터. */
    data class Node(
        val text: String,
        val bounds: IntRect,
        val clickableLike: Boolean = false,
        val isButtonClass: Boolean = false,
        /** 화면 위쪽 0f ~ 아래쪽 1f */
        val bottomRatio: Float = 0f,
        val packageName: String = "",
        /** 1.2.14 수정: `TYPE_APPLICATION_OVERLAY` 창(플로팅 버튼 등)의 노드인지 */
        val isOverlayWindow: Boolean = false,
        /** 1.2.14 수정: 화면 기준으로 비정상(좌상단 캐시·화면 밖·크기 0) 영역으로 판정된 노드인지 */
        val isStaleBounds: Boolean = false,
        /**
         * 1.2.14 v10: 이 글자가 화면에 **실제로 보이는** `node.text` 가 아니라
         * 숨은 이름(`contentDescription`·`hintText`·`paneTitle`·`stateDescription`)에서 온 것인지.
         *
         * 매칭은 보이는 글씨(`hiddenName == false`)를 1순위로 선별하고, 보이는 글씨 후보가
         * 하나도 없을 때만 숨은 이름을 2순위 폴백으로 씁니다.
         */
         val hiddenName: Boolean = false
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

    // ------------------------------------------------------------------ 비정상(캐시 잔여) 영역

    /** (0,0) 좌상단 캐시로 볼 수 있는 시작 위치 허용 오차(px). */
    private const val STALE_ORIGIN_PX = 8

    /** (0,0)에 붙어 있는 캐시 잔여로 보는 최대 크기(px). */
    private const val STALE_MAX_SIZE_PX = 40

    /** (0,0)에서 시작해 이 좌표 안에 완전히 들어오는 극소 영역도 캐시 잔여로 봅니다(px). */
    private const val STALE_MAX_EDGE_PX = 48

    /**
     * 실제로 터치할 수 있는 정상 버튼의 최소 크기(px, 48dp ≈ 120px).
     * 이 크기 이상인 버튼은 좌상단에 있어도 절대 캐시 잔여로 제외하지 않습니다.
     */
    private const val MIN_TOUCHABLE_BUTTON_PX = 120

    /**
     * 1.2.14 v6 수정: 크기가 없거나(width/height <= 0), 화면 밖이거나,
     * 또는 화면 좌상단 (0,0)에 붙은 **극소 영역**만 비정상(캐시 잔여)으로 봅니다.
     *
     * 1.2.14 v5까지는 화면 비율 기준(가로 12%·세로 8% 이내의 좌상단 + 화면의 절반 이하 크기)으로
     * 판단해서, 일반 앱 상단 툴바의 뒤로·메뉴·저장 버튼까지 캐시로 제외되는 문제가 있었습니다.
     * 이제는 (0,0)에 붙은 작은 영역(가로·세로 40px 이하 또는 right·bottom 48px 이하)만 캐시로 보고,
     * 실제 터치 가능한 최소 크기(48dp ≈ 120px 이상)의 버튼은 제외하지 않습니다.
     *
     * 삼성 One UI 접근성 캐시가 오버레이 창의 노드를 엉뚱한 좌상단 좌표로 돌려줄 때가 있어,
     * 일반 앱(One UI Home 등)에서는 이런 노드를 안전하게 제외하고, 오버레이 창 중복에서는
     * "정상 좌표"를 고르는 우선순위에 씁니다.
     */
    fun isSuspiciousStaleBounds(
        bounds: IntRect,
        screenWidth: Int = 0,
        screenHeight: Int = 0
    ): Boolean {
        if (bounds.isEmpty) return true
        if (bounds.right <= 0 || bounds.bottom <= 0) return true
        if (screenWidth > 0 && bounds.left >= screenWidth) return true
        if (screenHeight > 0 && bounds.top >= screenHeight) return true
        // 1.2.14 v6 수정: 정상 크기(48dp ≈ 120px 이상) 버튼은 좌상단에 있어도 제외하지 않습니다.
        if (bounds.width >= MIN_TOUCHABLE_BUTTON_PX && bounds.height >= MIN_TOUCHABLE_BUTTON_PX) {
            return false
        }
        if (bounds.left > STALE_ORIGIN_PX || bounds.top > STALE_ORIGIN_PX) return false
        val tinyBox = bounds.width <= STALE_MAX_SIZE_PX && bounds.height <= STALE_MAX_SIZE_PX
        val tinyCorner = bounds.right <= STALE_MAX_EDGE_PX && bounds.bottom <= STALE_MAX_EDGE_PX
        return tinyBox || tinyCorner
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

    /**
     * 1.2.14 수정: 두 노드 영역이 실질적으로 **같은 버튼 하나**(바깥 컨테이너 + 안쪽 글자 등)를 가리키는지 봅니다.
     *
     * - 한쪽이 다른 쪽을 포함하거나 겹친 면적이 작은 쪽 면적의 절반 이상이면 같은 버튼 영역입니다.
     * - 겹치지 않아도 중심 거리가 큰 쪽 폭·높이의 절반 이내(최소 24px)면 같은 영역으로 봅니다.
     *   기기 해상도(밀도)마다 픽셀 값이 달라지므로 고정 24px 대신 영역 크기 비율로 판단합니다.
     *
     * 서로 떨어져 있는 같은 이름 버튼(배달 요청 1/2/3의 `수락` 등)은 겹치지도, 중심이 가깝지도 않아
     * 여전히 서로 다른 버튼으로 구분됩니다.
     */
    fun sameButtonArea(a: IntRect, b: IntRect): Boolean {
        if (a.isEmpty || b.isEmpty) {
            val dx = kotlin.math.abs(a.centerX - b.centerX)
            val dy = kotlin.math.abs(a.centerY - b.centerY)
            return dx < 24f && dy < 24f
        }
        // 1) 겹침·포함: 겹친 면적이 작은 쪽 면적의 절반 이상 (한쪽이 다른 쪽을 포함하면 자동으로 참)
        val overlapL = maxOf(a.left, b.left)
        val overlapT = maxOf(a.top, b.top)
        val overlapR = minOf(a.right, b.right)
        val overlapB = minOf(a.bottom, b.bottom)
        if (overlapR > overlapL && overlapB > overlapT) {
            val overlap = (overlapR - overlapL).toLong() * (overlapB - overlapT).toLong()
            val smaller = minOf(
                a.width.toLong() * a.height.toLong(),
                b.width.toLong() * b.height.toLong()
            )
            if (smaller > 0L && overlap * 2L >= smaller) return true
        }
        // 2) 중심 거리가 큰 쪽 폭·높이의 절반 이내
        val dx = kotlin.math.abs(a.centerX - b.centerX)
        val dy = kotlin.math.abs(a.centerY - b.centerY)
        val halfW = maxOf(a.width, b.width) * 0.5f
        val halfH = maxOf(a.height, b.height) * 0.5f
        return dx <= maxOf(halfW, 24f) && dy <= maxOf(halfH, 24f)
    }

    /** 같은 버튼 영역으로 합칠 때 클릭 가능한 바깥 컨테이너·버튼 노드를 우선합니다. */
    private fun preferForSameButton(candidate: Node, current: Node): Boolean {
        // 1.2.14 v10: 같은 글자·같은 버튼이면 화면에 보이는 글씨(node.text)를 숨은 이름보다 우선합니다.
        if (candidate.hiddenName != current.hiddenName) return !candidate.hiddenName
        if (candidate.clickableLike != current.clickableLike) return candidate.clickableLike
        if (candidate.isButtonClass != current.isButtonClass) return candidate.isButtonClass
        return false
    }

    /**
     * 1.2.14 수정: 같은 오버레이 앱(`isOverlayWindow == true`)의 같은 글자는 삼성 One UI 접근성 캐시 때문에
     * bounds가 서로 멀리 어긋나 잡혀도 **같은 버튼 하나**입니다(pkg + 정규화 텍스트 동일).
     */
    fun sameOverlayButton(a: Node, b: Node): Boolean =
        a.isOverlayWindow && b.isOverlayWindow &&
            a.packageName.isNotEmpty() && a.packageName == b.packageName &&
            normalize(a.text) == normalize(b.text)

    /**
     * 같은 오버레이 버튼 후보 중 남길 하나를 고르는 우선순위:
     * 클릭 가능 > 화면 안 정상 좌표(비정상 좌상단 캐시 아님) > 높은 점수 > Button 클래스.
     */
    private fun preferOverlayDuplicate(candidate: NodeMatch, current: NodeMatch): Boolean {
        // 1.2.14 v10: 같은 오버레이 버튼이면 화면에 보이는 글씨(node.text)를 숨은 이름보다 우선합니다.
        if (candidate.node.hiddenName != current.node.hiddenName) return !candidate.node.hiddenName
        if (candidate.node.clickableLike != current.node.clickableLike) return candidate.node.clickableLike
        val candPlausible = !candidate.node.isStaleBounds && !candidate.node.bounds.isEmpty
        val curPlausible = !current.node.isStaleBounds && !current.node.bounds.isEmpty
        if (candPlausible != curPlausible) return candPlausible
        if (candidate.score != current.score) return candidate.score > current.score
        if (candidate.node.isButtonClass != current.node.isButtonClass) return candidate.node.isButtonClass
        return false
    }

    /** 중복 선택이 떴을 때 진단 기록에 남길 한 줄: pkg · text · overlay/app */
    fun describeMatchForTelemetry(node: Node): String =
        "${node.packageName.ifEmpty { "?" }} · ${node.text.trim()} · ${if (node.isOverlayWindow) "overlay" else "app"}"

    /**
     * 말한 글자(query)와 맞는 노드를 점수 높은 순서로 돌려줍니다.
     * 같은 버튼 영역에서 같은 글자가 겹쳐 나온 것(바깥 컨테이너 contentDescription + 안쪽 TextView text,
     * 또는 text + contentDescription)은 하나로 합칩니다.
     *
     * 1.2.14 수정:
     *  - 같은 오버레이 앱의 같은 글자는 bounds가 어긋나 있어도 하나로 합칩니다(One UI 캐시 중복 방지).
     *  - 일반 앱 창의 비정상(좌상단 캐시·크기 0) 노드는 매칭에서 제외합니다(안전선).
     */
    fun rankMatches(query: String, nodes: List<Node>): List<NodeMatch> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val raw = ArrayList<NodeMatch>()
        nodes.forEachIndexed { index, node ->
            if (node.bounds.isEmpty) return@forEachIndexed
            if (!node.isOverlayWindow && node.isStaleBounds) return@forEachIndexed
            val scored = scoreNode(q, node) ?: return@forEachIndexed
            raw.add(NodeMatch(index, node, scored.first, scored.second, q))
        }
        // 1.2.14 v10: 화면에 실제로 보이는 글씨(node.text)와 일치하는 후보를 1순위로 선별합니다.
        // 보이는 글씨 후보가 하나도 없을 때만 숨은 이름(contentDescription 만 있는 순수 아이콘 버튼)을
        // 2순위 폴백으로 씁니다. (글씨 안 보이는 홈 화면 폴더가 엉뚱하게 열리는 것을 막고,
        //  바로 손전등 같은 아이콘 버튼은 그대로 눌리게 합니다.)
        val visibleMatches = raw.filter { !it.node.hiddenName }
        val pool = if (visibleMatches.isNotEmpty()) visibleMatches else raw
        val sorted = pool.sortedWith(
            compareByDescending<NodeMatch> { it.score }
                .thenBy { if (it.tier == Tier.EXACT) 0 else if (it.tier == Tier.CONTAINS_SHORT) 1 else 2 }
                .thenByDescending { it.node.bottomRatio }
        )
        // 1.2.14 수정: 같은 등급에 비-SystemUI 노드가 있으면 삼성 상태바·알림의 SystemUI 노드는 제외합니다.
        // (퀵패널만 열려 SystemUI 노드뿐일 때는 그대로 유지 → 기존처럼 클릭)
        val candidates = dropSystemUiWhenOtherInSameTier(sorted)
        // 같은 버튼 영역에서 같은 글자가 겹쳐 나온 것(text + contentDescription, 부모 + 자식)은 하나만 남깁니다.
        val kept = ArrayList<NodeMatch>(candidates.size)
        for (m in candidates) {
            val dupIndex = kept.indexOfFirst { current ->
                if (sameOverlayButton(current.node, m.node)) return@indexOfFirst true
                normalize(current.node.text) == normalize(m.node.text) &&
                    sameButtonArea(current.node.bounds, m.node.bounds)
            }
            if (dupIndex >= 0) {
                val current = kept[dupIndex]
                val keepNew = if (sameOverlayButton(current.node, m.node)) {
                    preferOverlayDuplicate(m, current)
                } else {
                    preferForSameButton(m.node, current.node)
                }
                if (keepNew) kept[dupIndex] = m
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
        // 1.2.14 수정: rankMatches 를 거치지 않은 목록이어도 같은 등급의 비-SystemUI 노드가 있으면
        // SystemUI 노드를 중복 후보에서 제외합니다(비-SystemUI 노드가 없을 때만 폴백 유지).
        val candidates = dropSystemUiWhenOtherInSameTier(matches)
        if (candidates.isEmpty()) return emptyList()
        val best = candidates.first()
        val distinct = ArrayList<NodeMatch>()
        for (m in candidates) {
            if (m.tier != best.tier) continue
            if (distinct.none {
                    sameOverlayButton(it.node, m.node) || sameButtonArea(it.node.bounds, m.node.bounds)
                }
            ) {
                distinct.add(m)
                if (distinct.size >= max) break
            }
        }
        return if (distinct.size >= 2) distinct else emptyList()
    }

    private val CHOICE_WORDS: List<Pair<Int, Set<String>>> = listOf(
        0 to setOf("하나", "첫번째", "첫째", "한번째"),
        1 to setOf("둘", "두번째", "둘째"),
        2 to setOf("셋", "세번째", "셋째")
    )

    /** 공백·문장부호를 기준으로 끊은 단어 토큰(한글·영문·숫자만 남김). */
    private fun choiceTokens(heard: String): List<String> {
        val tokens = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in heard.lowercase()) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch)
            } else if (sb.isNotEmpty()) {
                tokens.add(sb.toString())
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) tokens.add(sb.toString())
        return tokens
    }

    private fun choiceIndexWord(token: String): Int? {
        for ((index, words) in CHOICE_WORDS) {
            if (token in words) return index
        }
        return null
    }

    /** 1.2.14 v10: 중복 선택(`하나`/`둘`/`셋`) 세션에서 ``취소``·`닫기`·`그만`·`아니` 로 바로 닫습니다. */
    val CHOICE_CANCEL_WORDS: Set<String> = setOf("취소", "닫기", "그만", "아니")

    /**
     * 1.2.14 v10: 중복 선택 배지가 떠 있는 동안 `"취소"` · `"닫기"` · `"그만"` · `"아니"` 라고 하면
     * 즉시 배지를 닫고 선택 세션을 취소합니다. 공백·문장부호로 끊은 **정확한 단어 토큰**만 받습니다.
     */
    fun isChoiceCancel(heard: String): Boolean {
        val tokens = choiceTokens(heard)
        if (tokens.isEmpty()) return false
        if (tokens.any { it in CHOICE_CANCEL_WORDS }) return true
        // "취소해" 처럼 바로 뒤에 붙은 부사형도 같은 뜻으로 봅니다.
        return tokens.any { t -> CHOICE_CANCEL_WORDS.any { w -> t == w + "요" || t == w + "해" } }
    }

    /**
     * `하나 / 둘 / 셋`, `첫번째 / 두번째 / 세번째`(첫째·둘째·셋째 포함) → 0-based 위치. 아니면 null.
     *
     * 1.2.14 검토 수정: 공백·문장부호로 끊은 **정확한 단어 토큰**만 받습니다.
     * 예전처럼 `normalize` 결과에서 부분 문자열을 찾으면 "하나요?" 같은 문장이 "하나" 로 잡혀
     * 중복 선택을 잘못 고르는 문제가 있었습니다. `일번 / 이번` 거부는 그대로 유지합니다.
     * "첫 번째" 처럼 띄어 쓴 순서 말은 인접한 두 토큰을 합쳐(`첫` + `번째`) 하나의 단어로 봅니다.
     */
    fun parseChoiceIndex(heard: String): Int? {
        val tokens = choiceTokens(heard)
        if (tokens.isEmpty()) return null
        var i = 0
        while (i < tokens.size) {
            choiceIndexWord(tokens[i])?.let { return it }
            if (i + 1 < tokens.size) {
                choiceIndexWord(tokens[i] + tokens[i + 1])?.let { return it }
            }
            i++
        }
        return null
    }

    /** 넓고 낮은 가로 슬라이더 영역인지 (문구 없이도 밀기 대상으로 볼지) */
    fun isHorizontalSliderArea(bounds: IntRect, screenWidth: Float, screenHeight: Float): Boolean {
        if (screenWidth <= 0f || screenHeight <= 0f || bounds.isEmpty) return false
        return bounds.width >= screenWidth * 0.45f &&
            bounds.height in 1..(screenHeight * 0.30f).toInt().coerceAtLeast(1)
    }

    /**
     * 화면 폭 45% 이상·높이 30% 이하인 넓고 낮은 영역을 실제로 **스와이프 대상**으로 볼지 판단합니다.
     *
     * 1.2.14 검토 수정: 하단 전체폭 `수락` 버튼처럼 영역만 넓고 낮은 일반 버튼(`Button` 클래스 또는
     * 클릭 가능한 노드)인데 슬라이드 문구("밀어서/슬라이드/밀기" 등)가 없으면 스와이프로 오판하지 않고
     * 일반 탭으로 처리하도록 제외합니다.
     */
    fun shouldTreatAsSliderArea(
        node: Node,
        screenWidth: Float,
        screenHeight: Float,
        hasSlideText: Boolean
    ): Boolean {
        if (!isHorizontalSliderArea(node.bounds, screenWidth, screenHeight)) return false
        val looksLikeButton = node.isButtonClass || node.clickableLike
        if (looksLikeButton && !hasSlideText) return false
        return true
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

    // ------------------------------------------------------------------ 1.2.14: 내장 방향·시스템 명령

    /** 화면에서 정해진 동작을 하는 내장 음성 명령. */
    enum class VoiceBuiltin {
        /** 정보 올리기 — 손가락 아래(72%)→위(28%) 스와이프로 아래 내용을 위로 올림 */
        SCROLL_UP,
        /** 정보 내리기 — 손가락 위(28%)→아래(72%) 스와이프로 위 내용을 아래로 내림 */
        SCROLL_DOWN,
        /** 손가락 오른쪽(72%)→왼쪽(28%) 스와이프 */
        SWIPE_LEFT,
        /** 손가락 왼쪽(28%)→오른쪽(72%) 스와이프 */
        SWIPE_RIGHT,
        /** GLOBAL_ACTION_BACK (뒤로가기) */
        BACK,
        /** 1.2.14 v8: GLOBAL_ACTION_HOME (홈으로) */
        HOME,
        /** 1.2.14 v8: GLOBAL_ACTION_RECENTS (최근 앱) */
        RECENTS,
        /** 1.2.14 v8: GLOBAL_ACTION_NOTIFICATIONS (알림창) */
        NOTIFICATIONS,
        /** 1.2.14 v11: 지금 화면의 글씨 없는 아이콘 버튼의 숨은 이름(contentDescription)을 즉시 보여 줍니다. */
        INSPECT_BUTTONS
    }

    /** 1.2.14 v8: 내장 시스템 동작(전역 동작) 종류 — Android 상수는 호출자(VoiceActionEngine)가 매핑합니다. */
    enum class GlobalAction { BACK, HOME, RECENTS, NOTIFICATIONS }

    /** 말한 내장 명령이 전역 동작(뒤로·홈·최근 앱·알림창)이면 그 종류를, 스와이프 명령이면 null 을 돌려줍니다. */
    fun globalActionFor(action: VoiceBuiltin): GlobalAction? = when (action) {
        VoiceBuiltin.BACK -> GlobalAction.BACK
        VoiceBuiltin.HOME -> GlobalAction.HOME
        VoiceBuiltin.RECENTS -> GlobalAction.RECENTS
        VoiceBuiltin.NOTIFICATIONS -> GlobalAction.NOTIFICATIONS
        VoiceBuiltin.SCROLL_UP, VoiceBuiltin.SCROLL_DOWN,
        VoiceBuiltin.SWIPE_LEFT, VoiceBuiltin.SWIPE_RIGHT,
        VoiceBuiltin.INSPECT_BUTTONS -> null
    }

    /** 내장 스와이프 좌표 비율 — 세로 스크롤은 화면 가로 중앙, 세로 72%↔28%. */
    const val BUILTIN_SCROLL_START_Y = 0.72f
    const val BUILTIN_SCROLL_END_Y = 0.28f

    /** 가로 스와이프는 화면 세로 중앙, 가로 72%↔28%. */
    const val BUILTIN_SIDEWAYS_START_X = 0.72f
    const val BUILTIN_SIDEWAYS_END_X = 0.28f

    /**
     * 내장 명령 별칭 — **정확 토큰 일치**만 받습니다(공백·문장부호 제거, 소문자).
     * "위로 가는 길" / "올려다봐" 같은 문장은 내장 명령이 아니라 화면 글자 매칭으로 넘어갑니다.
     */
    private val BUILTIN_ALIASES: Map<String, VoiceBuiltin> = buildMap {
        fun add(action: VoiceBuiltin, vararg phrases: String) {
            for (p in phrases) put(normalize(p), action)
        }
        // 정보 올리기: 아래 내용을 위로 올려 보기 = 손가락 아래→위
        // 1.2.14 v14: 구어체 `위로요`·`올려요` 보강
        add(
            VoiceBuiltin.SCROLL_UP,
            "위로", "위", "올려", "올리기", "위로 올려", "스크롤 업", "올려줘", "위로 올려줘",
            "위로요", "올려요"
        )
        // 정보 내리기: 위 내용을 아래로 내려 보기 = 손가락 위→아래
        // 1.2.14 v14: 구어체 `아래로요`·`내려요` 보강
        add(
            VoiceBuiltin.SCROLL_DOWN,
            "아래로", "아래", "내려", "내리기", "아래로 내려", "스크롤 다운", "내려줘", "아래로 내려줘",
            "아래로요", "내려요"
        )
        add(VoiceBuiltin.SWIPE_LEFT, "왼쪽", "왼쪽으로")
        add(VoiceBuiltin.SWIPE_RIGHT, "오른쪽", "오른쪽으로")
        add(VoiceBuiltin.BACK, "뒤로", "뒤로가기")
        // 1.2.14 v8: 홈·최근 앱·알림창 (GLOBAL_ACTION_HOME · RECENTS · NOTIFICATIONS)
        add(
            VoiceBuiltin.HOME,
            "홈", "홈으로", "홈화면", "홈 화면", "바탕화면", "home"
        )
        add(
            VoiceBuiltin.RECENTS,
            "최근 앱", "최근앱", "멀티태스킹", "앱 전환", "recents"
        )
        add(
            VoiceBuiltin.NOTIFICATIONS,
            "알림창", "알림 내려", "알림창 내려", "notifications"
        )
        // 1.2.14 v11: 화면 버튼의 숨은 이름(contentDescription) 보기 — 말하면 3초 기다리지 않고 바로 스캔합니다.
        add(
            VoiceBuiltin.INSPECT_BUTTONS,
            "버튼 이름", "버튼이름", "이름 보기", "이름보기",
            "버튼 보기", "버튼보기", "숨은 이름", "숨은이름",
            "아이콘 이름", "아이콘이름",
            // 1.2.14 v12: Google 음성인식이 `버튼 이름`을 영어 `button name` / `button` 등으로 받았을 때 대비.
            // 정확 토큰 일치 + 최종 결과(isFinal)에서만 실행하므로 오클릭 위험은 없습니다. (`#38456`)
            "button name", "button names", "buttons", "button", "show buttons", "show names"
        )
    }

    /**
     * 말한 문장이 내장 방향·시스템 명령과 정확히 일치하면 그 동작을 돌려줍니다.
     *
     * 1.2.14 v14 수정 (`#38687`·`#38696`): 짧은 한국어 명령(`위로`·`아래로`·`올려`·`내려`·`뒤로` 등)을
     * 구글 음성인식이 한 번만 말하면 `ERROR_NO_MATCH` 로 흘리고, 두 번 연속 말하면 `"위로 위로"` 처럼
     * 같은 단어를 반복해 받아적는 실기기 현상을 보완합니다.
     *
     * - 공백으로 나눈 토큰이 **2개 이상이고 모두 같은 단어**일 때만 1개 단어로 축약해 [BUILTIN_ALIASES] 를 봅니다.
     *   (`"위로 위로"` → `위로`, `"올려 올려 올려"` → `올려`, `"홈 홈"` → `홈`)
     * - 서로 다른 단어가 섞인 일반 문장(`"위로 가는 길"`, `"위로 아래로"`)이나 다른 단어가 붙은 말(`"올려다봐"`)은
     *   반복으로 보지 않아 절대 매칭하지 않습니다.
     */
    fun builtinFor(heard: String): VoiceBuiltin? {
        val n = normalize(heard)
        if (n.isEmpty()) return null
        BUILTIN_ALIASES[n]?.let { return it }
        val collapsed = repeatedWordCollapse(heard)
        if (collapsed.isNotEmpty() && collapsed != n) {
            return BUILTIN_ALIASES[collapsed]
        }
        return null
    }

    /**
     * 1.2.14 v14: 공백으로 나눈 토큰이 2개 이상이고 **정규화한 모든 토큰이 같은 단어**면 그 단어를 돌려줍니다.
     * 아니면 빈 문자열. (`"위로 위로"` → `"위로"`, `"위로 가는 길"` → `""`, `"위로"` → `""`)
     */
    private fun repeatedWordCollapse(heard: String): String {
        val tokens = heard.trim().split(Regex("\\s+")).map { normalize(it) }.filter { it.isNotEmpty() }
        if (tokens.size < 2) return ""
        val first = tokens.first()
        return if (tokens.all { it == first }) first else ""
    }

    /**
     * 1.2.14 v9: 지금 화면이 **우리 앱(Remote Switch)** 인지 판별합니다(순수 함수).
     *
     * - `activePkg`(실제 활성 창의 패키지, `service.rootInActiveWindow?.packageName`)가 비어 있지 않으면
     *   그것을 기준으로 판단합니다: 우리 패키지와 같을 때만 `true`, 다른 앱이면 `OwnAppState` 폴백 값이
     *   `true`로 굳어 있어도 무조건 `false`(외부 앱 → 정상 실행).
     * - `activePkg`가 null/빈값일 때만 `fallbackForeground`(`OwnAppState.isForeground`)를 씁니다.
     */
    fun isOwnAppPackage(
        activePkg: String?,
        ownPkg: String?,
        fallbackForeground: Boolean
    ): Boolean {
        val active = activePkg?.trim().orEmpty()
        if (active.isEmpty()) return fallbackForeground
        val own = ownPkg?.trim().orEmpty()
        return own.isNotEmpty() && active == own
    }

    /**
     * 1.2.14 v9: 스와이프 진단 한 줄 — 실제로 보낸 좌표와 화면 크기를 그대로 남깁니다.
     * 최근 기록의 note 에 이어 붙어 "어느 좌표로 보냈는데 취소·거부됐는지"를 바로 보여 줍니다.
     */
    fun swipeDebugText(
        sx: Float, sy: Float, ex: Float, ey: Float,
        screenW: Float, screenH: Float
    ): String = "swipe ${sx.roundToInt()},${sy.roundToInt()}→${ex.roundToInt()},${ey.roundToInt()}" +
        " · screen ${screenW.toInt()}x${screenH.toInt()}"

    /** 1.2.14 v9: 스와이프 무시 사유(`points_null`·`same_point` 등) + 좌표 + 화면 크기. */
    fun swipeDebugNote(
        reason: String,
        sx: Float?, sy: Float?, ex: Float?, ey: Float?,
        screenW: Float, screenH: Float
    ): String {
        val screen = "screen ${screenW.toInt()}x${screenH.toInt()}"
        if (sx == null || sy == null || ex == null || ey == null) return "swipe:$reason · $screen"
        return "swipe:$reason ${sx.roundToInt()},${sy.roundToInt()}→${ex.roundToInt()},${ey.roundToInt()} · $screen"
    }

    /**
     * 내장 스와이프의 화면 픽셀 시작·끝 좌표. 전역 동작(BACK·HOME·RECENTS·NOTIFICATIONS)이면 null.
     *
     * 1.2.14 v9: `override`(사용자가 저장한 좌표)가 이 동작의 것이면 그것을 천분율→픽셀로 바꿔 우선 사용하고,
     * 없으면 기존 기본 비율(세로 72%↔28%, 가로 72%↔28%)을 그대로 씁니다.
     */
    fun builtinSwipePoints(
        action: VoiceBuiltin,
        screenWidth: Float,
        screenHeight: Float,
        override: VoiceBuiltinSwipeOverride? = null
    ): Pair<ScreenPoint, ScreenPoint>? {
        if (screenWidth <= 0f || screenHeight <= 0f) return null
        if (override != null && override.action == action) {
            val s = override.start.perMilleToPx(screenWidth, screenHeight)
            val e = override.end.perMilleToPx(screenWidth, screenHeight)
            // 시작·끝이 같은 점이면 제스처가 성립하지 않으므로 기본값으로 되돌립니다.
            if (kotlin.math.abs(e.x - s.x) >= 1f || kotlin.math.abs(e.y - s.y) >= 1f) return s to e
        }
        val cx = screenWidth * 0.5f
        val cy = screenHeight * 0.5f
        return when (action) {
            VoiceBuiltin.SCROLL_UP -> ScreenPoint(cx, screenHeight * BUILTIN_SCROLL_START_Y) to
                ScreenPoint(cx, screenHeight * BUILTIN_SCROLL_END_Y)
            VoiceBuiltin.SCROLL_DOWN -> ScreenPoint(cx, screenHeight * BUILTIN_SCROLL_END_Y) to
                ScreenPoint(cx, screenHeight * BUILTIN_SCROLL_START_Y)
            VoiceBuiltin.SWIPE_LEFT -> ScreenPoint(screenWidth * BUILTIN_SIDEWAYS_START_X, cy) to
                ScreenPoint(screenWidth * BUILTIN_SIDEWAYS_END_X, cy)
            VoiceBuiltin.SWIPE_RIGHT -> ScreenPoint(screenWidth * BUILTIN_SIDEWAYS_END_X, cy) to
                ScreenPoint(screenWidth * BUILTIN_SIDEWAYS_START_X, cy)
            VoiceBuiltin.BACK, VoiceBuiltin.HOME,
            VoiceBuiltin.RECENTS, VoiceBuiltin.NOTIFICATIONS,
            VoiceBuiltin.INSPECT_BUTTONS -> null
        }
    }

    // ------------------------------------------------------------------ 1.2.14: 사용자 커스텀 명령

    /** 사용자가 등록한 커스텀 명령 중 정확히 같은 호출 단어인 첫 항목. 꺼 둔 항목은 건너뜁니다. */
    fun matchCustomCommand(
        heard: String,
        commands: List<VoiceCustomCommand>
    ): VoiceCustomCommand? {
        val n = normalize(heard)
        if (n.isEmpty()) return null
        return commands.firstOrNull { cmd ->
            cmd.enabled && cmd.normalizedPhrase.isNotEmpty() && cmd.normalizedPhrase == n
        }
    }

    /**
     * 화면에서 말한 문장과 **글자가 정확히 같은** 클릭 가능 버튼(clickableLike 또는 Button 클래스).
     * "포함" 일치나 글자만 같은 안내 문구는 제외합니다.
     */
    fun exactClickableMatches(heard: String, nodes: List<Node>): List<NodeMatch> =
        rankMatches(heard, nodes).filter { match ->
            match.tier == Tier.EXACT && (match.node.clickableLike || match.node.isButtonClass)
        }

    // ------------------------------------------------------------------ 1.2.14 v6: 최종 결과 전용 · 커스텀 좌표 화면 검증

    /**
     * 1.2.14 v6 수정: 중간 인식값(partial, `isFinal == false`)으로 **실행하면 안 되는** 고정 명령인지 봅니다.
     *
     * 내장 방향·뒤로 명령과 사용자 커스텀 좌표 명령은 말이 아직 바뀌는 중간 결과에서 실행하면
     * 인식이 흔들릴 때 엉뚱한 스크롤·뒤로가기·좌표 탭이 나갑니다. 최종 결과(`onResults`)에서만 실행합니다.
     *
     * 1.2.14 v7 수정: 같은 글자의 화면 버튼(`ScreenButton`)도 중간 결과에서 누르면 인식이 흔들릴 때
     * 같은 이름의 버튼·중복 선택이 잘못 실행될 수 있어, 세 가지 고정 명령 모두 **최종 결과에서만** 실행합니다.
     */
    fun requiresFinalResult(fixed: FixedCommand): Boolean = when (fixed) {
        is FixedCommand.Custom -> true
        is FixedCommand.MacroVoice -> true
        is FixedCommand.HiddenAlias -> true
        is FixedCommand.Builtin -> true
        is FixedCommand.ScreenButton -> true
    }

    /** 1.2.14 v6: 이 고정 명령을 지금(isFinal) 실행해도 되는지 봅니다. */
    fun canExecuteFixedCommand(fixed: FixedCommand, isFinal: Boolean): Boolean =
        isFinal || !requiresFinalResult(fixed)

    /**
     * 1.2.14 v12 수정 (`#38456`): 일반 화면 글자 매칭([resolve]) 결과도 최종 인식 결과(`isFinal == true`)일 때만 실행합니다.
     *
     * `버튼 이름` / `버튼 보기` 를 말하는 도중 중간 인식(`"버튼"`, `"신규…"` 등)이 일반 매칭([resolve])으로 떨어져
     * 화면의 `신규배차` 같은 엉뚱한 버튼을 즉시 탭하던 오클릭을 막습니다. `NoMatch` 는 실행 대상이 아니므로 막을 필요가 없습니다.
     */
    fun requiresFinalResult(resolution: Resolution): Boolean = when (resolution) {
        is Resolution.Match -> true
        is Resolution.Duplicate -> true
        is Resolution.NoMatch -> false
    }

    /** 1.2.14 v12: 이 일반 화면 매칭 결과를 지금(isFinal) 실행해도 되는지 봅니다. */
    fun canExecuteResolution(resolution: Resolution, isFinal: Boolean): Boolean =
        isFinal || !requiresFinalResult(resolution)

    /**
     * 1.2.14 v12 수정 (`#38505`): 내장 스와이프·전역 명령을 자사 앱(Remote Switch) 화면에서도 실행해도 되는지 봅니다.
     *
     * 보이스 탭 안에서 직접 `올려`/`내려`/`뒤로` 등을 시험할 때 자사 앱 차단에 걸리지 않도록
     * 스와이프 4종·전역 동작 4종은 허용하고, 화면 스캔을 하는 `INSPECT_BUTTONS` 만 자사 앱 보호를 유지합니다.
     * (버튼 클릭 `execute`·커스텀 좌표 `executeCustom` 의 자사 앱 차단은 그대로입니다.)
     */
    fun isBuiltinAllowedInOwnApp(action: VoiceBuiltin): Boolean = when (action) {
        VoiceBuiltin.INSPECT_BUTTONS -> false
        VoiceBuiltin.SCROLL_UP, VoiceBuiltin.SCROLL_DOWN,
        VoiceBuiltin.SWIPE_LEFT, VoiceBuiltin.SWIPE_RIGHT,
        VoiceBuiltin.BACK, VoiceBuiltin.HOME,
        VoiceBuiltin.RECENTS, VoiceBuiltin.NOTIFICATIONS -> true
    }

    /** 커스텀 좌표 명령의 저장 화면 크기와 지금 화면이 맞는지 판정 결과. */
    enum class CustomScreenCheck {
        /** 저장 당시 화면 크기와 지금 화면이 같거나 허용 범위 안 */
        OK,
        /** 저장 당시 화면 크기를 기록하지 않은 예전 저장분(0 이하) — 실행하지 않고 좌표를 다시 저장하도록 안내 */
        LEGACY_UNSPECIFIED,
        /** 지금 화면 크기를 알 수 없음 — 실행하지 않음 */
        CURRENT_SIZE_UNKNOWN,
        /** 세로↔가로 방향이 바뀜 */
        ORIENTATION_CHANGED,
        /** 방향은 같지만 크기가 크게 달라짐 */
        SIZE_CHANGED
    }

    /** 저장 화면과 현재 화면의 가로·세로 크기 차이 허용 비율. */
    const val CUSTOM_SCREEN_SIZE_TOLERANCE = 0.25f

    /**
     * 1.2.14 v6: 커스텀 좌표 명령을 지금 화면에서 실행해도 되는지 봅니다.
     *
     * - 저장 당시 화면 크기(`screenWidth`/`screenHeight`)를 기록하지 않은 예전 저장분(0 이하)은
     *   1.2.14 v7부터 **자동 실행하지 않고** 좌표를 다시 저장하도록 안내합니다
     *   (`LEGACY_UNSPECIFIED` — 실행 거부).
     * - 지금 화면 크기를 알 수 없을 때도 실행하지 않습니다(`CURRENT_SIZE_UNKNOWN`).
     * - 세로/가로 방향이 바뀌었거나 크기가 25% 넘게 달라지면 실행하지 않고 안내합니다.
     */
    fun checkCustomCommandScreen(
        recordedWidth: Int,
        recordedHeight: Int,
        currentWidth: Float,
        currentHeight: Float
    ): CustomScreenCheck {
        if (recordedWidth <= 0 || recordedHeight <= 0) return CustomScreenCheck.LEGACY_UNSPECIFIED
        if (currentWidth <= 0f || currentHeight <= 0f) return CustomScreenCheck.CURRENT_SIZE_UNKNOWN
        val recordedLandscape = recordedWidth > recordedHeight
        val currentLandscape = currentWidth > currentHeight
        if (recordedLandscape != currentLandscape) return CustomScreenCheck.ORIENTATION_CHANGED
        val dw = kotlin.math.abs(currentWidth - recordedWidth) / recordedWidth.toFloat()
        val dh = kotlin.math.abs(currentHeight - recordedHeight) / recordedHeight.toFloat()
        if (dw > CUSTOM_SCREEN_SIZE_TOLERANCE || dh > CUSTOM_SCREEN_SIZE_TOLERANCE) {
            return CustomScreenCheck.SIZE_CHANGED
        }
        return CustomScreenCheck.OK
    }

    /** 1.2.14 v7: 화면 검증 결과가 실행 허용인지 — 저장 화면 크기와 일치(OK)일 때만 허용합니다. */
    fun isCustomScreenCheckAllowed(check: CustomScreenCheck): Boolean =
        check == CustomScreenCheck.OK

    // ------------------------------------------------------------------ 1.2.14 v7: 오버레이 창 판별

    /** `AccessibilityWindowInfo.TYPE_SYSTEM` */
    const val WINDOW_TYPE_SYSTEM = 3
    /** `AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY` */
    const val WINDOW_TYPE_ACCESSIBILITY_OVERLAY = 4
    /** `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` */
    const val WINDOW_TYPE_APPLICATION_OVERLAY = 2038

    /**
     * 1.2.14 v7 수정: 이 창이 앱 오버레이(플로팅 버튼 등) 창인지 판별합니다.
     *
     * 안드로이드의 `AccessibilityWindowInfo.getType()` 은 `TYPE_APPLICATION_OVERLAY`(2038) 창을
     * `TYPE_SYSTEM`(3)으로 바꿔 보고합니다. 그래서 `TYPE_SYSTEM` 이면서 SystemUI(상태바·내비게이션바)도
     * 아니고 `android` 패키지(시스템 권한 다이얼로그)도 아닐 때만 제3자 오버레이 창으로 봅니다.
     * `android` 패키지의 권한 다이얼로그(`허용` 버튼 등)를 오버레이로 잘못 분류하면 일반 앱 창으로 취급돼야 할
     * 노드가 오버레이 전용 규칙(캐시 제외 면제 등)을 받게 되므로 명시적으로 제외합니다.
     */
    fun isOverlayWindowType(windowType: Int, packageName: String): Boolean {
        if (windowType == WINDOW_TYPE_ACCESSIBILITY_OVERLAY) return true
        if (windowType == WINDOW_TYPE_APPLICATION_OVERLAY) return true
        if (windowType == WINDOW_TYPE_SYSTEM &&
            !isSystemUiPackage(packageName) &&
            packageName != "android"
        ) return true
        return false
    }

    // ------------------------------------------------------------------ 1.2.14 v13: 숨은 이름 별칭

    /**
     * 1.2.14 v13: 별칭의 앱 제한과 지금 화면 패키지가 맞는지 봅니다.
     * - `packageName` 이 비어 있으면 **모든 앱 공통** → 항상 true.
     * - 값이 있으면 지금 화면의 활성 패키지(`activePackage`)와 정확히 같을 때만 true.
     */
    fun aliasPackageMatches(alias: VoiceHiddenAlias, activePackage: String?): Boolean {
        val pkg = alias.packageName.trim()
        if (pkg.isEmpty()) return true
        return pkg == activePackage?.trim().orEmpty()
    }

    /**
     * 1.2.14 v13: 말한 문장과 정확히 같은(정규화 기준) **숨은 이름 별칭**을 모두 고릅니다.
     *
     * - 꺼 둔 별칭(`enabled == false`)은 건너뜁니다.
     * - 앱 제한 별칭(`packageName` 값 있음)이 지금 화면 패키지와 맞으면 앱 공통 별칭보다 앞에 둡니다.
     */
    fun matchHiddenAliases(
        heard: String,
        aliases: List<VoiceHiddenAlias>,
        activePackage: String?
    ): List<VoiceHiddenAlias> {
        val n = normalize(heard)
        if (n.isEmpty()) return emptyList()
        val matches = aliases.filter { alias ->
            alias.enabled &&
                alias.normalizedPhrase.isNotEmpty() &&
                alias.normalizedPhrase == n &&
                aliasPackageMatches(alias, activePackage)
        }
        if (matches.isEmpty()) return emptyList()
        // 앱 제한 별칭(지금 앱과 일치)을 먼저, 모든 앱 공통 별칭을 뒤에 둡니다.
        val appSpecific = matches.filter { !it.isAllApps }
        val common = matches.filter { it.isAllApps }
        return appSpecific + common
    }

    /** 1.2.14 v13: 말한 문장과 정확히 같은 첫 별칭 하나(앱 제한 일치 우선). */
    fun matchHiddenAlias(
        heard: String,
        aliases: List<VoiceHiddenAlias>,
        activePackage: String?
    ): VoiceHiddenAlias? = matchHiddenAliases(heard, aliases, activePackage).firstOrNull()

    /**
     * 1.2.14 v13: 별칭의 대상 이름(`targetHiddenName`)과 일치하는 **지금 스캔된 노드**를 찾습니다.
     *
     * - 사용자가 직접 지정한 별칭이므로 `hiddenName == true`(contentDescription 등 숨은 이름) 노드도
     *   정상 허용합니다. 보이는 글씨(`node.text`)든 숨은 이름이든 정규화 후 같은 글자면 후보입니다.
     * - 보이는 글씨와 숨은 이름이 같은 버튼 영역이면 하나로 합치고, 서로 다른 영역이 2개 이상이면
     *   중복 선택(`하나 / 둘 / 셋` — [Resolution.Duplicate])으로 돌려줍니다.
     * - 지금 화면에 해당 노드가 없으면 [Resolution.NoMatch].
     */
    fun resolveHiddenAlias(alias: VoiceHiddenAlias, nodes: List<Node>): Resolution {
        val target = alias.normalizedTarget
        if (target.isEmpty()) return Resolution.NoMatch
        val raw = ArrayList<NodeMatch>()
        nodes.forEachIndexed { index, node ->
            if (node.bounds.isEmpty) return@forEachIndexed
            if (!node.isOverlayWindow && node.isStaleBounds) return@forEachIndexed
            val nt = normalize(node.text)
            if (nt.isEmpty() || nt != target) return@forEachIndexed
            // 사용자가 별칭으로 직접 고른 버튼 — 같은 글자면 숨은 이름(hiddenName=true)도 그대로 허용합니다.
            val score = 1000.0 +
                (if (node.clickableLike) 120.0 else 0.0) +
                (if (node.isButtonClass) 40.0 else 0.0) +
                node.bottomRatio * 20.0
            raw.add(NodeMatch(index, node, score, Tier.EXACT, target))
        }
        if (raw.isEmpty()) return Resolution.NoMatch
        val sorted = raw.sortedWith(
            compareByDescending<NodeMatch> { it.score }
                .thenByDescending { it.node.bottomRatio }
        )
        val candidates = dropSystemUiWhenOtherInSameTier(sorted)
        val kept = ArrayList<NodeMatch>(candidates.size)
        for (m in candidates) {
            val dupIndex = kept.indexOfFirst { current ->
                if (sameOverlayButton(current.node, m.node)) return@indexOfFirst true
                normalize(current.node.text) == normalize(m.node.text) &&
                    sameButtonArea(current.node.bounds, m.node.bounds)
            }
            if (dupIndex >= 0) {
                val current = kept[dupIndex]
                val keepNew = if (sameOverlayButton(current.node, m.node)) {
                    preferOverlayDuplicate(m, current)
                } else {
                    preferForSameButton(m.node, current.node)
                }
                if (keepNew) kept[dupIndex] = m
                continue
            }
            kept.add(m)
        }
        val dups = duplicateChoices(kept)
        if (dups.size >= 2) {
            return Resolution.Duplicate(dups, forceSwipe = false, heard = alias.spokenPhrase)
        }
        return Resolution.Match(kept.first(), forceSwipe = false, heard = alias.spokenPhrase)
    }

    /** 고정 명령 판정 결과. */
    sealed interface FixedCommand {
        /** 사용자 커스텀 명령(최우선) */
        data class Custom(val command: VoiceCustomCommand, val heard: String) : FixedCommand
        /**
         * 1.2.14 v17: 음성 명령어(`voiceTrigger`)가 붙은 보드 매크로 — 커스텀 명령 다음 우선.
         * 매칭되면 [com.jdene.riderremote.service.GestureRunner] 의 기존 매크로 실행 경로를 그대로 탑니다.
         */
        data class MacroVoice(
            val binding: MacroBinding,
            val alias: String,
            val heard: String
        ) : FixedCommand
        /** 1.2.14 v13: 숨은 이름 별칭 — 말한 단어(`spokenPhrase`)로 화면의 `targetHiddenName` 버튼을 누름 */
        data class HiddenAlias(
            val alias: VoiceHiddenAlias,
            val resolution: Resolution,
            val heard: String
        ) : FixedCommand
        /** 내장 방향·시스템 명령 */
        data class Builtin(val action: VoiceBuiltin, val heard: String) : FixedCommand
        /** 내장 명령과 같은 글자의 클릭 버튼이 화면에 정확히 있을 때 → 그 버튼을 누름(또는 중복 선택) */
        data class ScreenButton(val resolution: Resolution, val heard: String) : FixedCommand
    }

    /**
     * 우선순위대로 고정 명령을 판정합니다.
     *
     *  1. 사용자 커스텀 음성 명령 — 후보를 순서대로 보며 정확 토큰 일치.
     *  1.5. 1.2.14 v17: 매크로 음성 명령([MacroBinding.voiceTrigger]) — 커스텀 명령 다음,
     *     숨은 이름 별칭·내장 명령·화면 글자 매칭보다 우선합니다. 지금 앱이 대상인 매크로를 먼저,
     *     없으면 모든 앱 공통 매크로를 씁니다(`MacroVoiceTriggerPolicy.match`). `VOICE` 매크로는 제외.
     *  2. 1.2.14 v13: 숨은 이름 별칭([VoiceHiddenAlias]) — 지금 화면 패키지와 일치(또는 모든 앱 공통)하고
     *     말한 단어(`spokenPhrase`)가 정규화 정확 일치하면 그 별칭의 `targetHiddenName` 노드를 찾습니다.
     *  3. 내장 방향·시스템 명령 — 후보를 순서대로 보며 정확 토큰 일치.
     *     단, 화면에 **같은 글자의 클릭 가능 버튼**이 정확히 하나 이상 있으면 내장 동작(스크롤/뒤로)보다
     *     그 버튼 누르기를 우선합니다. (예: 화면에 `위로` 버튼이 보이면 "위로" 라고 말했을 때 그 버튼을 누름.
     *     글자만 같은 안내 문구·제목은 버튼이 아니므로 내장 스크롤이 그대로 동작합니다.)
     *     같은 글자 버튼이 여러 개면 기존 중복 선택(`하나/둘/셋`)으로 넘깁니다.
     *  4. 해당 없으면 null → 호출자가 화면 글자 동적 매칭([resolve])으로 넘어갑니다.
     *
     * 위 결과는 모두 [requiresFinalResult] 에 따라 최종 인식 결과(`isFinal == true`)일 때만 실행합니다.
     */
    fun resolveFixedCommand(
        candidates: List<String>,
        commands: List<VoiceCustomCommand>,
        nodes: List<Node>,
        hiddenAliases: List<VoiceHiddenAlias> = emptyList(),
        activePackage: String? = "",
        voiceMacroBindings: List<MacroBinding> = emptyList()
    ): FixedCommand? {
        val cleaned = candidates.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { normalize(it) }
        if (cleaned.isEmpty()) return null

        // 1) 사용자 커스텀 명령
        for (c in cleaned) {
            matchCustomCommand(c, commands)?.let { return FixedCommand.Custom(it, c) }
        }

        // 1.5) 1.2.14 v17: 매크로 음성 명령 — 정확 일치(공백 제거·소문자)만, 지금 앱 대상 매크로 우선
        if (voiceMacroBindings.isNotEmpty()) {
            for (c in cleaned) {
                MacroVoiceTriggerPolicy.match(c, voiceMacroBindings, activePackage)?.let { matched ->
                    return FixedCommand.MacroVoice(matched.binding, matched.alias, c)
                }
            }
        }

        // 2) 1.2.14 v13: 숨은 이름 별칭 (앱 패키지 일치 + 말한 단어 정규화 정확 일치)
        if (hiddenAliases.isNotEmpty()) {
            for (c in cleaned) {
                val matches = matchHiddenAliases(c, hiddenAliases, activePackage)
                if (matches.isEmpty()) continue
                var chosen: VoiceHiddenAlias = matches.first()
                var resolution: Resolution = resolveHiddenAlias(chosen, nodes)
                if (resolution is Resolution.NoMatch) {
                    for (alias in matches.drop(1)) {
                        val r = resolveHiddenAlias(alias, nodes)
                        if (r !is Resolution.NoMatch) {
                            chosen = alias
                            resolution = r
                            break
                        }
                    }
                }
                return FixedCommand.HiddenAlias(chosen, resolution, c)
            }
        }

        // 3) 내장 방향·시스템 명령 (정확 토큰 일치)
        for (c in cleaned) {
            val action = builtinFor(c) ?: continue
            val exactButtons = exactClickableMatches(c, nodes)
            if (exactButtons.isNotEmpty()) {
                val dups = duplicateChoices(exactButtons)
                val resolution = if (dups.size >= 2) {
                    Resolution.Duplicate(dups, forceSwipe = false, heard = c)
                } else {
                    Resolution.Match(exactButtons.first(), forceSwipe = false, heard = c)
                }
                return FixedCommand.ScreenButton(resolution, c)
            }
            return FixedCommand.Builtin(action, c)
        }
        return null
    }
}
