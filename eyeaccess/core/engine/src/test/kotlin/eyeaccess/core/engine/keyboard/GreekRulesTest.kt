package eyeaccess.core.engine.keyboard

import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.TextFieldKind
import java.text.Normalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TP-UNIT-06: the Greek spelling rules. Gate G4 requires every test here to pass. */
class GreekRulesTest {

    // The combining marks that NFD uses for the tonos and the dialytika.
    private val acute = Char(0x0301)
    private val diaeresis = Char(0x0308)

    private fun typed(text: String): String {
        val buffer = TextBuffer()
        text.forEach { buffer.append(it) }
        return buffer.text
    }

    @Test
    fun tonosComposesWithEveryVowel() {
        val expected = mapOf(
            'α' to 'ά', 'ε' to 'έ', 'η' to 'ή', 'ι' to 'ί', 'ο' to 'ό', 'υ' to 'ύ', 'ω' to 'ώ',
            'Α' to 'Ά', 'Ε' to 'Έ', 'Η' to 'Ή', 'Ι' to 'Ί', 'Ο' to 'Ό', 'Υ' to 'Ύ', 'Ω' to 'Ώ',
        )
        for ((letter, marked) in expected) assertEquals("$letter", marked, GreekRules.compose(Diacritic.TONOS, letter))
    }

    @Test
    fun dialytikaComposesWithIotaAndUpsilon() {
        assertEquals('ϊ', GreekRules.compose(Diacritic.DIALYTIKA, 'ι'))
        assertEquals('ϋ', GreekRules.compose(Diacritic.DIALYTIKA, 'υ'))
        assertEquals('Ϊ', GreekRules.compose(Diacritic.DIALYTIKA, 'Ι'))
        assertEquals('Ϋ', GreekRules.compose(Diacritic.DIALYTIKA, 'Υ'))
        assertEquals('ΐ', GreekRules.compose(Diacritic.DIALYTIKA_TONOS, 'ι'))
        assertEquals('ΰ', GreekRules.compose(Diacritic.DIALYTIKA_TONOS, 'υ'))
    }

    @Test
    fun aMarkThatALetterCannotCarryGivesNull() {
        assertNull(GreekRules.compose(Diacritic.TONOS, 'κ'))
        assertNull(GreekRules.compose(Diacritic.TONOS, 'ά'))
        assertNull(GreekRules.compose(Diacritic.TONOS, 'a'))
        assertNull(GreekRules.compose(Diacritic.DIALYTIKA, 'α'))
        assertNull(GreekRules.compose(Diacritic.DIALYTIKA, 'ί'))
        // Unicode has no precomposed capital with both marks.
        assertNull(GreekRules.compose(Diacritic.DIALYTIKA_TONOS, 'Ι'))
        assertNull(GreekRules.compose(Diacritic.DIALYTIKA_TONOS, 'ε'))
    }

    @Test
    fun composedLettersAreTheNfcFormsOfLetterAndMark() {
        for (vowel in "αεηιουωΑΕΗΙΟΥΩ") {
            assertEquals(nfc("$vowel$acute").single(), GreekRules.compose(Diacritic.TONOS, vowel))
        }
        for (vowel in "ιυΙΥ") {
            assertEquals(nfc("$vowel$diaeresis").single(), GreekRules.compose(Diacritic.DIALYTIKA, vowel))
        }
        for (vowel in "ιυ") {
            assertEquals(nfc("$vowel$diaeresis$acute").single(), GreekRules.compose(Diacritic.DIALYTIKA_TONOS, vowel))
        }
        for (mark in Diacritic.entries) {
            for (vowel in "αεηιουωΑΕΗΙΟΥΩ") {
                val composed = GreekRules.compose(mark, vowel) ?: continue
                assertTrue(Normalizer.isNormalized(composed.toString(), Normalizer.Form.NFC))
                assertTrue("$composed", GreekRules.isGreekLetter(composed))
            }
        }
    }

    @Test
    fun accentMovesThroughTheMarksAndThenOff() {
        assertEquals(Diacritic.DIALYTIKA, Diacritic.TONOS.next())
        assertEquals(Diacritic.DIALYTIKA_TONOS, Diacritic.DIALYTIKA.next())
        assertNull(Diacritic.DIALYTIKA_TONOS.next())
    }

    @Test
    fun greekLettersAreRecognised() {
        for (c in "αβγδεζηθικλμνξοπρστυφχψωςάέήίόύώϊϋΐΰΑΒΓΩΆΈΉΊΌΎΏΪΫ") {
            assertTrue("$c", GreekRules.isGreekLetter(c))
        }
        // Latin letters, digits, punctuation and the Greek ano teleia (U+0387) are not letters.
        for (c in "aZ0 .;'«" + Char(0x0387)) assertFalse("$c", GreekRules.isGreekLetter(c))
    }

    @Test
    fun finalSigmaOnSpaceAndPunctuation() {
        assertEquals("καλός ", typed("καλόσ "))
        assertEquals("καλός.", typed("καλόσ."))
        assertEquals("καλός,", typed("καλόσ,"))
        assertEquals("καλός;", typed("καλόσ;"))
        assertEquals("καλός!", typed("καλόσ!"))
        assertEquals("καλός:", typed("καλόσ:"))
        assertEquals("(καλός)", typed("(καλόσ)"))
        assertEquals("«καλός»", typed("«καλόσ»"))
        assertEquals("καλός-", typed("καλόσ-"))
    }

