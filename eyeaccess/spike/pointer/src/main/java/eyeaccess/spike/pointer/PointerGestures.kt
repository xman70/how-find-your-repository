package eyeaccess.spike.pointer

import eyeaccess.core.model.ScreenPoint

/** A straight swipe from [start] to [end], in screen pixels. */
data class SwipeLine(val start: ScreenPoint, val end: ScreenPoint)

/**
 * Where the pointer's gestures go (ADR-046). Pure, so the geometry is tested on the JVM.
 *
 * A scroll is one swipe through the middle of the screen, from 70 % to 30 % of its height for
 * Scroll down (the finger moves up, so the content moves up) and back the other way for Scroll
 * up. It stays clear of the action bar at the top and of the system's gesture area at the bottom.
 */
object PointerGestures {

    /** Duration of a scroll swipe, long enough to be a drag rather than a fling. */
    const val SWIPE_MILLIS: Long = 400L

    private const val NEAR = 0.3f
    private const val FAR = 0.7f

    /** The swipe for [target], which must be [BarTarget.SCROLL_UP] or [BarTarget.SCROLL_DOWN]. */
    fun scroll(target: BarTarget, widthPx: Int, heightPx: Int): SwipeLine {
        require(widthPx > 0 && heightPx > 0) { "The screen size must be positive" }
        val x = widthPx / 2f
        val upper = ScreenPoint(x, heightPx * NEAR)
        val lower = ScreenPoint(x, heightPx * FAR)
        return when (target) {
            BarTarget.SCROLL_DOWN -> SwipeLine(start = lower, end = upper)
            BarTarget.SCROLL_UP -> SwipeLine(start = upper, end = lower)
            else -> throw IllegalArgumentException("Not a scroll target: $target")
        }
    }

    /**
     * Whether a tap at [point] lands on the screen. A pointer estimate can fall slightly outside
     * it, and Android rejects a gesture that does.
     */
    fun onScreen(point: ScreenPoint, widthPx: Int, heightPx: Int): Boolean =
        point.x >= 0f && point.y >= 0f && point.x < widthPx && point.y < heightPx
}
