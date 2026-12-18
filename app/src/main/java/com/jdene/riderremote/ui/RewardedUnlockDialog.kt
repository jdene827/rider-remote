package com.jdene.riderremote.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.jdene.riderremote.R

/**
 * 1.2.10: 보상형 광고를 보면 잠금이 풀린다는 안내 창.
 *
 * `광고 보고 열기`를 누르면 [onConfirm] 이 불리고, 취소하면 [onDismiss] 가 불립니다.
 * 실제 광고 표시와 해제 처리는 이 창을 띄운 쪽(MainActivity)이 맡습니다.
 */
@Composable
fun RewardedUnlockDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, fontWeight = FontWeight.Bold)
        },
        text = {
            Text(text = message)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
