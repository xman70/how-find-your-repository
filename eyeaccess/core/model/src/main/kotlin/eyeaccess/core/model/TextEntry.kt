package eyeaccess.core.model

/** The languages of the gaze keyboard (ADR-016). */
enum class KeyboardLanguage {
    ENGLISH,
    GREEK,
}

/**
 * What a text field is for. It decides prediction, automatic capitals, the symbols offered and
 * masking (ARCHITECTURE §10).
 */
enum class TextFieldKind {
    /** Ordinary text: word suggestions and a capital at the start of each sentence. */
    TEXT,

    /** A search box: word suggestions, no automatic capitals. */
    SEARCH,

    /** A web address: no suggestions, no automatic capitals, address symbols. */
    URL,

    /** A password: no suggestions, a masked preview, and screenshots blocked (FLAG_SECURE). */
    PASSWORD,
}

/**
 * A request for text from the gaze keyboard.
 *
 * The text exists only in memory, in the requesting screen and the keyboard; it is never logged,
 * stored or sent (ADR-015). [toString] therefore reveals only its length.
 *
 * @property label what the text is for, already in the user's language (for example "Web address").
 * @property language the keyboard's first language; null means the app's language.
 */
class TextEntryRequest(
    val label: String,
    val initialText: String = "",
    val kind: TextFieldKind = TextFieldKind.TEXT,
    val language: KeyboardLanguage? = null,
    val maxLength: Int = DEFAULT_MAX_LENGTH,
) {
    init {
        require(maxLength in 1..MAX_LENGTH_LIMIT) { "The maximum length must be between 1 and $MAX_LENGTH_LIMIT" }
        require(initialText.length <= maxLength) { "The initial text is longer than the maximum length" }
    }

    override fun toString(): String = "TextEntryRequest(kind=$kind, language=$language, length=${initialText.length})"

    companion object {
        const val DEFAULT_MAX_LENGTH = 2_000
        const val MAX_LENGTH_LIMIT = 10_000
    }
}

/** How a text request ended. */
sealed interface TextEntryResult {

    /** The user chose Done. [toString] reveals only the length of [text]. */
    class Done(val text: String) : TextEntryResult {
        override fun equals(other: Any?): Boolean = other is Done && other.text == text

        override fun hashCode(): Int = text.hashCode()

        override fun toString(): String = "Done(length=${text.length})"
    }

    /** The user cancelled; the caller keeps its previous text. */
    data object Cancelled : TextEntryResult
}

/**
 * Port: shows the gaze keyboard for [TextEntryRequest] and suspends until the user chooses Done
 * or Cancel. Implemented in :app; callers are the app's screens (the browser from Phase 5).
 */
fun interface TextEntryRequester {
    suspend fun requestText(request: TextEntryRequest): TextEntryResult
}
