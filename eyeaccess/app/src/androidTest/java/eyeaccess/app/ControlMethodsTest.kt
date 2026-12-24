package eyeaccess.app

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.app.language.AppLanguage
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.ScanStepLimits
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.SpeechVoices
import eyeaccess.feature.settings.LanguageChoice
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.NumberFormat
import java.util.Locale
import eyeaccess.core.ui.R as CoreUiR
import eyeaccess.feature.calibration.R as CalibrationR
import eyeaccess.feature.keyboard.R as KeyboardR
import eyeaccess.feature.settings.R as SettingsR

/**
 * TEST_PLAN TP-INST-11: the Phase 6 settings and screens on a device (ADR-036 to ADR-042).
 * - Control methods: scanning, its step time, rest reminders and Quick answers are stored and
 *   shown, and Quick answers then appear on Home.
 * - Head control is labelled as head control on Home and on its own screen, and choosing eye
 *   gaze without a calibration keeps head control and offers calibration (ADR-037).
 * - The selection test is offered with head control and no calibration, without the grid that
 *   is sized from a calibration.
 * - Quick answers stand still when reduced motion is on, say that no answer is chosen yet, and
 *   show a chosen answer.
 * - Speech can be turned on and off; the speech engine answers either way (ADR-041).
 * - The interface language can be chosen on Android 13 and later (ADR-042).
 * - Every actionable element on the new screens has a label (TP-INST-02).
 *
 * The emulators have no front camera, and no test here simulates gaze: every control is
 * operated by touch, as a carer or a tester would. The camera permission may or may not have
 * been granted by an earlier test class, so no check depends on it.
 */
