package com.jdene.riderremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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

/**
 * 1.2.14 검토 수정: 마이크 권한(RECORD_AUDIO)을 요청하기 전에 앱 안에서 먼저 보여 주는 짧은 안내.
 *
 * - 버튼을 누른 뒤 정해진 시간(기본 n초)만 듣고 말한 내용을 저장하지 않는다는 점
 * - 듣는 동안 상단에 초록 마이크 표시가 뜨는 점
 * - 음성은 기기 기본 `SpeechRecognizer` 엔진이 처리할 수 있다는 점
 * - 권한을 허용하지 않아도 기존 리모콘 기능은 그대로라는 점
 *
 * '동의하고 마이크 권한 허용'을 누를 때만 시스템 권한 요청 창으로 넘어갑니다.
 */
@Composable
fun VoiceMicDisclosureDialog(
    listenSeconds: Int,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.voice_disclosure_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_voice_notice_short, listenSeconds),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.home_voice_notice_more),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept) {
                Text(
                    text = stringResource(R.string.voice_disclosure_accept),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.voice_disclosure_decline))
            }
        }
    )
}

/**
 * 1.2.14: `상시 듣기(계속 듣기)` 을 켜기 전에 보여 주는 주의 안내.
 *
 * 듣는 내용은 저장하지 않지만, 초록 마이크 표시가 계속 켜지고 주변 소리를 계속 듣게 되므로
 * 배터리·발열·오인식·통화 중 중단 가능성을 먼저 쉬게 적어 동의를 받고 켭니다.
 */
@Composable
fun VoiceAlwaysListenDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.voice_always_disclosure_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = stringResource(R.string.voice_always_disclosure_body),
                style = MaterialTheme.typography.bodySmall
            )
        },
        confirmButton = {
            TextButton(onClick = onAccept) {
                Text(
                    text = stringResource(R.string.voice_always_disclosure_accept),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.voice_always_disclosure_decline))
            }
        }
    )
}
