package com.jdene.riderremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.ads.ExitBannerAd

/**
 * 1.2.10: 뒤로가기를 눌렀을 때 바로 종료하지 않고 묻는 `앱을 종료할까요?` 확인 창.
 *
 * 본문 아래에 중간 사각형(300×250dp) 배너 광고를 함께 보여 줍니다.
 * (바로(`baro`) 앱의 종료 확인 창 광고와 같은 방식이며, 광고를 못 받으면 그 영역만 접힙니다.)
 */
@Composable
fun ExitConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.exit_dialog_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.exit_dialog_message),
                    modifier = Modifier.fillMaxWidth()
                )
                ExitBannerAd()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.exit_dialog_confirm),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.exit_dialog_cancel))
            }
        }
    )
}
