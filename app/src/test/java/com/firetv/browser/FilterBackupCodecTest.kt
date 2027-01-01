package com.firetv.browser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterBackupCodecTest {

    @Test
    fun encodeAndDecode_roundTripsAllFieldsIncludingBookmarksAccurately() {
        val original = FilterBackupData(
            version = 2,
            adBlockEnabled = true,
            redirectGuardEnabled = false,
            whitelistedSites = setOf("goodsite.com", "news.co.kr"),
            customBlockedDomains = setOf("ads.bad.com", "pop.evil.xyz"),
            redirectLockedSites = setOf("video-site.com"),
            selectorRules = mapOf(
                "video-site.com" to listOf(".ad-overlay", "#banner-top"),
                "*" to listOf(".global-popup")
            ),
            bookmarks = listOf(
                BookmarkItem("즐겨찾기 1", "https://example.com/watch"),
                BookmarkItem("Google", "https://www.google.com")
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
        assertEquals(2, summary.bookmarksCount)
    }

    @Test
    fun decode_normalizesDomainsAndDeduplicatesSelectorsAndBookmarks() {
        val raw = """
            {
              "version": 2,
              "customBlockedDomains": ["  WWW.Ads.Example.com ", "ads.example.com", ""],
              "redirectLockedSites": ["m.play.video.co.kr"],
              "selectorRules": {
                "WWW.Example.com": [".ad-1", ".ad-1", "  .ad-2  ", ""]
              },
              "bookmarks": [
                {"title": "  My Site ", "url": " https://mysite.example/ "},
                {"title": "Duplicate", "url": "https://mysite.example/"},
                {"title": "", "url": "https://notitle.example"},
                {"title": "Empty URL", "url": "  "}
              ]
            }
        """.trimIndent()

        val decoded = FilterBackupCodec.decode(raw).getOrThrow()
        assertEquals(setOf("ads.example.com"), decoded.customBlockedDomains)
        assertEquals(setOf("video.co.kr"), decoded.redirectLockedSites)
        assertEquals(listOf(".ad-1", ".ad-2"), decoded.selectorRules["example.com"])
        assertEquals(
            listOf(
                BookmarkItem("My Site", "https://mysite.example/"),
                BookmarkItem("https://notitle.example", "https://notitle.example")
            ),
            decoded.bookmarks
        )
    }

    @Test
    fun decode_v1BackupWithoutBookmarksKeepsBookmarksNull() {
        val v1Raw = """
            {
              "version": 1,
              "customBlockedDomains": ["ads.example.com"]
            }
        """.trimIndent()

        val decoded = FilterBackupCodec.decode(v1Raw).getOrThrow()
        assertNull(decoded.bookmarks)
        assertEquals(0, FilterBackupCodec.summarize(decoded).bookmarksCount)
    }

    @Test
    fun decode_acceptsBookmarksOnlyJson() {
        val raw = """
            {
              "bookmarks": [
                {"title": "Naver", "url": "https://www.naver.com"}
              ]
            }
        """.trimIndent()

        val decoded = FilterBackupCodec.decode(raw).getOrThrow()
        assertEquals(listOf(BookmarkItem("Naver", "https://www.naver.com")), decoded.bookmarks)
    }

    @Test
    fun merge_combinesRulesAndBookmarksAndPreservesExistingToggles() {
        val existing = FilterBackupData(
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            whitelistedSites = setOf("a.com"),
            customBlockedDomains = setOf("ad1.com"),
            redirectLockedSites = setOf("v1.com"),
            selectorRules = mapOf("v1.com" to listOf(".a", ".b")),
            bookmarks = listOf(
                BookmarkItem("Google", "https://www.google.com"),
                BookmarkItem("MySite1", "https://one.example")
            )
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
            ),
            bookmarks = listOf(
                BookmarkItem("Google Dup", "https://www.google.com"),
                BookmarkItem("MySite2", "https://two.example")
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
        assertEquals(
            listOf(
                BookmarkItem("Google", "https://www.google.com"),
                BookmarkItem("MySite1", "https://one.example"),
                BookmarkItem("MySite2", "https://two.example")
            ),
            merged.bookmarks
        )
    }

    @Test
    fun decode_rejectsEmptyAndUnrecognizedJson() {
        assertFalse(FilterBackupCodec.decode("   ").isSuccess)
        assertFalse(FilterBackupCodec.decode("not json").isSuccess)
        assertFalse(FilterBackupCodec.decode("{\"foo\":\"bar\"}").isSuccess)
    }
}
