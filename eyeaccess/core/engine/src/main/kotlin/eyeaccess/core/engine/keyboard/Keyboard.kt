package eyeaccess.core.engine.keyboard

import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.TextFieldKind

/** What a group key opens. */
enum class GroupKind {
    LETTERS,
    SYMBOLS,
    DIGITS,
}

/**
 * A key of the gaze keyboard. The UI draws labels and spoken descriptions from its string
 * resources; only [Insert] and [Suggestion] carry their own text.
 */
sealed interface Key {
    /** Types one character: a letter, digit or symbol, after Shift and Accent are applied. */
    data class Insert(val char: Char) : Key

    /** Level B's first step: opens [members] as large single keys. */
    data class Group(val members: List<Insert>, val kind: GroupKind) : Key

    /** Accepts a suggested word, followed by a space. */
    data class Suggestion(val slot: Int, val word: String) : Key {
        override fun toString(): String = "Suggestion(slot=$slot)"
    }

    /** A suggestion slot with nothing to suggest. It keeps the layout still and cannot be selected. */
    data class EmptySuggestion(val slot: Int) : Key

    data object Space : Key
    data object Backspace : Key
    data object Done : Key

    /** Cycles Shift: off, the next letter only, all letters, off. */
    data object Shift : Key

    /** Greek only: cycles the dead-key mark: tonos, dialytika, both, none. */
    data object Accent : Key

    /** Switches between English and Greek letters. */
    data object Language : Key

    /** Asks to clear all text; [ConfirmClear] then clears it. */
    data object Clear : Key
    data object ConfirmClear : Key

    /**
     * Leaves the keyboard and keeps the field's previous text. When the text has been changed it
     * first asks, and [Discard] confirms. The UI sends it for the screen's Back target and the
     * system Back; it is not one of the grid's keys.
     */
    data object Cancel : Key
    data object Discard : Key

    /** Shows the next page of keys when they do not all fit. */
    data object More : Key

    /** Closes an open group or a question, and returns to the main keys. */
    data object Close : Key
}

/** Whether [this] reacts to a selection. */
val Key.isSelectable: Boolean get() = this !is Key.EmptySuggestion

/** Level A shows every letter; Level B groups the letters (ARCHITECTURE §10, ADR-008). */
enum class KeyboardLevel {
    FULL,
    GROUPED,
}

enum class ShiftState {
    OFF,
    ONCE,
    LOCKED,
}

/**
 * The keyboard's layouts. They are generated, not fixed (ADR-008): the same ordered keys are
 * cut into pages of however many cells the user's validated pitch allows (AdaptiveGrid).
 * Letters are in alphabetical order, so that they read the same way at any number of columns;
 * the Level B groups are those of phone keypads (ADR-026).
 *
 * Greek accents: Level A has the Accent dead key. Level B has no Accent key; instead each group
 * lists a vowel's marked forms after it (α ά, ι ί ϊ ΐ), so that every letter, marked or not,
 * takes at most two selections (TP-UNIT-07).
 */
object KeyboardLayouts {

    const val SUGGESTION_SLOTS = 3

    /** Fewest cells a page may have: one key and More. */
    const val MIN_CELLS = 2

    private val englishLetters = ('a'..'z').toList()
    private val greekLetters = "αβγδεζηθικλμνξοπρστυφχψω".toList()
    private val englishGroups = listOf("abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz")
    private val greekGroups = listOf("αβγ", "δεζ", "ηθι", "κλμ", "νξο", "πρσ", "τυφ", "χψω")
    private val digits = "0123456789".toList()

    fun letters(language: KeyboardLanguage): List<Char> = when (language) {
        KeyboardLanguage.ENGLISH -> englishLetters
        KeyboardLanguage.GREEK -> greekLetters
    }

    /** The members of each Level B letter group; in Greek a vowel is followed by its marked forms. */
    fun letterGroups(language: KeyboardLanguage): List<List<Char>> = when (language) {
        KeyboardLanguage.ENGLISH -> englishGroups.map(String::toList)
        KeyboardLanguage.GREEK -> greekGroups.map { group -> group.flatMap(::withMarkedForms) }
    }

    private fun withMarkedForms(letter: Char): List<Char> =
        listOf(letter) + Diacritic.entries.mapNotNull { GreekRules.compose(it, letter) }

