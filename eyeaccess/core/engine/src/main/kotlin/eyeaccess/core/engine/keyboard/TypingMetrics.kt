package eyeaccess.core.engine.keyboard

/**
 * Text-entry measures for the typing pilot TP-UX-02 (feasibility report §3.5):
 *
 * - words per minute, (|T| − 1) / S × 60 / 5, where |T| is the length of the transcribed text and
 *   S the seconds from its first to its last character, a "word" being five characters;
 * - keystrokes per character (KSPC; MacKenzie, 2002), selections / |T|;
 * - the MSD error rate (Soukoreff and MacKenzie, 2003), MSD(P, T) / max(|P|, |T|), where MSD is
 *   the minimum string distance (Levenshtein distance) between presented and transcribed text.
 *
 * Every measure is null when it is undefined.
 */
object TypingMetrics {

    fun wordsPerMinute(transcribedLength: Int, seconds: Double): Double? {
        if (transcribedLength < 2 || !(seconds > 0.0)) return null
        return (transcribedLength - 1) / seconds * 60.0 / 5.0
    }

    fun keystrokesPerCharacter(keystrokes: Int, transcribedLength: Int): Double? {
        require(keystrokes >= 0) { "The number of keystrokes must not be negative" }
        if (transcribedLength <= 0) return null
        return keystrokes.toDouble() / transcribedLength
    }

    /** The Levenshtein distance between [a] and [b], counted in Unicode code points. */
    fun minimumStringDistance(a: String, b: String): Int {
        val x = a.codePoints().toArray()
        val y = b.codePoints().toArray()
        var previous = IntArray(y.size + 1) { it }
        var current = IntArray(y.size + 1)
        for (i in 1..x.size) {
            current[0] = i
            for (j in 1..y.size) {
                val substitution = previous[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, substitution)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[y.size]
    }

    /** MSD(P, T) / max(|P|, |T|), from 0 to 1; null when both texts are empty. */
    fun msdErrorRate(presented: String, transcribed: String): Double? {
        val longest = maxOf(presented.codePointCount(0, presented.length), transcribed.codePointCount(0, transcribed.length))
        if (longest == 0) return null
        return minimumStringDistance(presented, transcribed).toDouble() / longest
    }
}

/**
 * The measures of one TP-UX-02 phrase. It holds no text.
 *
 * @property corrections selections that removed text (Delete, or Clear when confirmed): the
 *   corrective effort, which the MSD error rate does not see once the errors are corrected.
 */
data class TrialResult(
    val presentedLength: Int,
    val transcribedLength: Int,
    val keystrokes: Int,
    val corrections: Int,
    val seconds: Double?,
    val wordsPerMinute: Double?,
    val keystrokesPerCharacter: Double?,
    val msdErrorRate: Double?,
)

/**
 * Records one TP-UX-02 phrase. The caller reports every selection with its time from a monotonic
 * clock (the engine reads no clock), whether it changed the text and whether it was a correction.
 * Timing runs from the first change to the last, which matches the |T| − 1 in words per minute.
 * Done is not counted.
 */
class TypingTrial(private val presented: String) {

    private var firstChangeNanos: Long? = null
    private var lastChangeNanos: Long? = null

    var keystrokes: Int = 0
        private set
    var corrections: Int = 0
        private set

    fun onSelection(nanos: Long, changedText: Boolean, correction: Boolean = false) {
        keystrokes++
        if (correction && changedText) corrections++
        if (changedText) {
            if (firstChangeNanos == null) firstChangeNanos = nanos
            lastChangeNanos = nanos
        }
    }

    /**
     * The measures for [transcribed]. Spaces at either end are removed first: accepting a
     * suggestion types a space after the word, which is not part of the phrase.
     */
    fun result(transcribed: String): TrialResult {
        val text = transcribed.trim()
        val length = text.codePointCount(0, text.length)
        val first = firstChangeNanos
        val last = lastChangeNanos
        val seconds = if (first != null && last != null && last > first) (last - first) / 1e9 else null
        return TrialResult(
            presentedLength = presented.codePointCount(0, presented.length),
            transcribedLength = length,
            keystrokes = keystrokes,
            corrections = corrections,
            seconds = seconds,
            wordsPerMinute = seconds?.let { TypingMetrics.wordsPerMinute(length, it) },
            keystrokesPerCharacter = TypingMetrics.keystrokesPerCharacter(keystrokes, length),
            msdErrorRate = TypingMetrics.msdErrorRate(presented, text),
        )
    }

    override fun toString(): String = "TypingTrial(keystrokes=$keystrokes, corrections=$corrections)"
}
