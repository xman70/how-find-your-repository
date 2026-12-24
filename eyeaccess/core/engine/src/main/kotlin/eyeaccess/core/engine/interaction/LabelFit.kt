package eyeaccess.core.engine.interaction

/**
 * The type size of a label: as large as allowed, but never so large that a word would have to be
 * broken or cut. Words may go on another line; "Spac" above "e" is hard to recognise at a glance.
 * [typeSize] is for a control whose size is fixed, such as a key of the gaze keyboard, and
 * [wholeWordShare] for a button that grows with its text.
 *
 * Until Phase 8 the keyboard estimated the width from the number of letters, and on a small phone
 * words broke (TEST_PLAN §3.8). Here the widths are measured.
 */
object LabelFit {

    /** The height of one line, as a multiple of the type size. */
    const val LINE_HEIGHT = 1.2f

    /** An upper bound for the width of a space, as a multiple of the type size. */
    private const val SPACE = 0.3f

    /** The share of the width and height that is used: Android rounds the places of glyphs and the height of each line to whole pixels. */
    private const val USABLE = 0.97f

    /**
     * The largest size up to [maxSize] at which the words fit in [width] and [height] on at most
     * [maxLines] lines.
     *
     * @param wordWidths the width of each word in type of size 1. The other lengths share one unit.
     */
    fun typeSize(wordWidths: List<Float>, width: Float, height: Float, maxSize: Float, maxLines: Int): Float {
        require(maxLines >= 1) { "A label needs at least one line" }
        if (wordWidths.isEmpty()) return maxSize
        return (1..minOf(maxLines, wordWidths.size)).maxOf { lines ->
            minOf(maxSize, USABLE * width / widestLine(wordWidths, lines), USABLE * height / (lines * LINE_HEIGHT))
        }.coerceAtLeast(0f)
    }

    /**
     * For a control that grows with its text, such as a button in half a phone's width: the share
     * of its normal type size, at most 1, at which its longest word fits in [width] whole.
     *
     * @param longestWord the width of the longest word in type of the normal size.
     */
    fun wholeWordShare(longestWord: Float, width: Float): Float =
        if (longestWord <= USABLE * width || longestWord <= 0f) 1f else (USABLE * width / longestWord).coerceAtLeast(0f)

    /** The width of the widest line when the words are divided over [lines] lines as evenly as possible. */
    private fun widestLine(words: List<Float>, lines: Int): Float {
        if (lines == 1) return words.sum() + SPACE * (words.size - 1)
        return (1..words.size - lines + 1).minOf { first ->
            maxOf(widestLine(words.take(first), 1), widestLine(words.drop(first), lines - 1))
        }
    }
}
