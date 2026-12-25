package eyeaccess.app

import android.Manifest
import android.content.Context
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.app.gaze.rememberScreenGeometry
import eyeaccess.core.engine.gaze.GazeModelEvaluator
import eyeaccess.core.engine.gaze.TargetLayouts
import eyeaccess.core.engine.gaze.TargetPoint
import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.CalibrationRepository
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.FaceTracker
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.ProcessingDelegate
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.StoredProfiles
import eyeaccess.core.model.TrackedFrame
import eyeaccess.core.model.TrackingDiagnostics
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.TrackingStatus
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.feature.calibration.CalibrationMode
import eyeaccess.feature.calibration.CalibrationScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import eyeaccess.feature.calibration.R as CalibrationR

/**
 * TEST_PLAN TP-INST-15 (ARCHITECTURE §8): the calibration, the quick recalibration and the accuracy
 * check, each from Start to its end, and what the screen says when the eyes do not follow the dots,
 * without a face, without a camera picture or when the phone is flipped over. Until Phase 8 the tests
 * only opened the first page, and so missed that a calibration stopped for ever at "Working…".
 *
 * No emulator has a face that follows the dots, so the frames come from a synthetic eye. It finds
 * each dot in a picture of the screen, looks there, and moves as an iris moves in the camera's
 * picture, with some noise. That shows whether every step leads to the next one, whether the dots
 * are drawn where the calculation takes them to be, and whether the result is saved. It says
 * nothing about how accurate the app is with a person.
 */
