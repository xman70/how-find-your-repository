package eyeaccess.core.engine.tracking

import eyeaccess.core.model.ProcessingDelegate
import eyeaccess.core.model.ThermalLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Thermal frame-rate limiting and delegate fallback (ARCHITECTURE §7; TEST_PLAN TP-PERF-03, TP-PERF-05). */
class FramePacingTest {

    private val cameraPeriod = 33_333_333L // 30 fps

    private fun acceptedPerSecond(limiter: FrameRateLimiter, seconds: Int = 10): Double {
        val frames = 30 * seconds
        val accepted = (0 until frames).count { limiter.tryAcquire(it * cameraPeriod) }
        return accepted.toDouble() / seconds
    }

    @Test
    fun noLimitLetsEveryFrameThrough() {
        assertEquals(30.0, acceptedPerSecond(FrameRateLimiter()), 0.0)
    }

    @Test
    fun limitsTheAverageRateToTheInterval() {
        val limiter = FrameRateLimiter()
        limiter.intervalNanos = 50_000_000L
        assertEquals(20.0, acceptedPerSecond(limiter), 0.2) // schedule-based: 20 fps, not 15

        val fifteen = FrameRateLimiter().apply { intervalNanos = 66_666_667L }
        assertEquals(15.0, acceptedPerSecond(fifteen), 0.2)

        val ten = FrameRateLimiter().apply { intervalNanos = 100_000_000L }
        assertEquals(10.0, acceptedPerSecond(ten), 0.2)
    }

    @Test
    fun aGapRestartsTheScheduleWithoutABurst() {
        val limiter = FrameRateLimiter().apply { intervalNanos = 100_000_000L }
        assertTrue(limiter.tryAcquire(0L))
        // A two-second gap, then frames at 30 fps: no catch-up burst.
        val start = 2_000_000_000L
        val accepted = (0 until 10).count { limiter.tryAcquire(start + it * cameraPeriod) }
        assertEquals(4, accepted) // at 0, 100, 200 and 300 ms after the gap
    }

    @Test
    fun negativeIntervalIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { FrameRateLimiter().intervalNanos = -1L }
    }

    @Test
    fun thermalPolicyLowersTheRateAsTheDeviceHeatsUp() {
        val policy = ThermalFramePolicy()
        assertEquals(0L, policy.intervalNanos(null))
        assertEquals(0L, policy.intervalNanos(ThermalLevel.NONE))
        assertEquals(0L, policy.intervalNanos(ThermalLevel.LIGHT))
        assertEquals(50_000_000L, policy.intervalNanos(ThermalLevel.MODERATE))
        assertEquals(66_666_667L, policy.intervalNanos(ThermalLevel.SEVERE))
        for (level in listOf(ThermalLevel.CRITICAL, ThermalLevel.EMERGENCY, ThermalLevel.SHUTDOWN)) {
            assertEquals(100_000_000L, policy.intervalNanos(level))
        }
        // Monotonic in the thermal level.
        val intervals = ThermalLevel.entries.map { policy.intervalNanos(it) }
        assertEquals(intervals.sorted(), intervals)
    }

    @Test
    fun cpuIsAlwaysTheLastResort() {
        assertEquals(listOf(ProcessingDelegate.GPU, ProcessingDelegate.CPU), delegateOrder(ProcessingDelegate.GPU))
        assertEquals(listOf(ProcessingDelegate.CPU), delegateOrder(ProcessingDelegate.CPU))
    }

    @Test
    fun fallsBackToTheNextDelegateWhenCreationFails() {
        val gpuFailure = IllegalStateException("no GPU")
        val result = createWithFallback(delegateOrder(ProcessingDelegate.GPU)) { delegate ->
            if (delegate == ProcessingDelegate.GPU) throw gpuFailure
            "landmarker on $delegate"
        }
        assertEquals("landmarker on CPU", result.value)
        assertEquals(ProcessingDelegate.CPU, result.delegate)
        assertEquals(1, result.failures.size)
        assertSame(gpuFailure, result.failures.single().second)
    }

    @Test
    fun linkageErrorsAreCaughtToo() {
        val result = createWithFallback(delegateOrder(ProcessingDelegate.GPU)) { delegate ->
            if (delegate == ProcessingDelegate.GPU) throw UnsatisfiedLinkError("missing library")
            42
        }
        assertEquals(42, result.value)
    }

    @Test
    fun reportsFailureWhenEveryDelegateFails() {
        val result = createWithFallback<String>(delegateOrder(ProcessingDelegate.GPU)) { throw RuntimeException("$it failed") }
        assertNull(result.value)
        assertNull(result.delegate)
        assertEquals(listOf(ProcessingDelegate.GPU, ProcessingDelegate.CPU), result.failures.map { it.first })
    }

    @Test
    fun namesWhatFailedAndWhyButNotTheMessages() {
        val result = createWithFallback<String>(delegateOrder(ProcessingDelegate.GPU)) { delegate ->
            if (delegate == ProcessingDelegate.GPU) throw RuntimeException("a message")
            throw ExceptionInInitializerError(IllegalStateException("another message"))
        }
        assertEquals("GPU: RuntimeException; CPU: ExceptionInInitializerError <- IllegalStateException", result.failureNames())
    }

    @Test
    fun firstSuccessWins() {
        var calls = 0
        val result = createWithFallback(delegateOrder(ProcessingDelegate.GPU)) { calls++; it }
        assertEquals(ProcessingDelegate.GPU, result.value)
        assertEquals(1, calls)
    }
}
