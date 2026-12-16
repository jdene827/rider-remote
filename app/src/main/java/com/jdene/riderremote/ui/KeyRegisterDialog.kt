package com.jdene.riderremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.RegisteredKey
import com.jdene.riderremote.data.TriggerButton

@Composable
fun KeyRegisterDialog(
    store: MacroStore,
    onDismiss: () -> Unit
) {
    var registeredKeys by remember { mutableStateOf(store.registeredKeys()) }
    var isLearning by remember { mutableStateOf(false) }
    val lastLearnedKey by KeyLearn.lastKey.collectAsState()

    var renamingKey by remember { mutableStateOf<RegisteredKey?>(null) }
    var renameText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            KeyLearn.stop()
        }
    }

    LaunchedEffect(lastLearnedKey, isLearning) {
        val key = lastLearnedKey
        if (isLearning && key != null) {
            val defaultLabel = TriggerButton.labelFor(key.keyCode)
            store.addRegisteredKey(
                keyCode = key.keyCode,
                label = defaultLabel,
                deviceName = key.deviceName,
                isExternal = key.isExternal
            )
            registeredKeys = store.registeredKeys()
            isLearning = false
            KeyLearn.stop()
        }
    }

    AlertDialog(
        onDismissRequest = {
            KeyLearn.stop()
            onDismiss()
        },
        title = {
            Text(
                text = stringResource(R.string.key_register_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.key_register_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        modifier = Modifier.weight(1f),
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
                                stringResource(R.string.key_register_learning)
                            } else {
                                stringResource(R.string.key_register_start_learn)
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            TriggerButton.presets.forEach { preset ->
                                store.addRegisteredKey(
                                    keyCode = preset.keyCode,
                                    label = preset.label,
                                    deviceName = null,
                                    isExternal = true
                                )
                            }
                            registeredKeys = store.registeredKeys()
                        }
                    ) {
                        Text(stringResource(R.string.key_register_presets))
                    }
                }

                if (isLearning) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.key_register_learning_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                HorizontalDivider()

                if (registeredKeys.isEmpty()) {
                    Text(
                        text = stringResource(R.string.key_register_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(registeredKeys, key = { it.keyCode }) { regKey ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = regKey.displayLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = TriggerButton.keyCodeName(regKey.keyCode),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        val devName = regKey.deviceName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.key_register_unknown_device)
                                        val badge = if (regKey.isExternal) stringResource(R.string.key_register_badge_external) else stringResource(R.string.key_register_badge_virtual)
                                        Text(
                                            text = "$devName · $badge",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            renamingKey = regKey
                                            renameText = regKey.label
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = stringResource(R.string.common_edit),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            store.removeRegisteredKey(regKey.keyCode)
                                            registeredKeys = store.registeredKeys()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.common_delete),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    KeyLearn.stop()
                    onDismiss()
                }
            ) {
                Text(
                    text = stringResource(R.string.common_close),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {}
    )

    renamingKey?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingKey = null },
            title = { Text(stringResource(R.string.key_register_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    placeholder = { Text(stringResource(R.string.key_register_rename_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.renameRegisteredKey(target.keyCode, renameText)
                        registeredKeys = store.registeredKeys()
                        renamingKey = null
                    }
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingKey = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}