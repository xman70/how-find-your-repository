package eyeaccess.core.engine.gaze

import eyeaccess.core.model.GazeFeatures
import kotlin.math.abs

/**
 * Robust clean-up of calibration samples before fitting.
 *
 * Within each target, a sample is dropped when its eye feature lies more than [threshold] scaled
 * median absolute deviations from that target's median (MAD × 1.4826, which estimates the standard
 * deviation for normal data; Leys et al., 2013, recommend 2.5 as a default threshold). Medians are
 * used instead of means so that a few glances away cannot shift the reference. Targets whose
 * spread is zero keep all their samples.
 */
object SampleTrimming {

    const val DEFAULT_THRESHOLD = 2.5
    private const val MAD_TO_SD = 1.4826

    fun trim(samples: List<CalibrationSample>, threshold: Double = DEFAULT_THRESHOLD): List<CalibrationSample> {
        require(threshold > 0.0) { "The threshold must be positive" }
        val selectors: List<(GazeFeatures) -> Double> = listOf(
            { it.centreU }, { it.centreV }, { it.ringU }, { it.ringV },
        )
        val keep = samples.groupBy { it.targetIndex }.values.flatMap { group ->
            val limits = selectors.map { select ->
                val values = group.map { select(it.features) }
                val median = ValidationMetrics.median(values)!!
                val mad = ValidationMetrics.median(values.map { abs(it - median) })!! * MAD_TO_SD
                Triple(select, median, mad)
            }
            group.filter { sample ->
                limits.all { (select, median, mad) -> mad == 0.0 || abs(select(sample.features) - median) <= threshold * mad }
            }
        }.toSet()
        return samples.filter { it in keep }
    }

    /** The user's typical eye openness: the median over the calibration samples, or null if none. */
    fun opennessBaseline(features: List<GazeFeatures>): Double? =
        ValidationMetrics.median(features.map { it.openness }.filter { it.isFinite() && it > 0.0 })
}