    @Test
    fun finalSigmaOnDone() {
        val buffer = TextBuffer()
        "πόσοσ".forEach { buffer.append(it) }
        assertEquals("πόσοσ", buffer.text) // the word may still go on
        assertEquals("πόσος", buffer.finish())
    }

    @Test
    fun noFinalFormInsideAWord() {
        assertEquals("κόσμος ", typed("κόσμοσ "))
        assertEquals("σας είστε ", typed("σασ είστε "))
        // Without a word boundary the last σ stays as it is.
        assertEquals("ασσοσ", typed("ασσοσ"))
    }

    @Test
    fun finalSigmaTurnsBackWhenTheWordGoesOn() {
        val buffer = TextBuffer()
        "πόσ ".forEach { buffer.append(it) }
        assertEquals("πός ", buffer.text)
        buffer.backspace()
        assertEquals("πός", buffer.text)
        buffer.append('ο')
        assertEquals("πόσο", buffer.text)
    }

    @Test
    fun capitalSigmaHasNoFinalForm() {
        assertEquals("ΚΑΛΟΣ ", typed("ΚΑΛΟΣ "))
        val buffer = TextBuffer()
        "ΠΟΣΟΣ".forEach { buffer.append(it) }
        assertEquals("ΠΟΣΟΣ", buffer.finish())
    }

    @Test
    fun aLoneSigmaAndAnElisionAreLeftAlone() {
        assertEquals("σ' ", typed("σ' "))
        assertEquals("σ ", typed("σ "))
        assertEquals("μ' αρέσει ", typed("μ' αρέσει "))
    }

    @Test
    fun backspaceRemovesAComposedLetterWhole() {
        val keyboard = KeyboardController(TextFieldKind.SEARCH, "", 100, KeyboardLanguage.GREEK) { null }
        "καλ".forEach { keyboard.select(Key.Insert(it)) }
        keyboard.select(Key.Accent)
        keyboard.select(Key.Insert('α'))
        assertEquals("καλά", keyboard.snapshot().visibleText)
        keyboard.select(Key.Backspace)
        assertEquals("καλ", keyboard.snapshot().visibleText)
    }

    @Test
    fun typedGreekIsNfc() {
        val keyboard = KeyboardController(TextFieldKind.SEARCH, "", 100, KeyboardLanguage.GREEK) { null }
        // προϋπόθεση: Accent twice gives the dialytika, once the tonos.
        val keys = listOf(
            Key.Insert('π'), Key.Insert('ρ'), Key.Insert('ο'), Key.Accent, Key.Accent, Key.Insert('υ'),
            Key.Insert('π'), Key.Accent, Key.Insert('ο'), Key.Insert('θ'), Key.Insert('ε'), Key.Insert('σ'),
            Key.Insert('η'),
        )
        keys.forEach { keyboard.select(it) }
        val text = (keyboard.select(Key.Done) as KeyboardOutcome.Finished).text
        assertEquals("προϋπόθεση", text)
        assertTrue(Normalizer.isNormalized(text, Normalizer.Form.NFC))
    }

    @Test
    fun upperCaseDropsTheTonosAndKeepsTheDialytika() {
        assertEquals("ΚΑΛΗΜΕΡΑ", GreekRules.upperCase("καλημέρα"))
        assertEquals("ΚΑΛΟΣ", GreekRules.upperCase("καλός"))
        assertEquals("ΕΙΝΑΙ", GreekRules.upperCase("είναι"))
        assertEquals("ΠΡΩΤΕΪΝΗ", GreekRules.upperCase("πρωτεΐνη"))
        assertEquals("ΠΡΟΫΠΟΘΕΣΗ", GreekRules.upperCase("προϋπόθεση"))
        assertEquals("ΑΫΠΝΙΑ", GreekRules.upperCase("αϋπνία"))
        assertEquals("ΚΑΛΗΜΕΡΑ", GreekRules.upperCase("Καλημέρα"))
    }

    @Test
    fun upperCaseMarksVowelsThatTheTonosKeptApart() {
        assertEquals("ΜΑΪΟΣ", GreekRules.upperCase("Μάιος"))
        assertEquals("ΤΣΑΪ", GreekRules.upperCase("τσάι"))
        assertEquals("ΚΕΪΚ", GreekRules.upperCase("κέικ"))
        assertEquals("ΡΟΛΟΪ", GreekRules.upperCase("ρολόι"))
        assertEquals("ΑΫΛΟΣ", GreekRules.upperCase("άυλος"))
        // A tonos on the second letter means one sound: no dialytika.
        assertEquals("ΠΑΙΔΙ", GreekRules.upperCase("παιδί"))
        assertEquals("ΑΥΡΙΟ", GreekRules.upperCase("αύριο"))
    }

    @Test
    fun capitalizedKeepsTheTonosOnTheFirstLetter() {
        assertEquals("Άννα", GreekRules.capitalized("άννα"))
        assertEquals("Καλά", GreekRules.capitalized("καλά"))
        assertEquals("Hello", GreekRules.capitalized("hello"))
        assertEquals("", GreekRules.capitalized(""))
    }

    private fun nfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
}
