package eyeaccess.core.engine.gaze

import eyeaccess.core.model.Bounds
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** TP-UNIT-13 (head control, ADR-037) and TP-UNIT-14 (drift correction, ADR-038). */
class HeadControlAndDriftTest {

    private val screen = GazeFixtures.SCREEN // 1000 × 2000 px, 100 px per cm
    private val range = Math.toRadians(15.0)

    private fun headFrame(t: Long, yaw: Double, pitch: Double) =
        GazeFrame(t, TrackingState.TRACKING, GazeFixtures.features(0.0, 0.0, t = t, yaw = yaw, pitch = pitch))

    @Test
    fun theNeutralPosePointsAtTheMiddleAndTheRangeReachesTheEdges() {
        val pointer = HeadPointer(HeadPointerSettings(HeadCentre(0.05, -0.02), rangeDegrees = 15.0), screen)
        assertEquals(ScreenPoint(500f, 1000f), pointer.map(0.05, -0.02))
        // Turning to the person's left (towards the image's right, positive yaw) moves the pointer left.
        assertEquals(0f, pointer.map(0.05 + range, -0.02).x, 0.5f)
        assertEquals(999f, pointer.map(0.05 - range, -0.02).x, 0.5f)
        // Turning up (positive pitch) moves it up; beyond the range it stays on the screen.
        assertEquals(500f, pointer.map(0.05, -0.02 + range / 2).y, 0.5f)
        assertEquals(1999f, pointer.map(0.05, -0.02 - 2 * range).y, 0.5f)
    }

    @Test
    fun headSamplesAreMarkedAsHeadControlAndFreezeWithoutAPose() {
        val pointer = HeadPointer(HeadPointerSettings(HeadCentre(0.0, 0.0), rangeDegrees = 15.0), screen)
        val step = pointer.onFrame(headFrame(1_000L, 0.0, 0.0))
        assertEquals(InputKind.HEAD_POINTER, step.sample.inputKind)
        assertEquals(ScreenPoint(500f, 1000f), step.sample.point)

        val noPose = pointer.onFrame(GazeFrame(2_000L, TrackingState.TRACKING, GazeFixtures.features(0.0, 0.0, t = 2_000L)))
        assertNull(noPose.sample.point)
        assertEquals(TrackingState.TRACKING, noPose.sample.state)

        val lost = pointer.onFrame(GazeFrame(3_000L, TrackingState.FACE_LOST, null))
        assertEquals(TrackingState.FACE_LOST, lost.sample.state)
        assertEquals(InputKind.HEAD_POINTER, lost.sample.inputKind)
    }

    @Test
    fun theFilterSmoothsHeadTremor() {
        val pointer = HeadPointer(HeadPointerSettings(HeadCentre(0.0, 0.0), rangeDegrees = 15.0), screen)
        val random = Random(7)
        val rawSpread = mutableListOf<Float>()
        val filteredSpread = mutableListOf<Float>()
        for (i in 0 until 120) {
            val t = i * 33_000_000L
            val step = pointer.onFrame(headFrame(t, Math.toRadians(1.0) * GazeFixtures.gaussian(random), 0.0))
            if (i >= 30) {
                rawSpread += abs(step.raw!!.x - 500f)
                filteredSpread += abs(step.filtered!!.x - 500f)
            }
        }
        assertTrue(filteredSpread.average() < rawSpread.average() / 2)
    }

    @Test
    fun theNeutralPoseIsTheMedianOfTwoStillSeconds() {
        val capture = HeadCentreCapture()
        var result: HeadCentreCapture.Progress = HeadCentreCapture.Progress.Collecting(0f)
        var t = 0L
        val random = Random(3)
        while (result !is HeadCentreCapture.Progress.Done) {
            result = capture.onFrame(headFrame(t, 0.1 + 0.005 * GazeFixtures.gaussian(random), -0.05 + 0.005 * GazeFixtures.gaussian(random)))
            t += 33_000_000L
            check(t < 3_000_000_000L) { "No neutral pose after 3 s" }
        }
        assertEquals(0.1, result.centre.yawRadians, 0.005)
        assertEquals(-0.05, result.centre.pitchRadians, 0.005)
        assertTrue(t >= 2_000_000_000L)
    }

