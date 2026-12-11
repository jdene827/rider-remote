package com.jdene.riderremote.data

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.view.WindowManager

/**
 * 화면 전체 크기(픽셀).
 *
 * 저장하는 좌표와 접근성 제스처 좌표는 모두 "화면 전체" 기준입니다.
 * 앱 창 크기(resources.displayMetrics)는 상태바·내비게이션 바를 뺀 값일 수 있어
 * 조준점과 실제 탭 위치가 어긋나므로, 항상 화면 전체 크기를 씁니다.
 */
object DisplayGeometry {

    fun sizeOf(context: Context): Pair<Float, Float> {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else {
            @Suppress("DEPRECATION")
            val display = windowManager.defaultDisplay
            val point = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(point)
            point.x.toFloat() to point.y.toFloat()
        }
    }
}
