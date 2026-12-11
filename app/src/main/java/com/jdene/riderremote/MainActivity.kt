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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.AimBus
import com.jdene.riderremote.data.AimCapture
import com.jdene.riderremote.data.AimSlot
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.KeyDiagnostics
import com.jdene.riderremote.data.KeyFilterMode
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.data.VisualStyle
import com.jdene.riderremote.service.AimOverlayService
import com.jdene.riderremote.service.ExecutionVisual
import com.jdene.riderremote.service.RiderAccessibilityService
import com.jdene.riderremote.ui.*
import com.jdene.riderremote.ui.theme.RiderTheme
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
    private val draftStart = mutableStateOf<ScreenPoint?>(null)
    private val draftEnd = mutableStateOf<ScreenPoint?>(null)

    private val editingMacro = mutableStateOf<MacroBinding?>(null)
    private val showAddEditDialog = mutableStateOf(false)
    private val showRemoteDeviceDialog = mutableStateOf(false)
    private val showKeyFilterDialog = mutableStateOf(false)
    private val showVisualStyleDialog = mutableStateOf(false)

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
                        draftStart = draftStart.value,
                        draftEnd = draftEnd.value,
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
                        onQuickAdd = ::quickAddMacro,
                        onEditMacro = {
                            editingMacro.value = it
                            showAddEditDialog.value = true
                        },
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
                        onOpenVisualStyle = { showVisualStyleDialog.value = true }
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

                    if (showAddEditDialog.value) {
                        MacroEditDialog(
                            initialBinding = editingMacro.value,
                            draftStart = draftStart.value,
                            draftEnd = draftEnd.value,
                            existingBindings = bindings.value,
                            onPickAim = { start, end, slot ->
                                startAimOverlay(slot = slot, seedStart = start, seedEnd = end)
                            },
                            onDismiss = {
                                KeyLearn.stop()
                                showAddEditDialog.value = false
                                editingMacro.value = null
                            },
                            onSave = ::handleSaveMacro
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
        replayAimCaptureIfNeeded()
    }

    /**
     * 조준점을 찍고 돌아왔는데 앱이 다시 만들어져 편집 화면이 옛 좌표를 들고 있으면,
     * 기억해 둔 찍기 결과를 다시 채워 줍니다.
     */
    private fun replayAimCaptureIfNeeded() {
        if (store.aimSeq <= consumedAimSeq) return
        consumedAimSeq = store.aimSeq
        if (!showAddEditDialog.value) return
        val slot = runCatching { AimSlot.valueOf(store.aimSlotName) }.getOrDefault(AimSlot.BOTH)
        AimBus.publish(
            AimCapture(
                slot = slot,
                start = if (slot != AimSlot.END) store.draftStart else null,
                end = if (slot != AimSlot.START) store.draftEnd else null
            )
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_EDIT, showAddEditDialog.value)
        outState.putString(STATE_EDITING_ID, editingMacro.value?.id)
    }

    override fun onDestroy() {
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
        draftStart.value = store.draftStart
        draftEnd.value = store.draftEnd
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    /**
     * 조준점 오버레이를 띄웁니다.
     *
     * 편집 화면에서 부를 때는 지금 칸에 있는 좌표를 씨앗으로 넘겨, 조준점이 그 위치에서 시작하게 합니다.
     * (씨앗이 없으면 [MacroStore]에 저장된 마지막 좌표를 씁니다)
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
        if (seedStart != null) store.draftStart = seedStart
        if (seedEnd != null) store.draftEnd = seedEnd

        val intent = Intent(this, AimOverlayService::class.java)
            .putExtra(AimOverlayService.EXTRA_SLOT, slot.name)
        startService(intent)
        Toast.makeText(
            this,
            getString(R.string.toast_aim_guide),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun quickAddMacro() {
        val start = store.draftStart ?: return
        val end = store.draftEnd ?: start
        val isSwipe = end.x != start.x || end.y != start.y
        val binding = MacroBinding(
            id = UUID.randomUUID().toString(),
            button = TriggerButton.MEDIA_PLAY,
            pressType = PressType.SINGLE,
            targetPackage = null,
            targetLabel = null,
            actionType = if (isSwipe) ActionType.SWIPE else ActionType.TAP,
            start = start,
            end = end,
            durationMs = if (isSwipe) 300 else 60
        )
        store.upsert(binding)
        refreshState()
        val triggerRes = triggerLabelRes(TriggerButton.MEDIA_PLAY)
        val triggerName = if (triggerRes != 0) getString(triggerRes) else TriggerButton.MEDIA_PLAY.label
        val pressName = getString(pressLabelRes(PressType.SINGLE))
        Toast.makeText(
            this,
            getString(R.string.toast_macro_added, triggerName, pressName),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun handleSaveMacro(binding: MacroBinding, overwriteDuplicate: Boolean) {
        KeyLearn.stop()
        if (overwriteDuplicate) {
            val currentList = store.bindings()
            val cleaned = currentList.filterNot {
                it.id != binding.id &&
                    it.button.keyCode == binding.button.keyCode &&
                    it.pressType == binding.pressType &&
                    it.targetPackage == binding.targetPackage
            }
            val mutable = cleaned.toMutableList()
            val index = mutable.indexOfFirst { it.id == binding.id }
            if (index >= 0) mutable[index] = binding else mutable.add(binding)
            store.saveBindings(mutable)
        } else {
            store.upsert(binding)
        }
        showAddEditDialog.value = false
        refreshState()
        Toast.makeText(this, getString(R.string.toast_macro_saved), Toast.LENGTH_SHORT).show()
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

    /** 시각화 꾸미기 결과를 저장하고 홈 화면 요약을 바로 갱신합니다. */
    private fun handleSaveVisualStyle(style: VisualStyle) {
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

    private fun testMacro(binding: MacroBinding) {
        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(this, getString(R.string.toast_service_needed), Toast.LENGTH_SHORT).show()
            return
        }
        val service = RiderAccessibilityService.instance
        if (service != null) {
            val success = service.executeBinding(binding)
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
        store.remove(id)
        refreshState()
        Toast.makeText(this, getString(R.string.toast_macro_deleted), Toast.LENGTH_SHORT).show()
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
