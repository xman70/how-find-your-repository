package eyeaccess.core.engine.tracking

import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.TrackedFrame
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Landmark indices of the MediaPipe face mesh that EyeAccess uses (ARCHITECTURE §18).
 *
 * "Left" and "right" are the person's, as in MediaPipe's `FaceLandmarker.FACE_LANDMARKS_LEFT_EYE`
 * and the other connection sets. In an upright, unmirrored image the person's left eye is on the
 * image's right.
 *
 * Sources, all MediaPipe v1.3.0:
 * - The iris rings are the members of `FACE_LANDMARKS_LEFT_IRIS` and `FACE_LANDMARKS_RIGHT_IRIS`.
 *   `tensors_to_face_landmarks_graph.cc` names 468 and 473 the iris centres and the four points
 *   after each the right, top, left and bottom edges of that iris.
 * - The corners and lid points are members of `FACE_LANDMARKS_LEFT_EYE` and
 *   `FACE_LANDMARKS_RIGHT_EYE`. Which corner is outer, which contour is the upper lid, and which
 *   side is the person's left come from the canonical face model (`canonical_face_model.obj`):
 *   the right-eye set lies at x < 0, the outer corners are 4.45 cm from the face's midline and
 *   the inner ones 1.86 cm, and the upper contour lies above the lower one. The model is
 *   right-handed with y up and the face looking along +z, so x < 0 is the person's right; the
 *   pose MediaPipe fits to it is a rotation without reflection (`procrustes_solver.cc`).
 *
 * An instrumented test compares the rings and the eye sets with the library at run time.
 */
object FaceMeshTopology {
    val LEFT_IRIS_RING: List<Int> = listOf(474, 475, 476, 477)
    val RIGHT_IRIS_RING: List<Int> = listOf(469, 470, 471, 472)
    const val LEFT_IRIS_CENTRE: Int = 473
    const val RIGHT_IRIS_CENTRE: Int = 468
    const val RIGHT_EYE_OUTER_CORNER: Int = 33
    const val RIGHT_EYE_INNER_CORNER: Int = 133
    const val LEFT_EYE_INNER_CORNER: Int = 362
    const val LEFT_EYE_OUTER_CORNER: Int = 263

    /**
     * Pairs of upper-lid and lower-lid points at the same place along the eye (equal x in the
     * canonical face model), from the outer to the inner part of the eye's middle.
     */
    val RIGHT_EYE_LID_PAIRS: List<Pair<Int, Int>> = listOf(160 to 144, 159 to 145, 158 to 153)
    val LEFT_EYE_LID_PAIRS: List<Pair<Int, Int>> = listOf(387 to 373, 386 to 374, 385 to 380)
}

/** A rectangle in normalised image coordinates (0..1), in the upright, unmirrored image. */
data class NormalizedBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centreX: Float get() = (left + right) / 2f
    val centreY: Float get() = (top + bottom) / 2f
}

enum class DistanceAdvice { GOOD, MOVE_CLOSER, MOVE_BACK }

/** Where the face sits in the camera preview as the person sees it (mirrored for the front camera). */
enum class PlacementAdvice { CENTRED, NEAR_LEFT_EDGE, NEAR_RIGHT_EDGE, NEAR_TOP, NEAR_BOTTOM }

enum class RollAdvice { LEVEL, TILTED }

enum class LightAdvice { GOOD, TOO_DARK, TOO_BRIGHT, BACKLIT }

/**
 * Thresholds for the positioning guide. **Initial values**, chosen from the model card's
 * limits (Yan and Grishchenko, 2022: roll beyond 8° and faces too small to rescale degrade
 * the mesh) and typical front-camera geometry. Phase 3 tunes them against calibration accuracy.
 *
 * @property minFaceWidth face width as a fraction of the image width below which the person
 *   is asked to come closer.
 * @property maxFaceWidth fraction above which the person is asked to move back.
 * @property maxCentreOffsetX largest horizontal distance of the face centre from the image
 *   centre, as a fraction of the image width.
 * @property maxCentreOffsetY the same, vertically, as a fraction of the image height.
 * @property maxRollDegrees largest head roll still treated as level.
 * @property minLuma mean face luma (0–255) below which the light is too dim.
 * @property maxLuma mean face luma above which the face is overexposed.
 * @property backlightMargin how much brighter than the face the whole picture may be before
 *   the face counts as backlit.
 */
data class PositioningThresholds(
    val minFaceWidth: Float = 0.30f,
    val maxFaceWidth: Float = 0.70f,
    val maxCentreOffsetX: Float = 0.20f,
    val maxCentreOffsetY: Float = 0.25f,
    val maxRollDegrees: Float = 10f,
    val minLuma: Float = 50f,
    val maxLuma: Float = 225f,
    val backlightMargin: Float = 40f,
) {
    init {
        require(minFaceWidth > 0f && minFaceWidth < maxFaceWidth && maxFaceWidth <= 1f) { "Face width limits are inconsistent" }
        require(maxCentreOffsetX in 0f..0.5f && maxCentreOffsetY in 0f..0.5f) { "Centre offsets must be within 0..0.5" }
        require(maxRollDegrees > 0f && maxRollDegrees < 90f) { "maxRollDegrees must be within (0, 90)" }
        require(minLuma in 0f..255f && maxLuma in minLuma..255f && backlightMargin >= 0f) { "Light limits are inconsistent" }
    }
}

