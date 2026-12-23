package com.jdene.riderremote.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.VisualStyle
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 매크로가 실행될 때 "어디를 눌렀는지 / 어디로 밀었는지 / 무슨 동작이었는지"를
 * 화면 위에 잠깐 보여 주는 시각화 오버레이 (0.2.4 도입, 0.2.6 재작성, 0.2.7 커스텀).
 *
 * 0.2.5까지의 문제
 *  - 제거가 `ValueAnimator.onAnimationEnd` 콜백 한 곳에만 매달려 있었습니다.
 *    시스템 애니메이터 배율이 0인 기기, 메인 루퍼가 잠깐 막힌 순간, 취소로 끝 콜백이
 *    오지 않은 경우에는 그 콜백이 영영 오지 않아 투명 창이 화면에 그대로 남았습니다.
 *  - `clear()`가 `currentView` 참조를 먼저 지운 뒤 `removeView`를 시도해서,
 *    제거가 한 번 실패하면 그 창을 다시 지울 방법(참조)이 사라졌습니다.
 *  - `removeView`는 창 제거를 다음 프레임으로 미루기 때문에, 창이 큰 반투명
 *    오버레이라 화면에 마지막 그림이 남아 보이는 일도 있었습니다.
 *
 * 0.2.6의 규칙 (0.2.7에서도 그대로)
 *  - 애니메이터를 쓰지 않습니다. 메인 `Handler`로 진행도(progress)를 직접 계산합니다.
 *  - 표시와 동시에 **설정한 시간 뒤 무조건 제거**하는 타이머를 겁니다. 다른 조건은 없습니다.
 *  - 띄운 창은 [active] 목록으로 계속 들고 있어, 제거가 한 번 실패해도 다음 기회에 다시 지웁니다.
 *  - 새 시각화가 들어오면 이전 창과 예약된 콜백을 **먼저 전부** 지웁니다(고아 창 방지).
 *  - 모든 추가·제거는 메인 스레드에서만 합니다.
 *
 * 0.2.8의 규칙 — 터치 위치와 정확히 맞추기
 *  - 오버레이 창의 (0,0)은 화면의 (0,0)이 아닐 수 있습니다. 기기(상태바 인셋·컷아웃)에 따라
 *    창이 화면 위쪽에서 그만큼 내려가 붙고, 그러면 뷰 좌표로 그린 원이 `dispatchGesture`의
 *    화면 좌표보다 그 높이만큼 아래에 그려집니다(0.2.7 실기기 제보: "시각화 터치위치랑 안맞아").
 *  - 창은 컷아웃 영역까지 펼치고(`layoutInDisplayCutoutMode`), 그려질 때마다
 *    `getLocationOnScreen`으로 실제 화면 원점을 읽어 `canvas.translate`로 그 차이를 되돌립니다.
 *    그래서 원·선·배지가 모두 `dispatchGesture`가 쓰는 화면 좌표와 1px도 어긋나지 않습니다.
 *
 * 0.2.7의 규칙 — 모양 커스텀
 *  - 표시 시간·색·투명도를 [MacroStore]에서 읽어 옵니다(`visual_duration_ms`,
 *    `visual_color_argb`, `visual_alpha_percent`). 값은 항상 [VisualStyle]에서 범위를 맞춥니다.
 *  - 색은 탭 리플·중심점·스와이프 선/화살촉/점·배지 테두리에 모두 적용되고,
 *    투명도는 그려지는 모든 요소의 알파에 곱해집니다.
 *  - [testTap]은 다이얼로그에서 고른 값으로 바로 미리 보기 위한 것으로, 홈 스위치가 꺼져 있어도
 *    한 번 띄웁니다(오버레이 권한은 필요).
 *
 * 안전 규칙 (0.2.4부터 유지)
 *  - `FLAG_NOT_TOUCHABLE` 창만 씁니다. 그래서 배달앱 터치·제스처를 가로채지 않습니다.
 *  - 홈 화면 스위치(`MacroStore.showExecutionVisual`)가 꺼져 있거나 오버레이 권한이 없으면 아무것도 띄우지 않습니다.
 *  - 창을 못 붙이는 기기·상황에서도 매크로 실행은 그대로 진행됩니다(예외를 밖으로 던지지 않습니다).
 *  - 이 앱은 소리를 내지 않습니다. 이 오버레이 뷰도 `isSoundEffectsEnabled = false`입니다.
 */
object ExecutionVisual {

