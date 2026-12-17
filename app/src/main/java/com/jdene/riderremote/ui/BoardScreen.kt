package com.jdene.riderremote.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.jdene.riderremote.R
import com.jdene.riderremote.data.BoardLayout
import com.jdene.riderremote.data.BoardSlot
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.SlotShape
import com.jdene.riderremote.ui.theme.RiderPalette
import kotlin.math.roundToInt
import java.util.UUID

/**
 * 1.2.1: 보드 화면.
 *
 * - 매크로 목록(리스트뷰)을 없애고 **슬롯 틀 하나**를 씁니다. 슬롯의 위치·크기·모양은 모든 앱이 공유합니다.
 * - 상단 앱 칩(`앱미지정` + 추가한 앱들)을 고르면 같은 슬롯 자리에 그 앱용 매크로만 바뀝니다.
 * - `꾸미기` 모드에서만 슬롯을 끌어 옮기고 모서리 핸들로 크기를 조절합니다(사용 모드에서는 잠김).
 * - 꾸미기 동안의 값은 `board_layout_v2_draft` 초안에만 쓰고, [완료]에서 한 번에 저장합니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardScreen(
    bindings: List<MacroBinding>,
    groups: List<MacroGroup>,
    layout: BoardLayout,
    draft: BoardLayout?,
    selectedGroupId: String,
    onSelectGroup: (String) -> Unit,
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenKeyRegister: () -> Unit,
    onOpenGroupManager: () -> Unit,
    onAddAppGroup: (packageName: String, label: String) -> Unit,
    onStartDecorating: () -> Unit,
    onChangeDraft: (BoardLayout) -> Unit,
    onCancelDecorating: () -> Unit,
    onFinishDecorating: (BoardLayout) -> Unit,
    onClearSlot: (groupId: String, slotId: String) -> Unit,
    onCreateMacro: (groupId: String, slotId: String) -> Unit,
    onEditMacro: (MacroBinding) -> Unit,
    onDuplicate: (MacroBinding) -> Unit,
    onTestMacro: (MacroBinding) -> Unit,
    onDeleteMacro: (String) -> Unit
) {
    val decorating = draft != null
    val activeLayout = draft ?: layout

    val orderedGroups = remember(groups) {
        val distinct = groups.ifEmpty { listOf(MacroGroup.default()) }.distinctBy { it.id }
        val defaultGroup = distinct.firstOrNull { it.id == MacroGroup.DEFAULT_ID } ?: MacroGroup.default()
        val others = distinct.filter { it.id != MacroGroup.DEFAULT_ID }
        listOf(defaultGroup) + others
    }
    val knownGroupIds = remember(orderedGroups) { orderedGroups.map { it.id }.toSet() }

    var selectedSlotId by remember { mutableStateOf<String?>(null) }
    var menuSlotId by remember { mutableStateOf<String?>(null) }
    var appPickerOpen by remember { mutableStateOf(false) }
    val effectiveGroupId = if (selectedGroupId in knownGroupIds) selectedGroupId else MacroGroup.DEFAULT_ID

    val bindingsById = remember(bindings) { bindings.associateBy { it.id } }
    val context = LocalContext.current
    val overlapMessage = stringResource(R.string.board_overlap_blocked)

    // 선택한 앱 칩의 매핑 → 없으면 `앱미지정` 공통 매핑 순서로 보여 줍니다.
    fun bindingForSlot(slotId: String): MacroBinding? {
        activeLayout.mapping[effectiveGroupId]?.get(slotId)
            ?.let { macroId -> bindingsById[macroId]?.let { return it } }
        if (effectiveGroupId == MacroGroup.DEFAULT_ID) return null
        return activeLayout.mapping[MacroGroup.DEFAULT_ID]?.get(slotId)
            ?.let { macroId -> bindingsById[macroId] }
    }

    fun commitSlot(slot: BoardSlot, rect: CellRectF) {
        val candidate = slot.copy(
            x = rect.x.roundToInt(),
            y = rect.y.roundToInt(),
            w = rect.w.roundToInt(),
            h = rect.h.roundToInt()
        )
        if (activeLayout.slots.any { it.slotId != candidate.slotId && it.overlaps(candidate) }) {
            Toast.makeText(context, overlapMessage, Toast.LENGTH_SHORT).show()
            return
        }
        onChangeDraft(activeLayout.withSlot(candidate))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.board_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (decorating) {
                        TextButton(onClick = onCancelDecorating) {
                            Text(stringResource(R.string.board_decorate_cancel))
                        }
                        TextButton(
                            onClick = {
                                selectedSlotId = null
                                onFinishDecorating(activeLayout)
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.board_decorate_done),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        TextButton(onClick = onOpenKeyRegister) {
                            Text(
                                text = stringResource(R.string.board_key_register),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = onStartDecorating) {
                            Text(
                                text = stringResource(R.string.board_decorate),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!accessibilityEnabled || !overlayAllowed) {
                BoardPermissionBanner(
                    accessibilityEnabled = accessibilityEnabled,
                    overlayAllowed = overlayAllowed,
                    onOpenAccessibility = onOpenAccessibility,
                    onOpenOverlay = onOpenOverlay
                )
            }

            AppChipRow(
                groups = orderedGroups,
                selectedGroupId = effectiveGroupId,
                onSelect = { groupId ->
                    onSelectGroup(groupId)
                    selectedSlotId = null
                },
                onAddApp = { appPickerOpen = true },
                onManageGroups = onOpenGroupManager
            )

            if (decorating) {
                Text(
                    text = stringResource(R.string.board_decorate_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                // 한 칸 = 기기 폭 / 26. px 를 저장하지 않고 이 환산값으로만 그립니다.
                val cellDp = maxWidth / BoardLayout.COLUMNS
                val density = LocalDensity.current
                val rawCellPx = with(density) { cellDp.toPx() }
                // 첫 측정 전(폭 0)에도 나눗셈이 무너지지 않게 최소값을 둡니다.
                val cellPx = if (rawCellPx > 1f) rawCellPx else 1f
                val rows = maxOf(
                    BoardLayout.COLUMNS,
                    // 화면을 채우도록 최소 줄 수를 잡고, 슬롯이 아래로 내려가면 그만큼 늘립니다.
                    if (cellDp.value > 0f) (maxHeight.value / cellDp.value).toInt() + 1 else BoardLayout.COLUMNS,
                    (activeLayout.slots.maxOfOrNull { it.bottom } ?: 0) + 3
                ).coerceAtMost(200)
                val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                val scrollState = rememberScrollState()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(cellDp * rows)
                            .drawBehind {
                                if (!decorating) return@drawBehind
                                val radius = 1.1.dp.toPx()
                                for (row in 0..rows) {
                                    for (col in 0..BoardLayout.COLUMNS) {
                                        drawCircle(
                                            color = gridColor,
                                            radius = radius,
                                            center = Offset(col * cellPx, row * cellPx)
                                        )
                                    }
                                }
                            }
                    ) {
                        activeLayout.slots.forEach { slot ->
                            val binding = bindingForSlot(slot.slotId)
                            key(slot.slotId) {
                                BoardSlotView(
                                slot = slot,
                                binding = binding,
                                cellDp = cellDp,
                                cellPx = cellPx,
                                decorating = decorating,
                                selected = decorating && selectedSlotId == slot.slotId,
                                onSelect = { selectedSlotId = slot.slotId },
                                onTap = {
                                    if (decorating) {
                                        selectedSlotId = slot.slotId
                                    } else if (binding != null) {
                                        onEditMacro(binding)
                                    } else {
                                        onCreateMacro(effectiveGroupId, slot.slotId)
                                    }
                                },
                                onLongPress = {
                                    if (!decorating && binding != null) menuSlotId = slot.slotId
                                },
                                onCommitRect = { rect -> commitSlot(slot, rect) }
                            )
                            }
                        }

                        if (activeLayout.slots.isEmpty()) {
                            Text(
                                text = stringResource(R.string.board_empty_board),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                            )
                        }
                    }
                }
            }

            if (decorating) {
                DecorateBar(
                    selected = activeLayout.slot(selectedSlotId),
                    onShapeChange = { shape ->
                        val slot = activeLayout.slot(selectedSlotId) ?: return@DecorateBar
                        onChangeDraft(activeLayout.withSlot(slot.copy(shape = shape)))
                    },
                    onRemoveSlot = {
                        val slot = activeLayout.slot(selectedSlotId) ?: return@DecorateBar
                        onChangeDraft(activeLayout.withoutSlot(slot.slotId))
                        selectedSlotId = null
                    },
                    onAddSlot = {
                        val (x, y) = activeLayout.freePosition()
                        val created = BoardSlot(
                            slotId = UUID.randomUUID().toString(),
                            x = x,
                            y = y,
                            w = BoardLayout.DEFAULT_TILE,
                            h = BoardLayout.DEFAULT_TILE,
                            shape = SlotShape.ROUNDED
                        )
                        onChangeDraft(activeLayout.withSlot(created))
                        selectedSlotId = created.slotId
                    }
                )
            } else {
                Text(
                    text = stringResource(R.string.board_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (appPickerOpen) {
        AppPickerDialog(
            multiSelect = false,
            onDismiss = { appPickerOpen = false },
            onSelectApp = { packageName, label ->
                appPickerOpen = false
                val pkg = packageName?.trim().orEmpty()
                if (pkg.isNotEmpty()) {
                    onAddAppGroup(pkg, label?.trim()?.takeIf { it.isNotEmpty() } ?: pkg)
                }
            }
        )
    }

    val menuSlot = activeLayout.slot(menuSlotId)
    val menuBinding = menuSlot?.let { bindingForSlot(it.slotId) }
    if (menuSlot != null && menuBinding != null) {
        // 지금 앱 칩에 자기 매크로가 없어 `앱미지정` 매크로를 보여 주는 슬롯인지
        val isFallbackSlot = effectiveGroupId != MacroGroup.DEFAULT_ID &&
            activeLayout.mapping[effectiveGroupId]?.get(menuSlot.slotId) == null
        SlotActionDialog(
            binding = menuBinding,
            onCreateForApp = if (isFallbackSlot) {
                {
                    menuSlotId = null
                    onCreateMacro(effectiveGroupId, menuSlot.slotId)
                }
            } else {
                null
            },
            onEdit = {
                menuSlotId = null
                onEditMacro(menuBinding)
            },
            onDuplicate = {
                menuSlotId = null
                onDuplicate(menuBinding)
            },
            onTest = {
                menuSlotId = null
                onTestMacro(menuBinding)
            },
            onClear = {
                menuSlotId = null
                onClearSlot(effectiveGroupId, menuSlot.slotId)
            },
            onDelete = {
                menuSlotId = null
                onDeleteMacro(menuBinding.id)
            },
            onDismiss = { menuSlotId = null }
        )
    }
}

/** 슬롯 좌표(칸 단위, 소수 허용 — 끄는 동안만 씁니다). */
private data class CellRectF(val x: Float, val y: Float, val w: Float, val h: Float)