    /** The symbols offered for [kind]. In Greek ";" is the question mark. */
    fun symbols(kind: TextFieldKind, language: KeyboardLanguage): List<Char> = when (kind) {
        TextFieldKind.URL -> "./:-_@?=&%#".toList()
        TextFieldKind.PASSWORD -> ".,!?@#$%&*-_+=".toList()
        TextFieldKind.TEXT, TextFieldKind.SEARCH -> when (language) {
            KeyboardLanguage.ENGLISH -> ".,?!'-:;()".toList()
            KeyboardLanguage.GREEK -> ".,;!'-:«»()".toList()
        }
    }

    fun digits(): List<Char> = digits

    /** Whether [kind] offers word suggestions; passwords and web addresses never do. */
    fun suggestsWords(kind: TextFieldKind): Boolean = kind == TextFieldKind.TEXT || kind == TextFieldKind.SEARCH

    /**
     * The keys of the main view, in order of importance: suggestions, letters, Space, Backspace,
     * Done, Shift, Accent (Greek, Level A only), symbols, digits, Language and Clear. Pages are cut
     * from this order, so the least used keys go to later pages.
     */
    fun mainKeys(
        level: KeyboardLevel,
        language: KeyboardLanguage,
        kind: TextFieldKind,
        withSuggestions: Boolean,
        suggestions: List<String> = emptyList(),
    ): List<Key> {
        val keys = mutableListOf<Key>()
        if (withSuggestions) {
            for (slot in 0 until SUGGESTION_SLOTS) {
                keys += suggestions.getOrNull(slot)?.let { Key.Suggestion(slot, it) } ?: Key.EmptySuggestion(slot)
            }
        }
        when (level) {
            KeyboardLevel.FULL -> letters(language).forEach { keys += Key.Insert(it) }
            KeyboardLevel.GROUPED -> letterGroups(language).forEach { group ->
                keys += Key.Group(group.map(Key::Insert), GroupKind.LETTERS)
            }
        }
        keys += listOf(Key.Space, Key.Backspace, Key.Done, Key.Shift)
        if (language == KeyboardLanguage.GREEK && level == KeyboardLevel.FULL) keys += Key.Accent
        keys += Key.Group(symbols(kind, language).map(Key::Insert), GroupKind.SYMBOLS)
        keys += Key.Group(digits.map(Key::Insert), GroupKind.DIGITS)
        keys += listOf(Key.Language, Key.Clear)
        return keys
    }

    /**
     * The rows that show the whole grouped main view (Level B) on one page at [columns] columns,
     * for a window that sizes itself to the keyboard, such as an input method's (ADR-047). It is
     * the same for every language and kind of field, so that the window keeps its height.
     */
    fun groupedRows(columns: Int): Int {
        require(columns >= 1) { "At least one column is needed" }
        val keys = KeyboardLanguage.entries.maxOf { language ->
            TextFieldKind.entries.maxOf { kind ->
                mainKeys(KeyboardLevel.GROUPED, language, kind, withSuggestions = suggestsWords(kind)).size
            }
        }
        return (keys + columns - 1) / columns
    }

    /**
     * Cuts [keys] into pages of at most [cells] keys. When they do not all fit, every page ends
     * with More, which leads to the next page and from the last back to the first.
     */
    fun paginate(keys: List<Key>, cells: Int): List<List<Key>> {
        val capacity = maxOf(cells, MIN_CELLS)
        if (keys.size <= capacity) return listOf(keys)
        return keys.chunked(capacity - 1).map { it + Key.More }
    }
}

/** How a selection ended. */
sealed interface KeyboardOutcome {
    /** The keyboard stays open. */
    data object Continue : KeyboardOutcome

    /** The key cannot be selected; nothing changed and nothing was counted. */
    data object Ignored : KeyboardOutcome

    /** Done: the finished text. [toString] reveals only its length. */
    class Finished(val text: String) : KeyboardOutcome {
        override fun toString(): String = "Finished(length=${text.length})"
    }

    /** Cancelled: the field keeps its previous text. */
    data object Cancelled : KeyboardOutcome
}

/**
 * What the keyboard shows now. [visibleText] is masked for passwords. [toString] reveals no text.
 *
 * @property firstPageSize the number of keys on the first page of the current view, its largest:
 *   the UI arranges every page of a view for this many keys, so keys keep their places.
 */
