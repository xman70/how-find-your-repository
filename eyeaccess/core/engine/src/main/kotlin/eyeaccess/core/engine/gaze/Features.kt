package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.tracking.FaceMeshTopology
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.GazeFeatures
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Head pose read from MediaPipe's facial transformation matrix (ARCHITECTURE §18).
 *
 * The matrix maps the canonical face model to the face in a right-handed metric space in
 * centimetres: the camera is at the origin and looks along −z, x grows towards the image's right
 * and y towards its top (MediaPipe v1.3.0 `geometry_pipeline.cc`, and "Metric 3D Space" in the
 * legacy `face_mesh.md`, last published at v0.10.14). It holds
 * a uniform scale, a rotation and a translation; its 16 values are column-major
 * (`FaceLandmarkerResult.facialTransformationMatrixes`).
 *
 * The canonical face looks along +z with y up, so with no rotation it faces the camera.
 *
 * @property yaw radians, positive when the face turns towards the image's right.
 * @property pitch radians, positive when the face turns up.
 * @property roll radians, positive when the top of the head leans towards the image's right.
 * @property eyeDistanceCm distance from the camera to the point between the eyes. Approximate:
 *   MediaPipe assumes a virtual camera with a 63° vertical field of view and a face the size of
 *   its canonical model.
 */
data class HeadPose(
    val yaw: Double,
    val pitch: Double,
    val roll: Double,
    val scale: Double,
    val translationXCm: Double,
    val translationYCm: Double,
    val translationZCm: Double,
    val eyeDistanceCm: Double,
) {
    companion object {
        /**
         * The point between the eyes in the canonical face model, in cm: the mean of the four eye
         * corners 33, 133, 362 and 263 of `canonical_face_model.obj` (MediaPipe v1.3.0).
         */
        private const val MID_EYE_Y = 2.6246
        private const val MID_EYE_Z = 3.4657

        /** Reads a column-major 4×4 matrix; null when it has the wrong size or is degenerate. */
        fun fromMatrix(m: FloatArray): HeadPose? {
            if (m.size != 16 || m.any { !it.isFinite() }) return null
            fun at(row: Int, column: Int): Double = m[4 * column + row].toDouble()
            val norms = (0..2).map { column -> sqrt((0..2).sumOf { row -> at(row, column) * at(row, column) }) }
            val scale = norms.average()
            if (scale <= 1e-9) return null
            // Forward (canonical +z) and up (canonical +y) directions of the face, in camera space.
            val forwardX = at(0, 2) / scale
            val forwardY = at(1, 2) / scale
            val forwardZ = at(2, 2) / scale
            val upX = at(0, 1) / scale
            val upY = at(1, 1) / scale
            val eyeX = at(0, 1) * MID_EYE_Y + at(0, 2) * MID_EYE_Z + at(0, 3)
            val eyeY = at(1, 1) * MID_EYE_Y + at(1, 2) * MID_EYE_Z + at(1, 3)
            val eyeZ = at(2, 1) * MID_EYE_Y + at(2, 2) * MID_EYE_Z + at(2, 3)
            return HeadPose(
                yaw = atan2(forwardX, forwardZ),
                pitch = atan2(forwardY, hypot(forwardX, forwardZ)),
                roll = atan2(upX, upY),
                scale = scale,
                translationXCm = at(0, 3),
                translationYCm = at(1, 3),
                translationZCm = at(2, 3),
                eyeDistanceCm = sqrt(eyeX * eyeX + eyeY * eyeY + eyeZ * eyeZ),
            )
        }
    }
}

/**
 * Turns one face observation into [GazeFeatures] (ARCHITECTURE §8). Pure; no state.
 *
 * Landmark x and y are scaled to pixels of the analysed image before any distance is taken,
 * because MediaPipe normalises them separately by the image's width and height.
 */
object FeatureExtractor {

    /** An eye narrower than this many pixels cannot be measured. */
    private const val MIN_EYE_WIDTH_PX = 1.0

    private class Eye(val u: Double, val v: Double, val ringU: Double, val ringV: Double, val openness: Double)

