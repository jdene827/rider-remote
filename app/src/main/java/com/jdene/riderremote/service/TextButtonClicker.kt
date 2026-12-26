package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.jdene.riderremote.data.AutoTextSlidePolicy
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.VoiceMatchPolicy
import com.jdene.riderremote.data.VoiceTelemetry

/**
 * 화면에 떠 있는 현재 앱·창의 노드 트리에서 지정한 글자(예: 수락, 거절, 도착)가 들어간 버튼을 찾아 클릭합니다.
 * 대상 앱을 특정 앱으로 제한하지 않으며, 사용자가 리모콘을 눌렀을 때만 등록한 글자를 찾습니다.
 *
 * 1.2.5: 글자를 찾은 뒤 누르지 않고 **그 자리에서 방향 스와이프**를 하는 길도 함께 맡습니다
 * ([swipe]).
 *
 * 1.2.6: 화면에 보이지 않는 노드는 글자 매칭 대상에서 뺍니다(`isVisibleToUser`).
 * 누르기는 **버튼 모양 노드만** 허용하고, 버튼이 아닌 일반 글자로 내려가는 폴백을 없앴습니다.
 * `node.extras`(숨은 번들 메타데이터)도 글자 후보에서 뺐습니다.
 *
 * 1.2.8: 버튼 모양 판정(`isButtonLike`)이 조상 6단계의 클릭 가능한 리스트 항목까지 통과시켜
 * 일반 텍스트를 오클릭하던 문제를 줄였습니다. 조상 탐색을 3단계로 줄이고, 글자 노드가
 * 클릭 가능한 조상보다 지나치게 작으면(높이 32%·면적 8% 미만) 리스트 항목 안의 일반 글자로 봅니다.
 *
 * 1.2.11: 1차 탐색(보이는 버튼 모양 노드)은 그대로 두고, 1차에서 클릭이 한 번도 없었을 때만
 * **2차 안전 폴백**(팝업·오버레이·작은 창 안의 짧은 글자, 또는 정확히 일치하는 짧은 글자)으로
 * 카드형 팝업 안의 글자를 누릅니다. 판정 규칙은 [TextClickPolicy]에 두고, 실행 결과를
 * [ClickStatus]로 세분화해 진단에서 "글자 없음 / 버튼 판정 탈락 / 제스처 실패"를 구분합니다.
 *
 * 1.2.12: 2차 폴백은 클릭 가능한 조상 컨테이너가 있으면 팝업·일반 창을 가리지 않고 키워드를
 * 포함한 짧은 문구(키워드 + 10자 이하)를 그 컨테이너로 누릅니다. 조상 정보를 먼저 넘겨
 * [TextClickPolicy.fallbackTextMatch]·[TextClickPolicy.fallbackDecision]의 같은 규칙을 씁니다.
 *
 * 1.2.13: 2차 폴백의 길이 여유를 키워드 + 16자로 넓히고, 포함 일치에서 경고·안내 문구
 * ([TextClickPolicy.WARNING_TEXT_MARKERS])를 거부합니다. 1·2차에서 클릭이 한 번도 없었으면
 * **3차 폴백**으로 클릭 가능한 조상이 없는 글자 노드의 중심을 직접 탭합니다(보이는 노드·자기 앱 제외·
 * 유효한 영역·화면 절반 이하).
 */
object TextButtonClicker {

    private const val MAX_VISITED_NODES = 6000
    /** 버튼 클릭 시 실제 눌림 동작을 찾기 위해 올라가는 최대 조상 단계. */
    private const val MAX_PARENT_STEPS = 6
    private const val TAP_DURATION_MS = 60L

    /** 1.2.11: 팝업·작은 창으로 보기 위한 창 크기 기준. */
    private const val SMALL_WINDOW_MAX_WIDTH_RATIO = 0.9f
    private const val SMALL_WINDOW_MAX_HEIGHT_RATIO = 0.75f
    private const val SMALL_WINDOW_MAX_AREA_RATIO = 0.6f

    /** 1.2.11: 글자 인식 실행 결과. 진단 카드에서 실패 원인을 구분하는 데 씁니다. */
    enum class ClickStatus {
        /** 1차(버튼 모양 노드)에서 눌렀습니다. */
        CLICKED_PRIMARY,

        /** 2차(클릭 가능한 조상 컨테이너 글자 폴백)에서 눌렀습니다. */
        CLICKED_FALLBACK,

        /** 3차(클릭 가능한 조상이 없는 글자 노드 중심 직접 탭)에서 눌렀습니다. */
        CLICKED_FALLBACK_TEXT,

        /** 글자·버튼은 찾았고 누르기를 시도했지만 시스템 동작이 모두 실패했습니다. */
        GESTURE_FAILED,

        /** 글자는 찾았지만 버튼 판정과 2차 폴백 조건을 모두 통과하지 못했습니다. */
        TEXT_FOUND_NOT_CLICKABLE,

        /** 글자 자체를 창 트리에서 찾지 못했습니다. */
        TEXT_NOT_FOUND,

