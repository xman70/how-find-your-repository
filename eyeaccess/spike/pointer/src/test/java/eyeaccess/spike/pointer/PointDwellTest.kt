package eyeaccess.spike.pointer

import eyeaccess.core.engine.interaction.DwellConfig
import eyeaccess.core.engine.interaction.millisToNanos
import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TP-SPIKE-01 (ADR-046): dwell anywhere on the screen selects once, and only on purpose. */
class PointDwellTest {

    private val dwellNanos = millisToNanos(800)
    private val frameNanos = millisToNanos(33)
    private val config = DwellConfig()
    private val noBar: (ScreenPoint) -> BarTarget? = { null }

    /** Feeds [frames] samples from [start], [frameNanos] apart; returns the selections and the next time. */
    private fun PointDwell.feed(
        start: Long,
        frames: Int,
        point: (Int) -> ScreenPoint?,
        usable: Boolean = true,
        targetAt: (ScreenPoint) -> BarTarget? = noBar,
        tapsAllowed: Boolean = true,
    ): Pair<List<PointSelection>, Long> {
        val selections = mutableListOf<PointSelection>()
        var t = start
        repeat(frames) { i ->
            step(t, usable, point(i), dwellNanos, targetAt, tapsAllowed).selection?.let { selections += it }
            t += frameNanos
        }
        return selections to t
    }

    private fun framesFor(millis: Long): Int = (millisToNanos(millis) / frameNanos).toInt() + 1

