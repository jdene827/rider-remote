package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 v8 순수 단위 테스트 — 상시 듣기 자동 재시작의 무음 피드백(오버레이 알약·진동·토스트 억제)과
 * "띠링" 비프음용 `STREAM_SYSTEM` 음소거 정책(배달 콜 알림 스트림 보호 포함).
 */
class VoiceSilencePolicyTest {

    @Test
    fun v8_alwaysAutoRestart_suppressesStartFeedbackOverlayAndVibration() {
        // 최초 ON(isRestart=false)과 일반 VOICE 듣기는 '듣는 중' 알약·진동을 한 번 보여 줍니다.
        assertTrue(VoiceAlwaysPolicy.shouldShowSessionStartFeedback(alwaysOn = true, isRestart = false))
        assertTrue(VoiceAlwaysPolicy.shouldShowSessionStartFeedback(alwaysOn = false, isRestart = false))
        // 상시 듣기 자동 재시작(isRestart=true)에서는 알약·진동·토스트를 절대 띄우지 않습니다.
        assertFalse(VoiceAlwaysPolicy.shouldShowSessionStartFeedback(alwaysOn = true, isRestart = true))
        // 재시작 플래그는 상시 루프에서만 쓰이지만, 일반 세션이면 방어적으로 허용합니다.
        assertTrue(VoiceAlwaysPolicy.shouldShowSessionStartFeedback(alwaysOn = false, isRestart = true))
    }

    @Test
    fun v8_beepMute_onlyEverTouchesSystemAndNotificationStreams() {
        val system = VoiceBeepMutePolicy.STREAM_SYSTEM
        val notification = VoiceBeepMutePolicy.STREAM_NOTIFICATION
        assertEquals(1, system) // AudioManager.STREAM_SYSTEM
        assertEquals(5, notification) // AudioManager.STREAM_NOTIFICATION
        // 1.2.14 v10: STREAM_SYSTEM + STREAM_NOTIFICATION 둘 다 허용, 사용자가 음소거해 두지 않았을 때만 음소거합니다.
        assertTrue(VoiceBeepMutePolicy.isAllowedStream(system))
        assertTrue(VoiceBeepMutePolicy.isAllowedStream(notification))
        assertTrue(VoiceBeepMutePolicy.shouldMute(system, alreadyMuted = false))
        assertTrue(VoiceBeepMutePolicy.shouldMute(notification, alreadyMuted = false))
        // 사용자가 이미 음소거해 둔 경우는 건드리지 않고 원복 시에도 풀지 않습니다.
        assertFalse(VoiceBeepMutePolicy.shouldMute(system, alreadyMuted = true))
        assertFalse(VoiceBeepMutePolicy.shouldMute(notification, alreadyMuted = true))
        assertFalse(VoiceBeepMutePolicy.shouldUnmute(mutedByUs = true, wasMutedBefore = true))

        // 절대 금지: STREAM_RING(2)·STREAM_MUSIC(3)·STREAM_ALARM(4)
        for (stream in listOf(2, 3, 4)) {
            assertTrue("stream=$stream", stream in VoiceBeepMutePolicy.PROTECTED_STREAMS)
            assertFalse("stream=$stream", VoiceBeepMutePolicy.isAllowedStream(stream))
            assertFalse("stream=$stream", VoiceBeepMutePolicy.shouldMute(stream, alreadyMuted = false))
        }
        // 그 밖의 스트림도 허용하지 않습니다.
        for (stream in listOf(0, 6, 7, 8, 9, 10)) {
            assertFalse("stream=$stream", VoiceBeepMutePolicy.isAllowedStream(stream))
        }

        // 원복: 우리가 음소거했고 원래 음소거가 아니었을 때만 해제합니다.
        assertTrue(VoiceBeepMutePolicy.shouldUnmute(mutedByUs = true, wasMutedBefore = false))
        assertFalse(VoiceBeepMutePolicy.shouldUnmute(mutedByUs = false, wasMutedBefore = false))
        assertFalse(VoiceBeepMutePolicy.shouldUnmute(mutedByUs = false, wasMutedBefore = true))
    }

    @Test
    fun v8_silentAlwaysCycleLog_throttled() {
        // 첫 무음 종료는 남기고, 이후 10회마다 한 번만 남깁니다(로그 도배 방지).
        assertTrue(VoiceAlwaysPolicy.shouldLogSilentAlwaysCycle(0))
        assertTrue(VoiceAlwaysPolicy.shouldLogSilentAlwaysCycle(1))
        for (n in 2..9) assertFalse("n=$n", VoiceAlwaysPolicy.shouldLogSilentAlwaysCycle(n))
        assertTrue(VoiceAlwaysPolicy.shouldLogSilentAlwaysCycle(10))
        for (n in 11..19) assertFalse("n=$n", VoiceAlwaysPolicy.shouldLogSilentAlwaysCycle(n))
        assertTrue(VoiceAlwaysPolicy.shouldLogSilentAlwaysCycle(20))
    }
}
