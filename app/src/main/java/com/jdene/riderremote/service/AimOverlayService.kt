package com.jdene.riderremote.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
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
import com.jdene.riderremote.data.isUsableOnScreen
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 화면 위에 반투명 조준점(원)을 표시하는 오버레이 서비스.
 *
 * 1.1.1 수정 — 조준점이 저장 좌표보다 상태바 높이만큼 아래에서 열리던 문제
 *  - 저장 좌표(`(x, y)`)는 `getLocationOnScreen`이 읽는 **화면 전체 절대 픽셀**입니다.
 *  - 그런데 `TYPE_APPLICATION_OVERLAY` 창은 `FLAG_LAYOUT_IN_SCREEN` 없이 붙이면
 *    창의 (0,0)이 화면 (0,0)이 아니라 **상태바 아래(앱 영역)** 라서, `params.y`에 저장 좌표를
 *    그대로 넣으면 상태바 높이만큼 아래에 그려집니다(실기기: `403` → `532`, 차이 129px).
 *  - 그래서 조준점 창도 `ExecutionVisual`(0.2.8)과 같은 방식으로 화면 전체 기준에 맞춥니다:
 *    `FLAG_LAYOUT_IN_SCREEN` + `layoutInDisplayCutoutMode`로 창을 화면 위쪽 끝까지 펼치고,
 *    창을 붙인 뒤 `getLocationOnScreen`으로 실제 화면 원점 차이를 재서 그 차이만큼 `params`를
 *    한 번 더 옮깁니다. 두 장치가 모두 있어도 조준점 중심은 저장 좌표와 1px도 어긋나지 않고,
 *    그 자리에서 다시 저장하면 같은 좌표가 그대로 남습니다.
 *
 * 1.2.0 추가 — 각 조준점 마커 옆에 `✓ 저장` 칩을 따로 띄웁니다.
 *  - 마커 창의 크기·좌표 계산은 그대로 두고(위 1.1.1 보정 유지), 칩은 별도 창으로 붙여
 *    드래그·원점 보정 때마다 마커 옆으로 따라 움직입니다. 누르는 동작은 위쪽 안내판 저장과 같습니다.
 * 1.2.14 추가 — 슬라이드 `시작 → 끝` 가이드 선·화살표.
 *  - 두 조준점(시작·끝)을 함께 띄우는 [AimSlot.BOTH] 에서는 시작점 → 끝점을 잇는 **가이드 선과
 *    끝 화살표 머리**를 화면 전체 크기의 터치 통과 오버레이 창에 그립니다.
 *  - 조준점을 끌고 있는 동안(ACTION_MOVE)에도 선과 화살표가 실시간으로 따라 움직입니다.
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
    /** 1.2.14: 시작 → 끝 가이드 선·화살표를 그리는 터치 통과 오버레이 뷰 */
    private var guideView: GuideLineView? = null

    /** 1.1.1: 편집 화면이 인텐트로 넘겨 준 씨앗 좌표 */
    private var seedStart: ScreenPoint? = null
    private var seedEnd: ScreenPoint? = null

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
        slot = runCatching {
            AimSlot.valueOf(intent?.getStringExtra(EXTRA_SLOT) ?: AimSlot.BOTH.name)
        }.getOrDefault(AimSlot.BOTH)
        seedStart = intent?.readSeedPoint(EXTRA_SEED_START_X, EXTRA_SEED_START_Y)
        seedEnd = intent?.readSeedPoint(EXTRA_SEED_END_X, EXTRA_SEED_END_Y)

        // 1.1.1: 조준점이 이미 떠 있는데 다시 부르면, 그 자리에 그대로 두지 않고
        // 새로 넘어온(저장된) 좌표 자리로 옮겨 다시 그립니다.
        if (views.isNotEmpty()) clearViews()
        showOverlay()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        clearViews()
        super.onDestroy()
    }

    /** 떠 있는 조준점·안내 창을 모두 걷어 냅니다. */
    private fun clearViews() {
        views.forEach { view ->
            runCatching { windowManager.removeView(view) }
        }
        views.clear()
        startMarker = null
        endMarker = null
        guideView = null
    }

    private fun showOverlay() {
        val density = resources.displayMetrics.density
        markerSize = (88 * density).toInt()
        val (width, height) = DisplayGeometry.sizeOf(this)
        screenWidth = width
        screenHeight = height

        // 1.1.1: 조준점은 "이번에 넘어온 씨앗(편집 중인 매크로에 저장된 좌표) → 마지막으로 찍어 둔 좌표
        // → 마지막으로 저장한 매크로의 좌표" 순서로 실제 저장된 자리에 놓입니다.
        // 쓸 수 있는 저장 좌표가 하나도 없을 때만 기본값을 씁니다.
        val lastSaved = store.lastSavedBinding()
        val savedStart = usablePoint(lastSaved?.start)
        val savedEnd = usablePoint(lastSaved?.end)

        val defaultStart = ScreenPoint(screenWidth / 2f, screenHeight * DeliveryPreset.SHEET_HANDLE_Y)
        val defaultEnd = ScreenPoint(screenWidth / 2f, screenHeight * DeliveryPreset.SHEET_TOP_Y)

        val startPoint = usablePoint(seedStart)
            ?: usablePoint(store.draftStart)
            ?: savedStart
            ?: defaultStart
        val endPoint = usablePoint(seedEnd)
            ?: usablePoint(store.draftEnd)
            ?: savedEnd
            ?: savedStart
            ?: defaultEnd

        val startLabelText = getString(R.string.overlay_marker_start)
        val endLabelText = getString(R.string.overlay_marker_end)

        // 1.2.14: 시작·끝 두 점을 함께 찍을 때 먼저 가이드 선(시작 ●→ 선 → 끝 ▲)을 깔아 두고
        // 그 위에 조준점 마커를 띄웁니다(마커가 선보다 앞에 보이게).
        if (slot == AimSlot.BOTH) {
            addGuideLine(startPoint, endPoint)
        }

        if (slot != AimSlot.END) {
            startMarker = addMarker(startLabelText, startPoint, START_COLOR)
        }
        if (slot != AimSlot.START) {
            endMarker = addMarker(endLabelText, endPoint, END_COLOR)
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
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (initial.x - markerSize / 2f).toInt()
            y = (initial.y - markerSize / 2f).toInt()
            // 1.1.1: 상태바·컷아웃 영역까지 창을 펼칩니다. 지정하지 않으면 창의 y 원점이
            // 상태바 아래에서 시작해 저장 좌표가 그 높이만큼 어긋납니다.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
            }
        }

        // 1.2.0: 각 조준점 마커 바로 옆(오른쪽 아래 모서리 근처)에 붙는 `✓ 저장` 칩 생성
        val chipText = getString(R.string.overlay_save_chip)
        val density = resources.displayMetrics.density
        val chipWidth = (74 * density).toInt()
        val chipHeight = (36 * density).toInt()
        val chipView = TextView(this).apply {
            text = chipText
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            isSoundEffectsEnabled = false
            background = GradientDrawable().apply {
                cornerRadius = 30f
                setColor(Color.parseColor("#E61A1C1F"))
                setStroke(2, Color.parseColor("#00F0FF"))
            }
            setOnClickListener { saveAndClose() }
        }

        val chipParams = WindowManager.LayoutParams(
            chipWidth,
            chipHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = clampChipX(params.x + markerSize - 10, chipWidth)
            y = clampChipY(params.y + (markerSize * 0.55f).toInt(), chipHeight)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
            }
        }

        windowManager.addView(chipView, chipParams)
        views.add(chipView)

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

                    chipParams.x = clampChipX(params.x + markerSize - 10, chipWidth)
                    chipParams.y = clampChipY(params.y + (markerSize * 0.55f).toInt(), chipHeight)
                    runCatching { windowManager.updateViewLayout(chipView, chipParams) }

                    marker.setCoords(params.x + offsetX + markerSize / 2, params.y + offsetY + markerSize / 2)
                    // 1.2.14: 끌고 있는 동안에도 가이드 선·화살표가 실시간으로 따라오게 합니다.
                    marker.position = ScreenPoint(
                        params.x + offsetX + markerSize / 2f,
                        params.y + offsetY + markerSize / 2f
                    )
                    updateGuideLine()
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
                    updateGuideLine()
                    true
                }

                else -> false
            }
        }

        windowManager.addView(marker, params)
        views.add(marker)
        marker.position = initial
        marker.setCoords(initial.x.roundToInt(), initial.y.roundToInt())

        marker.post {
            val location = IntArray(2)
            marker.getLocationOnScreen(location)
            offsetX = location[0] - params.x
            offsetY = location[1] - params.y

            // 1.1.1: 창 원점이 화면 (0,0)과 다르면(상태바 인셋·컷아웃) 그 차이만큼 `params`를
            // 되돌려, 조준점 중심이 넘겨받은 저장 좌표에 정확히 오게 합니다.
            // (`FLAG_LAYOUT_IN_SCREEN` 이 먹는 기기에서는 차이가 0이라 아무 일도 하지 않습니다.)

            val wantX = (initial.x - markerSize / 2f).roundToInt()
            val wantY = (initial.y - markerSize / 2f).roundToInt()
            val correctedX = wantX - offsetX
            val correctedY = wantY - offsetY
            if (correctedX != params.x || correctedY != params.y) {
                params.x = correctedX
                params.y = correctedY
                runCatching { windowManager.updateViewLayout(marker, params) }
            }
            chipParams.x = clampChipX(params.x + markerSize - 10, chipWidth)
            chipParams.y = clampChipY(params.y + (markerSize * 0.55f).toInt(), chipHeight)
            runCatching { windowManager.updateViewLayout(chipView, chipParams) }

            marker.position = initial
            marker.setCoords(initial.x.roundToInt(), initial.y.roundToInt())
        }
        return marker
    }

    private fun clampX(x: Int): Int = x.coerceIn(-markerSize / 2, screenWidth.toInt() - markerSize / 2)

    private fun clampY(y: Int): Int = y.coerceIn(-markerSize / 2, screenHeight.toInt() - markerSize / 2)

    private fun clampChipX(x: Int, chipWidth: Int): Int = x.coerceIn(0, (screenWidth - chipWidth).toInt().coerceAtLeast(0))

    private fun clampChipY(y: Int, chipHeight: Int): Int = y.coerceIn(0, (screenHeight - chipHeight).toInt().coerceAtLeast(0))

    /** 화면 안에 있는 실제 좌표만 씁니다. (0, 0) 이나 화면 밖 값은 "저장된 좌표 없음"으로 봅니다) */
    private fun usablePoint(point: ScreenPoint?): ScreenPoint? {
        if (point == null) return null
        if (!point.isUsableOnScreen(screenWidth, screenHeight)) return null
        return point
    }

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

    /** 1.2.14: 시작 → 끝 가이드 선·화살표를 그리는 화면 전체 크기의 터치 통과 창을 붙입니다. */
    private fun addGuideLine(start: ScreenPoint, end: ScreenPoint) {
        val view = GuideLineView(this)
        view.update(start, end)
        val params = WindowManager.LayoutParams(
            screenWidth.toInt().coerceAtLeast(1),
            screenHeight.toInt().coerceAtLeast(1),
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
            }
        }
        runCatching { windowManager.addView(view, params) }
            .onSuccess {
                views.add(view)
                guideView = view
            }
    }

    /** 조준점이 움직일 때마다 가이드 선·화살표를 다시 그립니다. */
    private fun updateGuideLine() {
        val guide = guideView ?: return
        val s = startMarker?.position ?: return
        val e = endMarker?.position ?: return
        guide.update(s, e)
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
            setStroke(3, Color.parseColor("#00F0FF"))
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

    /**
     * 1.2.14: 슬라이드 시작 → 끝 가이드 선과 끝 화살표 머리.
     *
     * "어느 방향으로 밀리는지"를 한눈에 보여 주기 위한 안내입니다.
     *  - 시작점에 동그라미(●), 시작→끝을 잇는 선(어두운 테두리 + 밝은 선),
     *  - 끝점에 진행 방향을 가리키는 화살표 머리(▲ 채운 삼각형 + 테두리),
     *  - 선 가운데에 방향을 한 번 더 알려 주는 작은 화살표.
     * [ExecutionVisual] 처럼 창 원점을 읽어 화면 전체 좌표계에 맞춰 그립니다.
     */
    private class GuideLineView(context: Context) : View(context) {

        private val density = resources.displayMetrics.density
        private val screenOrigin = IntArray(2)
        private var originX = 0f
        private var originY = 0f
        private var startPoint: ScreenPoint? = null
        private var endPoint: ScreenPoint? = null

        private val lineColor = 0xFF00F0FF.toInt()
        private val darkHalo = 0xCC101418.toInt()

        private val lineHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkHalo
            style = Paint.Style.STROKE
            strokeWidth = 11f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = 5f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val arrowHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkHalo
            style = Paint.Style.STROKE
            strokeWidth = 6f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val arrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.FILL
        }
        private val startDotFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.FILL
        }
        private val startDotHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkHalo
            style = Paint.Style.FILL
        }

        init {
            isSoundEffectsEnabled = false
        }

        fun update(start: ScreenPoint, end: ScreenPoint) {
            startPoint = start
            endPoint = end
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val s = startPoint ?: return
            val e = endPoint ?: return
            getLocationOnScreen(screenOrigin)
            originX = screenOrigin[0].toFloat()
            originY = screenOrigin[1].toFloat()

            canvas.save()
            canvas.translate(-originX, -originY)

            val dx = e.x - s.x
            val dy = e.y - s.y
            val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (length < 2f) {
                canvas.restore()
                return
            }
            val angle = atan2(dy.toDouble(), dx.toDouble())
            val ux = cos(angle).toFloat()
            val uy = sin(angle).toFloat()
            val perpX = -uy
            val perpY = ux

            // 시작 동그라미: 어두운 테두리 위에 밝은 점
            canvas.drawCircle(s.x, s.y, 13f * density, startDotHaloPaint)
            canvas.drawCircle(s.x, s.y, 9f * density, startDotFillPaint)

            // 시작 → 끝 선
            canvas.drawLine(s.x, s.y, e.x, e.y, lineHaloPaint)
            canvas.drawLine(s.x, s.y, e.x, e.y, linePaint)

            // 끝 화살표 머리: 진행 방향을 가리키는 채운 삼각형
            val arrowLen = 30f * density
            val halfWidth = 17f * density
            val baseX = e.x - ux * arrowLen
            val baseY = e.y - uy * arrowLen
            val path = Path().apply {
                moveTo(e.x, e.y)
                lineTo(baseX + perpX * halfWidth, baseY + perpY * halfWidth)
                lineTo(baseX - perpX * halfWidth, baseY - perpY * halfWidth)
                close()
            }
            canvas.drawPath(path, arrowHaloPaint)
            canvas.drawPath(path, arrowFillPaint)

            // 선 가운데의 작은 방향 화살표
            val midX = (s.x + e.x) / 2f
            val midY = (s.y + e.y) / 2f
            val midChevron = 12f * density
            val midPath = Path().apply {
                moveTo(midX + ux * midChevron * 0.7f, midY + uy * midChevron * 0.7f)
                lineTo(
                    midX - ux * midChevron + perpX * midChevron,
                    midY - uy * midChevron + perpY * midChevron
                )
                lineTo(
                    midX - ux * midChevron - perpX * midChevron,
                    midY - uy * midChevron - perpY * midChevron
                )
                close()
            }
            canvas.drawPath(midPath, arrowHaloPaint)
            canvas.drawPath(midPath, arrowFillPaint)

            canvas.restore()
        }
    }

    companion object {
        const val ACTION_STOP = "com.jdene.riderremote.action.STOP_AIM"
        const val EXTRA_SLOT = "com.jdene.riderremote.extra.AIM_SLOT"

        /** 1.1.1: 조준점을 미리 놓을 좌표(편집 중인 매크로에 저장된 값). 없으면 저장된 마지막 좌표를 씁니다. */
        const val EXTRA_SEED_START_X = "com.jdene.riderremote.extra.SEED_START_X"
        const val EXTRA_SEED_START_Y = "com.jdene.riderremote.extra.SEED_START_Y"
        const val EXTRA_SEED_END_X = "com.jdene.riderremote.extra.SEED_END_X"
        const val EXTRA_SEED_END_Y = "com.jdene.riderremote.extra.SEED_END_Y"

        private val START_COLOR = 0xFF00F0FF.toInt()
        private val END_COLOR = 0xFFFFB74D.toInt()
    }
}

/**
 * 1.1.1: 조준점을 미리 놓을 씨앗 좌표를 인텐트에서 읽습니다. 없으면 null.
 */
private fun Intent.readSeedPoint(xKey: String, yKey: String): ScreenPoint? {
    if (!hasExtra(xKey) || !hasExtra(yKey)) return null
    return ScreenPoint(getFloatExtra(xKey, 0f), getFloatExtra(yKey, 0f))
}