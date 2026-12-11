package com.jdene.riderremote.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.RectF
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.jdene.riderremote.data.MacroStore
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 매크로가 실행될 때 "어디를 눌렀는지 / 어디로 밀었는지 / 무슨 동작이었는지"를
 * 화면 위에 0.45초 동안 반짝 보여 주는 시각화 오버레이 (0.2.4).
 *
 * 안전 규칙
 *  - `FLAG_NOT_TOUCHABLE` 창만 씁니다. 그래서 배달앱 터치·제스처를 가로채지 않습니다.
 *  - 홈 화면 스위치(`MacroStore.showExecutionVisual`)가 꺼져 있거나 오버레이 권한이 없으면 아무것도 띄우지 않습니다.
 *  - 창을 못 붙이는 기기·상황(다른 앱이 오버레이를 막은 경우 등)에서도 매크로 실행은 그대로 진행됩니다.
 *    (표시는 `runCatching`으로 감싸 실패해도 예외를 밖으로 던지지 않습니다)
 *  - 이 앱은 소리를 내지 않습니다. 이 오버레이 뷰도 `isSoundEffectsEnabled = false`입니다.
 */
object ExecutionVisual {

    private const val DURATION_MS = 450L

    private var windowManager: WindowManager? = null
    private var currentView: View? = null
    private var animator: ValueAnimator? = null

    /** 탭·화면 버튼 자동: 눌린 자리에 민트색 리플 + 작은 라벨 */
    fun tap(context: Context, x: Float, y: Float, label: String?) {
        show(context, Shape.Tap(x, y, label))
    }

    /** 스와이프: 시작 → 끝 선과 화살표, 그 위를 지나가는 점 */
    fun swipe(context: Context, fromX: Float, fromY: Float, toX: Float, toY: Float, label: String?) {
        show(context, Shape.Swipe(fromX, fromY, toX, toY, label))
    }

    /** 앱 켜기 · 뒤로가기처럼 화면의 한 점을 누르지 않는 동작: 위쪽 가운데 알약 배지 */
    fun badge(context: Context, text: String) {
        show(context, Shape.Badge(text))
    }

