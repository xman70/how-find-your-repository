package eyeaccess.core.engine.gaze

import eyeaccess.core.model.Bounds
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import kotlin.math.abs

/**
 * Limits of drift correction (ADR-038).
 *
 * @property learningRate the fraction of each selection's error added to the offset.
 * @property maxOffsetCm the largest offset on each axis.
 * @property maxTargetSizeCm an axis learns only from targets no larger than this on that axis,
 *   whose centre is a fair guess of where the person looked.
 * @property maxErrorCm larger errors are ignored: the person probably looked elsewhere.
 */
data class DriftCorrectionConfig(
    val learningRate: Double = 0.2,
    val maxOffsetCm: Double = 1.5,
    val maxTargetSizeCm: Double = 4.0,
    val maxErrorCm: Double = 3.0,
) {
    init {
        require(learningRate > 0.0 && learningRate <= 1.0) { "learningRate must be in (0, 1]" }
        require(maxOffsetCm > 0.0 && maxOffsetCm.isFinite()) { "maxOffsetCm must be positive" }
        require(maxTargetSizeCm > 0.0 && maxTargetSizeCm.isFinite()) { "maxTargetSizeCm must be positive" }
        require(maxErrorCm > 0.0 && maxErrorCm.isFinite()) { "maxErrorCm must be positive" }
    }
}

/**
 * Corrects slow drift of the eye pointer from the person's own selections (ADR-038; Huang et al.,
 * 2016; Papoutsaki et al., 2016): after each dwell selection, the offset moves a fraction of the way
 * from the mean pointer position during the dwell towards the target's centre.
 *
 * It keeps only the offset, in memory. Not thread-safe: call it from one thread.
 */
class DriftCorrector(
    private val screen: ScreenGeometry,
    private val config: DriftCorrectionConfig = DriftCorrectionConfig(),
) {
    private val pxPerCm = screen.pixelsPerCm
    private var offsetXCm = 0.0
    private var offsetYCm = 0.0

    /** The current offset in pixels, added to every pointer position. */
    val offset: ScreenPoint get() = ScreenPoint((offsetXCm * pxPerCm).toFloat(), (offsetYCm * pxPerCm).toFloat())

    /** [point] moved by the offset and kept on the screen. */
    fun apply(point: ScreenPoint): ScreenPoint = ScreenPoint(
        (point.x + offsetXCm * pxPerCm).toFloat().coerceIn(0f, (screen.widthPx - 1).toFloat()),
        (point.y + offsetYCm * pxPerCm).toFloat().coerceIn(0f, (screen.heightPx - 1).toFloat()),
    )

    /**
     * Learns from one selection: [pointerMean] is the mean corrected pointer position during the
     * dwell, [target] the selected target's bounds. Returns true when the offset changed.
     */
    fun onSelection(pointerMean: ScreenPoint, target: Bounds): Boolean {
        val errorXCm = ((target.left + target.right) / 2.0 - pointerMean.x) / pxPerCm
        val errorYCm = ((target.top + target.bottom) / 2.0 - pointerMean.y) / pxPerCm
        val learnX = target.width / pxPerCm <= config.maxTargetSizeCm && abs(errorXCm) <= config.maxErrorCm
        val learnY = target.height / pxPerCm <= config.maxTargetSizeCm && abs(errorYCm) <= config.maxErrorCm
        if (!learnX && !learnY) return false
        if (learnX) offsetXCm = (offsetXCm + config.learningRate * errorXCm).coerceIn(-config.maxOffsetCm, config.maxOffsetCm)
        if (learnY) offsetYCm = (offsetYCm + config.learningRate * errorYCm).coerceIn(-config.maxOffsetCm, config.maxOffsetCm)
        return true
    }

    /** Forgets the offset. */
    fun reset() {
        offsetXCm = 0.0
        offsetYCm = 0.0
    }
}
