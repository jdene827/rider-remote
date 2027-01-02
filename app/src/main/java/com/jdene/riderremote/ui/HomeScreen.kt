package com.jdene.riderremote.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jdene.riderremote.BuildConfig
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ConsentManager
import com.jdene.riderremote.data.DailyActivationStore
import com.jdene.riderremote.data.LastKeyReport
import com.jdene.riderremote.data.VisualStyle
import com.jdene.riderremote.ui.theme.RiderPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    batteryOptimizationExempt: Boolean,
    micPermissionGranted: Boolean,
    lastKey: LastKeyReport?,
    lastBackupAtMillis: Long,
    macroCount: Int,
    onOpenAccessibility: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onClearLastKey: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val privacyOptionsRequired by ConsentManager.privacyOptionsRequired.collectAsState()
    val nowMs = System.currentTimeMillis()
    val activationActive = DailyActivationStore.isActive(context, nowMs)
    val remainingMs = DailyActivationStore.remainingMillis(context, nowMs)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // [1.2.26] 24시간 활성화 상태 배지 카드
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (activationActive) RiderPalette.SurfaceElevated else RiderPalette.CardBackground
            ),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, if (activationActive) RiderPalette.Mint.copy(alpha = 0.5f) else RiderPalette.BorderColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activationActive) {
                            val hours = remainingMs / (1000 * 60 * 60)
                            val mins = (remainingMs / (1000 * 60)) % 60
                            stringResource(R.string.home_activation_active, hours, mins)
                        } else {
                            stringResource(R.string.home_activation_expired)
                        },
                        color = if (activationActive) RiderPalette.Mint else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_activation_desc),
                        color = RiderPalette.MutedText,
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = {
                        DailyActivationStore.recordAppOpened(context)
                        (context as? android.app.Activity)?.recreate()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiderPalette.Mint)
                ) {
                    Text(text = stringResource(R.string.home_activation_refresh), color = RiderPalette.NightBackground, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 권한 및 상태 칩 카드
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = RiderPalette.CardBackground),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_status_title),
                    color = RiderPalette.SoftWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusChip(
                        label = stringResource(R.string.chip_accessibility),
                        active = accessibilityEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenAccessibility
                    )
                    StatusChip(
                        label = stringResource(R.string.chip_overlay),
                        active = overlayAllowed,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenOverlayPermission
                    )
                }
            }
        }

        // 백업 및 복원 카드
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = RiderPalette.CardBackground),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_backup_title),
                    color = RiderPalette.SoftWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportBackup,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = RiderPalette.SurfaceElevated)
                    ) {
                        Text(text = stringResource(R.string.home_backup_export), color = RiderPalette.SoftWhite)
                    }
                    Button(
                        onClick = onImportBackup,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = RiderPalette.SurfaceElevated)
                    ) {
                        Text(text = stringResource(R.string.home_backup_import), color = RiderPalette.SoftWhite)
                    }
                }
            }
        }

        // 앱 정보 및 개인정보 설정
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = RiderPalette.CardBackground),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name) + " v" + BuildConfig.VERSION_NAME,
                    color = RiderPalette.MutedText,
                    fontSize = 14.sp
                )
                if (privacyOptionsRequired) {
                    TextButton(onClick = {
                        ConsentManager.showPrivacyOptionsForm(context.findActivity() ?: return@TextButton) {}
                    }) {
                        Text(text = stringResource(R.string.settings_privacy_options), color = RiderPalette.Mint)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = if (active) RiderPalette.Mint.copy(alpha = 0.15f) else RiderPalette.SurfaceElevated,
        border = BorderStroke(1.dp, if (active) RiderPalette.Mint else RiderPalette.BorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (active) RiderPalette.Mint else Color.Gray, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (active) RiderPalette.Mint else RiderPalette.MutedText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}