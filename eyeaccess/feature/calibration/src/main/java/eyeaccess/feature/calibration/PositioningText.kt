package eyeaccess.feature.calibration

import androidx.annotation.StringRes
import eyeaccess.core.engine.tracking.DistanceAdvice
import eyeaccess.core.engine.tracking.FaceMeshTopology
import eyeaccess.core.engine.tracking.LightAdvice
import eyeaccess.core.engine.tracking.PlacementAdvice
import eyeaccess.core.engine.tracking.PositioningReport
import eyeaccess.core.engine.tracking.RollAdvice
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.TrackingProblem
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.TrackingStatus
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.hypot

/** One line of the positioning guide: what to do, and whether that check already passes. */
internal data class AdviceLine(@param:StringRes val text: Int, val ok: Boolean)

/**
 * The positioning guide for one report, in a fixed order: distance, placement, head roll, light.
 * Without a face, the guide explains how to get into the picture and reports the light.
 */
internal fun adviceFor(report: PositioningReport, lightToggleHint: Boolean): List<AdviceLine> {
    val lines = mutableListOf<AdviceLine>()
    if (!report.faceFound) {
        lines += AdviceLine(R.string.advice_no_face, ok = false)
    } else {
        lines += when (report.distance) {
            DistanceAdvice.MOVE_CLOSER -> AdviceLine(R.string.advice_move_closer, ok = false)
            DistanceAdvice.MOVE_BACK -> AdviceLine(R.string.advice_move_back, ok = false)
            DistanceAdvice.GOOD, null -> AdviceLine(R.string.advice_distance_good, ok = true)
        }
        lines += when (report.placement) {
            PlacementAdvice.NEAR_LEFT_EDGE -> AdviceLine(R.string.advice_near_left_edge, ok = false)
            PlacementAdvice.NEAR_RIGHT_EDGE -> AdviceLine(R.string.advice_near_right_edge, ok = false)
            PlacementAdvice.NEAR_TOP -> AdviceLine(R.string.advice_near_top, ok = false)
            PlacementAdvice.NEAR_BOTTOM -> AdviceLine(R.string.advice_near_bottom, ok = false)
            PlacementAdvice.CENTRED, null -> AdviceLine(R.string.advice_centred, ok = true)
        }
        lines += when (report.roll) {
            RollAdvice.TILTED -> AdviceLine(R.string.advice_tilted, ok = false)
            RollAdvice.LEVEL, null -> AdviceLine(R.string.advice_level, ok = true)
        }
    }
    lines += when (report.light) {
        LightAdvice.GOOD -> AdviceLine(R.string.advice_light_good, ok = true)
        LightAdvice.TOO_DARK -> AdviceLine(R.string.advice_too_dark, ok = false)
        LightAdvice.TOO_BRIGHT -> AdviceLine(R.string.advice_too_bright, ok = false)
        LightAdvice.BACKLIT -> AdviceLine(R.string.advice_backlit, ok = false)
    }
    // Android 12 and later can switch camera access off for every app in Quick Settings; the
    // camera then delivers black frames instead of an error.
    if (report.light == LightAdvice.TOO_DARK && lightToggleHint) {
        lines += AdviceLine(R.string.advice_too_dark_privacy_toggle, ok = false)
    }
    return lines
}

/** The status line for [status]; [ready] when every positioning check passes. */
@StringRes
internal fun statusText(status: TrackingStatus, ready: Boolean): Int = when (status.state) {
    TrackingState.STOPPED -> R.string.status_stopped
    TrackingState.STARTING -> R.string.status_starting
    TrackingState.TRACKING -> if (ready) R.string.status_ready else R.string.status_tracking
    TrackingState.FACE_LOST -> R.string.status_face_lost
    TrackingState.PAUSED_BY_USER -> R.string.status_paused
    TrackingState.ERROR -> problemText(status.problem ?: TrackingProblem.CAMERA_FAILED).first
}

/** Title and explanation for each [TrackingProblem]. */
internal fun problemText(problem: TrackingProblem): Pair<Int, Int> = when (problem) {
    TrackingProblem.CAMERA_PERMISSION_MISSING -> R.string.problem_permission_title to R.string.problem_permission_body
    TrackingProblem.NO_FRONT_CAMERA -> R.string.problem_no_front_camera_title to R.string.problem_no_front_camera_body
    TrackingProblem.CAMERA_IN_USE -> R.string.problem_camera_in_use_title to R.string.problem_camera_in_use_body
    TrackingProblem.CAMERA_DISABLED -> R.string.problem_camera_disabled_title to R.string.problem_camera_disabled_body
    TrackingProblem.CAMERA_FAILED -> R.string.problem_camera_failed_title to R.string.problem_camera_failed_body
    TrackingProblem.LANDMARKER_FAILED -> R.string.problem_landmarker_failed_title to R.string.problem_landmarker_failed_body
}

/**
 * Checks for the tester overlay (ARCHITECTURE §18: landmark indices and the left-right
 * convention). Numbers only, computed from one face.
 */
internal object LandmarkChecks {

    /**
     * True when the "left" outer eye corner (263) lies to the right of the "right" one (33) in
     * the unmirrored camera image. For a person facing the front camera, their own left eye
     * appears on the image's right, so true means MediaPipe's "left" is the person's left.
     */
    fun leftIsPersonsLeft(face: FaceObservation): Boolean =
        face.x(FaceMeshTopology.LEFT_EYE_OUTER_CORNER) > face.x(FaceMeshTopology.RIGHT_EYE_OUTER_CORNER)

    /**
     * Distance in analysed-image pixels between the documented iris centre landmark and the
     * mean of its four ring landmarks. Near zero confirms that the centre index is right.
     */
    fun irisCentreOffsetPixels(face: FaceObservation, ring: List<Int>, centre: Int, width: Int, height: Int): Float {
        val meanX = ring.map(face::x).average().toFloat()
        val meanY = ring.map(face::y).average().toFloat()
        return hypot((face.x(centre) - meanX) * width, (face.y(centre) - meanY) * height)
    }
}

/** Number formats for the tester panel, in the user's locale. */
internal class TesterFormat(private val locale: Locale) {
    private val oneDecimal = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }
    private val percent = NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 }

    fun decimal(value: Double?, missing: String): String = value?.let(oneDecimal::format) ?: missing

    fun percent(value: Double?, missing: String): String = value?.let(percent::format) ?: missing

    fun batteryPercent(value: Int?, missing: String): String = value?.let { percent.format(it / 100.0) } ?: missing

    /** Elapsed time as m:ss, or h:mm:ss from one hour. */
    fun duration(nanos: Long): String {
        val totalSeconds = (nanos / 1_000_000_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(locale, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(locale, "%d:%02d", minutes, seconds)
        }
    }
}
