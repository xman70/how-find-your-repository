package eyeaccess.feature.browser

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.engine.browser.PageElement
import eyeaccess.core.engine.browser.PageElements
import eyeaccess.feature.browser.session.BrowserSession
import eyeaccess.feature.browser.session.BrowserTab
import eyeaccess.feature.browser.session.TabState
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The browser's own session and tab in [TestHostActivity], the tab's WebView shown full screen as
 * the browser screen shows it. Unlike [WebViewTestHost], which holds a bare WebView for the R7
 * spike, everything here is production code: the hardened settings, the WebView and Chrome
 * clients, the navigation policy, the notices and the page actions.
 */
internal class TabTestHost private constructor(
    private val scenario: ActivityScenario<TestHostActivity>,
    private val container: FrameLayout,
    val session: BrowserSession,
) : AutoCloseable {

    /** The tab on screen. Reads two state flows, so any thread may ask. */
    val tab: BrowserTab
        get() = checkNotNull(session.currentTab) { "No tab is open" }

    /** The state of the tab on screen, now. */
    val state: TabState
        get() = tab.state.value

    /**
     * The tab's WebView, attached to the activity as the browser screen attaches it; after a
     * renderer crash this attaches the WebView that replaced the old one.
     */
    fun webView(): WebView = onMain {
        val view = checkNotNull(session.currentTab?.webView) { "The tab has no WebView" }
        if (view.parent !== container) {
            (view.parent as? ViewGroup)?.removeView(view)
            container.removeAllViews()
            container.addView(
                view,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        view
    }

    /** Opens a new tab and shows it, as the browser screen does. */
    fun openTab(): BrowserTab {
        val opened = checkNotNull(onMain { session.openTab() }) { "No tab could be opened" }
        webView()
        check(waitUntil(TIMEOUT_MILLIS) { onMain { opened.webView?.let { it.width > 0 && it.height > 0 } == true } }) {
            "The new tab's WebView was not laid out"
        }
        return opened
    }

    /** Opens [url] the way the address field does: the navigation policy decides first. */
    fun load(url: String) {
        val shown = tab
        onMain { shown.load(url) }
    }

    fun dismissNotice() {
        val shown = tab
        onMain { shown.dismissNotice() }
    }

    fun reload() {
        val shown = tab
        onMain { shown.reload() }
    }

    /**
     * Loads [url] in the tab's WebView directly, past the navigation policy, as only a test may:
     * for WebView's own test addresses, and to check what WebView refuses by itself.
     */
    fun loadDirectly(url: String) {
        val view = webView()
        onMain { view.loadUrl(url) }
    }

    /** Opens [url] and waits for the test page called [name] (see [testPage]). */
    fun openPage(url: String, name: String) {
        // The page shown may be the same test page: unmark it first, so the wait below cannot end
        // before the new document has loaded (run 48714409984 tapped an old page as it was replaced).
        evaluateOrNull("window.testPage = 'replaced'")
        load(url)
        check(awaitPage(name)) { "The test page $name did not load; tab state $state" }
        awaitDrawn()
    }

    /**
     * Waits until the WebView has drawn the current page (WebView.postVisualStateCallback): before
     * its first frame, a tap at an element's measured centre can reach nothing. A person cannot
     * tap faster than that; a test can.
     */
    fun awaitDrawn() {
        val view = webView()
        val latch = CountDownLatch(1)
        onMain {
            view.postVisualStateCallback(0L, object : android.webkit.WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) = latch.countDown()
            })
        }
        check(latch.await(SCRIPT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) { "The page was not drawn" }
    }

    /** Waits until the page shown is the test page called [name] and has finished loading. */
    fun awaitPage(name: String, timeoutMillis: Long = TIMEOUT_MILLIS): Boolean = waitUntil(timeoutMillis) {
        !tab.state.value.loading &&
            evaluateOrNull("window.testPage === " + JSONObject.quote(name) + " && document.readyState === 'complete'") == "true"
    }

    /** Waits until the tab's state matches [predicate]. */
    fun awaitState(timeoutMillis: Long = TIMEOUT_MILLIS, predicate: (TabState) -> Boolean): Boolean =
        waitUntil(timeoutMillis) { predicate(tab.state.value) }

    /** Runs [script] in the tab's page, through the tab itself; its result as JSON text. */
    fun evaluate(script: String): String? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<String?>(null)
        val shown = tab
        onMain {
            shown.evaluate(script) { value ->
                result.set(value)
                latch.countDown()
            }
        }
        check(latch.await(SCRIPT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) { "A page script did not return" }
        return result.get()
    }

    /** As [evaluate], but null when the page does not answer, for polling. */
    fun evaluateOrNull(script: String): String? = try {
        evaluate(script)
    } catch (_: IllegalStateException) {
        null
    }

    /** Polls `window[name]` (set by a page script) until it is no longer "pending"; its final JSON text. */
    fun awaitPageValue(name: String, timeoutMillis: Long = TIMEOUT_MILLIS): String? {
        val script = "window[" + JSONObject.quote(name) + "]"
        var value: String? = null
        waitUntil(timeoutMillis) {
            value = evaluateOrNull(script)
            value != null && value != "null" && value != "\"pending\""
        }
        return value
    }

    /** The page's elements, listed by the tab's own page actions. */
    fun elements(): PageElements = runBlocking { tab.actions.collect() }

    /** The element named [name] among the page's elements. */
    fun element(name: String): PageElement {
        var found = elements()
        // The list is of what is laid out and visible: allow a just-loaded page to finish layout.
        waitUntil(ELEMENT_WAIT_MILLIS) {
            found = elements()
            found.elements.any { it.name == name }
        }
        return checkNotNull(found.elements.firstOrNull { it.name == name }) {
            "No element named $name among ${found.elements.size}: ${found.elements.map { it.name }}"
        }
    }

    /** Uses the element named [name] the way the links list does: a finger tap at its centre. */
    fun activate(name: String): Boolean {
        val element = element(name)
        return runBlocking { tab.actions.activate(element) }
    }

    /**
     * Taps the centre of the first element [selector] finds, after scrolling it into view. For
     * elements the browser does not list, such as file fields.
     */
    fun tapElement(selector: String) {
        val view = webView()
        val (width, height) = onMain { view.width to view.height }
        val script = "(function () { var el = document.querySelector(" + JSONObject.quote(selector) + ");" +
            "if (!el) return null; el.scrollIntoView({ block: 'center' });" +
            "var r = el.getBoundingClientRect(), vv = window.visualViewport;" +
            "var vw = vv ? vv.width : window.innerWidth, vh = vv ? vv.height : window.innerHeight;" +
            "var ox = vv ? vv.offsetLeft : 0, oy = vv ? vv.offsetTop : 0;" +
            "return { x: ((r.left + r.right) / 2 - ox) * " + width + " / vw, y: ((r.top + r.bottom) / 2 - oy) * " + height + " / vh }; })()"
        val result = evaluate(script)
        check(result != null && result != "null") { "No element for $selector" }
        val centre = JSONObject(result)
        tap(centre.getDouble("x").toFloat(), centre.getDouble("y").toFloat())
    }

    /** A finger tap at ([x], [y]) in the WebView's own pixels. */
    fun tap(x: Float, y: Float) {
        val view = webView()
        val downTime = SystemClock.uptimeMillis()
        onMain { view.dispatchTouchEvent(touchEvent(MotionEvent.ACTION_DOWN, downTime, downTime, x, y)) }
        Thread.sleep(TAP_MILLIS)
        onMain { view.dispatchTouchEvent(touchEvent(MotionEvent.ACTION_UP, downTime, SystemClock.uptimeMillis(), x, y)) }
    }

    override fun close() {
        onMain { session.closeAllTabs() }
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
        const val TIMEOUT_MILLIS = 15_000L
        private const val SCRIPT_TIMEOUT_MILLIS = 5_000L
        private const val ELEMENT_WAIT_MILLIS = 5_000L
        private const val TAP_MILLIS = 60L

        /** A session with one tab on screen; [safeBrowsing] is the user's Settings choice (off by default). */
        fun start(safeBrowsing: Boolean = false): TabTestHost {
            val scenario = ActivityScenario.launch(TestHostActivity::class.java)
            var created: TabTestHost? = null
            scenario.onActivity { activity ->
                val session = BrowserSession(activity)
                session.setSafeBrowsing(safeBrowsing)
                session.useActivity(activity)
                created = TabTestHost(scenario, activity.container, session)
            }
            val host = checkNotNull(created)
            host.openTab()
            return host
        }
    }
}

/**
 * A local web server for the browser tests: HTTPS with [certificate], or cleartext HTTP when it
 * is null. It answers each path it was given a response for, and 404 otherwise, and records the
 * paths requested and the Cookie header each request carried.
 */
internal class TestWebServer(
    certificate: HeldCertificate?,
    address: InetAddress = InetAddress.getByName("localhost"),
) : AutoCloseable {

    private val server = MockWebServer()
    private val routes = ConcurrentHashMap<String, MockResponse>()
    private val https = certificate != null

    /** The paths requested, in order. */
    val requestedPaths = CopyOnWriteArrayList<String>()

    /** The Cookie header of each request, by path; an empty string when there was none. */
    val cookiesSent = ConcurrentHashMap<String, String>()

    /** Every header of the latest request for each path. */
    val headersSent = ConcurrentHashMap<String, Headers>()

    init {
        if (certificate != null) {
            server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        }
        // HTTP/1.1 only: these tests are about what WebView refuses, not protocol negotiation.
        server.protocolNegotiationEnabled = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                requestedPaths += path
                cookiesSent[path] = request.headers["Cookie"].orEmpty()
                headersSent[path] = request.headers
                return routes[path] ?: MockResponse.Builder().code(404).build()
            }
        }
        server.start(address, 0)
    }

    val port: Int get() = server.port

    /** Requests of any kind that reached the server, including ones it could not parse. */
    val requestCount: Int get() = server.requestCount

    fun requestsTo(path: String): Int = requestedPaths.count { it == path }

    /** The address of [path] on this server, by [host] name. */
    fun url(path: String, host: String = "localhost"): String = (if (https) "https" else "http") + "://" + host + ":" + port + path

    /** Serves [html] at [path], with any extra [headers]. */
    fun page(path: String, html: String, vararg headers: Pair<String, String>) {
        val builder = MockResponse.Builder().code(200).addHeader("Content-Type", "text/html; charset=utf-8")
        headers.forEach { (name, value) -> builder.addHeader(name, value) }
        routes[path] = builder.body(html).build()
    }

    /** Serves [body] at [path] as [contentType], with any extra [headers]. */
    fun resource(path: String, contentType: String, body: String, vararg headers: Pair<String, String>) {
        val builder = MockResponse.Builder().code(200).addHeader("Content-Type", contentType)
        headers.forEach { (name, value) -> builder.addHeader(name, value) }
        routes[path] = builder.body(body).build()
    }

    /** Answers [path] with a redirect to [location]. */
    fun redirect(path: String, location: String) {
        routes[path] = MockResponse.Builder().code(302).addHeader("Location", location).build()
    }

    override fun close() = server.close()
}