        /** 탐색할 수 있는 창 루트가 없습니다. */
        NO_ROOTS
    }

    /** 1.2.14 v19: `자동(밀어서면 밀기)` 실행 결과 */
    data class AutoActionOutcome(
        /** 밀어서 문구를 찾아 오른쪽 드래그를 보냈으면 true */
        val swiped: Boolean,
        /** 탭 경로로 처리했을 때의 결과 (밀기로 처리했으면 null) */
        val clickStatus: ClickStatus? = null,
        /**
         * 1.2.18: 실제로 밀기 직전에 기록한 진단 한 줄 —
         * 매칭 글자·글자 영역·고른 트랙 영역·`(시작x,시작y)→(끝x,끝y)`.
         * 리모콘 진단 카드(`diag_autotext_auto_swiped` 뒤)에 붙어 실기기 확인에 쓰입니다.
         */
        val swipeNote: String? = null
    )

    /** 1.2.18: 키워드가 들어간 보이는 노드 1개 — 점수화 재료와 트랙 판정용 조상 영역을 함께 들고 있습니다. */
    private class MatchCandidate(
        val node: AccessibilityNodeInfo,
        val bounds: Rect,
        val policy: AutoTextSlidePolicy.Candidate,
        /** 가까운 조상부터의 화면 영역(최대 [AutoTextSlidePolicy.MAX_TRACK_ANCESTOR_LEVELS]단계) */
        val ancestorBounds: List<VoiceMatchPolicy.IntRect>
    )

    private class RootEntry(
        val root: AccessibilityNodeInfo,
        /** 팝업·다이얼로그·오버레이·작은 창으로 볼 수 있는 창인지. */
        val popupLike: Boolean
    )

    private class WindowSnapshot(
        val root: AccessibilityNodeInfo,
        val type: Int,
        val layer: Int,
        val active: Boolean
    )

    /**
     * @param onFound 글자를 찾아 누르기 직전에 호출됩니다(누를 자리의 화면 중심 좌표).
     *                매크로 실행 시각화가 이 좌표에 리플을 그립니다.
     * @return 실제로 눌렀으면 true.
     */
    fun click(
        service: AccessibilityService,
        keywords: List<String>,
        onFound: ((Float, Float) -> Unit)? = null
    ): Boolean = clickWithResult(service, keywords, onFound).let {
        it == ClickStatus.CLICKED_PRIMARY ||
            it == ClickStatus.CLICKED_FALLBACK ||
            it == ClickStatus.CLICKED_FALLBACK_TEXT
    }

