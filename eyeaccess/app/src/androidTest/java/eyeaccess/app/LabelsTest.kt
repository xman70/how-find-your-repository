package eyeaccess.app

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import android.view.ContextThemeWrapper
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.app.gaze.RestReminderBanner
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.TargetScale
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.components.LocalLabelObserver
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.core.ui.theme.targetHeight
import eyeaccess.feature.calibration.QuickAnswersScreen
import eyeaccess.feature.keyboard.KeyboardScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import eyeaccess.core.ui.R as UiR
import eyeaccess.feature.calibration.R as CalibrationR
import eyeaccess.feature.keyboard.R as KeyboardR

/**
 * TEST_PLAN TP-INST-13: the labels of keys and quick answers are whole. Until Phase 8 a small phone
 * showed "Spac" above "e", which no accessibility check reports. The activity shows the real
 * keyboard, with every page, group and question open in turn, and the real Quick answers, in both
 * languages of the app, on a small phone upright and held sideways and on the whole screen, and with
 * the phone's largest type. Every layout of every label counts, also of the few words that stand in
 * the place of *Speak* when it cannot speak. Only a long suggested word may be shortened, in its
 * middle. Above the answers, all of the help can be read at once, and after an answer still the
 * sentence that Help calls no one. The title and the button of the rest reminder are whole too. The
 * words of the other screens have their own test ([WholeWordsTest]).
 */