    @Test
    fun `a steady fixation taps once at its mean point`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val jitter = listOf(-4f, 3f, -2f, 4f, -1f)
        val (selections, _) = dwell.feed(0L, framesFor(900), { i -> ScreenPoint(300f + jitter[i % jitter.size], 500f - jitter[i % jitter.size]) })
        assertEquals(1, selections.size)
        val tap = selections.single() as PointSelection.Tap
        assertEquals(300f, tap.point.x, 3f)
        assertEquals(500f, tap.point.y, 3f)
    }

    @Test
    fun `nothing is selected before the dwell time`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (selections, _) = dwell.feed(0L, framesFor(700), { ScreenPoint(300f, 500f) })
        assertTrue(selections.isEmpty())
    }

    @Test
    fun `staring at one place gives one tap, not a series`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (selections, _) = dwell.feed(0L, framesFor(10_000), { ScreenPoint(300f, 500f) })
        assertEquals(1, selections.size)
    }

    @Test
    fun `single noisy samples do not re-arm a second tap`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        // Every tenth sample jumps far away for one frame only.
        val (selections, _) = dwell.feed(0L, framesFor(10_000), { i -> if (i % 10 == 9) ScreenPoint(900f, 100f) else ScreenPoint(300f, 500f) })
        assertEquals(1, selections.size)
    }

    @Test
    fun `a new fixation elsewhere after the first tap taps again`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (first, t1) = dwell.feed(0L, framesFor(900), { ScreenPoint(300f, 500f) })
        val (second, _) = dwell.feed(t1, framesFor(1_500), { ScreenPoint(600f, 900f) })
        assertEquals(1, first.size)
        assertEquals(1, second.size)
        val tap = second.single() as PointSelection.Tap
        assertEquals(600f, tap.point.x, 1f)
        assertEquals(900f, tap.point.y, 1f)
    }

    @Test
    fun `moving away restarts the dwell`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        // 500 ms at one place, then 500 ms at another: neither reaches 800 ms.
        val (first, t1) = dwell.feed(0L, framesFor(500), { ScreenPoint(300f, 500f) })
        val (second, _) = dwell.feed(t1, framesFor(500), { ScreenPoint(700f, 500f) })
        assertTrue(first.isEmpty())
        assertTrue(second.isEmpty())
    }

    @Test
    fun `unusable tracking selects nothing`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (selections, _) = dwell.feed(0L, framesFor(2_000), { ScreenPoint(300f, 500f) }, usable = false)
        assertTrue(selections.isEmpty())
    }

    @Test
    fun `samples without a point select nothing`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (selections, _) = dwell.feed(0L, framesFor(2_000), { null })
        assertTrue(selections.isEmpty())
    }

    @Test
    fun `a dwell on a bar target selects that target, not a tap`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val bar: (ScreenPoint) -> BarTarget? = { p -> if (p.y < 100f) BarTarget.BACK else null }
        val (selections, _) = dwell.feed(0L, framesFor(900), { ScreenPoint(50f, 40f) }, targetAt = bar)
        assertEquals(listOf<PointSelection>(PointSelection.Target(BarTarget.BACK)), selections)
    }

    @Test
    fun `progress is reported for a fixation and for a bar target`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        var step = dwell.step(0L, true, ScreenPoint(300f, 500f), dwellNanos, noBar)
        repeat(10) { i -> step = dwell.step(frameNanos * (i + 1), true, ScreenPoint(300f, 500f), dwellNanos, noBar) }
        assertNotNull(step.focus)
        assertNull(step.focusedTarget)
        assertTrue(step.progress > 0f && step.progress < 1f)

        val bar: (ScreenPoint) -> BarTarget? = { BarTarget.PAUSE }
        val onBar = dwell.step(frameNanos * 20, true, ScreenPoint(10f, 10f), dwellNanos, bar)
        assertNull(onBar.focus)
        assertEquals(BarTarget.PAUSE, onBar.focusedTarget)
    }

    @Test
    fun `reset abandons the dwell in progress`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (before, t1) = dwell.feed(0L, framesFor(600), { ScreenPoint(300f, 500f) })
        dwell.reset()
        val (after, _) = dwell.feed(t1, framesFor(600), { ScreenPoint(300f, 500f) })
        assertTrue(before.isEmpty())
        assertTrue(after.isEmpty())
    }
    @Test
    fun `while paused a stare off the bar selects nothing`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (selections, _) = dwell.feed(0L, framesFor(5_000), { ScreenPoint(300f, 500f) }, tapsAllowed = false)
        assertTrue(selections.isEmpty())
    }

    @Test
    fun `while paused the resume target can still be selected`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val onResume: (ScreenPoint) -> BarTarget? = { BarTarget.PAUSE }
        val (selections, _) = dwell.feed(0L, framesFor(900), { ScreenPoint(10f, 10f) }, targetAt = onResume, tapsAllowed = false)
        assertEquals(listOf<PointSelection>(PointSelection.Target(BarTarget.PAUSE)), selections)
    }

    @Test
    fun `after a pause a fixation taps again`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val (paused, t1) = dwell.feed(0L, framesFor(3_000), { ScreenPoint(300f, 500f) }, tapsAllowed = false)
        val (resumed, _) = dwell.feed(t1, framesFor(1_500), { ScreenPoint(300f, 500f) })
        assertTrue(paused.isEmpty())
        assertEquals(1, resumed.size)
        assertTrue(resumed.single() is PointSelection.Tap)
    }
    @Test
    fun `staring on at a selected bar target does not select it again`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val onPause: (ScreenPoint) -> BarTarget? = { BarTarget.PAUSE }
        val (selections, _) = dwell.feed(0L, framesFor(5_000), { ScreenPoint(10f, 10f) }, targetAt = onPause)
        assertEquals(1, selections.size)
    }

    @Test
    fun `after pausing by dwell, looking away and back resumes`() {
        val dwell = PointDwell(radiusPx = 50f, config)
        val pauseAt = ScreenPoint(10f, 10f)
        val bar: (ScreenPoint) -> BarTarget? = { if (it == pauseAt) BarTarget.PAUSE else null }
        val (pausing, t1) = dwell.feed(0L, framesFor(1_000), { pauseAt }, targetAt = bar)
        // Paused: the user looks at the content, then back at the resume target.
        val (away, t2) = dwell.feed(t1, framesFor(1_000), { ScreenPoint(300f, 500f) }, targetAt = bar, tapsAllowed = false)
        val (resuming, _) = dwell.feed(t2, framesFor(1_000), { pauseAt }, targetAt = bar, tapsAllowed = false)
        assertEquals(listOf<PointSelection>(PointSelection.Target(BarTarget.PAUSE)), pausing)
        assertTrue(away.isEmpty())
        assertEquals(listOf<PointSelection>(PointSelection.Target(BarTarget.PAUSE)), resuming)
    }
}
