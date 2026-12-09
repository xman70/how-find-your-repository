package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.interaction.AdaptiveGrid
import eyeaccess.core.model.OutputCorrection
import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectionAndTargetRunTest {

    private val targets = TargetLayouts.QUICK.map { it.on(GazeFixtures.SCREEN) }

    private fun corrected(result: CorrectionResult, estimate: ScreenPoint) =
        (result as CorrectionResult.Success).correction.apply(estimate)

    @Test
    fun quickRecalibrationRecoversAShift() {
        val samples = targets.mapIndexed { i, t -> CorrectionSample(i, t, ScreenPoint(t.x + 30f, t.y - 20f)) }
        val result = CorrectionFitter.fit(samples)
        assertFalse((result as CorrectionResult.Success).affine)
        val back = corrected(result, ScreenPoint(530f, 980f))
        assertEquals(500f, back.x, 0.01f)
        assertEquals(1000f, back.y, 0.01f)
    }

    @Test
    fun quickRecalibrationRecoversScaleWithTheAffineCorrection() {
        val samples = targets.mapIndexed { i, t -> CorrectionSample(i, t, ScreenPoint(0.8f * t.x + 100f, 0.8f * t.y + 200f)) }
        val result = CorrectionFitter.fit(samples)
        assertTrue((result as CorrectionResult.Success).affine)
        val back = corrected(result, ScreenPoint(0.8f * 700f + 100f, 0.8f * 300f + 200f))
        assertEquals(700f, back.x, 1f)
        assertEquals(300f, back.y, 1f)
    }

    @Test
    fun correctionNeedsTwoTargetsAndComposesInOrder() {
        assertEquals(CorrectionResult.Failure(FitFailure.TOO_FEW_TARGETS), CorrectionFitter.fit(listOf(CorrectionSample(0, targets[0], targets[0]))))
        val shift = OutputCorrection(10.0, 1.0, 0.0, 0.0, 0.0, 1.0)
        val doubleX = OutputCorrection(0.0, 2.0, 0.0, 0.0, 0.0, 1.0)
        assertEquals(ScreenPoint(30f, 7f), shift.then(doubleX).apply(ScreenPoint(5f, 7f)))
        assertEquals(ScreenPoint(20f, 7f), doubleX.then(shift).apply(ScreenPoint(5f, 7f)))
    }

    private val ms = 1_000_000L

    /** Drives one target with frames every 50 ms from [start]; returns the events and the next free time. */
    private fun <T> drive(run: TargetRun<T>, start: Long, sample: T, usable: (Int) -> Boolean): Pair<List<TargetEvent>, Long> {
        val events = mutableListOf<TargetEvent>()
        var k = 0
        while (true) {
            val event = run.onFrame(start + k * 50 * ms, sample, usable(k))
            events += event
            k++
            if (event == TargetEvent.TARGET_FINISHED || event == TargetEvent.TARGET_REPEATED || event == TargetEvent.RUN_FINISHED) break
        }
        return events to start + k * 50 * ms
    }

    @Test
    fun recordsOnlyAfterSettlingAndAdvances() {
        val run = TargetRun<Int>(2)
        val (events, next) = drive(run, 0L, 1) { true }
        assertEquals(TargetEvent.TARGET_STARTED, events.first())
        assertEquals(TargetEvent.TARGET_FINISHED, events.last())
        // Frames at 400…1500 ms are kept: 23 of them.
        assertEquals(23, run.results.single().totalSamples)
        assertEquals(1, run.targetIndex)
        assertEquals(TargetEvent.RUN_FINISHED, drive(run, next, 1) { true }.first.last())
        assertTrue(run.finished)
        assertEquals(TargetEvent.NONE, run.onFrame(next + 10_000 * ms, 1, true))
    }

    @Test
    fun repeatsATargetWithTooManyLostFramesThenGivesUp() {
        val run = TargetRun<Int>(2)
        val (first, t1) = drive(run, 0L, 0) { k -> k % 2 == 0 }
        assertEquals(TargetEvent.TARGET_REPEATED, first.last())
        assertEquals(2, run.attempt)
        val (_, t2) = drive(run, t1, 0) { true }
        assertEquals(2, run.results.single().attempts)
        assertTrue(run.results.single().accepted)

        val (a, t3) = drive(run, t2, 0) { false }
        val (b, t4) = drive(run, t3, 0) { false }
        val (c, _) = drive(run, t4, 0) { false }
        assertEquals(listOf(TargetEvent.TARGET_REPEATED, TargetEvent.TARGET_REPEATED, TargetEvent.RUN_FINISHED), listOf(a.last(), b.last(), c.last()))
        assertFalse(run.results[1].accepted)
        assertEquals(3, run.results[1].attempts)
    }

    @Test
    fun validationKeepsGapsAndNeverRepeats() {
        val run = TargetRun<String?>(1, TargetRun.Settings(repeatInvalidTargets = false))
        val (events, _) = drive(run, 0L, null) { false }
        assertEquals(TargetEvent.RUN_FINISHED, events.last())
        assertEquals(0, run.results.single().usableSamples)
        assertTrue(run.results.single().accepted)
    }

    @Test
    fun restartsTheTargetWhenTimeGoesBackwards() {
        val run = TargetRun<Int>(1)
        drive(run, 10_000 * ms, 0) { k -> k < 20 } // ends with a repeat: too many unusable frames
        assertEquals(TargetEvent.TARGET_STARTED, run.onFrame(5_000 * ms, 0, true))
        assertEquals(TargetEvent.TARGET_STARTED, run.onFrame(1_000 * ms, 0, true)) // backwards again
        assertEquals(0f, run.progress)
        val (events, _) = drive(run, 1_050 * ms, 0) { true }
        assertEquals(TargetEvent.RUN_FINISHED, events.last())
    }

    @Test
    fun layoutsMatchTheDesign() {
        assertEquals(9, TargetLayouts.CALIBRATION.toSet().size)
        assertEquals(12, TargetLayouts.VALIDATION.toSet().size)
        assertTrue(TargetLayouts.VALIDATION.none { it in TargetLayouts.CALIBRATION })
        val regions = TargetLayouts.VALIDATION.map { ValidationMetrics.regionOf(it.on(GazeFixtures.SCREEN), GazeFixtures.SCREEN) }.toSet()
        assertEquals((0..8).toSet(), regions)
        assertTrue(TargetLayouts.CALIBRATION.containsAll(TargetLayouts.QUICK))
    }

    @Test
    fun adaptiveGridNeverShrinksCellsBelowThePitch() {
        val grid = AdaptiveGrid.layout(1000f, 2000f, 100.0, 1.2)!!
        assertEquals(8, grid.columns)
        assertEquals(16, grid.rows)
        assertEquals(125f, grid.cellWidthPx, 1e-3f)
        assertEquals(5, AdaptiveGrid.layout(1000f, 2000f, 100.0, 1.2, maxColumns = 5)!!.columns)
        assertNull(AdaptiveGrid.layout(100f, 2000f, 100.0, 1.2))
        assertEquals(1, AdaptiveGrid.pages(0, grid))
        assertEquals(1, AdaptiveGrid.pages(128, grid))
        assertEquals(2, AdaptiveGrid.pages(129, grid))
    }
}
