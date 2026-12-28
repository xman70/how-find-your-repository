package eyeaccess.app

import android.Manifest
import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.engine.gaze.TargetLayouts
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.DwellTimeLimits
import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.TargetScale
import eyeaccess.core.model.TrackingState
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
import org.junit.rules.TestName
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import eyeaccess.core.ui.R as CoreUiR
import eyeaccess.feature.calibration.R as CalibrationR
import eyeaccess.feature.keyboard.R as KeyboardR
import eyeaccess.feature.settings.R as SettingsR

/**
 * TEST_PLAN TP-INST-16: the whole app as someone uses it who cannot touch the phone. Every step of
 * these tests is made with the pointer, the eyes or a gesture, and nothing is touched: calibrate and
 * save, type and go back, pause and resume, the selection test, the rest reminder, scanning, the
 * quick answers, head control, and the settings, up to those that take the pointer away. Until
 * Phase 8 each part had its own tests, which pressed the buttons by touch. The browser has the same
 * kind of test beside its own web server (BrowserScreenTest.browsingNeedsNoTouch).
 *
 * A [SyntheticEye] stands where the app has its camera and face model. The app has no way to receive
 * a pointer from anywhere else, and none was added for this test, so it puts the synthetic one there
 * by reflection. The tests show that every step can be reached and leads to the next. They say
 * nothing about how well a person can point.
 */
