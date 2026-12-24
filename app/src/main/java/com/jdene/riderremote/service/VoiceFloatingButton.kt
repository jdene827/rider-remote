package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import com.jdene.riderremote.MainActivity
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.VoiceFloatingPolicy
import com.jdene.riderremote.data.VoiceStateBus

/**
 * 1.2.14: 리모콘 자체의 `플로팅 ON/OFF 버튼` — 화면 한쪽에 떠 있는 작은 원형 마이크 버튼.
 *
 * - **톡 탭**: 보이스 터치 마스터 스위치를 즉시 토글([VoiceToggleController] — 상시 듣기·설정 스위치·
 *   `바로` 브로드캐스트와 같은 로직). 마이크 권한/접근성 서비스가 없으면 켜지 않고 안내만 합니다.
 * - **드래그**: 원하는 위치로 자유롭게 옮기고, 놓은 위치를 `MacroStore.voiceFloatingX/Y` 에 저장합니다.
 * - **길게 누르기(1.2.14 v9, 약 500ms)**: 짧은 진동(30ms)과 함께 **Remote Switch 앱 화면**을 앞으로 열어 줍니다.
 *   길게 누르기가 발동하면 손을 뗄 때 톡 탭(토글)은 절대 실행하지 않고, 드래그가 시작되면 타이머를 즉시 취소합니다.
 *   (규칙은 순수 정책 [VoiceFloatingPolicy] 로 분리하고 단위 테스트로 고정합니다.)
 *
 * 1.2.14 v10 — "알약 대신 아이콘을 브레스로" (`#38266`, `#38271`):
 * - **듣는 중** (`listening` / `alwaysActive && !paused`): 링/테두리가 부드럽게 커졌다 작아지는
 *   **숨쉬기(Breathing) 펄스 애니메이션** (`ValueAnimator` alpha/scale, CPU·배터리 절약).
 *   화면 OFF · 버튼 숨김 시 즉시 `cancel()` 합니다.
 * - **대기 / 일시 정지**: 회색 정지 링 · **OFF**: 어두운 정지 링.
 * - **실행 완료 이벤트**: 짧고 깔끔한 **초록 번쩍 1회** (300ms 후 복귀, 알약 없음).
 *
 * 창은 접근성 서비스의 `TYPE_ACCESSIBILITY_OVERLAY` 로 붙습니다(보이스 터치가 접근성 서비스를
 * 필요로 하므로 서비스가 켜져 있는 동안 다른 앱 위에서도 안정적으로 유지되고, 추가 권한이 필요 없습니다).
 * 설정 스위치(`MacroStore.voiceFloatingButton`)가 켜져 있고 오버레이 권한이 있을 때만 표시합니다.
 */
object VoiceFloatingButton {

    private const val TAG = "VoiceTouch"

    private val main = Handler(Looper.getMainLooper())

    private var view: FloatingButtonView? = null
    private var windowManager: WindowManager? = null
    private var screenReceiver: BroadcastReceiver? = null

    val isShown: Boolean get() = view != null

    /** 접근성 서비스의 창 관리자에 플로팅 버튼을 붙입니다. 이미 있으면 상태만 새로 그립니다. */
    fun show(service: AccessibilityService?) {
        if (service == null) return
        onMain { showInternal(service) }
    }

    fun hide() {
        onMain { hideInternal() }
    }

    /** 스위치·상시 듣기·듣기 세션 상태가 바뀌었을 때 모양(숨쉬기/정지 링)을 다시 맞춥니다. */
    fun refresh() {
        onMain { view?.syncVisualState() }
    }

