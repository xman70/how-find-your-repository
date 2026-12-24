package eyeaccess.app

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.test.espresso.Espresso
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.feature.browser.session.BrowserSession
import eyeaccess.feature.keyboard.TypingPhrases
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import eyeaccess.core.ui.R as CoreUiR
import eyeaccess.feature.browser.R as BrowserR
import eyeaccess.feature.calibration.R as CalibrationR
import eyeaccess.feature.keyboard.R as KeyboardR
import eyeaccess.feature.settings.R as SettingsR

/**
 * Goes through the screens of the app by touch, as after a new installation, and calls [onScreen]
 * with the name of each while it is shown. The accessibility checks (TP-A11Y-01) and the search for
 * broken words and covered controls (TP-INST-13) share it, so that neither misses a screen that the
 * other knows. Only what follows a calibration by eye is left out: its targets and its report.
 *
 * @param saveCalibration saves a calibration after the welcome screen, if there should be one: Home
 *   then offers the selection test, and the gaze pause button lies over every screen.
 */
internal class ScreenTour(
    private val driver: ScreenDriver,
    private val container: AppContainer,
    private val saveCalibration: (() -> Unit)? = null,
    private val onScreen: (String) -> Unit,
) {
    fun visitEveryScreen() {
        driver.assertHeading(R.string.onboarding_title)
        onScreen("Onboarding")
        saveCalibration?.invoke()
        driver.click(driver.text(R.string.onboarding_continue))
        driver.assertHeading(R.string.app_name)
        onScreen("Home")

        visitFromHome(R.string.home_camera_setup, CalibrationR.string.camera_setup_title, "Camera setup")
        visitFromHome(R.string.home_calibrate, CalibrationR.string.calibration_title, "Calibration")
        visitFromHome(R.string.home_keyboard_practice, KeyboardR.string.practice_title, "Try the keyboard", ::visitKeyboard)
        visitFromHome(R.string.home_typing_test, KeyboardR.string.typing_title, "Typing test", ::visitTypingTest)
        if (saveCalibration != null) visitSelectionTest()
        visitFromHome(R.string.home_privacy, SettingsR.string.privacy_title, "Privacy")
        visitFromHome(R.string.home_about, R.string.about_title, "About")
        visitNotices()
        visitSettings()
        visitBrowser()
    }

    /** Opens a screen from Home, does what [there] says, and goes back to Home with the screen's Back. */
    private fun visitFromHome(button: Int, heading: Int, name: String, there: () -> Unit = {}) {
        driver.click(driver.text(button))
        driver.assertHeading(heading)
        onScreen(name)
        there()
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(R.string.app_name)
    }

    /** The gaze keyboard itself, from its practice screen. */
    private fun visitKeyboard() {
        driver.click(driver.text(KeyboardR.string.practice_field_message))
        val cancel = driver.text(KeyboardR.string.keyboard_cancel)
        driver.awaitNode(hasText(cancel) and hasClickAction(), "Control \"$cancel\"")
        onScreen("Keyboard")
        driver.click(cancel)
        driver.assertHeading(KeyboardR.string.practice_title)
    }

    /** A block of the typing test, its question about ending, and the results. */
    private fun visitTypingTest() {
        val language = if (driver.language == "el") KeyboardLanguage.GREEK else KeyboardLanguage.ENGLISH
        val phrases = TypingPhrases.phrases(language, TypingPhrases.Block.PRACTICE).size
        driver.click(driver.quantityText(KeyboardR.plurals.typing_practice, phrases, phrases))
        val end = driver.text(KeyboardR.string.typing_end)
        driver.awaitNode(hasText(end) and hasClickAction(), "Control \"$end\"")
        onScreen("Typing test, running")
        driver.click(end)
        driver.assertHeading(KeyboardR.string.typing_confirm_title)
        onScreen("Typing test, ending")
        driver.click(end)
        driver.assertHeading(KeyboardR.string.typing_results_title)
        onScreen("Typing test, results")
        driver.click(driver.text(KeyboardR.string.typing_back_to_menu))
        driver.assertHeading(KeyboardR.string.typing_title)
    }

    /** The selection test with its largest grid, and the test with a text to read. The system's Back leaves them. */
    private fun visitSelectionTest() {
        for ((button, name) in listOf(
            CalibrationR.string.selection_grid_3x6 to "Selection test, running",
            CalibrationR.string.selection_reading to "Selection test, reading",
        )) {
            driver.click(driver.text(R.string.home_selection_test))
            driver.assertHeading(CalibrationR.string.selection_title)
            onScreen("Selection test")
            driver.click(driver.text(button))
            onScreen(name)
            Espresso.pressBack()
            driver.assertHeading(R.string.app_name)
        }
    }

    /** The licences and notices that About opens: the list, a table of contents and a text (ADR-050). */
    private fun visitNotices() {
        driver.click(driver.text(R.string.home_about))
        driver.assertHeading(R.string.about_title)
        driver.click(driver.text(R.string.notices_title))
        driver.assertHeading(R.string.notices_title)
        val mediaPipe = driver.text(R.string.notices_open_notice, "MediaPipe Tasks")
        driver.awaitNode(hasText(mediaPipe) and hasClickAction(), "Control \"$mediaPipe\"")
        onScreen("Licences and notices")
        driver.click(mediaPipe)
        val beginning = driver.text(R.string.notices_beginning)
        driver.awaitNode(hasText(beginning) and hasClickAction(), "Control \"$beginning\"")
        onScreen("Contents of a notice")
        driver.click(beginning)
        driver.awaitNode(hasText("MediaPipe Tasks Privacy Notice", substring = true), "The beginning of MediaPipe's notice")
        onScreen("Text of a notice")
        repeat(3) { driver.click(driver.text(CoreUiR.string.core_ui_back)) }
        driver.assertHeading(R.string.about_title)
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(R.string.app_name)
    }

    /** Settings, the control methods with their set-up screens, and Quick answers, which Home shows once they are on. */
    private fun visitSettings() {
        driver.click(driver.text(R.string.home_settings))
        driver.assertHeading(SettingsR.string.settings_title)
        onScreen("Settings")
        driver.click(driver.text(SettingsR.string.settings_controls))
        driver.assertHeading(SettingsR.string.controls_title)
        onScreen("Control methods")

        driver.click(driver.text(SettingsR.string.controls_head_setup))
        driver.assertHeading(CalibrationR.string.head_title)
        onScreen("Head control")
        driver.click(driver.text(CalibrationR.string.head_close))
        driver.assertHeading(SettingsR.string.controls_title)

        driver.click(driver.text(SettingsR.string.controls_gesture_off))
        driver.assertHeading(CalibrationR.string.gesture_title)
        onScreen("Facial gesture switch")
        driver.click(driver.text(CalibrationR.string.gesture_close))
        driver.assertHeading(SettingsR.string.controls_title)

        driver.click(driver.text(SettingsR.string.controls_quick))
        driver.awaitCondition("Quick answers turned on") { runBlocking { container.settingsRepository.settings.first().pursuitPanelEnabled } }
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(SettingsR.string.settings_title)
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(R.string.app_name)
        driver.click(driver.text(R.string.home_quick_answers))
        driver.assertHeading(CalibrationR.string.quick_title)
        onScreen("Quick answers")
        driver.click(driver.text(CalibrationR.string.quick_back))
        driver.assertHeading(R.string.app_name)
    }

    /** The browser without a page, and its panels. It comes last: its own Back goes back in the page's history. */
    private fun visitBrowser() {
        driver.click(driver.text(R.string.home_browser))
        awaitToolbar()
        onScreen("Browser (no page open)")
        visitFromMenu(null, BrowserR.string.browser_menu_title, "Browser menu")
        visitFromMenu(driver.text(BrowserR.string.browser_tabs, 1, BrowserSession.MAX_TABS), BrowserR.string.browser_tabs_title, "Browser tabs")
        visitFromMenu(driver.text(BrowserR.string.browser_bookmarks), BrowserR.string.browser_bookmarks_title, "Bookmarks")
        visitFromMenu(driver.text(BrowserR.string.browser_clear_data), BrowserR.string.browser_clear_data, "Clear browsing data")
    }

    /** Opens the browser's menu and, with [button], one of its panels, and closes it with Back. */
    private fun visitFromMenu(button: String?, heading: Int, name: String) {
        driver.click(driver.text(BrowserR.string.browser_menu))
        driver.assertHeading(BrowserR.string.browser_menu_title)
        if (button != null) driver.click(button)
        driver.assertHeading(heading)
        onScreen(name)
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        awaitToolbar()
    }

    private fun awaitToolbar() {
        driver.assertShown(hasText(driver.text(BrowserR.string.browser_menu)) and hasClickAction(), "Browser menu")
    }
}
