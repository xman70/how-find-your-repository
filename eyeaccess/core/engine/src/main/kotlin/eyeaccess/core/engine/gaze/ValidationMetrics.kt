package eyeaccess.core.engine.gaze

import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.ValidationSummary
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * One frame recorded during a validation target.
 *
 * @property raw the model's estimate, or null without one (face lost, eyes closed).
 * @property filtered the pointer the user sees: the estimate after the 1€ filter, or null.
 * @property viewingDistanceCm the estimated distance, or NaN when unknown.
 */
data class ValidationSample(
    val timestampNanos: Long,
    val raw: ScreenPoint?,
    val filtered: ScreenPoint?,
    val viewingDistanceCm: Double,
)

/** Everything recorded while validation target [targetIndex] was shown, after the settling period. */
data class ValidationRecording(val targetIndex: Int, val target: ScreenPoint, val samples: List<ValidationSample>)

/**
 * The result for one validation target.
 *
 * @property offsetCm distance between the mean pointer during the stable period and the target;
 *   null when there were fewer than two samples to use.
 * @property region the 3 × 3 screen region of the target, row by row from the top left.
 */
data class TargetValidation(
    val targetIndex: Int,
    val target: ScreenPoint,
    val offsetCm: Double?,
    val precisionRmsCm: Double?,
    val rawPrecisionRmsCm: Double?,
    val stableSamples: Int,
    val totalSamples: Int,
    val missingSamples: Int,
    val region: Int,
)

/**
 * Validation metrics (TEST_PLAN §4.1, following Holmqvist, Nyström and Mulvey, 2012).
 *
 * For each target, the stable period is the longest I-DT fixation of the filtered pointer
 * ([FixationDetector]); when there is none, every sample with a pointer is used.
 * - **Accuracy:** the distance between the mean pointer over the stable period and the target,
 *   in cm (from the display density) and in degrees (atan of that distance over the median
 *   estimated viewing distance). Reported as median and mean over targets.
 * - **Precision:** RMS of the distances between successive samples in the stable period
 *   (RMS-S2S), median over targets; for the filtered pointer and for the raw estimate.
 * - **Data loss:** the share of all recorded samples without a pointer.
 * - **Recommended pitch:** 2 × (median offset + 2 × precision), at least [Settings.minimumPitchCm]
 *   (ADR-008), from the filtered pointer's precision because that is the pointer that selects.
 */
object ValidationMetrics {

    /**
     * Initial values, to be tuned with the pilot data.
     *
     * @property fixationDispersionCm I-DT dispersion threshold. Webcam gaze is far noisier than
     *   the 1° or so used with research trackers, so the threshold is wide.
     * @property hardlyFollowsShare from which share of a resting pointer's distance the pointer
     *   counts as hardly moved by the eyes ([hardlyFollowsTheEyes]).
     */
    data class Settings(
        val fixationDispersionCm: Double = 2.0,
        val fixationMinDurationNanos: Long = 200_000_000L,
        val minimumPitchCm: Double = 1.2,
        val hardlyFollowsShare: Double = 0.5,
    )

    fun evaluateTarget(recording: ValidationRecording, screen: ScreenGeometry, settings: Settings = Settings()): TargetValidation {
        val samples = recording.samples
        val missing = samples.count { it.filtered == null }
        val detector = FixationDetector(settings.fixationDispersionCm * screen.pixelsPerCm, settings.fixationMinDurationNanos)
        val fixation = detector.detect(samples.map { TimedPoint(it.timestampNanos, it.filtered) })
            .maxWithOrNull(compareBy<Fixation> { it.durationNanos }.thenBy { it.sampleCount })
        val stable: List<ValidationSample> = if (fixation != null) {
            samples.subList(fixation.startIndex, fixation.endIndex + 1)
        } else {
            samples.filter { it.filtered != null }
        }
        val region = regionOf(recording.target, screen)
        if (stable.size < 2) {
            return TargetValidation(recording.targetIndex, recording.target, null, null, null, stable.size, samples.size, missing, region)
        }
        val points = stable.map { it.filtered!! }
        val mean = ScreenPoint(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat())
        return TargetValidation(
            targetIndex = recording.targetIndex,
            target = recording.target,
            offsetCm = screen.distanceCm(mean, recording.target),
            precisionRmsCm = rmsSampleToSample(points, screen),
            rawPrecisionRmsCm = rmsSampleToSample(stable.mapNotNull { it.raw }, screen),
            stableSamples = stable.size,
            totalSamples = samples.size,
            missingSamples = missing,
            region = region,
        )
    }

