package eyeaccess.feature.browser

import android.net.Uri
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewMediaIntegrityApiStatusConfig
import eyeaccess.core.engine.browser.BlockReason
import eyeaccess.feature.browser.session.BrowserNotice
import eyeaccess.feature.browser.session.CertificateProblem
import eyeaccess.feature.browser.web.BrowserChromeClient
import eyeaccess.feature.browser.web.BrowserWebViewClient
import okhttp3.tls.HeldCertificate
import org.json.JSONObject
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The browser's security behaviour with its own classes (TEST_PLAN TP-INST-06, TP-SEC-01 to
 * TP-SEC-09): every page comes from a local server, over HTTPS with a certificate from the
 * test-only authority unless a test says otherwise. Each test logs what it saw before it checks
 * it, so a failure on one WebView version still leaves the facts in the CI log.
 */
@RunWith(AndroidJUnit4::class)
class BrowserSecurityTest {

    private lateinit var host: TabTestHost
    private val hosts = mutableListOf<TabTestHost>()
    private val servers = mutableListOf<TestWebServer>()

    @Before
    fun start() {
        host = TabTestHost.start().also { hosts += it }
    }

    @After
    fun stop() {
        hosts.forEach(TabTestHost::close)
        servers.forEach(TestWebServer::close)
    }

    private fun server(
        certificate: HeldCertificate? = ServerCertificates.valid(),
        address: InetAddress = InetAddress.getByName("localhost"),
    ): TestWebServer = TestWebServer(certificate, address).also { servers += it }

    // TP-INST-06

