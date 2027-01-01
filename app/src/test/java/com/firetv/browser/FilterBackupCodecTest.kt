package com.firetv.browser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterBackupCodecTest {

    @Test
    fun encodeAndDecode_roundTripsAllFieldsAccurately() {
        val original = FilterBackupData(
            version = 1,
            adBlockEnabled = true,
            redirectGuardEnabled = false,
            whitelistedSites = setOf("goodsite.com", "news.co.kr"),
            customBlockedDomains = setOf("ads.bad.com", "pop.evil.xyz"),
            redirectLockedSites = setOf("video-site.com"),
            selectorRules = mapOf(
                "video-site.com" to listOf(".ad-overlay", "#banner-top"),
                "*" to listOf(".global-popup")
            )
        )

        val json = FilterBackupCodec.encode(original)
        val decoded = FilterBackupCodec.decode(json).getOrThrow()

        assertEquals(original, decoded)
        val summary = FilterBackupCodec.summarize(decoded)
        assertEquals(2, summary.blockedDomainsCount)
        assertEquals(3, summary.selectorRulesCount)
        assertEquals(2, summary.whitelistedSitesCount)
        assertEquals(1, summary.lockedSitesCount)
    }

    @Test
    fun decode_normalizesDomainsAndDeduplicatesSelectors() {
        val raw = """
            {
              "version": 1,
              "customBlockedDomains": ["  WWW.Ads.Example.com ", "ads.example.com", ""],
              "redirectLockedSites": ["m.play.video.co.kr"],
              "selectorRules": {
                "WWW.Example.com": [".ad-1", ".ad-1", "  .ad-2  ", ""]
              }
            }
        """.trimIndent()

        val decoded = FilterBackupCodec.decode(raw).getOrThrow()
        assertEquals(setOf("ads.example.com"), decoded.customBlockedDomains)
        assertEquals(setOf("video.co.kr"), decoded.redirectLockedSites)
        assertEquals(listOf(".ad-1", ".ad-2"), decoded.selectorRules["example.com"])
    }

    @Test
    fun merge_combinesRulesAndPreservesExistingToggles() {
        val existing = FilterBackupData(
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            whitelistedSites = setOf("a.com"),
            customBlockedDomains = setOf("ad1.com"),
            redirectLockedSites = setOf("v1.com"),
            selectorRules = mapOf("v1.com" to listOf(".a", ".b"))
        )
        val incoming = FilterBackupData(
            adBlockEnabled = false,
            redirectGuardEnabled = false,
            whitelistedSites = setOf("b.com"),
            customBlockedDomains = setOf("ad1.com", "ad2.com"),
            redirectLockedSites = setOf("v2.com"),
            selectorRules = mapOf(
                "v1.com" to listOf(".b", ".c"),
                "v2.com" to listOf("#pop")
            )
        )

        val merged = FilterBackupCodec.merge(existing, incoming)
        assertTrue(merged.adBlockEnabled)
        assertTrue(merged.redirectGuardEnabled)
        assertEquals(setOf("a.com", "b.com"), merged.whitelistedSites)
        assertEquals(setOf("ad1.com", "ad2.com"), merged.customBlockedDomains)
        assertEquals(setOf("v1.com", "v2.com"), merged.redirectLockedSites)
        assertEquals(listOf(".a", ".b", ".c"), merged.selectorRules["v1.com"])
        assertEquals(listOf("#pop"), merged.selectorRules["v2.com"])
    }

    @Test
    fun decode_rejectsEmptyAndUnrecognizedJson() {
        assertFalse(FilterBackupCodec.decode("   ").isSuccess)
        assertFalse(FilterBackupCodec.decode("not json").isSuccess)
        assertFalse(FilterBackupCodec.decode("{\"foo\":\"bar\"}").isSuccess)
    }
}
