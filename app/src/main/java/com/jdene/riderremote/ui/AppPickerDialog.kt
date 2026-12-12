package com.jdene.riderremote.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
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
    onSelectApps: (List<AppItem>) -> Unit,
    title: String? = null
) {
    val context = LocalContext.current
    val allApps = remember(context) { loadInstalledLauncherApps(context) }
    var searchQuery by remember { mutableStateOf("") }

    var selectedApps by remember(preselectedPackages, allApps) {
        val byPkg = allApps.associateBy { it.packageName }
        mutableStateOf(
            preselectedPackages.map { pkg -> byPkg[pkg] ?: AppItem(pkg, pkg) }
        )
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

    val toggleApp: (AppItem) -> Unit = { item ->
        selectedApps = if (selectedApps.any { it.packageName == item.packageName }) {
            selectedApps.filterNot { it.packageName == item.packageName }
        } else {
            selectedApps + item
        }
    }

    val dialogTitle = title ?: stringResource(
        if (multiSelect) R.string.app_picker_multi_title else R.string.app_picker_title
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.app_picker_search)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (multiSelect && selectedApps.isEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.app_picker_empty),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item(key = "all_apps_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (multiSelect && selectedApps.isEmpty()) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                )
                                .clickable {
                                    if (multiSelect) {
                                        selectedApps = emptyList()
                                    } else {
                                        onSelectApps(emptyList())
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                        item(key = "frequent_header") {
                            Text(
                                text = stringResource(R.string.app_picker_frequent),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        items(frequentApps, key = { "freq_${it.packageName}" }) { app ->
                            val isSelected = selectedApps.any { it.packageName == app.packageName }
                            AppRow(
                                app = app,
                                multiSelect = multiSelect,
                                selected = isSelected,
                                onClick = {
                                    if (multiSelect) toggleApp(app) else onSelectApps(listOf(app))
                                }
                            )
                        }
                        item(key = "all_section_header") {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            Text(
                                text = stringResource(R.string.app_picker_all_section),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }

                    items(filteredApps, key = { it.packageName }) { app ->
                        val isSelected = selectedApps.any { it.packageName == app.packageName }
                        AppRow(
                            app = app,
                            multiSelect = multiSelect,
                            selected = isSelected,
                            onClick = {
                                if (multiSelect) toggleApp(app) else onSelectApps(listOf(app))
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (multiSelect) {
                Button(onClick = { onSelectApps(selectedApps) }) {
                    Text(stringResource(R.string.app_picker_confirm, selectedApps.size))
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
private fun AppRow(
    app: AppItem,
    multiSelect: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val rowBg = if (multiSelect && selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (multiSelect) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onClick() }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (multiSelect && selected) FontWeight.SemiBold else FontWeight.Medium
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
        val rawLabel = ri.loadLabel(pm)?.toString() ?: pkg
        val displayLabel = when (pkg) {
            "com.skt.tmap.ku" -> context.getString(R.string.app_quick_tmap)
            "com.locnall.KimGiSa" -> context.getString(R.string.app_quick_kakao)
            "com.nhn.android.nmap" -> context.getString(R.string.app_quick_naver)
            else -> rawLabel
        }
        AppItem(packageName = pkg, label = displayLabel)
    }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
}