package eyeaccess.spike.pointer

import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TP-SPIKE-01 (ADR-046): the scroll swipes and the on-screen check. */
class PointerGesturesTest {

    @Test
    fun `scroll down swipes upwards through the middle of the screen`() {
        val line = PointerGestures.scroll(BarTarget.SCROLL_DOWN, widthPx = 1080, heightPx = 2400)
        assertEquals(ScreenPoint(540f, 1680f), line.start)
        assertEquals(ScreenPoint(540f, 720f), line.end)
    }

    @Test
    fun `scroll up swipes downwards`() {
        val line = PointerGestures.scroll(BarTarget.SCROLL_UP, widthPx = 1080, heightPx = 2400)
        assertTrue(line.end.y > line.start.y)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `other targets have no swipe`() {
        PointerGestures.scroll(BarTarget.BACK, widthPx = 1080, heightPx = 2400)
    }

    @Test
    fun `points off the screen are not tapped`() {
        assertTrue(PointerGestures.onScreen(ScreenPoint(0f, 0f), 1080, 2400))
        assertTrue(PointerGestures.onScreen(ScreenPoint(1079f, 2399f), 1080, 2400))
        assertFalse(PointerGestures.onScreen(ScreenPoint(-1f, 100f), 1080, 2400))
        assertFalse(PointerGestures.onScreen(ScreenPoint(100f, 2400f), 1080, 2400))
    }
}
