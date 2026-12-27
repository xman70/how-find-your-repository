package eyeaccess.core.ui.gaze

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.theme.EyeAccessTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device test of the binding between Compose layout and the dwell engine:
 * Modifier.gazeTarget registers the real window bounds, a completed dwell runs the button's
 * action, a removed button is unregistered, and while the app is paused only its pause button answers.
 *
 * The samples are written by the test. This is test input for the binding only; the app
 * itself has no gaze source in Phase 1 and never generates samples.
 */
@RunWith(AndroidJUnit4::class)
class GazeTargetOnDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val samples = MutableStateFlow<GazeSample?>(null)
    private var host: InteractionHostState? = null
    private var clicks = 0
    private var showButton by mutableStateOf(true)
    private var paused by mutableStateOf(false)

    private fun setUpButton() {
        compose.setContent {
            EyeAccessTheme {
                InteractionHost(samples = samples, dwellTimeMillis = 1_000, paused = paused) {
                    host = LocalInteractionHost.current
                    Column {
                        Text("Gaze target test")
                        if (showButton) {
                            DwellButton(
                                onClick = { clicks++ },
                                gazeId = "test.button",
                                modifier = Modifier.testTag("button"),
                            ) {
                                Text("Target")
                            }
                        }
                        DwellButton(
                            onClick = { paused = !paused },
                            gazeId = "test.pause",
                            modifier = Modifier.testTag("pause"),
                            gazeRole = TargetRole.PAUSE_TOGGLE,
                        ) {
                            Text(if (paused) "Resume" else "Pause")
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun buttonCentre(): ScreenPoint = centreOf("button")

    private fun centreOf(tag: String): ScreenPoint {
        val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
        return ScreenPoint(bounds.center.x, bounds.center.y)
    }

    /** Sends one sample every 50 ms from [fromMillis] to [toMillis] and lets the UI process each. */
    private fun look(fromMillis: Long, toMillis: Long, point: ScreenPoint, state: TrackingState = TrackingState.TRACKING) {
        var t = fromMillis
        while (t <= toMillis) {
            samples.value = GazeSample(t * 1_000_000L, point, 1f, state, InputKind.EYE_GAZE)
            compose.waitForIdle()
            t += 50
        }
    }

    @Test
    fun registeredBoundsMatchTheButtonOnScreen() {
        setUpButton()
        val registered = compose.runOnIdle { host!!.registry.target(TargetId("test.button")) }
        assertNotNull(registered)
        val bounds = compose.onNodeWithTag("button").fetchSemanticsNode().boundsInWindow
        assertEquals(bounds.left, registered!!.bounds.left, 1f)
        assertEquals(bounds.top, registered.bounds.top, 1f)
        assertEquals(bounds.right, registered.bounds.right, 1f)
        assertEquals(bounds.bottom, registered.bounds.bottom, 1f)
    }

    @Test
    fun completedDwellClicksTheButtonOnce() {
        setUpButton()
        look(0, 1_400, buttonCentre())
        assertEquals(1, compose.runOnIdle { clicks })
    }

    @Test
    fun noClickBeforeTheDwellTime() {
        setUpButton()
        look(0, 900, buttonCentre())
        assertEquals(0, compose.runOnIdle { clicks })
        assertEquals(0.9f, compose.runOnIdle { host!!.progressFor(TargetId("test.button")) }, 0.001f)
    }

    @Test
    fun noClickWhileTrackingIsLost() {
        setUpButton()
        look(0, 2_000, buttonCentre(), TrackingState.FACE_LOST)
        assertEquals(0, compose.runOnIdle { clicks })
    }

    /** Someone else touches Pause, and the person goes on alone (ADR-023). Resume needs one and a half dwells. */
    @Test
    fun afterAPauseByTouchThePointerCanOnlyResume() {
        setUpButton()
        compose.onNodeWithTag("pause").performClick()
        look(0, 3_000, buttonCentre())
        assertEquals("Clicks while paused", 0, compose.runOnIdle { clicks })
        look(3_050, 4_500, centreOf("pause"))
        assertTrue("Resumed after less than one and a half dwells", compose.runOnIdle { paused })
        look(4_550, 4_550, centreOf("pause"))
        assertFalse("Resume did not answer to the pointer", compose.runOnIdle { paused })
        look(4_600, 7_000, buttonCentre())
        assertEquals("Clicks after the pause", 1, compose.runOnIdle { clicks })
    }

    @Test
    fun removedButtonIsUnregistered() {
        setUpButton()
        compose.runOnIdle { showButton = false }
        compose.waitForIdle()
        assertNull(compose.runOnIdle { host!!.registry.target(TargetId("test.button")) })
    }
}
