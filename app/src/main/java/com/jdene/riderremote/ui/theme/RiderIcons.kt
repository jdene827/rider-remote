package com.jdene.riderremote.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * C안 하단 탭·보이스 카드에 쓰는 아이콘.
 * material-icons-core 에 없는 것들(세로 리모콘 보드·헤드셋·플로팅 버튼·최근 기록)만 벡터로 정의합니다.
 * (마이크는 이미 있는 `R.drawable.ic_voice_mic` 을 그대로 씁니다.)
 */
object RiderIcons {

    /**
     * 보드 탭·제목 타일 — 9번 앱 아이콘 왼쪽의 세로형 리모콘.
     * 둥근 모서리의 세로 직사각형 몸통 위에 십자 방향키(D-pad)와 동그란 버튼 2개를
     * even-odd 컷아웃으로 뚫은 단색 벡터입니다(원본 몸통 58x112px 비율을 24x24 뷰포트 세로에 맞춤).
     * 24dp 하단 탭과 17dp 제목 타일 양쪽에서 선명하도록 남는 살 두께를 균형 있게 잡았습니다.
     */
    val Dpad: ImageVector by lazy {
        ImageVector.Builder(
            name = "RiderDpad",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd
            ) {
                // 세로 리모콘 몸통 (둥근 사각형)
                moveTo(14.7f, 2f)
                curveTo(16.43f, 2f, 17.3f, 2.87f, 17.3f, 4.6f)
                lineTo(17.3f, 19.4f)
                curveTo(17.3f, 21.13f, 16.43f, 22f, 14.7f, 22f)
                lineTo(9.3f, 22f)
                curveTo(7.57f, 22f, 6.7f, 21.13f, 6.7f, 19.4f)
                lineTo(6.7f, 4.6f)
                curveTo(6.7f, 2.87f, 7.57f, 2f, 9.3f, 2f)
                close()
                // 십자 방향키(D-pad) 컷아웃
                moveTo(10.7f, 6.07f)
                curveTo(10.7f, 5.57f, 10.95f, 5.32f, 11.45f, 5.32f)
                lineTo(12.55f, 5.32f)
                curveTo(13.05f, 5.32f, 13.3f, 5.57f, 13.3f, 6.07f)
                lineTo(13.3f, 7.35f)
                curveTo(13.3f, 7.65f, 13.45f, 7.8f, 13.75f, 7.8f)
                lineTo(14.85f, 7.8f)
                curveTo(15.35f, 7.8f, 15.6f, 8.05f, 15.6f, 8.55f)
                lineTo(15.6f, 9.65f)
                curveTo(15.6f, 10.15f, 15.35f, 10.4f, 14.85f, 10.4f)
                lineTo(13.75f, 10.4f)
                curveTo(13.45f, 10.4f, 13.3f, 10.55f, 13.3f, 10.85f)
                lineTo(13.3f, 12.13f)
                curveTo(13.3f, 12.63f, 13.05f, 12.88f, 12.55f, 12.88f)
                lineTo(11.45f, 12.88f)
                curveTo(10.95f, 12.88f, 10.7f, 12.63f, 10.7f, 12.13f)
                lineTo(10.7f, 10.85f)
                curveTo(10.7f, 10.55f, 10.55f, 10.4f, 10.25f, 10.4f)
                lineTo(9.15f, 10.4f)
                curveTo(8.65f, 10.4f, 8.4f, 10.15f, 8.4f, 9.65f)
                lineTo(8.4f, 8.55f)
                curveTo(8.4f, 8.05f, 8.65f, 7.8f, 9.15f, 7.8f)
                lineTo(10.25f, 7.8f)
                curveTo(10.55f, 7.8f, 10.7f, 7.65f, 10.7f, 7.35f)
                close()
                // 아래 동그란 버튼 2개 컷아웃
                moveTo(8.51f, 16.49f)
                arcToRelative(1.3f, 1.3f, 0f, true, true, 2.6f, 0f)
                arcToRelative(1.3f, 1.3f, 0f, true, true, -2.6f, 0f)
                close()
                moveTo(12.89f, 16.49f)
                arcToRelative(1.3f, 1.3f, 0f, true, true, 2.6f, 0f)
                arcToRelative(1.3f, 1.3f, 0f, true, true, -2.6f, 0f)
                close()
            }
        }.build()
    }

    /** 헤드셋 마이크 — 헤드폰 모양 */
    val Headset: ImageVector by lazy {
        ImageVector.Builder(
            name = "RiderHeadset",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3f)
                curveToRelative(-4.97f, 0f, -9f, 4.03f, -9f, 9f)
                verticalLineToRelative(7f)
                curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
                horizontalLineToRelative(3f)
                verticalLineToRelative(-8f)
                horizontalLineTo(5f)
                verticalLineToRelative(-2f)
                curveToRelative(0f, -3.87f, 3.13f, -7f, 7f, -7f)
                reflectiveCurveToRelative(7f, 3.13f, 7f, 7f)
                verticalLineToRelative(2f)
                horizontalLineToRelative(-4f)
                verticalLineToRelative(8f)
                horizontalLineToRelative(3f)
                curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
                verticalLineToRelative(-7f)
                curveToRelative(0f, -4.97f, -4.03f, -9f, -9f, -9f)
                close()
            }
        }.build()
    }

    /** 플로팅 버튼 — 둥근 링 + 가운데 점 */
    val FloatingDot: ImageVector by lazy {
        ImageVector.Builder(
            name = "RiderFloatingDot",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f
            ) {
                moveTo(12f, 3f)
                arcToRelative(9f, 9f, 0f, false, true, 0f, 18f)
                arcToRelative(9f, 9f, 0f, false, true, 0f, -18f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 8.5f)
                arcToRelative(3.5f, 3.5f, 0f, false, true, 0f, 7f)
                arcToRelative(3.5f, 3.5f, 0f, false, true, 0f, -7f)
                close()
            }
        }.build()
    }

    /** 최근 기록 — 시계 */
    val History: ImageVector by lazy {
        ImageVector.Builder(
            name = "RiderHistory",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 3f)
                arcToRelative(9f, 9f, 0f, false, true, 0f, 18f)
                arcToRelative(9f, 9f, 0f, false, true, 0f, -18f)
                close()
                moveTo(12f, 7.5f)
                verticalLineTo(12f)
                lineTo(15.5f, 14f)
            }
        }.build()
    }
}
