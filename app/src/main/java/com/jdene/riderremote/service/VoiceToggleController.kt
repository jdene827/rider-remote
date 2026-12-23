package com.jdene.riderremote.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.jdene.riderremote.R
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.VoiceStateBus
import com.jdene.riderremote.data.VoiceTelemetry

/**
 * 1.2.14: 보이스 터치 마스터 스위치(voiceEnabled) 토글 공통 로직.
 *
 * `바로` 플로팅 버튼이 보내는 [VoiceToggleReceiver] 와 리모콘 자체의 플로팅 ON/OFF 버튼이
 * 같은 규칙을 쓰도록 한 곳에 모았습니다.
 *
 *  - 켜기: 마이크 권한(RECORD_AUDIO)과 접근성 서비스가 모두 준비된 때에만 켭니다.
 *    준비되지 않았으면 상태를 바꾸지 않고 안내 문구만 돌려줍니다.
 *  - 켤 때 상시 듣기(`voiceAlwaysListen`)가 켜져 있었으면 함께 시작합니다.
 *  - 끄기: 상시 듣기(스위치 저장값 포함)와 진행 중인 듣기 세션을 즉시 멈춥니다.
 *  - 결과는 설정 화면([VoiceStateBus])과 플로팅 버튼 표시([VoiceFloatingButton])에 바로 반영합니다.
 */
object VoiceToggleController {

    data class Outcome(
        /** 실제로 상태가 바뀌었는지 */
        val changed: Boolean,
        /** 바뀐 뒤(또는 그대로인) voiceEnabled 값 */
        val enabled: Boolean,
        /** 토스트·오버레이로 보여 줄 안내 문구 */
        val message: String
    )

    fun toggle(context: Context): Outcome {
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
            VoiceTelemetry.setMicGranted(true)
            if (store.voiceAlwaysListen) {
                runCatching { service.startAlwaysListen() }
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
        VoiceTouchController.stopAlways(clearPreference = true)
        VoiceTouchController.cancel()
        VoiceStateBus.notifyChanged()
        VoiceFloatingButton.refresh()
        return Outcome(
            changed = true,
            enabled = false,
            message = app.getString(R.string.voice_toggle_off)
        )
    }
}
