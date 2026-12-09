package eyeaccess.core.engine.gaze

import eyeaccess.core.model.OutputCorrection
import eyeaccess.core.model.ScreenPoint
import kotlin.math.sqrt

/** The stored model's estimate for one frame while the person looked at target [targetIndex]. */
data class CorrectionSample(val targetIndex: Int, val target: ScreenPoint, val estimate: ScreenPoint)

sealed interface CorrectionResult {
    /**
     * @property correction maps the stored model's output to the corrected point.
     * @property affine false when only a shift was fitted.
     */
    data class Success(val correction: OutputCorrection, val affine: Boolean, val cvRmsPx: Double) : CorrectionResult
    data class Failure(val reason: FitFailure) : CorrectionResult
}

/** Composes two corrections: the result applies [this] first, then [next]. */
fun OutputCorrection.then(next: OutputCorrection): OutputCorrection = OutputCorrection(
    ax = next.ax + next.bx * ax + next.cx * ay,
    bx = next.bx * bx + next.cx * by,
    cx = next.bx * cx + next.cx * cy,
    ay = next.ay + next.by * ax + next.cy * ay,
    by = next.by * bx + next.cy * by,
    cy = next.by * cx + next.cy * cy,
)

/**
 * Quick recalibration (ARCHITECTURE §8): fits a correction to the stored model's output from a
 * few targets, with the stored model as the prior.
 *
 * The correction predicts the residual (target − estimate) on each axis, either as a constant
 * shift or as an affine function of the estimate. The affine slopes are ridge-penalised, so a
 * large λ shrinks the correction to a shift and the stored mapping is kept. λ and the form are
 * chosen by leave-one-target-out cross-validation with the one-standard-error rule, as in
 * [GazeModelFitter]. The shift needs 2 targets; the affine form needs 4 (5 are shown).
 */
object CorrectionFitter {

    fun fit(samples: List<CorrectionSample>, lambdas: List<Double> = GazeModelFitter.DEFAULT_LAMBDAS): CorrectionResult {
        val targets = samples.map { it.targetIndex }.distinct()
        if (targets.size < 2) return CorrectionResult.Failure(FitFailure.TOO_FEW_TARGETS)
        val weights = samples.groupingBy { it.targetIndex }.eachCount().mapValues { (_, count) -> 1.0 / count }

        val shiftScores = Axis.entries.map { axis -> shiftScore(samples, weights, axis) }
        val affineAllowed = targets.size - 1 >= AFFINE_TERMS
        val choices = Axis.entries.mapIndexed { index, axis ->
            val shift = shiftScores[index]
            val candidates = mutableListOf(shift)
            if (affineAllowed) {
                lambdas.mapNotNullTo(candidates) { lambda -> affineScore(samples, weights, axis, lambda) }
            }
            choose(candidates)
        }
        val affine = choices.any { it.lambda != null }
        val xFit = fitAxis(samples, weights, Axis.X, choices[0]) ?: return CorrectionResult.Failure(FitFailure.NUMERICAL)
        val yFit = fitAxis(samples, weights, Axis.Y, choices[1]) ?: return CorrectionResult.Failure(FitFailure.NUMERICAL)
        val correction = OutputCorrection(
            ax = xFit[0], bx = 1.0 + xFit[1], cx = xFit[2],
            ay = yFit[0], by = yFit[1], cy = 1.0 + yFit[2],
        )
        val cvRms = sqrt(choices.sumOf { it.mse })
        return CorrectionResult.Success(correction, affine, cvRms)
    }

    private const val AFFINE_TERMS = 3

    /** A candidate: a shift ([lambda] null) or an affine correction with penalty [lambda]. */
    private class Score(val lambda: Double?, val mse: Double, val standardError: Double)

    private fun residual(sample: CorrectionSample, axis: Axis): Double =
        if (axis == Axis.X) (sample.target.x - sample.estimate.x).toDouble() else (sample.target.y - sample.estimate.y).toDouble()

    private fun row(sample: CorrectionSample, axis: Axis, weights: Map<Int, Double>) =
        RidgeRow(doubleArrayOf(sample.estimate.x.toDouble(), sample.estimate.y.toDouble()), residual(sample, axis), weights.getValue(sample.targetIndex))

    private fun shiftScore(samples: List<CorrectionSample>, weights: Map<Int, Double>, axis: Axis): Score {
        val errors = samples.map { it.targetIndex }.distinct().map { held ->
            val training = samples.filter { it.targetIndex != held }
            val shift = training.sumOf { weights.getValue(it.targetIndex) * residual(it, axis) } /
                training.sumOf { weights.getValue(it.targetIndex) }
            val tested = samples.filter { it.targetIndex == held }
            tested.sumOf { (residual(it, axis) - shift).let { e -> e * e } } / tested.size
        }
        return score(null, errors)
    }

    private fun affineScore(samples: List<CorrectionSample>, weights: Map<Int, Double>, axis: Axis, lambda: Double): Score? {
        val errors = samples.map { it.targetIndex }.distinct().map { held ->
            val training = samples.filter { it.targetIndex != held }.map { row(it, axis, weights) }
            val solution = Ridge.fit(training, lambda) ?: return null
            val tested = samples.filter { it.targetIndex == held }
            tested.sumOf { (solution.predict(row(it, axis, weights).terms) - residual(it, axis)).let { e -> e * e } } / tested.size
        }
        return score(lambda, errors)
    }

    private fun score(lambda: Double?, errors: List<Double>): Score {
        val mse = errors.average()
        val variance = errors.sumOf { (it - mse) * (it - mse) } / maxOf(1, errors.size - 1)
        return Score(lambda, mse, sqrt(variance / errors.size))
    }

    /** One-standard-error rule: a shift if it is close enough, otherwise the most regularised affine correction that is. */
    private fun choose(scores: List<Score>): Score {
        val best = scores.minBy { it.mse }
        val limit = best.mse + best.standardError
        val within = scores.filter { it.mse <= limit }
        return within.firstOrNull { it.lambda == null } ?: within.maxBy { it.lambda ?: 0.0 }
    }

    /** Residual = c₀ + c₁·x + c₂·y in window pixels, as [c₀, c₁, c₂]. */
    private fun fitAxis(samples: List<CorrectionSample>, weights: Map<Int, Double>, axis: Axis, choice: Score): DoubleArray? {
        val lambda = choice.lambda
        if (lambda == null) {
            val shift = samples.sumOf { weights.getValue(it.targetIndex) * residual(it, axis) } /
                samples.sumOf { weights.getValue(it.targetIndex) }
            return doubleArrayOf(shift, 0.0, 0.0)
        }
        val solution = Ridge.fit(samples.map { row(it, axis, weights) }, lambda) ?: return null
        val (c0, c1, c2) = solution.coefficients.toList()
        val slopeX = c1 / solution.scales[0]
        val slopeY = c2 / solution.scales[1]
        return doubleArrayOf(c0 - slopeX * solution.means[0] - slopeY * solution.means[1], slopeX, slopeY)
    }
}
