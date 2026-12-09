package eyeaccess.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundsTest {

    private val box = Bounds(left = 10f, top = 20f, right = 110f, bottom = 70f)

    @Test
    fun containsIsInclusiveOfEdges() {
        assertTrue(box.contains(ScreenPoint(10f, 20f)))
        assertTrue(box.contains(ScreenPoint(110f, 70f)))
        assertTrue(box.contains(ScreenPoint(60f, 45f)))
        assertFalse(box.contains(ScreenPoint(9.9f, 45f)))
        assertFalse(box.contains(ScreenPoint(60f, 70.1f)))
    }

    @Test
    fun distanceIsZeroInsideAndEuclideanOutside() {
        assertEquals(0f, box.distanceTo(ScreenPoint(50f, 50f)), 0f)
        assertEquals(10f, box.distanceTo(ScreenPoint(0f, 45f)), 1e-4f)
        // Corner case: 3-4-5 triangle from the bottom-right corner.
        assertEquals(5f, box.distanceTo(ScreenPoint(113f, 74f)), 1e-4f)
    }

    @Test
    fun expandedByGrowsEverySide() {
        val grown = box.expandedBy(5f)
        assertEquals(Bounds(5f, 15f, 115f, 75f), grown)
        assertEquals(box.width + 10f, grown.width, 0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invertedBoundsAreRejected() {
        Bounds(left = 10f, top = 0f, right = 5f, bottom = 10f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonFiniteBoundsAreRejected() {
        Bounds(left = 0f, top = 0f, right = Float.NaN, bottom = 10f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeMarginIsRejected() {
        box.expandedBy(-1f)
    }
}
