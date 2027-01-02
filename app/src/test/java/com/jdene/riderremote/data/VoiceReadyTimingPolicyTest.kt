package com.jdene.riderremote.data

import org.junit.Assert.*
import org.junit.Test

class VoiceReadyTimingPolicyTest {

    @Test
    fun testVoiceReadyTiming() {
        assertNotNull(VoiceAlwaysPolicy.RESTART_DELAY_MS)
    }
}