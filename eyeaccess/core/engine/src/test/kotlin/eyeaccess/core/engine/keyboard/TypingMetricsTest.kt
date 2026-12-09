package eyeaccess.core.engine.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The TP-UX-02 measures. */
class TypingMetricsTest {

    private val tolerance = 1e-9

    @Test
    fun minimumStringDistanceIsTheLevenshteinDistance() {
        assertEquals(3, TypingMetrics.minimumStringDistance("kitten", "sitting"))
        assertEquals(0, TypingMetrics.minimumStringDistance("same", "same"))
        assertEquals(3, TypingMetrics.minimumStringDistance("", "abc"))
        assertEquals(3, TypingMetrics.minimumStringDistance("abc", ""))
        assertEquals(1, TypingMetrics.minimumStringDistance("καλά", "καλα"))
        assertEquals(2, TypingMetrics.minimumStringDistance("quick", "qucik"))
    }

    @Test
    fun distancesCountCodePoints() {
        val face = String(Character.toChars(0x1F600))
        assertEquals(1, TypingMetrics.minimumStringDistance("a$face", "a"))
        assertEquals(1, TypingMetrics.minimumStringDistance(face, "b"))
    }

    @Test
    fun msdErrorRateDividesByTheLongerText() {
        assertEquals(0.0, TypingMetrics.msdErrorRate("the quick", "the quick")!!, tolerance)
        assertEquals(1.0 / 3.0, TypingMetrics.msdErrorRate("abc", "abd")!!, tolerance)
        assertEquals(3.0 / 7.0, TypingMetrics.msdErrorRate("kitten", "sitting")!!, tolerance)
        assertEquals(1.0, TypingMetrics.msdErrorRate("abc", "")!!, tolerance)
        assertNull(TypingMetrics.msdErrorRate("", ""))
    }

    @Test
    fun wordsPerMinuteCountsFiveCharactersAWord() {
        // 26 characters in 60 s: (26 - 1) / 60 × 60 / 5 = 5 words per minute.
        assertEquals(5.0, TypingMetrics.wordsPerMinute(26, 60.0)!!, tolerance)
        assertEquals(12.0, TypingMetrics.wordsPerMinute(11, 10.0)!!, tolerance)
        assertNull(TypingMetrics.wordsPerMinute(1, 10.0))
        assertNull(TypingMetrics.wordsPerMinute(10, 0.0))
        assertNull(TypingMetrics.wordsPerMinute(10, Double.NaN))
    }

    @Test
    fun keystrokesPerCharacter() {
        assertEquals(1.5, TypingMetrics.keystrokesPerCharacter(30, 20)!!, tolerance)
        assertNull(TypingMetrics.keystrokesPerCharacter(5, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeKeystrokesAreRefused() {
        TypingMetrics.keystrokesPerCharacter(-1, 3)
    }

    @Test
    fun aTrialTimesFromTheFirstChangeToTheLast() {
        val trial = TypingTrial("hello world")
        trial.onSelection(nanos = 5_000_000_000, changedText = false) // a group opened
        trial.onSelection(nanos = 6_000_000_000, changedText = true)
        trial.onSelection(nanos = 9_000_000_000, changedText = false)
        trial.onSelection(nanos = 16_000_000_000, changedText = true)
        // A suggestion's trailing space is not part of the phrase.
        val result = trial.result("hello world ")
        assertEquals(11, result.presentedLength)
        assertEquals(11, result.transcribedLength)
        assertEquals(4, result.keystrokes)
        assertEquals(10.0, result.seconds!!, tolerance)
        assertEquals(12.0, result.wordsPerMinute!!, tolerance)
        assertEquals(4.0 / 11.0, result.keystrokesPerCharacter!!, tolerance)
        assertEquals(0.0, result.msdErrorRate!!, tolerance)
    }

    @Test
    fun aTrialWithoutTwoChangesHasNoSpeed() {
        val trial = TypingTrial("abc")
        trial.onSelection(nanos = 1_000, changedText = true)
        val result = trial.result("a")
        assertNull(result.seconds)
        assertNull(result.wordsPerMinute)
        assertEquals(2.0 / 3.0, result.msdErrorRate!!, tolerance)
        assertNull(TypingTrial("abc").result("").keystrokesPerCharacter)
    }

    @Test
    fun onlyCorrectionsThatRemovedTextAreCounted() {
        val trial = TypingTrial("ab")
        trial.onSelection(nanos = 1_000, changedText = true) // a
        trial.onSelection(nanos = 2_000, changedText = true) // x, a mistake
        trial.onSelection(nanos = 3_000, changedText = true, correction = true) // Delete
        trial.onSelection(nanos = 4_000, changedText = true) // b
        trial.onSelection(nanos = 5_000, changedText = false, correction = true) // changed nothing
        val result = trial.result("ab")
        assertEquals(1, result.corrections)
        assertEquals(5, result.keystrokes)
        assertEquals(0.0, result.msdErrorRate!!, tolerance)
    }

    @Test
    fun aTrialRevealsNoText() {
        val trial = TypingTrial("secret phrase")
        assertFalse(trial.toString().contains("secret"))
        assertFalse(trial.result("secret phrase").toString().contains("secret"))
    }
}
