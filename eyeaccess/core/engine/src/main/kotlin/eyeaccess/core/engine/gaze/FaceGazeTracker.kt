package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.interaction.GestureScores
import eyeaccess.core.model.Bounds
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.FaceTracker
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.ScreenPoint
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
 * [GazeFrame] of iris features and, while a pointer is set up, a [GazeSample].
 *
 * - With [PointerConfig.Eyes], samples come from the [GazePointer] of the active calibration
 *   profile, moved by drift correction when it is on (ADR-038).
 * - With [PointerConfig.Head], they come from the [HeadPointer] of head control (ADR-037) and are
 *   marked [InputKind.HEAD_POINTER].
 *
 * Without a profile (eyes) or a neutral pose (head), [samples] stays null: nothing is ever
 * simulated. When the camera stops or fails, the pointer is reset and a sample without a point
 * reports the tracker's state.
 *
 * Frames and status changes are handled one at a time in a single coroutine of [scope], which
 * owns the pointers; the setters may be called from any thread.
 */
class FaceGazeTracker(private val faceTracker: FaceTracker, scope: CoroutineScope) : GazeTracker {

    private val profileState = MutableStateFlow<CalibrationProfile?>(null)
    private val pointerState = MutableStateFlow<PointerConfig>(PointerConfig.Eyes)
    private val frameState = MutableStateFlow<GazeFrame?>(null)
    private val sampleState = MutableStateFlow<GazeSample?>(null)

    override val frames: StateFlow<GazeFrame?> = frameState.asStateFlow()
    override val samples: StateFlow<GazeSample?> = sampleState.asStateFlow()
    override val activeProfile: StateFlow<CalibrationProfile?> = profileState.asStateFlow()
    override val pointerConfig: StateFlow<PointerConfig> = pointerState.asStateFlow()

    override fun setProfile(profile: CalibrationProfile?) {
        profileState.value = profile
    }

    override fun setPointer(config: PointerConfig) {
        pointerState.value = config
    }

    // Drift correction is reached from the UI thread and from the frame coroutine.
    private val driftLock = Any()
    private var driftEnabled = false
    private var drift: DriftCorrector? = null

    override fun setDriftCorrection(enabled: Boolean) {
        synchronized(driftLock) {
            driftEnabled = enabled
            if (!enabled) drift?.reset()
        }
    }

    override fun reportSelection(pointerMean: ScreenPoint, target: Bounds) {
        synchronized(driftLock) {
            if (driftEnabled) drift?.onSelection(pointerMean, target)
        }
    }

    private sealed interface Event {
        class Frame(val frame: TrackedFrame) : Event
        class Status(val status: TrackingStatus) : Event
    }

    private var eyePointer: GazePointer? = null
    private var eyeProfile: CalibrationProfile? = null
    private var headPointer: HeadPointer? = null
    private var headConfig: PointerConfig.Head? = null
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
        eyePointer?.reset()
        headPointer?.reset()
        frameState.value = GazeFrame(lastTimestampNanos, state, null)
        val kind = when (val config = pointerState.value) {
            PointerConfig.Eyes -> if (profileState.value != null) InputKind.EYE_GAZE else null
            is PointerConfig.Head -> if (config.centre != null) InputKind.HEAD_POINTER else null
        }
        sampleState.value = kind?.let { GazeSample(lastTimestampNanos, null, 0f, state, it) }
        // The next camera session may start a new clock: accept its first frame whatever its time.
        if (state == TrackingState.STOPPED) lastTimestampNanos = 0L
    }

    private fun onFrame(frame: TrackedFrame) {
        if (frame.timestampNanos <= lastTimestampNanos && lastTimestampNanos != 0L) return // already seen
        lastTimestampNanos = frame.timestampNanos
        val face = frame.face
        val features = face?.let { FeatureExtractor.extract(it, frame.imageWidth, frame.imageHeight, frame.timestampNanos) }
        val gazeFrame = GazeFrame(
            timestampNanos = frame.timestampNanos,
            state = if (features != null) TrackingState.TRACKING else TrackingState.FACE_LOST,
            features = features,
            // Only the categories the gesture switch reads are kept, and only in memory (ADR-040).
            blendshapes = if (face != null && features != null) {
                face.blendshapes.filterKeys { it in GestureScores.CATEGORIES }
            } else {
                emptyMap()
            },
        )
        frameState.value = gazeFrame
        sampleState.value = when (val config = pointerState.value) {
            PointerConfig.Eyes -> eyeSample(gazeFrame)
            is PointerConfig.Head -> headSample(gazeFrame, config)
        }
    }

    private fun eyeSample(frame: GazeFrame): GazeSample? {
        headPointer = null
        headConfig = null
        val profile = profileState.value
        if (profile == null) {
            eyePointer = null
            eyeProfile = null
            synchronized(driftLock) { drift = null }
            return null
        }
        if (profile !== eyeProfile) {
            eyePointer = GazePointer(profile)
            eyeProfile = profile
            // A new profile, which also means a new screen, starts without a learned offset.
            synchronized(driftLock) { drift = DriftCorrector(profile.screen) }
        }
        val sample = eyePointer!!.onFrame(frame).sample
        val point = sample.point ?: return sample
        val corrected = synchronized(driftLock) { if (driftEnabled) drift?.apply(point) else null }
        return if (corrected != null) sample.copy(point = corrected) else sample
    }

    private fun headSample(frame: GazeFrame, config: PointerConfig.Head): GazeSample? {
        if (eyePointer != null) {
            eyePointer = null
            eyeProfile = null
            synchronized(driftLock) { drift = null }
        }
        val centre = config.centre
        if (centre == null) {
            headPointer = null
            headConfig = null
            return null
        }
        if (config != headConfig) {
            headPointer = HeadPointer(HeadPointerSettings(centre, config.rangeDegrees.toDouble()), config.screen)
            headConfig = config
        }
        return headPointer!!.onFrame(frame).sample
    }
}
