package eyeaccess.feature.browser

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks the test set-up that the certificate tests (TEST_PLAN TP-SEC-01) need: a local HTTPS
 * server whose certificate comes from the test-only certificate authority, which this test
 * APK's network security configuration trusts. A WebView should load its page, and should refuse
 * a self-signed certificate before any request reaches the server.
 */
@RunWith(AndroidJUnit4::class)
class TestServerProbeTest {

    private lateinit var host: WebViewTestHost
    private val servers = mutableListOf<MockWebServer>()

    @Before
    fun start() {
        host = WebViewTestHost.start()
    }

    @After
    fun stop() {
        host.close()
        servers.forEach { it.close() }
    }

    @Test
    fun aCertificateFromTheTestAuthorityIsTrusted() {
        val certificate = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .signedBy(TestCertificates.authority())
            .build()
        val server = httpsServer(certificate)
        val ended = host.loadUrl(server.url("/").toString())
        val title = host.evaluate("document.title")
        logResult(
            "TLS probe test-authority: ended=$ended title=$title sslErrors=${host.client.sslErrors} " +
                "mainFrameErrors=${host.client.mainFrameErrors} requests=${server.requestCount}",
        )
        assertTrue("The page did not finish loading", ended)
        assertEquals(emptyList<Int>(), host.client.sslErrors.toList())
        assertEquals("\"ok\"", title)
    }

    @Test
    fun aSelfSignedCertificateIsRefused() {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val server = httpsServer(certificate)
        val ended = host.loadUrl(server.url("/").toString())
        // Does WebView report the refused main frame as an error, or finish it, after cancel()?
        // The browser's certificate notice must not depend on a callback that never comes.
        val followedUp = waitUntil(FOLLOW_UP_MILLIS) {
            host.client.mainFrameErrors.isNotEmpty() || host.client.finishedUrls.isNotEmpty()
        }
        logResult(
            "TLS probe self-signed: ended=$ended sslErrors=${host.client.sslErrors} " +
                "mainFrameErrors=${host.client.mainFrameErrors} finished=${host.client.finishedUrls.size} " +
                "followedUpWithin${FOLLOW_UP_MILLIS}ms=$followedUp requests=${server.requestCount}",
        )
        assertTrue("WebView reported no certificate error", host.client.sslErrors.isNotEmpty())
        assertEquals("A request reached the server", 0, server.requestCount)
    }

    private companion object {
        /** How long to watch for a main-frame error or a finished load after a refused certificate. */
        const val FOLLOW_UP_MILLIS = 3_000L
    }

    private fun httpsServer(certificate: HeldCertificate): MockWebServer {
        val server = MockWebServer()
        servers += server
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        // HTTP/1.1 only: the probe is about certificates, not protocol negotiation.
        server.protocolNegotiationEnabled = false
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .body("<!DOCTYPE html><html><head><title>ok</title></head><body>ok</body></html>")
                .build(),
        )
        server.start()
        return server
    }
}

/** The certificate authority made for these tests only (src/androidTest/assets/testca). */
internal object TestCertificates {

    fun authority(): HeldCertificate {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val pem = assets.open("testca/eyeaccess_test_ca_and_key.pem").bufferedReader().use { it.readText() }
        return HeldCertificate.decode(pem)
    }
}
