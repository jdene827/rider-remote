package com.jdene.riderremote.data

/** 스와이프 방향 (배달앱 화면에서 정보 영역을 올리거나 내릴 때) */
enum class SwipeDirection { UP, DOWN }

/**
 * 배달 현장에서 손이 많이 가는 동작 6가지.
 * 매크로 편집 화면 위쪽 프리셋 칩을 누르면 동작 종류·찾는 글자·스와이프 방향이 한 번에 채워집니다.
 */
enum class DeliveryPreset(
    val label: String,
    val actionType: ActionType,
    val keywords: List<String> = emptyList(),
    val swipeDirection: SwipeDirection? = null
) {
    ACCEPT("수락", ActionType.AUTO_TEXT, listOf("수락", "모두수락", "모두 수락", "배차수락")),
    REJECT("거절", ActionType.AUTO_TEXT, listOf("거절", "모두거절", "모두 거절")),
    TAKE_ORDER("배차받기", ActionType.AUTO_TEXT, listOf("배차받기", "배차 받기", "배차")),
    INFO_UP("정보올리기", ActionType.SWIPE, swipeDirection = SwipeDirection.UP),
    INFO_DOWN("정보내리기", ActionType.SWIPE, swipeDirection = SwipeDirection.DOWN),
    PREV_DELIVERY("이전배달확인", ActionType.AUTO_TEXT, listOf("이전배달", "이전 배달", "배달내역", "완료"));

    companion object {
        fun fromName(name: String?): DeliveryPreset? = entries.firstOrNull { it.name == name }

        fun labelOf(name: String?): String? = fromName(name)?.label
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
