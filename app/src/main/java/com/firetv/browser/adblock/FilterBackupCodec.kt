package com.firetv.browser.adblock

import org.json.JSONArray
import org.json.JSONObject

data class FilterBackupData(
    val version: Int = CURRENT_VERSION,
    val adBlockEnabled: Boolean = true,
    val redirectGuardEnabled: Boolean = true,
    val whitelistedSites: Set<String> = emptySet(),
    val customBlockedDomains: Set<String> = emptySet(),
    val redirectLockedSites: Set<String> = emptySet(),
    val selectorRules: Map<String, List<String>> = emptyMap(),
    val bookmarks: List<BookmarkItem>? = null
) {
    companion object {
        const val CURRENT_VERSION = 2
    }
}

data class FilterImportSummary(
    val blockedDomainsCount: Int,
    val selectorRulesCount: Int,
    val whitelistedSitesCount: Int,
    val lockedSitesCount: Int,
    val bookmarksCount: Int = 0
)

/**
 * Pure JSON codec & merge utility for exporting and importing
 * ad-block settings, custom user filter rules, and bookmarked sites.
 */
object FilterBackupCodec {

    private const val KEY_VERSION = "version"
    private const val KEY_ADBLOCK_ENABLED = "adBlockEnabled"
    private const val KEY_REDIRECT_GUARD_ENABLED = "redirectGuardEnabled"
    private const val KEY_WHITELISTED_SITES = "whitelistedSites"
    private const val KEY_CUSTOM_BLOCKED_DOMAINS = "customBlockedDomains"
    private const val KEY_REDIRECT_LOCKED_SITES = "redirectLockedSites"
    private const val KEY_SELECTOR_RULES = "selectorRules"
    private const val KEY_BOOKMARKS = "bookmarks"

    fun encode(data: FilterBackupData): String {
        val root = JSONObject()
        root.put(KEY_VERSION, data.version)
        root.put(KEY_ADBLOCK_ENABLED, data.adBlockEnabled)
        root.put(KEY_REDIRECT_GUARD_ENABLED, data.redirectGuardEnabled)
        root.put(KEY_WHITELISTED_SITES, JSONArray(data.whitelistedSites.sorted()))
        root.put(KEY_CUSTOM_BLOCKED_DOMAINS, JSONArray(data.customBlockedDomains.sorted()))
        root.put(KEY_REDIRECT_LOCKED_SITES, JSONArray(data.redirectLockedSites.sorted()))

        val selectorsObj = JSONObject()
        data.selectorRules.keys.sorted().forEach { host ->
            val rules = data.selectorRules[host].orEmpty().distinct()
            if (rules.isNotEmpty()) {
                selectorsObj.put(host, JSONArray(rules))
            }
        }
        root.put(KEY_SELECTOR_RULES, selectorsObj)

        data.bookmarks?.let { list ->
            val bookmarksArr = JSONArray()
            normalizeBookmarks(list).forEach { item ->
                val obj = JSONObject()
                obj.put("title", item.title)
                obj.put("url", item.url)
                bookmarksArr.put(obj)
            }
            root.put(KEY_BOOKMARKS, bookmarksArr)
        }

        return root.toString(2)
    }

