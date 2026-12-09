package eyeaccess.core.engine.tracking

import eyeaccess.core.model.FACE_LANDMARK_COUNT
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.TrackedFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** The positioning guide's advice (Phase 2 positioning screen). */
class PositioningAssessorTest {

    /**
     * A synthetic face: every landmark spread over a box of [width] x [height] (normalised)
     * centred at ([cx], [cy]), with the outer eye corners on a line rotated by [rollDegrees]
     * in pixel space. The image is 480 x 640 (portrait).
     */
    private fun face(
        cx: Float = 0.5f,
        cy: Float = 0.5f,
        width: Float = 0.45f,
        height: Float = 0.45f,
        rollDegrees: Double = 0.0,
        imageWidth: Int = 480,
        imageHeight: Int = 640,
    ): FaceObservation {
        val values = FloatArray(FACE_LANDMARK_COUNT * 3)
        for (i in 0 until FACE_LANDMARK_COUNT) {
            // Spread points over the box: the corners included.
            val u = (i % 2).toFloat()
            val v = ((i / 2) % 2).toFloat()
            values[3 * i] = cx - width / 2 + u * width
            values[3 * i + 1] = cy - height / 2 + v * height
        }
        // Outer eye corners 120 px apart in pixel space, rotated by the roll.
        val halfPx = 60.0
        val radians = Math.toRadians(rollDegrees)
        val dxPx = halfPx * cos(radians)
        val dyPx = halfPx * sin(radians)
        fun put(index: Int, xPx: Double, yPx: Double) {
            values[3 * index] = (cx + xPx / imageWidth).toFloat()
            values[3 * index + 1] = (cy - height / 4 + yPx / imageHeight).toFloat()
        }
        put(FaceMeshTopology.LEFT_EYE_OUTER_CORNER, dxPx, dyPx)
        put(FaceMeshTopology.RIGHT_EYE_OUTER_CORNER, -dxPx, -dyPx)
        return FaceObservation(values, emptyMap(), null)
    }

    private fun frame(face: FaceObservation?, sceneLuma: Float = 120f, faceLuma: Float? = if (face != null) 130f else null) =
        TrackedFrame(0L, 480, 640, sceneLuma, faceLuma, face)

    @Test
    fun aCentredLevelWellLitFaceAtGoodDistanceIsReady() {
        val report = PositioningAssessor.assess(frame(face()))
        assertTrue(report.faceFound)
        assertEquals(DistanceAdvice.GOOD, report.distance)
        assertEquals(PlacementAdvice.CENTRED, report.placement)
        assertEquals(RollAdvice.LEVEL, report.roll)
        assertEquals(LightAdvice.GOOD, report.light)
        assertTrue(report.ready)
        assertEquals(0.45f, report.faceWidthFraction!!, 1e-4f)
    }

    @Test
    fun withoutAFaceOnlyTheLightIsKnown() {
        val report = PositioningAssessor.assess(frame(null, sceneLuma = 30f))
        assertFalse(report.faceFound)
        assertNull(report.distance)
        assertNull(report.placement)
        assertNull(report.roll)
        assertEquals(LightAdvice.TOO_DARK, report.light)
        assertFalse(report.ready)
    }

    @Test
    fun distanceFollowsTheFaceWidth() {
        assertEquals(DistanceAdvice.MOVE_CLOSER, PositioningAssessor.assess(frame(face(width = 0.2f))).distance)
        assertEquals(DistanceAdvice.MOVE_BACK, PositioningAssessor.assess(frame(face(width = 0.8f))).distance)
    }

    @Test
    fun placementIsDescribedAsSeenInTheMirroredPreview() {
        // Face on the image's left: the mirrored preview shows it near the right edge.
        val left = PositioningAssessor.assess(frame(face(cx = 0.2f)))
        assertEquals(PlacementAdvice.NEAR_RIGHT_EDGE, left.placement)
        // Without mirroring the same face is near the left edge.
        val unmirrored = PositioningAssessor.assess(frame(face(cx = 0.2f)), mirroredPreview = false)
        assertEquals(PlacementAdvice.NEAR_LEFT_EDGE, unmirrored.placement)
        assertEquals(PlacementAdvice.NEAR_TOP, PositioningAssessor.assess(frame(face(cy = 0.2f))).placement)
        assertEquals(PlacementAdvice.NEAR_BOTTOM, PositioningAssessor.assess(frame(face(cy = 0.8f))).placement)
    }

    @Test
    fun rollIsMeasuredInPixelSpaceAndFoldedIntoPlusMinus90() {
        for (degrees in listOf(-30.0, -5.0, 0.0, 7.0, 25.0)) {
            val roll = PositioningAssessor.rollDegrees(face(rollDegrees = degrees), 480, 640)
            assertEquals("roll $degrees", degrees, roll.toDouble(), 0.5)
        }
        // Swapping which corner is "left" gives the same answer.
        val swapped = face(rollDegrees = 180.0 + 12.0)
        assertEquals(12.0, PositioningAssessor.rollDegrees(swapped, 480, 640).toDouble(), 0.5)
    }

    @Test
    fun rollBeyondTheLimitIsTilted() {
        assertEquals(RollAdvice.LEVEL, PositioningAssessor.assess(frame(face(rollDegrees = 8.0))).roll)
        assertEquals(RollAdvice.TILTED, PositioningAssessor.assess(frame(face(rollDegrees = 15.0))).roll)
    }

    @Test
    fun lightAdvice() {
        assertEquals(LightAdvice.TOO_DARK, PositioningAssessor.assess(frame(face(), sceneLuma = 60f, faceLuma = 40f)).light)
        assertEquals(LightAdvice.TOO_BRIGHT, PositioningAssessor.assess(frame(face(), sceneLuma = 240f, faceLuma = 235f)).light)
        assertEquals(LightAdvice.BACKLIT, PositioningAssessor.assess(frame(face(), sceneLuma = 200f, faceLuma = 110f)).light)
        assertEquals(LightAdvice.GOOD, PositioningAssessor.assess(frame(face(), sceneLuma = 140f, faceLuma = 120f)).light)
    }

    @Test
    fun boundingBoxIsClampedToTheImage() {
        val box = PositioningAssessor.boundingBox(face(cx = 0.05f, width = 0.4f))
        assertEquals(0f, box.left, 0f)
    }
}
