package com.jdene.riderremote.data

import java.util.Locale

data class VisualStyle(
    val durationMs: Int = DEFAULT_DURATION_MS,
    val colorArgb: Int = DEFAULT_COLOR_ARGB,
    val alphaPercent: Int = DEFAULT_ALPHA_PERCENT
) {

    val clampedDurationMs: Int
        get() = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)

    val clampedAlphaPercent: Int
        get() = alphaPercent.coerceIn(MIN_ALPHA_PERCENT, MAX_ALPHA_PERCENT)

    val alphaScale: Float
        get() = clampedAlphaPercent / 100f

    val clamped: VisualStyle
        get() = copy(
            durationMs = clampedDurationMs,
            alphaPercent = clampedAlphaPercent
        )

    val summary: String
        get() = "${durationNumber(clampedDurationMs)} · ${clampedAlphaPercent}% alpha"

    companion object {
        const val MIN_DURATION_MS = 200
        const val MAX_DURATION_MS = 1500
        const val DURATION_STEP_MS = 100
        const val DEFAULT_DURATION_MS = 500

        const val MIN_ALPHA_PERCENT = 20
        const val MAX_ALPHA_PERCENT = 100
        const val DEFAULT_ALPHA_PERCENT = 85

        val DEFAULT_COLOR_ARGB: Int = 0xFF2AC1BC.toInt()

        val palette: List<VisualColor> = listOf(
            VisualColor("Mint", 0xFF2AC1BC.toInt()),
            VisualColor("Sky", 0xFF38BDF8.toInt()),
            VisualColor("Green", 0xFF4ADE80.toInt()),
            VisualColor("Yellow", 0xFFFACC15.toInt()),
            VisualColor("Orange", 0xFFFB923C.toInt()),
            VisualColor("Red", 0xFFF43F5E.toInt()),
            VisualColor("White", 0xFFF8FAFC.toInt())
        )

        fun hexText(argb: Int): String = String.format(Locale.US, "#%06X", argb and 0xFFFFFF)

        fun durationNumber(ms: Int): String =
            String.format(Locale.US, "%.1f", ms.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS) / 1000f)

        @Deprecated("Use durationNumber instead", ReplaceWith("durationNumber(ms)"))
        fun durationText(ms: Int): String = durationNumber(ms)
    }
}

data class VisualColor(val label: String, val argb: Int)