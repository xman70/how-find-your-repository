package eyeaccess.app

import android.content.Context
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.model.AppSettings
import eyeaccess.feature.keyboard.PracticeField
import eyeaccess.feature.keyboard.TypingPhrases
import eyeaccess.core.model.KeyboardLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import eyeaccess.core.ui.R as CoreUiR
import eyeaccess.feature.keyboard.R as KeyboardR

/**
 * The gaze keyboard on an emulator (Phase 4, TEST_PLAN §3.4), operated by touch through the keys'
 * accessibility labels, as a switch or screen-reader user would reach them:
 * - typing returns the text to the field through the TextEntryRequester port;
 * - passwords are masked, never exposed to accessibility services, and the window is secure
 *   while they are typed;
 * - Cancel and the system Back ask before discarding changed text, and close at once otherwise;
 * - half-typed text is still there when Android rebuilds the screen, and gone when the app closes;
 * - the practice texts are gone once the practice screen closes (ADR-015);
 * - the TP-UX-02 typing test measures a phrase typed exactly as an error rate of 0;
 * - TP-PRIV-06: a typed canary is in no file of the app and nowhere in the device log once its
 *   screen has closed.
 *
 * The emulators have no calibration, so the keys have the smallest pitch, and whether Level A or
 * Level B is shown depends on the emulator's screen. The helpers type on either level.
 */
