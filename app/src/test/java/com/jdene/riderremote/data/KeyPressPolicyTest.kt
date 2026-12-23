package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 검토 회귀 — `SINGLE=VOICE` 와 `LONG` 이 같은 키에 함께 있을 때
 * 길게 누르기 타이머를 아예 걸지 않아 한 번 누르기(VOICE)가 지워지지 않는지 확인합니다.
 */
class KeyPressPolicyTest {

    @Test
    fun singleVoice_withLongBinding_doesNotScheduleLongPress() {
        // SINGLE=VOICE + LONG 공존: 420ms 길게 누르기 타이머를 걸지 않습니다.
        assertFalse(
            KeyPressPolicy.shouldScheduleLongPress(
                hasLongBinding = true,
                singleActionIsVoice = true
            )
        )
    }

    @Test
    fun singleVoice_withoutLongBinding_doesNotScheduleLongPress() {
        assertFalse(
            KeyPressPolicy.shouldScheduleLongPress(
                hasLongBinding = false,
                singleActionIsVoice = true
            )
        )
    }

    @Test
    fun nonVoiceSingle_withLongBinding_stillSchedulesLongPress() {
        // 다른 키(SINGLE 이 VOICE 가 아닌 키)는 기존 길게 누르기 동작을 그대로 유지합니다.
        assertTrue(
            KeyPressPolicy.shouldScheduleLongPress(
                hasLongBinding = true,
                singleActionIsVoice = false
            )
        )
    }

    @Test
    fun nonVoiceSingle_withoutLongBinding_doesNotScheduleLongPress() {
        assertFalse(
            KeyPressPolicy.shouldScheduleLongPress(
                hasLongBinding = false,
                singleActionIsVoice = false
            )
        )
    }

    @Test
    fun singleVoice_withLongBinding_upResolvesToSingleVoice() {
        // 타이머를 걸지 않았으므로 longPressFired 는 false 로 남고,
        // UP 에서 한 번 누르기(SINGLE → VOICE)가 실행됩니다.
        val scheduled = KeyPressPolicy.shouldScheduleLongPress(
            hasLongBinding = true,
            singleActionIsVoice = true
        )
        val longPressFired = false && scheduled
        val action = KeyPressPolicy.upAction(
            tapCount = 1,
            hasTripleBinding = false,
            waitForMultiTap = false,
            longPressFired = longPressFired
        )
        assertEquals(KeyPressPolicy.UpAction.SINGLE, action)
    }

    @Test
    fun nonVoiceSingle_withLongBinding_longPressStillConsumesUp() {
        // SINGLE 이 VOICE 가 아닌 키는 기존처럼 LONG 이 실행되면 UP 에서 한 번 누르기를 소비합니다.
        val action = KeyPressPolicy.upAction(
            tapCount = 1,
            hasTripleBinding = false,
            waitForMultiTap = false,
            longPressFired = true
        )
        assertEquals(KeyPressPolicy.UpAction.CONSUMED_BY_LONG, action)
    }

    @Test
    fun skipAtFire_onlyWhenSingleIsVoiceAndAlreadyListening() {
        assertTrue(KeyPressPolicy.shouldSkipLongPressAtFire(singleActionIsVoice = true, voiceListening = true))
        assertFalse(KeyPressPolicy.shouldSkipLongPressAtFire(singleActionIsVoice = true, voiceListening = false))
        assertFalse(KeyPressPolicy.shouldSkipLongPressAtFire(singleActionIsVoice = false, voiceListening = true))
        assertFalse(KeyPressPolicy.shouldSkipLongPressAtFire(singleActionIsVoice = false, voiceListening = false))
    }

    @Test
    fun upAction_doubleAndTripleRulesUnchanged() {
        // 두 번 누르기 매크로가 있는 키(세 번 없음): tapCount 2 → DOUBLE
        assertEquals(
            KeyPressPolicy.UpAction.DOUBLE,
            KeyPressPolicy.upAction(
                tapCount = 2,
                hasTripleBinding = false,
                waitForMultiTap = true,
                longPressFired = false
            )
        )
        // 두 번·세 번 매크로가 있는 키: 280ms 기다린 뒤 resolve
        assertEquals(
            KeyPressPolicy.UpAction.WAIT_RESOLVE,
            KeyPressPolicy.upAction(
                tapCount = 1,
                hasTripleBinding = true,
                waitForMultiTap = true,
                longPressFired = false
            )
        )
        // 여러 번 누르기 매크로가 없으면 기다리지 않고 SINGLE
        assertEquals(
            KeyPressPolicy.UpAction.SINGLE,
            KeyPressPolicy.upAction(
                tapCount = 1,
                hasTripleBinding = false,
                waitForMultiTap = false,
                longPressFired = false
            )
        )
    }
}
