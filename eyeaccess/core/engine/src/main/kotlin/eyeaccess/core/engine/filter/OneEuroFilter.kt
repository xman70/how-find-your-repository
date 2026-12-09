package eyeaccess.core.engine.filter

import eyeaccess.core.model.ScreenPoint
import kotlin.math.PI
import kotlin.math.abs

/**
 * The 1€ filter (Casiez, Roussel and Vogel, 2012): a first-order low-pass filter whose cutoff
 * frequency rises with the signal's speed. Slow movement is smoothed strongly, which removes
 * jitter; fast movement is followed closely, which keeps lag low.
 *
 * For each sample, with Δt the time since the previous sample:
 * - the speed is (x − previous raw x) / Δt, smoothed with the fixed cutoff [derivativeCutoffHz];
 * - cutoff = [minCutoffHz] + [beta] · |smoothed speed|;
 * - output = α·x + (1 − α)·previous output, with α = 1 / (1 + τ/Δt) and τ = 1 / (2π·cutoff).
 *
 * This follows the authors' reference implementation, including its use of the previous raw
 * value for the speed and of the first speed value unsmoothed.
 *
 * Time is given in nanoseconds (rule R-3: the caller owns the clock). A sample whose time is
 * not after the previous one (a duplicate or out-of-order timestamp) leaves the state unchanged
 * and returns the previous output, so the filter never divides by zero or returns NaN.
 * Not thread-safe.
 */
class OneEuroFilter(
    val minCutoffHz: Double = 1.0,
    val beta: Double = 0.0,
    val derivativeCutoffHz: Double = 1.0,
) {
    init {
        require(minCutoffHz > 0.0 && minCutoffHz.isFinite()) { "minCutoffHz must be positive and finite" }
        require(beta >= 0.0 && beta.isFinite()) { "beta must be finite and not negative" }
        require(derivativeCutoffHz > 0.0 && derivativeCutoffHz.isFinite()) {
            "derivativeCutoffHz must be positive and finite"
        }
    }

    private var hasValue = false
    private var hasDerivative = false
    private var lastTimeNanos = 0L
    private var lastRaw = 0.0
    private var lastOutput = 0.0
    private var lastDerivative = 0.0

    /** Forgets all history; the next sample is returned unchanged. */
    fun reset() {
        hasValue = false
        hasDerivative = false
    }

    /** Filters [value] observed at [timestampNanos]. [value] must be finite. */
    fun filter(value: Double, timestampNanos: Long): Double {
        require(value.isFinite()) { "value must be finite" }
        if (!hasValue) {
            hasValue = true
            lastTimeNanos = timestampNanos
            lastRaw = value
            lastOutput = value
            return value
        }
        val elapsedNanos = timestampNanos - lastTimeNanos
        if (elapsedNanos <= 0L) return lastOutput

        val dt = elapsedNanos / NANOS_PER_SECOND
        val speed = (value - lastRaw) / dt
        val smoothedSpeed = if (hasDerivative) {
            lowPass(speed, lastDerivative, alpha(derivativeCutoffHz, dt))
        } else {
            speed
        }
        val cutoff = minCutoffHz + beta * abs(smoothedSpeed)
        val output = lowPass(value, lastOutput, alpha(cutoff, dt))

        hasDerivative = true
        lastDerivative = smoothedSpeed
        lastTimeNanos = timestampNanos
        lastRaw = value
        lastOutput = output
        return output
    }

    companion object {
        private const val NANOS_PER_SECOND = 1_000_000_000.0

        /** Smoothing factor of a first-order low-pass filter with cutoff [cutoffHz] sampled every [dtSeconds]. */
        fun alpha(cutoffHz: Double, dtSeconds: Double): Double {
            val tau = 1.0 / (2.0 * PI * cutoffHz)
            return 1.0 / (1.0 + tau / dtSeconds)
        }

        private fun lowPass(value: Double, previous: Double, alpha: Double): Double =
            alpha * value + (1.0 - alpha) * previous
    }
}

/**
 * Two independent [OneEuroFilter]s, one per axis, as in the original method. Used for the
 * gaze point from Phase 3 (ARCHITECTURE §5, step 5).
 */
class OneEuroFilter2D(
    minCutoffHz: Double = 1.0,
    beta: Double = 0.0,
    derivativeCutoffHz: Double = 1.0,
) {
    private val x = OneEuroFilter(minCutoffHz, beta, derivativeCutoffHz)
    private val y = OneEuroFilter(minCutoffHz, beta, derivativeCutoffHz)

    fun reset() {
        x.reset()
        y.reset()
    }

    /** Filters [point] observed at [timestampNanos]. Both coordinates must be finite. */
    fun filter(point: ScreenPoint, timestampNanos: Long): ScreenPoint = ScreenPoint(
        x.filter(point.x.toDouble(), timestampNanos).toFloat(),
        y.filter(point.y.toDouble(), timestampNanos).toFloat(),
    )
}
