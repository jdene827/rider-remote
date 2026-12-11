package com.jdene.riderremote.data

data class LaunchApp(val label: String, val packageName: String)

object LaunchApps {
    val TMAP = LaunchApp("T map", "com.skt.tmap.ku")
    val KAKAO_NAVI = LaunchApp("Kakao Navi", "com.locnall.KimGiSa")
    val NAVER_MAP = LaunchApp("Naver Map", "com.nhn.android.nmap")

    val quick: List<LaunchApp> = listOf(TMAP, KAKAO_NAVI, NAVER_MAP)

    val allPackageNames: List<String> = quick.map { it.packageName }

    fun labelOf(packageName: String?): String? =
        quick.firstOrNull { it.packageName == packageName }?.label
}
