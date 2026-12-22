package eyeaccess.core.engine.keyboard

import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.KeyboardLanguage.ENGLISH
import eyeaccess.core.model.KeyboardLanguage.GREEK
import eyeaccess.core.model.TextFieldKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyboard state machine, including TP-UNIT-07 (layouts and reach). */
class KeyboardControllerTest {

    private val englishWords = Predictor(
        ENGLISH,
        listOf(LexiconEntry("the", 100), LexiconEntry("they", 70), LexiconEntry("there", 60), LexiconEntry("hello", 40)),
    )
    private val greekWords = Predictor(GREEK, listOf(LexiconEntry("καλά", 100), LexiconEntry("καλός", 80)))

    private fun keyboard(
        kind: TextFieldKind = TextFieldKind.SEARCH,
        language: KeyboardLanguage = ENGLISH,
        initial: String = "",
        maxLength: Int = 100,
        words: Boolean = false,
    ) = KeyboardController(kind, initial, maxLength, language, suggestionSlots = words) {
        if (!words) null else if (it == ENGLISH) englishWords else greekWords
    }

    private fun KeyboardController.type(text: String) = text.forEach { select(Key.Insert(it)) }

    private fun KeyboardController.text() = snapshot().visibleText

    // ---- Layouts (TP-UNIT-07) ----

    @Test
    fun layoutsHoldEveryLetter() {
        assertEquals(('a'..'z').toList(), KeyboardLayouts.letters(ENGLISH))
        assertEquals("αβγδεζηθικλμνξοπρστυφχψω".toList(), KeyboardLayouts.letters(GREEK))
        assertEquals(('a'..'z').toList(), KeyboardLayouts.letterGroups(ENGLISH).flatten())
        val greekGroups = KeyboardLayouts.letterGroups(GREEK).flatten()
        assertEquals("αβγδεζηθικλμνξοπρστυφχψω".toList(), greekGroups.filter { it in "αβγδεζηθικλμνξοπρστυφχψω" })
        // Level B lists every marked vowel in its group, right after the vowel.
        assertEquals("αάβγ", KeyboardLayouts.letterGroups(GREEK)[0].joinToString(""))
        assertEquals("ηήθιίϊΐ", KeyboardLayouts.letterGroups(GREEK)[2].joinToString(""))
        assertEquals("τυύϋΰφ", KeyboardLayouts.letterGroups(GREEK)[6].joinToString(""))
        assertEquals("άέήίόύώϊϋΐΰ".toSet(), greekGroups.filter { it !in "αβγδεζηθικλμνξοπρστυφχψω" }.toSet())
        assertEquals(8, KeyboardLayouts.letterGroups(ENGLISH).size)
        assertTrue(KeyboardLayouts.letterGroups(ENGLISH).all { it.size in 3..4 })
    }

    @Test
    fun groupedRowsShowTheWholeMainViewOnOnePage() {
        for (columns in 1..10) {
            val rows = KeyboardLayouts.groupedRows(columns)
            for (language in KeyboardLanguage.entries) {
                for (kind in TextFieldKind.entries) {
                    val keys = KeyboardLayouts.mainKeys(KeyboardLevel.GROUPED, language, kind, withSuggestions = KeyboardLayouts.suggestsWords(kind))
                    assertEquals("$columns columns, $language, $kind", 1, KeyboardLayouts.paginate(keys, rows * columns).size)
                }
            }
            // One row less would not hold the view with suggestions, the largest.
            val largest = KeyboardLayouts.mainKeys(KeyboardLevel.GROUPED, ENGLISH, TextFieldKind.TEXT, withSuggestions = true)
            assertTrue("$columns columns", largest.size > (rows - 1) * columns)
        }
        // A phone about 7 cm wide has 5 columns at the smallest pitch, 1.2 cm.
        assertEquals(4, KeyboardLayouts.groupedRows(5))
    }

