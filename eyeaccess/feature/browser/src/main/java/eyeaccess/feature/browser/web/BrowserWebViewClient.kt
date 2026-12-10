package eyeaccess.feature.browser.web

import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.SafeBrowsingResponseCompat
import androidx.webkit.WebResourceErrorCompat
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewFeature
import eyeaccess.core.engine.browser.BlockReason
import eyeaccess.core.engine.browser.NavigationDecision
import eyeaccess.core.engine.browser.NavigationPolicy

/**
 * The browser's WebViewClient (ARCHITECTURE §11):
 *
 * - every navigation a page starts (a link, a form, a script or a server redirect) passes the
 *   navigation policy first (ADR-030); app-started loads are checked before `loadUrl`;
 * - a certificate error is always refused with `cancel()`; there is no way to continue (the
 *   source audit TP-PRIV-05 fails on any `proceed(` call);
 * - a Safe Browsing hit goes back to safety without sending a report;
 * - a renderer crash or kill is survived: the tab replaces its WebView.
 *
 * Nothing about a page is logged here. Every callback runs on the main thread.
 */
internal class BrowserWebViewClient(private val listener: Listener) : WebViewClientCompat() {

    /** What the tab is told. Addresses passed here are for the tab's state only. */
    interface Listener {
        /** The policy allowed a main-frame navigation the page started (including a redirect). */
        fun onMainFrameNavigation(url: String)

        /** The policy refused a main-frame navigation; frames inside the page are refused silently. */
        fun onNavigationBlocked(reason: BlockReason, scheme: String?)

        fun onPageStarted(url: String?)

        fun onPageFinished(url: String?)

        /** The back and forward list may have changed. */
        fun onHistoryChanged()

        /** A certificate error was refused. [url] is the address of the failing resource. */
        fun onCertificateError(url: String?, primaryError: Int)

        /** The main page could not be loaded; [errorCode] is a WebViewClient ERROR_ constant. */
        fun onMainFrameError(errorCode: Int)

        /** Safe Browsing blocked the page or something in it, and WebView went back to safety. */
        fun onSafeBrowsingBlocked()

        /** The renderer of [view] crashed ([crashed]) or was stopped by the system; [view] is unusable. */
        fun onRendererGone(view: WebView, crashed: Boolean)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val mainFrame = request.isForMainFrame
        return when (val decision = NavigationPolicy.forNavigation(request.url.toString(), mainFrame)) {
            is NavigationDecision.Allow -> {
                if (mainFrame) listener.onMainFrameNavigation(decision.url)
                false
            }
            is NavigationDecision.Block -> {
                if (mainFrame) listener.onNavigationBlocked(decision.reason, decision.scheme)
                true
            }
        }
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        listener.onPageStarted(url)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        listener.onPageFinished(url)
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        listener.onHistoryChanged()
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        listener.onCertificateError(error.url, error.primaryError)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceErrorCompat) {
        if (!request.isForMainFrame) return
        val code = if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_RESOURCE_ERROR_GET_CODE)) {
            error.errorCode
        } else {
            WebViewClient.ERROR_UNKNOWN
        }
        listener.onMainFrameError(code)
    }

    override fun onSafeBrowsingHit(
        view: WebView,
        request: WebResourceRequest,
        threatType: Int,
        callback: SafeBrowsingResponseCompat,
    ) {
        // Never with reporting: a report would send details of the page to Google (ADR-032).
        when {
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_RESPONSE_BACK_TO_SAFETY) ->
                callback.backToSafety(false)
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_RESPONSE_SHOW_INTERSTITIAL) ->
                callback.showInterstitial(false)
        }
        listener.onSafeBrowsingBlocked()
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        listener.onRendererGone(view, detail.didCrash())
        // Handled: the tab destroys this WebView and makes a new one, so the app keeps running.
        return true
    }
}
