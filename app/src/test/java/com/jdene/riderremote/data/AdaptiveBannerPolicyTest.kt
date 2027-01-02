package com.jdene.riderremote.data

import org.junit.Assert.*
import org.junit.Test

class AdaptiveBannerPolicyTest {

    @Test
    fun testFallbackWidthDp() {
        assertEquals(360, AdaptiveBannerPolicy.fallbackWidthDp(360, 1080, 3.0f))
        assertEquals(320, AdaptiveBannerPolicy.fallbackWidthDp(0, 800, 3.0f))
        assertEquals(320, AdaptiveBannerPolicy.fallbackWidthDp(0, 0, 0f))
    }

    @Test
    fun testWidthDp() {
        assertEquals(400, AdaptiveBannerPolicy.widthDp(400, 360))
        assertEquals(320, AdaptiveBannerPolicy.widthDp(200, 360))
        assertEquals(360, AdaptiveBannerPolicy.widthDp(0, 360))
    }

    @Test
    fun testHeightDp() {
        assertEquals(0, AdaptiveBannerPolicy.heightDp(50, true))
        assertEquals(50, AdaptiveBannerPolicy.heightDp(50, false))
        assertEquals(50, AdaptiveBannerPolicy.heightDp(0, false))
    }
}