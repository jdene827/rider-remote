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
}
