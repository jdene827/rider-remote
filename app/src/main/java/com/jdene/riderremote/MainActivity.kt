package com.jdene.riderremote

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.service.AimOverlayService
import com.jdene.riderremote.service.RiderAccessibilityService
import com.jdene.riderremote.ui.HomeScreen
import com.jdene.riderremote.ui.theme.RiderTheme
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var store: MacroStore

    private val accessibilityEnabled = mutableStateOf(false)
    private val overlayAllowed = mutableStateOf(false)
    private val remoteEnabled = mutableStateOf(true)
    private val bindings = mutableStateOf<List<MacroBinding>>(emptyList())
    private val draftStart = mutableStateOf<ScreenPoint?>(null)
    private val draftEnd = mutableStateOf<ScreenPoint?>(null)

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
                        bindings = bindings.value,
                        draftStart = draftStart.value,
                        draftEnd = draftEnd.value,
                        onOpenAccessibility = ::openAccessibilitySettings,
                        onOpenOverlayPermission = ::openOverlaySettings,
                        onShowAim = ::startAimOverlay,
                        onQuickAdd = ::quickAddMacro,
                        onDelete = ::deleteMacro,
                        onToggleRemote = { enabled ->
                            remoteEnabled.value = enabled
                            store.enabled = enabled
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    private fun refreshState() {
        accessibilityEnabled.value = isAccessibilityServiceEnabled()
        overlayAllowed.value = Settings.canDrawOverlays(this)
        remoteEnabled.value = store.enabled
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
    }

    private fun deleteMacro(id: String) {
        store.remove(id)
        refreshState()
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
