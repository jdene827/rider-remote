package com.jdene.riderremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.RegisteredKey
import com.jdene.riderremote.data.SlotKeyChoice
import com.jdene.riderremote.data.TriggerButton

/**
 * 1.2.3: 보드의 빈 슬롯(키 미등록)을 눌렀을 때 뜨는 **이 슬롯의 리모콘 키** 선택 창.
 *
 * 이미 등록해 둔 키 중에서 고르거나, 리모콘 버튼을 직접 눌러 인식시킬 수 있습니다.
 * 이미 다른 슬롯이 쓰는 키는 `다른 슬롯` 표시를 달아 보여 주고, 골라도 저장은 막힙니다
 * (보드 쪽에서 안내 토스트).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SlotKeyDialog(
    slotLabel: String?,
    registeredKeys: List<RegisteredKey>,
    usedKeyCodes: Set<Int>,
    onSelect: (SlotKeyChoice) -> Unit,
    onClearKey: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var isLearning by remember { mutableStateOf(false) }
    val lastLearnedKey by KeyLearn.lastKey.collectAsState()

    DisposableEffect(Unit) {
        onDispose { KeyLearn.stop() }
    }

    LaunchedEffect(lastLearnedKey, isLearning) {
        val key = lastLearnedKey
        if (isLearning && key != null) {
            isLearning = false
            KeyLearn.stop()
            onSelect(
                SlotKeyChoice(
                    keyCode = key.keyCode,
                    label = TriggerButton.labelFor(key.keyCode),
                    deviceName = key.deviceName,
                    isExternal = key.isExternal
                )
            )
        }
    }

    // 등록된 키 먼저, 그 뒤에 아직 등록하지 않은 기본 5키
    val choices = remember(registeredKeys) {
        val registered = registeredKeys.distinctBy { it.keyCode }
        val extra = TriggerButton.presets
            .filter { preset -> registered.none { it.keyCode == preset.keyCode } }
            .map { preset ->
                RegisteredKey(
                    keyCode = preset.keyCode,
                    label = preset.label,
                    deviceName = null,
                    isExternal = true,
                    registeredAt = 0L
                )
            }
        registered + extra
    }

    AlertDialog(
        onDismissRequest = {
            KeyLearn.stop()
            onDismiss()
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.board_slot_key_title),
                    fontWeight = FontWeight.Bold
                )
                if (!slotLabel.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.board_slot_key_change_desc, slotLabel),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.board_slot_key_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (choices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.board_slot_key_empty_list),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        choices.forEach { choice ->
                            val taken = choice.keyCode in usedKeyCodes
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onSelect(
                                        SlotKeyChoice(
                                            keyCode = choice.keyCode,
                                            label = choice.label,
                                            deviceName = choice.deviceName,
                                            isExternal = choice.isExternal
                                        )
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (taken) {
                                            safeString(
                                                R.string.board_slot_key_chip_taken,
                                                slotKeyText(choice.keyCode, choice.label)
                                            )
                                        } else {
                                            slotKeyText(choice.keyCode, choice.label)
                                        }
                                    )
                                }
                            )
                        }
                    }
                }

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (isLearning) {
                            isLearning = false
                            KeyLearn.stop()
                        } else {
                            KeyLearn.start()
                            isLearning = true
                        }
                    }
                ) {
                    Text(
                        text = if (isLearning) {
                            stringResource(R.string.board_slot_key_learning)
                        } else {
                            stringResource(R.string.board_slot_key_learn)
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (isLearning) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.board_slot_key_learning_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (onClearKey != null) {
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            KeyLearn.stop()
                            onClearKey()
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.board_slot_key_detach),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        KeyLearn.stop()
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    )
}