    /** Every value ARCHITECTURE §11 sets, read back from the WebView of a real tab. */
    @Suppress("DEPRECATION")
    @Test
    fun everyHardeningValueIsSetOnTheTabsWebView() {
        val view = host.webView()
        val actual = onMain {
            val s = view.settings
            linkedMapOf(
                "javaScriptEnabled" to s.javaScriptEnabled,
                "domStorageEnabled" to s.domStorageEnabled,
                "allowFileAccess" to s.allowFileAccess,
                "allowContentAccess" to s.allowContentAccess,
                "allowFileAccessFromFileURLs" to s.allowFileAccessFromFileURLs,
                "allowUniversalAccessFromFileURLs" to s.allowUniversalAccessFromFileURLs,
                "mixedContentNeverAllowed" to (s.mixedContentMode == WebSettings.MIXED_CONTENT_NEVER_ALLOW),
                "supportMultipleWindows" to s.supportMultipleWindows(),
                "javaScriptCanOpenWindowsAutomatically" to s.javaScriptCanOpenWindowsAutomatically,
                "mediaPlaybackRequiresUserGesture" to s.mediaPlaybackRequiresUserGesture,
                "supportZoom" to s.supportZoom(),
                "builtInZoomControls" to s.builtInZoomControls,
                "displayZoomControls" to s.displayZoomControls,
                "useWideViewPort" to s.useWideViewPort,
                "loadWithOverviewMode" to s.loadWithOverviewMode,
                "safeBrowsingEnabled" to s.safeBrowsingEnabled,
                "enterpriseAuthenticationAppLinkPolicyEnabled" to
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.ENTERPRISE_AUTHENTICATION_APP_LINK_POLICY)) {
                        WebSettingsCompat.getEnterpriseAuthenticationAppLinkPolicyEnabled(s)
                    } else {
                        false
                    },
                "mediaIntegrityApiDisabled" to
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEBVIEW_MEDIA_INTEGRITY_API_STATUS)) {
                        WebSettingsCompat.getWebViewMediaIntegrityApiStatus(s).defaultStatus ==
                            WebViewMediaIntegrityApiStatusConfig.WEBVIEW_MEDIA_INTEGRITY_API_DISABLED &&
                            WebSettingsCompat.getWebViewMediaIntegrityApiStatus(s).overrideRules.isEmpty()
                    } else {
                        true
                    },
                "acceptThirdPartyCookies" to CookieManager.getInstance().acceptThirdPartyCookies(view),
                "autofillExcluded" to (view.importantForAutofill == View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS),
                "browserWebViewClient" to (view.webViewClient is BrowserWebViewClient),
                "browserChromeClient" to (view.webChromeClient is BrowserChromeClient),
            )
        }
        logResult("TP-INST-06 WebView settings: $actual")
        val expected = linkedMapOf(
            "javaScriptEnabled" to true,
            "domStorageEnabled" to true,
            "allowFileAccess" to false,
            "allowContentAccess" to false,
            "allowFileAccessFromFileURLs" to false,
            "allowUniversalAccessFromFileURLs" to false,
            "mixedContentNeverAllowed" to true,
            "supportMultipleWindows" to false,
            "javaScriptCanOpenWindowsAutomatically" to false,
            "mediaPlaybackRequiresUserGesture" to true,
            "supportZoom" to true,
            "builtInZoomControls" to true,
            "displayZoomControls" to false,
            "useWideViewPort" to true,
            "loadWithOverviewMode" to true,
            "safeBrowsingEnabled" to false,
            "enterpriseAuthenticationAppLinkPolicyEnabled" to false,
            "mediaIntegrityApiDisabled" to true,
            "acceptThirdPartyCookies" to false,
            "autofillExcluded" to true,
            "browserWebViewClient" to true,
            "browserChromeClient" to true,
        )
        assertEquals(expected, actual)
    }

    /** Safe Browsing follows the user's choice (ADR-032): off by default, on for open and new tabs once chosen. */
    @Test
    fun safeBrowsingFollowsTheUsersChoice() {
        fun enabled(): Boolean {
            val view = host.webView()
            return onMain { view.settings.safeBrowsingEnabled }
        }
        assertFalse("Safe Browsing is on by default", enabled())
        val honoured = safeBrowsingSettingIsReported()
        logResult("TP-SEC-07 setting reported by this WebView: $honoured")
        assumeTrue(DEVICE_OPT_OUT, honoured)
        onMain { host.session.setSafeBrowsing(true) }
        assertTrue("The open tab did not follow the choice", enabled())
        host.openTab()
        assertTrue("A new tab did not follow the choice", enabled())
        onMain { host.session.setSafeBrowsing(false) }
        assertFalse("Turning it off did not reach the open tab", enabled())
    }

    // TP-SEC-01

    @Test
    fun anExpiredCertificateIsRefused() = assertRefused(ServerCertificates.expired(), CertificateProblem.DATE)

    @Test
    fun aCertificateForAnotherSiteIsRefused() = assertRefused(ServerCertificates.wrongHost(), CertificateProblem.WRONG_SITE)

    @Test
    fun aSelfSignedCertificateIsRefused() = assertRefused(ServerCertificates.selfSigned(), CertificateProblem.UNTRUSTED)

    private fun assertRefused(certificate: HeldCertificate, expected: CertificateProblem) {
        val site = server(certificate)
        site.page("/", testPage("secret", "<p>This page must never be shown.</p>"))
        host.load(site.url("/"))
        val noticed = host.awaitState { it.notice is BrowserNotice.CertificateError }
        val first = host.state
        // Watch a while longer: no later callback may hide the notice or load the page.
        Thread.sleep(SETTLE_MILLIS)
        val later = host.state
        val location = host.evaluateOrNull("location.href")
        logResult(
            "TP-SEC-01 $expected: noticed=$noticed notice=${first.notice} laterNotice=${later.notice} " +
                "loading=${later.loading} requests=${site.requestCount} locationIsTestServer=${location?.contains(":${site.port}/")}",
        )
        assertTrue("No certificate notice", noticed)
        assertEquals(BrowserNotice.CertificateError(expected), first.notice)
        assertEquals("A later callback changed the notice", BrowserNotice.CertificateError(expected), later.notice)
        assertFalse("The tab still shows loading", later.loading)
        assertEquals("A request reached the server", 0, site.requestCount)
        assertNotEquals("The refused page is shown", "\"secret\"", host.evaluateOrNull("window.testPage"))
    }

    /** A refused certificate on another site only breaks that part of the page: the page itself stays, without a notice. */
    @Test
    fun aRefusedCertificateElsewhereDoesNotStopThePage() {
        // Bound to 127.0.0.1 and addressed by that number, so its host differs from the page's "localhost".
        val elsewhere = server(ServerCertificates.selfSigned(), InetAddress.getByName("127.0.0.1"))
        elsewhere.resource("/part.js", "text/javascript", "window.partRan = true;")
        val site = server()
        site.page("/", testPage("main", "<p>Main page</p><script src=\"" + elsewhere.url("/part.js", host = "127.0.0.1") + "\"></script>"))
        host.openPage(site.url("/"), "main")
        Thread.sleep(SETTLE_MILLIS)
        val state = host.state
        val partRan = host.evaluate("window.partRan === true")
        logResult("TP-SEC-01 elsewhere: notice=${state.notice} partRan=$partRan partRequests=${elsewhere.requestCount}")
        assertNull("A failing part from another site stopped the page", state.notice)
        assertEquals("false", partRan)
        assertEquals(0, elsewhere.requestCount)
    }

    // TP-SEC-02

    /**
     * Links that would open another app are refused with an explanation. Links to local or
     * script content never leave the page: WebView refuses some of them itself, before the
     * browser is asked, so for those a notice is not required.
     */
    @Test
    fun linksToOtherAppsAndLocalContentAreRefused() {
        val site = server()
        site.page(
            "/",
            testPage(
                "links",
                "<a href=\"intent://example.com/#Intent;scheme=https;end\">Intent link</a>" +
                    "<a href=\"mailto:someone@example.com\">Mail link</a>" +
                    "<a href=\"tel:+302100000000\">Phone link</a>" +
                    "<a href=\"market://details?id=com.example\">Store link</a>" +
                    "<a href=\"file:///android_asset/testca/eyeaccess_test_ca_and_key.pem\">File link</a>" +
                    "<a href=\"content://settings/system\">Content link</a>" +
                    "<a href=\"data:text/html,data%20page\">Data link</a>" +
                    "<a href=\"javascript:window.scriptLinkRan=true\">Script link</a>",
            ),
        )
        val url = site.url("/")
        val required = mapOf(
            "Intent link" to BlockReason.OPENS_ANOTHER_APP,
            "Mail link" to BlockReason.OPENS_ANOTHER_APP,
            "Phone link" to BlockReason.OPENS_ANOTHER_APP,
            "Store link" to BlockReason.OPENS_ANOTHER_APP,
        )
        val local = listOf("File link", "Content link", "Data link", "Script link")
        val seen = linkedMapOf<String, String>()
        for (name in required.keys + local) {
            host.openPage(url, "links")
            assertTrue("$name could not be tapped", host.activate(name))
            host.awaitState(NOTICE_WAIT_MILLIS) { it.notice != null }
            val notice = host.state.notice
            val stayed = host.awaitPage("links", NOTICE_WAIT_MILLIS)
            seen[name] = "notice=$notice stayed=$stayed"
            val expected = required[name]
            if (expected != null) {
                assertEquals("$name: wrong or missing notice", BrowserNotice.Blocked(expected), notice)
            } else {
                assertTrue("$name: unexpected notice $notice", notice == null || notice == BrowserNotice.Blocked(BlockReason.UNSUPPORTED))
            }
            assertTrue("$name left the page", stayed)
            host.dismissNotice()
        }
        logResult("TP-SEC-02 links: $seen")
    }

    /** Server redirects to another app or to cleartext are refused; one to a file never shows it. */
    @Test
    fun redirectsToOtherAppsCleartextAndFilesAreRefused() {
        val cleartext = server(certificate = null)
        cleartext.page("/", testPage("cleartext", "<p>Cleartext page</p>"))
        val site = server()
        site.redirect("/to-app", "intent://example.com/#Intent;scheme=https;end")
        site.redirect("/to-cleartext", cleartext.url("/"))
        site.redirect("/to-file", "file:///android_asset/testca/eyeaccess_test_ca_and_key.pem")
        site.page(
            "/",
            testPage(
                "redirects",
                "<a href=\"/to-app\">App redirect</a><a href=\"/to-cleartext\">Cleartext redirect</a>" +
                    "<a href=\"/to-file\">File redirect</a>",
            ),
        )
        val url = site.url("/")
        val seen = linkedMapOf<String, String>()

        host.openPage(url, "redirects")
        assertTrue(host.activate("App redirect"))
        // WebView 69 can be slow to report the redirect (one run of four timed out at 5 s).
        val appNoticed = host.awaitState(REDIRECT_WAIT_MILLIS) { it.notice != null }
        seen["app"] = "notice=${host.state.notice} redirectRequests=${site.requestsTo("/to-app")} " +
            "url=${host.state.url} loading=${host.state.loading} page=${host.evaluateOrNull("window.testPage")}"
        if (!appNoticed) logResult("TP-SEC-02 redirects (no notice): $seen")
        assertTrue("No notice for a redirect to another app: $seen", appNoticed)
        assertEquals(BrowserNotice.Blocked(BlockReason.OPENS_ANOTHER_APP), host.state.notice)
        assertTrue("A redirect to another app left the page", host.awaitPage("redirects", NOTICE_WAIT_MILLIS))

        host.openPage(url, "redirects")
        assertTrue(host.activate("Cleartext redirect"))
        host.awaitState(NOTICE_WAIT_MILLIS) { it.notice != null }
        Thread.sleep(SETTLE_MILLIS)
        seen["cleartext"] = "notice=${host.state.notice} cleartextRequests=${cleartext.requestsTo("/")}"
        assertEquals("A cleartext request was made", 0, cleartext.requestsTo("/"))
        assertNotEquals("The cleartext page is shown", "\"cleartext\"", host.evaluateOrNull("window.testPage"))

        host.openPage(url, "redirects")
        assertTrue(host.activate("File redirect"))
        host.awaitState(NOTICE_WAIT_MILLIS) { it.notice != null }
        Thread.sleep(SETTLE_MILLIS)
        val shown = host.evaluateOrNull("String(document.documentElement && document.documentElement.innerText).indexOf('BEGIN') >= 0")
        seen["file"] = "notice=${host.state.notice} fileShown=$shown"
        logResult("TP-SEC-02 redirects: $seen")
        assertNotEquals("The file was shown", "true", shown)
        assertFalse("The tab shows a file address", host.state.url.orEmpty().startsWith("file:"))
    }

    /**
     * A form sent with POST never passes `shouldOverrideUrlLoading` (WebViewClient reference:
     * "This method is not called for POST requests"), so the navigation policy cannot see it. For
     * cleartext, WebView's network stack refuses it instead, following the network security
     * configuration (cleartext off, as in the app): no request may reach the cleartext server.
     */
    @Test
    fun aFormPostToCleartextNeverLeaves() {
        val cleartext = server(certificate = null)
        cleartext.page("/form", testPage("posted", "<p>Cleartext form target</p>"))
        val site = server()
        site.page(
            "/",
            testPage(
                "form",
                "<form id=\"f\" method=\"post\" action=\"" + cleartext.url("/form") + "\">" +
                    "<input name=\"q\" value=\"form-value\" aria-label=\"Value\"></form>",
            ),
        )
        host.openPage(site.url("/"), "form")
        host.evaluate("document.getElementById('f').submit(); true")
        host.awaitState(NOTICE_WAIT_MILLIS) { it.notice != null }
        Thread.sleep(SETTLE_MILLIS)
        val shown = host.evaluateOrNull("window.testPage")
        logResult("TP-SEC-02 cleartext POST: notice=${host.state.notice} requests=${cleartext.requestCount} page=$shown")
        assertEquals("A cleartext form request was made", 0, cleartext.requestCount)
        assertNotEquals("The cleartext page is shown", "\"posted\"", shown)
    }

    // TP-SEC-03

    /**
     * The code search (TP-PRIV-05) bans every bridge; this checks that pages see none of the usual
     * names. One is WebView's own: from some version, WebView gives pages `android.webview` for its
     * Media Integrity API, which EyeAccess disables (ADR-030). It is accepted only with that shape,
     * an `android` object holding only a `webview` object whose members all name Media Integrity;
     * anything else under the name fails, and its members are logged.
     */
    @Test
    fun pagesSeeNoBridgeObjects() {
        val site = server()
        site.page("/", testPage("bridge", "<p>Bridge check</p>"))
        host.openPage(site.url("/"), "bridge")
        val found = host.evaluate(
            "(function () { var names = ['Android', 'android', 'AndroidBridge', 'EyeAccess', 'eyeaccess', 'eyeAccess', " +
                "'bridge', 'Bridge', 'NativeBridge', 'nativeBridge', 'JSInterface', 'jsInterface', 'injectedObject', " +
                "'searchBoxJavaBridge_', 'accessibility', 'accessibilityTraversal', 'HTMLOUT'];" +
                "return names.filter(function (n) { return typeof window[n] !== 'undefined'; }); })()",
        )
        val androidShape = host.evaluate(
            "(function () { var a = window.android; if (typeof a === 'undefined') return null;" +
                "function members(o) { var out = []; for (var k in o) out.push(k);" +
                "  Object.getOwnPropertyNames(o).forEach(function (k) { if (out.indexOf(k) < 0) out.push(k); }); return out.sort(); }" +
                "var w = a && a.webview; return { android: members(a), webview: w ? members(w) : null }; })()",
        )
        logResult("TP-SEC-03 bridge names visible to pages: $found; android=$androidShape")
        val names = JSONArray(found).let { array -> List(array.length()) { array.getString(it) } }
        val unexpected = names.filterNot { it == "android" && isWebViewsOwnAndroidObject(androidShape) }
        assertEquals("Names visible to pages: $found, android=$androidShape", emptyList<String>(), unexpected)
    }

    private fun isWebViewsOwnAndroidObject(shape: String?): Boolean {
        if (shape == null || shape == "null") return false
        val json = JSONObject(shape)
        val android = json.getJSONArray("android")
        val webview = json.optJSONArray("webview") ?: return false
        val members = List(webview.length()) { webview.getString(it) }
        return android.length() == 1 && android.getString(0) == "webview" &&
            members.isNotEmpty() && members.all { it.contains("MediaIntegrity") }
    }

    // TP-SEC-04

    /** Files, app assets and content addresses never open, whether typed, linked, fetched or loaded directly. */
    @Test
    fun filesAssetsAndContentNeverOpen() {
        val asset = "file:///android_asset/testca/eyeaccess_test_ca_and_key.pem"
        host.load(asset)
        assertEquals("A typed asset address was not refused", BrowserNotice.Blocked(BlockReason.UNSUPPORTED), host.state.notice)
        host.dismissNotice()
        host.load("content://settings/system")
        assertEquals("A typed content address was not refused", BrowserNotice.Blocked(BlockReason.UNSUPPORTED), host.state.notice)
        host.dismissNotice()

        // A page cannot read them either.
        val site = server()
        site.page(
            "/",
            testPage(
                "fetcher",
                "<p>Fetch check</p><script>" +
                    "function read(name, url) { window[name] = 'pending';" +
                    "  fetch(url).then(function (r) { return r.text(); })" +
                    "    .then(function (t) { window[name] = 'read:' + t.length; }, function () { window[name] = 'failed'; }); }" +
                    "read('assetRead', " + JSONObject.quote(asset) + "); read('contentRead', 'content://settings/system');" +
                    "</script>",
            ),
        )
        host.openPage(site.url("/"), "fetcher")
        val assetRead = host.awaitPageValue("assetRead")
        val contentRead = host.awaitPageValue("contentRead")

        // With file access off, WebView itself refuses the app's own files, even when loaded
        // directly, past the navigation policy. Assets are not covered by that setting (WebSettings
        // reference, setAllowFileAccess), which is why the policy refuses every file: address.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val marker = "eyeaccess-file-marker-" + System.nanoTime()
        val file = File(context.filesDir, "private-page.html")
        file.writeText("<html><body><p>$marker</p></body></html>")
        try {
            host.loadDirectly(Uri.fromFile(file).toString())
            Thread.sleep(SETTLE_MILLIS)
            val fileShown = host.evaluateOrNull("String(document.documentElement && document.documentElement.innerText).indexOf(" + JSONObject.quote(marker) + ") >= 0")
            logResult("TP-SEC-04: assetRead=$assetRead contentRead=$contentRead appFileShown=$fileShown notice=${host.state.notice}")
            assertEquals("\"failed\"", assetRead)
            assertEquals("\"failed\"", contentRead)
            assertNotEquals("An app file was shown", "true", fileShown)
        } finally {
            file.delete()
        }
    }

    // TP-SEC-05

    /** An HTTPS page cannot load HTTP parts: no request reaches the cleartext server. */
    @Test
    fun mixedContentIsNotLoaded() {
        val cleartext = server(certificate = null)
        cleartext.resource("/image.svg", "image/svg+xml", "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\" height=\"40\"><rect width=\"40\" height=\"40\"/></svg>")
        cleartext.resource("/script.js", "text/javascript", "window.cleartextScriptRan = true;")
        cleartext.resource("/data.txt", "text/plain", "cleartext data")
        val site = server()
        site.page(
            "/",
            testPage(
                "mixed",
                "<img id=\"image\" src=\"" + cleartext.url("/image.svg") + "\" alt=\"Cleartext image\">" +
                    "<script src=\"" + cleartext.url("/script.js") + "\"></script>" +
                    "<script>window.cleartextFetch = 'pending'; fetch(" + JSONObject.quote(cleartext.url("/data.txt")) + ")" +
                    ".then(function () { window.cleartextFetch = 'read'; }, function () { window.cleartextFetch = 'failed'; });</script>",
            ),
        )
        host.openPage(site.url("/"), "mixed")
        val fetched = host.awaitPageValue("cleartextFetch")
        Thread.sleep(SETTLE_MILLIS)
        val imageWidth = host.evaluate("document.getElementById('image').naturalWidth")
        val scriptRan = host.evaluate("window.cleartextScriptRan === true")
        logResult(
            "TP-SEC-05: imageWidth=$imageWidth scriptRan=$scriptRan fetch=$fetched cleartextPaths=${cleartext.requestedPaths} " +
                "cleartextConnections=${cleartext.requestCount}",
        )
        assertEquals("A cleartext part was requested", emptyList<String>(), cleartext.requestedPaths.toList())
        assertEquals("0", imageWidth)
        assertEquals("false", scriptRan)
        assertEquals("\"failed\"", fetched)
    }

    // TP-SEC-06

    /** A page's camera, microphone and location requests are refused; the browser refuses each one it is asked. */
    @Test
    fun webPermissionRequestsAreRefused() {
        val site = server()
        site.page(
            "/",
            testPage(
                "permissions",
                "<p>Permission check</p><script>" +
                    "function settle(name, promise) { window[name] = 'pending';" +
                    "  promise.then(function (stream) { window[name] = 'granted';" +
                    "    try { stream.getTracks().forEach(function (t) { t.stop(); }); } catch (e) { } }," +
                    "  function (e) { window[name] = 'refused:' + (e && e.name); }); }" +
                    "function ask() {" +
                    "  if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {" +
                    "    settle('camera', navigator.mediaDevices.getUserMedia({ video: true }));" +
                    "    settle('microphone', navigator.mediaDevices.getUserMedia({ audio: true }));" +
                    "  } else { window.camera = 'unavailable'; window.microphone = 'unavailable'; }" +
                    "  window.location_ = 'pending';" +
                    "  if (navigator.geolocation) { navigator.geolocation.getCurrentPosition(" +
                    "    function () { window.location_ = 'granted'; }," +
                    "    function (e) { window.location_ = 'refused:' + e.code; }, { timeout: 5000 }); }" +
                    "  else { window.location_ = 'unavailable'; } }" +
                    "</script>",
            ),
        )
        host.openPage(site.url("/"), "permissions")
        host.evaluate("ask()")
        val results = listOf("camera", "microphone", "location_").associateWith { host.awaitPageValue(it, PERMISSION_WAIT_MILLIS) }
        logResult("TP-SEC-06 page requests: $results notice=${host.state.notice}")
        results.forEach { (name, result) -> assertNotEquals("$name was granted", "\"granted\"", result) }

        // The browser's own answers, asked directly: every resource is denied, location too, and
        // file choosers get nothing. Each answer is explained to the user.
        val view = host.webView()
        val client = onMain { view.webChromeClient as BrowserChromeClient }
        host.dismissNotice()
        val request = RecordingPermissionRequest()
        onMain { client.onPermissionRequest(request) }
        assertTrue("The permission request was not denied", request.denied)
        assertNull("Resources were granted", request.granted)
        assertEquals(BrowserNotice.PermissionRefused, host.state.notice)

        host.dismissNotice()
        val location = AtomicReference<String>()
        onMain {
            client.onGeolocationPermissionsShowPrompt(
                "https://example.com/",
                GeolocationPermissions.Callback { origin, allow, retain -> location.set("origin=$origin allow=$allow retain=$retain") },
            )
        }
        assertEquals("origin=https://example.com/ allow=false retain=false", location.get())
        assertEquals(BrowserNotice.PermissionRefused, host.state.notice)

        host.dismissNotice()
        val chosen = AtomicReference<String>("not answered")
        val handled = onMain {
            client.onShowFileChooser(view, ValueCallback<Array<Uri>> { value -> chosen.set("answered with ${value?.size}") }, null)
        }
        assertTrue(handled)
        assertEquals("answered with null", chosen.get())
        assertEquals(BrowserNotice.FileUploadRefused, host.state.notice)
    }

    private class RecordingPermissionRequest : PermissionRequest() {
        var denied = false
        var granted: List<String>? = null

        override fun getOrigin(): Uri = Uri.parse("https://example.com/")

        override fun getResources(): Array<String> = arrayOf(
            PermissionRequest.RESOURCE_VIDEO_CAPTURE,
            PermissionRequest.RESOURCE_AUDIO_CAPTURE,
            PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID,
        )

        override fun grant(resources: Array<String>?) {
            granted = resources?.toList().orEmpty()
        }

        override fun deny() {
            denied = true
        }
    }

    // TP-SEC-07

    /**
     * Safe Browsing (ADR-032), with WebView's own test address, which it matches without any
     * network lookup (Chromium: android_webview SafeBrowsingTest). Off, the default: no check
     * happens. On: the threat is blocked, the page before it stays, and the user is told. A
     * device without Safe Browsing support reports so when Safe Browsing starts; then only the
     * first half applies.
     */
    @Suppress("DEPRECATION")
    @Test
    fun safeBrowsingBlocksAThreatOnlyWhenTurnedOn() {
        val site = server()
        site.page("/", testPage("safe", "<p>A safe page</p>"))
        val url = site.url("/")

        host.openPage(url, "safe")
        host.loadDirectly(SAFE_BROWSING_TEST_URL)
        Thread.sleep(SAFE_BROWSING_WAIT_MILLIS)
        val offNotice = host.state.notice
        logResult("TP-SEC-07 off: notice=$offNotice")
        assertNotEquals("Safe Browsing ran while off", BrowserNotice.SafeBrowsingBlocked, offNotice)

        val on = TabTestHost.start(safeBrowsing = true).also { hosts += it }
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val started = AtomicReference<Boolean?>(null)
        val latch = CountDownLatch(1)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.START_SAFE_BROWSING)) {
            onMain {
                WebViewCompat.startSafeBrowsing(context) { success ->
                    started.set(success)
                    latch.countDown()
                }
            }
            latch.await(SAFE_BROWSING_WAIT_MILLIS, TimeUnit.MILLISECONDS)
        }
        on.openPage(url, "safe")
        on.loadDirectly(SAFE_BROWSING_TEST_URL)
        val blocked = on.awaitState(SAFE_BROWSING_WAIT_MILLIS) { it.notice == BrowserNotice.SafeBrowsingBlocked }
        val stayed = on.awaitPage("safe", SAFE_BROWSING_WAIT_MILLIS)
        logResult("TP-SEC-07 on: started=${started.get()} blocked=$blocked notice=${on.state.notice} safePageStayed=$stayed")
        val honoured = safeBrowsingSettingIsReported()
        logResult("TP-SEC-07 setting reported by this WebView: $honoured")
        if (started.get() == true && honoured) {
            assertTrue("Safe Browsing did not block its test threat", blocked)
            assertTrue("The page before the threat is not shown", stayed)
        }
    }

    /**
     * Whether this WebView reports a WebView's Safe Browsing setting as set. WebView 69 (API 28's
     * emulator) does not: its AwSettings.getSafeBrowsingEnabled returns false whenever the device's
     * user has not opted in to Safe Browsing (Chromium 69.0.3497.100 source), whatever the app set,
     * and then Safe Browsing does not run in the app at all.
     */
    private fun safeBrowsingSettingIsReported(): Boolean = onMain {
        val probe = WebView(InstrumentationRegistry.getInstrumentation().targetContext)
        try {
            probe.settings.safeBrowsingEnabled = true
            probe.settings.safeBrowsingEnabled
        } finally {
            probe.destroy()
        }
    }

    // TP-SEC-08

    /**
     * A renderer crash or kill is survived: the tab replaces its WebView, explains what happened
     * and reloads when asked (WebView's own debug addresses, as in Chromium's
     * AwContentsClientOnRenderProcessGoneTest). Only where pages run in their own process: in a
     * single-process WebView a renderer crash ends the app, which no app can prevent.
     */
    @Test
    fun aRendererCrashOrKillIsSurvived() {
        val multiProcess = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROCESS) && WebViewCompat.isMultiProcessEnabled()
        logResult("TP-SEC-08 multiProcess=$multiProcess")
        assumeTrue("WebView renders pages in the app's own process here", multiProcess)
        val site = server()
        site.page("/", testPage("before", "<p>Before the crash</p>"))
        host.openPage(site.url("/"), "before")

        val first = host.webView()
        val generation = host.state.generation
        onMain { first.loadUrl("chrome://crash") }
        assertTrue("No notice after the crash", host.awaitState { it.notice is BrowserNotice.RendererGone })
        val crashed = host.state
        val second = host.webView()
        logResult("TP-SEC-08 crash: notice=${crashed.notice} generation=${crashed.generation} newView=${second !== first}")
        assertEquals(BrowserNotice.RendererGone(crashed = true), crashed.notice)
        assertEquals(generation + 1, crashed.generation)
        assertNotSame(first, second)

        host.reload()
        assertTrue("The page did not load again after the crash", host.awaitPage("before"))
        assertNull(host.state.notice)

        onMain { second.loadUrl("chrome://kill") }
        assertTrue("No notice after the kill", host.awaitState { it.notice is BrowserNotice.RendererGone })
        logResult("TP-SEC-08 kill: notice=${host.state.notice} generation=${host.state.generation}")
        assertEquals(BrowserNotice.RendererGone(crashed = false), host.state.notice)
        assertEquals(generation + 2, host.state.generation)
    }

    // TP-SEC-09

    /** Downloads, file fields and cleartext links are refused with an explanation; a new-window link opens in the same tab. */
    @Test
    fun downloadsFileFieldsCleartextAndNewWindowsAreRefused() {
        val cleartext = server(certificate = null)
        cleartext.page("/", testPage("cleartext", "<p>Cleartext page</p>"))
        val site = server()
        site.resource(
            "/file.bin",
            "application/octet-stream",
            "not a real file",
            "Content-Disposition" to "attachment; filename=\"file.bin\"",
        )
        site.page("/opened", testPage("opened", "<p>Opened in the same tab</p>"))
        site.page(
            "/",
            testPage(
                "popups",
                "<a href=\"/file.bin\">Download link</a>" +
                    "<a href=\"" + cleartext.url("/") + "\">Cleartext link</a>" +
                    "<input id=\"upload\" type=\"file\" aria-label=\"Upload\">" +
                    "<a href=\"/opened\" target=\"_blank\">New window link</a>",
            ),
        )
        val url = site.url("/")
        val seen = linkedMapOf<String, String>()

        host.openPage(url, "popups")
        assertTrue(host.activate("Download link"))
        val downloadNoticed = host.awaitState(NOTICE_WAIT_MILLIS) { it.notice != null }
        seen["download"] = "notice=${host.state.notice}"
        assertTrue("No notice for a download", downloadNoticed)
        assertEquals(BrowserNotice.DownloadRefused, host.state.notice)
        host.dismissNotice()

        host.openPage(url, "popups")
        assertTrue(host.activate("Cleartext link"))
        val cleartextNoticed = host.awaitState(NOTICE_WAIT_MILLIS) { it.notice != null }
        seen["cleartext"] = "notice=${host.state.notice} requests=${cleartext.requestCount}"
        assertTrue("No notice for a cleartext link", cleartextNoticed)
        assertEquals(BrowserNotice.Blocked(BlockReason.NOT_SECURE), host.state.notice)
        assertEquals("A cleartext request was made", 0, cleartext.requestsTo("/"))
        host.dismissNotice()

        host.openPage(url, "popups")
        host.tapElement("#upload")
        val uploadNoticed = host.awaitState(NOTICE_WAIT_MILLIS) { it.notice != null }
        seen["upload"] = "notice=${host.state.notice}"
        assertTrue("No notice for a file field", uploadNoticed)
        assertEquals(BrowserNotice.FileUploadRefused, host.state.notice)
        host.dismissNotice()

        host.openPage(url, "popups")
        assertTrue(host.activate("New window link"))
        val opened = host.awaitPage("opened")
        val tabs = onMain { host.session.tabs.value.size }
        seen["newWindow"] = "openedInSameTab=$opened tabs=$tabs"
        logResult("TP-SEC-09: $seen")
        assertTrue("A new-window link did not open in the same tab", opened)
        assertEquals("A tab or window was added", 1, tabs)
    }

    private companion object {
        /** Long enough for late callbacks, short enough to keep the suite quick. */
        const val SETTLE_MILLIS = 2_000L
        const val NOTICE_WAIT_MILLIS = 5_000L
        const val REDIRECT_WAIT_MILLIS = 10_000L
        const val PERMISSION_WAIT_MILLIS = 10_000L
        const val SAFE_BROWSING_WAIT_MILLIS = 10_000L

        /** WebView's built-in Safe Browsing test address (Chromium web_ui_constants). */
        const val DEVICE_OPT_OUT = "This WebView reports Safe Browsing off while the device's user has not opted in"
        const val SAFE_BROWSING_TEST_URL = "chrome://safe-browsing/match?type=malware"
    }
}
