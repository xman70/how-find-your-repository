package eyeaccess.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.TrackingDiagnostics
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.TrackingStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import eyeaccess.feature.calibration.R as CalibrationR
import eyeaccess.feature.settings.R as SettingsR

/**
 * The camera setup screen on an emulator (Phase 2):
 * - TEST_PLAN TP-INST-04 (the part an instrumented test can reach): without the permission the
 *   screen explains why and offers the request, and the camera does not start;
 * - TP-INST-05: the camera runs only while the screen is shown and the app is visible;
 * - TP-PRIV-03 (short version): after a session, the app's storage holds no image and no
 *   frame-sized file;
 * - the pipeline itself: camera frames reach the face model and come back as results;
 * - Phase 3: calibration starts with the positioning check of camera setup (ARCHITECTURE §8
 *   step 1), and leaving it stops the camera.
 * - Phase 4 (ADR-022): with a calibration, the background session runs the camera on every
 *   screen; turning eye control off in Settings stops it, after a warning, and keeps the
 *   calibration.
 * - TP-INST-14 (ADR-022): the screen stays on while the camera follows the eyes or the head.
 *
 * Granting the permission cannot be undone inside the test (revoking it ends the app's
 * process, and with it the test), so the steps run in name order and the step without the
 * permission comes first. Measurements are written to logcat with the tag [TAG]; CI prints
 * those lines. They are counts and times only.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class CameraSetupTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    /** For failure reports only: the activity's lifecycle state when the tracker does not stop. */
    private var activity: WeakReference<MainActivity> = WeakReference(null)

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val screens: ScreenDriver by lazy { ScreenDriver(compose, context) }

    @Before
    fun startFromAFreshInstall() {
        runBlocking {
            container.dataEraser.deleteAllData()
            withTimeout(ScreenDriver.TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
        }
    }

    @After
    fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun cameraGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun grantCamera() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        screens.awaitCondition("the camera permission to be granted") { cameraGranted() }
    }

    private fun openCameraSetup() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = WeakReference(it) }
        compose.waitForIdle()
        screens.assertHeading(R.string.onboarding_title)
        screens.click(screens.text(R.string.onboarding_continue))
        screens.click(screens.text(R.string.home_camera_setup))
        screens.assertHeading(CalibrationR.string.camera_setup_title)
    }

    private val status: TrackingStatus get() = container.faceTracker.status.value
    private val diagnostics: TrackingDiagnostics? get() = container.faceTracker.diagnostics.value

    private fun describe(diagnostics: TrackingDiagnostics?): String {
        if (diagnostics == null) return "no diagnostics"
        val s = diagnostics.statistics
        return "delegate=${diagnostics.delegate} gpuFallback=${diagnostics.gpuFallbackReason} modelFailure=${diagnostics.modelFailure} " +
            "analysis=${diagnostics.analysisWidth}x${diagnostics.analysisHeight} " +
            "frames camera=${s.cameraFrames} skipped=${s.skippedFrames} submitted=${s.submittedFrames} " +
            "processed=${s.processedFrames} dropped=${s.droppedFrames} facePresent=${s.facePresentFrames} " +
            "fps camera=${s.cameraFpsMedian} processed=${s.processedFpsMedian} " +
            "latencyMs median=${s.latencyMedianMillis} p95=${s.latencyP95Millis} max=${s.latencyMaxMillis} " +
            "thermal=${diagnostics.thermal}"
    }

    @Test
    fun step1_withoutThePermissionTheScreenExplainsAndTheCameraStaysOff() {
        assumeTrue(
            "CAMERA was already granted when the test started (an install can grant runtime permissions), " +
                "and it cannot be revoked without ending the test process",
            !cameraGranted(),
        )
        openCameraSetup()
        val allow = screens.text(CalibrationR.string.permission_allow)
        screens.assertShown(hasText(allow) and hasClickAction(), "Control \"$allow\"")
        val helpers = screens.text(CalibrationR.string.permission_caregiver_title)
        screens.assertShown(hasText(helpers), "Card \"$helpers\"")
        assertEquals(TrackingStatus.STOPPED, status)
    }

    @Test
    fun step2_theCameraRunsOnlyWhileTheScreenIsShownAndNothingIsStored() {
        grantCamera()
        openCameraSetup()
        screens.awaitCondition("the tracker to start") { status.state != TrackingState.STOPPED }

        // A session of a set length (TP-PRIV-03 asks for 10 minutes on a device; CI uses 20 s).
        val seconds = InstrumentationRegistry.getArguments().getString(SESSION_SECONDS_ARGUMENT)?.toLongOrNull() ?: 20L
        Thread.sleep(seconds * 1_000L)
        val measured = diagnostics
        Log.i(TAG, "session of $seconds s: status=$status ${describe(measured)}")

        // In the background the camera stops and no frames are analysed (TP-INST-05).
        scenario.moveToState(Lifecycle.State.CREATED)
        awaitStop("in the background")
        Thread.sleep(BACKGROUND_CHECK_MILLIS)
        assertEquals("The tracker restarted while the app was in the background", TrackingStatus.STOPPED, status)
        assertNull("Diagnostics were published while the app was in the background", diagnostics)

        // Back in the foreground it starts again, and leaving the screen stops it.
        scenario.moveToState(Lifecycle.State.RESUMED)
        screens.awaitCondition("the tracker to restart in the foreground") { status.state != TrackingState.STOPPED }
        Espresso.pressBack()
        compose.waitForIdle()
        awaitStop("after leaving the screen")

        assertNoImagesStored(measured)
    }

    @Test
    fun step3_cameraFramesReachTheFaceModel() {
        grantCamera()
        openCameraSetup()
        screens.awaitCondition("camera frames or a camera error", FRAME_TIMEOUT_MILLIS) {
            (diagnostics?.statistics?.cameraFrames ?: 0L) > 0L || status.state == TrackingState.ERROR
        }
        val firstLook = diagnostics
        Log.i(TAG, "first frames: status=$status ${describe(firstLook)}")
        assumeTrue(
            "This emulator's front camera delivered no frames (status $status), so the face model could not be exercised",
            (firstLook?.statistics?.cameraFrames ?: 0L) > 0L,
        )

        screens.awaitCondition("the face model to return results", FRAME_TIMEOUT_MILLIS) {
            (diagnostics?.statistics?.processedFrames ?: 0L) > 0L
        }
        val result = diagnostics
        Log.i(TAG, "results: status=$status ${describe(result)}")
        assertNotNull(result)
        val statistics = result!!.statistics
        assertNotNull("No face model is loaded", result.delegate)
        assertTrue("More results than submitted frames", statistics.processedFrames + statistics.droppedFrames <= statistics.submittedFrames)
        assertTrue("More submitted and skipped frames than camera frames", statistics.submittedFrames + statistics.skippedFrames <= statistics.cameraFrames)
        val width = result.analysisWidth
        val height = result.analysisHeight
        assertTrue("No analysis size was recorded", width != null && height != null && width > 0 && height > 0)
        assertTrue("The status is not a tracking state: $status", status.state in setOf(TrackingState.TRACKING, TrackingState.FACE_LOST, TrackingState.STARTING))
    }

    @Test
    fun step4_calibrationStartsWithThePositioningCheckAndBackStopsTheCamera() {
        grantCamera()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = WeakReference(it) }
        compose.waitForIdle()
        screens.assertHeading(R.string.onboarding_title)
        screens.click(screens.text(R.string.onboarding_continue))
        screens.click(screens.text(R.string.home_calibrate))
        screens.assertHeading(CalibrationR.string.calibration_title)

        val hint = screens.text(CalibrationR.string.calibration_position_hint)
        screens.assertShown(hasText(hint), "Text \"$hint\"")
        val start = screens.text(CalibrationR.string.calibration_start)
        screens.assertShown(hasText(start) and hasClickAction() and isEnabled(), "Enabled control \"$start\"")
        val tester = screens.text(CalibrationR.string.tester_toggle)
        assertTrue(
            "The calibration intro shows the tester tools. Screen:\n${screens.screen()}",
            compose.onAllNodes(hasText(tester)).fetchSemanticsNodes().isEmpty(),
        )
        screens.awaitCondition("the intro's preview to start the tracker") { status.state != TrackingState.STOPPED }

        Espresso.pressBack()
        compose.waitForIdle()
        val home = screens.text(R.string.home_settings)
        screens.assertShown(hasText(home) and hasClickAction(), "Home control \"$home\"")
        awaitStop("after leaving calibration")
    }

    /**
     * With a calibration for this window and the camera allowed, the background session runs the
     * camera on every screen. Turning eye control off asks first, then stops the camera, hides
     * the pause button and keeps the calibration; turning it on starts the camera again.
     *
     * The calibration is a test fixture saved directly to the repository: the emulators have no
     * front camera and show no face, so its numbers are never used to point anywhere.
     */
    @Test
    fun step5_turningEyeControlOffStopsTheBackgroundCamera() {
        grantCamera()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = WeakReference(it) }
        compose.waitForIdle()
        screens.assertHeading(R.string.onboarding_title)
        screens.click(screens.text(R.string.onboarding_continue))
        screens.awaitCondition("the window to be measured") { container.screenGeometry.value != null }
        val window = container.screenGeometry.value!!
        runBlocking { container.calibrationRepository.save(fixtureProfile(window)) }
        screens.awaitCondition("the background session to start the tracker") { status.state != TrackingState.STOPPED }
        val pause = screens.text(R.string.gaze_pause)
        screens.assertShown(hasText(pause) and hasClickAction(), "The pause button")

        screens.click(screens.text(R.string.home_settings))
        screens.assertHeading(SettingsR.string.settings_title)
        val toggle = screens.text(SettingsR.string.settings_eye_control)
        screens.click(toggle)
        val warning = screens.text(SettingsR.string.settings_eye_control_off_title)
        screens.assertShown(hasText(warning), "The warning \"$warning\"")
        assertTrue("Eye control went off before the warning was answered", container.settings.value?.eyeControlEnabled == true)
        screens.click(screens.text(SettingsR.string.settings_eye_control_turn_off))
        // The camera stops when the app recomposes with the stored setting; awaitStop does not
        // drive Compose, so the setting is awaited and composed first.
        screens.awaitCondition("the setting to be stored") { container.settings.value?.eyeControlEnabled == false }
        compose.waitForIdle()
        awaitStop("after eye control was turned off")
        assertTrue(
            "The pause button is still shown. Screen:\n${screens.screen()}",
            compose.onAllNodes(hasText(pause)).fetchSemanticsNodes().isEmpty(),
        )
        val kept = runBlocking { container.calibrationRepository.profiles.first() }.forScreen(window)
        assertNotNull("The calibration was not kept", kept)

        // Turning it on needs no question.
        screens.click(toggle)
        screens.awaitCondition("the setting to be stored") { container.settings.value?.eyeControlEnabled == true }
        screens.awaitCondition("the background session to start the tracker again") { status.state != TrackingState.STOPPED }
        screens.assertShown(hasText(pause) and hasClickAction(), "The pause button again")
    }

    /**
     * TEST_PLAN TP-INST-14 (ADR-022). To Android, a selection with the eyes or the head is no use of
     * the phone, so the app itself must keep the screen on while there is a pointer, also a paused
     * one. Without a pointer the screen goes dark as in any other app. The release check watches a
     * screen that nobody touches; this test looks at what the app asks for.
     */
    @Test
    fun step6_theScreenStaysOnWhileThereIsAPointer() {
        grantCamera()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = WeakReference(it) }
        compose.waitForIdle()
        screens.assertHeading(R.string.onboarding_title)
        screens.click(screens.text(R.string.onboarding_continue))
        screens.awaitCondition("the window to be measured") { container.screenGeometry.value != null }
        assertFalse("The screen is kept on although nothing follows the eyes yet", keepsScreenOn())

        runBlocking { container.calibrationRepository.save(fixtureProfile(container.screenGeometry.value!!)) }
        screens.awaitCondition("the screen to be kept on while there is a pointer") { keepsScreenOn() }

        // Camera setup keeps it on as well, and leaving it must not end that for the pointer.
        screens.click(screens.text(R.string.home_camera_setup))
        screens.assertHeading(CalibrationR.string.camera_setup_title)
        assertTrue("The screen may go dark during Camera setup", keepsScreenOn())
        Espresso.pressBack()
        compose.waitForIdle()
        val settings = screens.text(R.string.home_settings)
        screens.assertShown(hasText(settings) and hasClickAction(), "Home control \"$settings\"")
        assertTrue("The screen may go dark after Camera setup", keepsScreenOn())

        // A paused pointer waits to be resumed without a touch.
        screens.click(screens.text(R.string.gaze_pause))
        val resume = screens.text(R.string.gaze_resume)
        screens.assertShown(hasText(resume) and hasClickAction(), "The resume button")
        assertTrue("The screen may go dark while the pointer is paused", keepsScreenOn())

        runBlocking { container.settingsRepository.update { it.copy(eyeControlEnabled = false) } }
        screens.awaitCondition("the screen to be left to Android after eye control was turned off") { !keepsScreenOn() }
    }

    /** Whether a view of the activity asks Android to keep the screen on, which it does while the window is visible. */
    private fun keepsScreenOn(): Boolean {
        var asked = false
        scenario.onActivity { asked = asksToKeepScreenOn(it.window.decorView) }
        return asked
    }

    private fun asksToKeepScreenOn(view: View): Boolean =
        view.keepScreenOn || (view is ViewGroup && (0 until view.childCount).any { asksToKeepScreenOn(view.getChildAt(it)) })

    /**
     * Waits for the tracker to stop and logs how long that took. If it has not stopped within
     * [ScreenDriver.TIMEOUT_MILLIS], logs what the app was doing (the activity's lifecycle state,
     * whether the main thread responds, the stacks of the main, camera and analysis threads),
     * keeps waiting up to [LATE_STOP_MILLIS] to tell a late stop from a missing one, and fails.
     *
     * It only polls and does not drive Compose, so that a blocked main thread is reported rather
     * than waited on. A stop that follows a recomposition (step 5) is therefore composed first,
     * with [ScreenDriver] or `compose.waitForIdle()`.
     */
    private fun awaitStop(where: String) {
        val start = System.nanoTime()
        fun elapsedMillis() = (System.nanoTime() - start) / 1_000_000L
        while (status != TrackingStatus.STOPPED && elapsedMillis() < ScreenDriver.TIMEOUT_MILLIS) Thread.sleep(POLL_MILLIS)
        if (status == TrackingStatus.STOPPED) {
            Log.i(TAG, "stopped $where after ${elapsedMillis()} ms")
            return
        }
        val report = buildString {
            appendLine("not stopped $where after ${elapsedMillis()} ms: status=$status; ${mainThreadReport()}")
            append(threadStacks())
        }
        report.lineSequence().forEach { Log.i(TAG, it) }
        while (status != TrackingStatus.STOPPED && elapsedMillis() < LATE_STOP_MILLIS) Thread.sleep(POLL_MILLIS)
        val outcome = if (status == TrackingStatus.STOPPED) {
            "it stopped late, after ${elapsedMillis()} ms"
        } else {
            "it had not stopped after ${elapsedMillis()} ms (status $status)"
        }
        Log.i(TAG, "$where: $outcome")
        fail("The tracker did not stop $where within ${ScreenDriver.TIMEOUT_MILLIS} ms; $outcome.\n$report")
    }

    /** Whether the main thread runs a posted task within 2 s, and the activity's lifecycle state it sees. */
    private fun mainThreadReport(): String {
        val done = CountDownLatch(1)
        var state: Lifecycle.State? = null
        val posted = System.nanoTime()
        Handler(Looper.getMainLooper()).post {
            state = activity.get()?.lifecycle?.currentState
            done.countDown()
        }
        return if (done.await(2, TimeUnit.SECONDS)) {
            "main thread responded in ${(System.nanoTime() - posted) / 1_000_000L} ms; activity lifecycle $state"
        } else {
            "main thread did not respond within 2000 ms"
        }
    }

    /** Stack traces of the main thread and of the camera, analysis and coroutine threads. */
    private fun threadStacks(): String = Thread.getAllStackTraces().entries
        .filter { (thread, _) ->
            thread.name == "main" || thread.name.startsWith("EyeAccess") ||
                thread.name.contains("camera", ignoreCase = true) || thread.name.startsWith("DefaultDispatcher")
        }
        .sortedBy { it.key.name }
        .joinToString("\n") { (thread, frames) ->
            "thread ${thread.name} (${thread.state}):\n" + frames.take(STACK_DEPTH).joinToString("\n") { "    at $it" }
        }

    /**
     * TEST_PLAN TP-PRIV-03: no file in the app's storage starts like an image or video, and no
     * file has the size of a raw camera frame.
     */
    private fun assertNoImagesStored(measured: TrackingDiagnostics?) {
        val sizes = frameSizes(measured?.analysisWidth ?: 640, measured?.analysisHeight ?: 480)
        val roots = listOfNotNull(context.dataDir, context.externalCacheDir, context.getExternalFilesDir(null)).distinct()
        val findings = mutableListOf<String>()
        var scanned = 0
        for (root in roots) {
            root.walkTopDown().filter(File::isFile).forEach { file ->
                scanned++
                val kind = imageKind(file)
                when {
                    kind != null -> findings += "${file.path}: $kind"
                    file.length() in sizes -> findings += "${file.path}: ${file.length()} bytes, the size of a camera frame"
                }
            }
        }
        Log.i(TAG, "storage audit: $scanned files scanned in ${roots.size} directories, ${findings.size} findings")
        assertTrue("Image data found in the app's storage (TP-PRIV-03):\n${findings.joinToString("\n")}", findings.isEmpty())
    }

    private fun frameSizes(width: Int, height: Int): Set<Long> {
        val pixels = width.toLong() * height
        return setOf(pixels * 4, pixels * 3, pixels * 3 / 2, pixels)
    }

    /** The image or video format [file] starts with, or null. */
    private fun imageKind(file: File): String? {
        val header = ByteArray(16)
        val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(-1)
        if (read < 4) return null
        fun bytes(vararg values: Int) = values.withIndex().all { (i, v) -> header[i] == v.toByte() }
        fun ascii(offset: Int, text: String) = read >= offset + text.length &&
            text.withIndex().all { (i, c) -> header[offset + i] == c.code.toByte() }
        return when {
            bytes(0xFF, 0xD8, 0xFF) -> "JPEG"
            bytes(0x89, 0x50, 0x4E, 0x47) -> "PNG"
            ascii(0, "GIF8") -> "GIF"
            ascii(0, "RIFF") && ascii(8, "WEBP") -> "WebP"
            ascii(4, "ftyp") -> "ISO media (HEIF, AVIF or MP4)"
            bytes(0x49, 0x49, 0x2A, 0x00) || bytes(0x4D, 0x4D, 0x00, 0x2A) -> "TIFF"
            ascii(0, "BM") && read >= 6 && littleEndianInt(header, 2) == file.length() -> "BMP"
            else -> null
        }
    }

    private fun littleEndianInt(bytes: ByteArray, offset: Int): Long =
        (0 until 4).fold(0L) { value, i -> value or ((bytes[offset + i].toLong() and 0xFF) shl (8 * i)) }

    private companion object {
        const val TAG = "EyeAccessTest"
        const val SESSION_SECONDS_ARGUMENT = "eyeaccessSessionSeconds"
        const val BACKGROUND_CHECK_MILLIS = 2_000L
        const val FRAME_TIMEOUT_MILLIS = 30_000L
        const val LATE_STOP_MILLIS = 60_000L
        const val POLL_MILLIS = 50L
        const val STACK_DEPTH = 40
    }
}
