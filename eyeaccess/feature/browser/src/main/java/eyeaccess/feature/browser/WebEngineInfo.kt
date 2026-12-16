package eyeaccess.feature.browser

import android.content.Context
import androidx.webkit.WebViewCompat

/**
 * Which Android System WebView shows the pages, for the About screen (ARCHITECTURE §11,
 * diagnostics): pages behave as that version's engine makes them, and it updates itself
 * separately from EyeAccess, so device test results record it.
 */
object WebEngineInfo {

    /**
     * The WebView package and its version, such as "com.google.android.webview 133.0.6943.137";
     * null when the device has no usable WebView package. Reads the package information only:
     * WebView itself is not started.
     */
    fun describe(context: Context): String? = try {
        WebViewCompat.getCurrentWebViewPackage(context)?.let { info ->
            listOfNotNull(info.packageName, info.versionName).joinToString(" ")
        }
    } catch (_: RuntimeException) {
        // The WebView package is being updated or is in an unexpected state.
        null
    }
}
