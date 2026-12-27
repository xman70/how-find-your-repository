package eyeaccess.core.engine.keyboard

/**
 * How the texts above or beside the gaze keyboard share the window with its keys. Without keys
 * nobody can type, so the keys' room comes first ([forKeys]) and the texts adapt to the rest
 * ([texts]). Lengths are in any one unit, for example density-independent pixels.
 */
object KeyboardRoom {

    /**
     * What the texts get.
     *
     * @property lines the lines of the typed text's preview.
     * @property type the type size, as a multiple of the normal one.
     * @property labels whether the texts are shown that typing can do without, such as the name of the text field.
     * @property state whether the line of state is shown (language, capitals, length).
     */
    data class Texts(val lines: Int, val type: Float, val labels: Boolean = true, val state: Boolean = true)

    /**
     * The part of [height] that is kept for the keys: two rows of keys [pitch] apart, and always
     * two fifths. Where the texts cannot spare two such rows, because they need at least
     * [leastTexts], both get half.
     */
    fun forKeys(height: Float, pitch: Float, leastTexts: Float): Float {
        val rows = 2f * pitch
        val most = if (rows <= height - leastTexts) rows else minOf(rows, height / 2f)
        return maxOf(LEAST_SHARE * height, most)
    }

    /** The least that the texts can do with, in the smallest type for [largestType]. */
    fun leastTexts(largestType: Float): Texts = Texts(1, minOf(1f, largestType), labels = false, state = false)

    /**
     * The first of these that fits in [room]: [mostLines] lines of the typed text in the phone's
     * own type size ([largestType]); one line; smaller type, step by step, but not smaller than
     * the normal size; without the labels; without the line of state; without both ([leastTexts]).
     *
     * @param height the height that a choice needs.
     */
    fun texts(room: Float, largestType: Float, mostLines: Int, height: (Texts) -> Float): Texts {
        require(mostLines >= 1) { "The preview needs at least one line" }
        val least = leastTexts(largestType).copy(labels = true, state = true)
        val choices = sequence {
            for (lines in mostLines downTo 1) yield(Texts(lines, largestType))
            var type = largestType - TYPE_STEP
            while (type > least.type) {
                yield(Texts(1, type))
                type -= TYPE_STEP
            }
            yield(least)
            yield(least.copy(labels = false))
            yield(least.copy(state = false))
        }
        return choices.firstOrNull { height(it) <= room } ?: leastTexts(largestType)
    }

    private const val LEAST_SHARE = 0.4f
    private const val TYPE_STEP = 0.1f
}