private enum class Corner { TOP_START, TOP_END, BOTTOM_START, BOTTOM_END }

private fun CellRectF.snapped(): CellRectF {
    var w = maxOf(BoardLayout.MIN_CELLS.toFloat(), w.roundToInt().toFloat())
    var h = maxOf(BoardLayout.MIN_CELLS.toFloat(), h.roundToInt().toFloat())
    var x = maxOf(0f, x.roundToInt().toFloat())
    var y = maxOf(0f, y.roundToInt().toFloat())
    if (x + w > BoardLayout.COLUMNS) {
        x = (BoardLayout.COLUMNS - w).coerceAtLeast(0f)
        w = minOf(w, BoardLayout.COLUMNS.toFloat())
    }
    if (x < 0f) x = 0f
    if (y < 0f) y = 0f
    return CellRectF(x, y, w, h)
}

private fun CellRectF.resized(corner: Corner, dx: Float, dy: Float): CellRectF {
    var x = x
    var y = y
    var w = w
    var h = h
    when (corner) {
        Corner.TOP_START -> {
            x += dx
            y += dy
            w -= dx
            h -= dy
        }

        Corner.TOP_END -> {
            y += dy
            w += dx
            h -= dy
        }

        Corner.BOTTOM_START -> {
            x += dx
            w -= dx
            h += dy
        }

        Corner.BOTTOM_END -> {
            w += dx
            h += dy
        }
    }
    if (w < BoardLayout.MIN_CELLS) {
        if (corner == Corner.TOP_START || corner == Corner.BOTTOM_START) {
            x -= (BoardLayout.MIN_CELLS - w)
        }
        w = BoardLayout.MIN_CELLS.toFloat()
    }
    if (h < BoardLayout.MIN_CELLS) {
        if (corner == Corner.TOP_START || corner == Corner.TOP_END) {
            y -= (BoardLayout.MIN_CELLS - h)
        }
        h = BoardLayout.MIN_CELLS.toFloat()
    }
    if (x < 0f) {
        w += x
        x = 0f
    }
    if (y < 0f) {
        h += y
        y = 0f
    }
    if (x + w > BoardLayout.COLUMNS) {
        w = (BoardLayout.COLUMNS - x).toFloat()
    }
    if (w < BoardLayout.MIN_CELLS) w = BoardLayout.MIN_CELLS.toFloat()
    if (h < BoardLayout.MIN_CELLS) h = BoardLayout.MIN_CELLS.toFloat()
    return CellRectF(x, y, w, h)
}

