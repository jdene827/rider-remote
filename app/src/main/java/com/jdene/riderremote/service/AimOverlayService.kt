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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimCapture
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.ScreenPoint

/**
 * 배민커넥트·쿠팡이츠 화면 위에 반투명 조준점(원)을 띄우는 오버레이 서비스.
 *
 * 화면 캡처(MediaProjection)가 막히는 배달앱이라, 캡처 대신 "화면 위에 직접 원을 끌어다 놓는"
 * 방식으로 탭·스와이프 좌표를 잡습니다.
 *  - "시작" 원 : 탭할 지점 (스와이프면 시작점)
 *  - "끝" 원   : 스와이프 도착점 ([AimSlot.START]만 찍을 때는 띄우지 않습니다)
 *  - "저장하고 닫기" : 좌표를 저장하고 오버레이를 닫습니다.
 *
 * 원 위에 지금 좌표(픽셀)를 같이 보여 줘서, 숫자로 직접 입력하는 값과 눈으로 맞출 수 있습니다.
 *
 * 0.2.8: 좌표는 언제나 **화면 전체 좌표**입니다. 오버레이 창이 화면 (0,0)이 아니라
 * 상태바·컷아웃 높이만큼 아래에서 시작하는 기기가 있어, 창 위치(`params.x/y`)에
 * `getLocationOnScreen`으로 읽은 창 원점 차이를 더해 저장합니다(드래그를 끝내는 순간 다시 읽음).
 * 조준점 원의 중심도 뷰 정중앙이라, 원 중심 = 저장되는 좌표입니다.
 */
class AimOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var store: MacroStore
    private val views = mutableListOf<View>()

    private var slot: AimSlot = AimSlot.BOTH
    private var markerSize = 0
    private var screenWidth = 0f
    private var screenHeight = 0f

    private var startMarker: MarkerView? = null
    private var endMarker: MarkerView? = null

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
        if (views.isEmpty()) {
            slot = runCatching {
                AimSlot.valueOf(intent?.getStringExtra(EXTRA_SLOT) ?: AimSlot.BOTH.name)
            }.getOrDefault(AimSlot.BOTH)
            showOverlay()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        views.forEach { view ->
            runCatching { windowManager.removeView(view) }
        }
        views.clear()
        startMarker = null
        endMarker = null
        super.onDestroy()
    }

    private fun showOverlay() {
        val density = resources.displayMetrics.density
        markerSize = (88 * density).toInt()
        val (width, height) = DisplayGeometry.sizeOf(this)
        screenWidth = width
        screenHeight = height

        val savedStart = store.draftStart
        val savedEnd = store.draftEnd
        // 0.2.6: 조준점도 프리셋과 같은 세로 중앙선(84% ↔ 38%)에서 시작합니다.
        val defaultStart = ScreenPoint(screenWidth / 2f, screenHeight * DeliveryPreset.SHEET_HANDLE_Y)
        val defaultEnd = ScreenPoint(screenWidth / 2f, screenHeight * DeliveryPreset.SHEET_TOP_Y)

        if (slot != AimSlot.END) {
            val initial = savedStart ?: defaultStart
            startMarker = addMarker("시작", initial, START_COLOR)
        }
        if (slot != AimSlot.START) {
            val initial = savedEnd ?: defaultEnd
            endMarker = addMarker("끝", initial, END_COLOR)
        }

        addControlPanel(
            hint = when (slot) {
                AimSlot.START -> "시작점을 손잡이 위로 끌어다 놓으세요"
                AimSlot.END -> "끝점을 끌어다 놓으세요"
                AimSlot.BOTH -> "시작점은 손잡이, 끝점은 위쪽으로 끌어다 놓으세요"
            },
            saveLabel = when (slot) {
                AimSlot.START -> "시작점 저장하고 닫기"
                AimSlot.END -> "끝점 저장하고 닫기"
                AimSlot.BOTH -> "시작·끝 저장하고 닫기"
            }
        )
    }

    private fun addMarker(label: String, initial: ScreenPoint, color: Int): MarkerView {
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
        // 오버레이 창 좌표와 화면 좌표가 어긋나는 기기가 있어, 붙인 뒤 실제 위치로 보정합니다.
        var offsetX = 0
        var offsetY = 0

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
                    params.x = clampX(originX + (event.rawX - downRawX).toInt())
                    params.y = clampY(originY + (event.rawY - downRawY).toInt())
                    runCatching { windowManager.updateViewLayout(marker, params) }
                    marker.setCoords(params.x + offsetX + markerSize / 2, params.y + offsetY + markerSize / 2)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    // 0.2.8: 손을 뗀 순간 창의 실제 화면 위치를 다시 읽습니다.
                    // 창이 상태바·컷아웃 경계를 넘나들며 보정값이 달라지는 기기에서도
                    // 시각화·저장 좌표가 화면 좌표와 정확히 같아집니다.
                    val location = IntArray(2)
                    marker.getLocationOnScreen(location)
                    val point = ScreenPoint(
                        location[0] + markerSize / 2f,
                        location[1] + markerSize / 2f
                    )
                    marker.position = point
                    marker.setCoords(point.x.toInt(), point.y.toInt())
                    true
                }

                else -> false
            }
        }

        windowManager.addView(marker, params)
        views.add(marker)
        marker.position = initial

        // 창이 실제로 화면 어디에 붙었는지 한 번 확인해 두고 좌표 계산에 반영합니다.
        marker.post {
            val location = IntArray(2)
            marker.getLocationOnScreen(location)
            offsetX = location[0] - params.x
            offsetY = location[1] - params.y
            marker.setCoords(
                params.x + offsetX + markerSize / 2,
                params.y + offsetY + markerSize / 2
            )
        }
        return marker
    }

    private fun clampX(x: Int): Int = x.coerceIn(-markerSize / 2, screenWidth.toInt() - markerSize / 2)

    private fun clampY(y: Int): Int = y.coerceIn(-markerSize / 2, screenHeight.toInt() - markerSize / 2)

    /**
     * 안내와 버튼을 화면 맨 위에 모아 붙입니다.
     * 아래쪽은 정보 시트 손잡이를 맞추는 자리라 버튼으로 가리지 않습니다.
     */
    private fun addControlPanel(hint: String, saveLabel: String) {
        val density = resources.displayMetrics.density
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // 0.2.4: 이 앱은 소리를 내지 않습니다. 뷰의 시스템 클릭음도 끕니다.
            isSoundEffectsEnabled = false
        }

        panel.addView(TextView(this).apply {
            text = hint
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(36, 16, 36, 16)
            isSoundEffectsEnabled = false
            background = GradientDrawable().apply {
                cornerRadius = 40f
                setColor(Color.parseColor("#CC1A1C1F"))
            }
        })

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isSoundEffectsEnabled = false
        }
        row.addView(chipButton(saveLabel) { saveAndClose() })
        row.addView(
            chipButton("저장 안 함") { stopSelf() },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (10 * density).toInt() }
        )
        panel.addView(
            row,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * density).toInt() }
        )

        val params = overlayParams(Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            y = (36 * density).toInt()
        }
        windowManager.addView(panel, params)
        views.add(panel)
    }

    private fun chipButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 15f
        setPadding(48, 26, 48, 26)
        // 좌표 저장 버튼도 클릭음을 내지 않습니다(앱 전체 무음).
        isSoundEffectsEnabled = false
        background = GradientDrawable().apply {
            cornerRadius = 60f
            setColor(Color.parseColor("#E61A1C1F"))
            setStroke(3, Color.parseColor("#4FC3F7"))
        }
        setOnClickListener { onClick() }
    }

    private fun overlayParams(gravityValue: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = gravityValue
        }

    private fun saveAndClose() {
        val start = if (slot != AimSlot.END) startMarker?.position else null
        val end = if (slot != AimSlot.START) endMarker?.position else null

        if (start != null) store.draftStart = start
        if (end != null) store.draftEnd = end

        AimBus.publish(AimCapture(slot = slot, start = start, end = end))
        store.recordAimCapture(slot)

        val message = when {
            start != null && end != null ->
                "저장했습니다 — 시작 (${start.x.toInt()}, ${start.y.toInt()}) · 끝 (${end.x.toInt()}, ${end.y.toInt()})"
            start != null -> "저장했습니다 — 시작 (${start.x.toInt()}, ${start.y.toInt()})"
            end != null -> "저장했습니다 — 끝 (${end.x.toInt()}, ${end.y.toInt()})"
            else -> "저장할 좌표가 없습니다"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        stopSelf()
    }

    /** 조준점 원. 가운데 점 + 십자선, 위에는 이름, 아래에는 지금 좌표를 그립니다. */
    private class MarkerView(
        context: Context,
        private val label: String,
        color: Int
    ) : View(context) {

        var position: ScreenPoint = ScreenPoint(0f, 0f)
        private var coords: String = ""

        init {
            // 조준점 오버레이도 클릭음을 내지 않습니다.
            isSoundEffectsEnabled = false
        }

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
            textSize = 24f
            this.color = Color.WHITE
        }

        private val coordsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 20f
            this.color = Color.parseColor("#FFE082")
        }

        fun setCoords(x: Int, y: Int) {
            val text = "$x, $y"
            if (text != coords) {
                coords = text
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerX = width / 2f
            val centerY = height / 2f
            // 0.2.8: 원 중심을 뷰 정중앙에 둡니다. 그려지는 원의 중심 = 저장되는 좌표.
            // 위에는 이름, 아래에는 좌표를 그릴 자리를 비워 둡니다.
            val radius = height / 2f - 30f

            canvas.drawCircle(centerX, centerY, radius, ringPaint)
            canvas.drawLine(centerX - radius, centerY, centerX - 14f, centerY, ringPaint)
            canvas.drawLine(centerX + 14f, centerY, centerX + radius, centerY, ringPaint)
            canvas.drawLine(centerX, centerY - radius, centerX, centerY - 14f, ringPaint)
            canvas.drawLine(centerX, centerY + 14f, centerX, centerY + radius, ringPaint)
            canvas.drawCircle(centerX, centerY, 6f, dotPaint)

            canvas.drawText(label, centerX, 26f, labelPaint)
            if (coords.isNotEmpty()) {
                canvas.drawText(coords, centerX, height - 6f, coordsPaint)
            }
        }
    }

    companion object {
        const val ACTION_STOP = "com.jdene.riderremote.action.STOP_AIM"
        const val EXTRA_SLOT = "com.jdene.riderremote.extra.AIM_SLOT"

        private val START_COLOR = 0xFF4FC3F7.toInt()
        private val END_COLOR = 0xFFFFB74D.toInt()
    }
}
