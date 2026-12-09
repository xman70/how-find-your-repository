package eyeaccess.core.engine.interaction

import kotlin.math.floor

/** A grid of equal cells that fills an area. Cell sizes are in pixels and never below the pitch. */
data class GridLayout(
    val columns: Int,
    val rows: Int,
    val cellWidthPx: Float,
    val cellHeightPx: Float,
    val pitchCm: Double,
) {
    val cellCount: Int get() = columns * rows
}

/**
 * Sizes selectable grids (keys, links, test targets) from the pitch measured at validation
 * (ValidationSummary.recommendedPitchCm), so that targets are only as small as this user's
 * accuracy and precision allow on this device (ARCHITECTURE §9).
 */
object AdaptiveGrid {

    /**
     * The largest grid whose cells are at least [pitchCm] wide and high, capped at [maxColumns]
     * and [maxRows]; the cells are then stretched to fill the area evenly. Returns null when the
     * area cannot hold one cell, so the caller can scroll or page instead of shrinking targets.
     */
    fun layout(
        areaWidthPx: Float,
        areaHeightPx: Float,
        pixelsPerCm: Double,
        pitchCm: Double,
        maxColumns: Int = Int.MAX_VALUE,
        maxRows: Int = Int.MAX_VALUE,
    ): GridLayout? {
        require(pixelsPerCm > 0.0 && pitchCm > 0.0) { "The density and pitch must be positive" }
        require(maxColumns >= 1 && maxRows >= 1) { "At least one column and one row must be allowed" }
        if (!(areaWidthPx > 0f && areaHeightPx > 0f)) return null
        val pitchPx = pitchCm * pixelsPerCm
        val columns = minOf(floor(areaWidthPx / pitchPx).toInt(), maxColumns)
        val rows = minOf(floor(areaHeightPx / pitchPx).toInt(), maxRows)
        if (columns < 1 || rows < 1) return null
        return GridLayout(columns, rows, areaWidthPx / columns, areaHeightPx / rows, pitchCm)
    }

    /** Number of pages needed to show [itemCount] items in [layout], at least 1. */
    fun pages(itemCount: Int, layout: GridLayout): Int {
        require(itemCount >= 0) { "The item count must not be negative" }
        return maxOf(1, (itemCount + layout.cellCount - 1) / layout.cellCount)
    }
}
