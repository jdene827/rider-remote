package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.MacroBinding

/** 저장된 좌표로 탭·스와이프하거나 화면 텍스트 버튼을 찾아 실행합니다. */
object GestureRunner {

    fun run(service: AccessibilityService, binding: MacroBinding): Boolean {
        // '앱 켜기'는 제스처가 아니라 다른 앱을 띄우는 동작이라 여기서 바로 끝냅니다.
        if (binding.actionType == ActionType.LAUNCH_APP) {
            return AppLauncher.launch(service, binding.launchPackage, binding.launchLabel)
        }

        // '뒤로가기'는 좌표 대신 접근성 전역 동작을 부릅니다. 어느 앱에서든 시스템 뒤로가기와 같습니다.
        if (binding.actionType == ActionType.BACK) {
            return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }

        if (binding.actionType == ActionType.AUTO_TEXT) {
            if (TextButtonClicker.click(service, binding.keywords)) {
                return true
            }
            if (!binding.fallbackToCoordinate) {
                return false
            }
            return tap(service, binding.start.x, binding.start.y)
        }

        val duration = when (binding.actionType) {
            ActionType.TAP, ActionType.AUTO_TEXT, ActionType.LAUNCH_APP, ActionType.BACK -> 60L
            ActionType.SWIPE -> binding.durationMs.toLong().coerceAtLeast(120L)
        }
        val path = Path().apply {
            moveTo(binding.start.x, binding.start.y)
            if (binding.actionType == ActionType.SWIPE) {
                lineTo(binding.end.x, binding.end.y)
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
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
