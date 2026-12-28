package eyeaccess.feature.browser

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.webkit.CookieManager
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.BookmarkAddResult
import eyeaccess.core.model.BookmarkRepository
import eyeaccess.core.model.DwellTimeLimits
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.StoredBookmarks
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextEntryRequester
import eyeaccess.core.model.TextEntryResult
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.model.TrackingState
import eyeaccess.core.ui.gaze.InteractionHost
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.feature.browser.session.BrowserNotice
import eyeaccess.feature.browser.session.BrowserSession
import eyeaccess.feature.browser.session.BrowserTab
import eyeaccess.feature.browser.session.CertificateProblem
import eyeaccess.feature.browser.ui.BrowserScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import eyeaccess.core.ui.R as CoreUiR

/**
 * The gaze browser's screen (ARCHITECTURE §11, TEST_PLAN TP-INST-09), operated through its own
 * controls against a local HTTPS server: the start page, typed addresses, the links list, Area
 * selection, scrolling, notices, a website's questions, tabs, bookmarks and Clear browsing data.
 *
 * A click stands in for a completed dwell: a DwellButton's dwell and its click run the same
 * action, and the dwell itself is tested by TP-UNIT-04 and GazeTargetOnDeviceTest. One test,
 * [browsingNeedsNoTouch], goes the whole way with a pointer instead. The gaze
 * keyboard is replaced by [ScriptedKeyboard], which answers each text request as the keyboard
 * would; the keyboard is tested in :app (KeyboardTest). Nobody has used this screen with their
 * eyes yet: that is TP-UX-03.
 */
