package eyeaccess.releasecheck

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TEST_PLAN TP-REL-03 and TP-REL-06: every screen that can be reached by touch without a
 * calibration opens in the release build, in both languages, and passes the Accessibility Test
 * Framework. The browser is left out, because the device's network traffic is counted while these
 * tests run (TP-PRIV-04 a); BrowserTest covers it.
 *
 * Passing does not show that EyeAccess is accessible to its intended users.
 */
@RunWith(AndroidJUnit4::class)
class ScreensTest : ReleaseTest() {

    @Test
    fun everyScreenOpensInEnglishAndPassesTheAccessibilityChecks() {
        app.reset()
        val start = app.start()
        app.awaitHeading(app.texts["onboarding_title"], AppDriver.START_TIMEOUT_MILLIS)
        report("first-start", start.lines().filter { ":" in it }.joinToString(", ") { it.trim() })
        inspect("01-welcome")
        app.click(app.texts["onboarding_continue"])
        awaitHome()
        visitEveryScreen()
        assertAccessible()
    }

    /**
     * The app's own language setting shows EyeAccess in Greek on a phone set to English. Google Play
     * leaves out the languages that are not in the phone's settings unless the App Bundle keeps
     * them together (ADR-049); this is the check that Greek was delivered.
     */
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
    @Test
    fun everyScreenOpensInGreekAndPassesTheAccessibilityChecks() {
        startAtHome()
        openFromHome("home_settings", "settings_title")
        app.click(app.texts["settings_language_greek"])
        app.texts = AppTexts.load(AppTexts.GREEK)
        app.awaitHeading(app.texts["settings_title"])

        // Android keeps the choice for the next start.
        app.stop()
        app.start()
        awaitHome()
        // The heading is the app's name in both languages, so a text shows the language.
        app.find("Home in Greek after a restart") { app.shown(app.texts["home_settings"]) }
        app.toTop()
        visitEveryScreen()

        openFromHome("home_settings", "settings_title")
        app.click(app.texts["settings_language_phone"])
        app.texts = AppTexts.load(AppTexts.ENGLISH)
        app.awaitHeading(app.texts["settings_title"])
        assertAccessible()
    }

    private fun visitEveryScreen() {
        inspect("02-home")
        visit("home_camera_setup", "camera_setup_title", "03-camera-setup")
        visit("home_calibrate", "calibration_title", "04-calibration")
        openFromHome("home_keyboard_practice", "practice_title")
        inspect("05-try-the-keyboard")
        visitKeyboard()
        back()
        awaitHome()
        visit("home_typing_test", "typing_title", "06-typing-test")
        visit("home_privacy", "privacy_title", "07-privacy")
        visit("home_about", "about_title", "08-about")
        visitNotices()

        openFromHome("home_settings", "settings_title")
        inspect("09-settings")
        app.click(app.texts["settings_controls"])
        app.awaitHeading(app.texts["controls_title"])
        inspect("10-control-methods")

        app.click(app.texts["controls_head_setup"])
        app.awaitHeading(app.texts["head_title"])
        inspect("11-head-control")
        app.click(app.texts["head_close"])
        app.awaitHeading(app.texts["controls_title"])

        app.click(app.texts["controls_gesture_off"])
        app.awaitHeading(app.texts["gesture_title"])
        inspect("12-facial-gesture-switch")
        app.click(app.texts["gesture_close"])
        app.awaitHeading(app.texts["controls_title"])

        // Quick answers are on Home once they are turned on.
        if (!app.isOn(app.texts["controls_quick"])) app.click(app.texts["controls_quick"])
        back()
        app.awaitHeading(app.texts["settings_title"])
        back()
        awaitHome()
        openFromHome("home_quick_answers", "quick_title")
        inspect("13-quick-answers")
        app.click(app.texts["quick_back"])
        awaitHome()
    }

    /** The gaze keyboard, which starts in the app's language, with a word begun so that it suggests some. */
    private fun visitKeyboard() {
        app.click(app.texts["practice_field_message"])
        app.awaitHeading(app.texts["practice_field_message"])
        val word = if (app.texts.language == AppTexts.GREEK) "Καλ" else "Tha"
        with(TouchTyping(app)) {
            awaitKeys()
            type(word)
            suggestions()
            inspect("14-keyboard")
            select("keyboard_key_done")
        }
        app.awaitHeading(app.texts["practice_title"])
    }

    /** TP-REL-04: the third-party notices, up to the beginning of MediaPipe's own notice file. */
    private fun visitNotices() {
        openFromHome("home_about", "about_title")
        app.click(app.texts["notices_title"])
        app.awaitHeading(app.texts["notices_title"])
        val mediaPipe = app.texts["notices_open_notice", "MediaPipe Tasks"]
        app.find("the control \"$mediaPipe\"") { app.shown(mediaPipe) }
        app.toTop()
        inspect("08b-licences-and-notices")
        app.click(mediaPipe)
        app.await("the contents of MediaPipe's notice") { app.shown(app.texts["notices_beginning"]) }
        inspect("08c-contents-of-a-notice")
        app.click(app.texts["notices_beginning"])
        app.await("the beginning of MediaPipe's notice") { app.textStarting("MediaPipe Tasks Privacy Notice") }
        inspect("08d-text-of-a-notice", maxPages = 3)
        repeat(4) { back() }
        awaitHome()
    }

    private fun visit(button: String, heading: String, name: String) {
        openFromHome(button, heading)
        inspect(name)
        back()
        awaitHome()
    }
}
