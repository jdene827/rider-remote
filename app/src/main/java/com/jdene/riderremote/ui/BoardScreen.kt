package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.ui.theme.RiderPalette
import kotlin.math.roundToInt

private val TileShape = RoundedCornerShape(16.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BoardScreen(
    bindings: List<MacroBinding>,
    groups: List<MacroGroup>,
    onAddNewMacro: () -> Unit,
    onOpenKeyRegister: () -> Unit,
    onEditMacro: (MacroBinding) -> Unit,
    onDuplicate: (MacroBinding) -> Unit,
    onTestMacro: (MacroBinding) -> Unit,
    onDelete: (String) -> Unit,
    onMoveMacro: (groupId: String, fromIndex: Int, toIndex: Int) -> Unit
) {
    val orderedGroups = remember(groups) {
        val distinct = groups.ifEmpty { listOf(MacroGroup.default()) }.distinctBy { it.id }
        val defaultGroup = distinct.firstOrNull { it.id == MacroGroup.DEFAULT_ID }
            ?: MacroGroup.default()
        val others = distinct.filter { it.id != MacroGroup.DEFAULT_ID }
        listOf(defaultGroup) + others
    }
    val knownGroupIds = remember(orderedGroups) { orderedGroups.map { it.id }.toSet() }

    var selectedGroupId by rememberSaveable { mutableStateOf(MacroGroup.DEFAULT_ID) }
    val effectiveGroupId = if (selectedGroupId in knownGroupIds) selectedGroupId else MacroGroup.DEFAULT_ID

    val bindingsByGroup = remember(bindings, knownGroupIds) {
        bindings.groupBy { binding ->
            if (binding.groupId in knownGroupIds) binding.groupId else MacroGroup.DEFAULT_ID
        }
    }
    val groupBindings = bindingsByGroup[effectiveGroupId].orEmpty()
    val activeGroup = orderedGroups.firstOrNull { it.id == effectiveGroupId } ?: orderedGroups.first()
    val isGroupEnabled = activeGroup.enabled
    // 드래그 거리 → 칸 수 계산은 컴포지션 밖 콜백에서도 쓰이므로 여기서 한 번 읽어 둡니다.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tileSpacingPx = with(density) { 10.dp.toPx() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            // 탭 바 아래 맨 아래에 광고 배너 배치 (MainActivity에서 전체 탭 하단에 놓으므로 여기서는 뺌)
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.board_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    TextButton(onClick = onOpenKeyRegister) {
                        Text(
                            text = stringResource(R.string.board_key_register),
                            fontWeight = FontWeight.SemiBold
                        )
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
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 그룹 선택 칩 줄 (LazyRow)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(orderedGroups, key = { it.id }) { group ->
                    val isSelected = (group.id == effectiveGroupId)
                    val label = groupDisplayName(group)
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedGroupId = group.id },
                        label = { Text(label) }
                    )
                }
            }

            if (!isGroupEnabled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = stringResource(R.string.board_group_off_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            val tileHeights = remember(effectiveGroupId) { mutableStateMapOf<Int, Float>() }

            if (groupBindings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.board_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Card(
                            modifier = Modifier
                                .size(width = 110.dp, height = 96.dp)
                                .combinedClickable(onClick = onAddNewMacro),
                            shape = TileShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.board_add_tile),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(groupBindings, key = { _, b -> b.id }) { index, binding ->
                        BoardTile(
                            binding = binding,
                            indexInGroup = index,
                            groupSize = groupBindings.size,
                            onHeightMeasured = { h -> tileHeights[index] = h },
                            onMoveOffset = { dx, dy ->
                                // 3열 그리드라서 "한 행" 이동은 3칸입니다. 타일 높이 + 간격을 한 칸으로 봅니다.
                                val h = tileHeights[index] ?: 100f
                                if (h > 10f) {
                                    val step = h + tileSpacingPx
                                    val rows = (dy / step).roundToInt()
                                    // 가로로 절반 이상 끌었으면 같은 행에서 한 칸 옆으로
                                    val cols = if (kotlin.math.abs(dx) > h / 2f) {
                                        if (dx > 0f) 1 else -1
                                    } else {
                                        0
                                    }
                                    val target = (index + rows * 3 + cols).coerceIn(0, groupBindings.size - 1)
                                    if (target != index) {
                                        onMoveMacro(effectiveGroupId, index, target)
                                    }
                                }
                            },
                            onEdit = { onEditMacro(binding) },
                            onDuplicate = { onDuplicate(binding) },
                            onTest = { onTestMacro(binding) },
                            onDelete = { onDelete(binding.id) },
                            onMoveEarlier = {
                                if (index > 0) onMoveMacro(effectiveGroupId, index, index - 1)
                            },
                            onMoveLater = {
                                if (index < groupBindings.size - 1) onMoveMacro(effectiveGroupId, index, index + 1)
                            }
                        )
                    }

                    // 마지막 `+` 타일
                    item(key = "add_tile_key") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .combinedClickable(onClick = onAddNewMacro),
                            shape = TileShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.board_add_tile),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.board_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoardTile(
    binding: MacroBinding,
    indexInGroup: Int,
    groupSize: Int,
    onHeightMeasured: (Float) -> Unit,
    onMoveOffset: (dx: Float, dy: Float) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit
) {
    val accent = RiderPalette.accentFor(binding.targetPackage)
    val preset = DeliveryPreset.fromName(binding.preset)
    val presetText = presetLabel(preset).takeIf { it.isNotEmpty() }
    val actionName = presetText ?: actionLabel(binding.actionType)
    val triggerName = triggerLabel(binding.button)
    val pressName = pressLabel(binding.pressType)
    val targetSummary = targetSummaryText(binding)

    var showMenu by remember(binding.id) { mutableStateOf(false) }
    var dragging by remember(binding.id) { mutableStateOf(false) }
    var dragOffsetX by remember(binding.id) { mutableStateOf(0f) }
    var dragOffsetY by remember(binding.id) { mutableStateOf(0f) }

    val isDisabled = !binding.enabled

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 2f else 0f)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .onSizeChanged { onHeightMeasured(it.height.toFloat()) }
                .graphicsLayer {
                    translationX = if (dragging) dragOffsetX else 0f
                    translationY = if (dragging) dragOffsetY else 0f
                }
                .zIndex(if (dragging) 2f else 0f)
                .pointerInput(binding.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            showMenu = false
                            dragging = true
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffsetX += amount.x
                            dragOffsetY += amount.y
                        },
                        onDragEnd = {
                            val dx = dragOffsetX
                            val dy = dragOffsetY
                            dragging = false
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                            if (dx != 0f || dy != 0f) onMoveOffset(dx, dy)
                        },
                        onDragCancel = {
                            dragging = false
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                        }
                    )
                }
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = { showMenu = true }
                ),
            shape = TileShape,
            colors = CardDefaults.cardColors(
                containerColor = if (isDisabled) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            border = BorderStroke(
                1.dp,
                if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 대상 앱 색상 점
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(accent, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = triggerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (binding.pressType != com.jdene.riderremote.data.PressType.SINGLE) {
                        Text(
                            text = pressName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = actionName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isDisabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = targetSummary,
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

        // 타일 길게 누르기 메뉴
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_edit)) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = { showMenu = false; onEdit() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.home_macro_menu_copy)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                onClick = { showMenu = false; onDuplicate() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_test)) },
                leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                onClick = { showMenu = false; onTest() }
            )
            if (indexInGroup > 0) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.board_move_earlier)) },
                    onClick = { showMenu = false; onMoveEarlier() }
                )
            }
            if (indexInGroup < groupSize - 1) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.board_move_later)) },
                    onClick = { showMenu = false; onMoveLater() }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = { showMenu = false; onDelete() }
            )
        }
    }
}