package eyeaccess.core.ui.gaze

import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.ResolverConfig
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.model.Bounds
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The binding between registered targets, the dwell engine and target actions. The engine
 * rules themselves are covered by the :core:engine tests (TP-UNIT-04 and TP-UNIT-05).
 */
class GazeInteractionControllerTest {

    private val owner = Any()
    private val stepMillis = 50L

    private val buttonBounds = Bounds(0f, 0f, 100f, 100f)
    private val onButton = ScreenPoint(50f, 50f)
    private val pauseBounds = Bounds(200f, 0f, 300f, 100f)
    private val onPause = ScreenPoint(250f, 50f)
    private val selectBounds = Bounds(0f, 400f, 300f, 500f)
    private val onSelect = ScreenPoint(150f, 450f)
    private val nowhere = ScreenPoint(1_000f, 1_000f)

    private fun controller() = GazeInteractionController(ResolverConfig(magnetismRadiusPx = 0f, hysteresisMarginPx = 0f))

    private fun sample(millis: Long, point: ScreenPoint?, state: TrackingState = TrackingState.TRACKING) =
        GazeSample(millis * 1_000_000L, point, 1f, state, InputKind.EYE_GAZE)

    /** Feeds samples every 50 ms over [fromMillis, toMillis] and returns the times at which [counter] grew. */
    private fun GazeInteractionController.look(
        fromMillis: Long,
        toMillis: Long,
        point: ScreenPoint?,
        counter: () -> Int,
        state: TrackingState = TrackingState.TRACKING,
    ): List<Long> {
        val times = mutableListOf<Long>()
        var t = fromMillis
        while (t <= toMillis) {
            val before = counter()
            onSample(sample(t, point, state))
            if (counter() > before) times += t
            t += stepMillis
        }
        return times
    }

    @Test
    fun completedDwellRunsTheTargetActionOnce() {
        val controller = controller()
        var clicks = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { clicks++ }

        val selections = controller.look(0, 1_400, onButton, { clicks })

        assertEquals(listOf(1_000L), selections)
    }

    @Test
    fun progressIsReportedForTheFocusedTargetBeforeSelection() {
        val controller = controller()
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) {}

        controller.onSample(sample(0, onButton))
        val frame = controller.onSample(sample(50, onButton))

        assertEquals(TargetId("button"), frame.focusedTarget)
        assertEquals(0.05f, frame.progress, 0.0001f)
    }

    @Test
    fun dwellTimeSettingIsAppliedAndClamped() {
        val controller = controller()
        var clicks = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { clicks++ }

        controller.dwellTimeMillis = 50
        assertEquals(400, controller.dwellTimeMillis)
        assertEquals(listOf(400L), controller.look(0, 600, onButton, { clicks }))
    }

    @Test
    fun aTargetThatDisappearsMidDwellIsNotSelected() {
        val controller = controller()
        var clicks = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { clicks++ }

        controller.look(0, 600, onButton, { clicks })
        controller.registry.remove(TargetId("button"), owner)

        assertEquals(emptyList<Long>(), controller.look(650, 2_000, onButton, { clicks }))
    }

    @Test
    fun disabledTargetsAreNeverSelected() {
        val controller = controller()
        var clicks = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds, enabled = false)) { clicks++ }

        assertEquals(emptyList<Long>(), controller.look(0, 2_000, onButton, { clicks }))
    }

    @Test
    fun samplesWithoutTrackingNeverSelect() {
        val controller = controller()
        var clicks = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { clicks++ }

        TrackingState.entries.filter { it != TrackingState.TRACKING }.forEachIndexed { index, state ->
            val start = index * 3_000L
            assertEquals(emptyList<Long>(), controller.look(start, start + 2_000, onButton, { clicks }, state))
        }
    }

    /** Someone who cannot touch the phone pauses and resumes alone (ADR-023). */
    @Test
    fun thePointerPausesAndResumes() {
        val controller = controller()
        var clicks = 0
        var changes = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { clicks++ }
        controller.registry.put(owner, GazeTarget(TargetId("select"), selectBounds, role = TargetRole.SWITCH)) { clicks++ }
        controller.registry.put(owner, GazeTarget(TargetId("pause"), pauseBounds, role = TargetRole.PAUSE_TOGGLE)) { changes++ }

        // Pausing takes the normal dwell. The button's action runs, so that the app knows.
        assertEquals(listOf(1_000L), controller.look(0, 1_000, onPause, { changes }))
        assertTrue(controller.isPaused)

        // While paused, nothing else can be selected. To look at it is to look away from the pause button.
        assertEquals(emptyList<Long>(), controller.look(1_050, 3_000, onButton, { clicks }))
        assertEquals(emptyList<Long>(), controller.look(3_050, 5_000, onSelect, { clicks }))
        assertTrue(controller.isPaused)

        // Resuming needs 1.5 times the dwell: 1,500 ms from the first sample on the button.
        assertEquals(listOf(6_550L), controller.look(5_050, 7_000, onPause, { changes }))
        assertFalse(controller.isPaused)
        assertEquals(listOf(8_050L), controller.look(7_050, 8_100, onButton, { clicks }))
    }

    /** Otherwise it would change back and forth for as long as someone looks at it to read it. */
    @Test
    fun thePauseButtonAnswersAgainOnlyAfterALookElsewhere() {
        val controller = controller()
        var changes = 0
        controller.registry.put(owner, GazeTarget(TargetId("pause"), pauseBounds, role = TargetRole.PAUSE_TOGGLE)) { changes++ }

        assertEquals(listOf(1_000L), controller.look(0, 10_000, onPause, { changes }))
        // A blink is no look elsewhere.
        controller.look(10_050, 10_300, null, { changes })
        assertEquals(emptyList<Long>(), controller.look(10_350, 20_000, onPause, { changes }))
        assertTrue(controller.isPaused)

        controller.look(20_050, 20_100, nowhere, { changes })
        assertEquals(listOf(21_650L), controller.look(20_150, 30_000, onPause, { changes }))
        assertFalse(controller.isPaused)
    }

    @Test
    fun inScanningModeOnlyTheSelectBarAndThePauseButtonAnswer() {
        val controller = controller()
        val selected = mutableListOf<String>()
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { selected += "button" }
        controller.registry.put(owner, GazeTarget(TargetId("select"), selectBounds, role = TargetRole.SWITCH)) { selected += "select" }
        controller.registry.put(owner, GazeTarget(TargetId("pause"), pauseBounds, role = TargetRole.PAUSE_TOGGLE)) { selected += "pause" }
        controller.scanning = true

        controller.look(0, 2_000, onButton, { selected.size })
        controller.look(2_050, 4_000, onSelect, { selected.size })
        controller.look(4_050, 6_000, onPause, { selected.size })
        assertEquals(listOf("select", "pause"), selected)
        controller.look(6_050, 8_000, onSelect, { selected.size })
        controller.look(8_050, 10_000, onPause, { selected.size })
        assertEquals(listOf("select", "pause", "pause"), selected)
        assertFalse(controller.isPaused)
    }

    @Test
    fun touchPauseAndResumeControlTheEngine() {
        val controller = controller()
        var clicks = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { clicks++ }

        controller.pause()
        assertEquals(emptyList<Long>(), controller.look(0, 2_000, onButton, { clicks }))
        controller.resume()
        controller.look(2_050, 2_300, nowhere, { clicks })
        assertEquals(listOf(3_350L), controller.look(2_350, 3_500, onButton, { clicks }))
    }
}
