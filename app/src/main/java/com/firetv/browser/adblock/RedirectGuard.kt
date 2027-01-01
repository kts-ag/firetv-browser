package com.firetv.browser.adblock

import java.net.URI

sealed class NavigationDecision {
    data object Allow : NavigationDecision()
    data class Block(val reason: String, val targetHost: String?) : NavigationDecision()
    data class PromptConfirm(
        val reason: String,
        val targetUrl: String,
        val targetHost: String?,
        val currentHost: String?
    ) : NavigationDecision()
}

/**
 * Multi-layer anti-redirect & popup guard for Fire TV video playback.
 *
 * Keeps the user on video pages by:
 * 1. Immediately blocking non-HTTP(S) schemes, known ad/popunder/cam-ad domains,
 *    ad-redirect URL patterns, non-gesture script redirects, fullscreen redirects,
 *    and any external jump on user-locked sites.
 * 2. Intercepting unknown cross-site jumps from non-search-engine sites with a
 *    TV-friendly confirmation bar (Stay / Permanently Block Domain / Lock Site / Proceed)
 *    so ad scripts using rotating domains can NEVER hijack the browser away from a video.
 */
object RedirectGuard {

    private val MULTI_PART_TLDS = setOf(
        "co.kr", "or.kr", "ne.kr", "go.kr", "ac.kr", "re.kr", "pe.kr",
        "co.jp", "ne.jp", "or.jp", "go.jp", "ac.jp",
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au",
        "com.br", "com.tw", "com.cn", "com.hk", "com.sg", "com.my",
        "co.nz", "co.in", "co.id", "co.th", "com.vn"
    )

    private val SEARCH_ENGINE_ROOTS = setOf(
        "google.com", "google.co.kr", "google.co.jp",
        "naver.com", "daum.net", "duckduckgo.com",
        "bing.com", "yahoo.com", "zum.com", "nate.com"
    )

    private val AD_REDIRECT_URL_PATTERNS = listOf(
        "/afu.php",
        "/popunder",
        "/click.php",
        "/adclick",
        "zoneid=",
        "aff_id=",
        "click_id=",
        "source=popunder",
        "utm_medium=pop",
        "utm_source=pop",
        "stripchat",
        "chaturbate",
        "bongacams",
        "livejasmin",
        "camsoda",
        "jerkmate",
        "myavlive"
    )