@RunWith(AndroidJUnit4::class)
class LabelsTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val container: AppContainer
        get() = (ApplicationProvider.getApplicationContext<Context>() as EyeAccessApplication).container
    private lateinit var scenario: ActivityScenario<MainActivity>

    /** The activity with the texts of the language that is tested, and what it shows, for messages. */
    private lateinit var localized: Context

    @Volatile
    private var showing = ""

    /** Every label seen, with the smallest type it was given, in dp. */
    private val typeSizes = ConcurrentHashMap<String, Float>()
    private val shortened: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /** The suggested words among the labels. */
    private val suggested = mutableSetOf<String>()
    private val problems: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private val observer: (String, TextLayoutResult) -> Unit = { label, layout ->
        val size = with(layout.layoutInput.density) { layout.layoutInput.style.fontSize.toDp().value }
        typeSizes.merge(label, size, ::minOf)
        problemOf(label, layout)?.let { problems += "\"$label\" is $it ($showing)" }
    }

    @Before
    fun startTheActivity() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
    }

    @Test
    fun everyKeyShowsItsWholeLabel() {
        for (language in LANGUAGES) {
            for (typed in KeyboardLanguage.entries) {
                // An empty text starts with a capital, and capitals are wider. The tablet has a key for every letter.
                for (size in listOf(SMALL_SCREEN, SMALL_LANDSCAPE, TABLET)) {
                    showKeyboard(language, typed, size, text = "")
                    visitEveryKey()
                }
                for (size in listOf(SMALL_SCREEN, null, TABLET)) {
                    showKeyboard(language, typed, size, text = UNFINISHED_WORDS.getValue(typed))
                    visitSuggestionsAndQuestions()
                }
                showKeyboard(language, typed, size = null, text = "", pitchCm = LARGER_PITCH_CM)
                pages()
                showKeyboard(language, typed, size = null, text = "", fontScale = LARGEST_TYPE)
                pages()
                for (speech in listOf(FixedVoices.EVERY_LANGUAGE, FixedVoices.NO_LANGUAGE, FixedVoices.NO_ENGINE)) {
                    for ((size, fontScale) in listOf(SMALL_SCREEN to 1f, SMALL_SCREEN to LARGEST_TYPE, SMALL_LANDSCAPE to LARGEST_TYPE)) {
                        showKeyboard(language, typed, size, text = "", fontScale = fontScale, speech = speech)
                        await(hasText(wordsForSpeech(typed, speech)), "\"${wordsForSpeech(typed, speech)}\"")
                    }
                }
            }
        }
        assertWhole("keys", atLeast = MANY_LABELS)
    }

    @Test
    fun everyQuickAnswerShowsItsWholeLabel() {
        for (language in LANGUAGES) {
            for (size in listOf(SMALL_SCREEN, null, SMALL_LANDSCAPE)) {
                for ((fontScale, targets) in listOf(1f to TargetScale.LARGE, LARGEST_TYPE to TargetScale.LARGE, 1f to TargetScale.EXTRA_LARGE)) {
                    // Without a voice the help is longest. On the smallest phone it is then whole with *Large* targets.
                    val speech = if (targets == TargetScale.LARGE) FixedVoices.NO_LANGUAGE else null
                    show("Quick answers with $targets targets, speech: $speech", language, size, fontScale, targets) {
                        QuickAnswersScreen(
                            frames = remember { MutableStateFlow(null) },
                            reducedMotion = true,
                            speech = speech,
                            onRecalibrate = {},
                            onBack = {},
                        )
                    }
                    val answer = text(CalibrationR.string.quick_recalibrate)
                    await(hasText(answer) and hasClickAction(), "The answer \"$answer\"")
                    val note = text(CalibrationR.string.quick_help_note)
                    val typed = if (language == "el") KeyboardLanguage.GREEK else KeyboardLanguage.ENGLISH
                    val silent = speech?.let { "${wordsForSpeech(typed, it)}." }
                    checkBeginning(listOfNotNull(note, silent, text(CalibrationR.string.quick_help_still)).joinToString(" "))

                    val yes = text(CalibrationR.string.quick_yes)
                    compose.onNode(hasText(yes) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
                    val shown = hasText(yes) and !hasClickAction()
                    await(shown, "The chosen answer")
                    checkBeginning(note)
                    val helpEnd = compose.onNode(hasText(note, substring = true)).fetchSemanticsNode().boundsInRoot.bottom
                    val answerTop = compose.onNode(shown).fetchSemanticsNode().boundsInRoot.top
                    if (helpEnd > answerTop + 1f) problems += "The help ends at $helpEnd, below the top of the chosen answer at $answerTop ($showing)"
                }
            }
        }
        assertWhole("answers", atLeast = LANGUAGES.size * ANSWERS)
    }

    @Test
    fun theRestReminderShowsItsTitleAndItsWholeButton() {
        var target = 0f
        for (language in LANGUAGES) for (size in listOf(SMALL_SCREEN, null, SMALL_LANDSCAPE)) {
            for ((fontScale, targets) in listOf(1f to TargetScale.LARGE, LARGEST_TYPE to TargetScale.LARGE, LARGEST_TYPE to TargetScale.EXTRA_LARGE)) {
                show("The rest reminder with $targets targets", language, size, fontScale, targets) {
                    val height = with(LocalDensity.current) { targetHeight().toPx() }
                    SideEffect { target = height }
                    Box(Modifier.fillMaxSize()) { RestReminderBanner(onDismiss = {}) }
                }
                val title = text(R.string.rest_reminder_title)
                // The smallest phone held sideways has no room for the last word of the title in the largest type.
                checkBeginning(if (size == SMALL_LANDSCAPE && fontScale == LARGEST_TYPE) title.substringBeforeLast(' ') else title)
                val ok = compose.onNode(hasText(text(R.string.rest_reminder_ok)) and hasClickAction()).fetchSemanticsNode()
                if (ok.boundsInRoot.height < target - 1f) problems += "OK is ${ok.boundsInRoot.height} high, not $target ($showing)"
            }
        }
        assertTrue("The rest reminder is not whole:\n" + problems.sorted().joinToString("\n"), problems.isEmpty())
    }

    /** Of a text that begins with [beginning], and may have to scroll, at least that much can be read at once. */
    private fun checkBeginning(beginning: String) {
        val matcher = hasText(beginning, substring = true)
        await(matcher, "\"$beginning\"")
        val node = compose.onNode(matcher).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.runOnIdle { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
        val layout = layouts.single()
        val end = node.positionInRoot.y + layout.getLineBottom(layout.getLineForOffset(beginning.lastIndex))
        if (end > node.boundsInRoot.bottom + 1f) {
            problems += "\"$beginning\" ends at $end, and only what is above ${node.boundsInRoot.bottom} can be seen ($showing)"
        }
    }

    private fun assertWhole(what: String, atLeast: Int) {
        val smallest = typeSizes.filterKeys { it !in shortened }.minByOrNull { it.value }
        Log.i(
            TAG,
            "TP-INST-13 labels: ${typeSizes.size} $what, the smallest type %.1f dp for \"%s\"; shortened: %s"
                .format(Locale.ROOT, smallest?.value, smallest?.key, shortened.sorted().joinToString().ifEmpty { "none" }),
        )
        assertTrue("Only ${typeSizes.size} labels were seen: ${typeSizes.keys}", typeSizes.size >= atLeast)
        assertTrue("Shortened, but not a suggested word: ${shortened - suggested}", suggested.containsAll(shortened))
        assertTrue("Labels that are not whole:\n" + problems.sorted().joinToString("\n"), problems.isEmpty())
    }

    /** What is wrong with a label, or null: a word goes on in the next line, or a part of the label is not shown. */
    private fun problemOf(label: String, layout: TextLayoutResult): String? {
        val lines = 0 until layout.lineCount
        return when {
            lines.any { layout.isLineEllipsized(it) } -> {
                shortened += label
                null
            }
            layout.hasVisualOverflow -> "cut"
            lines.any { it < layout.lineCount - 1 && !label[layout.getLineEnd(it) - 1].isWhitespace() } -> "broken inside a word"
            else -> null
        }
    }

    /** The label of *Speak* or what stands in its place. */
    private fun wordsForSpeech(typed: KeyboardLanguage, speech: FixedVoices): String = when (speech) {
        FixedVoices.EVERY_LANGUAGE -> text(UiR.string.core_ui_speak)
        FixedVoices.NO_ENGINE -> text(UiR.string.core_ui_speech_no_engine_brief)
        else -> {
            val greek = typed == KeyboardLanguage.GREEK
            text(UiR.string.core_ui_speech_no_voice_brief, text(if (greek) UiR.string.core_ui_speech_language_el else UiR.string.core_ui_speech_language_en))
        }
    }

    // Showing one screen

    private fun showKeyboard(
        language: String, typed: KeyboardLanguage, size: DpSize?, text: String, pitchCm: Double? = null, fontScale: Float = 1f,
        speech: SpeechOutput? = null,
    ) {
        show("the $typed keyboard for \"$text\" with ${pitchCm ?: "the smallest"} cm per key, speech: $speech", language, size, fontScale) {
            KeyboardScreen(
                request = remember { TextEntryRequest(label = "Label test", initialText = text, kind = TextFieldKind.TEXT, language = typed) },
                wordLists = container.wordLists,
                screen = null,
                pitchCm = pitchCm,
                onResult = {},
                speech = speech,
            )
        }
        await(isKey(), "The keys")
    }

    /** Shows [content] alone, in [language], with [size] or on the whole screen. */
    private fun show(
        what: String, language: String, size: DpSize?, fontScale: Float, targets: TargetScale = TargetScale.LARGE, content: @Composable () -> Unit,
    ) {
        showing = "$what in \"$language\" on ${size ?: "the whole screen"}, type x $fontScale"
        val name = showing
        scenario.onActivity { activity ->
            // Around the activity itself, because the keyboard looks for the activity's window.
            val texts = ContextThemeWrapper(activity, 0)
            texts.applyOverrideConfiguration(Configuration().apply { setLocale(Locale.forLanguageTag(language)) })
            localized = texts
            activity.setContent {
                CompositionLocalProvider(
                    LocalContext provides texts,
                    LocalConfiguration provides texts.resources.configuration,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    LocalLabelObserver provides observer,
                ) {
                    EyeAccessTheme(targetScale = targets) {
                        // The window's insets are applied here, so the screen itself adds none.
                        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                            Box(modifier = if (size == null) Modifier.fillMaxSize() else Modifier.requiredSize(size)) {
                                key(name) { content() }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun text(@StringRes id: Int, vararg arguments: Any): String = localized.getString(id, *arguments)

    // Going through the keyboard

    /** Every page of the main view, and every page of each of its groups. */
    private fun visitEveryKey() {
        pages().forEachIndexed { page, keys ->
            for (group in keys.filter(::opensAGroup)) {
                turnTo(page)
                press(group)
                pages()
                turnTo(0) // Close is the group's first key.
                press(text(KeyboardR.string.keyboard_key_close))
            }
        }
    }

    /** The view with suggested words, the names of Shift and Accent in each state, and the two questions. */
    private fun visitSuggestionsAndQuestions() {
        await(isKeyStarting(text(KeyboardR.string.keyboard_key_suggestion_description, "")), "A suggested word")
        val keys = pages()
        for (name in listOf(KeyboardR.string.keyboard_key_shift, KeyboardR.string.keyboard_key_accent)) {
            val beginning = text(name) + ":"
            val page = keys.indexOfFirst { descriptions -> descriptions.any { it.startsWith(beginning) } }
            if (page < 0) continue // Only the Greek keyboard with a key for every letter has an accent key.
            turnTo(page)
            repeat(STATES) { press(descriptions().first { it.startsWith(beginning) }) }
        }
        val clear = text(KeyboardR.string.keyboard_key_clear_description)
        turnTo(keys.indexOfFirst { clear in it })
        press(clear)
        pages()
        press(text(KeyboardR.string.keyboard_key_keep_text))
        // The question about Cancel comes only after a change.
        val delete = text(KeyboardR.string.keyboard_key_backspace_description)
        turnTo(keys.indexOfFirst { delete in it })
        press(delete)
        pages()
        val cancel = hasText(text(KeyboardR.string.keyboard_cancel)) and hasClickAction()
        compose.onNode(cancel).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        pages()
        press(text(KeyboardR.string.keyboard_key_keep_typing))
    }

    /** The descriptions of the keys on each page of the open view. */
    private fun pages(): List<List<String>> = List(numbersOfMore()?.last() ?: 1) { page ->
        turnTo(page)
        descriptions()
    }

    /** Turns the pages of the open view until page [index], counted from 0, is shown. */
    private fun turnTo(index: Int) {
        val (_, count) = numbersOfMore() ?: return assertTrue("There is no page $index ($showing)", index == 0)
        repeat(count) {
            if (numbersOfMore()?.first() == index + 1) return
            press(descriptions().first(::isMore))
        }
        assertTrue("Page $index of $count was not reached ($showing)", numbersOfMore()?.first() == index + 1)
    }

    /** The page that is shown, counted from 1, and the number of pages, as the More key says them; null without a More key. */
    private fun numbersOfMore(): List<Int>? =
        descriptions().firstOrNull(::isMore)?.let { more -> NUMBER.findAll(more).map { it.value.toInt() }.toList() }

    private fun isMore(description: String): Boolean = description.startsWith(text(KeyboardR.string.keyboard_key_more, 0, 0).substringBefore("0"))

    private fun opensAGroup(description: String): Boolean =
        description.startsWith(text(KeyboardR.string.keyboard_key_letters_description, "")) ||
            description == text(KeyboardR.string.keyboard_key_digits) || description == text(KeyboardR.string.keyboard_key_symbols)

    private fun press(description: String) {
        val key = isKey() and hasContentDescription(description)
        await(key, "The key \"$description\"")
        compose.onNode(key).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** What accessibility services read for each key that is shown. Suggested words are noted. */
    private fun descriptions(): List<String> {
        val beforeAWord = text(KeyboardR.string.keyboard_key_suggestion_description, "")
        val found = compose.onAllNodes(isKey()).fetchSemanticsNodes().map(::descriptionOf)
        suggested += found.filter { it.startsWith(beforeAWord) }.map { it.removePrefix(beforeAWord) }
        return found
    }

    /** A key: the only nodes with a click action and a content description on this screen. */
    private fun isKey(): SemanticsMatcher = hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

    private fun isKeyStarting(beginning: String): SemanticsMatcher =
        isKey() and SemanticsMatcher("a description starting with \"$beginning\"") { descriptionOf(it).startsWith(beginning) }

    private fun descriptionOf(node: SemanticsNode): String =
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")

    private fun await(matcher: SemanticsMatcher, what: String) {
        ScreenDriver(compose, localized).awaitNode(matcher, "$what ($showing)")
    }

    private companion object {
        const val TAG = "EyeAccessTest"
        val LANGUAGES = listOf("en", "el")

        /** What a phone of 320 x 570 dp leaves between its bars: less than any phone in the test matrix. */
        val SMALL_SCREEN = DpSize(320.dp, 500.dp)
        val SMALL_LANDSCAPE = DpSize(520.dp, 296.dp)

        /** Larger than the emulator's display; the keys are laid out all the same. */
        val TABLET = DpSize(800.dp, 1_000.dp)
        const val LARGER_PITCH_CM = 1.7

        /** The largest type size in Android's settings (Android 14 and later). */
        const val LARGEST_TYPE = 2f

        /** Beginnings that the word lists continue with long words. */
        val UNFINISHED_WORDS = mapOf(KeyboardLanguage.ENGLISH to "internati", KeyboardLanguage.GREEK to "αντιμετωπ")

        /** Off, on for the next letter, locked; an accent has as many marks. */
        const val STATES = 3
        const val MANY_LABELS = 100
        const val ANSWERS = 4
        val NUMBER = Regex("\\d+")
    }
}