    @Test
    fun mainKeyCountsForEachLevel() {
        fun count(level: KeyboardLevel, language: KeyboardLanguage, kind: TextFieldKind) =
            KeyboardLayouts.mainKeys(level, language, kind, KeyboardLayouts.suggestsWords(kind)).size
        assertEquals(37, count(KeyboardLevel.FULL, ENGLISH, TextFieldKind.TEXT))
        assertEquals(36, count(KeyboardLevel.FULL, GREEK, TextFieldKind.TEXT))
        assertEquals(19, count(KeyboardLevel.GROUPED, ENGLISH, TextFieldKind.TEXT))
        assertEquals(19, count(KeyboardLevel.GROUPED, GREEK, TextFieldKind.TEXT))
        assertEquals(34, count(KeyboardLevel.FULL, ENGLISH, TextFieldKind.URL))
        assertEquals(16, count(KeyboardLevel.GROUPED, ENGLISH, TextFieldKind.PASSWORD))
        // The Accent dead key is a Level A key; Level B lists the marked letters instead.
        assertTrue(Key.Accent in KeyboardLayouts.mainKeys(KeyboardLevel.FULL, GREEK, TextFieldKind.TEXT, true))
        assertFalse(Key.Accent in KeyboardLayouts.mainKeys(KeyboardLevel.GROUPED, GREEK, TextFieldKind.TEXT, true))
        assertFalse(Key.Accent in KeyboardLayouts.mainKeys(KeyboardLevel.FULL, ENGLISH, TextFieldKind.TEXT, true))
    }

    @Test
    fun levelAIsUsedOnlyWhenItFitsOnOnePage() {
        val english = keyboard(TextFieldKind.TEXT, words = true)
        english.setCells(37)
        assertEquals(KeyboardLevel.FULL, english.level)
        english.setCells(36)
        assertEquals(KeyboardLevel.GROUPED, english.level)
        val greek = keyboard(TextFieldKind.TEXT, GREEK, words = true)
        greek.setCells(36)
        assertEquals(KeyboardLevel.FULL, greek.level)
        greek.setCells(35)
        assertEquals(KeyboardLevel.GROUPED, greek.level)
        // Without a word list there are no suggestion slots.
        val noWords = keyboard(TextFieldKind.TEXT)
        noWords.setCells(34)
        assertEquals(KeyboardLevel.FULL, noWords.level)
    }

    @Test
    fun pagesEndWithMoreWhichWrapsAround() {
        val k = keyboard(TextFieldKind.TEXT, words = true)
        k.setCells(12)
        val first = k.snapshot()
        assertEquals(KeyboardLevel.GROUPED, first.level)
        assertEquals(2, first.pageCount)
        assertEquals(12, first.keys.size)
        assertEquals(Key.More, first.keys.last())
        k.select(Key.More)
        assertEquals(1, k.snapshot().page)
        assertEquals(Key.More, k.snapshot().keys.last())
        k.select(Key.More)
        assertEquals(0, k.snapshot().page)
        // Every key appears on exactly one page.
        val all = KeyboardLayouts.paginate(KeyboardLayouts.mainKeys(KeyboardLevel.GROUPED, ENGLISH, TextFieldKind.TEXT, true), 12)
        assertEquals(19, all.flatten().filter { it != Key.More }.size)
    }

    @Test
    fun withEnoughCellsThereIsOnePageWithoutMore() {
        val k = keyboard(words = true)
        k.setCells(40)
        assertEquals(1, k.snapshot().pageCount)
        assertFalse(Key.More in k.snapshot().keys)
        assertEquals(listOf(listOf<Key>(Key.Space)), KeyboardLayouts.paginate(listOf(Key.Space), 1))
    }

    @Test
    fun aSmallerGridKeepsThePageInRange() {
        val k = keyboard(words = true)
        k.setCells(8)
        k.select(Key.More)
        k.select(Key.More)
        assertEquals(2, k.snapshot().page)
        k.setCells(30)
        assertEquals(0, k.snapshot().page)
        assertEquals(1, k.snapshot().pageCount)
    }

