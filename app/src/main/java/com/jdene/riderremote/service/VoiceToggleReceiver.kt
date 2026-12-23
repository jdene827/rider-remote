package com.jdene.riderremote.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

/**
 * 1.2.14: `바로` 플로팅 버튼 등 다른 앱/위젯에서 보내는 보이스 터치 마스터 스위치 토글.
 *
 * 액션: `com.jdene.riderremote.ACTION_TOGGLE_VOICE` (패키지와 무관하게 같은 액션 문자열).
 *  - 나란히 설치한 테스트 패키지(`com.jdene.riderremote.test`)도 같은 액션을 받습니다.
 *    보내는 쪽에서 `Intent(ACTION).setPackage("com.jdene.riderremote.test")` 처럼 패키지를 명시하면 됩니다.
 *
 * 안전 규칙
 *  - 바꾸는 것은 `MacroStore.voiceEnabled` 뿐입니다(다른 설정·매크로는 건드리지 않음).
 *  - 마이크 권한(RECORD_AUDIO)이 없거나 접근성 서비스가 꺼져 있으면 **켜지 않고** 안내만 합니다.
 *  - 켤 때 `상시 듣기`가 켜져 있었으면 함께 시작하고, 끌 때는 진행 중인 듣기·상시 듣기를 즉시 멈춥니다.
 *  - 결과는 토스트 + (가능하면) 화면 위 짧은 오버레이로 `보이스 터치 ON/OFF` 를 알립니다.
 *  - 실제 토글 규칙은 리모콘 자체의 플로팅 버튼과 같은 [VoiceToggleController] 를 씁니다.
 */
class VoiceToggleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TOGGLE_VOICE) return
        val app = context.applicationContext
        val outcome = VoiceToggleController.toggle(app)
        runCatching { Toast.makeText(app, outcome.message, Toast.LENGTH_SHORT).show() }
        RiderAccessibilityService.instance?.let { svc ->
            runCatching { VoiceOverlay.showNotice(svc, outcome.message, 2000L) }
        }
    }

    companion object {
        const val ACTION_TOGGLE_VOICE = "com.jdene.riderremote.ACTION_TOGGLE_VOICE"

        /** 지금 이 앱 패키지의 접근성 서비스가 시스템 설정에서 켜져 있는지 */
        fun isAccessibilityEnabled(context: Context): Boolean {
            val expected = "${context.packageName}/${RiderAccessibilityService::class.java.name}"
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }
}
