package eyeaccess.core.model

import kotlin.math.hypot

/** Centimetres per inch. */
const val CM_PER_INCH: Double = 2.54

/** The display's rotation from its natural orientation, as Android's `Surface.ROTATION_*` values. */
enum class DisplayRotation(val degrees: Int) {
    ROTATION_0(0),
    ROTATION_90(90),
    ROTATION_180(180),
    ROTATION_270(270),
    ;

    /** True for 90° and 270°, where a phone is usually in landscape. */
    val isQuarterTurn: Boolean get() = this == ROTATION_90 || this == ROTATION_270

    companion object {
        /** The rotation for a `Surface.ROTATION_*` value (0 to 3); other values wrap around. */
        fun fromSurfaceRotation(value: Int): DisplayRotation = entries[Math.floorMod(value, 4)]
    }
}

/**
 * The window that gaze points refer to (window coordinates, in pixels) and its physical pixel
 * density, which converts pixels to centimetres.
 *
 * @property pixelsPerInch physical pixels per inch of the display. Android reports one value per
 *   axis (`DisplayMetrics.xdpi` and `ydpi`); the app passes their mean, because on phones they
 *   are nearly equal and their axes are not documented to follow the display's rotation.
 */
data class ScreenGeometry(
    val widthPx: Int,
    val heightPx: Int,
    val pixelsPerInch: Double,
    val rotation: DisplayRotation,
) {
    init {
        require(widthPx > 0 && heightPx > 0) { "The window size must be positive" }
        require(pixelsPerInch > 0.0 && pixelsPerInch.isFinite()) { "pixelsPerInch must be positive and finite" }
    }

    val pixelsPerCm: Double get() = pixelsPerInch / CM_PER_INCH
    val widthCm: Double get() = widthPx / pixelsPerCm
    val heightCm: Double get() = heightPx / pixelsPerCm

    /** Physical distance between two window points, in centimetres. */
    fun distanceCm(a: ScreenPoint, b: ScreenPoint): Double =
        hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()) / pixelsPerCm

    /** The window point at fractions [fx] and [fy] of the width and height. */
    fun pointAt(fx: Double, fy: Double): ScreenPoint = ScreenPoint((fx * widthPx).toFloat(), (fy * heightPx).toFloat())

    /**
     * True when a profile made in [other] can be used in this window: the same rotation and a
     * window size within [SIZE_TOLERANCE] in each dimension. Gaze points are window pixels, so a
     * different window (split screen, another orientation) needs its own calibration.
     */
    fun isCompatibleWith(other: ScreenGeometry): Boolean =
        rotation == other.rotation &&
            withinTolerance(widthPx, other.widthPx) &&
            withinTolerance(heightPx, other.heightPx)

    private fun withinTolerance(a: Int, b: Int): Boolean = kotlin.math.abs(a - b) <= SIZE_TOLERANCE * maxOf(a, b)

    companion object {
        /** Largest relative difference in window width or height for which a profile still applies. */
        const val SIZE_TOLERANCE: Double = 0.01
    }
}

/**
 * Which point stands for the iris (ARCHITECTURE §18). MediaPipe's Face Landmarker gives five iris
 * points per eye: a centre (468 and 473) and four edge points (469–472 and 474–477), according to
 * the index mapping in its v1.3.0 source. Which one gives the better gaze estimate cannot be
 * known from the source, so calibration chooses per user by cross-validation.
 */
enum class IrisPoint {
    /** MediaPipe's iris centre point. */
    CENTRE,

    /** The mean of the four iris edge points. */
    RING_MEAN,
}

/**
 * The terms of a regression model for one screen axis (ARCHITECTURE §8). u and v are the iris
 * position in the eye ([GazeFeatures]); the head terms are yaw, pitch and the face's position in
 * the image.
 *
 * @property termCount number of coefficients, the constant included.
 */
enum class ModelTerms(val termCount: Int, val usesHead: Boolean) {
    /** 1, u, v. */
    LINEAR(3, usesHead = false),

    /** 1, u, v, u², v², uv. */
    QUADRATIC(6, usesHead = false),

    /** 1, u, v, yaw, pitch, face x, face y. */
    LINEAR_HEAD(7, usesHead = true),

    /** 1, u, v, u², v², uv, yaw, pitch, face x, face y. */
    QUADRATIC_HEAD(10, usesHead = true),
}

/**
 * A ridge regression for one screen axis, fitted on standardised terms.
 *
 * @property means mean of each term except the constant, over the calibration samples.
 * @property scales standard deviation of each term except the constant (1 where it was 0).
 * @property coefficients the constant first, then one coefficient per standardised term.
 * @property lambda the ridge penalty chosen by cross-validation.
 * @property crossValidationRmsPx root-mean-square leave-one-target-out error of this axis, in pixels.
 */
