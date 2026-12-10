package eyeaccess.core.engine.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The string literals the browser's page scripts are built from (TEST_PLAN TP-UNIT-09). */
class JsLiteralTest {

    @Test
    fun printableAsciiStaysReadable() {
        assertEquals("\"Hello world 123\"", JsLiteral.string("Hello world 123"))
        assertEquals("\"\"", JsLiteral.string(""))
    }

    @Test
    fun quotesBackslashesAndAngleBracketsAreEscaped() {
        assertEquals("\"\\u0022\"", JsLiteral.string("\""))
        assertEquals("\"\\u005c\"", JsLiteral.string("\\"))
        assertEquals("\"\\u003c/script\\u003e\"", JsLiteral.string("</script>"))
        assertEquals("\"it's\"", JsLiteral.string("it's"))
    }

    @Test
    fun lineBreaksAndLineSeparatorsAreEscaped() {
        assertEquals("\"a\\u000ab\\u000dc\\u2028d\\u2029e\\u0000\"", JsLiteral.string("a\nb\rc\u2028d\u2029e\u0000"))
    }

    @Test
    fun greekAndSurrogatePairsBecomeUnicodeEscapes() {
        assertEquals("\"\\u039a\\u03b1\\u03bb\\u03b7\\u03bc\\u03ad\\u03c1\\u03b1\"", JsLiteral.string("Καλημέρα"))
        // U+1F600 is the surrogate pair D83D DE00.
        assertEquals("\"\\ud83d\\ude00\"", JsLiteral.string("\uD83D\uDE00"))
    }

    @Test
    fun theLiteralNeverContainsAQuoteBackslashOrNonAsciiCharacterOfItsOwn() {
        val random = Random(20261210)
        repeat(20_000) {
            val length = random.nextInt(0, 40)
            val text = buildString { repeat(length) { append(random.nextInt(0, 0x10000).toChar()) } }
            val literal = JsLiteral.string(text)
            assertTrue(literal.startsWith("\"") && literal.endsWith("\""))
            val body = literal.substring(1, literal.length - 1)
            // Every backslash starts a \uXXXX escape, and nothing else needs one.
            var i = 0
            while (i < body.length) {
                val c = body[i]
                assertTrue("unexpected character ${c.code}", c.code in 0x20..0x7E && c != '"' && c != '<' && c != '>')
                if (c == '\\') {
                    assertEquals('u', body[i + 1])
                    assertTrue(body.substring(i + 2, i + 6).all { it in '0'..'9' || it in 'a'..'f' })
                    i += 6
                } else {
                    i++
                }
            }
            assertEquals(text, decode(literal))
        }
    }

    /** Reverses [JsLiteral.string], to show that nothing is lost. */
    private fun decode(literal: String): String {
        val body = literal.substring(1, literal.length - 1)
        val out = StringBuilder()
        var i = 0
        while (i < body.length) {
            if (body[i] == '\\') {
                out.append(body.substring(i + 2, i + 6).toInt(16).toChar())
                i += 6
            } else {
                out.append(body[i])
                i++
            }
        }
        return out.toString()
    }
}