    /** 1.2.14 v10: 실행 완료 — 알약 없이 초록 번쩍 1회(300ms 후 복귀). */
    fun flashDone() {
        onMain { view?.flashDone() }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun showInternal(service: AccessibilityService) {
        if (view != null) {
            view?.syncVisualState()
            return
        }
        try {
            val manager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val density = service.resources.displayMetrics.density
            // 1.2.14 수정: ON/OFF 글자가 테두리 안에 여유 있게 들어가도록 원형 버튼을 66dp 로 넓혔습니다.
            val size = (66 * density).toInt()
            val (screenW, screenH) = DisplayGeometry.sizeOf(service)
            val store = MacroStore(service)
            val maxX = (screenW.toInt() - size).coerceAtLeast(0)
            val maxY = (screenH.toInt() - size).coerceAtLeast(0)
            val savedX = store.voiceFloatingX
            val savedY = store.voiceFloatingY
            val startX = (if (savedX >= 0) savedX else (screenW - size - 8 * density).toInt()).coerceIn(0, maxX)
            val startY = (if (savedY >= 0) savedY else (screenH * 0.62f).toInt()).coerceIn(0, maxY)

            val lp = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = startX
                y = startY
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                }
            }

            val button = FloatingButtonView(service)
            val touchSlop = ViewConfiguration.get(service).scaledTouchSlop
            var downRawX = 0f
            var downRawY = 0f
            var startXPos = 0
            var startYPos = 0
            var dragging = false
            var pressed = false
            var longPressFired = false
            var longPressRunnable: Runnable? = null

            fun cancelLongPressTimer() {
                longPressRunnable?.let { main.removeCallbacks(it) }
                longPressRunnable = null
            }

            fun scheduleLongPressTimer() {
                cancelLongPressTimer()
                val runnable = Runnable {
                    longPressRunnable = null
                    if (!VoiceFloatingPolicy.canFireLongPress(pressed, dragging, longPressFired)) {
                        return@Runnable
                    }
                    longPressFired = true
                    // 1.2.14 v9: 길게 누르기 → 짧은 진동 + Remote Switch 앱 화면으로 진입
                    VoiceTouchController.vibrate(service, VoiceFloatingPolicy.LONG_PRESS_VIBRATE_MS)
                    openAppScreen(service)
                }
                longPressRunnable = runnable
                main.postDelayed(runnable, VoiceFloatingPolicy.LONG_PRESS_MS)
            }

            button.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startXPos = lp.x
                        startYPos = lp.y
                        dragging = false
                        longPressFired = false
                        pressed = true
                        scheduleLongPressTimer()
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (!dragging && VoiceFloatingPolicy.movedBeyondSlop(dx, dy, touchSlop)) {
                            dragging = true
                            // 1.2.14 v9: 드래그가 시작되면 길게 누르기 타이머를 즉시 취소합니다.
                            cancelLongPressTimer()
                        }
                        if (dragging) {
                            lp.x = (startXPos + dx.toInt()).coerceIn(0, maxX)
                            lp.y = (startYPos + dy.toInt()).coerceIn(0, maxY)
                            runCatching { manager.updateViewLayout(button, lp) }
                        }
                        true
                    }

                    MotionEvent.ACTION_UP -> {
                        pressed = false
                        cancelLongPressTimer()
                        when (VoiceFloatingPolicy.releaseAction(dragging, longPressFired)) {
                            VoiceFloatingPolicy.ReleaseAction.SAVE_POSITION -> {
                                // 드래그로 옮긴 위치를 기억합니다.
                                store.voiceFloatingX = lp.x
                                store.voiceFloatingY = lp.y
                            }

                            VoiceFloatingPolicy.ReleaseAction.TOGGLE -> handleTap(service)

                            // 길게 누르기로 이미 앱을 열었으므로 토글·위치 저장을 하지 않습니다.
                            VoiceFloatingPolicy.ReleaseAction.OPEN_APP -> Unit
                        }
                        dragging = false
                        longPressFired = false
                        true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        pressed = false
                        cancelLongPressTimer()
                        dragging = false
                        longPressFired = false
                        true
                    }