/** Server certificates for the local test servers, from the test-only authority (TestCertificates). */
internal object ServerCertificates {

    private val authority: HeldCertificate by lazy { TestCertificates.authority() }
    private const val DAY_MILLIS = 86_400_000L

    /** Valid for "localhost", from the test authority, which this test APK trusts. */
    fun valid(): HeldCertificate =
        HeldCertificate.Builder().addSubjectAlternativeName("localhost").signedBy(authority).build()

    /** As [valid], but its validity ended two days ago. */
    fun expired(): HeldCertificate {
        val now = System.currentTimeMillis()
        return HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .validityInterval(now - 30 * DAY_MILLIS, now - 2 * DAY_MILLIS)
            .signedBy(authority)
            .build()
    }

    /** From the trusted test authority, but for another site's name. */
    fun wrongHost(): HeldCertificate =
        HeldCertificate.Builder().addSubjectAlternativeName("other-site.invalid").signedBy(authority).build()

    /** For "localhost", but signed by nobody the device trusts. */
    fun selfSigned(): HeldCertificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
}

/**
 * A test page. Once it has loaded it sets `window.testPage` to [name], which [TabTestHost.awaitPage]
 * waits for. [name] must be a plain word. Large text and wide spacing keep its elements apart.
 */
internal fun testPage(name: String, body: String, head: String = ""): String =
    "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
        "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
        "<title>" + name + "</title>" +
        "<style>body { font-size: 20px; margin: 8px; } a, button, input, textarea, select, [contenteditable] " +
        "{ display: block; box-sizing: border-box; width: 90%; min-height: 48px; margin: 8px 0; font-size: 20px; }</style>" +
        head + "</head><body>" + body +
        "<script>window.addEventListener('load', function () { window.testPage = " + JSONObject.quote(name) + "; });</script>" +
        "</body></html>"