@Composable
private fun AppChipRow(
    groups: List<MacroGroup>,
    selectedGroupId: String,
    onSelect: (String) -> Unit,
    onAddApp: () -> Unit,
    onManageGroups: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
    ) {
        items(groups, key = { it.id }) { group ->
            FilterChip(
                selected = group.id == selectedGroupId,
                onClick = { onSelect(group.id) },
                label = { Text(groupDisplayName(group)) }
            )
        }
        item(key = "add_app_chip") {
            AssistChip(
                onClick = onAddApp,
                label = { Text(stringResource(R.string.board_chip_add_app)) },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
        item(key = "manage_group_chip") {
            AssistChip(
                onClick = onManageGroups,
                label = { Text(stringResource(R.string.board_chip_manage)) }
            )
        }
    }
}

@Composable
private fun BoardPermissionBanner(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.board_permission_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            if (!accessibilityEnabled) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.board_permission_accessibility),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenAccessibility) {
                        Text(stringResource(R.string.board_permission_open))
                    }
                }
            }
            if (!overlayAllowed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.board_permission_overlay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenOverlay) {
                        Text(stringResource(R.string.board_permission_open))
                    }
                }
            }
        }
    }
}

@Composable
private fun DecorateBar(
    selected: BoardSlot?,
    onShapeChange: (SlotShape) -> Unit,
    onRemoveSlot: () -> Unit,
    onAddSlot: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.board_decorate_shape_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SlotShape.entries.forEach { shape ->
                    FilterChip(
                        selected = selected?.shape == shape,
                        enabled = selected != null,
                        onClick = { onShapeChange(shape) },
                        label = { Text(shapeLabel(shape)) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onRemoveSlot,
                    enabled = selected != null
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (selected != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.board_slot_remove),
                        color = if (selected != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onAddSlot) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.board_slot_add))
                }
            }
        }
    }
}

