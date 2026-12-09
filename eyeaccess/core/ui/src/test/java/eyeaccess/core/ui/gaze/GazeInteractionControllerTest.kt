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

    @Test
    fun pauseToggleIsHandledByTheEngineWithoutRunningItsAction() {
        val controller = controller()
        var clicks = 0
        var pauseActions = 0
        controller.registry.put(owner, GazeTarget(TargetId("button"), buttonBounds)) { clicks++ }
        controller.registry.put(owner, GazeTarget(TargetId("pause"), pauseBounds, role = TargetRole.PAUSE_TOGGLE)) {
            pauseActions++
        }

        // Pausing takes the normal dwell.
        controller.look(0, 1_000, onPause, { pauseActions })
        assertTrue(controller.isPaused)
        assertEquals(0, pauseActions)

        // While paused, standard targets are inert.
        controller.look(1_050, 1_500, nowhere, { clicks })
        assertEquals(emptyList<Long>(), controller.look(1_550, 4_000, onButton, { clicks }))

        // Resuming needs 1.5 times the dwell: 1,500 ms from the first sample on the toggle.
        controller.look(4_050, 4_500, nowhere, { clicks })
        val resumeStart = 4_550L
        var resumedAt = -1L
        var t = resumeStart
        while (t <= resumeStart + 2_000 && resumedAt < 0) {
            controller.onSample(sample(t, onPause))
            if (!controller.isPaused) resumedAt = t
            t += stepMillis
        }
        assertEquals(resumeStart + 1_500, resumedAt)
        assertFalse(controller.isPaused)
        assertEquals(0, pauseActions)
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
