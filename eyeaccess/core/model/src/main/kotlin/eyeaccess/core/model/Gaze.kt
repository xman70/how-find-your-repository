package eyeaccess.core.model

/** Who is steering the pointer. The UI label must follow this: head control is never called eye tracking. */
enum class InputKind { EYE_GAZE, HEAD_POINTER }

/** State of the tracking pipeline, as reported by the tracker (Phase 2). */
enum class TrackingState { STOPPED, STARTING, TRACKING, FACE_LOST, PAUSED_BY_USER, ERROR }

/**
 * One pointer estimate in window coordinates.
 *
 * @property timestampNanos monotonic time of the camera frame the estimate came from.
 * @property point the estimate, or null while the eyes are closed or no estimate is available.
 * @property confidence 0..1, from the tracking-quality monitor.
 */
data class GazeSample(
    val timestampNanos: Long,
    val point: ScreenPoint?,
    val confidence: Float,
    val state: TrackingState,
    val inputKind: InputKind,
) {
    init {
        require(confidence in 0f..1f) { "Confidence must be within 0..1" }
    }
}