    /**
     * 1.2.11: 글자를 찾아 누르고 결과 상태를 돌려줍니다.
     *
     * 1차: 보이는 버튼 모양 노드만 플랫폼 API → 전체 DFS 순서로 누릅니다(1.2.8 규칙 그대로).
     * 2차: 1차에서 클릭이 0건일 때만 [TextClickPolicy.containerFallbackDecision]을 통과하는 글자의
     *      클릭 가능한 조상 컨테이너를 누릅니다.
     * 3차: 1·2차에서 클릭이 0건일 때만 [TextClickPolicy.textCenterFallbackDecision]을 통과하는 글자
     *      노드의 중심을 직접 탭합니다(1.2.13).
     */
    fun clickWithResult(
        service: AccessibilityService,
        keywords: List<String>,
        onFound: ((Float, Float) -> Unit)? = null
    ): ClickStatus {
        val cleaned = TextClickPolicy.cleanedKeywords(keywords)
        if (cleaned.isEmpty()) return ClickStatus.TEXT_NOT_FOUND

        val rootEntries = collectRootEntries(service)
        if (rootEntries.isEmpty()) return ClickStatus.NO_ROOTS

        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        val screen = TextClickPolicy.Screen(screenWidth, screenHeight)
        val ownPackage = runCatching { service.packageName?.toString() }.getOrNull()

        var sawText = false
        var clickAttemptFailed = false

        // 1차-a: 플랫폼 API(보이는 버튼 모양 노드만).
        for (entry in rootEntries) {
            for (keyword in cleaned) {
                val hits = runCatching { entry.root.findAccessibilityNodeInfosByText(keyword) }
                    .getOrNull()
                    .orEmpty()
                for (node in hits) {
                    if (!node.isVisibleToUser) continue
                    if (isOwnPackage(node, ownPackage)) continue
                    val texts = nodeTexts(node)
                    if (!TextClickPolicy.matchesPrimaryText(texts, cleaned)) continue
                    sawText = true
                    if (!isButtonLike(node, primaryAncestors(node))) continue
                    if (tryClickNode(service, node, onFound)) return ClickStatus.CLICKED_PRIMARY
                    clickAttemptFailed = true
                }
            }
        }

        // 1차-b: 전체 DFS(보이는 버튼 모양 노드만).
        val primaryStack = ArrayDeque<AccessibilityNodeInfo>()
        for (i in rootEntries.indices.reversed()) {
            primaryStack.addFirst(rootEntries[i].root)
        }
        var visited = 0
        while (primaryStack.isNotEmpty() && visited < MAX_VISITED_NODES) {
            val node = primaryStack.removeFirst()
            visited++

            if (node.isVisibleToUser && !isOwnPackage(node, ownPackage)) {
                val texts = nodeTexts(node)
                if (TextClickPolicy.matchesPrimaryText(texts, cleaned)) {
                    sawText = true
                    if (isButtonLike(node, primaryAncestors(node))) {
                        if (tryClickNode(service, node, onFound)) return ClickStatus.CLICKED_PRIMARY
                        clickAttemptFailed = true
                    }
                }
            }

            val childCount = node.childCount
            for (i in (childCount - 1) downTo 0) {
                node.getChild(i)?.let { primaryStack.addFirst(it) }
            }
        }

        // 2차 폴백: 1차에서 클릭이 한 번도 없었을 때만.
        for (entry in rootEntries) {
            val fallbackStack = ArrayDeque<AccessibilityNodeInfo>()
            fallbackStack.addFirst(entry.root)
            var fallbackVisited = 0
            while (fallbackStack.isNotEmpty() && fallbackVisited < MAX_VISITED_NODES) {
                val node = fallbackStack.removeFirst()
                fallbackVisited++

                if (node.isVisibleToUser && !isOwnPackage(node, ownPackage)) {
                    val texts = nodeTexts(node)
                    if (texts.isNotEmpty() && TextClickPolicy.matchesPrimaryText(texts, cleaned)) {
                        sawText = true
                        // 1.2.12: 조상 목록을 먼저 읽어 클릭 가능한 컨테이너 여부까지 넘깁니다.
                        // 2차 일치([TextClickPolicy.fallbackTextMatch])는 1차 글자 일치의 부분집합이므로
                        // 여기서는 조상·판정을 한 번에 [TextClickPolicy.containerFallbackDecision]으로 확인합니다.
                        val ancestors = fallbackAncestors(node)
                        val facts = TextClickPolicy.Node(
                            visible = true,
                            ownPackage = false,
                            texts = texts,
                            className = node.className?.toString(),
                            clickable = node.isClickable,
                            enabled = node.isEnabled,
                            bounds = rectOf(node),
                            ancestors = ancestors,
                            inPopupWindow = entry.popupLike
                        )
                        if (TextClickPolicy.containerFallbackDecision(facts, cleaned, screen) != null) {
                            if (tryClickNode(service, node, onFound)) return ClickStatus.CLICKED_FALLBACK
                            clickAttemptFailed = true
                        }
                    }
                }

                val childCount = node.childCount
                for (i in (childCount - 1) downTo 0) {
                    node.getChild(i)?.let { fallbackStack.addFirst(it) }
                }
            }
        }

        // 3차 폴백(1.2.13): 1·2차에서 클릭이 한 번도 없었을 때만.
        // 클릭 가능한 조상이 없는 글자 노드의 중심을 직접 탭합니다.
        for (entry in rootEntries) {
            val textStack = ArrayDeque<AccessibilityNodeInfo>()
            textStack.addFirst(entry.root)
            var textVisited = 0
            while (textStack.isNotEmpty() && textVisited < MAX_VISITED_NODES) {
                val node = textStack.removeFirst()
                textVisited++

                if (node.isVisibleToUser && !isOwnPackage(node, ownPackage)) {
                    val texts = nodeTexts(node)
                    if (texts.isNotEmpty() && TextClickPolicy.matchesPrimaryText(texts, cleaned)) {
                        sawText = true
                        val ancestors = fallbackAncestors(node)
                        val facts = TextClickPolicy.Node(
                            visible = true,
                            ownPackage = false,
                            texts = texts,
                            className = node.className?.toString(),
                            clickable = node.isClickable,
                            enabled = node.isEnabled,
                            bounds = rectOf(node),
                            ancestors = ancestors,
                            inPopupWindow = entry.popupLike
                        )
                        if (TextClickPolicy.textCenterFallbackDecision(facts, cleaned, screen) != null) {
                            if (tapNodeCenter(service, node, onFound)) return ClickStatus.CLICKED_FALLBACK_TEXT
                            clickAttemptFailed = true
                        }
                    }
                }

                val childCount = node.childCount
                for (i in (childCount - 1) downTo 0) {
                    node.getChild(i)?.let { textStack.addFirst(it) }
                }
            }
        }

        return when {
            clickAttemptFailed -> ClickStatus.GESTURE_FAILED
            sawText -> ClickStatus.TEXT_FOUND_NOT_CLICKABLE
            else -> ClickStatus.TEXT_NOT_FOUND
        }
    }

