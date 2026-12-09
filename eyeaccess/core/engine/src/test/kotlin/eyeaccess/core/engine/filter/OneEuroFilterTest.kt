package eyeaccess.core.engine.filter

import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/** TEST_PLAN TP-UNIT-01: the 1€ filter (Casiez, Roussel and Vogel, 2012). */
class OneEuroFilterTest {

    private val step60Hz = 16_666_667L // nanoseconds

    @Test
    fun firstSampleIsReturnedUnchanged() {
        assertEquals(42.0, OneEuroFilter(minCutoffHz = 1.0, beta = 0.5).filter(42.0, 123L), 0.0)
    }

    @Test
    fun alphaFollowsTheFirstOrderLowPassDefinition() {
        // alpha = 1 / (1 + tau / dt), tau = 1 / (2 pi fc)
        val dt = 1.0 / 60.0
        val tau = 1.0 / (2.0 * PI * 1.0)
        assertEquals(1.0 / (1.0 + tau / dt), OneEuroFilter.alpha(1.0, dt), 1e-12)
        assertEquals(0.094_8, OneEuroFilter.alpha(1.0, dt), 1e-4)
    }

    @Test
    fun withBetaZeroTheStepResponseIsExactlyExponentialSmoothing() {
        val filter = OneEuroFilter(minCutoffHz = 1.0, beta = 0.0)
        filter.filter(0.0, 0L)
        val alpha = OneEuroFilter.alpha(1.0, step60Hz / 1e9)
        for (n in 1..30) {
            val expected = 1.0 - (1.0 - alpha).pow(n)
            assertEquals("sample $n", expected, filter.filter(1.0, n * step60Hz), 1e-9)
        }
    }

    @Test
    fun stepResponseConvergesToTheNewValue() {
        val filter = OneEuroFilter(minCutoffHz = 1.0, beta = 0.007)
        filter.filter(0.0, 0L)
        var output = 0.0
        for (n in 1..180) output = filter.filter(100.0, n * step60Hz) // 3 s
        assertEquals(100.0, output, 0.01)
    }

    @Test
    fun reducesJitterOnStationaryNoise() {
        val random = Random(20261209L)
        val raw = DoubleArray(600) { 500.0 + 5.0 * random.nextGaussian() } // 20 s at 30 Hz
        val step30Hz = 33_333_333L

        fun stdDevAfterFiltering(filter: OneEuroFilter): Double {
            val out = raw.mapIndexed { i, x -> filter.filter(x, i * step30Hz) }.drop(60) // skip the first 2 s
            return stdDev(out)
        }

        val rawStdDev = stdDev(raw.drop(60))
        // beta = 0: plain exponential smoothing; white-noise variance ratio is alpha / (2 - alpha).
        val alpha = OneEuroFilter.alpha(1.0, step30Hz / 1e9)
        val expectedRatio = sqrt(alpha / (2.0 - alpha))
        val ratioBetaZero = stdDevAfterFiltering(OneEuroFilter(minCutoffHz = 1.0, beta = 0.0)) / rawStdDev
        assertEquals(expectedRatio, ratioBetaZero, 0.05)
        // A typical speed coefficient keeps most of the jitter reduction.
        val ratioWithBeta = stdDevAfterFiltering(OneEuroFilter(minCutoffHz = 1.0, beta = 0.007)) / rawStdDev
        assertTrue("jitter ratio $ratioWithBeta", ratioWithBeta < 0.5)
    }

    @Test
    fun lagFallsAsSpeedRises() {
        fun timeLagSeconds(speedPerSecond: Double): Double {
            val filter = OneEuroFilter(minCutoffHz = 1.0, beta = 0.01)
            var lagged = 0.0
            for (n in 0..120) { // 2 s at 60 Hz: long enough to settle
                val t = n * step60Hz
                val x = speedPerSecond * t / 1e9
                lagged = x - filter.filter(x, t)
            }
            return lagged / speedPerSecond
        }

        val slow = timeLagSeconds(100.0)
        val fast = timeLagSeconds(2_000.0)
        assertTrue("slow lag $slow s, fast lag $fast s", fast < slow / 2.0)
        assertTrue(fast > 0.0)
    }

    @Test
    fun duplicateTimestampReturnsThePreviousOutputAndKeepsTheState() {
        val filter = OneEuroFilter(minCutoffHz = 1.0, beta = 0.1)
        val reference = OneEuroFilter(minCutoffHz = 1.0, beta = 0.1)
        filter.filter(10.0, 0L)
        reference.filter(10.0, 0L)
        val previous = filter.filter(20.0, step60Hz)
        reference.filter(20.0, step60Hz)

        val duplicate = filter.filter(1_000.0, step60Hz) // dt = 0
        assertEquals(previous, duplicate, 0.0)
        assertTrue(duplicate.isFinite())

        // The ignored sample left no trace: both filters continue identically.
        assertEquals(reference.filter(25.0, 2 * step60Hz), filter.filter(25.0, 2 * step60Hz), 0.0)
    }

    @Test
    fun outOfOrderTimestampIsIgnored() {
        val filter = OneEuroFilter(minCutoffHz = 1.0, beta = 0.1)
        filter.filter(0.0, 10 * step60Hz)
        val previous = filter.filter(5.0, 11 * step60Hz)
        val outOfOrder = filter.filter(-500.0, 3 * step60Hz)
        assertEquals(previous, outOfOrder, 0.0)
        assertTrue(outOfOrder.isFinite())
    }

    @Test
    fun rejectsNonFiniteInput() {
        val filter = OneEuroFilter()
        filter.filter(1.0, 0L)
        assertThrows(IllegalArgumentException::class.java) { filter.filter(Double.NaN, step60Hz) }
        assertThrows(IllegalArgumentException::class.java) { filter.filter(Double.POSITIVE_INFINITY, step60Hz) }
    }

    @Test
    fun rejectsInvalidParameters() {
        assertThrows(IllegalArgumentException::class.java) { OneEuroFilter(minCutoffHz = 0.0) }
        assertThrows(IllegalArgumentException::class.java) { OneEuroFilter(beta = -0.1) }
        assertThrows(IllegalArgumentException::class.java) { OneEuroFilter(derivativeCutoffHz = Double.NaN) }
    }

    @Test
    fun resetForgetsHistory() {
        val filter = OneEuroFilter(minCutoffHz = 1.0)
        filter.filter(0.0, 0L)
        filter.filter(10.0, step60Hz)
        filter.reset()
        assertEquals(77.0, filter.filter(77.0, 2 * step60Hz), 0.0)
    }

    @Test
    fun twoDimensionalFilterFiltersEachAxisIndependently() {
        val filter2D = OneEuroFilter2D(minCutoffHz = 1.5, beta = 0.02)
        val x = OneEuroFilter(minCutoffHz = 1.5, beta = 0.02)
        val y = OneEuroFilter(minCutoffHz = 1.5, beta = 0.02)
        val random = Random(7L)
        for (n in 0..90) {
            val t = n * step60Hz
            val point = ScreenPoint((300 + 40 * random.nextGaussian()).toFloat(), (900 - 3 * n + random.nextGaussian()).toFloat())
            val filtered = filter2D.filter(point, t)
            assertEquals(x.filter(point.x.toDouble(), t).toFloat(), filtered.x, 0f)
            assertEquals(y.filter(point.y.toDouble(), t).toFloat(), filtered.y, 0f)
        }
    }

    private fun stdDev(values: List<Double>): Double {
        val mean = values.average()
        return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
    }
}