data class AxisModel(
    val terms: ModelTerms,
    val lambda: Double,
    val means: List<Double>,
    val scales: List<Double>,
    val coefficients: List<Double>,
    val crossValidationRmsPx: Double,
) {
    init {
        require(means.size == terms.termCount - 1 && scales.size == terms.termCount - 1) {
            "Expected ${terms.termCount - 1} means and scales"
        }
        require(coefficients.size == terms.termCount) { "Expected ${terms.termCount} coefficients" }
        require(lambda >= 0.0 && lambda.isFinite()) { "lambda must be finite and not negative" }
        require(scales.all { it > 0.0 && it.isFinite() }) { "Scales must be positive and finite" }
        require(means.all { it.isFinite() } && coefficients.all { it.isFinite() }) { "Parameters must be finite" }
    }
}

/**
 * An affine correction applied to the model's output: x' = [ax] + [bx]·x + [cx]·y and
 * y' = [ay] + [by]·x + [cy]·y, in window pixels. Quick recalibration fits it, shrunk towards
 * [IDENTITY], so that the stored model acts as the prior (ARCHITECTURE §8).
 */
data class OutputCorrection(
    val ax: Double,
    val bx: Double,
    val cx: Double,
    val ay: Double,
    val by: Double,
    val cy: Double,
) {
    init {
        require(listOf(ax, bx, cx, ay, by, cy).all { it.isFinite() }) { "The correction must be finite" }
    }

    fun apply(point: ScreenPoint): ScreenPoint {
        val x = point.x.toDouble()
        val y = point.y.toDouble()
        return ScreenPoint((ax + bx * x + cx * y).toFloat(), (ay + by * x + cy * y).toFloat())
    }

    companion object {
        val IDENTITY = OutputCorrection(0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
    }
}

/** The fitted mapping from [GazeFeatures] to a window point. Parameters only. */
data class GazeModel(
    val iris: IrisPoint,
    val x: AxisModel,
    val y: AxisModel,
    val correction: OutputCorrection = OutputCorrection.IDENTITY,
)

/**
 * The validation result shown to the user and kept with the profile (TEST_PLAN §4.1). Offsets are
 * distances between the mean estimate during each validation target's stable period and the
 * target; precision is the sample-to-sample RMS during that period (Holmqvist et al., 2012).
 *
 * @property medianOffsetDegrees null when the viewing distance was not known.
 * @property precisionRmsCm median over targets of the RMS-S2S of the filtered pointer, the one
 *   the user steers; [rawPrecisionRmsCm] is the same for the unfiltered estimate.
 * @property dataLoss share of samples during the validation targets without an estimate.
 * @property regionOffsetsCm mean offset per screen region, 3 × 3, row by row from the top left;
 *   null for a region without a validation target.
 * @property recommendedPitchCm the sizing rule of ADR-008: 2 × (median offset + 2 × precision),
 *   at least 1.2 cm.
 */
data class ValidationSummary(
    val targetCount: Int,
    val validTargetCount: Int,
    val medianOffsetCm: Double,
    val meanOffsetCm: Double,
    val medianOffsetDegrees: Double?,
    val meanOffsetDegrees: Double?,
    val precisionRmsCm: Double,
    val rawPrecisionRmsCm: Double,
    val precisionRmsDegrees: Double?,
    val dataLoss: Double,
    val viewingDistanceCm: Double?,
    val regionOffsetsCm: List<Double?>,
    val recommendedPitchCm: Double,
) {
    init {
        require(targetCount > 0 && validTargetCount in 1..targetCount) { "Invalid target counts" }
        require(dataLoss in 0.0..1.0) { "dataLoss must be within 0..1" }
        require(regionOffsetsCm.size == 9) { "Expected 9 regions" }
    }
}

/**
 * One calibration profile (ARCHITECTURE §8): parameters only, never images, landmarks or samples.
 *
 * @property screen the window the profile was made in; it applies only to a compatible window.
 * @property opennessBaseline median eye openness during calibration; the blink gate compares
 *   each frame with it.
 * @property quickRecalibrated true when the last change was a 5-point quick recalibration.
 */
data class CalibrationProfile(
    val screen: ScreenGeometry,
    val model: GazeModel,
    val opennessBaseline: Double,
    val validation: ValidationSummary,
    val createdAtEpochMillis: Long,
    val appVersion: String,
    val quickRecalibrated: Boolean = false,
) {
    init {
        require(opennessBaseline > 0.0 && opennessBaseline.isFinite()) { "The openness baseline must be positive" }
    }
}
