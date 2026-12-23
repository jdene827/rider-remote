package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.jdene.riderremote.R
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.VoiceButtonInspectorPolicy
import com.jdene.riderremote.data.VoiceInspectorScan
import com.jdene.riderremote.data.VoiceMatchPolicy
import com.jdene.riderremote.data.VoiceStateBus

/**
 * 1.2.14 v10: `화면 버튼 이름 보기` (`#38237`, `#38242`, `#38247`).
 *
 * 화면에 글씨 없이 아이콘으로만 보이는 버튼(예: 배민 우측 상단 `≡`)의 **숨은 이름**
 * (`contentDescription`)을 확인하는 도구입니다.
 *
 * 흐름
 *  1. 보이스 탭에서 버튼을 누르면 `3초 뒤 다른 앱 화면을 스캔합니다` 토스트 뒤 예약됩니다.
 *  2. 3초 뒤 현재 화면(자사 앱 제외)의 **클릭 가능한 아이콘**(`text` 가 비어 있고
 *     `contentDescription` 이 있는 노드)을 최대 30개 모읍니다.
 *  3. [VoiceButtonInspectorOverlay] 로 각 아이콘 위에 작은 반투명 이름 태그를 5초간 띄웁니다.
 *  4. 결과를 [MacroStore] 최근 스캔 목록에 저장해, 앱으로 돌아오면 보이스 탭의 접힘 섹션
 *     `"앱별 버튼 숨은 이름 목록"` 에서도 다시 볼 수 있습니다.
 */
object VoiceButtonInspector {

    private const val TAG = "VoiceTouch"
    private const val MAX_SCAN_NODES = 1500
    private const val MAX_SCAN_DEPTH = 40

    data class Tag(val bounds: VoiceMatchPolicy.IntRect, val label: String)

