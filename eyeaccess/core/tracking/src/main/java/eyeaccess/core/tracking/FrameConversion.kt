package eyeaccess.core.tracking

import android.graphics.Bitmap
import android.graphics.Matrix

/**
 * Frame handling on the analysis thread (ARCHITECTURE §5, step 2). Bitmaps here exist only in
 * memory, for one frame; nothing is encoded, written or sent (TEST_PLAN TP-PRIV-03).
 */
internal object FrameConversion {

    /** Cells of the luma grid: 16 × 12 for a 4:3 frame, transposed for a portrait one. */
    private const val GRID_LONG_SIDE = 16
    private const val GRID_SHORT_SIDE = 12

    /**
     * Returns [frame] turned upright by [rotationDegrees] clockwise (the value CameraX reports
     * in `ImageInfo.getRotationDegrees()`), as the official MediaPipe sample does. The image
     * is not mirrored, so landmark coordinates keep the camera's own left and right.
     */
    fun upright(frame: Bitmap, rotationDegrees: Int): Bitmap {
        require(isQuarterTurn(rotationDegrees)) { "Unexpected rotation $rotationDegrees" }
        if (rotationDegrees == 0) return frame
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, matrix, true)
    }

    /** Mean luma of each cell of a coarse grid over [frame], via a filtered downscale. */
    fun lumaGrid(frame: Bitmap): LumaGrid {
        val landscape = frame.width >= frame.height
        val columns = if (landscape) GRID_LONG_SIDE else GRID_SHORT_SIDE
        val rows = if (landscape) GRID_SHORT_SIDE else GRID_LONG_SIDE
        val small = Bitmap.createScaledBitmap(frame, columns, rows, true)
        try {
            val pixels = IntArray(columns * rows)
            small.getPixels(pixels, 0, columns, 0, 0, columns, rows)
            return LumaGrid.fromArgb(columns, rows, pixels)
        } finally {
            if (small !== frame) small.recycle()
        }
    }
}
