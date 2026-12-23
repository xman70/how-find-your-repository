package eyeaccess.feature.browser

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What a website learns from every request, whatever its pages do (TEST_PLAN TP-PRIV-08). The
 * privacy policy says the same (ADR-051): Android System WebView names the app in the header
 * X-Requested-With, and the phone's model and Android version in User-Agent.
 *
 * The test fails when a request carries a header that is not listed here, so that a change in a
 * new WebView version is noticed and the policy can follow it.
 */
@RunWith(AndroidJUnit4::class)
class WhatWebsitesReceiveTest {

    private lateinit var host: TabTestHost
    private lateinit var site: TestWebServer
    private lateinit var otherSite: TestWebServer

    @Before
    fun start() {
        host = TabTestHost.start()
        site = TestWebServer(ServerCertificates.valid())
        otherSite = TestWebServer(ServerCertificates.valid())
    }

    @After
    fun stop() {
        host.close()
        site.close()
        otherSite.close()
    }

    @Test
    fun aRequestNamesTheAppAndThePhoneAndCarriesNothingElseOfTheApp() {
        otherSite.resource("/other.js", "text/javascript", "window.otherRan = true;")
        site.page("/", testPage("visit", "<p>A page</p><script src=\"" + otherSite.url("/other.js") + "\"></script>"))
        host.openPage(site.url("/"), "visit")

        val app = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        val requests = mapOf("page" to site.headersSent["/"], "script of another site" to otherSite.headersSent["/other.js"])
        for ((what, headers) in requests) {
            assertNotNull("The $what was not requested", headers)
            val sent = headers!!.toMultimap()
            logResult("TP-PRIV-08 $what: " + sent.entries.joinToString("; ") { (name, values) -> "$name=$values" })
            val unknown = sent.keys.filter { it.lowercase() !in KNOWN_HEADERS }
            assertTrue("The request for the $what carries $unknown", unknown.isEmpty())
            val named = headers["X-Requested-With"]
            assertTrue("X-Requested-With is $named", named == null || named == app)
        }
    }

    private companion object {
        /** What browsers based on Chromium send with a request that a page or a user starts. */
        val KNOWN_HEADERS = setOf(
            "host", "connection", "cache-control", "pragma", "upgrade-insecure-requests", "user-agent", "accept", "accept-encoding",
            "accept-language", "referer", "cookie", "priority", "save-data", "x-requested-with",
            "sec-fetch-site", "sec-fetch-mode", "sec-fetch-user", "sec-fetch-dest", "sec-fetch-storage-access",
            "sec-ch-ua", "sec-ch-ua-mobile", "sec-ch-ua-platform",
        )
    }
}
