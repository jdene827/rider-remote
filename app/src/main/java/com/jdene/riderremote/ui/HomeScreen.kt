package com.jdene.riderremote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryApps
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.ScreenPoint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    remoteEnabled: Boolean,
    remoteDeviceName: String,
    bindings: List<MacroBinding>,
    draftStart: ScreenPoint?,
    draftEnd: ScreenPoint?,
    onOpenAccessibility: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onShowAim: () -> Unit,
    onOpenRemoteDevicePicker: () -> Unit,
    onAddNewMacro: () -> Unit,
    onQuickAdd: () -> Unit,
    onEditMacro: (MacroBinding) -> Unit,
    onTestMacro: (MacroBinding) -> Unit,
    onDelete: (String) -> Unit,
    onToggleRemote: (Boolean) -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("배달 리모콘") }) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "블루투스 리모콘 버튼으로 배달앱 화면을 탭·스와이프합니다.",
                style = MaterialTheme.typography.bodyMedium
            )

            StatusCard(
                title = "1. 접근성 서비스",
                ok = accessibilityEnabled,
                description = "리모콘 키를 감지하고 탭·스와이프를 실행하려면 필요합니다. 폰 본체 버튼은 건드리지 않습니다.",
                actionLabel = if (accessibilityEnabled) "설정 열기" else "권한 켜기",
                onAction = onOpenAccessibility
            )

            StatusCard(
                title = "2. 화면 위 오버레이",
                ok = overlayAllowed,
                description = "배민커넥트·쿠팡이츠 화면 위에 조준점을 띄우려면 필요합니다.",
                actionLabel = if (overlayAllowed) "권한 확인" else "권한 주기",
                onAction = onOpenOverlayPermission
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "3. 리모콘 매크로 사용",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "꺼 두면 리모콘 버튼이 원래대로 동작합니다.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = remoteEnabled, onCheckedChange = onToggleRemote)
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "리모콘 기기 지정",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (remoteDeviceName.isBlank()) {
                                "모든 리모콘 (외부 기기 전체)"
                            } else {
                                remoteDeviceName
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedButton(onClick = onOpenRemoteDevicePicker) {
                        Text("기기 선택")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = overlayAllowed,
                    onClick = onShowAim
                ) {
                    Text("조준점 띄우기")
                }

                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = onAddNewMacro
                ) {
                    Text("매크로 추가")
                }
            }

            Text(
                text = if (draftStart == null) {
                    "아직 찍은 좌표가 없습니다. 조준점을 띄워 버튼 위에 끌어다 놓으세요."
                } else {
                    "마지막 좌표 — 시작 (${draftStart.x.toInt()}, ${draftStart.y.toInt()})" +
                        (draftEnd?.let { " · 끝 (${it.x.toInt()}, ${it.y.toInt()})" } ?: "")
                },
                style = MaterialTheme.typography.bodySmall
            )

            if (draftStart != null) {
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onQuickAdd
                ) {
                    Text("이 좌표로 빠른 추가 (재생/한 번)")
                }
            }

            Text(
                text = "매크로 ${bindings.size}개",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (bindings.isEmpty()) {
                Text(
                    text = "등록된 매크로가 없습니다. 좌표를 찍고 매크로를 추가하면 바로 동작합니다.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Text(
                    text = "배달앱별로 묶어서 보여 줍니다. 배민커넥트·쿠팡이츠 매크로는 그 앱이 화면 앞에 있을 때만 동작합니다.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                bindings.sortedBy { DeliveryApps.orderOf(it.targetPackage) }.forEach { binding ->
                    MacroRow(
                        binding = binding,
                        onEdit = { onEditMacro(binding) },
                        onTest = { onTestMacro(binding) },
                        onDelete = { onDelete(binding.id) }
                    )
                }
            }

            Text(
                text = "조준점을 띄운 채 배달앱으로 넘어가 원을 끌어다 놓으면 그 자리에 탭·스와이프합니다. 원 위에 지금 좌표가 숫자로 보입니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Text(
                text = "매크로 추가 화면 위쪽 '배달 동작 프리셋'에서 수락·거절·배차받기·정보올리기·정보내리기·이전배달확인·뒤로가기를 고르면 설정이 한 번에 채워집니다. 좌표는 편집 화면에서 X/Y 숫자로 직접 넣거나, ±10 버튼으로 맞출 수 있습니다. '뒤로가기'는 좌표 없이 시스템 뒤로가기를 실행합니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    ok: Boolean,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (ok) "켜짐" else "꺼짐",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (ok) Color(0xFF66BB6A) else MaterialTheme.colorScheme.error
                )
            }
            Text(text = description, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun MacroRow(
    binding: MacroBinding,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${binding.button.label} · ${binding.pressType.label} → ${binding.actionType.label}" +
                            when (binding.actionType) {
                                ActionType.SWIPE -> " (${binding.durationMs}ms)"
                                // '앱 켜기'는 어떤 앱을 띄우는지가 카드에서 바로 보여야 합니다.
                                ActionType.LAUNCH_APP -> " → ${binding.launchDisplayName}"
                                else -> ""
                            },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val presetLabel = DeliveryPreset.labelOf(binding.preset)
                    if (presetLabel != null) {
                        Text(
                            text = "프리셋: $presetLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = binding.targetLabel ?: "모든 앱",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when (binding.targetPackage) {
                        DeliveryApps.BAEMIN.packageName -> Color(0xFF2AC1BC)
                        DeliveryApps.COUPANG.packageName -> Color(0xFFE5322B)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            val detailText = when (binding.actionType) {
                ActionType.SWIPE ->
                    "좌표: (${binding.start.x.toInt()}, ${binding.start.y.toInt()}) → (${binding.end.x.toInt()}, ${binding.end.y.toInt()})"
                ActionType.TAP ->
                    "좌표: (${binding.start.x.toInt()}, ${binding.start.y.toInt()})"
                ActionType.AUTO_TEXT -> {
                    val keywordText = if (binding.keywords.isEmpty()) "없음" else binding.keywords.joinToString(", ")
                    "찾는 글자: $keywordText"
                }
                ActionType.LAUNCH_APP -> {
                    val pkg = binding.launchPackage?.takeIf { it.isNotBlank() } ?: "패키지 미지정"
                    "실행할 앱: ${binding.launchDisplayName} ($pkg)"
                }
                ActionType.BACK -> "안드로이드 시스템 뒤로가기 · 좌표 없이 동작합니다"
            }
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTest,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text("지금 실행")
                }
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Text("편집")
                }
                TextButton(onClick = onDelete) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
