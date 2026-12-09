package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.tracking.FaceMeshTopology as T
import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.FACE_LANDMARK_COUNT
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Head pose, feature extraction, blink gating and the pointer, on hand-built inputs. */
class FeaturesAndPointerTest {

    /** Column-major 4×4 matrix s·R plus translation t, as MediaPipe lays it out. */
    private fun matrix(r: Array<DoubleArray>, t: DoubleArray = doubleArrayOf(0.0, 0.0, -50.0), s: Double = 1.0): FloatArray {
        val m = FloatArray(16)
        for (row in 0..2) for (column in 0..2) m[4 * column + row] = (s * r[row][column]).toFloat()
        for (row in 0..2) m[12 + row] = t[row].toFloat()
        m[15] = 1f
        return m
    }

    private fun rotY(a: Double) = arrayOf(doubleArrayOf(cos(a), 0.0, sin(a)), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(-sin(a), 0.0, cos(a)))
    private fun rotX(a: Double) = arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, cos(a), -sin(a)), doubleArrayOf(0.0, sin(a), cos(a)))
    private fun rotZ(a: Double) = arrayOf(doubleArrayOf(cos(a), -sin(a), 0.0), doubleArrayOf(sin(a), cos(a), 0.0), doubleArrayOf(0.0, 0.0, 1.0))

    @Test
    fun headPoseFollowsTheDocumentedConventions() {
        val a = Math.toRadians(20.0)
        val yawOnly = HeadPose.fromMatrix(matrix(rotY(a)))!!
        assertEquals(a, yawOnly.yaw, 1e-6)
        assertEquals(0.0, yawOnly.pitch, 1e-6)
        assertEquals(0.0, yawOnly.roll, 1e-6)
        assertEquals(-a, HeadPose.fromMatrix(matrix(rotX(a)))!!.pitch, 1e-6)
        assertEquals(-a, HeadPose.fromMatrix(matrix(rotZ(a)))!!.roll, 1e-6)

        val still = HeadPose.fromMatrix(matrix(rotY(0.0), s = 2.0))!!
        assertEquals(2.0, still.scale, 1e-6)
        assertEquals(-50.0, still.translationZCm, 1e-6)
        // Mid-eye point of the canonical face, scaled by 2 and moved 50 cm away.
        assertEquals(hypot(2 * 2.6246, 2 * 3.4657 - 50.0), still.eyeDistanceCm, 1e-4)
        assertNull(HeadPose.fromMatrix(FloatArray(16)))
        assertNull(HeadPose.fromMatrix(FloatArray(15)))
    }

    private fun face(swapCorners: Boolean = false, matrix: FloatArray? = null): FaceObservation {
        val values = FloatArray(FACE_LANDMARK_COUNT * 3) { 0.5f }
        fun set(index: Int, x: Double, y: Double) {
            values[3 * index] = x.toFloat()
            values[3 * index + 1] = y.toFloat()
        }
        fun eye(outer: Int, inner: Int, centre: Int, ring: List<Int>, lids: List<Pair<Int, Int>>, x0: Double) {
            set(if (swapCorners) inner else outer, x0, 0.5)
            set(if (swapCorners) outer else inner, x0 + 0.1, 0.5)
            set(centre, x0 + 0.06, 0.51)
            ring.forEachIndexed { k, index ->
                val (dx, dy) = listOf(0.01 to 0.0, 0.0 to 0.01, -0.01 to 0.0, 0.0 to -0.01)[k]
                set(index, x0 + 0.06 + dx, 0.51 + dy)
            }
            lids.forEach { (upper, lower) -> set(upper, x0 + 0.05, 0.49); set(lower, x0 + 0.05, 0.51) }
        }
        eye(T.RIGHT_EYE_OUTER_CORNER, T.RIGHT_EYE_INNER_CORNER, T.RIGHT_IRIS_CENTRE, T.RIGHT_IRIS_RING, T.RIGHT_EYE_LID_PAIRS, 0.3)
        eye(T.LEFT_EYE_INNER_CORNER, T.LEFT_EYE_OUTER_CORNER, T.LEFT_IRIS_CENTRE, T.LEFT_IRIS_RING, T.LEFT_EYE_LID_PAIRS, 0.6)
        return FaceObservation(values, emptyMap(), matrix)
    }

    @Test
    fun extractsIrisPositionInEyeWidthsAndOpenness() {
        // 640 × 480 image: eye width 64 px; iris 6.4 px right of and 4.8 px below the eye's centre.
        for (swap in listOf(false, true)) {
            val f = FeatureExtractor.extract(face(swap), 640, 480, 7L)!!
            assertEquals(0.1, f.centreU, 1e-5)
            assertEquals(0.075, f.centreV, 1e-5)
            assertEquals(f.centreU, f.ringU, 1e-5)
            assertEquals(f.centreV, f.ringV, 1e-5)
            assertEquals(0.15, f.openness, 1e-5)
            assertEquals(0.0, f.faceX, 1e-6)
            assertFalse(f.hasHeadPose)
            assertEquals(7L, f.timestampNanos)
        }
        val posed = FeatureExtractor.extract(face(matrix = matrix(rotY(0.1))), 640, 480, 0L)!!
        assertTrue(posed.hasHeadPose)
        assertEquals(0.1, posed.headYaw, 1e-6)
        assertTrue(posed.viewingDistanceCm in 40.0..50.0)
    }

    @Test
    fun blinkGateClosesBelowHalfAndReopensAfterAHold() {
        val gate = BlinkGate()
        val ms = 1_000_000L
        assertTrue(gate.eyesOpen(0.30, 0.3, 0))
        assertFalse(gate.eyesOpen(0.14, 0.3, 10 * ms)) // 0.47 of baseline: closed
        assertFalse(gate.eyesOpen(0.20, 0.3, 20 * ms)) // 0.67: hold starts
        assertFalse(gate.eyesOpen(0.18, 0.3, 60 * ms)) // 0.60: hold broken
        assertFalse(gate.eyesOpen(0.20, 0.3, 70 * ms)) // hold restarts
        assertFalse(gate.eyesOpen(0.20, 0.3, 160 * ms))
        assertTrue(gate.eyesOpen(0.20, 0.3, 170 * ms)) // held for 100 ms
        assertTrue(gate.eyesOpen(0.16, 0.3, 180 * ms)) // 0.53: still open (hysteresis)
    }

    /** x = 500 + 1000 u and y = 1000 + 1000 v, on the 1000 × 2000 px fixture screen. */
    private val model = GazeModel(
        IrisPoint.CENTRE,
        AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), listOf(500.0, 1000.0, 0.0), 0.0),
        AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), listOf(1000.0, 0.0, 1000.0), 0.0),
    )

    @Test
    fun pointerMapsFiltersGatesAndClamps() {
        val pointer = GazePointer(model, 0.3, GazeFixtures.SCREEN)
        val frame = 33_000_000L
        fun step(i: Int, u: Double, v: Double, openness: Double = 0.3, state: TrackingState = TrackingState.TRACKING, face: Boolean = true) =
            pointer.onFrame(GazeFrame(i * frame, state, if (face) GazeFixtures.features(u, v, t = i * frame, openness = openness) else null))

        val first = step(0, 0.1, 0.2)
        assertEquals(600f, first.filtered!!.x, 0.01f)
        assertEquals(1200f, first.filtered!!.y, 0.01f)
        assertEquals(TrackingState.TRACKING, first.sample.state)
        assertEquals(1f, first.sample.confidence)

        val blink = step(1, 0.1, 0.2, openness = 0.1)
        assertNull(blink.sample.point)
        assertEquals(TrackingState.TRACKING, blink.sample.state)

        val lost = step(2, 0.0, 0.0, face = false)
        assertNull(lost.sample.point)
        assertEquals(TrackingState.FACE_LOST, lost.sample.state)
        assertEquals(0f, lost.sample.confidence)

        // After the face returns the filter starts afresh, and points stay inside the window.
        val far = step(10, 10.0, -10.0)
        assertNotNull(far.filtered)
        assertEquals(999f, far.filtered!!.x, 0.01f) // the last pixel column
        assertEquals(0f, far.filtered!!.y, 0.01f)
        assertEquals(TrackingState.PAUSED_BY_USER, step(11, 0.0, 0.0, state = TrackingState.PAUSED_BY_USER).sample.state)
    }
}
