package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.VoiceLogEntry
import com.jdene.riderremote.data.VoiceUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 1.2.14: 보이스 터치(VOICE) 1차 — **고립된 테스트 화면**.
 *
 * 외부 배달 앱을 누르지 않고, 내장 샘플 화면(수락 2개 · 거절 · 확인 · 밀어서 수락)으로만
 * 매칭·중복 선택(`하나/둘/셋`)·슬라이드 판정을 확인합니다.
 *
 * 표시 항목
 *  - 실시간 마이크 RMS dB 막대
 *  - 인식기 상태 / `onError` 코드·라벨
 *  - 인식 문장 → 매칭 키워드 → 동작 → 경과 ms
 *  - 최근 기록 20건
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceTestScreen(
    state: VoiceUiState,
    voiceEnabled: Boolean,
    micPermissionGranted: Boolean,
    listenSeconds: Int,
    customCommandCount: Int,
    onChangeListenSeconds: (Int) -> Unit,
    onRequestMicPermission: () -> Unit,
    onStartTest: () -> Unit,
    onStopTest: () -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.voice_test_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.voice_test_back))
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 안내
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.voice_test_intro),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = stringResource(R.string.voice_test_sample_phrases),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    // 1.2.14: 내장 방향·시스템 명령과 등록한 커스텀 명령 수도 이 화면에서 확인합니다.
                    Text(
                        text = stringResource(R.string.voice_test_builtin_phrases),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.voice_test_custom_commands, customCommandCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 상태 — 스위치·마이크 권한·인식기
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.voice_test_permission_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (micPermissionGranted) {
                                stringResource(R.string.voice_test_permission_ok)
                            } else {
                                stringResource(R.string.voice_test_permission_missing)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (micPermissionGranted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    if (!micPermissionGranted) {
                        OutlinedButton(onClick = onRequestMicPermission, shape = VoiceButtonShape) {
                            Text(stringResource(R.string.voice_test_permission_button))
                        }
                    }
                    // 1.2.14 검토 수정: 마이크 권한을 요청하기 전에 앱 안에서 짧게 안내합니다.
                    Text(
                        text = stringResource(R.string.home_voice_notice_short, listenSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = if (voiceEnabled) {
                            stringResource(R.string.voice_test_master_on)
                        } else {
                            stringResource(R.string.voice_test_master_off)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (voiceEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = when (state.recognitionAvailable) {
                            true -> stringResource(R.string.voice_test_recognizer_ok)
                            false -> stringResource(R.string.voice_test_recognizer_missing)
                            null -> stringResource(R.string.voice_test_recognizer_unknown)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.fgsNote.isNotBlank()) {
                        Text(
                            text = "${stringResource(R.string.voice_test_fgs_label)} · ${state.fgsNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 실시간 마이크 (RMS dB)
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.voice_test_live_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(
                                R.string.voice_test_rms_value,
                                String.format(Locale.US, "%.1f", state.rmsDb)
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (state.rmsDb / 10f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.voice_test_state_label)} · ${state.stateText}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (state.candidates.isNotEmpty()) {
                        Text(
                            text = "${stringResource(R.string.voice_test_candidates_label)} · " +
                                state.candidates.joinToString(" / "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 인식 시간(초)
                    Text(
                        text = stringResource(R.string.voice_test_listen_window),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // 1.2.14 v12(`#38489`): 칩이 줄바꿈(`8\n초`)되지 않도록 가로 스크롤 한 줄로 정렬합니다.
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(3, 4, 6, 8, 10).forEach { seconds ->
                            FilterChip(
                                selected = listenSeconds == seconds,
                                onClick = { onChangeListenSeconds(seconds) },
                                label = {
                                    Text(
                                        text = stringResource(R.string.voice_test_listen_seconds, seconds),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }

                    if (state.listening) {
                        Button(onClick = onStopTest, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.voice_test_stop), fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(onClick = onStartTest, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.voice_test_start, listenSeconds),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // 인식기 오류
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.voice_test_error_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (state.lastErrorCode != 0) {
                        Text(
                            text = "${stringResource(R.string.voice_test_error_code, state.lastErrorCode)} · " +
                                state.lastErrorLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.voice_test_error_none),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 마지막 결과
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.voice_test_result_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (state.duplicateLabels.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.voice_test_duplicate_waiting,
                                state.duplicateLabels.joinToString(" / ")
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (state.duplicateNote.isNotBlank()) {
                            Text(
                                text = state.duplicateNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.lastAction.isBlank()) {
                        Text(
                            text = stringResource(R.string.voice_test_result_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ResultRow(
                            label = stringResource(R.string.voice_test_result_heard),
                            value = state.lastHeard.ifBlank { "-" }
                        )
                        ResultRow(
                            label = stringResource(R.string.voice_test_result_matched),
                            value = state.lastMatched.ifBlank { "-" }
                        )
                        ResultRow(
                            label = stringResource(R.string.voice_test_result_action),
                            value = state.lastAction
                        )
                        ResultRow(
                            label = stringResource(R.string.voice_test_result_elapsed),
                            value = stringResource(R.string.voice_test_elapsed_ms, state.lastElapsedMs)
                        )
                    }
                }
            }

            // 최근 기록
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.voice_test_history_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.logs.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Text(stringResource(R.string.voice_test_clear_history))
                            }
                        }
                    }
                    if (state.logs.isEmpty()) {
                        Text(
                            text = stringResource(R.string.voice_test_history_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.logs.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            HistoryRow(entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(92.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
    }
}

private val historyTimeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

@Composable
private fun HistoryRow(entry: VoiceLogEntry) {
    val stateLabel = stringResource(R.string.voice_log_state)
    val candidatesLabel = stringResource(R.string.voice_log_candidates)
    val badgeColor = when {
        entry.info -> MaterialTheme.colorScheme.onSurfaceVariant
        entry.success -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = historyTimeFormat.format(Date(entry.atMillis)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    entry.info -> stringResource(R.string.voice_test_info)
                    entry.success -> stringResource(R.string.voice_test_ok)
                    else -> stringResource(R.string.voice_test_fail)
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${entry.elapsedMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = "${entry.heard.ifBlank { "-" }} → ${entry.matched.ifBlank { "-" }} · ${entry.action}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
        // 1.2.14 v16: 인식 상태와 후보 목록 전체를 기록마다 남깁니다.
        if (entry.stateText.isNotBlank()) {
            Text(
                text = "$stateLabel · ${entry.stateText}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (entry.candidates.isNotEmpty()) {
            Text(
                text = "$candidatesLabel · ${entry.candidates.joinToString(" / ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (entry.note.isNotBlank()) {
            Text(
                text = entry.note,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val VoiceCardShape = RoundedCornerShape(16.dp)
private val VoiceButtonShape = RoundedCornerShape(14.dp)
