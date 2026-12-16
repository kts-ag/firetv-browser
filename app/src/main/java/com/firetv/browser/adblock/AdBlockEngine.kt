package com.firetv.browser.adblock

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class AdBlockEngine(
    private val filterStore: CustomFilterStore
) {
    private val builtInHosts = ConcurrentHashMap.newKeySet<String>()
    private val pageBlockedCount = AtomicInteger(0)
    private val totalBlockedCount = AtomicInteger(0)

    private val adPathKeywords = listOf(
        "/pagead/",
        "/doubleclick/",
        "/adserver/",
        "/adservice/",
        "/popunder",
        "banner_ad",
        "ad_banner",
        "sponsor_ad"
    )

    fun loadBuiltInHosts(context: Context) {
        if (builtInHosts.isNotEmpty()) return
        context.assets.open("adblock_hosts.txt").bufferedReader().useLines { lines ->
            lines.forEach { raw ->
                val clean = raw.trim().lowercase()
                if (clean.isNotEmpty() && !clean.startsWith("#")) {
                    builtInHosts.add(clean)
                }
            }
        }
    }

    fun loadHostsFromLines(lines: Sequence<String>) {
        lines.forEach { raw ->
            val clean = raw.trim().lowercase()
            if (clean.isNotEmpty() && !clean.startsWith("#")) {
                builtInHosts.add(clean)
            }
        }
    }

    fun resetPageCount() {
        pageBlockedCount.set(0)
    }

    fun getPageBlockedCount(): Int = pageBlockedCount.get()

    fun getTotalBlockedCount(): Int = totalBlockedCount.get()

    fun shouldBlock(requestUrl: String, pageUrl: String?): Boolean {
        if (!filterStore.isAdBlockEnabled()) return false

        val pageHost = extractHost(pageUrl)
        if (pageHost != null && filterStore.isSiteWhitelisted(pageHost)) {
            return false
        }

        val reqHost = extractHost(requestUrl) ?: return false

        // Do not block the main document host itself if user navigated directly to it,
        // unless it is explicitly in custom blocked domains? Allow direct main-page visits
        // so user can still open sites if needed; block subresources & ad hosts.
        if (isHostMatched(reqHost, builtInHosts) ||
            isHostMatched(reqHost, filterStore.getCustomBlockedDomains())
        ) {
            return true
        }

        // Block third-party requests containing obvious ad server paths
        if (pageHost != null && !isSameSite(reqHost, pageHost)) {
            val lowerUrl = requestUrl.lowercase()
            if (adPathKeywords.any { lowerUrl.contains(it) }) {
                return true
            }
        }

        return false
    }

    fun recordBlocked() {
        pageBlockedCount.incrementAndGet()
        totalBlockedCount.incrementAndGet()
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    companion object {
        fun extractHost(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return try {
                Uri.parse(url).host?.lowercase()?.removePrefix("www.")
            } catch (_: Exception) {
                null
            }
        }

        fun isHostMatched(host: String, domainSet: Set<String>): Boolean {
            if (domainSet.isEmpty()) return false
            var current: String? = host.lowercase()
            while (current != null && current.isNotEmpty()) {
                if (domainSet.contains(current)) return true
                val dotIdx = current.indexOf('.')
                current = if (dotIdx >= 0 && dotIdx + 1 < current.length) {
                    current.substring(dotIdx + 1)
                } else {
                    null
                }
            }
            return false
        }

        private fun isSameSite(hostA: String, hostB: String): Boolean {
            return hostA == hostB ||
                hostA.endsWith(".$hostB") ||
                hostB.endsWith(".$hostA")
        }
    }
}
