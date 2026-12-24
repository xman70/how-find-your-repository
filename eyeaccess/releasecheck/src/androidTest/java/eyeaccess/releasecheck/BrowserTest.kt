package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The browser of the release build with real websites (TP-REL-03, TP-SEC-01, TP-PRIV-04 b). The
 * websites and the emulator's internet connection are outside this project's control: a page that
 * cannot be reached is reported as not measured, not as a failure.
 */
@RunWith(AndroidJUnit4::class)
class BrowserTest : ReleaseTest() {

    @Test
    fun aTypedAddressOpensItsSecurePage() {
        openBrowser()
        inspect("18-browser-new-tab")
        openPage("example.com", "Example Domain")
        Screenshots.save("en-19-browser-page")
        app.click(app.texts["browser_links"])
        app.awaitHeading(app.texts["browser_links_title"])
        inspect("20-browser-links")
        back()
        assertAccessible()
    }

    /** An expired certificate: the page stays closed and there is no way on (TP-SEC-01). */
    @Test
    fun anExpiredCertificateIsRefused() {
        openBrowser()
        typeAddress("expired.badssl.com")
        val refused = app.texts["browser_certificate_title"]
        val failed = app.texts["browser_load_failed_title"]
        fun awaitAnswer() = app.awaitCondition("an answer from the website", PAGE_TIMEOUT_MILLIS) {
            app.shows(refused) || app.shows(failed) || showsPage("expired")
        }
        awaitAnswer()
        repeat(RELOADS) {
            if (!app.shows(failed)) return@repeat
            app.click(app.texts["browser_notice_reload"])
            app.awaitCondition("the page loading again") { !app.shows(failed) }
            awaitAnswer()
        }
        assumeTrue("The test website could not be reached:\n${app.screen()}", !app.shows(failed))
        assertFalse("A page with an expired certificate was opened", showsPage("expired"))
        app.find("the explanation that there is no way to continue") {
            // It is the second paragraph of the message.
            app.all(By.textContains(app.texts["browser_certificate_no_way_on"])).firstOrNull()
        }
        Screenshots.save("en-21-browser-certificate")
        report("certificate", "expired.badssl.com was refused")
    }

    /**
     * TP-PRIV-04 b, as in DEVICE_TESTS D-8: three websites, the list of links once on each, a minute
     * on each page; then Clear browsing data and five minutes on Home. The script records the
     * app's own packets meanwhile. It runs only when the script asks for it.
     */
    @Test
    fun theNetworkAuditSession() {
        assumeTrue("Only for the network audit", InstrumentationRegistry.getArguments().getString("networkAudit") == "true")
        openBrowser()
        for ((address, content) in listOf("example.com" to "Example Domain", "en.wikipedia.org" to "Wikipedia", "www.gov.uk" to "GOV.UK")) {
            openPage(address, content)
            app.click(app.texts["browser_links"])
            app.awaitHeading(app.texts["browser_links_title"])
            back()
            rest(SECONDS_ON_PAGE)
            report("audit", "visited $address")
        }
        app.click(app.texts["browser_menu"])
        app.awaitHeading(app.texts["browser_menu_title"])
        app.click(app.texts["browser_clear_data"])
        app.click(app.texts["browser_clear_data_confirm"])
        app.awaitCondition("the browsing data cleared") { app.textStarting(app.texts["browser_clear_data_done"]) != null }
        report("audit", "cleared")
        app.stopBrowser()
        rest(SECONDS_AFTER_CLEARING)
        report("audit", "finished")
    }

    private fun openBrowser() {
        startAtHome()
        app.click(app.texts["home_browser"])
        app.awaitHeading(app.texts["browser_start_title"], AppDriver.START_TIMEOUT_MILLIS)
    }

    private fun AppDriver.stopBrowser() {
        if (!shows(texts["browser_close_browser"])) click(texts["browser_menu"])
        click(texts["browser_close_browser"])
        awaitHeading(texts["app_name"])
    }

    private fun openPage(address: String, content: String) {
        typeAddress(address)
        val failed = app.texts["browser_load_failed_title"]
        app.awaitCondition("the page $address", PAGE_TIMEOUT_MILLIS) { showsPage(content) || app.shows(failed) }
        assumeTrue("$address could not be reached:\n${app.screen()}", showsPage(content))
    }

    private fun showsPage(content: String): Boolean =
        app.attempt { app.all(By.clazz("android.webkit.WebView")).firstOrNull { it.hasObject(By.textContains(content)) || content in it.text.orEmpty() } } != null

    private fun typeAddress(address: String) {
        val current = app.texts.beginning("browser_address_description")
        val field = app.await("the address target") {
            app.all(By.text(app.texts["browser_address_empty"])).firstOrNull() ?: app.all(By.descStartsWith(current)).firstOrNull()
        }
        app.touch(field)
        app.awaitHeading(app.texts["browser_address_label"])
        with(TouchTyping(app)) {
            awaitKeys()
            clear()
            type(address)
            select("keyboard_key_done")
        }
    }

    private companion object {
        const val PAGE_TIMEOUT_MILLIS = 90_000L

        /** How often a website that does not answer is asked again. */
        const val RELOADS = 2
        const val SECONDS_ON_PAGE = 60L
        const val SECONDS_AFTER_CLEARING = 300L
    }
}
