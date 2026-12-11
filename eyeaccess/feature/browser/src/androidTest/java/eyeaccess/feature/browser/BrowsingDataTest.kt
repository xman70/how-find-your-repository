package eyeaccess.feature.browser

import android.webkit.CookieManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.feature.browser.CanarySearch.containsBytes
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What the browser leaves on the device (TEST_PLAN TP-INST-07, WebView part, and TP-PRIV-06):
 * "Clear browsing data" and Delete all data remove cookies, site storage and the cache, and text
 * typed into a page through the browser is kept in no file and no log.
 */
@RunWith(AndroidJUnit4::class)
class BrowsingDataTest {

    private lateinit var host: TabTestHost
    private lateinit var site: TestWebServer

    @Before
    fun start() {
        host = TabTestHost.start()
        site = TestWebServer(ServerCertificates.valid())
    }

    @After
    fun stop() {
        host.close()
        site.close()
    }

    /**
     * A site sets a cookie, writes local storage and has a script cached. After "Clear browsing
     * data" the tabs are closed, and the same site, opened again, finds none of the three.
     */
    @Test
    fun clearingBrowsingDataRemovesCookiesSiteStorageAndCache() {
        val value = "v" + System.nanoTime()
        site.page(
            "/",
            testPage(
                "store",
                "<p>Stores data</p><script src=\"/cached.js\"></script>" +
                    "<script>localStorage.setItem('eyeaccessTest', " + JSONObject.quote(value) + ");</script>",
            ),
            "Set-Cookie" to "eyeaccessTest=$value; Max-Age=3600; Path=/; Secure",
        )
        site.resource("/cached.js", "text/javascript", "window.cachedRan = true;", "Cache-Control" to "max-age=3600")
        site.page("/check", testPage("check", "<p>Checks data</p>"))
        val url = site.url("/")
        val checkUrl = site.url("/check")

        host.openPage(url, "store")
        val cookieBefore = onMain { CookieManager.getInstance().getCookie(url) }.orEmpty()
        val storedBefore = host.evaluate("localStorage.getItem('eyeaccessTest')")
        val cacheBefore = probeCache()
        logResult("TP-INST-07 before: cookie=${cookieBefore.contains(value)} storage=${storedBefore == JSONObject.quote(value)} cache=$cacheBefore")
        assertTrue("The site's cookie was not set", cookieBefore.contains(value))
        assertEquals(JSONObject.quote(value), storedBefore)
        assertEquals("The script was not cached, so clearing the cache cannot be checked", "\"hit\"", cacheBefore)

        val cleared = runBlocking { host.session.clearBrowsingData() }
        val tabsAfter = onMain { host.session.tabs.value.size }
        val cookieAfter = onMain { CookieManager.getInstance().getCookie(url) }.orEmpty()
        host.openTab()
        host.openPage(checkUrl, "check")
        val storedAfter = host.evaluate("localStorage.getItem('eyeaccessTest')")
        val cookieSent = site.cookiesSent["/check"]
        val cacheAfter = probeCache()
        logResult(
            "TP-INST-07 after: cleared=$cleared tabs=$tabsAfter cookie=${cookieAfter.contains(value)} " +
                "cookieSent=${cookieSent?.contains(value)} storage=$storedAfter cache=$cacheAfter",
        )
        assertTrue("WebView reported nothing cleared", cleared)
        assertEquals("Tabs stayed open", 0, tabsAfter)
        assertFalse("The cookie is still stored", cookieAfter.contains(value))
        assertEquals("The cookie was still sent", "", cookieSent)
        assertEquals("Site storage was kept", "null", storedAfter)
        assertTrue("The cached script was kept", cacheAfter != "\"hit\"")
    }

    /**
     * TP-PRIV-06 for the browser: a random canary is typed into a page's field the way the
     * browser enters keyboard text, then the tab is closed. The canary must be in no file of the
     * app, WebView's own storage included, and nowhere in the device log. Nothing here logs it.
     */
    @Test
    fun textTypedIntoAPageIsFoundInNoFileAndNoLog() {
        val canary = "zq" + List(CANARY_RANDOM_LETTERS) { ('a'..'z').random() }.joinToString("")
        site.page("/", testPage("typing", "<label for=\"q\">Search words</label><input id=\"q\" type=\"search\">"))
        host.openPage(site.url("/"), "typing")
        val field = host.element("Search words")
        assertTrue(runBlocking { host.tab.actions.focus(field) })
        assertTrue("The text was not entered", runBlocking { host.tab.actions.insertText(field, canary) })
        assertEquals("true", host.evaluate("document.getElementById('q').value === " + JSONObject.quote(canary)))

        onMain {
            host.session.closeAllTabs()
            CookieManager.getInstance().flush()
        }
        // Give WebView time to write anything it would write after the tab closes.
        Thread.sleep(WRITE_WAIT_MILLIS)

        val needles = CanarySearch.needles(canary)
        val (searched, holding) = CanarySearch.filesHolding(needles)
        logResult("TP-PRIV-06 browser: files=$searched holding=${holding.size}")
        assertTrue("No file was searched", searched > 0)
        assertTrue("The canary is stored in:\n${holding.joinToString("\n") { it.path }}", holding.isEmpty())

        val log = CanarySearch.deviceLog()
        assertTrue("The device log could not be read", log.isNotEmpty())
        assertTrue("The canary is in the device log", needles.none { log.containsBytes(it) })
    }

    /** Whether the cached script is in the HTTP cache, without asking the server: "hit", "miss" or "miss:status". */
    private fun probeCache(): String? {
        host.evaluate(
            "window.cacheProbe = 'pending'; fetch('/cached.js', { cache: 'only-if-cached', mode: 'same-origin' })" +
                ".then(function (r) { window.cacheProbe = r.ok ? 'hit' : 'miss:' + r.status; }," +
                " function () { window.cacheProbe = 'miss'; }); true",
        )
        return host.awaitPageValue("cacheProbe")
    }

    private companion object {
        const val CANARY_RANDOM_LETTERS = 20
        const val WRITE_WAIT_MILLIS = 3_000L
    }
}
