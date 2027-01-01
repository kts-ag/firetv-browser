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
    fun blocksAdPopunderAndCrossSiteRedirectsOnVideoPage() {
        val res = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = "https://spam-casino.xyz/offer?id=123",
            currentUrl = "https://video-site.com/watch/ep1",
            isRedirectGuardEnabled = true,
            isCurrentSiteLocked = false,
            isCurrentPageVideo = true,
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
            targetUrl = "https://m.video-site.com/watch/ep2",
            currentUrl = "https://www.video-site.com/watch/ep1",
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
    fun blocksKnownAdDomainEvenDuringExplicitGracePeriod() {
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
}
