package eyeaccess.core.engine.tracking

import eyeaccess.core.model.FrameStatistics
import kotlin.math.ceil
import kotlin.math.min

/**
 * Counts what happens to camera frames during one tracking session and summarises it for the
 * diagnostics overlay and the device benchmark (TEST_PLAN TP-PERF-01).
 *
 * Frames are identified by the strictly increasing millisecond timestamp sent to the face
 * model. The model answers in timestamp order and, in live-stream mode, may drop a frame
 * while it is busy without answering it. So when a result arrives, every earlier frame still
 * waiting is counted as dropped.
 *
 * Memory use is constant, so a long soak test (TP-PERF-03) cannot grow it:
 * latency is a histogram of 1 ms bins, frame rates are histograms of per-second counts, and
 * at most [maxPending] submitted frames are remembered.
 *
 * All times are nanoseconds from one monotonic clock owned by the caller (rule R-3).
 * Not thread-safe: the caller serialises calls.
 */
class TrackingQualityMonitor(
    private val maxLatencyMillis: Int = 2_000,
    private val maxPending: Int = 64,
) {
    init {
        require(maxLatencyMillis > 0) { "maxLatencyMillis must be positive" }
        require(maxPending > 0) { "maxPending must be positive" }
    }

    private class Pending(val frameId: Long, val entryNanos: Long)

    private val latencyHistogram = LongArray(maxLatencyMillis + 1) // last bin: at or above the maximum
    private val pending = ArrayDeque<Pending>()
    private val cameraRate = PerSecondCounter()
    private val processedRate = PerSecondCounter()

    private var startNanos = 0L
    private var started = false
    private var cameraFrames = 0L
    private var skippedFrames = 0L
    private var submittedFrames = 0L
    private var processedFrames = 0L
    private var droppedFrames = 0L
    private var facePresentFrames = 0L
    private var latencyCount = 0L
    private var latencyMaxNanos = 0L

    /** Starts a new session at [nowNanos], forgetting everything measured so far. */
    fun start(nowNanos: Long) {
        started = true
        startNanos = nowNanos
        latencyHistogram.fill(0)
        pending.clear()
        cameraRate.start(nowNanos)
        processedRate.start(nowNanos)
        cameraFrames = 0
        skippedFrames = 0
        submittedFrames = 0
        processedFrames = 0
        droppedFrames = 0
        facePresentFrames = 0
        latencyCount = 0
        latencyMaxNanos = 0
    }

    /** The analyzer received a camera frame at [timestampNanos]. */
    fun onCameraFrame(timestampNanos: Long) {
        checkStarted()
        cameraFrames++
        cameraRate.record(timestampNanos)
    }

    /** A camera frame was not submitted, because of the frame-rate limit. */
    fun onSkipped() {
        checkStarted()
        skippedFrames++
    }

    /**
     * A frame received at [entryNanos] was submitted with id [frameId]. Ids must increase.
     * If more than [maxPending] frames are waiting, the oldest is counted as dropped.
     */
    fun onSubmitted(frameId: Long, entryNanos: Long) {
        checkStarted()
        require(pending.isEmpty() || frameId > pending.last().frameId) { "Frame ids must increase" }
        submittedFrames++
        pending.addLast(Pending(frameId, entryNanos))
        while (pending.size > maxPending) {
            pending.removeFirst()
            droppedFrames++
        }
    }

    /**
     * The result for frame [frameId] became available at [doneNanos].
     *
     * @return the frame's processing latency in nanoseconds, or null if the frame is unknown
     *   (for example, submitted before [start]); such a result is not counted.
     */
    fun onResult(frameId: Long, doneNanos: Long, facePresent: Boolean): Long? {
        checkStarted()
        while (pending.isNotEmpty() && pending.first().frameId < frameId) {
            pending.removeFirst()
            droppedFrames++
        }
        val match = pending.firstOrNull()?.takeIf { it.frameId == frameId } ?: return null
        pending.removeFirst()
        processedFrames++
        if (facePresent) facePresentFrames++
        processedRate.record(doneNanos)
        val latency = (doneNanos - match.entryNanos).coerceAtLeast(0L)
        val bin = min(ceil(latency / NANOS_PER_MILLI).toLong(), maxLatencyMillis.toLong()).toInt()
        latencyHistogram[bin]++
        latencyCount++
        if (latency > latencyMaxNanos) latencyMaxNanos = latency
        return latency
    }

    /** A summary of the session so far, at [nowNanos]. Frame rates count whole seconds only. */
    fun statistics(nowNanos: Long): FrameStatistics {
        if (!started) return FrameStatistics.EMPTY
        cameraRate.advanceTo(nowNanos)
        processedRate.advanceTo(nowNanos)
        return FrameStatistics(
            sessionNanos = (nowNanos - startNanos).coerceAtLeast(0L),
            cameraFrames = cameraFrames,
            skippedFrames = skippedFrames,
            submittedFrames = submittedFrames,
            processedFrames = processedFrames,
            droppedFrames = droppedFrames,
            facePresentFrames = facePresentFrames,
            cameraFpsMedian = cameraRate.median(),
            processedFpsMedian = processedRate.median(),
            latencyMedianMillis = latencyPercentile(0.50),
            latencyP95Millis = latencyPercentile(0.95),
            latencyMaxMillis = if (latencyCount > 0) latencyMaxNanos / NANOS_PER_MILLI else null,
        )
    }

    /** Nearest-rank percentile, in whole milliseconds (each result rounded up). */
    private fun latencyPercentile(fraction: Double): Double? {
        if (latencyCount == 0L) return null
        val rank = ceil(fraction * latencyCount).toLong().coerceIn(1L, latencyCount)
        var seen = 0L
        for (bin in latencyHistogram.indices) {
            seen += latencyHistogram[bin]
            if (seen >= rank) return bin.toDouble()
        }
        return maxLatencyMillis.toDouble()
    }

    private fun checkStarted() = check(started) { "start() must be called first" }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000.0
    }
}

/**
 * Counts events per whole second since [start] and keeps a histogram of those counts, so the
 * median rate over a session of any length needs constant memory. Counts above
 * [maxPerSecond] are clamped to it.
 */
internal class PerSecondCounter(private val maxPerSecond: Int = 240) {
    private val histogram = LongArray(maxPerSecond + 1)
    private var windowStartNanos = 0L
    private var windowCount = 0
    private var windows = 0L

    fun start(nowNanos: Long) {
        histogram.fill(0)
        windowStartNanos = nowNanos
        windowCount = 0
        windows = 0
    }

    fun record(timestampNanos: Long) {
        advanceTo(timestampNanos)
        if (timestampNanos >= windowStartNanos) windowCount++
    }

    /** Closes every whole second that ended at or before [nowNanos]; seconds without events count as 0. */
    fun advanceTo(nowNanos: Long) {
        val elapsed = nowNanos - windowStartNanos
        if (elapsed < NANOS_PER_SECOND) return
        val closed = elapsed / NANOS_PER_SECOND
        histogram[min(windowCount, maxPerSecond)]++
        histogram[0] += closed - 1
        windows += closed
        windowStartNanos += closed * NANOS_PER_SECOND
        windowCount = 0
    }

    /** Median events per second over the closed seconds, or null if none has closed. */
    fun median(): Double? {
        if (windows == 0L) return null
        val lower = valueAt((windows - 1) / 2)
        val upper = valueAt(windows / 2)
        return (lower + upper) / 2.0
    }

    private fun valueAt(index: Long): Int {
        var seen = 0L
        for (count in histogram.indices) {
            seen += histogram[count]
            if (seen > index) return count
        }
        return maxPerSecond
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}
