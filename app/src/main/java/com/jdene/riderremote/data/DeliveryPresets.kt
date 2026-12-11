package com.jdene.riderremote.data

enum class SwipeDirection { UP, DOWN, RIGHT }

enum class DeliveryPreset(
    val label: String,
    val actionType: ActionType,
    val keywords: List<String> = emptyList(),
    val swipeDirection: SwipeDirection? = null,
    val swipeFromY: Float = 0f,
    val swipeToY: Float = 0f,
    val swipeFromX: Float = 0f,
    val swipeToX: Float = 0f,
    val swipeDurationMs: Int = 320
) {
    CONFIRM("Confirm", ActionType.AUTO_TEXT, listOf("Confirm", "확인", "확인하기", "동의", "OK")),
    CANCEL("Cancel", ActionType.AUTO_TEXT, listOf("Cancel", "취소", "취소하기", "Dismiss")),
    SELECT("Select", ActionType.AUTO_TEXT, listOf("Select", "선택", "선택하기", "Choose")),
    SWIPE_UP(
        "Swipe Up",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.UP,
        swipeFromY = 0.84f,
        swipeToY = 0.38f
    ),
    SWIPE_DOWN(
        "Swipe Down",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.DOWN,
        swipeFromY = 0.38f,
        swipeToY = 0.84f
    ),
    SWIPE_RIGHT(
        "Swipe Right",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.RIGHT,
        swipeFromY = 0.88f,
        swipeToY = 0.88f,
        swipeFromX = 0.18f,
        swipeToX = 0.86f,
        swipeDurationMs = 350
    ),
    BACK("Back", ActionType.BACK),
    LAUNCH("Launch App", ActionType.LAUNCH_APP);

    val isVerticalSheetSwipe: Boolean
        get() = actionType == ActionType.SWIPE &&
            (swipeDirection == SwipeDirection.UP || swipeDirection == SwipeDirection.DOWN)

    val isHorizontalSlideSwipe: Boolean
        get() = actionType == ActionType.SWIPE && swipeDirection == SwipeDirection.RIGHT

    fun defaultSwipePoints(width: Float, height: Float): Pair<ScreenPoint, ScreenPoint>? {
        if (actionType != ActionType.SWIPE) return null

        if (swipeDirection == SwipeDirection.RIGHT) {
            val y = height * (if (swipeFromY > 0f) swipeFromY else SLIDE_BUTTON_Y)
            val fromX = width * (if (swipeFromX > 0f) swipeFromX else SLIDE_FROM_X)
            val toX = width * (if (swipeToX > 0f) swipeToX else SLIDE_TO_X)
            return ScreenPoint(fromX, y) to ScreenPoint(toX, y)
        }

        val centerX = width / 2f
        val fromY = if (swipeFromY > 0f) height * swipeFromY else height * SHEET_HANDLE_Y
        val toY = if (swipeToY > 0f) height * swipeToY else height * SHEET_TOP_Y
        return ScreenPoint(centerX, fromY) to ScreenPoint(centerX, toY)
    }

    companion object {
        const val SHEET_HANDLE_Y = 0.84f
        const val SHEET_TOP_Y = 0.38f

        const val SLIDE_BUTTON_Y = 0.88f
        const val SLIDE_FROM_X = 0.18f
        const val SLIDE_TO_X = 0.86f

        fun fromName(name: String?): DeliveryPreset? = when (name) {
            "ACCEPT" -> CONFIRM
            "REJECT" -> CANCEL
            "TAKE_ORDER" -> SELECT
            "INFO_UP" -> SWIPE_UP
            "INFO_DOWN" -> SWIPE_DOWN
            "SLIDE_RIGHT" -> SWIPE_RIGHT
            else -> entries.firstOrNull { it.name == name }
        }

        fun labelOf(name: String?): String? = fromName(name)?.label

        fun looksLikeLegacySwipe(binding: MacroBinding, height: Float): Boolean {
            val preset = fromName(binding.preset) ?: return false
            if (preset.actionType != ActionType.SWIPE) return false
            if (height <= 0f) return false
            val startRatio = binding.start.y / height
            val endRatio = binding.end.y / height
            val matchesUp = kotlin.math.abs(startRatio - 0.72f) < 0.06f && kotlin.math.abs(endRatio - 0.30f) < 0.06f
            val matchesDown = kotlin.math.abs(startRatio - 0.30f) < 0.06f && kotlin.math.abs(endRatio - 0.72f) < 0.06f
            return matchesUp || matchesDown
        }

        fun looksOffVerticalSwipe(binding: MacroBinding, width: Float): Boolean {
            val preset = fromName(binding.preset) ?: return false
            if (!preset.isVerticalSheetSwipe) return false

            val dx = kotlin.math.abs(binding.end.x - binding.start.x)
            val tolerance = if (width > 0f) width * 0.02f else 2f
            if (dx > tolerance) return true

            return when (preset.swipeDirection) {
                SwipeDirection.UP -> binding.end.y >= binding.start.y
                SwipeDirection.DOWN -> binding.end.y <= binding.start.y
                SwipeDirection.RIGHT, null -> false
            }
        }

        fun resolveSwipePoints(
            binding: MacroBinding,
            width: Float,
            height: Float
        ): Pair<ScreenPoint, ScreenPoint> {
            val preset = fromName(binding.preset)
            if (preset != null) {
                if (looksOffVerticalSwipe(binding, width) || looksOffHorizontalSwipe(binding, height)) {
                    preset.defaultSwipePoints(width, height)?.let { return it }
                }
            }
            return binding.start to binding.end
        }

        fun looksOffHorizontalSwipe(binding: MacroBinding, height: Float): Boolean {
            val preset = fromName(binding.preset) ?: return false
            if (!preset.isHorizontalSlideSwipe) return false

            val dy = kotlin.math.abs(binding.end.y - binding.start.y)
            val tolerance = if (height > 0f) height * 0.02f else 2f
            if (dy > tolerance) return true

            return binding.end.x <= binding.start.x
        }
    }
}
