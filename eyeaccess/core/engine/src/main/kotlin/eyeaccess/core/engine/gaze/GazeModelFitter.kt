package eyeaccess.core.engine.gaze

import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.GazeFeatures
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.ScreenPoint
import kotlin.math.sqrt

/** The features of one camera frame recorded while the person looked at calibration target [targetIndex]. */
data class CalibrationSample(val targetIndex: Int, val target: ScreenPoint, val features: GazeFeatures)

/** A screen axis. */
enum class Axis { X, Y }

/** Leave-one-target-out score of one candidate model for one axis. */
data class CandidateScore(
    val iris: IrisPoint,
    val axis: Axis,
    val terms: ModelTerms,
    val lambda: Double,
    val cvRmsPx: Double,
    val cvStandardErrorMse: Double,
)

/** Why a calibration could not be fitted. */
enum class FitFailure {
    /** Fewer distinct targets than the smallest model needs for cross-validation (TP-UNIT-02). */
    TOO_FEW_TARGETS,

    /** The eye features did not change between targets: the eyes were not measured. */
    NO_FEATURE_VARIATION,

    /** The equations could not be solved. */
    NUMERICAL,
}

sealed interface FitResult {
    data class Success(val model: GazeModel, val scores: List<CandidateScore>) : FitResult
    data class Failure(val reason: FitFailure) : FitResult
}

/** Builds the non-constant terms of a model (ARCHITECTURE §8). */
object ModelTermBuilder {

    /** The terms of [terms] for [features], or null when they need a head pose the frame lacks. */
    fun build(terms: ModelTerms, features: GazeFeatures, iris: IrisPoint): DoubleArray? {
        val u = features.u(iris)
        val v = features.v(iris)
        val eye = when (terms) {
            ModelTerms.LINEAR, ModelTerms.LINEAR_HEAD -> doubleArrayOf(u, v)
            ModelTerms.QUADRATIC, ModelTerms.QUADRATIC_HEAD -> doubleArrayOf(u, v, u * u, v * v, u * v)
        }
        if (!terms.usesHead) return eye
        if (!features.hasHeadPose) return null
        return eye + doubleArrayOf(features.headYaw, features.headPitch, features.faceX, features.faceY)
    }
}

/** Evaluates a fitted [GazeModel]. */
object GazeModelEvaluator {

    /** The window point for [features], or null when the model needs a head pose the frame lacks. */
    fun predict(model: GazeModel, features: GazeFeatures): ScreenPoint? {
        val x = predictAxis(model.x, features, model.iris) ?: return null
        val y = predictAxis(model.y, features, model.iris) ?: return null
        if (!x.isFinite() || !y.isFinite()) return null
        return model.correction.apply(ScreenPoint(x.toFloat(), y.toFloat()))
    }

    private fun predictAxis(axis: AxisModel, features: GazeFeatures, iris: IrisPoint): Double? {
        val terms = ModelTermBuilder.build(axis.terms, features, iris) ?: return null
        val solution = RidgeSolution(axis.means.toDoubleArray(), axis.scales.toDoubleArray(), axis.coefficients.toDoubleArray())
        return solution.predict(terms)
    }
}

/**
 * Fits a [GazeModel] to calibration samples (ARCHITECTURE §8).
 *
 * For each iris point, each axis and each eligible set of terms, the ridge penalty λ is chosen by
 * leave-one-target-out cross-validation: the model is fitted without one target's samples and
 * tested on them, for every target in turn. Each target carries the same total weight, however
 * many frames it has.
 *
 * - A set of terms is eligible when every cross-validation fold still has at least as many targets
 *   as the model has coefficients (targets − 1 ≥ coefficients), and, for the head terms, every
 *   sample has a head pose. With 9 targets this allows 8 coefficients: linear, quadratic and
 *   linear with head terms, but not quadratic with head terms.
 * - Among the candidates of one axis, the simplest one whose cross-validated error is within one
 *   standard error of the best is chosen, and among equally simple ones the most regularised: the
 *   "one-standard-error rule" (Hastie, Tibshirani and Friedman, 2009, §7.10). Nine targets give a
 *   noisy error estimate, and this rule guards against choosing a model only because it was lucky.
 * - The iris point whose two axes together have the lower cross-validated error is used.
 */
object GazeModelFitter {

    /** λ values tried, on terms standardised to unit variance with a total weight equal to the number of targets. */
    val DEFAULT_LAMBDAS: List<Double> = listOf(1e-4, 3e-4, 1e-3, 3e-3, 1e-2, 3e-2, 0.1, 0.3, 1.0, 3.0, 10.0, 30.0, 100.0)

    /** u and v varying less than this (in eye widths) over all samples means the eyes were not measured. */
    private const val MIN_FEATURE_SPREAD = 1e-6

