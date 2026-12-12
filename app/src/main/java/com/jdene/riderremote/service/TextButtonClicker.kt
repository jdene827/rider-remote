package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 화면에 떠 있는 배달앱 등의 노드 트리에서 지정한 글자(예: 수락, 거절, 도착)가 들어간 버튼을 찾아 클릭합니다.
 */
object TextButtonClicker {

    private const val MAX_VISITED_NODES = 6000
    private const val MAX_PARENT_STEPS = 6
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
        if (search(service, roots, cleaned, requireButtonLike = true, onFound)) return true
        return search(service, roots, cleaned, requireButtonLike = false, onFound)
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
                val visible = hits.filter { it.isVisibleToUser }
                val hidden = hits.filterNot { it.isVisibleToUser || isHiddenAndEmpty(it) }
                val ordered = visible.filter { isButtonLike(it) } +
                    visible.filterNot { isButtonLike(it) } +
                    hidden.filter { isButtonLike(it) } +
                    hidden.filterNot { isButtonLike(it) }
                ordered.forEach { node ->
                    if (matchesKeyword(node, keywords, requireButtonLike = false) &&
                        tryClickNode(service, node, onFound)
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun search(
        service: AccessibilityService,
        roots: List<AccessibilityNodeInfo>,
        keywords: List<String>,
        requireButtonLike: Boolean,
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

            if (isHiddenAndEmpty(node)) continue

            if (matchesKeyword(node, keywords, requireButtonLike) &&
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

    private fun isHiddenAndEmpty(node: AccessibilityNodeInfo): Boolean {
        if (node.isVisibleToUser) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return rect.width() <= 0 || rect.height() <= 0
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
        runCatching {
            node.extras?.keySet()?.forEach { key ->
                (node.extras?.get(key) as? CharSequence)?.toString()?.let { add(it) }
            }
        }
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
        var current: AccessibilityNodeInfo? = node
        var step = 0
        while (current != null && step <= MAX_PARENT_STEPS) {
            if (current.isClickable) return true
            if (current.className?.toString()?.contains("Button", ignoreCase = true) == true) {
                return true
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