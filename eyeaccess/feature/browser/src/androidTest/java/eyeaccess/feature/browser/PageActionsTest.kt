package eyeaccess.feature.browser

import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.engine.browser.ElementKind
import eyeaccess.core.engine.browser.PageFieldKind
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The page actions the gaze browser uses (DECISIONS.md ADR-029), with a real tab: a finger tap for
 * buttons, script focus and text insertion for fields, English and Greek, lists chosen by script,
 * and scrolling. Each test logs which events the page saw, so the CI log records how the text
 * arrived on each WebView version (trusted editing input or the fallback's untrusted event).
 */
@RunWith(AndroidJUnit4::class)
class PageActionsTest {

    private lateinit var host: TabTestHost
    private lateinit var site: TestWebServer

    @Before
    fun start() {
        host = TabTestHost.start()
        site = TestWebServer(ServerCertificates.valid())
        site.page("/form", testPage("form", FORM))
        site.page("/drawn", testPage("drawn", DRAWN))
        site.page("/hidden", testPage("hidden", HIDDEN))
        site.page("/long", testPage("long", "<p id=\"top\">Top</p><div style=\"height: 6000px\"></div><p>Bottom</p>"))
    }

    @After
    fun stop() {
        host.close()
        site.close()
    }

    @Test
    fun aTapPressesAButtonWithTrustedEvents() {
        host.openPage(site.url("/form"), "form")
        val button = host.element("Press me")
        assertEquals(ElementKind.BUTTON, button.kind)
        assertTrue("The tap was not delivered", runBlocking { host.tab.actions.activate(button) })
        val clicked = waitUntil(WAIT_MILLIS) { events().contains("click:press:true") }
        assertTrue("The page saw no click; events ${events()}, button $button", clicked)
        logResult("Page actions tap: ${events()}")
    }

    @Test
    fun typedTextReplacesFieldTextInEnglishAndGreek() {
        host.openPage(site.url("/form"), "form")
        val name = host.element("Name")
        assertEquals(PageFieldKind.TEXT, name.field)
        assertEquals("Old text", runBlocking { host.tab.actions.readText(name, 100) })
        assertTrue(runBlocking { host.tab.actions.focus(name) })
        assertTrue("English text was not entered", runBlocking { host.tab.actions.insertText(name, ENGLISH) })
        assertEquals(JSONObject.quote(ENGLISH), host.evaluate("document.getElementById('name').value"))

        val search = host.element("Search words")
        assertEquals(PageFieldKind.SEARCH, search.field)
        assertTrue("Greek text was not entered", runBlocking { host.tab.actions.insertText(search, GREEK) })
        assertEquals(JSONObject.quote(GREEK), host.evaluate("document.getElementById('search').value"))

        val notes = host.element("Notes")
        assertEquals(PageFieldKind.MULTILINE, notes.field)
        assertTrue("Text was not entered in a text area", runBlocking { host.tab.actions.insertText(notes, MIXED) })
        assertEquals(JSONObject.quote(MIXED), host.evaluate("document.getElementById('notes').value"))

        val editor = host.element("Editor")
        assertEquals(PageFieldKind.EDITABLE, editor.field)
        assertTrue("Text was not entered in an editable area", runBlocking { host.tab.actions.insertText(editor, GREEK) })
        assertEquals(JSONObject.quote(GREEK), host.evaluate("document.getElementById('editor').innerText.replace(/\\n$/, '')"))

        logResult("Page actions text: ${events()}")
        assertTrue("The page was not told about the new text", events().any { it.startsWith("input:name:") })
    }

    @Test
    fun aPasswordIsNeverReadButCanBeTyped() {
        host.openPage(site.url("/form"), "form")
        val secret = host.element("Secret")
        assertEquals(PageFieldKind.PASSWORD, secret.field)
        assertNull("A password was read", runBlocking { host.tab.actions.readText(secret, 100) })
        assertTrue(runBlocking { host.tab.actions.insertText(secret, "Pässwörd-Κωδικός") })
        assertEquals(JSONObject.quote("Pässwörd-Κωδικός"), host.evaluate("document.getElementById('secret').value"))
    }

    @Test
    fun aListIsReadAndChosenFrom() {
        host.openPage(site.url("/form"), "form")
        val colour = host.element("Colour")
        assertEquals(ElementKind.SELECT, colour.kind)
        val options = runBlocking { host.tab.actions.options(colour) }
        assertNotNull(options)
        assertEquals(listOf("Red", "Green", "Blue"), options!!.options.map { it.label })
        assertEquals(listOf(true, false, false), options.options.map { it.selected })
        assertTrue(runBlocking { host.tab.actions.chooseOption(colour, 2) })
        assertEquals("\"blue\"", host.evaluate("document.getElementById('colour').value"))
        assertTrue("The page was not told about the choice", waitUntil(WAIT_MILLIS) { events().contains("change:colour") })
    }

    /** Many websites make a checkbox, a round button or a list transparent and draw their own under it. */
    @Test
    fun whatAWebsiteDrawsItselfIsListedAndChosen() {
        host.openPage(site.url("/drawn"), "drawn")
        val agree = host.element("I agree")
        assertEquals(ElementKind.CHECKBOX, agree.kind)
        assertTrue("The tap was not delivered", runBlocking { host.tab.actions.activate(agree) })
        assertTrue("The checkbox was not ticked", waitUntil(WAIT_MILLIS) { host.evaluate("document.getElementById('agree').checked") == "true" })
        assertTrue(host.activate("By post"))
        assertTrue("The round button was not chosen", waitUntil(WAIT_MILLIS) { host.evaluate("document.getElementById('post').checked") == "true" })
        // A list without a name of its own is called what it shows.
        assertTrue(runBlocking { host.tab.actions.chooseOption(host.element("Cyprus"), 1) })
        assertEquals("\"Greece\"", host.evaluate("document.getElementById('country').value"))
        // What nobody can see or touch stays out: a trap for robots under the text, a transparent button.
        assertEquals(listOf("I agree", "By post", "Greece"), host.elements().elements.map { it.name })
        logResult("Page actions drawn by the website: ticked, chosen and picked")
    }

    /** Many others hide them altogether and draw their own beside the label, which then takes the touch. */
    @Test
    fun whatOnlyItsLabelWorksIsListedAndChosen() {
        host.openPage(site.url("/hidden"), "hidden")
        val news = host.element("News by email")
        assertEquals(ElementKind.CHECKBOX, news.kind)
        assertEquals(
            listOf("News by email", "In the evening", "Dark colours", "I accept the terms of this website", "the terms of this website"),
            host.elements().elements.map { it.name },
        )
        val controls = mapOf("news" to "News by email", "evening" to "In the evening", "dark" to "Dark colours", "terms" to "I accept the terms of this website")
        for ((id, name) in controls) {
            assertTrue("$name could not be chosen", host.activate(name))
            assertTrue("$name was not ticked", waitUntil(WAIT_MILLIS) { host.evaluate("document.getElementById('$id').checked") == "true" })
        }
        // A click on a label that holds a link ticks the box and does not follow the link.
        assertEquals("\"hidden\"", host.evaluate("window.testPage"))
        assertEquals("The page was not told about each choice once", controls.keys.toList(), events().map { it.substringBefore(':') })
        logResult("Page actions by label: ${events()}")

        val again = host.element("News by email")
        host.evaluate(
            "(function () { var cover = document.createElement('div'); document.body.appendChild(cover);" +
                "cover.setAttribute('style', 'position: fixed; left: 0; top: 0; width: 100%; height: 100%; background: white;'); })()",
        )
        assertFalse("A covered label was clicked", runBlocking { host.tab.actions.activate(again) })
        assertEquals("true", host.evaluate("document.getElementById('news').checked"))
    }

    @Test
    fun upAndDownMoveThePage() {
        host.openPage(site.url("/long"), "long")
        assertTrue(runBlocking { host.tab.actions.scroll(0.5) })
        val down = host.evaluate("window.scrollY")!!.toDouble()
        assertTrue(runBlocking { host.tab.actions.scroll(-0.5) })
        val up = host.evaluate("window.scrollY")!!.toDouble()
        logResult("Page actions scroll: down=$down up=$up")
        assertTrue("Down did not move the page", down > 0.0)
        assertEquals(0.0, up, 1.0)
    }

    /** The events the form page recorded; page text never, only element ids and event facts. */
    private fun events(): List<String> {
        val json = host.evaluate("window.events || []") ?: return emptyList()
        val array = JSONArray(json)
        return List(array.length()) { array.getString(it) }
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
        const val ENGLISH = "Hello EyeAccess, it's 10 o'clock"
        const val GREEK = "Καλημέρα, κόσμε! Ώρα για καφέ; Ϊ ΐ ΰ τέλος"
        const val MIXED = "Ελληνικά and English, 2026"

        /** Transparent controls over what the website draws, as many websites have them. */
        const val DRAWN =
            "<style>.own { position: relative; min-height: 48px; margin: 12px 0; padding-left: 60px; }" +
                ".own input { position: absolute; left: 0; top: 0; width: 44px; height: 44px; min-height: 0; margin: 0; opacity: 0; z-index: 1; }" +
                ".own label::before { content: ''; position: absolute; left: 0; top: 0; width: 40px; height: 40px; border: 2px solid; }</style>" +
                "<div style=\"position: relative; z-index: 0;\"><p style=\"background: white;\">Tell us more</p>" +
                "<input name=\"website\" type=\"text\" style=\"position: absolute; left: 0; top: 0; height: 16px; min-height: 0; margin: 0; opacity: 0; z-index: -1;\"></div>" +
                "<div class=\"own\"><input id=\"agree\" type=\"checkbox\"><label for=\"agree\">I agree</label></div>" +
                "<div class=\"own\"><input id=\"post\" name=\"how\" type=\"radio\"><label for=\"post\">By post</label></div>" +
                "<div style=\"position: relative; height: 60px;\">Cyprus<select id=\"country\" " +
                "style=\"position: absolute; left: 0; top: 0; width: 100%; height: 100%; margin: 0; opacity: 0;\">" +
                "<option>Cyprus</option><option>Greece</option></select></div>" +
                "<button type=\"button\" style=\"opacity: 0;\">Nobody sees this</button>"

        /** Controls that nobody can touch: under the box their label draws, or not displayed. The page notes what it is told. */
        const val HIDDEN =
            "<style>.own { position: relative; margin: 20px 0; padding-left: 36px; } .own a { display: inline; margin: 0; }" +
                ".own input { position: absolute; left: 0; z-index: -1; width: 20px; height: 20px; min-height: 0; margin: 0; opacity: 0; }" +
                ".own label { position: relative; }" +
                ".own label::before { content: ''; position: absolute; left: -36px; top: 0; width: 20px; height: 20px; border: 2px solid; }</style>" +
                "<div class=\"own\"><input id=\"news\" type=\"checkbox\"><label for=\"news\">News by email</label></div>" +
                "<div class=\"own\"><input id=\"evening\" name=\"when\" type=\"radio\"><label for=\"evening\">In the evening</label></div>" +
                "<p><label>Dark colours <input id=\"dark\" type=\"checkbox\" style=\"display: none;\"></label></p>" +
                "<div class=\"own\"><input id=\"terms\" type=\"checkbox\"><label for=\"terms\">I accept <a href=\"/long\">the terms of this website</a></label></div>" +
                "<p><input id=\"gone\" type=\"checkbox\" style=\"display: none;\"><label for=\"gone\" style=\"visibility: hidden;\">Nobody sees this</label></p>" +
                "<script>window.events = []; document.addEventListener('change', function (e) {" +
                " window.events.push(e.target.id + ':' + e.type + ':' + e.isTrusted); });</script>"

        /** Labels outside their fields, so each field's name is exactly its label. */
        const val FORM =
            "<button id=\"press\">Press me</button>" +
                "<label for=\"name\">Name</label><input id=\"name\" type=\"text\" value=\"Old text\">" +
                "<label for=\"search\">Search words</label><input id=\"search\" type=\"search\">" +
                "<label for=\"secret\">Secret</label><input id=\"secret\" type=\"password\" value=\"old secret\">" +
                "<label for=\"notes\">Notes</label><textarea id=\"notes\"></textarea>" +
                "<div id=\"editor\" contenteditable=\"true\" aria-label=\"Editor\"></div>" +
                "<label for=\"colour\">Colour</label><select id=\"colour\">" +
                "<option value=\"red\">Red</option><option value=\"green\">Green</option><option value=\"blue\">Blue</option></select>" +
                "<script>window.events = [];" +
                "document.getElementById('press').addEventListener('click', function (e) { window.events.push('click:press:' + e.isTrusted); });" +
                "['name', 'search', 'secret', 'notes', 'editor', 'colour'].forEach(function (id) {" +
                "  var el = document.getElementById(id);" +
                "  el.addEventListener('input', function (e) { window.events.push('input:' + id + ':' + (e.inputType || '') + ':' + e.isTrusted); });" +
                "  el.addEventListener('change', function () { window.events.push('change:' + id); }); });" +
                "</script>"
    }
}
