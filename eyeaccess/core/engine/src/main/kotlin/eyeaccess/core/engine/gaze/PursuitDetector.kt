package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A point that travels round a circle once every [periodNanos], in window coordinates. The pursuit
 * panel draws its targets with [positionAt] and the detector correlates with the same function, so
 * both must be given times from the same clock: `System.nanoTime()`, which also stamps camera
 * frames.
 */
data class PursuitOrbit(
    val centreX: Float,
    val centreY: Float,
    val radiusPx: Float,
    val periodNanos: Long,
    val phaseRadians: Double,
) {
    init {
        require(radiusPx > 0f && radiusPx.isFinite()) { "radiusPx must be positive" }
        require(periodNanos > 0L) { "periodNanos must be positive" }
    }

    /** The position at [timestampNanos]. Screen y grows downwards, so the point moves clockwise. */
    fun positionAt(timestampNanos: Long): ScreenPoint {
        val turns = Math.floorMod(timestampNanos, periodNanos).toDouble() / periodNanos
        val angle = phaseRadians + 2.0 * PI * turns
        return ScreenPoint((centreX + radiusPx * cos(angle)).toFloat(), (centreY + radiusPx * sin(angle)).toFloat())
    }
}

data class PursuitTarget(val id: TargetId, val orbit: PursuitOrbit)

/**
 * Pursuit selection (ADR-040; Vidal, Bulling and Gellersen, 2013; Drewes, Khamis and Alt, 2018).
 *
 * @property windowNanos the correlation window.
 * @property minSpanNanos the window must span at least this long before any target can match.
 *   Over a short arc every path is nearly straight, and in simulation a window of 0.6 s let a
 *   mirrored or rotated image select a wrong target; 0.9 s did not.
 * @property minFrames frames needed in the window before any target can match.
 * @property threshold the Pearson correlation needed on both axes.
 * @property confirmNanos how long the same target must keep matching before it is selected.
 * @property refractoryNanos time after a selection during which nothing is selected.
 */
data class PursuitConfig(
    val windowNanos: Long = 1_000_000_000L,
    val minSpanNanos: Long = 900_000_000L,
    val minFrames: Int = 10,
    val threshold: Double = 0.8,
    val confirmNanos: Long = 300_000_000L,
    val refractoryNanos: Long = 1_000_000_000L,
) {
    init {
        require(windowNanos > 0L && confirmNanos >= 0L && refractoryNanos >= 0L) { "Times must not be negative" }
        require(minSpanNanos in 0L..windowNanos) { "minSpanNanos must be within the window" }
        require(minFrames >= 3) { "minFrames must be at least 3" }
        require(threshold > 0.0 && threshold < 1.0) { "threshold must be in (0, 1)" }
    }
}

/**
 * @property candidate the target that matches now, if any.
 * @property correlation the smaller of its two correlations, or 0.
 * @property selected the target selected by this frame, if any.
 */
data class PursuitStep(val candidate: TargetId?, val correlation: Double, val selected: TargetId?)

/**
 * Selects the moving target whose path the eyes follow, by correlating the iris position in the
 * camera image with each target's path. Correlation ignores offset and scale, so no calibration is
 * needed. The camera frame is upright and not mirrored: the iris moves towards the image's left
 * when the person looks to the screen's right, so the horizontal feature is negated; it moves
 * down when they look down. Not thread-safe: call it from one thread.
 */
class PursuitDetector(
    private val targets: List<PursuitTarget>,
    private val config: PursuitConfig = PursuitConfig(),
) {
    init {
        require(targets.map { it.id }.toSet().size == targets.size) { "Target ids must be unique" }
    }

    private class Entry(val timestampNanos: Long, val gx: Double, val gy: Double)

    private val window = ArrayDeque<Entry>()
    private var candidate: TargetId? = null
    private var candidateSinceNanos = 0L
    private var refractoryUntilNanos = Long.MIN_VALUE

    fun reset() {
        window.clear()
        candidate = null
    }

    fun onFrame(frame: GazeFrame): PursuitStep {
        val features = frame.features
        val t = frame.timestampNanos
        if (frame.state != TrackingState.TRACKING || features == null) {
            reset()
            return PursuitStep(null, 0.0, null)
        }
        val last = window.lastOrNull()
        if (last != null && t <= last.timestampNanos) {
            // A camera clock that started again, or a repeated frame: start a new window.
            reset()
        }
        window.addLast(Entry(t, -features.centreU, features.centreV))
        while (window.isNotEmpty() && t - window.first().timestampNanos > config.windowNanos) window.removeFirst()
        val span = t - window.first().timestampNanos
        if (t < refractoryUntilNanos || window.size < config.minFrames || span < config.minSpanNanos) {
            candidate = null
            return PursuitStep(null, 0.0, null)
        }
        var best: TargetId? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (target in targets) {
            val positions = window.map { target.orbit.positionAt(it.timestampNanos) }
            val rx = pearson(window.map { it.gx }, positions.map { it.x.toDouble() })
            val ry = pearson(window.map { it.gy }, positions.map { it.y.toDouble() })
            val score = minOf(rx, ry)
            if (score > bestScore) {
                bestScore = score
                best = target.id
            }
        }
        if (best == null || bestScore < config.threshold) {
            candidate = null
            return PursuitStep(null, bestScore.coerceAtLeast(0.0), null)
        }
        if (best != candidate) {
            candidate = best
            candidateSinceNanos = t
        }
        if (t - candidateSinceNanos < config.confirmNanos) return PursuitStep(best, bestScore, null)
        refractoryUntilNanos = t + config.refractoryNanos
        reset()
        return PursuitStep(best, bestScore, best)
    }

    companion object {
        /** Pearson's correlation of [a] and [b]; 0 when either does not vary. */
        fun pearson(a: List<Double>, b: List<Double>): Double {
            require(a.size == b.size) { "Series must have the same length" }
            if (a.size < 2) return 0.0
            val meanA = a.average()
            val meanB = b.average()
            var covariance = 0.0
            var varianceA = 0.0
            var varianceB = 0.0
            for (i in a.indices) {
                val da = a[i] - meanA
                val db = b[i] - meanB
                covariance += da * db
                varianceA += da * da
                varianceB += db * db
            }
            if (varianceA <= 1e-18 || varianceB <= 1e-18) return 0.0
            return covariance / sqrt(varianceA * varianceB)
        }
    }
}
