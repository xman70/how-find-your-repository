package eyeaccess.core.engine.keyboard

import java.text.Normalizer

/**
 * The accent marks of monotonic Greek, typed as dead keys: the mark waits for the next letter
 * (ARCHITECTURE §10). Selecting Accent again moves to the next mark: tonos, dialytika, both, none.
 */
enum class Diacritic {
    TONOS,
    DIALYTIKA,
    DIALYTIKA_TONOS,
    ;

    /** The mark after this one when Accent is selected again; null means no mark. */
    fun next(): Diacritic? = when (this) {
        TONOS -> DIALYTIKA
        DIALYTIKA -> DIALYTIKA_TONOS
        DIALYTIKA_TONOS -> null
    }
}

/**
 * Greek spelling rules for the keyboard (GreekRules in ARCHITECTURE §10). Pure and unit-tested;
 * Gate G4 requires all of its tests to pass.
 *
 * Only the precomposed letters of the Greek and Coptic block are produced (ά is U+03AC, not the
 * Greek Extended U+1F71), which is also the NFC form used by the word lists.
 */
object GreekRules {

    const val SIGMA: Char = 'σ'
    const val FINAL_SIGMA: Char = 'ς'

    private val withTonos = mapOf(
        'α' to 'ά', 'ε' to 'έ', 'η' to 'ή', 'ι' to 'ί', 'ο' to 'ό', 'υ' to 'ύ', 'ω' to 'ώ',
        'Α' to 'Ά', 'Ε' to 'Έ', 'Η' to 'Ή', 'Ι' to 'Ί', 'Ο' to 'Ό', 'Υ' to 'Ύ', 'Ω' to 'Ώ',
    )
    private val withDialytika = mapOf('ι' to 'ϊ', 'υ' to 'ϋ', 'Ι' to 'Ϊ', 'Υ' to 'Ϋ')

    // Unicode has no precomposed capital with both marks, and capitals rarely carry them.
    private val withBoth = mapOf('ι' to 'ΐ', 'υ' to 'ΰ')

    /** The letter [letter] carrying [mark], or null when that letter cannot carry it. */
    fun compose(mark: Diacritic, letter: Char): Char? = when (mark) {
        Diacritic.TONOS -> withTonos[letter]
        Diacritic.DIALYTIKA -> withDialytika[letter]
        Diacritic.DIALYTIKA_TONOS -> withBoth[letter]
    }

    /** True for the letters of modern Greek, with or without marks, including ς. */
    fun isGreekLetter(c: Char): Boolean = c in '\u0386'..'\u03CE' && Character.isLetter(c)

    /**
     * True when [text] ends with a lower-case σ that ends a Greek word, which must then be written
     * ς: the σ follows another Greek letter. A lone σ (as in "σ'") or a capital Σ is left alone.
     */
    fun endsWithWordFinalSigma(text: CharSequence): Boolean =
        text.length >= 2 && text[text.length - 1] == SIGMA && isGreekLetter(text[text.length - 2])

    /**
     * [word] in capitals as Greek writes them: the tonos is dropped and the dialytika kept. A tonos
     * on the first letter of αι, ει, οι, υι, αυ, ευ, ηυ or ου shows that the two letters are said
     * apart; in capitals that becomes a dialytika on the second letter (Μάιος, ΜΑΪΟΣ; τσάι, ΤΣΑΪ).
     */
    fun upperCase(word: String): String {
        val lower = word.lowercase()
        val marked = StringBuilder(lower.length)
        for (i in lower.indices) {
            val c = lower[i]
            val before = if (i > 0) lower[i - 1] else null
            marked.append(
                when {
                    before == null -> c
                    c == 'ι' && before in apartBeforeIota -> 'ϊ'
                    c == 'υ' && before in apartBeforeUpsilon -> 'ϋ'
                    else -> c
                },
            )
        }
        val decomposed = Normalizer.normalize(marked.toString().uppercase(), Normalizer.Form.NFD)
        // In NFD the tonos is U+0301 and the dialytika U+0308, also when both are on one letter.
        val withoutTonos = decomposed.filterNot { it == COMBINING_ACUTE }
        return Normalizer.normalize(withoutTonos, Normalizer.Form.NFC)
    }

    /** [word] with its first letter in capitals; a tonos on that letter is kept (Άννα). */
    fun capitalized(word: String): String =
        if (word.isEmpty()) word else word.substring(0, 1).uppercase() + word.substring(1)

    private const val COMBINING_ACUTE = '\u0301'

    // Vowels with a tonos that, before ι or υ, would otherwise form one sound with it.
    private val apartBeforeIota = setOf('ά', 'έ', 'ό', 'ύ')
    private val apartBeforeUpsilon = setOf('ά', 'έ', 'ή', 'ό')
}