    fun extractHostPure(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            val uri = URI(url.trim())
            uri.host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            val match = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://([^/?#:]+)").find(url.trim())
            match?.groupValues?.getOrNull(1)?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        }
    }

    fun extractScheme(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val idx = url.indexOf(':')
        if (idx <= 0) return null
        return url.substring(0, idx).trim().lowercase()
    }

    /**
     * Extracts registrable root domain (eTLD+1) so subdomains of the same site
     * (e.g. m.example.com <-> play.example.com) are recognized as the same site.
     */
    fun extractRootDomain(host: String?): String? {
        val clean = host?.trim()?.lowercase()?.removePrefix("www.")?.trimEnd('.') ?: return null
        if (clean.isEmpty()) return null
        if (clean == "localhost" || clean.all { it.isDigit() || it == '.' }) {
            return clean
        }
        val parts = clean.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return clean
        val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        return if (MULTI_PART_TLDS.contains(lastTwo) && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun isSameSite(urlA: String?, urlB: String?): Boolean {
        val rootA = extractRootDomain(extractHostPure(urlA)) ?: return false
        val rootB = extractRootDomain(extractHostPure(urlB)) ?: return false
        return rootA == rootB
    }

    fun isSearchEngineUrl(url: String?): Boolean {
        val root = extractRootDomain(extractHostPure(url)) ?: return false
        return SEARCH_ENGINE_ROOTS.contains(root)
    }

    fun isSuspiciousAdRedirectUrl(url: String): Boolean {
        val lower = url.lowercase()
        return AD_REDIRECT_URL_PATTERNS.any { lower.contains(it) }
    }

    fun evaluateMainFrameNavigation(
        targetUrl: String,
        currentUrl: String?,
        isRedirectGuardEnabled: Boolean,
        isCurrentSiteLocked: Boolean,
        isCurrentPageVideo: Boolean,
        isFullscreenVideo: Boolean,
        hasUserGesture: Boolean,
        isServerRedirect: Boolean,
        isWithinExplicitNavGracePeriod: Boolean,
        isBlockedByAdEngine: Boolean
    ): NavigationDecision {
        val scheme = extractScheme(targetUrl)
        val targetHost = extractHostPure(targetUrl)
        val currentHost = extractHostPure(currentUrl)

        // 1. Always block non-HTTP(S) hijack schemes (intent://, market://, tel:, about:blank hijack, etc.)
        if (scheme != "http" && scheme != "https") {
            return NavigationDecision.Block("비정상/외부앱 이동 차단 ($scheme)", targetHost)
        }

        // 2. Allow explicit address-bar / bookmark / history navigation (unless it redirects to an ad host)
        if (isWithinExplicitNavGracePeriod) {
            if (isBlockedByAdEngine && !currentUrl.isNullOrBlank() && !isSameSite(currentUrl, targetUrl)) {
                return NavigationDecision.Block("광고 사이트 이동 차단", targetHost)
            }
            return NavigationDecision.Allow
        }

        // 3. Always block known ad / popunder / cam-ad domains on page-triggered navigations
        if (isBlockedByAdEngine) {
            return NavigationDecision.Block("광고 사이트 이동 차단", targetHost)
        }

        // If there is no current page yet, allow navigation
        if (currentUrl.isNullOrBlank()) {
            return NavigationDecision.Allow
        }

        // 4. Same-site navigation (next episode, video cards, pagination on same domain) is always allowed
        if (isSameSite(currentUrl, targetUrl)) {
            return NavigationDecision.Allow
        }

        // --- Cross-site navigation below ---
        if (!isRedirectGuardEnabled && !isCurrentSiteLocked) {
            return NavigationDecision.Allow
        }

        // 5. Suspicious popunder / cam-ad / affiliate redirect URL pattern -> instant block
        if (isSuspiciousAdRedirectUrl(targetUrl)) {
            return NavigationDecision.Block("광고/팝업 이동 차단", targetHost)
        }

        // 6. Explicit per-site lock blocks ALL cross-site navigation silently
        if (isCurrentSiteLocked) {
            return NavigationDecision.Block("현재 사이트 외부이동 잠금", targetHost)
        }

        // 7. Fullscreen video playback: never leave the page
        if (isFullscreenVideo) {
            return NavigationDecision.Block("동영상 재생 중 외부 이동 차단", targetHost)
        }

        // 8. Script-driven automatic cross-site redirects (no user gesture)
        if (!hasUserGesture) {
            return NavigationDecision.Block("자동 스크립트 외부 이동 차단", targetHost)
        }

        val onSearchEngine = isSearchEngineUrl(currentUrl)

        // 9. Legitimate search engine result clicks (Google, Naver, Daum, etc.) proceed directly
        if (onSearchEngine) {
            return NavigationDecision.Allow
        }

        // 10. Server-side cross-site ad redirect bounce from a non-search site -> instant block
        if (isServerRedirect) {
            return NavigationDecision.Block("외부 리다이렉트 차단", targetHost)
        }

        // 11. Any other cross-site jump from a video or regular site:
        // Halt immediately and ask the user whether to stay, permanently block, lock site, or proceed!
        val promptReason = if (isCurrentPageVideo) {
            "동영상 페이지에서 외부 사이트로 이동 시도"
        } else {
            "외부 사이트로 이동 시도 감지"
        }
        return NavigationDecision.PromptConfirm(
            reason = promptReason,
            targetUrl = targetUrl,
            targetHost = targetHost,
            currentHost = currentHost
        )
    }

    /**
     * Builds JS injected into pages to:
     * 1. Trap window.open() popups (returning a benign stub so ad scripts stop hijacking clicks)
     * 2. Block synthetic script-triggered detached/cross-site HTMLAnchorElement.prototype.click()
     * 3. Neutralize transparent / click-hijack cross-site <a> overlays over video players
     * 4. Prevent cross-site <a target="_blank"> hijacks on video/locked pages
     * 5. Expose window.__fireTvHasVideo() (detects <video>, fullscreen, player containers, and large <iframe>)
     */
    fun buildProtectionJs(
        blockPopups: Boolean,
        blockCrossSiteLinks: Boolean,
        pageRootDomain: String?
    ): String {
        val rootLiteral = pageRootDomain?.replace("'", "") ?: ""
        return """
            (function() {
                if (location.pathname.indexOf('/cdn-cgi/challenge-platform') !== -1 ||
                    document.getElementById('challenge-form') ||
                    document.querySelector('iframe[src*="challenges.cloudflare.com"], .cf-turnstile')) {
                    return;
                }
                var BLOCK_POPUPS = ${if (blockPopups) "true" else "false"};
                var BLOCK_CROSS = ${if (blockCrossSiteLinks) "true" else "false"};
                var PAGE_ROOT = '$rootLiteral';

                function getRoot(host) {
                    if (!host) return '';
                    var h = host.toLowerCase().replace(/^www\./, '').replace(/\.+$/, '');
                    var parts = h.split('.');
                    if (parts.length <= 2) return h;
                    var last2 = parts[parts.length - 2] + '.' + parts[parts.length - 1];
                    var multi = {'co.kr':1,'or.kr':1,'ne.kr':1,'go.kr':1,'ac.kr':1,'co.jp':1,'ne.jp':1,'co.uk':1,'org.uk':1,'com.au':1,'com.tw':1,'com.cn':1,'com.hk':1,'com.br':1};
                    if (multi[last2] && parts.length >= 3) {
                        return parts[parts.length - 3] + '.' + last2;
                    }
                    return last2;
                }

                function isCrossSiteUrl(urlStr) {
                    if (!urlStr || !PAGE_ROOT) return false;
                    var trimmed = String(urlStr).trim();
                    if (!trimmed || trimmed.charAt(0) === '#') return false;
                    if (/^javascript:/i.test(trimmed)) return false;
                    try {
                        var u = new URL(trimmed, window.location.href);
                        if (u.protocol !== 'http:' && u.protocol !== 'https:') return true;
                        return getRoot(u.hostname) !== PAGE_ROOT;
                    } catch (e) {
                        return false;
                    }
                }

                window.__fireTvHasVideo = function() {
                    try {
                        if (document.fullscreenElement || document.webkitFullscreenElement) return true;
                        if (document.querySelector('video, .plyr, .video-js, .jwplayer, .dplayer, .artplayer-app')) return true;
                        var frames = document.querySelectorAll('iframe');
                        for (var i = 0; i < frames.length; i++) {
                            var f = frames[i];
                            try {
                                if (f.contentDocument && f.contentDocument.querySelector('video')) return true;
                            } catch (e) {}
                            var r = f.getBoundingClientRect();
                            if (r.width >= 260 && r.height >= 150) {
                                var src = (f.getAttribute('src') || '').toLowerCase();
                                if (src.indexOf('doubleclick') === -1 &&
                                    src.indexOf('googlesyndication') === -1 &&
                                    src.indexOf('adfit') === -1 &&
                                    src.indexOf('taboola') === -1 &&
                                    src.indexOf('cloudflare') === -1) {
                                    return true;
                                }
                            }
                        }
                    } catch (e) {}
                    return false;
                };

                window.__fireTvGuardConfig = {
                    blockPopups: BLOCK_POPUPS,
                    blockCross: BLOCK_CROSS,
                    pageRoot: PAGE_ROOT
                };

                if (!window.__fireTvRedirectGuardInstalled) {
                    window.__fireTvRedirectGuardInstalled = true;

                    // 1. Safe window.open override: navigate same-site URLs cleanly, block external/empty popups
                    var origOpen = window.open;
                    window.open = function(url, name, specs) {
                        var cfg = window.__fireTvGuardConfig || {};
                        var urlStr = url ? String(url).trim() : '';
                        if (urlStr && urlStr !== 'about:blank' && !/^javascript:/i.test(urlStr) && !isCrossSiteUrl(urlStr)) {
                            window.location.assign(urlStr);
                            return window;
                        }
                        if (cfg.blockPopups) {
                            var locObj = {
                                replace: function(v) { this.href = v; },
                                assign: function(v) { this.href = v; }
                            };
                            try {
                                Object.defineProperty(locObj, 'href', {
                                    get: function() { return urlStr; },
                                    set: function(v) {
                                        var next = v ? String(v).trim() : '';
                                        if (next && next !== 'about:blank' && !/^javascript:/i.test(next) && !isCrossSiteUrl(next)) {
                                            window.location.assign(next);
                                        }
                                    }
                                });
                            } catch (e) {
                                locObj.href = urlStr;
                            }
                            var stub = {
                                closed: false,
                                close: function() { this.closed = true; },
                                focus: function() {},
                                blur: function() {},
                                postMessage: function() {}
                            };
                            try {
                                Object.defineProperty(stub, 'location', {
                                    get: function() { return locObj; },
                                    set: function(v) { locObj.href = v; }
                                });
                            } catch (e) {
                                stub.location = locObj;
                            }
                            return stub;
                        }
                        return origOpen ? origOpen.apply(window, arguments) : null;
                    };

                    // 2. Block synthetic script-created <a>.click() popunder tricks (common on streaming sites)
                    try {
                        var origAnchorClick = HTMLAnchorElement.prototype.click;
                        HTMLAnchorElement.prototype.click = function() {
                            var cfg = window.__fireTvGuardConfig || {};
                            if (cfg.blockPopups) {
                                var href = this.getAttribute && this.getAttribute('href');
                                if (href && isCrossSiteUrl(href)) {
                                    var detached = !this.isConnected;
                                    var targetBlank = (this.getAttribute('target') || '').toLowerCase() === '_blank';
                                    if (detached || targetBlank || cfg.blockCross || window.__fireTvHasVideo()) {
                                        return;
                                    }
                                }
                            }
                            return origAnchorClick.apply(this, arguments);
                        };
                    } catch (e) {}

                    // 3. Neutralize invisible / click-hijack cross-site <a> overlays
                    function cleanClickjackOverlays() {
                        var cfg = window.__fireTvGuardConfig || {};
                        if (!cfg.blockPopups) return;
                        try {
                            var vw = window.innerWidth || 1280;
                            var vh = window.innerHeight || 720;
                            var links = document.querySelectorAll('a[href]');
                            for (var i = 0; i < links.length; i++) {
                                var a = links[i];
                                var href = a.getAttribute('href') || '';
                                if (!isCrossSiteUrl(href)) continue;
                                var st = window.getComputedStyle(a);
                                if (!st) continue;
                                if (st.position === 'fixed' || st.position === 'absolute') {
                                    var r = a.getBoundingClientRect();
                                    var areaRatio = (r.width * r.height) / Math.max(1, vw * vh);
                                    var txt = (a.innerText || '').trim();
                                    var z = parseInt(st.zIndex, 10) || 0;
                                    if ((areaRatio >= 0.20 && txt.length === 0) ||
                                        (z >= 999 && areaRatio >= 0.10 && txt.length === 0) ||
                                        (parseFloat(st.opacity) === 0 && areaRatio >= 0.05)) {
                                        a.style.setProperty('pointer-events', 'none', 'important');
                                        a.style.setProperty('display', 'none', 'important');
                                    }
                                }
                            }
                        } catch (e) {}
                    }

                    // 4. Capture-phase click blocker for cross-site hijack links on locked/video pages
                    document.addEventListener('click', function(e) {
                        var cfg = window.__fireTvGuardConfig || {};
                        if (!cfg.blockPopups) return;
                        var el = e.target;
                        while (el && el.nodeType === 1 && el.tagName !== 'A') {
                            el = el.parentElement;
                        }
                        if (!el || el.tagName !== 'A') return;
                        var href = el.getAttribute('href');
                        if (!href) return;
                        if (!isCrossSiteUrl(href)) return;
                        var targetBlank = (el.getAttribute('target') || '').toLowerCase() === '_blank';
                        if (cfg.blockCross || (targetBlank && window.__fireTvHasVideo())) {
                            e.preventDefault();
                            e.stopPropagation();
                            if (e.stopImmediatePropagation) e.stopImmediatePropagation();
                        }
                    }, true);

                    cleanClickjackOverlays();
                    if (document.documentElement) {
                        var guardObs = new MutationObserver(function() {
                            cleanClickjackOverlays();
                        });
                        guardObs.observe(document.documentElement, { childList: true, subtree: true });
                    }
                }
            })();
        """.trimIndent()
    }
}
