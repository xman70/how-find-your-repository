package eyeaccess.core.engine.gaze

import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.FaceTracker
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.TrackedFrame
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.TrackingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * The gaze port (ARCHITECTURE §6) over the face tracker port: every tracked frame becomes a
 * [GazeFrame] of iris features, and, while a calibration profile is active, a [GazeSample] from
 * the [GazePointer].
 *
 * Without an active profile [samples] stays null: there is no gaze pointer before calibration,
 * and nothing is ever simulated. When the camera stops or fails, the pointer is reset and a
 * sample without a point reports the tracker's state.
 *
 * Frames and status changes are handled one at a time in a single coroutine of [scope], which
 * owns the pointer; [setProfile] may be called from any thread.
 */
class FaceGazeTracker(private val faceTracker: FaceTracker, scope: CoroutineScope) : GazeTracker {

    private val profileState = MutableStateFlow<CalibrationProfile?>(null)
    private val frameState = MutableStateFlow<GazeFrame?>(null)
    private val sampleState = MutableStateFlow<GazeSample?>(null)

    override val frames: StateFlow<GazeFrame?> = frameState.asStateFlow()
    override val samples: StateFlow<GazeSample?> = sampleState.asStateFlow()
    override val activeProfile: StateFlow<CalibrationProfile?> = profileState.asStateFlow()

    override fun setProfile(profile: CalibrationProfile?) {
        profileState.value = profile
    }

    private sealed interface Event {
        class Frame(val frame: TrackedFrame) : Event
        class Status(val status: TrackingStatus) : Event
    }

    private var pointer: GazePointer? = null
    private var pointerProfile: CalibrationProfile? = null
    private var lastTimestampNanos = 0L

    init {
        scope.launch {
            merge(
                faceTracker.frames.filterNotNull().map { Event.Frame(it) },
                faceTracker.status.map { Event.Status(it) },
            ).collect { event ->
                when (event) {
                    is Event.Frame -> onFrame(event.frame)
                    is Event.Status -> onStatus(event.status)
                }
            }
        }
    }

    private fun onStatus(status: TrackingStatus) {
        val state = status.state
        if (state == TrackingState.TRACKING || state == TrackingState.FACE_LOST) return
        pointer?.reset()
        frameState.value = GazeFrame(lastTimestampNanos, state, null)
        sampleState.value = if (profileState.value == null) null else GazeSample(lastTimestampNanos, null, 0f, state, InputKind.EYE_GAZE)
        // The next camera session may start a new clock: accept its first frame whatever its time.
        if (state == TrackingState.STOPPED) lastTimestampNanos = 0L
    }

    private fun onFrame(frame: TrackedFrame) {
        if (frame.timestampNanos <= lastTimestampNanos && lastTimestampNanos != 0L) return // already seen
        lastTimestampNanos = frame.timestampNanos
        val features = frame.face?.let { FeatureExtractor.extract(it, frame.imageWidth, frame.imageHeight, frame.timestampNanos) }
        val gazeFrame = GazeFrame(frame.timestampNanos, if (features != null) TrackingState.TRACKING else TrackingState.FACE_LOST, features)
        frameState.value = gazeFrame
        val profile = profileState.value
        if (profile == null) {
            pointer = null
            pointerProfile = null
            sampleState.value = null
            return
        }
        if (profile !== pointerProfile) {
            pointer = GazePointer(profile)
            pointerProfile = profile
        }
        sampleState.value = pointer!!.onFrame(gazeFrame).sample
    }
}
