package eyeaccess.feature.browser.session

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import eyeaccess.core.engine.browser.BlockReason
import eyeaccess.core.engine.browser.DisplayText
import eyeaccess.core.engine.browser.NavigationDecision
import eyeaccess.core.engine.browser.NavigationPolicy
import eyeaccess.feature.browser.web.BrowserChromeClient
import eyeaccess.feature.browser.web.BrowserWebViewClient
import eyeaccess.feature.browser.web.PageActions
import eyeaccess.feature.browser.web.PageDialog
import eyeaccess.feature.browser.web.SecureWebSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * One browser tab: a hardened WebView (ARCHITECTURE §11) and what the screen shows about it.
 *
 * The back and forward list lives only in the WebView's memory; nothing about the tab is
 * stored or logged (ADR-015). When the renderer crashes or is stopped, the WebView is destroyed
 * and replaced, and the user decides whether to reload (an automatic reload could crash again).
 *
 * Main thread only.
 *
 * @property beforeOwnTap to be called before the app itself taps the page ([PageActions]).
 */
internal class BrowserTab(
    val id: Long,
    private val context: Context,
    val beforeOwnTap: () -> Unit,
    private val safeBrowsing: () -> Boolean,
) : BrowserWebViewClient.Listener, BrowserChromeClient.Listener {

    private val mutableState = MutableStateFlow(TabState(id))
    val state: StateFlow<TabState> = mutableState.asStateFlow()

    /** The tab's WebView; null when Android System WebView is not available. */
    var webView: WebView? = createWebView()
        private set

    /** The actions on this tab's pages; one per tab, so its token store keeps one name. */
    val actions: PageActions by lazy { PageActions(this) }

    private var destroyed = false
    private var dialogsThisPage = 0
    private var lastCertificateError: Int? = null

    /** The address the main frame is loading, from loadUrl, a followed link or a redirect. */
    private var mainFrameUrl: String? = null

    init {
        if (webView == null) mutableState.update { it.copy(notice = BrowserNotice.WebViewUnavailable) }
    }

    /**
     * Opens [url] after checking it with the navigation policy again, so that nothing reaches
     * `loadUrl` unchecked.
     */
    fun load(url: String) {
        val view = webView ?: return showUnavailable()
        when (val decision = NavigationPolicy.forNavigation(url, isMainFrame = true)) {
            is NavigationDecision.Block -> showNotice(BrowserNotice.Blocked(decision.reason))
            is NavigationDecision.Allow -> {
                startNavigation()
                mainFrameUrl = decision.url
                mutableState.update { it.copy(url = decision.url, title = "", loading = true, progress = 0) }
                view.loadUrl(decision.url)
            }
        }
    }

    fun goBack() {
        val view = webView ?: return
        if (view.canGoBack()) {
            startNavigation()
            view.goBack()
        }
    }

    fun goForward() {
        val view = webView ?: return
        if (view.canGoForward()) {
            startNavigation()
            view.goForward()
        }
    }

    /**
     * Reloads the page. A WebView without one has nothing to reload: it is new, because the page's
     * process ended, or its first page was stopped. There the tab's address is opened again.
     */
    fun reload() {
        val view = webView ?: return showUnavailable()
        if (view.url == null) {
            mutableState.value.url?.let(::load)
            return
        }
        startNavigation()
        view.reload()
    }

    fun stopLoading() {
        webView?.stopLoading()
        mutableState.update { it.copy(loading = false) }
    }

    /** Runs [script] in the page; [onResult] gets its JSON result, or null. */
    fun evaluate(script: String, onResult: (String?) -> Unit) {
        val view = webView ?: return onResult(null)
        view.evaluateJavascript(script) { onResult(it) }
    }

    /**
     * Waits up to [timeoutMillis] for the tab's WebView to be on screen again, for example after
     * the keyboard covered the browser. True when it is attached to a window.
     */
    suspend fun awaitAttached(timeoutMillis: Long): Boolean {
        val view = webView ?: return false
        if (view.isAttachedToWindow) return true
        return withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine<Boolean> { continuation ->
                val listener = object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        v.removeOnAttachStateChangeListener(this)
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onViewDetachedFromWindow(v: View) = Unit
                }
                view.addOnAttachStateChangeListener(listener)
                continuation.invokeOnCancellation { view.post { view.removeOnAttachStateChangeListener(listener) } }
            }
        } ?: false
    }

    fun showNotice(notice: BrowserNotice) {
        mutableState.update {
            // Whatever is done on a page fails when its process ends. The notice about that gives the
            // reason and offers Reload, so it stays.
            val saysLess = notice == BrowserNotice.ActionFailed || notice == BrowserNotice.TextNotEntered
            if (saysLess && it.notice is BrowserNotice.RendererGone) it else it.copy(notice = notice)
        }
    }

    fun dismissNotice() {
        mutableState.update { it.copy(notice = null) }
    }

    /** Answers the open page dialog: OK or Leave when [confirm] (with [answer] for a prompt), otherwise Cancel or Stay. */
    fun answerDialog(confirm: Boolean, answer: String? = null) {
        val dialog = mutableState.value.dialog ?: return
        if (confirm) dialog.confirm(answer) else dialog.cancel()
        mutableState.update { it.copy(dialog = null) }
    }

    /** Applies the user's Safe Browsing choice to this tab's WebView (ADR-032). */
    fun setSafeBrowsing(enabled: Boolean) {
        webView?.settings?.safeBrowsingEnabled = enabled
    }

    /** The tab is now the one on screen. */
    fun onShown() {
        webView?.onResume()
    }

    /** The tab is no longer on screen: its page is paused. */
    fun onHidden() {
        webView?.onPause()
    }

    /** Ends the tab: any open dialog is cancelled and the WebView is destroyed. */
    fun destroy() {
        if (destroyed) return
        destroyed = true
        mutableState.value.dialog?.cancel()
        mutableState.update { it.copy(dialog = null) }
        webView?.let(::release)
        webView = null
    }

    // BrowserWebViewClient.Listener

    override fun onMainFrameNavigation(url: String) {
        startNavigation()
        mainFrameUrl = url
    }

    override fun onNavigationBlocked(reason: BlockReason, scheme: String?) {
        showNotice(BrowserNotice.Blocked(reason))
    }

    override fun onPageStarted(url: String?) {
        if (url != null) mainFrameUrl = url
        dialogsThisPage = 0
        mutableState.update { it.copy(url = url ?: it.url, title = "", loading = true) }
        refreshHistory()
    }

    override fun onPageFinished(url: String?) {
        mutableState.update { it.copy(loading = false, progress = 100) }
        refreshHistory()
    }

    override fun onHistoryChanged() {
        refreshHistory()
    }

    override fun onCertificateError(url: String?, primaryError: Int) {
        // Refused already (cancel, never proceed). In the TLS probe no main-frame error followed
        // the refusal (DECISIONS.md ADR-029), so the notice is shown here when the refused
        // address is on the site the main frame is loading; a failing image or script from
        // another site only breaks part of the page.
        lastCertificateError = primaryError
        val loading = mainFrameUrl ?: return
        val host = url?.let(NavigationPolicy::hostOf) ?: return
        if (host == NavigationPolicy.hostOf(loading) && mutableState.value.loading) {
            mutableState.update { it.copy(loading = false, notice = BrowserNotice.CertificateError(CertificateProblem.from(primaryError))) }
        }
    }

    override fun onMainFrameError(errorCode: Int) {
        val shown = mutableState.value.notice
        val notice = when {
            errorCode == WebViewClient.ERROR_UNSAFE_RESOURCE -> BrowserNotice.SafeBrowsingBlocked
            // A certificate notice for this navigation already says why it failed; a later error
            // for the cancelled load must not replace it with a vaguer one.
            shown is BrowserNotice.CertificateError -> shown
            errorCode == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE ->
                BrowserNotice.CertificateError(CertificateProblem.from(lastCertificateError))
            else -> BrowserNotice.LoadFailed(LoadFailure.from(errorCode))
        }
        mutableState.update { it.copy(loading = false, notice = notice) }
    }

    override fun onSafeBrowsingBlocked() {
        showNotice(BrowserNotice.SafeBrowsingBlocked)
    }

    override fun onRendererGone(view: WebView, crashed: Boolean) {
        // A WebView this tab already released (closed, or replaced after an earlier crash) needs nothing more.
        if (view !== webView || destroyed) return
        mutableState.value.dialog?.cancel()
        release(view)
        webView = createWebView()
        mutableState.update {
            TabState(
                id = id,
                url = it.url,
                title = it.title,
                notice = if (webView == null) BrowserNotice.WebViewUnavailable else BrowserNotice.RendererGone(crashed),
                generation = it.generation + 1,
            )
        }
    }

    // BrowserChromeClient.Listener

    override fun onProgress(percent: Int) {
        mutableState.update { it.copy(progress = percent.coerceIn(0, 100), loading = percent < 100) }
    }

    override fun onTitle(title: String?) {
        mutableState.update { it.copy(title = shownTitle(title)) }
    }

    override fun onPermissionRefused() {
        showNotice(BrowserNotice.PermissionRefused)
    }

    override fun onFileUploadRefused() {
        showNotice(BrowserNotice.FileUploadRefused)
    }

    override fun onDialog(dialog: PageDialog): Boolean {
        when {
            destroyed || mutableState.value.dialog != null -> dialog.cancel()
            dialogsThisPage >= MAX_DIALOGS_PER_PAGE -> {
                dialog.cancel()
                showNotice(BrowserNotice.DialogsBlocked)
            }
            else -> {
                dialogsThisPage++
                mutableState.update { it.copy(dialog = dialog) }
            }
        }
        // Always handled here: WebView's own dialogs cannot be operated by gaze.
        return true
    }

    private fun startNavigation() {
        dialogsThisPage = 0
        lastCertificateError = null
        mutableState.update { it.copy(notice = null) }
    }

    /**
     * Takes the page's address and title, and whether a page comes before or after it, from the
     * WebView, which keeps its history in memory only. WebView reports a title only when it
     * changes, so not again after Back, Forward or Reload; its history has every page's title.
     */
    private fun refreshHistory() {
        val view = webView ?: return
        val url = view.url
        val page = view.copyBackForwardList().currentItem?.takeIf { it.url == url }
        mutableState.update {
            it.copy(
                canGoBack = view.canGoBack(),
                canGoForward = view.canGoForward(),
                url = url ?: it.url,
                title = if (page != null) shownTitle(page.title) else it.title,
            )
        }
    }

    /** A page's title as plain text, shortened. */
    private fun shownTitle(title: String?): String = DisplayText.clean(title.orEmpty(), MAX_TITLE_CHARS)

    private fun showUnavailable() {
        showNotice(BrowserNotice.WebViewUnavailable)
    }

    private fun createWebView(): WebView? = try {
        WebView(context).also { view ->
            SecureWebSettings.apply(view, safeBrowsing())
            view.webViewClient = BrowserWebViewClient(this)
            view.webChromeClient = BrowserChromeClient(this)
            view.setDownloadListener { _, _, _, _, _ -> showNotice(BrowserNotice.DownloadRefused) }
        }
    } catch (_: RuntimeException) {
        // AndroidRuntimeException when the WebView package is missing, disabled or being updated.
        null
    }

    private fun release(view: WebView) {
        (view.parent as? ViewGroup)?.removeView(view)
        view.stopLoading()
        view.destroy()
    }

    companion object {
        const val MAX_TITLE_CHARS = 200

        /** A page may show this many dialogs before further ones are refused until the next page. */
        const val MAX_DIALOGS_PER_PAGE = 3
    }
}
