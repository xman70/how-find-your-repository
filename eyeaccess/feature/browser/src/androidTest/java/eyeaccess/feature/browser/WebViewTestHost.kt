package eyeaccess.feature.browser

import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.engine.browser.PageElement
import eyeaccess.core.engine.browser.PageElementParser
import eyeaccess.core.engine.browser.PageElements
import eyeaccess.feature.browser.web.PageScripts
import eyeaccess.feature.browser.web.SecureWebSettings
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Log tag for measurements; CI prints these lines in the job log. Never page content from the web. */
internal const val TEST_TAG = "EyeAccessTest"

internal fun logResult(message: String) {
    Log.i(TEST_TAG, message)
}

/** Whether the phone's own keyboard is open, as Android itself reports it. */
internal fun phoneKeyboardShown(): Boolean {
    val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("dumpsys input_method")
    val report = ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().decodeToString() }
    check("mInputShown=" in report) { "Android's report does not say whether its keyboard is open" }
    return "mInputShown=true" in report
}

/** Runs [block] on the main thread and returns its result, or throws what it threw. */
internal fun <T> onMain(block: () -> T): T {
    var outcome: Result<T>? = null
    InstrumentationRegistry.getInstrumentation().runOnMainSync { outcome = runCatching(block) }
    return checkNotNull(outcome).getOrThrow()
}

/** Polls [condition] every 50 ms; false if it is still false after [timeoutMillis]. */
internal fun waitUntil(timeoutMillis: Long, condition: () -> Boolean): Boolean {
    val deadline = SystemClock.uptimeMillis() + timeoutMillis
    while (!condition()) {
        if (SystemClock.uptimeMillis() > deadline) return false
        Thread.sleep(50)
    }
    return true
}

/**
 * Records what a WebView asks its client, and lets nothing leave the page unless [allow] says so.
 * Certificate errors are always cancelled, here as in the app: never `proceed()`.
 */
internal class RecordingWebViewClient : WebViewClient() {

    data class Navigation(val url: String, val mainFrame: Boolean, val gesture: Boolean, val redirect: Boolean)

    val navigations = CopyOnWriteArrayList<Navigation>()
    val sslErrors = CopyOnWriteArrayList<Int>()
    val mainFrameErrors = CopyOnWriteArrayList<Int>()
    val finishedUrls = CopyOnWriteArrayList<String>()

    @Volatile
    var allow: (Uri) -> Boolean = { false }

    fun reset() {
        navigations.clear()
        sslErrors.clear()
        mainFrameErrors.clear()
        finishedUrls.clear()
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        navigations += Navigation(request.url.toString(), request.isForMainFrame, request.hasGesture(), request.isRedirect)
        return !allow(request.url)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        finishedUrls += url.orEmpty()
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        sslErrors += error.primaryError
        handler.cancel()
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) mainFrameErrors += error.errorCode
    }
}

/**
 * A WebView with the browser's hardened settings ([SecureWebSettings]) in [TestHostActivity],
 * and the helpers the WebView tests share: load, run a script, tap, list the page's elements.
 */
