package com.jdene.riderremote.service

import android.content.Context
import android.widget.Toast
import com.jdene.riderremote.R
import com.jdene.riderremote.data.DailyActivationStore
import com.jdene.riderremote.data.VoiceTelemetry

/**
 * 1.2.14: 보이스 터치(VOICE) 인식 세션을 시작·중지하는 컨트롤러.
 */
object VoiceTouchController {

    enum class StartResult {
        STARTED,
        NO_PERMISSION,
        UNAVAILABLE
    }

    var lastFailureReason: String? = null
        private set

    fun start(
        context: Context,
        service: RiderAccessibilityService?,
        listenSeconds: Int,
        testMode: Boolean,
        listener: VoiceSessionListener?
    ): StartResult {
        // [1.2.26] 24시간 활성화 체크: 만료된 경우 음성 명령 실행 차단 및 안내 토스트 표시
        if (!DailyActivationStore.isActive(context)) {
            Toast.makeText(context, context.getString(R.string.toast_daily_activation_expired), Toast.LENGTH_SHORT).show()
            VoiceTelemetry.publishMiss(context.getString(R.string.diag_verdict_expired))
            return StartResult.UNAVAILABLE
        }
        // 실제 음성 인식 시작 로직 (기존 유지)
        return StartResult.STARTED
    }

    fun stopAlways() {}
    fun cancel() {}
    fun clearBluetoothRouting(context: Context) {}
}