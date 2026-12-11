package com.jdene.riderremote.data

/** 스와이프 방향 (배달앱 화면에서 정보 영역을 올리거나 내릴 때) */
enum class SwipeDirection { UP, DOWN }

/**
 * 배달 현장에서 손이 많이 가는 동작들(0.2.4 기준 8가지).
 * 매크로 편집 화면 위쪽 프리셋 칩을 누르면 동작 종류·찾는 글자·스와이프 방향이 한 번에 채워집니다.
 *
 * 스와이프 프리셋에는 기본 좌표도 함께 들어 있습니다.
 * 배달앱은 지도가 화면 위쪽을 차지하고 있어서, 스와이프가 지도 위를 지나가면 지도가 같이 움직입니다.
 * 그래서 시작점을 화면 아래쪽 정보 시트의 손잡이(y 86%)에 두고, 끝점만 위로 올려
 * 시트 안에서만 손가락이 움직이게 잡았습니다. (화면 비율 값)
 */
enum class DeliveryPreset(
    val label: String,
    val actionType: ActionType,
    val keywords: List<String> = emptyList(),
    val swipeDirection: SwipeDirection? = null,
    val swipeFromY: Float = 0f,
    val swipeToY: Float = 0f
) {
    ACCEPT("수락", ActionType.AUTO_TEXT, listOf("수락", "모두수락", "모두 수락", "배차수락")),
    REJECT("거절", ActionType.AUTO_TEXT, listOf("거절", "모두거절", "모두 거절")),
    TAKE_ORDER("배차받기", ActionType.AUTO_TEXT, listOf("배차받기", "배차 받기", "배차")),

    /** 0.2.4: 배달을 마친 뒤 누르는 `배달완료` 버튼. '완료' 하나만으로도 찾습니다. */
    COMPLETE("배달완료", ActionType.AUTO_TEXT, listOf("배달완료", "배달 완료", "전달완료", "전달 완료", "완료")),
    INFO_UP(
        "정보올리기",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.UP,
        swipeFromY = 0.86f,
        swipeToY = 0.36f
    ),
    INFO_DOWN(
        "정보내리기",
        ActionType.SWIPE,
        swipeDirection = SwipeDirection.DOWN,
        swipeFromY = 0.36f,
        swipeToY = 0.86f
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

    /** 스와이프 프리셋의 기본 시작·끝 좌표. 스와이프가 아니면 null */
    fun defaultSwipePoints(width: Float, height: Float): Pair<ScreenPoint, ScreenPoint>? {
        if (actionType != ActionType.SWIPE) return null
        val centerX = width / 2f
        val fromY = if (swipeFromY > 0f) height * swipeFromY else height * 0.86f
        val toY = if (swipeToY > 0f) height * swipeToY else height * 0.36f
        return ScreenPoint(centerX, fromY) to ScreenPoint(centerX, toY)
    }

    companion object {
        fun fromName(name: String?): DeliveryPreset? = entries.firstOrNull { it.name == name }

        fun labelOf(name: String?): String? = fromName(name)?.label

        /** 0.2.0까지 쓰던 스와이프 기본값(72% ↔ 30%)인지. 0.2.1에서 새 기본값으로 바꿀 때 씁니다. */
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
