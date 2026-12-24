package eyeaccess.core.engine.interaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TEST_PLAN TP-UNIT-19: the type size of labels in keys and other controls of fixed size. */
class LabelFitTest {

    @Test
    fun aShortLabelGetsTheLargestSizeAllowed() {
        assertEquals(30f, LabelFit.typeSize(listOf(0.5f), width = 80f, height = 90f, maxSize = 30f, maxLines = 2), TOLERANCE)
    }

    @Test
    fun aLongWordGetsSmallerTypeInsteadOfASecondLine() {
        // "Space" in Roboto Medium is about 2.75 times as wide as its type size.
        val size = LabelFit.typeSize(listOf(2.75f), width = 69f, height = 86f, maxSize = 34f, maxLines = 2)
        assertTrue("The word is ${2.75f * size} wide", 2.75f * size <= 69f)
        assertTrue("The type is only $size", size > 23f)
    }

    @Test
    fun severalWordsUseTwoLinesWhenThatAllowsLargerType() {
        val oneLine = LabelFit.typeSize(listOf(2f, 2f), width = 70f, height = 80f, maxSize = 40f, maxLines = 1)
        val twoLines = LabelFit.typeSize(listOf(2f, 2f), width = 70f, height = 80f, maxSize = 40f, maxLines = 2)
        assertTrue("$twoLines is not larger than $oneLine", twoLines > 1.5f * oneLine)
    }

    @Test
    fun aLowControlKeepsItsWordsOnOneLine() {
        // Two lines in 20 of height would need type of about 8.
        val size = LabelFit.typeSize(listOf(1f, 1f), width = 200f, height = 20f, maxSize = 40f, maxLines = 2)
        assertEquals(0.97f * 20f / LabelFit.LINE_HEIGHT, size, TOLERANCE)
    }

    @Test
    fun theLinesAreDividedEvenly() {
        // "More (1 of 2)": the best first line is the first word alone.
        val words = listOf(2.4f, 0.9f, 0.9f, 0.9f)
        val size = LabelFit.typeSize(words, width = 70f, height = 200f, maxSize = 100f, maxLines = 2)
        assertEquals(0.97f * 70f / (0.9f * 3 + 0.3f * 2), size, TOLERANCE)
    }

    @Test
    fun atEverySizeEachWordFitsOnALineAndTheLinesFitInTheHeight() {
        for (words in listOf(listOf(0.6f), listOf(5.0f), listOf(1.9f, 6.2f), listOf(3f, 1f, 4f), listOf(2.4f, 0.9f, 0.9f, 0.9f))) {
            for (width in listOf(40f, 70f, 110f, 300f)) {
                for (height in listOf(20f, 60f, 140f)) {
                    val size = LabelFit.typeSize(words, width, height, maxSize = 56f, maxLines = 2)
                    val lines = greedyLines(words, width / size)
                    assertTrue("$words in $width x $height: size $size", size > 0f && size <= 56f)
                    assertTrue("$words in $width x $height: a word is wider than the line", words.max() * size <= width)
                    assertTrue("$words in $width x $height: $lines lines", lines <= 2 && lines * LabelFit.LINE_HEIGHT * size <= height)
                }
            }
        }
    }

    @Test
    fun aLabelWithoutWordsHasNoLimit() {
        assertEquals(24f, LabelFit.typeSize(emptyList(), width = 10f, height = 10f, maxSize = 24f, maxLines = 2), TOLERANCE)
    }

    @Test
    fun aButtonKeepsItsTypeUnlessAWordIsTooLong() {
        assertEquals(1f, LabelFit.wholeWordShare(longestWord = 60f, width = 100f), TOLERANCE)
        assertEquals(1f, LabelFit.wholeWordShare(longestWord = 0f, width = 0f), TOLERANCE)
        // "Προηγούμενη" (6.24 times its type size) in type of 20 dp, in half the width of a phone of 360 dp.
        val share = LabelFit.wholeWordShare(longestWord = 6.24f * 20f, width = 100f)
        assertTrue("The word is ${share * 6.24f * 20f} wide", share * 6.24f * 20f <= 100f)
        assertTrue("The type is only ${share * 20f}", share * 20f > 15f)
    }

    /** How many lines a text needs when each line takes as many words as fit, as Android breaks lines. */
    private fun greedyLines(words: List<Float>, width: Float): Int {
        var lines = 1
        var used = 0f
        for (word in words) {
            val with = if (used == 0f) word else used + 0.3f + word
            if (with <= width) {
                used = with
            } else {
                lines++
                used = word
            }
        }
        return lines
    }

    private companion object {
        const val TOLERANCE = 0.01f
    }
}
