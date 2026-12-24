package eyeaccess.releasecheck

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * From the camera to a selection without a touch, in the release build: the face of the still
 * portrait, the direction of its head, the pointer, and the dwell that opens what lies under the
 * pointer (TP-REL-03, TP-INST-11).
 *
 * It begins with eye control turned off, as someone does for whom eye gaze does not work. Setting up
 * head control must turn it on again, because there is no pointer without it (ADR-022).
 *
 * This is head control, not eye tracking, and a picture never moves: the pointer rests in the middle
 * of the screen, because that is where head control puts a head that stays as it was when its centre
 * was set. The test shows that the parts work together in the release build. It says nothing about
 * how well a person can aim.
 */
@RunWith(AndroidJUnit4::class)
class HeadControlTest : ReleaseTest() {

    @Test
    fun aHeadThatHoldsStillOpensWhatLiesInTheMiddleOfTheScreen() {
        assumeTrue("It needs a face before the camera", InstrumentationRegistry.getArguments().getString("portrait") == "true")
        startAtHome()
        openFromHome("home_settings", "settings_title")
        val eyeControl = app.texts["settings_eye_control"]
        app.click(eyeControl)
        app.click(app.texts["settings_eye_control_turn_off"])
        app.awaitCondition("eye control to be off") { !app.isOn(eyeControl) }
        app.click(app.texts["settings_controls"])
        app.awaitHeading(app.texts["controls_title"])
        val eyeControlIsOff = app.texts["controls_eye_control_off_title"]
        app.find("the note that eye control is off") { app.shown(eyeControlIsOff) }

        app.click(app.texts["controls_pointer_head"])
        app.awaitHeading(app.texts["head_title"])
        allowCamera()
        app.click(app.texts["head_capture"])
        // With the centre there is a pointer, and with the pointer the pause button. A paused pointer
        // selects nothing, so the rest of the setup can be done by touch, as a helper would do it.
        app.touch(app.await("the pause button of head control", CAMERA_TIMEOUT_MILLIS) { app.described(app.texts["gaze_pause_head_description"]) })
        val resume = app.texts["gaze_resume_head_description"]
        app.await("the button that resumes head control") { app.described(resume) }
        app.click(app.texts["head_keep"])
        app.find("the words that head control is on") { app.shown(app.texts["head_status_done"]) }
        assertFalse("The app still asks whether to keep head control", app.shows(app.texts["head_keep"]))

        back()
        app.awaitHeading(app.texts["controls_title"])
        assertTrue("Head control is not chosen", app.isOn(app.texts["controls_pointer_head"]))
        app.toTop()
        assertFalse("Control methods still says that eye control is off", app.shows(eyeControlIsOff))
        back()
        app.awaitHeading(app.texts["settings_title"])
        assertTrue("Setting up head control did not turn eye control on", app.isOn(eyeControl))
        back()
        awaitHome()

        app.toTop()
        app.clickDescription(resume)
        app.settle()
        Screenshots.save("en-23-head-pointer")
        val opened = openedByThePointer()
        app.settle()
        Screenshots.save("en-24-opened-by-the-head-pointer")
        report("head", "with eye control off before, its setup gave a pointer, which opened \"$opened\" without a touch")
        // Nothing holds the pointer back now, so the app must not stay open.
        app.stop()
    }

    /**
     * Waits until the pointer has opened another screen, and returns that screen's heading. Home begins
     * with notices, in which nothing can be selected, so the test scrolls on. It touches nothing else.
     */
    private fun openedByThePointer(): String {
        val home = app.texts["app_name"]
        do {
            val deadline = SystemClock.uptimeMillis() + PATIENCE_MILLIS
            while (SystemClock.uptimeMillis() < deadline) {
                app.heading()?.takeIf { it != home }?.let { return it }
                SystemClock.sleep(POLL_MILLIS)
            }
        } while (app.pageDown())
        throw AssertionError("The pointer opened nothing on any page of Home. The screen shows:\n${app.screen()}")
    }

    private companion object {
        /** Several times the dwell time, for a slow emulator. */
        const val PATIENCE_MILLIS = 8_000L
        const val POLL_MILLIS = 200L
    }
}
