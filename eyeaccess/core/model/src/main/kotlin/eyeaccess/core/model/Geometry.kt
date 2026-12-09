package eyeaccess.core.model

import kotlin.math.sqrt

/** A point in window coordinates, in pixels. */
data class ScreenPoint(val x: Float, val y: Float)

/**
 * An axis-aligned rectangle in window coordinates, in pixels.
 *
 * Edges are inclusive: a point on the border is inside.
 */
data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    init {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()) {
            "Bounds must be finite"
        }
        require(right >= left && bottom >= top) { "Bounds must not be inverted" }
    }

    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val area: Float get() = width * height

    fun contains(point: ScreenPoint): Boolean =
        point.x >= left && point.x <= right && point.y >= top && point.y <= bottom

    /** Returns these bounds grown by [margin] on every side. [margin] must not be negative. */
    fun expandedBy(margin: Float): Bounds {
        require(margin >= 0f) { "Margin must not be negative" }
        return Bounds(left - margin, top - margin, right + margin, bottom + margin)
    }

    /** Euclidean distance from [point] to the nearest point of this rectangle; 0 when inside. */
    fun distanceTo(point: ScreenPoint): Float {
        val dx = maxOf(left - point.x, 0f, point.x - right)
        val dy = maxOf(top - point.y, 0f, point.y - bottom)
        return sqrt(dx * dx + dy * dy)
    }
}
