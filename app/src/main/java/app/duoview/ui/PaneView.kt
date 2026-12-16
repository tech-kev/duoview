package app.duoview.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import app.duoview.R
import app.duoview.config.ConfigSchema
import app.duoview.config.PaneConfig
import app.duoview.config.PaneUiConfig
import app.duoview.config.Side
import app.duoview.config.ToolbarMode
import app.duoview.logic.Backoff
import app.duoview.logic.RetryCounter
import app.duoview.logic.UrlInput
import app.duoview.logic.UserAgents
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Eine Bildschirmhälfte: WebView plus Werkzeugleiste, Fortschritt, Fehler-Overlay und Platzhalter.
 *
 * Fehlerlogik: [failed] wird nur durch eigene Ladeaufrufe zurückgesetzt. Ein onPageFinished ohne
 * Fehler seit dem letzten eigenen Aufruf gilt als Erfolg. Das ist unabhängig davon, in welcher
 * Reihenfolge die WebView onPageStarted/onReceivedError meldet.
 */
@SuppressLint("ViewConstructor")
class PaneView(context: Context, val side: Side) : FrameLayout(context) {

    interface Host {
        fun openSettings()
        fun reloadAll()
        fun onPaneTouched(pane: PaneView)
        fun onZoomChanged(side: Side, zoom: Int)
    }

    var host: Host? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val webContainer: FrameLayout
    private val placeholder: View
    private val placeholderLabel: TextView
    private val progress: ProgressBar
    private val errorOverlay: View
    private val errorTitle: TextView
    private val errorMessage: TextView
    private val errorCountdown: TextView
    private val toolbar: View
    private val toolbarLabel: TextView
    private val handleView: ImageView
    private val backButton: ImageButton
    private val forwardButton: ImageButton

    private var webView: WebView? = null
    private var config = PaneConfig()
    private var ui = PaneUiConfig()
    private var active = false