    /** The summary, or null when no target had enough samples to measure. */
    fun summarise(
        recordings: List<ValidationRecording>,
        screen: ScreenGeometry,
        settings: Settings = Settings(),
    ): ValidationSummary? {
        if (recordings.isEmpty()) return null
        val results = recordings.map { evaluateTarget(it, screen, settings) }
        val valid = results.filter { it.offsetCm != null }
        val total = results.sumOf { it.totalSamples }
        if (valid.isEmpty() || total == 0) return null
        val offsets = valid.map { it.offsetCm!! }
        val distance = median(recordings.flatMap { r -> r.samples.map { it.viewingDistanceCm } }.filter { it.isFinite() && it > 0.0 })
        fun degrees(cm: Double): Double? = distance?.let { Math.toDegrees(atan(cm / it)) }
        val precision = median(valid.mapNotNull { it.precisionRmsCm }) ?: 0.0
        val rawPrecision = median(valid.mapNotNull { it.rawPrecisionRmsCm }) ?: 0.0
        val medianOffset = median(offsets)!!
        val regions = (0 until 9).map { region ->
            valid.filter { it.region == region }.map { it.offsetCm!! }.takeIf { it.isNotEmpty() }?.average()
        }
        return ValidationSummary(
            targetCount = results.size,
            validTargetCount = valid.size,
            medianOffsetCm = medianOffset,
            meanOffsetCm = offsets.average(),
            medianOffsetDegrees = distance?.let { median(offsets.map { cm -> degrees(cm)!! }) },
            meanOffsetDegrees = distance?.let { offsets.map { cm -> degrees(cm)!! }.average() },
            precisionRmsCm = precision,
            rawPrecisionRmsCm = rawPrecision,
            precisionRmsDegrees = degrees(precision),
            dataLoss = results.sumOf { it.missingSamples }.toDouble() / total,
            viewingDistanceCm = distance,
            regionOffsetsCm = regions,
            recommendedPitchCm = recommendedPitchCm(medianOffset, precision, settings.minimumPitchCm),
        )
    }

    /** The sizing rule of ADR-008. */
    fun recommendedPitchCm(medianOffsetCm: Double, precisionRmsCm: Double, minimumCm: Double = 1.2): Double =
        maxOf(minimumCm, 2.0 * (medianOffsetCm + 2.0 * precisionRmsCm))

    /**
     * True when the eyes hardly moved the pointer, so that the calibration is of no use: its typical
     * distance from the targets is at least half that of a pointer which always rests in the middle
     * of the screen. A still picture of a face, or eyes that the camera does not see well, give such
     * a result. False says only that the eyes move the pointer. How large targets must be is what
     * [recommendedPitchCm] says.
     */
    fun hardlyFollowsTheEyes(
        summary: ValidationSummary,
        screen: ScreenGeometry,
        targets: List<TargetPoint> = TargetLayouts.VALIDATION,
        settings: Settings = Settings(),
    ): Boolean {
        val middle = screen.pointAt(0.5, 0.5)
        val resting = median(targets.map { screen.distanceCm(middle, it.on(screen)) }) ?: return false
        return summary.medianOffsetCm >= settings.hardlyFollowsShare * resting
    }

    /** RMS of the distances between successive points, in cm; null with fewer than two points. */
    fun rmsSampleToSample(points: List<ScreenPoint>, screen: ScreenGeometry): Double? {
        if (points.size < 2) return null
        val squares = (1 until points.size).map { i -> screen.distanceCm(points[i - 1], points[i]).let { it * it } }
        return sqrt(squares.average())
    }

    /** The 3 × 3 region of [point], row by row from the top left. */
    fun regionOf(point: ScreenPoint, screen: ScreenGeometry): Int {
        val column = floor(3.0 * point.x / screen.widthPx).toInt().coerceIn(0, 2)
        val row = floor(3.0 * point.y / screen.heightPx).toInt().coerceIn(0, 2)
        return row * 3 + column
    }

    /** The median, or null for no values. */
    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2.0
    }
}