@RunWith(AndroidJUnit4::class)
class PointerAloneTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @get:Rule
    val name = TestName()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val screens: ScreenDriver by lazy { ScreenDriver(compose, context) }
    private val keys: KeyboardDriver by lazy { KeyboardDriver(compose, screens) { key -> select(key, "a key") } }
    private lateinit var scenario: ActivityScenario<MainActivity>

    private val eye = SyntheticEye(window = { container.screenGeometry.value!! }) { compose.waitForIdle() }
    private val trackerOfTheApp = AppContainer::class.java.getDeclaredField("gazeTracker\$delegate").apply { isAccessible = true }
    private var original: Any? = null

    private val pauseButton = hasContentDescription(text(R.string.gaze_pause_description)) and hasClickAction()
    private val resumeButton = hasContentDescription(text(R.string.gaze_resume_description)) and hasClickAction()

    @Before
    fun startAtHomeWithACalibration() {
        original = trackerOfTheApp.get(container)
        trackerOfTheApp.set(container, lazyOf<GazeTracker>(eye))
        runBlocking { container.dataEraser.deleteAllData() }
        change { AppSettings.DEFAULT.copy(onboardingCompleted = true, dwellTimeMillis = DwellTimeLimits.MIN_MILLIS) }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        screens.awaitCondition("the window to be measured") { container.screenGeometry.value != null }
        runBlocking { container.calibrationRepository.save(fixtureProfile(container.screenGeometry.value!!)) }
        screens.awaitNode(pauseButton, "The pause button, which shows that there is a pointer")
    }

    @After
    fun putTheTrackerBack() {
        if (::scenario.isInitialized) scenario.close()
        trackerOfTheApp.set(container, original)
        Log.i(TAG, "TP-INST-16 ${name.methodName}: ${eye.selections} controls selected with the pointer, $scrolls of them to move a page")
        // The calibration is a test fixture; no other test may find it.
        runBlocking { container.dataEraser.deleteAllData() }
    }

    @Test
    fun aWordIsTypedAndTheWayBackIsFound() {
        select(button(R.string.home_keyboard_practice), "Try the keyboard")
        screens.assertHeading(KeyboardR.string.practice_title)
        select(button(KeyboardR.string.practice_field_search), "The search field")
        keys.typeText("hi")
        keys.selectKey(text(KeyboardR.string.keyboard_key_done))
        screens.assertHeading(KeyboardR.string.practice_title)
        screens.assertShown(hasText("hi") and hasClickAction(), "The search field with its new text")
        select(button(CoreUiR.string.core_ui_back), "Back")
        screens.assertHeading(R.string.app_name)
    }

    @Test
    fun aCalibrationIsMadeAndSaved() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        val before = storedCalibration()
        select(button(R.string.home_calibrate), "Calibrate eye control")
        screens.assertHeading(CalibrationR.string.calibration_title)
        select(button(CalibrationR.string.calibration_start), "Start")
        val dot = hasContentDescription(text(CalibrationR.string.calibration_target_description))
        val dots = DotFollower(compose, screens, eye)
        screens.awaitNode(dot, "The first dot")
        assertFalse("The pause button is beside the dots", exists(pauseButton))
        dots.follow(TargetLayouts.CALIBRATION.size)
        screens.awaitNode(dot, "The dots that check the calibration")
        dots.follow(TargetLayouts.VALIDATION.size)
        screens.assertHeading(CalibrationR.string.calibration_report_title)
        screens.awaitNode(pauseButton, "The pause button beside the result")
        select(button(CalibrationR.string.calibration_save), "Save and use")
        screens.assertShown(hasText(text(CalibrationR.string.calibration_saved)), "The word that it was saved")
        val after = storedCalibration()
        assertTrue("The stored calibration is still the old one", after != before)
        assertEquals("Check dots of the stored calibration", TargetLayouts.VALIDATION.size, after?.validation?.validTargetCount)
        select(button(CoreUiR.string.core_ui_back), "Back")
        screens.assertHeading(R.string.app_name)
    }

    @Test
    fun whilePausedOnlyResumeAnswers() {
        val keyboard = button(R.string.home_keyboard_practice)
        bringIntoView(keyboard, "Try the keyboard")
        rest(pauseButton, "The pause button") { exists(resumeButton) }
        val selections = eye.selections
        repeat(3 * STEPS_OF_A_DWELL) { eye.point(middleOf(keyboard), STEP_MILLIS) }
        lookAway()
        assertEquals("Selections while paused", selections, eye.selections)
        screens.assertHeading(R.string.app_name)
        rest(resumeButton, "The resume button") { exists(pauseButton) }
        select(keyboard, "Try the keyboard")
        screens.assertHeading(KeyboardR.string.practice_title)
    }

    @Test
    fun theSelectionTestCountsRightWrongAndLateSelections() {
        val prompt = hasText(text(CalibrationR.string.selection_look_here)) and hasClickAction()
        select(button(R.string.home_selection_test), "Selection test")
        screens.assertHeading(CalibrationR.string.selection_title)
        select(button(CalibrationR.string.selection_grid_3x6), "The largest grid")
        for (number in 1..PROMPTS) {
            screens.awaitNode(hasText(text(CalibrationR.string.selection_progress, number, PROMPTS)), "Prompt $number of $PROMPTS")
            when (number) {
                2 -> compose.mainClock.advanceTimeBy(PROMPT_TIMEOUT_MILLIS)
                3 -> selectAt(middleOfAnotherCell(prompt), "a cell that was not asked for")
                else -> select(prompt, "The cell that says Look here")
            }
        }
        val right = PROMPTS - 2
        val result = text(CalibrationR.string.selection_result, right, PROMPTS, 100.0 * right / PROMPTS, 1, 1)
        screens.assertShown(hasText(result, substring = true), "\"$result\"")
        select(button(CoreUiR.string.core_ui_back), "Back")

        select(button(CalibrationR.string.selection_reading), "The passage to read")
        val passage = hasText(text(CalibrationR.string.selection_reading_text))
        screens.awaitNode(passage, "The passage")
        // One look that stays too long.
        selectAt(middleOfAnotherCell(passage), "a cell behind the text")
        compose.mainClock.advanceTimeBy(READING_MILLIS)
        val whileReading = text(CalibrationR.string.selection_reading_result, 1, 0.5)
        screens.assertShown(hasText(whileReading), "\"$whileReading\"")
    }

    @Test
    fun theRestReminderComesAfterTheChosenTimeAndGoes() {
        change { it.copy(restReminderMinutes = 10) }
        val reminder = hasText(text(R.string.rest_reminder_title))
        letMinutesPass(9)
        assertFalse("The reminder came too early", exists(reminder))
        letMinutesPass(2)
        screens.assertShown(reminder, "The rest reminder")
        assertThePointerIsSeenOver(reminder, "the rest reminder")
        select(button(R.string.rest_reminder_ok), "OK")
        screens.awaitCondition("the reminder to go after OK") { !exists(reminder) }

        letMinutesPass(11)
        screens.assertShown(reminder, "The second rest reminder")
        compose.mainClock.advanceTimeBy(REMINDER_MILLIS)
        screens.awaitCondition("the reminder to go by itself") { !exists(reminder) }
    }

    @Test
    fun aGestureIsChosenAndTriedOut() {
        select(button(R.string.home_settings), "Settings")
        select(button(SettingsR.string.settings_controls), "Control methods")
        select(button(SettingsR.string.controls_gesture_off), "The facial gesture switch")
        screens.assertHeading(CalibrationR.string.gesture_title)
        val openMouth = hasText(text(CalibrationR.string.gesture_open_mouth))
        select(openMouth, "Open the mouth")
        val before = eye.selections
        repeat(2) { openTheMouth() }
        screens.assertShown(hasText(text(CalibrationR.string.gesture_detections, 2)), "How often the gesture was detected")
        assertEquals("Selections while the gesture was tried out", before, eye.selections)
        screens.assertHeading(CalibrationR.string.gesture_title)
        assertEquals("The chosen gesture", FacialGesture.OPEN_MOUTH, container.settings.value?.gestureSwitch)
    }

    @Test
    fun anOpenMouthSelectsWhatIsHighlighted() {
        select(button(R.string.home_keyboard_practice), "Try the keyboard")
        screens.assertHeading(KeyboardR.string.practice_title)
        val withThePointer = eye.selections
        change { it.copy(selectionMode = SelectionMode.SCANNING, gestureSwitch = FacialGesture.OPEN_MOUTH) }
        screens.awaitNode(button(CoreUiR.string.core_ui_scan_select), "The Select bar of scanning")
        // Scanning keeps time with the pointer's samples. Its first step is the first control: Back.
        lookAway()
        openTheMouth()
        screens.assertHeading(R.string.app_name)
        // Home stands where it was left, so its first step is one of its links, and each of them opens a screen.
        val home = hasText(text(R.string.app_name)) and isHeading()
        openTheMouth()
        screens.awaitCondition("the first link in sight on Home to open its screen") { !exists(home) }
        assertEquals("Selections by the pointer in scanning mode", withThePointer, eye.selections)
    }

    @Test
    fun anAnswerIsChosenByFollowingItWithTheEyes() {
        change { it.copy(pursuitPanelEnabled = true) }
        select(button(R.string.home_quick_answers), "Quick answers")
        screens.assertHeading(CalibrationR.string.quick_title)
        listOf(CalibrationR.string.quick_yes, CalibrationR.string.quick_no, CalibrationR.string.quick_help).forEachIndexed { place, answer ->
            val shown = hasText(text(answer)) and hasClickAction().not()
            follow(place, "\"${text(answer)}\" in large letters") { exists(shown) }
        }
        follow(3, "the calibration, which Recalibrate opens") { exists(hasText(text(CalibrationR.string.calibration_start))) }
        assertEquals("Selections by the pointer, which only opened Quick answers", 1, eye.selections - scrolls)
    }

    @Test
    fun headControlIsSetUpAndKept() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        select(button(R.string.home_settings), "Settings")
        select(button(SettingsR.string.settings_controls), "Control methods")
        select(option(SettingsR.string.controls_pointer_head), "The head as the pointer")
        screens.assertHeading(CalibrationR.string.head_title)
        select(button(CalibrationR.string.head_capture), "Set the centre")
        val keep = button(CalibrationR.string.head_keep)
        var frames = 0
        while (!exists(keep)) {
            if (frames++ > FRAMES_OF_A_LONG_CAPTURE) throw AssertionError("A still head gave no centre. Screen:\n${screens.screen()}")
            eye.look(CORNER, 1)
        }
        screens.awaitCondition("the pointer to follow the head") { eye.pointerConfig.value is PointerConfig.Head }
        val asked = eye.nanos
        select(keep, "Keep head control")
        val taken = (eye.nanos - asked) / 1_000_000
        assertTrue("Keeping it took $taken ms with the shortest dwell time", taken < KEEP_MILLIS / 2)
        // Unless it is kept, the pointer goes back to the eyes after 20 seconds.
        compose.mainClock.advanceTimeBy(KEEP_MILLIS)
        select(button(CalibrationR.string.head_close), "Done")
        screens.assertHeading(SettingsR.string.controls_title)
        assertEquals("What moves the pointer", PointerMode.HEAD, container.settings.value?.pointerMode)
    }

    @Test
    fun settingsAreChangedAndAllDataIsDeleted() {
        select(button(R.string.home_settings), "Settings")
        select(button(SettingsR.string.settings_dwell_longer), "Longer")
        awaitSettings("a longer dwell time") { it.dwellTimeMillis > DwellTimeLimits.MIN_MILLIS }
        select(button(SettingsR.string.settings_dwell_shorter), "Shorter")
        awaitSettings("the first dwell time") { it.dwellTimeMillis == DwellTimeLimits.MIN_MILLIS }
        select(option(SettingsR.string.settings_scale_extra_large), "Extra large")
        awaitSettings("the largest targets") { it.targetScale == TargetScale.EXTRA_LARGE }
        select(option(SettingsR.string.settings_reduced_motion), "Reduced motion")
        awaitSettings("reduced motion") { it.reducedMotion }

        select(button(SettingsR.string.settings_delete_all), "Delete all data")
        select(button(SettingsR.string.settings_delete_cancel), "Cancel")
        assertTrue("Cancel has deleted the calibration", storedCalibration() != null)
        select(button(SettingsR.string.settings_delete_all), "Delete all data")
        select(button(SettingsR.string.settings_delete_confirm_yes), "Yes, delete everything")
        // From here on somebody has to touch the phone, as the question has said.
        screens.assertHeading(R.string.onboarding_title)
        screens.awaitCondition("the pause button to go, because there is no pointer") { !exists(pauseButton) }
        screens.awaitCondition("the calibration to be deleted") { storedCalibration() == null }
    }

    @Test
    fun eyeControlIsKeptAndThenTurnedOff() {
        select(button(R.string.home_settings), "Settings")
        select(option(SettingsR.string.settings_eye_control), "Use eye control")
        select(button(SettingsR.string.settings_eye_control_keep), "Keep eye control on")
        assertTrue("Eye control is off although it was kept", container.settings.value!!.eyeControlEnabled)
        select(option(SettingsR.string.settings_eye_control), "Use eye control")
        select(button(SettingsR.string.settings_eye_control_turn_off), "Turn eye control off")
        awaitSettings("eye control to be off") { !it.eyeControlEnabled }
        screens.awaitCondition("the pause button to go with the pointer") { !exists(pauseButton) }
        assertTrue("The calibration is gone", storedCalibration() != null)
    }

    /** Selects a control: brings it into view with the page's own buttons, rests the pointer on it, and looks away. */
    private fun select(control: SemanticsMatcher, what: String) {
        bringIntoView(control, what)
        selectAt(middleOf(control), what)
    }

    /** Looks once at the middle of [text] and compares its picture before and after: the pointer must be drawn there. */
    private fun assertThePointerIsSeenOver(text: SemanticsMatcher, what: String) {
        fun picture() = compose.onNode(text).captureToImage().toPixelMap()
        val before = picture()
        eye.point(middleOf(text), STEP_MILLIS)
        val after = picture()
        val changed = (0 until minOf(before.height, after.height)).sumOf { y -> (0 until minOf(before.width, after.width)).count { x -> before[x, y] != after[x, y] } }
        Log.i(TAG, "TP-INST-16 the pointer over $what: $changed pixels")
        assertTrue("The pointer is hidden behind $what: $changed pixels changed", changed >= LEAST_POINTER_PIXELS)
        lookAway()
    }

    /** Rests the pointer on [place] until the app selects what is there. */
    private fun selectAt(place: ScreenPoint, what: String) {
        val before = eye.selections
        var steps = 0
        while (eye.selections == before) {
            if (steps++ > STEPS_OF_A_LONG_DWELL) throw AssertionError("$what did not answer to the pointer at $place. Screen:\n${screens.screen()}")
            eye.point(place, STEP_MILLIS)
        }
        assertEquals("Selections of $what", before + 1, eye.selections)
        lookAway()
    }

    /**
     * Rests the pointer on the pause button or the resume button, which count as no selection, until
     * [done] and then some time longer, as someone does who reads what it says now.
     */
    private fun rest(control: SemanticsMatcher, what: String, done: () -> Boolean) {
        val place = middleOf(control)
        var steps = 0
        while (!done()) {
            if (steps++ > STEPS_OF_A_LONG_DWELL) throw AssertionError("$what did not answer to the pointer at $place. Screen:\n${screens.screen()}")
            eye.point(place, STEP_MILLIS)
        }
        repeat(4 * STEPS_OF_A_DWELL) {
            eye.point(place, STEP_MILLIS)
            assertTrue("$what changed back while the pointer was still on it", done())
        }
        lookAway()
    }

    /** The corner of the screen, where nothing can be selected, for longer than a control stays asleep after it was selected. */
    private fun lookAway() = repeat(LOOK_AWAY_STEPS) { eye.point(CORNER, STEP_MILLIS) }

    private var scrolls = 0

    /** Moves the page with its own buttons until at least half of [control] can be seen, which is enough to select it. */
    private fun bringIntoView(control: SemanticsMatcher, what: String) {
        screens.awaitNode(control, what)
        repeat(MAX_PAGES) {
            if (canBeSeen(control)) return
            val above = compose.onNode(control).fetchSemanticsNode().isAbove()
            val move = if (above) CoreUiR.string.core_ui_scroll_up else CoreUiR.string.core_ui_scroll_down
            selectAt(middleOf(button(move)), "The button that moves the page")
            scrolls++
        }
        throw AssertionError("$what cannot be brought into view with the page's own buttons. Screen:\n${screens.screen()}")
    }

    /** Whether at least half of [control] can be seen. */
    private fun canBeSeen(control: SemanticsMatcher): Boolean =
        compose.onNode(control).fetchSemanticsNode().let { it.boundsInWindow.height >= it.size.height / 2f }

    /** Whether the part of it that cannot be seen lies above the page. Its bounds leave that part out, its position does not. */
    private fun SemanticsNode.isAbove(): Boolean =
        if (boundsInWindow.isEmpty) positionInWindow.y < container.screenGeometry.value!!.heightPx / 2f else boundsInWindow.top > positionInWindow.y + 1f

    private fun middleOf(control: SemanticsMatcher): ScreenPoint =
        compose.onNode(control).fetchSemanticsNode().boundsInWindow.center.let { ScreenPoint(it.x, it.y) }

    /** A cell of the selection test away from [what]: the last one, or the first one if [what] is there. */
    private fun middleOfAnotherCell(what: SemanticsMatcher): ScreenPoint {
        val taken = compose.onNode(what).fetchSemanticsNode().boundsInWindow
        val pause = compose.onNode(pauseButton).fetchSemanticsNode().id
        val cells = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.id != pause }
        val cell = cells.lastOrNull { !it.boundsInWindow.overlaps(taken) } ?: cells.last()
        return cell.boundsInWindow.center.let { ScreenPoint(it.x, it.y) }
    }

    /** The pointer is in use, which is what the reminder counts. A place every half minute is enough for it. */
    private fun letMinutesPass(minutes: Int) = repeat(2 * minutes) { eye.point(CORNER, 30_000L) }

    private fun openTheMouth() {
        for (strength in listOf(0.1f, 0.9f, 0.1f)) {
            repeat(10) {
                eye.point(CORNER, STEP_MILLIS)
                eye.send(GazeFrame(eye.nanos, TrackingState.TRACKING, eye.features(CORNER, noise = 0.0), mapOf("jawOpen" to strength)))
            }
        }
    }

    /** The eyes follow the answer at [place], which goes round a circle once in three seconds, until [done]. */
    private fun follow(place: Int, what: String, done: () -> Boolean) {
        var steps = 0
        while (!done()) {
            if (steps++ > STEPS_OF_TWO_TURNS) throw AssertionError("Following answer ${place + 1} did not lead to $what. Screen:\n${screens.screen()}")
            // The pointer keeps to the corner: only the way the eyes move may choose an answer.
            eye.point(CORNER, STEP_MILLIS)
            val angle = place * PI / 2 + 2 * PI * (eye.nanos % TURN_NANOS) / TURN_NANOS
            // The camera's picture is not mirrored: the iris moves left in it when the eyes go right.
            val features = eye.features(u = -0.03 * cos(angle), v = 0.02 * sin(angle), noise = SyntheticEye.NOISE / 2)
            eye.send(GazeFrame(eye.nanos, TrackingState.TRACKING, features))
        }
    }

    private fun change(transform: (AppSettings) -> AppSettings) {
        runBlocking {
            container.settingsRepository.update(transform)
            val wanted = container.settingsRepository.settings.first()
            withTimeout(ScreenDriver.TIMEOUT_MILLIS) { container.settings.first { it == wanted } }
        }
    }

    private fun storedCalibration(): CalibrationProfile? =
        runBlocking { container.calibrationRepository.profiles.first().forScreen(container.screenGeometry.value!!) }

    private fun awaitSettings(what: String, condition: (AppSettings) -> Boolean) =
        screens.awaitCondition(what) { container.settings.value?.let(condition) == true }

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /** One of several choices, or a switch. */
    private fun option(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and (isSelectable() or isToggleable())

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun exists(matcher: SemanticsMatcher): Boolean = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val TAG = "EyeAccessTest"

        /** 20 places a second. The dwell time of the test is Android's shortest in the app, 0.4 seconds. */
        const val STEP_MILLIS = 50L
        const val STEPS_OF_A_DWELL = 9
        const val STEPS_OF_A_LONG_DWELL = 80
        const val LOOK_AWAY_STEPS = 12
        val CORNER = ScreenPoint(1f, 1f)
        const val MAX_PAGES = 8

        /** Far fewer than the pointer has where it crosses a line of text. */
        const val LEAST_POINTER_PIXELS = 50

        /** The selection test: 30 prompts, each at most 10 seconds, and two minutes of reading. */
        const val PROMPTS = 30
        const val PROMPT_TIMEOUT_MILLIS = 10_100L
        const val READING_MILLIS = 120_100L

        /** Setting the centre of head control takes two seconds, and it must be kept within 20. */
        const val FRAMES_OF_A_LONG_CAPTURE = 90
        const val KEEP_MILLIS = 20_100L

        /** The rest reminder goes by itself after 20 seconds. */
        const val REMINDER_MILLIS = 20_100L

        const val TURN_NANOS = 3_000_000_000L
        const val STEPS_OF_TWO_TURNS = 120
    }
}
