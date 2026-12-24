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
import com.jdene.riderremote.data.VoiceMatchPolicy

/**
 * 1.2.14 v10: 보이스 터치 화면 위 표시(접근성 오버레이).
 *
 * 1.2.14 v10 변경 — "알약이 보기 싫다" (`#38266`) ·
 *  - `듣는 중…` · `시도 중…` · `보이스 터치 ON/OFF` · `완료` **위쪽 알약 배지를 전부 제거**했습니다.
 *    상태는 플로팅 아이콘의 숨쉬기(Breathing) 애니메이션·초록 번쩍으로만 보여 줍니다.
 *  - 위쪽 알약(`showNotice`)은 **실패·오류 때만** 짧게(1.2~1.8초) 표시합니다.
 *  - 중복 항목 선택(`하나 · 둘 · 셋` 배지와 아래쪽 안내)은 그대로 유지합니다.
 *
 * 안전 규칙
 *  - `TYPE_ACCESSIBILITY_OVERLAY` + `FLAG_NOT_TOUCHABLE` 이라 터치를 가로채지 않습니다.
 *  - 접근성 서비스가 없거나(테스트 화면 단독) 창을 못 붙이는 상황에서도 조용히 넘어갑니다.
 *  - 모든 추가·제거는 메인 루퍼에서만 합니다.
 */
object VoiceOverlay {

    private const val TAG = "VoiceTouch"

    /** 1.2.14 v10: 오류 알약은 1.2~1.8초만 표시합니다. */
    const val ERROR_MIN_DURATION_MS = 1200L
    const val ERROR_MAX_DURATION_MS = 1800L

    data class ChoiceBadge(val bounds: VoiceMatchPolicy.IntRect, val label: String)

    /** 안내 알약의 색 — 오류는 빨강, 켜짐은 청록, 꺼짐은 회색 계열 */
    enum class NoticeStyle { ERROR, ON, OFF }

    private val main = Handler(Looper.getMainLooper())
    private var view: VoiceOverlayView? = null
    private var windowManager: WindowManager? = null
    private var noticeHideRunnable: Runnable? = null

    /**
     * 짧은 안내 문구를 화면 위쪽에 잠깐 띄웁니다. 터치를 가로채지 않는 오버레이이고,
     * 시간이 지나면 스스로 사라집니다.
     *
     * 1.2.14 v10: 실패·오류 안내 전용으로 씁니다. 오류 알약 표시 시간은 1.2~1.8초로 자릅니다.
     * `듣는 중`·`완료`·`ON/OFF` 같은 정상 상태 알약은 더 이상 이 함수로 띄우지 않습니다.
     *
     * - 여러 번 불러도 **이전 숨김 예약을 먼저 취소**하고 글자를 새것으로 바꿔 쌓이지 않습니다.
     * - 오버레이를 실제로 붙였으면 true, 서비스가 없거나 창을 못 붙였으면 false 를 돌려줍니다
     *   (호출자가 토스트로 대체할지 판단할 수 있게).
     */
    fun showNotice(
        service: AccessibilityService?,
        text: String,
        durationMs: Long = 1500L,
        style: NoticeStyle = NoticeStyle.ERROR
    ): Boolean {
        if (service == null || text.isBlank()) return false
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { showNotice(service, text, durationMs, style) }
            return true
        }
        // 이전 안내의 숨김 예약을 즉시 취소한 뒤 새 안내로 바꿉니다.
        cancelNoticeHide()
        val v = ensureAttached(service) ?: return false
        v.noticeText = text
        v.noticeStyle = style
        v.invalidate()
        // 1.2.14 v10: 오류 알약은 1.2~1.8초만 — 그 밖(방어적)은 0.3~1.8초로 자릅니다.
        val effectiveMs = if (style == NoticeStyle.ERROR) {
            durationMs.coerceIn(ERROR_MIN_DURATION_MS, ERROR_MAX_DURATION_MS)
        } else {
            durationMs.coerceIn(300L, ERROR_MAX_DURATION_MS)
        }
        val r = Runnable {
            noticeHideRunnable = null
            if (view === v) {
                v.noticeText = null
                v.invalidate()
                if (v.badges.isEmpty() && v.hint.isNullOrBlank()) {
                    removeInternal()
                }
            }
        }
        noticeHideRunnable = r
        main.postDelayed(r, effectiveMs)
        return true
    }

    fun showChoices(service: AccessibilityService?, badges: List<ChoiceBadge>, hint: String) {
        if (service == null) return
        onMain {
            val v = ensureAttached(service) ?: return@onMain
            cancelNoticeHide()
            v.noticeText = null
            v.badges = badges
            v.hint = hint
            v.invalidate()
        }
    }

    fun hide() {
        onMain { removeInternal() }
    }

    private fun cancelNoticeHide() {
        noticeHideRunnable?.let { main.removeCallbacks(it) }
        noticeHideRunnable = null
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun ensureAttached(service: AccessibilityService): VoiceOverlayView? {
        val existing = view
        if (existing != null) {
            if (existing.isAttachedToWindow) return existing
            removeInternal()
        }
        return try {
            val manager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val overlay = VoiceOverlayView(service)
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
            manager.addView(overlay, params)
            view = overlay
            windowManager = manager
            overlay
        } catch (t: Throwable) {
            Log.w(TAG, "VoiceOverlay attach failed: ${t.javaClass.simpleName}: ${t.message}")
            view = null
            windowManager = null
            null
        }
    }

    private fun removeInternal() {
        cancelNoticeHide()
        val v = view
        val wm = windowManager
        view = null
        windowManager = null
        if (v != null && wm != null) {
            runCatching { wm.removeViewImmediate(v) }
        }
    }
}

