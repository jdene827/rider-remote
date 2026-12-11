package com.jdene.riderremote.data

/** 스와이프 방향 (배달앱 화면에서 정보 영역을 올리거나 내리거나, 슬라이드 버튼을 옆으로 밀 때) */
enum class SwipeDirection { UP, DOWN, RIGHT }

/**
 * 배달 현장에서 손이 많이 가는 동작들(0.2.7 기준 10가지).
 * 매크로 편집 화면 위쪽 프리셋 칩을 누르면 동작 종류·찾는 글자·스와이프 방향이 한 번에 채워집니다.
 *
 * 스와이프 프리셋(정보올리기·정보내리기)은 **화면 수직 중앙선**을 따라 위아래로만 밉니다.
 * 배달앱은 지도가 화면 위쪽을 차지하고 있어서, 스와이프가 지도 위를 지나가면 지도가 같이 움직입니다.
 * 그래서 시작점을 화면 아래쪽 정보 시트의 손잡이(높이 84%)에 두고, 끝점만 위로(38%) 올려
 * 시트 안에서만 손가락이 움직이게 잡았습니다. (화면 비율 값)
 *
 * 0.2.5까지는 저장된 좌표가 있으면 프리셋을 골라도 X는 그대로 두고 Y만 바꿔서,
 * 시작점과 끝점의 X가 다른 **대각선 스와이프**가 만들어졌습니다. 0.2.6부터는
 * 프리셋을 고르면 현재 화면의 중앙 X로 좌표를 다시 맞춥니다.
 */
