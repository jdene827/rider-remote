package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.ScreenPoint

/**
 * 화면에 떠 있는 현재 앱·창의 노드 트리에서 지정한 글자(예: 수락, 거절, 도착)가 들어간 버튼을 찾아 클릭합니다.
 * 대상 앱을 특정 앱으로 제한하지 않으며, 사용자가 리모콘을 눌렀을 때만 등록한 글자를 찾습니다.
 *
 * 1.2.5: 글자를 찾은 뒤 누르지 않고 **그 자리에서 방향 스와이프**를 하는 길도 함께 맡습니다
 * ([swipe]). 쿠팡이츠 `수락`처럼 슬라이더를 끝까지 밀어야 하는 화면에서 씁니다.
 *
 * 1.2.6: 화면에 보이지 않는 노드는 글자 매칭 대상에서 뺍니다(`isVisibleToUser`).
 * 누르기는 **버튼 모양 노드만** 허용하고, 버튼이 아닌 일반 글자로 내려가는 폴백을 없앴습니다.
 * `node.extras`(숨은 번들 메타데이터)도 글자 후보에서 뺐습니다.
 *
 * 1.2.8: 버튼 모양 판정(`isButtonLike`)이 조상 6단계의 클릭 가능한 리스트 항목까지 통과시켜
 * 일반 텍스트를 오클릭하던 문제를 줄였습니다. 조상 탐색을 3단계로 줄이고, 글자 노드가
 * 클릭 가능한 조상보다 지나치게 작으면(높이 32%·면적 8% 미만) 리스트 항목 안의 일반 글자로 봅니다.
 * 대상 앱은 제한하지 않으며, 사용자가 리모콘을 눌렀을 때 현재 열린 앱·창에서 등록한 글자를 찾습니다.
 */
object TextButtonClicker {

    private const val MAX_VISITED_NODES = 6000
    /** 1.2.8: 클릭 가능한 버튼을 찾기 위해 거슬러 올라가는 최대 조상 단계. */
    private const val MAX_BUTTON_ANCESTOR_STEPS = 3
    /** 1.2.8: 버튼 클릭 시 실제 눌림 동작을 찾기 위해 올라가는 최대 조상 단계. */
    private const val MAX_PARENT_STEPS = 6
    /** 1.2.8: 글자 노드 높이가 클릭 가능한 조상 높이의 이 비율보다 작으면 리스트 항목 내부 글자로 봅니다. */
    private const val MIN_BUTTON_LABEL_HEIGHT_RATIO = 0.32f
    /** 1.2.8: 글자 노드 면적이 클릭 가능한 조상 면적의 이 비율보다 작아도 리스트 항목 내부 글자로 봅니다. */
    private const val MIN_BUTTON_LABEL_AREA_RATIO = 0.08f
    private const val TAP_DURATION_MS = 60L

    /**
     * @param onFound 글자를 찾아 누르기 직전에 호출됩니다(누를 자리의 화면 중심 좌표).
     *                매크로 실행 시각화가 이 좌표에 리플을 그립니다.
     */
    fun click(
        service: AccessibilityService,
        keywords: List<String>,
        onFound: ((Float, Float) -> Unit)? = null
    ): Boolean {
        val cleaned = keywords.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return false

        val roots = collectRoots(service)
        if (roots.isEmpty()) return false

        if (searchByPlatformApi(service, roots, cleaned, onFound)) return true
        return search(service, roots, cleaned, onFound)
    }

