package com.jdene.riderremote.data

import org.junit.Assert.*
import org.junit.Test

class ConsentPolicyTest {

    @Test
    fun testConsentPolicyLogic() {
        val state = ConsentPolicy.onConsentInfoUpdated(
            canRequestAds = true,
            requirement = PrivacyOptionsRequirement.REQUIRED
        )
        assertTrue(state.canRequestAds)
        assertTrue(state.privacyOptionsRequired)
        assertTrue(state.gatheringFinished)
    }
}