@RunWith(AndroidJUnit4::class)
class BrowserScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<BrowserHostActivity>()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val keyboard = ScriptedKeyboard()
    private val bookmarks = MemoryBookmarks()

    // As the app's own scope does, text requests outlive the screen (ADR-027).
    private val requestScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var server: TestWebServer
    private lateinit var session: BrowserSession
    private var showBrowser by mutableStateOf(true)

    /** The size of the window that the screen is shown in; null for the emulator's own. */
    private var window by mutableStateOf<DpSize?>(null)

    @Volatile
    private var browserLeft = false

    @Volatile
    private var closeRequests = 0

    /** The pointer of [browsingNeedsNoTouch]; without a sample the screen is as it is for touch. */
    private val pointer = MutableStateFlow<GazeSample?>(null)
    private var pointerNanos = 1_000_000_000L
    private var selections = 0

    @Before
    fun setUp() {
        server = TestWebServer(ServerCertificates.valid())
        server.page(
            "/",
            testPage(
                "first",
                "<h1>First page</h1><a href=\"/second\">Second page</a>" +
                    "<button onclick=\"window.presses = (window.presses || 0) + 1\">Press me</button>" +
                    "<input id=\"q\" type=\"search\" aria-label=\"Search words\">" + NOTE_TOUCHES,
            ),
        )
        server.page("/second", testPage("second", "<h1>Second page</h1><a href=\"/\">First page</a>"))
        // A link at the top and a button fixed to the bottom of the view, as cookie banners are.
        server.page(
            "/areas",
            testPage(
                "areas",
                "<a href=\"/second\">Top link</a>" +
                    "<button style=\"position: fixed; left: 8px; bottom: 8px; width: 40%; margin: 0;\">Bottom button</button>",
            ),
        )
        server.page("/long", testPage("long", "<a href=\"/\">Start of the long page</a><div style=\"height: 6000px\"></div><p>End</p>"))
        server.page(
            "/questions",
            testPage(
                "questions",
                "<button onclick=\"window.sure = confirm('$LONG_QUESTION')\">Ask me</button>" +
                    "<button onclick=\"window.visitor = prompt('What is your name?', 'Nobody')\">Ask my name</button>",
            ),
        )
        // Each button can make the page open a window of the phone's own: its keyboard, a calendar, a list.
        server.page(
            "/windows",
            testPage(
                "windows",
                "<button onclick=\"document.getElementById('words').focus()\">Search here</button><input id=\"words\" type=\"text\">" +
                    "<button id=\"calendar\" onclick=\"var day = document.getElementById('day'); if (day.showPicker) { day.showPicker(); } else { day.click(); }\">" +
                    "Choose a day</button><input id=\"day\" type=\"date\">" +
                    "<div role=\"button\" tabindex=\"0\" aria-label=\"Choose a colour\" style=\"position: relative; height: 60px;\">Red" +
                    "<select style=\"position: absolute; left: 0; top: 0; width: 100%; height: 100%; margin: 0; opacity: 0;\">" +
                    "<option>Red</option><option>Blue</option></select></div>" +
                    NOTE_TOUCHES,
            ),
        )
        server.page("/cookie", testPage("cookie", "<p>This page sets a cookie.</p>"), "Set-Cookie" to "screen=1; Max-Age=3600; Secure; Path=/")

        session = onMain { BrowserSession(context) }
        compose.setContent {
            if (showBrowser) {
                DisposableEffect(Unit) { onDispose { browserLeft = true } }
                EyeAccessTheme {
                    // As in the app, where every screen is inside the interaction host.
                    InteractionHost(pointer, DwellTimeLimits.MIN_MILLIS, onEyeSelection = { _, _ -> selections++ }) {
                        // The insets are those of the emulator's own window.
                        Box(window?.let { Modifier.requiredSize(it).consumeWindowInsets(WindowInsets.safeDrawing) } ?: Modifier) {
                            BrowserScreen(
                                session = session,
                                bookmarks = bookmarks,
                                textEntry = keyboard,
                                requestScope = requestScope,
                                safeBrowsing = false,
                                onClose = { closeRequests++ },
                            )
                        }
                    }
                }
            }
        }
        awaitCondition("the first tab") { session.currentTab?.webView != null }
    }

    @After
    fun tearDown() {
        // The screen leaves first, so that it opens no new tab while the tabs are closed.
        showBrowser = false
        awaitCondition("the browser screen to leave") { browserLeft }
        requestScope.cancel()
        onMain { session.closeAllTabs() }
        server.close()
    }

    @Test
    fun aNewTabExplainsItselfAndOffersOnlyWhatWorksWithoutAPage() {
        assertShown(hasText(text(R.string.browser_start_title)) and isHeading(), "The start page heading")
        assertShown(hasText(text(R.string.browser_experimental_title)), "The experimental notice")
        assertShown(hasText(text(R.string.browser_safe_browsing_off)), "The Safe Browsing state")
        assertActionsLabelled("Start page")
        // Up and Down move the start page itself where it is longer than its space: downReachesTheRestOfANewTab.
        for (id in listOf(R.string.browser_links, R.string.browser_select_area)) control(text(id)).assertIsNotEnabled()
        control(text(R.string.browser_address_empty)).assertIsEnabled()

        click(text(R.string.browser_menu))
        assertShown(hasText(text(R.string.browser_menu_title)) and isHeading(), "The menu heading")
        assertActionsLabelled("Menu")
        for (id in listOf(R.string.browser_forward, R.string.browser_reload, R.string.browser_add_bookmark)) {
            control(text(id)).assertIsNotEnabled()
        }
        assertShown(hasText(text(R.string.browser_safe_browsing_off)), "The Safe Browsing state in the menu")
        click(text(R.string.browser_close_browser))
        assertEquals("Close the browser was not passed on", 1, closeRequests)

        click(text(CoreUiR.string.core_ui_back))
        // Back with nothing to go back to leaves the browser too.
        click(text(R.string.browser_back))
        assertEquals("Back on a new tab did not leave the browser", 2, closeRequests)
    }

    @Test
    fun typedAddressesOpenOrExplainWhyNot() {
        typeAddress("eye control")
        assertShown(hasText(text(R.string.browser_not_address_title)), "The not-an-address notice")
        val request = keyboard.requests.single()
        assertEquals(text(R.string.browser_address_label), request.label)
        assertEquals(TextFieldKind.URL, request.kind)
        assertEquals(KeyboardLanguage.ENGLISH, request.language)
        assertEquals("", request.initialText)
        click(text(R.string.browser_notice_dismiss))

        typeAddress("javascript:alert(1)")
        assertShown(hasText(text(R.string.browser_blocked_unsupported_title)), "The refused-address notice")
        click(text(R.string.browser_notice_dismiss))

        val secure = server.url("/")
        typeAddress("http" + secure.removePrefix("https"))
        awaitPage("first")
        assertShown(hasText(text(R.string.browser_upgraded_title)), "The opened-securely notice")
        assertEquals(secure, tab.state.value.url)
        click(text(R.string.browser_notice_dismiss))

        // Cancel in the keyboard leaves the page as it was; the keyboard started from its address.
        keyboard.willCancel()
        assertShown(hasText(secure.removePrefix("https://").removeSuffix("/")) and hasClickAction(), "The website on the address button")
        click(addressButton(secure), "The address button")
        awaitCondition("the fourth address request") { keyboard.requests.size == 4 }
        assertEquals(secure, keyboard.requests.last().initialText)
        assertEquals(secure, tab.state.value.url)
        assertEquals("The page was loaded again", 1, server.requestsTo("/"))
        logResult("TP-INST-09 addresses: requests=${keyboard.requests.size} pageLoads=${server.requestsTo("/")}")
    }

    @Test
    fun theLinksListFollowsPressesAndTypesIntoThePage() {
        typeAddress(server.url("/"))
        awaitPage("first")
        for (id in PAGE_CONTROLS) control(text(id)).assertIsEnabled()
        assertActionsLabelled("Page")

        click(text(R.string.browser_links))
        assertShown(hasText(text(R.string.browser_links_title)) and isHeading(), "The links heading")
        assertShown(hasText(text(R.string.browser_links_range, 1, 3, 3)), "The count of links and controls")
        assertActionsLabelled("Links")
        click(element(R.string.browser_kind_link, "Second page"))
        awaitPage("second")

        click(text(R.string.browser_back))
        awaitPage("first")

        click(text(R.string.browser_links))
        click(element(R.string.browser_kind_button, "Press me"))
        awaitCondition("the page's button to be pressed once") { evaluateOrNull("window.presses") == "1" }

        keyboard.willType("eye control")
        click(text(R.string.browser_links))
        click(element(R.string.browser_kind_field, "Search words"))
        awaitCondition("the typed text in the page's field") {
            evaluateOrNull("document.getElementById('q').value") == JSONObject.quote("eye control")
        }
        val request = keyboard.requests.last()
        assertEquals(text(R.string.browser_field_label, "Search words"), request.label)
        assertEquals(TextFieldKind.SEARCH, request.kind)
        assertNull("A search starts in the app's language", request.language)
        logResult("TP-INST-09 links: followed, pressed and typed")
    }

    /**
     * What someone does who cannot touch the phone: open a website, press, type, follow links, go
     * back, scroll and leave, with nothing but the pointer. The keyboard is replaced here; :app's
     * PointerAloneTest types on it with the pointer (TP-INST-16).
     */
    @Test
    fun browsingNeedsNoTouch() {
        val first = server.url("/")
        keyboard.willType(first)
        select(addressButton(null), "The address button")
        awaitPage("first")

        select(hasText(text(R.string.browser_links)), "Links")
        select(hasText(element(R.string.browser_kind_button, "Press me")), "The page's button in the list")
        awaitCondition("the page's button to be pressed once") { evaluateOrNull("window.presses") == "1" }

        keyboard.willType("eye control")
        select(hasText(text(R.string.browser_links)), "Links")
        select(hasText(element(R.string.browser_kind_field, "Search words")), "The page's field in the list")
        awaitCondition("the typed text in the page's field") {
            evaluateOrNull("document.getElementById('q').value") == JSONObject.quote("eye control")
        }
        assertFalse("The phone's own keyboard is open", phoneKeyboardShown())

        select(hasText(text(R.string.browser_links)), "Links")
        select(hasText(element(R.string.browser_kind_link, "Second page")), "The link in the list")
        awaitPage("second")
        select(hasText(text(R.string.browser_back)), "Back")
        awaitPage("first")

        keyboard.willType(server.url("/areas"))
        select(addressButton(first), "The address button")
        awaitPage("areas")
        select(hasText(text(R.string.browser_select_area)), "Area")
        select(hasText(text(R.string.browser_area_cell, 1)), "Area 1")
        select(hasText(element(R.string.browser_kind_link, "Top link")), "The link in area 1")
        awaitPage("second")

        keyboard.willType(server.url("/long"))
        select(addressButton(server.url("/second")), "The address button")
        awaitPage("long")
        select(hasText(text(R.string.browser_scroll_down)), "Down")
        awaitCondition("the page to scroll down") { number("window.scrollY") > 0.0 }

        for (page in listOf("second", "areas", "first")) {
            select(hasText(text(R.string.browser_back)), "Back")
            awaitPage(page)
        }
        select(hasText(text(R.string.browser_back)), "Back on the first page")
        assertEquals("Back on the first page did not leave the browser", 1, closeRequests)
        assertFalse("The phone's own keyboard is open", phoneKeyboardShown())
        logResult("TP-INST-09 without a touch: $selections controls selected with the pointer")
    }

    /**
     * After the app's own tap a page counts as touched. Its script could then open a window of the
     * phone's own, which the pointer cannot use, so none may open (ADR-054). After a finger's touch
     * the calendar does open, which also shows that this emulator has one to open.
     */
    @Test
    fun aPageOpensNoWindowOfThePhoneAfterTheAppsOwnTap() {
        typeAddress(server.url("/windows"))
        awaitPage("windows")
        for ((index, name) in listOf("Search here", "Choose a day", "Choose a colour").withIndex()) {
            click(text(R.string.browser_links))
            click(element(R.string.browser_kind_button, name))
            awaitCondition("the app's tap on $name") { number("window.touches.length") == index + 1.0 }
            Thread.sleep(WINDOW_OPENS_MILLIS)
            assertTrue("A window of the phone opened after the tap on $name", pageHasWindowFocus())
            assertFalse("The phone's own keyboard opened after the tap on $name", phoneKeyboardShown())
            if (index == 0) assertEquals("\"words\"", evaluate("document.activeElement.id"))
        }

        Thread.sleep(BrowserSession.OWN_TAP_COUNTS_MILLIS)
        touch("#calendar")
        awaitCondition("the phone's calendar after a finger's touch") { !pageHasWindowFocus() }
        InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        awaitCondition("the phone's calendar to close") { pageHasWindowFocus() }
        logResult("ADR-054: keyboard, calendar and list stayed closed after the app's taps; the calendar opened after a touch")
    }

    /** Whoever touches a text field of a page gets EyeAccess's keyboard too, because the phone's stays closed (ADR-054). */
    @Test
    fun aTouchOnAFieldOpensEyeAccessKeyboard() {
        typeAddress(server.url("/"))
        awaitPage("first")
        val before = keyboard.requests.size
        keyboard.willType("by touch")
        touch("#q")
        awaitCondition("the typed text in the touched field") {
            evaluateOrNull("document.getElementById('q').value") == JSONObject.quote("by touch")
        }
        assertEquals(text(R.string.browser_field_label, "Search words"), keyboard.requests[before].label)
        assertFalse("The phone's own keyboard is open", phoneKeyboardShown())

        // Anywhere else a touch only does what the page makes of it.
        touch("button")
        awaitCondition("the touched button to be pressed") { evaluateOrNull("window.presses") == "1" }
        compose.waitForIdle()
        assertEquals("The touches asked for text", before + 1, keyboard.requests.size)
        logResult("ADR-054: a touched field was typed into with EyeAccess's keyboard")
    }

    @Test
    fun areaSelectionListsOnlyWhatIsInTheChosenArea() {
        typeAddress(server.url("/areas"))
        awaitPage("areas")
        click(text(R.string.browser_select_area))
        assertShown(hasText(text(R.string.browser_area_title)), "The area instructions")
        assertActionsLabelled("Area selection")
        click(text(R.string.browser_area_cell, 1))
        assertShown(hasText(text(R.string.browser_area_links_title)) and isHeading(), "The area list heading")
        assertShown(hasText(element(R.string.browser_kind_link, "Top link")), "The top link in area 1")
        assertShown(hasText(text(R.string.browser_links_range, 1, 1, 1)), "One element in area 1")

        click(text(CoreUiR.string.core_ui_back))
        click(text(R.string.browser_select_area))
        // The page keeps its size while the list covers it, so the button fixed to the bottom of
        // the page is still where the user saw it.
        click(text(R.string.browser_area_cell, 5))
        assertShown(hasText(element(R.string.browser_kind_button, "Bottom button")), "The bottom button in area 5")
        assertShown(hasText(text(R.string.browser_links_range, 1, 1, 1)), "One element in area 5")

        click(text(CoreUiR.string.core_ui_back))
        click(text(R.string.browser_select_area))
        click(text(R.string.browser_cancel))
        control(text(R.string.browser_links)).assertIsEnabled()
        logResult("TP-INST-09 area selection: areas 1 and 5 listed their own elements")
    }

    /**
     * On a phone held sideways the buttons stand beside the page. Below it, they left a page hardly
     * any height, and Area selection had no cells to choose. The window is the smallest one: what a
     * small phone held sideways leaves beside the Select bar of scanning.
     */
    @Test
    fun inALowWindowTheButtonsStandBesideThePage() {
        typeAddress(server.url("/areas"))
        awaitPage("areas")
        val view = checkNotNull(tab.webView)
        fun pageSize() = onMain { with(compose.density) { DpSize(view.width.toDp(), view.height.toDp()) } }
        val before = pageSize()

        window = LOW_WINDOW
        awaitCondition("the page over the whole height") { pageSize().height > LOW_WINDOW.height - 1.dp }
        val page = pageSize()
        assertTrue("The page is only ${page.width} wide", page.width > 159.dp)
        val buttons = (listOf(R.string.browser_back, R.string.browser_menu) + PAGE_CONTROLS).map { hasText(text(it)) } + addressButton(tab.state.value.url)
        val lowest = buttons.minOf { heightOf(it and hasClickAction(), "A button beside the page") }
        assertTrue("A button is only $lowest high", lowest >= LEAST_HEIGHT)

        click(text(R.string.browser_select_area))
        assertShown(hasText(text(R.string.browser_area_title)), "The area instructions")
        assertActionsLabelled("Area selection in a low window")
        heightOf(hasText(text(R.string.browser_cancel)) and hasClickAction(), "Cancel")
        val cells = generateSequence(1) { it + 1 }.map(::areaCell).takeWhile { compose.onAllNodes(it).fetchSemanticsNodes().isNotEmpty() }.toList()
        assertEquals("Areas to choose from", 4, cells.size)
        val lowestCell = cells.minOf { heightOf(it, "An area") }
        assertTrue("An area is only $lowestCell high", lowestCell >= LEAST_HEIGHT)
        click(areaCell(1), "Area 1")
        assertShown(hasText(element(R.string.browser_kind_link, "Top link")), "The top link in area 1")
        assertShown(hasText(text(R.string.browser_links_range, 1, 1, 1)), "One element in area 1")
        click(text(CoreUiR.string.core_ui_back))
        click(text(R.string.browser_select_area))
        click(areaCell(3), "Area 3")
        assertShown(hasText(element(R.string.browser_kind_button, "Bottom button")), "The bottom button in area 3")
        assertShown(hasText(text(R.string.browser_links_range, 1, 1, 1)), "One element in area 3")
        click(text(CoreUiR.string.core_ui_back))

        window = null
        awaitCondition("the page above its buttons again") { pageSize() == before }
        assertSame("The page was opened anew", view, tab.webView)
        assertEquals("The page was loaded again", 1, server.requestsTo("/areas"))
        logResult("TP-INST-09 a window of $LOW_WINDOW: page $page, buttons at least $lowest high, ${cells.size} areas at least $lowestCell high")
    }

    @Test
    fun upAndDownMoveThePageByHalfAView() {
        typeAddress(server.url("/long"))
        awaitPage("long")
        val viewHeight = number("window.innerHeight")
        assertEquals("The page did not start at the top", 0.0, number("window.scrollY"), 0.5)

        click(text(R.string.browser_scroll_down))
        awaitCondition("the page to scroll down") { number("window.scrollY") > 0.0 }
        val afterDown = number("window.scrollY")
        assertEquals("Down did not move half a view", viewHeight / 2, afterDown, 2.0)

        click(text(R.string.browser_scroll_down))
        awaitCondition("the page to scroll down again") { number("window.scrollY") > afterDown + 1 }
        click(text(R.string.browser_scroll_up))
        awaitCondition("the page to scroll back up half a view") { abs(number("window.scrollY") - afterDown) <= 2.0 }
        logResult("TP-INST-09 scrolling: view=$viewHeight afterDown=$afterDown")
    }

    /** A new tab with bookmarks is longer than its space on a phone. A touch could move it; gaze needs Down. */
    @Test
    fun downReachesTheRestOfANewTab() {
        runBlocking { for (path in listOf("/", "/second", "/long")) bookmarks.add(Bookmark(server.url(path), "Bookmark of $path")) }
        awaitNode(hasText("Bookmark of /long") and hasClickAction(), "The newest bookmark")
        val title = text(R.string.browser_start_title)
        compose.waitForIdle()
        control(text(R.string.browser_scroll_up)).assertIsNotEnabled()
        pressToTheEnd(title, "The start page")
        compose.onNode(hasText(text(R.string.browser_safe_browsing_off))).assertIsDisplayed()
        control(text(R.string.browser_scroll_down)).assertIsNotEnabled()
        control(text(R.string.browser_scroll_up)).assertIsEnabled()

        // What the browser has to say stands at the top, so the page starts there again.
        typeAddress("eye control")
        awaitNode(hasText(text(R.string.browser_not_address_title)), "The not-an-address notice")
        compose.onNode(hasText(text(R.string.browser_not_address_title))).assertIsDisplayed()
        logResult("TP-INST-09 start page: read to its end with Down")
    }

    /**
     * The certificate notice is longer than its space on a phone. Its button stays in view; Up and
     * Down move its text first, and the page behind it only when the text is at its end.
     */
    @Test
    fun upAndDownMoveANoticeBeforeThePage() {
        typeAddress(server.url("/long"))
        awaitPage("long")
        onMain { tab.showNotice(BrowserNotice.CertificateError(CertificateProblem.DATE)) }
        val title = text(R.string.browser_certificate_title)
        val close = hasText(text(R.string.browser_notice_dismiss)) and hasClickAction()
        assertWhole(close, "Close")
        val length = pressToTheEnd(title, "The certificate notice")
        assertWhole(close, "Close, at the end of the notice")
        assertEquals("Down moved the page behind the notice", 0.0, number("window.scrollY"), 0.5)

        click(text(R.string.browser_scroll_down))
        awaitCondition("the page to scroll once the notice is at its end") { number("window.scrollY") > 0.0 }
        val page = number("window.scrollY")
        repeat(MAX_PRESSES) { if (scrollRange(title).value() > 0f) click(text(R.string.browser_scroll_up)) }
        assertEquals("Up did not reach the beginning of the notice", 0f, scrollRange(title).value(), 0.5f)
        assertEquals("Up moved the page before the notice", page, number("window.scrollY"), 2.0)

        click(close, "Close")
        awaitCondition("the notice to close") { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isEmpty() }
        logResult("TP-INST-09 notice: $length px longer than its space, read to its end with Down")
    }

    /** What a website asks is read whole and answered with the browser's own controls. */
    @Test
    fun questionsOfAWebsiteAreReadAndAnswered() {
        typeAddress(server.url("/questions"))
        awaitPage("questions")
        val title = text(R.string.browser_dialog_title)
        val ok = hasText(text(R.string.browser_dialog_ok)) and hasClickAction()
        fun ask(button: String) {
            click(text(R.string.browser_links))
            click(element(R.string.browser_kind_button, button))
            awaitNode(hasText(title) and isHeading(), "The website's question")
        }

        ask("Ask me")
        assertWhole(ok, "OK")
        assertActionsLabelled("Website's question")
        val length = pressToTheEnd(title, "The website's question")
        assertWhole(ok, "OK, at the end of the question")
        // The page waits for the answer, so there is nothing else to move.
        control(text(R.string.browser_scroll_down)).assertIsNotEnabled()
        click(ok, "OK")
        awaitCondition("the page to have the answer yes") { evaluateOrNull("window.sure") == "true" }

        ask("Ask me")
        click(text(R.string.browser_back))
        awaitCondition("the page to have the answer no after Back") { evaluateOrNull("window.sure") == "false" }

        ask("Ask my name")
        keyboard.willType("Eleni")
        click(text(R.string.browser_dialog_answer))
        awaitCondition("the page to have the typed answer") { evaluateOrNull("window.visitor") == JSONObject.quote("Eleni") }
        assertEquals("Nobody", keyboard.requests.last().initialText)
        logResult("TP-INST-09 questions: $length px longer than its space, read, answered yes, no and with text")
    }

    /**
     * The process of a page can end at any time. Then a list of its links, which is of no use any
     * more, must not hide the notice that says so, and there must be a way back to the page. The tab
     * is told as WebView tells it (TP-SEC-08 ends the process of a page itself).
     */
    @Test
    fun aPageThatEndsClosesItsListAndCanBeReloaded() {
        typeAddress(server.url("/"))
        awaitPage("first")
        click(text(R.string.browser_links))
        awaitNode(hasText(element(R.string.browser_kind_link, "Second page")), "The list of links")
        onMain { tab.onRendererGone(checkNotNull(tab.webView), crashed = true) }
        assertShown(hasText(text(R.string.browser_renderer_title)), "The notice that the page stopped working")
        for (id in listOf(R.string.browser_links, R.string.browser_select_area, R.string.browser_scroll_down)) {
            control(text(id)).assertIsNotEnabled()
        }
        // An action that failed because of it says less than that notice.
        onMain { tab.showNotice(BrowserNotice.ActionFailed) }
        assertEquals(BrowserNotice.RendererGone(crashed = true), tab.state.value.notice)

        click(text(R.string.browser_notice_dismiss))
        click(text(R.string.browser_menu))
        click(text(R.string.browser_reload))
        awaitPage("first")
        assertNull(tab.state.value.notice)
        logResult("TP-INST-09 a page that ended: its list closed for the notice, loaded again from the menu")
    }

    @Test
    fun tabsKeepTheirPagesAndStopAtFour() {
        typeAddress(server.url("/"))
        awaitPage("first")
        openTabs(count = 1)
        assertActionsLabelled("Tabs")
        assertShown(hasText("first") and hasText(text(R.string.browser_tab_current)), "The mark of the tab that is shown now")
        click(text(R.string.browser_tab_new))
        awaitCondition("a second tab") { session.tabs.value.size == 2 }
        assertShown(hasText(text(R.string.browser_start_title)) and isHeading(), "The second tab's start page")
        typeAddress(server.url("/second"))
        awaitPage("second")

        // The first tab still shows its page: it was kept, not loaded again.
        openTabs(count = 2)
        click("first")
        awaitPage("first")
        assertEquals("The first tab's page was loaded again", 1, server.requestsTo("/"))

        openTabs(count = 2)
        click(text(R.string.browser_tab_new))
        openTabs(count = 3)
        click(text(R.string.browser_tab_new))
        awaitCondition("four tabs") { session.tabs.value.size == BrowserSession.MAX_TABS }
        openTabs(count = 4)
        assertShown(hasText(tabLimitText()), "The tab limit")

        click(hasContentDescription(text(R.string.browser_tab_close_description, "second")), "Close, for the second tab")
        awaitCondition("three tabs") { session.tabs.value.size == 3 }
        awaitCondition("the tab limit to go") {
            compose.onAllNodes(hasText(tabLimitText())).fetchSemanticsNodes().isEmpty()
        }
        logResult("TP-INST-09 tabs: four opened, the fifth refused, one closed")
    }

    @Test
    fun bookmarksAreSavedOpenedAndRemoved() {
        typeAddress(server.url("/"))
        awaitPage("first")
        click(text(R.string.browser_menu))
        click(text(R.string.browser_add_bookmark))
        assertShown(hasText(text(R.string.browser_bookmark_added)), "The bookmark-saved notice")
        assertEquals(listOf(Bookmark(server.url("/"), "first")), bookmarks.items)
        click(text(R.string.browser_notice_dismiss))

        // A new tab offers the bookmark on its start page.
        openTabs(count = 1)
        click(text(R.string.browser_tab_new))
        assertShown(hasText(text(R.string.browser_start_title)) and isHeading(), "The new tab's start page")
        click("first")
        awaitPage("first")

        click(text(R.string.browser_menu))
        click(text(R.string.browser_bookmarks))
        assertShown(hasText(text(R.string.browser_bookmarks_title)) and isHeading(), "The bookmarks heading")
        assertActionsLabelled("Bookmarks")
        click(hasContentDescription(text(R.string.browser_bookmark_remove_description, "first")), "Remove, for the bookmark")
        assertShown(hasText(text(R.string.browser_bookmarks_empty)), "The empty bookmarks list")
        awaitCondition("the bookmark to be removed") { bookmarks.items.isEmpty() }
        logResult("TP-INST-09 bookmarks: saved, opened from a new tab, removed")
    }

    /**
     * WebView reports a page's title only when it changes, so not after Back, Forward or Reload.
     * The tab needs it then too: it names the tab, and the bookmark made from it.
     */
    @Test
    fun aPageKeepsItsNameAfterBackForwardAndReload() {
        typeAddress(server.url("/"))
        awaitPage("first")
        typeAddress(server.url("/second"))
        awaitPage("second")

        click(text(R.string.browser_back))
        awaitPage("first")
        awaitCondition("the first page's name after Back") { tab.state.value.title == "first" }
        click(text(R.string.browser_menu))
        click(text(R.string.browser_add_bookmark))
        assertShown(hasText(text(R.string.browser_bookmark_added)), "The bookmark-saved notice")
        assertEquals(listOf(Bookmark(server.url("/"), "first")), bookmarks.items)
        click(text(R.string.browser_notice_dismiss))

        click(text(R.string.browser_menu))
        click(text(R.string.browser_forward))
        awaitPage("second")
        awaitCondition("the second page's name after Forward") { tab.state.value.title == "second" }

        evaluate("window.loadedBefore = true")
        click(text(R.string.browser_menu))
        click(text(R.string.browser_reload))
        awaitCondition("the second page to be loaded again") { evaluateOrNull("window.loadedBefore === undefined") == "true" }
        awaitPage("second")
        awaitCondition("the second page's name after Reload") { tab.state.value.title == "second" }
        logResult("TP-INST-09 names: kept after Back, Forward and Reload")
    }

    @Test
    fun clearBrowsingDataAsksFirstThenClosesEveryTab() {
        typeAddress(server.url("/cookie"))
        awaitPage("cookie")
        val siteUrl = server.url("/")
        awaitCondition("the page's cookie") { cookieFor(siteUrl).contains("screen=1") }
        val tabBefore = session.currentId.value

        click(text(R.string.browser_menu))
        click(text(R.string.browser_clear_data))
        assertShown(hasText(text(R.string.browser_clear_data_question)), "The clear-data question")
        assertActionsLabelled("Clear browsing data")
        click(text(R.string.browser_cancel))
        assertEquals("Cancel changed the tab", tabBefore, session.currentId.value)
        assertTrue("Cancel deleted the cookie", cookieFor(siteUrl).contains("screen=1"))

        click(text(R.string.browser_menu))
        click(text(R.string.browser_clear_data))
        click(text(R.string.browser_clear_data_confirm))
        assertShown(hasText(text(R.string.browser_clear_data_done)), "The cleared notice")
        assertEquals("One new tab is expected after clearing", 1, session.tabs.value.size)
        assertNotEquals("The old tab is still open", tabBefore, session.currentId.value)
        awaitCondition("the cookie to be deleted") { !cookieFor(siteUrl).contains("screen=1") }
        logResult("TP-INST-09 clear browsing data: asked first, closed the tab, deleted the cookie")
    }

    // Operating the screen

    private val tab: BrowserTab
        get() = checkNotNull(session.currentTab) { "No tab is open" }

    /** Chooses the address field, and the keyboard returns [address] as if it had been typed. */
    private fun typeAddress(address: String) {
        keyboard.willType(address)
        click(addressButton(session.currentTab?.state?.value?.url), "The address button")
    }

    /** It shows the website and tells a screen reader the whole address. */
    private fun addressButton(url: String?): SemanticsMatcher =
        if (url == null) hasText(text(R.string.browser_address_empty)) else hasContentDescription(text(R.string.browser_address_description, url))

    /** Menu, then Tabs, while [count] tabs are open. */
    private fun openTabs(count: Int) {
        click(text(R.string.browser_menu))
        click(text(R.string.browser_tabs, count, BrowserSession.MAX_TABS))
        assertShown(hasText(text(R.string.browser_tabs_title)) and isHeading(), "The tabs heading")
    }

    /** A page element as the list names it, for example "Link: Second page". */
    private fun element(@StringRes kind: Int, name: String): String = text(R.string.browser_element, text(kind), name)

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun tabLimitText(): String =
        context.resources.getQuantityString(R.plurals.browser_tabs_full, BrowserSession.MAX_TABS, BrowserSession.MAX_TABS)

    private fun control(label: String): SemanticsNodeInteraction {
        val matcher = hasText(label) and hasClickAction()
        awaitNode(matcher, "Control \"$label\"")
        return compose.onNode(matcher)
    }

    private fun click(label: String) = click(hasText(label), "Control \"$label\"")

    private fun click(matcher: SemanticsMatcher, what: String) {
        val clickable = matcher and hasClickAction()
        awaitNode(clickable, what)
        compose.onNode(clickable).scrollToIfScrollable().performClick()
        compose.waitForIdle()
    }

    /** Rests the pointer on a control until the app selects it, then looks beside the screen for longer than the pause after a selection. */
    private fun select(matcher: SemanticsMatcher, what: String) {
        val control = matcher and hasClickAction()
        awaitNode(control, what)
        compose.waitForIdle()
        val middle = compose.onNode(control).assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInWindow.center
        val before = selections
        var steps = 0
        while (selections == before) {
            if (steps++ > POINTER_STEPS) throw AssertionError("$what did not answer to the pointer at $middle. Screen:\n${screen()}")
            point(ScreenPoint(middle.x, middle.y))
        }
        repeat(POINTER_STEPS_BESIDE) { point(ScreenPoint(-1_000f, -1_000f)) }
        assertEquals("Selections of $what", before + 1, selections)
    }

    private fun point(place: ScreenPoint) {
        pointerNanos += POINTER_STEP_NANOS
        pointer.value = GazeSample(pointerNanos, place, 1f, TrackingState.TRACKING, InputKind.EYE_GAZE)
        compose.waitForIdle()
    }

    private fun assertShown(matcher: SemanticsMatcher, what: String) {
        awaitNode(matcher, what)
        try {
            compose.onNode(matcher).scrollToIfScrollable().assertIsDisplayed()
        } catch (failure: Throwable) {
            throw AssertionError("$what is not displayed. Screen:\n${screen()}", failure)
        }
    }

    /** Nothing of it is cut off by the edge of the area that it is in. */
    private fun assertWhole(matcher: SemanticsMatcher, what: String) {
        awaitNode(matcher, what)
        compose.waitForIdle()
        val node = compose.onNode(matcher).assertIsDisplayed().fetchSemanticsNode()
        assertEquals("$what is cut off. Screen:\n${screen()}", node.size.height.toFloat(), node.boundsInRoot.height, 1f)
    }

    /** The height of a control that is whole. */
    private fun heightOf(matcher: SemanticsMatcher, what: String): Dp {
        assertWhole(matcher, what)
        return with(compose.density) { compose.onNode(matcher).fetchSemanticsNode().size.height.toDp() }
    }

    /** A narrow cell shows only its number; a screen reader always reads the whole name. */
    private fun areaCell(number: Int): SemanticsMatcher = hasContentDescription(text(R.string.browser_area_cell, number)) and hasClickAction()

    /** How far the text that begins with [title] is moved, and how far it can be. */
    private fun scrollRange(title: String): ScrollAxisRange {
        val moves = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(hasText(title))
        return compose.onNode(moves).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    }

    /** Presses Down until the end of what begins with [title]. Returns by how many pixels it is longer than its space. */
    private fun pressToTheEnd(title: String, what: String): Float {
        compose.waitForIdle()
        val length = scrollRange(title).maxValue()
        assertTrue("$what fits into its space on this screen, so this would show nothing", length > 0f)
        repeat(MAX_PRESSES) { if (scrollRange(title).value() < length) click(text(R.string.browser_scroll_down)) }
        assertEquals("$what is not at its end after $MAX_PRESSES presses", length, scrollRange(title).value(), 0.5f)
        return length
    }

    /** Every node with a click action has a text or a description, as in AppNavigationTest (TP-INST-02). */
    private fun assertActionsLabelled(screen: String) {
        compose.waitForIdle()
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("$screen shows no actionable element", nodes.isNotEmpty())
        for (node in nodes) {
            val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
            assertTrue("$screen has an actionable element without a label: $node", label.isNotBlank() || description.isNotBlank())
        }
    }

    private fun awaitNode(matcher: SemanticsMatcher, what: String) =
        awaitCondition(what) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    /**
     * Waits while Compose keeps running: under the v2 test APIs, effects and recomposition run
     * only when the test advances the clock, which [androidx.compose.ui.test.junit4.ComposeTestRule.waitUntil] does.
     */
    private fun awaitCondition(what: String, timeoutMillis: Long = TIMEOUT_MILLIS, condition: () -> Boolean) {
        try {
            compose.waitUntil(timeoutMillis) { condition() }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Timed out after $timeoutMillis ms waiting for $what. Screen:\n${screen()}", timeout)
        }
    }

    private fun screen(): String =
        runCatching { compose.onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE) }
            .getOrElse { "(semantics tree unavailable: $it)" }

    // The page

    /** Waits until the tab shows the test page called [name], loaded completely. */
    private fun awaitPage(name: String) = try {
        awaitCondition("the test page $name") {
            evaluateOrNull("window.testPage === " + JSONObject.quote(name) + " && document.readyState === 'complete'") == "true" &&
                session.currentTab?.state?.value?.loading == false
        }
    } catch (failure: AssertionError) {
        throw AssertionError("Touches of the page that is shown instead: ${evaluateOrNull("window.touches")}. ${failure.message}", failure)
    }

    private fun pageHasWindowFocus(): Boolean = onMain { checkNotNull(tab.webView).hasWindowFocus() }

    /** A short touch in the middle of the page's first element that [selector] finds. It goes through the window, as a finger's does. */
    private fun touch(selector: String) {
        val view = checkNotNull(tab.webView)
        val corner = IntArray(2)
        onMain { view.getLocationOnScreen(corner) }
        val place = JSONArray(
            evaluate(
                "(function () { var r = document.querySelector(" + JSONObject.quote(selector) + ").getBoundingClientRect();" +
                    "return [(r.left + r.right) / 2 / window.innerWidth, (r.top + r.bottom) / 2 / window.innerHeight]; })()",
            ),
        )
        val x = corner[0] + (place.getDouble(0) * view.width).toFloat()
        val y = corner[1] + (place.getDouble(1) * view.height).toFloat()
        val start = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
            InstrumentationRegistry.getInstrumentation().sendPointerSync(event)
            event.recycle()
            Thread.sleep(TOUCH_MILLIS)
        }
    }

    private fun number(script: String): Double = evaluateOrNull(script)?.toDoubleOrNull() ?: Double.NaN

    private fun cookieFor(url: String): String = onMain { CookieManager.getInstance().getCookie(url) }.orEmpty()

    private fun evaluate(script: String): String? {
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

    private fun evaluateOrNull(script: String): String? = try {
        evaluate(script)
    } catch (_: IllegalStateException) {
        null
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val SCRIPT_TIMEOUT_MILLIS = 5_000L

        /** How long a finger's touch lasts. */
        const val TOUCH_MILLIS = 60L

        /** Longer than a window of the phone needs to open. */
        const val WINDOW_OPENS_MILLIS = 2_000L

        /** 520 x 296 dp, what a phone of 568 x 320 dp leaves between its bars, less the Select bar of 120 dp. */
        val LOW_WINDOW = DpSize(400.dp, 296.dp)

        /** Of a target in the size that the app starts with, but for what is lost in rounding to pixels. */
        val LEAST_HEIGHT = 79.dp

        /** More than the longest notice or question of these tests needs. */
        const val MAX_PRESSES = 12

        /** 20 places of the pointer a second; the dwell time is the shortest of the app, 0.4 seconds. */
        const val POINTER_STEP_NANOS = 50_000_000L
        const val POINTER_STEPS = 60
        const val POINTER_STEPS_BESIDE = 12

        /** A page's script that lists what was touched and where, and how large the page's view was then. */
        const val NOTE_TOUCHES = "<script>window.touches = []; document.addEventListener('pointerdown', function (e) {" +
            "window.touches.push(e.target.tagName + ' at ' + Math.round(e.clientX) + ',' + Math.round(e.clientY) +" +
            "' in ' + window.innerWidth + 'x' + window.innerHeight); }, true);</script>"

        /** Longer than any phone has room for beside its buttons. */
        val LONG_QUESTION = "This is a long question of a website. ".repeat(20) + "Are you sure?"

        /** Up, Links, Area and Down: with a page they all work. */
        val PAGE_CONTROLS = listOf(
            R.string.browser_scroll_up,
            R.string.browser_links,
            R.string.browser_select_area,
            R.string.browser_scroll_down,
        )
    }
}

