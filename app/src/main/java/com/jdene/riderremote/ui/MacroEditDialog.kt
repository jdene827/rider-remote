package com.jdene.riderremote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryApps
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.TriggerButton
import java.util.UUID

private val KEYWORD_PRESETS = listOf("수락", "거절", "모두 수락", "모두 거절")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MacroEditDialog(
    initialBinding: MacroBinding?,
    draftStart: ScreenPoint?,
    draftEnd: ScreenPoint?,
    existingBindings: List<MacroBinding>,
    onDismiss: () -> Unit,
    onSave: (binding: MacroBinding, overwriteDuplicate: Boolean) -> Unit
) {
    var button by remember {
        mutableStateOf(initialBinding?.button ?: TriggerButton.MEDIA_PLAY)
    }
    var pressType by remember {
        mutableStateOf(initialBinding?.pressType ?: PressType.SINGLE)
    }
    var actionType by remember {
        mutableStateOf(
            initialBinding?.actionType ?: if (draftEnd != null && draftStart != null && draftEnd != draftStart) {
                ActionType.SWIPE
            } else {
                ActionType.TAP
            }
        )
    }
    var targetPackage by remember { mutableStateOf(initialBinding?.targetPackage) }
    var targetLabel by remember { mutableStateOf(initialBinding?.targetLabel) }

    var startPoint by remember {
        mutableStateOf(
            initialBinding?.start
                ?: draftStart
                ?: ScreenPoint(540f, 1200f)
        )
    }
    var endPoint by remember {
        mutableStateOf(
            initialBinding?.end
                ?: draftEnd
                ?: startPoint
        )
    }
    var durationMs by remember {
        mutableFloatStateOf(
            (initialBinding?.durationMs ?: if (actionType == ActionType.SWIPE) 300 else 60).toFloat()
        )
    }

    var keywordsText by remember {
        mutableStateOf(initialBinding?.keywords?.joinToString(", ").orEmpty())
    }
    var fallbackToCoordinate by remember {
        mutableStateOf(initialBinding?.fallbackToCoordinate ?: true)
    }
    var presetName by remember { mutableStateOf(initialBinding?.preset) }

    val context = LocalContext.current
    val screenWidth = context.resources.displayMetrics.widthPixels.toFloat()
    val screenHeight = context.resources.displayMetrics.heightPixels.toFloat()
    val swipePointsFor: (SwipeDirection) -> Pair<ScreenPoint, ScreenPoint> = { direction ->
        val centerX = screenWidth / 2f
        val topY = screenHeight * 0.30f
        val bottomY = screenHeight * 0.72f
        when (direction) {
            SwipeDirection.UP -> ScreenPoint(centerX, bottomY) to ScreenPoint(centerX, topY)
            SwipeDirection.DOWN -> ScreenPoint(centerX, topY) to ScreenPoint(centerX, bottomY)
        }
    }
    val applyPreset: (DeliveryPreset) -> Unit = { preset ->
        presetName = preset.name
        actionType = preset.actionType
        when (preset.actionType) {
            ActionType.AUTO_TEXT -> {
                keywordsText = preset.keywords.joinToString(", ")
                fallbackToCoordinate = true
            }

            ActionType.SWIPE -> {
                keywordsText = ""
                val (from, to) = swipePointsFor(preset.swipeDirection ?: SwipeDirection.UP)
                startPoint = from
                endPoint = to
                durationMs = 300f
            }

            ActionType.TAP -> keywordsText = ""
        }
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
            button = TriggerButton.of(key.keyCode)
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

    val buttonChoices = remember(button) {
        if (TriggerButton.presets.any { it.keyCode == button.keyCode }) {
            TriggerButton.presets
        } else {
            TriggerButton.presets + button
        }
    }

    var showAppPicker by remember { mutableStateOf(false) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    var pendingBinding by remember { mutableStateOf<MacroBinding?>(null) }

    if (showAppPicker) {
        AppPickerDialog(
            onDismiss = { showAppPicker = false },
            onSelectApp = { pkg, label ->
                targetPackage = pkg
                targetLabel = label
                showAppPicker = false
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

    AlertDialog(
        onDismissRequest = {
            KeyLearn.stop()
            onDismiss()
        },
        title = {
            Text(if (initialBinding == null) "매크로 추가" else "매크로 편집")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 0. 배달 동작 프리셋
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "배달 동작 프리셋",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "누르면 아래 설정이 한 번에 채워집니다. 버튼·누름 방식·대상 앱은 이어서 골라 주세요.",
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
                                        presetName = null
                                    } else {
                                        applyPreset(preset)
                                    }
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    presetName?.let { name ->
                        DeliveryPreset.fromName(name)?.let { preset ->
                            Text(
                                text = when (preset.actionType) {
                                    ActionType.AUTO_TEXT -> "${preset.label} — 화면에서 '${preset.keywords.firstOrNull() ?: ""}' 글자를 찾아 누릅니다"
                                    ActionType.SWIPE -> "${preset.label} — 화면을 ${if (preset.swipeDirection == SwipeDirection.UP) "위로" else "아래로"} 밀어 올립니다"
                                    ActionType.TAP -> "${preset.label} — 좌표를 탭합니다"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // 1. 버튼 선택 + 자동 인식
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "리모콘 버튼",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        buttonChoices.forEach { btn ->
                            FilterChip(
                                selected = (button.keyCode == btn.keyCode),
                                onClick = { button = btn },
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
                        val deviceKind = if (result.isExternal) "외부 리모콘" else "폰 내장 버튼"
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
                                    text = "폰 본체 버튼은 리모콘으로 쓰이지 않습니다",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // 2. 누름 방식
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "누름 방식",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PressType.entries.forEach { pt ->
                            FilterChip(
                                selected = (pressType == pt),
                                onClick = { pressType = pt },
                                label = { Text(pt.label) }
                            )
                        }
                    }
                }

                // 3. 대상 앱
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "대상 앱",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DeliveryApps.all.forEach { app ->
                            FilterChip(
                                selected = (targetPackage == app.packageName),
                                onClick = {
                                    if (targetPackage == app.packageName) {
                                        targetPackage = null
                                        targetLabel = null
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
                                    text = targetLabel ?: "모든 앱",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = targetPackage ?: "어떤 화면에서도 실행",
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

                // 4. 동작 (탭 / 스와이프 / 화면 버튼 자동)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "동작 종류",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ActionType.entries.forEach { at ->
                            FilterChip(
                                selected = (actionType == at),
                                onClick = {
                                    if (actionType != at) presetName = null
                                    actionType = at
                                    if (at == ActionType.SWIPE && durationMs < 120f) {
                                        durationMs = 300f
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
                    }
                }

                // 5. 좌표 정보
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "실행 좌표",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when (actionType) {
                            ActionType.SWIPE ->
                                "시작: (${startPoint.x.toInt()}, ${startPoint.y.toInt()}) → 끝: (${endPoint.x.toInt()}, ${endPoint.y.toInt()})"
                            ActionType.TAP ->
                                "탭 위치: (${startPoint.x.toInt()}, ${startPoint.y.toInt()})"
                            ActionType.AUTO_TEXT -> {
                                val kwLabel = if (parsedKeywords.isEmpty()) "(미지정)" else parsedKeywords.joinToString(", ")
                                val fallbackLabel = if (fallbackToCoordinate) {
                                    "못 찾으면 (${startPoint.x.toInt()}, ${startPoint.y.toInt()}) 탭"
                                } else {
                                    "못 찾으면 좌표 탭 안 함"
                                }
                                "찾는 글자: $kwLabel\n$fallbackLabel"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (draftStart != null && (startPoint != draftStart || endPoint != (draftEnd ?: draftStart))) {
                        OutlinedButton(
                            onClick = {
                                startPoint = draftStart
                                endPoint = draftEnd ?: draftStart
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("최근 조준점 좌표 불러오기")
                        }
                    }
                    Text(
                        text = "좌표를 다시 잡으려면 홈 화면에서 '조준점 띄우기'를 이용하세요. 화면 회전이 바뀌면 좌표가 어긋날 수 있습니다.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val bindingToSave = MacroBinding(
                        id = initialBinding?.id ?: UUID.randomUUID().toString(),
                        button = button,
                        pressType = pressType,
                        targetPackage = targetPackage,
                        targetLabel = targetLabel,
                        actionType = actionType,
                        start = startPoint,
                        end = if (actionType == ActionType.SWIPE) endPoint else startPoint,
                        durationMs = if (actionType == ActionType.SWIPE) durationMs.toInt().coerceAtLeast(120) else 60,
                        enabled = initialBinding?.enabled ?: true,
                        keywords = if (actionType == ActionType.AUTO_TEXT) parsedKeywords else emptyList(),
                        fallbackToCoordinate = if (actionType == ActionType.AUTO_TEXT) fallbackToCoordinate else true,
                        preset = presetName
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
