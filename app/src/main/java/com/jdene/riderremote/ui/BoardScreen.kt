package com.jdene.riderremote.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.sp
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
 *
 * 1.2.2
 * - **버튼 하나 = 슬롯 하나**. 슬롯을 누르면 그 버튼의 한 번·두 번·세 번·길게 동작을 한 화면에서
 *   보고, 각각 추가·수정·테스트·비우기를 합니다.
 * - 꾸미기 모드에서 26칸 격자선과 교차점 도트를 또렷하게 보여 줍니다.
 * - 하단 편집 바에 `정렬`(3열 자동 정렬)을 넣었습니다.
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
    onClearPress: (groupId: String, slotId: String, macroId: String) -> Unit,
    onCreateMacro: (groupId: String, slotId: String, pressType: PressType, keyCode: Int?) -> Unit,
    onEditMacro: (MacroBinding) -> Unit,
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
    var actionsSlotId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var appPickerOpen by remember { mutableStateOf(false) }
    val effectiveGroupId = if (selectedGroupId in knownGroupIds) selectedGroupId else MacroGroup.DEFAULT_ID

    val bindingsById = remember(bindings) { bindings.associateBy { it.id } }
    val context = LocalContext.current
    val overlapMessage = stringResource(R.string.board_overlap_blocked)
    val sortDoneMessage = stringResource(R.string.board_sort_done)

    /** 그 슬롯(버튼)에 붙은 동작들 — 한 번·두 번·세 번·길게 순서. */
    fun macrosForSlot(slotId: String): List<MacroBinding> {
        fun resolve(groupId: String): List<MacroBinding> =
            activeLayout.macroIdsFor(groupId, slotId).mapNotNull { bindingsById[it] }

        val own = resolve(effectiveGroupId)
        val macros = if (own.isNotEmpty() || effectiveGroupId == MacroGroup.DEFAULT_ID) {
            own
        } else {
            resolve(MacroGroup.DEFAULT_ID)
        }
        return macros.distinctBy { it.id }.sortedBy { it.pressType.ordinal }
    }

    /** 지금 앱 칩이 이 슬롯의 매크로를 직접 갖고 있는지(공통 매핑을 빌려 쓰는 중이면 false). */
    fun slotOwnedByApp(slotId: String): Boolean =
        effectiveGroupId == MacroGroup.DEFAULT_ID ||
            activeLayout.macroIdsFor(effectiveGroupId, slotId).isNotEmpty()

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
                                drawBoardGrid(rows = rows, cellPx = cellPx)
                            }
                    ) {
                        activeLayout.slots.forEach { slot ->
                            val macros = macrosForSlot(slot.slotId)
                            key(slot.slotId) {
                                BoardSlotView(
                                    slot = slot,
                                    macros = macros,
                                    cellDp = cellDp,
                                    cellPx = cellPx,
                                    decorating = decorating,
                                    selected = decorating && selectedSlotId == slot.slotId,
                                    onSelect = { selectedSlotId = slot.slotId },
                                    onTap = {
                                        if (decorating) {
                                            selectedSlotId = slot.slotId
                                        } else {
                                            actionsSlotId = slot.slotId
                                        }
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

                    // 꾸미기 편집 바가 아래 줄 슬롯을 가리지 않도록 넉넉한 여백을 둡니다.
                    Spacer(Modifier.height(if (decorating) 72.dp else 16.dp))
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
                    },
                    onSort = {
                        onChangeDraft(activeLayout.autoArranged())
                        selectedSlotId = null
                        Toast.makeText(context, sortDoneMessage, Toast.LENGTH_SHORT).show()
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

    val actionsSlot = activeLayout.slot(actionsSlotId)
    if (actionsSlot != null) {
        val slotMacros = macrosForSlot(actionsSlot.slotId)
        val owned = slotOwnedByApp(actionsSlot.slotId)
        val keyCode = slotMacros.firstOrNull()?.button?.keyCode
        ButtonActionsDialog(
            buttonLabel = slotMacros.firstOrNull()?.let { triggerLabel(it.button) }
                ?: stringResource(R.string.board_slot_empty_short),
            macros = slotMacros,
            showAppOwnNote = !owned && slotMacros.isNotEmpty(),
            canClear = owned,
            onAdd = { press ->
                actionsSlotId = null
                onCreateMacro(effectiveGroupId, actionsSlot.slotId, press, keyCode)
            },
            onEdit = { binding ->
                actionsSlotId = null
                onEditMacro(binding)
            },
            onTest = { binding -> onTestMacro(binding) },
            onClearPress = { binding ->
                if (owned) {
                    onClearPress(effectiveGroupId, actionsSlot.slotId, binding.id)
                } else {
                    // 공통(앱미지정) 동작은 이 앱에서만 가릴 수 없으므로 그 매크로를 지웁니다.
                    onDeleteMacro(binding.id)
                }
            },
            onMakeForApp = if (owned) {
                null
            } else {
                {
                    val press = PressType.entries.firstOrNull { press ->
                        slotMacros.none { it.pressType == press }
                    } ?: PressType.SINGLE
                    actionsSlotId = null
                    onCreateMacro(effectiveGroupId, actionsSlot.slotId, press, keyCode)
                }
            },
            onClearAll = {
                if (owned) {
                    onClearSlot(effectiveGroupId, actionsSlot.slotId)
                } else {
                    actionsSlotId = null
                }
            },
            onDeleteAll = { confirmDeleteAll = true },
            onDismiss = { actionsSlotId = null }
        )
    }

    if (confirmDeleteAll) {
        val targets = actionsSlot?.let { macrosForSlot(it.slotId) }.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.board_delete_all_title)) },
            text = {
                Text(stringResource(R.string.board_delete_all_body, targets.size))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteAll = false
                        actionsSlotId = null
                        targets.forEach { onDeleteMacro(it.id) }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.common_delete),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

/** 슬롯 좌표(칸 단위, 소수 허용 — 끄는 동안만 씁니다). */
private data class CellRectF(val x: Float, val y: Float, val w: Float, val h: Float)

private enum class Corner { TOP_START, TOP_END, BOTTOM_START, BOTTOM_END }

/**
 * 1.2.2: 꾸미기 모드의 26칸 격자.
 *
 * 1.2.1에서는 교차점에만 작은 점을 찍어 다크 배경(#090D16)에 묻혔습니다. 지금은
 * 얇은 격자선 + 교차점 도트를 시안/슬레이트 알파 색으로 그려 다크·라이트 테마 모두에서
 * 칸 경계가 또렷하게 보입니다.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBoardGrid(
    rows: Int,
    cellPx: Float
) {
    val columns = BoardLayout.COLUMNS
    val lineColor = Color(0xFF8FA6C4).copy(alpha = 0.22f)
    val dotColor = Color(0xFF4FD1C5).copy(alpha = 0.55f)
    val strokeWidth = 1.dp.toPx()
    val dotRadius = 1.4.dp.toPx()

    // 격자 안쪽을 아주 옅게 채워 '편집 중'임을 한눈에 보이게 합니다.
    drawRect(color = Color(0xFF4FD1C5).copy(alpha = 0.035f))

    for (col in 0..columns) {
        val x = col * cellPx
        drawLine(
            color = lineColor,
            start = Offset(x, 0f),
            end = Offset(x, rows * cellPx),
            strokeWidth = strokeWidth
        )
    }
    for (row in 0..rows) {
        val y = row * cellPx
        drawLine(
            color = lineColor,
            start = Offset(0f, y),
            end = Offset(columns * cellPx, y),
            strokeWidth = strokeWidth
        )
    }
    for (row in 0..rows) {
        for (col in 0..columns) {
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(col * cellPx, row * cellPx)
            )
        }
    }
}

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
    onAddSlot: () -> Unit,
    onSort: () -> Unit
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
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 1.2.2: 겹친 슬롯을 한 번에 3열로 정리합니다.
                TextButton(onClick = onSort) {
                    Text(
                        text = stringResource(R.string.board_sort),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.weight(1f))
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

/**
 * 1.2.2: 슬롯(물리 버튼 하나)을 누르면 열리는 화면.
 *
 * 한 번·두 번·세 번·길게 네 줄을 한눈에 보여 주고, 각 줄에서 바로 추가·수정·테스트·비우기를 합니다.
 */
@Composable
private fun ButtonActionsDialog(
    buttonLabel: String,
    macros: List<MacroBinding>,
    showAppOwnNote: Boolean,
    canClear: Boolean,
    onAdd: (PressType) -> Unit,
    onEdit: (MacroBinding) -> Unit,
    onTest: (MacroBinding) -> Unit,
    onClearPress: (MacroBinding) -> Unit,
    onMakeForApp: (() -> Unit)?,
    onClearAll: () -> Unit,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.board_press_actions_title),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.board_actions_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (showAppOwnNote && onMakeForApp != null) {
                    Text(
                        text = stringResource(R.string.board_app_own_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onMakeForApp) {
                        Text(stringResource(R.string.board_make_for_app))
                    }
                }
                PressType.entries.forEach { press ->
                    val macro = macros.firstOrNull { it.pressType == press }
                    PressActionRow(
                        press = press,
                        binding = macro,
                        canClear = canClear,
                        onAdd = { onAdd(press) },
                        onEdit = { macro?.let { onEdit(it) } },
                        onTest = { macro?.let { onTest(it) } },
                        onClear = { macro?.let { onClearPress(it) } }
                    )
                }
                if (macros.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    TextButton(onClick = onClearAll) {
                        Text(stringResource(R.string.board_clear_button_all))
                    }
                    TextButton(onClick = onDeleteAll) {
                        Text(
                            text = stringResource(R.string.board_delete_button_all),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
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
private fun PressActionRow(
    press: PressType,
    binding: MacroBinding?,
    canClear: Boolean,
    onAdd: () -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        ) {
            Text(
                text = pressLabel(press),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (binding == null) {
                Text(
                    text = stringResource(R.string.board_press_not_set),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = slotActionName(binding),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = targetSummaryText(binding),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (binding == null) {
            TextButton(onClick = onAdd) {
                Text(stringResource(R.string.board_press_add))
            }
        } else {
            IconButton(onClick = onTest, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.common_test),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.common_edit),
                    modifier = Modifier.size(18.dp)
                )
            }
            if (canClear) {
                IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.board_press_clear),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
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

/** 모양에 맞는 안쪽 여백 — 원형·알약은 테두리에 글씨가 닿지 않게 더 넣습니다. */
private fun innerPaddingFor(shape: SlotShape): PaddingValues = when (shape) {
    SlotShape.ROUNDED -> PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    SlotShape.CIRCLE -> PaddingValues(horizontal = 18.dp, vertical = 16.dp)
    SlotShape.PILL -> PaddingValues(horizontal = 18.dp, vertical = 10.dp)
}

/**
 * 슬롯 하나.
 *
 * 꾸미기 모드에서만 본체 드래그(이동)와 네 모서리 핸들(크기 조절)이 살아 있습니다.
 * 끄는 동안에는 [live] 로 미리 보기만 하고, 손을 떼면 격자에 맞춰 확정합니다.
 */
@Composable
private fun BoardSlotView(
    slot: BoardSlot,
    macros: List<MacroBinding>,
    cellDp: Dp,
    cellPx: Float,
    decorating: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onTap: () -> Unit,
    onCommitRect: (CellRectF) -> Unit
) {
    var live by remember(slot.slotId) { mutableStateOf<CellRectF?>(null) }
    val base = CellRectF(slot.x.toFloat(), slot.y.toFloat(), slot.w.toFloat(), slot.h.toFloat())
    val rect = live ?: base
    val shape = slotShape(slot.shape)
    val primary = macros.firstOrNull()
    val accent = RiderPalette.accentFor(primary?.targetPackage)
    val allDisabled = macros.isNotEmpty() && macros.all { !it.enabled }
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
        Modifier.clickable(onClick = onTap)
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
                primary == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                allDisabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = when {
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPaddingFor(slot.shape))
            ) {
                val compact = maxHeight < 88.dp || maxWidth < 76.dp
                if (primary == null) {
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
                    // @Composable 호출은 inline 람다 안에서만 가능해 joinToString 대신 미리 만들어 둡니다.
                    val pressNames = ArrayList<String>(macros.size)
                    val actionLines = ArrayList<String>(macros.size)
                    macros.forEach { macro ->
                        val pressName = pressLabel(macro.pressType)
                        pressNames.add(pressName)
                        actionLines.add(pressName + " · " + slotActionName(macro))
                    }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(accent, CircleShape)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = triggerLabel(primary.button),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (allDisabled) {
                                Text(
                                    text = stringResource(R.string.board_off_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (compact) {
                            // 자리가 좁으면 어떤 누름 방식이 들어 있는지만 보여 줍니다.
                            Text(
                                text = pressNames.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 13.sp
                            )
                        } else {
                            Text(
                                text = actionLines.joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 14.sp
                            )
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
