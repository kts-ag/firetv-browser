package com.firetv.browser

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.firetv.browser.adblock.AdBlockEngine
import com.firetv.browser.adblock.BookmarkStore
import com.firetv.browser.adblock.CustomFilterStore
import com.firetv.browser.adblock.FilterBackupFileHelper
import com.firetv.browser.adblock.NavigationDecision
import com.firetv.browser.adblock.RedirectGuard
import com.firetv.browser.ime.KeyboardMode
import com.firetv.browser.ime.KeyboardRequest
import com.firetv.browser.ime.KoreanKeyboardOverlay
import com.firetv.browser.ime.WebInputHelper
import com.firetv.browser.ime.WebInputInfo
import com.firetv.browser.ui.CursorOverlayView
import com.firetv.browser.update.AppUpdater
import com.firetv.browser.update.UpdateReleaseInfo
import com.firetv.browser.vpn.LocalProxyRelay
import com.firetv.browser.vpn.ProxyProtocol
import com.firetv.browser.vpn.ProxyServerProfile
import com.firetv.browser.vpn.ProxyServerStore
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.Executor

data class PickedElementInfo(
    val tag: String,
    val specificSelector: String,
    val broadSelector: String,
    val matchCount: Int,
    val iframeSrc: String
)

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var cursorOverlay: CursorOverlayView
    private lateinit var progressBar: ProgressBar
    private lateinit var modeBadge: TextView
    private lateinit var videoOsdText: TextView

    private lateinit var toolbarPanel: LinearLayout
    private lateinit var urlInput: EditText
    private lateinit var btnBack: Button
    private lateinit var btnForward: Button
    private lateinit var btnReload: Button
    private lateinit var btnHome: Button
    private lateinit var btnGo: Button
    private lateinit var btnCloseToolbar: Button
    private lateinit var btnModeToggle: Button
    private lateinit var btnKoreanKeyboard: Button
    private lateinit var btnRedirectGuard: Button
    private lateinit var btnPicker: Button
    private lateinit var btnFilterManager: Button
    private lateinit var btnVpnManager: Button
    private lateinit var btnDesktopToggle: Button
    private lateinit var btnBookmarkAdd: Button
    private lateinit var btnCheckUpdate: Button

    private lateinit var pickerHud: LinearLayout
    private lateinit var pickerInfoText: TextView
    private lateinit var btnPickerCancel: Button

    private lateinit var pickerConfirmBar: LinearLayout
    private lateinit var pickerSelectedText: TextView
    private lateinit var btnBlockSpecific: Button
    private lateinit var btnBlockBroad: Button
    private lateinit var btnExpandParent: Button
    private lateinit var btnBlockIframeDomain: Button
    private lateinit var btnPickerConfirmCancel: Button

    private lateinit var homePanel: LinearLayout
    private lateinit var homeSubtitleText: TextView
    private lateinit var homeSearchInput: EditText
    private lateinit var btnHomeSearchGo: Button
    private lateinit var bookmarksContainer: LinearLayout
    private lateinit var btnHomeVpn: Button
    private lateinit var btnHomeUpdate: Button
    private lateinit var btnHomeBackup: Button
    private lateinit var btnHomeResumeWeb: Button

    private lateinit var filterPanel: LinearLayout
    private lateinit var btnFilterBackupToggle: Button
    private lateinit var btnCloseFilterPanel: Button
    private lateinit var btnToggleAdBlock: Button
    private lateinit var btnToggleWhitelist: Button
    private lateinit var btnToggleRedirectGuard: Button
    private lateinit var btnToggleSiteRedirectLock: Button
    private lateinit var customDomainInput: EditText
    private lateinit var btnAddCustomDomain: Button
    private lateinit var filterBackupContainer: LinearLayout
    private lateinit var filterBackupStatusText: TextView
    private lateinit var btnFilterExportFile: Button
    private lateinit var btnFilterImportFileMerge: Button
    private lateinit var btnFilterImportFileReplace: Button
    private lateinit var btnFilterImportPicker: Button
    private lateinit var filterBackupJsonInput: EditText
    private lateinit var btnFilterPasteClipboard: Button
    private lateinit var btnFilterImportTextMerge: Button
    private lateinit var btnFilterImportTextReplace: Button
    private lateinit var filterRulesContainer: LinearLayout

    private lateinit var vpnPanel: LinearLayout
    private lateinit var btnVpnDisconnect: Button
    private lateinit var btnCloseVpnPanel: Button
    private lateinit var vpnStatusText: TextView
    private lateinit var btnVpnProtocolToggle: Button
    private lateinit var vpnLabelInput: EditText
    private lateinit var vpnHostInput: EditText
    private lateinit var vpnPortInput: EditText
    private lateinit var vpnUserInput: EditText
    private lateinit var vpnPassInput: EditText
    private lateinit var btnVpnAddServer: Button
    private lateinit var btnVpnBulkToggle: Button
    private lateinit var vpnBulkContainer: LinearLayout
    private lateinit var vpnBulkInput: EditText
    private lateinit var btnVpnBulkImport: Button
    private lateinit var vpnServersContainer: LinearLayout

    private lateinit var updatePanel: LinearLayout
    private lateinit var btnCloseUpdatePanel: Button
    private lateinit var updateCurrentVersionText: TextView
    private lateinit var updateStatusText: TextView
    private lateinit var updateNotesText: TextView
    private lateinit var updateProgressBar: ProgressBar
    private lateinit var btnUpdateCheckNow: Button
    private lateinit var btnUpdateDownloadInstall: Button
    private lateinit var btnUpdateOpenGithub: Button
    private lateinit var updateTokenInput: EditText
    private lateinit var btnUpdateSaveToken: Button

    private lateinit var redirectConfirmBar: LinearLayout
    private lateinit var redirectConfirmTitleText: TextView
    private lateinit var redirectConfirmMessageText: TextView
    private lateinit var redirectConfirmUrlText: TextView
    private lateinit var btnRedirectStay: Button
    private lateinit var btnRedirectBlockDomain: Button
    private lateinit var btnRedirectLockSite: Button
    private lateinit var btnRedirectProceed: Button

    private lateinit var koreanKeyboardOverlay: KoreanKeyboardOverlay

    private lateinit var filterStore: CustomFilterStore
    private lateinit var adBlockEngine: AdBlockEngine
    private lateinit var bookmarkStore: BookmarkStore
    private lateinit var proxyStore: ProxyServerStore
    private lateinit var proxyRelay: LocalProxyRelay
    private lateinit var appUpdater: AppUpdater

    private var selectedProxyProtocol = ProxyProtocol.SOCKS5
    private var activeVpnProfile: ProxyServerProfile? = null
    private var latestReleaseInfo: UpdateReleaseInfo? = null
    private var isUpdateBusy = false

    private var scrollMode = false
    private var pickerActive = false
    private var pickedInfo: PickedElementInfo? = null
    private var pendingRedirectPrompt: NavigationDecision.PromptConfirm? = null
    private var hasLoadedAnyPage = false
    private var customFullscreenView: View? = null
    private var customFullscreenCallback: WebChromeClient.CustomViewCallback? = null

    @Volatile
    private var currentPageHasVideo = false
    private var lastExplicitNavigationTimeMs = 0L

    private var pendingStorageAction: (() -> Unit)? = null

    private val openFilterFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        FilterBackupFileHelper.readFromUri(this, uri).fold(
            onSuccess = { json ->
                filterBackupJsonInput.setText(json)
                applyImportedFilterJson(json, replaceExisting = false, sourceLabel = "선택한 파일")
            },
            onFailure = { err ->
                val msg = err.message ?: "선택한 파일을 읽지 못했습니다."
                filterBackupStatusText.text = "불러오기 실패: $msg"
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    private var lastDpadKey = -1
    private var dpadRepeatBoost = 1f
    private var lastDpadTimeMs = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingSeekKey: Int? = null
    private var pendingSeekRunnable: Runnable? = null
    private var hideOsdRunnable: Runnable? = null
    private var pendingWebInputCheckRunnable: Runnable? = null
    private var videoCheckRunnable: Runnable? = null

    private lateinit var desktopUserAgent: String
    private lateinit var mobileUserAgent: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        filterStore = CustomFilterStore(this)
        adBlockEngine = AdBlockEngine(filterStore).apply { loadBuiltInHosts(this@MainActivity) }
        bookmarkStore = BookmarkStore(this)
        proxyStore = ProxyServerStore(this)
        proxyRelay = LocalProxyRelay()
        appUpdater = AppUpdater(this)

        bindViews()
        homeSubtitleText.text =
            "v${BuildConfig.VERSION_NAME} · 리모컨 전용 브라우저 · 광고 차단·한글 키보드·수동 업데이트 지원"
        setupWebView()
        setupListeners()
        renderBookmarks()
        proxyStore.getActiveServer()?.let { saved ->
            activateVpnProfile(saved, reloadWeb = false)
        }
        updateUiStates()
        homePanel.post {
            ensureActiveOverlayHasFocus()
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { CookieManager.getInstance().flush() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            updateOverlayFocusability()
            if (isOverlayMenuVisible()) {
                ensureActiveOverlayHasFocus()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CODE_STORAGE_PERMISSION) {
            val action = pendingStorageAction
            pendingStorageAction = null
            action?.invoke()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { CookieManager.getInstance().flush() }
        proxyRelay.stop()
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            runCatching {
                ProxyController.getInstance().clearProxyOverride(Executor { it.run() }) {}
            }
        }
        super.onDestroy()
    }

    private fun bindViews() {
        webView = findViewById(R.id.webView)
        fullscreenContainer = findViewById(R.id.fullscreenContainer)
        cursorOverlay = findViewById(R.id.cursorOverlay)
        progressBar = findViewById(R.id.progressBar)
        modeBadge = findViewById(R.id.modeBadge)
        videoOsdText = findViewById(R.id.videoOsdText)

        toolbarPanel = findViewById(R.id.toolbarPanel)
        urlInput = findViewById(R.id.urlInput)
        btnBack = findViewById(R.id.btnBack)
        btnForward = findViewById(R.id.btnForward)
        btnReload = findViewById(R.id.btnReload)
        btnHome = findViewById(R.id.btnHome)
        btnGo = findViewById(R.id.btnGo)
        btnCloseToolbar = findViewById(R.id.btnCloseToolbar)
        btnModeToggle = findViewById(R.id.btnModeToggle)
        btnKoreanKeyboard = findViewById(R.id.btnKoreanKeyboard)
        btnRedirectGuard = findViewById(R.id.btnRedirectGuard)
        btnPicker = findViewById(R.id.btnPicker)
        btnFilterManager = findViewById(R.id.btnFilterManager)
        btnVpnManager = findViewById(R.id.btnVpnManager)
        btnDesktopToggle = findViewById(R.id.btnDesktopToggle)
        btnBookmarkAdd = findViewById(R.id.btnBookmarkAdd)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)

        pickerHud = findViewById(R.id.pickerHud)
        pickerInfoText = findViewById(R.id.pickerInfoText)
        btnPickerCancel = findViewById(R.id.btnPickerCancel)

        pickerConfirmBar = findViewById(R.id.pickerConfirmBar)
        pickerSelectedText = findViewById(R.id.pickerSelectedText)
        btnBlockSpecific = findViewById(R.id.btnBlockSpecific)
        btnBlockBroad = findViewById(R.id.btnBlockBroad)
        btnExpandParent = findViewById(R.id.btnExpandParent)
        btnBlockIframeDomain = findViewById(R.id.btnBlockIframeDomain)
        btnPickerConfirmCancel = findViewById(R.id.btnPickerConfirmCancel)

        homePanel = findViewById(R.id.homePanel)
        homeSubtitleText = findViewById(R.id.homeSubtitleText)
        homeSearchInput = findViewById(R.id.homeSearchInput)
        btnHomeSearchGo = findViewById(R.id.btnHomeSearchGo)
        bookmarksContainer = findViewById(R.id.bookmarksContainer)
        btnHomeVpn = findViewById(R.id.btnHomeVpn)
        btnHomeUpdate = findViewById(R.id.btnHomeUpdate)
        btnHomeBackup = findViewById(R.id.btnHomeBackup)
        btnHomeResumeWeb = findViewById(R.id.btnHomeResumeWeb)

        filterPanel = findViewById(R.id.filterPanel)
        btnFilterBackupToggle = findViewById(R.id.btnFilterBackupToggle)
        btnCloseFilterPanel = findViewById(R.id.btnCloseFilterPanel)
        btnToggleAdBlock = findViewById(R.id.btnToggleAdBlock)
        btnToggleWhitelist = findViewById(R.id.btnToggleWhitelist)
        btnToggleRedirectGuard = findViewById(R.id.btnToggleRedirectGuard)
        btnToggleSiteRedirectLock = findViewById(R.id.btnToggleSiteRedirectLock)
        customDomainInput = findViewById(R.id.customDomainInput)
        btnAddCustomDomain = findViewById(R.id.btnAddCustomDomain)
        filterBackupContainer = findViewById(R.id.filterBackupContainer)
        filterBackupStatusText = findViewById(R.id.filterBackupStatusText)
        btnFilterExportFile = findViewById(R.id.btnFilterExportFile)
        btnFilterImportFileMerge = findViewById(R.id.btnFilterImportFileMerge)
        btnFilterImportFileReplace = findViewById(R.id.btnFilterImportFileReplace)
        btnFilterImportPicker = findViewById(R.id.btnFilterImportPicker)
        filterBackupJsonInput = findViewById(R.id.filterBackupJsonInput)
        btnFilterPasteClipboard = findViewById(R.id.btnFilterPasteClipboard)
        btnFilterImportTextMerge = findViewById(R.id.btnFilterImportTextMerge)
        btnFilterImportTextReplace = findViewById(R.id.btnFilterImportTextReplace)
        filterRulesContainer = findViewById(R.id.filterRulesContainer)

        vpnPanel = findViewById(R.id.vpnPanel)
        btnVpnDisconnect = findViewById(R.id.btnVpnDisconnect)
        btnCloseVpnPanel = findViewById(R.id.btnCloseVpnPanel)
        vpnStatusText = findViewById(R.id.vpnStatusText)
        btnVpnProtocolToggle = findViewById(R.id.btnVpnProtocolToggle)
        vpnLabelInput = findViewById(R.id.vpnLabelInput)
        vpnHostInput = findViewById(R.id.vpnHostInput)
        vpnPortInput = findViewById(R.id.vpnPortInput)
        vpnUserInput = findViewById(R.id.vpnUserInput)
        vpnPassInput = findViewById(R.id.vpnPassInput)
        btnVpnAddServer = findViewById(R.id.btnVpnAddServer)
        btnVpnBulkToggle = findViewById(R.id.btnVpnBulkToggle)
        vpnBulkContainer = findViewById(R.id.vpnBulkContainer)
        vpnBulkInput = findViewById(R.id.vpnBulkInput)
        btnVpnBulkImport = findViewById(R.id.btnVpnBulkImport)
        vpnServersContainer = findViewById(R.id.vpnServersContainer)

        updatePanel = findViewById(R.id.updatePanel)
        btnCloseUpdatePanel = findViewById(R.id.btnCloseUpdatePanel)
        updateCurrentVersionText = findViewById(R.id.updateCurrentVersionText)
        updateStatusText = findViewById(R.id.updateStatusText)
        updateNotesText = findViewById(R.id.updateNotesText)
        updateProgressBar = findViewById(R.id.updateProgressBar)
        btnUpdateCheckNow = findViewById(R.id.btnUpdateCheckNow)
        btnUpdateDownloadInstall = findViewById(R.id.btnUpdateDownloadInstall)
        btnUpdateOpenGithub = findViewById(R.id.btnUpdateOpenGithub)
        updateTokenInput = findViewById(R.id.updateTokenInput)
        btnUpdateSaveToken = findViewById(R.id.btnUpdateSaveToken)

        redirectConfirmBar = findViewById(R.id.redirectConfirmBar)
        redirectConfirmTitleText = findViewById(R.id.redirectConfirmTitleText)
        redirectConfirmMessageText = findViewById(R.id.redirectConfirmMessageText)
        redirectConfirmUrlText = findViewById(R.id.redirectConfirmUrlText)
        btnRedirectStay = findViewById(R.id.btnRedirectStay)
        btnRedirectBlockDomain = findViewById(R.id.btnRedirectBlockDomain)
        btnRedirectLockSite = findViewById(R.id.btnRedirectLockSite)
        btnRedirectProceed = findViewById(R.id.btnRedirectProceed)

        koreanKeyboardOverlay = findViewById(R.id.koreanKeyboardOverlay)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        disableWebViewFocus()
        val defaultUa = runCatching { WebSettings.getDefaultUserAgent(this) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: webView.settings.userAgentString
        mobileUserAgent = UserAgentHelper.buildMobileUserAgent(defaultUa)
        desktopUserAgent = UserAgentHelper.buildDesktopUserAgent(defaultUa)

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = if (filterStore.isDesktopMode()) desktopUserAgent else mobileUserAgent
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                if (request == null || !request.isForMainFrame) return false
                val targetUrl = request.url?.toString() ?: return false
                val currentUrl = view?.url ?: cachedCurrentUrl
                val withinGrace = (System.currentTimeMillis() - lastExplicitNavigationTimeMs) < 3500L
                val decision = RedirectGuard.evaluateMainFrameNavigation(
                    targetUrl = targetUrl,
                    currentUrl = currentUrl,
                    isRedirectGuardEnabled = filterStore.isRedirectGuardEnabled(),
                    isCurrentSiteLocked = filterStore.isSiteRedirectLocked(currentUrl),
                    isCurrentPageVideo = currentPageHasVideo,
                    isFullscreenVideo = customFullscreenView != null,
                    hasUserGesture = request.hasGesture(),
                    isServerRedirect = request.isRedirect,
                    isWithinExplicitNavGracePeriod = withinGrace,
                    isBlockedByAdEngine = adBlockEngine.shouldBlock(targetUrl, currentUrl)
                )
                return when (decision) {
                    NavigationDecision.Allow -> false
                    is NavigationDecision.Block -> {
                        adBlockEngine.recordBlocked()
                        updateModeBadge()
                        val hostLabel = decision.targetHost ?: "외부 사이트"
                        showVideoOsd("🛡️ ${decision.reason}: $hostLabel")
                        true
                    }
                    is NavigationDecision.PromptConfirm -> {
                        showRedirectConfirm(decision)
                        true
                    }
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString() ?: return null
                // Do not intercept top-level main document navigation unless desired
                if (request.isForMainFrame) {
                    return super.shouldInterceptRequest(view, request)
                }
                val pageUrl = runOnMainSyncUrl()
                if (adBlockEngine.shouldBlock(reqUrl, pageUrl)) {
                    adBlockEngine.recordBlocked()
                    runOnUiThread { updateModeBadge() }
                    return adBlockEngine.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                disableWebViewFocus()
                pendingWebInputCheckRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingWebInputCheckRunnable = null
                videoCheckRunnable?.let { mainHandler.removeCallbacks(it) }
                videoCheckRunnable = null
                currentPageHasVideo = false
                if (!url.isNullOrBlank()) {
                    cachedCurrentUrl = url
                    urlInput.setText(url)
                }
                adBlockEngine.resetPageCount()
                progressBar.visibility = View.VISIBLE
                injectRedirectProtection(url)
                updateUiStates()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                disableWebViewFocus()
                progressBar.visibility = View.GONE
                if (!url.isNullOrBlank()) {
                    cachedCurrentUrl = url
                    urlInput.setText(url)
                }
                injectCosmeticFilters(url)
                injectRedirectProtection(url)
                refreshVideoPresence()
                scheduleDelayedVideoPresenceCheck()
                updateUiStates()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val currentUrl = view?.url ?: cachedCurrentUrl
                val guardEnabled = filterStore.isRedirectGuardEnabled()
                val siteLocked = filterStore.isSiteRedirectLocked(currentUrl)

                if (!isUserGesture) {
                    if (guardEnabled || siteLocked || currentPageHasVideo || customFullscreenView != null) {
                        adBlockEngine.recordBlocked()
                        updateModeBadge()
                        showVideoOsd("🛡️ 광고 팝업/새창 이동 차단됨")
                    }
                    return false
                }

                val hit = view?.hitTestResult
                val hitUrl = if (
                    hit?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    hit?.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                ) {
                    hit.extra
                } else {
                    null
                }

                if (!hitUrl.isNullOrBlank()) {
                    handleNewWindowTargetUrl(hitUrl, isUserGesture = true)
                    return false
                }

                val transport = resultMsg?.obj as? WebView.WebViewTransport
                if (transport == null) {
                    if (guardEnabled || siteLocked || currentPageHasVideo || customFullscreenView != null) {
                        adBlockEngine.recordBlocked()
                        updateModeBadge()
                        showVideoOsd("🛡️ 광고 팝업/새창 이동 차단됨")
                    }
                    return false
                }

                // Inspect target URL via a short-lived transport WebView so nested
                // <a target="_blank"><div><img/></div></a> or form/JS same-site opens work
                // while cross-site ad popups are still evaluated by RedirectGuard.
                val tempWebView = WebView(this@MainActivity).apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    settings.javaScriptEnabled = false
                }
                var handled = false
                val cleanupRunnable = Runnable {
                    if (!handled) {
                        handled = true
                        runCatching {
                            tempWebView.stopLoading()
                            tempWebView.destroy()
                        }
                        if (guardEnabled || siteLocked || currentPageHasVideo || customFullscreenView != null) {
                            adBlockEngine.recordBlocked()
                            updateModeBadge()
                            showVideoOsd("🛡️ 광고 팝업/새창 이동 차단됨")
                        }
                    }
                }
                fun consumeTargetUrl(candidateUrl: String?): Boolean {
                    val url = candidateUrl?.trim().orEmpty()
                    if (url.isEmpty() || url.equals("about:blank", ignoreCase = true)) {
                        return false
                    }
                    if (!handled) {
                        handled = true
                        mainHandler.removeCallbacks(cleanupRunnable)
                        tempWebView.stopLoading()
                        mainHandler.post {
                            runCatching { tempWebView.destroy() }
                        }
                        handleNewWindowTargetUrl(url, isUserGesture = true)
                    }
                    return true
                }

                tempWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        v: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        return consumeTargetUrl(request?.url?.toString())
                    }

                    override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                        consumeTargetUrl(url)
                    }
                }

                mainHandler.postDelayed(cleanupRunnable, 2000L)
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                if (newProgress >= 100) {
                    progressBar.visibility = View.GONE
                    injectCosmeticFilters(view?.url)
                    injectRedirectProtection(view?.url)
                    refreshVideoPresence()
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customFullscreenView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                currentPageHasVideo = true
                customFullscreenView = view
                customFullscreenCallback = callback
                fullscreenContainer.addView(view)
                fullscreenContainer.visibility = View.VISIBLE
                cursorOverlay.visibility = View.GONE
                modeBadge.visibility = View.GONE
                progressBar.visibility = View.GONE
            }

            override fun onHideCustomView() {
                hideCustomFullscreenView()
            }
        }
    }

    private fun handleNewWindowTargetUrl(targetUrl: String, isUserGesture: Boolean) {
        val currentUrl = webView.url ?: cachedCurrentUrl
        val decision = RedirectGuard.evaluateMainFrameNavigation(
            targetUrl = targetUrl,
            currentUrl = currentUrl,
            isRedirectGuardEnabled = filterStore.isRedirectGuardEnabled(),
            isCurrentSiteLocked = filterStore.isSiteRedirectLocked(currentUrl),
            isCurrentPageVideo = currentPageHasVideo,
            isFullscreenVideo = customFullscreenView != null,
            hasUserGesture = isUserGesture,
            isServerRedirect = false,
            isWithinExplicitNavGracePeriod = false,
            isBlockedByAdEngine = adBlockEngine.shouldBlock(targetUrl, currentUrl)
        )
        when (decision) {
            is NavigationDecision.Block -> {
                adBlockEngine.recordBlocked()
                updateModeBadge()
                showVideoOsd("🛡️ 새창 외부 이동 차단: ${decision.targetHost ?: "외부"}")
            }
            is NavigationDecision.PromptConfirm -> {
                showRedirectConfirm(decision)
            }
            NavigationDecision.Allow -> {
                lastExplicitNavigationTimeMs = System.currentTimeMillis()
                webView.loadUrl(targetUrl)
            }
        }
    }

    @Volatile
    private var cachedCurrentUrl: String? = null

    private fun runOnMainSyncUrl(): String? = cachedCurrentUrl

    private fun injectCosmeticFilters(url: String?) {
        cachedCurrentUrl = url
        val js = filterStore.buildCosmeticInjectionJs(url)
        if (js.isNotBlank()) {
            webView.evaluateJavascript(js, null)
        }
    }

    private fun injectRedirectProtection(url: String?) {
        val targetUrl = url ?: cachedCurrentUrl
        val guardOn = filterStore.isRedirectGuardEnabled()
        val siteLocked = filterStore.isSiteRedirectLocked(targetUrl)
        val root = RedirectGuard.extractRootDomain(RedirectGuard.extractHostPure(targetUrl))
        val js = RedirectGuard.buildProtectionJs(
            blockPopups = guardOn || siteLocked,
            blockCrossSiteLinks = siteLocked,
            pageRootDomain = root
        )
        webView.evaluateJavascript(js, null)
    }

    private fun refreshVideoPresence() {
        webView.evaluateJavascript("window.__fireTvHasVideo ? window.__fireTvHasVideo() : false") { raw ->
            if (raw?.contains("true") == true) {
                currentPageHasVideo = true
            }
        }
    }

    private fun scheduleDelayedVideoPresenceCheck() {
        videoCheckRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            videoCheckRunnable = null
            refreshVideoPresence()
        }
        videoCheckRunnable = r
        mainHandler.postDelayed(r, 1500L)
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            if (webView.canGoBack()) {
                lastExplicitNavigationTimeMs = System.currentTimeMillis()
                webView.goBack()
            }
            closeToolbar()
        }
        btnForward.setOnClickListener {
            if (webView.canGoForward()) {
                lastExplicitNavigationTimeMs = System.currentTimeMillis()
                webView.goForward()
            }
            closeToolbar()
        }
        btnReload.setOnClickListener {
            lastExplicitNavigationTimeMs = System.currentTimeMillis()
            webView.reload()
            closeToolbar()
        }
        btnHome.setOnClickListener {
            openHomePanel()
        }
        btnGo.setOnClickListener {
            navigateToInput(urlInput.text.toString())
        }
        urlInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                navigateToInput(urlInput.text.toString())
                true
            } else {
                false
            }
        }
        btnCloseToolbar.setOnClickListener { closeToolbar() }

        btnModeToggle.setOnClickListener {
            toggleScrollMode()
            closeToolbar()
        }
        btnKoreanKeyboard.setOnClickListener {
            closeToolbar()
            openKoreanKeyboardForCurrentPage()
        }
        btnRedirectGuard.setOnClickListener {
            val next = !filterStore.isRedirectGuardEnabled()
            filterStore.setRedirectGuardEnabled(next)
            injectRedirectProtection(webView.url)
            updateUiStates()
            Toast.makeText(
                this,
                if (next) "외부 강제이동 차단 켜짐 (동영상 이탈 방지)" else "외부 강제이동 차단 꺼짐",
                Toast.LENGTH_SHORT
            ).show()
            closeToolbar()
        }
        btnPicker.setOnClickListener {
            closeToolbar()
            startElementPicker()
        }
        btnFilterManager.setOnClickListener {
            closeToolbar()
            openFilterPanel()
        }
        btnVpnManager.setOnClickListener {
            closeToolbar()
            openVpnPanel()
        }
        btnDesktopToggle.setOnClickListener {
            val next = !filterStore.isDesktopMode()
            filterStore.setDesktopMode(next)
            webView.settings.userAgentString = if (next) desktopUserAgent else mobileUserAgent
            updateUiStates()
            webView.reload()
            closeToolbar()
        }
        btnBookmarkAdd.setOnClickListener {
            val currentUrl = webView.url
            if (!currentUrl.isNullOrBlank()) {
                val title = webView.title ?: currentUrl
                bookmarkStore.addBookmark(title, currentUrl)
                renderBookmarks()
                Toast.makeText(this, "즐겨찾기에 추가되었습니다.", Toast.LENGTH_SHORT).show()
            }
            closeToolbar()
        }
        btnCheckUpdate.setOnClickListener {
            closeToolbar()
            openUpdatePanel(autoCheck = true)
        }

        // Home Panel
        btnHomeSearchGo.setOnClickListener {
            navigateToInput(homeSearchInput.text.toString())
        }
        homeSearchInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                navigateToInput(homeSearchInput.text.toString())
                true
            } else {
                false
            }
        }
        btnHomeVpn.setOnClickListener {
            openVpnPanel()
        }
        btnHomeUpdate.setOnClickListener {
            openUpdatePanel(autoCheck = true)
        }
        btnHomeBackup.setOnClickListener {
            openFilterPanel(expandBackup = true)
        }
        btnHomeResumeWeb.setOnClickListener {
            homePanel.visibility = View.GONE
            updateUiStates()
        }

        // In-App Manual Update Panel
        btnCloseUpdatePanel.setOnClickListener {
            updatePanel.visibility = View.GONE
            hideKeyboard()
            updateUiStates()
        }
        btnUpdateCheckNow.setOnClickListener {
            checkForUpdatesNow()
        }
        btnUpdateDownloadInstall.setOnClickListener {
            downloadAndInstallLatestUpdate()
        }
        btnUpdateOpenGithub.setOnClickListener {
            val url = latestReleaseInfo?.releaseUrl ?: appUpdater.getReleasePageUrl()
            updatePanel.visibility = View.GONE
            hideKeyboard()
            navigateToInput(url)
        }
        btnUpdateSaveToken.setOnClickListener {
            val token = updateTokenInput.text.toString().trim()
            appUpdater.setGithubToken(token)
            hideKeyboard()
            Toast.makeText(
                this,
                if (token.isEmpty()) "저장된 GitHub 토큰이 삭제되었습니다." else "GitHub 토큰이 저장되었습니다.",
                Toast.LENGTH_SHORT
            ).show()
            checkForUpdatesNow()
        }

        // External Site Redirect Confirm Bar
        btnRedirectStay.setOnClickListener {
            hideRedirectConfirm()
        }
        btnRedirectBlockDomain.setOnClickListener {
            val prompt = pendingRedirectPrompt
            hideRedirectConfirm()
            val rawHost = prompt?.targetHost
            val domain = RedirectGuard.extractRootDomain(rawHost) ?: rawHost
            if (!domain.isNullOrBlank()) {
                filterStore.addCustomBlockedDomain(domain)
                adBlockEngine.recordBlocked()
                updateModeBadge()
                showVideoOsd("🛡️ $domain 영구 차단 등록됨")
                Toast.makeText(this, "$domain 도메인을 영구 차단했습니다.", Toast.LENGTH_SHORT).show()
            }
        }
        btnRedirectLockSite.setOnClickListener {
            val prompt = pendingRedirectPrompt
            hideRedirectConfirm()
            val host = prompt?.currentHost ?: AdBlockEngine.extractHost(webView.url)
            if (!host.isNullOrBlank()) {
                val root = RedirectGuard.extractRootDomain(host) ?: host
                if (!filterStore.isSiteRedirectLocked(host)) {
                    filterStore.toggleRedirectLockedSite(host)
                }
                injectRedirectProtection(webView.url)
                updateUiStates()
                showVideoOsd("🔒 $root 외부이동 완전잠금 적용됨")
                Toast.makeText(this, "$root 에서 외부 사이트 이동을 모두 차단합니다.", Toast.LENGTH_SHORT).show()
            }
        }
        btnRedirectProceed.setOnClickListener {
            val targetUrl = pendingRedirectPrompt?.targetUrl
            hideRedirectConfirm()
            if (!targetUrl.isNullOrBlank()) {
                lastExplicitNavigationTimeMs = System.currentTimeMillis()
                webView.loadUrl(targetUrl)
            }
        }

        // Element Picker
        btnPickerCancel.setOnClickListener { stopElementPicker() }
        btnPickerConfirmCancel.setOnClickListener {
            pickerConfirmBar.visibility = View.GONE
            pickedInfo = null
            updateUiStates()
        }
        btnBlockSpecific.setOnClickListener {
            val info = pickedInfo ?: return@setOnClickListener
            applySelectorBlock(info.specificSelector)
        }
        btnBlockBroad.setOnClickListener {
            val info = pickedInfo ?: return@setOnClickListener
            applySelectorBlock(info.broadSelector)
        }
        btnExpandParent.setOnClickListener {
            webView.evaluateJavascript("window.__fireTvPickerExpandParent()") { raw ->
                parsePickedInfo(raw)?.let { info ->
                    pickedInfo = info
                    showPickerConfirm(info)
                }
            }
        }
        btnBlockIframeDomain.setOnClickListener {
            val info = pickedInfo ?: return@setOnClickListener
            val iframeHost = AdBlockEngine.extractHost(info.iframeSrc)
            if (iframeHost != null) {
                filterStore.addCustomBlockedDomain(iframeHost)
                if (info.broadSelector.isNotBlank()) {
                    val host = AdBlockEngine.extractHost(webView.url)
                    if (host != null) filterStore.addSelectorRule(host, info.broadSelector)
                }
                Toast.makeText(this, "도메인 차단 추가: $iframeHost", Toast.LENGTH_SHORT).show()
                stopElementPicker()
                injectCosmeticFilters(webView.url)
                webView.reload()
            }
        }

        // Filter Panel
        btnCloseFilterPanel.setOnClickListener {
            filterPanel.visibility = View.GONE
            updateUiStates()
        }
        btnToggleAdBlock.setOnClickListener {
            val next = !filterStore.isAdBlockEnabled()
            filterStore.setAdBlockEnabled(next)
            renderFilterPanel()
            injectCosmeticFilters(webView.url)
            webView.reload()
        }
        btnToggleWhitelist.setOnClickListener {
            val host = AdBlockEngine.extractHost(webView.url)
            if (host != null) {
                val allowed = filterStore.toggleWhitelistSite(host)
                Toast.makeText(
                    this,
                    if (allowed) "$host 광고 허용됨" else "$host 광고 차단 다시 활성화",
                    Toast.LENGTH_SHORT
                ).show()
                renderFilterPanel()
                injectCosmeticFilters(webView.url)
                webView.reload()
            }
        }
        btnToggleRedirectGuard.setOnClickListener {
            val next = !filterStore.isRedirectGuardEnabled()
            filterStore.setRedirectGuardEnabled(next)
            injectRedirectProtection(webView.url)
            renderFilterPanel()
            updateUiStates()
            Toast.makeText(
                this,
                if (next) "외부 강제이동 차단 켜짐" else "외부 강제이동 차단 꺼짐",
                Toast.LENGTH_SHORT
            ).show()
        }
        btnToggleSiteRedirectLock.setOnClickListener {
            val host = AdBlockEngine.extractHost(webView.url)
            if (host != null) {
                val root = RedirectGuard.extractRootDomain(host) ?: host
                val locked = filterStore.toggleRedirectLockedSite(host)
                Toast.makeText(
                    this,
                    if (locked) "$root 외부 사이트 이동 완전 잠금됨" else "$root 외부 이동 잠금 해제됨",
                    Toast.LENGTH_SHORT
                ).show()
                injectRedirectProtection(webView.url)
                renderFilterPanel()
                updateUiStates()
            }
        }
        btnAddCustomDomain.setOnClickListener {
            val dom = customDomainInput.text.toString().trim()
            if (dom.isNotEmpty()) {
                filterStore.addCustomBlockedDomain(dom)
                customDomainInput.setText("")
                renderFilterPanel()
                webView.reload()
            }
        }
        btnFilterBackupToggle.setOnClickListener {
            val show = filterBackupContainer.visibility != View.VISIBLE
            filterBackupContainer.visibility = if (show) View.VISIBLE else View.GONE
            if (show) {
                filterBackupJsonInput.setText(filterStore.exportToJson(bookmarkStore.getBookmarks()))
                focusViewForTv(btnFilterExportFile)
            }
        }
        btnFilterExportFile.setOnClickListener {
            runWithLegacyStoragePermission {
                exportFiltersToFileAndClipboard()
            }
        }
        btnFilterImportFileMerge.setOnClickListener {
            runWithLegacyStoragePermission {
                importFiltersFromDefaultFile(replaceExisting = false)
            }
        }
        btnFilterImportFileReplace.setOnClickListener {
            runWithLegacyStoragePermission {
                importFiltersFromDefaultFile(replaceExisting = true)
            }
        }
        btnFilterImportPicker.setOnClickListener {
            val launched = runCatching {
                openFilterFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            if (launched.isFailure) {
                Toast.makeText(
                    this,
                    "이 Fire TV 기기에는 시스템 파일 선택기가 없습니다. Download/${FilterBackupFileHelper.BACKUP_FILE_NAME} 또는 텍스트 붙여넣기를 이용해 주세요.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        btnFilterPasteClipboard.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clipText = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (clipText.isBlank()) {
                Toast.makeText(this, "클립보드에 복사된 텍스트가 없습니다.", Toast.LENGTH_SHORT).show()
            } else {
                filterBackupJsonInput.setText(clipText)
                filterBackupStatusText.text = "클립보드에서 JSON을 붙여넣었습니다. 아래 버튼으로 병합 또는 덮어쓰기를 실행하세요."
                Toast.makeText(this, "클립보드에서 붙여넣었습니다.", Toast.LENGTH_SHORT).show()
            }
        }
        btnFilterImportTextMerge.setOnClickListener {
            val raw = filterBackupJsonInput.text.toString()
            applyImportedFilterJson(raw, replaceExisting = false, sourceLabel = "JSON 텍스트")
        }
        btnFilterImportTextReplace.setOnClickListener {
            val raw = filterBackupJsonInput.text.toString()
            applyImportedFilterJson(raw, replaceExisting = true, sourceLabel = "JSON 텍스트")
        }

        // Windscribe VPN / Proxy Panel
        btnCloseVpnPanel.setOnClickListener {
            vpnPanel.visibility = View.GONE
            hideKeyboard()
            updateUiStates()
        }
        btnVpnDisconnect.setOnClickListener {
            disconnectVpn(reloadWeb = hasLoadedAnyPage)
        }
        btnVpnProtocolToggle.setOnClickListener {
            selectedProxyProtocol = if (selectedProxyProtocol == ProxyProtocol.SOCKS5) {
                if (vpnPortInput.text.toString() == "1080") vpnPortInput.setText("443")
                ProxyProtocol.HTTP
            } else {
                if (vpnPortInput.text.toString() == "443") vpnPortInput.setText("1080")
                ProxyProtocol.SOCKS5
            }
            btnVpnProtocolToggle.text = selectedProxyProtocol.name
        }
        btnVpnAddServer.setOnClickListener {
            val label = vpnLabelInput.text.toString().trim()
            val host = vpnHostInput.text.toString().trim()
            val port = vpnPortInput.text.toString().trim().toIntOrNull()
                ?: if (selectedProxyProtocol == ProxyProtocol.SOCKS5) 1080 else 443
            val user = vpnUserInput.text.toString().trim()
            val pass = vpnPassInput.text.toString()

            if (host.isEmpty()) {
                Toast.makeText(this, "서버 호스트를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (user.isNotEmpty()) {
                proxyStore.saveDefaultCredentials(user, pass)
            }
            val added = proxyStore.addServer(label, host, port, selectedProxyProtocol, user, pass)
            vpnLabelInput.setText("")
            vpnHostInput.setText("")
            hideKeyboard()
            renderVpnPanel()
            Toast.makeText(this, "${added.countryLabel} 서버가 추가되었습니다.", Toast.LENGTH_SHORT).show()
        }
        btnVpnBulkToggle.setOnClickListener {
            vpnBulkContainer.visibility =
                if (vpnBulkContainer.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        btnVpnBulkImport.setOnClickListener {
            val raw = vpnBulkInput.text.toString()
            val user = vpnUserInput.text.toString().trim().ifEmpty { proxyStore.getDefaultUsername() }
            val pass = vpnPassInput.text.toString().ifEmpty { proxyStore.getDefaultPassword() }
            if (user.isNotEmpty()) {
                proxyStore.saveDefaultCredentials(user, pass)
            }
            val count = proxyStore.importBulkServers(raw, selectedProxyProtocol, user, pass)
            if (count > 0) {
                vpnBulkInput.setText("")
                vpnBulkContainer.visibility = View.GONE
                hideKeyboard()
                renderVpnPanel()
                Toast.makeText(this, "${count}개 국가 서버가 등록되었습니다.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "형식을 확인해 주세요 (예: 일본 | jp.whiskergalaxy.com | 1080)", Toast.LENGTH_SHORT).show()
            }
        }

        setupBuiltInKoreanInputs()
    }

    private fun setupBuiltInKoreanInputs() {
        bindKoreanKeyboardToEditText(
            editText = homeSearchInput,
            title = "홈 검색 / 주소 입력",
            defaultMode = KeyboardMode.KOREAN,
            submitLabel = "이동 / 검색 ↵",
            onSubmitAction = { text -> navigateToInput(text) }
        )
        bindKoreanKeyboardToEditText(
            editText = urlInput,
            title = "주소창 / 한글 검색",
            defaultMode = KeyboardMode.KOREAN,
            submitLabel = "이동 / 검색 ↵",
            onSubmitAction = { text -> navigateToInput(text) }
        )
        bindKoreanKeyboardToEditText(
            editText = customDomainInput,
            title = "차단 도메인 입력",
            defaultMode = KeyboardMode.ENGLISH,
            submitLabel = "도메인 추가 ↵",
            onSubmitAction = { btnAddCustomDomain.performClick() }
        )
        bindKoreanKeyboardToEditText(
            editText = filterBackupJsonInput,
            title = "필터 백업 JSON 입력",
            defaultMode = KeyboardMode.ENGLISH,
            submitLabel = "확인 ↵"
        )
        bindKoreanKeyboardToEditText(
            editText = vpnLabelInput,
            title = "VPN 국가명 입력",
            defaultMode = KeyboardMode.KOREAN,
            submitLabel = "확인 ↵"
        )
        bindKoreanKeyboardToEditText(
            editText = vpnHostInput,
            title = "VPN 서버 호스트",
            defaultMode = KeyboardMode.ENGLISH,
            submitLabel = "확인 ↵"
        )
        bindKoreanKeyboardToEditText(
            editText = vpnPortInput,
            title = "VPN 포트 입력",
            defaultMode = KeyboardMode.ENGLISH,
            submitLabel = "확인 ↵"
        )
        bindKoreanKeyboardToEditText(
            editText = vpnUserInput,
            title = "프록시 Username",
            defaultMode = KeyboardMode.ENGLISH,
            submitLabel = "확인 ↵"
        )
        bindKoreanKeyboardToEditText(
            editText = vpnPassInput,
            title = "프록시 Password",
            defaultMode = KeyboardMode.ENGLISH,
            isPassword = true,
            submitLabel = "확인 ↵"
        )
        bindKoreanKeyboardToEditText(
            editText = vpnBulkInput,
            title = "여러 국가 일괄 입력",
            defaultMode = KeyboardMode.KOREAN,
            submitLabel = "적용 ↵"
        )
        bindKoreanKeyboardToEditText(
            editText = updateTokenInput,
            title = "GitHub 비공개 저장소 토큰",
            defaultMode = KeyboardMode.ENGLISH,
            isPassword = true,
            submitLabel = "확인 ↵"
        )
    }

    private fun bindKoreanKeyboardToEditText(
        editText: EditText,
        title: String,
        defaultMode: KeyboardMode,
        isPassword: Boolean = false,
        submitLabel: String = "확인 ↵",
        onSubmitAction: ((String) -> Unit)? = null
    ) {
        editText.showSoftInputOnFocus = false
        editText.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                editText.showSoftInputOnFocus = false
            }
        }
        editText.setOnClickListener {
            if (!koreanKeyboardOverlay.isOpen() && !editText.showSoftInputOnFocus) {
                openKeyboardForEditText(editText, title, defaultMode, isPassword, submitLabel, onSubmitAction)
            }
        }
        editText.setOnKeyListener { _, keyCode, event ->
            if (!editText.showSoftInputOnFocus) {
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_A -> {
                        if (event.action == KeyEvent.ACTION_UP && !koreanKeyboardOverlay.isOpen()) {
                            openKeyboardForEditText(editText, title, defaultMode, isPassword, submitLabel, onSubmitAction)
                        }
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (event.action == KeyEvent.ACTION_DOWN) {
                            val dir = if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) View.FOCUS_LEFT else View.FOCUS_RIGHT
                            val next = editText.focusSearch(dir)
                            if (next != null && next !== editText) {
                                focusViewForTv(next)
                            }
                        }
                        return@setOnKeyListener true
                    }
                }
            }
            false
        }
    }

    private fun openKeyboardForEditText(
        editText: EditText,
        title: String,
        defaultMode: KeyboardMode,
        isPassword: Boolean,
        submitLabel: String,
        onSubmitAction: ((String) -> Unit)?
    ) {
        hideKeyboard()
        koreanKeyboardOverlay.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        koreanKeyboardOverlay.open(
            KeyboardRequest(
                title = title,
                hint = editText.hint?.toString().orEmpty(),
                initialText = editText.text?.toString().orEmpty(),
                isPassword = isPassword,
                defaultMode = defaultMode,
                submitLabel = submitLabel,
                showApplyButton = onSubmitAction != null,
                showSystemImeButton = true,
                onApply = { text ->
                    editText.setText(text)
                    editText.setSelection(text.length)
                    updateUiStates()
                    focusViewForTv(editText)
                },
                onSubmit = { text ->
                    editText.setText(text)
                    editText.setSelection(text.length)
                    updateUiStates()
                    if (onSubmitAction != null) {
                        onSubmitAction(text)
                    } else {
                        focusViewForTv(editText)
                    }
                },
                onCancel = {
                    updateUiStates()
                    focusViewForTv(editText)
                },
                onSwitchToSystemIme = {
                    updateUiStates()
                    editText.showSoftInputOnFocus = true
                    focusViewForTv(editText)
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
                }
            )
        )
        updateUiStates()
        koreanKeyboardOverlay.focusDefaultKey()
    }

    private fun scheduleWebInputDetection(rx: Float, ry: Float) {
        pendingWebInputCheckRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingWebInputCheckRunnable = null
            if (isOverlayMenuVisible() || customFullscreenView != null || pickerActive) {
                return@Runnable
            }
            webView.evaluateJavascript(WebInputHelper.buildDetectInputAtRatioJs(rx, ry)) { raw ->
                val info = WebInputHelper.parseWebInputInfo(raw) ?: return@evaluateJavascript
                if (!isOverlayMenuVisible() && customFullscreenView == null && !pickerActive) {
                    openKeyboardForWebInput(info)
                }
            }
        }
        pendingWebInputCheckRunnable = runnable
        mainHandler.postDelayed(runnable, 240L)
    }

    private fun openKoreanKeyboardForCurrentPage() {
        if (!hasLoadedAnyPage) {
            openHomePanel()
            openKeyboardForEditText(
                editText = homeSearchInput,
                title = "홈 검색 / 주소 입력",
                defaultMode = KeyboardMode.KOREAN,
                isPassword = false,
                submitLabel = "이동 / 검색 ↵",
                onSubmitAction = { text -> navigateToInput(text) }
            )
            return
        }
        webView.evaluateJavascript(WebInputHelper.buildFindFocusedOrSearchInputJs()) { raw ->
            val info = WebInputHelper.parseWebInputInfo(raw)
            if (info != null) {
                openKeyboardForWebInput(info)
            } else {
                // Fallback: let the user search Google or navigate directly in Korean
                koreanKeyboardOverlay.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                koreanKeyboardOverlay.open(
                    KeyboardRequest(
                        title = "빠른 한글 검색 / 주소 이동",
                        hint = "검색어 또는 웹사이트 주소 입력",
                        initialText = "",
                        defaultMode = KeyboardMode.KOREAN,
                        submitLabel = "검색 / 이동 ↵",
                        showApplyButton = false,
                        showSystemImeButton = false,
                        onApply = { updateUiStates() },
                        onSubmit = { text ->
                            updateUiStates()
                            navigateToInput(text)
                        },
                        onCancel = { updateUiStates() }
                    )
                )
                updateUiStates()
                koreanKeyboardOverlay.focusDefaultKey()
            }
        }
    }

    private fun openKeyboardForWebInput(info: WebInputInfo) {
        hideKeyboard()
        val label = if (info.placeholder.isNotBlank()) {
            "웹 입력 · ${info.placeholder.take(18)}"
        } else {
            "웹페이지 한글 입력"
        }
        koreanKeyboardOverlay.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        koreanKeyboardOverlay.open(
            KeyboardRequest(
                title = label,
                hint = info.placeholder.ifBlank { "웹페이지에 입력할 내용 (한글/영문)" },
                initialText = info.value,
                isPassword = info.isPassword,
                defaultMode = if (info.isPassword) KeyboardMode.ENGLISH else KeyboardMode.KOREAN,
                submitLabel = if (info.isMultiline) "입력 완료 ↵" else "검색 / 전송 ↵",
                showApplyButton = true,
                showSystemImeButton = false,
                onApply = { text ->
                    applyTextToWebInput(text, submitEnter = false)
                    updateUiStates()
                },
                onSubmit = { text ->
                    applyTextToWebInput(text, submitEnter = !info.isMultiline)
                    updateUiStates()
                },
                onCancel = { updateUiStates() }
            )
        )
        updateUiStates()
        koreanKeyboardOverlay.focusDefaultKey()
    }

    private fun applyTextToWebInput(text: String, submitEnter: Boolean) {
        webView.evaluateJavascript(WebInputHelper.buildApplyInputJs(text, submitEnter)) { raw ->
            if (raw?.contains("missing") == true) {
                Toast.makeText(this, "입력 대상을 찾지 못했습니다. 입력창을 다시 눌러 주세요.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun navigateToInput(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        hideKeyboard()
        if (koreanKeyboardOverlay.isOpen()) {
            koreanKeyboardOverlay.close(notifyCancel = false)
        }

        val targetUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }

        hasLoadedAnyPage = true
        cachedCurrentUrl = targetUrl
        lastExplicitNavigationTimeMs = System.currentTimeMillis()
        homePanel.visibility = View.GONE
        toolbarPanel.visibility = View.GONE
        filterPanel.visibility = View.GONE
        vpnPanel.visibility = View.GONE
        updatePanel.visibility = View.GONE
        redirectConfirmBar.visibility = View.GONE
        webView.loadUrl(targetUrl)
        updateUiStates()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun openToolbar() {
        toolbarPanel.visibility = View.VISIBLE
        urlInput.setText(webView.url ?: "")
        updateUiStates()
        focusViewForTv(btnBack)
    }

    private fun closeToolbar() {
        toolbarPanel.visibility = View.GONE
        hideKeyboard()
        updateUiStates()
    }

    private fun openHomePanel() {
        toolbarPanel.visibility = View.GONE
        filterPanel.visibility = View.GONE
        vpnPanel.visibility = View.GONE
        updatePanel.visibility = View.GONE
        redirectConfirmBar.visibility = View.GONE
        stopElementPicker()
        renderBookmarks()
        btnHomeResumeWeb.visibility = if (hasLoadedAnyPage) View.VISIBLE else View.GONE
        homePanel.visibility = View.VISIBLE
        updateUiStates()
        focusViewForTv(homeSearchInput)
    }

    private fun openFilterPanel(expandBackup: Boolean = false) {
        renderFilterPanel()
        if (expandBackup) {
            filterBackupContainer.visibility = View.VISIBLE
            filterBackupJsonInput.setText(filterStore.exportToJson(bookmarkStore.getBookmarks()))
        }
        filterPanel.visibility = View.VISIBLE
        updateUiStates()
        focusViewForTv(if (expandBackup) btnFilterExportFile else btnToggleAdBlock)
    }

    private fun openVpnPanel() {
        if (vpnUserInput.text.isNullOrBlank()) {
            vpnUserInput.setText(proxyStore.getDefaultUsername())
        }
        if (vpnPassInput.text.isNullOrBlank()) {
            vpnPassInput.setText(proxyStore.getDefaultPassword())
        }
        renderVpnPanel()
        vpnPanel.visibility = View.VISIBLE
        updateUiStates()
        focusViewForTv(btnCloseVpnPanel)
    }

    private fun openUpdatePanel(autoCheck: Boolean) {
        updateCurrentVersionText.text =
            "현재 설치된 버전: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) · GitHub: ${AppUpdater.DEFAULT_REPO}"
        if (updateTokenInput.text.isNullOrBlank()) {
            updateTokenInput.setText(appUpdater.getGithubToken())
        }
        updatePanel.visibility = View.VISIBLE
        updateUiStates()
        focusViewForTv(btnUpdateCheckNow)
        if (autoCheck && !isUpdateBusy) {
            checkForUpdatesNow()
        }
    }

    private fun checkForUpdatesNow() {
        if (isUpdateBusy) return
        isUpdateBusy = true
        btnUpdateCheckNow.isEnabled = false
        btnUpdateDownloadInstall.isEnabled = false
        updateProgressBar.visibility = View.VISIBLE
        updateProgressBar.isIndeterminate = true
        updateStatusText.text = "GitHub 최신 릴리스 확인 중..."
        updateNotesText.visibility = View.GONE

        Thread {
            val result = appUpdater.checkForUpdate()
            runOnUiThread {
                isUpdateBusy = false
                btnUpdateCheckNow.isEnabled = true
                updateProgressBar.isIndeterminate = false
                updateProgressBar.visibility = View.GONE

                result.fold(
                    onSuccess = { info ->
                        latestReleaseInfo = info
                        val isNewer = AppUpdater.isNewerVersion(
                            BuildConfig.VERSION_CODE,
                            BuildConfig.VERSION_NAME,
                            info
                        )
                        val commitPart = if (info.commit.isNotBlank()) " (${info.commit})" else ""
                        val buildPart = if (info.versionCode > 0) " · build ${info.versionCode}" else ""
                        updateStatusText.text = if (isNewer) {
                            "새 버전 발견: v${info.versionName}$commitPart$buildPart — 아래 버튼으로 바로 업데이트할 수 있습니다."
                        } else {
                            "현재 최신 버전입니다 (GitHub 최신: v${info.versionName}$commitPart$buildPart). 필요 시 다시 설치할 수 있습니다."
                        }
                        if (info.notes.isNotBlank()) {
                            updateNotesText.text = "변경 내용: ${info.notes}"
                            updateNotesText.visibility = View.VISIBLE
                        }
                        btnUpdateDownloadInstall.isEnabled = true
                        btnUpdateDownloadInstall.text =
                            if (isNewer) "v${info.versionName} 다운로드 및 설치" else "최신 APK 다시 설치"
                        if (isNewer) {
                            focusViewForTv(btnUpdateDownloadInstall)
                        }
                    },
                    onFailure = { err ->
                        latestReleaseInfo = null
                        btnUpdateDownloadInstall.isEnabled = false
                        updateStatusText.text = "업데이트 확인 실패: ${err.message ?: "네트워크 오류"}"
                    }
                )
            }
        }.start()
    }

    private fun downloadAndInstallLatestUpdate() {
        val info = latestReleaseInfo
        if (info == null) {
            Toast.makeText(this, "먼저 [지금 업데이트 확인]을 실행해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }
        if (isUpdateBusy) return
        isUpdateBusy = true
        btnUpdateCheckNow.isEnabled = false
        btnUpdateDownloadInstall.isEnabled = false
        updateProgressBar.visibility = View.VISIBLE
        updateProgressBar.isIndeterminate = false
        updateProgressBar.progress = 0
        updateStatusText.text = "v${info.versionName} APK 다운로드 시작 중..."

        Thread {
            val dlRes = appUpdater.downloadApk(info) { pct, downloaded, total ->
                runOnUiThread {
                    val mbDone = String.format("%.1f", downloaded / (1024.0 * 1024.0))
                    if (pct >= 0 && total > 0L) {
                        val mbTotal = String.format("%.1f", total / (1024.0 * 1024.0))
                        updateProgressBar.isIndeterminate = false
                        updateProgressBar.progress = pct
                        updateStatusText.text = "APK 다운로드 중... ${pct}% (${mbDone}MB / ${mbTotal}MB)"
                    } else {
                        updateProgressBar.isIndeterminate = true
                        updateStatusText.text = "APK 다운로드 중... ${mbDone}MB"
                    }
                }
            }
            runOnUiThread {
                isUpdateBusy = false
                btnUpdateCheckNow.isEnabled = true
                btnUpdateDownloadInstall.isEnabled = true
                updateProgressBar.isIndeterminate = false

                dlRes.fold(
                    onSuccess = { apkFile ->
                        updateProgressBar.progress = 100
                        updateStatusText.text = "다운로드 완료! 설치 화면을 여는 중..."
                        appUpdater.launchApkInstaller(apkFile).onFailure { err ->
                            val msg = err.message ?: "APK 설치 화면을 열지 못했습니다."
                            updateStatusText.text = msg
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    onFailure = { err ->
                        updateProgressBar.visibility = View.GONE
                        val msg = err.message ?: "APK 다운로드에 실패했습니다."
                        updateStatusText.text = "다운로드 실패: $msg"
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    }
                )
            }
        }.start()
    }

    private fun renderVpnPanel() {
        val supported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
        val active = activeVpnProfile
        vpnStatusText.text = when {
            !supported -> "경고: 이 기기의 WebView 버전이 앱 내 프록시 전환(PROXY_OVERRIDE)을 지원하지 않습니다."
            active != null -> "연결됨: ${active.countryLabel} (${active.protocol.name} ${active.host}:${active.port})"
            else -> "현재 상태: 직통 연결 · Windscribe(Config Generator → SOCKS5) 서버를 추가 후 선택하세요."
        }
        btnVpnDisconnect.visibility = if (active != null) View.VISIBLE else View.GONE

        vpnServersContainer.removeAllViews()
        val servers = proxyStore.getServers()
        if (servers.isEmpty()) {
            val empty = TextView(this).apply {
                text = "등록된 Windscribe 서버가 없습니다.\n위 입력란에 국가명·호스트·포트(1080)·전용 ID/PW를 입력해 추가하거나 [여러 국가 일괄등록]을 이용해 보세요."
                setTextColor(getColor(R.color.tv_text_muted))
                textSize = 13f
            }
            vpnServersContainer.addView(empty)
            return
        }

        servers.forEach { server ->
            val isActive = active?.id == server.id
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            val infoTv = TextView(this).apply {
                val badge = if (isActive) "[연결중] " else ""
                text = "$badge${server.countryLabel}  (${server.protocol.name} · ${server.host}:${server.port})"
                setTextColor(getColor(if (isActive) R.color.tv_success else R.color.tv_text))
                textSize = 13.5f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val connectBtn = createTvButton(if (isActive) "사용중" else "선택 연결").apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    activateVpnProfile(server, reloadWeb = hasLoadedAnyPage)
                }
            }
            val testBtn = createTvButton("연결 테스트").apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    Toast.makeText(this@MainActivity, "${server.countryLabel} 연결 확인 중...", Toast.LENGTH_SHORT).show()
                    Thread {
                        val res = LocalProxyRelay.testServerConnectivity(server)
                        runOnUiThread {
                            val msg = res.getOrElse { err -> "연결 실패: ${err.message}" }
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }.start()
                }
            }
            val delBtn = createTvButton("삭제").apply {
                setOnClickListener {
                    if (isActive) disconnectVpn(reloadWeb = false)
                    proxyStore.removeServer(server.id)
                    renderVpnPanel()
                }
            }
            row.addView(infoTv)
            row.addView(connectBtn)
            row.addView(testBtn)
            row.addView(delBtn)
            vpnServersContainer.addView(row)
        }
    }

    private fun activateVpnProfile(profile: ProxyServerProfile, reloadWeb: Boolean) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            Toast.makeText(this, "이 기기의 WebView가 앱 내 프록시 전환을 지원하지 않습니다.", Toast.LENGTH_LONG).show()
            return
        }
        val localPort = proxyRelay.start(profile)
        val proxyConfig = ProxyConfig.Builder()
            .addProxyRule("http://127.0.0.1:$localPort")
            .build()
        ProxyController.getInstance().setProxyOverride(
            proxyConfig,
            Executor { runnable -> runOnUiThread(runnable) }
        ) {
            activeVpnProfile = profile
            proxyStore.setActiveServerId(profile.id)
            updateUiStates()
            if (vpnPanel.visibility == View.VISIBLE) {
                renderVpnPanel()
            }
            Toast.makeText(
                this,
                "VPN 연결됨: ${profile.countryLabel}",
                Toast.LENGTH_SHORT
            ).show()
            if (reloadWeb) {
                webView.reload()
            }
        }
    }

    private fun disconnectVpn(reloadWeb: Boolean) {
        proxyRelay.stop()
        activeVpnProfile = null
        proxyStore.setActiveServerId(null)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride(
                Executor { runnable -> runOnUiThread(runnable) }
            ) {
                updateUiStates()
                if (vpnPanel.visibility == View.VISIBLE) {
                    renderVpnPanel()
                }
                Toast.makeText(this, "VPN 연결이 해제되었습니다 (직통).", Toast.LENGTH_SHORT).show()
                if (reloadWeb) {
                    webView.reload()
                }
            }
        } else {
            updateUiStates()
        }
    }

    private fun renderBookmarks() {
        bookmarksContainer.removeAllViews()
        val bookmarks = bookmarkStore.getBookmarks()
        val rowSize = 3
        bookmarks.chunked(rowSize).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }
            rowItems.forEach { item ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply { marginEnd = dp(10) }
                }
                val openBtn = createTvButton(
                    "${item.title}\n${AdBlockEngine.extractHost(item.url) ?: item.url}"
                ).apply {
                    maxLines = 2
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        dp(68),
                        1f
                    )
                    setOnClickListener { navigateToInput(item.url) }
                }
                val delBtn = createTvButton("✕").apply {
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(68)).apply {
                        marginStart = dp(4)
                    }
                    setOnClickListener {
                        bookmarkStore.removeBookmark(item.url)
                        renderBookmarks()
                    }
                }
                card.addView(openBtn)
                card.addView(delBtn)
                row.addView(card)
            }
            bookmarksContainer.addView(row)
        }
    }

    private fun renderFilterPanel() {
        val enabled = filterStore.isAdBlockEnabled()
        btnToggleAdBlock.text = if (enabled) "광고 차단: 켜짐" else "광고 차단: 꺼짐"

        val redirectGuardOn = filterStore.isRedirectGuardEnabled()
        btnToggleRedirectGuard.text =
            if (redirectGuardOn) "외부 강제이동 차단: 켜짐" else "외부 강제이동 차단: 꺼짐"

        val currentHost = AdBlockEngine.extractHost(webView.url)
        if (currentHost != null) {
            val isWhitelisted = filterStore.isSiteWhitelisted(currentHost)
            btnToggleWhitelist.visibility = View.VISIBLE
            btnToggleWhitelist.text =
                if (isWhitelisted) "$currentHost: 광고 허용 중 (클릭 시 차단)"
                else "$currentHost: 광고 허용하기"

            val root = RedirectGuard.extractRootDomain(currentHost) ?: currentHost
            val isLocked = filterStore.isSiteRedirectLocked(currentHost)
            btnToggleSiteRedirectLock.visibility = View.VISIBLE
            btnToggleSiteRedirectLock.text =
                if (isLocked) "$root: 외부이동 완전잠금 중 (클릭 시 해제)"
                else "$root: 외부이동 완전잠금"
        } else {
            btnToggleWhitelist.visibility = View.GONE
            btnToggleSiteRedirectLock.visibility = View.GONE
        }

        filterRulesContainer.removeAllViews()

        val lockedSites = filterStore.getRedirectLockedSites().sorted()
        if (lockedSites.isNotEmpty()) {
            addSectionLabel("외부이동 완전잠금 사이트 (${lockedSites.size})")
            lockedSites.forEach { site ->
                addRuleRow("사이트 고정: $site (외부 사이트 이동 모두 차단)") {
                    filterStore.removeRedirectLockedSite(site)
                    injectRedirectProtection(webView.url)
                    renderFilterPanel()
                    updateUiStates()
                }
            }
        }

        val customDomains = filterStore.getCustomBlockedDomains().sorted()
        if (customDomains.isNotEmpty()) {
            addSectionLabel("사용자 차단 도메인 (${customDomains.size})")
            customDomains.forEach { domain ->
                addRuleRow("도메인: $domain") {
                    filterStore.removeCustomBlockedDomain(domain)
                    renderFilterPanel()
                }
            }
        }

        val selectorRules = filterStore.getAllSelectorRules()
        if (selectorRules.isNotEmpty()) {
            addSectionLabel("선택 차단한 광고 요소 (${selectorRules.size})")
            selectorRules.forEach { entry ->
                addRuleRow("[${entry.host}]  ${entry.selector}") {
                    filterStore.removeSelectorRule(entry.host, entry.selector)
                    renderFilterPanel()
                    injectCosmeticFilters(webView.url)
                }
            }
        }

        if (lockedSites.isEmpty() && customDomains.isEmpty() && selectorRules.isEmpty()) {
            val empty = TextView(this).apply {
                text = "아직 직접 추가한 차단 규칙이 없습니다.\n웹페이지에서 [메뉴 → 광고 직접 선택 차단]을 눌러 원하는 광고를 클릭해 차단하거나, 위 [외부이동 완전잠금]으로 특정 사이트에서 다른 사이트로 이동하지 못하게 고정할 수 있습니다."
                setTextColor(getColor(R.color.tv_text_muted))
                textSize = 13f
            }
            filterRulesContainer.addView(empty)
        }
    }

    private fun addSectionLabel(label: String) {
        val tv = TextView(this).apply {
            text = label
            setTextColor(getColor(R.color.tv_text))
            textSize = 14f
            setPadding(0, dp(10), 0, dp(6))
        }
        filterRulesContainer.addView(tv)
    }

    private fun addRuleRow(label: String, onDelete: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        val tv = TextView(this).apply {
            text = label
            setTextColor(getColor(R.color.tv_text_muted))
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        }
        val delBtn = createTvButton("삭제").apply {
            setOnClickListener { onDelete() }
        }
        row.addView(tv)
        row.addView(delBtn)
        filterRulesContainer.addView(row)
    }

    private fun startElementPicker() {
        if (!hasLoadedAnyPage) {
            Toast.makeText(this, "먼저 웹페이지를 열어 주세요.", Toast.LENGTH_SHORT).show()
            return
        }
        pickerActive = true
        pickedInfo = null
        scrollMode = false
        cursorOverlay.pickerMode = true
        cursorOverlay.cursorEnabled = true
        pickerHud.visibility = View.VISIBLE
        pickerConfirmBar.visibility = View.GONE

        val script = assets.open("element_picker.js").bufferedReader().use { it.readText() }
        webView.evaluateJavascript(script) {
            hoverPickerAtCursor()
        }
        updateUiStates()
    }

    private fun stopElementPicker() {
        pickerActive = false
        pickedInfo = null
        cursorOverlay.pickerMode = false
        pickerHud.visibility = View.GONE
        pickerConfirmBar.visibility = View.GONE
        webView.evaluateJavascript("if(window.__fireTvPickerCleanup) window.__fireTvPickerCleanup();", null)
        updateUiStates()
    }

    private fun hoverPickerAtCursor() {
        val rx = cursorOverlay.ratioX()
        val ry = cursorOverlay.ratioY()
        webView.evaluateJavascript("window.__fireTvPickerHoverRatio($rx, $ry)") { raw ->
            val info = parsePickedInfo(raw)
            if (info != null) {
                pickerInfoText.text =
                    "광고 선택 모드 · ${info.broadSelector} (${info.matchCount}개) · OK 눌러 선택"
            }
        }
    }

    private fun parsePickedInfo(raw: String?): PickedElementInfo? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return try {
            // evaluateJavascript returns a JSON-encoded string of our JSON.stringify result
            val unquoted = if (raw.startsWith("\"")) JSONObject("{\"v\":$raw}").getString("v") else raw
            if (unquoted == "null") return null
            val obj = JSONObject(unquoted)
            PickedElementInfo(
                tag = obj.optString("tag"),
                specificSelector = obj.optString("specificSelector"),
                broadSelector = obj.optString("broadSelector"),
                matchCount = obj.optInt("matchCount", 1),
                iframeSrc = obj.optString("iframeSrc")
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun showPickerConfirm(info: PickedElementInfo) {
        pickerSelectedText.text =
            "선택된 요소: ${info.broadSelector} (유사 요소 ${info.matchCount}개)"
        val iframeHost = AdBlockEngine.extractHost(info.iframeSrc)
        val pageHost = AdBlockEngine.extractHost(webView.url)
        if (iframeHost != null && iframeHost != pageHost) {
            btnBlockIframeDomain.visibility = View.VISIBLE
            btnBlockIframeDomain.text = "도메인 차단 ($iframeHost)"
        } else {
            btnBlockIframeDomain.visibility = View.GONE
        }
        pickerConfirmBar.visibility = View.VISIBLE
        updateUiStates()
        focusViewForTv(btnBlockBroad)
    }

    private fun applySelectorBlock(selector: String) {
        val host = AdBlockEngine.extractHost(webView.url) ?: "*"
        filterStore.addSelectorRule(host, selector)
        Toast.makeText(this, "차단 규칙 저장됨: $selector", Toast.LENGTH_SHORT).show()
        stopElementPicker()
        injectCosmeticFilters(webView.url)
    }

    private fun toggleScrollMode() {
        scrollMode = !scrollMode
        updateUiStates()
    }

    private fun disableWebViewFocus() {
        webView.isFocusable = false
        webView.isFocusableInTouchMode = false
        webView.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        if (webView.hasFocus()) {
            webView.clearFocus()
        }
    }

    private fun showRedirectConfirm(prompt: NavigationDecision.PromptConfirm) {
        if (redirectConfirmBar.visibility == View.VISIBLE) return
        pendingRedirectPrompt = prompt
        val currentRoot = RedirectGuard.extractRootDomain(prompt.currentHost) ?: prompt.currentHost ?: "현재 사이트"
        val targetRoot = RedirectGuard.extractRootDomain(prompt.targetHost) ?: prompt.targetHost ?: "외부 사이트"
        redirectConfirmTitleText.text = "🛡️ ${prompt.reason}"
        redirectConfirmMessageText.text =
            "현재($currentRoot)에서 외부 사이트($targetRoot)로 이동하려고 합니다. 현재 페이지에 머무르시겠습니까?"
        redirectConfirmUrlText.text = prompt.targetUrl
        btnRedirectBlockDomain.text = "$targetRoot 영구 차단"
        btnRedirectLockSite.text = "$currentRoot 완전잠금"
        redirectConfirmBar.visibility = View.VISIBLE
        updateUiStates()
        focusViewForTv(btnRedirectStay)
    }

    private fun hideRedirectConfirm() {
        pendingRedirectPrompt = null
        redirectConfirmBar.visibility = View.GONE
        updateUiStates()
    }

    private fun activeOverlayContainer(): ViewGroup? {
        return when {
            koreanKeyboardOverlay.isOpen() -> koreanKeyboardOverlay
            redirectConfirmBar.visibility == View.VISIBLE -> redirectConfirmBar
            pickerConfirmBar.visibility == View.VISIBLE -> pickerConfirmBar
            updatePanel.visibility == View.VISIBLE -> updatePanel
            vpnPanel.visibility == View.VISIBLE -> vpnPanel
            filterPanel.visibility == View.VISIBLE -> filterPanel
            toolbarPanel.visibility == View.VISIBLE -> toolbarPanel
            homePanel.visibility == View.VISIBLE -> homePanel
            else -> null
        }
    }

    private fun updateOverlayFocusability() {
        disableWebViewFocus()
        val active = activeOverlayContainer()
        val panels = listOf<ViewGroup>(
            homePanel,
            toolbarPanel,
            pickerConfirmBar,
            filterPanel,
            vpnPanel,
            updatePanel,
            redirectConfirmBar,
            koreanKeyboardOverlay
        )
        panels.forEach { panel ->
            panel.descendantFocusability = if (panel === active) {
                ViewGroup.FOCUS_AFTER_DESCENDANTS
            } else {
                ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
        }
    }

    private fun isDescendantOf(child: View?, parent: ViewGroup): Boolean {
        var cur: View? = child
        while (cur != null) {
            if (cur === parent) return true
            cur = cur.parent as? View
        }
        return false
    }

    private fun focusViewForTv(view: View?): Boolean {
        if (view == null || view.visibility != View.VISIBLE) return false
        return view.requestFocus() || view.requestFocusFromTouch()
    }

    private fun ensureActiveOverlayHasFocus(): Boolean {
        val active = activeOverlayContainer() ?: return false
        updateOverlayFocusability()
        if (isDescendantOf(currentFocus, active)) return true
        return when (active) {
            koreanKeyboardOverlay -> koreanKeyboardOverlay.focusDefaultKey()
            redirectConfirmBar -> focusViewForTv(btnRedirectStay)
            pickerConfirmBar -> focusViewForTv(btnBlockBroad)
            updatePanel -> focusViewForTv(btnUpdateCheckNow) || focusViewForTv(btnCloseUpdatePanel)
            vpnPanel -> focusViewForTv(btnCloseVpnPanel)
            filterPanel -> focusViewForTv(btnToggleAdBlock)
            toolbarPanel -> focusViewForTv(urlInput) || focusViewForTv(btnBack)
            homePanel -> focusViewForTv(homeSearchInput) || focusViewForTv(btnHomeSearchGo) || focusViewForTv(btnHomeVpn)
            else -> false
        }
    }

    private fun updateUiStates() {
        val overlayOpen = homePanel.visibility == View.VISIBLE ||
            toolbarPanel.visibility == View.VISIBLE ||
            filterPanel.visibility == View.VISIBLE ||
            vpnPanel.visibility == View.VISIBLE ||
            updatePanel.visibility == View.VISIBLE ||
            pickerConfirmBar.visibility == View.VISIBLE ||
            redirectConfirmBar.visibility == View.VISIBLE ||
            koreanKeyboardOverlay.isOpen()

        updateOverlayFocusability()
        cursorOverlay.cursorEnabled = !overlayOpen && !scrollMode && customFullscreenView == null
        modeBadge.visibility =
            if (customFullscreenView == null && !koreanKeyboardOverlay.isOpen()) View.VISIBLE else View.GONE
        btnModeToggle.text = if (scrollMode) "모드: 스크롤" else "모드: 커서"
        val currentSiteLocked = filterStore.isSiteRedirectLocked(webView.url ?: cachedCurrentUrl)
        btnRedirectGuard.text = when {
            currentSiteLocked -> "이탈차단: 사이트고정"
            filterStore.isRedirectGuardEnabled() -> "이탈차단: 켜짐"
            else -> "이탈차단: 꺼짐"
        }
        btnDesktopToggle.text =
            if (filterStore.isDesktopMode()) "화면: PC 모드" else "화면: 모바일 모드"
        val vpnLabel = activeVpnProfile?.let { "VPN: ${it.countryLabel}" } ?: "VPN: 꺼짐"
        btnVpnManager.text = vpnLabel
        btnHomeVpn.text = vpnLabel
        updateModeBadge()
    }

    private fun updateModeBadge() {
        val modeLabel = when {
            pickerActive -> "광고 선택 중"
            scrollMode -> "스크롤 모드"
            else -> "커서 모드"
        }
        val blocked = adBlockEngine.getPageBlockedCount()
        val vpnPart = activeVpnProfile?.let { " · VPN:${it.countryLabel}" } ?: ""
        modeBadge.text = "$modeLabel · 차단 ${blocked}건$vpnPart · [메뉴] 도구열기"
    }

    private fun isOverlayMenuVisible(): Boolean {
        return homePanel.visibility == View.VISIBLE ||
            toolbarPanel.visibility == View.VISIBLE ||
            filterPanel.visibility == View.VISIBLE ||
            vpnPanel.visibility == View.VISIBLE ||
            updatePanel.visibility == View.VISIBLE ||
            pickerConfirmBar.visibility == View.VISIBLE ||
            redirectConfirmBar.visibility == View.VISIBLE ||
            koreanKeyboardOverlay.isOpen()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val action = event.action

        // Built-in Korean keyboard takes top priority when open
        if (koreanKeyboardOverlay.isOpen()) {
            if (koreanKeyboardOverlay.handleRemoteKeyEvent(event)) {
                return true
            }
            if (!isDescendantOf(currentFocus, koreanKeyboardOverlay)) {
                koreanKeyboardOverlay.focusDefaultKey()
                if (action == KeyEvent.ACTION_DOWN) return true
            }
            return super.dispatchKeyEvent(event)
        }

        // Fullscreen video remote handling (Back exits, Play/Pause & Rewind/FF control video)
        if (customFullscreenView != null) {
            when (keyCode) {
                KeyEvent.KEYCODE_BACK -> {
                    if (action == KeyEvent.ACTION_UP) hideCustomFullscreenView()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (action == KeyEvent.ACTION_DOWN) toggleFullscreenVideoPlayPause()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND,
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        handleFullscreenSeekKey(keyCode)
                    }
                    return true
                }
            }
        }

        // Menu button toggles top toolbar when browsing
        if (keyCode == KeyEvent.KEYCODE_MENU && action == KeyEvent.ACTION_DOWN) {
            if (pickerActive) {
                stopElementPicker()
                return true
            }
            if (updatePanel.visibility == View.VISIBLE) {
                updatePanel.visibility = View.GONE
                hideKeyboard()
                updateUiStates()
                return true
            }
            if (filterPanel.visibility == View.VISIBLE) {
                filterPanel.visibility = View.GONE
                updateUiStates()
                return true
            }
            if (vpnPanel.visibility == View.VISIBLE) {
                vpnPanel.visibility = View.GONE
                hideKeyboard()
                updateUiStates()
                return true
            }
            if (homePanel.visibility == View.VISIBLE) {
                return true
            }
            if (toolbarPanel.visibility == View.VISIBLE) {
                closeToolbar()
            } else {
                openToolbar()
            }
            return true
        }

        // Play/Pause toggles Cursor Mode <-> Scroll Mode when browsing (not in fullscreen video)
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE &&
            action == KeyEvent.ACTION_DOWN &&
            !isOverlayMenuVisible() &&
            customFullscreenView == null
        ) {
            toggleScrollMode()
            return true
        }

        // Rewind / Fast-Forward for Back / Forward history ONLY when browsing normally
        if (keyCode == KeyEvent.KEYCODE_MEDIA_REWIND &&
            action == KeyEvent.ACTION_DOWN &&
            !isOverlayMenuVisible() &&
            customFullscreenView == null
        ) {
            if (webView.canGoBack()) {
                lastExplicitNavigationTimeMs = System.currentTimeMillis()
                webView.goBack()
            }
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD &&
            action == KeyEvent.ACTION_DOWN &&
            !isOverlayMenuVisible() &&
            customFullscreenView == null
        ) {
            if (webView.canGoForward()) {
                lastExplicitNavigationTimeMs = System.currentTimeMillis()
                webView.goForward()
            }
            return true
        }

        // Back button priority chain
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (action == KeyEvent.ACTION_UP) {
                when {
                    redirectConfirmBar.visibility == View.VISIBLE -> {
                        hideRedirectConfirm()
                        return true
                    }
                    pickerConfirmBar.visibility == View.VISIBLE -> {
                        pickerConfirmBar.visibility = View.GONE
                        pickedInfo = null
                        updateUiStates()
                        return true
                    }
                    pickerActive -> {
                        stopElementPicker()
                        return true
                    }
                    updatePanel.visibility == View.VISIBLE -> {
                        updatePanel.visibility = View.GONE
                        hideKeyboard()
                        updateUiStates()
                        return true
                    }
                    filterPanel.visibility == View.VISIBLE -> {
                        filterPanel.visibility = View.GONE
                        updateUiStates()
                        return true
                    }
                    vpnPanel.visibility == View.VISIBLE -> {
                        vpnPanel.visibility = View.GONE
                        hideKeyboard()
                        updateUiStates()
                        return true
                    }
                    toolbarPanel.visibility == View.VISIBLE -> {
                        closeToolbar()
                        return true
                    }
                    homePanel.visibility == View.VISIBLE -> {
                        if (hasLoadedAnyPage) {
                            homePanel.visibility = View.GONE
                            updateUiStates()
                        } else {
                            finish()
                        }
                        return true
                    }
                    webView.canGoBack() -> {
                        lastExplicitNavigationTimeMs = System.currentTimeMillis()
                        webView.goBack()
                        return true
                    }
                    else -> {
                        openHomePanel()
                        return true
                    }
                }
            }
            return true
        }

        // When any UI panel is visible, guarantee focus is inside the active overlay before D-Pad navigation
        if (isOverlayMenuVisible()) {
            val active = activeOverlayContainer()
            if (active != null && !isDescendantOf(currentFocus, active)) {
                ensureActiveOverlayHasFocus()
                if (action == KeyEvent.ACTION_DOWN) return true
            }
            return super.dispatchKeyEvent(event)
        }

        // Browsing mode: handle D-Pad for Virtual Cursor or Scroll Mode
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    if (scrollMode && !pickerActive) {
                        val scrollAmount = dp(120)
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> webView.scrollBy(0, -scrollAmount)
                            KeyEvent.KEYCODE_DPAD_DOWN -> webView.scrollBy(0, scrollAmount)
                            KeyEvent.KEYCODE_DPAD_LEFT -> webView.scrollBy(-scrollAmount, 0)
                            KeyEvent.KEYCODE_DPAD_RIGHT -> webView.scrollBy(scrollAmount, 0)
                        }
                    } else {
                        val now = System.currentTimeMillis()
                        if (lastDpadKey == keyCode && now - lastDpadTimeMs < 220) {
                            dpadRepeatBoost = (dpadRepeatBoost + 0.35f).coerceAtMost(3.4f)
                        } else {
                            dpadRepeatBoost = 1f
                        }
                        lastDpadKey = keyCode
                        lastDpadTimeMs = now

                        val step = 13f * dpadRepeatBoost
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                cursorOverlay.moveBy(0f, -step)
                                if (cursorOverlay.isNearTopEdge()) webView.scrollBy(0, -dp(55))
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                cursorOverlay.moveBy(0f, step)
                                if (cursorOverlay.isNearBottomEdge()) webView.scrollBy(0, dp(55))
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> cursorOverlay.moveBy(-step, 0f)
                            KeyEvent.KEYCODE_DPAD_RIGHT -> cursorOverlay.moveBy(step, 0f)
                        }

                        if (pickerActive) {
                            hoverPickerAtCursor()
                        }
                    }
                }
                return true
            }

            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A -> {
                if (action == KeyEvent.ACTION_UP) {
                    if (pickerActive) {
                        val rx = cursorOverlay.ratioX()
                        val ry = cursorOverlay.ratioY()
                        webView.evaluateJavascript("window.__fireTvPickerHoverRatio($rx, $ry)") { raw ->
                            val info = parsePickedInfo(raw)
                            if (info != null) {
                                pickedInfo = info
                                showPickerConfirm(info)
                            } else {
                                Toast.makeText(
                                    this,
                                    "선택할 수 있는 영역을 찾지 못했습니다.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    } else {
                        val rx = cursorOverlay.ratioX()
                        val ry = cursorOverlay.ratioY()
                        refreshVideoPresence()
                        webView.evaluateJavascript(WebInputHelper.buildSnapshotActiveElementJs(), null)
                        cursorOverlay.dispatchTapTo(webView)
                        scheduleWebInputDetection(rx, ry)
                    }
                }
                return true
            }
        }

        return super.dispatchKeyEvent(event)
    }

    private fun handleFullscreenSeekKey(keyCode: Int) {
        val dir = if (keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) 1 else -1
        val existingRunnable = pendingSeekRunnable
        if (pendingSeekKey == keyCode && existingRunnable != null) {
            // Second consecutive press within window -> 10s jump
            mainHandler.removeCallbacks(existingRunnable)
            pendingSeekKey = null
            pendingSeekRunnable = null
            seekFullscreenVideo(dir * 10)
            return
        }

        // Cancel any pending opposite-direction seek
        existingRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingSeekKey = null
            pendingSeekRunnable = null
            seekFullscreenVideo(dir * 5)
        }
        pendingSeekKey = keyCode
        pendingSeekRunnable = runnable
        mainHandler.postDelayed(runnable, 300L)
    }

    private fun seekFullscreenVideo(deltaSeconds: Int) {
        val js = """
            (function() {
                function collectVideos(doc, out) {
                    if (!doc) return;
                    var vids = doc.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) out.push(vids[i]);
                    var frames = doc.querySelectorAll('iframe');
                    for (var j = 0; j < frames.length; j++) {
                        try { collectVideos(frames[j].contentDocument, out); } catch (e) {}
                    }
                }
                var list = [];
                collectVideos(document, list);
                if (!list.length) return 'none';
                var target = list[0];
                var bestScore = -1;
                for (var k = 0; k < list.length; k++) {
                    var v = list[k];
                    var r = v.getBoundingClientRect();
                    var area = (r.width || 0) * (r.height || 0);
                    var score = (!v.paused ? 100000000 : 0) + area;
                    if (score > bestScore) { bestScore = score; target = v; }
                }
                var dur = isFinite(target.duration) ? target.duration : Number.MAX_SAFE_INTEGER;
                var next = Math.max(0, Math.min(dur, (target.currentTime || 0) + ($deltaSeconds)));
                target.currentTime = next;
                return 'ok';
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
        val label = if (deltaSeconds < 0) "⏪ ${-deltaSeconds}초 뒤로" else "⏩ +${deltaSeconds}초 앞으로"
        showVideoOsd(label)
    }

    private fun toggleFullscreenVideoPlayPause() {
        val js = """
            (function() {
                function collectVideos(doc, out) {
                    if (!doc) return;
                    var vids = doc.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) out.push(vids[i]);
                    var frames = doc.querySelectorAll('iframe');
                    for (var j = 0; j < frames.length; j++) {
                        try { collectVideos(frames[j].contentDocument, out); } catch (e) {}
                    }
                }
                var list = [];
                collectVideos(document, list);
                if (!list.length) return 'none';
                var target = list[0];
                var bestArea = -1;
                for (var k = 0; k < list.length; k++) {
                    var r = list[k].getBoundingClientRect();
                    var area = (r.width || 0) * (r.height || 0);
                    if (area > bestArea) { bestArea = area; target = list[k]; }
                }
                if (target.paused) { target.play(); return 'play'; }
                else { target.pause(); return 'pause'; }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js) { raw ->
            val msg = when {
                raw?.contains("play") == true -> "▶ 재생"
                raw?.contains("pause") == true -> "⏸ 일시정지"
                else -> return@evaluateJavascript
            }
            showVideoOsd(msg)
        }
    }

    private fun showVideoOsd(message: String) {
        hideOsdRunnable?.let { mainHandler.removeCallbacks(it) }
        videoOsdText.text = message
        videoOsdText.visibility = View.VISIBLE
        val r = Runnable { videoOsdText.visibility = View.GONE }
        hideOsdRunnable = r
        mainHandler.postDelayed(r, 1200L)
    }

    private fun hideCustomFullscreenView() {
        pendingSeekRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSeekKey = null
        pendingSeekRunnable = null
        hideOsdRunnable?.let { mainHandler.removeCallbacks(it) }
        videoOsdText.visibility = View.GONE
        customFullscreenView?.let { fullscreenContainer.removeView(it) }
        customFullscreenView = null
        customFullscreenCallback?.onCustomViewHidden()
        customFullscreenCallback = null
        fullscreenContainer.visibility = View.GONE
        cursorOverlay.visibility = View.VISIBLE
        modeBadge.visibility = View.VISIBLE
        updateUiStates()
    }

    private fun runWithLegacyStoragePermission(action: () -> Unit) {
        if (FilterBackupFileHelper.needsLegacyStoragePermission(this)) {
            pendingStorageAction = action
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ),
                REQ_CODE_STORAGE_PERMISSION
            )
        } else {
            action()
        }
    }

    private fun exportFiltersToFileAndClipboard() {
        val bookmarks = bookmarkStore.getBookmarks()
        val json = filterStore.exportToJson(bookmarks)
        filterBackupJsonInput.setText(json)

        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("firetv_browser_filters", json))
        }

        FilterBackupFileHelper.exportToFile(this, json).fold(
            onSuccess = { savedPath ->
                filterBackupStatusText.text =
                    "내보내기 완료(즐겨찾기 ${bookmarks.size}개 포함): $savedPath (클립보드에도 복사됨)"
                Toast.makeText(
                    this,
                    "필터·즐겨찾기(${bookmarks.size}개) 내보내기 완료: $savedPath",
                    Toast.LENGTH_LONG
                ).show()
            },
            onFailure = { err ->
                val msg = err.message ?: "파일 저장 실패"
                filterBackupStatusText.text = "파일 저장 실패 ($msg) — 클립보드 및 아래 텍스트에 백업됨"
                Toast.makeText(this, "파일 저장 실패(클립보드 복사됨): $msg", Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun importFiltersFromDefaultFile(replaceExisting: Boolean) {
        FilterBackupFileHelper.importFromDefaultFile(this).fold(
            onSuccess = { (sourcePath, json) ->
                filterBackupJsonInput.setText(json)
                applyImportedFilterJson(json, replaceExisting, sourcePath)
            },
            onFailure = { err ->
                val msg = err.message ?: "백업 파일을 찾지 못했습니다."
                filterBackupStatusText.text = "불러오기 실패: $msg"
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun applyImportedFilterJson(
        rawJson: String,
        replaceExisting: Boolean,
        sourceLabel: String
    ) {
        filterStore.importFromJson(
            rawJson = rawJson,
            replaceExisting = replaceExisting,
            existingBookmarks = bookmarkStore.getBookmarks(),
            onBookmarksApplied = { importedBookmarks ->
                bookmarkStore.replaceBookmarks(importedBookmarks)
                renderBookmarks()
            }
        ).fold(
            onSuccess = { summary ->
                val modeLabel = if (replaceExisting) "덮어쓰기" else "병합"
                val detail =
                    "불러오기 완료($modeLabel · $sourceLabel): 즐겨찾기 ${summary.bookmarksCount}개, 도메인 ${summary.blockedDomainsCount}개, 선택규칙 ${summary.selectorRulesCount}개, 허용 ${summary.whitelistedSitesCount}개, 잠금 ${summary.lockedSitesCount}개"
                filterBackupStatusText.text = detail
                Toast.makeText(this, detail, Toast.LENGTH_LONG).show()
                renderBookmarks()
                renderFilterPanel()
                injectCosmeticFilters(webView.url)
                injectRedirectProtection(webView.url)
                updateUiStates()
                if (hasLoadedAnyPage) {
                    webView.reload()
                }
            },
            onFailure = { err ->
                val msg = err.message ?: "JSON 형식을 확인해 주세요."
                filterBackupStatusText.text = "불러오기 실패: $msg"
                Toast.makeText(this, "불러오기 실패: $msg", Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun createTvButton(label: String): Button {
        return Button(this).apply {
            text = label
            setBackgroundResource(R.drawable.btn_tv_bg)
            setTextColor(getColor(R.color.tv_text))
            textSize = 13f
            isAllCaps = false
            isFocusable = true
            isClickable = true
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    companion object {
        private const val REQ_CODE_STORAGE_PERMISSION = 4001
    }
}
