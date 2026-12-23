package com.jdene.riderremote.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.jdene.riderremote.R
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.VoiceStateBus
import com.jdene.riderremote.data.VoiceTelemetry
import com.jdene.riderremote.data.VoiceTogglePolicy

/**
 * 1.2.14: 보이스 터치 마스터 스위치(voiceEnabled) 토글 공통 로직.
 *
 * `바로` 플로팅 버튼이 보내는 [VoiceToggleReceiver] 와 리모콘 자체의 플로팅 ON/OFF 버튼이
 * 같은 규칙을 쓰도록 한 곳에 모았습니다.
 *
 *  - 켜기: 마이크 권한(RECORD_AUDIO)과 접근성 서비스가 모두 준비된 때에만 켭니다.
 *    준비되지 않았으면 상태를 바꾸지 않고 안내 문구만 돌려줍니다.
 *  - 켤 때 상시 듣기(`voiceAlwaysListen`)가 켜져 있었으면 함께 시작합니다. 단, 1.2.14 v7부터는
 *    신뢰 발신자(`바로` 정식·테스트 · 자기 자신 · 앱 안 직접 ON)일 때만
 *    `voiceAlwaysAutoResumeAllowed` 를 `true` 로 두어 나중의 `onServiceConnected` 자동 시작까지 허용합니다.
 *  - 끄기: 상시 듣기 루프와 진행 중인 듣기 세션을 즉시 멈춥니다.
 *    단, 사용자가 저장해 둔 상시 듣기 설정값(`voiceAlwaysListen`)은 **그대로 유지**해서
 *    다시 켤 때 상시 듣기가 자동으로 같이 재개되게 합니다(2026-12-23 수정).
 *  - 결과는 설정 화면([VoiceStateBus])과 플로팅 버튼 표시([VoiceFloatingButton])에 바로 반영합니다.
 */
object VoiceToggleController {

    /** 토글 안내(오버레이 알약 또는 짧은 토스트)가 머무는 시간 — 1.0~1.2초 */
    const val NOTICE_DURATION_MS = 1100L

    /** 마지막으로 띄운 토스트 — 빠른 재토글에 이전 토스트를 즉시 취소하려고 들고 있습니다. */
    private var lastToast: Toast? = null

    data class Outcome(
        /** 실제로 상태가 바뀌었는지 */
        val changed: Boolean,
        /** 바뀐 뒤(또는 그대로인) voiceEnabled 값 */
        val enabled: Boolean,
        /** 토스트·오버레이로 보여 줄 안내 문구 */
        val message: String
    )

