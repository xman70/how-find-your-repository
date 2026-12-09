package eyeaccess.feature.keyboard

import eyeaccess.core.engine.keyboard.Diacritic
import eyeaccess.core.engine.keyboard.GreekRules
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardController
import eyeaccess.core.engine.keyboard.KeyboardLayouts
import eyeaccess.core.engine.keyboard.KeyboardLevel
import eyeaccess.core.engine.keyboard.KeyboardOutcome
import eyeaccess.core.engine.keyboard.LexiconFilter
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.TextFieldKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.text.Normalizer
import java.util.Locale

/** The typing-test phrases (TP-UX-02): their form, their words, and that each can be typed exactly. */
class TypingPhrasesTest {

    private val all: Map<KeyboardLanguage, List<String>> = KeyboardLanguage.entries.associateWith { language ->
        TypingPhrases.Block.entries.flatMap { TypingPhrases.phrases(language, it) }
    }

    @Test
    fun aPracticeBlockOfFiveAndThreeBlocksOfTen() {
        for (language in KeyboardLanguage.entries) {
            assertEquals(5, TypingPhrases.phrases(language, TypingPhrases.Block.PRACTICE).size)
            for (block in listOf(TypingPhrases.Block.FIRST, TypingPhrases.Block.SECOND, TypingPhrases.Block.THIRD)) {
                assertEquals(10, TypingPhrases.phrases(language, block).size)
            }
        }
    }

    @Test
    fun phrasesAreShortPlainLowerCaseAndUnique() {
        for ((language, phrases) in all) {
            assertEquals("$language has a repeated phrase", phrases.size, phrases.toSet().size)
            for (phrase in phrases) {
                assertTrue(phrase, phrase.length in 15..40)
                assertEquals(phrase, Normalizer.normalize(phrase, Normalizer.Form.NFC))
                assertEquals(phrase, phrase.lowercase(Locale.ROOT))
                assertEquals(phrase, phrase.trim())
                assertFalse(phrase, phrase.contains("  "))
            }
        }
    }

    @Test
    fun everyWordPassesTheLexiconFilter() {
        for ((language, phrases) in all) {
            for (word in phrases.flatMap { it.split(' ') }) {
                assertTrue("$language: $word", LexiconFilter.accepts(language, word))
            }
        }
    }

    /**
     * Types every phrase with the keys the keyboard shows, on Level A (all letters, the Accent
     * key) and on Level B (letter groups with the marked vowels), and checks that Done returns the
     * phrase itself: the test can be completed without errors on either level.
     */
    @Test
    fun everyPhraseCanBeTypedExactlyOnBothLevels() {
        for ((language, phrases) in all) {
            for ((cells, level) in listOf(FULL_CELLS to KeyboardLevel.FULL, GROUPED_CELLS to KeyboardLevel.GROUPED)) {
                for (phrase in phrases) {
                    val controller = KeyboardController(
                        kind = TextFieldKind.SEARCH,
                        initialText = "",
                        maxLength = 200,
                        startLanguage = language,
                        suggestionSlots = false,
                    ) { null }
                    controller.setCells(cells)
                    assertEquals(level, controller.level)
                    phrase.forEach { type(controller, language, it) }
                    val outcome = controller.select(Key.Done)
                    assertTrue(outcome is KeyboardOutcome.Finished)
                    assertEquals("$level", phrase, (outcome as KeyboardOutcome.Finished).text)
                }
            }
        }
    }

    // Selects the keys a user would select to type [char]. ς is typed as σ: the keyboard writes
    // a word-final σ as ς by itself.
    private fun type(controller: KeyboardController, language: KeyboardLanguage, char: Char) {
        val wanted = if (char == GreekRules.FINAL_SIGMA) GreekRules.SIGMA else char
        val keys = controller.snapshot().keys
        if (wanted == ' ') {
            assertTrue(Key.Space in keys)
            controller.select(Key.Space)
            return
        }
        if (Key.Insert(wanted) in keys) {
            controller.select(Key.Insert(wanted))
            return
        }
        val group = keys.filterIsInstance<Key.Group>().firstOrNull { Key.Insert(wanted) in it.members }
        if (group != null) {
            controller.select(group)
            assertTrue("$wanted is on the group's first page", Key.Insert(wanted) in controller.snapshot().keys)
            controller.select(Key.Insert(wanted))
            return
        }
        // Level A: the Accent key until the mark is right, then the plain vowel.
        for (mark in Diacritic.entries) {
            val base = KeyboardLayouts.letters(language).firstOrNull { GreekRules.compose(mark, it) == wanted } ?: continue
            assertTrue(Key.Accent in keys && Key.Insert(base) in keys)
            while (controller.mark != mark) controller.select(Key.Accent)
            controller.select(Key.Insert(base))
            return
        }
        fail("No keys type '$wanted' in $language")
    }

    private companion object {
        // Enough cells for every Level A layout on one page, and too few for any.
        const val FULL_CELLS = 40
        const val GROUPED_CELLS = 20
    }
}
