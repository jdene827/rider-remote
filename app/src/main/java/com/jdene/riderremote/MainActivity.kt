package com.jdene.riderremote

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import com.google.firebase.crashlytics.FirebaseCrashlytics
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.jdene.riderremote.ads.ConsentManager
import com.jdene.riderremote.ads.HomeBannerAd
import com.jdene.riderremote.ads.InterstitialAdManager
import com.jdene.riderremote.ads.RewardedAdManager
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimCapture
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DailyActivationStore
import com.jdene.riderremote.data.BoardLayout
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.GroupColors
import com.jdene.riderremote.data.GroupStateBus
import com.jdene.riderremote.data.KeyDiagnostics
import com.jdene.riderremote.data.KeyFilterMode
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBackup
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.MacroVoiceTriggerPolicy
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.RegisteredKey
import com.jdene.riderremote.data.RewardStore
import com.jdene.riderremote.data.SlotKeyChoice
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.data.OwnAppState
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.VisualStyle
import com.jdene.riderremote.data.VoiceCommandKind
import com.jdene.riderremote.data.VoiceCustomCommand
import com.jdene.riderremote.data.VoiceHiddenAlias
import com.jdene.riderremote.data.VoiceInspectorScan
import com.jdene.riderremote.data.VoiceStateBus
import com.jdene.riderremote.data.VoiceTelemetry
import com.jdene.riderremote.data.perMilleToPx
import com.jdene.riderremote.service.AimOverlayService
import com.jdene.riderremote.service.ExecutionVisual
import com.jdene.riderremote.service.RiderAccessibilityService
import com.jdene.riderremote.service.TestVoiceSession
import com.jdene.riderremote.service.VoiceButtonInspector
import com.jdene.riderremote.service.VoiceFloatingButton
import com.jdene.riderremote.service.VoiceTouchController
import com.jdene.riderremote.ui.*
import com.jdene.riderremote.ui.theme.RiderPalette
import com.jdene.riderremote.ui.theme.RiderTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** C안 하단 탭 색 — 활성 탭은 민트, 비활성 탭은 보조 텍스트 색. */
@androidx.compose.runtime.Composable
private fun riderTabColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = RiderPalette.Mint,
    selectedTextColor = RiderPalette.Mint,
    indicatorColor = RiderPalette.Mint.copy(alpha = 0.16f),
    unselectedIconColor = RiderPalette.MutedText,
    unselectedTextColor = RiderPalette.MutedText,
    disabledIconColor = RiderPalette.MutedText.copy(alpha = 0.4f),
    disabledTextColor = RiderPalette.MutedText.copy(alpha = 0.4f)
)

class MainActivity : ComponentActivity() {

    /**
     * 1.2.2: 보드 슬롯(물리 버튼 하나)에서 "한 번/두 번/세 번/길게" 중 하나를 추가할 때,
     * 저장이 끝나면 이 슬롯에 매크로를 붙이고 그 버튼·누름 방식을 미리 채워 둡니다.
     */
    private data class PendingSlotTarget(
        val groupId: String,
        val slotId: String,
        val pressType: PressType,
        val keyCode: Int?,
        /** 1.2.3: 슬롯이 키를 들고 있으면 편집 화면에서 키·누름 방식을 바꿀 수 없게 잠급니다. */
        val lockKey: Boolean = false
    )

    private lateinit var store: MacroStore

    private val accessibilityEnabled = mutableStateOf(false)
    private val overlayAllowed = mutableStateOf(false)
    /** 배터리 최적화 제외('제한 없음') 여부 — 화면으로 돌아올 때마다 다시 확인합니다. */
    private val batteryOptimizationExempt = mutableStateOf(false)
    private val remoteEnabled = mutableStateOf(true)
    private val showExecutionVisual = mutableStateOf(true)
    private val visualStyle = mutableStateOf(VisualStyle())
    private val remoteDeviceName = mutableStateOf("")
    private val keyFilterMode = mutableStateOf(KeyFilterMode.INCLUDE_VIRTUAL)
    private val bindings = mutableStateOf<List<MacroBinding>>(emptyList())
    private val groups = mutableStateOf<List<MacroGroup>>(emptyList())
    /** 1.2.1: 보드 슬롯 틀 + 앱별 매크로 매핑 */
    private val boardLayout = mutableStateOf(BoardLayout.empty())
    /** 1.2.1: 꾸미기 모드 초안 (null 이면 사용 모드) */
    private val boardDraft = mutableStateOf<BoardLayout?>(null)
    /** 1.2.2: 보드 슬롯(물리 버튼)에서 "한 번/두 번/세 번/길게" 중 하나를 추가하러 열 때의 대상. */
    private val pendingSlot = mutableStateOf<PendingSlotTarget?>(null)
    /**
     * 1.2.10: 보상형 광고로 여는 잠금 해제 요청.
     *
     * - [Slot]: 무료 버튼 상한에 닿아 슬롯을 더 추가할 때 — 광고를 다 보면 버튼 +1개.
     * - [Press]: 잠긴 누름 방식(두 번·세 번·길게)을 쓰려 할 때 — 광고를 다 보면 그 동작 종류 전체.
     */
    private sealed interface RewardUnlockTarget {
        val onGranted: () -> Unit
        data class Slot(override val onGranted: () -> Unit) : RewardUnlockTarget
        data class Press(val press: PressType, override val onGranted: () -> Unit) : RewardUnlockTarget
        data class Group(override val onGranted: () -> Unit) : RewardUnlockTarget
        data class Visual(override val onGranted: () -> Unit) : RewardUnlockTarget
    }

    /** 1.2.10: 안내 창을 띄워 둔 광고 잠금 해제 요청. null 이면 안내 창이 없습니다. */
    private val pendingRewardUnlock = mutableStateOf<RewardUnlockTarget?>(null)
    /** 1.2.10: 지금 쓸 수 있는 버튼(보드 슬롯) 수 상한 — 기본 5개 + 광고로 늘린 수 */
    private val allowedSlotCount = mutableStateOf(RewardStore.FREE_SLOT_LIMIT)
    /** 1.2.10: 보상형 광고로 영구히 열어 둔 누름 방식(두 번·세 번·길게) */
    private val unlockedPressTypes = mutableStateOf<Set<PressType>>(emptySet())
    /** 1.2.10: 지금 만들 수 있는 앱별 전용 그룹 수 상한 — 기본 1개 + 광고로 늘린 수 */
    private val appGroupAllowance = mutableStateOf(RewardStore.FREE_APP_GROUP_LIMIT)
    /** 1.2.10: 실행 시각화의 고급 꾸미기(기본을 벗어난 스타일 저장)가 열려 있는지 */
    private val visualStyleUnlocked = mutableStateOf(false)
    /** 1.2.10: 키 등록 창을 열 때의 등록 키 목록 — 닫을 때 바뀌었는지 비교해 전면 광고를 띄웁니다. */
    private var keySnapshotBeforeDialog: List<Pair<Int, String>> = emptyList()
    /** 1.2.1: 보드 상단에서 고른 앱 칩(그룹 id) — 탭을 오가도 유지합니다. */
    private val boardGroupId = mutableStateOf(MacroGroup.DEFAULT_ID)
    private val collapsedGroupIds = mutableStateOf<Set<String>>(emptySet())
    private val draftStart = mutableStateOf<ScreenPoint?>(null)
    private val draftEnd = mutableStateOf<ScreenPoint?>(null)
    private val lastBackupAtMillis = mutableStateOf(0L)

    /** 1.1.0: 파일을 읽어 두고 사용자 확인을 기다리는 백업 */
    private val pendingImport = mutableStateOf<MacroBackup.Parsed?>(null)

