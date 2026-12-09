package eyeaccess.core.engine.keyboard

import eyeaccess.core.model.KeyboardLanguage.ENGLISH
import eyeaccess.core.model.KeyboardLanguage.GREEK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictorTest {

    private val english = Predictor(
        ENGLISH,
        listOf(
            LexiconEntry("the", 100), LexiconEntry("there", 70), LexiconEntry("they", 70),
            LexiconEntry("then", 50), LexiconEntry("thee", 1), LexiconEntry("hello", 40),
            LexiconEntry("help", 40), LexiconEntry("he", 90),
        ),
    )

    private val greek = Predictor(
        GREEK,
        listOf(
            LexiconEntry("καλά", 100), LexiconEntry("καλημέρα", 90), LexiconEntry("καλός", 80),
            LexiconEntry("καλή", 60), LexiconEntry("κάτι", 70), LexiconEntry("μάιος", 10),
        ),
    )

    @Test
    fun theMostFrequentWordsWithThePrefixComeFirst() {
        // Equal counts: the shorter word first.
        assertEquals(listOf("the", "they", "there"), english.suggest("th"))
        assertEquals(listOf("he", "help", "hello"), english.suggest("h"))
        assertEquals(listOf("help", "hello"), english.suggest("hel"))
    }

    @Test
    fun aWordAlreadyTypedIsNotSuggested() {
        assertEquals(listOf("they", "there", "then"), english.suggest("the"))
        assertEquals(listOf("help", "hello"), english.suggest("he"))
        assertTrue("he" !in english.suggest("He").map(String::lowercase))
    }

    @Test
    fun nothingTypedOrNothingFoundGivesNoSuggestions() {
        assertEquals(emptyList<String>(), english.suggest(""))
        assertEquals(emptyList<String>(), english.suggest("xyz"))
        assertEquals(emptyList<String>(), english.suggest("th", limit = 0))
    }

    @Test
    fun theLimitIsKept() {
        assertEquals(listOf("the"), english.suggest("th", limit = 1))
        assertEquals(5, english.suggest("t", limit = 10).size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aNegativeLimitIsRefused() {
        english.suggest("th", limit = -1)
    }

    @Test
    fun suggestionsFollowTheTypedCapitals() {
        assertEquals(listOf("The", "They", "There"), english.suggest("Th"))
        assertEquals(listOf("THE", "THEY", "THERE"), english.suggest("TH"))
        // One capital letter alone means a capitalised word, not capitals throughout.
        assertEquals(listOf("He", "Help", "Hello"), english.suggest("H"))
    }

    @Test
    fun greekMatchingIgnoresAccentsAndTheFormOfSigma() {
        assertEquals(listOf("καλά", "καλημέρα", "καλός"), greek.suggest("καλ"))
        assertEquals(listOf("καλά", "καλημέρα", "καλός"), greek.suggest("κάλ"))
        // Typed without its tonos, the word is offered with it.
        assertEquals(listOf("καλά"), greek.suggest("καλα"))
        // Before the word has ended its last σ is still σ.
        assertEquals(listOf("καλός"), greek.suggest("καλοσ"))
        assertEquals(listOf("κάτι"), greek.suggest("κατ"))
    }

    @Test
    fun greekCapitalsDropTheTonos() {
        assertEquals(listOf("Καλά", "Καλημέρα", "Καλός"), greek.suggest("Καλ"))
        assertEquals(listOf("ΚΑΛΑ", "ΚΑΛΗΜΕΡΑ", "ΚΑΛΟΣ"), greek.suggest("ΚΑΛ"))
        assertEquals(listOf("ΜΑΪΟΣ"), greek.suggest("ΜΑ"))
    }

    @Test
    fun leadingApostrophesAreIgnoredAndDuplicatesShownOnce() {
        val predictor = Predictor(ENGLISH, listOf(LexiconEntry("hello", 5), LexiconEntry("hello", 3)))
        assertEquals(listOf("hello"), predictor.suggest("'he"))
        assertEquals(2, predictor.size)
    }
}
