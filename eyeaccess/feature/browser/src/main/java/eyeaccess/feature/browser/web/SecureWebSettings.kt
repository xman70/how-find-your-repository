package eyeaccess.feature.browser.web

import android.annotation.SuppressLint
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewMediaIntegrityApiStatusConfig

/**
 * The hardened settings every browser tab's WebView gets (ARCHITECTURE §11). Each
 * value is set explicitly, even where it matches today's default, because several defaults
 * depend on the target SDK or the WebView version (WebSettings reference).
 */
internal object SecureWebSettings {

    // Web pages need JavaScript. Pages can never reach app code: there is no JavaScript bridge
    // (addJavascriptInterface is banned by the source audit, TEST_PLAN TP-PRIV-05 and TP-SEC-03).
    @SuppressLint("SetJavaScriptEnabled")
    fun apply(webView: WebView, safeBrowsing: Boolean) {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        // Many sites keep their state in localStorage. It is cleared by "Clear browsing data"
        // and by Delete all data.
        settings.domStorageEnabled = true

        // No access to the device's files or to other apps' content (TP-SEC-04). allowContentAccess
        // defaults to true, and allowFileAccess to true for target SDKs below 30.
        settings.allowFileAccess = false
        settings.allowContentAccess = false

        // HTTPS pages may not load HTTP parts (TP-SEC-05).
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

        // No pop-up windows: a link that asks for a new window opens in the same tab.
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false

        // Geolocation is on by default; EyeAccess has no location permission and denies it (TP-SEC-06).
        settings.setGeolocationEnabled(false)
        settings.mediaPlaybackRequiresUserGesture = true

        // Pinch-style zoom from the zoom buttons, without the old on-screen zoom controls.
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true

        // Safe Browsing (TP-SEC-07) only when the user turned it on in Settings: it checks pages
        // with a Google service, so it is opt-in (ADR-032). WebView's own default is on.
        settings.safeBrowsingEnabled = safeBrowsing

        // Admins can make WebView open an authentication app for some addresses. That would leave
        // a gaze user in another app, so it is turned off (WebSettingsCompat reference).
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ENTERPRISE_AUTHENTICATION_APP_LINK_POLICY)) {
            WebSettingsCompat.setEnterpriseAuthenticationAppLinkPolicyEnabled(settings, false)
        }

        // WebView's experimental Media Integrity API lets page scripts ask for integrity tokens
        // that can name the app (WebViewMediaIntegrityApiStatusConfig reference). EyeAccess shares
        // nothing about itself or the user with websites beyond what any browser sends (ADR-015),
        // so it is disabled for every site; pages then get an error from it.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEBVIEW_MEDIA_INTEGRITY_API_STATUS)) {
            // Built only after the feature check, as the Builder requires (lint RequiresFeature).
            val disabled = WebViewMediaIntegrityApiStatusConfig.Builder(
                WebViewMediaIntegrityApiStatusConfig.WEBVIEW_MEDIA_INTEGRITY_API_DISABLED,
            ).build()
            WebSettingsCompat.setWebViewMediaIntegrityApiStatus(settings, disabled)
        }

        // No third-party cookies (the default since Android 5.0, set explicitly).
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false)

        // Ask the autofill service to leave page fields alone. Android does not guarantee this
        // (View.setImportantForAutofill reference), so the keyboard still never offers saved data.
        webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    }
}