    /**
     * 1.2.5: 글자를 찾아 누르지 않고, 그 글자 노드의 화면 영역만 돌려줍니다.
     * 찾는 순서는 [click] 과 같습니다(플랫폼 API → 버튼 모양 DFS → 전체 DFS).
     */
    fun findBounds(service: AccessibilityService, keywords: List<String>): Rect? {
        val cleaned = keywords.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return null

        val roots = collectRootEntries(service).map { it.root }
        if (roots.isEmpty()) return null

        findBoundsByPlatformApi(roots, cleaned)?.let { return it }
        findBoundsDfs(roots, cleaned, requireButtonLike = true)?.let { return it }
        return findBoundsDfs(roots, cleaned, requireButtonLike = false)
    }

    /**
     * 1.2.5: 글자를 찾은 뒤 클릭하지 않고 그 자리에서 [direction] 방향으로 밉니다.
     *
     * @param onPath 실제로 밀기 직전에 (시작x, 시작y, 끝x, 끝y)로 호출됩니다. 실행 시각화가 씁니다.
     * @return 글자를 찾아 스와이프를 보냈으면 true, 글자를 못 찾았으면 false.
     */
    fun swipe(
        service: AccessibilityService,
        keywords: List<String>,
        direction: SwipeDirection,
        onPath: ((Float, Float, Float, Float) -> Unit)? = null
    ): Boolean {
        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        // 1.2.18: 첫 일치 노드가 아니라 점수화로 고른 후보 — 가로 밀기는 슬라이더 트랙이 있으면 그 트랙을 씁니다.
        val chosen = pickChosenCandidate(service, keywords, screenWidth, screenHeight) ?: return false
        val track = if (direction == SwipeDirection.RIGHT || direction == SwipeDirection.LEFT) {
            AutoTextSlidePolicy.pickSliderTrack(
                chosen.policy.bounds, chosen.ancestorBounds, screenWidth, screenHeight
            )
        } else {
            null
        }
        // 1.2.19: 매칭된 글자가 한 줄 높이(화면 12% 이하)면 세로 좌표는 글자 중심을 고정합니다(아래로 처짐 방지).
        val anchorY = slideAnchorY(chosen.policy.bounds, screenHeight)
        val (from, to) = track
            ?.let { AutoTextSlidePolicy.trackPath(it, direction, screenWidth, screenHeight, anchorY) }
            ?: AutoTextSwipe.path(chosen.bounds, direction, screenWidth, screenHeight)
        val note = AutoTextSlidePolicy.swipeLogNote(
            chosen.policy.primaryText, chosen.policy.bounds, track, from, to
        )
        VoiceTelemetry.publishInfo(AutoTextSlidePolicy.SWIPE_LOG_ACTION, note)
        runCatching { onPath?.invoke(from.x, from.y, to.x, to.y) }
        return swipeAt(service, from, to, AutoTextSwipe.durationMs(direction))
    }

    /**
     * 1.2.14 v19: 글자를 찾은 뒤 `자동(밀어서면 밀기)`.
     *
     * 찾은 글자 자체 · 부모 최대 4단계 · 같은 행 형제 글자에 `밀어서`·`슬라이드`·`밀기` 문구가 있으면
     * `AutoTextSwipe.path(bounds, RIGHT, …)` 로 약 420ms 오른쪽으로 밀고, 없으면 기존처럼 누릅니다.
     * 판정은 [AutoTextSlidePolicy] · 문구는 [com.jdene.riderremote.data.VoiceMatchPolicy.hasSlideKeyword] 를 재사용합니다.
     */
    fun autoAction(
        service: AccessibilityService,
        keywords: List<String>,
        onTap: ((Float, Float) -> Unit)? = null,
        onSwipe: ((Float, Float, Float, Float) -> Unit)? = null
    ): AutoActionOutcome {
        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        // 1.2.18 (`#41382` · `#41438`): 첫 일치에서 바로 return 하지 않고 모든 보이는 후보를 점수화해
        // 밀기 단서·슬라이더 트랙 모양이 일치하는 후보를 고릅니다(상단 안내문·하단 버튼 오선택 방지).
        val chosen = pickChosenCandidate(service, keywords, screenWidth, screenHeight)
        if (chosen != null && chosen.policy.hasSlideCue) {
            // 1.2.18: 트랙 모양(폭 55%↑ · 높이 11%↓ · 글자 중심 포함)을 찾으면 그 트랙의 left+12% → right−10%,
            // 트랙.centerY 로 밉니다. 트랙이 불명확하면 기존처럼 글자 영역 centerY 기준 경로로 폴백합니다.
            // 1.2.19: 매칭된 글자가 한 줄 높이(화면 12% 이하)면 세로 좌표는 트랙.centerY 대신 글자 중심(anchorY)으로 고정합니다.
            val track = AutoTextSlidePolicy.pickSliderTrack(
                chosen.policy.bounds, chosen.ancestorBounds, screenWidth, screenHeight
            )
            val anchorY = slideAnchorY(chosen.policy.bounds, screenHeight)
            val (from, to) = track
                ?.let { AutoTextSlidePolicy.trackPath(it, SwipeDirection.RIGHT, screenWidth, screenHeight, anchorY) }
                ?: AutoTextSwipe.path(chosen.bounds, SwipeDirection.RIGHT, screenWidth, screenHeight)
            val note = AutoTextSlidePolicy.swipeLogNote(
                chosen.policy.primaryText, chosen.policy.bounds, track, from, to
            )
            VoiceTelemetry.publishInfo(AutoTextSlidePolicy.SWIPE_LOG_ACTION, note)
            runCatching { onSwipe?.invoke(from.x, from.y, to.x, to.y) }
            val swiped = swipeAt(service, from, to, AutoTextSwipe.durationMs(SwipeDirection.RIGHT))
            if (swiped) {
                return AutoActionOutcome(swiped = true, swipeNote = note)
            }
            // 오른쪽 드래그 제스처 전달이 실패했으면 기존 탭 경로로 이어서 시도합니다.
        }
        val status = clickWithResult(service, keywords, onTap)
        return AutoActionOutcome(swiped = false, clickStatus = status)
    }

