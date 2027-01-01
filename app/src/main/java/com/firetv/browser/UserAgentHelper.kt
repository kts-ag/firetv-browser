package com.firetv.browser

/**
 * Builds WebView-compatible Mobile and Desktop User-Agent strings from the device's
 * actual Android WebView default User-Agent so the reported Chrome/Chromium version
 * matches the real WebView engine (and Client Hints) while stripping WebView-only
 * markers (`; wv`, `Version/4.0`).
 */
object UserAgentHelper {

    private const val FALLBACK_DESKTOP_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val FALLBACK_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val WV_TOKEN_REGEX = Regex(";\\s*wv(?=\\)|;)", RegexOption.IGNORE_CASE)
    private val VERSION_TOKEN_REGEX = Regex("\\bVersion/\\d+(?:\\.\\d+)*\\s+", RegexOption.IGNORE_CASE)
    private val ANDROID_OS_CLAUSE_REGEX = Regex("\\(Linux;\\s*Android[^)]*\\)", RegexOption.IGNORE_CASE)
    private val MOBILE_TOKEN_REGEX = Regex("\\bMobile\\s+")
    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")

    fun buildMobileUserAgent(defaultUa: String?): String {
        val raw = defaultUa?.trim().orEmpty()
        if (raw.isEmpty()) return FALLBACK_MOBILE_UA
        return raw
            .replace(WV_TOKEN_REGEX, "")
            .replace(VERSION_TOKEN_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun buildDesktopUserAgent(defaultUa: String?): String {
        val cleaned = buildMobileUserAgent(defaultUa)
        if (!cleaned.contains("Chrome/", ignoreCase = true)) {
            return FALLBACK_DESKTOP_UA
        }
        return cleaned
            .replace(ANDROID_OS_CLAUSE_REGEX, "(X11; Linux x86_64)")
            .replace(MOBILE_TOKEN_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }
}