    /**
     * The fewest selections that type [char] from the main view's first page, found by following
     * the keyboard's own pages and groups (no Accent). Null when it cannot be reached that way.
     */
    private fun selectionsToType(k: KeyboardController, char: Char): Int? {
        var cost = 0
        repeat(k.snapshot().pageCount) {
            val keys = k.snapshot().keys
            if (Key.Insert(char) in keys) return cost + 1
            val group = keys.filterIsInstance<Key.Group>().firstOrNull { Key.Insert(char) in it.members }
            if (group != null) {
                k.select(group)
                var inGroup = cost + 1
                repeat(k.snapshot().pageCount) {
                    if (Key.Insert(char) in k.snapshot().keys) return inGroup + 1
                    k.select(Key.More)
                    inGroup++
                }
                return null
            }
            k.select(Key.More)
            cost++
        }
        return null
    }

    private fun worstReach(language: KeyboardLanguage, cells: Int, kind: TextFieldKind = TextFieldKind.SEARCH): Int {
        val letters = KeyboardLayouts.letterGroups(language).flatten()
        return letters.maxOf { char ->
            val k = keyboard(kind, language, words = true)
            k.setCells(cells)
            selectionsToType(k, char) ?: Int.MAX_VALUE
        }
    }

    @Test
    fun levelBReachesEveryLetterInTwoSelectionsFromTwelveCells() {
        for (language in KeyboardLanguage.entries) {
            for (cells in 12..35) {
                assertTrue("$language at $cells cells", worstReach(language, cells) <= 2)
            }
        }
    }

    @Test
    fun levelAReachesEveryUnmarkedLetterInOneSelection() {
        assertEquals(1, keyboard(language = ENGLISH, words = true).apply { setCells(37) }.let { k ->
            ('a'..'z').maxOf { selectionsToType(k, it) ?: Int.MAX_VALUE }
        })
        val greek = keyboard(language = GREEK, words = true).apply { setCells(36) }
        assertEquals(1, "αβγδεζηθικλμνξοπρστυφχψω".maxOf { selectionsToType(greek, it) ?: Int.MAX_VALUE })
    }

    @Test
    fun smallGridsNeedMoreFirst() {
        // A 2×4 grid (the G3 fallback on phones): the later groups are behind More.
        assertEquals(3, worstReach(ENGLISH, 8))
        assertEquals(3, worstReach(GREEK, 8))
        // Without suggestions all eight groups fit before More from nine cells.
        assertEquals(2, worstReach(ENGLISH, 9, TextFieldKind.URL))
    }

    // ---- Groups, Shift and Accent ----

    @Test
    fun aGroupOpensWithCloseFirstAndReturnsAfterALetter() {
        val k = keyboard()
        k.setCells(20)
        val abc = k.snapshot().keys.filterIsInstance<Key.Group>().first()
        k.select(abc)
        assertEquals(abc, k.snapshot().openGroup)
        assertEquals(listOf(Key.Close, Key.Insert('a'), Key.Insert('b'), Key.Insert('c')), k.snapshot().keys)
        k.select(Key.Insert('b'))
        assertEquals("b", k.text())
        assertNull(k.snapshot().openGroup)
        k.select(abc)
        k.select(Key.Close)
        assertNull(k.snapshot().openGroup)
        assertEquals("b", k.text())
    }

    @Test
    fun shiftCyclesOffOnceLocked() {
        val k = keyboard()
        assertEquals(ShiftState.OFF, k.shift)
        k.select(Key.Shift)
        assertEquals(ShiftState.ONCE, k.shift)
        k.type("ab")
        assertEquals("Ab", k.text())
        k.select(Key.Shift)
        k.select(Key.Shift)
        assertEquals(ShiftState.LOCKED, k.shift)
        k.type("cd")
        assertEquals("AbCD", k.text())
        k.select(Key.Shift)
        assertEquals(ShiftState.OFF, k.shift)
        k.type("e")
        assertEquals("AbCDe", k.text())
    }

