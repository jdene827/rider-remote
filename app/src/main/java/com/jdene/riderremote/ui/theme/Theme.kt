package com.jdene.riderremote.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * C안 디자인 — 딥 네이비 + 바이올렛 그라데이션(2026-12-25 UI 리뉴얼).
 *  - 배경: 딥 네이비 `#0B1026` · 카드/서피스 `#141B38` · `#1B2447` · 얇은 테두리 `#2A3563`
 *  - 주 포인트: 바이올렛 `#6D5CFF`
 *  - 활성/ON/강조: 민트 `#3AEEB0` (활성 탭 · 보이스 ON · 🎙 배지 · 글로우 링)
 *  - 본문 텍스트: 소프트 화이트 `#F2F4FF`, 보조 텍스트 `#9BA4C7`
 *  - 형태: 큰 둥근 카드(18~20dp), 넉넉한 패딩, 한 손 조작 큰 버튼(48~52dp), 높은 대비
 *
 * `RiderPalette` 의 기존 프로퍼티 이름(`Mint`·`Cyan` 등)은 다른 화면이 참조하므로 그대로 두고
 * 값만 C안 색으로 맞춥니다. (`Cyan` 은 C안 주 포인트인 바이올렛 계열로 대체)
 */
object RiderPalette {
    /** C안 주 포인트 — 바이올렛 */
    val Violet = Color(0xFF6D5CFF)
    val VioletSoft = Color(0xFF9A8DFF)

    /** C안 활성/ON/강조 포인트 — 민트 (기존 이름 유지) */
    val Mint = Color(0xFF3AEEB0)
    /** 기존 이름 호환 — C안 주 포인트(바이올렛) 계열 */
    val Cyan = Color(0xFF6D5CFF)
    val MintSoft = Color(0xFF8AF7D4)

    val NightBackground = Color(0xFF0B1026)
    val NightSurface = Color(0xFF141B38)
    val NightBorder = Color(0xFF2A3563)
    val NightSurfaceHigh = Color(0xFF1B2447)

    /** C안 본문 텍스트 / 보조 텍스트 */
    val SoftWhite = Color(0xFFF2F4FF)
    val MutedText = Color(0xFF9BA4C7)

    val Baemin = Color(0xFF3AEEB0)
    val Coupang = Color(0xFFE5322B)
    val AllApps = Color(0xFF6D5CFF)

    fun accentFor(packageName: String?): Color = when (packageName) {
        "com.woowahan.bros" -> Baemin
        "com.coupang.mobile.eats.courier" -> Coupang
        else -> AllApps
    }
}

private val DarkColors = darkColorScheme(
    // 주 포인트 바이올렛(#6D5CFF) 계열 유지, 어두운 배경 위 글자·테두리 대비를 위해 한 단계 밝힘
    primary = Color(0xFF7A6BFF),
    onPrimary = RiderPalette.SoftWhite,
    primaryContainer = Color(0xFF2B2566),
    onPrimaryContainer = Color(0xFFDCD7FF),
    secondary = RiderPalette.Mint,
    onSecondary = Color(0xFF06231B),
    secondaryContainer = Color(0xFF153C34),
    onSecondaryContainer = RiderPalette.Mint,
    tertiary = RiderPalette.MintSoft,
    onTertiary = Color(0xFF06231B),
    background = RiderPalette.NightBackground,
    onBackground = RiderPalette.SoftWhite,
    surface = RiderPalette.NightSurface,
    onSurface = RiderPalette.SoftWhite,
    surfaceVariant = RiderPalette.NightSurfaceHigh,
    onSurfaceVariant = RiderPalette.MutedText,
    surfaceTint = RiderPalette.Violet,
    outline = RiderPalette.NightBorder,
    outlineVariant = RiderPalette.NightBorder,
    error = Color(0xFFFF6B7A),
    onError = Color(0xFF2B0B0B),
    errorContainer = Color(0xFF3A171A),
    onErrorContainer = Color(0xFFFFD9D9),
    inverseSurface = Color(0xFFE7ECF3),
    inverseOnSurface = RiderPalette.NightBackground,
    inversePrimary = RiderPalette.Mint,
    // M3 기본 표면 계열도 딥 네이비로 맞춥니다(다이얼로그·시트 배경).
    surfaceDim = Color(0xFF090D1F),
    surfaceBright = RiderPalette.NightSurfaceHigh,
    surfaceContainerLowest = RiderPalette.NightBackground,
    surfaceContainerLow = Color(0xFF101733),
    surfaceContainer = RiderPalette.NightSurface,
    surfaceContainerHigh = RiderPalette.NightSurfaceHigh,
    surfaceContainerHighest = Color(0xFF222C56)
)

/**
 * 밝은 모드용 대체 팔레트. C안은 딥 네이비 고정이 기본이지만, 혹시 밝은 테마로 그려져도
 * 같은 색 계열(바이올렛·민트)에서 벗어나지 않게 맞춰 둡니다.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF5949E8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE1DEFF),
    onPrimaryContainer = Color(0xFF1A1250),
    secondary = Color(0xFF0E8E6B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDF7E8),
    onSecondaryContainer = Color(0xFF052E23),
    tertiary = Color(0xFF0E8E6B),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F5FF),
    onBackground = Color(0xFF12142B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF12142B),
    surfaceVariant = Color(0xFFE8E9F7),
    onSurfaceVariant = Color(0xFF4F5677),
    surfaceTint = Color(0xFF5949E8),
    outline = Color(0xFFC5CAE6),
    outlineVariant = Color(0xFFC5CAE6),
    error = Color(0xFFD64545),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE4E4),
    onErrorContainer = Color(0xFF4A1010),
    inverseSurface = Color(0xFF141B38),
    inverseOnSurface = Color(0xFFF2F4FF),
    inversePrimary = RiderPalette.Mint
)

private val RiderShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * C안 테마. 딥 네이비가 기본값이라 시스템 설정과 무관하게 항상 C안 다크 톤으로 그립니다.
 */
@Composable
fun RiderTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = RiderShapes,
        content = content
    )
}
