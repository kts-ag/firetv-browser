package com.firetv.browser.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class UpdateReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val commit: String,
    val apkUrl: String,
    val releaseUrl: String,
    val notes: String,
    val useApiAssetDownload: Boolean = false
)

/**
 * GitHub Release based manual update checker, APK downloader, and installer launcher
 * for Fire TV Stick.
 *
 * Supports:
 * - Public GitHub Releases (direct version.json + firetv-browser.apk download, zero auth)
 * - Private GitHub Releases (via optional user-configured Personal Access Token)
 * - Safe redirect handling (strips Authorization header when redirected to GitHub CDN)
 * - APK signature/magic-byte verification + FileProvider installer intent
 */
class AppUpdater(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getGithubToken(): String = prefs.getString(KEY_GITHUB_TOKEN, "")?.trim().orEmpty()

    fun setGithubToken(token: String) {
        prefs.edit().putString(KEY_GITHUB_TOKEN, token.trim()).apply()
    }

    fun getReleasePageUrl(): String = "https://github.com/$DEFAULT_REPO/releases/tag/latest"

    fun checkForUpdate(): Result<UpdateReleaseInfo> {
        val token = getGithubToken()
        return if (token.isNotEmpty()) {
            checkViaGitHubApi(DEFAULT_REPO, token)
        } else {
            val directUrl = "https://github.com/$DEFAULT_REPO/releases/download/latest/version.json"
            val directRes = fetchText(directUrl, token = null, acceptHeader = "application/json")
            if (directRes.isSuccess) {
                return parseVersionJson(directRes.getOrThrow(), DEFAULT_REPO)
            }
            // Fallback to public GitHub Releases API
            val apiRes = checkViaGitHubApi(DEFAULT_REPO, token = null)
            if (apiRes.isSuccess) return apiRes

            val err = directRes.exceptionOrNull() ?: apiRes.exceptionOrNull()
            val msg = err?.message.orEmpty()
            if (msg.contains("404")) {
                Result.failure(
                    IllegalStateException(
                        "GitHub 최신 릴리스를 찾지 못했습니다 (HTTP 404). 저장소가 Private(비공개)이면 GitHub에서 Public으로 전환하거나 아래 [비공개 저장소 토큰(PAT)]을 입력해 주세요."
                    )
                )
            } else {
                Result.failure(err ?: IllegalStateException("업데이트 확인 중 오류가 발생했습니다."))
            }
        }
    }

    fun downloadApk(
        info: UpdateReleaseInfo,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> {
        return runCatching {
            val token = getGithubToken().takeIf { info.useApiAssetDownload && it.isNotEmpty() }
            val accept = if (info.useApiAssetDownload) "application/octet-stream" else "*/*"
            val conn = openFollowingRedirects(info.apkUrl, token, accept)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    if (code == 404 || code == 401 || code == 403) {
                        throw IllegalStateException("APK 다운로드 권한 오류 (HTTP $code). 비공개 저장소라면 토큰(PAT)을 확인하거나 저장소를 Public으로 전환해 주세요.")
                    }
                    throw IllegalStateException("APK 다운로드 실패 (HTTP $code)")
                }

                val totalBytes = conn.contentLengthLong
                val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val tmpFile = File(updateDir, "firetv-browser-update.apk.tmp")
                val targetFile = File(updateDir, "firetv-browser-update.apk")

                conn.inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastPct = -1
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct, downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                // Validate APK magic bytes (ZIP header: 'P' 'K' 0x03 0x04) and minimum size
                if (tmpFile.length() < 100_000L) {
                    tmpFile.delete()
                    throw IllegalStateException("다운로드된 파일 크기가 너무 작습니다 (유효한 APK가 아닙니다).")
                }
                val header = ByteArray(4)
                tmpFile.inputStream().use { it.read(header) }
                if (header[0] != 'P'.code.toByte() || header[1] != 'K'.code.toByte()) {
                    tmpFile.delete()
                    throw IllegalStateException("다운로드된 파일이 올바른 APK 형식이 아닙니다.")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                onProgress(100, targetFile.length(), targetFile.length())
                targetFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun launchApkInstaller(apkFile: File): Result<Unit> {
        if (!apkFile.exists()) {
            return Result.failure(IllegalStateException("설치할 APK 파일이 존재하지 않습니다."))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            runCatching {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(settingsIntent)
            }
            return Result.failure(
                IllegalStateException(
                    "앱 설치 권한이 필요합니다. Fire TV 설정에서 이 앱의 [알 수 없는 앱 설치]를 허용한 뒤 다시 [다운로드 및 설치]를 눌러 주세요."
                )
            )
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        }
    }

    private fun checkViaGitHubApi(repoSlug: String, token: String?): Result<UpdateReleaseInfo> {
        val apiUrl = "https://api.github.com/repos/$repoSlug/releases/tags/latest"
        val apiJsonRes = fetchText(apiUrl, token, "application/vnd.github+json")
        if (apiJsonRes.isFailure) return Result.failure(apiJsonRes.exceptionOrNull()!!)

        val releaseJson = apiJsonRes.getOrThrow()
        val parsedApi = parseGitHubReleaseApiJson(releaseJson, repoSlug, useTokenDownload = !token.isNullOrBlank())
            .getOrElse { return Result.failure(it) }

        // If the release also includes a version.json asset, fetch it for exact versionCode/notes
        val versionAssetUrl = extractAssetApiUrl(releaseJson, "version.json")
        if (!versionAssetUrl.isNullOrBlank()) {
            val verText = fetchText(
                versionAssetUrl,
                token,
                if (!token.isNullOrBlank()) "application/octet-stream" else "application/json"
            ).getOrNull()
            if (!verText.isNullOrBlank()) {
                val verParsed = parseVersionJson(verText, repoSlug).getOrNull()
                if (verParsed != null) {
                    return Result.success(
                        verParsed.copy(
                            apkUrl = parsedApi.apkUrl,
                            useApiAssetDownload = parsedApi.useApiAssetDownload
                        )
                    )
                }
            }
        }
        return Result.success(parsedApi)
    }

    private fun fetchText(urlStr: String, token: String?, acceptHeader: String): Result<String> {
        return runCatching {
            val conn = openFollowingRedirects(urlStr, token, acceptHeader)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }
                conn.inputStream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun openFollowingRedirects(
        initialUrl: String,
        token: String?,
        acceptHeader: String
    ): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 8) {
            val parsed = URL(currentUrl)
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "FireTVBrowser-Updater")
                setRequestProperty("Accept", acceptHeader)
                // Only send GitHub auth token to github.com / api.github.com (never to S3 CDN redirect!)
                val host = parsed.host.lowercase()
                if (!token.isNullOrBlank() && (host == "api.github.com" || host == "github.com")) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("리다이렉트 위치가 비어 있습니다.")
                }
                currentUrl = URL(parsed, location).toString()
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("리다이렉트 횟수가 초과되었습니다.")
    }

    companion object {
        const val DEFAULT_REPO = "kts-ag/firetv-browser"
        private const val PREFS_NAME = "firetv_updater_prefs"
        private const val KEY_GITHUB_TOKEN = "github_pat"

        fun parseVersionJson(rawJson: String, repoSlug: String = DEFAULT_REPO): Result<UpdateReleaseInfo> {
            return runCatching {
                val obj = JSONObject(rawJson.trim())
                val versionCode = obj.optInt("versionCode", 0)
                val versionName = obj.optString("versionName", "").trim().removePrefix("v")
                if (versionCode <= 0 && versionName.isEmpty()) {
                    throw IllegalArgumentException("유효한 version.json 형식이 아닙니다.")
                }
                val commit = obj.optString("commit", "").trim()
                val apkUrl = obj.optString("apkUrl", "").trim().ifEmpty {
                    "https://github.com/$repoSlug/releases/download/latest/firetv-browser.apk"
                }
                val releaseUrl = obj.optString("releaseUrl", "").trim().ifEmpty {
                    "https://github.com/$repoSlug/releases/tag/latest"
                }
                val notes = obj.optString("notes", "").trim()
                UpdateReleaseInfo(
                    versionCode = versionCode,
                    versionName = versionName.ifEmpty { versionCode.toString() },
                    commit = commit,
                    apkUrl = apkUrl,
                    releaseUrl = releaseUrl,
                    notes = notes,
                    useApiAssetDownload = false
                )
            }
        }

        fun parseGitHubReleaseApiJson(
            rawJson: String,
            repoSlug: String = DEFAULT_REPO,
            useTokenDownload: Boolean = false
        ): Result<UpdateReleaseInfo> {
            return runCatching {
                val obj = JSONObject(rawJson.trim())
                val title = obj.optString("name", "").trim()
                val body = obj.optString("body", "").trim()
                val htmlUrl = obj.optString("html_url", "").trim().ifEmpty {
                    "https://github.com/$repoSlug/releases/tag/latest"
                }
                val assets = obj.optJSONArray("assets")
                var apkBrowserUrl: String? = null
                var apkApiUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkBrowserUrl = a.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                            apkApiUrl = a.optString("url", "").takeIf { it.isNotBlank() }
                            break
                        }
                    }
                }
                val finalApkUrl = if (useTokenDownload && !apkApiUrl.isNullOrBlank()) {
                    apkApiUrl
                } else {
                    apkBrowserUrl ?: "https://github.com/$repoSlug/releases/download/latest/firetv-browser.apk"
                }

                val versionMatch = Regex("""v?(\d+\.\d+(?:\.\d+)?)""").find("$title $body")
                val versionName = versionMatch?.groupValues?.getOrNull(1) ?: ""
                val commitMatch = Regex("""\(([0-9a-f]{7,})\)""").find(title)
                val commit = commitMatch?.groupValues?.getOrNull(1) ?: ""

                UpdateReleaseInfo(
                    versionCode = 0,
                    versionName = versionName.ifEmpty { title.ifEmpty { "latest" } },
                    commit = commit,
                    apkUrl = finalApkUrl,
                    releaseUrl = htmlUrl,
                    notes = body.lines().firstOrNull { it.isNotBlank() }.orEmpty(),
                    useApiAssetDownload = useTokenDownload && !apkApiUrl.isNullOrBlank()
                )
            }
        }

        fun extractAssetApiUrl(rawReleaseJson: String, assetName: String): String? {
            return runCatching {
                val obj = JSONObject(rawReleaseJson.trim())
                val assets = obj.optJSONArray("assets") ?: return null
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name", "").equals(assetName, ignoreCase = true)) {
                        return a.optString("url", "").takeIf { it.isNotBlank() }
                    }
                }
                null
            }.getOrNull()
        }

        fun isNewerVersion(currentCode: Int, currentName: String, remote: UpdateReleaseInfo): Boolean {
            if (remote.versionCode > 0) {
                return remote.versionCode > currentCode
            }
            return compareSemver(remote.versionName, currentName) > 0
        }

        fun compareSemver(remoteName: String, currentName: String): Int {
            val rParts = remoteName.trim().removePrefix("v").split('.').mapNotNull { it.toIntOrNull() }
            val cParts = currentName.trim().removePrefix("v").split('.').mapNotNull { it.toIntOrNull() }
            if (rParts.isEmpty() || cParts.isEmpty()) return 0
            val maxLen = maxOf(rParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val rv = rParts.getOrElse(i) { 0 }
                val cv = cParts.getOrElse(i) { 0 }
                if (rv != cv) return rv.compareTo(cv)
            }
            return 0
        }
    }
}