    /** 아무 설정도 없을 때의 기본 표시 시간(ms). 실제 값은 [MacroStore.visualDurationMs]입니다. */
    val DEFAULT_DURATION_MS: Long = VisualStyle.DEFAULT_DURATION_MS.toLong()

    /** 진행도 갱신 간격(약 60fps) */
    private const val FRAME_MS = 16L

    /** 라벨·배지 뒤에 까는 어두운 알약 배경 (진하기는 투명도 설정을 곱합니다) */
    private val PILL_BACKGROUND: Int = 0xE6101418.toInt()

    private val handler = Handler(Looper.getMainLooper())

    /** 지금 화면에 떠 있는 시각화 창들. 제거에 성공할 때까지 여기 남습니다. */
    private val active = mutableListOf<Shown>()

    /** 창 하나와 그 창의 예약 콜백. 제거가 실패해도 이 참조로 다시 지울 수 있습니다. */
    private class Shown(val view: View, val windowManager: WindowManager) {
        var startedAt: Long = 0L
        var durationMs: Long = 0L
        var frame: Runnable? = null
        var stop: Runnable? = null
    }

    /** 탭·화면 버튼 자동: 눌린 자리에 리플 + 작은 라벨 */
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

    /**
     * 0.2.7: 다이얼로그의 `화면에서 테스트` — 지금 고른 모양 그대로 탭 리플을 한 번 띄웁니다.
     *
     * 저장 전 값으로도 볼 수 있게 [style]을 직접 받고, 홈 스위치가 꺼져 있어도 띄웁니다.
     * 오버레이 권한이 없으면 아무것도 하지 않습니다(권한 안내는 화면 쪽에서 합니다).
     */
    fun testTap(context: Context, x: Float, y: Float, label: String, style: VisualStyle) {
        show(context, Shape.Tap(x, y, label), style = style, force = true)
    }

    /**
     * 1.2.14: 다이얼로그의 `화면에서 미리보기` — 저장 전 스와이프 좌표를
     * 가이드 선·화살표 모양 그대로 한 번 보여 줍니다(홈 시각화 스위치와 상관없이 표시).
     */
    fun testSwipe(
        context: Context,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        label: String,
        style: VisualStyle
    ) {
        show(context, Shape.Swipe(fromX, fromY, toX, toY, label), style = style, force = true)
    }

    /** 접근성 서비스가 꺼지거나 앱이 끝날 때 남은 창을 지웁니다. */
    fun dismissAll() {
        onMain { clearAll() }
    }

    private fun show(
        context: Context,
        shape: Shape,
        style: VisualStyle? = null,
        force: Boolean = false
    ) {
        val appContext = context.applicationContext
        onMain {
            val store = MacroStore(appContext)
            if (!force && !store.showExecutionVisual) return@onMain
            if (!Settings.canDrawOverlays(appContext)) return@onMain

            val resolved = (style ?: store.visualStyle).clamped

            // 새 시각화가 오면 이전 창은 즉시 정리합니다. (겹쳐 쌓여 남는 일 방지)
            clearAll()
            runCatching { attach(appContext, shape, resolved) }.onFailure { clearAll() }
        }
    }

