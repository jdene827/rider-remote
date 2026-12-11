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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
        title = { Text("리모콘 기기 선택") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "선택한 리모콘의 키만 매크로로 동작하며, 스마트폰 본체 버튼은 원래대로 동작합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "목록에 리모콘이 안 보이면 '모든 리모콘'을 고르세요. 0.2.5부터는 가상·미디어 키로 들어오는 리모콘 신호도 받습니다.",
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
                        text = "모든 리모콘 (외부 기기 전체)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (currentDeviceName.isBlank()) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                if (externalDevices.isEmpty()) {
                    Text(
                        text = "현재 연결된 외부 입력 장치가 없습니다.\n리모콘을 블루투스로 연결한 뒤 다시 열어 주세요.",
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
                Text("닫기")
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