class KeyboardSnapshot(
    val visibleText: String,
    val length: Int,
    val maxLength: Int,
    val kind: TextFieldKind,
    val keys: List<Key>,
    val page: Int,
    val pageCount: Int,
    val firstPageSize: Int,
    val language: KeyboardLanguage,
    val level: KeyboardLevel,
    val shift: ShiftState,
    val mark: Diacritic?,
    val openGroup: Key.Group?,
    val confirmingClear: Boolean,
    val confirmingCancel: Boolean,
) {
    val isFull: Boolean get() = length >= maxLength

    /** What [Key.Insert] with [char] types in this state, after Shift and Accent: its label. */
    fun typedChar(char: Char): Char = typedFor(char, shift, mark, language)

    override fun toString(): String =
        "KeyboardSnapshot(length=$length, keys=${keys.size}, page=$page/$pageCount, level=$level)"
}

/**
 * The gaze keyboard's state machine (ARCHITECTURE §10). Pure: the UI passes each selected key and
 * the number of cells it can show, and draws [snapshot].
 *
 * Level A is used when its whole layout fits on one page at the user's pitch; otherwise Level B.
 * For the typing measures (TP-UX-02) every selection of a selectable key is counted in
 * [selections], and every change of the text in [textChanges].
 *
 * @param suggestionSlots whether the app has word lists. The slots then appear at once, so the
 *   keys do not move when a list finishes loading; [predictorFor] returns null until it has.
 */
