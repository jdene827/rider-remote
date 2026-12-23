package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.jdene.riderremote.data.VoiceButtonInspectorPolicy

/**
 * 1.2.14 v10: `화면 버튼 이름 보기` 결과 태그 오버레이 (`VoiceButtonInspectorOverlay`).
 *
 * 스캔된 아이콘 각각의 위(공간이 없으면 아래)에 작은 반투명 이름 태그를 **5초간** 표시합니다.
 * `FLAG_NOT_TOUCHABLE` 이라 터치를 가로채지 않고, 시간이 지나면 스스로 사라집니다.
 */
object VoiceButtonInspectorOverlay {

    private const val TAG = "VoiceTouch"

    private val main = Handler(Looper.getMainLooper())
    private var view: TagsView? = null
    private var windowManager: WindowManager? = null
    private var hideRunnable: Runnable? = null

    fun show(
        service: AccessibilityService?,
        tags: List<VoiceButtonInspector.Tag>,
        durationMs: Long = VoiceButtonInspectorPolicy.OVERLAY_DURATION_MS
    ) {
        if (service == null || tags.isEmpty()) return
        onMain {
            hideInternal()
            try {
                val manager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val v = TagsView(service, tags)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                manager.addView(v, params)
                view = v
                windowManager = manager
                val r = Runnable { hideInternal() }
                hideRunnable = r
                main.postDelayed(r, durationMs.coerceAtLeast(500L))
            } catch (t: Throwable) {
                Log.w(TAG, "VoiceButtonInspectorOverlay attach failed: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    fun hide() {
        onMain { hideInternal() }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun hideInternal() {
        hideRunnable?.let { main.removeCallbacks(it) }
        hideRunnable = null
        val v = view
        val wm = windowManager
        view = null
        windowManager = null
        if (v != null && wm != null) {
            runCatching { wm.removeViewImmediate(v) }
        }
    }

    private class TagsView(
        context: Context,
        private val tags: List<VoiceButtonInspector.Tag>
    ) : View(context) {

        private val density = resources.displayMetrics.density
        private val scaled = resources.displayMetrics.scaledDensity

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE6101418.toInt()
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC2AC1BC.toInt()
            style = Paint.Style.STROKE
            strokeWidth = dp(1.4f)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = sp(12f)
            isFakeBoldText = true
        }

        private fun dp(value: Float): Float = value * density
        private fun sp(value: Float): Float = value * scaled

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val padH = dp(8f)
            val pillH = dp(26f)
            val gap = dp(6f)
            for (tag in tags) {
                val text = tag.label
                val tw = textPaint.measureText(text)
                val pillW = (tw + padH * 2f).coerceAtMost(w - dp(16f))
                val cx = tag.bounds.centerX.coerceIn(pillW / 2f + dp(4f), w - pillW / 2f - dp(4f))
                // 아이콘 위에 놓고, 화면 위쪽(상태바)에 걸리면 아래쪽에 놓습니다.
                var cy = tag.bounds.top - gap - pillH / 2f
                if (cy - pillH / 2f < dp(28f)) {
                    cy = tag.bounds.bottom + gap + pillH / 2f
                }
                cy = cy.coerceIn(pillH / 2f + dp(4f), h - pillH / 2f - dp(4f))
                val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
                canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, bgPaint)
                canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)
                val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(text, cx, baseline, textPaint)
            }
        }
    }
}
