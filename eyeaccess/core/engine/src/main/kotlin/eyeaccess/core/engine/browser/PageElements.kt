package eyeaccess.core.engine.browser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What a page element is, as far as the gaze browser needs to know. */
enum class ElementKind {
    LINK,
    BUTTON,
    TEXT_FIELD,
    CHECKBOX,
    RADIO,
    SELECT,
    OTHER,
}

/** The kind of a text field, which decides the keyboard's mode and masking. */
enum class PageFieldKind {
    TEXT,
    SEARCH,
    EMAIL,
    URL,
    TELEPHONE,
    NUMBER,
    PASSWORD,
    MULTILINE,
    EDITABLE,
}

/** A rectangle in the web view's own pixels: (0, 0) is the view's top left corner. */
data class ViewRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f

    fun intersects(other: ViewRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
}

/**
 * One element on the page that the user can act on, as reported by the page-element script.
 *
 * @property token opaque handle the action scripts use to find the element again.
 * @property name the element's accessible name: plain text, cleaned of controls, never HTML.
 * @property url for links, the target address when the navigation policy allows it; else null.
 * @property field for text fields, their kind; null for everything else.
 * @property maxLength the field's own length limit, when it sets one.
 * @property byLabel for a checkbox or round button that the website hides: [token] and [bounds]
 *   are those of its label, which works it.
 */
data class PageElement(
    val token: String,
    val kind: ElementKind,
    val name: String,
    val url: String?,
    val field: PageFieldKind?,
    val maxLength: Int?,
    val bounds: ViewRect,
    val byLabel: Boolean = false,
) {
    /** Only the kind and the name's length: page text never reaches logs or test output. */
    override fun toString(): String = "PageElement(token=$token, kind=$kind, field=$field, nameLength=${name.length})"
}

/** The elements found on the visible part of a page. */
data class PageElements(
    val elements: List<PageElement>,
    /** True when the page had more elements than [PageElementParser.MAX_ELEMENTS] or bad entries were dropped. */
    val incomplete: Boolean,
) {
    companion object {
        val EMPTY = PageElements(emptyList(), incomplete = false)
    }
}

/**
 * Reads the result of the page-element script (ARCHITECTURE §11).
 *
 * The result is **untrusted**: the script runs inside the page, and the page can change the
 * functions the script calls. So the result is size-limited before parsing, read against a
 * fixed schema, every entry that does not match is dropped, names are cleaned and shortened,
 * and link addresses are kept only when the navigation policy allows them. Nothing here is ever
 * shown as HTML.
 *
 * Expected form: `{"v":1,"more":false,"items":[{"t":"e12","k":"link","n":"Home","u":"https://…",
 * "x":10,"y":20,"w":100,"h":40}, …]}`. `more` is true when the script stopped early because the
 * page had more elements than it may report; `f` (field kind) and `m` (length limit) appear only
 * on text fields, and `l` (`true`) only on a checkbox or round button that stands for its label.
 */
object PageElementParser {

    /** Larger results are refused unread. */
    const val MAX_RESULT_CHARS: Int = 1_000_000

    /** At most this many elements are kept. */
    const val MAX_ELEMENTS: Int = 300

    /** Names are shortened to this many characters. */
    const val MAX_NAME_CHARS: Int = 200

    /** Link addresses longer than this are not shown (the element is still kept). */
    const val MAX_URL_CHARS: Int = 2_048

    /** Coordinates beyond this are treated as nonsense. */
    private const val MAX_COORDINATE = 1_000_000f

    /** The expected form nests three deep (object, items array, item object). */
    private const val MAX_NESTING = 8

    private val TOKEN = Regex("^e[0-9]{1,6}$")

    fun parse(result: String?): PageElements {
        val root = ScriptResult.parse(result, MAX_RESULT_CHARS, MAX_NESTING) ?: return PageElements.EMPTY
        val obj = root as? JsonObject ?: return PageElements.EMPTY
        if ((obj["v"] as? JsonPrimitive)?.intValueOrNull() != 1) return PageElements.EMPTY
        val items = obj["items"] as? JsonArray ?: return PageElements.EMPTY
        val elements = ArrayList<PageElement>(minOf(items.size, MAX_ELEMENTS))
        val seenTokens = HashSet<String>()
        var incomplete = items.size > MAX_ELEMENTS || (obj["more"] as? JsonPrimitive)?.isTrue() == true
        for (item in items) {
            if (elements.size == MAX_ELEMENTS) break
            val element = parseItem(item)
            if (element == null || !seenTokens.add(element.token)) {
                incomplete = true
                continue
            }
            elements += element
        }
        return PageElements(elements, incomplete)
    }

