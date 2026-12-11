package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 화면에 떠 있는 배달앱 등의 노드 트리에서 지정한 글자(예: 수락, 거절)가 들어간 버튼을 찾아 클릭합니다.
 */
object TextButtonClicker {

    private const val MAX_VISITED_NODES = 3000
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
        val cleanedKeywords = keywords.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanedKeywords.isEmpty()) return false

        val roots = collectRoots(service)
        if (roots.isEmpty()) return false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        roots.forEach { queue.addLast(it) }

        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_VISITED_NODES) {
            val node = queue.removeFirst()
            visited++

            if (matchesKeyword(node, cleanedKeywords) && tryClickNode(service, node, onFound)) {
                return true
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
            }
        }

        return false
    }

    private fun collectRoots(service: AccessibilityService): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        fun addIfUnique(node: AccessibilityNodeInfo?) {
            if (node != null && roots.none { it == node }) {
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

    private fun matchesKeyword(node: AccessibilityNodeInfo, keywords: List<String>): Boolean {
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.isEmpty() && description.isEmpty()) return false

        return keywords.any { keyword ->
            (text.isNotEmpty() && text.contains(keyword, ignoreCase = true)) ||
                (description.isNotEmpty() && description.contains(keyword, ignoreCase = true))
        }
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
        runCatching { onFound?.invoke(bounds.exactCenterX(), bounds.exactCenterY()) }

        var current: AccessibilityNodeInfo? = node
        for (step in 0..MAX_PARENT_STEPS) {
            val candidate = current ?: break
            if (candidate.isClickable && candidate.isEnabled) {
                if (candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                break
            }
            current = candidate.parent
        }

        return tapAt(service, bounds.exactCenterX(), bounds.exactCenterY())
    }

    private fun tapAt(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }
}