    fun fit(
        samples: List<CalibrationSample>,
        allowedTerms: Set<ModelTerms> = ModelTerms.entries.toSet(),
        lambdas: List<Double> = DEFAULT_LAMBDAS,
        irisPoints: List<IrisPoint> = IrisPoint.entries,
    ): FitResult {
        require(lambdas.isNotEmpty() && lambdas.all { it > 0.0 && it.isFinite() }) { "λ values must be positive and finite" }
        val targets = samples.map { it.targetIndex }.distinct()
        val eligible = allowedTerms
            .filter { terms -> targets.size - 1 >= terms.termCount }
            .filter { terms -> !terms.usesHead || samples.all { it.features.hasHeadPose } }
            .sortedBy { it.termCount }
        if (eligible.isEmpty()) return FitResult.Failure(FitFailure.TOO_FEW_TARGETS)

        val weights = weightsPerTarget(samples)
        val scores = mutableListOf<CandidateScore>()
        var best: Triple<IrisPoint, CandidateScore, CandidateScore>? = null
        var bestTotal = Double.POSITIVE_INFINITY
        var anyVariation = false
        for (iris in irisPoints) {
            if (!variesEnough(samples, iris)) continue
            anyVariation = true
            val chosen = Axis.entries.map { axis ->
                val axisScores = eligible.flatMap { terms ->
                    lambdas.mapNotNull { lambda -> crossValidate(samples, weights, iris, axis, terms, lambda) }
                }
                scores += axisScores
                choose(axisScores) ?: return FitResult.Failure(FitFailure.NUMERICAL)
            }
            val total = chosen.sumOf { it.cvRmsPx * it.cvRmsPx }
            if (total < bestTotal) {
                bestTotal = total
                best = Triple(iris, chosen[0], chosen[1])
            }
        }
        if (!anyVariation) return FitResult.Failure(FitFailure.NO_FEATURE_VARIATION)
        val (iris, xScore, yScore) = best ?: return FitResult.Failure(FitFailure.NUMERICAL)
        val xModel = fitAxis(samples, weights, iris, Axis.X, xScore) ?: return FitResult.Failure(FitFailure.NUMERICAL)
        val yModel = fitAxis(samples, weights, iris, Axis.Y, yScore) ?: return FitResult.Failure(FitFailure.NUMERICAL)
        return FitResult.Success(GazeModel(iris, xModel, yModel), scores)
    }

    /** Each target's samples share a total weight of 1. */
    private fun weightsPerTarget(samples: List<CalibrationSample>): Map<Int, Double> =
        samples.groupingBy { it.targetIndex }.eachCount().mapValues { (_, count) -> 1.0 / count }

    private fun variesEnough(samples: List<CalibrationSample>, iris: IrisPoint): Boolean {
        fun spread(values: List<Double>) = (values.maxOrNull() ?: 0.0) - (values.minOrNull() ?: 0.0)
        return spread(samples.map { it.features.u(iris) }) > MIN_FEATURE_SPREAD ||
            spread(samples.map { it.features.v(iris) }) > MIN_FEATURE_SPREAD
    }

    private fun rows(
        samples: List<CalibrationSample>,
        weights: Map<Int, Double>,
        iris: IrisPoint,
        axis: Axis,
        terms: ModelTerms,
    ): List<Pair<Int, RidgeRow>> = samples.map { sample ->
        val values = requireNotNull(ModelTermBuilder.build(terms, sample.features, iris)) { "Ineligible terms" }
        val value = if (axis == Axis.X) sample.target.x.toDouble() else sample.target.y.toDouble()
        sample.targetIndex to RidgeRow(values, value, weights.getValue(sample.targetIndex))
    }

    private fun crossValidate(
        samples: List<CalibrationSample>,
        weights: Map<Int, Double>,
        iris: IrisPoint,
        axis: Axis,
        terms: ModelTerms,
        lambda: Double,
    ): CandidateScore? {
        val all = rows(samples, weights, iris, axis, terms)
        val targets = all.map { it.first }.distinct()
        val errors = targets.map { held ->
            val training = all.filter { it.first != held }.map { it.second }
            val solution = Ridge.fit(training, lambda) ?: return null
            val tested = all.filter { it.first == held }.map { it.second }
            tested.sumOf { row -> (solution.predict(row.terms) - row.value).let { it * it } } / tested.size
        }
        val mse = errors.average()
        val variance = errors.sumOf { (it - mse) * (it - mse) } / maxOf(1, errors.size - 1)
        return CandidateScore(iris, axis, terms, lambda, sqrt(mse), sqrt(variance / errors.size))
    }

    /** The one-standard-error rule: the simplest, then most regularised, candidate within one standard error of the best. */
    internal fun choose(scores: List<CandidateScore>): CandidateScore? {
        val best = scores.minByOrNull { it.cvRmsPx } ?: return null
        val limit = best.cvRmsPx * best.cvRmsPx + best.cvStandardErrorMse
        return scores
            .filter { it.cvRmsPx * it.cvRmsPx <= limit }
            .sortedWith(compareBy<CandidateScore> { it.terms.termCount }.thenByDescending { it.lambda })
            .first()
    }

    private fun fitAxis(
        samples: List<CalibrationSample>,
        weights: Map<Int, Double>,
        iris: IrisPoint,
        axis: Axis,
        score: CandidateScore,
    ): AxisModel? {
        val solution = Ridge.fit(rows(samples, weights, iris, axis, score.terms).map { it.second }, score.lambda) ?: return null
        return AxisModel(
            terms = score.terms,
            lambda = score.lambda,
            means = solution.means.toList(),
            scales = solution.scales.toList(),
            coefficients = solution.coefficients.toList(),
            crossValidationRmsPx = score.cvRmsPx,
        )
    }
}