enum class DeliveryPreset(
    val label: String,
    val actionType: ActionType,
    val keywords: List<String> = emptyList(),
    val swipeDirection: SwipeDirection? = null,
    val swipeFromY: Float = 0f,
    val swipeToY: Float = 0f,
    /** 0.2.7: 가로 스와이프(오른쪽밀기)의 시작·끝 X 비율 */
    val swipeFromX: Float = 0f,
    val swipeToX: Float = 0f,
    /** 스와이프 프리셋을 골랐을 때 채워지는 스와이프 시간(ms) */
    val swipeDurationMs: Int = 320
) {
    ACCEPT("수락", ActionType.AUTO_TEXT, listOf("수락", "모두수락", "모두 수락", "배차수락")),
    REJECT("거절", ActionType.AUTO_TEXT, listOf("거절", "모두거절", "모두 거절")),
    TAKE_ORDER("배차받기", ActionType.AUTO_TEXT, listOf("배차받기", "배차 받기", "배차")),

    /**
     * 0.2.7: 매장에 도착한 뒤 누르는 `도착` 버튼.
     * 배민커넥트·쿠팡이츠 모두 '도착'·'매장도착'·'도착완료'로 표기해, 그 표기를 모두 찾습니다.
     */
    ARRIVE(
        "도착",
        ActionType.AUTO_TEXT,
        listOf("도착", "매장도착", "매장 도착", "픽업도착", "도착완료", "도착 완료")
    ),

    /**
     * 0.2.7: 매장에서 음식을 받은 뒤 누르는 `픽업완료` 버튼.
     * '픽업'·'음식수령'·'수령완료'로만 적힌 버튼도 찾습니다.
     */
    PICKUP(
        "픽업완료",
        ActionType.AUTO_TEXT,
        listOf("픽업완료", "픽업 완료", "픽업", "음식수령", "수령완료")
    ),

    /** 0.2.4: 배달을 마친 뒤 누르는 `배달완료` 버튼. '완료' 하나만으로도 찾습니다. */
    COMPLETE("배달완료", ActionType.AUTO_TEXT, listOf("배달완료", "배달 완료", "전달완료", "전달 완료", "완료")),
    INFO_UP(
        "정보올리기",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.UP,
        swipeFromY = 0.84f,
        swipeToY = 0.38f
    ),
    INFO_DOWN(
        "정보내리기",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.DOWN,
        swipeFromY = 0.38f,
        swipeToY = 0.84f
    ),

    /**
     * 0.2.7: 쿠팡이츠 픽업완료처럼 **오른쪽으로 밀어야** 되는 슬라이드 버튼.
     *
     * 화면 아래쪽(높이 88%)의 같은 높이에서 x 18% → 86%로 가로로만 밀어,
     * 세로 스와이프(정보올리기·정보내리기)와 섞이지 않게 했습니다.
     */
    SLIDE_RIGHT(
        "오른쪽밀기",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.RIGHT,
        swipeFromY = 0.88f,
        swipeToY = 0.88f,
        swipeFromX = 0.18f,
        swipeToX = 0.86f,
        swipeDurationMs = 350
    ),
    PREV_DELIVERY(
        "이전배달확인",
        ActionType.AUTO_TEXT,
        listOf(
            // 0.2.4: '완료'는 배달완료 프리셋이 쓰도록 여기서 뺐습니다.
            // 0.2.3: '이전내역'처럼 아이콘·짧은 글자로만 있는 버튼도 찾도록 넓혔습니다.
            "이전배달", "이전 배달", "배달내역", "이전내역", "내역", "배달기록", "히스토리", "history"
        )
    ),

    /** 어느 앱에서든 안드로이드 시스템 뒤로가기를 실행합니다. (좌표 없이 동작) */
    BACK("뒤로가기", ActionType.BACK);

    /**
     * 0.2.6: 화면 수직 중앙선을 따라 위아래로만 미는 스와이프 프리셋인지.
     * (정보올리기·정보내리기)
     *
     * 0.2.7: 오른쪽밀기(RIGHT)는 **가로** 스와이프라서 여기에 포함하지 않습니다.
     * 여기에 넣으면 대각선 보정 로직이 가로 스와이프를 세로로 덮어써 버립니다.
     */
    val isVerticalSheetSwipe: Boolean
        get() = actionType == ActionType.SWIPE &&
            (swipeDirection == SwipeDirection.UP || swipeDirection == SwipeDirection.DOWN)

    /** 0.2.7: 같은 높이에서 왼쪽 → 오른쪽으로 미는 슬라이드 프리셋인지 (오른쪽밀기) */
    val isHorizontalSlideSwipe: Boolean
        get() = actionType == ActionType.SWIPE && swipeDirection == SwipeDirection.RIGHT

    /** 스와이프 프리셋의 기본 시작·끝 좌표. 스와이프가 아니면 null */
    fun defaultSwipePoints(width: Float, height: Float): Pair<ScreenPoint, ScreenPoint>? {
        if (actionType != ActionType.SWIPE) return null

        if (swipeDirection == SwipeDirection.RIGHT) {
            // 0.2.7: Y는 같은 높이(기본 88%), X만 왼쪽 18% → 오른쪽 86%로 밀어야 슬라이드가 풀립니다.
            val y = height * (if (swipeFromY > 0f) swipeFromY else SLIDE_BUTTON_Y)
            val fromX = width * (if (swipeFromX > 0f) swipeFromX else SLIDE_FROM_X)
            val toX = width * (if (swipeToX > 0f) swipeToX else SLIDE_TO_X)
            return ScreenPoint(fromX, y) to ScreenPoint(toX, y)
        }

        // 0.2.6: X는 항상 화면 정중앙 한 줄. 시작·끝이 같은 X여야 세로로만 밀립니다.
        val centerX = width / 2f
        val fromY = if (swipeFromY > 0f) height * swipeFromY else height * SHEET_HANDLE_Y
        val toY = if (swipeToY > 0f) height * swipeToY else height * SHEET_TOP_Y
        return ScreenPoint(centerX, fromY) to ScreenPoint(centerX, toY)
    }

    companion object {
        /** 정보 시트 손잡이 높이(화면 비율) */
        const val SHEET_HANDLE_Y = 0.84f

        /** 정보 시트 위쪽, 스와이프 도착 높이(화면 비율) */
        const val SHEET_TOP_Y = 0.38f

        /** 0.2.7: 오른쪽밀기 기본값 — 슬라이드 버튼 높이와 좌우 위치(화면 비율) */
        const val SLIDE_BUTTON_Y = 0.88f
        const val SLIDE_FROM_X = 0.18f
        const val SLIDE_TO_X = 0.86f

        fun fromName(name: String?): DeliveryPreset? = entries.firstOrNull { it.name == name }

        fun labelOf(name: String?): String? = fromName(name)?.label

        /** 0.2.0까지 쓰던 스와이프 기본값(72% ↔ 30%)인지. 0.2.1·0.2.6에서 새 기본값으로 바꿀 때 씁니다. */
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

        /**
         * 0.2.6: 저장된 좌표가 프리셋 의도(수직 중앙선 위아래)에서 벗어났는지.
         *  - 시작점과 끝점의 X가 다르면(대각선) → true
         *  - 방향이 프리셋과 반대면 → true
         *
         * 사용자가 직접 맞춘 세로 스와이프(예: 시트가 낮은 기기에서 80% → 45%)는 건드리지 않습니다.
         */
        fun looksOffVerticalSwipe(binding: MacroBinding, width: Float): Boolean {
            val preset = fromName(binding.preset) ?: return false
            if (!preset.isVerticalSheetSwipe) return false

            val dx = kotlin.math.abs(binding.end.x - binding.start.x)
            val tolerance = if (width > 0f) width * 0.02f else 2f
            if (dx > tolerance) return true

            return when (preset.swipeDirection) {
                SwipeDirection.UP -> binding.end.y >= binding.start.y
                SwipeDirection.DOWN -> binding.end.y <= binding.start.y
                // 0.2.7: 가로 프리셋은 위에서 걸렀으므로 여기서는 해당 없음
                SwipeDirection.RIGHT, null -> false
            }
        }

        /**
         * 실행에 쓸 스와이프 좌표.
         *
         * 프리셋 스와이프인데 저장 좌표가 대각선·반대 방향으로 꼬여 있으면
         * 지금 화면의 수직 중앙선 기본 좌표로 바로잡아 실행합니다.
         * (앱을 열지 않은 채 업데이트만 해도 대각선 스와이프가 그대로 실행되지 않게 하는 안전장치)
         */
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

        /**
         * 0.2.7: 저장된 좌표가 '왼쪽 → 오른쪽' 가로 밀기에서 벗어났는지.
         *  - 위아래로 기울었거나(세로 성분이 큼)
         *  - 방향이 반대(오른쪽 → 왼쪽)
         *
         * 이때만 프리셋 기본 좌표로 바로잡습니다. 세로 프리셋 검사([looksOffVerticalSwipe])는
         * 가로 프리셋을 건드리지 않습니다.
         */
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

/** 배달앱과 설치 패키지 이름 */
data class DeliveryApp(val label: String, val packageName: String)

object DeliveryApps {
    /** 배민커넥트 (WoowaBrothers) */
    val BAEMIN = DeliveryApp("배민커넥트", "com.woowahan.bros")

    /** 쿠팡이츠 배달 파트너 (Coupang Corp.) */
    val COUPANG = DeliveryApp("쿠팡이츠", "com.coupang.mobile.eats.courier")

    val all: List<DeliveryApp> = listOf(BAEMIN, COUPANG)

    fun labelOf(packageName: String?): String? =
        all.firstOrNull { it.packageName == packageName }?.label

    /** 매크로 목록을 앱별로 묶어 보여 줄 때 쓰는 순서 (배민 → 쿠팡 → 그 밖 → 모든 앱) */
    fun orderOf(packageName: String?): Int {
        val index = all.indexOfFirst { it.packageName == packageName }
        return when {
            index >= 0 -> index
            packageName == null -> 10
            else -> 5
        }
    }
}
