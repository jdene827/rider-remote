package com.jdene.riderremote.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.jdene.riderremote.BuildConfig
import com.jdene.riderremote.R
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

/** 1.2.14: 바로(Baro) 앱 — 플로팅 앱에서도 보이스 터치 ON/OFF 를 제어할 수 있습니다. */
private const val BARO_PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=app.baro"

/** 바로 앱의 Play 스토어 설치 화면을 기본 브라우저/스토어 앱으로 엽니다. */
private fun openBaroPlayStore(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(BARO_PLAY_STORE_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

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
    macroCount: Int,
    registeredKeyCount: Int,
    lastBackupAtMillis: Long,
    voiceEnabled: Boolean,
    micPermissionGranted: Boolean,
    voiceListenSeconds: Int,
    voiceAlwaysListen: Boolean,
    /** 1.2.14 v7: 상시 듣기 루프가 지금 실제로 돌고 있는지 (일시 정지/대기 구분용) */
    voiceAlwaysActive: Boolean,
    voiceFloatingButton: Boolean,
    voiceCommandCount: Int,
    onToggleVoice: (Boolean) -> Unit,
    onToggleAlwaysListen: (Boolean) -> Unit,
    onToggleVoiceFloating: (Boolean) -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenVoiceTest: () -> Unit,
    onOpenVoiceCommands: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenRemoteDevicePicker: () -> Unit,
    onOpenKeyFilterPicker: () -> Unit,
    onClearLastKey: () -> Unit,
    onOpenKeyRegister: () -> Unit,
    onOpenGroupManager: () -> Unit,
    onToggleRemote: (Boolean) -> Unit,
    onToggleExecutionVisual: (Boolean) -> Unit,
    onOpenVisualStyle: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val groupRevision by GroupStateBus.revision.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(groupRevision) {
        // GroupStateBus 갱신 시 recomposition 유도
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // 1.2.0: 광고 배너는 MainActivity 한 곳에서 그리고, 1.2.10부터 앱 최상단에 붙습니다.
        // 이 화면(설정 탭)에서는 그리지 않아 배너가 두 번 불리지 않습니다.
        bottomBar = {},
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

            // 1.2.14: 보이스 터치(VOICE) 전체 ON/OFF + 마이크 권한 + 별도 테스트 화면
            Card(
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    SwitchTile(
                        title = stringResource(R.string.home_voice_title),
                        description = when {
                            !micPermissionGranted -> stringResource(R.string.home_voice_desc_no_permission)
                            voiceEnabled -> stringResource(R.string.home_voice_desc_on)
                            else -> stringResource(R.string.home_voice_desc_off)
                        },
                        checked = voiceEnabled,
                        onCheckedChange = onToggleVoice
                    )
                    TileDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (micPermissionGranted) {
                                    stringResource(R.string.home_voice_mic_granted)
                                } else {
                                    stringResource(R.string.home_voice_mic_needed)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (micPermissionGranted) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.home_voice_listen_summary, voiceListenSeconds),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            // 1.2.14 검토 수정: 마이크 권한을 요청하기 전에 앱 안에서 짧게 안내합니다.
                            Text(
                                text = stringResource(R.string.home_voice_notice_short, voiceListenSeconds),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!micPermissionGranted) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.home_voice_notice_more),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (!micPermissionGranted) {
                            OutlinedButton(onClick = onRequestMicPermission, shape = ButtonShape) {
                                Text(stringResource(R.string.home_voice_grant))
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        OutlinedButton(onClick = onOpenVoiceTest, shape = ButtonShape) {
                            Text(stringResource(R.string.home_voice_test_open))
                        }
                    }
                    TileDivider()
                    // 1.2.14: 상시 듣기(계속 듣기) — 기본 OFF. 켜기 전 주의 안내를 먼저 보여 줍니다.
                    SwitchTile(
                        title = stringResource(R.string.home_voice_always_title),
                        description = when {
                            !micPermissionGranted -> stringResource(R.string.home_voice_always_desc_no_permission)
                            voiceAlwaysListen && voiceAlwaysActive -> stringResource(R.string.home_voice_always_desc_on)
                            voiceAlwaysListen -> stringResource(R.string.home_voice_always_desc_paused)
                            else -> stringResource(R.string.home_voice_always_desc_off)
                        },
                        checked = voiceAlwaysListen,
                        onCheckedChange = onToggleAlwaysListen
                    )
                    Text(
                        text = stringResource(R.string.home_voice_always_caution),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    )
                    TileDivider()
                    // 1.2.14: 리모콘 자체의 플로팅 ON/OFF 버튼 (기본 OFF, 기존 오버레이 권한 재사용)
                    SwitchTile(
                        title = stringResource(R.string.home_voice_floating_title),
                        description = if (voiceFloatingButton) {
                            stringResource(R.string.home_voice_floating_desc_on)
                        } else {
                            stringResource(R.string.home_voice_floating_desc_off)
                        },
                        checked = voiceFloatingButton,
                        onCheckedChange = onToggleVoiceFloating
                    )
                    Text(
                        text = stringResource(R.string.home_voice_floating_caution),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    )
                    TileDivider()
                    // 1.2.14: 사용자 커스텀 음성 명령(단어 → 좌표 탭 / 좌표 스와이프)
                    SettingsRow(
                        title = stringResource(R.string.home_voice_commands_title, voiceCommandCount),
                        description = stringResource(R.string.home_voice_commands_desc),
                        buttonLabel = stringResource(R.string.home_voice_commands_open),
                        onClick = onOpenVoiceCommands
                    )
                    Text(
                        text = stringResource(R.string.home_voice_direction_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    )
                    TileDivider()
                    // 1.2.14: 바로(Baro) 플로팅 앱 연동 안내 — 탭하면 Play 스토어의 바로 설치 화면을 엽니다.
                    Text(
                        text = stringResource(R.string.home_voice_baro_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openBaroPlayStore(context) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            // 리모콘 키 진단 — 리모콘을 눌렀을 때 앱이 키를 받았는지, 왜 넘어갔는지 바로 보이게
            LastKeyCard(lastKey = lastKey, onClear = onClearLastKey)

            // 1.2.1: 매크로 목록은 보드로 옮겼습니다. 설정 탭에는 키 등록과 앱·그룹 관리만 남깁니다.
            Card(
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    SettingsRow(
                        title = stringResource(R.string.home_key_register_title),
                        description = stringResource(R.string.home_key_register_desc_count, registeredKeyCount),
                        buttonLabel = stringResource(R.string.home_key_register_open),
                        onClick = onOpenKeyRegister
                    )
                    TileDivider()
                    SettingsRow(
                        title = stringResource(R.string.home_settings_group_title),
                        description = stringResource(R.string.home_settings_group_desc, macroCount),
                        buttonLabel = stringResource(R.string.home_settings_group_open),
                        onClick = onOpenGroupManager
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            BackupCard(
                macroCount = macroCount,
                lastBackupAtMillis = lastBackupAtMillis,
                onExport = onExportBackup,
                onImport = onImportBackup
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

@Composable
private fun SettingsRow(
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
        OutlinedButton(onClick = onClick, shape = ButtonShape) {
            Text(buttonLabel)
        }
    }
}

private fun backupTimeText(atMillis: Long): String =
    DateFormat.format("MM-dd HH:mm", atMillis).toString()
