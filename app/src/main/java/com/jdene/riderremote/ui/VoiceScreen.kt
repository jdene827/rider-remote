package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.VoiceFloatingPolicy
import com.jdene.riderremote.data.VoiceHiddenAlias
import com.jdene.riderremote.data.VoiceInspectorScan
import com.jdene.riderremote.data.VoiceLogEntry
import com.jdene.riderremote.data.VoiceUiState
import com.jdene.riderremote.ui.theme.RiderAccentTile
import com.jdene.riderremote.ui.theme.RiderIcons
import com.jdene.riderremote.ui.theme.RiderPalette
import com.jdene.riderremote.ui.theme.RiderSwitch
import com.jdene.riderremote.ui.theme.riderTextFieldColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val VoiceCardShape = RoundedCornerShape(20.dp)
private val VoiceButtonShape = RoundedCornerShape(16.dp)

/**
 * 1.2.14 v10: 하단 3탭 중 **`보이스` 전용 탭**.
 *
 * - 맨 위: 큰 **ON/OFF 토글 + 현재 상태**(`듣는 중` / `대기` / `OFF`)
 * - 바로 아래: `상시 듣기` · `플로팅 버튼` · `헤드셋 마이크 사용` 스위치
 * - **명령 관리**: `내 커스텀 명령` · `매크로 음성 명령` · `화면 버튼 이름 보기` (1.2.14 v18: 기본 스와이프 4종 좌표 조절 제거)
 * - **최근 기록** 카드
 * - **테스트·세부 옵션**: 기본 접힘 아코디언
 * - 스캔 결과 `앱별 버튼 숨은 이름 목록` 도 접힘 섹션으로 보여 줍니다.
 *
 * 2026-12-25 C안 UI: 딥 네이비 카드(20dp) + 민트 글로우 마이크 링 + 민트 ON 스위치.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(
    voiceEnabled: Boolean,
    micPermissionGranted: Boolean,
    voiceAlwaysListen: Boolean,
    voiceAlwaysActive: Boolean,
    voiceFloatingButton: Boolean,
    /** 1.2.14 v19: 블루투스 헤드셋 마이크 우선 사용(`헤드셋 마이크 사용`) — 기본 OFF */
    voiceUseBluetoothMic: Boolean = false,
    voiceListenSeconds: Int,
    voiceCommandCount: Int,
    /** 1.2.14 v17: 보드 매크로에 붙인 음성 명령어 별칭 목록(예: `지도`, `배민켜`) */
    macroVoiceTriggers: List<String> = emptyList(),
    voiceState: VoiceUiState,
    inspectorScans: List<VoiceInspectorScan>,
    hiddenAliases: List<VoiceHiddenAlias>,
    onToggleVoice: (Boolean) -> Unit,
    onToggleAlwaysListen: (Boolean) -> Unit,
    onToggleVoiceFloating: (Boolean) -> Unit,
    /** 1.2.14 v19: 헤드셋 마이크 사용 스위치 — ON 시 BLUETOOTH_CONNECT 권한 요청을 거칩니다 */
    onToggleUseBluetoothMic: (Boolean) -> Unit = {},
    onRequestMicPermission: () -> Unit,
    onOpenVoiceTest: () -> Unit,
    onOpenVoiceCommands: () -> Unit,
    onScanButtonNames: () -> Unit,
    onChangeListenSeconds: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveInspectorScan: (String) -> Unit,
    onAddHiddenAlias: (VoiceHiddenAlias) -> Unit,
    onRemoveHiddenAlias: (String) -> Unit
) {
    val status = VoiceFloatingPolicy.ringState(
        voiceEnabled = voiceEnabled,
        listening = voiceState.listening,
        alwaysListen = voiceAlwaysListen,
        alwaysActive = voiceAlwaysActive
    )
    val statusText = when (status) {
        VoiceFloatingPolicy.RingState.LISTENING -> stringResource(R.string.voice_tab_status_listening)
        VoiceFloatingPolicy.RingState.PAUSED -> stringResource(R.string.voice_tab_status_paused)
        VoiceFloatingPolicy.RingState.OFF -> stringResource(R.string.voice_tab_status_off)
    }
    val statusColor = when (status) {
        VoiceFloatingPolicy.RingState.LISTENING -> RiderPalette.Mint
        VoiceFloatingPolicy.RingState.PAUSED -> RiderPalette.VioletSoft
        VoiceFloatingPolicy.RingState.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    var showDetails by rememberSaveable { mutableStateOf(false) }
    var showScans by rememberSaveable { mutableStateOf(false) }
    // 1.2.14 v13: `+ 별칭` 으로 연 입력 다이얼로그 대상 — (스캔 기록, 버튼 숨은 이름)
    var aliasTargetScan by remember { mutableStateOf<VoiceInspectorScan?>(null) }
    var aliasTargetButton by remember { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // C안: 바이올렛 그라데이션 마이크 타일 + 제목
                        RiderAccentTile(size = 30.dp, corner = 9.dp) {
                            Icon(
                                painter = painterResource(R.drawable.ic_voice_mic),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.voice_tab_title),
                            fontWeight = FontWeight.Bold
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---------------------------------------------------------- 맨 위 큰 ON/OFF + 현재 상태 + 글로우 링
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.voice_tab_master_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(statusColor, CircleShape)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                            }
                        }
                        RiderSwitch(
                            checked = voiceEnabled,
                            onCheckedChange = onToggleVoice
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    // C안: 민트 글로우 링 — 듣는 중이면 민트·바이올렛 링이 은은하게 퍼집니다.
                    VoiceHeroRing(status = status)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = when {
                            !micPermissionGranted -> stringResource(R.string.voice_tab_desc_no_permission)
                            !voiceEnabled -> stringResource(R.string.voice_tab_desc_off)
                            status == VoiceFloatingPolicy.RingState.LISTENING ->
                                stringResource(R.string.voice_tab_desc_listening)
                            else -> stringResource(R.string.voice_tab_desc_paused)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (!micPermissionGranted) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestMicPermission,
                            shape = VoiceButtonShape,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.home_voice_grant), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // ---------------------------------------------------------- 상시 듣기 · 플로팅 버튼 · 헤드셋 마이크 사용
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    VoiceSwitchTile(
                        title = stringResource(R.string.home_voice_always_title),
                        description = when {
                            !micPermissionGranted -> stringResource(R.string.home_voice_always_desc_no_permission)
                            voiceAlwaysListen && voiceAlwaysActive -> stringResource(R.string.home_voice_always_desc_on)
                            voiceAlwaysListen -> stringResource(R.string.home_voice_always_desc_paused)
                            else -> stringResource(R.string.home_voice_always_desc_off)
                        },
                        checked = voiceAlwaysListen,
                        onCheckedChange = onToggleAlwaysListen,
                        iconPainter = painterResource(R.drawable.ic_voice_mic)
                    )
                    Text(
                        text = stringResource(R.string.home_voice_always_caution),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 68.dp, end = 16.dp, bottom = 12.dp)
                    )
                    VoiceTileDivider()
                    VoiceSwitchTile(
                        title = stringResource(R.string.home_voice_floating_title),
                        description = if (voiceFloatingButton) {
                            stringResource(R.string.home_voice_floating_desc_on)
                        } else {
                            stringResource(R.string.home_voice_floating_desc_off)
                        },
                        checked = voiceFloatingButton,
                        onCheckedChange = onToggleVoiceFloating,
                        iconVector = RiderIcons.FloatingDot
                    )
                    Text(
                        text = stringResource(R.string.home_voice_floating_caution),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 68.dp, end = 16.dp, bottom = 12.dp)
                    )
                    VoiceTileDivider()
                    // 1.2.14 v19: 블루투스 헤드셋 마이크 라우팅 스위치 (기본 OFF)
                    VoiceSwitchTile(
                        title = stringResource(R.string.voice_bluetooth_mic_title),
                        description = stringResource(R.string.voice_bluetooth_mic_desc),
                        checked = voiceUseBluetoothMic,
                        onCheckedChange = onToggleUseBluetoothMic,
                        iconVector = RiderIcons.Headset
                    )
                }
            }

            // ---------------------------------------------------------- 명령 관리
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.voice_tab_section_commands),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 4.dp)
                    )
                    VoiceSettingsRow(
                        title = stringResource(R.string.home_voice_commands_title, voiceCommandCount),
                        description = stringResource(R.string.home_voice_commands_desc),
                        buttonLabel = stringResource(R.string.home_voice_commands_open),
                        onClick = onOpenVoiceCommands
                    )
                    VoiceTileDivider()
                    // 1.2.14 v17: 보드 매크로에 붙인 음성 명령어를 한 줄로 확인합니다.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.voice_tab_macro_triggers_title, macroVoiceTriggers.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (macroVoiceTriggers.isEmpty()) {
                                stringResource(R.string.voice_tab_macro_triggers_empty)
                            } else {
                                stringResource(
                                    R.string.voice_tab_macro_triggers_list,
                                    macroVoiceTriggers.joinToString(", ")
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (macroVoiceTriggers.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                RiderPalette.Mint
                            },
                            fontWeight = if (macroVoiceTriggers.isEmpty()) FontWeight.Normal else FontWeight.SemiBold
                        )
                    }
                    VoiceTileDivider()
                    VoiceSettingsRow(
                        title = stringResource(R.string.voice_tab_inspector_title),
                        description = stringResource(R.string.voice_tab_inspector_desc),
                        buttonLabel = stringResource(R.string.voice_tab_inspector_open),
                        onClick = onScanButtonNames
                    )
                }
            }

            // ---------------------------------------------------------- 최근 기록 카드 (C안: 접힘 밖으로 꺼내 별도 카드)
            Card(
                shape = VoiceCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(RiderPalette.Violet.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = RiderIcons.History,
                                contentDescription = null,
                                tint = RiderPalette.VioletSoft,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.voice_tab_recent_logs_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (voiceState.logs.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Text(
                                    text = stringResource(R.string.voice_test_clear_history),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (voiceState.logs.isEmpty()) {
                        Text(
                            text = stringResource(R.string.voice_test_history_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        voiceState.logs.take(15).forEach { entry ->
                            VoiceLogCardRow(entry)
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }

            // ---------------------------------------------------------- 앱별 버튼 숨은 이름 목록 (기본 접힘)
            VoiceAccordionCard(
                title = stringResource(R.string.voice_tab_scans_title),
                expanded = showScans,
                onToggle = { showScans = !showScans }
            ) {
                if (inspectorScans.isEmpty()) {
                    Text(
                        text = stringResource(R.string.voice_tab_scans_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    inspectorScans.forEachIndexed { index, scan ->
                        if (index > 0) VoiceTileDivider()
                        VoiceScanRow(
                            scan = scan,
                            onRemove = { onRemoveInspectorScan(scan.packageName) },
                            onAddAlias = { button ->
                                aliasTargetScan = scan
                                aliasTargetButton = button
                            }
                        )
                    }
                }

                // 1.2.14 v13: 등록된 숨은 이름 별칭 목록 (`메뉴 → button-base` + 삭제)
                if (hiddenAliases.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.voice_alias_list_title, hiddenAliases.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    hiddenAliases.forEach { alias ->
                        VoiceAliasRow(
                            alias = alias,
                            appLabel = if (alias.isAllApps) {
                                stringResource(R.string.voice_alias_all_apps)
                            } else {
                                inspectorScans.firstOrNull { it.packageName == alias.packageName }?.appLabel
                                    ?: alias.packageName
                            },
                            onRemove = { onRemoveHiddenAlias(alias.id) }
                        )
                    }
                }
            }

            // ---------------------------------------------------------- 테스트 · 세부 옵션 (기본 접힘)
            VoiceAccordionCard(
                title = stringResource(R.string.voice_tab_details_title),
                expanded = showDetails,
                onToggle = { showDetails = !showDetails }
            ) {
                Text(
                    text = stringResource(R.string.voice_tab_details_test_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenVoiceTest,
                    shape = VoiceButtonShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.home_voice_test_open), fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                // 세부 옵션: 인식 시간
                Text(
                    text = stringResource(R.string.voice_tab_detail_options_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_voice_listen_summary, voiceListenSeconds),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                // 1.2.14 v12(`#38489`): 칩이 줄바꿈(`8\n초`)되지 않도록 가로 스크롤 한 줄로 정렬합니다.
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (seconds in 3..10) {
                        FilterChip(
                            selected = voiceListenSeconds == seconds,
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
                Text(
                    text = stringResource(R.string.home_voice_notice_short, voiceListenSeconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_voice_direction_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // 1.2.14 v13: `‘button-base’를 어떤 말로 누를까요?` 입력 다이얼로그
    val aliasScan = aliasTargetScan
    if (aliasScan != null) {
        VoiceHiddenAliasDialog(
            scan = aliasScan,
            targetName = aliasTargetButton,
            onSave = { alias ->
                onAddHiddenAlias(alias)
                aliasTargetScan = null
                aliasTargetButton = ""
            },
            onDismiss = {
                aliasTargetScan = null
                aliasTargetButton = ""
            }
        )
    }
}

/**
 * C안 보이스 히어로 링 — 듣는 중이면 민트 글로우(바이올렛 바깥 링), 대기면 바이올렛,
 * OFF면 어두운 테두리로 상태를 한눈에 보여 줍니다.
 */
@Composable
private fun VoiceHeroRing(status: VoiceFloatingPolicy.RingState) {
    val listening = status == VoiceFloatingPolicy.RingState.LISTENING
    val paused = status == VoiceFloatingPolicy.RingState.PAUSED
    val ringColor = when {
        listening -> RiderPalette.Mint
        paused -> RiderPalette.Violet
        else -> MaterialTheme.colorScheme.outline
    }
    val fillColor = when {
        listening -> RiderPalette.Mint
        else -> RiderPalette.NightSurfaceHigh
    }
    val iconTint = when {
        listening -> RiderPalette.NightBackground
        paused -> RiderPalette.VioletSoft
        else -> RiderPalette.MutedText
    }
    Box(modifier = Modifier.size(128.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            if (listening) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            RiderPalette.Mint.copy(alpha = 0.30f),
                            RiderPalette.Violet.copy(alpha = 0.14f),
                            RiderPalette.Mint.copy(alpha = 0f)
                        ),
                        center = c,
                        radius = r
                    ),
                    radius = r,
                    center = c
                )
                drawCircle(
                    color = RiderPalette.Mint.copy(alpha = 0.30f),
                    radius = r * 0.84f,
                    center = c,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = RiderPalette.Violet.copy(alpha = 0.40f),
                    radius = r * 0.95f,
                    center = c,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            drawCircle(
                color = ringColor.copy(alpha = if (listening) 0.9f else 0.55f),
                radius = r * 0.63f,
                center = c,
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(color = fillColor, radius = r * 0.53f, center = c)
        }
        Icon(
            painter = painterResource(R.drawable.ic_voice_mic),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(42.dp)
        )
    }
}

/** 1.2.14 v13: 스캔한 숨은 이름을 말하기 편한 단어(별칭)로 연결하는 입력 다이얼로그. */
@Composable
private fun VoiceHiddenAliasDialog(
    scan: VoiceInspectorScan,
    targetName: String,
    onSave: (VoiceHiddenAlias) -> Unit,
    onDismiss: () -> Unit
) {
    var phrase by remember { mutableStateOf("") }
    var restrictToApp by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.voice_alias_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.voice_alias_dialog_prompt, targetName))
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it.take(20) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.voice_alias_phrase_label)) },
                    placeholder = { Text(stringResource(R.string.voice_alias_phrase_placeholder)) },
                    colors = riderTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.voice_alias_app_limit_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (restrictToApp) {
                                stringResource(R.string.voice_alias_app_limit_on, scan.appLabel)
                            } else {
                                stringResource(R.string.voice_alias_app_limit_off)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RiderSwitch(checked = restrictToApp, onCheckedChange = { restrictToApp = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = phrase.trim()
                    if (trimmed.isNotEmpty()) {
                        onSave(
                            VoiceHiddenAlias(
                                id = UUID.randomUUID().toString(),
                                packageName = if (restrictToApp) scan.packageName else "",
                                targetHiddenName = targetName,
                                spokenPhrase = trimmed,
                                enabled = true
                            )
                        )
                    }
                },
                enabled = phrase.trim().isNotEmpty()
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
private fun VoiceAccordionCard(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        shape = VoiceCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * C안 스위치 타일 — 왼쪽 아이콘 타일(민트/바이올렛) + 제목·설명 + 민트 ON 스위치.
 * 한 손 조작을 위해 최소 높이 56dp.
 */
@Composable
private fun VoiceSwitchTile(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    iconVector: ImageVector? = null,
    iconPainter: Painter? = null
) {
    val iconTint = if (checked) RiderPalette.Mint else RiderPalette.VioletSoft
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconTint.copy(alpha = 0.16f))
                .border(1.dp, iconTint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            } else if (iconPainter != null) {
                Icon(
                    painter = iconPainter,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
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
        Spacer(Modifier.width(10.dp))
        RiderSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun VoiceSettingsRow(
    title: String,
    description: String,
    buttonLabel: String,
    onClick: () -> Unit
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
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = onClick,
            shape = VoiceButtonShape,
            modifier = Modifier.heightIn(min = 44.dp)
        ) {
            Text(buttonLabel, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun VoiceTileDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
    )
}

@Composable
private fun VoiceScanRow(
    scan: VoiceInspectorScan,
    onRemove: () -> Unit,
    onAddAlias: (String) -> Unit
) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = scan.appLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${scan.packageName} · ${voiceLogTime(scan.scannedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onRemove) {
                Text(
                    text = stringResource(R.string.common_delete),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        if (scan.buttons.isEmpty()) {
            Text(
                text = stringResource(R.string.voice_tab_scans_no_buttons),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            // 1.2.14 v13: 스캔된 각 버튼 이름 옆에 `+ 별칭` 작은 버튼
            scan.buttons.forEach { button ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = button,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = { onAddAlias(button) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.voice_alias_add),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** 1.2.14 v13: 등록된 숨은 이름 별칭 한 줄 — `메뉴 → button-base` + 앱 제한 + 삭제. */
@Composable
private fun VoiceAliasRow(
    alias: VoiceHiddenAlias,
    appLabel: String,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${alias.spokenPhrase} → ${alias.targetHiddenName}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = appLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onRemove) {
            Text(
                text = stringResource(R.string.common_delete),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** C안 최근 기록 한 줄 카드 — 여백 있는 둥근 서피스 안에 기록을 보여 줍니다. */
@Composable
private fun VoiceLogCardRow(entry: VoiceLogEntry) {
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            VoiceLogRow(entry)
        }
    }
}

@Composable
private fun VoiceLogRow(entry: VoiceLogEntry) {
    // 1.2.14 v16: 진단 기록(확정 예약/취소·상시 듣기 무음 종료)은 중립색, 성공은 민트, 실패는 빨강.
    val color = when {
        entry.info -> MaterialTheme.colorScheme.onSurfaceVariant
        entry.success -> RiderPalette.Mint
        else -> MaterialTheme.colorScheme.error
    }
    val time = voiceLogTime(entry.atMillis)
    val hasWord = entry.heard.isNotBlank() && entry.heard != "-"
    val hasMatch = entry.matched.isNotBlank() && entry.matched != "-"
    val headline = when {
        hasWord -> "$time · ${entry.heard} → ${if (hasMatch) entry.matched else "-"}"
        hasMatch -> "$time · ${entry.matched}"
        else -> "$time · ${entry.action}"
    }
    val stateLabel = stringResource(R.string.voice_log_state)
    val candidatesLabel = stringResource(R.string.voice_log_candidates)
    Column {
        Text(
            text = headline,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
        Text(
            text = buildString {
                if (hasWord || hasMatch) {
                    append(entry.action)
                    if (entry.elapsedMs > 0) append(" · ${entry.elapsedMs}ms")
                } else if (entry.elapsedMs > 0) {
                    append("${entry.elapsedMs}ms")
                }
                // 1.2.14 v16: 테스트 화면에만 있던 인식 상태와 후보 목록 전체를 최근 기록에도 보여 줍니다.
                if (entry.stateText.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("$stateLabel · ${entry.stateText}")
                }
                if (entry.candidates.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("$candidatesLabel · ${entry.candidates.joinToString(" / ")}")
                }
                if (entry.note.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(entry.note)
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun voiceLogTime(atMillis: Long): String =
    SimpleDateFormat("MM-dd HH:mm:ss", Locale.KOREA).format(Date(atMillis))
