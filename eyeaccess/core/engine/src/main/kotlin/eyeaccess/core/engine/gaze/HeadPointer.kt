package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.filter.OneEuroFilter2D
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import kotlin.math.sqrt

/**
 * Settings of head control (ADR-037).
 *
 * @property centre the neutral pose: the head angles that point at the middle of the screen.
 * @property rangeDegrees the head turn, in degrees, that moves the pointer from the middle of the
 *   screen to its edge, on both axes.
 */
data class HeadPointerSettings(
    val centre: HeadCentre,
    val rangeDegrees: Double,
    val filter: PointerFilterSettings = PointerFilterSettings(),
) {
    init {
        require(rangeDegrees.isFinite() && rangeDegrees >= 1.0 && rangeDegrees <= 90.0) {
            "rangeDegrees must be between 1 and 90"
        }
    }
}

/**
 * The head-control pointer (ADR-037): maps the head's yaw and pitch, measured from a neutral pose,
 * to the screen, then smooths the point with the same One Euro filter as the eye pointer.
 *
 * The camera frame is upright and not mirrored, so a face turning towards the image's right (a
 * positive yaw) turns to the person's left, and the pointer moves left; a face turning up (a
 * positive pitch) moves it up. Samples carry [InputKind.HEAD_POINTER]: this is never eye tracking.
 */
class HeadPointer(private val settings: HeadPointerSettings, private val screen: ScreenGeometry) {

    private val filter = OneEuroFilter2D(settings.filter.minCutoffHz, settings.filter.beta, settings.filter.derivativeCutoffHz)
    private val pxPerCm = screen.pixelsPerCm.toFloat()
    private val rangeRadians = Math.toRadians(settings.rangeDegrees)

    fun reset() = filter.reset()

    fun onFrame(frame: GazeFrame): PointerStep {
        val features = frame.features
        if (frame.state != TrackingState.TRACKING || features == null) {
            reset()
            val state = if (frame.state == TrackingState.TRACKING) TrackingState.FACE_LOST else frame.state
            return PointerStep(null, null, sample(frame.timestampNanos, null, state))
        }
        if (!features.hasHeadPose) {
            // No head pose in this frame: the pointer freezes, as it does during a blink.
            return PointerStep(null, null, sample(frame.timestampNanos, null, TrackingState.TRACKING))
        }
        val raw = map(features.headYaw, features.headPitch)
        val inCm = ScreenPoint(raw.x / pxPerCm, raw.y / pxPerCm)
        val filteredCm = filter.filter(inCm, frame.timestampNanos)
        val filtered = clamp(ScreenPoint(filteredCm.x * pxPerCm, filteredCm.y * pxPerCm))
        return PointerStep(raw, filtered, sample(frame.timestampNanos, filtered, TrackingState.TRACKING))
    }

    /** The screen point for a head pose, before filtering, clamped to the screen. */
    fun map(yawRadians: Double, pitchRadians: Double): ScreenPoint {
        val fx = 0.5 - 0.5 * (yawRadians - settings.centre.yawRadians) / rangeRadians
        val fy = 0.5 - 0.5 * (pitchRadians - settings.centre.pitchRadians) / rangeRadians
        return clamp(ScreenPoint((fx * screen.widthPx).toFloat(), (fy * screen.heightPx).toFloat()))
    }

    private fun clamp(point: ScreenPoint) = ScreenPoint(
        point.x.coerceIn(0f, (screen.widthPx - 1).toFloat()),
        point.y.coerceIn(0f, (screen.heightPx - 1).toFloat()),
    )

    private fun sample(timestampNanos: Long, point: ScreenPoint?, state: TrackingState) = GazeSample(
        timestampNanos = timestampNanos,
        point = point,
        confidence = if (point != null) 1f else 0f,
        state = state,
        inputKind = InputKind.HEAD_POINTER,
    )
}

/**
 * Captures the neutral pose of head control (ADR-037): the median of [durationNanos] of head
 * angles, accepted only when they spread by no more than [maxSpreadRadians] (one standard
 * deviation on each axis). A lost face starts the capture again.
 */
class HeadCentreCapture(
    private val durationNanos: Long = 2_000_000_000L,
    private val maxSpreadRadians: Double = Math.toRadians(2.0),
    private val minFrames: Int = 8,
) {
    init {
        require(durationNanos > 0L) { "durationNanos must be positive" }
        require(maxSpreadRadians > 0.0 && maxSpreadRadians.isFinite()) { "maxSpreadRadians must be positive" }
        require(minFrames >= 2) { "minFrames must be at least 2" }
    }

    sealed interface Progress {
        /** Still collecting; [fraction] of the time has passed. */
        data class Collecting(val fraction: Float) : Progress

        /** The head moved too much; the capture starts again with the next frame. */
        data object KeepStill : Progress

        data class Done(val centre: HeadCentre) : Progress
    }

    private val yaws = ArrayList<Double>()
    private val pitches = ArrayList<Double>()
    private var startNanos: Long? = null

    fun reset() {
        yaws.clear()
        pitches.clear()
        startNanos = null
    }

    fun onFrame(frame: GazeFrame): Progress {
        val features = frame.features
        if (frame.state != TrackingState.TRACKING || features == null || !features.hasHeadPose) {
            reset()
            return Progress.Collecting(0f)
        }
        val start = startNanos
        if (start == null || frame.timestampNanos < start) {
            reset()
            startNanos = frame.timestampNanos
        }
        yaws += features.headYaw
        pitches += features.headPitch
        val elapsed = frame.timestampNanos - (startNanos ?: frame.timestampNanos)
        if (elapsed < durationNanos || yaws.size < minFrames) {
            return Progress.Collecting((elapsed.toDouble() / durationNanos).coerceIn(0.0, 1.0).toFloat())
        }
        val spread = maxOf(standardDeviation(yaws), standardDeviation(pitches))
        val result = if (spread > maxSpreadRadians) {
            Progress.KeepStill
        } else {
            Progress.Done(HeadCentre(median(yaws), median(pitches)))
        }
        reset()
        return result
    }

    private companion object {
        fun median(values: List<Double>): Double {
            val sorted = values.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2.0
        }

        fun standardDeviation(values: List<Double>): Double {
            val mean = values.average()
            return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
        }
    }
}
