package eyeaccess.core.engine.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The action scripts' small results (ARCHITECTURE §11: script results are untrusted). */
class ScriptValuesTest {

    @Test
    fun onlyTheLiteralTrueIsTrue() {
        assertTrue(ScriptValues.isTrue("true"))
        for (other in listOf(null, "", "false", "\"true\"", "1", "True", " true", "null")) {
            assertFalse(other.toString(), ScriptValues.isTrue(other))
        }
    }

    @Test
    fun stringsAreReadOnlyWhenTheyAreShortJsonStrings() {
        assertEquals("Καλημέρα \"κόσμε\"", ScriptValues.string("\"Καλημέρα \\\"κόσμε\\\"\"", 50))
        assertEquals("", ScriptValues.string("\"\"", 0))
        assertNull(ScriptValues.string("null", 10))
        assertNull(ScriptValues.string("42", 10))
        assertNull(ScriptValues.string("[\"a\"]", 10))
        assertNull(ScriptValues.string("\"abcdef\"", 5))
        assertNull(ScriptValues.string(null, 5))
        // Escapes count once the string is decoded: six characters of JSON for one character.
        assertEquals("éé", ScriptValues.string("\"\\u00e9\\u00e9\"", 2))
    }

    @Test
    fun optionsAreParsedCleanedAndDeduplicated() {
        val parsed = SelectOptionsParser.parse(
            """{"v":1,"multiple":false,"options":[{"i":0,"l":"One","s":false},{"i":2,"l":" Two‮ ","s":true},""" +
                """{"i":2,"l":"Again","s":false},{"i":"3","l":"Bad index"},{"i":4},{"i":-1,"l":"Negative"},"x"]}""",
        )!!
        assertFalse(parsed.multiple)
        assertEquals(listOf(SelectOption(0, "One", false), SelectOption(2, "Two", true)), parsed.options)
    }

    @Test
    fun invalidOptionResultsAreRefused() {
        assertNull(SelectOptionsParser.parse(null))
        assertNull(SelectOptionsParser.parse("[]"))
        assertNull(SelectOptionsParser.parse("""{"v":2,"options":[]}"""))
        assertNull(SelectOptionsParser.parse("""{"v":"1","options":[]}"""))
        assertNull(SelectOptionsParser.parse("""{"v":1}"""))
        assertNull(SelectOptionsParser.parse("""{"v":1,"options":[[[[[]]]]]}"""))
        assertEquals(true, SelectOptionsParser.parse("""{"v":1,"multiple":true,"options":[]}""")?.multiple)
    }

    @Test
    fun atMostTheLimitOfOptionsIsKept() {
        val many = (0 until SelectOptionsParser.MAX_OPTIONS + 50).joinToString(",") { """{"i":$it,"l":"o$it","s":false}""" }
        val parsed = SelectOptionsParser.parse("""{"v":1,"options":[$many]}""")!!
        assertEquals(SelectOptionsParser.MAX_OPTIONS, parsed.options.size)
    }

    @Test
    fun anOptionsStringFormHidesItsLabel() {
        assertFalse(SelectOption(1, "Private label", true).toString().contains("Private"))
    }

    @Test
    fun tapTargetsAreReadOnlyInTheExpectedForm() {
        val target = TapTargetParser.parse("{\"v\":1,\"x\":10,\"y\":20.5,\"w\":100,\"h\":40,\"covered\":false}")
        assertEquals(TapTarget(ViewRect(10f, 20.5f, 100f, 40f), covered = false), target)
        assertTrue(TapTargetParser.parse("{\"v\":1,\"x\":0,\"y\":0,\"w\":1,\"h\":1,\"covered\":true}")!!.covered)
        val refused = listOf(
            null,
            "null",
            "{\"v\":2,\"x\":0,\"y\":0,\"w\":1,\"h\":1,\"covered\":false}",
            "{\"v\":1,\"x\":0,\"y\":0,\"w\":0,\"h\":1,\"covered\":false}",
            "{\"v\":1,\"x\":\"0\",\"y\":0,\"w\":1,\"h\":1,\"covered\":false}",
            "{\"v\":1,\"x\":0,\"y\":0,\"w\":1,\"h\":1}",
            "{\"v\":1,\"x\":0,\"y\":0,\"w\":1,\"h\":1,\"covered\":\"false\"}",
            "{\"v\":1,\"x\":1e9,\"y\":0,\"w\":1,\"h\":1,\"covered\":false}",
            "{\"v\":1,\"x\":{\"a\":1},\"y\":0,\"w\":1,\"h\":1,\"covered\":false}",
            "[" + "[".repeat(5_000) + "]".repeat(5_000) + "]",
        )
        for (result in refused) {
            assertNull(result?.take(80), TapTargetParser.parse(result))
        }
    }
}