    @Test
    fun movingTheHeadOrLosingTheFaceStartsTheCaptureAgain() {
        val capture = HeadCentreCapture()
        var t = 0L
        var last: HeadCentreCapture.Progress? = null
        while (t <= 2_100_000_000L) {
            // A slow 20-degree sweep: far more than 2 degrees of spread.
            last = capture.onFrame(headFrame(t, Math.toRadians(20.0) * t / 2_000_000_000.0, 0.0))
            if (last == HeadCentreCapture.Progress.KeepStill) break
            t += 33_000_000L
        }
        assertEquals(HeadCentreCapture.Progress.KeepStill, last)

        capture.onFrame(headFrame(0L, 0.0, 0.0))
        val halfway = capture.onFrame(headFrame(1_000_000_000L, 0.0, 0.0)) as HeadCentreCapture.Progress.Collecting
        assertEquals(0.5f, halfway.fraction, 0.01f)
        assertEquals(HeadCentreCapture.Progress.Collecting(0f), capture.onFrame(GazeFrame(1_100_000_000L, TrackingState.FACE_LOST, null)))
    }

    @Test
    fun driftCorrectionLearnsAFractionOfTheErrorWithinItsLimits() {
        val drift = DriftCorrector(screen)
        // A 1 cm target whose centre is 1 cm right of and 0.5 cm below the mean pointer.
        val target = Bounds(550f, 1000f, 650f, 1100f)
        assertTrue(drift.onSelection(ScreenPoint(500f, 1000f), target))
        assertEquals(ScreenPoint(20f, 10f), drift.offset)
        assertEquals(ScreenPoint(520f, 1010f), drift.apply(ScreenPoint(500f, 1000f)))
        // Many selections converge but never beyond the 1.5 cm limit.
        repeat(100) { drift.onSelection(ScreenPoint(300f, 1000f), Bounds(500f, 1000f, 600f, 1100f)) }
        assertEquals(150f, drift.offset.x, 0.01f)
        // The corrected point stays on the screen.
        assertEquals(999f, drift.apply(ScreenPoint(990f, 10f)).x, 0.01f)
        drift.reset()
        assertEquals(ScreenPoint(0f, 0f), drift.offset)
    }

    @Test
    fun driftCorrectionIgnoresLargeTargetsOnTheirLongAxisAndImplausibleErrors() {
        val drift = DriftCorrector(screen)
        // A 9 cm wide, 1 cm tall bar: only the vertical error teaches.
        assertTrue(drift.onSelection(ScreenPoint(100f, 950f), Bounds(0f, 1000f, 900f, 1100f)))
        assertEquals(0f, drift.offset.x, 0.001f)
        assertEquals(20f, drift.offset.y, 0.001f)
        // A 4 cm error: the person probably looked elsewhere.
        assertFalse(drift.onSelection(ScreenPoint(100f, 100f), Bounds(450f, 450f, 550f, 550f)))
    }

    @Test
    fun onSyntheticTracesDriftCorrectionHalvesAConstantOffsetWithinTenSelections() {
        // The pointer lands 0.7 cm left of where the person looks, with 0.3 cm of noise. Targets
        // are 1.5 cm keys; a selection happens only when the corrected pointer lands on the key.
        val drift = DriftCorrector(screen)
        val random = Random(11)
        val errors = mutableListOf<Double>()
        var selections = 0
        var attempts = 0
        while (selections < 10) {
            check(++attempts < 1_000) { "Too few selections: $selections" }
            val cx = 200f + random.nextInt(600)
            val cy = 200f + random.nextInt(1600)
            val key = Bounds(cx - 75f, cy - 75f, cx + 75f, cy + 75f)
            val points = (0 until 15).map {
                drift.apply(ScreenPoint((cx - 70f + 30f * GazeFixtures.gaussian(random)).toFloat(), (cy + 30f * GazeFixtures.gaussian(random)).toFloat()))
            }
            val mean = ScreenPoint(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat())
            if (!key.expandedBy(16f).contains(mean)) continue
            errors += (cx - mean.x).toDouble()
            drift.onSelection(mean, key)
            selections++
        }
        assertTrue("first ${errors.first()}, last ${errors.last()}", abs(errors.last()) < abs(errors.first()) / 2)
    }
}
