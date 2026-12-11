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
import com.jdene.riderremote.R
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimCapture
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.ScreenPoint

/**
 * 화면 위에 반투명 조준점(원)을 표시하는 오버레이 서비스.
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
        val defaultStart = ScreenPoint(screenWidth / 2f, screenHeight * DeliveryPreset.SHEET_HANDLE_Y)
        val defaultEnd = ScreenPoint(screenWidth / 2f, screenHeight * DeliveryPreset.SHEET_TOP_Y)

        val startLabelText = getString(R.string.overlay_marker_start)
        val endLabelText = getString(R.string.overlay_marker_end)

        if (slot != AimSlot.END) {
            val initial = savedStart ?: defaultStart
            startMarker = addMarker(startLabelText, initial, START_COLOR)
        }
        if (slot != AimSlot.START) {
            val initial = savedEnd ?: defaultEnd
            endMarker = addMarker(endLabelText, initial, END_COLOR)
        }

        val hint = when (slot) {
            AimSlot.START -> getString(R.string.overlay_hint_start)
            AimSlot.END -> getString(R.string.overlay_hint_end)
            AimSlot.BOTH -> getString(R.string.overlay_hint_both)
        }
        val saveLabel = when (slot) {
            AimSlot.START -> getString(R.string.overlay_save_start)
            AimSlot.END -> getString(R.string.overlay_save_end)
            AimSlot.BOTH -> getString(R.string.overlay_save_both)
        }

        addControlPanel(hint = hint, saveLabel = saveLabel)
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

    private fun addControlPanel(hint: String, saveLabel: String) {
        val density = resources.displayMetrics.density
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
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
        val dismissLabel = getString(R.string.overlay_dismiss)
        row.addView(chipButton(saveLabel) { saveAndClose() })
        row.addView(
            chipButton(dismissLabel) { stopSelf() },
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
                getString(R.string.overlay_saved_both_format, start.x.toInt(), start.y.toInt(), end.x.toInt(), end.y.toInt())
            start != null -> getString(R.string.overlay_saved_start_format, start.x.toInt(), start.y.toInt())
            end != null -> getString(R.string.overlay_saved_end_format, end.x.toInt(), end.y.toInt())
            else -> getString(R.string.overlay_saved_none)
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        stopSelf()
    }

    private class MarkerView(
        context: Context,
        private val label: String,
        color: Int
    ) : View(context) {

        var position: ScreenPoint = ScreenPoint(0f, 0f)
        private var coords: String = ""

        init {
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