/** 오류 알약과 중복 선택 배지를 그리는 투명 뷰. (1.2.14 v10: 듣는 중 알약 제거) */
private class VoiceOverlayView(context: Context) : View(context) {

    var noticeText: String? = null
    var noticeStyle: VoiceOverlay.NoticeStyle = VoiceOverlay.NoticeStyle.ERROR
    var badges: List<VoiceOverlay.ChoiceBadge> = emptyList()
    var hint: String? = null

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity

    private val badgeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF23AEEB0.toInt()
        style = Paint.Style.FILL
    }
    private val badgeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
    }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B1026.toInt()
        textAlign = Paint.Align.CENTER
        textSize = sp(16f)
        isFakeBoldText = true
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = sp(15f)
        isFakeBoldText = true
    }
    private val hintBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF2B45309.toInt()
        style = Paint.Style.FILL
    }
    private val noticeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF2B91C1C.toInt()
        style = Paint.Style.FILL
    }
    private val noticeNeutralBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF2141B38.toInt()
        style = Paint.Style.FILL
    }
    private val noticeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
    }
    private val noticeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = sp(15f)
        isFakeBoldText = true
    }

    private fun dp(value: Float): Float = value * density
    private fun sp(value: Float): Float = value * scaled

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val notice = noticeText
        if (!notice.isNullOrBlank()) {
            // 1.2.14 v10: 듣는 중 알약이 없어졌으므로 오류 알약은 화면 위쪽(16%)에 바로 표시합니다.
            val tw = noticeTextPaint.measureText(notice)
            val pillW = (tw + dp(40f)).coerceAtMost(w - dp(24f))
            val pillH = dp(40f)
            val cx = w / 2f
            val cy = h * 0.16f
            val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
            if (noticeStyle == VoiceOverlay.NoticeStyle.ERROR) {
                canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, noticeBg)
            } else {
                canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, noticeNeutralBg)
                noticeStroke.color = if (noticeStyle == VoiceOverlay.NoticeStyle.ON) {
                    0xCC3AEEB0.toInt()
                } else {
                    0xCC9AA0A6.toInt()
                }
                canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, noticeStroke)
            }
            val baseline = cy - (noticeTextPaint.descent() + noticeTextPaint.ascent()) / 2f
            canvas.drawText(notice, cx, baseline, noticeTextPaint)
        }

        if (badges.isNotEmpty()) {
            val radius = dp(27f)
            for (badge in badges) {
                val cx = badge.bounds.centerX.coerceIn(dp(36f), w - dp(36f))
                val cy = badge.bounds.centerY.coerceIn(dp(80f), h - dp(120f))
                canvas.drawCircle(cx, cy, radius, badgeFill)
                canvas.drawCircle(cx, cy, radius, badgeStroke)
                val baseline = cy - (badgeText.descent() + badgeText.ascent()) / 2f
                canvas.drawText(badge.label, cx, baseline, badgeText)
            }
        }

        val hintText = hint
        if (!hintText.isNullOrBlank()) {
            val tw = smallTextPaint.measureText(hintText)
            val pillW = (tw + dp(44f)).coerceAtMost(w - dp(24f))
            val pillH = dp(40f)
            val cx = w / 2f
            val cy = h * 0.86f
            val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
            canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, hintBg)
            val baseline = cy - (smallTextPaint.descent() + smallTextPaint.ascent()) / 2f
            canvas.drawText(hintText, cx, baseline, smallTextPaint)
        }
    }
}