@RunWith(AndroidJUnit4::class)
class EyeCalibrationTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val screens: ScreenDriver by lazy { ScreenDriver(compose, context) }
    private lateinit var scenario: ActivityScenario<MainActivity>

    private val eye = SyntheticEye(window = { window }) { compose.waitForIdle() }
    private val dots: DotFollower by lazy { DotFollower(compose, screens, eye) }
    private val profiles = ProfilesInMemory()
    private lateinit var window: ScreenGeometry
    private var rotation by mutableStateOf<DisplayRotation?>(null)
    private var dotsShown = false
    private var savedReports = 0
    private var shows = 0

    @Before
    fun startTheActivity() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
    }

    @Test
    fun aCalibrationRunsToItsEndAndIsSaved() {
        show(CalibrationMode.FULL)
        start()
        assertPlaces(TargetLayouts.CALIBRATION, dots.follow(TargetLayouts.CALIBRATION.size))
        val lastDot = System.nanoTime()
        awaitDots("The dots that check the calibration")
        val calculation = (System.nanoTime() - lastDot) / 1_000_000
        assertPlaces(TargetLayouts.VALIDATION, dots.follow(TargetLayouts.VALIDATION.size))
        assertReport()

        assertEquals("Something was saved before anyone asked for it", emptyList<CalibrationProfile>(), profiles.saved)
        screens.click(text(CalibrationR.string.calibration_save))
        screens.assertShown(hasText(text(CalibrationR.string.calibration_saved)), "The word that it was saved")
        assertEquals("Reports to the app that a calibration was saved", 1, savedReports)
        val profile = profiles.saved.single()
        val result = profile.validation
        Log.i(
            TAG,
            "TP-INST-15 calibration with a synthetic eye: ${result.validTargetCount} of ${result.targetCount} check dots measured, " +
                "%.2f cm from them, model ${profile.model.x.terms} and ${profile.model.y.terms}, calculated in $calculation ms".format(result.medianOffsetCm),
        )
        assertEquals("The window of the calibration", window, profile.screen)
        assertEquals("Check dots measured", TargetLayouts.VALIDATION.size, result.validTargetCount)
        assertTrue("The check found ${result.medianOffsetCm} cm between the pointer and the dots", result.medianOffsetCm < CLOSE_CM)
        assertTrue("The saved model misses the point looked at by ${missCm(profile)} cm", missCm(profile) < CLOSE_CM)
        assertFalse("It counts as a quick recalibration", profile.quickRecalibrated)
    }

    @Test
    fun aQuickRecalibrationCorrectsADrift() {
        show(CalibrationMode.QUICK, existing = ::perfectProfile)
        eye.driftX = DRIFT
        val before = missCm(perfectProfile(window))
        assertTrue("The drift of this test moves the pointer by only $before cm", before > 2 * CLOSE_CM)
        start()
        assertPlaces(TargetLayouts.QUICK, dots.follow(TargetLayouts.QUICK.size))
        assertReport()
        screens.assertShown(hasText(text(CalibrationR.string.calibration_report_quick)), "The note that accuracy was not measured again")
        screens.click(text(CalibrationR.string.calibration_save))
        screens.assertShown(hasText(text(CalibrationR.string.calibration_saved)), "The word that it was saved")
        val corrected = profiles.saved.single()
        Log.i(TAG, "TP-INST-15 quick recalibration: a pointer %.2f cm off is %.2f cm off afterwards".format(before, missCm(corrected)))
        assertTrue("The corrected pointer is still ${missCm(corrected)} cm off", missCm(corrected) < CLOSE_CM)
        assertTrue("It does not count as a quick recalibration", corrected.quickRecalibrated)
    }

    @Test
    fun theAccuracyCheckChangesNothing() {
        show(CalibrationMode.CHECK, existing = ::perfectProfile)
        start()
        assertPlaces(TargetLayouts.VALIDATION, dots.follow(TargetLayouts.VALIDATION.size))
        assertReport()
        screens.assertShown(hasText(text(CalibrationR.string.calibration_report_check)), "The note that the calibration was not changed")
        assertFalse("The accuracy check offers to save", exists(CalibrationR.string.calibration_save))
        assertEquals("The accuracy check saved something", emptyList<CalibrationProfile>(), profiles.saved)
    }

    @Test
    fun aCalibrationThatTheEyesDoNotFollowIsCalledThat() {
        eye.staring = { window.pointAt(0.5, 0.5) }
        show(CalibrationMode.FULL)
        start()
        dots.follow(TargetLayouts.CALIBRATION.size)
        awaitDots("The dots that check the calibration")
        dots.follow(TargetLayouts.VALIDATION.size)
        assertReport(poor = true)
        // It is still the person's choice.
        screens.assertShown(hasText(text(CalibrationR.string.calibration_save)) and hasClickAction(), "The button that saves the result")
    }

    @Test
    fun withoutAFaceOrAPictureItSaysWhyAndOffersAnotherTry() {
        show(CalibrationMode.FULL)
        start()
        // Each dot is shown three times before it is given up.
        eye.look(null, TargetLayouts.CALIBRATION.size * 3 * SyntheticEye.FRAMES_PER_DOT + 1)
        screens.assertShown(hasText(text(CalibrationR.string.calibration_failed_targets)), "The reason: the face was not found")
        assertFalse("The app still hides the pointer", dotsShown)
        screens.click(text(CalibrationR.string.calibration_retry))

        // No picture from the camera at all: the dot must not stand there for ever.
        start()
        compose.mainClock.advanceTimeBy(CAMERA_WAIT_MILLIS)
        screens.assertShown(hasText(text(CalibrationR.string.calibration_failed_camera)), "The reason: no camera picture")
        screens.click(text(CalibrationR.string.calibration_retry))
        screens.assertShown(hasText(text(CalibrationR.string.calibration_start)) and hasClickAction(), "The Start button")
    }

    /** The window keeps its size and only the rotation changes; ScreenRotationTest turns the display itself. */
    @Test
    fun whenThePhoneIsFlippedOverItStartsAgain() {
        show(CalibrationMode.FULL)
        start()
        dots.follow(TargetLayouts.CALIBRATION.size / 2)
        val other = DisplayRotation.entries[(window.rotation.ordinal + 2) % DisplayRotation.entries.size]
        compose.runOnIdle { rotation = other }
        screens.assertShown(hasText(text(CalibrationR.string.calibration_start)) and hasClickAction(), "The Start button")
        assertFalse("The app still hides the pointer", dotsShown)

        start()
        dots.follow(TargetLayouts.CALIBRATION.size)
        awaitDots("The dots that check the calibration")
        dots.follow(TargetLayouts.VALIDATION.size)
        assertReport()
        screens.click(text(CalibrationR.string.calibration_save))
        screens.assertShown(hasText(text(CalibrationR.string.calibration_saved)), "The word that it was saved")
        assertEquals("The side that the calibration is for", other, profiles.saved.single().screen.rotation)
    }

    /** Shows the calibration screen alone, with the synthetic eye in place of the camera. */
    private fun show(mode: CalibrationMode, existing: ((ScreenGeometry) -> CalibrationProfile)? = null) {
        shows++
        scenario.onActivity { activity ->
            activity.setContent {
                key(shows) {
                    EyeAccessTheme {
                        var size by remember { mutableStateOf(IntSize.Zero) }
                        val measured = rememberScreenGeometry(size)
                        val screen = measured?.copy(rotation = rotation ?: measured.rotation)
                        if (screen != null) window = screen
                        Box(modifier = Modifier.fillMaxSize().onSizeChanged { size = it }) {
                            CalibrationScreen(
                                gazeTracker = eye,
                                faceTracker = NoFace,
                                cameraView = { modifier, _ -> Box(modifier) },
                                previewMirrored = true,
                                repository = profiles,
                                screen = screen,
                                existing = remember(screen) { screen?.let { existing?.invoke(it) } },
                                mode = mode,
                                appVersion = "test",
                                onBack = {},
                                onSaved = { savedReports++ },
                                onTargetsShown = { dotsShown = it },
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun start() {
        assertFalse("The app hides the pointer before the dots are shown", dotsShown)
        screens.click(text(CalibrationR.string.calibration_start))
        awaitDots("The first dot")
        assertTrue("The app was not told to hide the pointer", dotsShown)
    }

    private fun awaitDots(what: String) =
        screens.awaitNode(hasContentDescription(text(CalibrationR.string.calibration_target_description)), what)

    private fun assertReport(poor: Boolean = false) {
        screens.assertHeading(CalibrationR.string.calibration_report_title)
        assertFalse("The app still hides the pointer, which has to press the buttons of the result", dotsShown)
        assertEquals("Whether it says that the pointer hardly follows the eyes", poor, exists(CalibrationR.string.calibration_report_poor_title))
    }

    private fun assertPlaces(layout: List<TargetPoint>, places: List<ScreenPoint>) {
        layout.map { it.on(window) }.zip(places).forEachIndexed { index, (meant, drawn) ->
            assertTrue("Dot ${index + 1} is drawn at $drawn, but the calculation takes it to be at $meant", DotFollower.distance(meant, drawn) <= DotFollower.PLACE_TOLERANCE_PX)
        }
    }

    /** How far from the point looked at [profile] puts the pointer, on average over a few points, in cm. */
    private fun missCm(profile: CalibrationProfile): Double =
        listOf(0.3 to 0.3, 0.5 to 0.5, 0.7 to 0.4, 0.4 to 0.7).map { (fx, fy) ->
            val point = window.pointAt(fx, fy)
            window.distanceCm(point, GazeModelEvaluator.predict(profile.model, eye.features(point, noise = 0.0))!!)
        }.average()

    /** A calibration that knows the synthetic eye exactly, as long as the eye does not drift. */
    private fun perfectProfile(window: ScreenGeometry): CalibrationProfile {
        fun axis(coefficients: List<Double>) = AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), coefficients, 1.0)
        return fixtureProfile(window).copy(
            model = GazeModel(
                IrisPoint.CENTRE,
                x = axis(listOf(window.widthPx / 2.0, -window.widthPx / SyntheticEye.IRIS_TRAVEL_U, 0.0)),
                y = axis(listOf(window.heightPx / 2.0, 0.0, window.heightPx / SyntheticEye.IRIS_TRAVEL_V)),
            ),
        )
    }

    private fun text(id: Int): String = screens.text(id)

    private fun exists(id: Int): Boolean = compose.onAllNodes(hasText(text(id))).fetchSemanticsNodes().isNotEmpty()

    /** The first page shows the camera picture's advice; this test has no camera picture. */
    private object NoFace : FaceTracker {
        override val status = MutableStateFlow(TrackingStatus(TrackingState.STARTING))
        override val frames = MutableStateFlow<TrackedFrame?>(null)
        override val diagnostics = MutableStateFlow<TrackingDiagnostics?>(null)
        override val preferredDelegate = MutableStateFlow(ProcessingDelegate.CPU)
        override fun setPreferredDelegate(delegate: ProcessingDelegate) = Unit
        override fun resetDiagnostics() = Unit
    }

    private class ProfilesInMemory : CalibrationRepository {
        val saved = mutableListOf<CalibrationProfile>()
        override val profiles = MutableStateFlow(StoredProfiles.EMPTY)
        override suspend fun save(profile: CalibrationProfile) { saved += profile }
        override suspend fun remove(rotation: DisplayRotation) = Unit
        override suspend fun clear() = Unit
    }

    private companion object {
        const val TAG = "EyeAccessTest"

        /** Moves the pointer by a fifth of the screen's width. */
        const val DRIFT = 0.04

        /** Good for a synthetic eye with this noise. People are far less accurate. */
        const val CLOSE_CM = 0.4

        /** The screen gives up after 10 seconds without a frame. */
        const val CAMERA_WAIT_MILLIS = 10_500L
    }
}
