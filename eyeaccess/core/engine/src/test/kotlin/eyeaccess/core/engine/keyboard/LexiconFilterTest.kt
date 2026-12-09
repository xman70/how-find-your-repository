package eyeaccess.core.engine.keyboard

import eyeaccess.core.model.KeyboardLanguage.ENGLISH
import eyeaccess.core.model.KeyboardLanguage.GREEK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The on-device filtering of the word lists (docs/LEXICON_LICENCES.md §5). */
class LexiconFilterTest {

    @Test
    fun linesAreParsedAsWordAndCount() {
        assertEquals(LexiconEntry("the", 123), LexiconFilter.parseLine("the 123"))
        assertEquals(LexiconEntry("και", 7), LexiconFilter.parseLine("  και 7 "))
        for (bad in listOf("", "the", "the x", "the 0", "the -4", "a b c", " 12", "the 1.5")) {
            assertNull(bad, LexiconFilter.parseLine(bad))
        }
    }

    @Test
    fun englishAcceptsLowerCaseWords() {
        for (word in listOf("hello", "the", "a", "i", "o'clock")) assertTrue(word, LexiconFilter.accepts(ENGLISH, word))
    }

    @Test
    fun englishRejectsFragmentsCapitalsAndOtherForms() {
        val rejected = listOf(
            "don", "didn", "isn", "Hello", "HELLO", "b", "x", "abc1", "'t", "it's'", "hello-world",
            "café", "", "naïve",
        )
        for (word in rejected) assertFalse(word, LexiconFilter.accepts(ENGLISH, word))
    }

    @Test
    fun greekAcceptsWordsWithAFinalSigmaOnlyAtTheEnd() {
        for (word in listOf("καλός", "και", "είναι", "πρωτεΐνη", "προϋπόθεση", "ο", "η", "ή", "α", "ω", "σας")) {
            assertTrue(word, LexiconFilter.accepts(GREEK, word))
        }
    }

    @Test
    fun greekRejectsMisspelledSigmasLatinLookAlikesAndCapitals() {
        val rejected = listOf(
            "καλοσ", // a final σ
            "ςας", // ς inside a word
            "vα", // Latin v
            "τo", // Latin o
            "Καλός", // a capital
            "σ", "κ", "ς", // single letters that are not words
            "σ'", // an apostrophe
            "καλός1",
        )
        for (word in rejected) assertFalse(word, LexiconFilter.accepts(GREEK, word))
    }

    @Test
    fun blockedWordsAreNeverAccepted() {
        assertFalse(LexiconFilter.accepts(ENGLISH, "shit"))
        assertFalse(LexiconFilter.accepts(GREEK, "σκατά"))
        assertTrue(Blocklist.contains(ENGLISH, "Shit"))
        assertFalse(Blocklist.contains(ENGLISH, "ship"))
    }

    @Test
    fun filterKeepsAcceptedEntriesInOrder() {
        val lines = sequenceOf("you 90", "don 80", "I 70", "the 60", "broken line", "a 50")
        assertEquals(
            listOf(LexiconEntry("you", 90), LexiconEntry("the", 60), LexiconEntry("a", 50)),
            LexiconFilter.filter(ENGLISH, lines),
        )
    }

    @Test
    fun foldingIgnoresCaseAccentsAndTheFormOfSigma() {
        assertEquals("καλοσ", WordFolding.fold(GREEK, "Καλός"))
        assertEquals("καλοσ", WordFolding.fold(GREEK, "ΚΑΛΟΣ"))
        assertEquals("πρωτεινη", WordFolding.fold(GREEK, "πρωτεΐνη"))
        assertEquals("don't", WordFolding.fold(ENGLISH, "Don" + Char(0x2019) + "t"))
        // English keeps its letters as they are, apart from case.
        assertEquals("cafe", WordFolding.fold(ENGLISH, "CAFE"))
    }
}
