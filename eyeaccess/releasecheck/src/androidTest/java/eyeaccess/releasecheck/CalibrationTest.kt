package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A whole eye-control calibration in the release build: its first page with the camera picture, the
 * dots with the camera in the background, the calculation, and what the app says at the end
 * (TP-REL-03, TP-INST-15).
 *
 * The emulator's own camera pattern has no face, and the app must say that this is why it has no
 * result. With `portrait=true` a still portrait is in front of the camera. A picture does not look at
 * the dots. So the app must say that no eye movements could be measured, or that the pointer hardly
 * follows the eyes; anything else would be a result that is not true. A result can be saved all the
 * same, and it must still be there after a restart.
 *
 * What a calibration is worth for a person, only the pilots can tell (Gates G2 and G3).
 */
@RunWith(AndroidJUnit4::class)
class CalibrationTest : ReleaseTest() {

    @Test
    fun aCalibrationRunsToItsEndAndSaysWhatItIsWorth() {
        assumeFrontCamera()
        startAtHome()
        openFromHome("home_calibrate", "calibration_title")
        allowCamera()
        awaitStatus(if (portrait) listOf("status_tracking", "status_ready") else listOf("status_face_lost"))
        app.click(app.texts["calibration_start"])
        val dot = app.texts["calibration_target_description"]
        app.await("the first dot") { app.all(By.desc(dot)).firstOrNull() }
        Screenshots.save("en-25-calibration-dot")

        val end = app.await("the end of the calibration", DOTS_TIMEOUT_MILLIS) {
            listOf("calibration_report_title", "calibration_retry").firstOrNull { app.shows(app.texts[it]) }
        }
        app.settle()
        if (end == "calibration_retry") {
            val reason = REASONS.firstOrNull { app.shows(app.texts[it]) }
            assertTrue("The app gives no reason:\n${app.screen()}", reason != null)
            report("calibration", "no result: ${app.texts[reason!!]}")
            val expected = if (portrait) "calibration_failed_variation" else "calibration_failed_targets"
            assertTrue("Not the reason that is true here:\n${app.screen()}", reason == expected)
            inspect("26-calibration-without-a-result")
        } else {
            assertTrue("A result without a face:\n${app.screen()}", portrait)
            for (name in NUMBERS) report("calibration", app.find("the number called $name") { app.textStarting(app.texts[name]) })
            app.toTop()
            val poor = app.texts["calibration_report_poor_title"]
            app.find("the words \"$poor\", because a picture does not look at the dots") { app.shown(poor) }
            app.toTop()
            inspect("26-calibration-result")
            saveAndFindAgain()
        }
        assertAccessible()
    }

    /** Saves the result, and looks for it after the app has been ended and started again. */
    private fun saveAndFindAgain() {
        app.click(app.texts["calibration_save"])
        // From now on there is a pointer. It may press Back itself, and then Home is in front.
        val saved = app.texts["calibration_saved"]
        app.awaitCondition("the words that the calibration is saved") { app.shows(saved) || app.showsHeading(app.texts["app_name"]) }
        // Without the camera there is no pointer that could open something meanwhile.
        shell("pm revoke $APP_ID android.permission.CAMERA")
        app.stop()
        app.start()
        awaitHome()
        for (name in listOf("home_quick_calibrate", "home_check_accuracy")) {
            app.find("the button \"${app.texts[name]}\", which needs a saved calibration") { app.shown(app.texts[name]) }
        }
        report("calibration", "saved, and still there after the app was started again")
    }

    /** Waits until the first page, which is longer than the screen, says one of [names] about the face. */
    private fun awaitStatus(names: List<String>) {
        app.awaitCondition("the status ${names.joinToString(" or ") { "\"${app.texts[it]}\"" }}", CAMERA_TIMEOUT_MILLIS) {
            val seen = names.any { app.shows(app.texts[it]) }
            if (!seen && !app.pageDown()) app.toTop()
            seen
        }
    }

    private companion object {
        /** Without a face each of the nine dots is shown three times for 1.5 seconds, before a slow calculation. */
        const val DOTS_TIMEOUT_MILLIS = 180_000L
        val REASONS = listOf(
            "calibration_failed_targets", "calibration_failed_variation", "calibration_failed_validation", "calibration_failed_camera",
            "calibration_failed_numerical",
        )
        val NUMBERS = listOf(
            "calibration_report_accuracy", "calibration_report_precision", "calibration_report_loss", "calibration_report_targets",
            "calibration_report_pitch",
        )
    }
}
