package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.LaunchApps
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.MacroVoiceTriggerPolicy
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.RegisteredKey
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.data.isUsableOnScreen
import com.jdene.riderremote.ui.edit.PointEditor
import com.jdene.riderremote.ui.edit.SectionTitle
import com.jdene.riderremote.ui.theme.RiderPalette
import com.jdene.riderremote.ui.theme.riderTextFieldColors
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 1.2.4: 매크로 설정 화면 — 프리셋에 따라 필요한 항목만 보여 줍니다.
 *
 * - `직접설정`: 동작 종류·좌표·세부 설정까지 전부 보여 줍니다.
 * - `탭`: 터치 방식(좌표 조준점 / 글자 인식)과 그에 필요한 입력만.
 * - `수락`·`거절`·`신규`: 글자 인식 키워드와 폴백 좌표(조준점)만.
 * - `위로/아래로/왼쪽/오른쪽 밀기`: 스와이프 시간·좌표·프리셋 기본값만.
 * - `뒤로가기`: 좌표 없이 안내만. `앱실행`: 실행할 앱 고르기만.
 *
 * 1.2.4에서 **대상 앱 고르기**와 **리모콘 버튼 고르기**를 화면에서 없앴습니다.
 * 보드에서 앱 칩을 고르고 슬롯(버튼)을 눌러 들어오므로 둘 다 이미 정해져 있습니다.
 * 저장할 때 그룹은 지금 앱 칩, 대상 앱은 그 칩에 연결된 앱으로 자동 적용됩니다.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MacroEditDialog(
    initialBinding: MacroBinding?,
    draftStart: ScreenPoint?,
    draftEnd: ScreenPoint?,
    existingBindings: List<MacroBinding>,
    groups: List<MacroGroup>,
    onPickAim: (start: ScreenPoint, end: ScreenPoint, slot: AimSlot) -> Unit,
    onDismiss: () -> Unit,
    onSave: (binding: MacroBinding, overwriteDuplicate: Boolean) -> Unit,
    // 1.2.1: 보드에서 슬롯을 눌러 만들 때 그 앱(칩) 그룹으로 바로 저장합니다.
    initialGroupId: String? = null,
    // 1.2.2: 슬롯(물리 버튼 하나)과 누름 방식을 미리 채워 둡니다.
    initialKeyCode: Int? = null,
    initialPressType: PressType? = null,
    // 1.2.3: 슬롯이 들고 있는 키·누름 방식 — 화면에서 바꿀 수 없고 저장 때 그대로 씁니다.
    lockedKeyCode: Int? = null,
    lockedPressType: PressType? = null,
    // 1.2.3: 슬롯에서 새 동작을 넣을 때는 중복 확인을 거치지 않고 바로 저장/교체합니다.
    autoResolveDuplicates: Boolean = false,
    // 1.2.0의 등록 키 목록 — 1.2.4부터 화면에 키 고르기가 없어 쓰지 않습니다(호출부 호환용).
    registeredKeys: List<RegisteredKey> = emptyList(),
    onRegisterKeys: () -> Unit = {},
    onLearnKey: (LearnedKey) -> Unit = {}
) {
    val context = LocalContext.current
    val screenSize = remember { DisplayGeometry.sizeOf(context) }
    val screenWidth = screenSize.first
    val screenHeight = screenSize.second

    val availableGroups = remember(groups) {
        if (groups.isEmpty()) listOf(MacroGroup.default()) else groups
    }

    val savedStartPoint = initialBinding?.start?.takeIf { it.isUsableOnScreen(screenWidth, screenHeight) }
    val savedEndPoint = initialBinding?.end?.takeIf { it.isUsableOnScreen(screenWidth, screenHeight) }

    val initialStart = savedStartPoint ?: draftStart ?: ScreenPoint(screenWidth / 2f, screenHeight * 0.5f)
    val initialEnd = savedEndPoint ?: savedStartPoint ?: draftEnd ?: initialStart
    val initialIsSwipe = initialBinding?.actionType == ActionType.SWIPE ||
        (draftStart != null && draftEnd != null && (draftEnd.x != draftStart.x || draftEnd.y != draftStart.y))

    val buttonKeyCode = lockedKeyCode
        ?: initialBinding?.button?.keyCode
        ?: initialKeyCode
        ?: TriggerButton.MEDIA_PLAY.keyCode
    val pressTypeName = (lockedPressType ?: initialBinding?.pressType ?: initialPressType ?: PressType.SINGLE).name
    val button = TriggerButton.of(buttonKeyCode)
    val pressType = runCatching { PressType.valueOf(pressTypeName) }.getOrDefault(PressType.SINGLE)

    var actionTypeName by rememberSaveable {
        mutableStateOf((initialBinding?.actionType ?: if (initialIsSwipe) ActionType.SWIPE else ActionType.TAP).name)
    }
    var presetName by rememberSaveable {
        mutableStateOf(initialBinding?.preset.orEmpty())
    }
    /** 1.2.4: `탭` 프리셋에서 고른 터치 방식 (coord / text) */
    var touchMode by rememberSaveable {
        mutableStateOf(if (initialBinding?.actionType == ActionType.AUTO_TEXT) TOUCH_TEXT else TOUCH_COORD)
    }

    var startX by rememberSaveable { mutableStateOf(initialStart.x.roundToInt()) }
    var startY by rememberSaveable { mutableStateOf(initialStart.y.roundToInt()) }
    var endX by rememberSaveable { mutableStateOf(initialEnd.x.roundToInt()) }
    var endY by rememberSaveable { mutableStateOf(initialEnd.y.roundToInt()) }

    var durationMs by rememberSaveable {
        mutableStateOf(
            (initialBinding?.durationMs ?: if (initialIsSwipe) 320 else 60).toFloat().coerceIn(120f, 800f)
        )
    }
    var keywordsText by rememberSaveable {
        mutableStateOf(initialBinding?.keywords?.joinToString(", ").orEmpty())
    }
    var fallbackToCoordinate by rememberSaveable {
        mutableStateOf(initialBinding?.fallbackToCoordinate ?: true)
    }
    /** 1.2.5: 글자 인식 뒤 동작 — 빈 문자열이면 `누르기(기본)`, `AUTO` 면 `자동(밀어서면 밀기)` */
    var autoTextSwipeName by rememberSaveable {
        mutableStateOf(
            if (initialBinding?.autoTextSwipeAuto == true) AUTO_TEXT_SWIPE_AUTO
            else initialBinding?.autoTextSwipeDirection?.name.orEmpty()
        )
    }
    /** 1.2.14 v19: 글자 찾은 뒤 `자동(밀어서면 밀기)` 선택 여부 */
    val autoTextAuto: Boolean = autoTextSwipeName == AUTO_TEXT_SWIPE_AUTO
    /** 1.2.14 v17: 매크로를 말로 실행하는 음성 명령어(선택) — 예: `지도, 네이버` */
    var voiceTriggerText by rememberSaveable {
        mutableStateOf(initialBinding?.voiceTrigger.orEmpty())
    }
    val autoTextSwipe: SwipeDirection? = remember(autoTextSwipeName) {
        if (autoTextSwipeName.isBlank()) null else runCatching { SwipeDirection.valueOf(autoTextSwipeName) }.getOrNull()
    }

    var launchPackage by rememberSaveable { mutableStateOf(initialBinding?.launchPackage.orEmpty()) }
    var launchLabel by rememberSaveable { mutableStateOf(initialBinding?.launchLabel.orEmpty()) }
    var launchError by rememberSaveable { mutableStateOf(false) }

    var coordsTouched by rememberSaveable {
        mutableStateOf(initialBinding != null || draftStart != null)
    }
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }

    val actionType = runCatching { ActionType.valueOf(actionTypeName) }.getOrDefault(ActionType.TAP)
    val preset = DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })
    val isCustomPreset = DeliveryPreset.isCustom(preset)

    val clampX: (Int) -> Int = { it.coerceIn(0, screenWidth.toInt()) }
    val clampY: (Int) -> Int = { it.coerceIn(0, screenHeight.toInt()) }

    val applyPoints: (ScreenPoint, ScreenPoint) -> Unit = { from, to ->
        startX = clampX(from.x.roundToInt())
        startY = clampY(from.y.roundToInt())
        endX = clampX(to.x.roundToInt())
        endY = clampY(to.y.roundToInt())
    }

    val alignToDirection: (SwipeDirection?) -> Unit = { direction ->
        when (direction) {
            SwipeDirection.UP -> if (endY >= startY) {
                val tmpY = startY
                startY = endY
                endY = tmpY
            }

            SwipeDirection.DOWN -> if (endY <= startY) {
                val tmpY = startY
                startY = endY
                endY = tmpY
            }

            SwipeDirection.RIGHT -> if (endX <= startX) {
                val tmpX = startX
                startX = endX
                endX = tmpX
                val tmpY = startY
                startY = endY
                endY = tmpY
            }

            SwipeDirection.LEFT -> if (endX >= startX) {
                val tmpX = startX
                startX = endX
                endX = tmpX
                val tmpY = startY
                startY = endY
                endY = tmpY
            }

            null -> Unit
        }
    }

    /** 프리셋을 골랐을 때 그 동작에 필요한 값만 기본값으로 채웁니다. */
    val applyPreset: (DeliveryPreset) -> Unit = { picked ->
        presetName = picked.name
        when (picked) {
            DeliveryPreset.CUSTOM -> {
                // 직접설정은 지금 값 그대로 두고 동작 종류·좌표를 손수 고르게 합니다.
            }

            DeliveryPreset.TAP -> {
                actionTypeName = if (touchMode == TOUCH_TEXT) ActionType.AUTO_TEXT.name else ActionType.TAP.name
                detailsExpanded = false
            }

            DeliveryPreset.ACCEPT, DeliveryPreset.REJECT, DeliveryPreset.NEW -> {
                actionTypeName = ActionType.AUTO_TEXT.name
                keywordsText = picked.keywords.firstOrNull().orEmpty()
                fallbackToCoordinate = true
                detailsExpanded = false
            }

            DeliveryPreset.SWIPE_UP,
            DeliveryPreset.SWIPE_DOWN,
            DeliveryPreset.SWIPE_LEFT,
            DeliveryPreset.SWIPE_RIGHT -> {
                actionTypeName = ActionType.SWIPE.name
                keywordsText = ""
                durationMs = picked.swipeDurationMs.toFloat()
                val defaults = picked.defaultSwipePoints(screenWidth, screenHeight)
                if (defaults != null) {
                    if (picked.isVerticalSheetSwipe || picked.isHorizontalSlideSwipe || !coordsTouched) {
                        applyPoints(defaults.first, defaults.second)
                        coordsTouched = false
                    } else {
                        alignToDirection(picked.swipeDirection)
                    }
                }
                detailsExpanded = false
            }

            DeliveryPreset.BACK -> {
                actionTypeName = ActionType.BACK.name
                keywordsText = ""
                detailsExpanded = false
            }

            DeliveryPreset.LAUNCH -> {
                actionTypeName = ActionType.LAUNCH_APP.name
                keywordsText = ""
                detailsExpanded = false
            }
        }
    }

    val pendingAim = AimBus.pending
    LaunchedEffect(pendingAim) {
        val capture = pendingAim ?: return@LaunchedEffect
        val presetForAim = DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })
        val verticalPreset = presetForAim?.isVerticalSheetSwipe == true
        val horizontalPreset = presetForAim?.isHorizontalSlideSwipe == true
        if (capture.slot != AimSlot.END) {
            capture.start?.let {
                startX = clampX(it.x.roundToInt())
                startY = clampY(it.y.roundToInt())
            }
        }
        if (capture.slot != AimSlot.START) {
            capture.end?.let {
                endX = clampX(it.x.roundToInt())
                endY = clampY(it.y.roundToInt())
                if (actionTypeName != ActionType.SWIPE.name && (endX != startX || endY != startY)) {
                    actionTypeName = ActionType.SWIPE.name
                }
            }
        }
        if (capture.slot == AimSlot.START) {
            when {
                verticalPreset -> endX = startX
                horizontalPreset -> endY = startY
                actionTypeName != ActionType.SWIPE.name -> {
                    endX = startX
                    endY = startY
                }
            }
        }
        if (capture.slot == AimSlot.END) {
            when {
                verticalPreset -> startX = endX
                horizontalPreset -> startY = endY
            }
        }
        coordsTouched = true
        AimBus.consume()
    }

    val parsedKeywords = remember(keywordsText) {
        keywordsText.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    var showLaunchAppPicker by remember { mutableStateOf(false) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    var pendingBinding by remember { mutableStateOf<MacroBinding?>(null) }

    if (showLaunchAppPicker) {
        AppPickerDialog(
            onDismiss = { showLaunchAppPicker = false },
            onSelectApp = { pkg, label ->
                if (!pkg.isNullOrBlank()) {
                    launchPackage = pkg
                    launchLabel = label.orEmpty()
                    launchError = false
                }
                showLaunchAppPicker = false
            }
        )
    }

    // 1.2.4: 그룹·대상 앱은 지금 앱 칩에서 자동으로 정해집니다.
    val chipGroupId: String = run {
        val candidate = initialGroupId ?: initialBinding?.groupId ?: MacroGroup.DEFAULT_ID
        if (availableGroups.any { it.id == candidate }) candidate else MacroGroup.DEFAULT_ID
    }
    val chipGroup = availableGroups.firstOrNull { it.id == chipGroupId } ?: availableGroups.first()
    val groupTargets: List<Pair<String, String>> =
        if (chipGroup.id != MacroGroup.DEFAULT_ID && chipGroup.packageNames.isNotEmpty()) {
            chipGroup.packageNames.mapIndexed { index, pkg ->
                pkg to (
                    chipGroup.packageLabels.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: pkg
                    )
            }
        } else {
            emptyList()
        }
    // 대상 앱을 고르는 화면이 없어졌으므로, `앱미지정` 칩에서 편집할 때는 저장된 대상을 그대로 살립니다.
    val keptTargets: List<Pair<String, String>> = if (groupTargets.isEmpty() && initialBinding != null) {
        initialBinding.allTargetPackages.map { pkg ->
            pkg to (
                if (pkg == initialBinding.targetPackage?.trim()) {
                    initialBinding.targetLabel?.trim()?.takeIf { it.isNotEmpty() } ?: pkg
                } else {
                    val idx = initialBinding.extraTargetPackages.indexOfFirst { it.trim() == pkg }
                    initialBinding.extraTargetLabels.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() } ?: pkg
                }
                )
        }
    } else {
        emptyList()
    }
    val effectiveTargets = if (groupTargets.isNotEmpty()) groupTargets else keptTargets

    if (showOverwriteConfirm && pendingBinding != null) {
        val targetGroupName = groupDisplayName(chipGroup)
        AlertDialog(
            onDismissRequest = { showOverwriteConfirm = false },
            title = { Text(stringResource(R.string.macro_overwrite_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.macro_overwrite_message,
                        triggerLabel(button),
                        pressLabel(pressType),
                        if (effectiveTargets.isEmpty()) stringResource(R.string.common_all_apps) else effectiveTargets.first().second,
                        targetGroupName
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverwriteConfirm = false
                        onSave(pendingBinding!!, true)
                    }
                ) {
                    Text(stringResource(R.string.macro_overwrite_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    val startText = "($startX, $startY)"
    val endText = "($endX, $endY)"
    val presetDefaults = preset?.defaultSwipePoints(screenWidth, screenHeight)

    val dismissEditor: () -> Unit = { onDismiss() }

    Dialog(
        onDismissRequest = dismissEditor,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // C안: 바이올렛 그라데이션 편집 타일 + 제목
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Brush.linearGradient(listOf(RiderPalette.Violet, Color(0xFF8F7BFF)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (initialBinding == null) stringResource(R.string.macro_add_title) else stringResource(R.string.macro_edit_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = dismissEditor) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. 프리셋 — 직접설정 · 탭 · 수락 · 거절 · 신규 · 밀기 4방향 · 뒤로가기 · 앱실행
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle(stringResource(R.string.macro_section_presets))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DeliveryPreset.entries.forEach { item ->
                                val selected = when {
                                    item == DeliveryPreset.CUSTOM -> isCustomPreset
                                    else -> preset == item
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (selected && item != DeliveryPreset.CUSTOM) {
                                            applyPreset(DeliveryPreset.CUSTOM)
                                        } else {
                                            applyPreset(item)
                                        }
                                    },
                                    label = { Text(presetLabel(item)) }
                                )
                            }
                        }
                        Text(
                            text = stringResource(presetDescriptionRes(preset)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        // 1.2.4: 보드에서 고른 앱 칩이 그대로 적용된다는 것을 알려 줍니다.
                        Text(
                            text = if (effectiveTargets.isEmpty()) {
                                stringResource(R.string.macro_target_auto_all)
                            } else {
                                safeString(
                                    R.string.macro_target_auto_app,
                                    effectiveTargets.joinToString(", ") { it.second }
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 2. 탭 프리셋의 터치 방식 (좌표 조준점 / 글자 인식)
                    if (preset == DeliveryPreset.TAP) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle(stringResource(R.string.macro_section_touch))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = touchMode == TOUCH_COORD,
                                    onClick = {
                                        touchMode = TOUCH_COORD
                                        actionTypeName = ActionType.TAP.name
                                    },
                                    label = { Text(stringResource(R.string.macro_touch_coord)) }
                                )
                                FilterChip(
                                    selected = touchMode == TOUCH_TEXT,
                                    onClick = {
                                        touchMode = TOUCH_TEXT
                                        actionTypeName = ActionType.AUTO_TEXT.name
                                    },
                                    label = { Text(stringResource(R.string.macro_touch_text)) }
                                )
                            }
                        }
                    }

                    // 3. 직접설정일 때만 동작 종류를 직접 고릅니다.
                    if (isCustomPreset) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle(stringResource(R.string.macro_section_action))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ActionType.entries.forEach { at ->
                                    FilterChip(
                                        selected = (actionType == at),
                                        onClick = {
                                            actionTypeName = at.name
                                            if (at == ActionType.SWIPE) {
                                                if (endX == startX && endY == startY) {
                                                    endY = clampY(startY - (screenHeight * 0.4f).roundToInt())
                                                }
                                                if (durationMs < 120f) durationMs = 320f
                                            }
                                        },
                                        label = { Text(actionLabel(at)) }
                                    )
                                }
                            }
                        }
                    }

                    // 1.2.14: 보이스 터치(VOICE) 동작 설명
                    if (actionType == ActionType.VOICE) {
                        Text(
                            text = stringResource(R.string.macro_voice_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // 3.5. 1.2.14 v17: 매크로 음성 명령어(선택) — VOICE 동작에는 붙이지 않음(재귀 실행 방지)
                    // C안: 민트 🎙 라벨 + 18dp 둥근 카드 안 입력칸
                    if (actionType != ActionType.VOICE) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.macro_voice_trigger_label),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RiderPalette.Mint
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = voiceTriggerText,
                                        onValueChange = { voiceTriggerText = it },
                                        placeholder = { Text(stringResource(R.string.macro_voice_trigger_hint)) },
                                        leadingIcon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_voice_mic),
                                                contentDescription = null,
                                                tint = RiderPalette.Mint,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = riderTextFieldColors(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = stringResource(R.string.macro_voice_trigger_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 4. 스와이프 시간
                    if (actionType == ActionType.SWIPE) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.macro_swipe_duration, durationMs.toInt()),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Slider(
                                value = durationMs,
                                onValueChange = { durationMs = it },
                                valueRange = 120f..800f,
                                steps = 16
                            )
                        }
                    }

                    // 5. 찾는 글자 — 수락·거절·신규 프리셋과 직접설정의 글자 인식
                    if (actionType == ActionType.AUTO_TEXT) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.macro_autotext_keywords),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            val keywordPresets = listOf(
                                stringResource(R.string.macro_keyword_accept),
                                stringResource(R.string.macro_keyword_reject),
                                stringResource(R.string.macro_keyword_new),
                                stringResource(R.string.macro_keyword_confirm),
                                stringResource(R.string.macro_keyword_cancel),
                                stringResource(R.string.macro_keyword_select),
                                stringResource(R.string.macro_keyword_ok)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                keywordPresets.forEach { keyword ->
                                    val selected = parsedKeywords.any { it.equals(keyword, ignoreCase = true) }
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            val updated = if (selected) {
                                                parsedKeywords.filterNot { it.equals(keyword, ignoreCase = true) }
                                            } else {
                                                parsedKeywords + keyword
                                            }
                                            keywordsText = updated.joinToString(", ")
                                        },
                                        label = { Text(keyword) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = keywordsText,
                                onValueChange = { keywordsText = it },
                                placeholder = { Text(stringResource(R.string.macro_autotext_input)) },
                                label = { Text(stringResource(R.string.macro_autotext_input)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = riderTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (parsedKeywords.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.macro_autotext_empty_warning),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { fallbackToCoordinate = !fallbackToCoordinate },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = fallbackToCoordinate,
                                    onCheckedChange = { fallbackToCoordinate = it }
                                )
                                Text(
                                    text = stringResource(R.string.macro_autotext_fallback),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                text = stringResource(R.string.macro_autotext_icon_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // 1.2.5: 글자를 찾은 뒤 — 누를지(기본), 그 자리에서 밀지
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            // C안: `자동(밀어서면 밀기)`를 고르면 민트 테두리로 강조되는 카드
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (autoTextAuto) {
                                    RiderPalette.Mint.copy(alpha = 0.08f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (autoTextAuto) {
                                        RiderPalette.Mint.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.macro_section_text_action),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (autoTextAuto) RiderPalette.Mint else MaterialTheme.colorScheme.onSurface
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        FilterChip(
                                            selected = autoTextSwipe == null && !autoTextAuto,
                                            onClick = { autoTextSwipeName = "" },
                                            label = { Text(stringResource(R.string.macro_text_action_tap)) }
                                        )
                                        // 1.2.14 v19: 자동(밀어서면 밀기) — 주변에 밀기 문구가 있으면 오른쪽 드래그, 없으면 탭
                                        FilterChip(
                                            selected = autoTextAuto,
                                            onClick = { autoTextSwipeName = AUTO_TEXT_SWIPE_AUTO },
                                            label = { Text(stringResource(R.string.macro_text_action_auto)) }
                                        )
                                        TEXT_SWIPE_CHOICES.forEach { direction ->
                                            FilterChip(
                                                selected = autoTextSwipe == direction,
                                                onClick = { autoTextSwipeName = direction.name },
                                                label = { Text(swipeDirectionLabel(direction)) }
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            autoTextAuto -> stringResource(R.string.macro_text_action_auto_desc)
                                            autoTextSwipe == null -> stringResource(R.string.macro_text_action_tap_desc)
                                            else -> stringResource(R.string.macro_text_action_swipe_desc)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (autoTextAuto) {
                                            RiderPalette.Mint.copy(alpha = 0.9f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 6. 실행할 앱 — `앱실행` 프리셋에서만
                    if (actionType == ActionType.LAUNCH_APP) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle(stringResource(R.string.macro_section_launch_app))
                            Text(
                                text = stringResource(R.string.macro_launch_desc_sub),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LaunchApps.quick.forEach { app ->
                                    val appLabel = when (app.packageName) {
                                        "com.skt.tmap.ku" -> stringResource(R.string.app_quick_tmap)
                                        "com.locnall.KimGiSa" -> stringResource(R.string.app_quick_kakao)
                                        "com.nhn.android.nmap" -> stringResource(R.string.app_quick_naver)
                                        else -> app.label
                                    }
                                    FilterChip(
                                        selected = (launchPackage == app.packageName),
                                        onClick = {
                                            if (launchPackage == app.packageName) {
                                                launchPackage = ""
                                                launchLabel = ""
                                            } else {
                                                launchPackage = app.packageName
                                                launchLabel = appLabel
                                                launchError = false
                                            }
                                        },
                                        label = { Text(appLabel) }
                                    )
                                }
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLaunchAppPicker = true },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = launchLabel.ifBlank { stringResource(R.string.macro_launch_empty) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = launchPackage.ifBlank { stringResource(R.string.macro_launch_empty_desc) },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(onClick = { showLaunchAppPicker = true }) {
                                        Text(stringResource(R.string.macro_launch_picker_button))
                                    }
                                }
                            }
                            if (launchError && launchPackage.isBlank()) {
                                Text(
                                    text = stringResource(R.string.macro_launch_error),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // 7. 뒤로가기 — 좌표 없이 안내만
                    if (actionType == ActionType.BACK) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.macro_back_desc),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.macro_back_detail),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 8. 좌표 — 탭·스와이프·글자 인식(폴백)에만
                    if (actionType == ActionType.TAP || actionType == ActionType.SWIPE || actionType == ActionType.AUTO_TEXT) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle(
                                if (actionType == ActionType.SWIPE) {
                                    stringResource(R.string.macro_section_coords_swipe)
                                } else if (actionType == ActionType.AUTO_TEXT) {
                                    stringResource(R.string.macro_section_fallback_coord)
                                } else {
                                    stringResource(R.string.macro_section_coords)
                                }
                            )

                            val savedAimHint = when {
                                savedStartPoint == null -> null
                                actionType == ActionType.SWIPE && savedEndPoint != null -> stringResource(
                                    R.string.macro_aim_saved_hint_swipe,
                                    savedStartPoint.x.roundToInt(), savedStartPoint.y.roundToInt(),
                                    savedEndPoint.x.roundToInt(), savedEndPoint.y.roundToInt()
                                )
                                else -> stringResource(
                                    R.string.macro_aim_saved_hint,
                                    savedStartPoint.x.roundToInt(), savedStartPoint.y.roundToInt()
                                )
                            }
                            if (savedAimHint != null) {
                                Text(
                                    text = savedAimHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Text(
                                text = if (actionType == ActionType.SWIPE) {
                                    safeString(R.string.macro_coord_status_swipe, startText, endText)
                                } else {
                                    stringResource(R.string.macro_coord_status_tap, startText)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (actionType != ActionType.SWIPE) {
                                OutlinedButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        onPickAim(
                                            ScreenPoint(startX.toFloat(), startY.toFloat()),
                                            ScreenPoint(endX.toFloat(), endY.toFloat()),
                                            AimSlot.START
                                        )
                                    }
                                ) {
                                    Text(stringResource(R.string.macro_aim_point_button))
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onPickAim(
                                                ScreenPoint(startX.toFloat(), startY.toFloat()),
                                                ScreenPoint(endX.toFloat(), endY.toFloat()),
                                                AimSlot.START
                                            )
                                        }
                                    ) {
                                        Text(stringResource(R.string.macro_aim_start_button))
                                    }
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onPickAim(
                                                ScreenPoint(startX.toFloat(), startY.toFloat()),
                                                ScreenPoint(endX.toFloat(), endY.toFloat()),
                                                AimSlot.END
                                            )
                                        }
                                    ) {
                                        Text(stringResource(R.string.macro_aim_end_button))
                                    }
                                }
                                OutlinedButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        onPickAim(
                                            ScreenPoint(startX.toFloat(), startY.toFloat()),
                                            ScreenPoint(endX.toFloat(), endY.toFloat()),
                                            AimSlot.BOTH
                                        )
                                    }
                                ) {
                                    Text(stringResource(R.string.macro_aim_both_button))
                                }
                            }

                            if (actionType == ActionType.SWIPE && presetDefaults != null) {
                                val defaultFrom = presetDefaults.first
                                val defaultTo = presetDefaults.second
                                val horizontalSlide = preset?.isHorizontalSlideSwipe == true
                                Button(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        applyPoints(defaultFrom, defaultTo)
                                        coordsTouched = false
                                    }
                                ) {
                                    Text(stringResource(R.string.macro_preset_reset_button))
                                }
                                Text(
                                    text = if (horizontalSlide) {
                                        safeString(
                                            R.string.macro_preset_reset_horizontal,
                                            defaultFrom.x.roundToInt(), defaultFrom.y.roundToInt(),
                                            defaultTo.x.roundToInt(), defaultTo.y.roundToInt()
                                        )
                                    } else {
                                        safeString(
                                            R.string.macro_preset_reset_vertical,
                                            defaultFrom.x.roundToInt(), defaultFrom.y.roundToInt(),
                                            defaultTo.x.roundToInt(), defaultTo.y.roundToInt()
                                        )
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 9. 좌표 숫자 직접 입력 — 세부(접이식)
                    if (actionType == ActionType.TAP || actionType == ActionType.SWIPE || actionType == ActionType.AUTO_TEXT) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { detailsExpanded = !detailsExpanded },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.macro_section_details),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(
                                            if (detailsExpanded) R.string.macro_details_collapse else R.string.macro_details_expand
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (detailsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = stringResource(
                                        if (detailsExpanded) R.string.macro_details_collapse else R.string.macro_details_expand
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (detailsExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.macro_screen_res, screenWidth.toInt(), screenHeight.toInt()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (actionType != ActionType.SWIPE) {
                                    PointEditor(
                                        title = if (actionType == ActionType.AUTO_TEXT) {
                                            stringResource(R.string.macro_coord_fallback)
                                        } else {
                                            stringResource(R.string.macro_coord_tap)
                                        },
                                        x = startX,
                                        y = startY,
                                        onX = {
                                            startX = clampX(it)
                                            coordsTouched = true
                                        },
                                        onY = {
                                            startY = clampY(it)
                                            coordsTouched = true
                                        }
                                    )
                                    OutlinedButton(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            onPickAim(
                                                ScreenPoint(startX.toFloat(), startY.toFloat()),
                                                ScreenPoint(endX.toFloat(), endY.toFloat()),
                                                AimSlot.START
                                            )
                                        }
                                    ) {
                                        Text(stringResource(R.string.macro_aim_point_button))
                                    }
                                } else {
                                    PointEditor(
                                        title = stringResource(R.string.macro_coord_start),
                                        x = startX,
                                        y = startY,
                                        onX = {
                                            startX = clampX(it)
                                            coordsTouched = true
                                        },
                                        onY = {
                                            startY = clampY(it)
                                            coordsTouched = true
                                        }
                                    )
                                    PointEditor(
                                        title = stringResource(R.string.macro_coord_end),
                                        x = endX,
                                        y = endY,
                                        onX = {
                                            endX = clampX(it)
                                            coordsTouched = true
                                        },
                                        onY = {
                                            endY = clampY(it)
                                            coordsTouched = true
                                        }
                                    )
                                    if (presetDefaults != null) {
                                        val defaultFrom = presetDefaults.first
                                        val defaultTo = presetDefaults.second
                                        val selectedPreset = preset
                                        val horizontalSlide = selectedPreset?.isHorizontalSlideSwipe == true
                                        val looksDiagonal = selectedPreset?.isVerticalSheetSwipe == true &&
                                            abs(endX - startX) > (screenWidth * 0.02f).roundToInt()
                                        val looksSkewed = horizontalSlide &&
                                            (abs(endY - startY) > (screenHeight * 0.02f).roundToInt() ||
                                                if (selectedPreset?.swipeDirection == SwipeDirection.LEFT) {
                                                    endX >= startX
                                                } else {
                                                    endX <= startX
                                                })
                                        if (looksDiagonal) {
                                            Text(
                                                text = stringResource(R.string.macro_diagonal_warning, startX, endX),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        if (looksSkewed) {
                                            Text(
                                                text = stringResource(R.string.macro_skewed_warning),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Button(
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = {
                                                applyPoints(defaultFrom, defaultTo)
                                                coordsTouched = false
                                            }
                                        ) {
                                            Text(stringResource(R.string.macro_preset_reset_button))
                                        }
                                    }
                                }

                                val savedRecentStart = draftStart
                                val savedRecentEnd = draftEnd
                                if (savedRecentStart != null &&
                                    (savedRecentStart.x.roundToInt() != startX ||
                                        savedRecentStart.y.roundToInt() != startY ||
                                        (actionType == ActionType.SWIPE && savedRecentEnd != null &&
                                            (savedRecentEnd.x.roundToInt() != endX || savedRecentEnd.y.roundToInt() != endY)))
                                ) {
                                    OutlinedButton(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            startX = clampX(savedRecentStart.x.roundToInt())
                                            startY = clampY(savedRecentStart.y.roundToInt())
                                            if (actionType == ActionType.SWIPE && savedRecentEnd != null) {
                                                endX = clampX(savedRecentEnd.x.roundToInt())
                                                endY = clampY(savedRecentEnd.y.roundToInt())
                                            } else {
                                                endX = startX
                                                endY = startY
                                            }
                                            coordsTouched = true
                                        }
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.macro_load_recent_button,
                                                savedRecentStart.x.toInt(),
                                                savedRecentStart.y.toInt()
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(1.dp))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = dismissEditor,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                    ) {
                        Text(stringResource(R.string.common_cancel), fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RiderPalette.Mint,
                            contentColor = RiderPalette.NightBackground
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        onClick = save@{
                            val isSwipe = actionType == ActionType.SWIPE
                            val isLaunch = actionType == ActionType.LAUNCH_APP
                            if (isLaunch && launchPackage.isBlank()) {
                                launchError = true
                                return@save
                            }
                            if (actionType == ActionType.AUTO_TEXT && parsedKeywords.isEmpty() && !fallbackToCoordinate) {
                                return@save
                            }

                            val bindingToSave = MacroBinding(
                                id = initialBinding?.id ?: UUID.randomUUID().toString(),
                                button = button,
                                pressType = pressType,
                                targetPackage = effectiveTargets.firstOrNull()?.first,
                                targetLabel = effectiveTargets.firstOrNull()?.second,
                                actionType = actionType,
                                start = ScreenPoint(startX.toFloat(), startY.toFloat()),
                                end = if (isSwipe) {
                                    ScreenPoint(endX.toFloat(), endY.toFloat())
                                } else {
                                    ScreenPoint(startX.toFloat(), startY.toFloat())
                                },
                                durationMs = if (isSwipe) durationMs.toInt().coerceAtLeast(120) else 60,
                                enabled = initialBinding?.enabled ?: true,
                                keywords = if (actionType == ActionType.AUTO_TEXT) parsedKeywords else emptyList(),
                                fallbackToCoordinate = if (actionType == ActionType.AUTO_TEXT) fallbackToCoordinate else true,
                                // 1.2.5: 글자를 찾은 뒤 미는 방향 (누르기면 null)
                                autoTextSwipeDirection = if (actionType == ActionType.AUTO_TEXT) autoTextSwipe else null,
                                // 1.2.14 v19: 자동(밀어서면 밀기)
                                autoTextSwipeAuto = if (actionType == ActionType.AUTO_TEXT) autoTextAuto else false,
                                // 1.2.4: 프리셋을 고르지 않았으면 `직접설정`으로 남겨 보드에 그대로 보이게 합니다.
                                preset = (preset ?: DeliveryPreset.CUSTOM).name,
                                launchPackage = if (isLaunch) launchPackage.takeIf { it.isNotBlank() } else null,
                                launchLabel = if (isLaunch) launchLabel.takeIf { it.isNotBlank() } else null,
                                groupId = chipGroupId,
                                extraTargetPackages = if (effectiveTargets.size > 1) {
                                    effectiveTargets.drop(1).map { it.first }
                                } else {
                                    emptyList()
                                },
                                extraTargetLabels = if (effectiveTargets.size > 1) {
                                    effectiveTargets.drop(1).map { it.second }
                                } else {
                                    emptyList()
                                },
                                // 1.2.14 v17: 음성 명령어(선택) — VOICE 동작에는 저장하지 않음
                                voiceTrigger = if (actionType == ActionType.VOICE) {
                                    null
                                } else {
                                    MacroVoiceTriggerPolicy.sanitize(voiceTriggerText)
                                }
                            )

                            val effectiveGroupIdOf: (MacroBinding) -> String = { binding ->
                                if (availableGroups.any { it.id == binding.groupId }) {
                                    binding.groupId
                                } else {
                                    MacroGroup.DEFAULT_ID
                                }
                            }

                            val targetSet = bindingToSave.allTargetPackages.toSet()
                            val duplicate = existingBindings.firstOrNull {
                                it.id != bindingToSave.id &&
                                    effectiveGroupIdOf(it) == bindingToSave.groupId &&
                                    it.button.keyCode == bindingToSave.button.keyCode &&
                                    it.pressType == bindingToSave.pressType &&
                                    it.allTargetPackages.toSet() == targetSet
                            }

                            if (duplicate != null && !autoResolveDuplicates) {
                                pendingBinding = bindingToSave
                                showOverwriteConfirm = true
                            } else {
                                onSave(bindingToSave, duplicate != null)
                            }
                        }
                    ) {
                        Text(stringResource(R.string.common_confirm), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** 1.2.4: 프리셋 설명 문구 */
private fun presetDescriptionRes(preset: DeliveryPreset?): Int = when (preset) {
    null, DeliveryPreset.CUSTOM -> R.string.macro_preset_desc_custom
    DeliveryPreset.TAP -> R.string.macro_preset_desc_tap
    DeliveryPreset.ACCEPT -> R.string.macro_preset_desc_accept
    DeliveryPreset.REJECT -> R.string.macro_preset_desc_reject
    DeliveryPreset.NEW -> R.string.macro_preset_desc_new
    DeliveryPreset.SWIPE_UP -> R.string.macro_preset_desc_swipe_up
    DeliveryPreset.SWIPE_DOWN -> R.string.macro_preset_desc_swipe_down
    DeliveryPreset.SWIPE_LEFT -> R.string.macro_preset_desc_swipe_left
    DeliveryPreset.SWIPE_RIGHT -> R.string.macro_preset_desc_swipe_right
    DeliveryPreset.BACK -> R.string.macro_preset_desc_back
    DeliveryPreset.LAUNCH -> R.string.macro_preset_desc_launch
}

private const val TOUCH_COORD = "coord"
private const val TOUCH_TEXT = "text"

/** 1.2.5: 글자 인식 뒤 고를 수 있는 밀기 방향 (누르기가 기본) */
private val TEXT_SWIPE_CHOICES = listOf(
    SwipeDirection.RIGHT,
    SwipeDirection.LEFT,
    SwipeDirection.UP,
    SwipeDirection.DOWN
)

/** 1.2.14 v19: 글자 찾은 뒤 동작 `자동(밀어서면 밀기)` 선택 값(방향 enum이 아님) */
private const val AUTO_TEXT_SWIPE_AUTO = "AUTO"
