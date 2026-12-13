package com.jdene.riderremote.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jdene.riderremote.R
import com.jdene.riderremote.ui.theme.RiderPalette

private val BatteryCardShape = RoundedCornerShape(16.dp)
private val BatteryButtonShape = RoundedCornerShape(14.dp)

/** 지금 이 앱이 배터리 최적화에서 제외('제한 없음')되어 있는지 확인합니다. 권한 없이 확인할 수 있습니다. */
fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return power.isIgnoringBatteryOptimizations(context.packageName)
}

/**
 * '제한 없음'으로 바꿀 설정 화면을 엽니다.
 *
 * 매니페스트에 REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 권한을 넣고 다이얼로그를 띄우는 방법은
 * Google Play 정책에서 제한되므로 쓰지 않습니다. 권한이 필요 없는 이 앱의 '앱 정보' 화면을 열고,
 * 사용자가 그 안의 '배터리'에서 '제한 없음'을 고릅니다.
 */
fun openBatteryOptimizationSettings(context: Context, packageName: String) {
    val details = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:$packageName")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val optimizationList = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val allSettings = Intent(Settings.ACTION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // Android 11+ 패키지 가시성 때문에 resolveActivity() 가 null 로 나올 수 있어
    // 미리 확인하지 않고 바로 열어 보고, 안 열리면 다음 후보로 넘어갑니다.
    for (intent in listOf(details, optimizationList, allSettings)) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

/**
 * 배터리 최적화 제외('제한 없음') 상태 카드.
 *
 * - 제외되어 있으면 한 줄짜리 민트 체크 줄로 접어 홈 화면 스크롤을 늘리지 않습니다.
 * - 제외되어 있지 않으면 끊김 원인을 알려 주고 '제한 없음 설정' 버튼을 보여 줍니다.
 */
@Composable
fun BatteryOptimizationCard(
    exempt: Boolean,
    onOpenSettings: () -> Unit
) {
    if (exempt) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    BatteryButtonShape
                )
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, BatteryButtonShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = RiderPalette.Mint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_battery_on),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        Card(
            shape = BatteryCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.30f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_battery_off_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = stringResource(R.string.home_battery_off_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(onClick = onOpenSettings, shape = BatteryButtonShape) {
                        Text(stringResource(R.string.home_battery_action))
                    }
                }
            }
        }
    }
}