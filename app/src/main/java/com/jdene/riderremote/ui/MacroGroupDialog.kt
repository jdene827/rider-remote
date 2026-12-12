package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup

@Composable
fun MacroGroupDialog(
    groups: List<MacroGroup>,
    bindings: List<MacroBinding>,
    onAddGroup: (String) -> Unit,
    onRenameGroup: (id: String, name: String) -> Unit,
    onDeleteGroup: (id: String) -> Unit,
    onSetGroupApps: (id: String, pkgs: List<String>, lbls: List<String>) -> Unit,
    onSetGroupAutoToggle: (id: String, auto: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var newGroupName by remember { mutableStateOf("") }
    var showAddEmptyError by remember { mutableStateOf(false) }

    var renamingGroup by remember { mutableStateOf<MacroGroup?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showRenameEmptyError by remember { mutableStateOf(false) }

    var deletingGroup by remember { mutableStateOf<MacroGroup?>(null) }
    var pickingAppsForGroup by remember { mutableStateOf<MacroGroup?>(null) }

    val knownGroupIds = remember(groups) { groups.map { it.id }.toSet() }
    val defaultDisplayName = stringResource(R.string.group_name_default)

    if (pickingAppsForGroup != null) {
        val targetGroup = pickingAppsForGroup!!
        AppPickerDialog(
            preselectedPackages = targetGroup.packageNames.toSet(),
            multiSelect = true,
            onDismiss = { pickingAppsForGroup = null },
            onSelectApps = { items ->
                val pkgs = items.map { it.packageName }
                val lbls = items.map { it.label }
                onSetGroupApps(targetGroup.id, pkgs, lbls)
                pickingAppsForGroup = null
            }
        )
    }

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
                    .heightIn(max = 500.dp)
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

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = groupDisplayName(group),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.home_group_count, count),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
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

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.group_auto_toggle_title),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(R.string.group_auto_toggle_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = group.autoToggleByApp,
                                    onCheckedChange = { auto ->
                                        onSetGroupAutoToggle(group.id, auto)
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val appsText = if (group.packageNames.isNotEmpty()) {
                                    stringResource(R.string.group_apps_button, group.packageNames.size)
                                } else {
                                    stringResource(R.string.group_apps_none)
                                }
                                Text(
                                    text = appsText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (group.packageNames.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { pickingAppsForGroup = group }
                                        .padding(vertical = 4.dp)
                                )
                                OutlinedButton(
                                    onClick = { pickingAppsForGroup = group }
                                ) {
                                    Text(stringResource(R.string.group_apps_pick_title))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = {
                            newGroupName = it
                            if (showAddEmptyError && it.trim().isNotEmpty()) {
                                showAddEmptyError = false
                            }
                        },
                        placeholder = { Text(stringResource(R.string.group_add_hint)) },
                        singleLine = true,
                        isError = showAddEmptyError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (showAddEmptyError) {
                        Text(
                            text = stringResource(R.string.group_name_empty),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val trimmed = newGroupName.trim()
                            if (trimmed.isEmpty()) {
                                showAddEmptyError = true
                            } else {
                                onAddGroup(trimmed)
                                newGroupName = ""
                                showAddEmptyError = false
                            }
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
        confirmButton = {},\n        dismissButton = {\n            TextButton(onClick = onDismiss) {\n                Text(stringResource(R.string.common_close))\n            }\n        }\n    )\n\n    renamingGroup?.let { target ->\n        AlertDialog(\n            onDismissRequest = { renamingGroup = null },\n            title = { Text(stringResource(R.string.group_rename_title)) },\n            text = {\n                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {\n                    OutlinedTextField(\n                        value = renameText,\n                        onValueChange = {\n                            renameText = it\n                            if (showRenameEmptyError && it.trim().isNotEmpty()) {\n                                showRenameEmptyError = false\n                            }\n                        },\n                        placeholder = { Text(stringResource(R.string.group_add_hint)) },\n                        singleLine = true,\n                        isError = showRenameEmptyError,\n                        modifier = Modifier.fillMaxWidth()\n                    )\n                    if (showRenameEmptyError) {\n                        Text(\n                            text = stringResource(R.string.group_name_empty),\n                            style = MaterialTheme.typography.labelSmall,\n                            color = MaterialTheme.colorScheme.error\n                        )\n                    }\n                }\n            },\n            confirmButton = {\n                TextButton(\n                    onClick = {\n                        val trimmed = renameText.trim()\n                        if (trimmed.isEmpty()) {\n                            showRenameEmptyError = true\n                        } else {\n                            onRenameGroup(target.id, trimmed)\n                            renamingGroup = null\n                        }\n                    }\n                ) {\n                    Text(stringResource(R.string.group_rename_button))\n                }\n            },\n            dismissButton = {\n                TextButton(onClick = { renamingGroup = null }) {\n                    Text(stringResource(R.string.group_cancel))\n                }\n            }\n        )\n    }\n\n    deletingGroup?.let { target ->\n        val moveCount = bindings.count { binding ->\n            if (target.id == MacroGroup.DEFAULT_ID) {\n                binding.groupId == MacroGroup.DEFAULT_ID || binding.groupId !in knownGroupIds\n            } else {\n                binding.groupId == target.id\n            }\n        }\n        AlertDialog(\n            onDismissRequest = { deletingGroup = null },\n            title = { Text(stringResource(R.string.group_delete_button)) },\n            text = {\n                Text(\n                    stringResource(\n                        R.string.group_delete_confirm,\n                        groupDisplayName(target),\n                        moveCount\n                    )\n                )\n            },\n            confirmButton = {\n                TextButton(\n                    onClick = {\n                        onDeleteGroup(target.id)\n                        deletingGroup = null\n                    }\n                ) {\n                    Text(\n                        text = stringResource(R.string.group_delete_button),\n                        color = MaterialTheme.colorScheme.error\n                    )\n                }\n            },\n            dismissButton = {\n                TextButton(onClick = { deletingGroup = null }) {\n                    Text(stringResource(R.string.group_cancel))\n                }\n            }\n        )\n    }\n}