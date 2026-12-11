package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.MacroBinding

/** 저장된 좌표로 탭·스와이프를 실제로 실행합니다. */
object GestureRunner {

    fun run(service: AccessibilityService, binding: MacroBinding): Boolean {
        val duration = when (binding.actionType) {
            ActionType.TAP -> 60L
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
}
