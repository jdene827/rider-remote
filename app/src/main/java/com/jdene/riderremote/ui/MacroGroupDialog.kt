package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.GroupColors
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.ui.theme.RiderSwitch

/**
 * 1.1.2: 매크로 그룹 관리 다이얼로그.
 * 1.1.3: 그룹별 앱 지정(다중 선택)과 앱에 맞춰 자동 ON/OFF 스위치를 추가합니다.
 * 1.2.0: 새 그룹 이름을 비워도 추가할 수 있습니다(빈 이름은 화면에서 `미지정`으로 보입니다).
 * 1.2.4: 앱 칩(탭)마다 색을 고를 수 있습니다.
 *
 * 그룹 목록(기본 그룹 포함)을 보여 주고, 새 그룹 추가·이름 변경·삭제·앱 지정·자동 ON/OFF·색을 처리합니다.
 * 기본 그룹은 이름을 바꿀 수는 있지만 삭제할 수는 없습니다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MacroGroupDialog(
    groups: List<MacroGroup>,
    bindings: List<MacroBinding>,
    onAddGroup: (String) -> Unit,
    onRenameGroup: (id: String, name: String) -> Unit,
    onDeleteGroup: (id: String) -> Unit,
    onSetGroupApps: (id: String, packageNames: List<String>, packageLabels: List<String>) -> Unit = { _, _, _ -> },
    onSetGroupAutoToggle: (id: String, auto: Boolean) -> Unit = { _, _ -> },
    /** 1.2.4: 앱 칩(탭) 색 지정 */
    onSetGroupColor: (id: String, colorArgb: Int?) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    var newGroupName by remember { mutableStateOf("") }

    var renamingGroup by remember { mutableStateOf<MacroGroup?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showRenameEmptyError by remember { mutableStateOf(false) }

    var deletingGroup by remember { mutableStateOf<MacroGroup?>(null) }
    var pickingAppsForGroup by remember { mutableStateOf<MacroGroup?>(null) }

    val knownGroupIds = remember(groups) { groups.map { it.id }.toSet() }
    val defaultDisplayName = stringResource(R.string.group_name_default)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.group_manage_title),
                fontWeight = FontWeight.Bold
            )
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
                    text = stringResource(R.string.group_manage_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                groups.forEach { group ->
                    val count = bindings.count { binding ->
                        if (group.id == MacroGroup.DEFAULT_ID) {
                            binding.groupId == MacroGroup.DEFAULT_ID || binding.groupId !in knownGroupIds
                        } else {
                            binding.groupId == group.id
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = groupDisplayName(group),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.home_group_count, count),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        renamingGroup = group
                                        renameText = group.name.ifBlank { defaultDisplayName }
                                        showRenameEmptyError = false
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = stringResource(R.string.group_rename_title),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (group.id != MacroGroup.DEFAULT_ID) {
                                    IconButton(onClick = { deletingGroup = group }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.group_delete_button),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.width(4.dp))
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { pickingAppsForGroup = group }
                                ) {
                                    Text(
                                        text = if (group.packageNames.isNotEmpty()) {
                                            stringResource(R.string.group_apps_button, group.packageNames.size)
                                        } else {
                                            stringResource(R.string.group_apps_none)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (group.packageNames.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.group_apps_none_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    val appNames = group.packageLabels.ifEmpty { group.packageNames }
                                    Text(
                                        text = appNames.joinToString(", "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.group_color_title),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                // 1.2.4: 앱 칩 색 — 고른 색이 그 앱 전용 매크로 슬롯에 보입니다.
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GroupColors.palette.forEach { argb ->
                                        val picked = group.colorArgb == argb
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color(argb))
                                                .border(
                                                    width = if (picked) 2.dp else 1.dp,
                                                    color = if (picked) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant
                                                    },
                                                    shape = CircleShape
                                                )
                                                .clickable { onSetGroupColor(group.id, argb) }
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.group_auto_toggle_title),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = stringResource(R.string.group_auto_toggle_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                RiderSwitch(
                                    checked = group.autoToggleByApp,
                                    onCheckedChange = { checked ->
                                        onSetGroupAutoToggle(group.id, checked)
                                    }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        placeholder = { Text(stringResource(R.string.group_add_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val trimmed = newGroupName.trim()
                            onAddGroup(trimmed)
                            newGroupName = ""
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.group_add_button),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        }
    )

    pickingAppsForGroup?.let { target ->
        AppPickerDialog(
            preselectedPackages = target.packageNames.toSet(),
            multiSelect = true,
            onDismiss = { pickingAppsForGroup = null },
            onSelectApps = { items ->
                onSetGroupApps(
                    target.id,
                    items.map { it.packageName },
                    items.map { it.label }
                )
                pickingAppsForGroup = null
            }
        )
    }

    renamingGroup?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingGroup = null },
            title = { Text(stringResource(R.string.group_rename_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = {
                            renameText = it
                            if (showRenameEmptyError && it.trim().isNotEmpty()) {
                                showRenameEmptyError = false
                            }
                        },
                        placeholder = { Text(stringResource(R.string.group_add_hint)) },
                        singleLine = true,
                        isError = showRenameEmptyError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (showRenameEmptyError) {
                        Text(
                            text = stringResource(R.string.group_name_empty),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isEmpty()) {
                            showRenameEmptyError = true
                        } else {
                            onRenameGroup(target.id, trimmed)
                            renamingGroup = null
                        }
                    }
                ) {
                    Text(stringResource(R.string.group_rename_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingGroup = null }) {
                    Text(stringResource(R.string.group_cancel))
                }
            }
        )
    }

    deletingGroup?.let { target ->
        val moveCount = bindings.count { it.groupId == target.id }
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            title = { Text(stringResource(R.string.group_delete_button)) },
            text = {
                Text(
                    stringResource(
                        R.string.group_delete_confirm,
                        groupDisplayName(target),
                        moveCount
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGroup(target.id)
                        deletingGroup = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.group_delete_button),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) {
                    Text(stringResource(R.string.group_cancel))
                }
            }
        )
    }
}