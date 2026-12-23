package com.jdene.riderremote.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.jdene.riderremote.MainActivity
import com.jdene.riderremote.R
import com.jdene.riderremote.data.VoiceTelemetry

/**
 * 1.2.14: 보이스 터치(VOICE) — 듣는 동안만 유지하는 마이크 포그라운드 서비스.
 *
 * 접근성 서비스 안에서만 SpeechRecognizer 를 돌리면 Android 14+ / One UI 가 백그라운드 마이크를
 * 조용히 막아 "아예 반응 없음"이 됩니다. 마이크를 쓰는 동안 이 서비스를
 * `foregroundServiceType="microphone"` 으로 띄워 두면 OS 가 마이크 접근을 허용합니다.
 *
 * - 듣기 시작: [VoiceTouchController] 가 ContextCompat.startForegroundService 로 띄웁니다.
 * - 듣기 종료/매칭/취소: stopService 로 즉시 내립니다(알림도 함께 사라짐).
 * - RECORD_AUDIO 권한이 없거나 백그라운드 시작이 막혀도 크래시 없이 진단만 남기고 끝냅니다.
 */
class VoiceMicForegroundService : Service() {

    companion object {
        private const val TAG = "VoiceTouch"
        const val CHANNEL_ID = "voice_touch_mic"
        const val NOTIF_ID = 7101
        const val ACTION_STOP = "com.jdene.riderremote.VOICE_FGS_STOP"
        const val EXTRA_SESSION = "voice_session"

        /**
         * 1.2.14 검토 수정: 서비스 시작(포그라운드 전환)의 성공/실패를 VoiceTouchController 에 알립니다.
         * 호출: (sessionId, started, reason). 같은 프로세스·메인 스레드에서만 씁니다.
         */
        private var startListener: ((Int, Boolean, String) -> Unit)? = null

        fun setStartListener(listener: ((Int, Boolean, String) -> Unit)?) {
            startListener = listener
        }

        /** 예외 이름과 메시지를 한 줄 실패 사유로 만듭니다. */
        fun describeFailure(t: Throwable): String {
            val name = t.javaClass.simpleName.ifBlank { t.javaClass.name }
            val msg = t.message?.trim().orEmpty()
            return if (msg.isEmpty()) name else "$name: $msg"
        }

        private fun notifyStarted(session: Int) {
            startListener?.invoke(session, true, "")
        }

        private fun notifyFailed(session: Int, reason: String) {
            startListener?.invoke(session, false, reason)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val session = intent?.getIntExtra(EXTRA_SESSION, -1) ?: -1
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_voice_mic)
            .setContentTitle(getString(R.string.voice_mic_notif_title))
            .setContentText(getString(R.string.voice_mic_notif_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (t: Throwable) {
            // RECORD_AUDIO 권한 없음 / 백그라운드 시작 제한(SecurityException·
            // ForegroundServiceStartNotAllowedException·IllegalStateException 등) — 크래시 없이
            // 실패 사유를 컨트롤러와 진단에 그대로 알리고 끝냅니다.
            val reason = describeFailure(t)
            Log.w(TAG, "startForeground(microphone) failed: $reason")
            VoiceTelemetry.setFgsNote(getString(R.string.voice_mic_service_failed, reason))
            notifyFailed(session, reason)
            stopSelf()
            return START_NOT_STICKY
        }
        VoiceTelemetry.setFgsNote("마이크 알림 서비스 ON")
        notifyStarted(session)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun createChannel() {
        try {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.voice_mic_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.voice_mic_channel_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        } catch (_: Throwable) {
        }
    }
}
