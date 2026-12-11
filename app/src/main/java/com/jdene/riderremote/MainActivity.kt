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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.KeyLearn
import com.jdene.riderremote.data.LearnedKey
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.service.AimOverlayService
import com.jdene.riderremote.service.RiderAccessibilityService
import com.jdene.riderremote.ui.HomeScreen
import com.jdene.riderremote.ui.MacroEditDialog
import com.jdene.riderremote.ui.RemoteDeviceDialog
import com.jdene.riderremote.ui.theme.RiderTheme
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var store: MacroStore

    private val accessibilityEnabled = mutableStateOf(false)
    private val overlayAllowed = mutableStateOf(false)
    private val remoteEnabled = mutableStateOf(true)
    private val remoteDeviceName = mutableStateOf("")
    private val bindings = mutableStateOf<List<MacroBinding>>(emptyList())
    private val draftStart = mutableStateOf<ScreenPoint?>(null)
    private val draftEnd = mutableStateOf<ScreenPoint?>(null)

    private val editingMacro = mutableStateOf<MacroBinding?>(null)
    private val showAddEditDialog = mutableStateOf(false)
    private val showRemoteDeviceDialog = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = MacroStore(this)

        setContent {
            RiderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    HomeScreen(
                        accessibilityEnabled = accessibilityEnabled.value,
                        overlayAllowed = overlayAllowed.value,
                        remoteEnabled = remoteEnabled.value,
                        remoteDeviceName = remoteDeviceName.value,
                        bindings = bindings.value,
                        draftStart = draftStart.value,
                        draftEnd = draftEnd.value,
                        onOpenAccessibility = ::openAccessibilitySettings,
                        onOpenOverlayPermission = ::openOverlaySettings,
                        onShowAim = ::startAimOverlay,
                        onOpenRemoteDevicePicker = { showRemoteDeviceDialog.value = true },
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
                        }
                    )

                    if (showRemoteDeviceDialog.value) {
                        RemoteDeviceDialog(
                            currentDeviceName = remoteDeviceName.value,
                            onSelectDevice = ::handleSelectRemoteDevice,
                            onDismiss = { showRemoteDeviceDialog.value = false }
                        )
                    }

                    if (showAddEditDialog.value) {
                        MacroEditDialog(
                            initialBinding = editingMacro.value,
                            draftStart = draftStart.value,
                            draftEnd = draftEnd.value,
                            existingBindings = bindings.value,
                            onDismiss = {
                                KeyLearn.stop()
                                showAddEditDialog.value = false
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
        remoteDeviceName.value = store.remoteDeviceName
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

    private fun startAimOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            openOverlaySettings()
            return
        }
        val intent = Intent(this, AimOverlayService::class.java)
        startService(intent)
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
        Toast.makeText(this, "매크로가 추가되었습니다 (재생/한 번)", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(this, "매크로를 저장했습니다", Toast.LENGTH_SHORT).show()
    }

    private fun handleSelectRemoteDevice(name: String) {
        store.remoteDeviceName = name
        remoteDeviceName.value = name
        showRemoteDeviceDialog.value = false
        val message = if (name.isBlank()) {
            "모든 리모콘으로 설정했습니다"
        } else {
            "'$name' 리모콘으로 설정했습니다"
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun testMacro(binding: MacroBinding) {
        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(this, "접근성 서비스를 먼저 켜 주세요", Toast.LENGTH_SHORT).show()
            return
        }
        val service = RiderAccessibilityService.instance
        if (service != null) {
            val success = service.executeBinding(binding)
            if (success) {
                Toast.makeText(this, "실행했습니다", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "실행에 실패했습니다", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "접근성 서비스가 연결되지 않았습니다. 서비스를 다시 켜 주세요", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteMacro(id: String) {
        store.remove(id)
        refreshState()
        Toast.makeText(this, "매크로를 삭제했습니다", Toast.LENGTH_SHORT).show()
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
