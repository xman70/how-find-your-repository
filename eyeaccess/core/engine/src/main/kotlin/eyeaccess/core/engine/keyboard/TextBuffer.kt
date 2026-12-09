package eyeaccess.core.engine.keyboard

/**
 * The text being typed with the gaze keyboard, edited at its end (ARCHITECTURE §10).
 *
 * It applies the final-sigma rule as the text is typed: a σ that ends a Greek word becomes ς
 * when a character that is not part of a word follows it, and ς becomes σ again if the word
 * continues. The text lives only in memory and is never logged (ADR-015); [toString] reveals
 * only its length.
 */
class TextBuffer(initialText: String = "", val maxLength: Int = DEFAULT_MAX_LENGTH) {

    private val builder = StringBuilder(initialText)

    init {
        require(maxLength >= 1) { "The maximum length must be positive" }
        require(initialText.length <= maxLength) { "The initial text is longer than the maximum length" }
    }

    val text: String get() = builder.toString()

    val length: Int get() = builder.length

    fun isEmpty(): Boolean = builder.isEmpty()

    /** The last character, or null when the text is empty. */
    fun lastChar(): Char? = builder.lastOrNull()

    /** Appends [c]. Returns false, changing nothing, when the text is already [maxLength] long. */
    fun append(c: Char): Boolean {
        if (builder.length >= maxLength) return false
        val last = builder.lastOrNull()
        if (last == GreekRules.FINAL_SIGMA && GreekRules.isGreekLetter(c)) {
            builder.setCharAt(builder.length - 1, GreekRules.SIGMA)
        } else if (!isWordChar(c) && GreekRules.endsWithWordFinalSigma(builder)) {
            builder.setCharAt(builder.length - 1, GreekRules.FINAL_SIGMA)
        }
        builder.append(c)
        return true
    }

    /** Removes the last character, or a whole surrogate pair. Returns false when the text is empty. */
    fun backspace(): Boolean {
        if (builder.isEmpty()) return false
        val end = builder.length
        val start = if (end >= 2 && Character.isLowSurrogate(builder[end - 1]) && Character.isHighSurrogate(builder[end - 2])) end - 2 else end - 1
        builder.setLength(start)
        return true
    }

    /** The word being typed: the letters and apostrophes at the end of the text, if any. */
    fun currentWord(): String {
        var start = builder.length
        while (start > 0 && isWordChar(builder[start - 1])) start--
        return builder.substring(start)
    }

    /**
     * Replaces [currentWord] with [word]. Returns false, changing nothing, when the result would be
     * longer than [maxLength].
     */
    fun replaceCurrentWord(word: String): Boolean {
        val current = currentWord().length
        if (builder.length - current + word.length > maxLength) return false
        builder.setLength(builder.length - current)
        builder.append(word)
        return true
    }

    fun clear() {
        builder.setLength(0)
    }

    /** The finished text: a σ ending the last Greek word becomes ς, as a word boundary would make it. */
    fun finish(): String {
        if (GreekRules.endsWithWordFinalSigma(builder)) builder.setCharAt(builder.length - 1, GreekRules.FINAL_SIGMA)
        return builder.toString()
    }

    override fun toString(): String = "TextBuffer(length=${builder.length})"

    companion object {
        const val DEFAULT_MAX_LENGTH = 2_000

        /** U+2019, the typographic apostrophe. */
        private const val RIGHT_SINGLE_QUOTATION_MARK = 0x2019

        /** Letters belong to words, and so do apostrophes, as in "don't" and "σ'". */
        fun isWordChar(c: Char): Boolean = Character.isLetter(c) || c == '\'' || c.code == RIGHT_SINGLE_QUOTATION_MARK
    }
}