    /**
     * 1.2.19: 슬라이더 드래그 세로 고정 좌표 — 매칭된 글자 영역이 한 줄 높이(화면 높이의 12% 이하)이면
     * 그 중심(`centerY`)을 돌려줍니다. 여러 줄 컨테이너처럼 큰 영역이면 null(트랙.centerY 사용).
     */
    private fun slideAnchorY(bounds: VoiceMatchPolicy.IntRect, screenHeight: Float): Float? =
        bounds.takeIf {
            !it.isEmpty && it.height <= screenHeight * AutoTextSlidePolicy.ANCHOR_Y_MAX_HEIGHT_RATIO
        }?.centerY

    /** 1.2.18: 키워드가 들어간 모든 보이는 후보를 모아 점수화하고 가장 좋은 1개를 고릅니다. */
    private fun pickChosenCandidate(
        service: AccessibilityService,
        keywords: List<String>,
        screenWidth: Float,
        screenHeight: Float
    ): MatchCandidate? {
        val candidates = collectMatchCandidates(service, keywords, screenWidth, screenHeight)
        if (candidates.isEmpty()) return null
        val best = AutoTextSlidePolicy.pickBestCandidate(
            candidates.map { it.policy }, screenWidth, screenHeight
        ) ?: return null
        return candidates.firstOrNull { it.policy === best }
    }