    /**
     * The features of [face] in an image of [imageWidth] × [imageHeight] pixels, or null when an
     * eye cannot be measured.
     */
    fun extract(face: FaceObservation, imageWidth: Int, imageHeight: Int, timestampNanos: Long): GazeFeatures? {
        require(imageWidth > 0 && imageHeight > 0) { "The image size must be positive" }
        val w = imageWidth.toDouble()
        val h = imageHeight.toDouble()
        val right = eye(
            face, w, h,
            corners = FaceMeshTopology.RIGHT_EYE_OUTER_CORNER to FaceMeshTopology.RIGHT_EYE_INNER_CORNER,
            centre = FaceMeshTopology.RIGHT_IRIS_CENTRE,
            ring = FaceMeshTopology.RIGHT_IRIS_RING,
            lids = FaceMeshTopology.RIGHT_EYE_LID_PAIRS,
        ) ?: return null
        val left = eye(
            face, w, h,
            corners = FaceMeshTopology.LEFT_EYE_INNER_CORNER to FaceMeshTopology.LEFT_EYE_OUTER_CORNER,
            centre = FaceMeshTopology.LEFT_IRIS_CENTRE,
            ring = FaceMeshTopology.LEFT_IRIS_RING,
            lids = FaceMeshTopology.LEFT_EYE_LID_PAIRS,
        ) ?: return null
        val pose = face.transformMatrix?.let(HeadPose::fromMatrix)
        val cornerIndices = listOf(
            FaceMeshTopology.RIGHT_EYE_OUTER_CORNER,
            FaceMeshTopology.RIGHT_EYE_INNER_CORNER,
            FaceMeshTopology.LEFT_EYE_INNER_CORNER,
            FaceMeshTopology.LEFT_EYE_OUTER_CORNER,
        )
        val midX = cornerIndices.sumOf { face.x(it).toDouble() } / cornerIndices.size
        val midY = cornerIndices.sumOf { face.y(it).toDouble() } / cornerIndices.size
        val features = GazeFeatures(
            timestampNanos = timestampNanos,
            centreU = (right.u + left.u) / 2.0,
            centreV = (right.v + left.v) / 2.0,
            ringU = (right.ringU + left.ringU) / 2.0,
            ringV = (right.ringV + left.ringV) / 2.0,
            openness = (right.openness + left.openness) / 2.0,
            headYaw = pose?.yaw ?: Double.NaN,
            headPitch = pose?.pitch ?: Double.NaN,
            headRoll = pose?.roll ?: Double.NaN,
            viewingDistanceCm = pose?.eyeDistanceCm ?: Double.NaN,
            faceX = midX - 0.5,
            faceY = midY - 0.5,
        )
        val values = listOf(features.centreU, features.centreV, features.ringU, features.ringV, features.openness, features.faceX, features.faceY)
        return features.takeIf { values.all(Double::isFinite) }
    }

    private fun eye(
        face: FaceObservation,
        w: Double,
        h: Double,
        corners: Pair<Int, Int>,
        centre: Int,
        ring: List<Int>,
        lids: List<Pair<Int, Int>>,
    ): Eye? {
        // Order the corners from the image's left to its right, so both eyes share one frame.
        val (first, second) = if (face.x(corners.first) <= face.x(corners.second)) corners else corners.second to corners.first
        val ax = face.x(first) * w
        val ay = face.y(first) * h
        val bx = face.x(second) * w
        val by = face.y(second) * h
        val width = hypot(bx - ax, by - ay)
        if (!(width >= MIN_EYE_WIDTH_PX)) return null
        val ex = (bx - ax) / width
        val ey = (by - ay) / width
        // The perpendicular axis points to the image's bottom when the eye line is level.
        val nx = -ey
        val ny = ex
        val cx = (ax + bx) / 2.0
        val cy = (ay + by) / 2.0
        fun u(px: Double, py: Double) = ((px - cx) * ex + (py - cy) * ey) / width
        fun v(px: Double, py: Double) = ((px - cx) * nx + (py - cy) * ny) / width
        val irisX = face.x(centre) * w
        val irisY = face.y(centre) * h
        val ringX = ring.sumOf { face.x(it) * w } / ring.size
        val ringY = ring.sumOf { face.y(it) * h } / ring.size
        val opening = lids.sumOf { (upper, lower) ->
            hypot((face.x(upper) - face.x(lower)) * w, (face.y(upper) - face.y(lower)) * h)
        } / lids.size
        return Eye(u(irisX, irisY), v(irisX, irisY), u(ringX, ringY), v(ringX, ringY), opening / width)
    }
}