    fun toggle(context: Context, allowAlwaysResume: Boolean = true): Outcome {
        val app = context.applicationContext
        val store = MacroStore(app)

        if (!store.voiceEnabled) {
            val micGranted = ContextCompat.checkSelfPermission(
                app, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!micGranted) {
                VoiceTelemetry.setMicGranted(false)
                return Outcome(
                    changed = false,
                    enabled = false,
                    message = app.getString(R.string.voice_toggle_blocked_no_mic)
                )
            }
            val service = RiderAccessibilityService.instance
            if (service == null || !VoiceToggleReceiver.isAccessibilityEnabled(app)) {
                return Outcome(
                    changed = false,
                    enabled = false,
                    message = app.getString(R.string.voice_toggle_blocked_no_service)
                )
            }
            store.voiceEnabled = true
            // 1.2.14 v7: 신뢰 발신자(바로·자기 자신)가 켰을 때만 상시 듣기 자동 재개를 허용합니다.
            // 미신뢰 발신자가 voiceEnabled 만 켠 경우 false → onServiceConnected 자동 시작을 막습니다.
            store.voiceAlwaysAutoResumeAllowed =
                VoiceTogglePolicy.autoResumeFlagForToggle(allowAlwaysResume)
            VoiceTelemetry.setMicGranted(true)
            // 1.2.14 v6 수정: 발신자가 허용된 앱(바로·자기 자신)이고 사용자가 저장해 둔
            // 상시 듣기 설정값이 켜져 있을 때만 자동 재개합니다. 결과를 확인해 STARTED 가 아니면
            // 스위치를 되돌리고 실패 사유를 띄웁니다. (저장값 voiceAlwaysListen 은 지우지 않음)
            if (VoiceTogglePolicy.shouldResumeAlwaysOnEnable(allowAlwaysResume, store.voiceAlwaysListen)) {
                val result = runCatching { service.startAlwaysListen() }.getOrNull()
                if (result != VoiceTouchController.StartResult.STARTED) {
                    store.voiceEnabled = false
                    store.voiceAlwaysAutoResumeAllowed = false
                    VoiceStateBus.notifyChanged()
                    VoiceFloatingButton.refresh()
                    val reason = when (result) {
                        VoiceTouchController.StartResult.NO_PERMISSION ->
                            app.getString(R.string.voice_toggle_blocked_no_mic)
                        VoiceTouchController.StartResult.UNAVAILABLE ->
                            app.getString(R.string.diag_voice_unavailable)
                        VoiceTouchController.StartResult.CANCELLED ->
                            app.getString(R.string.voice_toggle_blocked_no_service)
                        else -> VoiceTouchController.lastFailureReason ?: result?.name ?: "unknown"
                    }
                    return Outcome(
                        changed = false,
                        enabled = false,
                        message = app.getString(R.string.voice_toggle_failed, reason)
                    )
                }
            }
            VoiceStateBus.notifyChanged()
            VoiceFloatingButton.refresh()
            return Outcome(
                changed = true,
                enabled = true,
                message = app.getString(R.string.voice_toggle_on)
            )
        }

        store.voiceEnabled = false
        store.voiceAlwaysAutoResumeAllowed = false
        // 1.2.14 수정: 끌 때 상시 듣기 루프만 멈추고 저장값(voiceAlwaysListen)은 유지합니다.
        // 그래야 다시 켰을 때 상시 듣기가 같이 재개됩니다.
        VoiceTouchController.stopAlways()
        VoiceTouchController.cancel()
        VoiceStateBus.notifyChanged()
        VoiceFloatingButton.refresh()
        return Outcome(
            changed = true,
            enabled = false,
            message = app.getString(R.string.voice_toggle_off)
        )
    }

    /**
     * 토글 결과를 **한 곳에만 짧게** 보여 줍니다(오버레이 알약과 토스트를 동시에 띄우지 않음).
     *
     * - 접근성 서비스가 살아 있어 화면 위 알약을 붙일 수 있으면 알약 하나만(1.1초, 성공은 청록/회색 중립색).
     * - 알약을 못 붙이면(서비스 없음 등) 짧은 토스트 하나만(Toast.LENGTH_SHORT).
     * - 이전 토스트·이전 알약은 즉시 취소하고 새것으로 바꾸므로 빠르게 연달아 토글해도 쌓이지 않습니다.
     */
    fun showFeedback(context: Context, service: AccessibilityService?, outcome: Outcome) {
        runCatching { lastToast?.cancel() }
        lastToast = null
        val style = when {
            !outcome.changed -> VoiceOverlay.NoticeStyle.ERROR
            outcome.enabled -> VoiceOverlay.NoticeStyle.ON
            else -> VoiceOverlay.NoticeStyle.OFF
        }
        val shownOnOverlay = if (service != null) {
            runCatching {
                VoiceOverlay.showNotice(service, outcome.message, NOTICE_DURATION_MS, style)
            }.getOrDefault(false)
        } else {
            false
        }
        if (!shownOnOverlay) {
            runCatching {
                val toast = Toast.makeText(
                    context.applicationContext,
                    outcome.message,
                    Toast.LENGTH_SHORT
                )
                lastToast = toast
                toast.show()
            }
        }
    }
}
