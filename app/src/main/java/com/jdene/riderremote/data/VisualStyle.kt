package com.jdene.riderremote.data

import java.util.Locale

/**
 * 0.2.7: 매크로 실행 시각화의 **모양** 설정.
 *
 * 0.2.6까지는 표시 시간 0.5초·민트색·불투명도가 코드에 박혀 있었습니다.
 * 이제 홈 화면 `꾸미기`에서 세 가지를 바꿀 수 있고, 값은 [MacroStore]에 저장됩니다.
 *
 *  - [durationMs]   : 화면에 보이는 시간 (0.2초 ~ 1.5초, 0.1초 단위)
 *  - [colorArgb]    : 탭 리플·스와이프 선·배지 테두리 색 (ARGB)
 *  - [alphaPercent] : 전체 투명도 (20% ~ 100%, 100% = 가장 진함)
 *
 * 범위를 벗어난 값이 저장돼 있어도 [clamped]를 거쳐 항상 안전한 값으로 씁니다.
 */
data class VisualStyle(
    val durationMs: Int = DEFAULT_DURATION_MS,
    val colorArgb: Int = DEFAULT_COLOR_ARGB,
    val alphaPercent: Int = DEFAULT_ALPHA_PERCENT
) {

    /** 실제로 그릴 때 쓰는 표시 시간(ms). 범위를 벗어나면 잘라 냅니다. */
    val clampedDurationMs: Int
        get() = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)

    /** 실제로 그릴 때 쓰는 투명도(%) */
    val clampedAlphaPercent: Int
        get() = alphaPercent.coerceIn(MIN_ALPHA_PERCENT, MAX_ALPHA_PERCENT)

    /** 페인트 알파에 곱할 배율 (20% → 0.2f, 100% → 1f) */
    val alphaScale: Float
        get() = clampedAlphaPercent / 100f

    /** 범위를 맞춘 값으로 새 인스턴스를 만듭니다. */
    val clamped: VisualStyle
        get() = copy(
            durationMs = clampedDurationMs,
            alphaPercent = clampedAlphaPercent
        )

    /** 홈 화면·다이얼로그에 보여 줄 요약 (예: `0.5초 · 투명도 85%`) */
    val summary: String
        get() = "${durationText(clampedDurationMs)} · 투명도 ${clampedAlphaPercent}%"

    companion object {
        const val MIN_DURATION_MS = 200
        const val MAX_DURATION_MS = 1500
        const val DURATION_STEP_MS = 100
        const val DEFAULT_DURATION_MS = 500

        const val MIN_ALPHA_PERCENT = 20
        const val MAX_ALPHA_PERCENT = 100
        const val DEFAULT_ALPHA_PERCENT = 85

        /** 기본 민트 `#2AC1BC` */
        val DEFAULT_COLOR_ARGB: Int = 0xFF2AC1BC.toInt()

        /** 다이얼로그 색상 팔레트. 이름은 화면 읽어 주기·툴팁용입니다. */
        val palette: List<VisualColor> = listOf(
            VisualColor("민트", 0xFF2AC1BC.toInt()),
            VisualColor("하늘", 0xFF38BDF8.toInt()),
            VisualColor("연두", 0xFF4ADE80.toInt()),
            VisualColor("노랑", 0xFFFACC15.toInt()),
            VisualColor("주황", 0xFFFB923C.toInt()),
            VisualColor("빨강", 0xFFF43F5E.toInt()),
            VisualColor("흰색", 0xFFF8FAFC.toInt())
        )

        /** `#RRGGBB` 형태로 보여 줄 때 씁니다. */
        fun hexText(argb: Int): String = String.format(Locale.US, "#%06X", argb and 0xFFFFFF)

        /** `0.5초` 처럼 소수 한 자리로 표시 */
        fun durationText(ms: Int): String =
            String.format(Locale.US, "%.1f초", ms.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS) / 1000f)
    }
}

/** 시각화 색상 한 칸 (이름 + ARGB) */
data class VisualColor(val label: String, val argb: Int)
