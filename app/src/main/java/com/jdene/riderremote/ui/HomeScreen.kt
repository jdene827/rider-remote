package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.text.format.DateFormat
import com.jdene.riderremote.BuildConfig
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryApps
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.KeyFilterMode
import com.jdene.riderremote.data.LastKeyReport
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.VisualStyle
import com.jdene.riderremote.ui.theme.RiderPalette

private val PillShape = RoundedCornerShape(999.dp)
private val CardShape = RoundedCornerShape(16.dp)
private val ButtonShape = RoundedCornerShape(14.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    remoteEnabled: Boolean,
    showExecutionVisual: Boolean,
    visualStyle: VisualStyle,
    remoteDeviceName: String,
    keyFilterMode: KeyFilterMode,
    lastKey: LastKeyReport?,
    bindings: List<MacroBinding>,
    draftStart: ScreenPoint?,
    draftEnd: ScreenPoint?,
    onOpenAccessibility: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onShowAim: () -> Unit,
    onOpenRemoteDevicePicker: () -> Unit,
    onOpenKeyFilterPicker: () -> Unit,
    onClearLastKey: () -> Unit,
    onAddNewMacro: () -> Unit,
    onQuickAdd: () -> Unit,
    onEditMacro: (MacroBinding) -> Unit,
    onTestMacro: (MacroBinding) -> Unit,
    onDelete: (String) -> Unit,
    onToggleRemote: (Boolean) -> Unit,
    onToggleExecutionVisual: (Boolean) -> Unit,
    onOpenVisualStyle: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "배달 리모콘",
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
                StatusPill(label = "접근성", on = accessibilityEnabled)
                StatusPill(label = "오버레이", on = overlayAllowed)
                StatusPill(label = "시각화", on = showExecutionVisual && overlayAllowed)
            }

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

            // 빠른 제어 — 스위치·기기 지정을 한 카드에 타일 형태로
            Card(
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    SwitchTile(
                        title = "리모콘 매크로 사용",
                        description = "꺼 두면 리모콘 버튼이 원래대로 동작합니다.",
                        checked = remoteEnabled,
                        onCheckedChange = onToggleRemote
                    )
                    TileDivider()
                    SwitchTile(
                        title = "매크로 실행 시각화",
                        description = if (overlayAllowed) {
                            "매크로가 실행될 때 눌리는 위치·스와이프 경로를 화면에 잠깐 표시합니다."
                        } else {
                            "화면 위 오버레이 권한을 켜면 표시됩니다."
                        },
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
                                text = "시각화 모양",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = visualStyle.summary,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(onClick = onOpenVisualStyle, shape = ButtonShape) {
                            Text("꾸미기")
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
                                text = "리모콘 기기 지정",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (remoteDeviceName.isBlank()) {
                                    "모든 리모콘 (외부 기기 전체)"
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
                            Text("기기 선택")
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
                                text = "리모콘 키 인식 범위",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = keyFilterMode.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenKeyFilterPicker,
                            shape = ButtonShape
                        ) {
                            Text("변경")
                        }
                    }
                }
            }

            // 리모콘 키 진단 — 리모콘을 눌렀을 때 앱이 키를 받았는지, 왜 넘어갔는지 바로 보이게
            LastKeyCard(lastKey = lastKey, onClear = onClearLastKey)

            // 주 액션 두 개
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                androidx.compose.material3.Button(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    enabled = overlayAllowed,
                    shape = ButtonShape,
                    onClick = onShowAim
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("조준점 띄우기", fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = ButtonShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    onClick = onAddNewMacro
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("매크로 추가", fontWeight = FontWeight.SemiBold)
                }
            }

            // 마지막 좌표
            Surface(
                shape = ButtonShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "마지막 좌표",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (draftStart == null) {
                                "아직 없습니다 — 조준점을 띄워 버튼 위에 끌어다 놓으세요"
                            } else {
                                "시작 ${draftStart.x.toInt()}, ${draftStart.y.toInt()}" +
                                    (draftEnd?.let { "  ·  끝 ${it.x.toInt()}, ${it.y.toInt()}" } ?: "")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (draftStart == null) FontWeight.Normal else FontWeight.SemiBold
                        )
                    }
                    if (draftStart != null) {
                        TextButton(onClick = onQuickAdd) {
                            Text("빠른 추가", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "매크로",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${bindings.size}개",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (bindings.isEmpty()) {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "등록된 매크로가 없습니다",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "좌표를 찍고 매크로를 추가하면 리모콘 버튼 하나로 바로 동작합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Text(
                    text = "배달앱별로 묶어서 보여 줍니다. 배민커넥트·쿠팡이츠 매크로는 그 앱이 화면 앞에 있을 때만 동작합니다.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                bindings.sortedBy { DeliveryApps.orderOf(it.targetPackage) }.forEach { binding ->
                    MacroCard(
                        binding = binding,
                        onEdit = { onEditMacro(binding) },
                        onTest = { onTestMacro(binding) },
                        onDelete = { onDelete(binding.id) }
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Text(
                text = "조준점을 띄운 채 배달앱으로 넘어가 원을 끌어다 놓으면 그 자리에 탭·스와이프합니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "프리셋에서 수락·거절·배차받기·배달완료·정보올리기·정보내리기·이전배달확인·뒤로가기를 고르면 설정이 한 번에 채워집니다. '뒤로가기'는 좌표 없이 시스템 뒤로가기를 실행합니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
            text = "$label ${if (on) "ON" else "OFF"}",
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
                    text = "최근 키 입력 (리모콘 진단)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (lastKey != null) {
                    TextButton(onClick = onClear) {
                        Text("지우기", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (lastKey == null) {
                Text(
                    text = "아직 받은 키가 없습니다. 리모콘을 한 번 눌러 보세요.\n" +
                        "이 줄이 그대로면 접근성 서비스가 리모콘 키를 받지 못하는 상태입니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "${lastKey.keyName} · ${deviceText(lastKey)} · ${timeText(lastKey.atMillis)}",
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

private fun deviceText(report: LastKeyReport): String {
    val name = report.deviceName?.takeIf { it.isNotBlank() } ?: "기기 이름 없음"
    val kind = when {
        report.external -> "외부 기기"
        report.virtualDevice -> "가상 기기"
        else -> "외부 확인 안 됨"
    }
    return "$name · $kind"
}

private fun timeText(atMillis: Long): String = DateFormat.format("HH:mm:ss", atMillis).toString()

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
                    text = "권한을 켜야 매크로가 동작합니다",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!accessibilityEnabled) {
                PermissionLine(
                    title = "접근성 서비스",
                    description = "리모콘 키 감지 · 탭·스와이프 실행",
                    actionLabel = "켜기",
                    onAction = onOpenAccessibility
                )
            }
            if (!overlayAllowed) {
                PermissionLine(
                    title = "화면 위 오버레이",
                    description = "조준점 · 실행 시각화에 필요",
                    actionLabel = "켜기",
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
            text = "권한 모두 켜짐",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onOpenSettings) {
            Text("설정", style = MaterialTheme.typography.labelMedium)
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
private fun MacroCard(
    binding: MacroBinding,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = RiderPalette.accentFor(binding.targetPackage)
    val presetLabel = DeliveryPreset.labelOf(binding.preset)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp)
        ) {
            Row {
                AppBadge(packageName = binding.targetPackage, accent = accent)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PillTag("${binding.button.label} · ${binding.pressType.label}")
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = binding.targetLabel ?: "모든 앱",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = actionTitle(binding),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (presetLabel != null) {
                        Text(
                            text = "프리셋 · $presetLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = detailText(binding),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onTest) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("지금 실행", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onEdit) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("편집", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "삭제",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private fun actionTitle(binding: MacroBinding): String {
    val presetLabel = DeliveryPreset.labelOf(binding.preset)
    return when (binding.actionType) {
        ActionType.TAP -> "→ 탭"
        ActionType.SWIPE -> "→ 스와이프 (${binding.durationMs}ms)"
        ActionType.AUTO_TEXT -> "→ ${presetLabel ?: "화면 버튼 자동"}"
        ActionType.LAUNCH_APP -> "→ 앱 켜기 · ${binding.launchDisplayName}"
        ActionType.BACK -> "→ 뒤로가기"
    }
}

private fun detailText(binding: MacroBinding): String = when (binding.actionType) {
    ActionType.SWIPE -> {
        val coords =
            "좌표 (${binding.start.x.toInt()}, ${binding.start.y.toInt()}) → (${binding.end.x.toInt()}, ${binding.end.y.toInt()})"
        val preset = DeliveryPreset.fromName(binding.preset)
        val looksDiagonal = kotlin.math.abs(binding.end.x - binding.start.x) > 2f
        if (preset?.isVerticalSheetSwipe == true && looksDiagonal) {
            // 0.2.6: 0.2.5까지 저장된 대각선 스와이프를 바로 알 수 있게.
            "$coords\n대각선으로 잡혀 있음 — 편집에서 '프리셋 기본 좌표로 되돌리기'를 누르면 세로 중앙선으로 맞춰집니다"
        } else {
            coords
        }
    }
    ActionType.TAP ->
        "좌표 (${binding.start.x.toInt()}, ${binding.start.y.toInt()})"
    ActionType.AUTO_TEXT -> {
        val keywordText = if (binding.keywords.isEmpty()) "없음" else binding.keywords.joinToString(", ")
        "찾는 글자 · $keywordText"
    }
    ActionType.LAUNCH_APP -> {
        val pkg = binding.launchPackage?.takeIf { it.isNotBlank() } ?: "패키지 미지정"
        "실행할 앱 · ${binding.launchDisplayName} ($pkg)"
    }
    ActionType.BACK -> "안드로이드 시스템 뒤로가기 · 좌표 없이 동작합니다"
}

@Composable
private fun AppBadge(packageName: String?, accent: Color) {
    val letter = when (packageName) {
        DeliveryApps.BAEMIN.packageName -> "배"
        DeliveryApps.COUPANG.packageName -> "쿠"
        else -> "전"
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(accent.copy(alpha = 0.16f), CircleShape)
            .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun PillTag(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                PillShape
            )
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}
