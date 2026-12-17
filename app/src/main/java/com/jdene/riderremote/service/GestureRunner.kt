package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.OwnAppState
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.ui.actionLabelRes
import com.jdene.riderremote.ui.presetLabelRes
import com.jdene.riderremote.ui.swipeDirectionLabelRes

/**
 * 저장된 좌표로 탭·스와이프하거나 화면 텍스트 버튼을 찾아 실행합니다.
 *
 * 실행 직전에 [ExecutionVisual]로 "어디를 눌렀는지"를 화면에 잠깐 보여 줍니다.
 * 시각화는 투명한 `FLAG_NOT_TOUCHABLE` 창이라 이 실행 자체를 방해하지 않고,
 * 꺼져 있거나 권한이 없으면 조용히 건너뜁니다.
 * 이 앱은 소리를 내지 않습니다(소리 재생 코드 없음).
 *
 * 스와이프는 좌표를 **한 번만 계산**해 시각화와 `dispatchGesture`에 같은 값을 넘깁니다.
 * (시각화에 보이는 선과 실제로 미는 경로가 어긋나지 않게)
 * 또 프리셋(위로 밀기·아래로 밀기) 스와이프가 대각선으로 저장돼 있으면
 * [DeliveryPreset.resolveSwipePoints]가 화면 수직 중앙선 좌표로 바로잡아 실행합니다.
 */
object GestureRunner {

    /** 마지막 `화면 버튼 자동` 실행 결과. 리모콘 키 진단 카드 문구 뒤에 덧붙입니다. */
    var lastAutoTextNote: String? = null

    fun run(service: AccessibilityService, binding: MacroBinding): Boolean {
        lastAutoTextNote = null

        // Remote Switch 앱 화면 위에서는 오클릭 및 광고 터치 방지를 위해 제스처를 실행하지 않습니다.
        if (OwnAppState.isForeground) {
            return false
        }

        // 화면에 보여 줄 이름은 사용자가 고른 프리셋 이름(확인·위로 밀기 등)을 먼저 씁니다.
        val presetRes = presetLabelRes(DeliveryPreset.fromName(binding.preset))
        val visualLabel = if (presetRes != 0) {
            service.getString(presetRes)
        } else {
            service.getString(actionLabelRes(binding.actionType))
        }

        // '앱 켜기'는 제스처가 아니라 다른 앱을 띄우는 동작이라 여기서 바로 끝냅니다.
        if (binding.actionType == ActionType.LAUNCH_APP) {
            ExecutionVisual.badge(
                service,
                service.getString(R.string.toast_exec_launch, binding.launchDisplayName)
            )
            return AppLauncher.launch(service, binding.launchPackage, binding.launchLabel)
        }

        // '뒤로가기'는 좌표 대신 접근성 전역 동작을 부릅니다. 어느 앱에서든 시스템 뒤로가기와 같습니다.
        if (binding.actionType == ActionType.BACK) {
            ExecutionVisual.badge(service, service.getString(actionLabelRes(ActionType.BACK)))
            return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }

        if (binding.actionType == ActionType.AUTO_TEXT) {
            // 1.2.5: 글자를 찾은 뒤 그 자리에서 미는 동작이면, 누르지 않고 스와이프합니다.
            val swipeDirection = binding.autoTextSwipeDirection
            if (swipeDirection != null) {
                return runAutoTextSwipe(service, binding, swipeDirection, visualLabel)
            }
            val clicked = runCatching {
                TextButtonClicker.click(service, binding.keywords) { x, y ->
                    // 글자를 찾아 누르는 자리도 시각화합니다(실제로 누른 노드의 중심).
                    ExecutionVisual.tap(service, x, y, visualLabel)
                }
            }.getOrDefault(false)
            if (clicked) {
                lastAutoTextNote = service.getString(R.string.diag_autotext_clicked)
                return true
            }
            if (!binding.fallbackToCoordinate) {
                lastAutoTextNote = service.getString(R.string.diag_autotext_fallback_off)
                return false
            }
            val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
            val fallbackX = binding.start.x
            val fallbackY = binding.start.y
            if (fallbackX <= 0f || fallbackY <= 0f || fallbackX > screenWidth || fallbackY > screenHeight) {
                lastAutoTextNote = service.getString(R.string.diag_autotext_fallback_outside)
                return false
            }
            ExecutionVisual.tap(service, fallbackX, fallbackY, visualLabel)
            lastAutoTextNote = service.getString(
                R.string.diag_autotext_fallback,
                fallbackX.toInt(),
                fallbackY.toInt()
            )
            return tap(service, fallbackX, fallbackY)
        }

        if (binding.actionType == ActionType.SWIPE) {
            val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
            val (from, to) = DeliveryPreset.resolveSwipePoints(binding, screenWidth, screenHeight)
            val duration = binding.durationMs.toLong().coerceAtLeast(120L)
            // 시각화와 실제 제스처에 같은 좌표를 씁니다.
            ExecutionVisual.swipe(service, from.x, from.y, to.x, to.y, visualLabel)
            return swipe(service, from, to, duration)
        }

        ExecutionVisual.tap(service, binding.start.x, binding.start.y, visualLabel)
        return tap(service, binding.start.x, binding.start.y)
    }

    /**
     * 1.2.5: 글자 인식 후 `글자 찾은 자리에서 미는` 실행.
     *
     * 글자를 찾으면 그 노드의 위치를 기준으로 [AutoTextSwipe] 가 만든 경로로 밉니다.
     * 못 찾았으면 `좌표 폴백` 설정에 따라 저장 좌표를 기준으로 같은 방향 스와이프를 합니다.
     */
    private fun runAutoTextSwipe(
        service: AccessibilityService,
        binding: MacroBinding,
        direction: SwipeDirection,
        visualLabel: String
    ): Boolean {
        val directionLabel = service.getString(swipeDirectionLabelRes(direction))
        val swiped = runCatching {
            TextButtonClicker.swipe(service, binding.keywords, direction) { fromX, fromY, toX, toY ->
                ExecutionVisual.swipe(service, fromX, fromY, toX, toY, visualLabel)
            }
        }.getOrDefault(false)
        if (swiped) {
            lastAutoTextNote = service.getString(R.string.diag_autotext_swiped, directionLabel)
            return true
        }
        if (!binding.fallbackToCoordinate) {
            lastAutoTextNote = service.getString(R.string.diag_autotext_swipe_fallback_off, directionLabel)
            return false
        }

        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        val anchorX = binding.start.x
        val anchorY = binding.start.y
        if (anchorX <= 0f || anchorY <= 0f || anchorX > screenWidth || anchorY > screenHeight) {
            lastAutoTextNote = service.getString(R.string.diag_autotext_fallback_outside)
            return false
        }
        val (from, to) = AutoTextSwipe.pathFrom(anchorX, anchorY, direction, screenWidth, screenHeight)
        val duration = AutoTextSwipe.durationMs(direction)
        ExecutionVisual.swipe(service, from.x, from.y, to.x, to.y, visualLabel)
        lastAutoTextNote = service.getString(
            R.string.diag_autotext_swipe_fallback,
            directionLabel,
            from.x.toInt(),
            from.y.toInt()
        )
        return swipe(service, from, to, duration)
    }

    private fun swipe(
        service: AccessibilityService,
        from: ScreenPoint,
        to: ScreenPoint,
        durationMs: Long
    ): Boolean {
        val path = Path().apply {
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }

    private fun tap(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }
}