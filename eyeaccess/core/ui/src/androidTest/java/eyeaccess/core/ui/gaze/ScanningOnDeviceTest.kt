package eyeaccess.core.ui.gaze

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.scanning.ScanFocus
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import eyeaccess.core.ui.R
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.ScanSelectBar
import eyeaccess.core.ui.theme.EyeAccessTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TEST_PLAN TP-INST-10: scanning mode (ADR-036) on a device, through the real Compose layout,
 * target registration and [InteractionHost]. Three buttons and the Select bar are shown, with a
 * scanning step of one second; the first step lasts one and a half.
 *
 * The samples are written by the test, as in [GazeTargetOnDeviceTest]: they are test input for
 * the binding only. In scanning mode the samples move the highlight on with their timestamps;
 * where the pointer rests matters only for the Select bar.
 */
@RunWith(AndroidJUnit4::class)
class ScanningOnDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val samples = MutableStateFlow<GazeSample?>(null)
    private val presses = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    private var host: InteractionHostState? = null
    private val clicks = IntArray(NAMES.size)
    private var stepMillis by mutableStateOf<Int?>(STEP_MILLIS)
    private var paused by mutableStateOf(false)
    private var clockMillis = 0L

    private fun setUp() {
        compose.setContent {
            EyeAccessTheme {
                InteractionHost(
                    samples = samples,
                    dwellTimeMillis = DWELL_MILLIS,
                    scanStepMillis = stepMillis,
                    switchPresses = presses,
                ) {
                    host = LocalInteractionHost.current
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column {
                            Text("Scanning test")
                            NAMES.forEachIndexed { index, name ->
                                DwellButton(
                                    onClick = { clicks[index]++ },
                                    gazeId = "test.$name",
                                    modifier = Modifier.testTag(name),
                                ) {
                                    Text("Button $name")
                                }
                            }
                            ScanSelectBar(paused = paused, modifier = Modifier.testTag("select"))
                        }
                        ScanHighlight()
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun centreOf(tag: String): ScreenPoint {
        val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
        return ScreenPoint(bounds.center.x, bounds.center.y)
    }

    /** A point near the bottom-right corner, far from every target. */
    private fun away(): ScreenPoint {
        val root = compose.onRoot().fetchSemanticsNode().boundsInWindow
        return ScreenPoint(root.right - 8f, root.bottom - 8f)
    }

    /** Sends one sample every 50 ms for [durationMillis], continuing the test clock, and lets the UI process each. */
    private fun look(durationMillis: Long, point: ScreenPoint) {
        val end = clockMillis + durationMillis
        while (clockMillis < end) {
            clockMillis += SAMPLE_MILLIS
            samples.value = GazeSample(clockMillis * 1_000_000L, point, 1f, TrackingState.TRACKING, InputKind.EYE_GAZE)
            compose.waitForIdle()
        }
    }

    private fun highlighted(): TargetId? = compose.runOnIdle { (host!!.scanFocus as? ScanFocus.Item)?.target }

    private fun clicksNow(): List<Int> = compose.runOnIdle { clicks.toList() }

    @Test
    fun highlightMovesThroughTheButtonsInOrder() {
        setUp()
        assertTrue(compose.runOnIdle { host!!.isScanning })
        val away = away()
        look(1_200, away) // first step: 1.5 s
        assertEquals(TargetId("test.a"), highlighted())
        look(800, away) // 2.0 s
        assertEquals(TargetId("test.b"), highlighted())
        look(1_000, away) // 3.0 s
        assertEquals(TargetId("test.c"), highlighted())
        look(1_000, away) // 4.0 s: back to the first button
        assertEquals(TargetId("test.a"), highlighted())
        assertEquals(listOf(0, 0, 0), clicksNow())
    }

    @Test
    fun switchPressSelectsOnlyTheHighlightedButtonAndStartsAgainAtTheTop() {
        setUp()
        look(2_000, away())
        assertEquals(TargetId("test.b"), highlighted())
        assertTrue(presses.tryEmit(Unit))
        compose.waitForIdle()
        assertEquals(listOf(0, 1, 0), clicksNow())
        assertEquals(TargetId("test.a"), highlighted())
    }

    @Test
    fun dwellOnTheSelectBarHoldsTheHighlightAndSelectsIt() {
        setUp()
        look(2_000, away())
        assertEquals(TargetId("test.b"), highlighted())
        // A dwell of one second on the Select bar; without the hold, the highlight would move on
        // to the third button while the dwell runs.
        look(DWELL_MILLIS + 200L, centreOf("select"))
        assertEquals(listOf(0, 1, 0), clicksNow())
    }

    @Test
    fun ordinaryButtonsDoNotRespondToDwellWhileScanning() {
        setUp()
        look(3 * DWELL_MILLIS.toLong(), centreOf("c"))
        assertEquals(listOf(0, 0, 0), clicksNow())
    }

    @Test
    fun turningScanningOffRestoresDwell() {
        setUp()
        look(1_000, away())
        compose.runOnIdle { stepMillis = null }
        compose.waitForIdle()
        assertFalse(compose.runOnIdle { host!!.isScanning })
        assertNull(compose.runOnIdle { host!!.scanFocus })
        look(DWELL_MILLIS + 400L, centreOf("a"))
        assertEquals(listOf(1, 0, 0), clicksNow())
    }

    @Test
    fun pausedSelectBarSaysPausedAndIgnoresDwell() {
        setUp()
        compose.runOnIdle { paused = true }
        compose.waitForIdle()
        val pausedLabel = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.core_ui_scan_paused)
        compose.onNode(hasText(pausedLabel), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("select").assertIsNotEnabled()
        look(2 * DWELL_MILLIS.toLong(), centreOf("select"))
        assertEquals(listOf(0, 0, 0), clicksNow())
    }

    private companion object {
        val NAMES = listOf("a", "b", "c")
        const val STEP_MILLIS = 1_000
        const val DWELL_MILLIS = 1_000
        const val SAMPLE_MILLIS = 50L
    }
}
