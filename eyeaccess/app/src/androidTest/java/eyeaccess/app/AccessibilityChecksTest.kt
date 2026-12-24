package eyeaccess.app

import android.content.Context
import android.os.Build
import android.util.Log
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
        ScreenTour(driver, container, onScreen = ::checkScreen).visitEveryScreen()
        assertTrue(
            "The Accessibility Test Framework found errors on ${errors.size} screen(s):\n\n" + errors.joinToString("\n\n"),
            errors.isEmpty(),
        )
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
    }
}
