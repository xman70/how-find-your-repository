package eyeaccess.app

import android.app.UiAutomation
import android.content.Context
import android.util.Log
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.DisplayRotation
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
 * TEST_PLAN TP-INST-17: the phone is flipped over, from one landscape side straight to the other. Android
 * keeps the activity then, and the window keeps its size, but the camera is now at the other end of the
 * screen. A calibration of one side must not move the pointer on the other, and it must be used again when
 * the phone is flipped back.
 *
 * That the camera's picture is turned too (CameraFaceTracker) needs a face and a phone: docs/DEVICE_TESTS.md.
 */
@RunWith(AndroidJUnit4::class)
class ScreenRotationTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val screens: ScreenDriver by lazy { ScreenDriver(compose, context) }
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun startOnOneSide() {
        val settings = AppSettings.DEFAULT.copy(onboardingCompleted = true)
        runBlocking {
            container.dataEraser.deleteAllData()
            container.settingsRepository.update { settings }
            withTimeout(ScreenDriver.TIMEOUT_MILLIS) { container.settings.first { it == settings } }
        }
        turn(UiAutomation.ROTATION_FREEZE_90)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        awaitSide(DisplayRotation.ROTATION_90)
    }

    @After
    fun putThePhoneBack() {
        if (::scenario.isInitialized) scenario.close()
        turn(UiAutomation.ROTATION_FREEZE_0)
        turn(UiAutomation.ROTATION_UNFREEZE)
        // The calibration is a test fixture; no other test may find it.
        runBlocking { container.dataEraser.deleteAllData() }
    }

    @Test
    fun aCalibrationIsUsedOnlyOnTheSideItWasMadeFor() {
        val profile = fixtureProfile(checkNotNull(container.screenGeometry.value))
        runBlocking { container.calibrationRepository.save(profile) }
        assertInUse(true, "after it was saved")
        val activity = activity()

        turn(UiAutomation.ROTATION_FREEZE_270)
        awaitSide(DisplayRotation.ROTATION_270)
        assertInUse(false, "on the other side")
        val kept = activity() == activity
        val window = container.screenGeometry.value
        assertEquals("The width of the window", profile.screen.widthPx, window?.widthPx)
        assertEquals("The height of the window", profile.screen.heightPx, window?.heightPx)

        turn(UiAutomation.ROTATION_FREEZE_90)
        awaitSide(DisplayRotation.ROTATION_90)
        assertInUse(true, "after the phone was flipped back")
        Log.i(TAG, "TP-INST-17 flipped over: Android ${if (kept) "kept" else "rebuilt"} the activity; the calibration was used on its own side only")
    }

    private fun turn(rotation: Int) = assertTrue("The display could not be turned ($rotation)", automation.setRotation(rotation))

    private fun awaitSide(side: DisplayRotation) =
        screens.awaitCondition("the app to notice $side") { container.screenGeometry.value?.rotation == side }

    /** Whether the calibration moves the pointer, and whether Home offers what only a calibration makes possible. */
    private fun assertInUse(expected: Boolean, whenIsIt: String) {
        screens.awaitCondition("the calibration to be ${if (expected) "in use" else "out of use"} $whenIsIt") {
            (container.gazeTracker.activeProfile.value != null) == expected
        }
        val quick = hasText(screens.text(R.string.home_quick_calibrate)) and hasClickAction()
        screens.awaitCondition("Home to ${if (expected) "offer" else "leave out"} the quick recalibration $whenIsIt") {
            compose.onAllNodes(quick).fetchSemanticsNodes().isNotEmpty() == expected
        }
    }

    private fun activity(): Int {
        var identity = 0
        scenario.onActivity { identity = System.identityHashCode(it) }
        return identity
    }

    private companion object {
        const val TAG = "EyeAccessTest"
    }
}