/** Searches the app's storage and the device log for typed text that must not be there (TP-PRIV-06). */
internal object CanarySearch {

    /** The canary in UTF-8 and UTF-16, as text could be stored. */
    fun needles(canary: String): List<ByteArray> =
        listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE).map { canary.toByteArray(it) }

    /** Every file of the app (its data directory, external cache and external files) that holds a needle. */
    fun filesHolding(needles: List<ByteArray>): Pair<Int, List<File>> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val roots = listOfNotNull(context.dataDir, context.externalCacheDir, context.getExternalFilesDir(null)).distinct()
        val files = roots.flatMap { root -> root.walkTopDown().filter(File::isFile).toList() }
        val holding = files.filter { file ->
            val bytes = try {
                file.readBytes()
            } catch (_: java.io.IOException) {
                return@filter false
            }
            needles.any { bytes.containsBytes(it) }
        }
        return files.size to holding
    }

    /** The whole device log, as `adb logcat -d -b all` prints it. */
    fun deviceLog(): ByteArray {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("logcat -d -b all")
        return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    fun ByteArray.containsBytes(needle: ByteArray): Boolean {
        if (needle.isEmpty() || needle.size > size) return false
        val first = needle[0]
        for (start in 0..size - needle.size) {
            if (this[start] != first) continue
            var index = 1
            while (index < needle.size && this[start + index] == needle[index]) index++
            if (index == needle.size) return true
        }
        return false
    }
}
