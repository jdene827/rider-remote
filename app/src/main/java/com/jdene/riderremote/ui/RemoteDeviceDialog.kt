package com.jdene.riderremote.ui

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R

@Composable
fun RemoteDeviceDialog(
    currentDeviceName: String,
    onSelectDevice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val externalDevices = remember(context) { getExternalInputDevices(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.remote_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.remote_dialog_desc_1),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.remote_dialog_desc_2),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDevice("") }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = currentDeviceName.isBlank(),
                        onClick = { onSelectDevice("") }
                    )
                    Text(
                        text = stringResource(R.string.remote_dialog_all),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (currentDeviceName.isBlank()) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                if (externalDevices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.remote_dialog_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    externalDevices.forEach { deviceName ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDevice(deviceName) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (currentDeviceName == deviceName),
                                onClick = { onSelectDevice(deviceName) }
                            )
                            Text(
                                text = deviceName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (currentDeviceName == deviceName) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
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
}

private fun getExternalInputDevices(context: Context): List<String> {
    val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
    val deviceIds = inputManager?.inputDeviceIds ?: return emptyList()
    return deviceIds.map { id ->
        inputManager.getInputDevice(id)
    }.filterNotNull().filter { device ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            device.isExternal
        } else {
            device.id != 0
        }
    }.map { it.name }.filter { it.isNotBlank() }.distinct()
}
