package eyeaccess.core.engine.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** TEST_PLAN TP-UNIT-09: the parser for the page-element script's results. */
class PageElementParserTest {

    private fun item(
        token: String = "e1",
        kind: String = "link",
        name: String = "Home",
        url: String? = "https://example.com/",
        field: String? = null,
        maxLength: Int? = null,
        x: String = "10",
        y: String = "20",
        w: String = "100",
        h: String = "40",
    ): String {
        val parts = mutableListOf(
            "\"t\":${quote(token)}",
            "\"k\":${quote(kind)}",
            "\"n\":${quote(name)}",
            "\"x\":$x",
            "\"y\":$y",
            "\"w\":$w",
            "\"h\":$h",
        )
        if (url != null) parts += "\"u\":${quote(url)}"
        if (field != null) parts += "\"f\":${quote(field)}"
        if (maxLength != null) parts += "\"m\":$maxLength"
        return parts.joinToString(prefix = "{", postfix = "}", separator = ",")
    }

    private fun result(vararg items: String) = items.joinToString(prefix = "{\"v\":1,\"items\":[", postfix = "]}", separator = ",")

    private fun quote(text: String): String = buildString {
        append('"')
        for (c in text) {
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c.code < 0x20 -> append("\\u%04x".format(c.code))
                else -> append(c)
            }
        }
        append('"')
    }

    @Test
    fun onlyAHiddenCheckboxOrRoundButtonStandsForItsLabel() {
        fun byLabel(kind: String, flag: String) =
            PageElementParser.parse(result(item(kind = kind, url = null).dropLast(1) + ",\"l\":$flag}")).elements.single().byLabel
        assertTrue(byLabel("checkbox", "true"))
        assertTrue(byLabel("radio", "true"))
        assertFalse(byLabel("checkbox", "false"))
        assertFalse("Text is not a flag", byLabel("checkbox", "\"true\""))
        assertFalse("A button is always tapped", byLabel("button", "true"))
        assertFalse(PageElementParser.parse(result(item(kind = "checkbox", url = null))).elements.single().byLabel)
    }

    @Test
    fun theScriptsMoreFlagMarksTheResultIncomplete() {
        val complete = PageElementParser.parse("{\"v\":1,\"more\":false,\"items\":[${item()}]}")
        assertFalse(complete.incomplete)
        val more = PageElementParser.parse("{\"v\":1,\"more\":true,\"items\":[${item()}]}")
        assertTrue(more.incomplete)
        assertEquals(1, more.elements.size)
        // Only the JSON literal counts.
        assertFalse(PageElementParser.parse("{\"v\":1,\"more\":\"true\",\"items\":[${item()}]}").incomplete)
        assertFalse(PageElementParser.parse("{\"v\":1,\"more\":1,\"items\":[${item()}]}").incomplete)
    }

    @Test
    fun wellFormedResultsAreRead() {
        val parsed = PageElementParser.parse(
            result(
                item(),
                item(token = "e2", kind = "button", name = "Search", url = null),
                item(token = "e3", kind = "field", name = "Search the site", url = null, field = "search", maxLength = 120),
                item(token = "e4", kind = "field", name = "Password", url = null, field = "password"),
                item(token = "e5", kind = "field", name = "Notes", url = null, field = "textarea"),
            ),
        )
        assertFalse(parsed.incomplete)
        assertEquals(5, parsed.elements.size)
        val link = parsed.elements[0]
        assertEquals(ElementKind.LINK, link.kind)
        assertEquals("Home", link.name)
        assertEquals("https://example.com/", link.url)
        assertEquals(ViewRect(10f, 20f, 100f, 40f), link.bounds)
        assertNull(link.field)
        assertEquals(ElementKind.BUTTON, parsed.elements[1].kind)
        assertEquals(PageFieldKind.SEARCH, parsed.elements[2].field)
        assertEquals(120, parsed.elements[2].maxLength)
        assertEquals(PageFieldKind.PASSWORD, parsed.elements[3].field)
        assertEquals(PageFieldKind.MULTILINE, parsed.elements[4].field)
    }

    @Test
    fun aPlaceIsInsideAnElementUpToItsEdges() {
        val bounds = ViewRect(10f, 20f, 100f, 40f)
        for ((x, y) in listOf(10f to 20f, 60f to 40f, 109f to 59f)) assertTrue("$x, $y", bounds.contains(x, y))
        for ((x, y) in listOf(9f to 40f, 110f to 40f, 60f to 19f, 60f to 60f)) assertFalse("$x, $y", bounds.contains(x, y))
    }

    @Test
    fun malformedOrUnexpectedResultsGiveNoElements() {
        val bad = listOf(
            null, "", "null", "[]", "{}", "42", "\"text\"", "{\"v\":2,\"items\":[]}", "{\"v\":\"1\",\"items\":[]}",
            "{\"v\":1,\"items\":{}}", "{\"v\":1}", "{\"v\":1,\"items\":[", "{v:1,items:[]}", "{\"v\":1,\"items\":[]} trailing",
            "{\"v\":1.5,\"items\":[]}", "\uFEFF{\"v\":1,\"items\":[]}",
        )
        for (text in bad) assertTrue(text.toString(), PageElementParser.parse(text).elements.isEmpty())
    }

    @Test
    fun oversizedResultsAreRefusedUnread() {
        val name = "a".repeat(1_000)
        val items = (1..2_000).map { item(token = "e$it", name = name) }
        val text = result(*items.toTypedArray())
        assertTrue(text.length > PageElementParser.MAX_RESULT_CHARS)
        assertEquals(PageElements.EMPTY, PageElementParser.parse(text))
    }

    @Test
    fun atMostTheMaximumNumberOfElementsIsKept() {
        val items = (1..(PageElementParser.MAX_ELEMENTS + 50)).map { item(token = "e$it") }
        val parsed = PageElementParser.parse(result(*items.toTypedArray()))
        assertEquals(PageElementParser.MAX_ELEMENTS, parsed.elements.size)
        assertTrue(parsed.incomplete)
    }

    @Test
    fun entriesWithMissingOrInvalidFieldsAreDropped() {
        val parsed = PageElementParser.parse(
            result(
                "{\"k\":\"link\",\"n\":\"x\",\"x\":1,\"y\":1,\"w\":1,\"h\":1}", // no token
                item(token = "x1"), // token outside the expected form
                item(token = "e1; alert(1)"),
                item(token = "e2", kind = "iframe"), // unknown kind
                item(token = "e3", w = "0"), // empty
                item(token = "e4", h = "-5"),
                item(token = "e5", x = "\"10\""), // a string, not a number
                item(token = "e6", y = "1e400"), // not finite as a float
                item(token = "e7", x = "2000000"), // far outside any screen
                item(token = "e8", w = "null"),
                "[1,2,3]",
                "\"e9\"",
                item(token = "e10"), // the only valid entry
                item(token = "e10", name = "duplicate token"),
            ),
        )
        assertEquals(listOf("e10"), parsed.elements.map { it.token })
        assertTrue(parsed.incomplete)
    }

    @Test
    fun namesAreCleanedShortenedAndNeverMarkup() {
        val hostile = "<img src=x onerror=alert(1)>\u202Egnp.exe\u0000\n\t  Click\u00A0here\u200B" + "x".repeat(500)
        val parsed = PageElementParser.parse(result(item(name = hostile)))
        val name = parsed.elements.single().name
        // Markup is kept as literal text (EyeAccess shows names as plain text, never as HTML).
        assertTrue(name.startsWith("<img src=x onerror=alert(1)>gnp.exe Click here"))
        assertFalse(name.contains('\u202E'))
        assertFalse(name.contains('\u0000'))
        assertFalse(name.contains('\u200B'))
        assertTrue(name.length <= PageElementParser.MAX_NAME_CHARS)
        assertTrue(name.endsWith("\u2026"))
    }

    @Test
    fun linkAddressesAreKeptOnlyWhenTheNavigationPolicyAllowsThem() {
        val parsed = PageElementParser.parse(
            result(
                item(token = "e1", url = "javascript:alert(1)"),
                item(token = "e2", url = "intent://x#Intent;end"),
                item(token = "e3", url = "http://example.com/"),
                item(token = "e4", url = "https://user:pw@example.com/"),
                item(token = "e5", url = "https://example.com/" + "a".repeat(PageElementParser.MAX_URL_CHARS)),
                item(token = "e6", url = "https://example.com/ok"),
                item(token = "e7", kind = "button", url = "https://example.com/not-a-link"),
            ),
        )
        assertEquals(7, parsed.elements.size)
        assertEquals(listOf(null, null, null, null, null, "https://example.com/ok", null), parsed.elements.map { it.url })
    }

    @Test
    fun fieldDetailsAreReadOnlyForTextFields() {
        val parsed = PageElementParser.parse(
            result(
                item(token = "e1", kind = "field", url = null, field = "unknown-kind", maxLength = 0),
                item(token = "e2", kind = "button", url = null, field = "password", maxLength = 10),
                item(token = "e3", kind = "field", url = null, field = "email", maxLength = -3),
            ),
        )
        assertEquals(PageFieldKind.TEXT, parsed.elements[0].field)
        assertNull(parsed.elements[0].maxLength)
        assertNull(parsed.elements[1].field)
        assertNull(parsed.elements[1].maxLength)
        assertEquals(PageFieldKind.EMAIL, parsed.elements[2].field)
        assertNull(parsed.elements[2].maxLength)
    }

    @Test
    fun pageElementTextIsKeptOutOfItsStringForm() {
        val element = PageElementParser.parse(result(item(name = "Private name"))).elements.single()
        assertFalse(element.toString().contains("Private"))
        assertFalse(element.toString().contains("example.com"))
    }

    @Test
    fun deeplyNestedOrRandomInputNeverThrows() {
        assertTrue(PageElementParser.parse("[".repeat(100_000)).elements.isEmpty())
        assertTrue(PageElementParser.parse("{\"v\":1,\"items\":[" + "[".repeat(50_000) + "]".repeat(50_000) + "]}").elements.isEmpty())
        val random = Random(7)
        val alphabet = "{}[]\":,0123456789.-+eEtrufalsn \\u\"vitemskxyhw"
        repeat(20_000) {
            val text = buildString { repeat(random.nextInt(0, 80)) { append(alphabet[random.nextInt(alphabet.length)]) } }
            PageElementParser.parse(text)
        }
    }

    @Test
    fun displayTextShortensAtCharacterBoundaries() {
        assertEquals("ab", DisplayText.clean("  a\u202Eb  ", 10))
        assertEquals("abcd\u2026", DisplayText.clean("abcdefgh", 5))
        val emoji = "\uD83D\uDE00"
        val cleaned = DisplayText.clean("abc$emoji$emoji", 5)
        assertFalse(cleaned.dropLast(1).lastOrNull()?.isHighSurrogate() ?: false)
        assertEquals("\u2026", DisplayText.clean("abc", 1))
    }

    @Test
    fun displayAddressesDropTheSchemeAndALoneTrailingSlash() {
        assertEquals("example.com", DisplayText.address("https://example.com/"))
        assertEquals("example.com/a/", DisplayText.address("https://example.com/a/"))
        assertEquals("example.com/a?b=c", DisplayText.address("HTTPS://example.com/a?b=c"))
    }
}
