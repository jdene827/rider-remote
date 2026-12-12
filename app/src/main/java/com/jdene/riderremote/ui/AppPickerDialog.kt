package com.jdene.riderremote.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.LaunchApps

data class AppItem(val packageName: String, val label: String)

@Composable
fun AppPickerDialog(
    preselectedPackages: Set<String> = emptySet(),
    multiSelect: Boolean = false,
    onDismiss: () -> Unit,
    onSelectApps: (List<AppItem>) -> Unit
) {
    val context = LocalContext.current
    val allApps = remember(context) { loadInstalledLauncherApps(context) }
    var searchQuery by remember { mutableStateOf("") }

    var selectedPkgs by remember(preselectedPackages) {
        mutableStateOf(preselectedPackages.toSet())
    }

    val frequentApps = remember(allApps) {
        allApps.filter { it.packageName in LaunchApps.allPackageNames }
    }

    val filteredApps = remember(allApps, searchQuery) {
        if (searchQuery.isBlank()) {
            allApps
        } else {
            val q = searchQuery.trim().lowercase()
            allApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }

    val titleText = if (multiSelect) {
        stringResource(R.string.app_picker_multi_title)
    } else {
        stringResource(R.string.app_picker_title)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleText) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.app_picker_search)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (multiSelect) {
                    Text(
                        text = stringResource(R.string.macro_target_multi_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        val allSelected = selectedPkgs.isEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (multiSelect) {
                                        selectedPkgs = emptySet()
                                    } else {
                                        onSelectApps(emptyList())
                                    }
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (multiSelect) {
                                Checkbox(
                                    checked = allSelected,
                                    onCheckedChange = { selectedPkgs = emptySet() }
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.app_picker_all),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.app_picker_all_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }

                    if (searchQuery.isBlank() && frequentApps.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.app_picker_frequent),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        items(frequentApps) { app ->
                            AppPickerRow(
                                app = app,
                                multiSelect = multiSelect,
                                isSelected = app.packageName in selectedPkgs,
                                onClick = {
                                    if (multiSelect) {
                                        selectedPkgs = if (app.packageName in selectedPkgs) {
                                            selectedPkgs - app.packageName
                                        } else {
                                            selectedPkgs + app.packageName
                                        }
                                    } else {
                                        onSelectApps(listOf(app))
                                    }
                                }
                            )
                        }
                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            Text(
                                text = stringResource(R.string.app_picker_all_section),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }

                    items(filteredApps) { app ->
                        AppPickerRow(
                            app = app,
                            multiSelect = multiSelect,
                            isSelected = app.packageName in selectedPkgs,
                            onClick = {
                                if (multiSelect) {
                                    selectedPkgs = if (app.packageName in selectedPkgs) {
                                        selectedPkgs - app.packageName
                                    } else {
                                        selectedPkgs + app.packageName
                                    }
                                } else {
                                    onSelectApps(listOf(app))
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (multiSelect) {
                TextButton(
                    onClick = {
                        val result = allApps.filter { it.packageName in selectedPkgs }
                        onSelectApps(result)
                    }
                ) {
                    Text(stringResource(R.string.app_picker_confirm, selectedPkgs.size))
                }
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
private fun AppPickerRow(
    app: AppItem,
    multiSelect: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val displayLabel = when (app.packageName) {
        "com.skt.tmap.ku" -> stringResource(R.string.app_quick_tmap)
        "com.locnall.KimGiSa" -> stringResource(R.string.app_quick_kakao)
        "com.nhn.android.nmap" -> stringResource(R.string.app_quick_naver)
        else -> app.label
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (multiSelect) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onClick() }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun loadInstalledLauncherApps(context: Context): List<AppItem> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val resolveInfos = pm.queryIntentActivities(intent, 0)
    return resolveInfos.mapNotNull { ri ->
        val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
        val label = ri.loadLabel(pm)?.toString() ?: pkg
        AppItem(packageName = pkg, label = label)
    }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
}