package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    /**
     * A typed address opens its secure page, the list names the page's links, a touch follows one
     * and Back returns; the page's bookmark opens it again after a restart. To list and follow a
     * link, the browser runs its own script in the page and touches the page, so only a real page
     * with links shows that this works in the release build.
     */
    @Test
    fun aPageOpensItsLinkIsFollowedAndItsBookmarkIsKept() {
        openBrowser()
        inspect("18-browser-new-tab")
        // Every link on this page leads away from it, the website's name at the top too.
        openPage("www.gov.uk/help", "GOV.UK")
        Screenshots.save("en-19-browser-website")
        val first = shownAddress()
        val link = awaitLink()
        inspect("20-browser-links")
        app.click(link)
        app.awaitCondition("the page of the link", PAGE_TIMEOUT_MILLIS) { shownAddress() != first }
        report("link", "$link, from $first to ${shownAddress()}")
        app.click(app.texts["browser_back"])
        app.awaitCondition("the first page again", PAGE_TIMEOUT_MILLIS) { shownAddress() == first }

        // A page that is still loading cannot be bookmarked yet.
        val loading = app.texts.beginning("browser_loading")
        app.awaitCondition("the whole page", PAGE_TIMEOUT_MILLIS) { app.textStarting(loading) == null }
        app.click(app.texts["browser_menu"])
        app.awaitHeading(app.texts["browser_menu_title"])
        app.click(app.texts["browser_add_bookmark"])
        app.awaitCondition("the bookmark saved") { app.shows(app.texts["browser_bookmark_added"]) }
        app.stop()
        app.start()
        awaitHome()
        openNewTab()
        val bookmark = app.await("the bookmark after a restart") { app.all(By.textContains("GOV.UK")).firstOrNull()?.text }
        inspect("22-browser-bookmark")
        app.click(bookmark)
        app.awaitCondition("the bookmarked page", PAGE_TIMEOUT_MILLIS) { shownAddress() == first }
        app.awaitCondition("the content of the bookmarked page", PAGE_TIMEOUT_MILLIS) { showsPage("GOV.UK") }
        assertThePageStaysWhenTheDeviceIsTurned(first)
        assertAccessible()
    }

    /**
     * Android builds the screen anew, and the open page has to stay. On a phone held sideways its
     * buttons stand beside it. Below it, they left it two fifths of the height at most, and Area selection had
     * nothing to choose.
     */
    private fun assertThePageStaysWhenTheDeviceIsTurned(address: String) {
        try {
            app.turn(sideways = true)
            app.awaitCondition("the page on the turned device") { showsPage("GOV.UK") }
            assertEquals("The address after the turn", address, shownAddress())
            val page = app.await("the page's place") { app.all(By.clazz("android.webkit.WebView")).firstOrNull()?.visibleBounds }
            val screen = app.device.displayHeight
            assertTrue("The page has only ${page.height()} of $screen pixels", page.height() * 2 > screen)
            Screenshots.save("en-29-browser-sideways")
            app.clickDescription(app.texts["browser_select_area_description"])
            app.await("an area to choose") { app.described(app.texts["browser_area_cell", 1]) }
            Screenshots.save("en-30-browser-area-sideways")
            app.click(app.texts["browser_cancel"])
            app.turn(sideways = false)
            app.awaitCondition("the page on the device held upright again") { showsPage("GOV.UK") }
            assertEquals("The address after the second turn", address, shownAddress())
            report("browser-turned", "the page stayed; sideways it had ${page.height()} of $screen pixels")
        } finally {
            app.device.unfreezeRotation()
        }
    }

    /**
     * The store listing's picture of a web page. example.com may be shown in documents without
     * permission, and it asks not to be relied on for tests, so only this picture needs it. It is
     * taken only when the script asks for it.
     */
    @Test
    fun aPageForTheStoreListing() {
        assumeTrue("Only for the store listing", InstrumentationRegistry.getArguments().getString("storePicture") == "true")
        openBrowser()
        openPage("example.com", "Example Domain")
        Screenshots.save("en-19-browser-page")
    }

    /**
     * An expired certificate: the page stays closed and there is no way on (TP-SEC-01). The notice is
     * longer than its space on a phone; the browser's own Down shows the rest, as gaze needs it.
     */
    @Test
    fun anExpiredCertificateIsRefused() {
        openBrowser()
        typeAddress("expired.badssl.com")
        val refused = app.texts["browser_certificate_title"]
        val failed = app.texts["browser_load_failed_title"]
        fun awaitAnswer() = app.awaitCondition("an answer from the website", PAGE_TIMEOUT_MILLIS) {
            app.shows(refused) || app.shows(failed) || showsWebsite("expired")
        }
        awaitAnswer()
        repeat(RELOADS) {
            if (!app.shows(failed)) return@repeat
            app.click(app.texts["browser_notice_reload"])
            // An attempt that fails at once brings the notice back before the screen is read again.
            app.comesTrue(RELOAD_MILLIS) { !app.shows(failed) }
            awaitAnswer()
        }
        assumeTrue("The test website could not be reached:\n${app.screen()}", !app.shows(failed))
        assertFalse("A page with an expired certificate was opened", showsWebsite("expired"))
        app.find("the explanation that there is no way to continue") {
            // It is the second paragraph of the message.
            app.all(By.textContains(app.texts["browser_certificate_no_way_on"])).firstOrNull()
        }
        Screenshots.save("en-21-browser-certificate")
        app.clickDescription(app.texts["browser_scroll_down_description"])
        app.settle()
        Screenshots.save("en-21-browser-certificate-2")
        val close = app.texts["browser_notice_dismiss"]
        app.click(close)
        app.awaitCondition("the notice to close") { !app.shows(close) }
        report("certificate", "expired.badssl.com was refused")
    }

    /**
     * TP-PRIV-04 b, as in DEVICE_TESTS D-8: two websites, the list of links once on each, a minute
     * on each page; then Clear browsing data and five minutes on Home. The script records the
     * app's own packets meanwhile. It runs only when the script asks for it.
     */
    @Test
    fun theNetworkAuditSession() {
        assumeTrue("Only for the network audit", InstrumentationRegistry.getArguments().getString("networkAudit") == "true")
        openBrowser()
        for ((address, content) in listOf("en.wikipedia.org" to "Wikipedia", "www.gov.uk" to "GOV.UK")) {
            openPage(address, content)
            openLinks()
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
        openNewTab()
    }

    /** Opens the browser from Home. It starts with a new tab, because the app keeps no open pages. */
    private fun openNewTab() {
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

    /** A page of the website itself. WebView's own page about a failed attempt names the address too, and stays while it is tried again. */
    private fun showsWebsite(content: String): Boolean = showsPage(content) && !showsPage(WEBVIEW_ERROR)

    /** The page's address, as the toolbar tells it to accessibility services. */
    private fun shownAddress(): String {
        val (before, after) = app.texts["browser_address_description"].split("%1\$s")
        return app.await("the address in the toolbar") { app.textStarting(before) }.removeSurrounding(before, after)
    }

    private fun openLinks() {
        if (app.showsHeading(app.texts["browser_links_title"])) return
        app.click(app.texts["browser_links"])
        app.awaitHeading(app.texts["browser_links_title"])
        app.awaitCondition("the list of links") { !app.shows(app.texts["browser_links_loading"]) }
    }

    /**
     * Opens the list and returns the first link in it. A page that is still loading may have none
     * yet; then the list is closed and opened again, as a person would.
     */
    private fun awaitLink(): String {
        val beginning = app.texts["browser_element", app.texts["browser_kind_link"], ""]
        return app.await("a link in the list", PAGE_TIMEOUT_MILLIS) {
            openLinks()
            var link = app.textStarting(beginning)
            while (link == null && app.pageDown()) link = app.textStarting(beginning)
            if (link == null) back()
            link
        }
    }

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
        const val RELOADS = 4

        /** The beginning of the reason on WebView's own error page, such as net::ERR_CONNECTION_RESET. */
        const val WEBVIEW_ERROR = "net::ERR_"

        /** How long to look for a notice that goes away; also the pause between two attempts. */
        const val RELOAD_MILLIS = 5_000L
        const val SECONDS_ON_PAGE = 60L
        const val SECONDS_AFTER_CLEARING = 300L
    }
}
