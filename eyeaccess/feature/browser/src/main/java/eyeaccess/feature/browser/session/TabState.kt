package eyeaccess.feature.browser.session

import android.net.http.SslError
import android.webkit.WebViewClient
import eyeaccess.core.engine.browser.BlockReason
import eyeaccess.core.model.BookmarkAddResult
import eyeaccess.feature.browser.web.PageDialog

/**
 * What the browser shows about one tab. It holds the page's address and title, which are never
 * logged: [toString] leaves them out (ADR-015).
 *
 * @property url the address of the page shown or being opened, or null for a new tab.
 * @property generation goes up each time the tab's WebView is replaced after a renderer crash, so
 *   the screen knows to attach the new one.
 */
internal data class TabState(
    val id: Long,
    val url: String? = null,
    val title: String = "",
    val progress: Int = 0,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val notice: BrowserNotice? = null,
    val dialog: PageDialog? = null,
    val generation: Int = 0,
) {
    /** There is a page to read and to move: an address is open, and the page's process has not ended. */
    val hasPage: Boolean get() = url != null && notice !is BrowserNotice.RendererGone

    override fun toString(): String =
        "TabState(id=$id, loading=$loading, progress=$progress, notice=$notice, dialog=$dialog, generation=$generation)"
}

/** Something the browser explains to the user, with a way to go on. */
internal sealed interface BrowserNotice {

    /** The navigation policy refused an address (ADR-030). */
    data class Blocked(val reason: BlockReason) : BrowserNotice

    /** A certificate problem: the page was not opened, and cannot be (no way to continue, ARCHITECTURE §11). */
    data class CertificateError(val problem: CertificateProblem) : BrowserNotice

    /** The page could not be loaded, for example without a connection. */
    data class LoadFailed(val cause: LoadFailure) : BrowserNotice

    /** The page's renderer crashed ([crashed]) or was stopped by the system to free memory. */
    data class RendererGone(val crashed: Boolean) : BrowserNotice

    /** Safe Browsing found a threat, and the browser went back to safety. */
    data object SafeBrowsingBlocked : BrowserNotice

    data object DownloadRefused : BrowserNotice

    data object FileUploadRefused : BrowserNotice

    /** A site asked for the camera, microphone, location or another permission. */
    data object PermissionRefused : BrowserNotice

    /** The page kept opening dialogs; further ones are refused until the next page. */
    data object DialogsBlocked : BrowserNotice

    /** The user typed an http:// address and the browser opened https:// instead. */
    data object UpgradedToHttps : BrowserNotice

    /** The user typed words, not an address: there is no search engine (ADR-030). */
    data object NotAnAddress : BrowserNotice

    /** Android System WebView is missing, disabled or being updated. */
    data object WebViewUnavailable : BrowserNotice

    /** The tab limit is reached. */
    data object TooManyTabs : BrowserNotice

    /** What happened when the user bookmarked the page. */
    data class BookmarkSaved(val result: BookmarkAddResult) : BrowserNotice

    /** Only an open https page can be bookmarked. */
    data object BookmarkNotPossible : BrowserNotice

    /** Clear browsing data finished; [cleared] is false when WebView was not available. */
    data class DataCleared(val cleared: Boolean) : BrowserNotice

    /** A link, button or list on the page could not be used: the page may have changed. */
    data object ActionFailed : BrowserNotice

    /** Typed text could not be put into the page's field. */
    data object TextNotEntered : BrowserNotice
}

/** The kinds of certificate problem the browser names. */
internal enum class CertificateProblem {
    /** Expired or not valid yet: WebView reports both as one error, so the device clock may be wrong. */
    DATE,
    WRONG_SITE,
    UNTRUSTED,
    OTHER;

    companion object {
        /**
         * From an [SslError] primary error; null (not known) gives [OTHER]. WebView reports a
         * certificate outside its validity dates as `SSL_DATE_INVALID`, never as `SSL_EXPIRED` or
         * `SSL_NOTYETVALID` (Chromium's `SslUtil.sslErrorFromNetErrorCode`); those two are
         * mapped too, in case another WebView build uses them.
         */
        fun from(primaryError: Int?): CertificateProblem = when (primaryError) {
            SslError.SSL_DATE_INVALID, SslError.SSL_EXPIRED, SslError.SSL_NOTYETVALID -> DATE
            SslError.SSL_IDMISMATCH -> WRONG_SITE
            SslError.SSL_UNTRUSTED -> UNTRUSTED
            else -> OTHER
        }
    }
}

/** The kinds of load failure the browser names. */
internal enum class LoadFailure {
    NO_CONNECTION,
    TIMEOUT,
    OTHER;

    companion object {
        /** From a WebViewClient ERROR_ constant. */
        fun from(errorCode: Int): LoadFailure = when (errorCode) {
            WebViewClient.ERROR_HOST_LOOKUP, WebViewClient.ERROR_CONNECT -> NO_CONNECTION
            WebViewClient.ERROR_TIMEOUT -> TIMEOUT
            else -> OTHER
        }
    }
}
