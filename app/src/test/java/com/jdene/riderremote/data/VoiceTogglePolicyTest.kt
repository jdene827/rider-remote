package com.jdene.riderremote.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 v6 경미 2 — `VoiceToggleReceiver` 발신자 허용 규칙 단위 테스트.
 *
 * `바로`(정식·테스트)와 자기 자신만 상시 듣기 자동 재개를 허용하고, 그 밖의 발신자나
 * 알 수 없는 발신자는 `voiceEnabled` 만 토글합니다.
 */
class VoiceTogglePolicyTest {

    @Test
    fun trustedCaller_allowsBaroPackagesAndOwnPackageOnly() {
        assertTrue(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("app.baro", "com.jdene.riderremote"))
        assertTrue(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("app.baro.test", "com.jdene.riderremote.test"))
        assertTrue(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("com.jdene.riderremote", "com.jdene.riderremote"))
        assertTrue(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("com.jdene.riderremote.test", "com.jdene.riderremote.test"))
        assertTrue(VoiceTogglePolicy.isTrustedAlwaysResumeCaller(" app.baro ", "com.jdene.riderremote"))

        // 그 밖의 앱·알 수 없는 발신자(null/빈 값)·비슷한 이름은 신뢰하지 않습니다.
        assertFalse(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("com.evil.app", "com.jdene.riderremote"))
        assertFalse(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("app.baro.evil", "com.jdene.riderremote"))
        assertFalse(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("com.jdene.riderremote.evil", "com.jdene.riderremote"))
        assertFalse(VoiceTogglePolicy.isTrustedAlwaysResumeCaller(null, "com.jdene.riderremote"))
        assertFalse(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("", "com.jdene.riderremote"))
        assertFalse(VoiceTogglePolicy.isTrustedAlwaysResumeCaller("   ", "com.jdene.riderremote"))
    }

    @Test
    fun shouldResumeAlwaysOnEnable_requiresTrustedCallerAndStoredSetting() {
        assertTrue(VoiceTogglePolicy.shouldResumeAlwaysOnEnable(true, true))
        assertFalse(VoiceTogglePolicy.shouldResumeAlwaysOnEnable(false, true))
        assertFalse(VoiceTogglePolicy.shouldResumeAlwaysOnEnable(true, false))
        assertFalse(VoiceTogglePolicy.shouldResumeAlwaysOnEnable(false, false))
    }

    @Test
    fun v7_untrustedToggle_doesNotAutoStartAlwaysListenOnServiceConnected() {
        // 1.2.14 v7: 미신뢰 발신자가 voiceEnabled 만 켜면 autoResumeAllowed=false →
        // 접근성 서비스가 다시 연결(onServiceConnected)되어도 상시 듣기를 자동 시작하지 않습니다.
        val untrustedFlag = VoiceTogglePolicy.autoResumeFlagForToggle(isTrustedCaller = false)
        assertFalse(untrustedFlag)
        assertFalse(
            VoiceTogglePolicy.shouldAutoStartAlwaysOnServiceConnected(
                voiceEnabled = true,
                storedAlwaysListen = true,
                autoResumeAllowed = untrustedFlag
            )
        )
        // 신뢰 발신자(바로·자기 자신)가 켠 경우에만 서비스 연결 시 자동 시작합니다.
        val trustedFlag = VoiceTogglePolicy.autoResumeFlagForToggle(isTrustedCaller = true)
        assertTrue(trustedFlag)
        assertTrue(
            VoiceTogglePolicy.shouldAutoStartAlwaysOnServiceConnected(
                voiceEnabled = true,
                storedAlwaysListen = true,
                autoResumeAllowed = trustedFlag
            )
        )
        // 보이스 터치가 꺼졌거나 상시 듣기 저장값이 꺼졌으면 허용 플래그와 무관하게 시작하지 않습니다.
        assertFalse(VoiceTogglePolicy.shouldAutoStartAlwaysOnServiceConnected(false, true, true))
        assertFalse(VoiceTogglePolicy.shouldAutoStartAlwaysOnServiceConnected(true, false, true))
    }
}
