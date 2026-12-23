package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * The camera and MediaPipe in the release build, with the emulator's front camera: Android's own
 * permission question, frames through CameraX and the face model, and the camera closed when the app
 * leaves the screen. The emulator's camera shows a drawn pattern and no face, so the app must say
 * that it finds none: this shows that the pipeline runs, not that eye tracking works.
 */
@RunWith(AndroidJUnit4::class)
class CameraTest : ReleaseTest() {

    @Test
    fun framesAreProcessedOnTheDeviceAndTheCameraStopsWithTheScreen() {
        assumeTrue("This device has no front camera", "Facing: Front" in shell("dumpsys media.camera") || "FRONT" in shell("dumpsys media.camera"))
        startAtHome()
        openFromHome("home_camera_setup", "camera_setup_title")
        assertTrue("The camera is in use before anyone allowed it:\n${cameraClients()}", APP_ID !in cameraClients())
        app.click(app.texts["permission_allow"])
        val allow = app.await("Android's permission question") { app.device.findObject(By.res(ALLOW_BUTTON)) }
        Screenshots.save("en-16-permission")
        allow.click()
        app.settle()

        app.awaitCondition("the app using the camera", CAMERA_TIMEOUT_MILLIS) { APP_ID in cameraClients() }
        app.awaitCondition("\"Face not found\", because the emulator shows no face", CAMERA_TIMEOUT_MILLIS) { app.shows(app.texts["status_face_lost"]) }
        Screenshots.save("en-17-camera-setup-allowed")
        app.click(app.texts["tester_toggle"])
        app.awaitCondition("$ENOUGH_FRAMES processed frames", CAMERA_TIMEOUT_MILLIS) { processedFrames() >= ENOUGH_FRAMES }

        // TP-PRIV-03 asks for a session of ten minutes; the script says how long this one lasts.
        val seconds = InstrumentationRegistry.getArguments().getString("cameraSeconds")?.toLong() ?: SHORT_SESSION_SECONDS
        val before = processedFrames()
        rest(seconds)
        val processed = processedFrames() - before
        assertTrue("Only $processed frames were processed in $seconds s:\n${app.screen()}", processed >= seconds * MIN_FRAMES_PER_SECOND)
        report("camera", "session of $seconds s: $processed more frames processed")
        for (name in listOf("tester_processor", "tester_gpu_fallback", "tester_analysis_size", "tester_frame_rates", "tester_latency", "tester_frames")) {
            measurement(name)?.let { report("camera", it) }
        }

        app.device.pressHome()
        app.awaitCondition("the camera closed while EyeAccess is not on the screen", CAMERA_TIMEOUT_MILLIS) { APP_ID !in cameraClients() }
        report("camera", "closed after leaving the app")
    }

    /** The last number but one of "Frames: received …, processed 4, dropped 5", or 0 if it is not shown. */
    private fun processedFrames(): Int {
        val numbers = measurement("tester_frames")?.let { text -> Regex("\\d+").findAll(text).map { it.value.toInt() }.toList() }.orEmpty()
        return numbers.getOrElse(PROCESSED) { 0 }
    }

    /** A line of the tester measurements, which may be further down the screen. */
    private fun measurement(name: String): String? {
        val beginning = app.texts.beginning(name)
        app.textStarting(beginning)?.let { return it }
        while (app.pageDown()) app.textStarting(beginning)?.let { return it }
        app.toTop()
        return app.textStarting(beginning)
    }

    /** The part of Android's camera report that names the apps which have a camera open. */
    private fun cameraClients(): String =
        shell("dumpsys media.camera").substringAfter("Active Camera Clients:", "").substringBefore("Allowed user IDs")

    private companion object {
        const val CAMERA_TIMEOUT_MILLIS = 120_000L
        const val ENOUGH_FRAMES = 20
        const val SHORT_SESSION_SECONDS = 20L

        /** Far below what a phone does: an emulator without a graphics processor is slow. */
        const val MIN_FRAMES_PER_SECOND = 1
        const val PROCESSED = 3

        /** The button's name differs between Android versions. */
        val ALLOW_BUTTON: Pattern = Pattern.compile(".*:id/permission_allow(_foreground_only)?_button")
    }
}