    /** 1.1.0: 매크로 설정 내보내기 — 저장할 파일 이름과 위치를 사용자가 고릅니다. */
    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) writeBackupTo(uri) }

    /** 1.1.0: 매크로 설정 불러오기 — 기기에 있는 JSON 파일을 사용자가 고릅니다. */
    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) readBackupFrom(uri) }

    /** 1.2.14: 보이스 터치(RECORD_AUDIO) 마이크 권한 요청 */
    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micPermissionGranted.value = granted
        VoiceTelemetry.setMicGranted(granted)
        // 1.2.14 검토 수정: 스위치를 켜면서 권한을 거부했다면 스위치를 다시 OFF 로 되돌립니다.
        if (!granted && revertVoiceEnableOnDeny) {
            voiceEnabled.value = false
            store.voiceEnabled = false
            store.voiceAlwaysAutoResumeAllowed = false
        }
        revertVoiceEnableOnDeny = false
        // 1.2.14 v6 수정: 상시 듣기를 켜려고 권한 요청을 한 경우 — 허용 직후에도 상시 듣기 전용 주의 창을
        // 반드시 먼저 띄우고, 그 창에서 명시적으로 동의했을 때만 applyAlwaysListen(true) 를 호출합니다.
        val wantedAlways = pendingAlwaysListen
        pendingAlwaysListen = false
        if (granted && wantedAlways) {
            showAlwaysListenNotice.value = true
        } else if (granted) {
            // 저장된 상시 듣기 설정이 있으면(보이스 터치를 켜면서 권한을 허용한 경우 등) 함께 재개합니다.
            resumeAlwaysListenIfWanted()
        }
    }

    /** 1.2.14 v19: 블루투스 헤드셋 마이크 라우팅(BLUETOOTH_CONNECT, API 31+) 권한 요청 */
    private val bluetoothConnectPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        bluetoothConnectGranted.value = granted
        val wanted = pendingBluetoothMicEnable
        pendingBluetoothMicEnable = false
        if (wanted && granted) {
            store.voiceUseBluetoothMic = true
            voiceUseBluetoothMic.value = true
            VoiceStateBus.notifyChanged()
            Toast.makeText(this, getString(R.string.toast_voice_bluetooth_mic_on), Toast.LENGTH_SHORT).show()
        } else if (wanted) {
            // 허용하지 않으면 스위치는 OFF 로 두고 폰 마이크를 그대로 사용합니다.
            store.voiceUseBluetoothMic = false
            voiceUseBluetoothMic.value = false
            VoiceStateBus.notifyChanged()
            Toast.makeText(this, getString(R.string.voice_bluetooth_mic_denied), Toast.LENGTH_LONG).show()
        }
    }

    /** 1.2.14: 보이스 터치(VOICE) 상태 */
    private val showVoiceTest = mutableStateOf(false)
    private val micPermissionGranted = mutableStateOf(false)
    private val voiceEnabled = mutableStateOf(false)
    private val voiceListenSeconds = mutableStateOf(MacroStore.DEFAULT_VOICE_LISTEN_SECONDS)
    private val voiceAlwaysListen = mutableStateOf(false)
    /** 1.2.14 v19: `헤드셋 마이크 사용` 스위치 상태와 BLUETOOTH_CONNECT 허용 여부 */
    private val voiceUseBluetoothMic = mutableStateOf(false)
    private val bluetoothConnectGranted = mutableStateOf(false)
    private var pendingBluetoothMicEnable = false
    private val voiceFloatingButton = mutableStateOf(false)
    private val showAlwaysListenNotice = mutableStateOf(false)
    private var pendingAlwaysListen = false
    /** 1.2.14: 사용자 커스텀 음성 명령 목록 */
    private val voiceCommands = mutableStateOf<List<VoiceCustomCommand>>(emptyList())
    private val showVoiceCommands = mutableStateOf(false)
    /** 1.2.14 v10: `화면 버튼 이름 보기` 최근 스캔 목록(앱별 최신 1건) */
    private val inspectorScans = mutableStateOf<List<VoiceInspectorScan>>(emptyList())
    /** 1.2.14 v13: 숨은 이름 → 별칭 연결 목록(`메뉴` → `button-base`) */
    private val hiddenAliases = mutableStateOf<List<VoiceHiddenAlias>>(emptyList())

    /** 1.2.14 검토 수정: 마이크 권한 요청 전 앱 안 안내 창과, 동의 시 스위치를 켤지 여부 */
    private val showVoiceConsent = mutableStateOf(false)
    private val pendingVoiceEnable = mutableStateOf(false)
    private var revertVoiceEnableOnDeny = false

    private val editingMacro = mutableStateOf<MacroBinding?>(null)
    private val showAddEditDialog = mutableStateOf(false)
    private val showRemoteDeviceDialog = mutableStateOf(false)
    private val showKeyFilterDialog = mutableStateOf(false)
    private val showVisualStyleDialog = mutableStateOf(false)
    private val showGroupManagerDialog = mutableStateOf(false)
    private val showKeyRegisterDialog = mutableStateOf(false)
    /** 1.2.0: 한 번 등록해 둔 리모콘 키 목록(편집 화면 칩) */
    private val registeredKeys = mutableStateOf<List<RegisteredKey>>(emptyList())
    /** 1.1.8: 접근성 설정을 열기 전에 보여 주는 명시적 동의 화면 */
    private val showAccessibilityDisclosure = mutableStateOf(false)
    /** 1.2.10: 뒤로가기 시 보여 주는 `앱을 종료할까요?` 확인 창(중간 사각형 배너 광고 포함) */
    private val showExitDialog = mutableStateOf(false)

    /** 앱이 기억하는 마지막 조준점 저장 횟수 (이미 편집 화면에 적용한 것인지 판단) */
    private var consumedAimSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 1.2.25 (#118): 일부 기기(Android 11·17 등)에서 setContent 호출 전 content 뷰 그룹이 비어
        // NullPointerException 이 나는 문제를 방어하고, 재발 시 원인 파악을 위해 상태 키와 실패 로그를 남깁니다.
        val decor = runCatching { window?.decorView }.getOrNull()
        val contentBefore = runCatching { findViewById<ViewGroup>(android.R.id.content) }.getOrNull()
        val crashlytics = runCatching { FirebaseCrashlytics.getInstance() }.getOrNull()
        runCatching {
            crashlytics?.setCustomKey("onCreate_sdk", Build.VERSION.SDK_INT)
            crashlytics?.setCustomKey("onCreate_has_saved_state", savedInstanceState != null)
            crashlytics?.setCustomKey("onCreate_decor_present", decor != null)
            crashlytics?.setCustomKey("onCreate_decor_children", (decor as? ViewGroup)?.childCount ?: -1)
            crashlytics?.setCustomKey("onCreate_content_null", contentBefore == null)
        }
        if (contentBefore == null) {
            Log.w("MainActivity", "android.R.id.content is null in onCreate (sdk=${Build.VERSION.SDK_INT}, saved=${savedInstanceState != null}); installing fallback FrameLayout")
            runCatching {
                setContentView(FrameLayout(this))
            }.onFailure { err ->
                Log.w("MainActivity", "fallback setContentView failed", err)
                runCatching { crashlytics?.recordException(err) }
            }
        }
        // 1.2.22: UMP 동의 정보 갱신 → 동의가 필요한 지역(EEA·영국·스위스 등)에서만 공식 동의 양식을 띄운다.
        // 광고 초기화·요청은 동의가 확정된 뒤 ConsentManager 가드 안에서만 실행된다.
        ConsentManager.gatherConsent(this)
        store = MacroStore(this)
        // 1.2.26 (#120): 앱 본체를 열면 광고 없이 24시간 활성화
        DailyActivationStore.recordAppOpened(this)
        // 1.2.10: 1.2.9 이하에서 올라온 설치는 쓰던 버튼 수와 누름 방식을 그대로 유지하게 맞춥니다.
        RewardStore.migrateIfNeeded(this, store)
        // 1.2.10: 보상형 광고를 하나 미리 받아 둡니다.
        RewardedAdManager.preload(this)
        // 1.2.10: 설정 작업 뒤에 띄우는 전면 광고도 미리 받아 둡니다(첫 실행 쿨타임 시작 포함).
        InterstitialAdManager.preload(this)
        consumedAimSeq = store.appliedAimSeq

        // 다른 앱 화면에 가서 좌표를 찍고 돌아올 때 앱이 다시 만들어져도 편집 중이던 매크로를 되살립니다.
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_SHOW_EDIT, false)) {
            val editingId = savedInstanceState.getString(STATE_EDITING_ID)
            val restored = editingId?.let { id -> store.bindings().firstOrNull { it.id == id } }
            if (editingId == null || restored != null) {
                editingMacro.value = restored
                showAddEditDialog.value = true
            }
        }

        setContent {
            val lastKey by KeyDiagnostics.last.collectAsState()
            var currentTab by rememberSaveable { mutableStateOf("board") }
            // 1.2.22: UMP 동의가 확정(canRequestAds=true)되면 그때 미리 받아 둘 광고를 불러온다.
            val canRequestAds by ConsentManager.canRequestAds.collectAsState()
            LaunchedEffect(canRequestAds) {
                if (canRequestAds) {
                    RewardedAdManager.preload(this@MainActivity)
                    InterstitialAdManager.preload(this@MainActivity)
                }
            }
            // 1.2.14: 다른 앱(바로)·플로팅 버튼에서 보이스 터치 스위치가 바뀌면 설정 화면을 다시 읽습니다.
            val voiceRevision = VoiceStateBus.revision
            LaunchedEffect(voiceRevision) { refreshState() }

            RiderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // 1.2.10: 뒤로가기로 바로 종료하지 않고 종료 확인 창(광고 포함)을 먼저 띄웁니다.
                    // (다른 대화상자가 열려 있으면 그 창이 뒤로가기를 먼저 받아 닫힙니다.)
                    BackHandler {
                        if (showVoiceTest.value) {
                            // 1.2.14: 테스트 화면에서는 뒤로가기 = 설정으로 돌아가기 (듣던 테스트는 멈춤)
                            VoiceTouchController.cancel()
                            showVoiceTest.value = false
                            resumeAlwaysListenIfWanted()
                        } else if (!showExitDialog.value) {
                            showExitDialog.value = true
                        }
                    }

                    // 1.2.10: 배너를 앱 최상단으로 옮깁니다. 상태 표시줄 아래에 붙도록 여기서
                    // statusBarsPadding() 을 주고, 자식 화면의 TopAppBar 는 이미 소비된 상태 표시줄
                    // 인셋을 다시 더하지 않습니다.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        // 1.2.0: 광고 배너는 앱 전체에서 한 개, 보드·설정 두 탭 모두에서 보이는 자리(탭 바 바로 위)에 놓습니다.
                        // 1.2.10: 탭 바 위 → 앱 최상단(상단 타이틀·콘텐츠 위)으로 옮깁니다.
                        // 1.2.1: 꾸미기 모드에서는 슬롯 핸들을 누리지 않도록 배너를 숨깁니다.
                        if (!(currentTab == "board" && boardDraft.value != null)) {
                            HomeBannerAd()
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            if (currentTab == "board") {
                                BoardScreen(
                                    bindings = bindings.value,
                                    groups = groups.value,
                                    layout = boardLayout.value,
                                    draft = boardDraft.value,
                                    selectedGroupId = boardGroupId.value,
                                    onSelectGroup = { groupId -> boardGroupId.value = groupId },
                                    accessibilityEnabled = accessibilityEnabled.value,
                                    overlayAllowed = overlayAllowed.value,
                                    onOpenAccessibility = ::openAccessibilitySettings,
                                    onOpenOverlay = ::openOverlaySettings,
                                    onOpenKeyRegister = { openKeyRegisterDialog() },
                                    onOpenGroupManager = { showGroupManagerDialog.value = true },
                                    onAddAppGroup = { packageName, label ->
                                        // 1.2.10: 앱별 그룹은 기본 1개까지 무료 — 넘으면 보상형 광고를 먼저 봅니다.
                                        ensureAppGroupAllowance { viaReward ->
                                            // 1.2.4: 앱을 추가하면 팔레트에서 겹치지 않는 색을 하나 정해 둡니다(관리에서 변경).
                                            val color = GroupColors.nextArgb(store.groups().map { it.colorArgb })
                                            val created = store.addGroup(label, color)
                                            store.setGroupApps(created.id, listOf(packageName), listOf(label))
                                            refreshState()
                                            if (!viaReward) InterstitialAdManager.showIfReady(this@MainActivity)
                                        }
                                    },
                                    onStartDecorating = {
                                        val current = store.boardLayout()
                                        store.saveBoardDraft(current)
                                        boardDraft.value = current
                                    },
                                    onChangeDraft = { next ->
                                        store.saveBoardDraft(next)
                                        boardDraft.value = next
                                    },
                                    onCancelDecorating = {
                                        store.clearBoardDraft()
                                        boardDraft.value = null
                                    },
                                    onFinishDecorating = { next ->
                                        // 1.2.3: 꾸미기에서 지운 슬롯의 동작도 함께 정리해 고아 매크로를 남기지 않습니다.
                                        val before = store.boardLayout()
                                        val removed = before.slots.map { it.slotId }.toSet() -
                                            next.slots.map { it.slotId }.toSet()
                                        store.saveBoardLayout(next)
                                        store.clearBoardDraft()
                                        boardDraft.value = null
                                        var deleted = 0
                                        removed.forEach { slotId ->
                                            deleted += store.removeBoardSlotWithActions(
                                                slotId = slotId,
                                                groupId = boardGroupId.value,
                                                before = before
                                            )
                                        }
                                        refreshState()
                                        if (removed.isNotEmpty()) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                if (deleted > 0) {
                                                    getString(R.string.toast_board_slot_removed, removed.size, deleted)
                                                } else {
                                                    getString(R.string.toast_board_slot_removed_only, removed.size)
                                                },
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onClearSlot = { groupId, slotId ->
                                        store.clearSlotMapping(groupId, slotId)
                                        boardLayout.value = store.boardLayout()
                                    },
                                    onClearPress = { groupId, slotId, macroId ->
                                        store.removeSlotMacro(groupId, slotId, macroId)
                                        boardLayout.value = store.boardLayout()
                                    },
                                    onCreateMacro = { groupId, slotId, pressType, keyCode ->
                                        AimBus.consume()
                                        consumedAimSeq = store.aimSeq
                                        store.appliedAimSeq = store.aimSeq
                                        pendingSlot.value = PendingSlotTarget(
                                            groupId = groupId,
                                            slotId = slotId,
                                            pressType = pressType,
                                            keyCode = keyCode,
                                            lockKey = keyCode != null
                                        )
                                        editingMacro.value = null
                                        showAddEditDialog.value = true
                                    },
                                    onEditMacro = { binding, slotId, slotKeyCode, slotPress ->
                                        AimBus.consume()
                                        consumedAimSeq = store.aimSeq
                                        store.appliedAimSeq = store.aimSeq
                                        val knownGroupIds = store.groups().map { it.id }.toSet()
                                        val bindingGroup = if (binding.groupId in knownGroupIds) {
                                            binding.groupId
                                        } else {
                                            MacroGroup.DEFAULT_ID
                                        }
                                        // 1.2.3: 슬롯에서 열었으면 그 슬롯의 키와 누름 방식을 고정해 넘깁니다.
                                        pendingSlot.value = if (slotId != null && slotKeyCode != null) {
                                            PendingSlotTarget(
                                                groupId = bindingGroup,
                                                slotId = slotId,
                                                pressType = slotPress ?: binding.pressType,
                                                keyCode = slotKeyCode,
                                                lockKey = true
                                            )
                                        } else {
                                            null
                                        }
                                        editingMacro.value = binding
                                        showAddEditDialog.value = true
                                    },
                                    onTestMacro = ::testMacro,
                                    onDeleteMacro = ::deleteMacro,
                                    onAssignSlotKey = ::handleAssignSlotKey,
                                    onDetachSlotKey = ::handleDetachSlotKey,
                                    registeredKeys = registeredKeys.value,
                                    // 1.2.10: 보상형 광고 잠금 해제 상태와 요청
                                    allowedSlotCount = allowedSlotCount.value,
                                    unlockedPressTypes = unlockedPressTypes.value,
                                    onRequestSlotUnlock = { onGranted ->
                                        pendingRewardUnlock.value = RewardUnlockTarget.Slot(onGranted)
                                    },
                                    onRequestPressUnlock = { press, onGranted ->
                                        pendingRewardUnlock.value = RewardUnlockTarget.Press(press, onGranted)
                                    },
                                    // 1.2.14 v10: 설정 탭에서 보드 탭 `리모콘 설정` 다이얼로그로 옮긴 리모콘 동작 옵션
                                    remoteEnabled = remoteEnabled.value,
                                    showExecutionVisual = showExecutionVisual.value,
                                    visualStyle = visualStyle.value,
                                    remoteDeviceName = remoteDeviceName.value,
                                    keyFilterMode = keyFilterMode.value,
                                    onToggleRemote = { enabled ->
                                        remoteEnabled.value = enabled
                                        store.enabled = enabled
                                    },
                                    onToggleExecutionVisual = { enabled ->
                                        showExecutionVisual.value = enabled
                                        store.showExecutionVisual = enabled
                                    },
                                    onOpenVisualStyle = { showVisualStyleDialog.value = true },
                                    onOpenRemoteDevicePicker = { showRemoteDeviceDialog.value = true },
                                    onOpenKeyFilterPicker = { showKeyFilterDialog.value = true }
                                )
                            } else if (showVoiceTest.value) {
                                // 1.2.14: 고립된 보이스 터치 테스트 화면 (외부 배달 앱을 누르지 않음)
                                val voiceUi by VoiceTelemetry.state.collectAsState()
                                VoiceTestScreen(
                                    state = voiceUi,
                                    voiceEnabled = voiceEnabled.value,
                                    micPermissionGranted = micPermissionGranted.value,
                                    listenSeconds = voiceListenSeconds.value,
                                    customCommandCount = voiceCommands.value.size,
                                    onChangeListenSeconds = { seconds ->
                                        voiceListenSeconds.value = seconds
                                        store.voiceListenSeconds = seconds
                                    },
                                    onRequestMicPermission = ::requestVoiceMicWithConsent,
                                    onStartTest = ::startVoiceTest,
                                    onStopTest = { VoiceTouchController.cancel() },
                                    onClearHistory = { VoiceTelemetry.clearLogs() },
                                    onBack = {
                                        VoiceTouchController.cancel()
                                        showVoiceTest.value = false
                                        resumeAlwaysListenIfWanted()
                                    }
                                )
                            } else if (currentTab == "voice") {
                                // 1.2.14 v10: 신규 `보이스` 전용 탭 — ON/OFF·상태·스위치·명령 관리·접힘 세부
                                val voiceUi by VoiceTelemetry.state.collectAsState()
                                VoiceScreen(
                                    voiceEnabled = voiceEnabled.value,
                                    micPermissionGranted = micPermissionGranted.value,
                                    voiceAlwaysListen = voiceAlwaysListen.value,
                                    voiceAlwaysActive = VoiceStateBus.alwaysActive,
                                    voiceFloatingButton = voiceFloatingButton.value,
                                    voiceUseBluetoothMic = voiceUseBluetoothMic.value,
                                    voiceListenSeconds = voiceListenSeconds.value,
                                    voiceCommandCount = voiceCommands.value.size,
                                    // 1.2.14 v17: 매크로 음성 명령어 목록 — 보드에서 편집하면 bindings.value 가 바뀌며 바로 반영됩니다.
                                    macroVoiceTriggers = bindings.value
                                        .filter { it.enabled && it.actionType != ActionType.VOICE }
                                        .flatMap { MacroVoiceTriggerPolicy.rawAliases(it.voiceTrigger) }
                                        .distinct(),
                                    voiceState = voiceUi,
                                    inspectorScans = inspectorScans.value,
                                    hiddenAliases = hiddenAliases.value,
                                    onToggleVoice = ::handleToggleVoiceMaster,
                                    onToggleAlwaysListen = ::handleToggleAlwaysListen,
                                    onToggleVoiceFloating = ::handleToggleVoiceFloating,
                                    onToggleUseBluetoothMic = ::handleToggleUseBluetoothMic,
                                    onRequestMicPermission = ::requestVoiceMicWithConsent,
                                    onOpenVoiceTest = {
                                        // 테스트 화면에서는 상시 듣기 루프를 잠시 멈춥니다(저장 값은 그대로).
                                        VoiceTouchController.stopAlways()
                                        showVoiceTest.value = true
                                    },
                                    onOpenVoiceCommands = ::openVoiceCommandsDialog,
                                    onScanButtonNames = ::startButtonNameScan,
                                    onChangeListenSeconds = { seconds ->
                                        voiceListenSeconds.value = seconds
                                        store.voiceListenSeconds = seconds
                                        VoiceStateBus.notifyChanged()
                                    },
                                    onClearHistory = { VoiceTelemetry.clearLogs() },
                                    onRemoveInspectorScan = { pkg ->
                                        store.removeInspectorScan(pkg)
                                        inspectorScans.value = store.inspectorScans()
                                    },
                                    onAddHiddenAlias = { alias ->
                                        // 1.2.14 v13: 저장 시 즉시 반영 — 말할 때마다 MacroStore 에서 다시 읽습니다.
                                        store.upsertVoiceHiddenAlias(alias)
                                        hiddenAliases.value = store.voiceHiddenAliases()
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(
                                                R.string.toast_voice_alias_saved,
                                                alias.spokenPhrase,
                                                alias.targetHiddenName
                                            ),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onRemoveHiddenAlias = { id ->
                                        store.removeVoiceHiddenAlias(id)
                                        hiddenAliases.value = store.voiceHiddenAliases()
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(R.string.toast_voice_alias_deleted),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            } else {
                                // 1.2.14 v10: 설정 탭 — 권한·바로 연동 안내·백업/복원·키 입력 진단(접힘)·앱 정보
                                HomeScreen(
                                    accessibilityEnabled = accessibilityEnabled.value,
                                    overlayAllowed = overlayAllowed.value,
                                    batteryOptimizationExempt = batteryOptimizationExempt.value,
                                    micPermissionGranted = micPermissionGranted.value,
                                    lastKey = lastKey,
                                    lastBackupAtMillis = lastBackupAtMillis.value,
                                    macroCount = bindings.value.size,
                                    onOpenAccessibility = ::openAccessibilitySettings,
                                    onOpenOverlayPermission = ::openOverlaySettings,
                                    onOpenBatterySettings = ::openBatterySettings,
                                    onRequestMicPermission = ::requestVoiceMicWithConsent,
                                    onOpenAppInfo = ::openAppInfoSettings,
                                    onClearLastKey = { KeyDiagnostics.clear() },
                                    onExportBackup = ::startExportBackup,
                                    onImportBackup = ::startImportBackup
                                )
                            }
                        }

                        // C안 하단 3탭 — 딥 네이비 서피스 + 민트 활성 탭(글로우 인디케이터).
                        // (1.2.10 처럼 NavigationBar 그대로 두어 하단 시스템 내비 인셋은 기존과 동일하게 유지)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = RiderPalette.NightSurface,
                            contentColor = RiderPalette.SoftWhite,
                            tonalElevation = 0.dp
                        ) {
                            NavigationBarItem(
                                selected = (currentTab == "board"),
                                onClick = { currentTab = "board" },
                                icon = {
                                    // 1.2.16: 9번 앱 아이콘 원본 리모콘 이미지 — 단색 tint 없이 원래 색 그대로.
                                    // 미선택 탭은 alpha 0.55 로만 낮춰 옆 탭(민트/회색)과 자연스럽게 어울리게 합니다.
                                    Icon(
                                        painter = painterResource(R.drawable.ic_board_remote_v9),
                                        contentDescription = null,
                                        tint = Color.Unspecified,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .alpha(if (currentTab == "board") 1f else 0.55f)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_board),
                                        fontWeight = if (currentTab == "board") FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = riderTabColors()
                            )
                            NavigationBarItem(
                                selected = (currentTab == "voice"),
                                onClick = { currentTab = "voice" },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_voice_mic),
                                        contentDescription = null
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_voice),
                                        fontWeight = if (currentTab == "voice") FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = riderTabColors()
                            )
                            NavigationBarItem(
                                selected = (currentTab == "settings"),
                                onClick = { currentTab = "settings" },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = null
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_settings),
                                        fontWeight = if (currentTab == "settings") FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = riderTabColors()
                            )
                        }
                    }

                    if (showRemoteDeviceDialog.value) {
                        RemoteDeviceDialog(
                            currentDeviceName = remoteDeviceName.value,
                            onSelectDevice = ::handleSelectRemoteDevice,
                            onDismiss = { showRemoteDeviceDialog.value = false }
                        )
                    }

                    if (showKeyFilterDialog.value) {
                        KeyFilterDialog(
                            currentMode = keyFilterMode.value,
                            onSelectMode = ::handleSelectKeyFilterMode,
                            onDismiss = { showKeyFilterDialog.value = false }
                        )
                    }

                    if (showVisualStyleDialog.value) {
                        VisualStyleDialog(
                            initial = visualStyle.value,
                            overlayAllowed = overlayAllowed.value,
                            onSave = ::handleSaveVisualStyle,
                            onTest = ::testVisualStyle,
                            onOpenOverlay = ::openOverlaySettings,
                            onDismiss = { showVisualStyleDialog.value = false }
                        )
                    }

                    if (showKeyRegisterDialog.value) {
                        KeyRegisterDialog(
                            store = store,
                            onDismiss = {
                                showKeyRegisterDialog.value = false
                                refreshState()
                                // 1.2.10: 키 등록·변경이 실제로 저장됐으면 설정 작업 완료로 보고 전면 광고를 띄웁니다.
                                val after = store.registeredKeys().map { it.keyCode to it.label }
                                if (after != keySnapshotBeforeDialog) {
                                    InterstitialAdManager.showIfReady(this@MainActivity)
                                }
                            }
                        )
                    }

                    if (showGroupManagerDialog.value) {
                        MacroGroupDialog(
                            groups = groups.value,
                            bindings = bindings.value,
                            onAddGroup = { name ->
                                // 1.2.10: 앱별 그룹은 기본 1개까지 무료 — 넘으면 보상형 광고를 먼저 봅니다.
                                ensureAppGroupAllowance { viaReward ->
                                    store.addGroup(name)
                                    refreshState()
                                    if (!viaReward) InterstitialAdManager.showIfReady(this@MainActivity)
                                }
                            },
                            onRenameGroup = { id, name ->
                                store.renameGroup(id, name)
                                refreshState()
                            },
                            onDeleteGroup = { id ->
                                store.deleteGroup(id)
                                refreshState()
                            },
                            onSetGroupApps = { id, pkgs, lbls ->
                                store.setGroupApps(id, pkgs, lbls)
                                refreshState()
                            },
                            onSetGroupAutoToggle = { id, auto ->
                                store.setGroupAutoToggle(id, auto)
                                refreshState()
                            },
                            onSetGroupColor = { id, colorArgb ->
                                store.setGroupColor(id, colorArgb)
                                refreshState()
                            },
                            onDismiss = { showGroupManagerDialog.value = false }
                        )
                    }

                    // 1.2.14 검토 수정: 마이크 권한(RECORD_AUDIO)을 요청하기 전에 앱 안에서 짧게 안내합니다.
                    if (showVoiceConsent.value) {
                        VoiceMicDisclosureDialog(
                            listenSeconds = voiceListenSeconds.value,
                            onAccept = ::acceptVoiceConsent,
                            onDismiss = {
                                showVoiceConsent.value = false
                                pendingVoiceEnable.value = false
                                pendingAlwaysListen = false
                            }
                        )
                    }

                    // 1.2.14: 상시 듣기(계속 듣기)를 켜기 전 주의 안내
                    if (showAlwaysListenNotice.value) {
                        VoiceAlwaysListenDialog(
                            onAccept = {
                                showAlwaysListenNotice.value = false
                                applyAlwaysListen(true)
                            },
                            onDismiss = {
                                // 1.2.14 v6 수정: 주의 창을 닫거나 거부하면 상시 듣기는 OFF 로 유지합니다.
                                showAlwaysListenNotice.value = false
                                store.voiceAlwaysListen = false
                                voiceAlwaysListen.value = false
                                VoiceStateBus.notifyChanged()
                                VoiceFloatingButton.refresh()
                            }
                        )
                    }

                    // 1.2.14: 음성 커스텀 명령(단어 → 좌표 탭/스와이프) 관리 창
                    if (showVoiceCommands.value) {
                        VoiceCustomCommandsDialog(
                            commands = voiceCommands.value,
                            onSave = { command ->
                                // 1.2.14 v6: 커스텀 좌표 명령을 저장할 때 지금 화면 너비·높이를 함께 기록합니다.
                                // 실행할 때 방향·크기가 크게 달라지면 실행하지 않고 안내합니다.
                                val (screenW, screenH) = DisplayGeometry.sizeOf(this@MainActivity)
                                val stamped = command.copy(
                                    screenWidth = screenW.toInt(),
                                    screenHeight = screenH.toInt()
                                )
                                store.upsertVoiceCommand(stamped)
                                voiceCommands.value = store.voiceCommands()
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.toast_voice_command_saved),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onDelete = { id ->
                                store.removeVoiceCommand(id)
                                voiceCommands.value = store.voiceCommands()
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.toast_voice_command_deleted),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onPickAim = { slot, seedStart, seedEnd ->
                                startAimOverlay(slot = slot, seedStart = seedStart, seedEnd = seedEnd)
                            },
                            onPreviewOnScreen = ::previewVoiceCommandOnScreen,
                            onDismiss = {
                                AimBus.consume()
                                showVoiceCommands.value = false
                                refreshState()
                            }
                        )
                    }

                    // 1.1.8: 접근성 설정으로 넘어가기 전에 동의를 먼저 받습니다.
                    if (showAccessibilityDisclosure.value) {
                        AccessibilityDisclosureDialog(
                            onAccept = {
                                showAccessibilityDisclosure.value = false
                                AccessibilityConsent.accept(this@MainActivity)
                                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            },
                            onDecline = {
                                showAccessibilityDisclosure.value = false
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.disclosure_declined_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }

                    if (showAddEditDialog.value) {
                        val editing = editingMacro.value
                        // 1.1.4: 여는 매크로가 바뀌면 편집창 상태(rememberSaveable)를 새로 시작합니다.
                        key(editing?.id ?: "new") {
                            MacroEditDialog(
                                initialBinding = editing,
                                draftStart = draftStart.value,
                                draftEnd = draftEnd.value,
                                existingBindings = bindings.value,
                                groups = groups.value,
                                onPickAim = { start, end, slot ->
                                    startAimOverlay(slot = slot, seedStart = start, seedEnd = end)
                                },
                                onDismiss = {
                                    KeyLearn.stop()
                                    AimBus.consume()
                                    pendingSlot.value = null
                                    showAddEditDialog.value = false
                                    editingMacro.value = null
                                },
                                onSave = ::handleSaveMacro,
                                // 1.2.1: 보드의 빈 슬롯에서 열었으면 그 앱(칩) 그룹으로 저장합니다.
                                initialGroupId = pendingSlot.value?.groupId,
                                // 1.2.2: 고른 버튼과 누름 방식을 편집 화면에 미리 채워 둡니다.
                                initialKeyCode = pendingSlot.value?.keyCode,
                                initialPressType = pendingSlot.value?.pressType,
                                // 1.2.3: 슬롯이 키를 들고 있으면 편집 화면에서 키·누름 방식을 잠급니다.
                                lockedKeyCode = if (pendingSlot.value?.lockKey == true) {
                                    pendingSlot.value?.keyCode
                                } else {
                                    null
                                },
                                lockedPressType = if (pendingSlot.value?.lockKey == true) {
                                    pendingSlot.value?.pressType
                                } else {
                                    null
                                },
                                // 1.2.3: 슬롯에 새 동작을 넣을 때는 고아 매크로 때문에 다시 묻지 않고 바로 저장합니다.
                                autoResolveDuplicates = pendingSlot.value?.lockKey == true,
                                // 1.2.0: 등록해 둔 리모콘 키를 편집 화면에서 골라 씁니다.
                                registeredKeys = registeredKeys.value,
                                onRegisterKeys = { openKeyRegisterDialog() },
                                onLearnKey = { key ->
                                    store.addRegisteredKey(
                                        keyCode = key.keyCode,
                                        label = TriggerButton.labelFor(key.keyCode),
                                        deviceName = key.deviceName,
                                        isExternal = key.isExternal
                                    )
                                    registeredKeys.value = store.registeredKeys()
                                }
                            )
                        }
                    }

                    // 1.2.10: 뒤로가기 종료 확인 창
                    if (showExitDialog.value) {
                        ExitConfirmDialog(
                            onConfirm = {
                                showExitDialog.value = false
                                finish()
                            },
                            onDismiss = { showExitDialog.value = false }
                        )
                    }

                    // 1.2.10: 보상형 광고로 잠금을 열기 전 안내 창
                    pendingRewardUnlock.value?.let { target ->
                        val title = when (target) {
                            is RewardUnlockTarget.Press ->
                                getString(R.string.rewarded_press_unlock_title, getString(pressLabelRes(target.press)))
                            is RewardUnlockTarget.Group -> getString(R.string.rewarded_group_unlock_title)
                            is RewardUnlockTarget.Visual -> getString(R.string.rewarded_visual_unlock_title)
                            is RewardUnlockTarget.Slot -> getString(R.string.rewarded_slot_unlock_title)
                        }
                        val message = when (target) {
                            is RewardUnlockTarget.Press ->
                                getString(R.string.rewarded_press_unlock_message, getString(pressLabelRes(target.press)))
                            is RewardUnlockTarget.Group ->
                                getString(R.string.rewarded_group_unlock_message, appGroupAllowance.value)
                            is RewardUnlockTarget.Visual -> getString(R.string.rewarded_visual_unlock_message)
                            is RewardUnlockTarget.Slot ->
                                getString(R.string.rewarded_slot_unlock_message, allowedSlotCount.value)
                        }
                        RewardedUnlockDialog(
                            title = title,
                            message = message,
                            confirmLabel = getString(R.string.rewarded_unlock_confirm),
                            onDismiss = { pendingRewardUnlock.value = null },
                            onConfirm = { confirmRewardedUnlock(target) }
                        )
                    }

                    // 1.1.0: 백업 파일을 읽은 뒤, 기존 매크로를 바꿀지 한 번 묻습니다.
                    pendingImport.value?.let { parsed ->
                        BackupImportDialog(
                            parsed = parsed,
                            currentMacroCount = bindings.value.size,
                            onConfirm = ::applyPendingImport,
                            onDismiss = { pendingImport.value = null }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        OwnAppState.isForeground = true
        DailyActivationStore.recordAppOpened(this)
        refreshState()
        replayAimCaptureIfNeeded()
        syncVoiceFloatingButton()
    }

    override fun onPause() {
        super.onPause()
        OwnAppState.isForeground = false
    }

    /**
     * 조준점을 찍고 돌아왔는데 앱이 다시 만들어져 편집 화면이 옛 좌표를 들고 있으면,
     * 기억해 둔 찍기 결과를 다시 채워 줍니다.
     */
    private fun replayAimCaptureIfNeeded() {
        if (store.aimSeq <= consumedAimSeq) return
        if (showAddEditDialog.value) {
            consumedAimSeq = store.aimSeq
            store.appliedAimSeq = consumedAimSeq
            val slot = runCatching { AimSlot.valueOf(store.aimSlotName) }.getOrDefault(AimSlot.BOTH)
            AimBus.publish(
                AimCapture(
                    slot = slot,
                    start = if (slot != AimSlot.END) store.draftStart else null,
                    end = if (slot != AimSlot.START) store.draftEnd else null
                )
            )
            return
        }
        if (showVoiceCommands.value) {
            // 1.2.14: 커스텀 명령 창에서 조준점을 찍고 돌아온 경우 — AimBus.pending 을 다이얼로그가 받아 가도록 남겨 둡니다.
            consumedAimSeq = store.aimSeq
            store.appliedAimSeq = consumedAimSeq
            return
        }
        // 편집 화면이 없을 때 찍은 좌표는 다음에 여는 편집창을 덮어쓰지 않도록 버립니다.
        AimBus.consume()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_EDIT, showAddEditDialog.value)
        outState.putString(STATE_EDITING_ID, editingMacro.value?.id)
    }

    override fun onDestroy() {
        OwnAppState.isForeground = false
        // 화면을 떠날 때 학습 모드가 켜진 채로 남아 키 입력을 막는 일이 없게 합니다.
        KeyLearn.stop()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (KeyLearn.isActive) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val device = event.device
                val isExternal = when {
                    device == null -> false
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> device.isExternal
                    else -> device.id != 0
                }
                KeyLearn.publish(
                    LearnedKey(
                        keyCode = event.keyCode,
                        deviceName = device?.name,
                        isExternal = isExternal
                    )
                )
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun refreshState() {
        accessibilityEnabled.value = isAccessibilityServiceEnabled()
        overlayAllowed.value = Settings.canDrawOverlays(this)
        batteryOptimizationExempt.value = isIgnoringBatteryOptimizations(this)
        remoteEnabled.value = store.enabled
        showExecutionVisual.value = store.showExecutionVisual
        visualStyle.value = store.visualStyle
        remoteDeviceName.value = store.remoteDeviceName
        keyFilterMode.value = store.keyFilterMode

        // 예전 스와이프 기본 좌표나 대각선으로 어긋난 세로 스와이프 좌표를
        // 수직 중앙선 기본값으로 한 번 정리합니다.
        val (width, height) = DisplayGeometry.sizeOf(this)
        store.migrateSwipePresetDefaults(width, height)

        bindings.value = store.bindings()
        groups.value = store.groups()
        collapsedGroupIds.value = store.collapsedGroupIds()
        boardLayout.value = store.boardLayout()
        boardDraft.value = store.boardDraft()
        draftStart.value = store.draftStart
        draftEnd.value = store.draftEnd
        lastBackupAtMillis.value = store.lastBackupAtMillis
        registeredKeys.value = store.registeredKeys()
        // 1.2.14: 보이스 터치(VOICE) 상태
        micPermissionGranted.value = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        VoiceTelemetry.setMicGranted(micPermissionGranted.value)
        voiceEnabled.value = store.voiceEnabled
        voiceListenSeconds.value = store.voiceListenSeconds
        voiceAlwaysListen.value = store.voiceAlwaysListen
        voiceFloatingButton.value = store.voiceFloatingButton
        // 1.2.14 v19: 헤드셋 마이크 사용 설정·BLUETOOTH_CONNECT 권한 상태
        voiceUseBluetoothMic.value = store.voiceUseBluetoothMic
        bluetoothConnectGranted.value = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        voiceCommands.value = store.voiceCommands()
        inspectorScans.value = store.inspectorScans()
        hiddenAliases.value = store.voiceHiddenAliases()
        // 1.2.10: 보상형 광고로 여는 잠금 해제 상태
        allowedSlotCount.value = RewardStore.allowedSlotCount(this)
        unlockedPressTypes.value = RewardStore.unlockedPressTypes(this)
        appGroupAllowance.value = RewardStore.allowedAppGroupCount(this)
        visualStyleUnlocked.value = RewardStore.isVisualStyleUnlocked(this)
    }

    /** 1.2.10: 키 등록 창을 열 때의 목록을 기억해 둡니다(닫을 때 바뀌었는지 비교용). */
    private fun openKeyRegisterDialog() {
        keySnapshotBeforeDialog = store.registeredKeys().map { it.keyCode to it.label }
        showKeyRegisterDialog.value = true
    }

    /** 1.2.10: 지금 있는 앱별 전용 그룹(기본/공통 그룹 제외) 수 */
    private fun currentAppGroupCount(): Int =
        groups.value.count { it.id != MacroGroup.DEFAULT_ID }

    /**
     * 1.2.10: 앱별 그룹을 추가하기 전에 무료 상한(기본 1개 + 광고로 늘린 수)을 확인합니다.
     * 상한에 닿았으면 보상형 광고 안내를 띄우고, 광고를 끝까지 본 뒤에만 [onGranted] 를 부릅니다.
     * (`viaReward = true` 면 방금 보상형 광고를 봤으므로 이어서 전면 광고는 띄우지 않습니다.)
     */
    private fun ensureAppGroupAllowance(onGranted: (viaReward: Boolean) -> Unit) {
        if (currentAppGroupCount() < appGroupAllowance.value) {
            onGranted(false)
        } else {
            pendingRewardUnlock.value = RewardUnlockTarget.Group { onGranted(true) }
        }
    }

    /**
     * 1.2.10: 안내 창에서 `광고 보고 열기`를 누르면 보상형 광고를 보여 주고,
     * 광고를 끝까지 봐서 보상을 받았을 때만 잠금을 엽니다.
     */
    private fun confirmRewardedUnlock(target: RewardUnlockTarget) {
        pendingRewardUnlock.value = null
        RewardedAdManager.show(
            activity = this,
            onRewardEarned = {
                when (target) {
                    is RewardUnlockTarget.Slot -> {
                        val nextAllowed = RewardStore.grantSlotBonus(this)
                        Toast.makeText(
                            this,
                            getString(R.string.toast_rewarded_slot_unlocked, nextAllowed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    is RewardUnlockTarget.Press -> {
                        if (RewardStore.unlockPress(this, target.press)) {
                            Toast.makeText(
                                this,
                                getString(
                                    R.string.toast_rewarded_press_unlocked,
                                    getString(pressLabelRes(target.press))
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    is RewardUnlockTarget.Group -> {
                        val nextAllowed = RewardStore.grantGroupBonus(this)
                        Toast.makeText(
                            this,
                            getString(R.string.toast_rewarded_group_unlocked, nextAllowed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    is RewardUnlockTarget.Visual -> {
                        if (RewardStore.unlockVisualStyle(this)) {
                            Toast.makeText(
                                this,
                                getString(R.string.toast_rewarded_visual_unlocked),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                refreshState()
                // 광고로 잠금이 열렸으니 하려던 동작(슬롯 추가·매크로 편집 열기)을 이어서 합니다.
                target.onGranted()
            }
        )
    }

    /**
     * 1.1.8: 접근성 설정을 열기 전에 반드시 명시적 동의 화면을 먼저 띄웁니다.
     * 동의를 한 번 받은 뒤에는 바로 설정 화면으로 갑니다.
     */
    private fun openAccessibilitySettings() {
        if (!AccessibilityConsent.isAccepted(this)) {
            showAccessibilityDisclosure.value = true
            return
        }
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    /** 배터리 최적화 제외('제한 없음') 설정 화면을 엽니다. */
    private fun openBatterySettings() {
        openBatteryOptimizationSettings(this, packageName)
    }

    /**
     * 조준점 오버레이를 띄웁니다.
     *
     * 1.1.1: 편집 화면에서 부를 때는 그 칸에 있는 좌표(기존 매크로의 **저장된 좌표**)를 씨앗으로
     * 인텐트에 실어 보내, 조준점이 저장된 자리에서 열리게 합니다. 씨앗이 없으면 서비스가
     * [MacroStore]에 남아 있는 마지막 좌표를 씁니다.
     */
    private fun startAimOverlay(
        slot: AimSlot,
        seedStart: ScreenPoint? = null,
        seedEnd: ScreenPoint? = null
    ) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, getString(R.string.toast_overlay_permission), Toast.LENGTH_SHORT).show()
            openOverlaySettings()
            return
        }

        val intent = Intent(this, AimOverlayService::class.java)
            .putExtra(AimOverlayService.EXTRA_SLOT, slot.name)
        if (seedStart != null) {
            intent.putExtra(AimOverlayService.EXTRA_SEED_START_X, seedStart.x)
            intent.putExtra(AimOverlayService.EXTRA_SEED_START_Y, seedStart.y)
        }
        if (seedEnd != null) {
            intent.putExtra(AimOverlayService.EXTRA_SEED_END_X, seedEnd.x)
            intent.putExtra(AimOverlayService.EXTRA_SEED_END_Y, seedEnd.y)
        }
        val started = runCatching { startService(intent) }.isSuccess
        if (!started) {
            Toast.makeText(this, getString(R.string.toast_aim_open_failed), Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(
            this,
            getString(R.string.toast_aim_guide),
            Toast.LENGTH_LONG
        ).show()
    }

    /** 1.1.4: 카드 손잡이를 끌어 바뀐 그룹 안 순서를 저장소에 반영합니다. */
    private fun handleMoveMacro(groupId: String, fromIndex: Int, toIndex: Int) {
        val moved = runCatching { store.moveWithinGroup(groupId, fromIndex, toIndex) }
            .getOrDefault(false)
        if (moved) refreshState()
    }

    private fun handleSaveMacro(binding: MacroBinding, overwriteDuplicate: Boolean) {
        KeyLearn.stop()
        val result = runCatching {
            if (overwriteDuplicate) {
                val currentList = store.bindings()
                val knownGroupIds = store.groups().map { it.id }.toSet()
                val effectiveGroupIdOf: (MacroBinding) -> String = { b ->
                    if (b.groupId in knownGroupIds) b.groupId else MacroGroup.DEFAULT_ID
                }
                val saveGroupId = effectiveGroupIdOf(binding)
                val targetSet = binding.allTargetPackages.toSet()
                val cleaned = currentList.filterNot {
                    it.id != binding.id &&
                        effectiveGroupIdOf(it) == saveGroupId &&
                        it.button.keyCode == binding.button.keyCode &&
                        it.pressType == binding.pressType &&
                        it.allTargetPackages.toSet() == targetSet
                }
                val mutable = cleaned.toMutableList()
                val index = mutable.indexOfFirst { it.id == binding.id }
                if (index >= 0) mutable[index] = binding else mutable.add(binding)
                store.saveBindings(mutable)
                store.lastSavedBindingId = binding.id
            } else {
                store.upsert(binding)
            }
        }

        if (result.isFailure) {
            Toast.makeText(this, getString(R.string.toast_macro_save_failed), Toast.LENGTH_SHORT).show()
            return
        }

        showAddEditDialog.value = false
        refreshState()
        // 1.2.2: 슬롯(버튼)에서 연 편집창이면, 저장한 매크로를 그 슬롯에 바로 붙입니다.
        //        (편집창에서 그룹을 바꿔 저장했다면 그 그룹의 슬롯 매핑으로 넣습니다.)
        pendingSlot.value?.let { target ->
            val knownGroupIds = store.groups().map { it.id }.toSet()
            val groupId = if (binding.groupId in knownGroupIds) binding.groupId else MacroGroup.DEFAULT_ID
            store.addSlotMacro(groupId, target.slotId, binding.id)
            boardLayout.value = store.boardLayout()
        }
        pendingSlot.value = null
        Toast.makeText(this, getString(R.string.toast_macro_saved), Toast.LENGTH_SHORT).show()
    }

    /**
     * 1.2.3: 보드의 빈 슬롯에서 고른(또는 리모콘으로 인식한) 키를 그 슬롯에 고정합니다.
     *
     * 이미 다른 슬롯이 쓰는 키는 아무것도 바꾸지 않고 안내만 합니다.
     */
    private fun handleAssignSlotKey(slotId: String, choice: SlotKeyChoice): Boolean {
        val before = store.boardLayout()
        val duplicateMessage = getString(R.string.toast_board_key_duplicate)
        if (before.slotUsingKey(choice.keyCode, slotId) != null) {
            Toast.makeText(this, duplicateMessage, Toast.LENGTH_SHORT).show()
            return false
        }
        val label = choice.label?.trim()?.takeIf { it.isNotEmpty() }
        val previousKey = before.slot(slotId)?.keyCode
        if (!store.assignSlotKey(slotId, choice.keyCode, label)) {
            Toast.makeText(this, duplicateMessage, Toast.LENGTH_SHORT).show()
            return false
        }
        // 등록된 리모콘 키 목록에도 남겨, 다음 슬롯부터는 칩으로 바로 고를 수 있게 합니다.
        store.addRegisteredKey(
            keyCode = choice.keyCode,
            label = label ?: TriggerButton.labelFor(choice.keyCode),
            deviceName = choice.deviceName,
            isExternal = choice.isExternal
        )
        refreshState()

        val actionCount = store.slotMacroCount(slotId)
        val name = slotKeyText(this, choice.keyCode, label)
        val message = if (previousKey != null) {
            getString(R.string.toast_board_key_changed, name, actionCount)
        } else {
            getString(R.string.toast_board_key_set, name, actionCount)
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        return true
    }

    /** 1.2.3: 슬롯에서 키 연결을 해제하고, 그 슬롯에 묶여 있던 동작도 정리합니다. */
    private fun handleDetachSlotKey(slotId: String) {
        val deleted = store.detachSlotKey(slotId, boardGroupId.value)
        refreshState()
        val message = if (deleted > 0) {
            getString(R.string.toast_board_key_detached, deleted)
        } else {
            getString(R.string.toast_board_key_detached_only)
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun handleSelectRemoteDevice(name: String) {
        store.remoteDeviceName = name
        remoteDeviceName.value = name
        showRemoteDeviceDialog.value = false
        val message = if (name.isBlank()) {
            getString(R.string.toast_remote_all)
        } else {
            getString(R.string.toast_remote_named, name)
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun handleSelectKeyFilterMode(mode: KeyFilterMode) {
        store.keyFilterMode = mode
        keyFilterMode.value = mode
        showKeyFilterDialog.value = false
        Toast.makeText(
            this,
            getString(R.string.toast_filter_range, getString(keyFilterLabelRes(mode))),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * 1.2.10: 시각화 꾸미기 결과를 저장하고 홈 화면 요약을 바로 갱신합니다.
     *
     * 기본 스타일은 무료지만, 기본을 벗어난 스타일(시간·색·투명도 변경)을 저장할 때는
     * 보상형 광고를 한 번 끝까지 봐야 영구히 열립니다.
     */
    private fun handleSaveVisualStyle(style: VisualStyle) {
        if (style.clamped != VisualStyle() && !visualStyleUnlocked.value) {
            pendingRewardUnlock.value = RewardUnlockTarget.Visual { saveVisualStyle(style) }
            return
        }
        saveVisualStyle(style)
    }

    private fun saveVisualStyle(style: VisualStyle) {
        store.saveVisualStyle(style)
        visualStyle.value = store.visualStyle
        showVisualStyleDialog.value = false
        Toast.makeText(
            this,
            getString(R.string.toast_visual_saved, visualSummary(this, visualStyle.value)),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * 다이얼로그에서 고른(아직 저장 전일 수 있는) 모양으로 탭 리플을 한 번 띄웁니다.
     * 화면 전체 기준 정중앙에 그리고, 오버레이 권한이 없으면 권한 안내만 합니다.
     */
    private fun testVisualStyle(style: VisualStyle) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, getString(R.string.toast_overlay_permission), Toast.LENGTH_SHORT).show()
            return
        }
        val (width, height) = DisplayGeometry.sizeOf(this)
        ExecutionVisual.testTap(
            this,
            width / 2f,
            height / 2f,
            getString(R.string.toast_preview_label),
            style
        )
    }

    /** 1.2.14: 마이크 권한 요청(RECORD_AUDIO). 거부해도 기존 리모콘 기능은 그대로 동작합니다. */
    private fun requestMicPermission() {
        runCatching { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    }

    /** 1.2.14 검토 수정: 권한 요청 전에 앱 안 안내 창을 먼저 띄웁니다(스위치 켜기 아님). */
    private fun requestVoiceMicWithConsent() {
        pendingVoiceEnable.value = false
        showVoiceConsent.value = true
    }

    /** 1.2.14 검토 수정: 안내에 동의하면 (필요 시 스위치를 켜고) 시스템 마이크 권한을 요청합니다. */
    private fun acceptVoiceConsent() {
        val enableVoice = pendingVoiceEnable.value
        showVoiceConsent.value = false
        pendingVoiceEnable.value = false
        if (enableVoice) {
            voiceEnabled.value = true
            store.voiceEnabled = true
            // 1.2.14 v7: 사용자가 앱 안에서 직접 켠 경우이므로 상시 듣기 자동 재개를 허용합니다.
            store.voiceAlwaysAutoResumeAllowed = true
        }
        revertVoiceEnableOnDeny = enableVoice
        requestMicPermission()
    }

    /** 1.2.14: 상시 듣기 스위치 클릭 — 켜기는 주의 안내/마이크 권한을 먼저 거칩니다. */
    private fun handleToggleAlwaysListen(enabled: Boolean) {
        if (!enabled) {
            applyAlwaysListen(false)
            return
        }
        if (!micPermissionGranted.value) {
            pendingAlwaysListen = true
            showVoiceConsent.value = true
            return
        }
        showAlwaysListenNotice.value = true
    }

    /**
     * 1.2.14: 상시 듣기(계속 듣기)를 저장하고 실제로 시작/중지합니다.
     * 켜면 보이스 터치 스위치도 함께 켜지며, 접근성 서비스가 없으면 스위치만 켜 둔 채 안내합니다
     * (접근성 서비스를 켜면 onServiceConnected 에서 자동으로 시작됩니다).
     */
    private fun applyAlwaysListen(enabled: Boolean) {
        if (!enabled) {
            store.voiceAlwaysListen = false
            voiceAlwaysListen.value = false
            VoiceTouchController.stopAlways()
            VoiceStateBus.notifyChanged()
            VoiceFloatingButton.refresh()
            Toast.makeText(this, getString(R.string.toast_voice_always_off), Toast.LENGTH_SHORT).show()
            return
        }
        if (!micPermissionGranted.value) {
            pendingAlwaysListen = true
            showVoiceConsent.value = true
            return
        }
        if (!voiceEnabled.value) {
            voiceEnabled.value = true
            store.voiceEnabled = true
        }
        // 1.2.14 v7: 사용자가 앱 안에서 상시 듣기를 직접 켰으므로 자동 재개를 허용합니다.
        store.voiceAlwaysAutoResumeAllowed = true
        store.voiceAlwaysListen = true
        voiceAlwaysListen.value = true
        VoiceStateBus.notifyChanged()
        val service = RiderAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, getString(R.string.toast_voice_always_needs_service), Toast.LENGTH_LONG).show()
            return
        }
        val result = service.startAlwaysListen()
        if (result == VoiceTouchController.StartResult.STARTED) {
            VoiceFloatingButton.refresh()
            Toast.makeText(this, getString(R.string.toast_voice_always_on), Toast.LENGTH_SHORT).show()
        } else {
            // 시작하지 못했으면 스위치를 되돌립니다.
            store.voiceAlwaysListen = false
            voiceAlwaysListen.value = false
            VoiceStateBus.notifyChanged()
            VoiceFloatingButton.refresh()
            val reason = when (result) {
                VoiceTouchController.StartResult.NO_PERMISSION -> getString(R.string.voice_toggle_blocked_no_mic)
                VoiceTouchController.StartResult.UNAVAILABLE -> getString(R.string.diag_voice_unavailable)
                else -> VoiceTouchController.lastFailureReason ?: result.name
            }
            Toast.makeText(
                this,
                getString(R.string.toast_voice_always_start_failed, reason),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /** 테스트 화면을 닫은 뒤, 상시 듣기 저장값이 켜져 있으면 다시 시작합니다. */
    private fun resumeAlwaysListenIfWanted() {
        if (!store.voiceEnabled || !store.voiceAlwaysListen) return
        // 1.2.14 v7: 미신뢰 발신 토글로 켜진 상태(autoResumeAllowed == false)에서는 앱 화면 전환으로 재개하지 않습니다.
        if (!store.voiceAlwaysAutoResumeAllowed) return
        val service = RiderAccessibilityService.instance ?: return
        runCatching { service.startAlwaysListen() }
    }

    /**
     * 1.2.14 v19: `헤드셋 마이크 사용` 스위치.
     * ON: API 31+ 에서 BLUETOOTH_CONNECT 가 없으면 시스템 권한을 먼저 요청하고, 허용되면 ON 으로 저장합니다.
     * OFF: 즉시 저장하고 이미 잡힌 통화 모드(HFP)·통화 장치를 바로 원복합니다.
     */
    private fun handleToggleUseBluetoothMic(enabled: Boolean) {
        if (!enabled) {
            pendingBluetoothMicEnable = false
            store.voiceUseBluetoothMic = false
            voiceUseBluetoothMic.value = false
            VoiceTouchController.clearBluetoothRouting(this)
            VoiceStateBus.notifyChanged()
            Toast.makeText(this, getString(R.string.toast_voice_bluetooth_mic_off), Toast.LENGTH_SHORT).show()
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingBluetoothMicEnable = true
            val launched = runCatching {
                bluetoothConnectPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            }.isSuccess
            if (!launched) {
                pendingBluetoothMicEnable = false
                Toast.makeText(this, getString(R.string.voice_bluetooth_mic_denied), Toast.LENGTH_LONG).show()
            }
            return
        }
        store.voiceUseBluetoothMic = true
        voiceUseBluetoothMic.value = true
        VoiceStateBus.notifyChanged()
        Toast.makeText(this, getString(R.string.toast_voice_bluetooth_mic_on), Toast.LENGTH_SHORT).show()
    }

    /** 1.2.14: 리모콘 자체의 플로팅 ON/OFF 버튼 표시 스위치. */
    private fun handleToggleVoiceFloating(enabled: Boolean) {
        if (!enabled) {
            store.voiceFloatingButton = false
            voiceFloatingButton.value = false
            VoiceFloatingButton.hide()
            Toast.makeText(this, getString(R.string.toast_voice_floating_off), Toast.LENGTH_SHORT).show()
            return
        }
        // 기존 오버레이 권한(SYSTEM_ALERT_WINDOW)을 그대로 씁니다 — 없으면 권한 설정으로 안내합니다.
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, getString(R.string.toast_overlay_permission), Toast.LENGTH_SHORT).show()
            openOverlaySettings()
            return
        }
        store.voiceFloatingButton = true
        voiceFloatingButton.value = true
        val service = RiderAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, getString(R.string.toast_voice_floating_needs_service), Toast.LENGTH_LONG).show()
            return
        }
        VoiceFloatingButton.show(service)
        Toast.makeText(this, getString(R.string.toast_voice_floating_on), Toast.LENGTH_SHORT).show()
    }

    /** 설정이 바뀌거나 화면으로 돌아올 때 플로팅 버튼 표시를 저장값에 맞춥니다. */
    private fun syncVoiceFloatingButton() {
        val wanted = store.voiceFloatingButton && Settings.canDrawOverlays(this)
        val service = RiderAccessibilityService.instance
        if (wanted && service != null) {
            VoiceFloatingButton.show(service)
        } else if (!store.voiceFloatingButton) {
            VoiceFloatingButton.hide()
        }
    }

    /** 1.2.14: 음성 커스텀 명령 관리 창을 엽니다. */
    private fun openVoiceCommandsDialog() {
        AimBus.consume()
        consumedAimSeq = store.aimSeq
        store.appliedAimSeq = store.aimSeq
        voiceCommands.value = store.voiceCommands()
        showVoiceCommands.value = true
    }

    /** 1.2.14 v10: 보이스 탭·설정 탭의 큰 ON/OFF 토글 공통 처리 */
    private fun handleToggleVoiceMaster(enabled: Boolean) {
        if (enabled && !micPermissionGranted.value) {
            // 1.2.14 검토 수정: 시스템 권한 창 전에 앱 안 안내를 먼저 보여 줍니다.
            pendingVoiceEnable.value = true
            showVoiceConsent.value = true
        } else {
            voiceEnabled.value = enabled
            store.voiceEnabled = enabled
            // 1.2.14 v7: 사용자가 앱 안 스위치로 직접 켜면 상시 듣기 자동 재개를 허용합니다.
            store.voiceAlwaysAutoResumeAllowed = enabled
            if (!enabled) {
                // 1.2.14 수정: 보이스 터치를 끄면 상시 듣기 루프만 멈추고
                // 저장값(voiceAlwaysListen)은 유지합니다(다시 켜면 함께 재개).
                VoiceTouchController.stopAlways()
                VoiceTouchController.cancel()
            } else if (store.voiceAlwaysListen) {
                // 저장된 상시 듣기 설정이 있으면 함께 재개합니다.
                resumeAlwaysListenIfWanted()
            }
            VoiceStateBus.notifyChanged()
            VoiceFloatingButton.refresh()
        }
    }

    /**
     * 1.2.14 v10: `화면 버튼 이름 보기` — 3초 뒤 다른 앱 화면을 스캔합니다.
     * 토스트로 안내한 뒤 [VoiceButtonInspector] 에 예약합니다.
     */
    private fun startButtonNameScan() {
        val service = RiderAccessibilityService.instance
        if (service == null) {
            Toast.makeText(
                this,
                getString(R.string.toast_voice_inspector_needs_service),
                Toast.LENGTH_LONG
            ).show()
            return
        }
        Toast.makeText(
            this,
            getString(R.string.toast_voice_inspector_countdown),
            Toast.LENGTH_SHORT
        ).show()
        VoiceButtonInspector.scheduleScan(service)
    }

    /** 1.2.14 v10: 설정 탭 `앱 정보` — 시스템 앱 정보 화면을 엽니다. */
    private fun openAppInfoSettings() {
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    /** 다이얼로그의 `화면에서 미리보기` — 저장 전 좌표로 실행 시각화(가이드 선·화살표)를 띄웁니다. */
    private fun previewVoiceCommandOnScreen(command: VoiceCustomCommand) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                getString(R.string.toast_voice_command_preview_failed),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val (screenW, screenH) = DisplayGeometry.sizeOf(this)
        val start = command.start.perMilleToPx(screenW, screenH)
        val label = command.phrase.trim()
        if (command.kind == VoiceCommandKind.SWIPE) {
            val end = command.end.perMilleToPx(screenW, screenH)
            ExecutionVisual.testSwipe(this, start.x, start.y, end.x, end.y, label, store.visualStyle)
        } else {
            ExecutionVisual.testTap(this, start.x, start.y, label, store.visualStyle)
        }
    }

    /**
     * 1.2.14: 고립된 테스트 화면에서 듣기 시작.
     * 내장 샘플 화면에만 매칭하고 외부 앱은 절대 누르지 않습니다.
     */
    private fun startVoiceTest() {
        VoiceTelemetry.setMicGranted(micPermissionGranted.value)
        val result = VoiceTouchController.start(
            context = this,
            service = RiderAccessibilityService.instance,
            listenSeconds = store.voiceListenSeconds,
            testMode = true,
            listener = TestVoiceSession(applicationContext)
        )
        if (result == VoiceTouchController.StartResult.NO_PERMISSION && !micPermissionGranted.value) {
            requestVoiceMicWithConsent()
        }
    }

    private fun testMacro(binding: MacroBinding) {
        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(this, getString(R.string.toast_service_needed), Toast.LENGTH_SHORT).show()
            return
        }
        val service = RiderAccessibilityService.instance
        if (service != null) {
            val success = service.executeBinding(binding)
            val note = com.jdene.riderremote.service.GestureRunner.lastAutoTextNote
            if (!note.isNullOrBlank()) {
                val label = getString(R.string.home_macro_run_now)
                KeyDiagnostics.updateVerdict("$label · $note")
            }
            com.jdene.riderremote.service.GestureRunner.lastAutoTextNote = null
            if (success) {
                Toast.makeText(this, getString(R.string.toast_ran), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, getString(R.string.toast_run_failed), Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, getString(R.string.toast_disconnected), Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteMacro(id: String) {
        val result = runCatching { store.remove(id) }
        if (result.isFailure) {
            Toast.makeText(this, getString(R.string.toast_macro_delete_failed), Toast.LENGTH_SHORT).show()
            return
        }
        refreshState()
        Toast.makeText(this, getString(R.string.toast_macro_deleted), Toast.LENGTH_SHORT).show()
    }

    // ----------------------------------------------------------------
    // 1.1.0: 매크로 설정 백업 / 복원
    // ----------------------------------------------------------------

    /** 내보내기: 파일 저장 위치 선택기를 엽니다. 기본 이름은 날짜·시각을 붙입니다. */
    private fun startExportBackup() {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        runCatching {
            exportBackupLauncher.launch("remote-switch-settings-$stamp.json")
        }.onFailure {
            Toast.makeText(this, getString(R.string.toast_backup_export_failed), Toast.LENGTH_SHORT).show()
        }
    }

    /** 불러오기: 파일 선택기를 엽니다(내보낸 JSON). */
    private fun startImportBackup() {
        runCatching {
            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }.onFailure {
            Toast.makeText(this, getString(R.string.toast_backup_read_failed), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 고른 위치에 백업 JSON 을 씁니다.
     *
     * 파일 쓰기는 저장소·SD 카드에서 느릴 수 있어 백그라운드 스레드에서 하고, 끝나면 메인에서 알립니다.
     */
    private fun writeBackupTo(uri: Uri) {
        val count = store.bindings().size
        val json = runCatching {
            MacroBackup.buildJson(
                store = store,
                versionName = BuildConfig.VERSION_NAME.removeSuffix("-debug"),
                versionCode = BuildConfig.VERSION_CODE
            )
        }.getOrNull()

        if (json == null) {
            Toast.makeText(this, getString(R.string.toast_backup_export_failed), Toast.LENGTH_SHORT).show()
            return
        }

        Thread {
            val ok = runCatching {
                contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("no output stream")
            }.isSuccess

            runOnUiThread {
                if (ok) {
                    store.lastBackupAtMillis = System.currentTimeMillis()
                    refreshState()
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_backup_exported, count),
                        Toast.LENGTH_SHORT
                    ).show()
                    // 1.2.10: 설정 작업(백업 내보내기)이 끝난 뒤 전면 광고(5분 쿨타임)
                    InterstitialAdManager.showIfReady(this@MainActivity)
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_backup_export_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }.start()
    }

    /**
     * 고른 백업 파일을 읽습니다. 읽기만 하고 저장은 사용자 확인 뒤에 합니다.
     */
    private fun readBackupFrom(uri: Uri) {
        Thread {
            val text = runCatching {
                contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
            }.getOrNull()

            val result = text?.let { MacroBackup.parse(it) }

            runOnUiThread {
                when (result) {
                    null -> Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_backup_read_failed),
                        Toast.LENGTH_SHORT
                    ).show()

                    is MacroBackup.Result.Failure -> Toast.makeText(
                        this@MainActivity,
                        getString(backupFailureRes(result.reason)),
                        Toast.LENGTH_SHORT
                    ).show()

                    is MacroBackup.Result.Ok -> pendingImport.value = result.parsed
                }
            }
        }.start()
    }

    private fun backupFailureRes(reason: MacroBackup.Reason): Int = when (reason) {
        MacroBackup.Reason.NOT_JSON -> R.string.toast_backup_not_backup
        MacroBackup.Reason.WRONG_FORMAT -> R.string.toast_backup_not_backup
        MacroBackup.Reason.NO_MACROS -> R.string.toast_backup_no_macros
    }

    /** 확인을 받은 백업을 적용하고 화면을 바로 갱신합니다. */
    private fun applyPendingImport() {
        val parsed = pendingImport.value ?: return
        pendingImport.value = null

        val count = MacroBackup.applyTo(store, parsed)
        // 1.2.10: 되살린 버튼 수·누름 방식이 잠금에 막히지 않게 광고 해제 상한을 올려 둡니다.
        RewardStore.adoptRestoredUsage(this, store)
        refreshState()

        var message = getString(R.string.toast_backup_imported, count)
        if (parsed.skipped > 0) {
            message += "\n" + getString(R.string.toast_backup_import_skipped, parsed.skipped)
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        // 1.2.10: 설정 작업(백업 불러오기)이 끝난 뒤 전면 광고(5분 쿨타임)
        InterstitialAdManager.showIfReady(this)
    }

    private companion object {
        const val STATE_SHOW_EDIT = "show_edit_dialog"
        const val STATE_EDITING_ID = "editing_macro_id"
    }

    /** 접근성 서비스가 켜져 있는지 확인 */
    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = "$packageName/${RiderAccessibilityService::class.java.name}"
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }
}