package com.jdene.riderremote.data

/**
 * 1.2.4: 앱 칩(탭) 색 팔레트.
 *
 * 앱마다 색을 정해 두면 보드에서 그 앱 전용 매크로가 어느 앱 것인지 한눈에 보입니다.
 * 색은 ARGB 정수로 저장하고(`MacroGroup.colorArgb`), 화면에서만 Compose `Color` 로 바꿉니다.
 * 여기서는 Compose 를 쓰지 않습니다(저장소·서비스에서도 읽습니다).
 */
object GroupColors {

    /** 앱 칩에 고를 수 있는 색 (다크 배경에서도 구분되는 톤) */
    val palette: List<Int> = listOf(
        0xFF00F0FF.toInt(), // 시안
        0xFFFF9F43.toInt(), // 오렌지
        0xFF6EE7B7.toInt(), // 민트 그린
        0xFFA78BFA.toInt(), // 바이올렛
        0xFFF472B6.toInt(), // 핑크
        0xFFFFD166.toInt(), // 옐로
        0xFF4ADE80.toInt(), // 그린
        0xFF60A5FA.toInt(), // 블루
        0xFFF87171.toInt(), // 레드
        0xFF94A3B8.toInt() // 슬레이트
    )

    /** 아직 쓰지 않은 색을 하나 골라 줍니다(모두 쓰고 있으면 순서대로 돌려 씁니다). */
    fun nextArgb(used: List<Int?>): Int {
        val cleaned = used.filterNotNull().toSet()
        return palette.firstOrNull { it !in cleaned }
            ?: palette[cleaned.size % palette.size]
    }

    /** 기본(미지정) 색 — 앱 색을 정하지 않은 칩 */
    fun defaultArgb(): Int = palette.first()
}
