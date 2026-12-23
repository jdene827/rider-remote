package com.jdene.riderremote.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.VoiceBuiltinSwipeOverride
import com.jdene.riderremote.data.VoiceCommandKind
import com.jdene.riderremote.data.VoiceCustomCommand
import com.jdene.riderremote.data.VoiceMatchPolicy
import com.jdene.riderremote.data.perMilleToPx
import com.jdene.riderremote.data.pxToPerMille
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 1.2.14: 보이스 터치 `음성 커스텀 명령` 관리 창.
 *
 * - 목록 보기 / 추가 / 수정 / 삭제
 * - 호출 단어(phrase) 와 동작(`탭` | `스와이프`), 좌표(0~1000 천분율)를 직접 숫자로 입력하거나
 *   기존 조준점(`AimOverlayService`)으로 화면에서 찍을 수 있습니다.
 * - 스와이프는 시작 ● → 선 → 끝 화살표 ▲ 프리뷰를 다이얼로그 안에서 보여 주고,
 *   `화면에서 미리보기`로 실행 시각화(가이드 선·화살표)를 실제 화면에 띄울 수 있습니다.
 *
 * 좌표를 조준점으로 찍을 때는 `AimSlot.BOTH`(시작·끝 두 점 + 가이드 선·화살표)를 띄우고,
 * 돌아오면 [AimBus] 로 전달된 픽셀 좌표를 천분율로 바꿔 채웁니다.
 *
 * 1.2.14 v9: 다이얼로그 아래에 **기본 스와이프 명령 좌표**(위로·아래로·왼쪽·오른쪽) 섹션을 추가—
 * 각 행의 `조준점으로 조절`로 기존 조준점 오버레이를 재사용해 좌표를 바꾸고, `기본값 복원`으로
 * 그 방향의 오버라이드를 지워 기본(72%↔28%)으로 되돌립니다.
 */
