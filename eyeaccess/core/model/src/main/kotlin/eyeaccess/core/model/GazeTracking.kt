package eyeaccess.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Gaze features of one camera frame (ARCHITECTURE §8). Numbers derived from the face landmarks
 * and the transformation matrix; they are kept in memory only and never stored.
 *
 * The iris position (u, v) is measured in each eye's own frame and then averaged over both eyes.
 * The frame's origin is the midpoint of the two eye corners; its x axis runs along the line from
 * the corner nearer the image's left edge to the other corner, its y axis is perpendicular to it
 * and points to the image's bottom, and both are divided by the eye's width. The image is the
 * upright, unmirrored camera image, so u grows when the irises move towards the image's right,
 * which is the person's left.
 *
 * @property centreU u from MediaPipe's iris centre points ([IrisPoint.CENTRE]).
 * @property ringU u from the mean of the iris edge points ([IrisPoint.RING_MEAN]).
 * @property openness mean over both eyes of the lid opening divided by the eye width.
 * @property headYaw rotation of the face about the camera's vertical axis, in radians; positive
 *   when the face turns towards the image's right. NaN without a transformation matrix.
 * @property headPitch positive when the face turns up, in radians. NaN without a matrix.
 * @property headRoll positive when the top of the head leans towards the image's right, in
 *   radians. NaN without a matrix.
 * @property viewingDistanceCm distance from the camera to the point between the eyes, in cm,
 *   from the transformation matrix. Approximate: MediaPipe computes the matrix for a virtual
 *   camera with a 63° vertical field of view and a face of average size. NaN without a matrix.
 * @property faceX horizontal position of the point between the eyes (the mean of the four eye
 *   corners) relative to the image centre, as a fraction of the image width (−0.5 to 0.5).
 * @property faceY the same, vertically, as a fraction of the image height.
 */
data class GazeFeatures(
    val timestampNanos: Long,
    val centreU: Double,
    val centreV: Double,
    val ringU: Double,
    val ringV: Double,
    val openness: Double,
    val headYaw: Double,
    val headPitch: Double,
    val headRoll: Double,
    val viewingDistanceCm: Double,
    val faceX: Double,
    val faceY: Double,
) {
    fun u(iris: IrisPoint): Double = if (iris == IrisPoint.CENTRE) centreU else ringU

    fun v(iris: IrisPoint): Double = if (iris == IrisPoint.CENTRE) centreV else ringV

    /** True when the head terms are available (the frame came with a transformation matrix). */
    val hasHeadPose: Boolean get() = headYaw.isFinite() && headPitch.isFinite()
}

/**
 * One processed camera frame as the gaze pipeline sees it.
 *
 * @property state [TrackingState.TRACKING] when a face was found in this frame, otherwise the
 *   tracker's state (for example [TrackingState.FACE_LOST]).
 * @property features null without a face, or when the eyes could not be measured.
 */
data class GazeFrame(
    val timestampNanos: Long,
    val state: TrackingState,
    val features: GazeFeatures?,
    /**
     * Scores, 0 to 1, of the few blendshape categories that the facial-gesture switch reads
     * (ADR-040), by Face Landmarker category name; empty when no face is tracked. They are used in
     * memory only and never stored.
     */
    val blendshapes: Map<String, Float> = emptyMap(),
)

/** What drives the pointer samples of a [GazeTracker] (ADR-037). */
sealed interface PointerConfig {

    /** The calibrated eye pointer: samples need an active calibration profile. */
    data object Eyes : PointerConfig

    /**
     * Head control. Samples need a [centre]; [screen] is the window the pointer moves over and
     * [rangeDegrees] the head turn that reaches its edge.
     */
    data class Head(val centre: HeadCentre?, val rangeDegrees: Int, val screen: ScreenGeometry) : PointerConfig
}

/**
 * Port for calibrated gaze (Phase 3), implemented by `:core:tracking`.
 *
 * Frames and samples exist only while the camera runs, which `:core:tracking` controls; this
 * port gives calibration the features and the app the pointer.
 */
interface GazeTracker {

    /** The latest processed frame, or null while the camera is not running. */
    val frames: StateFlow<GazeFrame?>

    /**
     * Pointer samples in window coordinates while a profile is active and the camera runs;
     * null otherwise. A sample without a point means the eyes are closed (the pointer freezes) or
     * the face is not tracked ([GazeSample.state]).
     */
    val samples: StateFlow<GazeSample?>

    /** The profile used for [samples], or null. */
    val activeProfile: StateFlow<CalibrationProfile?>

    /** Uses [profile] for [samples] from the next frame on; null stops the pointer. */
    fun setProfile(profile: CalibrationProfile?)

    /** What drives [samples]: [PointerConfig.Eyes] until set. */
    val pointerConfig: StateFlow<PointerConfig>

    /** Drives [samples] with [config] from the next frame on (ADR-037). */
    fun setPointer(config: PointerConfig)

    /** Turns drift correction of the eye pointer on or off (ADR-038). Off forgets the offset. */
    fun setDriftCorrection(enabled: Boolean)

    /**
     * Reports a dwell selection made with the eye pointer: the mean pointer position during the
     * dwell and the selected target's bounds, both in window coordinates. Drift correction learns
     * from it when it is on (ADR-038); nothing is stored.
     */
    fun reportSelection(pointerMean: ScreenPoint, target: Bounds)
}

/** Port for the stored calibration profiles, one per display rotation (ARCHITECTURE §8 and §14). */
interface CalibrationRepository {

    /** Emits the stored profiles and then every change. */
    val profiles: Flow<StoredProfiles>

    /** Stores [profile] for its rotation, replacing an earlier one. */
    suspend fun save(profile: CalibrationProfile)

    /** Removes the profile for [rotation], if any. */
    suspend fun remove(rotation: DisplayRotation)

    /** Removes every profile. */
    suspend fun clear()
}

/**
 * The stored profiles.
 *
 * @property profilesWereReset true after a damaged file was replaced with an empty one, until
 *   the next save or clear.
 */
data class StoredProfiles(
    val byRotation: Map<DisplayRotation, CalibrationProfile> = emptyMap(),
    val profilesWereReset: Boolean = false,
) {
    /** The profile that applies to [screen], or null. */
    fun forScreen(screen: ScreenGeometry): CalibrationProfile? =
        byRotation[screen.rotation]?.takeIf { screen.isCompatibleWith(it.screen) }

    companion object {
        val EMPTY = StoredProfiles()
    }
}
