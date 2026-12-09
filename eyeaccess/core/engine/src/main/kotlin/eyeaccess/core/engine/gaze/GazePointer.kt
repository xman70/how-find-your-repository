package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.filter.OneEuroFilter2D
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState

/**
 * Decides whether the eyes are open, from the eye openness relative to the person's own open-eye
 * baseline measured at calibration (ADR-007: a blink freezes the pointer and never selects).
 *
 * The eyes count as closed below [closeRatio] × baseline. They count as open again only after
 * the openness has stayed at or above [openRatio] × baseline for [reopenHoldNanos], because the
 * iris is still partly covered while the lids reopen. The ratios are initial values, to be tuned
 * with the pilot data. Not thread-safe.
 */
class BlinkGate(
    val closeRatio: Double = 0.5,
    val openRatio: Double = 0.65,
    val reopenHoldNanos: Long = 100_000_000L,
) {
    init {
        require(closeRatio > 0.0 && openRatio >= closeRatio && openRatio < 1.5) { "Inconsistent ratios" }
        require(reopenHoldNanos >= 0L) { "reopenHoldNanos must not be negative" }
    }

    private var closed = false
    private var openSinceNanos: Long? = null

    fun reset() {
        closed = false
        openSinceNanos = null
    }

    /** Returns true when the eyes are open at [timestampNanos]. */
    fun eyesOpen(openness: Double, baseline: Double, timestampNanos: Long): Boolean {
        require(baseline > 0.0) { "The baseline must be positive" }
        val ratio = openness / baseline
        if (!closed) {
            if (ratio < closeRatio) {
                closed = true
                openSinceNanos = null
            }
            return !closed
        }
        if (ratio >= openRatio) {
            val since = openSinceNanos ?: timestampNanos.also { openSinceNanos = it }
            if (timestampNanos - since >= reopenHoldNanos) {
                closed = false
                openSinceNanos = null
            }
        } else {
            openSinceNanos = null
        }
        return !closed
    }
}

/**
 * Settings of the pointer filter, a 1€ filter run in centimetres so that it behaves the same on
 * every display density (Casiez, Roussel and Vogel, 2012). Initial values, to be tuned with the
 * pilot data.
 *
 * MediaPipe already smooths the landmarks of a single face with its own 1€ filter in live-stream
 * mode (switched on in `face_landmarker_graph.cc` and configured in
 * `face_landmarks_detector_graph.cc`, v1.3.0), so this filter adds to that smoothing and its lag.
 *
 * @property beta per cm/s.
 */
data class PointerFilterSettings(
    val minCutoffHz: Double = 0.8,
    val beta: Double = 0.2,
    val derivativeCutoffHz: Double = 1.0,
)

/** One step of the pointer: the unfiltered estimate, the filtered one, and the sample for the UI. */
data class PointerStep(val raw: ScreenPoint?, val filtered: ScreenPoint?, val sample: GazeSample)

/**
 * The gaze pointer (ARCHITECTURE §5): features → model → blink gate → 1€ filter → sample in window
 * coordinates. Pure; time comes with each frame. Not thread-safe.
 *
 * - Without a face or without features, the sample has no point and the state of the frame;
 *   the filter is reset, so the pointer does not glide in from a stale position later.
 * - With the eyes closed, the sample has no point but the state stays TRACKING: the pointer
 *   freezes and a dwell in progress enters its grace period instead of being cancelled.
 * - Estimates are kept within the window grown by [overshootFraction] before filtering, and the
 *   filtered point within the window itself.
 */
class GazePointer(
    private val model: GazeModel,
    private val opennessBaseline: Double,
    private val screen: ScreenGeometry,
    filterSettings: PointerFilterSettings = PointerFilterSettings(),
    private val blinkGate: BlinkGate = BlinkGate(),
    private val overshootFraction: Float = 0.1f,
) {
    constructor(profile: CalibrationProfile, filterSettings: PointerFilterSettings = PointerFilterSettings()) :
        this(profile.model, profile.opennessBaseline, profile.screen, filterSettings)

    private val filter = OneEuroFilter2D(filterSettings.minCutoffHz, filterSettings.beta, filterSettings.derivativeCutoffHz)
    private val pxPerCm = screen.pixelsPerCm.toFloat()

    fun reset() {
        filter.reset()
        blinkGate.reset()
    }

    fun onFrame(frame: GazeFrame): PointerStep {
        val features = frame.features
        if (frame.state != TrackingState.TRACKING || features == null) {
            reset()
            val state = if (frame.state == TrackingState.TRACKING) TrackingState.FACE_LOST else frame.state
            return PointerStep(null, null, sample(frame.timestampNanos, null, state))
        }
        if (!blinkGate.eyesOpen(features.openness, opennessBaseline, frame.timestampNanos)) {
            return PointerStep(null, null, sample(frame.timestampNanos, null, TrackingState.TRACKING))
        }
        val raw = GazeModelEvaluator.predict(model, features)
            ?: return PointerStep(null, null, sample(frame.timestampNanos, null, TrackingState.TRACKING))
        val bounded = clamp(raw, overshootFraction)
        val inCm = ScreenPoint(bounded.x / pxPerCm, bounded.y / pxPerCm)
        val filteredCm = filter.filter(inCm, frame.timestampNanos)
        val filtered = clamp(ScreenPoint(filteredCm.x * pxPerCm, filteredCm.y * pxPerCm), 0f)
        return PointerStep(raw, filtered, sample(frame.timestampNanos, filtered, TrackingState.TRACKING))
    }

    private fun clamp(point: ScreenPoint, margin: Float): ScreenPoint {
        val dx = screen.widthPx * margin
        val dy = screen.heightPx * margin
        return ScreenPoint(
            point.x.coerceIn(-dx, screen.widthPx - 1 + dx),
            point.y.coerceIn(-dy, screen.heightPx - 1 + dy),
        )
    }

    private fun sample(timestampNanos: Long, point: ScreenPoint?, state: TrackingState) = GazeSample(
        timestampNanos = timestampNanos,
        point = point,
        confidence = if (point != null) 1f else 0f,
        state = state,
        inputKind = InputKind.EYE_GAZE,
    )
}
