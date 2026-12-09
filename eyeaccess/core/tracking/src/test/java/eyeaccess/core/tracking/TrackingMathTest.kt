package eyeaccess.core.tracking

import androidx.camera.core.CameraState
import eyeaccess.core.engine.tracking.NormalizedBox
import eyeaccess.core.model.ThermalLevel
import eyeaccess.core.model.TrackingProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingMathTest {

    @Test
    fun lumaUsesRec601Weights() {
        assertEquals(0f, lumaOf(0xFF000000.toInt()), 1e-3f)
        assertEquals(255f, lumaOf(0xFFFFFFFF.toInt()), 1e-2f)
        assertEquals(0.299f * 255, lumaOf(0xFFFF0000.toInt()), 1e-2f)
        assertEquals(0.587f * 255, lumaOf(0xFF00FF00.toInt()), 1e-2f)
        assertEquals(0.114f * 255, lumaOf(0xFF0000FF.toInt()), 1e-2f)
    }

    @Test
    fun lumaIgnoresAlpha() {
        assertEquals(lumaOf(0xFF808080.toInt()), lumaOf(0x00808080), 1e-4f)
    }

    @Test
    fun gridMeanAndMeanInsideABox() {
        // 4 × 2 grid: left half dark (10), right half bright (200).
        val grid = LumaGrid(4, 2, floatArrayOf(10f, 10f, 200f, 200f, 10f, 10f, 200f, 200f))
        assertEquals(105f, grid.mean(), 1e-4f)
        assertEquals(200f, grid.meanInside(NormalizedBox(0.5f, 0f, 1f, 1f)), 1e-4f)
        assertEquals(10f, grid.meanInside(NormalizedBox(0f, 0f, 0.5f, 1f)), 1e-4f)
        assertEquals(105f, grid.meanInside(NormalizedBox(0f, 0f, 1f, 1f)), 1e-4f)
    }

    @Test
    fun aBoxSmallerThanACellUsesTheCellUnderItsCentre() {
        val grid = LumaGrid(2, 1, floatArrayOf(30f, 90f))
        // Cell centres are at x = 0.25 and 0.75; this box contains neither.
        assertEquals(90f, grid.meanInside(NormalizedBox(0.55f, 0.1f, 0.6f, 0.2f)), 1e-4f)
        assertEquals(30f, grid.meanInside(NormalizedBox(0.3f, 0.1f, 0.35f, 0.2f)), 1e-4f)
    }

    @Test
    fun gridFromArgbPixels() {
        val grid = LumaGrid.fromArgb(2, 1, intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt()))
        assertEquals(0f, grid.values[0], 1e-3f)
        assertEquals(255f, grid.values[1], 1e-2f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun gridRejectsAWrongNumberOfValues() {
        LumaGrid(2, 2, FloatArray(3))
    }

    @Test
    fun millisecondTimestampsAlwaysIncrease() {
        val clock = MonotonicMillis()
        assertEquals(1_000L, clock.next(1_000_000_000L))
        // Same millisecond: the next value is one more.
        assertEquals(1_001L, clock.next(1_000_400_000L))
        // Time went back: still increasing.
        assertEquals(1_002L, clock.next(999_000_000L))
        // Later time: follows the clock again.
        assertEquals(2_000L, clock.next(2_000_000_000L))
    }

    @Test
    fun cameraErrorsMapToTheirExplanations() {
        assertEquals(TrackingProblem.CAMERA_IN_USE, cameraProblemFor(CameraState.ERROR_CAMERA_IN_USE))
        assertEquals(TrackingProblem.CAMERA_IN_USE, cameraProblemFor(CameraState.ERROR_MAX_CAMERAS_IN_USE))
        assertEquals(TrackingProblem.CAMERA_DISABLED, cameraProblemFor(CameraState.ERROR_CAMERA_DISABLED))
        assertEquals(TrackingProblem.CAMERA_DISABLED, cameraProblemFor(CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED))
        assertEquals(TrackingProblem.CAMERA_FAILED, cameraProblemFor(CameraState.ERROR_CAMERA_FATAL_ERROR))
        assertEquals(TrackingProblem.CAMERA_FAILED, cameraProblemFor(CameraState.ERROR_STREAM_CONFIG))
        assertEquals(TrackingProblem.CAMERA_FAILED, cameraProblemFor(CameraState.ERROR_OTHER_RECOVERABLE_ERROR))
        assertEquals(TrackingProblem.CAMERA_FAILED, cameraProblemFor(CameraState.ERROR_CAMERA_REMOVED))
        assertEquals(TrackingProblem.CAMERA_FAILED, cameraProblemFor(12345))
    }

    @Test
    fun thermalStatusMapsInOrderAndUnknownValuesAreTreatedAsSevere() {
        // PowerManager.THERMAL_STATUS_NONE (0) to THERMAL_STATUS_SHUTDOWN (6).
        assertEquals(ThermalLevel.NONE, thermalLevelOf(0))
        assertEquals(ThermalLevel.MODERATE, thermalLevelOf(2))
        assertEquals(ThermalLevel.SHUTDOWN, thermalLevelOf(6))
        assertEquals(ThermalLevel.SHUTDOWN, thermalLevelOf(7))
        assertEquals(ThermalLevel.NONE, thermalLevelOf(-1))
    }

    @Test
    fun batteryCapacityOutsideOneToHundredIsUnknown() {
        assertEquals(57, batteryPercentOf(57))
        assertEquals(100, batteryPercentOf(100))
        assertNull(batteryPercentOf(0))
        assertNull(batteryPercentOf(Int.MIN_VALUE))
        assertNull(batteryPercentOf(101))
    }

    @Test
    fun onlyQuarterTurnsAreAccepted() {
        listOf(0, 90, 180, 270).forEach { assertTrue("$it", isQuarterTurn(it)) }
        listOf(-90, 45, 360, 1).forEach { assertFalse("$it", isQuarterTurn(it)) }
    }
}