internal class WebViewTestHost private constructor(
    private val scenario: ActivityScenario<TestHostActivity>,
    val webView: WebView,
    val client: RecordingWebViewClient,
) : AutoCloseable {

    /**
     * Loads [html] as if it came from [baseUrl], and waits until it has been painted twice. The
     * page shown before is marked first: loading the same page again must not count as loaded
     * while the old one is still there, whose `r7.painted` is already true.
     */
    fun loadTestPage(html: String, baseUrl: String = TEST_ORIGIN) {
        client.reset()
        evaluate("window.__eyeaccessOldPage = true")
        onMain { webView.loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null) }
        check(
            waitUntil(PAGE_TIMEOUT_MILLIS) {
                evaluate("!window.__eyeaccessOldPage && !!(window.r7 && window.r7.painted)") == "true"
            },
        ) { "The test page did not load" }
    }

    /**
     * Loads [url] and waits until the main frame has finished loading, or a certificate or
     * network error has been reported; false if neither happened in time.
     */
    fun loadUrl(url: String): Boolean {
        client.reset()
        onMain { webView.loadUrl(url) }
        return waitUntil(PAGE_TIMEOUT_MILLIS) {
            client.finishedUrls.isNotEmpty() || client.sslErrors.isNotEmpty() || client.mainFrameErrors.isNotEmpty()
        }
    }

    /** Runs [script] in the page; returns its result as JSON text ("null" for nothing). */
    fun evaluate(script: String): String? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<String?>(null)
        onMain {
            webView.evaluateJavascript(script) { value ->
                result.set(value)
                latch.countDown()
            }
        }
        check(latch.await(SCRIPT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) { "A page script did not return" }
        return result.get()
    }

    /** Runs a script that returns an object. */
    fun evaluateObject(script: String): JSONObject = JSONObject(checkNotNull(evaluate(script)))

    /** Lists the page's elements with the browser's own script and parser. */
    fun collectElements(): PageElements {
        val width = onMain { webView.width }
        return PageElementParser.parse(evaluate(PageScripts.collectElements(STORE_KEY, width)))
    }

    fun element(elements: PageElements, name: String): PageElement =
        checkNotNull(elements.elements.firstOrNull { it.name == name }) {
            "No element named $name among ${elements.elements.size}"
        }

    /** A finger tap at ([x], [y]) in the WebView's own pixels, sent to the WebView as touch events. */
    fun tap(x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        val down = touchEvent(MotionEvent.ACTION_DOWN, downTime, downTime, x, y)
        onMain { webView.dispatchTouchEvent(down) }
        Thread.sleep(TAP_MILLIS)
        val up = touchEvent(MotionEvent.ACTION_UP, downTime, SystemClock.uptimeMillis(), x, y)
        onMain { webView.dispatchTouchEvent(up) }
    }

    fun tap(element: PageElement) = tap(element.bounds.centerX, element.bounds.centerY)

    /** What the system says about the keyboard; the inset check needs API 30. */
    fun imeState(): String = onMain {
        val imm = webView.context.getSystemService(InputMethodManager::class.java)
        val imeVisible = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            webView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())?.toString() ?: "unknown"
        } else {
            "n/a"
        }
        "imeVisible=$imeVisible immActive=${imm.isActive(webView)} acceptingText=${imm.isAcceptingText}"
    }

    override fun close() {
        onMain {
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        scenario.close()
    }

    private fun touchEvent(action: Int, downTime: Long, eventTime: Long, x: Float, y: Float): MotionEvent {
        val properties = MotionEvent.PointerProperties()
        properties.id = 0
        properties.toolType = MotionEvent.TOOL_TYPE_FINGER
        val coords = MotionEvent.PointerCoords()
        coords.x = x
        coords.y = y
        coords.pressure = 1f
        coords.size = 1f
        return MotionEvent.obtain(
            downTime, eventTime, action, 1, arrayOf(properties), arrayOf(coords),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
    }

    companion object {
        /** The origin test pages are loaded as. The client cancels every navigation, so nothing reaches it. */
        const val TEST_ORIGIN = "https://eyeaccess.test/"

        /** The page property that holds the element tokens (PageScripts). */
        const val STORE_KEY = "__eyeaccess_test_store"

        private const val PAGE_TIMEOUT_MILLIS = 15_000L
        private const val SCRIPT_TIMEOUT_MILLIS = 5_000L
        private const val TAP_MILLIS = 60L

        fun start(): WebViewTestHost {
            val scenario = ActivityScenario.launch(TestHostActivity::class.java)
            val client = RecordingWebViewClient()
            var created: WebView? = null
            scenario.onActivity { activity ->
                val webView = WebView(activity)
                SecureWebSettings.apply(webView, safeBrowsing = false)
                webView.webViewClient = client
                activity.container.addView(
                    webView,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                )
                created = webView
            }
            val webView = checkNotNull(created)
            check(waitUntil(PAGE_TIMEOUT_MILLIS) { onMain { webView.width > 0 && webView.height > 0 } }) {
                "The WebView was not laid out"
            }
            return WebViewTestHost(scenario, webView, client)
        }
    }
}