                    else -> false
                }
            }

            manager.addView(button, lp)
            view = button
            windowManager = manager
            registerScreenReceiver(service.applicationContext, button)
            button.syncVisualState()
        } catch (t: Throwable) {
            Log.w(TAG, "VoiceFloatingButton attach failed: ${t.javaClass.simpleName}: ${t.message}")
            hideInternal()
        }
    }

    /** 1.2.14 v10: 화면 OFF / ON 을 받아 숨쉬기 애니메이션을 즉시 멈추거나 다시 켭니다. */
    private fun registerScreenReceiver(appContext: Context, button: FloatingButtonView) {
        unregisterScreenReceiver()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> button.onScreenInteractiveChanged(false)
                    Intent.ACTION_SCREEN_ON -> button.onScreenInteractiveChanged(true)
                }
            }
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, filter)
            }
            screenReceiver = receiver
        }.onFailure {
            Log.w(TAG, "screen receiver register failed: ${it.javaClass.simpleName}: ${it.message}")
        }
    }

    private fun unregisterScreenReceiver() {
        val r = screenReceiver ?: return
        screenReceiver = null
        runCatching { view?.context?.applicationContext?.unregisterReceiver(r) }
    }

    private fun hideInternal() {
        unregisterScreenReceiver()
        val v = view
        val wm = windowManager
        view = null
        windowManager = null
        if (v != null) {
            // 1.2.14 v10: 버튼을 숨길 때 숨쉬기 애니메이션을 즉시 cancel 합니다.
            runCatching { v.stopAnimationsForHide() }
        }
        if (v != null && wm != null) {
            runCatching { wm.removeViewImmediate(v) }
        }
    }

    /** 1.2.14 v9: 길게 누르기 — Remote Switch 앱 화면을 앞으로 가져옵니다. */
    private fun openAppScreen(service: AccessibilityService) {
        val intent = Intent(service, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        runCatching { service.startActivity(intent) }
            .onFailure {
                Log.w(TAG, "openAppScreen failed: ${it.javaClass.simpleName}: ${it.message}")
            }
    }

    /** 톡 탭: 보이스 터치 ON/OFF 토글 + 피드백(1.2.14 v10: ON/OFF 알약 없이 아이콘 상태로만) */
    private fun handleTap(service: AccessibilityService) {
        val outcome = runCatching { VoiceToggleController.toggle(service) }.getOrNull() ?: return
        VoiceToggleController.showFeedback(service, service, outcome)
        view?.syncVisualState()
    }

    /**
     * 원형 플로팅 버튼 뷰 — 마이크 아이콘 + 상태 색/글자.
     * 1.2.14 v10: 듣는 중이면 숨쉬기(Breathing) 펄스, 완료 시 초록 번쩍 1회.
     */
    private class FloatingButtonView(context: Context) : View(context) {

        private val density = resources.displayMetrics.density
        private val scaled = resources.displayMetrics.scaledDensity
        private val main = Handler(Looper.getMainLooper())

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        private var breath: ValueAnimator? = null
        private var breathFraction = 0f
        private var flashUntil = 0L
        private var flashRunnable: Runnable? = null

        private fun dp(value: Float): Float = value * density

        init {
            isSoundEffectsEnabled = false
            contentDescription = context.getString(com.jdene.riderremote.R.string.voice_floating_content_desc)
        }

        private fun isScreenInteractive(): Boolean = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isInteractive ?: true
        }.getOrDefault(true)

        /** 1.2.14 v10: 지금 상태(`듣는 중` / `대기` / `OFF`)를 저장값·런타임 상태로 판정합니다. */
        fun currentState(): VoiceFloatingPolicy.RingState {
            val store = MacroStore(context)
            val on = store.voiceEnabled
            val alwaysPref = on && store.voiceAlwaysListen
            return VoiceFloatingPolicy.ringState(
                voiceEnabled = on,
                listening = VoiceTouchController.isListening,
                alwaysListen = alwaysPref,
                alwaysActive = VoiceStateBus.alwaysActive
            )
        }

        /** 상태가 바뀌었을 때 호출 — 숨쉬기 애니메이션을 켜거나 끄고 다시 그립니다. */
        fun syncVisualState() {
            val state = currentState()
            val breathe = VoiceFloatingPolicy.shouldBreathe(state, isScreenInteractive())
            if (breathe) startBreathing() else stopBreathing()
            invalidate()
        }

        fun onScreenInteractiveChanged(interactive: Boolean) {
            if (!interactive) {
                // 화면 OFF → 즉시 cancel (배터리 절약)
                stopBreathing()
                invalidate()
            } else {
                syncVisualState()
            }
        }

        private fun startBreathing() {
            val running = breath?.isRunning == true
            if (running) return
            breath?.cancel()
            breathFraction = 0f
            val anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = VoiceFloatingPolicy.BREATH_DURATION_MS
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { a ->
                    breathFraction = (a.animatedValue as? Float) ?: 0f
                    invalidate()
                }
            }
            breath = anim
            runCatching { anim.start() }
        }

        private fun stopBreathing() {
            breath?.let { runCatching { it.cancel() } }
            breath = null
            breathFraction = 0f
        }

        /** 1.2.14 v10: 초록 번쩍 1회(300ms 후 복귀). */
        fun flashDone() {
            flashRunnable?.let { main.removeCallbacks(it) }
            flashUntil = SystemClock.uptimeMillis() + VoiceFloatingPolicy.FLASH_DONE_MS
            invalidate()
            val r = Runnable {
                flashRunnable = null
                flashUntil = 0L
                invalidate()
            }
            flashRunnable = r
            main.postDelayed(r, VoiceFloatingPolicy.FLASH_DONE_MS)
        }

        /** 버튼을 숨기기 직전 — 애니메이션·예약을 모두 정리합니다. */
        fun stopAnimationsForHide() {
            stopBreathing()
            flashRunnable?.let { main.removeCallbacks(it) }
            flashRunnable = null
            flashUntil = 0L
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            syncVisualState()
        }

        override fun onDetachedFromWindow() {
            stopAnimationsForHide()
            super.onDetachedFromWindow()
        }

        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            if (visibility == VISIBLE) syncVisualState() else stopBreathing()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val store = MacroStore(context)
            val on = store.voiceEnabled
            val alwaysPref = on && store.voiceAlwaysListen
            val alwaysActive = alwaysPref && VoiceStateBus.alwaysActive
            val state = VoiceFloatingPolicy.ringState(
                voiceEnabled = on,
                listening = VoiceTouchController.isListening,
                alwaysListen = alwaysPref,
                alwaysActive = VoiceStateBus.alwaysActive
            )
            val flashing = SystemClock.uptimeMillis() < flashUntil

            val cx = w / 2f
            val cy = h / 2f
            // 66dp 버튼 기준: 배경 반지름 30dp, 테두리 안쪽 경계 27dp
            val radius = minOf(w, h) / 2f - dp(3f)

            // 배경 원 — 완료 번쩍: 민트 / ON: 민트 / OFF: 딥 네이비 서피스
            bgPaint.color = when {
                flashing -> 0xFF3AEEB0.toInt()
                on -> 0xFF3AEEB0.toInt()
                else -> 0xF2141B38.toInt()
            }
            canvas.drawCircle(cx, cy, radius, bgPaint)

            // 테두리 — 1.2.14 v10: 듣는 중 숨쉬기 / 대기·일시정지 회색 정지 링 / OFF 어두운 정지 링 / 완료 초록
            val frac = if (state == VoiceFloatingPolicy.RingState.LISTENING && breath != null) {
                breathFraction
            } else {
                0f
            }
            ringPaint.alpha = 255
            when {
                flashing -> {
                    ringPaint.strokeWidth = dp(4f)
                    ringPaint.color = 0xFF8AF7D4.toInt()
                    canvas.drawCircle(cx, cy, radius - dp(1.5f), ringPaint)
                }

                state == VoiceFloatingPolicy.RingState.LISTENING -> {
                    // 숨쉬기: 링이 부드럽게 커졌다 작아지면서 은은하게 밝아졌다 흐려짐
                    ringPaint.strokeWidth = dp(3f) + dp(2.2f) * frac
                    ringPaint.color = if (alwaysActive) 0xFF6D5CFF.toInt() else 0xFF3AEEB0.toInt()
                    ringPaint.alpha = (255f - 150f * frac).toInt().coerceIn(60, 255)
                    val breathRadius = radius - dp(1.5f) + dp(3f) * frac
                    canvas.drawCircle(cx, cy, breathRadius, ringPaint)
                    ringPaint.alpha = 255
                }

                state == VoiceFloatingPolicy.RingState.PAUSED -> {
                    // 대기 / 일시 정지 — 보조 텍스트 색 정지 링
                    ringPaint.strokeWidth = dp(3f)
                    ringPaint.color = 0xFF9BA4C7.toInt()
                    canvas.drawCircle(cx, cy, radius - dp(1.5f), ringPaint)
                }

                else -> {
                    // OFF — 네이비 테두리 정지 링
                    ringPaint.strokeWidth = dp(3f)
                    ringPaint.color = 0xFF2A3563.toInt()
                    canvas.drawCircle(cx, cy, radius - dp(1.5f), ringPaint)
                }
            }

            // 마이크 아이콘 — 글자 자리를 비워 두고 위쪽에 그립니다 (cy-22dp ~ cy+2dp)
            // C안: 민트 위 아이콘은 딥 네이비, 꺼짐은 보조 텍스트 색
            val iconColor = if (on || flashing) 0xFF0B1026.toInt() else 0xFF9BA4C7.toInt()
            iconFill.color = iconColor
            iconStroke.color = iconColor
            iconStroke.strokeWidth = dp(2.2f)

            val capW = dp(8.5f)
            val capH = dp(13f)
            val capTop = cy - dp(22f)
            val capRect = RectF(cx - capW / 2f, capTop, cx + capW / 2f, capTop + capH)
            canvas.drawRoundRect(capRect, capW / 2f, capW / 2f, iconFill)

            val arcRect = RectF(cx - dp(9.5f), capTop + dp(1.5f), cx + dp(9.5f), capTop + dp(19.5f))
            canvas.drawArc(arcRect, 0f, 180f, false, iconStroke)
            val iconBottom = capTop + dp(24f)
            canvas.drawLine(cx, capTop + dp(19.5f), cx, iconBottom, iconStroke)
            canvas.drawLine(cx - dp(5.5f), iconBottom, cx + dp(5.5f), iconBottom, iconStroke)

            // ON / OFF / 대기 글자 — 기준선을 위로 올리고 글자 크기를 테두리 안에 맞춥니다.
            // (시스템 글자 크기 설정이 커도 11.5dp 를 넘지 않게 해 다시 잘리지 않도록 합니다.)
            labelPaint.color = if (on || flashing) 0xFF0B1026.toInt() else 0xFF9BA4C7.toInt()
            labelPaint.textSize = minOf(10f * scaled, dp(11.5f))
            val label = when (state) {
                VoiceFloatingPolicy.RingState.PAUSED ->
                    context.getString(com.jdene.riderremote.R.string.voice_floating_paused_label)
                VoiceFloatingPolicy.RingState.LISTENING -> "ON"
                VoiceFloatingPolicy.RingState.OFF -> "OFF"
            }
            canvas.drawText(label, cx, cy + dp(19f), labelPaint)
        }
    }
}
