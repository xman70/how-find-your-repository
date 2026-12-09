package eyeaccess.core.engine.interaction

import eyeaccess.core.model.Bounds
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Pause control and the mapping from samples to dwell inputs (TEST_PLAN TP-UNIT-04 and TP-UNIT-06). */
class InteractionEngineTest {

    private val a = GazeTarget(TargetId("a"), Bounds(0f, 0f, 100f, 100f))
    private val b = GazeTarget(TargetId("b"), Bounds(200f, 0f, 300f, 100f))
    private val pause = GazeTarget(TargetId("pause"), Bounds(0f, 200f, 100f, 300f), role = TargetRole.PAUSE_TOGGLE)
    private val targets = listOf(a, b, pause)

    private val onA = ScreenPoint(50f, 50f)
    private val onPause = ScreenPoint(50f, 250f)
    private val nowhere = ScreenPoint(500f, 500f)

    private fun engine() = InteractionEngine(ResolverConfig(magnetismRadiusPx = 10f, hysteresisMarginPx = 5f)).apply {
        dwellTimeNanos = millisToNanos(1_000)
    }

    private fun sample(ms: Long, point: ScreenPoint?, state: TrackingState = TrackingState.TRACKING) =
        GazeSample(millisToNanos(ms), point, confidence = 1f, state = state, inputKind = InputKind.EYE_GAZE)

    /** Feeds samples every 20 ms and returns (time in ms, frame) for every frame with a selection. */
    private fun InteractionEngine.feed(
        fromMs: Long,
        toMs: Long,
        point: ScreenPoint?,
        state: TrackingState = TrackingState.TRACKING,
    ): List<Pair<Long, InteractionFrame>> {
        val selected = mutableListOf<Pair<Long, InteractionFrame>>()
        var t = fromMs
        while (t <= toMs) {
            val frame = onSample(sample(t, point, state), targets)
            if (frame.selected != null) selected += t to frame
            t += 20
        }
        return selected
    }

    @Test
    fun dwellOnAStandardTargetSelectsIt() {
        val selections = engine().feed(0, 1_500, onA)
        assertEquals(listOf(1_000L), selections.map { it.first })
        assertEquals(a.id, selections.single().second.selected)
    }

    @Test
    fun whilePausedStandardTargetsAreInert() {
        val engine = engine()
        engine.pause()
        val selections = engine.feed(0, 5_000, onA)
        assertTrue(selections.isEmpty())
        val frame = engine.onSample(sample(5_020, onA), targets)
        assertNull("no progress is shown on an inert target", frame.focusedTarget)
        assertTrue(frame.paused)
    }

    @Test
    fun resumeNeedsOneAndAHalfTimesTheDwell() {
        val engine = engine()
        engine.pause()
        val selections = engine.feed(0, 2_000, onPause)
        assertEquals(listOf(1_500L), selections.map { it.first })
        assertFalse(selections.single().second.paused)
        assertFalse(engine.isPaused)
    }

    @Test
    fun dwellOnThePauseTogglePausesAndStaringDoesNotResume() {
        val engine = engine()
        val first = engine.feed(0, 1_000, onPause)
        assertEquals(listOf(1_000L), first.map { it.first })
        assertTrue(engine.isPaused)

        // Still looking at the control: no resume without a look-away.
        assertTrue(engine.feed(1_020, 4_000, onPause).isEmpty())
        assertTrue(engine.isPaused)

        // Look away, come back, dwell 1.5 times longer: resumed.
        engine.feed(4_020, 4_020, nowhere)
        val resumed = engine.feed(4_040, 6_000, onPause)
        assertEquals(listOf(5_540L), resumed.map { it.first })
        assertFalse(engine.isPaused)
    }

    @Test
    fun lostFaceSuspendsSelections() {
        val engine = engine()
        engine.feed(0, 800, onA)
        val lost = engine.onSample(sample(820, onA, TrackingState.FACE_LOST), targets)
        assertTrue(lost.suspended)
        assertNull(lost.selected)
        // 300 ms of stable tracking (840 to 1,140 ms), then a full dwell: 2,140 ms.
        val selections = engine.feed(840, 3_000, onA)
        assertEquals(listOf(2_140L), selections.map { it.first })
    }

    @Test
    fun everyNonTrackingStateSuspends() {
        for (state in TrackingState.entries.filter { it != TrackingState.TRACKING }) {
            val frame = engine().onSample(sample(0, onA, state), targets)
            assertTrue("$state must suspend", frame.suspended)
        }
    }

    @Test
    fun aBlinkNeverSelects() {
        val engine = engine()
        engine.feed(0, 980, onA)
        assertTrue(engine.feed(1_000, 1_100, point = null).isEmpty())
    }

    @Test
    fun whilePausedOnlyThePauseToggleIsEverSelected() {
        val random = Random(42)
        val points = listOf(onA, ScreenPoint(250f, 50f), onPause, nowhere, null)
        var selectionsWhilePaused = 0
        repeat(500) {
            val engine = engine()
            if (random.nextBoolean()) engine.pause()
            var t = 0L
            repeat(400) {
                val point = points[random.nextInt(points.size)]
                // Hold each point for a while so that dwells can complete.
                repeat(random.nextInt(1, 120)) {
                    val pausedBefore = engine.isPaused
                    val frame = engine.onSample(sample(t, point), targets)
                    if (pausedBefore && frame.selected != null) {
                        assertEquals("only resume may be selected while paused", pause.id, frame.selected)
                        selectionsWhilePaused++
                    }
                    t += 20
                }
            }
        }
        assertTrue("the generator must exercise resume", selectionsWhilePaused > 0)
    }
}
