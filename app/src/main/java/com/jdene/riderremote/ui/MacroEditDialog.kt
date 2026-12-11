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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.TriggerButton
import java.util.UUID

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
        onDismissRequest = onDismiss,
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
                // 1. 버튼 선택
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
                        TriggerButton.entries.forEach { btn ->
                            FilterChip(
                                selected = (button == btn),
                                onClick = { button = btn },
                                label = { Text(btn.label) }
                            )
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

                // 4. 동작 (탭 / 스와이프)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "동작 종류",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionType.entries.forEach { at ->
                            FilterChip(
                                selected = (actionType == at),
                                onClick = {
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
                }

                // 5. 좌표 정보
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "실행 좌표",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (actionType == ActionType.SWIPE) {
                            "시작: (${startPoint.x.toInt()}, ${startPoint.y.toInt()}) → 끝: (${endPoint.x.toInt()}, ${endPoint.y.toInt()})"
                        } else {
                            "탭 위치: (${startPoint.x.toInt()}, ${startPoint.y.toInt()})"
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
                        text = "좌표를 다시 잡으려면 홈 화면에서 '조준점 띄우기'를 이용하세요.",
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
                        end = if (actionType == ActionType.TAP) startPoint else endPoint,
                        durationMs = if (actionType == ActionType.SWIPE) durationMs.toInt().coerceAtLeast(120) else 60,
                        enabled = initialBinding?.enabled ?: true
                    )

                    val duplicate = existingBindings.firstOrNull {
                        it.id != bindingToSave.id &&
                            it.button == bindingToSave.button &&
                            it.pressType == bindingToSave.pressType &&
                            it.targetPackage == bindingToSave.targetPackage
                    }

                    if (duplicate != null) {
                        pendingBinding = bindingToSave
                        showOverwriteConfirm = true
                    } else {
                        onSave(bindingToSave, false)
                    }
                }
            ) {
                Text("저장")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}
