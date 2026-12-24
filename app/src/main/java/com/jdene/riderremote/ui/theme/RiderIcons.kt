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
 * material-icons-core 에 없는 것들(십자 방향키 보드·헤드셋·플로팅 버튼·최근 기록)만 벡터로 정의합니다.
 * (마이크는 이미 있는 `R.drawable.ic_voice_mic` 을 그대로 씁니다.)
 */
object RiderIcons {

    /**
     * 보드 탭·제목 타일 — 십자 방향키(D-pad) 리모콘 + 중앙 확인 점.
     * 둥근 십자 패드 본체에 위·아래·왼쪽·오른쪽 화살표 촉과 중앙 링 홈을 even-odd 로 뚫고,
     * 가운데 확인 점은 별도 패스로 채웁니다. 24dp 탭과 17dp 제목 타일 양쪽에서 선명하도록
     * 24x24 뷰포트 전체를 꽉 채우는 단색 패스로 그립니다.
     */
    val Dpad: ImageVector by lazy {
        ImageVector.Builder(
            name = "RiderDpad",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // 십자 패드 본체 (+ 4방향 화살표 촉, 중앙 링 홈 — even-odd 로 뚫음)
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd
            ) {
                // 십자 패드 외곽 (모서리 둥글림 포함)
                moveTo(8.3f, 4.95f)
                curveTo(8.3f, 3.75f, 8.9f, 3.15f, 10.1f, 3.15f)
                lineTo(13.9f, 3.15f)
                curveTo(15.1f, 3.15f, 15.7f, 3.75f, 15.7f, 4.95f)
                lineTo(15.7f, 6.5f)
                curveTo(15.7f, 7.7f, 16.3f, 8.3f, 17.5f, 8.3f)
                lineTo(19.05f, 8.3f)
                curveTo(20.25f, 8.3f, 20.85f, 8.9f, 20.85f, 10.1f)
                lineTo(20.85f, 13.9f)
                curveTo(20.85f, 15.1f, 20.25f, 15.7f, 19.05f, 15.7f)
                lineTo(17.5f, 15.7f)
                curveTo(16.3f, 15.7f, 15.7f, 16.3f, 15.7f, 17.5f)
                lineTo(15.7f, 19.05f)
                curveTo(15.7f, 20.25f, 15.1f, 20.85f, 13.9f, 20.85f)
                lineTo(10.1f, 20.85f)
                curveTo(8.9f, 20.85f, 8.3f, 20.25f, 8.3f, 19.05f)
                lineTo(8.3f, 17.5f)
                curveTo(8.3f, 16.3f, 7.7f, 15.7f, 6.5f, 15.7f)
                lineTo(4.95f, 15.7f)
                curveTo(3.75f, 15.7f, 3.15f, 15.1f, 3.15f, 13.9f)
                lineTo(3.15f, 10.1f)
                curveTo(3.15f, 8.9f, 3.75f, 8.3f, 4.95f, 8.3f)
                lineTo(6.5f, 8.3f)
                curveTo(7.7f, 8.3f, 8.3f, 7.7f, 8.3f, 6.5f)
                close()
                // 위 화살표 촉
                moveTo(12.31f, 4.13f)
                curveTo(12.1f, 3.88f, 11.9f, 3.88f, 11.69f, 4.13f)
                lineTo(9.93f, 6.3f)
                curveTo(9.58f, 6.73f, 9.68f, 6.95f, 10.24f, 6.95f)
                lineTo(13.76f, 6.95f)
                curveTo(14.32f, 6.95f, 14.42f, 6.73f, 14.07f, 6.3f)
                close()
                // 아래 화살표 촉
                moveTo(12.31f, 19.87f)
                curveTo(12.1f, 20.12f, 11.9f, 20.12f, 11.69f, 19.87f)
                lineTo(9.93f, 17.7f)
                curveTo(9.58f, 17.27f, 9.68f, 17.05f, 10.24f, 17.05f)
                lineTo(13.76f, 17.05f)
                curveTo(14.32f, 17.05f, 14.42f, 17.27f, 14.07f, 17.7f)
                close()
                // 왼쪽 화살표 촉
                moveTo(4.13f, 12.31f)
                curveTo(3.88f, 12.1f, 3.88f, 11.9f, 4.13f, 11.69f)
                lineTo(6.3f, 9.93f)
                curveTo(6.73f, 9.58f, 6.95f, 9.68f, 6.95f, 10.24f)
                lineTo(6.95f, 13.76f)
                curveTo(6.95f, 14.32f, 6.73f, 14.42f, 6.3f, 14.07f)
                close()
                // 오른쪽 화살표 촉
                moveTo(19.87f, 12.31f)
                curveTo(20.12f, 12.1f, 20.12f, 11.9f, 19.87f, 11.69f)
                lineTo(17.7f, 9.93f)
                curveTo(17.27f, 9.58f, 17.05f, 9.68f, 17.05f, 10.24f)
                lineTo(17.05f, 13.76f)
                curveTo(17.05f, 14.32f, 17.27f, 14.42f, 17.7f, 14.07f)
                close()
                // 중앙 링 홈 (확인 점 주위 여백)
                moveTo(12f, 8.75f)
                arcToRelative(3.25f, 3.25f, 0f, true, true, 0f, 6.5f)
                arcToRelative(3.25f, 3.25f, 0f, true, true, 0f, -6.5f)
                close()
            }
            // 중앙 확인 점
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 10.45f)
                arcToRelative(1.55f, 1.55f, 0f, true, true, 0f, 3.1f)
                arcToRelative(1.55f, 1.55f, 0f, true, true, 0f, -3.1f)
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