    @Test
    fun aOneLetterShiftWaitsForALetter() {
        val k = keyboard()
        k.select(Key.Shift)
        k.type("«1")
        assertEquals(ShiftState.ONCE, k.shift)
        k.type("x")
        assertEquals("«1X", k.text())
    }

    @Test
    fun accentMarksTheNextVowel() {
        val k = keyboard(language = GREEK)
        k.select(Key.Accent)
        assertEquals(Diacritic.TONOS, k.mark)
        assertEquals('ά', k.typedChar('α'))
        k.type("α")
        assertNull(k.mark)
        k.select(Key.Accent)
        k.select(Key.Accent)
        assertEquals(Diacritic.DIALYTIKA, k.mark)
        k.type("ι")
        k.select(Key.Accent)
        k.select(Key.Accent)
        k.select(Key.Accent)
        assertEquals(Diacritic.DIALYTIKA_TONOS, k.mark)
        k.type("υ")
        assertEquals("άϊΰ", k.text())
        // A fourth Accent takes the mark off.
        repeat(4) { k.select(Key.Accent) }
        assertNull(k.mark)
    }

    @Test
    fun aMarkOnAConsonantIsDropped() {
        val k = keyboard(language = GREEK)
        k.select(Key.Accent)
        k.type("κα")
        assertEquals("κα", k.text())
        assertNull(k.mark)
    }

    @Test
    fun shiftAndAccentTogetherGiveAMarkedCapital() {
        val k = keyboard(language = GREEK)
        k.select(Key.Shift)
        k.select(Key.Accent)
        k.type("ανα")
        assertEquals("Άνα", k.text())
    }

    @Test
    fun accentDoesNothingInEnglish() {
        val k = keyboard()
        k.select(Key.Accent)
        assertNull(k.mark)
        k.type("a")
        assertEquals("a", k.text())
    }

    @Test
    fun spaceAndBackspaceClearAPendingMark() {
        val k = keyboard(language = GREEK)
        k.select(Key.Accent)
        k.select(Key.Space)
        assertNull(k.mark)
        k.select(Key.Accent)
        k.select(Key.Backspace)
        assertNull(k.mark)
    }

    // ---- Language, Clear, Cancel and Done ----

    @Test
    fun languageSwitchesLettersAndClearsTheMark() {
        val k = keyboard(language = GREEK)
        k.setCells(40)
        k.select(Key.Accent)
        k.select(Key.Language)
        assertEquals(ENGLISH, k.language)
        assertNull(k.mark)
        assertTrue(Key.Insert('a') in k.snapshot().keys)
        k.select(Key.Language)
        assertEquals(GREEK, k.language)
        assertTrue(Key.Insert('α') in k.snapshot().keys)
    }

    @Test
    fun clearAsksFirst() {
        val k = keyboard(initial = "keep")
        k.select(Key.Clear)
        assertTrue(k.snapshot().confirmingClear)
        assertEquals(listOf(Key.Close, Key.ConfirmClear), k.snapshot().keys)
        k.select(Key.Close)
        assertFalse(k.snapshot().confirmingClear)
        assertEquals("keep", k.text())
        k.select(Key.Clear)
        k.select(Key.ConfirmClear)
        assertEquals("", k.text())
        assertFalse(k.snapshot().confirmingClear)
        // With nothing to clear there is no question.
        k.select(Key.Clear)
        assertFalse(k.snapshot().confirmingClear)
    }

    @Test
    fun cancelLeavesAtOnceWhenNothingChanged() {
        assertEquals(KeyboardOutcome.Cancelled, keyboard(initial = "same").select(Key.Cancel))
        val k = keyboard(initial = "same")
        k.type("x")
        k.select(Key.Backspace)
        assertEquals(KeyboardOutcome.Cancelled, k.select(Key.Cancel))
    }

