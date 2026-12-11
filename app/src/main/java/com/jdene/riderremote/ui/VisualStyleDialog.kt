package com.jdene.riderremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.VisualColor
import com.jdene.riderremote.data.VisualStyle
import kotlin.math.roundToInt

/**
 * 0.2.7: 매크로 실행 시각화(탭 리플·스와이프 선·배지)의 모양을 고르는 다이얼로그.
 *
 *  - 표시 시간: 0.2초 ~ 1.5초 (0.1초 단위)
 *  - 색상: 민트·하늘·연두·노랑·주황·빨강·흰색 7가지
 *  - 투명도: 20% ~ 100% (5% 단위)
 *  - 미리보기: 다이얼로그 안 미리보기 + `화면에서 테스트`(오버레이 권한이 있으면 실제 화면 중앙에 한 번 띄움)
 *
 * 고른 값은 [onSave]로 한 번에 저장하고, 저장 전에도 [onTest]로 실제 화면에서 확인할 수 있습니다.
 */
@Composable
fun VisualStyleDialog(
    initial: VisualStyle,
    overlayAllowed: Boolean,
    onSave: (VisualStyle) -> Unit,
    onTest: (VisualStyle) -> Unit,
    onOpenOverlay: () -> Unit,
    onDismiss: () -> Unit
) {
    val start = remember(initial) { initial.clamped }
    var durationMs by remember(start) { mutableStateOf(start.durationMs.toFloat()) }
    var alphaPercent by remember(start) { mutableStateOf(start.alphaPercent.toFloat()) }
    var colorArgb by remember(start) { mutableStateOf(start.colorArgb) }

    val style = VisualStyle(
        durationMs = durationMs.roundToInt(),
        colorArgb = colorArgb,
        alphaPercent = alphaPercent.roundToInt()
    ).clamped

    val colorName = visualColorLabel(style.colorArgb) ?: VisualStyle.hexText(style.colorArgb)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.visual_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.visual_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                VisualPreview(style = style)

                // ── 표시 시간 ────────────────────────────────────────────────
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.visual_duration_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.visual_duration_value, style.durationMs / 1000f),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = style.durationMs.toFloat(),
                        onValueChange = { raw ->
                            // 0.1초 단위로 딱 떨어지게 맞춥니다.
                            val snapped = (raw / VisualStyle.DURATION_STEP_MS).roundToInt() *
                                VisualStyle.DURATION_STEP_MS
                            durationMs = snapped.toFloat()
                        },
                        valueRange = VisualStyle.MIN_DURATION_MS.toFloat()..VisualStyle.MAX_DURATION_MS.toFloat(),
                        steps = (VisualStyle.MAX_DURATION_MS - VisualStyle.MIN_DURATION_MS) /
                            VisualStyle.DURATION_STEP_MS - 1
                    )
                    Row {
                        Text(
                            text = stringResource(R.string.visual_duration_min),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.visual_duration_max),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // ── 색상 ────────────────────────────────────────────────────
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.visual_color_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = colorName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VisualStyle.palette.forEach { chip ->
                            ColorChip(
                                chip = chip,
                                selected = chip.argb == style.colorArgb,
                                onClick = { colorArgb = chip.argb }
                            )
                        }
                    }
                }

                // ── 투명도 ──────────────────────────────────────────────────
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.visual_alpha_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${style.alphaPercent}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = style.alphaPercent.toFloat(),
                        onValueChange = { raw ->
                            val snapped = (raw / 5f).roundToInt() * 5
                            alphaPercent = snapped.toFloat()
                        },
                        valueRange = VisualStyle.MIN_ALPHA_PERCENT.toFloat()..VisualStyle.MAX_ALPHA_PERCENT.toFloat(),
                        steps = (VisualStyle.MAX_ALPHA_PERCENT - VisualStyle.MIN_ALPHA_PERCENT) / 5 - 1
                    )
                    Row {
                        Text(
                            text = stringResource(R.string.visual_alpha_light),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.visual_alpha_dark),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // ── 화면에서 테스트 ─────────────────────────────────────────
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onTest(style) }
                    ) {
                        Text(stringResource(R.string.visual_test_button), fontWeight = FontWeight.SemiBold)
                    }
                    if (overlayAllowed) {
                        Text(
                            text = stringResource(R.string.visual_test_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.visual_test_no_overlay),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenOverlay) {
                                Text(stringResource(R.string.visual_open_overlay_permission), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(style) }) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

/** 고른 시간·색·투명도가 그대로 보이는 작은 미리보기 (탭 리플 모양) */
@Composable
private fun VisualPreview(style: VisualStyle) {
    val accent = Color(style.colorArgb)
    val soft = Color(
        red = (accent.red + (1f - accent.red) * 0.45f),
        green = (accent.green + (1f - accent.green) * 0.45f),
        blue = (accent.blue + (1f - accent.blue) * 0.45f),
        alpha = 1f
    )
    val a = style.alphaScale

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(128.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                RoundedCornerShape(14.dp)
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 라벨 알약 (실제 시각화와 같은 어두운 배경 + 고른 색 테두리)
            Text(
                text = stringResource(R.string.visual_preview),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = a),
                modifier = Modifier
                    .background(
                        Color(0xFF101418).copy(alpha = 0.88f * a),
                        RoundedCornerShape(999.dp)
                    )
                    .border(1.dp, accent.copy(alpha = a), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )

            Box(
                modifier = Modifier.size(74.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .border(3.dp, accent.copy(alpha = 0.5f * a), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .border(2.dp, accent.copy(alpha = 0.32f * a), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .background(soft.copy(alpha = 0.95f * a), CircleShape)
                )
            }

            Text(
                text = "${visualSummary(style)} · ${VisualStyle.hexText(style.colorArgb)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 색상 한 칸. 고른 색은 굵은 테두리 + 안쪽 체크 표시 */
@Composable
private fun ColorChip(chip: VisualColor, selected: Boolean, onClick: () -> Unit) {
    val color = Color(chip.argb)
    val ringColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    }
    val chipName = visualColorLabel(chip.argb) ?: VisualStyle.hexText(chip.argb)
    val desc = if (selected) {
        stringResource(R.string.visual_color_chip_desc_selected, chipName)
    } else {
        stringResource(R.string.visual_color_chip_desc, chipName)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .border(if (selected) 3.dp else 1.dp, ringColor, CircleShape)
            .padding(4.dp)
            .background(color, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            // 밝은 색·어두운 색 모두에서 보이도록 반투명 검은 점을 찍습니다.
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            )
        }
    }
}

@Composable
private fun visualColorLabel(argb: Int): String? = when (argb) {
    0xFF2AC1BC.toInt() -> stringResource(R.string.visual_color_mint)
    0xFF38BDF8.toInt() -> stringResource(R.string.visual_color_sky)
    0xFF4ADE80.toInt() -> stringResource(R.string.visual_color_lime)
    0xFFFACC15.toInt() -> stringResource(R.string.visual_color_yellow)
    0xFFFB923C.toInt() -> stringResource(R.string.visual_color_orange)
    0xFFF43F5E.toInt() -> stringResource(R.string.visual_color_red)
    0xFFF8FAFC.toInt() -> stringResource(R.string.visual_color_white)
    else -> null
}
