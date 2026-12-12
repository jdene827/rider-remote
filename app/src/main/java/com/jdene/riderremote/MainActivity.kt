package com.jdene.riderremote

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimCapture
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.GroupStateBus
import com.jdene.riderremote.data.KeyDiagnostics
import com.jdene.riderremote.data.KeyFilterMode
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBackup
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.VisualStyle
import com.jdene.riderremote.service.AimOverlayService
import com.jdene.riderremote.service.ExecutionVisual
import com.jdene.riderremote.service.RiderAccessibilityService
import com.jdene.riderremote.ui.*
import com.jdene.riderremote.ui.theme.RiderTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var store: MacroStore

    private val accessibilityEnabled = mutableStateOf(false)
    private val overlayAllowed = mutableStateOf(false)
    private val remoteEnabled = mutableStateOf(true)
    private val showExecutionVisual = mutableStateOf(true)
    private val visualStyle = mutableStateOf(VisualStyle())
    private val remoteDeviceName = mutableStateOf("")
    private val keyFilterMode = mutableStateOf(KeyFilterMode.INCLUDE_VIRTUAL)
    private val bindings = mutableStateOf<List<MacroBinding>>(emptyList())
    private val groups = mutableStateOf<List<MacroGroup>>(emptyList())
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

    private val editingMacro = mutableStateOf<MacroBinding?>(null)
    private val showAddEditDialog = mutableStateOf(false)
    private val showRemoteDeviceDialog = mutableStateOf(false)
    private val showKeyFilterDialog = mutableStateOf(false)
    private val showVisualStyleDialog = mutableStateOf(false)
    private val showGroupManagerDialog = mutableStateOf(false)

    /** 앱이 기억하는 마지막 조준점 저장 횟수 (이미 편집 화면에 적용한 것인지 판단) */
    private var consumedAimSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = MacroStore(this)
        consumedAimSeq = store.aimSeq

        // 다른 앱 화면에 가서 좌표를 찍고 돌아올 때 앱이 다시 만들어져도 편집 중이던 매크로를 되살립니다.
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_SHOW_EDIT, false)) {
            val editingId = savedInstanceState.getString(STATE_EDITING_ID)
            editingMacro.value = editingId?.let { id -> store.bindings().firstOrNull { it.id == id } }
            showAddEditDialog.value = true
        }

        setContent {
            val lastKey by KeyDiagnostics.last.collectAsState()
            val groupRevision by GroupStateBus.revisions.collectAsState()
            LaunchedEffect(groupRevision) {
                if (groupRevision > 0L) {
                    refreshState()
                }
            }
            RiderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    HomeScreen(
                        accessibilityEnabled = accessibilityEnabled.value,
                        overlayAllowed = overlayAllowed.value,
                        remoteEnabled = remoteEnabled.value,
                        showExecutionVisual = showExecutionVisual.value,
                        visualStyle = visualStyle.value,
                        remoteDeviceName = remoteDeviceName.value,
                        keyFilterMode = keyFilterMode.value,
                        lastKey = lastKey,
                        bindings = bindings.value,
                        groups = groups.value,
                        collapsedGroupIds = collapsedGroupIds.value,
                        draftStart = draftStart.value,
                        draftEnd = draftEnd.value,
                        lastBackupAtMillis = lastBackupAtMillis.value,
                        onOpenAccessibility = ::openAccessibilitySettings,
                        onOpenOverlayPermission = ::openOverlaySettings,
                        onShowAim = { startAimOverlay(AimSlot.BOTH) },
                        onOpenRemoteDevicePicker = { showRemoteDeviceDialog.value = true },
                        onOpenKeyFilterPicker = { showKeyFilterDialog.value = true },
                        onClearLastKey = { KeyDiagnostics.clear() },
                        onAddNewMacro = {
                            editingMacro.value = null
                            showAddEditDialog.value = true
                        },
                        onEditMacro = {
                            editingMacro.value = it
                            showAddEditDialog.value = true
                        },
                        onDuplicateMacro = ::duplicateMacro,
                        onTestMacro = ::testMacro,
                        onDelete = ::deleteMacro,
                        onToggleRemote = { enabled ->
                            remoteEnabled.value = enabled
                            store.enabled = enabled
                        },
                        onToggleExecutionVisual = { enabled ->
                            showExecutionVisual.value = enabled
                            store.showExecutionVisual = enabled
                        },
                        onOpenVisualStyle = { showVisualStyleDialog.value = true },
                        onToggleGroup = { id, enabled ->
                            store.setGroupEnabled(id, enabled)
                            refreshState()
                        },
                        onToggleGroupCollapsed = { id ->
                            val next = id !in collapsedGroupIds.value
                            store.setGroupCollapsed(id, next)
                            collapsedGroupIds.value = store.collapsedGroupIds()
                        },
                        onOpenGroupManager = { showGroupManagerDialog.value = true },
                        onExportBackup = ::startExportBackup,
                        onImportBackup = ::startImportBackup
                    )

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

                    if (