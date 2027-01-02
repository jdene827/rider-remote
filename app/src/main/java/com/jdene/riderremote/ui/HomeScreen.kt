package com.jdene.riderremote.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jdene.riderremote.BuildConfig
import com.jdene.riderremote.R
import com.jdene.riderremote.ads.ConsentManager
import com.jdene.riderremote.data.DailyActivationPolicy
import com.jdene.riderremote.data.DailyActivationStore
import com.jdene.riderremote.ads.RewardedAdManager
import com.jdene.riderremote.ads.findActivity
import com.jdene.riderremote.data.LastKeyReport
import com.jdene.riderremote.ui.theme.RiderAccentTile
import com.jdene.riderremote.ui.theme.RiderIcons
import com.jdene.riderremote.ui.theme.RiderPalette

private val PillShape = RoundedCornerShape(999.dp)
private val CardShape = RoundedCornerShape(20.dp)
private val ButtonShape = RoundedCornerShape(16.dp)

/**
 * 1.2.16: 함께 쓰기 좋은 앱 — 바로(Baro).
 * 바로의 화면 위 플로팅 버튼에서 보이스 터치 ON/OFF 를 바로 토글할 수 있어 설정 탭 하단에서 이어 줍니다.
 */
private const val BARO_PACKAGE = "app.baro"
private const val BARO_MARKET_URL = "market://details?id=$BARO_PACKAGE"
private const val BARO_PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=$BARO_PACKAGE"

/** 바로 앱이 설치돼 있고 열 수 있는 화면이 있는지 확인합니다(Android 11+ 는 <queries> 의 app.baro 선언으로 조회). */
private fun baroLaunchIntent(context: Context): Intent? =
    runCatching { context.packageManager.getLaunchIntentForPackage(BARO_PACKAGE) }.getOrNull()

private fun isBaroInstalled(context: Context): Boolean = baroLaunchIntent(context) != null

/** 바로 앱을 엽니다. 설치돼 있지 않거나 열지 못하면 Play 스토어 설치 화면으로 넘어갑니다. */
private fun openBaroApp(context: Context) {
    val launchIntent = baroLaunchIntent(context)
    val opened = launchIntent != null && runCatching {
        context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!opened) openBaroPlayStore(context)
}

