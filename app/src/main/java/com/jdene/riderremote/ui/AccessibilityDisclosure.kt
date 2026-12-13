package com.jdene.riderremote.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R

/**
 * 1.1.8: Google Play 접근성 API 정책이 요구하는 명시적 동의(prominent disclosure) 상태.
 *
 * 동의를 한 번 받으면 기기에 저장하고, 그 뒤에는 '켜기'에서 바로 설정 화면으로 갑니다.
 * 앱을 삭제하면 이 값도 함께 사라집니다.
 */
object AccessibilityConsent {

    private const val PREFS = "accessibility_consent"
    private const val KEY_ACCEPTED = "accepted"

    fun isAccepted(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACCEPTED, false)

    fun accept(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACCEPTED, true)
            .apply()
    }
}

/**
 * 개인정보처리방침 공개 주소. Play Console 의 '개인정보처리방침' 칸에도 같은 주소를 넣습니다.
 */
const val PRIVACY_POLICY_URL = "https://jdene827g.github.io/rider-remote/privacy.html"

/**
 * 접근성 서비스를 켜기 전에 보여 주는 동의 화면.
 *
 * - 무엇을 왜 읽는지, 저장·전송·캡처하지 않는다는 점을 앱 화면 안에서 직접 알립니다.
 * - '동의하고 설정 열기'를 눌러야만 시스템 설정으로 넘어가고, '거부'를 누르면 넘어가지 않습니다.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDecline,
        title = {
            Text(
                text = stringResource(R.string.disclosure_title),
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
                    text = stringResource(R.string.disclosure_body_1),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.disclosure_body_2),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.disclosure_body_3),
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = { openPrivacyPolicy(context) }) {
                    Text(stringResource(R.string.disclosure_privacy_link))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept) {
                Text(
                    text = stringResource(R.string.disclosure_accept),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline) {
                Text(stringResource(R.string.disclosure_decline))
            }
        }
    )
}

/** 방침 링크를 기본 브라우저로 엽니다. 브라우저가 없어도 앱이 죽지 않게 감쌉니다. */
private fun openPrivacyPolicy(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}