package com.jdene.riderremote.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.data.MacroBackup

/**
 * 1.1.0: 백업 파일을 불러오기 전에 한 번 묻는 창.
 *
 * 기존 매크로를 통째로 바꾸기 때문에, 파일에 몇 개가 들어 있는지와 지금 몇 개가 바뀌는지를
 * 함께 보여 줍니다. 읽지 못한 항목이 있으면 그 개수도 알립니다.
 */
@Composable
fun BackupImportDialog(
    parsed: MacroBackup.Parsed,
    currentMacroCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val savedAt = parsed.exportedAtMillis?.let {
        DateFormat.format("yyyy-MM-dd HH:mm", it).toString()
    }
    val message = if (savedAt == null) {
        stringResource(R.string.backup_import_message, parsed.macros.size, currentMacroCount)
    } else {
        stringResource(
            R.string.backup_import_message_dated,
            parsed.macros.size,
            savedAt,
            currentMacroCount
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_import_title), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                if (parsed.skipped > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.backup_import_skipped, parsed.skipped),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.backup_import_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.backup_import_confirm), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
