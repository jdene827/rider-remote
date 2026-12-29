package com.jdene.riderremote.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.jdene.riderremote.data.VoiceTogglePolicy

// NOTE: 바로(app.baro)와 서명 키가 달라 signature 권한을 걸 수 없으며, 바로에서 보이스 터치를 켜고 끄는 연동에 필수이므로 exported=true를 의도적으로 유지합니다. (임의 권한 추가/차단 금지)
// API 34+ 에서는 신뢰 발신자(바로) 검증(getSentFromPackage)이 allowAlwaysResume(상시 듣기 자동 재개)에만 적용되어 있습니다.

/**
 * 1.2.14: `바로` 플로팅 버튼 등 다른 앱/위젯에서 보내는 보이스 터치 마스터 스위치 토글.
 *
 * 액션: `com.jdene.riderremote.ACTION_TOGGLE_VOICE` (패키지와 무관하게 같은 액션 문자열).
 *  - 나란히 설치한 테스트 패키지(`com.jdene.riderremote.test`)도 같은 액션을 받습니다.
 *    보내는 쪽에서 `Intent(ACTION).setPackage("com.jdene.riderremote.test")` 처럼 패키지를 명시하면 됩니다.
 *
 * 안전 규칙
 *  - `exported=true` 이므로 누구나 이 브로드캐스트를 보낼 수 있습니다. 그래서 **리시버에
 *    `android:permission`(signature) 을 걸지 않았습니다** — `바로`와 `리모콘 스위치`의 업로드 서명 키가
 *    서로 달라(`KEY0BARO` vs `Rider Remote Upload`) signature 권한을 걸면 `바로` → `리모콘` 연동이
 *    깨집니다. 테스트 빌드도 `app.baro.test` 와 `com.jdene.riderremote.test` 의 키가 다를 수 있습니다.
 *    참고: Android 14+ 에서 `getSentFromPackage()` 로 발신 패키지를 알려면 보내는 쪽(`바로`)이
 *    `BroadcastOptions.setShareIdentityEnabled(true)` 를 써야 합니다(안 쓰면 발신자 미상 → 미신뢰 처리).
 *  - 대신 `intent.action` 을 정확히 검증하고, 발신 패키지(`BroadcastReceiver.getSentFromPackage()`,
 *    Android 14+)가 `바로`(정식·테스트) 또는 자기 자신일 때만 **상시 듣기 자동 재개**를 허용합니다
 *    ([VoiceTogglePolicy]). 그 밖의 발신자이거나 발신자를 알 수 없으면 `voiceEnabled` 만 토글합니다.
 *  - 1.2.14 v7: 미신뢰 발신으로 `voiceEnabled` 만 켠 경우에는 `MacroStore.voiceAlwaysAutoResumeAllowed` 가
 *    `false` 로 남아, 접근성 서비스가 다시 연결(`onServiceConnected`)되어도 상시 듣기가 자동 시작되지
 *    않습니다(우회 차단). 또한 Android 13 이하에서는 발신 패키지를 알 수 없어 항상 `voiceEnabled` 만
 *    토글되며, 상시 듣기는 앱에서 직접 켜야 합니다(홈 화면 `바로` 연동 안내 문구에 표기).
 *  - 바꾸는 것은 `MacroStore.voiceEnabled`(과 위 자동 재개 허용 플래그) 뿐입니다(다른 설정·매크로는 건드리지 않음).
 *  - 마이크 권한(RECORD_AUDIO)이 없거나 접근성 서비스가 꺼져 있으면 **켜지 않고** 안내만 합니다.
 *  - 켤 때 `상시 듣기`가 사용자 설정으로 켜져 있고 발신자가 허용된 앱이면 함께 시작하고,
 *    끌 때는 진행 중인 듣기·상시 듣기를 즉시 멈춥니다(저장된 상시 듣기 설정값은 유지).
 *  - 결과는 오버레이 알약 **하나만**(안 되면 짧은 토스트 하나만) 1.1초 동안 `보이스 터치 ON/OFF` 를 알립니다.
 *  - 실제 토글 규칙은 리모콘 자체의 플로팅 버튼과 같은 [VoiceToggleController] 를 씁니다.
 */
class VoiceToggleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        // 1) action 문자열 검증 — 다른 액션의 브로드캐스트는 무시합니다.
        if (intent?.action != ACTION_TOGGLE_VOICE) return
        val app = context.applicationContext
        // 2) 발신자 확인 — Android 14+ 에서만 발신 패키지를 알 수 있습니다(그 이전에는 null → 신뢰하지 않음).
        val callerPackage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { getSentFromPackage() }.getOrNull()
        } else {
            null
        }
        val trustedCaller = VoiceTogglePolicy.isTrustedAlwaysResumeCaller(callerPackage, app.packageName)
        val outcome = VoiceToggleController.toggle(app, allowAlwaysResume = trustedCaller)
        VoiceToggleController.showFeedback(app, RiderAccessibilityService.instance, outcome)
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
