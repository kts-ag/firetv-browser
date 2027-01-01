package com.firetv.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAgentHelperTest {

    @Test
    fun buildMobileUserAgent_stripsWvAndVersionMarkersWhileKeepingChromeVersion() {
        val defaultUa =
            "Mozilla/5.0 (Linux; Android 9; AFTMM Build/PS7664; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0.6099.230 Mobile Safari/537.36"
        val mobileUa = UserAgentHelper.buildMobileUserAgent(defaultUa)

        assertFalse(mobileUa.contains("; wv"))
        assertFalse(mobileUa.contains("Version/4.0"))
        assertTrue(mobileUa.contains("Chrome/120.0.6099.230"))
        assertTrue(mobileUa.contains("Linux; Android 9; AFTMM Build/PS7664)"))
        assertEquals(
            "Mozilla/5.0 (Linux; Android 9; AFTMM Build/PS7664) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.6099.230 Mobile Safari/537.36",
            mobileUa
        )
    }

    @Test
    fun buildDesktopUserAgent_replacesAndroidClauseAndRemovesMobileWhileKeepingChromeVersion() {
        val defaultUa =
            "Mozilla/5.0 (Linux; Android 11; AFTKA Build/RS8123; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.200 Mobile Safari/537.36"
        val desktopUa = UserAgentHelper.buildDesktopUserAgent(defaultUa)

        assertFalse(desktopUa.contains("; wv"))
        assertFalse(desktopUa.contains("Version/4.0"))
        assertFalse(desktopUa.contains("Android"))
        assertFalse(desktopUa.contains("Mobile"))
        assertTrue(desktopUa.contains("(X11; Linux x86_64)"))
        assertTrue(desktopUa.contains("Chrome/131.0.6778.200"))
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Safari/537.36",
            desktopUa
        )
    }

    @Test
    fun handlesNullOrBlankDefaultUserAgentWithSafeFallbacks() {
        val mobile = UserAgentHelper.buildMobileUserAgent(null)
        val desktop = UserAgentHelper.buildDesktopUserAgent("   ")

        assertTrue(mobile.contains("Chrome/"))
        assertTrue(desktop.contains("X11; Linux x86_64"))
        assertTrue(desktop.contains("Chrome/"))
    }
}
