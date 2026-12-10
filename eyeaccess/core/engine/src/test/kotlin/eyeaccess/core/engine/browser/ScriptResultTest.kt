package eyeaccess.core.engine.browser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The depth-limited reader for page-script results (ARCHITECTURE §11: script results are untrusted). */
class ScriptResultTest {

    @Test
    fun countsOnlyBracketsOutsideStrings() {
        assertFalse(ScriptResult.nestsDeeperThan("""{"a":[{"b":"[[[[[[[[[["}]}""", 3))
        assertTrue(ScriptResult.nestsDeeperThan("""{"a":[{"b":[1]}]}""", 3))
        assertFalse(ScriptResult.nestsDeeperThan("""{"a":[{"b":[1]}]}""", 4))
    }

    @Test
    fun escapedQuotesDoNotEndAString() {
        assertFalse(ScriptResult.nestsDeeperThan("""["a\"[[[[","\\"]""", 1))
        // After an escaped backslash the next quote does end the string, so these brackets count.
        assertTrue(ScriptResult.nestsDeeperThan("""["a\\",[[[1]]]]""", 3))
    }

    @Test
    fun refusesDeepLongEmptyOrInvalidInput() {
        assertNull(ScriptResult.parse("[".repeat(100_000) + "]".repeat(100_000), 1_000_000, 8))
        assertNull(ScriptResult.parse("{}", 1, 8))
        assertNull(ScriptResult.parse("", 10, 8))
        assertNull(ScriptResult.parse(null, 10, 8))
        assertNull(ScriptResult.parse("{\"a\":", 100, 8))
        assertNull(ScriptResult.parse("{a:1}", 100, 8))
    }

    @Test
    fun parsesResultsWithinTheLimits() {
        val parsed = ScriptResult.parse("""{"ok":true,"list":[1,[2]],"text":"]}"}""", 100, 3) as JsonObject
        assertEquals(JsonPrimitive(true), parsed["ok"])
        assertEquals(2, (parsed["list"] as JsonArray).size)
        assertEquals("]}", (parsed["text"] as JsonPrimitive).content)
        assertEquals(JsonPrimitive("x"), ScriptResult.parse("\"x\"", 10, 0))
    }
}