    /**
     * 1.2.18: 키워드가 들어간 보이는 노드를 **전부** 모읍니다(첫 일치에서 멈추지 않음).
     * 각 후보마다 자체·행 크기 부모·같은 행 형제의 밀기 문구, 트랙 모양, 정확 일치, 안내 문구 여부를 판정합니다.
     */
    private fun collectMatchCandidates(
        service: AccessibilityService,
        keywords: List<String>,
        screenWidth: Float,
        screenHeight: Float
    ): List<MatchCandidate> {
        val cleaned = TextClickPolicy.cleanedKeywords(keywords)
        if (cleaned.isEmpty()) return emptyList()
        val roots = collectRootEntries(service).map { it.root }
        if (roots.isEmpty()) return emptyList()
        val ownPackage = runCatching { service.packageName?.toString() }.getOrNull()
        val keywordsNorm = cleaned.map { VoiceMatchPolicy.normalize(it) }.filter { it.isNotEmpty() }

        val out = ArrayList<MatchCandidate>()
        val seen = HashSet<String>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        for (i in roots.indices.reversed()) {
            stack.addFirst(roots[i])
        }
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_VISITED_NODES) {
            val node = stack.removeFirst()
            visited++
            if (runCatching { node.isVisibleToUser }.getOrDefault(false) &&
                !isOwnPackage(node, ownPackage)
            ) {
                val texts = nodeTexts(node)
                if (texts.isNotEmpty() && TextClickPolicy.matchesPrimaryText(texts, cleaned)) {
                    val bounds = usableBounds(node)
                    if (bounds != null) {
                        val key = "${bounds.toShortString()}|${texts.joinToString("|")}"
                        if (seen.add(key)) {
                            out.add(
                                buildMatchCandidate(
                                    node, bounds, texts, keywordsNorm, screenWidth, screenHeight, out.size
                                )
                            )
                        }
                    }
                }
            }
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (i in (childCount - 1) downTo 0) {
                runCatching { node.getChild(i) }.getOrNull()?.let { stack.addFirst(it) }
            }
        }
        return out
    }

    /** 1.2.18: 후보 1개의 점수화 재료를 모읍니다. */
    private fun buildMatchCandidate(
        node: AccessibilityNodeInfo,
        bounds: Rect,
        texts: List<String>,
        keywordsNorm: List<String>,
        screenWidth: Float,
        screenHeight: Float,
        order: Int
    ): MatchCandidate {
        val ownCue = texts.any { AutoTextSlidePolicy.isSlideCue(it) }
        val parentTexts = ArrayList<String>()
        val siblingTexts = ArrayList<String>()
        val ancestors = ArrayList<VoiceMatchPolicy.IntRect>()
        val ay = bounds.exactCenterY()
        val ah = bounds.height().toFloat()
        val parentMaxH = (screenHeight * AutoTextSlidePolicy.PARENT_CUE_MAX_HEIGHT_RATIO).toInt().coerceAtLeast(1)
        val siblingMaxH = (screenHeight * AutoTextSlidePolicy.SAME_ROW_SIBLING_MAX_HEIGHT_RATIO).toInt().coerceAtLeast(1)

        var current: AccessibilityNodeInfo? = node
        var levels = 0
        while (current != null && levels < AutoTextSlidePolicy.MAX_TRACK_ANCESTOR_LEVELS) {
            val child = current
            val parent = runCatching { child.parent }.getOrNull() ?: break
            val pb = Rect()
            runCatching { parent.getBoundsInScreen(pb) }
            if (pb.width() > 0 && pb.height() > 0) {
                ancestors.add(VoiceMatchPolicy.IntRect(pb.left, pb.top, pb.right, pb.bottom))
            }
            // 1.2.18: 부모·형제 글자는 **행 크기(화면 높이 30% 이하)** 컨테이너에서만 밀기 단서로 봅니다.
            // 큰 컨테이너(화면 전체·리스트)의 글자는 다른 줄 안내문이라 단서로 쓰지 않습니다.
            val rowSized = pb.height() > 0 && pb.height() <= parentMaxH
            if (rowSized && levels < AutoTextSlidePolicy.MAX_PARENT_LEVELS) {
                parentTexts.addAll(nodeTexts(parent))
                val count = runCatching { parent.childCount }.getOrDefault(0)
                for (i in 0 until count) {
                    val sibling = runCatching { parent.getChild(i) }.getOrNull() ?: continue
                    if (sibling == child) continue
                    if (!runCatching { sibling.isVisibleToUser }.getOrDefault(false)) continue
                    val sb = Rect()
                    runCatching { sibling.getBoundsInScreen(sb) }
                    if (sb.width() <= 0 || sb.height() <= 0 || sb.height() > siblingMaxH) continue
                    if (!AutoTextSlidePolicy.isSameRow(ay, ah, sb.exactCenterY(), sb.height().toFloat())) continue
                    collectTextsBounded(sibling, siblingTexts)
                }
            }
            current = parent
            levels++
        }

        val ownRect = VoiceMatchPolicy.IntRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
        val trackHint = AutoTextSlidePolicy.pickSliderTrack(
            ownRect, ancestors, screenWidth, screenHeight
        ) != null
        val norms = texts.map { VoiceMatchPolicy.normalize(it) }
        val exact = norms.any { it.isNotEmpty() && it in keywordsNorm }
        val instructional = texts.any { VoiceMatchPolicy.isInstructional(it) }
        val buttonLike = runCatching { isButtonLike(node, primaryAncestors(node)) }.getOrDefault(false)
        val policy = AutoTextSlidePolicy.Candidate(
            texts = texts,
            bounds = ownRect,
            buttonLike = buttonLike,
            ownSlideCue = ownCue,
            parentSlideCue = parentTexts.any { AutoTextSlidePolicy.isSlideCue(it) },
            sameRowSlideCue = siblingTexts.any { AutoTextSlidePolicy.isSlideCue(it) },
            trackShapeHint = trackHint,
            exactKeyword = exact,
            instructional = instructional,
            anchorOrder = order
        )
        return MatchCandidate(node, bounds, policy, ancestors)
    }

    /** 형제 노드 안쪽 글자를 짧게(깊이 2 · 최대 24개 노드) 모읍니다. */
    private fun collectTextsBounded(root: AccessibilityNodeInfo, out: MutableList<String>) {
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        stack.addFirst(root to 0)
        var visited = 0
        while (stack.isNotEmpty() && visited < 24) {
            val (node, depth) = stack.removeFirst()
            visited++
            out.addAll(nodeTexts(node))
            if (depth >= 2) continue
            val count = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until count) {
                val c = runCatching { node.getChild(i) }.getOrNull() ?: continue
                stack.addFirst(c to depth + 1)
            }
        }
    }

    private fun findBoundsByPlatformApi(
        roots: List<AccessibilityNodeInfo>,
        keywords: List<String>
    ): Rect? {
        roots.forEach { root ->
            keywords.forEach { keyword ->
                val hits = runCatching { root.findAccessibilityNodeInfosByText(keyword) }.getOrNull().orEmpty()
                // 1.2.6: 보이는 노드만 봅니다. 슬라이더 글자는 버튼이 아닐 수 있어 모양 조건은 두지 않습니다.
                val visible = hits.filter { it.isVisibleToUser }
                val ordered = visible.filter { isButtonLike(it, primaryAncestors(it)) } +
                    visible.filterNot { isButtonLike(it, primaryAncestors(it)) }
                ordered.forEach { node ->
                    if (matchesKeyword(node, keywords, requireButtonLike = false)) {
                        usableBounds(node)?.let { return it }
                    }
                }
            }
        }
        return null
    }

    private fun findBoundsDfs(
        roots: List<AccessibilityNodeInfo>,
        keywords: List<String>,
        requireButtonLike: Boolean
    ): Rect? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        for (i in roots.indices.reversed()) {
            stack.addFirst(roots[i])
        }

        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_VISITED_NODES) {
            val node = stack.removeFirst()
            visited++

            // 1.2.6: 보이는 노드만 글자를 맞춰 봅니다. 숨은 노드도 자식은 계속 봅니다.
            if (node.isVisibleToUser && matchesKeyword(node, keywords, requireButtonLike)) {
                usableBounds(node)?.let { return it }
            }

            val childCount = node.childCount
            for (i in (childCount - 1) downTo 0) {
                node.getChild(i)?.let { stack.addFirst(it) }
            }
        }
        return null
    }

    private fun usableBounds(node: AccessibilityNodeInfo): Rect? {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return null
        return bounds
    }

    private fun swipeAt(
        service: AccessibilityService,
        from: ScreenPoint,
        to: ScreenPoint,
        durationMs: Long
    ): Boolean {
        val path = Path().apply {
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }

    /**
     * 1.2.11: 창 목록을 벗어난 추가 창(팝업)과 작은 창·다이얼로그·오버레이를 구분해 루트를 모읍니다.
     * 자기 앱 패키지의 창은 제외합니다.
     */
    private fun collectRootEntries(service: AccessibilityService): List<RootEntry> {
        val ownPkg = runCatching { service.packageName?.toString() }.getOrNull()
        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        val activeRoot = runCatching { service.rootInActiveWindow }.getOrNull()

        val snapshots = mutableListOf<WindowSnapshot>()
        runCatching { service.windows }.getOrNull()?.forEach { window ->
            val root = runCatching { window.root }.getOrNull() ?: return@forEach
            val type = runCatching { window.type }.getOrDefault(AccessibilityWindowInfo.TYPE_APPLICATION)
            val layer = runCatching { window.layer }.getOrDefault(0)
            val active = runCatching { window.isActive }.getOrDefault(false)
            snapshots.add(WindowSnapshot(root, type, layer, active))
        }

        val foundActiveLayer = snapshots
            .filter { it.active || (activeRoot != null && it.root == activeRoot) }
            .maxOfOrNull { it.layer }
        val activeLayer: Int? = if (activeRoot != null && snapshots.none { it.root == activeRoot }) {
            val layer = foundActiveLayer ?: Int.MAX_VALUE
            snapshots.add(
                WindowSnapshot(
                    root = activeRoot,
                    type = AccessibilityWindowInfo.TYPE_APPLICATION,
                    layer = layer,
                    active = true
                )
            )
            layer
        } else {
            foundActiveLayer
        }

        val entries = mutableListOf<RootEntry>()
        fun addIfUnique(root: AccessibilityNodeInfo?, popupLike: Boolean) {
            if (root == null) return
            val pkg = runCatching { root.packageName?.toString() }.getOrNull()
            if (ownPkg != null && pkg == ownPkg) return
            if (entries.none { it.root == root }) {
                entries.add(RootEntry(root, popupLike))
            }
        }

        if (activeRoot != null) {
            val snap = snapshots.firstOrNull { it.root == activeRoot }
            val popup = snap != null &&
                isPopupLikeWindow(snap.type, snap.root, screenWidth, screenHeight)
            addIfUnique(activeRoot, popup)
        }
        snapshots.forEach { snap ->
            val isActive = snap.root == activeRoot || snap.active
            // 1차 창보다 위에 뜬 추가 창(포커스를 가져가지 않는 팝업 등)만 팝업성으로 봅니다.
            val aboveActive = activeRoot != null &&
                !isActive &&
                snap.layer > (activeLayer ?: Int.MAX_VALUE)
            val popup = isPopupLikeWindow(snap.type, snap.root, screenWidth, screenHeight) || aboveActive
            addIfUnique(snap.root, popup)
        }

        return entries
    }

    private fun isPopupLikeWindow(
        type: Int,
        root: AccessibilityNodeInfo,
        screenWidth: Float,
        screenHeight: Float
    ): Boolean {
        if (type != AccessibilityWindowInfo.TYPE_APPLICATION) return true
        if (screenWidth <= 0f || screenHeight <= 0f) return false
        val bounds = Rect()
        runCatching { root.getBoundsInScreen(bounds) }
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        if (bounds.width() < screenWidth * SMALL_WINDOW_MAX_WIDTH_RATIO) return true
        if (bounds.height() < screenHeight * SMALL_WINDOW_MAX_HEIGHT_RATIO) return true
        val area = bounds.width().toFloat() * bounds.height().toFloat()
        return area < screenWidth * screenHeight * SMALL_WINDOW_MAX_AREA_RATIO
    }

    private fun isOwnPackage(node: AccessibilityNodeInfo, ownPackage: String?): Boolean {
        if (ownPackage.isNullOrEmpty()) return false
        return runCatching { node.packageName?.toString() == ownPackage }.getOrDefault(false)
    }

    private fun rectOf(node: AccessibilityNodeInfo): TextClickPolicy.IntRect? {
        val bounds = Rect()
        runCatching { node.getBoundsInScreen(bounds) }.getOrElse { return null }
        if (bounds.width() <= 0 || bounds.height() <= 0) return null
        return TextClickPolicy.IntRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
    }

    private fun primaryAncestors(node: AccessibilityNodeInfo): List<TextClickPolicy.Ancestor> =
        ancestorChain(node, TextClickPolicy.MAX_BUTTON_ANCESTOR_STEPS)

    private fun fallbackAncestors(node: AccessibilityNodeInfo): List<TextClickPolicy.Ancestor> =
        ancestorChain(node, TextClickPolicy.MAX_FALLBACK_ANCESTOR_STEPS)

    private fun ancestorChain(node: AccessibilityNodeInfo, maxSteps: Int): List<TextClickPolicy.Ancestor> {
        val chain = ArrayList<TextClickPolicy.Ancestor>(maxSteps)
        var current = runCatching { node.parent }.getOrNull()
        var step = 0
        while (step < maxSteps) {
            val parent = current ?: break
            chain.add(
                TextClickPolicy.Ancestor(
                    className = runCatching { parent.className?.toString() }.getOrNull(),
                    clickable = runCatching { parent.isClickable }.getOrDefault(false),
                    enabled = runCatching { parent.isEnabled }.getOrDefault(false),
                    bounds = rectOf(parent)
                )
            )
            current = runCatching { parent.parent }.getOrNull()
            step++
        }
        return chain
    }

    private fun isButtonLike(node: AccessibilityNodeInfo, ancestors: List<TextClickPolicy.Ancestor>): Boolean {
        val facts = TextClickPolicy.Node(
            visible = true,
            texts = emptyList(),
            className = runCatching { node.className?.toString() }.getOrNull(),
            clickable = runCatching { node.isClickable }.getOrDefault(false),
            enabled = runCatching { node.isEnabled }.getOrDefault(false),
            bounds = rectOf(node),
            ancestors = ancestors
        )
        return TextClickPolicy.isButtonLike(facts)
    }

    private fun matchesKeyword(
        node: AccessibilityNodeInfo,
        keywords: List<String>,
        requireButtonLike: Boolean
    ): Boolean {
        val texts = nodeTexts(node)
        if (texts.isEmpty()) return false
        if (!TextClickPolicy.matchesPrimaryText(texts, keywords)) return false
        if (requireButtonLike && !isButtonLike(node, primaryAncestors(node))) return false
        return true
    }

    @Suppress("DEPRECATION")
    private fun nodeTexts(node: AccessibilityNodeInfo): List<String> = buildList {
        runCatching { node.text?.toString() }.getOrNull()?.let { add(it) }
        runCatching { node.contentDescription?.toString() }.getOrNull()?.let { add(it) }
        runCatching { node.hintText?.toString() }.getOrNull()?.let { add(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { node.paneTitle?.toString() }.getOrNull()?.let { add(it) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { node.stateDescription?.toString() }.getOrNull()?.let { add(it) }
        }
        // 1.2.6: node.extras(숨은 번들 메타데이터)는 글자 후보에서 뺍니다.
    }.map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * 1.2.11: 실제 클릭/탭 직전에 [onFound]를 호출해 실행 시각화(리플)가 정상 표시되게 합니다.
     */
    private fun tryClickNode(
        service: AccessibilityService,
        node: AccessibilityNodeInfo,
        onFound: ((Float, Float) -> Unit)? = null
    ): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            return false
        }

        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()

        var clickableAncestor: AccessibilityNodeInfo? = null
        var current: AccessibilityNodeInfo? = node
        for (step in 0..MAX_PARENT_STEPS) {
            val candidate = current ?: break
            if (candidate.isClickable && candidate.isEnabled) {
                if (clickableAncestor == null && step > 0) {
                    clickableAncestor = candidate
                }
                runCatching { onFound?.invoke(cx, cy) }
                if (candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            current = candidate.parent
        }

        runCatching { onFound?.invoke(cx, cy) }
        if (tapAt(service, cx, cy)) {
            return true
        }

        val ancestor = clickableAncestor
        if (ancestor != null) {
            val ancestorBounds = Rect()
            ancestor.getBoundsInScreen(ancestorBounds)
            if (ancestorBounds.width() > 0 && ancestorBounds.height() > 0) {
                val ax = ancestorBounds.exactCenterX()
                val ay = ancestorBounds.exactCenterY()
                runCatching { onFound?.invoke(ax, ay) }
                if (tapAt(service, ax, ay)) {
                    return true
                }
            }
        }

        return false
    }

    /** 1.2.13: 3차 폴백 — 글자 노드의 중심 좌표를 직접 탭합니다. */
    private fun tapNodeCenter(
        service: AccessibilityService,
        node: AccessibilityNodeInfo,
        onFound: ((Float, Float) -> Unit)? = null
    ): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        runCatching { onFound?.invoke(cx, cy) }
        return tapAt(service, cx, cy)
    }

    private fun tapAt(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }
}
