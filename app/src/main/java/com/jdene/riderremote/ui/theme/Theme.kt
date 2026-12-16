package com.jdene.riderremote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 1.2.0 디자인: `바로(Baro)` 앱과 같은 벤토 그리드 다크 톤.
 *  - 다크: 배경 #090D16, 카드 #131B2E, 올라온 면 #1E293B, 테두리 #334155,
 *    포인트 시안 #00F0FF · 블루 #0A84FF · 스카이 #38BDF8, 본문 흰색 / 보조 #94A3B8
 *  - 라이트: 같은 색 계열을 밝게 올려 낮에도 같은 인상이 나게 했습니다.
 *  - `RiderPalette` 의 프로퍼티 이름(`Mint`·`Cyan` 등)은 다른 화면이 참조하므로 그대로 둡니다.
 */
object RiderPalette {
    val Mint = Color(0xFF00F0FF)
    val Cyan = Color(0xFF38BDF8)
    val MintSoft = Color(0xFF7DF9FF)

    val NightBackground = Color(0xFF090D16)
    val NightSurface = Color(0xFF131B2E)
    val NightBorder = Color(0xFF334155)
    val NightSurfaceHigh = Color(0xFF1E293B)

    val Baemin = Color(0xFF00F0FF)
    val Coupang = Color(0xFFE5322B)
    val AllApps = Color(0xFF0A84FF)

    fun accentFor(packageName: String?): Color = when (packageName) {
        "com.woowahan.bros" -> Baemin
        "com.coupang.mobile.eats.courier" -> Coupang
        else -> AllApps
    }
}

private val DarkColors = darkColorScheme(
    primary = RiderPalette.Mint,
    onPrimary = Color(0xFF04121A),
    primaryContainer = Color(0xFF0B2A33),
    onPrimaryContainer = RiderPalette.MintSoft,
    secondary = Color(0xFF0A84FF),
    onSecondary = Color(0xFF04202D),
    secondaryContainer = Color(0xFF0E2544),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF04202D),
    background = RiderPalette.NightBackground,
    onBackground = Color(0xFFFFFFFF),
    surface = RiderPalette.NightSurface,
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = RiderPalette.NightSurfaceHigh,
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceTint = RiderPalette.Mint,
    outline = RiderPalette.NightBorder,
    outlineVariant = RiderPalette.NightBorder,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0B0B),
    errorContainer = Color(0xFF3A171A),
    onErrorContainer = Color(0xFFFFD9D9),
    inverseSurface = Color(0xFFE7ECF3),
    inverseOnSurface = Color(0xFF090D16),
    inversePrimary = Color(0xFF0A84FF)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF007A87),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3F5F1),
    onPrimaryContainer = Color(0xFF002026),
    secondary = Color(0xFF0A6FD1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEEFB),
    onSecondaryContainer = Color(0xFF052A3F),
    tertiary = Color(0xFF0369A1),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F7FC),
    onBackground = Color(0xFF090D16),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF090D16),
    surfaceVariant = Color(0xFFE7EDF7),
    onSurfaceVariant = Color(0xFF4A5A72),
    surfaceTint = Color(0xFF007A87),
    outline = Color(0xFFC9D6E6),
    outlineVariant = Color(0xFFC9D6E6),
    error = Color(0xFFD64545),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE4E4),
    onErrorContainer = Color(0xFF4A1010),
    inverseSurface = Color(0xFF131B2E),
    inverseOnSurface = Color(0xFFF4F7FC),
    inversePrimary = RiderPalette.Mint
)

private val RiderShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun RiderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = RiderShapes,
        content = content
    )
}