    private val retry = RetryCounter(Backoff(initialMs = 5_000, maxMs = 60_000))
    private val crashRetry = RetryCounter(Backoff(initialMs = 1_000, maxMs = 30_000))
    private var failed = false
    private var failingUrl: String? = null
    private var retryAt = 0L
    private var hardReloadPending = false
    private var authAttempts = 0
    private var pendingZoom: Int? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_pane, this, true)
        webContainer = findViewById(R.id.web_container)
        placeholder = findViewById(R.id.placeholder)
        placeholderLabel = findViewById(R.id.placeholder_label)
        progress = findViewById(R.id.progress)
        errorOverlay = findViewById(R.id.error_overlay)
        errorTitle = findViewById(R.id.error_title)
        errorMessage = findViewById(R.id.error_message)
        errorCountdown = findViewById(R.id.error_countdown)
        toolbar = findViewById(R.id.toolbar)
        toolbarLabel = findViewById(R.id.tb_label)
        handleView = findViewById(R.id.handle)
        backButton = findViewById(R.id.tb_back)
        forwardButton = findViewById(R.id.tb_forward)

        // Griff in der äußeren unteren Ecke, damit er nicht am Trennbalken klebt.
        (handleView.layoutParams as LayoutParams).gravity =
            Gravity.BOTTOM or if (side == Side.LEFT) Gravity.START else Gravity.END

        findViewById<View>(R.id.placeholder_settings).setOnClickListener { host?.openSettings() }
        findViewById<View>(R.id.error_retry).setOnClickListener { retryNow() }
        handleView.setOnClickListener { showToolbar() }

        toolbarAction(R.id.tb_back) { webView?.takeIf { it.canGoBack() }?.let { prepareOwnLoad(); it.goBack() } }
        toolbarAction(R.id.tb_forward) { webView?.takeIf { it.canGoForward() }?.let { prepareOwnLoad(); it.goForward() } }
        toolbarAction(R.id.tb_reload) { reload() }
        toolbarAction(R.id.tb_hard_reload) { hardReload() }
        toolbarAction(R.id.tb_home) { loadHome() }
        toolbarAction(R.id.tb_zoom_out) { changeZoom(-10) }
        toolbarAction(R.id.tb_zoom_in) { changeZoom(+10) }
        toolbarAction(R.id.tb_reload_all) { host?.reloadAll() }
        toolbarAction(R.id.tb_settings) { host?.openSettings() }
        toolbarAction(R.id.tb_close, keepOpen = false) { hideToolbar() }
    }

    private val displayLabel: String
        get() = config.label.ifBlank {
            context.getString(if (side == Side.LEFT) R.string.side_left else R.string.side_right)
        }

    // ---- Konfiguration -------------------------------------------------------------------

    fun applyConfig(newConfig: PaneConfig, newUi: PaneUiConfig) {
        val old = config
        config = newConfig
        ui = newUi
        pendingZoom = null
        toolbarLabel.text = displayLabel
        placeholderLabel.text = displayLabel
        applyToolbarMode()
        schedulePeriodicReload()

        if (newConfig.url.isEmpty()) {
            cancelRetry()
            hideError()
            destroyWebView()
            placeholder.visibility = VISIBLE
            return
        }
        placeholder.visibility = GONE

        val wv = webView
        if (wv == null) {
            if (createWebView() != null) loadHome()
            return
        }
        applyWebSettings(wv)
        when {
            old.url != newConfig.url -> loadHome()
            old.desktopUa != newConfig.desktopUa || old.zoom != newConfig.zoom || old.textZoom != newConfig.textZoom -> reload()
            failed && (old.authUser != newConfig.authUser || old.authPassword != newConfig.authPassword ||
                old.acceptInsecureCerts != newConfig.acceptInsecureCerts) -> retryNow()
        }
    }

    /** Wird von der Activity in onStart/onStop gesetzt; steuert den periodischen Reload. */
    fun setActive(value: Boolean) {
        active = value
        schedulePeriodicReload()
    }

    // ---- WebView-Verwaltung --------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView? {
        val wv = try {
            WebView(context)
        } catch (t: Throwable) {
            // z. B. während eines WebView-Updates oder wenn das Paket fehlt
            Log.e(TAG, "WebView konnte nicht erzeugt werden", t)
            showError(context.getString(R.string.error_webview_title, displayLabel), t.message.orEmpty(), crashRetry.nextDelay())
            return null
        }
        wv.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        applyWebSettings(wv)
        try {
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(wv, true)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "CookieManager nicht verfügbar", t)
        }
        wv.webViewClient = Client()
        wv.webChromeClient = Chrome()
        // Beide Seiten sind gleich wichtig; der Renderer soll nicht bevorzugt gekillt werden.
        wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        webContainer.addView(wv)
        webView = wv
        return wv
    }

    private fun applyWebSettings(wv: WebView) {
        with(wv.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            // Ohne Mehrfenster-Support öffnen target=_blank und window.open im selben Pane.
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            loadsImagesAutomatically = true
            textZoom = config.textZoom
            if (config.desktopUa) {
                userAgentString = UserAgents.toDesktop(defaultUserAgent())
                useWideViewPort = true
                loadWithOverviewMode = true
            } else {
                userAgentString = null
                useWideViewPort = false
                loadWithOverviewMode = false
            }
        }
        // setInitialScale rechnet in physischen Pixeln, daher mit der Dichte multiplizieren.
        val density = resources.displayMetrics.density
        wv.setInitialScale(if (config.zoom == 100) 0 else (config.zoom * density).roundToInt())
    }

    private fun defaultUserAgent(): String? = try {
        WebSettings.getDefaultUserAgent(context)
    } catch (t: Throwable) {
        null
    }

    private fun destroyWebView() {
        val wv = webView ?: return
        webView = null
        try {
            webContainer.removeView(wv)
            wv.stopLoading()
            wv.webChromeClient = null
            wv.destroy()
        } catch (t: Throwable) {
            Log.w(TAG, "WebView-Aufräumen fehlgeschlagen", t)
        }
    }

    fun destroy() {
        mainHandler.removeCallbacksAndMessages(null)
        destroyWebView()
    }

    // ---- Laden ---------------------------------------------------------------------------

    private fun prepareOwnLoad() {
        failed = false
        authAttempts = 0
        if (errorOverlay.visibility == VISIBLE) errorCountdown.setText(R.string.error_loading)
    }

    fun loadHome() {
        if (config.url.isEmpty()) return
        val wv = webView ?: createWebView() ?: return
        cancelRetry()
        failingUrl = null
        prepareOwnLoad()
        wv.loadUrl(config.url)
    }

    fun reload() {
        if (config.url.isEmpty()) return
        val wv = webView
        if (wv == null || failed) {
            retryNow()
            return
        }
        prepareOwnLoad()
        if (wv.url.isNullOrEmpty() || wv.url == "about:blank") wv.loadUrl(config.url) else wv.reload()
    }

    private fun hardReload() {
        val wv = webView ?: return reload()
        wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
        hardReloadPending = true
        reload()
    }

    /** Sofortiger neuer Versuch (Button, Netz zurück, geänderte Zugangsdaten). */
    fun retryNow() {
        cancelRetry()
        val wv = webView ?: createWebView() ?: return
        val target = failingUrl ?: wv.url?.takeIf { it.isNotEmpty() && it != "about:blank" } ?: config.url
        prepareOwnLoad()
        if (target == wv.url) wv.reload() else wv.loadUrl(target)
    }

    fun onNetworkAvailable() {
        if (!failed || config.url.isEmpty()) return
        retry.reset()
        retryNow()
    }

    fun goBack(): Boolean {
        val wv = webView ?: return false
        if (!wv.canGoBack()) return false
        prepareOwnLoad()
        wv.goBack()
        return true
    }

    private fun changeZoom(delta: Int) {
        val current = pendingZoom ?: config.zoom
        val zoom = (current + delta).coerceIn(ConfigSchema.ZOOM_MIN, ConfigSchema.ZOOM_MAX)
        if (zoom == current) return
        pendingZoom = zoom
        toolbarLabel.text = context.getString(R.string.zoom_value, zoom)
        // Persistieren; MainActivity ruft (entprellt) applyConfig mit dem neuen Wert auf, das lädt neu.
        host?.onZoomChanged(side, zoom)
    }

    // ---- Fehler und Retry ----------------------------------------------------------------

    private val retryRunnable = Runnable { retryNow() }

    private val countdownRunnable = object : Runnable {
        override fun run() {
            val remaining = retryAt - SystemClock.uptimeMillis()
            if (remaining <= 0) return
            errorCountdown.text = context.getString(R.string.error_countdown, ceil(remaining / 1000.0).toInt())
            mainHandler.postDelayed(this, 1_000)
        }
    }

    private fun onLoadFailed(url: String?, message: String) {
        failed = true
        failingUrl = url ?: failingUrl
        progress.visibility = GONE
        if (retryAt > SystemClock.uptimeMillis()) {
            // Für diesen Ladevorgang läuft schon ein Countdown (z. B. Netz- und HTTP-Fehler zugleich).
            errorMessage.text = message
            return
        }
        val delay = if (ui.autoReloadOnError) retry.nextDelay() else -1
        showError(context.getString(R.string.error_title, displayLabel), message, delay)
    }

    /** [delayMs] < 0: kein automatischer Retry. */
    private fun showError(title: String, message: String, delayMs: Long) {
        cancelRetry()
        errorTitle.text = title
        errorMessage.text = message
        errorOverlay.visibility = VISIBLE
        if (delayMs >= 0) {
            retryAt = SystemClock.uptimeMillis() + delayMs
            mainHandler.postDelayed(retryRunnable, delayMs)
            countdownRunnable.run()
        } else {
            errorCountdown.setText(R.string.error_no_auto_reload)
        }
    }

    private fun hideError() {
        errorOverlay.visibility = GONE
    }

    private fun cancelRetry() {
        retryAt = 0
        mainHandler.removeCallbacks(retryRunnable)
        mainHandler.removeCallbacks(countdownRunnable)
    }

    private fun onLoadSucceeded() {
        retry.reset()
        crashRetry.reset()
        failingUrl = null
        cancelRetry()
        hideError()
    }

    private fun describe(error: WebResourceError): String {
        val description = error.description?.toString().orEmpty()
        val text = when {
            // Chromium meldet fehlendes Netz als ERROR_HOST_LOOKUP; das wäre als „DNS“ irreführend.
            "INTERNET_DISCONNECTED" in description || "NETWORK_CHANGED" in description -> "Keine Netzwerkverbindung (WLAN prüfen)."
            "ADDRESS_UNREACHABLE" in description -> "Server im Netz nicht erreichbar."
            else -> describeCode(error.errorCode)
        }
        return "$text\n$description"
    }

    private fun describeCode(code: Int): String =
        when (code) {
            WebViewClient.ERROR_HOST_LOOKUP -> "Server nicht gefunden (DNS)."
            WebViewClient.ERROR_CONNECT -> "Verbindung zum Server fehlgeschlagen."
            WebViewClient.ERROR_TIMEOUT -> "Zeitüberschreitung beim Laden."
            WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "TLS-Verbindung fehlgeschlagen."
            WebViewClient.ERROR_IO -> "Netzwerkfehler beim Laden."
            else -> "Ladefehler."
        }

    // ---- Periodischer Reload -------------------------------------------------------------

    private val periodicRunnable = object : Runnable {
        override fun run() {
            if (!failed && webView != null) reload()
            schedulePeriodicReload()
        }
    }

    private fun schedulePeriodicReload() {
        mainHandler.removeCallbacks(periodicRunnable)
        val minutes = config.periodicReloadMin
        if (active && minutes > 0 && config.url.isNotEmpty()) {
            mainHandler.postDelayed(periodicRunnable, minutes * 60_000L)
        }
    }

    // ---- Werkzeugleiste ------------------------------------------------------------------

    private val hideToolbarRunnable = Runnable { hideToolbar() }

    private fun toolbarAction(id: Int, keepOpen: Boolean = true, action: () -> Unit) {
        findViewById<View>(id).setOnClickListener {
            action()
            if (keepOpen) scheduleToolbarHide()
            updateNavButtons()
        }
    }

    private fun applyToolbarMode() {
        mainHandler.removeCallbacks(hideToolbarRunnable)
        val webParams = webContainer.layoutParams as LayoutParams
        when (ui.toolbarMode) {
            ToolbarMode.ALWAYS -> {
                toolbar.visibility = VISIBLE
                handleView.visibility = GONE
                // Leiste verdeckt nichts: die Seite endet über ihr.
                webParams.bottomMargin = resources.getDimensionPixelSize(R.dimen.toolbar_height)
                findViewById<View>(R.id.tb_close).visibility = GONE
            }
            ToolbarMode.AUTO -> {
                toolbar.visibility = GONE
                handleView.visibility = VISIBLE
                webParams.bottomMargin = 0
                findViewById<View>(R.id.tb_close).visibility = VISIBLE
            }
            ToolbarMode.NEVER -> {
                toolbar.visibility = GONE
                handleView.visibility = GONE
                webParams.bottomMargin = 0
            }
        }
        webContainer.layoutParams = webParams
        updateNavButtons()
    }

    private fun showToolbar() {
        if (ui.toolbarMode == ToolbarMode.NEVER) return
        toolbarLabel.text = displayLabel
        toolbar.visibility = VISIBLE
        handleView.visibility = GONE
        updateNavButtons()
        scheduleToolbarHide()
    }

    private fun hideToolbar() {
        if (ui.toolbarMode != ToolbarMode.AUTO) return
        toolbar.visibility = GONE
        handleView.visibility = VISIBLE
    }

    private fun scheduleToolbarHide() {
        mainHandler.removeCallbacks(hideToolbarRunnable)
        if (ui.toolbarMode == ToolbarMode.AUTO) mainHandler.postDelayed(hideToolbarRunnable, ui.toolbarHideMs)
    }

    private fun updateNavButtons() {
        val wv = webView
        backButton.isEnabled = wv?.canGoBack() == true
        backButton.alpha = if (backButton.isEnabled) 1f else 0.35f
        forwardButton.isEnabled = wv?.canGoForward() == true
        forwardButton.alpha = if (forwardButton.isEnabled) 1f else 0.35f
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            host?.onPaneTouched(this)
            if (toolbar.visibility == VISIBLE) scheduleToolbarHide()
        }
        return false
    }

    // ---- WebView-Callbacks ---------------------------------------------------------------

    private inner class Client : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // Nur Web-Inhalte im Pane; intent:, mailto:, market: usw. würden die Anzeige verlassen.
            return when (request.url.scheme?.lowercase()) {
                null, "http", "https", "about", "data", "blob", "javascript" -> false
                else -> {
                    Log.i(TAG, "Blockiere Navigation zu ${request.url}")
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (view !== webView) return
            progress.progress = 0
            progress.visibility = VISIBLE
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (view !== webView) return
            progress.visibility = GONE
            if (hardReloadPending) {
                hardReloadPending = false
                view.settings.cacheMode = WebSettings.LOAD_DEFAULT
            }
            if (!failed) onLoadSucceeded()
            updateNavButtons()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            if (view === webView) updateNavButtons()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (view !== webView || !request.isForMainFrame) return
            onLoadFailed(request.url.toString(), describe(error))
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (view !== webView || !request.isForMainFrame) return
            // 5xx: Server startet neu oder Reverse-Proxy erreicht ihn nicht -> automatisch erneut versuchen.
            if (response.statusCode >= 500) {
                onLoadFailed(request.url.toString(), "Der Server antwortet mit HTTP ${response.statusCode} ${response.reasonPhrase.orEmpty()}".trim())
            }
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            val configuredHost = UrlInput.hostOf(config.url)
            if (config.acceptInsecureCerts && UrlInput.sameHost(error.url, configuredHost)) {
                handler.proceed()
                return
            }
            handler.cancel()
            if (view === webView && UrlInput.sameHost(error.url, configuredHost)) {
                onLoadFailed(error.url, "Zertifikat wird nicht akzeptiert (Fehler ${error.primaryError}). " +
                    "Für selbstsignierte Zertifikate in den Einstellungen „Unsichere Zertifikate akzeptieren“ einschalten.")
            }
        }

        override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String?, realm: String?) {
            val configuredHost = UrlInput.hostOf(config.url)
            if (config.authUser.isNotEmpty() && host != null && host.equals(configuredHost, ignoreCase = true) && authAttempts < 2) {
                authAttempts++
                handler.proceed(config.authUser, config.authPassword)
            } else {
                handler.cancel()
                if (view === webView) {
                    val msg = if (config.authUser.isEmpty()) "Der Server verlangt eine Anmeldung. Zugangsdaten in den Einstellungen hinterlegen."
                    else "Anmeldung abgelehnt. Benutzername und Passwort prüfen."
                    failed = true
                    showError(context.getString(R.string.error_title, displayLabel), msg, -1)
                }
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (view !== webView) {
                // Alte, bereits verworfene Instanz: nur aufräumen.
                try { view.destroy() } catch (_: Throwable) {}
                return true
            }
            val reason = if (detail.didCrash()) "Der Anzeige-Prozess ist abgestürzt." else "Der Anzeige-Prozess wurde wegen Speichermangel beendet."
            Log.w(TAG, "Renderer weg ($side): $reason")
            val lastUrl = view.url?.takeIf { it.isNotEmpty() && it != "about:blank" }
            destroyWebView()
            failed = true
            failingUrl = lastUrl ?: config.url
            progress.visibility = GONE
            showError(context.getString(R.string.error_crashed_title, displayLabel), "$reason Die Seite wird neu aufgebaut.", crashRetry.nextDelay())
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            if (view !== webView) return
            progress.progress = newProgress
            progress.visibility = if (newProgress in 0..99) VISIBLE else GONE
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            request.deny()
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback) {
            callback.invoke(origin, false, false)
        }
    }

    private companion object {
        const val TAG = "DuoView"
    }
}
