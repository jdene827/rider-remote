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
 * 0.2.4 디자인: 야간 배달에 눈이 편한 딥 차콜·네이비 서피스 + 민트·시안 포인트.
 *  - 다크: 배경 #11161E, 카드 #1A222E, 테두리 #273244, 포인트 #2AC1BC / #38BDF8
 *  - 라이트: 같은 색 계열을 밝게 올려 낮에도 같은 인상이 나게 했습니다.
 */
object RiderPalette {
    val Mint = Color(0xFF2AC1BC)
    val Cyan = Color(0xFF38BDF8)
    val MintSoft = Color(0xFF8FF5E2)

    val NightBackground = Color(0xFF11161E)
    val NightSurface = Color(0xFF1A222E)
    val NightBorder = Color(0xFF273244)
    val NightSurfaceHigh = Color(0xFF212C3A)

    val Baemin = Color(0xFF2AC1BC)
    val Coupang = Color(0xFFE5322B)
    val AllApps = Color(0xFF6366F1)

    fun accentFor(packageName: String?): Color = when (packageName) {
        "com.woowahan.bros" -> Baemin
        "com.coupang.mobile.eats.courier" -> Coupang
        else -> AllApps
    }
}

private val DarkColors = darkColorScheme(
    primary = RiderPalette.Mint,
    onPrimary = Color(0xFF04201F),
    primaryContainer = Color(0xFF12383A),
    onPrimaryContainer = RiderPalette.MintSoft,
    secondary = RiderPalette.Cyan,
    onSecondary = Color(0xFF04202D),
    secondaryContainer = Color(0xFF12293A),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFFA5B4FC),
    onTertiary = Color(0xFF10163A),
    background = RiderPalette.NightBackground,
    onBackground = Color(0xFFE7ECF3),
    surface = RiderPalette.NightSurface,
    onSurface = Color(0xFFE7ECF3),
    surfaceVariant = RiderPalette.NightSurfaceHigh,
    onSurfaceVariant = Color(0xFFA9B7C9),
    surfaceTint = RiderPalette.Mint,
    outline = RiderPalette.NightBorder,
    outlineVariant = RiderPalette.NightBorder,
    error = Color(0xFFFF7A7A),
    onError = Color(0xFF2B0B0B),
    errorContainer = Color(0xFF3A171A),
    onErrorContainer = Color(0xFFFFD9D9),
    inverseSurface = Color(0xFFE7ECF3),
    inverseOnSurface = Color(0xFF11161E),
    inversePrimary = Color(0xFF0E8F8C)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0E8F8C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3F5F1),
    onPrimaryContainer = Color(0xFF06302F),
    secondary = Color(0xFF0369A1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEEFB),
    onSecondaryContainer = Color(0xFF052A3F),
    tertiary = Color(0xFF4F46E5),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F9FC),
    onBackground = Color(0xFF131A22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF131A22),
    surfaceVariant = Color(0xFFEDF2F8),
    onSurfaceVariant = Color(0xFF54637A),
    surfaceTint = Color(0xFF0E8F8C),
    outline = Color(0xFFD3DEEA),
    outlineVariant = Color(0xFFDFE7F1),
    error = Color(0xFFD64545),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE4E4),
    onErrorContainer = Color(0xFF4A1010),
    inverseSurface = Color(0xFF1A222E),
    inverseOnSurface = Color(0xFFF1F5F9),
    inversePrimary = RiderPalette.Mint
)

/** 버튼·카드 모서리를 조금 더 둥글게 (카드 16dp, 버튼 14dp) */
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