@RunWith(AndroidJUnit4::class)
class ControlMethodsTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val driver by lazy { ScreenDriver(compose, context) }

    @Before
    fun startFromAFreshInstall() {
        runBlocking {
            // Delete all data also puts the interface language back to the phone's (ADR-042).
            container.dataEraser.deleteAllData()
            withTimeout(TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        scenario.close()
        // Android keeps the language choice, so a failed language test must not leave it set.
        InstrumentationRegistry.getInstrumentation().runOnMainSync { AppLanguage.set(context, LanguageChoice.PHONE) }
    }

    private fun awaitStored(what: String, predicate: (AppSettings) -> Boolean): AppSettings =
        try {
            runBlocking { withTimeout(TIMEOUT_MILLIS) { container.settingsRepository.settings.first(predicate) } }
        } catch (failure: TimeoutCancellationException) {
            throw AssertionError("$what was not stored within $TIMEOUT_MILLIS ms. Screen:\n${driver.screen()}", failure)
        }

    private fun store(transform: (AppSettings) -> AppSettings) {
        runBlocking { withTimeout(TIMEOUT_MILLIS) { container.settingsRepository.update(transform) } }
    }

    private fun completeOnboarding() {
        driver.assertHeading(R.string.onboarding_title)
        driver.click(driver.text(R.string.onboarding_continue))
        val settings = driver.text(R.string.home_settings)
        driver.assertShown(hasText(settings) and hasClickAction(), "Home control \"$settings\"")
    }

    private fun openSettings() {
        completeOnboarding()
        driver.click(driver.text(R.string.home_settings))
        driver.assertHeading(SettingsR.string.settings_title)
    }

    private fun openControlMethods() {
        openSettings()
        driver.click(driver.text(SettingsR.string.settings_controls))
        driver.assertHeading(SettingsR.string.controls_title)
    }

    /** The scanning step as the screen shows it: one or two decimals (formatStepSeconds). */
    private fun stepSeconds(millis: Int): String =
        NumberFormat.getNumberInstance(context.resources.configuration.locales[0]).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 2
        }.format(millis / 1_000.0)

    /** Resources in [languageTag], whatever language the app shows now. */
    private fun resourcesIn(languageTag: String) =
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(languageTag)) },
        ).resources

    private fun boundsOf(label: String): Rect =
        compose.onNode(hasText(label) and hasClickAction()).fetchSemanticsNode().boundsInWindow

    @Test
    fun controlMethodsAreStoredAndShown() {
        openControlMethods()

        driver.click(driver.text(SettingsR.string.controls_selection_scanning))
        awaitStored("Scanning selection") { it.selectionMode == SelectionMode.SCANNING }
        val scanning = driver.text(SettingsR.string.controls_selection_scanning)
        driver.assertShown(hasText(scanning) and isSelected(), "\"$scanning\" selected")

        val longer = ScanStepLimits.longer(ScanStepLimits.DEFAULT_MILLIS)
        driver.click(driver.text(SettingsR.string.controls_scan_longer))
        awaitStored("Scanning step of $longer ms after Longer") { it.scanStepMillis == longer }
        val step = driver.text(SettingsR.string.controls_scan_step_value, stepSeconds(longer))
        driver.assertShown(hasText(step), "\"$step\"")

        val twenty = context.resources.getQuantityString(SettingsR.plurals.controls_rest_minutes, 20, 20)
        driver.click(twenty)
        awaitStored("Rest reminders after 20 minutes") { it.restReminderMinutes == 20 }
        driver.assertShown(hasText(twenty) and isSelected(), "\"$twenty\" selected")

        val quick = driver.text(SettingsR.string.controls_quick)
        val quickOff = hasText(quick) and isToggleable() and isOff()
        driver.assertShown(quickOff, "\"$quick\" switched off (the default)")
        compose.onNode(quickOff).scrollToIfScrollable().performClick()
        compose.waitForIdle()
        val stored = awaitStored("Quick answers turned on") { it.pursuitPanelEnabled }
        driver.assertShown(hasText(quick) and isToggleable() and isOn(), "\"$quick\" switched on")
        // The other methods are untouched.
        assertEquals(PointerMode.EYES, stored.pointerMode)
        assertFalse(stored.driftCorrectionEnabled)

        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(SettingsR.string.settings_title)
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        val homeQuick = driver.text(R.string.home_quick_answers)
        driver.assertShown(hasText(homeQuick) and hasClickAction(), "Home control \"$homeQuick\"")
    }

    /** Without eye control there is no pointer: the screen says so and can turn it on (ADR-022). */
    @Test
    fun controlMethodsSayThatEyeControlIsOffAndTurnItOn() {
        completeOnboarding()
        store { it.copy(eyeControlEnabled = false) }
        driver.click(driver.text(R.string.home_settings))
        driver.click(driver.text(SettingsR.string.settings_controls))
        driver.assertHeading(SettingsR.string.controls_title)

        val notice = driver.text(SettingsR.string.controls_eye_control_off_title)
        driver.assertShown(hasText(notice) and isHeading(), "Notice \"$notice\"")
        driver.click(driver.text(SettingsR.string.controls_eye_control_turn_on))
        awaitStored("Eye control turned on") { it.eyeControlEnabled }
        driver.awaitCondition("the notice \"$notice\" to go") {
            compose.onAllNodes(hasText(notice)).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun headControlIsLabelledAndEyeGazeWithoutCalibrationKeepsIt() {
        completeOnboarding()
        store { it.copy(pointerMode = PointerMode.HEAD, headCentre = HeadCentre(yawRadians = 0.0, pitchRadians = 0.0)) }

        // Home says that the pointer follows the head, not the eyes.
        val homeNotice = driver.text(R.string.home_head_control_title)
        driver.assertShown(hasText(homeNotice) and isHeading(), "Notice \"$homeNotice\"")

        driver.click(driver.text(R.string.home_settings))
        driver.click(driver.text(SettingsR.string.settings_controls))
        driver.assertHeading(SettingsR.string.controls_title)
        val headHelp = driver.text(SettingsR.string.controls_pointer_head_help)
        driver.assertShown(hasText(headHelp), "\"$headHelp\"")

        // There is no eye calibration, so eye gaze cannot work yet: head control stays on.
        driver.click(driver.text(SettingsR.string.controls_pointer_eyes))
        val needs = driver.text(SettingsR.string.controls_needs_calibration_title)
        driver.assertShown(hasText(needs) and isHeading(), "Notice \"$needs\"")
        val calibrate = driver.text(SettingsR.string.controls_calibrate)
        driver.assertShown(hasText(calibrate) and hasClickAction(), "Control \"$calibrate\"")
        compose.waitForIdle()
        val stored = runBlocking { withTimeout(TIMEOUT_MILLIS) { container.settingsRepository.settings.first() } }
        assertEquals(PointerMode.HEAD, stored.pointerMode)

        // The head-control screen says the same.
        driver.click(driver.text(SettingsR.string.controls_head_setup))
        driver.assertHeading(CalibrationR.string.head_title)
        val notEyes = driver.text(CalibrationR.string.head_not_eye_tracking_title)
        driver.assertShown(hasText(notEyes) and isHeading(), "Notice \"$notEyes\"")
    }

    @Test
    fun theSelectionTestWorksWithHeadControlWithoutTheCalibrationSizedGrid() {
        completeOnboarding()
        store { it.copy(pointerMode = PointerMode.HEAD, headCentre = HeadCentre(yawRadians = 0.0, pitchRadians = 0.0)) }

        // No eye-gaze calibration exists, but head control gives a pointer: Home offers the test.
        val selectionTest = driver.text(R.string.home_selection_test)
        driver.awaitNode(hasText(selectionTest) and hasClickAction(), "Home control \"$selectionTest\"")
        driver.click(selectionTest)
        driver.assertHeading(CalibrationR.string.selection_title)
        val intro = driver.text(CalibrationR.string.selection_intro_head)
        driver.assertShown(hasText(intro), "The head-control introduction")
        for (grid in listOf(CalibrationR.string.selection_grid_3x6, CalibrationR.string.selection_grid_2x4)) {
            val label = driver.text(grid)
            driver.assertShown(hasText(label) and hasClickAction(), "Grid \"$label\"")
        }
        val adaptive = driver.text(CalibrationR.string.selection_grid_adaptive)
        assertTrue(
            "\"$adaptive\" is offered with head control. Screen:\n${driver.screen()}",
            compose.onAllNodes(hasText(adaptive)).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun withHeadControlTheKeyboardScreensSayWhyTheirKeysUseTheSmallestSize() {
        completeOnboarding()
        store { it.copy(pointerMode = PointerMode.HEAD, headCentre = HeadCentre(yawRadians = 0.0, pitchRadians = 0.0)) }

        // The note for a missing eye-gaze calibration would be wrong here: head control is the pointer.
        assertOnlyTheHeadControlNote(R.string.home_typing_test, KeyboardR.string.typing_title, KeyboardR.string.typing_no_calibration)
        assertOnlyTheHeadControlNote(R.string.home_keyboard_practice, KeyboardR.string.practice_title, KeyboardR.string.practice_no_calibration)
    }

    /** Opens a screen from Home, checks which of the two notes on key size it shows, and goes back to Home. */
    private fun assertOnlyTheHeadControlNote(button: Int, title: Int, noteWithoutCalibration: Int) {
        driver.click(driver.text(button))
        driver.assertHeading(title)
        val headNote = driver.text(KeyboardR.string.typing_head_control)
        driver.assertShown(hasText(headNote), "The head-control note on key size")
        val noCalibration = driver.text(noteWithoutCalibration)
        assertTrue(
            "\"$noCalibration\" is shown with head control. Screen:\n${driver.screen()}",
            compose.onAllNodes(hasText(noCalibration)).fetchSemanticsNodes().isEmpty(),
        )
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(R.string.app_name)
    }

    @Test
    fun quickAnswersStandStillWithReducedMotionAndShowTheChosenAnswer() {
        completeOnboarding()
        store { it.copy(pursuitPanelEnabled = true, reducedMotion = true) }
        driver.click(driver.text(R.string.home_quick_answers))
        driver.assertHeading(CalibrationR.string.quick_title)
        val still = driver.text(CalibrationR.string.quick_help_still)
        driver.assertShown(hasText(still, substring = true), "Help for answers that stand still")

        val none = driver.text(CalibrationR.string.quick_answer_none)
        driver.assertShown(hasContentDescription(none), "The answer display before any answer: \"$none\"")

        val yes = driver.text(CalibrationR.string.quick_yes)
        driver.awaitNode(hasText(yes) and hasClickAction(), "Answer \"$yes\"")
        val before = boundsOf(yes)
        compose.mainClock.advanceTimeBy(1_000L)
        compose.waitForIdle()
        assertEquals("\"$yes\" moved although reduced motion is on", before, boundsOf(yes))

        compose.onNode(hasText(yes) and hasClickAction()).performClick()
        compose.waitForIdle()
        driver.assertShown(hasText(yes) and !hasClickAction(), "The chosen answer \"$yes\" shown in large type")
    }

    @Test
    fun speechCanBeTurnedOnAndOff() {
        openSettings()
        val speech = driver.text(SettingsR.string.settings_speech)
        val speechOff = hasText(speech) and isToggleable() and isOff()
        driver.assertShown(speechOff, "\"$speech\" switched off (the default)")
        compose.onNode(speechOff).scrollToIfScrollable().performClick()
        compose.waitForIdle()
        awaitStored("Speech turned on") { it.speechEnabled }

        // The engine answers: either with the voices it has, or with no engine at all (ADR-041).
        driver.awaitCondition("the speech engine to answer", timeoutMillis = SPEECH_TIMEOUT_MILLIS) {
            var voices: SpeechVoices? = null
            InstrumentationRegistry.getInstrumentation().runOnMainSync { voices = container.speech().voices.value }
            voices != SpeechVoices.Checking
        }

        compose.onNode(hasText(speech) and isToggleable() and isOn()).scrollToIfScrollable().performClick()
        compose.waitForIdle()
        awaitStored("Speech turned off") { !it.speechEnabled }
    }

    @Test
    fun interfaceLanguageCanBeChosenOnAndroid13AndLater() {
        openSettings()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val follows = driver.text(SettingsR.string.settings_language_follows_phone)
            driver.assertShown(hasText(follows), "\"$follows\"")
            return
        }
        assertEquals(LanguageChoice.PHONE, AppLanguage.current(context))

        val greek = resourcesIn("el")
        driver.click(driver.text(SettingsR.string.settings_language_greek))
        driver.awaitCondition("Greek as the interface language") { AppLanguage.current(context) == LanguageChoice.GREEK }
        // Android shows EyeAccess again in Greek, on the same screen.
        val greekTitle = greek.getString(SettingsR.string.settings_title)
        driver.assertShown(hasText(greekTitle) and isHeading(), "Greek heading \"$greekTitle\"")

        driver.click(greek.getString(SettingsR.string.settings_language_phone))
        driver.awaitCondition("the phone's language again") { AppLanguage.current(context) == LanguageChoice.PHONE }
        val englishTitle = resourcesIn("en").getString(SettingsR.string.settings_title)
        driver.assertShown(hasText(englishTitle) and isHeading(), "Heading \"$englishTitle\"")
    }

    @Test
    fun everyActionableElementOnThePhase6ScreensHasALabel() {
        openControlMethods()
        assertActionsLabelled("Control methods")

        driver.click(driver.text(SettingsR.string.controls_head_setup))
        driver.assertHeading(CalibrationR.string.head_title)
        assertActionsLabelled("Head control")
        driver.click(driver.text(CalibrationR.string.head_close))
        driver.assertHeading(SettingsR.string.controls_title)

        driver.click(driver.text(SettingsR.string.controls_gesture_off))
        driver.assertHeading(CalibrationR.string.gesture_title)
        assertActionsLabelled("Facial gesture switch")
        driver.click(driver.text(CalibrationR.string.gesture_close))
        driver.assertHeading(SettingsR.string.controls_title)

        driver.click(driver.text(SettingsR.string.controls_quick))
        awaitStored("Quick answers turned on") { it.pursuitPanelEnabled }
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.click(driver.text(R.string.home_quick_answers))
        driver.assertHeading(CalibrationR.string.quick_title)
        assertActionsLabelled("Quick answers")
    }

    /** Checks every node with a click action in the whole screen, including the parts scrolled out of view. */
    private fun assertActionsLabelled(screen: String) {
        compose.waitForIdle()
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("$screen shows no actionable element", nodes.isNotEmpty())
        for (node in nodes) {
            val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
            assertTrue("$screen has an actionable element without a label: $node", label.isNotBlank() || description.isNotBlank())
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val SPEECH_TIMEOUT_MILLIS = 20_000L
    }
}
