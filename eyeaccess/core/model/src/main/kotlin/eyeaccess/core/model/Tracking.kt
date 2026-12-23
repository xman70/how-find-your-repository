package eyeaccess.core.model

import kotlinx.coroutines.flow.StateFlow

/**
 * Landmarks per face in the MediaPipe Face Landmarker mesh: 468 face points and 10 iris points
 * (Face Mesh V2 model card; Yan and Grishchenko, 2022).
 */
const val FACE_LANDMARK_COUNT: Int = 478

/**
 * One face found in one camera frame (Phase 2). Coordinates only: it never holds pixels.
 *
 * @property landmarks x, y, z for each of [FACE_LANDMARK_COUNT] landmarks, in that order.
 *   x and y are normalised to the upright analysis image (0..1 from its left and top edges;
 *   the image is not mirrored). z is depth relative to the face's centre of mass, in roughly
 *   the same scale as x (model card).
 * @property blendshapes MediaPipe blendshape category name to score in 0..1, for example
 *   `eyeBlinkLeft`. Empty when the model gave none.
 * @property transformMatrix the 4×4 facial transformation matrix as MediaPipe returns it, or
 *   null: 16 values in column-major order, so the element in row r and column c is at index
 *   4c + r. It maps MediaPipe's canonical face model to the face in a metric space measured in
 *   centimetres, with the camera at the origin looking along −z (ARCHITECTURE §18).
 */
class FaceObservation(
    val landmarks: FloatArray,
    val blendshapes: Map<String, Float>,
    val transformMatrix: FloatArray?,
) {
    init {
        require(landmarks.size == FACE_LANDMARK_COUNT * 3) {
            "Expected ${FACE_LANDMARK_COUNT * 3} landmark values, got ${landmarks.size}"
        }
        require(transformMatrix == null || transformMatrix.size == 16) { "The transform matrix must have 16 values" }
    }

    fun x(index: Int): Float = landmarks[3 * index]
    fun y(index: Int): Float = landmarks[3 * index + 1]
    fun z(index: Int): Float = landmarks[3 * index + 2]
}

/**
 * What the tracker learned from one processed camera frame. Numbers only: no pixels.
 *
 * @property timestampNanos monotonic time at which the analyzer received the frame.
 * @property imageWidth width in pixels of the upright analysis image the coordinates refer to.
 * @property imageHeight height in pixels of the upright analysis image.
 * @property sceneLuma mean luma (0–255) of the whole frame, from a sparse grid of pixels.
 * @property faceLuma mean luma (0–255) inside the face's bounding box, or null without a face.
 * @property face the face, or null when none was found.
 */
class TrackedFrame(
    val timestampNanos: Long,
    val imageWidth: Int,
    val imageHeight: Int,
    val sceneLuma: Float,
    val faceLuma: Float?,
    val face: FaceObservation?,
) {
    init {
        require(imageWidth > 0 && imageHeight > 0) { "Image size must be positive" }
        require(sceneLuma in 0f..255f) { "Scene luma must be within 0..255" }
        require(faceLuma == null || faceLuma in 0f..255f) { "Face luma must be within 0..255" }
    }
}

/** Why tracking cannot run. Each problem has its own explanation on screen. */
enum class TrackingProblem {
    /** The camera permission has not been granted. */
    CAMERA_PERMISSION_MISSING,

    /** The device has no front camera. */
    NO_FRONT_CAMERA,

    /** Another app is using the camera, or too many cameras are open. */
    CAMERA_IN_USE,

    /** A device policy or the system has disabled the camera. */
    CAMERA_DISABLED,

    /** Any other camera failure. */
    CAMERA_FAILED,

    /** The face model could not be loaded or stopped working. */
    LANDMARKER_FAILED,
}

/** Tracking state with the reason when it is [TrackingState.ERROR]. */
data class TrackingStatus(val state: TrackingState, val problem: TrackingProblem? = null) {
    init {
        require((state == TrackingState.ERROR) == (problem != null)) {
            "A problem must be given exactly when the state is ERROR"
        }
    }

    companion object {
        val STOPPED = TrackingStatus(TrackingState.STOPPED)
    }
}

/** Where the face model runs (TEST_PLAN TP-PERF-05). */
enum class ProcessingDelegate { GPU, CPU }

