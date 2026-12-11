package com.jdene.riderremote.data

/** '앱 켜기' 매크로가 실행할 앱과 설치 패키지 이름 */
data class LaunchApp(val label: String, val packageName: String)

/**
 * '앱 켜기' 동작에서 빠른 칩으로 보여 주는 앱 목록.
 *
 * 배달 중에 리모콘 버튼 한 번으로 바로 띄우고 싶은 앱들입니다.
 * 목록에 없는 앱은 [com.jdene.riderremote.ui.AppPickerDialog]로 직접 고를 수 있습니다.
 */
object LaunchApps {
    /** 배민커넥트 (WoowaBrothers) */
    val BAEMIN = LaunchApp("배민커넥트", "com.woowahan.bros")

    /** 쿠팡이츠 배달 파트너 (Coupang Corp.) */
    val COUPANG = LaunchApp("쿠팡이츠", "com.coupang.mobile.eats.courier")

    /** 티맵 (SK Telecom) */
    val TMAP = LaunchApp("티맵", "com.skt.tmap.ku")

    /** 카카오내비 (Kakao Mobility) */
    val KAKAO_NAVI = LaunchApp("카카오내비", "com.locnall.KimGiSa")

    /** 네이버 지도 (NAVER) */
    val NAVER_MAP = LaunchApp("네이버 지도", "com.nhn.android.nmap")

    val quick: List<LaunchApp> = listOf(BAEMIN, COUPANG, TMAP, KAKAO_NAVI, NAVER_MAP)

    /** 매니페스트 <queries>에 함께 적어 두는 패키지 (Android 11+ 앱 조회 제한 대비) */
    val allPackageNames: List<String> = quick.map { it.packageName }

    fun labelOf(packageName: String?): String? =
        quick.firstOrNull { it.packageName == packageName }?.label
}
