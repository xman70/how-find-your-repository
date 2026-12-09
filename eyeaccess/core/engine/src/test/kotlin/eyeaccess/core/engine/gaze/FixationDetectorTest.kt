package eyeaccess.core.engine.gaze

import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** TP-UNIT-03: I-DT onsets and offsets on synthetic sequences with known fixations. */
class FixationDetectorTest {

    private val frameNanos = 33_333_333L
    private val detector = FixationDetector(maxDispersionPx = 50.0, minDurationNanos = 100_000_000L)

    private fun sequence(vararg points: ScreenPoint?): List<TimedPoint> =
        points.mapIndexed { i, p -> TimedPoint(i * frameNanos, p) }

    private fun jittered(centre: ScreenPoint, count: Int): Array<ScreenPoint> =
        Array(count) { i -> ScreenPoint(centre.x + listOf(-2f, 0f, 2f)[i % 3], centre.y + listOf(1f, -1f)[i % 2]) }

    @Test
    fun findsTwoFixationsSeparatedByASaccade() {
        val a = ScreenPoint(100f, 100f)
        val b = ScreenPoint(800f, 1500f)
        val samples = sequence(*jittered(a, 15), ScreenPoint(300f, 600f), ScreenPoint(600f, 1100f), *jittered(b, 18))
        val fixations = detector.detect(samples)
        assertEquals(2, fixations.size)
        assertEquals(0, fixations[0].startIndex)
        assertEquals(14, fixations[0].endIndex)
        assertEquals(17, fixations[1].startIndex)
        assertEquals(34, fixations[1].endIndex)
        assertEquals(100f, fixations[0].centroid.x, 1f)
        assertEquals(1500f, fixations[1].centroid.y, 1f)
        assertEquals(14 * frameNanos, fixations[0].durationNanos)
    }

    @Test
    fun boundariesStayWithinOneSampleWhenTheSaccadeStartsSlowly() {
        val a = ScreenPoint(100f, 100f)
        // The first saccade sample is still within the dispersion threshold of the fixation.
        val samples = sequence(*jittered(a, 15), ScreenPoint(125f, 110f), ScreenPoint(600f, 1100f), *jittered(ScreenPoint(800f, 1500f), 18))
        val first = detector.detect(samples).first()
        assertTrue(abs(first.startIndex - 0) <= 1)
        assertTrue(abs(first.endIndex - 14) <= 1)
    }

    @Test
    fun dataLossEndsAFixation() {
        val a = ScreenPoint(400f, 400f)
        val fixations = detector.detect(sequence(*jittered(a, 6), null, *jittered(a, 6)))
        assertEquals(listOf(0 to 5, 7 to 12), fixations.map { it.startIndex to it.endIndex })
    }

    @Test
    fun ignoresStillPeriodsShorterThanTheMinimumDuration() {
        assertTrue(detector.detect(sequence(*jittered(ScreenPoint(10f, 10f), 3))).isEmpty())
        assertTrue(detector.detect(emptyList()).isEmpty())
    }

    @Test
    fun movementWiderThanTheThresholdIsNotAFixation() {
        val sweep = Array(20) { i -> ScreenPoint(i * 20f, 0f) }
        assertTrue(detector.detect(sequence(*sweep)).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSamplesOutOfTimeOrder() {
        detector.detect(listOf(TimedPoint(10L, ScreenPoint(0f, 0f)), TimedPoint(5L, ScreenPoint(0f, 0f))))
    }
}