/** Play 스토어 앱(market://)을 먼저 열고, 없으면 웹 주소로 Play 스토어 설치 화면을 엽니다. */
private fun openBaroPlayStore(context: Context) {
    val market = Intent(Intent.ACTION_VIEW, Uri.parse(BARO_MARKET_URL))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(market) }.isSuccess) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(BARO_PLAY_STORE_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * 1.2.14 v10: 하단 3탭 중 **`설정` 탭**.
 *
 * `보이스` 탭을 따로 떼어 내고, 설정에는 **필수 것만** 남겼습니다.
 *  - 권한 (접근성 · 오버레이 · 마이크 · 배터리 최적화)
 *  - 백업 / 복원
 *  - 리모콘 키 입력 진단 (기본 접힘)
 *  - 함께 쓰기 좋은 앱 · 바로 (하단)
 *  - 앱 정보
 *
 * 리모콘 동작 설정(리모콘 켜기·시각화·기기 지정·키 필터)은 `보드` 탭 상단 `리모콘 설정` 으로 옮겼고,
 * 보이스 터치 설정은 `보이스` 탭으로 옮겼습니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    onImportBackup: () -> Unit
) {
    val context = LocalContext.current
    var showKeyDiag by rememberSaveable { mutableStateOf(false) }
    // 1.2.22: UMP 가 광고 개인정보 설정 진입점을 요구(REQUIRED)하는 지역에서만 설정 항목을 보여 준다.
    val privacyOptionsRequired by ConsentManager.privacyOptionsRequired.collectAsState()

    // 1.2.16: 바로 앱 설치 여부 — Play 스토어에서 설치하고 돌아오면 '바로 열기' 로 바뀌도록 onResume 마다 다시 확인합니다.
    val lifecycleOwner = LocalLifecycleOwner.current
    var baroInstalled by remember { mutableStateOf(isBaroInstalled(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                baroInstalled = isBaroInstalled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {},
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // C안: 바이올렛 그라데이션 설정 타일 + 제목
                        RiderAccentTile(size = 30.dp, corner = 9.dp) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_title),
                            fontWeight = FontWeight.Bold
                        )
                        VersionPill()
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 상단 상태 요약 칩 — 권한 상태를 한눈에
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(label = stringResource(R.string.home_status_accessibility), on = accessibilityEnabled)
                StatusPill(label = stringResource(R.string.home_status_overlay), on = overlayAllowed)
                StatusPill(label = stringResource(R.string.home_status_mic), on = micPermissionGranted)
            }
            // 1.2.26 (#120): 배터리 절약 안내 및 수동 ON/OFF 토글 (24시간 미접속 시 자동 일시정지)
            var manualEnabled by remember { mutableStateOf(DailyActivationStore.isManualEnabled(context)) }
            val nowMs = remember(manualEnabled) { System.currentTimeMillis() }
            val lastOpenedAtMs = remember(nowMs) { DailyActivationStore.lastOpenedAtMs(context) }
            val dailyActive = DailyActivationPolicy.isActive(lastOpenedAtMs, nowMs, manualEnabled)
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.daily_activation_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.daily_activation_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusPill(
                            label = if (dailyActive) {
                                stringResource(
                                    R.string.daily_activation_badge_active,
                                    DailyActivationPolicy.remainingHours(lastOpenedAtMs, nowMs),
                                    DailyActivationPolicy.remainingMinutes(lastOpenedAtMs, nowMs)
                                )
                            } else {
                                stringResource(R.string.daily_activation_badge_expired)
                            },
                            on = dailyActive
                        )
                    }
                    Switch(
                        checked = manualEnabled,
                        onCheckedChange = { checked ->
                            manualEnabled = checked
                            DailyActivationStore.setManualEnabled(context, checked)
                            if (checked) {
                                DailyActivationStore.recordAppOpened(context)
                            }
                        }
                    )
                }
            }

            // 1.2.24: 리모콘·보이스 터치 안내 — 외부 블루투스 기기 없이도 보이스 터치로 조작할 수 있음을 함께 알립니다.
            RemoteVoiceGuideBanner()

            if (!accessibilityEnabled || !overlayAllowed) {
                PermissionBanner(
                    accessibilityEnabled = accessibilityEnabled,
                    overlayAllowed = overlayAllowed,
                    onOpenAccessibility = onOpenAccessibility,
                    onOpenOverlayPermission = onOpenOverlayPermission
                )
            } else {
                CompactPermissionRow(onOpenSettings = onOpenAccessibility)
            }

            // 1.2.14 v10: 마이크 권한(보이스 터치) — 설정 탭의 권한 항목으로 함께 보여 줍니다.
            Card(
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_permissions_mic_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (micPermissionGranted) {
                                stringResource(R.string.home_voice_mic_granted)
                            } else {
                                stringResource(R.string.home_voice_mic_needed)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (micPermissionGranted) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.home_permissions_mic_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!micPermissionGranted) {
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onRequestMicPermission,
                            shape = ButtonShape,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.home_voice_grant), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 배터리 최적화 제외('제한 없음') — 절전으로 접근성 서비스가 잠들면 리모콘이 끊깁니다.
            BatteryOptimizationCard(
                exempt = batteryOptimizationExempt,
                onOpenSettings = onOpenBatterySettings
            )

            BackupCard(
                macroCount = macroCount,
                lastBackupAtMillis = lastBackupAtMillis,
                onExport = onExportBackup,
                onImport = onImportBackup
            )

            // 1.2.22: UMP 동의 양식의 '광고 개인정보 설정' 진입점 — REQUIRED(EEA·영국·스위스 등)일 때만 보이고
            // 한국·미국 등 비대상 지역에서는 숨김. 누르면 공식 UMP 개인정보 옵션 양식을 다시 연다.
            if (privacyOptionsRequired) {
                Card(
                    onClick = {
                        val activity = context.findActivity()
                        if (activity != null) {
                            ConsentManager.showPrivacyOptionsForm(activity) { errorMessage ->
                                if (errorMessage != null) {
                                    Toast.makeText(
                                        context,
                                        R.string.privacy_options_open_failed,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    },
                    shape = CardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.privacy_options_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.privacy_options_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 1.2.24: ☕ 광고 1회 보고 개발자 응원하기 — 보상·기능 해제 없음, 기존 보상형 광고 단위 재사용
            SupportAdCard()

            // 리모콘 키 입력 진단 — 기본 접힘 아코디언
            Card(
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showKeyDiag = !showKeyDiag }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_key_diag_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showKeyDiag) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showKeyDiag) {
                        LastKeyCard(lastKey = lastKey, onClear = onClearLastKey)
                    }
                }
            }

            // 1.2.16: 설정 탭 하단 — 함께 쓰기 좋은 앱 · 바로 (앱 정보 바로 위)
            CompanionAppBaroCard(
                baroInstalled = baroInstalled,
                onOpenBaro = { openBaroApp(context) },
                onOpenPlayStore = { openBaroPlayStore(context) }
            )

            // 앱 정보
            Card(
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_app_info_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.settings_app_info_version,
                                BuildConfig.VERSION_NAME.removeSuffix("-debug"),
                                BuildConfig.VERSION_CODE
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = context.packageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onOpenAppInfo,
                        shape = ButtonShape,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.settings_app_info_open), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Text(
                text = stringResource(R.string.settings_footer_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

/**
 * 1.2.16: 설정 탭 하단 '함께 쓰기 좋은 앱 · 바로' 카드 (C안 테마).
 *
 * 바로의 화면 위 플로팅 버튼으로 보이스 터치를 켜고 끌 수 있다는 안내와 함께,
 * 설치돼 있으면 '바로 열기', 설치돼 있지 않으면 'Play 스토어에서 보기' 버튼을 보여 줍니다.
 */
@Composable
private fun CompanionAppBaroCard(
    baroInstalled: Boolean,
    onOpenBaro: () -> Unit,
    onOpenPlayStore: () -> Unit
) {
    Card(
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RiderAccentTile(size = 34.dp, corner = 10.dp) {
                    Icon(
                        imageVector = RiderIcons.FloatingDot,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.settings_companion_baro_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = stringResource(R.string.settings_companion_baro_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = if (baroInstalled) onOpenBaro else onOpenPlayStore,
                shape = ButtonShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(
                        if (baroInstalled) {
                            R.string.settings_companion_baro_open
                        } else {
                            R.string.settings_companion_baro_store
                        }
                    ),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun VersionPill() {
    val version = BuildConfig.VERSION_NAME.removeSuffix("-debug")
    Text(
        text = "v$version",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                shape = PillShape
            )
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

@Composable
private fun StatusPill(label: String, on: Boolean) {
    val color = if (on) RiderPalette.Mint else MaterialTheme.colorScheme.onSurfaceVariant
    val stateText = stringResource(if (on) R.string.common_on else R.string.common_off)
    Row(
        modifier = Modifier
            .background(color.copy(alpha = if (on) 0.14f else 0.08f), PillShape)
            .border(1.dp, color.copy(alpha = 0.35f), PillShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$label $stateText",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** 0.2.5: 마지막으로 받은 리모콘 키와 처리 결과(통과·차단)를 한 카드에 보여 줍니다. */
@Composable
private fun LastKeyCard(lastKey: LastKeyReport?, onClear: () -> Unit) {
    Surface(
        shape = ButtonShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.diag_card_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (lastKey != null) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.common_clear), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (lastKey == null) {
                Text(
                    text = "${stringResource(R.string.diag_empty)}\n${stringResource(R.string.home_diag_empty_hint)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.diag_key_format,
                        lastKey.keyName,
                        deviceText(lastKey),
                        timeText(lastKey.atMillis)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = lastKey.verdict,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lastKey.passed) RiderPalette.Mint else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun deviceText(report: LastKeyReport): String {
    val name = report.deviceName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.diag_device_none)
    val kind = when {
        report.external -> stringResource(R.string.diag_device_external)
        report.virtualDevice -> stringResource(R.string.diag_device_virtual)
        else -> stringResource(R.string.diag_device_unknown)
    }
    return "$name · $kind"
}

private fun timeText(atMillis: Long): String = DateFormat.format("HH:mm:ss", atMillis).toString()

/**
 * 1.2.24: 리모콘·보이스 터치 안내 배너.
 *
 * 1.1.1의 `외부 블루투스 리모콘 필요` 경고를 대신해, 리모콘 버튼 매크로뿐 아니라
 * 외부 기기 없이도 보이스 터치(상시 듣기·플로팅 버튼)로 화면을 조작할 수 있다는 점을 안내합니다.
 */
@Composable
private fun RemoteVoiceGuideBanner() {
    Surface(
        shape = ButtonShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_required_remote_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.home_required_remote_message),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.home_required_remote_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 1.2.24: ☕ 광고 1회 보고 개발자 응원하기 카드.
 *
 * 보상이나 기능 해제는 없고, 기존 보상형 광고 단위(`AdUnits.REWARDED`)를 그대로 재사용해 광고를 한 번 보여 줍니다.
 * 미리 받아 둔 광고가 없으면 '광고 불러오는 중…' 토스트를, 불러오기·표시 실패나 UMP 동의 전에는
 * 짧은 안내 토스트를 띄우고, 끝까지 보면 감사 토스트를, 중간에 닫으면 아쉬움 토스트를 띄웁니다.
 */
@Composable
private fun SupportAdCard() {
    val context = LocalContext.current
    Card(
        onClick = {
            val activity = context.findActivity()
            if (activity == null) {
                Toast.makeText(context, R.string.support_ad_unavailable, Toast.LENGTH_SHORT).show()
            } else {
                RewardedAdManager.show(
                    activity = activity,
                    onRewardEarned = {
                        Toast.makeText(context, R.string.support_ad_done, Toast.LENGTH_SHORT).show()
                    },
                    onDismissedWithoutReward = {
                        Toast.makeText(context, R.string.support_ad_not_watched, Toast.LENGTH_SHORT).show()
                    },
                    onLoading = {
                        Toast.makeText(context, R.string.support_ad_loading, Toast.LENGTH_SHORT).show()
                    },
                    loadFailMessageRes = R.string.support_ad_unavailable,
                    showFailMessageRes = R.string.support_ad_unavailable
                )
            }
        },
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.support_ad_button),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.support_ad_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionBanner(
    accessibilityEnabled: Boolean,
    overlayAllowed: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenOverlayPermission: () -> Unit
) {
    Card(
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    text = stringResource(R.string.home_permissions_warning_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!accessibilityEnabled) {
                PermissionLine(
                    title = stringResource(R.string.home_permissions_accessibility_title),
                    description = stringResource(R.string.home_permissions_accessibility_desc),
                    actionLabel = stringResource(R.string.home_permissions_turn_on),
                    onAction = onOpenAccessibility
                )
            }
            if (!overlayAllowed) {
                PermissionLine(
                    title = stringResource(R.string.home_permissions_overlay_title),
                    description = stringResource(R.string.home_permissions_overlay_desc),
                    actionLabel = stringResource(R.string.home_permissions_turn_on),
                    onAction = onOpenOverlayPermission
                )
            }
        }
    }
}

@Composable
private fun PermissionLine(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FilledTonalButton(onClick = onAction, shape = ButtonShape) {
            Text(actionLabel)
        }
    }
}

/** 권한이 모두 켜져 있을 때: 상태 카드 대신 한 줄로 접어 스크롤을 줄입니다. */
@Composable
private fun CompactPermissionRow(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ButtonShape
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ButtonShape)
            .padding(start = 14.dp, end = 4.dp),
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
            text = stringResource(R.string.home_permissions_all_on),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onOpenSettings) {
            Text(stringResource(R.string.common_settings), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun BackupCard(
    macroCount: Int,
    lastBackupAtMillis: Long,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    Card(
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.home_backup_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.home_backup_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (lastBackupAtMillis > 0L) {
                    stringResource(
                        R.string.home_backup_last,
                        backupTimeText(lastBackupAtMillis),
                        macroCount
                    )
                } else {
                    stringResource(R.string.home_backup_never, macroCount)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = ButtonShape,
                    onClick = onExport
                ) {
                    Text(stringResource(R.string.home_backup_export), fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = ButtonShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    onClick = onImport
                ) {
                    Text(stringResource(R.string.home_backup_import), fontWeight = FontWeight.SemiBold)
                }
            }
            Text(
                text = stringResource(R.string.home_backup_file_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun backupTimeText(atMillis: Long): String =
    DateFormat.format("MM-dd HH:mm", atMillis).toString()
