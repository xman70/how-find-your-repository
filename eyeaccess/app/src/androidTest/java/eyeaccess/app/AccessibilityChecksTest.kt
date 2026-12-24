package eyeaccess.app

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.isNotEnabled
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
import org.junit.Assert.assertEquals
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
 * From Phase 8 the screens are shown in each of the four colour schemes, and too little contrast
 * fails the test too, although the framework calls it a warning. The exceptions are inactive
 * controls, of which WCAG 2.x asks no contrast (success criterion 1.4.3), and texts that the
 * framework calls "only partially visible": it estimates colours from the picture, and a part of a
 * text can mislead it.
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
    private val uiMode: UiModeManager get() = context.getSystemService(UiModeManager::class.java)
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val driver by lazy { ScreenDriver(compose, context) }

    /** The screens whose checks found errors or too little contrast, each with the framework's description. */
    private val errors = mutableListOf<String>()
    private var screens = 0

    @Before
    fun startFromAFreshInstall() {
        runBlocking {
            container.dataEraser.deleteAllData()
            withTimeout(TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
        }
    }

    @After
    fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
        // The app follows the phone's own mode again.
        uiMode.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
        runBlocking { container.dataEraser.deleteAllData() }
    }

    @Test
    fun everyScreenPassesTheAccessibilityTestFramework() = checkEveryScreen(highContrast = true, dark = false)

    @Test
    fun everyScreenPassesInTheStandardColours() = checkEveryScreen(highContrast = false, dark = false)

    @Test
    fun everyScreenPassesInDarkMode() = checkEveryScreen(highContrast = true, dark = true)

    @Test
    fun everyScreenPassesInTheStandardColoursOfDarkMode() = checkEveryScreen(highContrast = false, dark = true)

    private fun checkEveryScreen(highContrast: Boolean, dark: Boolean) {
        runBlocking { container.settingsRepository.update { it.copy(highContrast = highContrast) } }
        uiMode.setApplicationNightMode(if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            assertEquals("The app is not in the mode of this test", dark, night == Configuration.UI_MODE_NIGHT_YES)
        }
        ScreenTour(driver, container, onScreen = ::checkScreen).visitEveryScreen()
        val scheme = (if (highContrast) "high contrast" else "standard") + if (dark) ", dark" else ", light"
        Log.i(TAG, "TP-A11Y-01 in $scheme colours: $screens screens checked, errors or too little contrast on ${errors.size}")
        assertTrue(
            "Errors or too little contrast in $scheme colours on ${errors.size} screen(s):\n\n" + errors.joinToString("\n\n"),
            errors.isEmpty(),
        )
    }

    /**
     * Runs the checks on the whole window. The findings at WARNING level or above go to the log;
     * those at ERROR level, and those about contrast, are kept for the final assertion.
     */
    private fun checkScreen(screen: String) {
        compose.waitForIdle()
        screens++
        val all = findings(AccessibilityCheckResultType.WARNING)
        Log.i(TAG, "TP-A11Y-01 $screen: ${all ?: "no warnings or errors"}")
        val failures = listOfNotNull(findings(AccessibilityCheckResultType.ERROR)) + tooLittleContrast(all.orEmpty())
        if (failures.isNotEmpty()) errors += "$screen:\n" + failures.joinToString("\n")
    }

    /** The [findings] about contrast, without those of inactive controls and of texts that are partly out of view. */
    private fun tooLittleContrast(findings: String): List<String> {
        val inactive = compose.onAllNodes(isNotEnabled(), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInWindow }
        return CONTRAST.findAll(findings).filterNot { finding ->
            val (left, top, right, bottom) = finding.destructured.toList().map(String::toFloat)
            val centre = Offset((left + right) / 2, (top + bottom) / 2)
            "partially visible" in finding.value || inactive.any { it.contains(centre) }
        }.map { it.value }.toList()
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

        /** The framework's words for a text or an image with too little contrast, after its place on the screen. */
        val CONTRAST = Regex("""View with bounds: \[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]: [^\n]*contrast ratio is [^\n]*""")
    }
}
