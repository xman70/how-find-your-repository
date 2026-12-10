package eyeaccess.core.engine.browser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads the small results of the browser's action scripts. Like every script result they are
 * untrusted (ARCHITECTURE §11): anything that does not have the expected form counts as a
 * failure, never as a guess.
 */
object ScriptValues {

    /** True only for the JSON literal `true`. */
    fun isTrue(result: String?): Boolean = result == "true"

    /**
     * A JSON string result of at most [maxChars] characters, or null (for `null`, anything that is
     * not a string, or a longer string).
     */
    fun string(result: String?, maxChars: Int): String? {
        require(maxChars >= 0) { "maxChars must not be negative" }
        // Each character takes at most six characters in JSON (\uXXXX), plus the two quotes.
        val parsed = ScriptResult.parse(result, maxChars * 6 + 2, maxNesting = 0) as? JsonPrimitive ?: return null
        if (!parsed.isString) return null
        return parsed.content.takeIf { it.length <= maxChars }
    }
}

/** One choice of a page's list (`<select>`), as the options script reports it. */
data class SelectOption(val index: Int, val label: String, val selected: Boolean) {
    /** Only the index and state: page text never reaches logs. */
    override fun toString(): String = "SelectOption(index=$index, selected=$selected, labelLength=${label.length})"
}

/** The choices of a page's list. [multiple] is true when several may be chosen. */
data class SelectOptions(val options: List<SelectOption>, val multiple: Boolean)

/**
 * Reads the options script's result: `{"v":1,"multiple":false,"options":[{"i":0,"l":"One","s":true}, …]}`.
 * Labels are cleaned to plain text and shortened; entries that do not match are dropped, and so
 * are repeated indexes.
 */
object SelectOptionsParser {

    const val MAX_OPTIONS: Int = 500
    const val MAX_LABEL_CHARS: Int = 200
    private const val MAX_RESULT_CHARS = 200_000
    private const val MAX_INDEX = 100_000

    /** The options, or null when the result is not a valid options list. */
    fun parse(result: String?): SelectOptions? {
        val root = ScriptResult.parse(result, MAX_RESULT_CHARS, maxNesting = 3) as? JsonObject ?: return null
        val version = root["v"] as? JsonPrimitive ?: return null
        if (version.isString || version.content != "1") return null
        val items = root["options"] as? JsonArray ?: return null
        val multiple = (root["multiple"] as? JsonPrimitive)?.let { !it.isString && it.content == "true" } ?: false
        val seen = HashSet<Int>()
        val options = ArrayList<SelectOption>(minOf(items.size, MAX_OPTIONS))
        for (item in items) {
            if (options.size == MAX_OPTIONS) break
            val obj = item as? JsonObject ?: continue
            val index = (obj["i"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull() ?: continue
            if (index !in 0..MAX_INDEX || !seen.add(index)) continue
            val label = (obj["l"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: continue
            val selected = (obj["s"] as? JsonPrimitive)?.let { !it.isString && it.content == "true" } ?: false
            options += SelectOption(index, DisplayText.clean(label, MAX_LABEL_CHARS), selected)
        }
        return SelectOptions(options, multiple)
    }
}

/**
 * Where to tap an element (DECISIONS.md ADR-029): its visible rectangle in the web view's own
 * pixels, measured just before the tap, and whether something else lies over its centre.
 */
data class TapTarget(val bounds: ViewRect, val covered: Boolean)

/**
 * Reads the tap-target script's result: `{"v":1,"x":10,"y":20,"w":100,"h":40,"covered":false}`.
 * Anything else, including a rectangle with no area or with coordinates beyond the view's
 * possible size, counts as "no target".
 */
object TapTargetParser {

    private const val MAX_RESULT_CHARS = 1_000

    /** Coordinates beyond this are treated as nonsense, as in [PageElementParser]. */
    private const val MAX_COORDINATE = 1_000_000.0

    fun parse(result: String?): TapTarget? {
        val root = ScriptResult.parse(result, MAX_RESULT_CHARS, maxNesting = 1) as? JsonObject ?: return null
        val version = root["v"] as? JsonPrimitive ?: return null
        if (version.isString || version.content != "1") return null
        val x = root.number("x") ?: return null
        val y = root.number("y") ?: return null
        val w = root.number("w") ?: return null
        val h = root.number("h") ?: return null
        if (w <= 0.0 || h <= 0.0) return null
        val covered = root["covered"] as? JsonPrimitive ?: return null
        if (covered.isString || (covered.content != "true" && covered.content != "false")) return null
        return TapTarget(ViewRect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat()), covered.content == "true")
    }

    private fun JsonObject.number(key: String): Double? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        val value = primitive.content.toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() && kotlin.math.abs(it) <= MAX_COORDINATE }
    }
}
