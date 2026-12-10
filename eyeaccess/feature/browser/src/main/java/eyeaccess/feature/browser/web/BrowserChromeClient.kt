package eyeaccess.feature.browser.web

import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView

/**
 * The browser's WebChromeClient (ARCHITECTURE §11, ADR-032):
 *
 * - camera, microphone and every other web permission is refused, and so is location;
 * - file uploads are refused (not supported in the MVP);
 * - page dialogs are shown by the browser itself, in a form gaze can operate;
 * - console messages are swallowed: returning true keeps them out of the system log, where
 *   WebView would otherwise write them (nothing a page shows is logged, ADR-015).
 *
 * Every callback runs on the main thread.
 */
internal class BrowserChromeClient(private val listener: Listener) : WebChromeClient() {

    interface Listener {
        fun onProgress(percent: Int)

        fun onTitle(title: String?)

        /** A site asked for the camera, microphone, location or another permission, and was refused. */
        fun onPermissionRefused()

        /** A page asked for a file, and was refused. */
        fun onFileUploadRefused()

        /**
         * A page dialog to show. The listener answers it, at once or later, exactly once; it
         * returns false only to let WebView handle the dialog itself, which the browser never does.
         */
        fun onDialog(dialog: PageDialog): Boolean
    }

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        listener.onProgress(newProgress)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        listener.onTitle(title)
    }

    override fun onPermissionRequest(request: PermissionRequest) {
        request.deny()
        listener.onPermissionRefused()
    }

    override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
        callback?.invoke(origin, false, false)
        listener.onPermissionRefused()
    }

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: WebChromeClient.FileChooserParams?,
    ): Boolean {
        filePathCallback?.onReceiveValue(null)
        listener.onFileUploadRefused()
        return true
    }

    override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean =
        listener.onDialog(PageDialog.alert(message, result))

    override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean =
        listener.onDialog(PageDialog.confirm(message, result))

    override fun onJsPrompt(
        view: WebView,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult,
    ): Boolean = listener.onDialog(PageDialog.prompt(message, defaultValue, result))

    override fun onJsBeforeUnload(view: WebView, url: String?, message: String?, result: JsResult): Boolean =
        listener.onDialog(PageDialog.leavePage(message, result))

    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
}
