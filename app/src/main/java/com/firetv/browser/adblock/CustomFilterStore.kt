package com.firetv.browser.adblock

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class FilterRuleEntry(
    val host: String,
    val selector: String
)

class CustomFilterStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("firetv_adblock_prefs", Context.MODE_PRIVATE)

    private val genericCosmeticSelectors = listOf(
        "ins.adsbygoogle",
        "[id^=\"div-gpt-ad\"]",
        "iframe[src*=\"doubleclick.net\"]",
        "iframe[src*=\"googlesyndication\"]",
        "iframe[src*=\"adfit.kakao.com\"]",
        "iframe[src*=\"mobon.net\"]",
        ".kakao_ad_area",
        "[data-ad-slot]"
    )

    fun isAdBlockEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setAdBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isDesktopMode(): Boolean = prefs.getBoolean(KEY_DESKTOP_MODE, true)

    fun setDesktopMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DESKTOP_MODE, enabled).apply()
    }

    fun isRedirectGuardEnabled(): Boolean = prefs.getBoolean(KEY_REDIRECT_GUARD, true)

    fun setRedirectGuardEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDIRECT_GUARD, enabled).apply()
    }

    fun getRedirectLockedSites(): Set<String> {
        val raw = prefs.getStringSet(KEY_REDIRECT_LOCKED_SITES, emptySet()) ?: emptySet()
        return raw.map { it.lowercase() }.toSet()
    }

    fun isSiteRedirectLocked(hostOrUrl: String?): Boolean {
        if (hostOrUrl.isNullOrBlank()) return false
        val host = if (hostOrUrl.contains("://")) RedirectGuard.extractHostPure(hostOrUrl) else hostOrUrl
        val root = RedirectGuard.extractRootDomain(host) ?: return false
        return getRedirectLockedSites().contains(root)
    }

    fun toggleRedirectLockedSite(host: String): Boolean {
        val root = RedirectGuard.extractRootDomain(host) ?: return false
        val current = getRedirectLockedSites().toMutableSet()
        val nowLocked = if (current.contains(root)) {
            current.remove(root)
            false
        } else {
            current.add(root)
            true
        }
        prefs.edit().putStringSet(KEY_REDIRECT_LOCKED_SITES, current).apply()
        return nowLocked
    }

    fun removeRedirectLockedSite(rootDomain: String) {
        val clean = rootDomain.trim().lowercase()
        val current = getRedirectLockedSites().toMutableSet()
        current.remove(clean)
        prefs.edit().putStringSet(KEY_REDIRECT_LOCKED_SITES, current).apply()
    }

    fun getWhitelistedSites(): Set<String> {
        val raw = prefs.getStringSet(KEY_WHITELIST, emptySet()) ?: emptySet()
        return raw.map { it.lowercase() }.toSet()
    }

    fun isSiteWhitelisted(host: String): Boolean {
        val clean = host.lowercase().removePrefix("www.")
        return getWhitelistedSites().contains(clean)
    }

    fun toggleWhitelistSite(host: String): Boolean {
        val clean = host.lowercase().removePrefix("www.")
        val current = getWhitelistedSites().toMutableSet()
        val nowWhitelisted = if (current.contains(clean)) {
            current.remove(clean)
            false
        } else {
            current.add(clean)
            true
        }
        prefs.edit().putStringSet(KEY_WHITELIST, current).apply()
        return nowWhitelisted
    }

    fun getCustomBlockedDomains(): Set<String> {
        val raw = prefs.getStringSet(KEY_CUSTOM_DOMAINS, emptySet()) ?: emptySet()
        return raw.map { it.lowercase() }.toSet()
    }

    fun addCustomBlockedDomain(domain: String) {
        val clean = domain.trim().lowercase().removePrefix("www.")
        if (clean.isEmpty()) return
        val current = getCustomBlockedDomains().toMutableSet()
        current.add(clean)
        prefs.edit().putStringSet(KEY_CUSTOM_DOMAINS, current).apply()
    }

    fun removeCustomBlockedDomain(domain: String) {
        val clean = domain.trim().lowercase().removePrefix("www.")
        val current = getCustomBlockedDomains().toMutableSet()
        current.remove(clean)
        prefs.edit().putStringSet(KEY_CUSTOM_DOMAINS, current).apply()
    }

    fun addSelectorRule(host: String, selector: String) {
        val cleanHost = host.trim().lowercase().removePrefix("www.")
        val cleanSelector = selector.trim()
        if (cleanHost.isEmpty() || cleanSelector.isEmpty()) return

        val map = loadSelectorMap()
        val list = map.getOrPut(cleanHost) { mutableListOf() }
        if (!list.contains(cleanSelector)) {
            list.add(cleanSelector)
            saveSelectorMap(map)
        }
    }

    fun removeSelectorRule(host: String, selector: String) {
        val cleanHost = host.trim().lowercase().removePrefix("www.")
        val map = loadSelectorMap()
        val list = map[cleanHost] ?: return
        list.remove(selector)
        if (list.isEmpty()) {
            map.remove(cleanHost)
        }
        saveSelectorMap(map)
    }

    fun clearAllRulesForHost(host: String) {
        val cleanHost = host.trim().lowercase().removePrefix("www.")
        val map = loadSelectorMap()
        map.remove(cleanHost)
        saveSelectorMap(map)
    }

    fun getSelectorsForHost(host: String?): List<String> {
        if (host.isNullOrBlank()) return emptyList()
        val clean = host.lowercase().removePrefix("www.")
        return loadSelectorMap()[clean].orEmpty()
    }

    fun getAllSelectorRules(): List<FilterRuleEntry> {
        val map = loadSelectorMap()
        val result = mutableListOf<FilterRuleEntry>()
        map.forEach { (host, selectors) ->
            selectors.forEach { sel ->
                result.add(FilterRuleEntry(host, sel))
            }
        }
        return result
    }

    fun exportBackupData(bookmarks: List<BookmarkItem>? = null): FilterBackupData {
        return FilterBackupData(
            version = FilterBackupData.CURRENT_VERSION,
            adBlockEnabled = isAdBlockEnabled(),
            redirectGuardEnabled = isRedirectGuardEnabled(),
            whitelistedSites = getWhitelistedSites(),
            customBlockedDomains = getCustomBlockedDomains(),
            redirectLockedSites = getRedirectLockedSites(),
            selectorRules = loadSelectorMap().mapValues { it.value.toList() },
            bookmarks = bookmarks
        )
    }

    fun exportToJson(bookmarks: List<BookmarkItem>? = null): String {
        return FilterBackupCodec.encode(exportBackupData(bookmarks))
    }

    fun importFromJson(
        rawJson: String,
        replaceExisting: Boolean,
        existingBookmarks: List<BookmarkItem>? = null,
        onBookmarksApplied: ((List<BookmarkItem>) -> Unit)? = null
    ): Result<FilterImportSummary> {
        val decoded = FilterBackupCodec.decode(rawJson).getOrElse { return Result.failure(it) }
        val finalData = if (replaceExisting) {
            decoded
        } else {
            FilterBackupCodec.merge(exportBackupData(existingBookmarks), decoded)
        }
        prefs.edit()
            .putBoolean(KEY_ENABLED, finalData.adBlockEnabled)
            .putBoolean(KEY_REDIRECT_GUARD, finalData.redirectGuardEnabled)
            .putStringSet(KEY_WHITELIST, finalData.whitelistedSites)
            .putStringSet(KEY_CUSTOM_DOMAINS, finalData.customBlockedDomains)
            .putStringSet(KEY_REDIRECT_LOCKED_SITES, finalData.redirectLockedSites)
            .apply()
        saveSelectorMap(finalData.selectorRules)
        if (decoded.bookmarks != null && finalData.bookmarks != null) {
            onBookmarksApplied?.invoke(finalData.bookmarks)
        }
        return Result.success(FilterBackupCodec.summarize(decoded))
    }

    fun buildCosmeticInjectionJs(pageUrl: String?): String {
        if (!isAdBlockEnabled()) {
            return removeCosmeticStyleJs()
        }
        val host = AdBlockEngine.extractHost(pageUrl)
        if (host != null && isSiteWhitelisted(host)) {
            return removeCosmeticStyleJs()
        }

        val combined = mutableListOf<String>()
        combined.addAll(genericCosmeticSelectors)
        combined.addAll(getSelectorsForHost(host))
        combined.addAll(getSelectorsForHost("*"))

        if (combined.isEmpty()) return ""

        val cssText = combined.distinct().joinToString("\n") { selector ->
            "$selector { display: none !important; visibility: hidden !important; opacity: 0 !important; pointer-events: none !important; }"
        }
        val escapedCss = JSONObject.quote(cssText)

        return """
            (function() {
                if (location.pathname.indexOf('/cdn-cgi/challenge-platform') !== -1 ||
                    document.getElementById('challenge-form') ||
                    document.querySelector('iframe[src*="challenges.cloudflare.com"], .cf-turnstile')) {
                    return;
                }
                var css = $escapedCss;
                function applyStyle() {
                    var head = document.head || document.documentElement;
                    if (!head) return;
                    var existing = document.getElementById('__firetv_adblock_style');
                    if (!existing) {
                        existing = document.createElement('style');
                        existing.id = '__firetv_adblock_style';
                        head.appendChild(existing);
                    }
                    if (existing.textContent !== css) {
                        existing.textContent = css;
                    }
                }
                applyStyle();
                if (!window.__firetvAdblockObserver && document.documentElement) {
                    window.__firetvAdblockObserver = new MutationObserver(function() {
                        if (!document.getElementById('__firetv_adblock_style')) {
                            applyStyle();
                        }
                    });
                    window.__firetvAdblockObserver.observe(document.documentElement, { childList: true, subtree: true });
                }
            })();
        """.trimIndent()
    }

    private fun removeCosmeticStyleJs(): String {
        return """
            (function() {
                var el = document.getElementById('__firetv_adblock_style');
                if (el && el.parentNode) el.parentNode.removeChild(el);
            })();
        """.trimIndent()
    }

    private fun loadSelectorMap(): MutableMap<String, MutableList<String>> {
        val raw = prefs.getString(KEY_SELECTORS_JSON, "{}") ?: "{}"
        val map = mutableMapOf<String, MutableList<String>>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val host = keys.next()
                val arr = obj.optJSONArray(host) ?: continue
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val sel = arr.optString(i).trim()
                    if (sel.isNotEmpty()) list.add(sel)
                }
                if (list.isNotEmpty()) map[host] = list
            }
        } catch (_: Exception) {
            // ignore corrupted prefs
        }
        return map
    }

    private fun saveSelectorMap(map: Map<String, List<String>>) {
        val obj = JSONObject()
        map.forEach { (host, list) ->
            val arr = JSONArray()
            list.forEach { arr.put(it) }
            obj.put(host, arr)
        }
        prefs.edit().putString(KEY_SELECTORS_JSON, obj.toString()).apply()
    }

    companion object {
        private const val KEY_ENABLED = "adblock_enabled"
        private const val KEY_DESKTOP_MODE = "desktop_mode"
        private const val KEY_REDIRECT_GUARD = "redirect_guard_enabled"
        private const val KEY_REDIRECT_LOCKED_SITES = "redirect_locked_sites"
        private const val KEY_WHITELIST = "whitelisted_sites"
        private const val KEY_CUSTOM_DOMAINS = "custom_blocked_domains"
        private const val KEY_SELECTORS_JSON = "custom_selectors_json"
    }
}