/** Device thermal status, in the order of Android's `PowerManager.THERMAL_STATUS_*` constants. */
enum class ThermalLevel { NONE, LIGHT, MODERATE, SEVERE, CRITICAL, EMERGENCY, SHUTDOWN }

/**
 * Counters and timing for one tracking session (TEST_PLAN TP-PERF-01). Numbers only.
 *
 * Frames move through these counters in order: the camera delivers a frame; it is either
 * skipped (the thermal frame-rate limit) or submitted to the face model; a submitted frame
 * either comes back processed or is dropped (the model was busy and discarded it).
 * Latency runs from the analyzer receiving the frame to its result being ready, and is
 * rounded up to the next whole millisecond. Frame rates are medians over whole seconds.
 */
data class FrameStatistics(
    val sessionNanos: Long,
    val cameraFrames: Long,
    val skippedFrames: Long,
    val submittedFrames: Long,
    val processedFrames: Long,
    val droppedFrames: Long,
    val facePresentFrames: Long,
    val cameraFpsMedian: Double?,
    val processedFpsMedian: Double?,
    val latencyMedianMillis: Double?,
    val latencyP95Millis: Double?,
    val latencyMaxMillis: Double?,
) {
    /** Share of processed frames in which a face was found, or null before the first result. */
    val presenceRate: Double?
        get() = if (processedFrames > 0) facePresentFrames.toDouble() / processedFrames else null

    /** Share of submitted frames that the model dropped, or null before the first submission. */
    val dropRate: Double?
        get() = if (submittedFrames > 0) droppedFrames.toDouble() / submittedFrames else null

    companion object {
        val EMPTY = FrameStatistics(0, 0, 0, 0, 0, 0, 0, null, null, null, null, null)
    }
}

/**
 * Everything the developer diagnostics overlay shows. Kept in memory only and never stored,
 * logged or sent anywhere (ARCHITECTURE §13.1).
 *
 * @property thermal current thermal status, or null where the platform does not report it (API 28).
 * @property maxThermal highest thermal status seen in this session, or null as above.
 * @property frameIntervalLimitMillis minimum time between submitted frames set by the thermal
 *   policy; 0 means every camera frame may be submitted.
 * @property batteryAtStartPercent battery level when the measurement period started, or null if unknown.
 * @property gpuFallbackReason set when the GPU was asked for in this session and failed, at
 *   start or while running, so the CPU took over (TEST_PLAN TP-PERF-05): the failure's class
 *   name only, for testers. Null otherwise.
 * @property modelFailure set when the face model could start on no processor: each processor
 *   with its failure's class name and the class name of the cause, for testers. Null otherwise.
 */
data class TrackingDiagnostics(
    val statistics: FrameStatistics,
    val delegate: ProcessingDelegate?,
    val analysisWidth: Int?,
    val analysisHeight: Int?,
    val thermal: ThermalLevel?,
    val maxThermal: ThermalLevel?,
    val frameIntervalLimitMillis: Long,
    val batteryAtStartPercent: Int?,
    val batteryNowPercent: Int?,
    val gpuFallbackReason: String?,
    val modelFailure: String?,
)

/**
 * Port for the camera face tracker, implemented by `:core:tracking` (Phase 2).
 *
 * Tracking runs only while a camera view from `:core:tracking` is on screen and the app is
 * visible; the platform-specific binding lives there. This port gives the features what
 * they need to show: the state, the latest frame's numbers and the diagnostics.
 */
interface FaceTracker {
    val status: StateFlow<TrackingStatus>

    /** The latest processed frame, or null before the first one of a session. */
    val frames: StateFlow<TrackedFrame?>

    /** Diagnostics, refreshed about twice a second while tracking; null when stopped. */
    val diagnostics: StateFlow<TrackingDiagnostics?>

    /** The delegate tried first; CPU is always the fallback. Not stored between app starts. */
    val preferredDelegate: StateFlow<ProcessingDelegate>

    /** Switches the delegate; a running session restarts its face model with it. */
    fun setPreferredDelegate(delegate: ProcessingDelegate)

    /** Starts a new measurement period without stopping the camera. */
    fun resetDiagnostics()
}
