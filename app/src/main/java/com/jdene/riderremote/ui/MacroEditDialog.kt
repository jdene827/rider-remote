package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LaunchApps
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.RegisteredKey
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.data.isUsableOnScreen
import com.jdene.riderremote.ui.edit.PointEditor
import com.jdene.riderremote.ui.edit.SectionTitle
import com.jdene.riderremote.ui.theme.RiderPalette
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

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
    // 1.2.1: 보드에서 빈 슬롯을 눌러 만들 때는 그 앱(칩) 그룹으로 바로 저장합니다.
    initialGroupId: String? = null,
    // 1.2.2: 보드 슬롯(물리 버튼 하나)에서 "한 번/두 번/세 번/길게" 중 하나를 추가할 때
    //        그 버튼과 누름 방식을 미리 골라 둡니다.
    initialKeyCode: Int? = null,
    initialPressType: PressType? = null,
    // 1.2.3: 보드 슬롯이 들고 있는 키·누름 방식. 잠겨 있으면 편집 화면에서 바꿀 수 없습니다.
    lockedKeyCode: Int? = null,
    lockedPressType: PressType? = null,
    // 1.2.3: 슬롯에서 새 동작을 넣을 때는 중복 확인을 거치지 않고 바로 저장/교체합니다.
    autoResolveDuplicates: Boolean = false,
    // 1.2.0: 한 번 등록해 둔 리모콘 키를 매크로마다 골라 씁니다.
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

    var buttonKeyCode by rememberSaveable {
        mutableStateOf(
            lockedKeyCode
                ?: initialBinding?.button?.keyCode
                ?: initialKeyCode
                ?: TriggerButton.MEDIA_PLAY.keyCode
        )
    }
    var pressTypeName by rememberSaveable {
        mutableStateOf(
            (lockedPressType ?: initialBinding?.pressType ?: initialPressType ?: PressType.SINGLE).name
        )
    }
    var actionTypeName by rememberSaveable {
        mutableStateOf((initialBinding?.actionType ?: if (initialIsSwipe) ActionType.SWIPE else ActionType.TAP).name)
    }

    val initialTargetPackages: List<String> = initialBinding?.allTargetPackages ?: emptyList()
    val initialTargetLabels: List<String> = remember(initialBinding) {
        if (initialBinding == null) {
            emptyList()
        } else {
            initialBinding.allTargetPackages.map { pkg ->
                if (pkg == initialBinding.targetPackage?.trim()) {
                    initialBinding.targetLabel?.trim()?.takeIf { it.isNotEmpty() } ?: pkg
                } else {
                    val idx = initialBinding.extraTargetPackages.indexOfFirst { it.trim() == pkg }
                    initialBinding.extraTargetLabels.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() } ?: pkg
                }
            }
        }
    }

    var targetPackages by rememberSaveable {
        mutableStateOf(initialTargetPackages)
    }
    var targetLabels by rememberSaveable {
        mutableStateOf(initialTargetLabels)
    }

    var groupId by rememberSaveable {
        val initial = initialBinding?.groupId ?: initialGroupId ?: MacroGroup.DEFAULT_ID
        mutableStateOf(if (availableGroups.any { it.id == initial }) initial else MacroGroup.DEFAULT_ID)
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
    var presetName by rememberSaveable { mutableStateOf(initialBinding?.preset.orEmpty()) }

    var launchPackage by rememberSaveable { mutableStateOf(initialBinding?.launchPackage.orEmpty()) }
    var launchLabel by rememberSaveable { mutableStateOf(initialBinding?.launchLabel.orEmpty()) }
    var launchError by rememberSaveable { mutableStateOf(false) }

    var coordsTouched by rememberSaveable {
        mutableStateOf(initialBinding != null || draftStart != null)
    }

    val shouldExpandDetailsInitially = remember(initialBinding) {
        if (initialBinding == null) {
            false
        } else {
            val preset = DeliveryPreset.fromName(initialBinding.preset)
            val groupNotDefault = initialBinding.groupId != MacroGroup.DEFAULT_ID && initialBinding.groupId.isNotBlank()
            val actionDiffers = if (preset != null) {
                initialBinding.actionType != preset.actionType
            } else {
                true
            }
            val defaultDuration = preset?.swipeDurationMs ?: 320
            val durationNotDefault = if (initialBinding.actionType == ActionType.SWIPE) {
                initialBinding.durationMs != defaultDuration
            } else {
                false
            }
            val hasCustomKeywords = if (initialBinding.actionType == ActionType.AUTO_TEXT) {
                val presetKeywords = preset?.keywords ?: emptyList()
                initialBinding.keywords.isNotEmpty() && initialBinding.keywords != presetKeywords
            } else {
                false
            }
            val hasLaunchApp = initialBinding.actionType == ActionType.LAUNCH_APP && !initialBinding.launchPackage.isNullOrBlank()

            groupNotDefault || actionDiffers || durationNotDefault || hasCustomKeywords || hasLaunchApp
        }
    }
    var detailsExpanded by rememberSaveable { mutableStateOf(shouldExpandDetailsInitially) }

    val actionType = runCatching { ActionType.valueOf(actionTypeName) }.getOrDefault(ActionType.TAP)
    val pressType = runCatching { PressType.valueOf(pressTypeName) }.getOrDefault(PressType.SINGLE)
    val button = TriggerButton.of(buttonKeyCode)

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

            null -> Unit
        }
    }

    val applyPreset: (DeliveryPreset) -> Unit = { preset ->
        presetName = preset.name
        actionTypeName = preset.actionType.name
        when (preset.actionType) {
            ActionType.AUTO_TEXT -> {
                keywordsText = preset.keywords.joinToString(", ")
                fallbackToCoordinate = true
            }

            ActionType.SWIPE -> {
                keywordsText = ""
                durationMs = preset.swipeDurationMs.toFloat()
                val defaults = preset.defaultSwipePoints(screenWidth, screenHeight)
                if (defaults != null) {
                    if (preset.isVerticalSheetSwipe || preset.isHorizontalSlideSwipe || !coordsTouched) {
                        applyPoints(defaults.first, defaults.second)
                        coordsTouched = false
                    } else {
                        alignToDirection(preset.swipeDirection)
                    }
                }
            }

            ActionType.TAP -> keywordsText = ""
            ActionType.LAUNCH_APP -> {
                keywordsText = ""
                detailsExpanded = true
            }
            ActionType.BACK -> keywordsText = ""
        }
    }

    val pendingAim = AimBus.pending
    LaunchedEffect(pendingAim) {
        val capture = pendingAim ?: return@LaunchedEffect
        val preset = DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })
        val verticalPreset = preset?.isVerticalSheetSwipe == true
        val horizontalPreset = preset?.isHorizontalSlideSwipe == true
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

    var isLearning by remember { mutableStateOf(false) }
    var learnedResult by remember { mutableStateOf<LearnedKey?>(null) }
    val lastLearnedKey by KeyLearn.lastKey.collectAsState()

    DisposableEffect(Unit) {
        onDispose {
            KeyLearn.stop()
        }
    }

    LaunchedEffect(lastLearnedKey, isLearning) {
        val key = lastLearnedKey
        if (isLearning && key != null && lockedKeyCode == null) {
            buttonKeyCode = key.keyCode
            learnedResult = key
            isLearning = false
            KeyLearn.stop()
            // 1.2.0: 감지한 키를 등록 목록에도 남겨 다음 매크로부터 칩으로 고를 수 있게 합니다.
            onLearnKey(key)
        }
    }

    val parsedKeywords = remember(keywordsText) {
        keywordsText.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    val buttonChoices = remember(buttonKeyCode) {
        if (TriggerButton.presets.any { it.keyCode == buttonKeyCode }) {
            TriggerButton.presets
        } else {
            TriggerButton.presets + TriggerButton.of(buttonKeyCode)
        }
    }

    var showAppPicker by remember { mutableStateOf(false) }
    var showLaunchAppPicker by remember { mutableStateOf(false) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    var pendingBinding by remember { mutableStateOf<MacroBinding?>(null) }

    if (showAppPicker) {
        AppPickerDialog(
            preselectedPackages = targetPackages.toSet(),
            multiSelect = true,
            onDismiss = { showAppPicker = false },
            onSelectApps = { apps ->
                targetPackages = apps.map { it.packageName }
                targetLabels = apps.map { it.label }
                showAppPicker = false
            }
        )
    }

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

    val targetSummary = when {
        targetPackages.isEmpty() -> stringResource(R.string.common_all_apps)
        targetPackages.size == 1 -> targetLabels.firstOrNull()?.takeIf { it.isNotBlank() } ?: targetPackages.first()
        else -> {
            val firstLabel = targetLabels.firstOrNull()?.takeIf { it.isNotBlank() } ?: targetPackages.first()
            stringResource(R.string.macro_target_summary_more, firstLabel, targetPackages.size - 1)
        }
    }

    if (showOverwriteConfirm && pendingBinding != null) {
        val targetGroup = availableGroups.firstOrNull { it.id == pendingBinding!!.groupId }
            ?: availableGroups.firstOrNull { it.id == MacroGroup.DEFAULT_ID }
            ?: MacroGroup.default()
        val targetGroupName = groupDisplayName(targetGroup)
        AlertDialog(
            onDismissRequest = { showOverwriteConfirm = false },
            title = { Text(stringResource(R.string.macro_overwrite_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.macro_overwrite_message,
                        triggerLabel(button),
                        pressLabel(pressType),
                        targetSummary,
                        targetGroupName
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverwriteConfirm = false
                        KeyLearn.stop()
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
    val presetDefaults = DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })
        ?.defaultSwipePoints(screenWidth, screenHeight)

    val dismissEditor: () -> Unit = {
        KeyLearn.stop()
        onDismiss()
    }

    // 1.2.0: 큰 화면 다이얼로그 — 본문만 스크롤되고 취소/저장 버튼은 항상 아래에 고정입니다.
    Dialog(
        onDismissRequest = dismissEditor,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                // 1. 동작 프리셋
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle(stringResource(R.string.macro_section_presets))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DeliveryPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = (presetName == preset.name),
                                onClick = {
                                    if (presetName == preset.name) {
                                        presetName = ""
                                    } else {
                                        applyPreset(preset)
                                    }
                                },
                                label = { Text(presetLabel(preset)) }
                            )
                        }
                    }
                    DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })?.let { preset ->
                        val descRes = when (preset) {
                            DeliveryPreset.CONFIRM -> R.string.macro_preset_desc_confirm
                            DeliveryPreset.CANCEL -> R.string.macro_preset_desc_cancel
                            DeliveryPreset.SELECT -> R.string.macro_preset_desc_select
                            DeliveryPreset.SWIPE_UP -> R.string.macro_preset_desc_swipe_up
                            DeliveryPreset.SWIPE_DOWN -> R.string.macro_preset_desc_swipe_down
                            DeliveryPreset.SWIPE_RIGHT -> R.string.macro_preset_desc_swipe_right
                            DeliveryPreset.BACK -> R.string.macro_preset_desc_back
                            DeliveryPreset.LAUNCH -> R.string.macro_preset_desc_launch
                        }
                        Text(
                            text = safeString(descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 1.2.3: 슬롯이 키와 누름 방식을 고정하고 있으면 여기서 바꿀 수 없습니다.
                if (lockedKeyCode != null || lockedPressType != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle(stringResource(R.string.macro_section_button))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = safeString(
                                        R.string.macro_slot_locked_value,
                                        triggerLabel(button),
                                        pressLabel(pressType)
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.macro_slot_locked_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                // 2. 리모콘 키 — 한 번 등록해 둔 키가 먼저 보이고, 고르면 그 키로 저장됩니다.
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            SectionTitle(stringResource(R.string.macro_section_button))
                        }
                        TextButton(onClick = onRegisterKeys) {
                            Text(
                                text = stringResource(R.string.editor_key_register),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // 1) 등록된 키
                        registeredKeys.forEach { regKey ->
                            FilterChip(
                                selected = (buttonKeyCode == regKey.keyCode),
                                onClick = { buttonKeyCode = regKey.keyCode },
                                label = { Text(regKey.displayLabel) }
                            )
                        }
                        // 2) 아직 등록하지 않은 기본 프리셋
                        buttonChoices
                            .filter { btn -> registeredKeys.none { it.keyCode == btn.keyCode } }
                            .forEach { btn ->
                                FilterChip(
                                    selected = (buttonKeyCode == btn.keyCode),
                                    onClick = { buttonKeyCode = btn.keyCode },
                                    label = { Text(triggerLabel(btn)) }
                                )
                            }
                    }
                    if (registeredKeys.isEmpty()) {
                        Text(
                            text = stringResource(R.string.editor_key_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (isLearning) {
                                isLearning = false
                                KeyLearn.stop()
                            } else {
                                learnedResult = null
                                isLearning = true
                                KeyLearn.start()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isLearning) stringResource(R.string.macro_learn_cancel) else stringResource(R.string.macro_learn_button))
                    }

                    if (isLearning) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.macro_learn_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    learnedResult?.let { result ->
                        val btnLabel = triggerLabel(TriggerButton.of(result.keyCode))
                        val codeName = TriggerButton.keyCodeName(result.keyCode)
                        val deviceName = result.deviceName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.macro_device_unknown)
                        val deviceKind = if (result.isExternal) stringResource(R.string.macro_device_external) else stringResource(R.string.macro_device_virtual)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "$btnLabel ($codeName) · $deviceName · $deviceKind",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            if (!result.isExternal) {
                                Text(
                                    text = stringResource(R.string.macro_learned_warning),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 3. 누름 방식
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle(stringResource(R.string.macro_section_press))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PressType.entries.forEach { pt ->
                            FilterChip(
                                selected = (pressType == pt),
                                onClick = { pressTypeName = pt.name },
                                label = { Text(pressLabel(pt)) }
                            )
                        }
                    }
                }
                }

                // 4. 동작 — 고른 동작의 세부만 바로 아래에 보입니다.
                // 세부: 동작 종류 직접 선택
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
                                    if (actionType != at) presetName = ""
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

                // 세부: 스와이프 시간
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

                // 세부: 찾는 글자
                if (actionType == ActionType.AUTO_TEXT) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.macro_autotext_keywords),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        val keywordPresets = listOf(
                            stringResource(R.string.macro_keyword_confirm),
                            stringResource(R.string.macro_keyword_cancel),
                            stringResource(R.string.macro_keyword_select),
                            stringResource(R.string.macro_keyword_ok)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            keywordPresets.forEach { preset ->
                                val selected = parsedKeywords.any { it.equals(preset, ignoreCase = true) }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val updated = if (selected) {
                                            parsedKeywords.filterNot { it.equals(preset, ignoreCase = true) }
                                        } else {
                                            parsedKeywords + preset
                                        }
                                        keywordsText = updated.joinToString(", ")
                                    },
                                    label = { Text(preset) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = keywordsText,
                            onValueChange = { keywordsText = it },
                            placeholder = { Text(stringResource(R.string.macro_autotext_input)) },
                            label = { Text(stringResource(R.string.macro_autotext_input)) },
                            singleLine = true,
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
                    }
                }

                // 세부: 앱 실행 대상 선택
                if (actionType == ActionType.LAUNCH_APP) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.macro_launch_desc),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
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
                            shape = RoundedCornerShape(14.dp),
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

                // 세부: 뒤로가기 안내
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


                // 5. 대상 앱
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle(stringResource(R.string.macro_section_target))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAppPicker = true },
                        shape = RoundedCornerShape(14.dp),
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
                                    text = targetSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(R.string.macro_target_multi_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(onClick = { showAppPicker = true }) {
                                Text(stringResource(R.string.common_change))
                            }
                        }
                    }
                }

                // 6. 좌표
                if (actionType != ActionType.LAUNCH_APP && actionType != ActionType.BACK) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle(if (actionType == ActionType.SWIPE) stringResource(R.string.macro_section_coords_swipe) else stringResource(R.string.macro_section_coords))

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
                    }
                }

                // 세부 설정 접이식 카드
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { detailsExpanded = !detailsExpanded },
                    shape = RoundedCornerShape(12.dp),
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
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // 세부: 그룹
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle(stringResource(R.string.macro_section_group))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                availableGroups.forEach { group ->
                                    FilterChip(
                                        selected = (groupId == group.id),
                                        onClick = { groupId = group.id },
                                        label = { Text(groupDisplayName(group)) }
                                    )
                                }
                            }
                            val selectedGroup = availableGroups.firstOrNull { it.id == groupId }
                            val selectedGroupApps = selectedGroup?.packageLabels?.ifEmpty { selectedGroup.packageNames }.orEmpty()
                            if (selectedGroupApps.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.macro_group_apps_info, selectedGroupApps.joinToString(", ")),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        // 그룹 앱 패키지/이름을 그대로 매크로 대상 앱으로 넣습니다.
                                        val pkgs = selectedGroup?.packageNames.orEmpty()
                                        val labels = selectedGroup?.packageLabels.orEmpty()
                                        if (pkgs.isNotEmpty()) {
                                            targetPackages = pkgs
                                            targetLabels = pkgs.indices.map { index ->
                                                labels.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() } ?: pkgs[index]
                                            }
                                        }
                                    }
                                ) {
                                    Text(stringResource(R.string.macro_group_apps_apply))
                                }
                            }
                        }

                        // 세부: 좌표 숫자 직접 입력 및 초기화/불러오기
                        if (actionType != ActionType.LAUNCH_APP && actionType != ActionType.BACK) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.macro_screen_res, screenWidth.toInt(), screenHeight.toInt()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (actionType != ActionType.SWIPE) {
                                    PointEditor(
                                        title = if (actionType == ActionType.AUTO_TEXT) stringResource(R.string.macro_coord_fallback) else stringResource(R.string.macro_coord_tap),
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
                                        val selectedPreset = DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })
                                        val horizontalSlide = selectedPreset?.isHorizontalSlideSwipe == true
                                        val looksDiagonal = selectedPreset?.isVerticalSheetSwipe == true &&
                                            abs(endX - startX) > (screenWidth * 0.02f).roundToInt()
                                        val looksSkewed = horizontalSlide &&
                                            (abs(endY - startY) > (screenHeight * 0.02f).roundToInt() || endX <= startX)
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
                                        Text(stringResource(R.string.macro_load_recent_button, savedRecentStart.x.toInt(), savedRecentStart.y.toInt()))
                                    }
                                }
                            }
                        }
                    }
                }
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    Button(
                        onClick = save@{
                    val isSwipe = actionType == ActionType.SWIPE
                    val isLaunch = actionType == ActionType.LAUNCH_APP
                    if (isLaunch && launchPackage.isBlank()) {
                        launchError = true
                        detailsExpanded = true
                        return@save
                    }

                    val firstPkg = targetPackages.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                    val firstLabel = targetLabels.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                    val extraPkgs = if (targetPackages.size > 1) {
                        targetPackages.drop(1).mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
                    } else {
                        emptyList()
                    }
                    val extraLabels = if (targetLabels.size > 1) {
                        targetLabels.drop(1).map { it.trim() }
                    } else {
                        emptyList()
                    }

                    val bindingToSave = MacroBinding(
                        id = initialBinding?.id ?: UUID.randomUUID().toString(),
                        button = button,
                        pressType = pressType,
                        targetPackage = firstPkg,
                        targetLabel = firstLabel,
                        actionType = actionType,
                        start = ScreenPoint(startX.toFloat(), startY.toFloat()),
                        end = if (isSwipe) ScreenPoint(endX.toFloat(), endY.toFloat()) else ScreenPoint(startX.toFloat(), startY.toFloat()),
                        durationMs = if (isSwipe) durationMs.toInt().coerceAtLeast(120) else 60,
                        enabled = initialBinding?.enabled ?: true,
                        keywords = if (actionType == ActionType.AUTO_TEXT) parsedKeywords else emptyList(),
                        fallbackToCoordinate = if (actionType == ActionType.AUTO_TEXT) fallbackToCoordinate else true,
                        preset = presetName.takeIf { it.isNotBlank() },
                        launchPackage = if (isLaunch) launchPackage.takeIf { it.isNotBlank() } else null,
                        launchLabel = if (isLaunch) launchLabel.takeIf { it.isNotBlank() } else null,
                        groupId = groupId,
                        extraTargetPackages = extraPkgs,
                        extraTargetLabels = extraLabels
                    )

                    val saveGroupId = if (availableGroups.any { it.id == bindingToSave.groupId }) {
                        bindingToSave.groupId
                    } else {
                        MacroGroup.DEFAULT_ID
                    }
                    val effectiveGroupIdOf: (MacroBinding) -> String = { binding ->
                        if (availableGroups.any { it.id == binding.groupId }) {
                            binding.groupId
                        } else {
                            MacroGroup.DEFAULT_ID
                        }
                    }

                    val targetSet = targetPackages.toSet()
                    val duplicate = existingBindings.firstOrNull {
                        it.id != bindingToSave.id &&
                            effectiveGroupIdOf(it) == saveGroupId &&
                            it.button.keyCode == bindingToSave.button.keyCode &&
                            it.pressType == bindingToSave.pressType &&
                            it.allTargetPackages.toSet() == targetSet
                    }

                    if (duplicate != null && !autoResolveDuplicates) {
                        pendingBinding = bindingToSave
                        showOverwriteConfirm = true
                    } else {
                        KeyLearn.stop()
                        // 1.2.3: 슬롯에서 넣는 동작은 그 슬롯의 키·누름 방식이 이미 정해져 있어
                        //        고아 매크로와 겹쳐도 다시 묻지 않고 바로 교체합니다.
                        onSave(bindingToSave, duplicate != null)
                    }
                }
                    ) {
                        Text(stringResource(R.string.common_confirm), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

