package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.tracking.FaceMeshTopology as T
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.FACE_LANDMARK_COUNT
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.GazeFeatures
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import kotlin.random.Random

/** Shared synthetic fixtures. They exercise the maths only; they are not gaze data. */
internal object GazeFixtures {

    /** 1000 × 2000 px at 254 ppi: exactly 100 px per cm. */
    val SCREEN = ScreenGeometry(1000, 2000, 254.0, DisplayRotation.ROTATION_0)

    fun features(
        u: Double,
        v: Double,
        t: Long = 0L,
        openness: Double = 0.3,
        ringU: Double = u,
        ringV: Double = v,
        yaw: Double = Double.NaN,
        pitch: Double = Double.NaN,
        distanceCm: Double = 40.0,
    ) = GazeFeatures(t, u, v, ringU, ringV, openness, yaw, pitch, Double.NaN, distanceCm, 0.0, 0.0)

    /**
     * Calibration samples for the 9-point layout from a known mapping (u, v) ↦ screen point.
     * The inverse is found by sampling eye features on a grid around each target: [mapping] is
     * applied to (u, v) = the target's fractions shifted to −0.2..0.2, plus Gaussian [noise].
     */
    fun calibrationSamples(
        perTarget: Int,
        noise: Double,
        seed: Int = 1,
        layout: List<TargetPoint> = TargetLayouts.CALIBRATION,
        mapping: (Double, Double) -> ScreenPoint,
    ): List<CalibrationSample> {
        val random = Random(seed)
        return layout.flatMapIndexed { index, target ->
            val u = (target.fx - 0.5) * 0.4
            val v = (target.fy - 0.5) * 0.4
            val point = mapping(u, v)
            (0 until perTarget).map { k ->
                CalibrationSample(index, point, features(u + gaussian(random) * noise, v + gaussian(random) * noise, t = k.toLong()))
            }
        }
    }

    fun gaussian(random: Random): Double {
        // Box–Muller transform.
        val a = random.nextDouble().coerceAtLeast(1e-12)
        val b = random.nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(a)) * kotlin.math.cos(2.0 * Math.PI * b)
    }

    /** A face whose eyes are 64 px wide in a 640 × 480 image, irises 0.1 eye widths right and 0.075 down. */
    fun face(swapCorners: Boolean = false, matrix: FloatArray? = null, blendshapes: Map<String, Float> = emptyMap()): FaceObservation {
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
        return FaceObservation(values, blendshapes, matrix)
    }
}
