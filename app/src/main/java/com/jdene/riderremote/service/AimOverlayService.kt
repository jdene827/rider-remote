package com.jdene.riderremote.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.ScreenPoint

/**
 * 배민커넥트·쿠팡이츠 화면 위에 반투명 조준점(원)을 띄우는 오버레이 서비스.
 *
 * 화면 캡처(MediaProjection)가 막히는 배달앱이라, 캡처 대신 "화면 위에 직접 원을 끌어다 놓는"
 * 방식으로 탭·스와이프 좌표를 잡습니다.
 *  - "시작" 원 : 탭할 지점 (스와이프면 시작점)
 *  - "끝" 원   : 스와이프 도착점
 *  - "저장하고 닫기" : 좌표를 저장하고 오버레이를 닫습니다.
 */
class AimOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var store: MacroStore
    private val views = mutableListOf<View>()
    private var markerSize = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        store = MacroStore(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (views.isEmpty()) showOverlay()
        return START_STICKY
    }

    override fun onDestroy() {
        views.forEach { view ->
            runCatching { windowManager.removeView(view) }
        }
        views.clear()
        super.onDestroy()
    }

    private fun showOverlay() {
        val density = resources.displayMetrics.density
        markerSize = (72 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels.toFloat()
        val screenHeight = resources.displayMetrics.heightPixels.toFloat()

        val startPoint = store.draftStart ?: ScreenPoint(screenWidth / 2f, screenHeight * 0.62f)
        val endPoint = store.draftEnd ?: ScreenPoint(screenWidth / 2f, startPoint.y - 240f)

        addMarker("시작", startPoint, START_COLOR) { store.draftStart = it }
        addMarker("끝", endPoint, END_COLOR) { store.draftEnd = it }
        addCloseChip("저장하고 닫기")

        Toast.makeText(this, "원을 끌어다 놓은 뒤 '저장하고 닫기'를 누르세요", Toast.LENGTH_LONG).show()
    }

    private fun addMarker(
        label: String,
        initial: ScreenPoint,
        color: Int,
        onMoved: (ScreenPoint) -> Unit
    ) {
        val marker = MarkerView(this, label, color)
        val params = WindowManager.LayoutParams(
            markerSize,
            markerSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (initial.x - markerSize / 2f).toInt()
            y = (initial.y - markerSize / 2f).toInt()
        }

        var downRawX = 0f
        var downRawY = 0f
        var originX = 0
        var originY = 0

        marker.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    originX = params.x
                    originY = params.y
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    params.x = originX + (event.rawX - downRawX).toInt()
                    params.y = originY + (event.rawY - downRawY).toInt()
                    runCatching { windowManager.updateViewLayout(marker, params) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    onMoved(
                        ScreenPoint(
                            params.x + markerSize / 2f,
                            params.y + markerSize / 2f
                        )
                    )
                    true
                }

                else -> false
            }
        }

        windowManager.addView(marker, params)
        views.add(marker)
    }

    private fun addCloseChip(label: String) {
        val chip = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(56, 28, 56, 28)
            background = GradientDrawable().apply {
                cornerRadius = 60f
                setColor(Color.parseColor("#E61A1C1F"))
                setStroke(3, Color.parseColor("#4FC3F7"))
            }
            setOnClickListener { stopSelf() }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (150 * resources.displayMetrics.density).toInt()
        }
        windowManager.addView(chip, params)
        views.add(chip)
    }

    private class MarkerView(
        context: Context,
        private val label: String,
        color: Int
    ) : View(context) {

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            this.color = color
        }

        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }

        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 26f
            this.color = Color.WHITE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerX = width / 2f
            val centerY = height / 2f
            val radius = width / 2f - 8f

            canvas.drawCircle(centerX, centerY, radius, ringPaint)
            canvas.drawLine(centerX - radius, centerY, centerX - 14f, centerY, ringPaint)
            canvas.drawLine(centerX + 14f, centerY, centerX + radius, centerY, ringPaint)
            canvas.drawLine(centerX, centerY - radius, centerX, centerY - 14f, ringPaint)
            canvas.drawLine(centerX, centerY + 14f, centerX, centerY + radius, ringPaint)
            canvas.drawCircle(centerX, centerY, 6f, dotPaint)
            canvas.drawText(label, centerX, height - 4f, labelPaint)
        }
    }

    companion object {
        const val ACTION_STOP = "com.jdene.riderremote.action.STOP_AIM"
        private val START_COLOR = 0xFF4FC3F7.toInt()
        private val END_COLOR = 0xFFFFB74D.toInt()
    }
}