    private fun searchByPlatformApi(
        service: AccessibilityService,
        roots: List<AccessibilityNodeInfo>,
        keywords: List<String>,
        onFound: ((Float, Float) -> Unit)?
    ): Boolean {
        roots.forEach { root ->
            keywords.forEach { keyword ->
                val hits = runCatching { root.findAccessibilityNodeInfosByText(keyword) }.getOrNull().orEmpty()
                // 1.2.6: 화면에 보이는 버튼 모양 노드만 누릅니다.
                val targets = hits.filter { it.isVisibleToUser && isButtonLike(it) }
                targets.forEach { node ->
                    if (matchesKeyword(node, keywords, requireButtonLike = true) &&
                        tryClickNode(service, node, onFound)
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    /**
     * 1.2.5: 글자를 찾아 누르지 않고, 그 글자 노드의 화면 영역만 돌려줍니다.
     * 찾는 순서는 [click] 과 같습니다(플랫폼 API → 버튼 모양 DFS → 전체 DFS).
     */
    fun findBounds(service: AccessibilityService, keywords: List<String>): Rect? {
        val cleaned = keywords.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return null

        val roots = collectRoots(service)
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
        val bounds = findBounds(service, keywords) ?: return false
        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        val (from, to) = AutoTextSwipe.path(bounds, direction, screenWidth, screenHeight)
        runCatching { onPath?.invoke(from.x, from.y, to.x, to.y) }
        return swipeAt(service, from, to, AutoTextSwipe.durationMs(direction))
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
                val ordered = visible.filter { isButtonLike(it) } + visible.filterNot { isButtonLike(it) }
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
     * 1.2.6: 버튼 모양(`isButtonLike`)이면서 화면에 보이는 노드만 누릅니다.
     * 예전처럼 일반 글자까지 내려가는 폴백은 없앴습니다(숨은 글자·비버튼 오클릭 방지).
     */
    private fun search(
        service: AccessibilityService,
        roots: List<AccessibilityNodeInfo>,
        keywords: List<String>,
        onFound: ((Float, Float) -> Unit)?
    ): Boolean {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        for (i in roots.indices.reversed()) {
            stack.addFirst(roots[i])
        }

        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_VISITED_NODES) {
            val node = stack.removeFirst()
            visited++

            if (node.isVisibleToUser &&
                matchesKeyword(node, keywords, requireButtonLike = true) &&
                tryClickNode(service, node, onFound)
            ) {
                return true
            }

            val childCount = node.childCount
            for (i in (childCount - 1) downTo 0) {
                node.getChild(i)?.let { stack.addFirst(it) }
            }
        }

        return false
    }

    private fun collectRoots(service: AccessibilityService): List<AccessibilityNodeInfo> {
        val ownPkg = service.packageName
        val roots = mutableListOf<AccessibilityNodeInfo>()
        fun addIfUnique(node: AccessibilityNodeInfo?) {
            if (node == null) return
            val pkg = node.packageName?.toString()
            if (pkg == ownPkg) return
            if (roots.none { it == node }) {
                roots.add(node)
            }
        }

        runCatching { addIfUnique(service.rootInActiveWindow) }
        runCatching { service.windows }
            .getOrNull()
            ?.forEach { window ->
                runCatching { addIfUnique(window.root) }
            }

        return roots
    }

    @Suppress("DEPRECATION")
    private fun nodeTexts(node: AccessibilityNodeInfo): List<String> = buildList {
        node.text?.toString()?.let { add(it) }
        node.contentDescription?.toString()?.let { add(it) }
        node.hintText?.toString()?.let { add(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            node.paneTitle?.toString()?.let { add(it) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            node.stateDescription?.toString()?.let { add(it) }
        }
        // 1.2.6: node.extras(숨은 번들 메타데이터)는 글자 후보에서 뺍니다.
    }.map { it.trim() }.filter { it.isNotEmpty() }

    private fun normalize(raw: String): String =
        raw.filterNot { it.isWhitespace() }.lowercase()

    private fun matchesKeyword(
        node: AccessibilityNodeInfo,
        keywords: List<String>,
        requireButtonLike: Boolean
    ): Boolean {
        val texts = nodeTexts(node)
            .map { normalize(it) }
            .filter { it.isNotEmpty() }
        if (texts.isEmpty()) return false
        if (requireButtonLike && !isButtonLike(node)) return false

        return keywords.any { keyword ->
            val k = normalize(keyword)
            if (k.isEmpty()) return false
            texts.any { t -> if (k.length < 2) t == k else t.contains(k) }
        }
    }

    private fun isButtonLike(node: AccessibilityNodeInfo): Boolean {
        val nodeBounds = Rect()
        node.getBoundsInScreen(nodeBounds)
        val hasNodeBounds = nodeBounds.width() > 0 && nodeBounds.height() > 0

        var current: AccessibilityNodeInfo? = node
        var step = 0
        while (current != null && step <= MAX_BUTTON_ANCESTOR_STEPS) {
            val className = current.className?.toString()
            val looksLikeButtonClass = className?.contains("Button", ignoreCase = true) == true
            if (step == 0) {
                // 1.2.8: 글자 노드 자체가 클릭 가능하거나 버튼 클래스면 바로 버튼입니다.
                if (current.isClickable || looksLikeButtonClass) return true
            } else {
                // 1.2.8: 버튼 클래스로 명시된 조상은 그대로 버튼으로 봅니다.
                if (looksLikeButtonClass) return true
                if (current.isClickable) {
                    // 1.2.8: 클릭 가능한 조상이 커다란 리스트 항목·행이면, 그 안의 작은 일반 글자는 버튼이 아닙니다.
                    if (!hasNodeBounds) return false
                    val parentBounds = Rect()
                    current.getBoundsInScreen(parentBounds)
                    if (parentBounds.width() <= 0 || parentBounds.height() <= 0) return false
                    val heightRatio = nodeBounds.height().toFloat() / parentBounds.height()
                    val nodeArea = nodeBounds.width().toFloat() * nodeBounds.height()
                    val parentArea = parentBounds.width().toFloat() * parentBounds.height()
                    val areaRatio = if (parentArea > 0f) nodeArea / parentArea else 0f
                    if (heightRatio >= MIN_BUTTON_LABEL_HEIGHT_RATIO &&
                        areaRatio >= MIN_BUTTON_LABEL_AREA_RATIO
                    ) {
                        return true
                    }
                    // 이 클릭 가능한 조상이 너무 크면(리스트 항목 등) 더 위쪽의 클릭 가능한 컨테이너도 인정하지 않습니다.
                    return false
                }
            }
            current = current.parent
            step++
        }
        return false
    }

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
                if (candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    runCatching { onFound?.invoke(cx, cy) }
                    return true
                }
            }
            current = candidate.parent
        }

        if (tapAt(service, cx, cy)) {
            runCatching { onFound?.invoke(cx, cy) }
            return true
        }

        val ancestor = clickableAncestor
        if (ancestor != null) {
            val ancestorBounds = Rect()
            ancestor.getBoundsInScreen(ancestorBounds)
            if (ancestorBounds.width() > 0 && ancestorBounds.height() > 0) {
                val ax = ancestorBounds.exactCenterX()
                val ay = ancestorBounds.exactCenterY()
                if (tapAt(service, ax, ay)) {
                    runCatching { onFound?.invoke(ax, ay) }
                    return true
                }
            }
        }

        return false
    }

    private fun tapAt(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }
}