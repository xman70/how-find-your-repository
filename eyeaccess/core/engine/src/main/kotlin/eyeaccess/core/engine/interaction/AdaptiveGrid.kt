package eyeaccess.core.engine.interaction

import kotlin.math.floor

/** A grid of equal cells that fills an area. Cell sizes are in pixels and, but for [AdaptiveGrid.inTwo], never below the pitch. */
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

    /**
     * Two cells for an area where two of [pitchCm] have no room: side by side in an area that is at
     * least as wide as it is high, and otherwise one above the other, so that the shorter side of a
     * cell is as long as it can be. The cells are smaller than the pitch, which the caller has to say.
     */
    fun inTwo(areaWidthPx: Float, areaHeightPx: Float, pitchCm: Double): GridLayout =
        if (areaWidthPx >= areaHeightPx) GridLayout(2, 1, areaWidthPx / 2, areaHeightPx, pitchCm)
        else GridLayout(1, 2, areaWidthPx, areaHeightPx / 2, pitchCm)

    /**
     * The arrangement of [itemCount] items in the area [layout] was made for, with cells as large
     * as possible. It uses at most [layout]'s columns and rows, so no cell is smaller than its
     * pitch; among equally large choices it takes the one with more columns. A view with fewer
     * items than the grid has cells, such as an open letter group, so gets larger keys
     * (ARCHITECTURE §10).
     */
    fun fit(itemCount: Int, layout: GridLayout, areaWidthPx: Float, areaHeightPx: Float): GridLayout {
        require(itemCount in 1..layout.cellCount) { "Between 1 and ${layout.cellCount} items fit in this layout" }
        var best = layout
        var bestSide = -1f
        for (columns in 1..layout.columns) {
            val rows = (itemCount + columns - 1) / columns
            if (rows > layout.rows) continue
            val width = areaWidthPx / columns
            val height = areaHeightPx / rows
            val side = minOf(width, height)
            if (side >= bestSide) {
                best = GridLayout(columns, rows, width, height, layout.pitchCm)
                bestSide = side
            }
        }
        return best
    }

    /** Number of pages needed to show [itemCount] items in [layout], at least 1. */
    fun pages(itemCount: Int, layout: GridLayout): Int {
        require(itemCount >= 0) { "The item count must not be negative" }
        return maxOf(1, (itemCount + layout.cellCount - 1) / layout.cellCount)
    }
}
