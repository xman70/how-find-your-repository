package eyeaccess.core.engine.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Frame accounting for the diagnostics overlay and the device benchmark (TEST_PLAN TP-PERF-01). */
class TrackingQualityMonitorTest {

    private fun ms(value: Long): Long = value * 1_000_000L
    private fun s(value: Long): Long = value * 1_000_000_000L

    @Test
    fun beforeStartTheStatisticsAreEmpty() {
        val stats = TrackingQualityMonitor().statistics(ms(5))
        assertEquals(0L, stats.cameraFrames)
        assertNull(stats.latencyMedianMillis)
        assertNull(stats.presenceRate)
    }

    @Test
    fun callsBeforeStartAreRejected() {
        assertThrows(IllegalStateException::class.java) { TrackingQualityMonitor().onCameraFrame(0L) }
    }

    @Test
    fun countsEveryFrameOutcome() {
        val monitor = TrackingQualityMonitor()
        monitor.start(0L)
        // Ten frames 33 ms apart; every other one skipped; frame 3 dropped by the model.
        var processedWithFace = 0
        for (i in 0 until 10) {
            val t = ms(33L * i)
            monitor.onCameraFrame(t)
            if (i % 2 == 1) {
                monitor.onSkipped()
                continue
            }
            monitor.onSubmitted(frameId = i.toLong(), entryNanos = t)
        }
        // Results for frames 0, 2, 6, 8 (4 is dropped silently); face in 0, 2 and 8.
        for (id in listOf(0L, 2L, 6L, 8L)) {
            val face = id != 6L
            if (face) processedWithFace++
            monitor.onResult(id, ms(33L * id + 20), facePresent = face)
        }
        val stats = monitor.statistics(ms(400))
        assertEquals(10L, stats.cameraFrames)
        assertEquals(5L, stats.skippedFrames)
        assertEquals(5L, stats.submittedFrames)
        assertEquals(4L, stats.processedFrames)
        assertEquals(1L, stats.droppedFrames)
        assertEquals(3L, stats.facePresentFrames)
        assertEquals(0.75, stats.presenceRate!!, 1e-9)
        assertEquals(0.2, stats.dropRate!!, 1e-9)
        assertEquals(20.0, stats.latencyMedianMillis!!, 0.0)
    }

    @Test
    fun latencyPercentilesUseNearestRankRoundedUpToWholeMilliseconds() {
        val monitor = TrackingQualityMonitor()
        monitor.start(0L)
        // 100 frames with latencies 1..100 ms (plus 0.4 ms, so each rounds up to the next millisecond).
        for (i in 1..100L) {
            val entry = s(i)
            monitor.onSubmitted(i, entry)
            monitor.onResult(i, entry + ms(i - 1) + 400_000L, facePresent = true)
        }
        val stats = monitor.statistics(s(101))
        assertEquals(50.0, stats.latencyMedianMillis!!, 0.0)
        assertEquals(95.0, stats.latencyP95Millis!!, 0.0)
        assertEquals(99.4, stats.latencyMaxMillis!!, 1e-9)
    }

    @Test
    fun latencyAboveTheHistogramRangeIsReportedAtItsTop() {
        val monitor = TrackingQualityMonitor(maxLatencyMillis = 100)
        monitor.start(0L)
        monitor.onSubmitted(1L, 0L)
        monitor.onResult(1L, ms(250), facePresent = false)
        val stats = monitor.statistics(ms(300))
        assertEquals(100.0, stats.latencyMedianMillis!!, 0.0)
        assertEquals(250.0, stats.latencyMaxMillis!!, 1e-9)
    }

    @Test
    fun resultForAnUnknownFrameIsNotCounted() {
        val monitor = TrackingQualityMonitor()
        monitor.start(0L)
        assertNull(monitor.onResult(99L, ms(10), facePresent = true))
        assertEquals(0L, monitor.statistics(ms(20)).processedFrames)
    }

    @Test
    fun pendingFramesAreBoundedAndTheOverflowCountsAsDropped() {
        val monitor = TrackingQualityMonitor(maxPending = 3)
        monitor.start(0L)
        for (id in 1L..5L) monitor.onSubmitted(id, ms(id))
        assertEquals(2L, monitor.statistics(ms(10)).droppedFrames)
        // Frames 3, 4 and 5 are still known.
        assertEquals(ms(1), monitor.onResult(3L, ms(4), facePresent = true))
    }

    @Test
    fun frameIdsMustIncrease() {
        val monitor = TrackingQualityMonitor()
        monitor.start(0L)
        monitor.onSubmitted(5L, 0L)
        assertThrows(IllegalArgumentException::class.java) { monitor.onSubmitted(5L, 1L) }
    }

    @Test
    fun frameRatesAreMediansOverWholeSecondsIncludingStalls() {
        val monitor = TrackingQualityMonitor()
        monitor.start(0L)
        // Seconds 0-2: 30 frames each; second 3: none (a stall); seconds 4-5: 20 frames each.
        var id = 0L
        for (second in listOf(0L, 1L, 2L, 4L, 5L)) {
            val perSecond = if (second < 3) 30 else 20
            for (k in 0 until perSecond) {
                val t = s(second) + k * (1_000_000_000L / perSecond)
                monitor.onCameraFrame(t)
                monitor.onSubmitted(++id, t)
                monitor.onResult(id, t + ms(5), facePresent = true)
            }
        }
        // Six whole seconds closed: camera counts 30, 30, 30, 0, 20, 20 -> median (20 + 30) / 2.
        val stats = monitor.statistics(s(6))
        assertEquals(25.0, stats.cameraFpsMedian!!, 0.0)
        assertEquals(25.0, stats.processedFpsMedian!!, 0.0)
        assertEquals(s(6), stats.sessionNanos)
    }

    @Test
    fun startBeginsANewSession() {
        val monitor = TrackingQualityMonitor()
        monitor.start(0L)
        monitor.onCameraFrame(ms(1))
        monitor.onSubmitted(1L, ms(1))
        monitor.start(s(10))
        val stats = monitor.statistics(s(10) + ms(500))
        assertEquals(0L, stats.cameraFrames)
        assertEquals(0L, stats.submittedFrames)
        assertNull(stats.cameraFpsMedian)
        // The old frame is forgotten, so its late result is not counted.
        assertNull(monitor.onResult(1L, s(10) + ms(600), facePresent = true))
    }
}
