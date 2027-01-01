package com.firetv.browser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedirectGuardTest {

    @Test
    fun extractRootDomain_handlesSubdomainsAndMultiPartTlds() {
        assertEquals("youtube.com", RedirectGuard.extractRootDomain("m.youtube.com"))
        assertEquals("example.com", RedirectGuard.extractRootDomain("play.cdn.example.com"))
        assertEquals("naver.co.kr", RedirectGuard.extractRootDomain("m.news.naver.co.kr"))
        assertEquals("bbc.co.uk", RedirectGuard.extractRootDomain("www.bbc.co.uk"))
        assertEquals("192.168.0.1", RedirectGuard.extractRootDomain("192.168.0.1"))
    }

    @Test
    fun immediatelyBlocksStripchatAndSuspiciousAdRedirects() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://stripchat.com/some-promo?aff_id=123",
            currentUrl = "https://missav123.com/ko/abc-123",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = false,
            isFullscreenVideo = false,
            hasUserGesture = true,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = false
        )
        assertTrue(res is NavigationDecision.Block)
    }

    @Test
    fun promptsConfirmationForUnknownCrossSiteJumpOnVideoOrRegularSite() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://unknown-promo-site.xyz/landing",
            currentUrl = "https://missav123.com/ko/abc-123",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = true,
            isFullscreenVideo = false,
            hasUserGesture = true,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = false
        )
        assertTrue(res is NavigationDecision.PromptConfirm)
        val prompt = res as NavigationDecision.PromptConfirm
        assertEquals("unknown-promo-site.xyz", prompt.targetHost)
        assertEquals("missav123.com", prompt.currentHost)
    }

    @Test
    fun immediatelyBlocksCrossSiteJumpWhenCurrentSiteIsLocked() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://unknown-promo-site.xyz/landing",
            currentUrl = "https://missav123.com/ko/abc-123",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = true,
            isCurrentPageVideo = false,
            isFullscreenVideo = false,
            hasUserGesture = true,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = false
        )
        assertTrue(res is NavigationDecision.Block)
    }

    @Test
    fun allowsSameSiteEpisodeNavigationOnVideoPage() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://m.missav123.com/ko/next-video",
            currentUrl = "https://missav123.com/ko/abc-123",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = true,
            isCurrentPageVideo = true,
            isFullscreenVideo = false,
            hasUserGesture = true,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = false
        )
        assertEquals(NavigationDecision.Allow, res)
    }

    @Test
    fun allowsExternalResultClickFromSearchEngine() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://news.example.com/article/1",
            currentUrl = "https://www.google.com/search?q=test",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = false,
            isFullscreenVideo = false,
            hasUserGesture = true,
            isServerRedirect = true,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = false
        )
        assertEquals(NavigationDecision.Allow, res)
    }

    @Test
    fun blocksNonHttpIntentAndMarketSchemes() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "intent://promo.app/#Intent;scheme=https;end",
            currentUrl = "https://video-site.com/watch/1",
            isRedirectGuardEnabled = false,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = false,
            isFullscreenVideo = false,
            hasUserGesture = true,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = false
        )
        assertTrue(res is NavigationDecision.Block)
    }

    @Test
    fun blocksScriptAutoRedirectWithoutUserGesture() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://other-ad-site.net/landing",
            currentUrl = "https://normal-blog.com/post/1",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = false,
            isFullscreenVideo = false,
            hasUserGesture = false,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = false
        )
        assertTrue(res is NavigationDecision.Block)
    }

    @Test
    fun blocksKnownAdDomainEvenDuringExplicitGracePeriodWhenCrossSite() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://popads.net/click",
            currentUrl = "https://video-site.com/watch/1",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = false,
            isFullscreenVideo = false,
            hasUserGesture = true,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = true,
            isBlockedByAdEngine = true
        )
        assertTrue(res is NavigationDecision.Block)
    }

    @Test
    fun allowsExplicitUserNavigationRedirectWithinGracePeriod() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://www.youtube.com/watch?v=abc",
            currentUrl = "https://youtu.be/abc",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = true,
            isFullscreenVideo = false,
            hasUserGesture = false,
            isServerRedirect = true,
            isWithinExplicitNavGracePeriod = true,
            isBlockedByAdEngine = false
        )
        assertEquals(NavigationDecision.Allow, res)
    }

    @Test
    fun isSameSite_checksRegistrableDomain() {
        assertTrue(RedirectGuard.isSameSite("https://a.site.co.kr/1", "https://b.site.co.kr/2"))
        assertFalse(RedirectGuard.isSameSite("https://site.co.kr/1", "https://other.co.kr/2"))
    }

    @Test
    fun buildProtectionJs_skipsCloudflareChallengeAndAllowsSameSiteOpen() {
        val js = RedirectGuard.buildProtectionJs(
            blockPopups = true,
            blockCrossSiteLinks = false,
            pageRootDomain = "yasyadong05.tv"
        )
        assertTrue(js.contains("challenges.cloudflare.com"))
        assertTrue(js.contains("/cdn-cgi/challenge-platform"))
        assertTrue(js.contains("window.location.assign(urlStr)"))
        assertTrue(js.contains("^javascript:"))
    }
}
