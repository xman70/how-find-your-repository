package eyeaccess.feature.browser.session

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

/**
 * Deletes what WebView keeps for the sites the user visited: cookies, the network cache and
 * site storage (ARCHITECTURE §11, "Clear browsing data", and Delete all data).
 *
 * With a WebView that supports it, this is one call, `WebStorageCompat.deleteBrowsingData`
 * ("network cache, cookies, and any JavaScript-readable storage"); otherwise the older calls are
 * made one by one. Main thread only; close the tabs first.
 */
internal object BrowsingDataCleaner {

    /** Returns false when WebView is not available, so there was nothing it could clear. */
    suspend fun clear(context: Context): Boolean {
        return try {
            val storage = WebStorage.getInstance()
            val cookies = CookieManager.getInstance()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    WebStorageCompat.deleteBrowsingData(storage) { continuation.resume(Unit) }
                }
            } else {
                storage.deleteAllData()
                suspendCancellableCoroutine<Unit> { continuation ->
                    cookies.removeAllCookies { continuation.resume(Unit) }
                }
                // The cache belongs to the app, not to one WebView; any WebView can clear it.
                val view = WebView(context)
                view.clearCache(true)
                view.destroy()
            }
            cookies.flush()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // AndroidRuntimeException when the WebView package is missing, disabled or being updated.
            false
        }
    }
}
