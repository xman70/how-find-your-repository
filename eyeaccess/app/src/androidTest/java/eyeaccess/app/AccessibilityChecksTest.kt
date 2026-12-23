package eyeaccess.app

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.disableAccessibilityChecks
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import eyeaccess.core.model.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import eyeaccess.core.ui.R as CoreUiR
import eyeaccess.feature.calibration.R as CalibrationR
import eyeaccess.feature.keyboard.R as KeyboardR
import eyeaccess.feature.settings.R as SettingsR

/**
 * TEST_PLAN TP-A11Y-01, automated part: the Accessibility Test Framework, which Accessibility
 * Scanner also uses, checks every screen a person can reach by touch without a calibration. Its
 * checks include touch target size, text and image contrast, labels that a screen reader can
 * speak, and duplicate or overlapping controls.
 *
 * Each screen is checked twice. Everything found at WARNING level or above is written to the
 * log for the test report; results at ERROR level fail the test, and all screens are checked
 * before it fails, so one run lists every error.
 *
 * The checks need API 34 or later (androidx.compose.ui:ui-test-junit4-accessibility), so they
 * run on the API 36 emulators only. They are not a substitute for TalkBack, Switch Access, Voice
 * Access or font-scale checks by a person (docs/DEVICE_TESTS.md D-11 and D-12), and passing
 * them does not show that EyeAccess is accessible to its intended users.
 */
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@RunWith(AndroidJUnit4::class)
class AccessibilityChecksTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val driver by lazy { ScreenDriver(compose, context) }

    /** The screens whose checks found errors, each with the framework's description. */
    private val errors = mutableListOf<String>()

    @Before
    fun startFromAFreshInstall() {
        runBlocking {
            container.dataEraser.deleteAllData()
            withTimeout(TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        scenario.close()
    }

    @Test
    fun everyScreenPassesTheAccessibilityTestFramework() {
        driver.assertHeading(R.string.onboarding_title)
        checkScreen("Onboarding")
        driver.click(driver.text(R.string.onboarding_continue))
        driver.assertHeading(R.string.app_name)
        checkScreen("Home")

        visitFromHome(R.string.home_camera_setup, CalibrationR.string.camera_setup_title, "Camera setup")
        visitFromHome(R.string.home_calibrate, CalibrationR.string.calibration_title, "Calibration")
        visitFromHome(R.string.home_keyboard_practice, KeyboardR.string.practice_title, "Try the keyboard")
        visitFromHome(R.string.home_typing_test, KeyboardR.string.typing_title, "Typing test")
        visitFromHome(R.string.home_privacy, SettingsR.string.privacy_title, "Privacy")
        visitFromHome(R.string.home_about, R.string.about_title, "About")
        checkNotices()

        driver.click(driver.text(R.string.home_settings))
        driver.assertHeading(SettingsR.string.settings_title)
        checkScreen("Settings")
        driver.click(driver.text(SettingsR.string.settings_controls))
        driver.assertHeading(SettingsR.string.controls_title)
        checkScreen("Control methods")

        driver.click(driver.text(SettingsR.string.controls_head_setup))
        driver.assertHeading(CalibrationR.string.head_title)
        checkScreen("Head control")
        driver.click(driver.text(CalibrationR.string.head_close))
        driver.assertHeading(SettingsR.string.controls_title)

        driver.click(driver.text(SettingsR.string.controls_gesture_off))
        driver.assertHeading(CalibrationR.string.gesture_title)
        checkScreen("Facial gesture switch")
        driver.click(driver.text(CalibrationR.string.gesture_close))
        driver.assertHeading(SettingsR.string.controls_title)

        // Quick answers appear on Home once they are turned on.
        driver.click(driver.text(SettingsR.string.controls_quick))
        driver.awaitCondition("Quick answers turned on") { runBlocking { container.settingsRepository.settings.first().pursuitPanelEnabled } }
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(SettingsR.string.settings_title)
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(R.string.app_name)
        driver.click(driver.text(R.string.home_quick_answers))
        driver.assertHeading(CalibrationR.string.quick_title)
        checkScreen("Quick answers")
        driver.click(driver.text(CalibrationR.string.quick_back))
        driver.assertHeading(R.string.app_name)

        // The browser last: its own Back goes back in the web page's history.
        driver.click(driver.text(R.string.home_browser))
        driver.assertShown(hasText(context.getString(BROWSER_MENU)) and hasClickAction(), "Browser menu")
        checkScreen("Browser (no page open)")

        assertTrue(
            "The Accessibility Test Framework found errors on ${errors.size} screen(s):\n\n" + errors.joinToString("\n\n"),
            errors.isEmpty(),
        )
    }

    /** Opens a screen from Home, checks it and goes back to Home with the screen's Back. */
    private fun visitFromHome(button: Int, heading: Int, name: String) {
        driver.click(driver.text(button))
        driver.assertHeading(heading)
        checkScreen(name)
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(R.string.app_name)
    }

    /** The licences and notices that About opens: the list, a table of contents and a text (ADR-050). */
    private fun checkNotices() {
        driver.click(driver.text(R.string.home_about))
        driver.assertHeading(R.string.about_title)
        driver.click(driver.text(R.string.notices_title))
        driver.assertHeading(R.string.notices_title)
        val mediaPipe = driver.text(R.string.notices_open_notice, "MediaPipe Tasks")
        driver.awaitNode(hasText(mediaPipe) and hasClickAction(), "Control \"$mediaPipe\"")
        checkScreen("Licences and notices")
        driver.click(mediaPipe)
        val beginning = driver.text(R.string.notices_beginning)
        driver.awaitNode(hasText(beginning) and hasClickAction(), "Control \"$beginning\"")
        checkScreen("Contents of a notice")
        driver.click(beginning)
        driver.awaitNode(hasText("MediaPipe Tasks Privacy Notice", substring = true), "The beginning of MediaPipe's notice")
        checkScreen("Text of a notice")
        repeat(3) { driver.click(driver.text(CoreUiR.string.core_ui_back)) }
        driver.assertHeading(R.string.about_title)
        driver.click(driver.text(CoreUiR.string.core_ui_back))
        driver.assertHeading(R.string.app_name)
    }

    /**
     * Runs the checks on the whole window. The findings at WARNING level or above go to the log;
     * those at ERROR level are kept for the final assertion.
     */
    private fun checkScreen(screen: String) {
        compose.waitForIdle()
        val all = findings(AccessibilityCheckResultType.WARNING)
        Log.i(TAG, "TP-A11Y-01 $screen: ${all ?: "no warnings or errors"}")
        findings(AccessibilityCheckResultType.ERROR)?.let { errors += "$screen:\n$it" }
    }

    /** The framework's description of the results at [threshold] or above, or null when there are none. */
    private fun findings(threshold: AccessibilityCheckResultType): String? {
        compose.enableAccessibilityChecks(
            AccessibilityValidator().setRunChecksFromRootView(true).setThrowExceptionFor(threshold),
        )
        try {
            compose.onRoot().tryPerformAccessibilityChecks()
            return null
        } catch (failure: Throwable) {
            // Only the framework's own report counts as a finding; anything else is a test failure.
            if (failure.javaClass.simpleName != "AccessibilityViewCheckException") throw failure
            return failure.message ?: failure.toString()
        } finally {
            compose.disableAccessibilityChecks()
        }
    }

    private companion object {
        const val TAG = "EyeAccessTest"
        const val TIMEOUT_MILLIS = 10_000L
        val BROWSER_MENU = eyeaccess.feature.browser.R.string.browser_menu
    }
}