    private fun show(context: Context, shape: Shape) {
        val appContext = context.applicationContext
        if (!MacroStore(appContext).showExecutionVisual) return
        if (!Settings.canDrawOverlays(appContext)) return

        clear()
        runCatching {
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val view = VisualView(appContext, shape)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
            }
            wm.addView(view, params)
            windowManager = wm
            currentView = view

            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = DURATION_MS
                addUpdateListener { animation ->
                    view.progress = animation.animatedValue as Float
                    view.invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        clear()
                    }
                })
                start()
            }
        }.onFailure { clear() }
    }

    private fun clear() {
        // 애니메이션이 끝나며 부르는 경우 자기 자신을 다시 취소하지 않도록 참조를 먼저 비웁니다.
        val running = animator
        animator = null
        runCatching { running?.cancel() }
        val view = currentView
        val wm = windowManager
        currentView = null
        windowManager = null
        if (view != null && wm != null) {
            runCatching { wm.removeView(view) }
        }
    }

    private sealed interface Shape {
        data class Tap(val x: Float, val y: Float, val label: String?) : Shape
        data class Swipe(
            val fromX: Float,
            val fromY: Float,
            val toX: Float,
            val toY: Float,
            val label: String?
        ) : Shape
        data class Badge(val text: String) : Shape
    }

    /** 화면 전체 크기의 투명 뷰. 진행도(0~1)에 따라 모양만 그립니다. */
    private class VisualView(context: Context, private val shape: Shape) : View(context) {

        var progress: Float = 0f

        private val density = resources.displayMetrics.density
        private val mint = Color.parseColor("#4DE1C1")
        private val mintSoft = Color.parseColor("#8FF5E2")

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mint
            style = Paint.Style.STROKE
            strokeWidth = dp(5f)
            strokeCap = Paint.Cap.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mintSoft
            style = Paint.Style.FILL
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = dp(13f)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            isAntiAlias = true
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6101418")
            style = Paint.Style.FILL
        }
        private val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mint
            style = Paint.Style.STROKE
            strokeWidth = dp(2f)
        }

        init {
            // 이 앱은 소리를 내지 않습니다. 뷰가 낼 수 있는 시스템 클릭음도 꺼 둡니다.
            isSoundEffectsEnabled = false
        }

        private fun dp(value: Float): Float = value * density

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val p = progress.coerceIn(0f, 1f)
            when (val current = shape) {
                is Shape.Tap -> drawTap(canvas, current, p)
                is Shape.Swipe -> drawSwipe(canvas, current, p)
                is Shape.Badge -> drawBadge(canvas, current, p)
            }
        }

        private fun drawTap(canvas: Canvas, tap: Shape.Tap, p: Float) {
            val fade = fadeOut(p)

            // 퍼져 나가는 민트색 리플 두 겹
            strokePaint.strokeWidth = dp(4f)
            strokePaint.alpha = (230 * (1f - p)).toInt().coerceIn(0, 255)
            canvas.drawCircle(tap.x, tap.y, dp(12f) + dp(34f) * p, strokePaint)
            strokePaint.strokeWidth = dp(2f)
            strokePaint.alpha = (140 * (1f - p)).toInt().coerceIn(0, 255)
            canvas.drawCircle(tap.x, tap.y, dp(12f) + dp(20f) * p, strokePaint)

            // 눌린 중심점
            fillPaint.alpha = (235 * fade).toInt().coerceIn(0, 255)
            canvas.drawCircle(tap.x, tap.y, dp(7f), fillPaint)

            tap.label?.takeIf { it.isNotBlank() }?.let { label ->
                drawLabelPill(canvas, label, tap.x, tap.y - dp(34f), fade)
            }
        }

        private fun drawSwipe(canvas: Canvas, swipe: Shape.Swipe, p: Float) {
            val fade = fadeOut(p)
            val from = PointF(swipe.fromX, swipe.fromY)
            val to = PointF(swipe.toX, swipe.toY)

            // 이동 경로
            strokePaint.strokeWidth = dp(5f)
            strokePaint.alpha = (210 * fade).toInt().coerceIn(0, 255)
            canvas.drawLine(from.x, from.y, to.x, to.y, strokePaint)

            // 도착점 표시
            strokePaint.strokeWidth = dp(3f)
            strokePaint.alpha = (200 * fade).toInt().coerceIn(0, 255)
            canvas.drawCircle(to.x, to.y, dp(13f), strokePaint)

            // 진행 중인 점이 경로를 따라 움직입니다.
            val cx = from.x + (to.x - from.x) * p
            val cy = from.y + (to.y - from.y) * p
            fillPaint.alpha = 255
            canvas.drawCircle(cx, cy, dp(9f), fillPaint)

            // 도착점 화살촉
            val angle = atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
            val arrow = dp(15f)
            val spread = 0.45
            strokePaint.strokeWidth = dp(5f)
            strokePaint.alpha = (210 * fade).toInt().coerceIn(0, 255)
            canvas.drawLine(
                to.x,
                to.y,
                to.x - (arrow * cos(angle - spread)).toFloat(),
                to.y - (arrow * sin(angle - spread)).toFloat(),
                strokePaint
            )
            canvas.drawLine(
                to.x,
                to.y,
                to.x - (arrow * cos(angle + spread)).toFloat(),
                to.y - (arrow * sin(angle + spread)).toFloat(),
                strokePaint
            )

            swipe.label?.takeIf { it.isNotBlank() }?.let { label ->
                drawLabelPill(canvas, label, (from.x + to.x) / 2f, (from.y + to.y) / 2f - dp(28f), fade)
            }
        }

        private fun drawBadge(canvas: Canvas, badge: Shape.Badge, p: Float) {
            val fade = fadeOut(p)
            val text = badge.text
            val textWidth = textPaint.measureText(text)
            val pillWidth = textWidth + dp(36f)
            val pillHeight = dp(42f)
            val left = (width - pillWidth) / 2f
            val top = dp(54f)
            val rect = RectF(left, top, left + pillWidth, top + pillHeight)

            pillPaint.alpha = (225 * fade).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, dp(21f), dp(21f), pillPaint)
            pillStrokePaint.alpha = (210 * fade).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, dp(21f), dp(21f), pillStrokePaint)

            textPaint.alpha = (255 * fade).toInt().coerceIn(0, 255)
            val baseline = top + pillHeight / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(text, width / 2f, baseline, textPaint)
        }

        private fun drawLabelPill(canvas: Canvas, label: String, centerX: Float, centerY: Float, fade: Float) {
            val textWidth = textPaint.measureText(label)
            val padH = dp(9f)
            val padV = dp(5f)
            val halfW = textWidth / 2f + padH
            val halfH = textPaint.textSize / 2f + padV
            val rect = RectF(
                (centerX - halfW).coerceAtLeast(dp(2f)),
                centerY - halfH,
                (centerX + halfW).coerceAtMost(width - dp(2f)),
                centerY + halfH
            )

            pillPaint.alpha = (190 * fade).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, dp(10f), dp(10f), pillPaint)
            textPaint.alpha = (255 * fade).toInt().coerceIn(0, 255)
            val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, (rect.left + rect.right) / 2f, baseline, textPaint)
        }

        /** 시작 직후 살짝 나타나고, 끝에서 부드럽게 사라지게 하는 배율 */
        private fun fadeOut(p: Float): Float = when {
            p < 0.12f -> 0.4f + 0.6f * (p / 0.12f)
            p > 0.75f -> 1f - (p - 0.75f) / 0.25f
            else -> 1f
        }
    }
}