@Composable
fun VoiceCustomCommandsDialog(
    commands: List<VoiceCustomCommand>,
    onSave: (VoiceCustomCommand) -> Unit,
    onDelete: (String) -> Unit,
    onPickAim: (slot: AimSlot, seedStart: ScreenPoint?, seedEnd: ScreenPoint?) -> Unit,
    onPreviewOnScreen: (VoiceCustomCommand) -> Unit,
    onDismiss: () -> Unit,
    builtinOverrides: List<VoiceBuiltinSwipeOverride> = emptyList(),
    onSaveBuiltinOverride: (VoiceBuiltinSwipeOverride) -> Unit = {},
    onResetBuiltinOverride: (VoiceMatchPolicy.VoiceBuiltin) -> Unit = {},
    /**
     * 1.2.14 v10: `기본 스와이프 4종 좌표 조절` 진입용 — true 면 커스텀 명령 목록 없이
     * 기본 스와이프 좌표 섹션만 보여 줍니다.
     */
    builtinOnly: Boolean = false
) {
    val context = LocalContext.current

    var inEditor by remember { mutableStateOf(false) }
    // 1.2.14 v9: 기본 내장 스와이프 좌표 편집 중인 동작(위로·아래로·왼쪽·오른쪽). null 이면 목록 화면.
    var overrideAction by remember { mutableStateOf<VoiceMatchPolicy.VoiceBuiltin?>(null) }
    var draftId by remember { mutableStateOf("") }
    var isNew by remember { mutableStateOf(true) }
    var phrase by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(VoiceCommandKind.TAP) }
    var startX by remember { mutableStateOf("500") }
    var startY by remember { mutableStateOf("500") }
    var endX by remember { mutableStateOf("500") }
    var endY by remember { mutableStateOf("280") }
    var errorText by remember { mutableStateOf("") }

    fun openEditor(command: VoiceCustomCommand) {
        draftId = command.id
        isNew = commands.none { it.id == command.id }
        phrase = command.phrase
        kind = command.kind
        startX = command.start.x.roundToInt().toString()
        startY = command.start.y.roundToInt().toString()
        endX = command.end.x.roundToInt().toString()
        endY = command.end.y.roundToInt().toString()
        errorText = ""
        inEditor = true
    }

    fun switchKind(next: VoiceCommandKind) {
        if (kind == next) return
        kind = next
        if (next == VoiceCommandKind.SWIPE) {
            // 탭에서 스와이프로 바꿀 때 끝점이 시작점과 같으면 기본 스와이프 좌표(아래→위)를 채워 줍니다.
            if (endX == startX && endY == startY) {
                endX = VoiceCustomCommand.DEFAULT_SWIPE_END_X.roundToInt().toString()
                endY = VoiceCustomCommand.DEFAULT_SWIPE_END_Y.roundToInt().toString()
            }
        }
    }

    // 조준점에서 돌아온 결과를 필드에 채웁니다.
    val pendingAim = AimBus.pending
    LaunchedEffect(pendingAim) {
        val capture = pendingAim ?: return@LaunchedEffect
        val (screenW, screenH) = DisplayGeometry.sizeOf(context)
        if (capture.slot != AimSlot.END) {
            capture.start?.let { pt ->
                val n = pt.pxToPerMille(screenW, screenH)
                startX = n.x.roundToInt().toString()
                startY = n.y.roundToInt().toString()
            }
        }
        if (capture.slot != AimSlot.START) {
            capture.end?.let { pt ->
                val n = pt.pxToPerMille(screenW, screenH)
                endX = n.x.roundToInt().toString()
                endY = n.y.roundToInt().toString()
            }
            kind = VoiceCommandKind.SWIPE
        }
        errorText = ""
        AimBus.consume()
    }

    fun parseCoord(raw: String): Float? =
        raw.trim().toFloatOrNull()?.takeIf { it in 0f..1000f }

    fun buildDraft(): VoiceCustomCommand? {
        val p = phrase.trim()
        if (p.isEmpty()) {
            errorText = context.getString(R.string.voice_commands_error_phrase)
            return null
        }
        val norm = VoiceMatchPolicy.normalize(p)
        if (commands.any { it.id != draftId && it.normalizedPhrase == norm }) {
            errorText = context.getString(R.string.voice_commands_error_duplicate)
            return null
        }
        val sx = parseCoord(startX)
        val sy = parseCoord(startY)
        if (sx == null || sy == null) {
            errorText = context.getString(R.string.voice_commands_error_number)
            return null
        }
        val ex: Float
        val ey: Float
        if (kind == VoiceCommandKind.SWIPE) {
            val parsedEx = parseCoord(endX)
            val parsedEy = parseCoord(endY)
            if (parsedEx == null || parsedEy == null) {
                errorText = context.getString(R.string.voice_commands_error_number)
                return null
            }
            if (parsedEx == sx && parsedEy == sy) {
                errorText = context.getString(R.string.voice_commands_error_swipe_same)
                return null
            }
            ex = parsedEx
            ey = parsedEy
        } else {
            ex = sx
            ey = sy
        }
        return VoiceCustomCommand(
            id = draftId.ifBlank { UUID.randomUUID().toString() },
            phrase = p,
            kind = kind,
            start = ScreenPoint(sx, sy),
            end = ScreenPoint(ex, ey)
        )
    }

    fun saveDraft() {
        val command = buildDraft() ?: return
        onSave(command)
        inEditor = false
        errorText = ""
    }

    // ---- 1.2.14 v9: 기본 스와이프 명령 좌표 편집 ----

    /** 그 방향의 현재 유효 좌표(오버라이드 있으면 그것, 없으면 기본값) — 천분율. */
    fun effectiveStart(action: VoiceMatchPolicy.VoiceBuiltin): ScreenPoint =
        builtinOverrides.lastOrNull { it.action == action }?.start
            ?: VoiceBuiltinSwipeOverride.defaultStart(action)
            ?: ScreenPoint(500f, 500f)

    fun effectiveEnd(action: VoiceMatchPolicy.VoiceBuiltin): ScreenPoint =
        builtinOverrides.lastOrNull { it.action == action }?.end
            ?: VoiceBuiltinSwipeOverride.defaultEnd(action)
            ?: ScreenPoint(500f, 280f)

    /** 기본 스와이프 편집기를 현재 좌표로 채워 열고, 바로 조준점 오버레이를 띄우게 합니다. */
    fun openOverrideEditor(action: VoiceMatchPolicy.VoiceBuiltin, launchAim: Boolean) {
        val s = effectiveStart(action)
        val e = effectiveEnd(action)
        startX = s.x.roundToInt().toString()
        startY = s.y.roundToInt().toString()
        endX = e.x.roundToInt().toString()
        endY = e.y.roundToInt().toString()
        kind = VoiceCommandKind.SWIPE
        errorText = ""
        inEditor = false
        overrideAction = action
        if (launchAim) {
            val (screenW, screenH) = DisplayGeometry.sizeOf(context)
            onPickAim(
                AimSlot.BOTH,
                s.perMilleToPx(screenW, screenH),
                e.perMilleToPx(screenW, screenH)
            )
        }
    }

    fun saveOverrideDraft() {
        val action = overrideAction ?: return
        val sx = parseCoord(startX)
        val sy = parseCoord(startY)
        val ex = parseCoord(endX)
        val ey = parseCoord(endY)
        if (sx == null || sy == null || ex == null || ey == null) {
            errorText = context.getString(R.string.voice_commands_error_number)
            return
        }
        if (abs(ex - sx) < 1f && abs(ey - sy) < 1f) {
            errorText = context.getString(R.string.voice_commands_error_swipe_same)
            return
        }
        onSaveBuiltinOverride(
            VoiceBuiltinSwipeOverride(
                action = action,
                start = ScreenPoint(sx, sy),
                end = ScreenPoint(ex, ey)
            )
        )
        overrideAction = null
        errorText = ""
    }

    val editingOverride = overrideAction
    val title = when {
        editingOverride != null -> stringResource(
            R.string.voice_builtin_coords_editor_title,
            builtinActionLabel(editingOverride)
        )
        builtinOnly -> stringResource(R.string.voice_builtin_coords_dialog_title)
        !inEditor -> stringResource(R.string.voice_commands_dialog_title)
        isNew -> stringResource(R.string.voice_commands_add)
        else -> stringResource(R.string.voice_commands_edit)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (editingOverride != null) {
                    // 1.2.14 v9: 기본 내장 스와이프 좌표 편집기
                    Text(
                        text = stringResource(R.string.voice_builtin_coords_editor_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CoordinateInputRow(
                        label = stringResource(R.string.voice_commands_start_label),
                        xText = startX,
                        yText = startY,
                        onXChange = { startX = it; errorText = "" },
                        onYChange = { startY = it; errorText = "" }
                    )
                    CoordinateInputRow(
                        label = stringResource(R.string.voice_commands_end_label),
                        xText = endX,
                        yText = endY,
                        onXChange = { endX = it; errorText = "" },
                        onYChange = { endY = it; errorText = "" }
                    )
                    val sx = startX.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f
                    val sy = startY.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f
                    val ex = endX.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f
                    val ey = endY.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f

                    OutlinedButton(
                        onClick = {
                            val (screenW, screenH) = DisplayGeometry.sizeOf(context)
                            onPickAim(
                                AimSlot.BOTH,
                                ScreenPoint(sx, sy).perMilleToPx(screenW, screenH),
                                ScreenPoint(ex, ey).perMilleToPx(screenW, screenH)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.voice_commands_pick_swipe),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Text(
                        text = stringResource(R.string.voice_commands_preview_swipe),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CommandPreview(
                        kind = VoiceCommandKind.SWIPE,
                        startX = sx,
                        startY = sy,
                        endX = ex,
                        endY = ey
                    )
                    if (errorText.isNotBlank()) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else if (!inEditor) {
                    if (!builtinOnly) {
                        Text(
                            text = stringResource(R.string.voice_commands_dialog_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        if (commands.isEmpty()) {
                            Text(
                                text = stringResource(R.string.voice_commands_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            commands.forEachIndexed { index, command ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                CommandRow(
                                    command = command,
                                    onEdit = { openEditor(command) },
                                    onDelete = { onDelete(command.id) }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { openEditor(VoiceCustomCommand.newTemplate(VoiceCommandKind.TAP)) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.voice_commands_add))
                        }

                        // 1.2.14 v9: 기본 스와이프 명령 좌표(위로·아래로·왼쪽·오른쪽)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Text(
                        text = stringResource(R.string.voice_builtin_coords_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.voice_builtin_coords_section_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    VoiceBuiltinSwipeOverride.OVERRIDABLE_ACTIONS.forEach { action ->
                        BuiltinSwipeRow(
                            action = action,
                            hasOverride = builtinOverrides.any { it.action == action },
                            effectiveStart = effectiveStart(action),
                            effectiveEnd = effectiveEnd(action),
                            onAdjust = { openOverrideEditor(action, launchAim = true) },
                            onReset = { onResetBuiltinOverride(action) }
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = phrase,
                        onValueChange = { phrase = it; errorText = "" },
                        label = { Text(stringResource(R.string.voice_commands_phrase_label)) },
                        placeholder = { Text(stringResource(R.string.voice_commands_phrase_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(R.string.voice_commands_kind_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = kind == VoiceCommandKind.TAP,
                            onClick = { switchKind(VoiceCommandKind.TAP) },
                            label = { Text(stringResource(R.string.voice_commands_kind_tap)) }
                        )
                        FilterChip(
                            selected = kind == VoiceCommandKind.SWIPE,
                            onClick = { switchKind(VoiceCommandKind.SWIPE) },
                            label = { Text(stringResource(R.string.voice_commands_kind_swipe)) }
                        )
                    }

                    CoordinateInputRow(
                        label = stringResource(R.string.voice_commands_start_label),
                        xText = startX,
                        yText = startY,
                        onXChange = { startX = it; errorText = "" },
                        onYChange = { startY = it; errorText = "" }
                    )
                    if (kind == VoiceCommandKind.SWIPE) {
                        CoordinateInputRow(
                            label = stringResource(R.string.voice_commands_end_label),
                            xText = endX,
                            yText = endY,
                            onXChange = { endX = it; errorText = "" },
                            onYChange = { endY = it; errorText = "" }
                        )
                    }

                    val sx = startX.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f
                    val sy = startY.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f
                    val ex = endX.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f
                    val ey = endY.trim().toFloatOrNull()?.coerceIn(0f, 1000f) ?: 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val (screenW, screenH) = DisplayGeometry.sizeOf(context)
                                val startPx = ScreenPoint(sx, sy).perMilleToPx(screenW, screenH)
                                if (kind == VoiceCommandKind.SWIPE) {
                                    val endPx = ScreenPoint(ex, ey).perMilleToPx(screenW, screenH)
                                    onPickAim(AimSlot.BOTH, startPx, endPx)
                                } else {
                                    onPickAim(AimSlot.START, startPx, null)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (kind == VoiceCommandKind.SWIPE) {
                                    stringResource(R.string.voice_commands_pick_swipe)
                                } else {
                                    stringResource(R.string.voice_commands_pick_tap)
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    Text(
                        text = if (kind == VoiceCommandKind.SWIPE) {
                            stringResource(R.string.voice_commands_preview_swipe)
                        } else {
                            stringResource(R.string.voice_commands_preview_tap)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CommandPreview(
                        kind = kind,
                        startX = sx,
                        startY = sy,
                        endX = ex,
                        endY = ey
                    )

                    OutlinedButton(
                        onClick = {
                            val command = buildDraft()
                            if (command != null) onPreviewOnScreen(command)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.voice_commands_preview_screen))
                    }

                    if (errorText.isNotBlank()) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (editingOverride != null) {
                TextButton(onClick = { saveOverrideDraft() }) {
                    Text(
                        text = stringResource(R.string.voice_commands_save),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (inEditor) {
                TextButton(onClick = { saveDraft() }) {
                    Text(
                        text = stringResource(R.string.voice_commands_save),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.voice_commands_close))
                }
            }
        },
        dismissButton = {
            if (editingOverride != null) {
                TextButton(onClick = { overrideAction = null; errorText = "" }) {
                    Text(stringResource(R.string.voice_commands_cancel))
                }
            } else if (inEditor) {
                TextButton(onClick = { inEditor = false; errorText = "" }) {
                    Text(stringResource(R.string.voice_commands_cancel))
                }
            }
        }
    )
}

@Composable
private fun CommandRow(
    command: VoiceCustomCommand,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = command.phrase,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            val sx = command.start.x.roundToInt()
            val sy = command.start.y.roundToInt()
            val ex = command.end.x.roundToInt()
            val ey = command.end.y.roundToInt()
            Text(
                text = if (command.kind == VoiceCommandKind.SWIPE) {
                    stringResource(R.string.voice_commands_summary_swipe, sx, sy, ex, ey)
                } else {
                    stringResource(R.string.voice_commands_summary_tap, sx, sy, sx / 10, sy / 10)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onEdit) {
            Text(stringResource(R.string.voice_commands_edit))
        }
        TextButton(onClick = onDelete) {
            Text(stringResource(R.string.voice_commands_delete))
        }
    }
}

@Composable
private fun CoordinateInputRow(
    label: String,
    xText: String,
    yText: String,
    onXChange: (String) -> Unit,
    onYChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = xText,
                onValueChange = onXChange,
                label = { Text(stringResource(R.string.voice_commands_x)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = yText,
                onValueChange = onYChange,
                label = { Text(stringResource(R.string.voice_commands_y)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * 다이얼로그 안 미리보기 — 화면 도식을 그려 **시작 ● → 선 → 끝 화살표 ▲** 방향을 보여 줍니다.
 * 좌표는 0~1000 천분율 그대로 화면 비율에 맞춰 그립니다.
 */
@Composable
private fun CommandPreview(
    kind: VoiceCommandKind,
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float
) {
    val accent = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(surface)
    ) {
        val w = size.width
        val h = size.height
        fun pxX(v: Float): Float = 4f + (v.coerceIn(0f, 1000f) / 1000f) * (w - 8f)
        fun pxY(v: Float): Float = 4f + (v.coerceIn(0f, 1000f) / 1000f) * (h - 8f)

        drawRoundRect(
            color = outline,
            style = Stroke(width = 2f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
        )

        val sx = pxX(startX)
        val sy = pxY(startY)
        val ex = pxX(endX)
        val ey = pxY(endY)

        if (kind == VoiceCommandKind.SWIPE) {
            val dx = ex - sx
            val dy = ey - sy
            val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (length >= 1f) {
                val angle = atan2(dy.toDouble(), dx.toDouble())
                val ux = cos(angle).toFloat()
                val uy = sin(angle).toFloat()
                val perpX = -uy
                val perpY = ux
                drawLine(
                    color = accent,
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
                val arrowLen = 20f
                val halfWidth = 10f
                val baseX = ex - ux * arrowLen
                val baseY = ey - uy * arrowLen
                val arrowPath = Path().apply {
                    moveTo(ex, ey)
                    lineTo(baseX + perpX * halfWidth, baseY + perpY * halfWidth)
                    lineTo(baseX - perpX * halfWidth, baseY - perpY * halfWidth)
                    close()
                }
                drawPath(arrowPath, color = accent)
            }
            drawCircle(color = accent, radius = 8f, center = Offset(sx, sy))
            drawCircle(color = Color.White, radius = 3f, center = Offset(sx, sy))
        } else {
            drawCircle(
                color = accent.copy(alpha = 0.35f),
                radius = 18f,
                center = Offset(sx, sy),
                style = Stroke(width = 3f)
            )
            drawCircle(color = accent, radius = 8f, center = Offset(sx, sy))
            drawCircle(color = Color.White, radius = 3f, center = Offset(sx, sy))
        }
    }
}

/** 1.2.14 v9: 내장 동작의 표시 이름(방향 라벨 리소스). */
@Composable
private fun builtinActionLabel(action: VoiceMatchPolicy.VoiceBuiltin): String = stringResource(
    when (action) {
        VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP -> R.string.voice_builtin_scroll_up
        VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN -> R.string.voice_builtin_scroll_down
        VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT -> R.string.voice_builtin_left
        VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT -> R.string.voice_builtin_right
        VoiceMatchPolicy.VoiceBuiltin.BACK -> R.string.voice_builtin_back
        VoiceMatchPolicy.VoiceBuiltin.HOME -> R.string.voice_builtin_home
        VoiceMatchPolicy.VoiceBuiltin.RECENTS -> R.string.voice_builtin_recents
        VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS -> R.string.voice_builtin_notifications
        VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS -> R.string.voice_builtin_inspect_buttons
    }
)

/**
 * 1.2.14 v9: 기본 스와이프 명령 한 행 —
 * 현재 좌표 요약(기본값/사용자 지정) + `조준점으로 조절` + (오버라이드가 있으면) `기본값 복원`.
 */
@Composable
private fun BuiltinSwipeRow(
    action: VoiceMatchPolicy.VoiceBuiltin,
    hasOverride: Boolean,
    effectiveStart: ScreenPoint,
    effectiveEnd: ScreenPoint,
    onAdjust: () -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = builtinActionLabel(action),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(
                R.string.voice_builtin_coords_summary,
                stringResource(
                    if (hasOverride) R.string.voice_builtin_coords_custom_label
                    else R.string.voice_builtin_coords_default_label
                ),
                effectiveStart.x.roundToInt(),
                effectiveStart.y.roundToInt(),
                effectiveEnd.x.roundToInt(),
                effectiveEnd.y.roundToInt()
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onAdjust,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.voice_builtin_coords_pick),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (hasOverride) {
                TextButton(onClick = onReset) {
                    Text(stringResource(R.string.voice_builtin_coords_reset))
                }
            }
        }
    }
}
