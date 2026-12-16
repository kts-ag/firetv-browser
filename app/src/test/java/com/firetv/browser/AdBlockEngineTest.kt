package com.firetv.browser.adblock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockEngineTest {

    @Test
    fun isHostMatched_matchesExactAndSubdomains() {
        val blocked = setOf("doubleclick.net", "adfit.kakao.com")

        assertTrue(AdBlockEngine.isHostMatched("doubleclick.net", blocked))
        assertTrue(AdBlockEngine.isHostMatched("pubads.g.doubleclick.net", blocked))
        assertTrue(AdBlockEngine.isHostMatched("t1.adfit.kakao.com", blocked))

        assertFalse(AdBlockEngine.isHostMatched("kakao.com", blocked))
        assertFalse(AdBlockEngine.isHostMatched("notdoubleclick.net", blocked))
    }
}
