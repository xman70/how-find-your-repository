package eyeaccess.core.engine.gaze

import eyeaccess.core.model.ScreenPoint

/** A pointer estimate at one instant; [point] is null when there was none (data loss). */
data class TimedPoint(val timestampNanos: Long, val point: ScreenPoint?)

/**
 * One fixation: samples [startIndex] to [endIndex] (inclusive) of the input.
 *
 * @property centroid the mean of the fixation's points.
 */
data class Fixation(
    val startIndex: Int,
    val endIndex: Int,
    val startNanos: Long,
    val endNanos: Long,
    val centroid: ScreenPoint,
) {
    val durationNanos: Long get() = endNanos - startNanos
    val sampleCount: Int get() = endIndex - startIndex + 1
}

/**
 * Dispersion-threshold identification of fixations, I-DT (Salvucci and Goldberg, 2000).
 *
 * A window that spans at least [minDurationNanos] is a fixation when its dispersion,
 * (max x − min x) + (max y − min y), is at most [maxDispersionPx]; it is then extended while the
 * dispersion stays within the threshold. Otherwise the window's first sample is dropped and the
 * search continues. A sample without a point ends a fixation: windows never span data loss.
 *
 * The thresholds are set by the caller, in pixels and nanoseconds. Pure; no state.
 */
class FixationDetector(val maxDispersionPx: Double, val minDurationNanos: Long) {

    init {
        require(maxDispersionPx > 0.0 && maxDispersionPx.isFinite()) { "maxDispersionPx must be positive and finite" }
        require(minDurationNanos >= 0L) { "minDurationNanos must not be negative" }
    }

    fun detect(samples: List<TimedPoint>): List<Fixation> {
        for (i in 1 until samples.size) {
            require(samples[i].timestampNanos >= samples[i - 1].timestampNanos) { "Samples must be in time order" }
        }
        val fixations = mutableListOf<Fixation>()
        var segmentStart = 0
        while (segmentStart < samples.size) {
            if (samples[segmentStart].point == null) {
                segmentStart++
                continue
            }
            var segmentEnd = segmentStart
            while (segmentEnd + 1 < samples.size && samples[segmentEnd + 1].point != null) segmentEnd++
            detectInSegment(samples, segmentStart, segmentEnd, fixations)
            segmentStart = segmentEnd + 1
        }
        return fixations
    }

    private fun detectInSegment(samples: List<TimedPoint>, first: Int, last: Int, out: MutableList<Fixation>) {
        var start = first
        while (start <= last) {
            var end = start
            while (end <= last && samples[end].timestampNanos - samples[start].timestampNanos < minDurationNanos) end++
            if (end > last) return
            if (dispersion(samples, start, end) <= maxDispersionPx) {
                while (end + 1 <= last && dispersion(samples, start, end + 1) <= maxDispersionPx) end++
                out += fixation(samples, start, end)
                start = end + 1
            } else {
                start++
            }
        }
    }

    private fun dispersion(samples: List<TimedPoint>, start: Int, end: Int): Double {
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (i in start..end) {
            val p = samples[i].point!!
            minX = minOf(minX, p.x.toDouble())
            maxX = maxOf(maxX, p.x.toDouble())
            minY = minOf(minY, p.y.toDouble())
            maxY = maxOf(maxY, p.y.toDouble())
        }
        return (maxX - minX) + (maxY - minY)
    }

    private fun fixation(samples: List<TimedPoint>, start: Int, end: Int): Fixation {
        val points = (start..end).map { samples[it].point!! }
        return Fixation(
            startIndex = start,
            endIndex = end,
            startNanos = samples[start].timestampNanos,
            endNanos = samples[end].timestampNanos,
            centroid = ScreenPoint(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat()),
        )
    }
}