/** Answers the browser's text requests in place of the gaze keyboard, with the answers the test queued. */
private class ScriptedKeyboard : TextEntryRequester {

    val requests = CopyOnWriteArrayList<TextEntryRequest>()
    private val answers = ConcurrentLinkedQueue<TextEntryResult>()

    fun willType(text: String) {
        answers += TextEntryResult.Done(text)
    }

    fun willCancel() {
        answers += TextEntryResult.Cancelled
    }

    override suspend fun requestText(request: TextEntryRequest): TextEntryResult {
        requests += request
        return answers.poll() ?: TextEntryResult.Cancelled
    }
}

/** Bookmarks in memory, kept as the stored ones are: newest first, one per address (BookmarkStoreTest tests the store). */
private class MemoryBookmarks : BookmarkRepository {

    private val stored = MutableStateFlow(StoredBookmarks())
    override val bookmarks: Flow<StoredBookmarks> = stored

    val items: List<Bookmark> get() = stored.value.items

    override suspend fun add(bookmark: Bookmark): BookmarkAddResult {
        val items = stored.value.items
        val existed = items.any { it.url == bookmark.url }
        if (!existed && items.size >= Bookmark.MAX_BOOKMARKS) return BookmarkAddResult.FULL
        stored.value = StoredBookmarks(listOf(bookmark) + items.filterNot { it.url == bookmark.url })
        return if (existed) BookmarkAddResult.UPDATED else BookmarkAddResult.ADDED
    }

    override suspend fun remove(url: String) {
        stored.value = StoredBookmarks(stored.value.items.filterNot { it.url == url })
    }

    override suspend fun clear() {
        stored.value = StoredBookmarks()
    }
}

/**
 * Scrolls the node into view when it is inside scrolling content; controls outside it (the
 * toolbar, a panel's header) are shown already.
 */
private fun SemanticsNodeInteraction.scrollToIfScrollable(): SemanticsNodeInteraction {
    var parent = fetchSemanticsNode().parent
    while (parent != null) {
        if (parent.config.contains(SemanticsActions.ScrollBy)) return performScrollTo()
        parent = parent.parent
    }
    return this
}
