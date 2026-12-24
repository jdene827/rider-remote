package com.jdene.riderremote.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * C안 공용 부품 — 민트 ON 스위치, 바이올렛 입력칸, 강조 아이콘 타일.
 */

/** C안 스위치 — 켜짐은 민트 트랙 + 딥 네이비 썸, 꺼짐은 딥 네이비 서피스. */
@Composable
fun RiderSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = RiderPalette.NightBackground,
            checkedTrackColor = RiderPalette.Mint,
            checkedBorderColor = RiderPalette.Mint,
            checkedIconColor = RiderPalette.NightBackground,
            uncheckedThumbColor = RiderPalette.MutedText,
            uncheckedTrackColor = RiderPalette.NightSurfaceHigh,
            uncheckedBorderColor = RiderPalette.NightBorder,
            uncheckedIconColor = RiderPalette.NightSurfaceHigh
        )
    )
}

/** C안 입력칸 색 — 포커스 시 민트 테두리, 기본은 딥 네이비 서피스 + 얇은 테두리. */
@Composable
fun riderTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = RiderPalette.SoftWhite,
    unfocusedTextColor = RiderPalette.SoftWhite,
    disabledTextColor = RiderPalette.MutedText.copy(alpha = 0.5f),
    focusedContainerColor = RiderPalette.NightSurfaceHigh,
    unfocusedContainerColor = RiderPalette.NightSurfaceHigh,
    disabledContainerColor = RiderPalette.NightSurfaceHigh,
    cursorColor = RiderPalette.Mint,
    focusedBorderColor = RiderPalette.Mint,
    unfocusedBorderColor = RiderPalette.NightBorder,
    disabledBorderColor = RiderPalette.NightBorder.copy(alpha = 0.5f),
    focusedLabelColor = RiderPalette.Mint,
    unfocusedLabelColor = RiderPalette.MutedText,
    focusedPlaceholderColor = RiderPalette.MutedText.copy(alpha = 0.75f),
    unfocusedPlaceholderColor = RiderPalette.MutedText.copy(alpha = 0.75f),
    focusedLeadingIconColor = RiderPalette.Mint,
    unfocusedLeadingIconColor = RiderPalette.MutedText
)

/** 바이올렛 그라데이션 타일 — 화면 제목 옆 아이콘 상자(예: 보드·보이스·설정 제목). */
@Composable
fun RiderAccentTile(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    corner: Dp = 10.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.linearGradient(
                    listOf(RiderPalette.Violet, Color(0xFF8F7BFF))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * 1.2.16: 원본 비트맵 아이콘용 제목 타일 — 딥 네이비 그라데이션 + 바이올렛 1dp 테두리.
 * 9번 앱 아이콘 왼쪽의 연보라 리모콘(`ic_board_remote_v9`)을 **원래 색 그대로** 올리기 때문에
 * 밝은 바이올렛 그라데이션 타일 위에서는 연보라 몸통·테두리가 묻힙니다. 어두운 타일 위에
 * 올려 몸통·십자 방향키·동그란 버튼·보라 테두리·글로우가 또렷하게 보이도록 받칩니다.
 */
@Composable
fun RiderRemoteTitleTile(
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    corner: Dp = 9.dp,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A1445), Color(0xFF2B2170))
                )
            )
            .border(1.dp, RiderPalette.Violet, shape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** C안 카드 테두리색 — 얇은 바이올렛-네이비 라인. */
val RiderCardBorder: Color
    @Composable get() = MaterialTheme.colorScheme.outlineVariant