    @Test
    fun cancelAsksBeforeDiscardingChanges() {
        val k = keyboard(initial = "old")
        k.type("er")
        assertEquals(KeyboardOutcome.Continue, k.select(Key.Cancel))
        assertTrue(k.snapshot().confirmingCancel)
        assertEquals(listOf(Key.Close, Key.Discard), k.snapshot().keys)
        k.select(Key.Close)
        assertFalse(k.snapshot().confirmingCancel)
        assertEquals("older", k.text())
        k.select(Key.Cancel)
        assertEquals(KeyboardOutcome.Cancelled, k.select(Key.Discard))
    }

    @Test
    fun doneReturnsTheFinishedText() {
        val k = keyboard(language = GREEK)
        k.type("πόσοσ")
        val outcome = k.select(Key.Done)
        assertTrue(outcome is KeyboardOutcome.Finished)
        assertEquals("πόσος", (outcome as KeyboardOutcome.Finished).text)
    }

    @Test
    fun spaceAfterAGreekWordWritesTheFinalSigma() {
        val k = keyboard(language = GREEK)
        k.type("πόσοσ")
        k.select(Key.Space)
        assertEquals("πόσος ", k.text())
    }

    @Test
    fun theMaximumLengthIsKept() {
        val k = keyboard(maxLength = 3)
        k.type("abcd")
        assertEquals("abc", k.text())
        assertTrue(k.snapshot().isFull)
        assertEquals(KeyboardOutcome.Continue, k.select(Key.Space))
        assertEquals("abc", k.text())
    }

    // ---- Suggestions ----

    @Test
    fun suggestionSlotsStayInPlace() {
        val k = keyboard(words = true)
        k.setCells(40)
        val empty = k.snapshot().keys.take(3)
        assertEquals(listOf(Key.EmptySuggestion(0), Key.EmptySuggestion(1), Key.EmptySuggestion(2)), empty)
        k.type("th")
        assertEquals(
            listOf(Key.Suggestion(0, "the"), Key.Suggestion(1, "they"), Key.Suggestion(2, "there")),
            k.snapshot().keys.take(3),
        )
        k.type("e")
        assertEquals(listOf(Key.Suggestion(0, "they"), Key.Suggestion(1, "there"), Key.EmptySuggestion(2)), k.snapshot().keys.take(3))
    }

    @Test
    fun slotsWaitForAWordListThatIsStillLoading() {
        var loaded: Predictor? = null
        val k = KeyboardController(TextFieldKind.TEXT, "", 100, ENGLISH) { loaded }
        k.setCells(40)
        k.type("th")
        val before = k.snapshot().keys
        assertEquals(listOf(Key.EmptySuggestion(0), Key.EmptySuggestion(1), Key.EmptySuggestion(2)), before.take(3))
        loaded = englishWords
        k.refresh()
        val after = k.snapshot().keys
        assertEquals(Key.Suggestion(0, "The"), after.first())
        // Only the slots changed: the other keys kept their places.
        assertEquals(before.drop(3), after.drop(3))
    }

    @Test
    fun aSuggestionReplacesTheWordAndAddsASpace() {
        val k = keyboard(words = true)
        k.type("he")
        k.select(Key.Suggestion(0, "hello"))
        assertEquals("hello ", k.text())
        assertEquals(Key.EmptySuggestion(0), k.snapshot().keys.first())
    }

    @Test
    fun anEmptySlotCannotBeSelected() {
        val k = keyboard(words = true)
        assertEquals(KeyboardOutcome.Ignored, k.select(Key.EmptySuggestion(1)))
        assertEquals(0, k.selections)
        assertFalse(Key.EmptySuggestion(1).isSelectable)
    }

    @Test
    fun greekSuggestionsAddTheMissingTonos() {
        val k = keyboard(language = GREEK, words = true)
        k.type("καλα")
        assertEquals(Key.Suggestion(0, "καλά"), k.snapshot().keys.first())
        k.select(k.snapshot().keys.first())
        assertEquals("καλά ", k.text())
    }

    // ---- Field kinds ----

