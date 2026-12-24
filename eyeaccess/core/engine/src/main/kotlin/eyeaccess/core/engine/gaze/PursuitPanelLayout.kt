package eyeaccess.core.engine.gaze

import kotlin.math.min
import kotlin.math.sqrt

/**
 * The circle and the size of the four answers that move round it on the pursuit panel (ADR-040).
 * The answers reach the panel's edge, never leave it, and never overlap.
 *
 * In a panel at least as high as it is wide, each answer is a square. A phone held sideways has a
 * wide and low panel; there the answers are wider and lower, because a long word such as
 * "βαθμονόμηση" would otherwise need type too small to read (TEST_PLAN TP-INST-13).
 */
data class PursuitPanelLayout(val radiusPx: Float, val answerWidthPx: Float, val answerHeightPx: Float) {

    companion object {
        /** The size of a square answer, as a share of the panel's shorter side. */
        private const val SQUARE_SHARE = 0.32f

        /** How fast an answer gets lower as the panel gets wider than it is high. */
        private const val LOWER_PER_WIDTH = 0.235f

        /** From this ratio of width to height on, the shape no longer changes. */
        private const val WIDEST_RATIO = 1.2f

        /** Keeps a small gap between two answers when their corners come closest. */
        private const val CORNER_SHARE = 0.96f

        /** The layout for a panel of [widthPx] x [heightPx], or null for a panel without an area. */
        fun of(widthPx: Float, heightPx: Float): PursuitPanelLayout? {
            if (!(widthPx > 0f && heightPx > 0f)) return null
            val ratio = (widthPx / heightPx).coerceIn(1f, WIDEST_RATIO)
            val answerHeight = (SQUARE_SHARE - LOWER_PER_WIDTH * (ratio - 1f)) * min(widthPx, heightPx)
            val radius = (min(widthPx, heightPx) - answerHeight) / 2f
            if (heightPx >= widthPx) return PursuitPanelLayout(radius, answerHeight, answerHeight)
            // Two neighbours are always √2 radii apart. Their rectangles cannot overlap at any angle
            // when an answer's diagonal is not longer than that.
            val apart = sqrt(2f * radius * radius - answerHeight * answerHeight)
            return PursuitPanelLayout(radius, min(widthPx - 2f * radius, CORNER_SHARE * apart), answerHeight)
        }
    }
}