@Composable
private fun SlotActionDialog(
    binding: MacroBinding,
    onCreateForApp: (() -> Unit)?,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onTest: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.board_slot_menu_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${triggerLabel(binding.button)} · ${actionLabel(binding.actionType)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (onCreateForApp != null) {
                    SlotActionRow(
                        icon = Icons.Filled.Add,
                        label = stringResource(R.string.board_menu_assign_app),
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = onCreateForApp
                    )
                }
                SlotActionRow(
                    icon = Icons.Filled.Edit,
                    label = stringResource(R.string.board_menu_edit),
                    onClick = onEdit
                )
                SlotActionRow(
                    icon = Icons.Filled.Add,
                    label = stringResource(R.string.board_menu_duplicate),
                    onClick = onDuplicate
                )
                SlotActionRow(
                    icon = Icons.Filled.PlayArrow,
                    label = stringResource(R.string.board_menu_test),
                    onClick = onTest
                )
                SlotActionRow(
                    icon = null,
                    label = stringResource(R.string.board_menu_clear_slot),
                    onClick = onClear
                )
                SlotActionRow(
                    icon = Icons.Filled.Delete,
                    label = stringResource(R.string.board_menu_delete),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDelete
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        }
    )
}

@Composable
private fun SlotActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Text(label, color = tint, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun shapeLabel(shape: SlotShape): String = stringResource(
    when (shape) {
        SlotShape.ROUNDED -> R.string.board_shape_rounded
        SlotShape.CIRCLE -> R.string.board_shape_circle
        SlotShape.PILL -> R.string.board_shape_pill
    }
)

@Composable
private fun slotShape(shape: SlotShape): Shape = when (shape) {
    SlotShape.ROUNDED -> RoundedCornerShape(16.dp)
    SlotShape.CIRCLE -> CircleShape
    SlotShape.PILL -> RoundedCornerShape(percent = 50)
}

/**
 * 슬롯 하나.
 *
 * 꾸미기 모드에서만 본체 드래그(이동)와 네 모서리 핸들(크기 조절)이 살아 있습니다.
 * 끄는 동안에는 [live] 로 미리 보기만 하고, 손을 떼면 격자에 맞춰 확정합니다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoardSlotView(
    slot: BoardSlot,
    binding: MacroBinding?,
    cellDp: Dp,
    cellPx: Float,
    decorating: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onCommitRect: (CellRectF) -> Unit
) {
    var live by remember(slot.slotId) { mutableStateOf<CellRectF?>(null) }
    val base = CellRectF(slot.x.toFloat(), slot.y.toFloat(), slot.w.toFloat(), slot.h.toFloat())
    val rect = live ?: base
    val shape = slotShape(slot.shape)
    val accent = RiderPalette.accentFor(binding?.targetPackage)
    val isDisabled = binding != null && !binding.enabled
    val handleSize = 24.dp
    // 끌기를 시작한 뒤 보드가 바뀌어도 항상 최신 콜백·좌표를 쓰게 합니다.
    val currentCommit by rememberUpdatedState(onCommitRect)
    val currentSelect by rememberUpdatedState(onSelect)

    val dragModifier = if (decorating) {
        Modifier
            .pointerInput(slot.slotId, slot.x, slot.y, slot.w, slot.h, cellPx) {
                val startRect = CellRectF(
                    slot.x.toFloat(),
                    slot.y.toFloat(),
                    slot.w.toFloat(),
                    slot.h.toFloat()
                )
                var start = startRect
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = {
                        start = live ?: startRect
                        dx = 0f
                        dy = 0f
                        currentSelect()
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dx += amount.x
                        dy += amount.y
                        live = CellRectF(
                            x = start.x + dx / cellPx,
                            y = start.y + dy / cellPx,
                            w = start.w,
                            h = start.h
                        )
                    },
                    onDragEnd = {
                        live?.let { currentCommit(it.snapped()) }
                        live = null
                    },
                    onDragCancel = { live = null }
                )
            }
            .pointerInput(slot.slotId) {
                detectTapGestures(onTap = { currentSelect() })
            }
    } else {
        Modifier.combinedClickable(onClick = onTap, onLongClick = onLongPress)
    }

    Box(
        modifier = Modifier
            .offset { IntOffset((rect.x * cellPx).roundToInt(), (rect.y * cellPx).roundToInt()) }
            .size(width = cellDp * rect.w, height = cellDp * rect.h)
            .zIndex(if (selected || live != null) 3f else 1f)
            .then(dragModifier)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = shape,
            color = when {
                binding == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                isDisabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = when {
                    selected -> MaterialTheme.colorScheme.primary
                    binding == null -> MaterialTheme.colorScheme.outlineVariant
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                val compact = maxHeight < 64.dp || maxWidth < 72.dp
                if (binding == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (!compact) {
                            Text(
                                text = stringResource(R.string.board_slot_empty),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(accent, CircleShape)
                            )
                            if (!compact) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = triggerLabel(binding.button),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (binding.pressType != PressType.SINGLE) {
                                    Text(
                                        text = pressLabel(binding.pressType),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (!compact) {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = slotActionName(binding),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = targetSummaryText(binding),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isDisabled) {
                                        Text(
                                            text = stringResource(R.string.board_off_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (decorating && selected) {
            ResizeHandle(
                corner = Corner.TOP_START,
                alignment = Alignment.TopStart,
                size = handleSize,
                rectProvider = { live ?: base },
                cellPx = cellPx,
                onPreview = { next -> live = next },
                onCommit = {
                    live?.let { currentCommit(it.snapped()) }
                    live = null
                },
                onCancel = { live = null }
            )
            ResizeHandle(
                corner = Corner.TOP_END,
                alignment = Alignment.TopEnd,
                size = handleSize,
                rectProvider = { live ?: base },
                cellPx = cellPx,
                onPreview = { next -> live = next },
                onCommit = {
                    live?.let { currentCommit(it.snapped()) }
                    live = null
                },
                onCancel = { live = null }
            )
            ResizeHandle(
                corner = Corner.BOTTOM_START,
                alignment = Alignment.BottomStart,
                size = handleSize,
                rectProvider = { live ?: base },
                cellPx = cellPx,
                onPreview = { next -> live = next },
                onCommit = {
                    live?.let { currentCommit(it.snapped()) }
                    live = null
                },
                onCancel = { live = null }
            )
            ResizeHandle(
                corner = Corner.BOTTOM_END,
                alignment = Alignment.BottomEnd,
                size = handleSize,
                rectProvider = { live ?: base },
                cellPx = cellPx,
                onPreview = { next -> live = next },
                onCommit = {
                    live?.let { currentCommit(it.snapped()) }
                    live = null
                },
                onCancel = { live = null }
            )
        }
    }
}

@Composable
private fun BoxScope.ResizeHandle(
    corner: Corner,
    alignment: Alignment,
    size: Dp,
    rectProvider: () -> CellRectF,
    cellPx: Float,
    onPreview: (CellRectF) -> Unit,
    onCommit: () -> Unit,
    onCancel: () -> Unit
) {
    val isEnd = alignment == Alignment.TopEnd || alignment == Alignment.BottomEnd
    val isBottom = alignment == Alignment.BottomStart || alignment == Alignment.BottomEnd
    Box(
        modifier = Modifier
            .align(alignment)
            .offset(
                x = if (isEnd) size * 0.25f else -size * 0.25f,
                y = if (isBottom) size * 0.25f else -size * 0.25f
            )
            .size(size)
            .pointerInput(corner, cellPx) {
                var start = rectProvider()
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = {
                        start = rectProvider()
                        dx = 0f
                        dy = 0f
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dx += amount.x
                        dy += amount.y
                        onPreview(start.resized(corner, dx / cellPx, dy / cellPx))
                    },
                    onDragEnd = { onCommit() },
                    onDragCancel = { onCancel() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.55f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
        )
    }
}

@Composable
private fun slotActionName(binding: MacroBinding): String {
    val preset = DeliveryPreset.fromName(binding.preset)
    val presetText = presetLabel(preset)
    return if (presetText.isNotEmpty()) presetText else actionLabel(binding.actionType)
}