class KeyboardController(
    val kind: TextFieldKind,
    private val initialText: String,
    maxLength: Int,
    startLanguage: KeyboardLanguage,
    private val suggestionSlots: Boolean = true,
    private val predictorFor: (KeyboardLanguage) -> Predictor?,
) {
    private val buffer = TextBuffer(initialText, maxLength)
    private var view: View = View.Main
    private var page = 0
    private var cells = Int.MAX_VALUE
    private var suggestions: List<String> = emptyList()

    // True while Shift is on only because a sentence starts here.
    private var automaticShift = false

    var language: KeyboardLanguage = startLanguage
        private set
    var shift: ShiftState = ShiftState.OFF
        private set
    var mark: Diacritic? = null
        private set
    var selections: Int = 0
        private set
    var textChanges: Int = 0
        private set

    init {
        autoCapitalize()
        refreshSuggestions()
    }

    /** Whether the suggestion slots are shown: for text and search fields, when there are word lists. */
    val suggestionsOn: Boolean
        get() = suggestionSlots && KeyboardLayouts.suggestsWords(kind)

    val level: KeyboardLevel
        get() {
            val full = KeyboardLayouts.mainKeys(KeyboardLevel.FULL, language, kind, suggestionsOn)
            return if (full.size <= cells) KeyboardLevel.FULL else KeyboardLevel.GROUPED
        }

    /** Looks up the suggestions again, for example when a word list has finished loading. */
    fun refresh() {
        refreshSuggestions()
    }

    /** The number of cells one page can show, from AdaptiveGrid. */
    fun setCells(count: Int) {
        cells = maxOf(count, KeyboardLayouts.MIN_CELLS)
        page = page.coerceAtMost(pages().size - 1)
    }

    /** What selecting [Key.Insert] with [char] would type now, after Shift and Accent. */
    fun typedChar(char: Char): Char = typedFor(char, shift, mark, language)

    fun select(key: Key): KeyboardOutcome {
        if (!key.isSelectable) return KeyboardOutcome.Ignored
        selections++
        val before = buffer.text
        val outcome = apply(key)
        if (buffer.text != before) textChanges++
        return outcome
    }

    fun snapshot(): KeyboardSnapshot {
        val pages = pages()
        val current = page.coerceIn(0, pages.size - 1)
        val text = buffer.text
        return KeyboardSnapshot(
            visibleText = if (kind == TextFieldKind.PASSWORD) MASK.toString().repeat(text.length) else text,
            length = text.length,
            maxLength = buffer.maxLength,
            kind = kind,
            keys = pages[current],
            page = current,
            pageCount = pages.size,
            firstPageSize = pages[0].size,
            language = language,
            level = level,
            shift = shift,
            mark = mark,
            openGroup = (view as? View.Group)?.group,
            confirmingClear = view == View.ConfirmClear,
            confirmingCancel = view == View.ConfirmCancel,
        )
    }

    override fun toString(): String = "KeyboardController(kind=$kind, length=${buffer.length})"

    private fun apply(key: Key): KeyboardOutcome {
        when (key) {
            is Key.Insert -> {
                val typed = typedChar(key.char)
                if (buffer.append(typed)) {
                    mark = null
                    // A one-letter Shift waits for a letter: a digit or « does not use it up.
                    if (shift == ShiftState.ONCE && typed.isLetter()) {
                        shift = ShiftState.OFF
                        automaticShift = false
                    }
                }
                afterEdit()
            }
            is Key.Group -> show(View.Group(key))
            is Key.Suggestion -> {
                if (buffer.replaceCurrentWord(key.word)) {
                    buffer.append(' ')
                    mark = null
                }
                afterEdit()
            }
            is Key.EmptySuggestion -> Unit
            Key.Space -> {
                buffer.append(' ')
                mark = null
                afterEdit()
            }
            Key.Backspace -> {
                buffer.backspace()
                mark = null
                afterEdit()
            }
            Key.Done -> return KeyboardOutcome.Finished(buffer.finish())
            Key.Shift -> {
                shift = when (shift) {
                    ShiftState.OFF -> ShiftState.ONCE
                    ShiftState.ONCE -> ShiftState.LOCKED
                    ShiftState.LOCKED -> ShiftState.OFF
                }
                automaticShift = false
            }
            Key.Accent -> if (language == KeyboardLanguage.GREEK) {
                mark = mark.let { if (it == null) Diacritic.TONOS else it.next() }
            }
            Key.Language -> {
                language = when (language) {
                    KeyboardLanguage.ENGLISH -> KeyboardLanguage.GREEK
                    KeyboardLanguage.GREEK -> KeyboardLanguage.ENGLISH
                }
                mark = null
                afterEdit()
            }
            Key.Clear -> if (!buffer.isEmpty()) show(View.ConfirmClear)
            Key.ConfirmClear -> {
                buffer.clear()
                mark = null
                afterEdit()
            }
            Key.Cancel -> if (buffer.text == initialText) return KeyboardOutcome.Cancelled else show(View.ConfirmCancel)
            Key.Discard -> return KeyboardOutcome.Cancelled
            Key.More -> page = (page + 1) % pages().size
            Key.Close -> show(View.Main)
        }
        return KeyboardOutcome.Continue
    }

    private fun pages(): List<List<Key>> = KeyboardLayouts.paginate(viewKeys(), cells)

    // Close comes first in groups and questions: top left, where Back is, and on the first page.
    private fun viewKeys(): List<Key> = when (val current = view) {
        View.Main -> KeyboardLayouts.mainKeys(level, language, kind, suggestionsOn, suggestions)
        is View.Group -> listOf(Key.Close) + current.group.members
        View.ConfirmClear -> listOf(Key.Close, Key.ConfirmClear)
        View.ConfirmCancel -> listOf(Key.Close, Key.Discard)
    }

    private fun show(next: View) {
        view = next
        page = 0
    }

    private fun afterEdit() {
        autoCapitalize()
        refreshSuggestions()
        show(View.Main)
    }

    // Text fields start each sentence with a capital: Shift turns on for one letter, and off again
    // when the text no longer ends at a sentence start (after Backspace, for example).
    private fun autoCapitalize() {
        if (kind != TextFieldKind.TEXT) return
        val atStart = atSentenceStart()
        if (atStart && shift == ShiftState.OFF) {
            shift = ShiftState.ONCE
            automaticShift = true
        } else if (!atStart && automaticShift) {
            if (shift == ShiftState.ONCE) shift = ShiftState.OFF
            automaticShift = false
        }
    }

    private fun atSentenceStart(): Boolean {
        val text = buffer.text.trimEnd { it in OPENING_MARKS }
        if (text.isEmpty()) return true
        if (!text.last().isWhitespace()) return false
        val lastMark = text.trimEnd().lastOrNull() ?: return true
        val terminators = if (language == KeyboardLanguage.GREEK) ".!;" else ".!?"
        return lastMark in terminators
    }

    private fun refreshSuggestions() {
        val predictor = if (suggestionsOn) predictorFor(language) else null
        suggestions = predictor?.suggest(buffer.currentWord(), KeyboardLayouts.SUGGESTION_SLOTS) ?: emptyList()
    }

    private sealed interface View {
        data object Main : View
        data class Group(val group: Key.Group) : View
        data object ConfirmClear : View
        data object ConfirmCancel : View
    }

    private companion object {
        const val MASK = '•'
        const val OPENING_MARKS = "«(\"'"
    }
}

/** What [Key.Insert] with [char] types under [shift] and [mark] in [language]. */
internal fun typedFor(char: Char, shift: ShiftState, mark: Diacritic?, language: KeyboardLanguage): Char {
    val cased = if (shift != ShiftState.OFF && char.isLetter()) char.uppercaseChar() else char
    val pending = mark ?: return cased
    return if (language == KeyboardLanguage.GREEK) GreekRules.compose(pending, cased) ?: cased else cased
}