    @Test
    fun passwordsAreMaskedAndGetNoSuggestions() {
        val k = keyboard(TextFieldKind.PASSWORD, words = true)
        k.setCells(40)
        k.type("th")
        val snapshot = k.snapshot()
        assertEquals("••", snapshot.visibleText)
        assertEquals(2, snapshot.length)
        assertFalse(k.suggestionsOn)
        assertTrue(snapshot.keys.none { it is Key.Suggestion || it is Key.EmptySuggestion })
        assertEquals("th", (k.select(Key.Done) as KeyboardOutcome.Finished).text)
    }

    @Test
    fun webAddressesGetAddressSymbolsAndNoCapitals() {
        val k = keyboard(TextFieldKind.URL, words = true)
        k.setCells(40)
        assertFalse(k.suggestionsOn)
        val symbols = k.snapshot().keys.filterIsInstance<Key.Group>().single { it.kind == GroupKind.SYMBOLS }
        assertTrue(symbols.members.containsAll(listOf(Key.Insert('/'), Key.Insert(':'), Key.Insert('.'))))
        k.type("w")
        assertEquals("w", k.text())
    }

    @Test
    fun greekTextOffersTheGreekQuestionMarkAndGuillemets() {
        val symbols = KeyboardLayouts.symbols(TextFieldKind.TEXT, GREEK)
        assertTrue(symbols.containsAll(listOf(';', '«', '»')))
        assertFalse('?' in symbols)
    }

    // ---- Automatic capitals ----

    @Test
    fun textFieldsCapitaliseEachSentence() {
        val k = keyboard(TextFieldKind.TEXT)
        assertEquals(ShiftState.ONCE, k.shift)
        k.type("hi. ok? yes! no")
        assertEquals("Hi. Ok? Yes! No", k.text())
        assertEquals(ShiftState.OFF, k.shift)
    }

    @Test
    fun greekSentencesEndWithTheGreekQuestionMark() {
        val k = keyboard(TextFieldKind.TEXT, GREEK)
        k.type("τι; ναι")
        assertEquals("Τι; Ναι", k.text())
    }

    @Test
    fun anAutomaticCapitalIsWithdrawnWhenTheSentenceStartGoesAway() {
        val k = keyboard(TextFieldKind.TEXT)
        k.type("ok. ")
        assertEquals(ShiftState.ONCE, k.shift)
        k.select(Key.Backspace)
        assertEquals(ShiftState.OFF, k.shift)
        k.type(" x")
        assertEquals("Ok. X", k.text())
    }

    @Test
    fun aDigitAtTheStartIsNotFollowedByACapital() {
        val k = keyboard(TextFieldKind.TEXT)
        k.type("5 apples")
        assertEquals("5 apples", k.text())
    }

    @Test
    fun anOpeningQuoteKeepsTheCapitalForTheFirstLetter() {
        val k = keyboard(TextFieldKind.TEXT, GREEK)
        k.type("«ναι")
        assertEquals("«Ναι", k.text())
    }

    @Test
    fun searchFieldsHaveNoAutomaticCapitals() {
        val k = keyboard(TextFieldKind.SEARCH)
        assertEquals(ShiftState.OFF, k.shift)
        k.type("hi. ok")
        assertEquals("hi. ok", k.text())
    }

    // ---- Counting and privacy ----

    @Test
    fun selectionsAndTextChangesAreCounted() {
        val k = keyboard()
        k.type("ab")
        k.select(Key.Shift)
        k.select(Key.Backspace)
        k.select(Key.Backspace)
        k.select(Key.Backspace) // nothing left to delete
        assertEquals(6, k.selections)
        assertEquals(4, k.textChanges)
    }

    @Test
    fun noTextAppearsInDescriptions() {
        val k = keyboard(TextFieldKind.PASSWORD)
        k.type("hunter")
        assertFalse(k.toString().contains("hunter"))
        assertFalse(k.snapshot().toString().contains("hunter"))
        val done = k.select(Key.Done)
        assertFalse(done.toString().contains("hunter"))
        assertFalse(Key.Suggestion(0, "hunter").toString().contains("hunter"))
    }
}
