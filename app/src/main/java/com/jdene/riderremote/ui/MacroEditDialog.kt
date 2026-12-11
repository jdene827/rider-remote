package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DeliveryApps
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LaunchApps
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.TriggerButton
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import com.jdene.riderremote.ui.theme.RiderPalette

private val KEYWORD_PRESETS = listOf("수락", "거절", "모두 수락", "모두 거절")

/**
 * 매크로 편집 화면.
 *
 * 좌표는 세 가지 방법으로 잡을 수 있습니다. (모든 동작 종류에서 동일)
 *  1. 배달앱 화면 위 조준점을 끌어다 놓기 — [onPickAim] 으로 오버레이를 띄웁니다.
 *  2. X / Y 숫자 직접 입력.
 *  3. ±10 버튼으로 미세 조정.
 *
 * 조준점으로 찍은 값은 [AimBus] 로 돌아와 지금 칸에 바로 채워지고,
 * 앱이 다시 만들어져도 입력값이 남도록 [rememberSaveable] 을 씁니다.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MacroEditDialog(
    initialBinding: MacroBinding?,
    draftStart: ScreenPoint?,
    draftEnd: ScreenPoint?,
    existingBindings: List<MacroBinding>,
    onPickAim: (start: ScreenPoint, end: ScreenPoint, slot: AimSlot) -> Unit,
    onDismiss: () -> Unit,
    onSave: (binding: MacroBinding, overwriteDuplicate: Boolean) -> Unit
) {
    val context = LocalContext.current
    val screenSize = remember { DisplayGeometry.sizeOf(context) }
    val screenWidth = screenSize.first
    val screenHeight = screenSize.second

    val initialStart = initialBinding?.start ?: draftStart ?: ScreenPoint(screenWidth / 2f, screenHeight * 0.5f)
    val initialEnd = initialBinding?.end ?: draftEnd ?: initialStart
    val initialIsSwipe = initialBinding?.actionType == ActionType.SWIPE ||
        (draftStart != null && draftEnd != null && (draftEnd.x != draftStart.x || draftEnd.y != draftStart.y))

    // rememberSaveable 은 SnapshotMutableState 만 저장할 수 있어, 기본형 상태 대신 mutableStateOf 를 씁니다.
    var buttonKeyCode by rememberSaveable {
        mutableStateOf(initialBinding?.button?.keyCode ?: TriggerButton.MEDIA_PLAY.keyCode)
    }
    var pressTypeName by rememberSaveable {
        mutableStateOf((initialBinding?.pressType ?: PressType.SINGLE).name)
    }
    var actionTypeName by rememberSaveable {
        mutableStateOf((initialBinding?.actionType ?: if (initialIsSwipe) ActionType.SWIPE else ActionType.TAP).name)
    }
    var targetPackage by rememberSaveable { mutableStateOf(initialBinding?.targetPackage.orEmpty()) }
    var targetLabel by rememberSaveable { mutableStateOf(initialBinding?.targetLabel.orEmpty()) }

    var startX by rememberSaveable { mutableStateOf(initialStart.x.roundToInt()) }
    var startY by rememberSaveable { mutableStateOf(initialStart.y.roundToInt()) }
    var endX by rememberSaveable { mutableStateOf(initialEnd.x.roundToInt()) }
    var endY by rememberSaveable { mutableStateOf(initialEnd.y.roundToInt()) }

    var durationMs by rememberSaveable {
        mutableStateOf((initialBinding?.durationMs ?: if (initialIsSwipe) 320 else 60).toFloat())
    }
    var keywordsText by rememberSaveable {
        mutableStateOf(initialBinding?.keywords?.joinToString(", ").orEmpty())
    }
    var fallbackToCoordinate by rememberSaveable {
        mutableStateOf(initialBinding?.fallbackToCoordinate ?: true)
    }
    var presetName by rememberSaveable { mutableStateOf(initialBinding?.preset.orEmpty()) }

    /** '앱 켜기'에서 실행할 앱 */
    var launchPackage by rememberSaveable { mutableStateOf(initialBinding?.launchPackage.orEmpty()) }
    var launchLabel by rememberSaveable { mutableStateOf(initialBinding?.launchLabel.orEmpty()) }
    var launchError by rememberSaveable { mutableStateOf(false) }

    /** 사용자가 좌표를 직접 손댔는지. 프리셋을 골라도 이 값이 true면 좌표를 덮어쓰지 않습니다. */
    var coordsTouched by rememberSaveable {
        mutableStateOf(initialBinding != null || draftStart != null)
    }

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

    /** 프리셋 방향과 좌표의 위아래가 반대면 서로 바꿉니다. (직접 맞춘 높이는 그대로 둡니다) */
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

            // 0.2.7: 오른쪽밀기는 같은 높이에서 왼쪽 → 오른쪽. 방향이 반대면 X만 바꿉니다.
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
                    // 세로(정보올리기·정보내리기)·가로(오른쪽밀기) 프리셋은 정해진 축으로 다시 맞춥니다.
                    if (preset.isVerticalSheetSwipe || preset.isHorizontalSlideSwipe || !coordsTouched) {
                        // 0.2.6: 정보올리기·정보내리기를 고르면 화면 수직 중앙선(84% ↔ 38%)으로 다시 맞춥니다.
                        // 0.2.5까지는 X를 그대로 두고 Y만 바꿔서 대각선 스와이프가 만들어졌습니다.
                        applyPoints(defaults.first, defaults.second)
                        coordsTouched = false
                    } else {
                        alignToDirection(preset.swipeDirection)
                    }
                }
            }

            ActionType.TAP -> keywordsText = ""
            ActionType.LAUNCH_APP -> keywordsText = ""
            ActionType.BACK -> keywordsText = ""
        }
    }

    // 조준점 오버레이가 저장한 좌표를 이 화면 칸에 채웁니다.
    val pendingAim = AimBus.pending
    LaunchedEffect(pendingAim) {
        val capture = pendingAim ?: return@LaunchedEffect
        // 0.2.6: 정보올리기·정보내리기는 세로로만 밀어야 하므로, 한 점만 새로 찍으면
        // 다른 점의 X도 같은 세로선에 맞춥니다. (예전에는 X가 남아 대각선이 되었습니다)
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
        if (isLearning && key != null) {
            buttonKeyCode = key.keyCode
            learnedResult = key
            isLearning = false
            KeyLearn.stop()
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
            onDismiss = { showAppPicker = false },
            onSelectApp = { pkg, label ->
                targetPackage = pkg.orEmpty()
                targetLabel = label.orEmpty()
                showAppPicker = false
            }
        )
    }

    if (showLaunchAppPicker) {
        // '실행할 앱' 고르기는 기존 앱 목록 화면을 그대로 씁니다. ("모든 앱"은 고를 수 없게 무시합니다)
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

    if (showOverwriteConfirm && pendingBinding != null) {
        AlertDialog(
            onDismissRequest = { showOverwriteConfirm = false },
            title = { Text("기존 매크로를 바꿀까요?") },
            text = {
                Text(
                    "동일한 버튼(${button.label} · ${pressType.label} · ${targetLabel ?: "모든 앱"})으로 등록된 매크로가 이미 있습니다.\n기존 매크로를 덮어쓰시겠습니까?"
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
                    Text("덮어쓰기")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteConfirm = false }) {
                    Text("취소")
                }
            }
        )
    }

    val startText = "($startX, $startY)"
    val endText = "($endX, $endY)"
    val presetDefaults = DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })
        ?.defaultSwipePoints(screenWidth, screenHeight)

    AlertDialog(
        onDismissRequest = {
            KeyLearn.stop()
            onDismiss()
        },
        title = {
            Text(
                text = if (initialBinding == null) "매크로 추가" else "매크로 편집",
                fontWeight = FontWeight.Bold
            )
        },
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 0. 배달 동작 프리셋
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("배달 동작 프리셋")
                    Text(
                        text = "누르면 아래 설정이 한 번에 채워집니다. 좌표를 직접 맞춘 뒤 프리셋을 누르면 그 좌표를 그대로 두지만, 정보올리기·정보내리기는 세로 중앙선(84% ↔ 38%)으로 다시 맞춥니다.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })?.let { preset ->
                        Text(
                            text = when (preset.actionType) {
                                ActionType.AUTO_TEXT -> "${preset.label} — 화면에서 '${preset.keywords.firstOrNull() ?: ""}' 글자를 찾아 누릅니다"
                                ActionType.SWIPE -> "${preset.label} — 화면 가운데 세로선에서 84% ↔ 38%로 밀도록 좌표가 자동으로 맞춰집니다. 지도가 화면 위를 차지해도 지도는 움직이지 않습니다"
                                ActionType.TAP -> "${preset.label} — 좌표를 탭합니다"
                                ActionType.LAUNCH_APP -> "${preset.label} — 저장한 앱을 켭니다"
                                ActionType.BACK -> "${preset.label} — 어느 앱에서든 안드로이드 시스템 뒤로가기를 실행합니다. 좌표는 필요 없습니다"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 1. 버튼 선택 + 자동 인식
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("리모콘 버튼")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        buttonChoices.forEach { btn ->
                            FilterChip(
                                selected = (buttonKeyCode == btn.keyCode),
                                onClick = { buttonKeyCode = btn.keyCode },
                                label = { Text(btn.label) }
                            )
                        }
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
                        Text(if (isLearning) "자동 인식 취소" else "버튼 눌러서 자동 인식")
                    }

                    if (isLearning) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "리모콘 버튼을 한 번 눌러주세요...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    learnedResult?.let { result ->
                        val btnLabel = TriggerButton.labelFor(result.keyCode)
                        val codeName = TriggerButton.keyCodeName(result.keyCode)
                        val deviceName = result.deviceName?.takeIf { it.isNotBlank() } ?: "알 수 없는 기기"
                        val deviceKind = if (result.isExternal) "외부 리모콘" else "기기 정보 없음(가상·미디어 키)"
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "인식됨: $btnLabel ($codeName)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "기기: $deviceName · $deviceKind",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!result.isExternal) {
                                Text(
                                    text = "외부 기기로 확인되지 않은 키입니다. '리모콘 키 인식 범위'가 '가상·미디어 포함'(기본)이면 매크로가 그대로 동작합니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 2. 누름 방식
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("누름 방식")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PressType.entries.forEach { pt ->
                            FilterChip(
                                selected = (pressType == pt),
                                onClick = { pressTypeName = pt.name },
                                label = { Text(pt.label) }
                            )
                        }
                    }
                }

                // 3. 대상 앱
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("대상 앱")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DeliveryApps.all.forEach { app ->
                            FilterChip(
                                selected = (targetPackage == app.packageName),
                                onClick = {
                                    if (targetPackage == app.packageName) {
                                        targetPackage = ""
                                        targetLabel = ""
                                    } else {
                                        targetPackage = app.packageName
                                        targetLabel = app.label
                                    }
                                },
                                label = { Text(app.label) }
                            )
                        }
                    }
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
                                    text = targetLabel.ifBlank { "모든 앱" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = targetPackage.ifBlank { "어떤 화면에서도 실행" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(onClick = { showAppPicker = true }) {
                                Text("변경")
                            }
                        }
                    }
                }

                // 4. 동작 (탭 / 스와이프 / 화면 버튼 자동 / 앱 켜기)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("동작 종류")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                            // 스와이프로 바꾸면 끝점이 시작점과 겹쳐 있으니 위로 하나 띄웁니다.
                                            endY = clampY(startY - (screenHeight * 0.4f).roundToInt())
                                        }
                                        if (durationMs < 120f) durationMs = 320f
                                    }
                                },
                                label = { Text(at.label) }
                            )
                        }
                    }
                    if (actionType == ActionType.SWIPE) {
                        Text(
                            text = "스와이프 시간: ${durationMs.toInt()}ms",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = durationMs,
                            onValueChange = { durationMs = it },
                            valueRange = 120f..800f,
                            steps = 16
                        )
                    }
                    if (actionType == ActionType.AUTO_TEXT) {
                        Text(
                            text = "찾을 버튼 글자",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            KEYWORD_PRESETS.forEach { preset ->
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
                            placeholder = { Text("수락,배차수락") },
                            label = { Text("직접 입력 (쉼표로 구분)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (parsedKeywords.isEmpty()) {
                            Text(
                                text = "찾을 글자를 하나 이상 골라 주세요. 비어 있으면 좌표만 누를 수 없습니다.",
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
                                text = "못 찾으면 저장된 좌표를 누르기",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "글자가 없는 아이콘 버튼이면 아래 '조준점으로 위치 찍기'로 아이콘 위치를 한 번 찍어 두세요. 찾는 글자를 못 찾았을 때 그 자리를 누릅니다.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (actionType == ActionType.LAUNCH_APP) {
                        Text(
                            text = "실행할 앱",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "리모콘 버튼을 누르면 이 앱이 바로 열립니다. 좌표는 쓰지 않습니다.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LaunchApps.quick.forEach { app ->
                                FilterChip(
                                    selected = (launchPackage == app.packageName),
                                    onClick = {
                                        if (launchPackage == app.packageName) {
                                            launchPackage = ""
                                            launchLabel = ""
                                        } else {
                                            launchPackage = app.packageName
                                            launchLabel = app.label
                                            launchError = false
                                        }
                                    },
                                    label = { Text(app.label) }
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
                                        text = launchLabel.ifBlank { "앱을 고르지 않음" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = launchPackage.ifBlank { "설치된 앱에서 직접 고를 수 있습니다" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(onClick = { showLaunchAppPicker = true }) {
                                    Text("앱 직접 고르기")
                                }
                            }
                        }
                        if (launchError && launchPackage.isBlank()) {
                            Text(
                                text = "실행할 앱을 먼저 골라 주세요.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (actionType == ActionType.BACK) {
                        Text(
                            text = "안드로이드 시스템 뒤로가기를 실행합니다. 좌표 설정이 필요 없습니다.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "배민커넥트·쿠팡이츠뿐 아니라 어떤 앱에서든 그 앱의 '뒤로'와 똑같이 동작합니다. 안내·팝업 닫기나 직전 화면으로 돌아가기에 쓰세요.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 5. 좌표 — 조준점 · 숫자 직접 입력 · ±10 미세 조정
                // '앱 켜기'·'뒤로가기'는 좌표를 쓰지 않으므로 아래 구역을 숨깁니다.
                if (actionType != ActionType.LAUNCH_APP && actionType != ActionType.BACK) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(if (actionType == ActionType.SWIPE) "스와이프 좌표" else "실행 좌표")
                    Text(
                        text = "화면 ${screenWidth.toInt()}×${screenHeight.toInt()} 픽셀 기준",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (actionType != ActionType.SWIPE) {
                        PointEditor(
                            title = if (actionType == ActionType.AUTO_TEXT) "못 찾았을 때 누를 지점" else "탭할 지점",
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
                            Text("조준점으로 위치 찍기")
                        }
                    } else {
                        PointEditor(
                            title = "시작점 (손잡이·아래쪽)",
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
                            title = "끝점 (위쪽)",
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
                                Text("시작점만 찍기")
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
                                Text("끝점만 찍기")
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
                            Text("조준점 두 개로 시작·끝 한 번에 찍기")
                        }
                        if (presetDefaults != null) {
                            val defaultFrom = presetDefaults.first
                            val defaultTo = presetDefaults.second
                            val selectedPreset = DeliveryPreset.fromName(presetName.takeIf { it.isNotBlank() })
                            val horizontalSlide = selectedPreset?.isHorizontalSlideSwipe == true
                            // 세로 프리셋에서만 X 차이를 대각선으로 봅니다. (가로 프리셋은 X가 달라야 정상)
                            val looksDiagonal = selectedPreset?.isVerticalSheetSwipe == true &&
                                abs(endX - startX) > (screenWidth * 0.02f).roundToInt()
                            val looksSkewed = horizontalSlide &&
                                (abs(endY - startY) > (screenHeight * 0.02f).roundToInt() || endX <= startX)
                            if (looksDiagonal) {
                                Text(
                                    text = "지금 좌표는 대각선입니다 — X가 $startX → $endX 로 달라져서 세로로 밀지 않고 옆으로도 밀립니다. 아래 버튼으로 되돌리면 화면 가운데 세로선에 맞춰집니다.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            if (looksSkewed) {
                                Text(
                                    text = "지금 좌표는 오른쪽밀기에 맞지 않습니다 — 같은 높이에서 왼쪽 → 오른쪽으로 밀어야 슬라이드가 풀립니다. 아래 버튼으로 되돌리면 프리셋 기본값에 맞춰집니다.",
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
                                Text("프리셋 기본 좌표로 되돌리기")
                            }
                            Text(
                                text = if (horizontalSlide) {
                                    "같은 높이 가로선 · (${defaultFrom.x.roundToInt()}, ${defaultFrom.y.roundToInt()}) → " +
                                        "(${defaultTo.x.roundToInt()}, ${defaultTo.y.roundToInt()}) · 화면 너비 18% → 86%, 높이 88%"
                                } else {
                                    "화면 가운데 세로선 · (${defaultFrom.x.roundToInt()}, ${defaultFrom.y.roundToInt()}) → " +
                                        "(${defaultTo.x.roundToInt()}, ${defaultTo.y.roundToInt()}) · 화면 높이 84% ↔ 38%"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val savedStartPoint = draftStart
                    val savedEndPoint = draftEnd
                    if (savedStartPoint != null &&
                        (savedStartPoint.x.roundToInt() != startX ||
                            savedStartPoint.y.roundToInt() != startY ||
                            (actionType == ActionType.SWIPE && savedEndPoint != null &&
                                (savedEndPoint.x.roundToInt() != endX || savedEndPoint.y.roundToInt() != endY)))
                    ) {
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                startX = clampX(savedStartPoint.x.roundToInt())
                                startY = clampY(savedStartPoint.y.roundToInt())
                                if (actionType == ActionType.SWIPE && savedEndPoint != null) {
                                    endX = clampX(savedEndPoint.x.roundToInt())
                                    endY = clampY(savedEndPoint.y.roundToInt())
                                } else {
                                    endX = startX
                                    endY = startY
                                }
                                coordsTouched = true
                            }
                        ) {
                            Text("최근 찍은 좌표 불러오기 (${savedStartPoint.x.toInt()}, ${savedStartPoint.y.toInt()})")
                        }
                    }

                    Text(
                        text = if (actionType == ActionType.SWIPE) {
                            "지금: 시작 $startText → 끝 $endText\n" +
                                "정보올리기는 아래(84%)에서 위(38%)로, 정보내리기는 그 반대로 미는 것이 기본입니다."
                        } else {
                            "지금: $startText"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = save@{
                    val isSwipe = actionType == ActionType.SWIPE
                    val isLaunch = actionType == ActionType.LAUNCH_APP
                    // '앱 켜기'는 실행할 앱이 없으면 저장하지 않습니다.
                    if (isLaunch && launchPackage.isBlank()) {
                        launchError = true
                        return@save
                    }
                    val bindingToSave = MacroBinding(
                        id = initialBinding?.id ?: UUID.randomUUID().toString(),
                        button = button,
                        pressType = pressType,
                        targetPackage = targetPackage.takeIf { it.isNotBlank() },
                        targetLabel = targetLabel.takeIf { it.isNotBlank() },
                        actionType = actionType,
                        start = ScreenPoint(startX.toFloat(), startY.toFloat()),
                        end = if (isSwipe) ScreenPoint(endX.toFloat(), endY.toFloat()) else ScreenPoint(startX.toFloat(), startY.toFloat()),
                        durationMs = if (isSwipe) durationMs.toInt().coerceAtLeast(120) else 60,
                        enabled = initialBinding?.enabled ?: true,
                        keywords = if (actionType == ActionType.AUTO_TEXT) parsedKeywords else emptyList(),
                        fallbackToCoordinate = if (actionType == ActionType.AUTO_TEXT) fallbackToCoordinate else true,
                        preset = presetName.takeIf { it.isNotBlank() },
                        launchPackage = if (isLaunch) launchPackage.takeIf { it.isNotBlank() } else null,
                        launchLabel = if (isLaunch) launchLabel.takeIf { it.isNotBlank() } else null
                    )

                    val duplicate = existingBindings.firstOrNull {
                        it.id != bindingToSave.id &&
                            it.button.keyCode == bindingToSave.button.keyCode &&
                            it.pressType == bindingToSave.pressType &&
                            it.targetPackage == bindingToSave.targetPackage
                    }

                    if (duplicate != null) {
                        pendingBinding = bindingToSave
                        showOverwriteConfirm = true
                    } else {
                        KeyLearn.stop()
                        onSave(bindingToSave, false)
                    }
                }
            ) {
                Text("저장")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    KeyLearn.stop()
                    onDismiss()
                }
            ) {
                Text("취소")
            }
        }
    )
}

/** 구역 제목 — 민트 기둥 + 굵은 제목으로 위계를 만듭니다. */
@Composable
private fun SectionTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 14.dp)
                .background(RiderPalette.Mint, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

/** X · Y 숫자 입력 + ±10 미세 조정 */
@Composable
private fun PointEditor(
    title: String,
    x: Int,
    y: Int,
    onX: (Int) -> Unit,
    onY: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoordinateField(label = "X", value = x, onChange = onX, modifier = Modifier.weight(1f))
            NudgeButton("−10") { onX(x - 10) }
            NudgeButton("+10") { onX(x + 10) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoordinateField(label = "Y", value = y, onChange = onY, modifier = Modifier.weight(1f))
            NudgeButton("−10") { onY(y - 10) }
            NudgeButton("+10") { onY(y + 10) }
        }
    }
}

@Composable
private fun CoordinateField(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by rememberSaveable { mutableStateOf(value.toString()) }

    // 조준점·프리셋·±버튼으로 값이 바뀌면 입력칸도 같이 따라갑니다.
    LaunchedEffect(value) {
        if (text.trim().toIntOrNull() != value) {
            text = value.toString()
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(5)
            text = digits
            digits.toIntOrNull()?.let(onChange)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.bodySmall,
        modifier = modifier
    )
}

@Composable
private fun NudgeButton(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}
