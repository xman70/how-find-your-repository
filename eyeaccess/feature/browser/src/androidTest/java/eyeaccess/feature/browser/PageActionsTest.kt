package eyeaccess.feature.browser

import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.engine.browser.ElementKind
import eyeaccess.core.engine.browser.PageFieldKind
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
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
