package eyeaccess.core.engine.gaze

import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.Bounds
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.FaceTracker
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.ProcessingDelegate
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackedFrame
import eyeaccess.core.model.TrackingDiagnostics
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.TrackingStatus
import eyeaccess.core.model.ValidationSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The gaze port over a scripted face tracker (no camera; inputs are hand-built landmarks). */
class FaceGazeTrackerTest {

    private class ScriptedFaceTracker : FaceTracker {
        override val status = MutableStateFlow(TrackingStatus(TrackingState.TRACKING))
        override val frames = MutableStateFlow<TrackedFrame?>(null)
        override val diagnostics = MutableStateFlow<TrackingDiagnostics?>(null)
        override val preferredDelegate = MutableStateFlow(ProcessingDelegate.GPU)
        override fun setPreferredDelegate(delegate: ProcessingDelegate) = Unit
        override fun resetDiagnostics() = Unit
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val faces = ScriptedFaceTracker()
    private val tracker = FaceGazeTracker(faces, scope)

    @After
    fun tearDown() = scope.cancel()

    /** x = 500 + 1000 u, y = 1000 + 1000 v on the 1000 × 2000 px fixture screen. */
    private val profile = CalibrationProfile(
        GazeFixtures.SCREEN,
        GazeModel(
            IrisPoint.CENTRE,
            AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), listOf(500.0, 1000.0, 0.0), 0.0),
            AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), listOf(1000.0, 0.0, 1000.0), 0.0),
        ),
        0.15,
        ValidationSummary(12, 12, 0.5, 0.5, null, null, 0.1, 0.2, null, 0.0, null, List(9) { null }, 1.4),
        0L,
        "test",
    )

    private fun frame(t: Long, withFace: Boolean = true) =
        TrackedFrame(t, 640, 480, 0.5f, null, if (withFace) GazeFixtures.face() else null)

    private fun <T> await(flow: kotlinx.coroutines.flow.Flow<T>, predicate: (T) -> Boolean): T =
        runBlocking { withTimeout(5_000) { flow.first(predicate) } }

    @Test
    fun withoutAProfileThereAreFeaturesButNoPointer() {
        faces.frames.value = frame(1_000)
        val gazeFrame = await(tracker.frames) { it?.timestampNanos == 1_000L }!!
        assertEquals(0.1, gazeFrame.features!!.centreU, 1e-5)
        assertNull(tracker.samples.value)
    }

    @Test
    fun withAProfileFramesBecomePointerSamples() {
        tracker.setProfile(profile)
        faces.frames.value = frame(2_000)
        val sample = await(tracker.samples) { it?.timestampNanos == 2_000L }!!
        assertEquals(600f, sample.point!!.x, 0.5f)
        assertEquals(1075f, sample.point!!.y, 0.5f)
        assertEquals(TrackingState.TRACKING, sample.state)

        faces.frames.value = frame(3_000, withFace = false)
        val lost = await(tracker.samples) { it?.timestampNanos == 3_000L }!!
        assertNull(lost.point)
        assertEquals(TrackingState.FACE_LOST, lost.state)

        faces.status.value = TrackingStatus(TrackingState.STOPPED)
        val stopped = await(tracker.samples) { it?.state == TrackingState.STOPPED }!!
        assertNull(stopped.point)
        assertTrue(tracker.activeProfile.value === profile)
    }

    /** A face looking straight at the camera from 50 cm: yaw and pitch 0. */
    private val straightAhead = FloatArray(16).also { m ->
        m[0] = 1f
        m[5] = 1f
        m[10] = 1f
        m[14] = -50f
        m[15] = 1f
    }

    @Test
    fun headControlNeedsANeutralPoseAndIsNeverEyeGaze() {
        tracker.setProfile(profile)
        tracker.setPointer(PointerConfig.Head(centre = null, rangeDegrees = 15, screen = GazeFixtures.SCREEN))
        faces.frames.value = TrackedFrame(7_000, 640, 480, 0.5f, null, GazeFixtures.face(matrix = straightAhead))
        await(tracker.frames) { it?.timestampNanos == 7_000L }
        assertNull(tracker.samples.value)

        // The neutral pose is 0.1 rad to the image's right, so looking straight ahead points right of the middle.
        tracker.setPointer(PointerConfig.Head(HeadCentre(0.1, 0.0), rangeDegrees = 15, screen = GazeFixtures.SCREEN))
        faces.frames.value = TrackedFrame(8_000, 640, 480, 0.5f, null, GazeFixtures.face(matrix = straightAhead))
        val sample = await(tracker.samples) { it?.timestampNanos == 8_000L }!!
        assertEquals(InputKind.HEAD_POINTER, sample.inputKind)
        assertEquals(1000f * (0.5f + 0.5f * 0.1f / Math.toRadians(15.0).toFloat()), sample.point!!.x, 1f)
        assertEquals(1000f, sample.point!!.y, 1f)
    }

    @Test
    fun framesKeepOnlyTheGestureBlendshapes() {
        val scores = mapOf("jawOpen" to 0.8f, "eyeBlinkLeft" to 0.1f, "cheekPuff" to 0.4f, "_neutral" to 0.2f)
        faces.frames.value = TrackedFrame(9_000, 640, 480, 0.5f, null, GazeFixtures.face(blendshapes = scores))
        val frame = await(tracker.frames) { it?.timestampNanos == 9_000L }!!
        assertEquals(mapOf("jawOpen" to 0.8f, "eyeBlinkLeft" to 0.1f), frame.blendshapes)
    }

    @Test
    fun driftCorrectionMovesTheEyePointerOnlyWhileOn() {
        tracker.setProfile(profile)
        faces.frames.value = frame(10_000)
        assertEquals(600f, await(tracker.samples) { it?.timestampNanos == 10_000L }!!.point!!.x, 0.5f)
        // A selection of a 1 cm target 1 cm to the right of the pointer, while correction is off: ignored.
        val pxPerCm = GazeFixtures.SCREEN.pixelsPerCm.toFloat()
        val target = Bounds(600f + pxPerCm / 2, 1075f - pxPerCm / 2, 600f + 1.5f * pxPerCm, 1075f + pxPerCm / 2)
        tracker.reportSelection(ScreenPoint(600f, 1075f), target)
        faces.frames.value = frame(11_000)
        assertEquals(600f, await(tracker.samples) { it?.timestampNanos == 11_000L }!!.point!!.x, 0.5f)

        tracker.setDriftCorrection(true)
        tracker.reportSelection(ScreenPoint(600f, 1075f), target)
        faces.frames.value = frame(12_000)
        // 20% of the 1 cm error.
        assertEquals(600f + 0.2f * pxPerCm, await(tracker.samples) { it?.timestampNanos == 12_000L }!!.point!!.x, 0.5f)

        tracker.setDriftCorrection(false)
        faces.frames.value = frame(13_000)
        assertEquals(600f, await(tracker.samples) { it?.timestampNanos == 13_000L }!!.point!!.x, 0.5f)
    }

    @Test
    fun afterAStopTheNextSessionMayStartItsClockAgain() {
        tracker.setProfile(profile)
        faces.frames.value = frame(5_000)
        await(tracker.samples) { it?.timestampNanos == 5_000L }
        faces.status.value = TrackingStatus(TrackingState.STOPPED)
        val stopped = await(tracker.samples) { it?.state == TrackingState.STOPPED }!!
        assertEquals(5_000L, stopped.timestampNanos)

        faces.status.value = TrackingStatus(TrackingState.TRACKING)
        faces.frames.value = frame(1_000) // earlier than the last frame of the previous session
        val restarted = await(tracker.samples) { it?.timestampNanos == 1_000L }!!
        assertEquals(TrackingState.TRACKING, restarted.state)
    }
}