    private fun parseItem(item: JsonElement): PageElement? {
        val obj = item as? JsonObject ?: return null
        val token = obj.string("t")?.takeIf { TOKEN.matches(it) } ?: return null
        val kind = kindOf(obj.string("k")) ?: return null
        val field = if (kind == ElementKind.TEXT_FIELD) fieldKindOf(obj.string("f")) ?: PageFieldKind.TEXT else null
        val bounds = rectOf(obj) ?: return null
        val url = if (kind == ElementKind.LINK) linkUrl(obj.string("u")) else null
        val maxLength = if (field != null) (obj["m"] as? JsonPrimitive)?.intValueOrNull()?.takeIf { it > 0 } else null
        return PageElement(
            token = token,
            kind = kind,
            name = DisplayText.clean(obj.string("n").orEmpty(), MAX_NAME_CHARS),
            url = url,
            field = field,
            maxLength = maxLength,
            bounds = bounds,
            byLabel = (kind == ElementKind.CHECKBOX || kind == ElementKind.RADIO) && (obj["l"] as? JsonPrimitive)?.isTrue() == true,
        )
    }

    private fun kindOf(value: String?): ElementKind? = when (value) {
        "link" -> ElementKind.LINK
        "button" -> ElementKind.BUTTON
        "field" -> ElementKind.TEXT_FIELD
        "checkbox" -> ElementKind.CHECKBOX
        "radio" -> ElementKind.RADIO
        "select" -> ElementKind.SELECT
        "other" -> ElementKind.OTHER
        else -> null
    }

    private fun fieldKindOf(value: String?): PageFieldKind? = when (value) {
        "text" -> PageFieldKind.TEXT
        "search" -> PageFieldKind.SEARCH
        "email" -> PageFieldKind.EMAIL
        "url" -> PageFieldKind.URL
        "tel" -> PageFieldKind.TELEPHONE
        "number" -> PageFieldKind.NUMBER
        "password" -> PageFieldKind.PASSWORD
        "textarea" -> PageFieldKind.MULTILINE
        "editable" -> PageFieldKind.EDITABLE
        else -> null
    }

    private fun rectOf(obj: JsonObject): ViewRect? {
        val x = obj.float("x") ?: return null
        val y = obj.float("y") ?: return null
        val w = obj.float("w") ?: return null
        val h = obj.float("h") ?: return null
        if (w <= 0f || h <= 0f) return null
        if (listOf(x, y, w, h).any { kotlin.math.abs(it) > MAX_COORDINATE }) return null
        return ViewRect(x, y, w, h)
    }

    private fun linkUrl(value: String?): String? {
        if (value == null || value.length > MAX_URL_CHARS) return null
        val decision = NavigationPolicy.forNavigation(value, isMainFrame = true)
        return (decision as? NavigationDecision.Allow)?.url
    }

    private fun JsonObject.string(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return if (primitive.isString) primitive.content else null
    }

    private fun JsonObject.float(key: String): Float? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        val value = primitive.content.toDoubleOrNull() ?: return null
        return if (value.isFinite()) value.toFloat() else null
    }

    /** Only the JSON literal `true`: not the string "true". */
    private fun JsonPrimitive.isTrue(): Boolean = !isString && content == "true"

    private fun JsonPrimitive.intValueOrNull(): Int? {
        if (isString) return null
        val value = content.toDoubleOrNull() ?: return null
        if (!value.isFinite() || value < Int.MIN_VALUE || value > Int.MAX_VALUE || value != kotlin.math.floor(value)) return null
        return value.toInt()
    }
}

/** Cleans text from web pages before it is shown in EyeAccess's own controls. */
object DisplayText {

    /** Zero-width non-joiner and joiner: needed by some scripts and emoji, and they cannot reorder text. */
    private const val ZWNJ = '\u200C'
    private const val ZWJ = '\u200D'

    /**
     * Removes control characters and invisible formatting characters, such as the bidirectional
     * overrides that could reorder or hide text, turns runs of white space into single spaces,
     * trims, and shortens to [maxChars] characters with an ellipsis. The result is plain text.
     */
    fun clean(text: String, maxChars: Int): String {
        require(maxChars >= 1) { "maxChars must be at least 1" }
        val builder = StringBuilder(minOf(text.length, maxChars + 1))
        var pendingSpace = false
        for (c in text) {
            when {
                c.isWhitespace() || c == '\u00A0' || c.category == CharCategory.CONTROL -> pendingSpace = builder.isNotEmpty()
                c.category == CharCategory.FORMAT && c != ZWNJ && c != ZWJ -> Unit
                else -> {
                    if (pendingSpace) builder.append(' ')
                    pendingSpace = false
                    builder.append(c)
                }
            }
            if (builder.length > maxChars) break
        }
        if (builder.length <= maxChars) return builder.toString()
        // Cut at a character boundary, never inside a surrogate pair, and add an ellipsis.
        var cut = maxChars - 1
        if (cut > 0 && builder[cut - 1].isHighSurrogate()) cut--
        return builder.substring(0, cut).trimEnd() + "\u2026"
    }

    /**
     * An address for display: what the navigation policy allowed, cleaned, without the
     * "https://" prefix and a lone trailing slash, and shortened.
     */
    fun address(url: String, maxChars: Int = 120): String {
        val cleaned = clean(url, NavigationPolicy.MAX_URL_LENGTH)
        val withoutScheme = if (cleaned.startsWith("https://", ignoreCase = true)) cleaned.substring("https://".length) else cleaned
        val trimmed = if (withoutScheme.endsWith("/") && withoutScheme.count { it == '/' } == 1) withoutScheme.dropLast(1) else withoutScheme
        return clean(trimmed, maxChars)
    }
}