    private val main = Handler(Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null

    /** 3초(기본) 뒤 현재 활성 화면을 스캔하도록 예약합니다. 이전 예약은 취소합니다. */
    fun scheduleScan(
        service: AccessibilityService?,
        delayMs: Long = VoiceButtonInspectorPolicy.DELAY_MS
    ) {
        if (service == null) return
        onMain {
            cancelPending()
            val r = Runnable {
                pendingRunnable = null
                runCatching { scanNow(service) }
                    .onFailure { Log.w(TAG, "inspector scan failed: ${it.javaClass.simpleName}: ${it.message}") }
            }
            pendingRunnable = r
            main.postDelayed(r, delayMs.coerceAtLeast(0L))
        }
    }

    fun cancelPending() {
        pendingRunnable?.let { main.removeCallbacks(it) }
        pendingRunnable = null
    }

    /** 서비스 해제 시 — 예약과 태그 오버레이를 모두 정리합니다. */
    fun cancelAll() {
        onMain { cancelPending() }
        VoiceButtonInspectorOverlay.hide()
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    /**
     * 1.2.14 v11: 지금 활성 화면을 **즉시** 스캔해 숨은 이름 태그([VoiceButtonInspectorOverlay])를 띄우고
     * 최근 스캔([MacroStore.saveInspectorScan])에 저장합니다. 3초 대기([scheduleScan]) 없이 내장 음성 명령
     * `버튼 이름`에서 바로 부릅니다.
     * @return 화면에 표시한 버튼 이름 태그 수. 자사 앱·스캔 불가·찾은 것 없음이면 0.
     */
    fun scanNow(service: AccessibilityService): Int {
        cancelPending()
        val ownPkg = runCatching { service.packageName?.toString() }.getOrNull()
        val root = runCatching { service.rootInActiveWindow }.getOrNull()
        val pkg = runCatching { root?.packageName?.toString()?.trim() }.getOrNull().orEmpty()
        if (root == null || !VoiceButtonInspectorPolicy.isScannablePackage(pkg, ownPkg)) {
            toast(service, service.getString(R.string.toast_voice_inspector_no_app))
            return 0
        }
        val (screenW, screenH) = DisplayGeometry.sizeOf(service)
        val screenWInt = screenW.toInt().coerceAtLeast(1)
        val screenHInt = screenH.toInt().coerceAtLeast(1)
        val found = ArrayList<Tag>()
        val seen = HashSet<String>()
        collect(
            node = root,
            activePkg = pkg,
            ownPkg = ownPkg,
            screenW = screenWInt,
            screenH = screenHInt,
            out = found,
            seen = seen,
            depth = 0
        )
        if (found.isEmpty()) {
            toast(service, service.getString(R.string.toast_voice_inspector_empty))
            return 0
        }
        val tags = found.take(VoiceButtonInspectorPolicy.MAX_BUTTONS)
        VoiceButtonInspectorOverlay.show(service, tags, VoiceButtonInspectorPolicy.OVERLAY_DURATION_MS)
        val appLabel = appLabel(service, pkg)
        runCatching {
            MacroStore(service).saveInspectorScan(
                VoiceInspectorScan(
                    packageName = pkg,
                    appLabel = appLabel,
                    scannedAtMillis = System.currentTimeMillis(),
                    buttons = tags.map { it.label }.distinct()
                )
            )
            VoiceStateBus.notifyChanged()
        }.onFailure {
            Log.w(TAG, "inspector save failed: ${it.javaClass.simpleName}: ${it.message}")
        }
        return tags.size
    }

    private fun collect(
        node: AccessibilityNodeInfo,
        activePkg: String,
        ownPkg: String?,
        screenW: Int,
        screenH: Int,
        out: MutableList<Tag>,
        seen: HashSet<String>,
        depth: Int
    ) {
        if (out.size >= MAX_SCAN_NODES || depth > MAX_SCAN_DEPTH) return
        try {
            val pkg = node.packageName?.toString().orEmpty()
            if (ownPkg.isNullOrEmpty() || pkg != ownPkg) {
                val rect = Rect()
                runCatching { node.getBoundsInScreen(rect) }
                val bounds = VoiceMatchPolicy.IntRect(rect.left, rect.top, rect.right, rect.bottom)
                val outside = !rect.isEmpty && (rect.left >= screenW || rect.top >= screenH || rect.right <= 0 || rect.bottom <= 0)
                val stale = VoiceMatchPolicy.isSuspiciousStaleBounds(bounds, screenW, screenH)
                val hasVisibleText = !runCatching { node.text?.toString() }.getOrNull().isNullOrBlank()
                val description = runCatching { node.contentDescription?.toString() }.getOrNull().orEmpty()
                val visible = runCatching { node.isVisibleToUser }.getOrDefault(false)
                val clickableLike = isClickableLike(node)
                if (!outside && VoiceButtonInspectorPolicy.isInspectable(
                        isVisible = visible,
                        boundsEmpty = rect.isEmpty,
                        staleBounds = stale,
                        hasVisibleText = hasVisibleText,
                        description = description,
                        clickableLike = clickableLike
                    )
                ) {
                    val label = VoiceButtonInspectorPolicy.displayLabel(description)
                    val key = "$activePkg|$label|${rect.toShortString()}"
                    if (seen.add(key)) {
                        out.add(Tag(bounds, label))
                        if (out.size >= MAX_SCAN_NODES) return
                    }
                }
            }
            val count = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until count) {
                if (out.size >= MAX_SCAN_NODES) return
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                collect(child, activePkg, ownPkg, screenW, screenH, out, seen, depth + 1)
            }
        } catch (_: Throwable) {
        }
    }

    /** 자기 자신·가까운 부모(최대 2칸)가 클릭 가능하거나 Button 클래스·ACTION_CLICK 이 있는지. */
    private fun isClickableLike(node: AccessibilityNodeInfo): Boolean {
        if (runCatching { node.isClickable && node.isEnabled }.getOrDefault(false)) return true
        val cls = runCatching { node.className?.toString() }.getOrNull() ?: ""
        if (cls.contains("Button", ignoreCase = true) &&
            runCatching { node.isEnabled }.getOrDefault(false)
        ) return true
        if (runCatching {
                node.isEnabled && node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
            }.getOrDefault(false)
        ) return true
        var parent = runCatching { node.parent }.getOrNull()
        var depth = 0
        while (parent != null && depth <= 2) {
            if (runCatching { parent.isClickable && parent.isEnabled }.getOrDefault(false)) return true
            parent = runCatching { parent.parent }.getOrNull()
            depth++
        }
        return false
    }

    private fun appLabel(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg

    private fun toast(service: AccessibilityService, text: String) {
        runCatching {
            Toast.makeText(service.applicationContext, text, Toast.LENGTH_SHORT).show()
        }
    }
}