    /** 메인 스레드에서 창을 붙이고, 진행도 갱신과 설정한 시간 뒤 강제 제거를 예약합니다. */
    private fun attach(context: Context, shape: Shape, style: VisualStyle) {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val durationMs = style.clampedDurationMs.toLong()
        val view = VisualView(context, shape, style)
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
            // 0.2.8: 상태바·컷아웃 영역까지 창을 펼칩니다. 이걸 지정하지 않으면 기본값이
            // 컷아웃을 피해 창을 아래로 내려, 시각화가 실제 터치보다 그만큼 아래에 그려집니다.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
            }
        }

        windowManager.addView(view, params)

        val shown = Shown(view, windowManager)
        shown.startedAt = SystemClock.uptimeMillis()
        shown.durationMs = durationMs
        active += shown

        val frame = object : Runnable {
            override fun run() {
                val elapsed = SystemClock.uptimeMillis() - shown.startedAt
                view.progress = (elapsed / shown.durationMs.toFloat()).coerceIn(0f, 1f)
                view.invalidate()
                if (elapsed < shown.durationMs) {
                    handler.postDelayed(this, FRAME_MS)
                } else {
                    remove(shown)
                }
            }
        }
        shown.frame = frame
        handler.post(frame)

        // 애니메이션 진행 상황과 무관하게 설정한 시간 뒤에는 반드시 사라지게 하는 안전 타이머.
        val stop = Runnable { remove(shown) }
        shown.stop = stop
        handler.postDelayed(stop, shown.durationMs)
    }

    /** 창 하나를 지웁니다. 여러 번 불려도 한 번만 처리됩니다. */
    private fun remove(shown: Shown) {
        if (!active.remove(shown)) return
        shown.frame?.let { handler.removeCallbacks(it) }
        shown.stop?.let { handler.removeCallbacks(it) }
        shown.frame = null
        shown.stop = null
        // removeView 는 제거를 다음 프레임으로 미룹니다. removeViewImmediate 로 창·서피스를 바로 없앱니다.
        val immediate = runCatching { shown.windowManager.removeViewImmediate(shown.view) }
        if (immediate.isFailure) {
            runCatching { shown.windowManager.removeView(shown.view) }
        }
    }

    private fun clearAll() {
        active.toList().forEach { remove(it) }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post(block)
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
    private class VisualView(
        context: Context,
        private val shape: Shape,
        // 주의: apply { style = ... } 안에서 Paint.style 과 이름이 겹치지 않도록 visualStyle 로 둡니다.
        visualStyle: VisualStyle
    ) : View(context) {

        var progress: Float = 0f

        private val density = resources.displayMetrics.density

        /** 이 뷰의 실제 화면 원점(px). 0.2.8부터 그리기 전에 이 값만큼 되돌립니다. */
        private val screenOrigin = IntArray(2)
        private var originX = 0f
        private var originY = 0f

        /** 사용자가 고른 색과 투명도 (0.2.7) */
        private val accent: Int = visualStyle.colorArgb
        private val accentSoft: Int = lighten(visualStyle.colorArgb, 0.45f)
        private val alphaScale: Float = visualStyle.alphaScale

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
            strokeWidth = dp(5f)
            strokeCap = Paint.Cap.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentSoft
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
            color = PILL_BACKGROUND
            style = Paint.Style.FILL
        }
        private val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
            strokeWidth = dp(2f)
        }

        init {
            // 이 앱은 소리를 내지 않습니다. 뷰가 낼 수 있는 시스템 클릭음도 꺼 둡니다.
            isSoundEffectsEnabled = false
        }

        private fun dp(value: Float): Float = value * density

        /** 알파 계산: (기본 알파 × 사용자가 고른 투명도) 를 0~255로 자릅니다. */
        private fun alphaOf(base: Float): Int =
            (base * alphaScale).toInt().coerceIn(0, 255)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val p = progress.coerceIn(0f, 1f)

            // 0.2.8 — 화면 원점 보정.
            // 오버레이 창은 기기에 따라 화면 (0,0)이 아니라 상태바·컷아웃 높이만큼 아래에서
            // 시작합니다. 저장 좌표·`dispatchGesture`는 화면 전체 좌표를 쓰므로, 창 원점과의
            // 차이를 지금 읽어 그만큼 되돌려 그려야 원·선·배지가 실제 터치 지점에 정확히 옵니다.
            // (그리는 동안 창 위치는 바뀌지 않고, 읽기는 가볍습니다.)
            getLocationOnScreen(screenOrigin)
            originX = screenOrigin[0].toFloat()
            originY = screenOrigin[1].toFloat()

            canvas.save()
            canvas.translate(-originX, -originY)
            when (val current = shape) {
                is Shape.Tap -> drawTap(canvas, current, p)
                is Shape.Swipe -> drawSwipe(canvas, current, p)
                is Shape.Badge -> drawBadge(canvas, current, p)
            }
            canvas.restore()
        }

        private fun drawTap(canvas: Canvas, tap: Shape.Tap, p: Float) {
            val fade = fadeOut(p)

            // 퍼져 나가는 리플 두 겹
            strokePaint.color = accent
            strokePaint.strokeWidth = dp(4f)
            strokePaint.alpha = alphaOf(230f * (1f - p))
            canvas.drawCircle(tap.x, tap.y, dp(12f) + dp(34f) * p, strokePaint)
            strokePaint.strokeWidth = dp(2f)
            strokePaint.alpha = alphaOf(140f * (1f - p))
            canvas.drawCircle(tap.x, tap.y, dp(12f) + dp(20f) * p, strokePaint)

            // 눌린 중심점
            fillPaint.color = accentSoft
            fillPaint.alpha = alphaOf(235f * fade)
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
            strokePaint.color = accent
            strokePaint.strokeWidth = dp(5f)
            strokePaint.alpha = alphaOf(210f * fade)
            canvas.drawLine(from.x, from.y, to.x, to.y, strokePaint)

            // 도착점 표시
            strokePaint.strokeWidth = dp(3f)
            strokePaint.alpha = alphaOf(200f * fade)
            canvas.drawCircle(to.x, to.y, dp(13f), strokePaint)

            // 진행 중인 점이 경로를 따라 움직입니다.
            val cx = from.x + (to.x - from.x) * p
            val cy = from.y + (to.y - from.y) * p
            fillPaint.color = accentSoft
            fillPaint.alpha = alphaOf(255f)
            canvas.drawCircle(cx, cy, dp(9f), fillPaint)

            // 시작점 표시 (동그라미)
            fillPaint.color = accentSoft
            fillPaint.alpha = alphaOf(230f * fade)
            canvas.drawCircle(from.x, from.y, dp(8f), fillPaint)

            // 도착점 화살표 머리 — 채운 삼각형 + 테두리(방향을 한눈에 보이게)
            val angle = atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
            val ux = cos(angle).toFloat()
            val uy = sin(angle).toFloat()
            val perpX = -uy
            val perpY = ux
            val arrowLen = dp(28f)
            val halfWidth = dp(15f)
            val baseX = to.x - ux * arrowLen
            val baseY = to.y - uy * arrowLen
            val arrowPath = Path().apply {
                moveTo(to.x, to.y)
                lineTo(baseX + perpX * halfWidth, baseY + perpY * halfWidth)
                lineTo(baseX - perpX * halfWidth, baseY - perpY * halfWidth)
                close()
            }
            strokePaint.color = accent
            strokePaint.strokeWidth = dp(3f)
            strokePaint.alpha = alphaOf(210f * fade)
            canvas.drawPath(arrowPath, strokePaint)
            fillPaint.color = accent
            fillPaint.alpha = alphaOf(235f * fade)
            canvas.drawPath(arrowPath, fillPaint)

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
            // 0.2.8: 화면 기준(창 원점을 더한) 위쪽 가운데. 창이 아래에서 시작해도 화면 밖으로 나가지 않습니다.
            val centerX = originX + width / 2f
            val left = centerX - pillWidth / 2f
            val top = originY + dp(54f)
            val rect = RectF(left, top, left + pillWidth, top + pillHeight)

            pillPaint.color = PILL_BACKGROUND
            pillPaint.alpha = alphaOf(225f * fade)
            canvas.drawRoundRect(rect, dp(21f), dp(21f), pillPaint)
            pillStrokePaint.color = accent
            pillStrokePaint.alpha = alphaOf(210f * fade)
            canvas.drawRoundRect(rect, dp(21f), dp(21f), pillStrokePaint)

            textPaint.alpha = alphaOf(255f * fade)
            val baseline = top + pillHeight / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(text, centerX, baseline, textPaint)
        }

        private fun drawLabelPill(canvas: Canvas, label: String, centerX: Float, centerY: Float, fade: Float) {
            val textWidth = textPaint.measureText(label)
            val padH = dp(9f)
            val padV = dp(5f)
            val halfW = textWidth / 2f + padH
            val halfH = textPaint.textSize / 2f + padV
            // 0.2.8: 좌우 클램프도 화면 기준(창 원점 + 뷰 폭)으로 계산합니다.
            val screenLeft = originX + dp(2f)
            val screenRight = originX + width - dp(2f)
            val rect = RectF(
                (centerX - halfW).coerceAtLeast(screenLeft),
                centerY - halfH,
                (centerX + halfW).coerceAtMost(screenRight),
                centerY + halfH
            )

            pillPaint.color = PILL_BACKGROUND
            pillPaint.alpha = alphaOf(190f * fade)
            canvas.drawRoundRect(rect, dp(10f), dp(10f), pillPaint)
            textPaint.alpha = alphaOf(255f * fade)
            val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, (rect.left + rect.right) / 2f, baseline, textPaint)
        }

        /** 시작 직후 살짝 나타나고, 끝에서 부드럽게 사라지게 하는 배율 */
        private fun fadeOut(p: Float): Float = when {
            p < 0.12f -> 0.4f + 0.6f * (p / 0.12f)
            p > 0.75f -> 1f - (p - 0.75f) / 0.25f
            else -> 1f
        }

        /** 고른 색을 흰색 쪽으로 섞어 중심점·점 표시용 밝은 색을 만듭니다. */
        private fun lighten(color: Int, ratio: Float): Int {
            val r = (Color.red(color) + (255 - Color.red(color)) * ratio).toInt()
            val g = (Color.green(color) + (255 - Color.green(color)) * ratio).toInt()
            val b = (Color.blue(color) + (255 - Color.blue(color)) * ratio).toInt()
            return Color.argb(255, r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        }
    }
}