@RunWith(AndroidJUnit4::class)
class KeyboardTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val screens: ScreenDriver by lazy { ScreenDriver(compose, context) }

    @Before
    fun startAtHome() {
        runBlocking {
            container.dataEraser.deleteAllData()
            withTimeout(ScreenDriver.TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
            container.settingsRepository.update { it.copy(onboardingCompleted = true) }
            withTimeout(ScreenDriver.TIMEOUT_MILLIS) { container.settings.first { it?.onboardingCompleted == true } }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        screens.assertShown(hasText(screens.text(R.string.home_keyboard_practice)) and hasClickAction(), "Home")
    }

    @After
    fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
    }

    @Test
    fun typedTextReturnsToItsField() {
        openPractice()
        openField(KeyboardR.string.practice_field_search)
        typeText("hi")
        assertPreview("hi")
        selectKey(screens.text(KeyboardR.string.keyboard_key_done))

        screens.assertHeading(KeyboardR.string.practice_title)
        screens.assertShown(hasText("hi") and hasClickAction(), "The search field with its new text")
        screens.awaitCondition("the text request to end") { container.textEntry.current.value == null }
        assertEquals("hi", container.practiceTexts.value[PracticeField.SEARCH])
    }

    @Test
    fun passwordsAreMaskedAndKeptOffScreenCapture() {
        openPractice()
        openField(KeyboardR.string.practice_field_password)
        screens.awaitCondition("the window to be secure") { windowIsSecure() }
        typeText("qz")
        val description = screens.text(KeyboardR.string.keyboard_preview_password_description, 2)
        screens.assertShown(hasContentDescription(description), "The masked password preview")
        assertTrue(
            "The typed password is exposed. Screen:\n${screens.screen()}",
            compose.onAllNodes(hasText("qz", substring = true) or hasContentDescription("qz", substring = true))
                .fetchSemanticsNodes().isEmpty(),
        )
        selectKey(screens.text(KeyboardR.string.keyboard_key_done))

        screens.assertHeading(KeyboardR.string.practice_title)
        screens.assertShown(hasText(screens.text(KeyboardR.string.practice_hidden, 2)), "The hidden password's length")
        screens.awaitCondition("the window to be no longer secure") { !windowIsSecure() }
    }

    @Test
    fun cancellingAsksBeforeDiscardingChangedText() {
        openPractice()
        openField(KeyboardR.string.practice_field_search)
        typeText("a")

        // The system Back asks first; keeping the text leaves it as it was.
        Espresso.pressBack()
        compose.waitForIdle()
        screens.assertShown(hasText(screens.text(KeyboardR.string.keyboard_question_cancel), substring = true), "The discard question")
        selectKey(screens.text(KeyboardR.string.keyboard_key_keep_typing))
        assertPreview("a")

        // The on-screen Cancel asks too; Discard closes the keyboard and the field keeps its old text.
        screens.click(screens.text(KeyboardR.string.keyboard_cancel))
        selectKey(screens.text(KeyboardR.string.keyboard_key_discard))
        screens.assertHeading(KeyboardR.string.practice_title)
        assertNull(container.practiceTexts.value[PracticeField.SEARCH])

        // Without changes, Back closes the keyboard at once.
        openField(KeyboardR.string.practice_field_search)
        Espresso.pressBack()
        compose.waitForIdle()
        screens.assertHeading(KeyboardR.string.practice_title)
        screens.awaitCondition("the text request to end") { container.textEntry.current.value == null }
    }

    /**
     * Android rebuilds the screen when the phone is turned. Typing by gaze is slow, so what was
     * typed so far must still be there. It stays in memory only, and closing the app ends it.
     */
    @Test
    fun typedTextOutlivesARebuiltScreenButNotAClosedApp() {
        openPractice()
        openField(KeyboardR.string.practice_field_search)
        typeText("hi")

        scenario.recreate()
        compose.waitForIdle()
        assertPreview("hi")
        typeText("s")
        assertPreview("his")

        scenario.close()
        assertNull("A closed app still holds the typed text", container.textEntry.current.value)
        assertTrue("The field took a text that was never confirmed", container.practiceTexts.value.isEmpty())
    }

    @Test
    fun practiceTextsAreClearedWhenThePracticeScreenCloses() {
        openPractice()
        openField(KeyboardR.string.practice_field_message)
        // A message field starts with a capital: Shift is on for the first letter.
        typeText("Hi")
        selectKey(screens.text(KeyboardR.string.keyboard_key_done))
        screens.assertShown(hasText("Hi") and hasClickAction(), "The message field with its new text")

        screens.click(screens.text(CoreUiR.string.core_ui_back))
        screens.awaitCondition("the practice texts to be cleared") { container.practiceTexts.value.isEmpty() }
        openPractice()
        // Every field shows "Empty" now, so the message field is found by its label as well.
        val message = screens.text(KeyboardR.string.practice_field_message)
        val empty = screens.text(KeyboardR.string.practice_empty)
        screens.assertShown(hasText(message) and hasText(empty) and hasClickAction(), "The message field, empty")
        assertTrue(
            "The typed text is still shown. Screen:\n${screens.screen()}",
            compose.onAllNodes(hasText("Hi")).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun theTypingTestMeasuresAnExactPhraseAsErrorFree() {
        screens.click(screens.text(R.string.home_typing_test))
        screens.assertHeading(KeyboardR.string.typing_title)
        screens.click(screens.text(KeyboardR.string.typing_language_english))
        val phrases = TypingPhrases.phrases(KeyboardLanguage.ENGLISH, TypingPhrases.Block.PRACTICE)
        screens.click(context.resources.getQuantityString(KeyboardR.plurals.typing_practice, phrases.size, phrases.size))

        screens.assertShown(hasText(phrases[0]), "The first phrase")
        typeText(phrases[0])
        selectKey(screens.text(KeyboardR.string.keyboard_key_done))
        screens.assertShown(hasText(phrases[1]), "The second phrase")

        // The system Back asks before ending the block; continuing starts the phrase again.
        Espresso.pressBack()
        compose.waitForIdle()
        screens.assertHeading(KeyboardR.string.typing_confirm_title)
        screens.click(screens.text(KeyboardR.string.typing_continue))
        screens.assertShown(hasText(phrases[1]), "The second phrase again")

        screens.click(screens.text(KeyboardR.string.typing_end))
        screens.assertHeading(KeyboardR.string.typing_confirm_title)
        screens.click(screens.text(KeyboardR.string.typing_end))
        screens.assertHeading(KeyboardR.string.typing_results_title)
        val notMeasured = screens.text(KeyboardR.string.typing_not_measured)
        val line = SemanticsMatcher("the result of phrase 1") { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any {
                val text = it.text
                text.startsWith(screens.text(KeyboardR.string.typing_result_phrase, 1, "", "", "", 0).substringBefore(":")) &&
                    text.contains(" 0.0 %") && !text.contains(notMeasured)
            }
        }
        screens.assertShown(line, "Phrase 1 measured with an error rate of 0.0 % and every measure defined")
    }

    /**
     * TEST_PLAN TP-PRIV-06: text typed into a field is kept nowhere once the field's screen has
     * closed. A random canary is typed into the practice search field; then every file of the app
     * (its data directory, external files and external cache, as in TP-PRIV-03) and the whole
     * device log are searched for it, in UTF-8 and UTF-16. Messages never contain the canary.
     */
    @Test
    fun aTypedCanaryIsFoundInNoFileAndNoLog() {
        val canary = "zq" + List(CANARY_RANDOM_LETTERS) { ('a'..'z').random() }.joinToString("")
        openPractice()
        openField(KeyboardR.string.practice_field_search)
        typeText(canary)
        selectKey(screens.text(KeyboardR.string.keyboard_key_done))
        screens.assertShown(hasText(canary) and hasClickAction(), "The search field with the canary")
        screens.click(screens.text(CoreUiR.string.core_ui_back))
        screens.awaitCondition("the practice texts to be cleared") { container.practiceTexts.value.isEmpty() }
        compose.waitForIdle()

        val needles = listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE).map { canary.toByteArray(it) }
        val roots = listOfNotNull(context.dataDir, context.externalCacheDir, context.getExternalFilesDir(null)).distinct()
        val files = roots.flatMap { root -> root.walkTopDown().filter(File::isFile).toList() }
        assertTrue("No file was searched", files.isNotEmpty())
        val holding = files.filter { file ->
            val bytes = file.readBytes()
            needles.any { bytes.containsBytes(it) }
        }
        assertTrue("The canary is stored in:\n${holding.joinToString("\n") { it.path }}", holding.isEmpty())

        val log = deviceLog()
        assertTrue("The device log could not be read", log.isNotEmpty())
        assertTrue("The canary is in the device log", needles.none { log.containsBytes(it) })
    }

    /** The whole device log, as `adb logcat -d -b all` prints it. */
    private fun deviceLog(): ByteArray {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("logcat -d -b all")
        return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private fun ByteArray.containsBytes(needle: ByteArray): Boolean =
        (0..size - needle.size).any { start -> needle.indices.all { this[start + it] == needle[it] } }

    private fun openPractice() {
        screens.click(screens.text(R.string.home_keyboard_practice))
        screens.assertHeading(KeyboardR.string.practice_title)
    }

    private fun openField(label: Int) {
        val title = screens.text(label)
        screens.click(title)
        screens.assertShown(hasText(title) and isHeading(), "The keyboard for \"$title\"")
        // The keys appear once the grid has been measured.
        screens.awaitNode(hasContentDescription(screens.text(KeyboardR.string.keyboard_key_done)) and hasClickAction(), "The Done key")
    }

    private fun assertPreview(text: String) {
        val description = screens.text(KeyboardR.string.keyboard_preview_description, text)
        screens.assertShown(hasContentDescription(description), "The typed text \"$text\"")
    }

    private fun windowIsSecure(): Boolean {
        var flags = 0
        scenario.onActivity { flags = it.window.attributes.flags }
        return flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    }

    /** Types [text] with the keys shown: a key of its own (Level A) or the letter's group (Level B). */
    private fun typeText(text: String) {
        for (char in text) {
            if (char == ' ') {
                selectKey(screens.text(KeyboardR.string.keyboard_key_space))
                continue
            }
            val letter = hasContentDescription(char.toString()) and hasClickAction()
            val group = letterGroupWith(char) and hasClickAction()
            onPageWith(letter or group, "a key for '$char'")
            if (exists(letter)) {
                clickNode(letter)
            } else {
                clickNode(group)
                selectKey(char.toString())
            }
        }
    }

    /** Selects the key labelled [description], turning pages with More if it is on another page. */
    private fun selectKey(description: String) {
        val key = hasContentDescription(description) and hasClickAction()
        onPageWith(key, "the key \"$description\"")
        clickNode(key)
    }

    private fun onPageWith(matcher: SemanticsMatcher, what: String) {
        screens.awaitNode(hasClickAction() and (matcher or moreKey()), what)
        repeat(MAX_PAGES) {
            if (exists(matcher)) return
            if (!exists(moreKey())) return@repeat
            clickNode(moreKey())
        }
        if (!exists(matcher)) throw AssertionError("No page shows $what. Screen:\n${screens.screen()}")
    }

    private fun exists(matcher: SemanticsMatcher): Boolean = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun clickNode(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performClick()
        compose.waitForIdle()
    }

    private fun moreKey(): SemanticsMatcher {
        val prefix = screens.text(KeyboardR.string.keyboard_key_more, 0, 0).substringBefore("0")
        return SemanticsMatcher("the More key") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(prefix) }
        } and hasClickAction()
    }

    private fun letterGroupWith(char: Char): SemanticsMatcher {
        val prefix = screens.text(KeyboardR.string.keyboard_key_letters_description, "")
        return SemanticsMatcher("the letter group with '$char'") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any {
                it.startsWith(prefix) && char.toString() in it.removePrefix(prefix).split(", ")
            }
        }
    }

    private companion object {
        const val MAX_PAGES = 6
        const val CANARY_RANDOM_LETTERS = 8
    }
}
