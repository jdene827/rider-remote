package com.jdene.riderremote.ui

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.jdene.riderremote.BuildConfig
import com.jdene.riderremote.R
import com.jdene.riderremote.ads.HomeBannerAd
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.GroupStateBus
import com.jdene.riderremote.data.KeyFilterMode
import com.jdene.riderremote.data.LastKeyReport
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.VisualStyle
import com.jdene.riderremote.ui.theme.RiderPalette

private val PillShape = RoundedCornerShape(999.dp)
private val CardShape = RoundedCornerShape(16.dp)
private val ButtonShape = RoundedCornerShape(14.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    batteryOptimizationExempt: Boolean,
    remoteEnabled: Boolean,
    showExecutionVisual: Boolean,
    visualStyle: VisualStyle,
    remoteDeviceName: String,
    keyFilterMode: KeyFilterMode,
    lastKey: LastKeyReport?,
    bindings: List<MacroBinding>,
    groups: List<MacroGroup>,
    collapsedGroupIds: Set<String>,
    draftStart: ScreenPoint?,
    draftEnd: ScreenPoint?,
    lastBackupAtMillis: Long,
    onOpenAccessibility: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onShowAim: () -> Unit,
    onOpenRemoteDevicePicker: () -> Unit,
    onOpenKeyFilterPicker: () -> Unit,
    onClearLastKey: () -> Unit,
    onAddNewMacro: () -> Unit,
    onQuickAdd: () -> Unit = {},
    onEditMacro: (MacroBinding) -> Unit,
    onDuplicate: (MacroBinding) -> Unit,
    onTestMacro: (MacroBinding) -> Unit,
    onDelete: (String) -> Unit,
    onToggleRemote: (Boolean) -> Unit,
    onToggleExecutionVisual: (Boolean) -> Unit,
    onOpenVisualStyle: () -> Unit,
    onToggleGroup: (String, Boolean) -> Unit,
    onToggleGroupCollapsed: (String) -> Unit,
    onOpenGroupManager: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onMoveMacro: (groupId: String, fromIndex: Int, toIndex: Int) -> Unit = { _, _, _ -> }
) {
    val groupRevision by GroupStateBus.revision.collectAsState()
    LaunchedEffect(groupRevision) {
        // GroupStateBus 갱신 시 recomposition 유도
    }

    val orderedGroups = remember(groups, groupRevision) {
        val distinct = groups.ifEmpty { listOf(MacroGroup.default()) }.distinctBy { it.id }
        val defaultGroup = distinct.firstOrNull { it.id == MacroGroup.DEFAULT_ID }
            ?: MacroGroup.default()
        val others = distinct.filter { it.id != MacroGroup.DEFAULT_ID }
        listOf(defaultGroup) + others
    }
    val knownGroupIds = remember(orderedGroups) { orderedGroups.map { it.id }.toSet() }
    val bindingsByGroup = remember(bindings, knownGroupIds) {
        bindings.groupBy { binding ->
            if (binding.groupId in knownGroupIds) binding.groupId else MacroGroup.DEFAULT_ID
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            // 1.1.0: 홈 화면 맨 아래 배너 광고.
            // 스크롤되는 본문과 분리된 독립 영역이라 매크로 카드·버튼 배치와 조준점 좌표에 영향을 주지 않고,
            // 광고를 못 받으면 높이가 0이 되어 빈 자리도 남기지 않습니다.
            HomeBannerAd()
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_title),
                            fontWeight = FontWeight.Bold
                        )
                        VersionPill()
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 상단 상태 요약 칩 — 권한 상태를 한눈에
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(label = stringResource(R.string.home_status_accessibility), on = accessibilityEnabled)
                StatusPill(label = stringResource(R.string.home_status_overlay), on = overlayAllowed)
                StatusPill(label = stringResource(R.string.home_status_visual), on = showExecutionVisual && overlayAllowed)
            }

            // 1.1.1: 이 앱은 외부 블루투스 리모콘/스위치가 있어야 동작한다는 필수 안내
            RequiredRemoteBanner()

            if (!accessibilityEnabled || !overlayAllowed) {
                PermissionBanner(
                    accessibilityEnabled = accessibilityEnabled,
                    overlayAllowed = overlayAllowed,
                    onOpenAccessibility = onOpenAccessibility,
                    onOpenOverlayPermission = onOpenOverlayPermission
                )
            } else {
                CompactPermissionRow(onOpenSettings = onOpenAccessibility)
            }

            // 배터리 최적화 제외('제한 없음') — 절전으로 접근성 서비스가 잠들면 리모콘이 끊깁니다.
            BatteryOptimizationCard(
                exempt = batteryOptimizationExempt,
                onOpenSettings = onOpenBatterySettings
            )

            // 빠른 제어 — 스위치·기기 지정을 한 카드에 타일 형태로
            Card(
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    SwitchTile(
                        title = stringResource(R.string.home_tile_remote_enabled_title),
                        description = stringResource(R.string.home_tile_remote_enabled_desc),
                        checked = remoteEnabled,
                        onCheckedChange = onToggleRemote
                    )
                    TileDivider()
                    SwitchTile(
                        title = stringResource(R.string.home_tile_visual_enabled_title),
                        description = stringResource(
                            if (overlayAllowed) {
                                R.string.home_tile_visual_enabled_desc_allowed
                            } else {
                                R.string.home_tile_visual_enabled_desc_denied
                            }
                        ),
                        checked = showExecutionVisual && overlayAllowed,
                        enabled = overlayAllowed,
                        onCheckedChange = onToggleExecutionVisual
                    )
                    // 0.2.7: 시각화가 꺼져 있어도 모양을 미리 맞춰 둘 수 있게 항상 눌립니다.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp, top = 2.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .background(Color(visualStyle.colorArgb).copy(alpha = 0.85f), CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_visual_style_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = visualSummary(visualStyle),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(onClick = onOpenVisualStyle, shape = ButtonShape) {
                            Text(stringResource(R.string.home_visual_style_customize))
                        }
                    }
                    TileDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_tile_device_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (remoteDeviceName.isBlank()) {
                                    stringResource(R.string.home_tile_device_all)
                                } else {
                                    remoteDeviceName
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenRemoteDevicePicker,
                            shape = ButtonShape
                        ) {
                            Text(stringResource(R.string.home_tile_device_select))
                        }
                    }
                    TileDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_tile_filter_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = keyFilterLabel(keyFilterMode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenKeyFilterPicker,
                            shape = ButtonShape
                        ) {
                            Text(stringResource(R.string.home_tile_filter_change))
                        }
                    }
                }
            }

            // 리모콘 키 진단 — 리모콘을 눌렀을 때 앱이 키를 받았는지, 왜 넘어갔는지 바로 보이게
            LastKeyCard(lastKey = lastKey, onClear = onClearLastKey)

            // 주 액션 두 개
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    enabled = overlayAllowed,
                    shape = ButtonShape,
                    onClick = onShowAim
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.home_aim_button), fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = ButtonShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    onClick = onAddNewMacro
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.home_add_macro_button), fontWeight = FontWeight.SemiBold)
                }
            }

            // 마지막 좌표
            Surface(
                shape = ButtonShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_draft_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (draftStart == null) {
                                stringResource(R.string.home_draft_empty)
                            } else {
                                val startText = stringResource(
                                    R.string.home_draft_start,
                                    draftStart.x.toInt(),
                                    draftStart.y.toInt()
                                )
                                val endText = draftEnd?.let {
                                    "  " + stringResource(
                                        R.string.home_draft_end,
                                        it.x.toInt(),
                                        it.y.toInt()
                                    ).trimStart()
                                } ?: ""
                                startText + endText
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (draftStart == null) FontWeight.Normal else FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_macro_list_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_macro_count, bindings.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenGroupManager) {
                    Text(
                        text = stringResource(R.string.home_group_manage),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (bindings.isEmpty()) {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_macro_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.home_macro_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // 1.1.4: 롱프레스 메뉴 및 드래그 순서 이동 안내 문구
                Text(
                    text = stringResource(R.string.home_macro_hint_long_press),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.home_macro_drag_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.home_macro_guide_apps),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                orderedGroups.forEach { group ->
                    // 1.1.4: 사용자가 정한 저장 순서를 그대로 유지합니다.
                    val groupBindings = bindingsByGroup[group.id].orEmpty()
                    val collapsed = group.id in collapsedGroupIds
                    val cardHeights = remember(group.id) { mutableStateMapOf<Int, Float>() }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GroupHeader(
                                group = group,
                                macroCount = groupBindings.size,
                                collapsed = collapsed,
                                onToggleCollapsed = { onToggleGroupCollapsed(group.id) },
                                onToggleEnabled = { enabled -> onToggleGroup(group.id, enabled) }
                            )
                            if (!collapsed) {
                                groupBindings.forEachIndexed { index, binding ->
                                    MacroCard(
                                        binding = binding,
                                        indexInGroup = index,
                                        groupSize = groupBindings.size,
                                        onHeightMeasured = { i, h -> cardHeights[i] = h },
                                        onMove = { from, offsetY ->
                                            val to = resolveTargetIndex(from, offsetY, groupBindings.size, cardHeights)
                                            if (to != from) onMoveMacro(group.id, from, to)
                                        },
                                        onEdit = { onEditMacro(binding) },
                                        onDuplicate = { onDuplicate(binding) },
                                        onTest = { onTestMacro(binding) },
                                        onDelete = { onDelete(binding.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            BackupCard(
                macroCount = bindings.size,
                lastBackupAtMillis = lastBackupAtMillis,
                onExport = onExportBackup,
                onImport = onImportBackup
            )
            Text(
                text = stringResource(R.string.home_macro_guide_aim),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.home_macro_guide_presets),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GroupHeader(
    group: MacroGroup,
    macroCount: Int,
    collapsed: Boolean,
    onToggleCollapsed: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    val toggleDesc = stringResource(R.string.home_group_toggle)
    val arrowDesc = stringResource(
        if (collapsed) R.string.home_group_expand else R.string.home_group_collapse
    )
    val nameColor = if (group.enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val countColor = if (group.enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = ButtonShape,
        color = Color.Transparent,
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleCollapsed)
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleCollapsed) {
                Icon(
                    imageVector = if (collapsed) {
                        Icons.Filled.KeyboardArrowDown
                    } else {
                        Icons.Filled.KeyboardArrowUp
                    },
                    contentDescription = arrowDesc,
                    tint = nameColor
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = groupDisplayName(group),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = nameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (group.autoToggleByApp && group.packageNames.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.group_auto_pill),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f),
                                    PillShape
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_group_count, macroCount),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = countColor
                    )
                }
                if (group.packageNames.isNotEmpty()) {
                    Text(
                        text = group.packageLabels.ifEmpty { group.packageNames }.joinToString(", "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = group.enabled,
                onCheckedChange = onToggleEnabled,
                modifier = Modifier.semantics { contentDescription = toggleDesc }
            )
        }
    }
}

@Composable
private fun VersionPill() {
    val version = BuildConfig.VERSION_NAME.removeSuffix("-debug")
    Text(
        text = "v$version",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                shape = PillShape
            )
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

@Composable
private fun StatusPill(label: String, on: Boolean) {
    val color = if (on) RiderPalette.Mint else MaterialTheme.colorScheme.onSurfaceVariant
    val stateText = stringResource(if (on) R.string.common_on else R.string.common_off)
    Row(
        modifier = Modifier
            .background(color.copy(alpha = if (on) 0.14f else 0.08f), PillShape)
            .border(1.dp, color.copy(alpha = 0.35f), PillShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$label $stateText",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** 0.2.5: 마지막으로 받은 리모콘 키와 처리 결과(통과·차단)를 한 카드에 보여 줍니다. */
@Composable
private fun LastKeyCard(lastKey: LastKeyReport?, onClear: () -> Unit) {
    Surface(
        shape = ButtonShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.diag_card_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (lastKey != null) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.common_clear), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (lastKey == null) {
                Text(
                    text = "${stringResource(R.string.diag_empty)}\n${stringResource(R.string.home_diag_empty_hint)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.diag_key_format,
                        lastKey.keyName,
                        deviceText(lastKey),
                        timeText(lastKey.atMillis)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = lastKey.verdict,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lastKey.passed) RiderPalette.Mint else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun deviceText(report: LastKeyReport): String {
    val name = report.deviceName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.diag_device_none)
    val kind = when {
        report.external -> stringResource(R.string.diag_device_external)
        report.virtualDevice -> stringResource(R.string.diag_device_virtual)
        else -> stringResource(R.string.diag_device_unknown)
    }
    return "$name · $kind"
}

private fun timeText(atMillis: Long): String = DateFormat.format("HH:mm:ss", atMillis).toString()

/**
 * 1.1.1: 외부 블루투스 리모콘/스위치가 없으면 이 앱이 아무 것도 하지 않는다는 필수 안내입니다.
 *
 * 홈 화면 맨 위(상태 칩 바로 아래)에 카드 하나로 두어 눈에 띄게 하면서도, 권한 안내·기기 지정
 * 카드처럼 동작을 가로막지 않습니다.
 */
@Composable
private fun RequiredRemoteBanner() {
    Surface(
        shape = ButtonShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_required_remote_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.home_required_remote_message),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.home_required_remote_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionBanner(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenOverlayPermission: () -> Unit
) {
    Card(
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_permissions_warning_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!accessibilityEnabled) {
                PermissionLine(
                    title = stringResource(R.string.home_permissions_accessibility_title),
                    description = stringResource(R.string.home_permissions_accessibility_desc),
                    actionLabel = stringResource(R.string.home_permissions_turn_on),
                    onAction = onOpenAccessibility
                )
            }
            if (!overlayAllowed) {
                PermissionLine(
                    title = stringResource(R.string.home_permissions_overlay_title),
                    description = stringResource(R.string.home_permissions_overlay_desc),
                    actionLabel = stringResource(R.string.home_permissions_turn_on),
                    onAction = onOpenOverlayPermission
                )
            }
        }
    }
}

@Composable
private fun PermissionLine(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FilledTonalButton(onClick = onAction, shape = ButtonShape) {
            Text(actionLabel)
        }
    }
}

/** 권한이 모두 켜져 있을 때: 상태 카드 대신 한 줄로 접어 스크롤을 줄입니다. */
@Composable
private fun CompactPermissionRow(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ButtonShape
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ButtonShape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Check,
            contentDescription = null,
            tint = RiderPalette.Mint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.home_permissions_all_on),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onOpenSettings) {
            Text(stringResource(R.string.common_settings), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SwitchTile(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun TileDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MacroCard(
    binding: MacroBinding,
    indexInGroup: Int,
    groupSize: Int,
    onHeightMeasured: (index: Int, heightPx: Float) -> Unit,
    onMove: (fromIndex: Int, offsetYPx: Float) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = RiderPalette.accentFor(binding.targetPackage)
    val preset = DeliveryPreset.fromName(binding.preset)
    val presetText = presetLabel(preset).takeIf { it.isNotEmpty() }
    val buttonText = triggerLabel(binding.button)
    val pressText = pressLabel(binding.pressType)
    val targetSummary = targetSummaryText(binding)

    // 1.1.4: 롱프레스 메뉴 상태와 드래그 순서 이동 상태
    var showMenu by remember(binding.id) { mutableStateOf(false) }
    var dragging by remember(binding.id) { mutableStateOf(false) }
    var dragOffsetY by remember(binding.id) { mutableStateOf(0f) }
    var cardHeightPx by remember(binding.id) { mutableStateOf(0f) }
    val dragHandleDesc = stringResource(R.string.home_macro_drag_handle)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 1f else 0f)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged {
                    cardHeightPx = it.height.toFloat()
                    onHeightMeasured(indexInGroup, it.height.toFloat())
                }
                .graphicsLayer { translationY = if (dragging) dragOffsetY else 0f }
                .zIndex(if (dragging) 1f else 0f)
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = { showMenu = true }
                ),
            shape = CardShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp)
            ) {
                Row {
                    AppBadge(
                        targetPackage = binding.targetPackage,
                        targetLabel = binding.targetLabel,
                        accent = accent
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PillTag("$buttonText · $pressText")
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = targetSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = actionTitle(binding, presetText),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (presetText != null) {
                            Text(
                                text = stringResource(R.string.home_preset_tag, presetText),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = detailText(binding),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // 1.1.4: 오른쪽 순서 바꾸기 손잡이 (드래그 중 스크롤/롱프레스와 겹치지 않게 consume)
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 34.dp, height = 48.dp)
                            .semantics { contentDescription = dragHandleDesc }
                            .pointerInput(binding.id, indexInGroup, groupSize) {
                                detectDragGestures(
                                    onDragStart = {
                                        showMenu = false
                                        dragging = true
                                        dragOffsetY = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffsetY += amount.y
                                    },
                                    onDragEnd = {
                                        val offset = dragOffsetY
                                        dragging = false
                                        dragOffsetY = 0f
                                        if (offset != 0f) onMove(indexInGroup, offset)
                                    },
                                    onDragCancel = {
                                        dragging = false
                                        dragOffsetY = 0f
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        DragHandleBars(tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onTest) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.home_macro_run_now), style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = onEdit) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.common_edit), style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.common_delete),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // 1.1.4: 카드 길게 눌렀을 때 뜨는 복사·편집·삭제 메뉴
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.home_macro_menu_copy)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                onClick = { showMenu = false; onDuplicate() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_edit)) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = { showMenu = false; onEdit() }
            )
            DropdownMenuItem(
                text = {
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                },
                leadingIcon = {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = { showMenu = false; onDelete() }
            )
        }
    }
}

// 1.1.4: 추가 아이콘 의존성 없이 막대 3개로 그린 순서 이동 손잡이
@Composable
private fun DragHandleBars(tint: Color) {
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(width = 14.dp, height = 2.dp)
                    .background(tint.copy(alpha = 0.75f), RoundedCornerShape(1.dp))
            )
        }
    }
}

@Composable
private fun actionTitle(binding: MacroBinding, presetText: String?): String = when (binding.actionType) {
    ActionType.TAP -> stringResource(R.string.home_action_title_tap)
    ActionType.SWIPE -> stringResource(R.string.home_action_title_swipe, binding.durationMs)
    ActionType.AUTO_TEXT -> stringResource(
        R.string.home_action_title_auto_text,
        presetText ?: actionLabel(ActionType.AUTO_TEXT)
    )
    ActionType.LAUNCH_APP -> stringResource(R.string.home_action_title_launch, launchName(binding))
    ActionType.BACK -> stringResource(R.string.home_action_title_back)
}

@Composable
private fun launchName(binding: MacroBinding): String =
    binding.launchLabel?.takeIf { it.isNotBlank() }
        ?: binding.launchPackage?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.home_launch_unset)

@Composable
private fun detailText(binding: MacroBinding): String = when (binding.actionType) {
    ActionType.SWIPE -> {
        val coords = stringResource(
            R.string.home_detail_swipe_coords,
            binding.start.x.toInt(),
            binding.start.y.toInt(),
            binding.end.x.toInt(),
            binding.end.y.toInt()
        )
        val preset = DeliveryPreset.fromName(binding.preset)
        val looksDiagonal = kotlin.math.abs(binding.end.x - binding.start.x) > 2f
        if (preset?.isVerticalSheetSwipe == true && looksDiagonal) {
            // 0.2.6: 0.2.5까지 저장된 대각선 스와이프를 바로 알 수 있게.
            "$coords\n${stringResource(R.string.home_detail_swipe_diagonal_hint)}"
        } else {
            coords
        }
    }
    ActionType.TAP -> stringResource(
        R.string.home_detail_tap_coords,
        binding.start.x.toInt(),
        binding.start.y.toInt()
    )
    ActionType.AUTO_TEXT -> {
        val keywordText = if (binding.keywords.isEmpty()) {
            stringResource(R.string.common_none)
        } else {
            binding.keywords.joinToString(", ")
        }
        stringResource(R.string.home_detail_auto_text, keywordText)
    }
    ActionType.LAUNCH_APP -> {
        val pkg = binding.launchPackage?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.home_launch_pkg_unset)
        stringResource(R.string.home_detail_launch_app, launchName(binding), pkg)
    }
    ActionType.BACK -> stringResource(R.string.home_detail_back)
}

@Composable
private fun AppBadge(targetPackage: String?, targetLabel: String?, accent: Color) {
    val letter = when {
        targetPackage == null -> stringResource(R.string.home_badge_all)
        !targetLabel.isNullOrBlank() -> targetLabel.trim().take(1).uppercase()
        else -> targetPackage.substringAfterLast('.').take(1).uppercase().ifEmpty {
            stringResource(R.string.home_badge_all)
        }
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(accent.copy(alpha = 0.16f), CircleShape)
            .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun PillTag(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                PillShape
            )
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

/**
 * 1.1.0: 매크로 목록 아래 백업 카드.
 *
 * 매크로·화면 설정을 JSON 파일 하나로 내보내고, 새 폰에서 그대로 불러올 수 있게 합니다.
 * 파일이 기기에만 남으므로 서버·계정이 필요 없습니다.
 */
@Composable
private fun BackupCard(
    macroCount: Int,
    lastBackupAtMillis: Long,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    Card(
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.home_backup_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.home_backup_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (lastBackupAtMillis > 0L) {
                    stringResource(
                        R.string.home_backup_last,
                        backupTimeText(lastBackupAtMillis),
                        macroCount
                    )
                } else {
                    stringResource(R.string.home_backup_never, macroCount)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    shape = ButtonShape,
                    onClick = onExport
                ) {
                    Text(stringResource(R.string.home_backup_export), fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    shape = ButtonShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    onClick = onImport
                ) {
                    Text(stringResource(R.string.home_backup_import), fontWeight = FontWeight.SemiBold)
                }
            }
            Text(
                text = stringResource(R.string.home_backup_file_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun backupTimeText(atMillis: Long): String =
    DateFormat.format("MM-dd HH:mm", atMillis).toString()

private fun resolveTargetIndex(
    fromIndex: Int,
    offsetY: Float,
    groupSize: Int,
    heights: Map<Int, Float>
): Int {
    if (offsetY == 0f || groupSize <= 1) return fromIndex
    var index = fromIndex
    var remaining = offsetY
    if (remaining > 0f) {
        while (index < groupSize - 1) {
            val height = heights[index] ?: return index
            if (height <= 1f) return index
            if (remaining >= height / 2f) {
                remaining -= height
                index++
            } else break
        }
    } else {
        while (index > 0) {
            val height = heights[index] ?: return index
            if (height <= 1f) return index
            if (-remaining >= height / 2f) {
                remaining += height
                index--
            } else break
        }
    }
    return index
}