/**
 * The positioning guide's verdict for one frame. Without a face, only [light] is known.
 *
 * @property faceBox the box around all landmarks, in the upright, unmirrored image.
 * @property rollDegrees head roll from the line through the two outer eye corners, folded
 *   into −90..90° so that the result does not depend on which corner is called left.
 */
data class PositioningReport(
    val faceFound: Boolean,
    val distance: DistanceAdvice?,
    val placement: PlacementAdvice?,
    val roll: RollAdvice?,
    val light: LightAdvice,
    val faceBox: NormalizedBox?,
    val faceWidthFraction: Float?,
    val rollDegrees: Float?,
) {
    /** True when every check passes. */
    val ready: Boolean
        get() = faceFound && distance == DistanceAdvice.GOOD && placement == PlacementAdvice.CENTRED &&
            roll == RollAdvice.LEVEL && light == LightAdvice.GOOD
}

/** Turns a [TrackedFrame] into advice for the positioning screen. Pure; no state. */
object PositioningAssessor {

    fun assess(
        frame: TrackedFrame,
        thresholds: PositioningThresholds = PositioningThresholds(),
        mirroredPreview: Boolean = true,
    ): PositioningReport {
        val face = frame.face
        val light = assessLight(frame.sceneLuma, frame.faceLuma, thresholds)
        if (face == null) {
            return PositioningReport(false, null, null, null, light, null, null, null)
        }
        val box = boundingBox(face)
        val width = box.width
        val distance = when {
            width < thresholds.minFaceWidth -> DistanceAdvice.MOVE_CLOSER
            width > thresholds.maxFaceWidth -> DistanceAdvice.MOVE_BACK
            else -> DistanceAdvice.GOOD
        }
        val roll = rollDegrees(face, frame.imageWidth, frame.imageHeight)
        return PositioningReport(
            faceFound = true,
            distance = distance,
            placement = placement(box, thresholds, mirroredPreview),
            roll = if (abs(roll) <= thresholds.maxRollDegrees) RollAdvice.LEVEL else RollAdvice.TILTED,
            light = light,
            faceBox = box,
            faceWidthFraction = width,
            rollDegrees = roll,
        )
    }

    /** Box around all landmarks, clamped to the image. */
    fun boundingBox(face: FaceObservation): NormalizedBox {
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        for (i in 0 until face.landmarks.size / 3) {
            val x = face.x(i)
            val y = face.y(i)
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        return NormalizedBox(left.coerceIn(0f, 1f), top.coerceIn(0f, 1f), right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f))
    }

    /** Roll in degrees, folded into −90..90; positive when the line through the eyes slopes down to the image's right. */
    fun rollDegrees(face: FaceObservation, imageWidth: Int, imageHeight: Int): Float {
        var dx = (face.x(FaceMeshTopology.LEFT_EYE_OUTER_CORNER) - face.x(FaceMeshTopology.RIGHT_EYE_OUTER_CORNER)) * imageWidth
        var dy = (face.y(FaceMeshTopology.LEFT_EYE_OUTER_CORNER) - face.y(FaceMeshTopology.RIGHT_EYE_OUTER_CORNER)) * imageHeight
        if (dx < 0f) {
            dx = -dx
            dy = -dy
        }
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    private fun placement(box: NormalizedBox, thresholds: PositioningThresholds, mirrored: Boolean): PlacementAdvice {
        // In a mirrored preview the person sees the image flipped left to right.
        val seenX = if (mirrored) 1f - box.centreX else box.centreX
        val offsetX = seenX - 0.5f
        val offsetY = box.centreY - 0.5f
        val excessX = abs(offsetX) - thresholds.maxCentreOffsetX
        val excessY = abs(offsetY) - thresholds.maxCentreOffsetY
        if (excessX <= 0f && excessY <= 0f) return PlacementAdvice.CENTRED
        return if (excessX >= excessY) {
            if (offsetX < 0f) PlacementAdvice.NEAR_LEFT_EDGE else PlacementAdvice.NEAR_RIGHT_EDGE
        } else {
            if (offsetY < 0f) PlacementAdvice.NEAR_TOP else PlacementAdvice.NEAR_BOTTOM
        }
    }

    private fun assessLight(sceneLuma: Float, faceLuma: Float?, thresholds: PositioningThresholds): LightAdvice {
        val subject = faceLuma ?: sceneLuma
        return when {
            subject < thresholds.minLuma -> LightAdvice.TOO_DARK
            faceLuma != null && faceLuma > thresholds.maxLuma -> LightAdvice.TOO_BRIGHT
            faceLuma != null && sceneLuma - faceLuma > thresholds.backlightMargin -> LightAdvice.BACKLIT
            else -> LightAdvice.GOOD
        }
    }
}
