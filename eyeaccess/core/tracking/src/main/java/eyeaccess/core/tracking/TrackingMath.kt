package eyeaccess.core.tracking

import androidx.camera.core.CameraState
import eyeaccess.core.engine.tracking.NormalizedBox
import eyeaccess.core.model.ThermalLevel
import eyeaccess.core.model.TrackingProblem
import kotlin.math.floor

// Pure helpers of the tracker. They take numbers, not Android objects, so JVM tests cover them.

/** Rec. 601 luma (0–255) of an ARGB colour. */
internal fun lumaOf(argb: Int): Float {
    val red = (argb shr 16) and 0xFF
    val green = (argb shr 8) and 0xFF
    val blue = argb and 0xFF
    return 0.299f * red + 0.587f * green + 0.114f * blue
}

/**
 * Mean luma of each cell of a coarse grid laid over one frame, in the upright image. It is
 * kept only until the frame's face result arrives (a few tens of milliseconds) and is used to
 * judge the light on the face; it never leaves memory (ARCHITECTURE §13.1).
 *
 * @property values row-major, [columns] × [rows] values within 0..255.
 */
internal class LumaGrid(val columns: Int, val rows: Int, val values: FloatArray) {
    init {
        require(columns > 0 && rows > 0) { "The grid needs at least one cell" }
        require(values.size == columns * rows) { "Expected ${columns * rows} values, got ${values.size}" }
    }

    /** Mean of all cells. */
    fun mean(): Float = values.average().toFloat().coerceIn(0f, 255f)

    /**
     * Mean of the cells whose centres lie inside [box]. When the box is smaller than a cell
     * and contains no centre, the cell under the box's centre is used.
     */
    fun meanInside(box: NormalizedBox): Float {
        var sum = 0.0
        var count = 0
        for (row in 0 until rows) {
            val y = (row + 0.5f) / rows
            if (y < box.top || y > box.bottom) continue
            for (column in 0 until columns) {
                val x = (column + 0.5f) / columns
                if (x < box.left || x > box.right) continue
                sum += values[row * columns + column]
                count++
            }
        }
        if (count > 0) return (sum / count).toFloat().coerceIn(0f, 255f)
        val column = floor(box.centreX * columns).toInt().coerceIn(0, columns - 1)
        val row = floor(box.centreY * rows).toInt().coerceIn(0, rows - 1)
        return values[row * columns + column]
    }

    companion object {
        /** Builds the grid from ARGB pixels of an image already scaled to [columns] × [rows]. */
        fun fromArgb(columns: Int, rows: Int, argb: IntArray): LumaGrid {
            require(argb.size == columns * rows) { "Expected ${columns * rows} pixels, got ${argb.size}" }
            return LumaGrid(columns, rows, FloatArray(argb.size) { lumaOf(argb[it]) })
        }
    }
}

/**
 * Timestamps in milliseconds for MediaPipe's live-stream mode, which requires each one to be
 * greater than the last (FaceLandmarker source: "monotonically increasing"; a repeated value is
 * rejected). Two frames within the same millisecond therefore get consecutive values.
 */
internal class MonotonicMillis {
    private var last = Long.MIN_VALUE

    fun next(nowNanos: Long): Long {
        val millis = Math.floorDiv(nowNanos, 1_000_000L)
        last = if (last == Long.MIN_VALUE || millis > last) millis else last + 1
        return last
    }
}

/**
 * The problem to show for a CameraX camera-state error code (CameraState.ERROR_*). Recoverable
 * errors clear themselves: CameraX reopens the camera when it becomes free again.
 */
internal fun cameraProblemFor(errorCode: Int): TrackingProblem = when (errorCode) {
    CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> TrackingProblem.CAMERA_IN_USE
    CameraState.ERROR_CAMERA_DISABLED, CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> TrackingProblem.CAMERA_DISABLED
    else -> TrackingProblem.CAMERA_FAILED
}

/**
 * Maps `PowerManager.getCurrentThermalStatus()` (THERMAL_STATUS_NONE = 0 up to
 * THERMAL_STATUS_SHUTDOWN = 6) to [ThermalLevel]. Unknown values are reported as the most
 * severe level, so that frame pacing errs on the cool side.
 */
internal fun thermalLevelOf(status: Int): ThermalLevel =
    ThermalLevel.entries.getOrElse(status) { if (status < 0) ThermalLevel.NONE else ThermalLevel.SHUTDOWN }

/**
 * `BatteryManager.getIntProperty(BATTERY_PROPERTY_CAPACITY)` as a percentage, or null when the
 * device does not report it (the platform returns Integer.MIN_VALUE, and some devices 0).
 */
internal fun batteryPercentOf(capacity: Int): Int? = capacity.takeIf { it in 1..100 }

/** True when [rotationDegrees] is one of the four rotations CameraX reports. */
internal fun isQuarterTurn(rotationDegrees: Int): Boolean = rotationDegrees in 0..270 && rotationDegrees % 90 == 0
