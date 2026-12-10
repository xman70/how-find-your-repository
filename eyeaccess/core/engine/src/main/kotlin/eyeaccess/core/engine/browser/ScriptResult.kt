package eyeaccess.core.engine.browser

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Reads the JSON that the browser's page scripts return through `evaluateJavascript`.
 *
 * Script results are untrusted input (ARCHITECTURE §11): a page can replace the objects and
 * functions a script uses, so a result may be anything. Text that is longer than a limit, or
 * that nests arrays and objects deeper than a limit, is refused before it is parsed. The depth
 * check is needed because the JSON library reads nested arrays recursively: in CI run
 * 48609452010 (kotlinx.serialization 1.9.0), 100,000 nested arrays exhausted the test thread's
 * stack.
 */
object ScriptResult {

    private val json = Json { isLenient = false }

    /**
     * The parsed result, or null when [text] is null, empty, longer than [maxChars], nested
     * deeper than [maxNesting] or not valid JSON.
     */
    fun parse(text: String?, maxChars: Int, maxNesting: Int): JsonElement? {
        if (text == null || text.isEmpty() || text.length > maxChars) return null
        if (nestsDeeperThan(text, maxNesting)) return null
        return try {
            json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * True when [text] opens more than [limit] arrays or objects inside one another, counting
     * only brackets outside string literals. One pass, no recursion.
     */
    fun nestsDeeperThan(text: String, limit: Int): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in text) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '[', '{' -> {
                        depth++
                        if (depth > limit) return true
                    }
                    ']', '}' -> depth--
                }
            }
        }
        return false
    }
}
