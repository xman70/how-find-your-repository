package eyeaccess.core.engine.gaze

import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.FaceTracker
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.ProcessingDelegate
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