    fun decode(rawJson: String): Result<FilterBackupData> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("불러올 백업 JSON 내용이 비어 있습니다."))
        }
        return runCatching {
            val obj = JSONObject(trimmed)
            val hasRecognizedKey = obj.has(KEY_VERSION) ||
                obj.has(KEY_ADBLOCK_ENABLED) ||
                obj.has(KEY_REDIRECT_GUARD_ENABLED) ||
                obj.has(KEY_WHITELISTED_SITES) ||
                obj.has(KEY_CUSTOM_BLOCKED_DOMAINS) ||
                obj.has(KEY_REDIRECT_LOCKED_SITES) ||
                obj.has(KEY_SELECTOR_RULES) ||
                obj.has(KEY_BOOKMARKS)
            if (!hasRecognizedKey) {
                throw IllegalArgumentException("FireTV Browser 백업 형식의 JSON이 아닙니다.")
            }

            val version = obj.optInt(KEY_VERSION, FilterBackupData.CURRENT_VERSION)
            val adBlockEnabled = obj.optBoolean(KEY_ADBLOCK_ENABLED, true)
            val redirectGuardEnabled = obj.optBoolean(KEY_REDIRECT_GUARD_ENABLED, true)

            val whitelisted = parseDomainSet(obj.optJSONArray(KEY_WHITELISTED_SITES))
            val customDomains = parseDomainSet(obj.optJSONArray(KEY_CUSTOM_BLOCKED_DOMAINS))
            val lockedSites = parseDomainSet(obj.optJSONArray(KEY_REDIRECT_LOCKED_SITES))
                .mapNotNull { RedirectGuard.extractRootDomain(it) }
                .toSet()

            val selectorMap = mutableMapOf<String, List<String>>()
            val selObj = obj.optJSONObject(KEY_SELECTOR_RULES)
            if (selObj != null) {
                val keys = selObj.keys()
                while (keys.hasNext()) {
                    val rawHost = keys.next()
                    val cleanHost = normalizeHostKey(rawHost)
                    if (cleanHost.isEmpty()) continue
                    val arr = selObj.optJSONArray(rawHost) ?: continue
                    val list = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val sel = arr.optString(i).trim()
                        if (sel.isNotEmpty() && !list.contains(sel)) {
                            list.add(sel)
                        }
                    }
                    if (list.isNotEmpty()) {
                        selectorMap[cleanHost] = list
                    }
                }
            }

            val bookmarks = if (obj.has(KEY_BOOKMARKS)) {
                parseBookmarks(obj.optJSONArray(KEY_BOOKMARKS))
            } else {
                null
            }

            FilterBackupData(
                version = version,
                adBlockEnabled = adBlockEnabled,
                redirectGuardEnabled = redirectGuardEnabled,
                whitelistedSites = whitelisted,
                customBlockedDomains = customDomains,
                redirectLockedSites = lockedSites,
                selectorRules = selectorMap,
                bookmarks = bookmarks
            )
        }
    }

    /**
     * Merges incoming rules and bookmarks into existing data without losing existing items.
     */
    fun merge(existing: FilterBackupData, incoming: FilterBackupData): FilterBackupData {
        val mergedSelectors = mutableMapOf<String, MutableList<String>>()
        existing.selectorRules.forEach { (host, rules) ->
            mergedSelectors.getOrPut(host) { mutableListOf() }.addAll(rules)
        }
        incoming.selectorRules.forEach { (host, rules) ->
            val list = mergedSelectors.getOrPut(host) { mutableListOf() }
            rules.forEach { rule ->
                if (!list.contains(rule)) list.add(rule)
            }
        }
        val mergedBookmarks = when {
            incoming.bookmarks == null -> existing.bookmarks
            existing.bookmarks == null -> normalizeBookmarks(incoming.bookmarks)
            else -> normalizeBookmarks(existing.bookmarks + incoming.bookmarks)
        }
        return FilterBackupData(
            version = FilterBackupData.CURRENT_VERSION,
            adBlockEnabled = existing.adBlockEnabled,
            redirectGuardEnabled = existing.redirectGuardEnabled,
            whitelistedSites = existing.whitelistedSites + incoming.whitelistedSites,
            customBlockedDomains = existing.customBlockedDomains + incoming.customBlockedDomains,
            redirectLockedSites = existing.redirectLockedSites + incoming.redirectLockedSites,
            selectorRules = mergedSelectors.mapValues { it.value.toList() },
            bookmarks = mergedBookmarks
        )
    }

    fun summarize(data: FilterBackupData): FilterImportSummary {
        val selectorCount = data.selectorRules.values.sumOf { it.size }
        return FilterImportSummary(
            blockedDomainsCount = data.customBlockedDomains.size,
            selectorRulesCount = selectorCount,
            whitelistedSitesCount = data.whitelistedSites.size,
            lockedSitesCount = data.redirectLockedSites.size,
            bookmarksCount = data.bookmarks?.size ?: 0
        )
    }

    private fun parseBookmarks(arr: JSONArray?): List<BookmarkItem> {
        if (arr == null) return emptyList()
        val parsed = mutableListOf<BookmarkItem>()
        for (i in 0 until arr.length()) {
            val itemObj = arr.optJSONObject(i) ?: continue
            val url = itemObj.optString("url").trim()
            if (url.isEmpty()) continue
            val title = itemObj.optString("title").trim().ifEmpty { url }
            parsed.add(BookmarkItem(title = title, url = url))
        }
        return normalizeBookmarks(parsed)
    }

    private fun normalizeBookmarks(items: List<BookmarkItem>): List<BookmarkItem> {
        val seenUrls = LinkedHashSet<String>()
        val out = mutableListOf<BookmarkItem>()
        items.forEach { item ->
            val url = item.url.trim()
            if (url.isNotEmpty() && seenUrls.add(url)) {
                val title = item.title.trim().ifEmpty { url }
                out.add(BookmarkItem(title = title, url = url))
            }
        }
        return out
    }

    private fun parseDomainSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        val out = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val clean = normalizeHostKey(arr.optString(i))
            if (clean.isNotEmpty()) out.add(clean)
        }
        return out
    }

    private fun normalizeHostKey(raw: String?): String {
        val trimmed = raw?.trim()?.lowercase() ?: return ""
        if (trimmed == "*") return "*"
        return trimmed.removePrefix("www.")
    }
}
