package com.jdene.riderremote.data

enum class SwipeDirection { UP, DOWN, LEFT, RIGHT }

/**
 * 1.2.4: 매크로 프리셋(사전 설정).
 *
 * 사용자가 매크로를 만들 때 고르는 목록은 아래 순서 그대로입니다.
 * `직접설정` 은 모든 항목을 손수 고르는 경우이고, 나머지는 그 동작에 필요한 설정만
 * 펼쳐 보여 줍니다(편집 화면은 `MacroEditDialog` 가 프리셋에 따라 다르게 그립니다).
 *
 * 예전 버전에 저장된 이름(`CONFIRM`·`CANCEL`·`SELECT`, `ACCEPT`·`REJECT`·`TAKE_ORDER`,
 * `INFO_UP`·`INFO_DOWN`·`SLIDE_RIGHT`)은 [fromName] 이 지금 프리셋으로 옮겨 읽습니다.
 * 그래서 이미 만들어 둔 매크로도 그대로 실행됩니다.
 */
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
    /** 직접설정 — 필요한 항목을 사용자가 직접 고릅니다. */
    CUSTOM("Custom", ActionType.TAP),

    /** 탭 — 화면의 한 점을 누르거나(좌표), 글자를 찾아 누릅니다. */
    TAP("Tap", ActionType.TAP),

    /** 수락 — 화면에서 `수락`(예전 `확인`) 글자를 찾아 누릅니다. */
    ACCEPT(
        "Accept",
        ActionType.AUTO_TEXT,
        listOf("수락", "확인", "확인하기", "동의", "Accept", "OK")
    ),

    /** 거절 — 화면에서 `거절`(예전 `취소`) 글자를 찾아 누릅니다. */
    REJECT(
        "Reject",
        ActionType.AUTO_TEXT,
        listOf("거절", "취소", "취소하기", "Reject", "Decline", "Cancel")
    ),

    /** 신규 — 화면에서 `신규`(예전 `선택`) 글자를 찾아 누릅니다. */
    NEW(
        "New",
        ActionType.AUTO_TEXT,
        listOf("신규", "선택", "선택하기", "New", "Select")
    ),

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
    SWIPE_LEFT(
        "Swipe Left",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.LEFT,
        swipeFromY = 0.88f,
        swipeToY = 0.88f,
        swipeFromX = 0.86f,
        swipeToX = 0.18f,
        swipeDurationMs = 350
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
        get() = actionType == ActionType.SWIPE &&
            (swipeDirection == SwipeDirection.RIGHT || swipeDirection == SwipeDirection.LEFT)

    /**
     * 1.2.4: 글자를 찾는 프리셋(수락·거절·신규)인지.
     * 편집 화면에서 글자 입력·폴백 좌표만 보여 줄 때 씁니다.
     */
    val isTextKeywordPreset: Boolean
        get() = this == ACCEPT || this == REJECT || this == NEW

    fun defaultSwipePoints(width: Float, height: Float): Pair<ScreenPoint, ScreenPoint>? {
        if (actionType != ActionType.SWIPE) return null

        if (isHorizontalSlideSwipe) {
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

        /**
         * 저장된 이름을 지금 프리셋으로 읽습니다.
         *
         * 1.2.4 이전 이름은 아래처럼 옮겨 붙여, 예전에 만든 매크로가 보드에서 `직접설정`이나
         * 엉뚱한 프리셋으로 보이지 않게 합니다.
         */
        fun fromName(name: String?): DeliveryPreset? {
            val raw = name?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
            return when (raw) {
                // 1.2.4 이전 이름 (0.2.x ~ 1.2.3)
                "CONFIRM" -> ACCEPT
                "CANCEL" -> REJECT
                "SELECT" -> NEW
                // 0.2.x 이름
                "ACCEPT" -> ACCEPT
                "REJECT" -> REJECT
                "TAKE_ORDER" -> NEW
                "INFO_UP" -> SWIPE_UP
                "INFO_DOWN" -> SWIPE_DOWN
                "SLIDE_RIGHT" -> SWIPE_RIGHT
                else -> entries.firstOrNull { it.name == raw }
            }
        }

        fun labelOf(name: String?): String? = fromName(name)?.label

        /** 1.2.4: `직접설정`처럼 모든 항목을 손수 고르는 프리셋인지. */
        fun isCustom(preset: DeliveryPreset?): Boolean = preset == null || preset == CUSTOM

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
                SwipeDirection.LEFT, SwipeDirection.RIGHT, null -> false
            }
        }

        /**
         * 1.1.5: 저장된 좌표를 그대로 씁니다.
         *
         * 0.2.6~1.1.4는 프리셋 스와이프의 좌표가 대각선이거나 방향이 반대면 실행 직전에 프리셋 기본 좌표로
         * 갈아치웠습니다. 그 때문에 사용자가 편집창에서 좌표를 고쳐 저장해도 실제로는 기본 좌표로 밀리는
         * 문제가 있었습니다. 옛 데이터 정리는 [MacroStore.migrateSwipePresetDefaults] 가 한 번만 하므로,
         * 실행할 때는 저장된 좌표를 그대로 씁니다. 저장된 좌표를 쓸 수 없을 때(0,0 이나 화면 밖)만
         * 프리셋 기본 좌표를 씁니다.
         */
        fun resolveSwipePoints(
            binding: MacroBinding,
            width: Float,
            height: Float
        ): Pair<ScreenPoint, ScreenPoint> {
            val fallback = binding.start to binding.end
            val preset = fromName(binding.preset) ?: return fallback
            if (width <= 0f || height <= 0f) return fallback
            val usable = binding.start.x > 0f && binding.start.y > 0f &&
                binding.start.x <= width && binding.start.y <= height &&
                binding.end.x > 0f && binding.end.y > 0f &&
                binding.end.x <= width && binding.end.y <= height
            if (usable) return fallback
            return preset.defaultSwipePoints(width, height) ?: fallback
        }

        fun looksOffHorizontalSwipe(binding: MacroBinding, height: Float): Boolean {
            val preset = fromName(binding.preset) ?: return false
            if (!preset.isHorizontalSlideSwipe) return false

            val dy = kotlin.math.abs(binding.end.y - binding.start.y)
            val tolerance = if (height > 0f) height * 0.02f else 2f
            if (dy > tolerance) return true

            return when (preset.swipeDirection) {
                SwipeDirection.LEFT -> binding.end.x >= binding.start.x
                else -> binding.end.x <= binding.start.x
            }
        }
    }
}
