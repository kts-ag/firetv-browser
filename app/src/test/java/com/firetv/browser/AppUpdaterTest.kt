package com.firetv.browser.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun parseVersionJson_extractsAllFields() {
        val raw = """
            {
              "versionCode": 6,
              "versionName": "1.3.1",
              "commit": "a1b2c3d",
              "apkUrl": "https://github.com/kts-ag/firetv-browser/releases/download/latest/firetv-browser.apk",
              "releaseUrl": "https://github.com/kts-ag/firetv-browser/releases/tag/latest",
              "notes": "Add in-app updater"
            }
        """.trimIndent()

        val info = AppUpdater.parseVersionJson(raw).getOrThrow()
        assertEquals(6, info.versionCode)
        assertEquals("1.3.1", info.versionName)
        assertEquals("a1b2c3d", info.commit)
        assertEquals("Add in-app updater", info.notes)
        assertTrue(AppUpdater.isNewerVersion(5, "1.3.0", info))
        assertFalse(AppUpdater.isNewerVersion(6, "1.3.1", info))
    }

    @Test
    fun parseGitHubReleaseApiJson_selectsApiAssetUrlWhenTokenEnabled() {
        val raw = """
            {
              "name": "FireTV Browser v1.4.0 (deadbee)",
              "html_url": "https://github.com/kts-ag/firetv-browser/releases/tag/latest",
              "body": "Latest build",
              "assets": [
                {
                  "name": "firetv-browser.apk",
                  "url": "https://api.github.com/repos/kts-ag/firetv-browser/releases/assets/123",
                  "browser_download_url": "https://github.com/kts-ag/firetv-browser/releases/download/latest/firetv-browser.apk"
                },
                {
                  "name": "version.json",
                  "url": "https://api.github.com/repos/kts-ag/firetv-browser/releases/assets/456",
                  "browser_download_url": "https://github.com/kts-ag/firetv-browser/releases/download/latest/version.json"
                }
              ]
            }
        """.trimIndent()

        val privateInfo = AppUpdater.parseGitHubReleaseApiJson(raw, useTokenDownload = true).getOrThrow()
        assertEquals("1.4.0", privateInfo.versionName)
        assertEquals("deadbee", privateInfo.commit)
        assertEquals("https://api.github.com/repos/kts-ag/firetv-browser/releases/assets/123", privateInfo.apkUrl)
        assertTrue(privateInfo.useApiAssetDownload)
        assertTrue(AppUpdater.isNewerVersion(5, "1.3.0", privateInfo))

        val publicInfo = AppUpdater.parseGitHubReleaseApiJson(raw, useTokenDownload = false).getOrThrow()
        assertFalse(publicInfo.useApiAssetDownload)
        assertTrue(publicInfo.apkUrl.endsWith("/firetv-browser.apk"))

        assertEquals(
            "https://api.github.com/repos/kts-ag/firetv-browser/releases/assets/456",
            AppUpdater.extractAssetApiUrl(raw, "version.json")
        )
    }

    @Test
    fun compareSemver_ordersVersionsProperly() {
        assertTrue(AppUpdater.compareSemver("1.3.1", "1.3.0") > 0)
        assertTrue(AppUpdater.compareSemver("2.0.0", "1.9.9") > 0)
        assertEquals(0, AppUpdater.compareSemver("v1.3.0", "1.3.0"))
        assertTrue(AppUpdater.compareSemver("1.2.9", "1.3.0") < 0)
    }
}
