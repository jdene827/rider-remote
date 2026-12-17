package com.jdene.riderremote.service

import android.graphics.Rect
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.SwipeDirection

/**
 * 1.2.5: 글자 인식(`AUTO_TEXT`) 후 **글자를 찾은 자리에서** 밀어야 할 경로를 계산합니다.
 *
 * 쿠팡이츠 `수락`처럼 글자를 누르는 것이 아니라 **슬라이더를 끝까지 밀어야** 주문이
 * 받아지는 화면을 위한 것입니다. 글자가 화면 가운데에 있든 왼쪽에 있든 슬라이더가
 * 끝까지 밀리도록 방향별로 시작점·끝점을 잡습니다.
 *
 * - 오른쪽: 글자 왼쪽(또는 화면 폭 25% 중 더 왼쪽) → 화면 폭 90%, 같은 높이
 * - 왼쪽: 글자 오른쪽(또는 화면 폭 75% 중 더 오른쪽) → 화면 폭 10%, 같은 높이
 * - 위/아래: 글자 가로 위치 그대로, 화면 높이의 38%만큼 이동(화면 밖으로는 나가지 않게 clamp)
 *
 * 시작점·끝점은 항상 화면 안으로 잘라 내, 가장자리 글자에서도 제스처가 취소되지 않게 합니다.
 */
object AutoTextSwipe {

    /** 위/아래로 미는 거리 — 화면 높이 대비 비율. */
    const val VERTICAL_TRAVEL = 0.38f

    /** 오른쪽 슬라이더는 천천히 밀어야 끝까지 붙습니다(380ms 이상). */
    const val RIGHT_DURATION_MS = 420L
    const val LEFT_DURATION_MS = 400L
    const val VERTICAL_DURATION_MS = 320L

    fun durationMs(direction: SwipeDirection): Long = when (direction) {
        SwipeDirection.RIGHT -> RIGHT_DURATION_MS
        SwipeDirection.LEFT -> LEFT_DURATION_MS
        SwipeDirection.UP, SwipeDirection.DOWN -> VERTICAL_DURATION_MS
    }

    /** 글자 노드의 화면 영역([bounds])을 기준으로 미는 경로. */
    fun path(
        bounds: Rect,
        direction: SwipeDirection,
        screenWidth: Float,
        screenHeight: Float
    ): Pair<ScreenPoint, ScreenPoint> =
        pathFrom(bounds.exactCenterX(), bounds.exactCenterY(), direction, screenWidth, screenHeight)

    /** 글자를 못 찾았을 때 저장 좌표([centerX], [centerY])를 기준으로 미는 경로. */
    fun pathFrom(
        centerX: Float,
        centerY: Float,
        direction: SwipeDirection,
        screenWidth: Float,
        screenHeight: Float
    ): Pair<ScreenPoint, ScreenPoint> {
        val width = if (screenWidth > 1f) screenWidth else 1f
        val height = if (screenHeight > 1f) screenHeight else 1f
        // 화면 밖 좌표가 들어와도 제스처가 취소되지 않게 안쪽으로 붙입니다.
        val x = centerX.coerceIn(1f, width - 1f)
        val y = centerY.coerceIn(1f, height - 1f)

        return when (direction) {
            SwipeDirection.RIGHT -> {
                val fromX = minOf(x, width * 0.25f)
                ScreenPoint(fromX, y) to ScreenPoint(width * 0.90f, y)
            }

            SwipeDirection.LEFT -> {
                val fromX = maxOf(x, width * 0.75f)
                ScreenPoint(fromX, y) to ScreenPoint(width * 0.10f, y)
            }

            SwipeDirection.UP -> ScreenPoint(x, y) to ScreenPoint(
                x,
                (y - height * VERTICAL_TRAVEL).coerceIn(0f, height - 1f)
            )

            SwipeDirection.DOWN -> ScreenPoint(x, y) to ScreenPoint(
                x,
                (y + height * VERTICAL_TRAVEL).coerceIn(0f, height - 1f)
            )
        }
    }
}
