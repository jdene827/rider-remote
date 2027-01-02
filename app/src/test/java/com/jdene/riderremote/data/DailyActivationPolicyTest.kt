package com.jdene.riderremote.data

import org.junit.Assert.*
import org.junit.Test

class DailyActivationPolicyTest {

    @Test
    fun testNotRecorded() {
        val now = 1000000L
        assertFalse(DailyActivationPolicy.isActive(0L, now))
        assertEquals(0L, DailyActivationPolicy.remainingMillis(0L, now))
    }

    @Test
    fun testJustOpened() {
        val now = 5000000L
        assertTrue(DailyActivationPolicy.isActive(now, now))
        assertEquals(DailyActivationPolicy.ACTIVATION_DURATION_MS, DailyActivationPolicy.remainingMillis(now, now))
    }

    @Test
    fun testAlmostExpired() {
        val opened = 1000000L
        val almost24h = opened + DailyActivationPolicy.ACTIVATION_DURATION_MS - 1000L
        assertTrue(DailyActivationPolicy.isActive(opened, almost24h))
        assertTrue(DailyActivationPolicy.remainingMillis(opened, almost24h) > 0L)
    }

    @Test
    fun testExactly24Hours() {
        val opened = 1000000L
        val exactly24h = opened + DailyActivationPolicy.ACTIVATION_DURATION_MS
        assertFalse(DailyActivationPolicy.isActive(opened, exactly24h))
        assertEquals(0L, DailyActivationPolicy.remainingMillis(opened, exactly24h))
    }

    @Test
    fun testExpired25Hours() {
        val opened = 1000000L
        val expired = opened + DailyActivationPolicy.ACTIVATION_DURATION_MS + 3600000L
        assertFalse(DailyActivationPolicy.isActive(opened, expired))
        assertEquals(0L, DailyActivationPolicy.remainingMillis(opened, expired))
    }

    @Test
    fun testClockReversed() {
        val opened = 5000000L
        val past = 4000000L
        assertFalse(DailyActivationPolicy.isActive(opened, past))
        assertEquals(0L, DailyActivationPolicy.remainingMillis(opened, past))
    }
}