package eyeaccess.core.engine.keyboard

import eyeaccess.core.model.KeyboardLanguage
import java.text.Normalizer

/** A word of a frequency list and how often it occurred in the list's corpus. */
data class LexiconEntry(val word: String, val count: Long) {
    init {
        require(word.isNotEmpty()) { "A lexicon word must not be empty" }
        require(count > 0) { "A lexicon count must be positive" }
    }
}

/**
 * Turns a FrequencyWords list (one "word count" pair per line) into the words EyeAccess may
 * suggest (docs/LEXICON_LICENCES.md §5). The lists ship unmodified; this filtering happens on the
 * device, in memory, and its result is never stored.
 */
object LexiconFilter {

    // Lower-case letters with at most one inner apostrophe.
    private val englishWord = Regex("^[a-z]+(?:'[a-z]+)?$")

    // Greek lower-case letters; ς only at the end; never a final σ. The ranges α-ρ and σ-ω leave
    // out ς, which lies between them; τ-ω also leaves out σ.
    private val greekWord = Regex("^[α-ρσ-ωάέήίόύώϊϋΐΰ]*[α-ρτ-ωάέήίόύώϊϋΐΰς]$")

    // Left by the corpus's tokeniser, which splits "don't" into "don" and "'t".
    private val englishFragments = setOf(
        "don", "didn", "doesn", "isn", "wasn", "aren", "weren", "couldn", "wouldn", "shouldn",
        "hasn", "haven", "hadn", "ain", "mustn", "needn", "mightn", "shan",
    )
    private val englishSingleLetters = setOf("a", "i")
    private val greekSingleLetters = setOf("ο", "η", "ή", "α", "ω")

    /** The accepted entries of [lines], in their original order. Malformed lines are skipped. */
    fun filter(language: KeyboardLanguage, lines: Sequence<String>): List<LexiconEntry> =
        lines.mapNotNull(::parseLine).filter { accepts(language, it.word) }.toList()

    /** Parses one "word count" line, or returns null when it is not one. */
    fun parseLine(line: String): LexiconEntry? {
        val parts = line.trim().split(' ')
        if (parts.size != 2 || parts[0].isEmpty()) return null
        val count = parts[1].toLongOrNull() ?: return null
        return if (count > 0) LexiconEntry(parts[0], count) else null
    }

    /** True when [word] may be suggested in [language]. */
    fun accepts(language: KeyboardLanguage, word: String): Boolean {
        if (Blocklist.contains(language, word)) return false
        return when (language) {
            KeyboardLanguage.ENGLISH ->
                englishWord.matches(word) && word !in englishFragments &&
                    (word.length > 1 || word in englishSingleLetters)
            KeyboardLanguage.GREEK ->
                greekWord.matches(word) && (word.length > 1 || word in greekSingleLetters)
        }
    }
}

/** Case and accent folding for matching what is typed against the word lists. */
object WordFolding {

    /**
     * The form used for matching: lower case; in Greek also without tonos or dialytika and with
     * ς as σ. So "καλα" matches "καλά", and "καλοσ", typed before the word has ended, matches
     * "καλός". The typographic apostrophe counts as the plain one.
     */
    fun fold(language: KeyboardLanguage, text: String): String {
        val lower = text.lowercase().map { if (it.code == RIGHT_SINGLE_QUOTATION_MARK) '\'' else it }.joinToString("")
        return when (language) {
            KeyboardLanguage.ENGLISH -> lower
            KeyboardLanguage.GREEK -> stripMarks(lower).replace(GreekRules.FINAL_SIGMA, GreekRules.SIGMA)
        }
    }

    private fun stripMarks(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }

    private const val RIGHT_SINGLE_QUOTATION_MARK = 0x2019
}

/**
 * Word suggestions by prefix (ARCHITECTURE §10): the most frequent words that start with what
 * has been typed of the current word. Nothing typed is learned or kept.
 */
class Predictor(val language: KeyboardLanguage, entries: List<LexiconEntry>) {

    private val keys: Array<String>
    private val words: Array<String>
    private val counts: LongArray

    init {
        val folded = entries.map { Triple(WordFolding.fold(language, it.word), it.word, it.count) }
            .sortedWith(compareBy<Triple<String, String, Long>> { it.first }.thenByDescending { it.third }.thenBy { it.second })
        keys = Array(folded.size) { folded[it].first }
        words = Array(folded.size) { folded[it].second }
        counts = LongArray(folded.size) { folded[it].third }
    }

    val size: Int get() = words.size

    /**
     * Up to [limit] words that start with [typed] (ignoring case, and in Greek also accents and
     * the form of sigma), most frequent first. A word equal to [typed] is left out, since it is
     * already typed. The words follow [typed]'s capitals.
     */
    fun suggest(typed: String, limit: Int = KeyboardLayouts.SUGGESTION_SLOTS): List<String> {
        require(limit >= 0) { "The limit must not be negative" }
        val prefixText = typed.trimStart { it == '\'' || it.code == RIGHT_SINGLE_QUOTATION_MARK }
        val prefix = WordFolding.fold(language, prefixText)
        if (prefix.isEmpty() || limit == 0) return emptyList()
        val typedLower = prefixText.lowercase()
        val best = ArrayList<Int>(limit + 1)
        var i = lowerBound(prefix)
        while (i < keys.size && keys[i].startsWith(prefix)) {
            if (words[i] != typedLower) insertRanked(best, i, limit)
            i++
        }
        return best.map { display(words[it], prefixText) }.distinct()
    }

    private fun lowerBound(prefix: String): Int {
        var low = 0
        var high = keys.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (keys[mid] < prefix) low = mid + 1 else high = mid
        }
        return low
    }

    // Keeps [best] sorted by rank (count, then shorter, then alphabetical) and at most [limit] long.
    private fun insertRanked(best: MutableList<Int>, index: Int, limit: Int) {
        var at = best.size
        while (at > 0 && ranksBefore(index, best[at - 1])) at--
        if (at >= limit) return
        best.add(at, index)
        if (best.size > limit) best.removeAt(best.size - 1)
    }

    private fun ranksBefore(a: Int, b: Int): Boolean = when {
        counts[a] != counts[b] -> counts[a] > counts[b]
        words[a].length != words[b].length -> words[a].length < words[b].length
        else -> words[a] < words[b]
    }

    // Two or more capitals typed: the word in capitals; a first capital: the word capitalised.
    private fun display(word: String, typed: String): String {
        val letters = typed.filter(Char::isLetter)
        return when {
            letters.length >= 2 && letters.all(Char::isUpperCase) ->
                if (language == KeyboardLanguage.GREEK) GreekRules.upperCase(word) else word.uppercase()
            letters.isNotEmpty() && letters.first().isUpperCase() -> GreekRules.capitalized(word)
            else -> word
        }
    }

    private companion object {
        const val RIGHT_SINGLE_QUOTATION_MARK = 0x2019
    }
}
