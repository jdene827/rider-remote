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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.jdene.riderremote.R
import com.jdene.riderremote.data.BoardLayout
import com.jdene.riderremote.data.BoardSlot
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.KeyFilterMode
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.RegisteredKey
import com.jdene.riderremote.data.RewardStore
import com.jdene.riderremote.data.SlotKeyChoice
import com.jdene.riderremote.data.SlotShape
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.data.VisualStyle
import com.jdene.riderremote.ui.theme.RiderRemoteTitleTile
import com.jdene.riderremote.ui.theme.RiderSwitch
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
 *
 * 1.2.3
 * - **슬롯 하나 = 리모콘 키 하나 고정**. 키가 없는 빈 슬롯을 누르면 먼저 키를 고르게 하고,
 *   키가 있는 슬롯은 바로 `한 번/두 번/세 번/길게` 동작 화면을 엽니다.
 * - 격자를 12칸으로 키워, 격자에 그리는 선과 드래그·크기 조절 스냅 단위를 같게 맞췄습니다.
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
    onEditMacro: (binding: MacroBinding, slotId: String?, keyCode: Int?, pressType: PressType?) -> Unit,
    onTestMacro: (MacroBinding) -> Unit,
    onDeleteMacro: (String) -> Unit,
    // 1.2.3: 슬롯에 리모콘 키를 정하거나 해제합니다. (중복 키·실패면 false)
    onAssignSlotKey: (slotId: String, choice: SlotKeyChoice) -> Boolean,
    onDetachSlotKey: (slotId: String) -> Unit,
    registeredKeys: List<RegisteredKey> = emptyList(),
    // 1.2.10: 보상형 광고로 여는 잠금 해제 — 무료 버튼 상한(기본 5 + 광고로 늘린 수)과
    //         광고로 열어 둔 누름 방식(두 번·세 번·길게).
    allowedSlotCount: Int = RewardStore.FREE_SLOT_LIMIT,
    unlockedPressTypes: Set<PressType> = emptySet(),
    // 1.2.10: 잠긴 버튼/동작을 쓰려 할 때 광고 안내를 띄우고, 시청을 마치면 onGranted 를 부릅니다.
    onRequestSlotUnlock: (() -> Unit) -> Unit = { it() },
    onRequestPressUnlock: (PressType, () -> Unit) -> Unit = { _, onGranted -> onGranted() },
    // 1.2.14 v10: 설정 탭에서 보드 탭 `리모콘 설정` 다이얼로그로 옮긴 리모콘 동작 옵션
    remoteEnabled: Boolean = true,
    showExecutionVisual: Boolean = false,
    visualStyle: VisualStyle = VisualStyle(),
    remoteDeviceName: String = "",
    keyFilterMode: KeyFilterMode = KeyFilterMode.INCLUDE_VIRTUAL,
    onToggleRemote: (Boolean) -> Unit = {},
    onToggleExecutionVisual: (Boolean) -> Unit = {},
    onOpenVisualStyle: () -> Unit = {},
    onOpenRemoteDevicePicker: () -> Unit = {},
    onOpenKeyFilterPicker: () -> Unit = {}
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
    /** 1.2.3: 이 슬롯에 쓸 리모콘 키를 고르는 중인 슬롯 */
    var keySlotId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var appPickerOpen by remember { mutableStateOf(false) }
    // 1.2.14 v10: 리모콘 설정 다이얼로그(리모콘 켜기·시각화·기기 지정·키 필터)
    var remoteSettingsOpen by remember { mutableStateOf(false) }
    val effectiveGroupId = if (selectedGroupId in knownGroupIds) selectedGroupId else MacroGroup.DEFAULT_ID
    /** 1.2.4: 지금 고른 앱 칩 — 그룹 색과 이름을 슬롯·다이얼로그에 씁니다. */
    val activeGroup = remember(orderedGroups, effectiveGroupId) {
        orderedGroups.firstOrNull { it.id == effectiveGroupId }
    }
    /** 1.2.7: 매크로 줄 앞 점의 기본(공통) 색 — 상단 `앱미지정` 칩의 점 색과 같게 맞춥니다. */
    val commonColor = groupChipColor(
        orderedGroups.firstOrNull { it.id == MacroGroup.DEFAULT_ID } ?: MacroGroup.default()
    )
    /** 1.2.8: 앱 칩 전용 매크로의 점 색 — targetPackage 가 비어 있어도 그 앱 칩의 색을 씁니다. */
    val activeGroupColor = if (effectiveGroupId != MacroGroup.DEFAULT_ID && activeGroup != null) {
        groupChipColor(activeGroup)
    } else {
        null
    }

    val bindingsById = remember(bindings) { bindings.associateBy { it.id } }
    val context = LocalContext.current
    val overlapMessage = stringResource(R.string.board_overlap_blocked)
    val sortDoneMessage = stringResource(R.string.board_sort_done)

    /**
     * 그 슬롯(버튼)에 붙은 동작들 — 한 번·두 번·세 번·길게 순서.
     *
     * 1.2.5: 앱 칩을 골랐을 때 그 앱에 **없는 누름 방식**은 앱미지정(공통) 동작을 그대로
     * 물려받아 보여 줍니다. 예전에는 이 앱 전용 동작이 하나라도 있으면 공통 동작을
     * 통째로 감춰, `2번만 전용`으로 바꾸면 `1번`이 보드에서 사라졌습니다.
     */
    fun macrosForSlot(slotId: String): List<MacroBinding> {
        fun resolve(groupId: String): List<MacroBinding> =
            activeLayout.macroIdsFor(groupId, slotId).mapNotNull { bindingsById[it] }

        val own = resolve(effectiveGroupId).distinctBy { it.pressType }
        if (effectiveGroupId == MacroGroup.DEFAULT_ID) {
            return own.sortedBy { it.pressType.ordinal }
        }
        val ownPressTypes = own.map { it.pressType }.toSet()
        val inherited = resolve(MacroGroup.DEFAULT_ID)
            .filter { it.pressType !in ownPressTypes }
            .distinctBy { it.pressType }
        return (own + inherited).sortedBy { it.pressType.ordinal }
    }

    /** 이 앱(그룹)이 슬롯에서 직접 가진 동작 id. 앱미지정 칩이면 빈 집합입니다. */
    fun ownMacroIds(slotId: String): Set<String> =
        if (effectiveGroupId == MacroGroup.DEFAULT_ID) {
            emptySet()
        } else {
            activeLayout.macroIdsFor(effectiveGroupId, slotId).toSet()
        }

    /** 그 동작이 이 앱 전용인지(앱미지정에서 물려받은 공통 동작이면 false). */
    fun isAppOwned(slotId: String, macro: MacroBinding): Boolean =
        effectiveGroupId == MacroGroup.DEFAULT_ID || macro.id in ownMacroIds(slotId)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1.2.16: 딥 네이비·바이올렛 테두리 타일 + 9번 앱 아이콘 원본 리모콘 이미지(원본 색 그대로)
                        RiderRemoteTitleTile(size = 30.dp, corner = 9.dp) {
                            Icon(
                                painter = painterResource(R.drawable.ic_board_remote_v9),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.board_title),
                            fontWeight = FontWeight.Bold
                        )
                    }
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
                                color = RiderPalette.Mint,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        TextButton(onClick = { remoteSettingsOpen = true }) {
                            Text(
                                text = stringResource(R.string.board_remote_settings),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = onOpenKeyRegister) {
                            Text(
                                text = stringResource(R.string.board_key_register),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = onStartDecorating) {
                            Text(
                                text = stringResource(R.string.board_decorate),
                                color = RiderPalette.Mint,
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
                    text = stringResource(R.string.board_decorate_hint) + " · " +
                        stringResource(
                            R.string.board_slot_count,
                            activeLayout.slots.size,
                            allowedSlotCount
                        ),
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
                            // 1.2.7: 앱미지정에서 물려받은 동작은 줄 앞 점을 공통 색으로 찍습니다.
                            val borrowedIds = if (effectiveGroupId == MacroGroup.DEFAULT_ID) {
                                emptySet()
                            } else {
                                macros.filterNot { isAppOwned(slot.slotId, it) }.map { it.id }.toSet()
                            }
                            // 1.2.4: 이 앱 전용으로 만든 동작이면 그 앱 칩의 색을 슬롯에 입힙니다.
                            val appOwned = slotOwnedByApp(slot.slotId) &&
                                effectiveGroupId != MacroGroup.DEFAULT_ID
                            val appColor = if (appOwned) {
                                activeGroup?.colorArgb?.let { Color(it) }
                            } else {
                                null
                            }
                            key(slot.slotId) {
                                BoardSlotView(
                                    slot = slot,
                                    macros = macros,
                                    borrowedIds = borrowedIds,
                                    isDefaultChip = effectiveGroupId == MacroGroup.DEFAULT_ID,
                                    commonColor = commonColor,
                                    appGroupColor = activeGroupColor,
                                    cellDp = cellDp,
                                    cellPx = cellPx,
                                    decorating = decorating,
                                    selected = decorating && selectedSlotId == slot.slotId,
                                    appColor = appColor,
                                    onSelect = { selectedSlotId = slot.slotId },
                                    onTap = {
                                        if (decorating) {
                                            selectedSlotId = slot.slotId
                                        } else if (slot.keyCode == null) {
                                            // 1.2.3: 빈 슬롯은 먼저 이 슬롯이 쓸 리모콘 키를 한 개 정합니다.
                                            keySlotId = slot.slotId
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
                        // 1.2.10: 무료 버튼 상한(기본 5개 + 광고로 늘린 수)에 닿았으면
                        //         먼저 보상형 광고 안내를 띄우고, 시청을 마치면 슬롯을 하나 더 놓습니다.
                        val addSlotNow: () -> Unit = {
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
                        if (activeLayout.slots.size >= allowedSlotCount) {
                            onRequestSlotUnlock(addSlotNow)
                        } else {
                            addSlotNow()
                        }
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

    // 1.2.3: 빈 슬롯(키 미등록)에서 먼저 이 슬롯의 리모콘 키를 정합니다.
    val keySlot = activeLayout.slot(keySlotId)
    if (keySlot != null) {
        val usedKeys = activeLayout.slots
            .filter { it.slotId != keySlot.slotId }
            .mapNotNull { it.keyCode }
            .toSet()
        val currentLabel = keySlot.keyCode?.let { code -> slotKeyText(code, keySlot.keyLabel) }
        SlotKeyDialog(
            slotLabel = currentLabel,
            registeredKeys = registeredKeys,
            usedKeyCodes = usedKeys,
            onSelect = { choice ->
                if (onAssignSlotKey(keySlot.slotId, choice)) {
                    keySlotId = null
                    // 키가 정해지면 바로 `한 번/두 번/세 번/길게` 동작 화면으로 이어집니다.
                    actionsSlotId = keySlot.slotId
                }
            },
            onClearKey = if (keySlot.keyCode != null) {
                {
                    keySlotId = null
                    actionsSlotId = null
                    onDetachSlotKey(keySlot.slotId)
                }
            } else {
                null
            },
            onDismiss = { keySlotId = null }
        )
    }

    val actionsSlot = activeLayout.slot(actionsSlotId)
    if (actionsSlot != null) {
        val slotMacros = macrosForSlot(actionsSlot.slotId)
        val isDefaultChip = effectiveGroupId == MacroGroup.DEFAULT_ID
        val ownIds = ownMacroIds(actionsSlot.slotId)
        // 1.2.3: 이 슬롯이 들고 있는 키 하나가 모든 동작의 키입니다.
        val keyCode = actionsSlot.keyCode
        val isAppGroup = effectiveGroupId != MacroGroup.DEFAULT_ID
        ButtonActionsDialog(
            keyLabel = keyCode?.let { code -> slotKeyText(code, actionsSlot.keyLabel) }
                ?: stringResource(R.string.board_slot_no_key),
            appName = if (isAppGroup) activeGroup?.let { groupDisplayName(it) } else null,
            appColor = if (isAppGroup) activeGroup?.colorArgb?.let { Color(it) } else null,
            macros = slotMacros,
            // 1.2.5: 누름 방식마다 이 앱 전용인지(공통에서 물려받았는지)를 구분합니다.
            appOwnIds = ownIds,
            sharedBadgeEnabled = !isDefaultChip,
            unlockedPressTypes = unlockedPressTypes,
            onRequestPressUnlock = { press, onGranted ->
                actionsSlotId = null
                onRequestPressUnlock(press, onGranted)
            },
            onChangeKey = {
                actionsSlotId = null
                keySlotId = actionsSlot.slotId
            },
            onAdd = { press ->
                actionsSlotId = null
                onCreateMacro(effectiveGroupId, actionsSlot.slotId, press, keyCode)
            },
            onEdit = { binding ->
                actionsSlotId = null
                onEditMacro(binding, actionsSlot.slotId, keyCode, binding.pressType)
            },
            onTest = { binding -> onTestMacro(binding) },
            onClearPress = { binding ->
                // 1.2.5: 이 앱 전용 동작만 랩니다. 공통(앱미지정) 동작은 이 화면에서 지우지 않습니다.
                if (isDefaultChip || binding.id in ownIds) {
                    onClearPress(effectiveGroupId, actionsSlot.slotId, binding.id)
                }
            },
            onMakeForApp = if (isDefaultChip) {
                null
            } else {
                { press ->
                    actionsSlotId = null
                    onCreateMacro(effectiveGroupId, actionsSlot.slotId, press, keyCode)
                }
            },
            onClearAll = {
                if (isDefaultChip || ownIds.isNotEmpty()) {
                    onClearSlot(effectiveGroupId, actionsSlot.slotId)
                }
            },
            onDeleteAll = { confirmDeleteAll = true },
            onDismiss = { actionsSlotId = null }
        )
    }

    if (confirmDeleteAll) {
        // 1.2.5: 앱 칩에서는 이 앱 전용 동작만 지웁니다(공통 동작은 보호).
        val targets = actionsSlot?.let { slot ->
            val all = macrosForSlot(slot.slotId)
            if (effectiveGroupId == MacroGroup.DEFAULT_ID) {
                all
            } else {
                val ownIds = ownMacroIds(slot.slotId)
                all.filter { it.id in ownIds }
            }
        }.orEmpty()
        if (targets.isNotEmpty()) {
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

    // 1.2.14 v10: 설정 탭에서 보드 탭으로 옮긴 `리모콘 설정` 다이얼로그
    if (remoteSettingsOpen) {
        AlertDialog(
            onDismissRequest = { remoteSettingsOpen = false },
            title = {
                Text(
                    text = stringResource(R.string.board_remote_settings_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_tile_remote_enabled_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.home_tile_remote_enabled_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RiderSwitch(checked = remoteEnabled, onCheckedChange = onToggleRemote)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_tile_visual_enabled_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(
                                    if (overlayAllowed) {
                                        R.string.home_tile_visual_enabled_desc_allowed
                                    } else {
                                        R.string.home_tile_visual_enabled_desc_denied
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = visualSummary(visualStyle),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        RiderSwitch(
                            checked = showExecutionVisual && overlayAllowed,
                            enabled = overlayAllowed,
                            onCheckedChange = onToggleExecutionVisual
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenVisualStyle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.home_visual_style_customize))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_tile_device_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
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
                        OutlinedButton(onClick = onOpenRemoteDevicePicker) {
                            Text(stringResource(R.string.home_tile_device_select))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_tile_filter_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = keyFilterLabel(keyFilterMode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(onClick = onOpenKeyFilterPicker) {
                            Text(stringResource(R.string.home_tile_filter_change))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { remoteSettingsOpen = false }) {
                    Text(stringResource(R.string.common_close))
                }
            }
        )
    }
}

/** 슬롯 좌표(칸 단위, 소수 허용 — 끄는 동안만 씁니다). */
private data class CellRectF(val x: Float, val y: Float, val w: Float, val h: Float)

private enum class Corner { TOP_START, TOP_END, BOTTOM_START, BOTTOM_END }

/**
 * 1.2.4: 꾸미기 모드의 격자(가로 [BoardLayout.COLUMNS] 24칸).
 *
 * 보드에 그리는 선이 **그대로 스냅 단위**입니다. 끌어 옮기거나 크기를
 * 조절할 때 슬롯이 이 선에 딱 맞춰 움직입니다. 1칸 간격의 잔선과 4칸 간격의
 * 굵은 선을 함께 그려 어느 칸에 붙었는지 눈으로 바로 알 수 있게 했습니다.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBoardGrid(
    rows: Int,
    cellPx: Float
) {
    val columns = BoardLayout.COLUMNS
    // C안: 꾸미기 격자 — 보조 텍스트 라인 + 민트 교차점 도트, 편집 영역은 바이올렛 틴트
    val minorColor = RiderPalette.MutedText.copy(alpha = 0.16f)
    val majorColor = RiderPalette.MutedText.copy(alpha = 0.36f)
    val dotColor = RiderPalette.Mint.copy(alpha = 0.7f)
    val minorWidth = 1.dp.toPx()
    val majorWidth = 1.6.dp.toPx()
    val dotRadius = 2.dp.toPx()
    val majorStep = 4

    // 격자 안쪽을 아주 옅게 채워 '편집 중'임을 한눈에 보이게 합니다.
    drawRect(color = RiderPalette.Violet.copy(alpha = 0.05f))

    for (col in 0..columns) {
        val x = col * cellPx
        drawLine(
            color = if (col % majorStep == 0) majorColor else minorColor,
            start = Offset(x, 0f),
            end = Offset(x, rows * cellPx),
            strokeWidth = if (col % majorStep == 0) majorWidth else minorWidth
        )
    }
    for (row in 0..rows) {
        val y = row * cellPx
        drawLine(
            color = if (row % majorStep == 0) majorColor else minorColor,
            start = Offset(0f, y),
            end = Offset(columns * cellPx, y),
            strokeWidth = if (row % majorStep == 0) majorWidth else minorWidth
        )
    }
    // 칸마다 붙을 수 있는 자리(교차점)를 보여 줍니다 — 4칸 교차점은 조금 크게.
    for (row in 0..rows step 2) {
        for (col in 0..columns step 2) {
            drawCircle(
                color = dotColor.copy(alpha = if (row % 4 == 0 && col % 4 == 0) 0.75f else 0.35f),
                radius = if (row % 4 == 0 && col % 4 == 0) dotRadius else dotRadius * 0.6f,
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
                leadingIcon = {
                    // 1.2.4: 앱 칩마다 정한 색을 보여 줍니다(`관리`에서 색을 바꿉니다).
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(groupChipColor(group), CircleShape)
                    )
                },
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

/** 1.2.4: 앱 칩의 색 — 정한 색이 없으면 앱의 기본 강조색을 쓴다. */
@Composable
private fun groupChipColor(group: MacroGroup): Color =
    group.colorArgb?.let { Color(it) }
        ?: RiderPalette.accentFor(group.packageNames.firstOrNull())

@Composable
private fun BoardPermissionBanner(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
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
 * 1.2.4: 슬롯(물리 버튼 하나)을 누르면 열리는 화면.
 *
 * 한 번·두 번·세 번·길게 네 줄을 한눈에 보여 주고, 각 줄에서 바로 추가·수정·테스트·비우기를 합니다.
 * 1.2.3: 맨 위에 **이 슬롯의 리모콘 키**를 보여 주고, `키 변경`으로 다른 키로 바꿀 수 있습니다.
 * 1.2.4: 이 앱 전용 동작이면 앱 칩 이름과 색을 함께 보여 줍니다.
 */
@Composable
private fun ButtonActionsDialog(
    keyLabel: String,
    appName: String?,
    appColor: Color?,
    macros: List<MacroBinding>,
    /** 1.2.5: 이 앱 전용 동작 id — 여기 없는 동작은 앱미지정(공통)에서 물려받은 것입니다. */
    appOwnIds: Set<String>,
    /** 앱 칩을 골랐을 때만 공통 배지를 보여 줍니다(앱미지정 칩에서는 전부 자기 것입니다). */
    sharedBadgeEnabled: Boolean,
    /** 1.2.10: 보상형 광고로 열어 둔 누름 방식(두 번·세 번·길게). 한 번 누르기는 항상 무료입니다. */
    unlockedPressTypes: Set<PressType>,
    /** 1.2.10: 잠긴 동작을 쓰려 할 때 광고 안내를 띄우고, 시청을 마치면 onGranted 를 부릅니다. */
    onRequestPressUnlock: (PressType, () -> Unit) -> Unit,
    onChangeKey: () -> Unit,
    onAdd: (PressType) -> Unit,
    onEdit: (MacroBinding) -> Unit,
    onTest: (MacroBinding) -> Unit,
    onClearPress: (MacroBinding) -> Unit,
    onMakeForApp: ((PressType) -> Unit)?,
    onClearAll: () -> Unit,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit
) {
    /** 그 동작이 이 앱 전용인지. 앱미지정 칩에서는 모두 전용입니다. */
    fun owns(macro: MacroBinding): Boolean = !sharedBadgeEnabled || macro.id in appOwnIds

    val ownCount = macros.count { owns(it) }
    val sharedCount = macros.size - ownCount
    val commonBadge = stringResource(R.string.board_common_badge)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.board_press_actions_title),
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = stringResource(R.string.board_slot_key_badge, keyLabel),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = onChangeKey) {
                        Text(
                            text = stringResource(R.string.board_slot_key_change),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                // 1.2.4: 이 동작이 어느 앱 전용인지 앱 칩 색과 함께 보여 줍니다.
                if (appName != null) {
                    val color = appColor ?: MaterialTheme.colorScheme.primary
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = color.copy(alpha = 0.16f),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = safeString(R.string.board_app_badge, appName),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = color,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.board_actions_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (sharedCount > 0 && onMakeForApp != null) {
                    Text(
                        text = stringResource(R.string.board_app_shared_note, sharedCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PressType.entries.forEach { press ->
                    val macro = macros.firstOrNull { it.pressType == press }
                    val owned = macro != null && owns(macro)
                    // 1.2.10: 한 번 누르기만 무료, 나머지 누름 방식은 보상형 광고로 엽니다.
                    val pressLocked = isPressLocked(press, unlockedPressTypes)
                    PressActionRow(
                        press = press,
                        binding = macro,
                        owned = owned,
                        locked = pressLocked,
                        commonBadge = if (macro != null && !owned) commonBadge else null,
                        canClear = owned,
                        onAdd = {
                            if (pressLocked) {
                                onRequestPressUnlock(press) { onAdd(press) }
                            } else {
                                onAdd(press)
                            }
                        },
                        onEdit = {
                            macro?.let { target ->
                                if (pressLocked) {
                                    onRequestPressUnlock(press) { onEdit(target) }
                                } else {
                                    onEdit(target)
                                }
                            }
                        },
                        onTest = { macro?.let { onTest(it) } },
                        onClear = { macro?.let { onClearPress(it) } },
                        onMakeApp = if (macro != null && !owned && onMakeForApp != null) {
                            {
                                if (pressLocked) {
                                    onRequestPressUnlock(press) { onMakeForApp(press) }
                                } else {
                                    onMakeForApp(press)
                                }
                            }
                        } else {
                            null
                        }
                    )
                }
                if (ownCount > 0) {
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

/** 1.2.10: 이 누름 방식이 보상형 광고 잠금 상태인지. 한 번 누르기(SINGLE)는 항상 무료입니다. */
private fun isPressLocked(press: PressType, unlockedPressTypes: Set<PressType>): Boolean =
    press != PressType.SINGLE && press !in unlockedPressTypes

@Composable
private fun PressActionRow(
    press: PressType,
    binding: MacroBinding?,
    owned: Boolean,
    /** 1.2.10: 보상형 광고로 열기 전인 잠긴 동작 */
    locked: Boolean,
    /** 이 동작이 앱미지정(공통)에서 물려받은 것이면 그 배지 글자 */
    commonBadge: String?,
    canClear: Boolean,
    onAdd: () -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onClear: () -> Unit,
    onMakeApp: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = RiderPalette.Mint.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, RiderPalette.Mint.copy(alpha = 0.45f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                if (locked) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = RiderPalette.Mint
                    )
                }
                Text(
                    text = pressLabel(press),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = RiderPalette.Mint,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (binding == null) {
                Text(
                    text = stringResource(
                        if (locked) R.string.board_press_locked_summary else R.string.board_press_not_set
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = macroActionSummary(binding),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = macroDetailSummary(binding),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // 1.2.14 v17: 이 매크로의 음성 명령어 배지(예: `🎙 지도, 네이버`) — C안 민트 배지
                macroVoiceBadge(binding)?.let { voiceBadge ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = RiderPalette.Mint.copy(alpha = 0.16f),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = voiceBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RiderPalette.Mint,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                // 1.2.5: 이 앱 전용이 아니라 앱미지정(공통)에서 물려받은 동작임을 표시합니다.
                if (commonBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = commonBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
        if (binding == null) {
            TextButton(onClick = onAdd) {
                Text(
                    stringResource(
                        if (locked) R.string.board_press_unlock_button else R.string.board_press_add
                    )
                )
            }
        } else {
            IconButton(onClick = onTest, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.common_test),
                    modifier = Modifier.size(20.dp)
                )
            }
            if (owned) {
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.common_edit),
                        modifier = Modifier.size(18.dp)
                    )
                }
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
            // 1.2.5: 공통 동작은 이 앱에서 지우지 않고, 이 앱 전용으로 하나 더 만듭니다.
            if (!owned && onMakeApp != null) {
                TextButton(onClick = onMakeApp) {
                    Text(
                        text = stringResource(R.string.board_make_for_app),
                        style = MaterialTheme.typography.labelMedium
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
    SlotShape.ROUNDED -> RoundedCornerShape(18.dp)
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
 * 1.2.8: 매크로가 앱 전용인지 공통인지 보여 주는 점.
 *
 * 전용은 앱 칩 색으로 꽉 채우고, 공통은 같은 색의 테두리(속 빈 원)로 그려 색만으로 구분하지 못하는
 * 사용자도 채움/테두리 모양 차이로 구분할 수 있게 했습니다.
 */
@Composable
private fun MacroScopeDot(common: Boolean, color: Color, size: Dp) {
    if (common) {
        Box(
            modifier = Modifier
                .size(size)
                .border(if (size >= 6.dp) 1.3.dp else 1.dp, color, CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .background(color, CircleShape)
        )
    }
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
    /** 1.2.7: 앱미지정(공통)에서 물려받은 동작 id — 줄 앞 점을 공통 색으로 찍습니다. */
    borrowedIds: Set<String>,
    /** 1.2.7: 지금 `앱미지정` 칩을 보고 있는지 — 모든 동작이 공통 색입니다. */
    isDefaultChip: Boolean,
    /** 1.2.7: 상단 `앱미지정` 칩 점과 같은 공통 색. */
    commonColor: Color,
    /** 1.2.8: 지금 고른 앱 칩의 색 — 앱 전용 매크로인데 `targetPackage` 가 비어 있어도 구분할 수 있게 씁니다. */
    appGroupColor: Color?,
    cellDp: Dp,
    cellPx: Float,
    decorating: Boolean,
    selected: Boolean,
    /** 1.2.4: 이 슬롯의 동작이 지금 앱 칩(그룹) 전용일 때 그 앱의 색. 아니면 null. */
    appColor: Color?,
    onSelect: () -> Unit,
    onTap: () -> Unit,
    onCommitRect: (CellRectF) -> Unit
) {
    var live by remember(slot.slotId) { mutableStateOf<CellRectF?>(null) }
    val base = CellRectF(slot.x.toFloat(), slot.y.toFloat(), slot.w.toFloat(), slot.h.toFloat())
    val rect = live ?: base
    val shape = slotShape(slot.shape)
    val primary = macros.firstOrNull()
    val hasKey = slot.keyCode != null
    val keyText = slot.keyCode?.let { code -> slotKeyText(code, slot.keyLabel) }.orEmpty()
    val allDisabled = macros.isNotEmpty() && macros.all { !it.enabled }
    // 1.2.8: 공통(앱미지정에서 물려받은) 동작인지 — 앱 칩에서 만든 매크로도 targetPackage 가 비어 있을 수 있어
    //         매크로의 targetPackage 가 아니라 지금 보고 있는 칩과 슬롯 소유 여부로 판단합니다.
    fun isCommonMacro(macro: MacroBinding): Boolean =
        isDefaultChip || macro.id in borrowedIds
    // 1.2.7: 매크로 하나하나의 점 색 — 공통(앱미지정)이면 공통 색, 이 앱 전용이면 이 앱 칩 색.
    fun macroDotColor(macro: MacroBinding): Color = when {
        isCommonMacro(macro) -> commonColor
        appGroupColor != null -> appGroupColor
        appColor != null -> appColor
        else -> RiderPalette.accentFor(macro.targetPackage)
    }
    // 1.2.8: 스크린리더용 슬롯 설명(예: `1번 · 한 번 수락(공통)`).
    val commonScope = stringResource(R.string.board_semantics_scope_common)
    val appScope = stringResource(R.string.board_semantics_scope_app)
    val slotDescription = if (!hasKey) {
        stringResource(R.string.board_slot_key_empty)
    } else if (macros.isEmpty()) {
        "$keyText · ${stringResource(R.string.board_slot_no_action)}"
    } else {
        val parts = mutableListOf<String>()
        for (macro in macros) {
            val scope = if (isCommonMacro(macro)) commonScope else appScope
            val pressText = pressLabel(macro.pressType)
            val actionText = macroActionSummary(macro)
            // 1.2.14 v17: 음성 명령어가 있으면 스크린리더 설명에도 함께 읽어 줍니다.
            val voiceText = macroVoiceBadge(macro)?.let { " $it" }.orEmpty()
            parts.add("$pressText $actionText$voiceText($scope)")
        }
        "$keyText · " + parts.joinToString(", ")
    }
    // 1.2.7: 매크로 줄 높이를 sp 와 같은 기준(폰트 배율 반영)으로 잡아 점을 첫 줄 가운데에 맞춥니다.
    val macroLineHeight = with(LocalDensity.current) { 13.sp.toDp() }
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
                        // 1.2.3: 끄는 동안에도 눈에 보이는 격자 칸에 딱 맞춰 움직입니다.
                        live = CellRectF(
                            x = start.x + dx / cellPx,
                            y = start.y + dy / cellPx,
                            w = start.w,
                            h = start.h
                        ).snapped()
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
            .semantics { contentDescription = slotDescription }
            .then(dragModifier)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = shape,
            color = when {
                !hasKey -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                primary == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                allDisabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                width = when {
                    selected -> 2.dp
                    appColor != null -> 1.5.dp
                    else -> 1.dp
                },
                color = when {
                    selected -> RiderPalette.Mint
                    appColor != null -> appColor.copy(alpha = 0.9f)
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
                if (!hasKey) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (!compact) {
                            Text(
                                text = stringResource(R.string.board_slot_key_empty),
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
                    macros.forEach { macro -> pressNames.add(pressLabel(macro.pressType)) }
                    // C안: 음성 명령어가 붙은 매크로가 있으면 카드 오른쪽 위에 🎙 배지를 띄웁니다.
                    val hasVoiceBadge = macros.any { macroVoiceBadge(it) != null }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // 1.2.7: 버튼 이름 옆 점은 빼고 매크로 줄마다 점을 찍습니다.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = keyText,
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
                            if (hasVoiceBadge) {
                                Spacer(Modifier.width(4.dp))
                                // C안: 🎙 배지 — 민트 링
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .background(RiderPalette.Mint.copy(alpha = 0.16f), CircleShape)
                                        .border(1.dp, RiderPalette.Mint.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_voice_mic),
                                        contentDescription = null,
                                        tint = RiderPalette.Mint,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }
                        if (macros.isEmpty()) {
                            // 1.2.3: 키만 정해지고 동작이 아직 없는 슬롯
                            Text(
                                text = stringResource(R.string.board_slot_no_action),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 13.sp
                            )
                        } else if (compact) {
                            // 1.2.8: 좁은 슬롯에서도 전용/공통 구분 점이 완전히 사라지지 않게 작은 점 줄을 유지합니다.
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                if (macros.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        macros.forEach { macro ->
                                            MacroScopeDot(
                                                common = isCommonMacro(macro),
                                                color = macroDotColor(macro),
                                                size = 4.dp
                                            )
                                        }
                                    }
                                }
                                // 자리가 좁으면 어떤 누름 방식이 들어 있는지만 보여 줍니다.
                                // 1.2.14 v17: 음성 명령어가 있으면 좁은 슬롯에서도 `🎙 지도` 를 함께 보여 줍니다.
                                val compactVoices = ArrayList<String>(macros.size)
                                macros.forEach { macro -> macroVoiceBadge(macro)?.let { compactVoices.add(it) } }
                                // C안: 좁은 슬롯에서도 음성 명령 배지는 민트색으로 구분합니다.
                                val compactText = buildAnnotatedString {
                                    append(pressNames.joinToString(" · "))
                                    if (compactVoices.isNotEmpty()) {
                                        withStyle(
                                            SpanStyle(
                                                color = RiderPalette.Mint,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        ) {
                                            append(" · " + compactVoices.distinct().joinToString(", "))
                                        }
                                    }
                                }
                                Text(
                                    text = compactText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 13.sp
                                )
                            }
                        } else {
                            // 1.2.7: 매크로(한 번·두 번·세 번·길게)를 한 줄씩, 앞에 전용/공통 색 점과 함께 보여 줍니다.
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                macros.forEach { macro ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // 1.2.8: 첫 줄 텍스트 높이 상자 가운데에 점을 놓아 폰트 배율이 바뀌어도 어긋나지 않게 합니다.
                                        Box(
                                            modifier = Modifier
                                                .height(macroLineHeight)
                                                .width(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            MacroScopeDot(
                                                common = isCommonMacro(macro),
                                                color = macroDotColor(macro),
                                                size = 6.dp
                                            )
                                        }
                                        Spacer(Modifier.width(3.dp))
                                        // C안: 누름 방식 미니 칩(민트 테두리·틴트) — 예: [1클릭] 수락 · 🎙 지도
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = RiderPalette.Mint.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, RiderPalette.Mint.copy(alpha = 0.45f))
                                        ) {
                                            Text(
                                                text = pressLabel(macro.pressType),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = RiderPalette.Mint,
                                                fontSize = 9.sp,
                                                lineHeight = 11.sp,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        // 1.2.4: `수락`, `직접설정`, `앱실행(배달의민족)`
                                        // 1.2.7: 공통 여부는 앞의 점 색으로 구분하므로 `· 공통` 글자는 뺍니다.
                                        // 1.2.14 v17: 음성 명령어가 있으면 같은 줄에 민트색 `🎙 지도` 배지를 붙입니다.
                                        val voiceBadge = macroVoiceBadge(macro)
                                        val lineText = macroActionSummary(macro) +
                                            if (voiceBadge != null) " · $voiceBadge" else ""
                                        Text(
                                            text = lineText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (voiceBadge != null) {
                                                RiderPalette.Mint
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontWeight = if (voiceBadge != null) FontWeight.SemiBold else FontWeight.Normal,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = 12.sp,
                                            modifier = Modifier.weight(1f)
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
                        // 1.2.3: 모서리를 끌 때도 같은 격자 칸 단위로 맞춰집니다.
                        onPreview(start.resized(corner, dx / cellPx, dy / cellPx).snapped())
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
                .background(RiderPalette.Mint)
                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
        )
    }
}

