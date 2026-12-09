package eyeaccess.core.engine.interaction

import eyeaccess.core.model.Bounds
import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** TEST_PLAN TP-UNIT-05: hit testing, magnetism and hysteresis. */
class TargetResolverTest {

    private val left = GazeTarget(TargetId("left"), Bounds(0f, 0f, 100f, 100f))
    private val right = GazeTarget(TargetId("right"), Bounds(110f, 0f, 210f, 100f))
    private val resolver = TargetResolver(ResolverConfig(magnetismRadiusPx = 20f, hysteresisMarginPx = 8f))

    private fun resolve(x: Float, y: Float, targets: List<GazeTarget>, current: TargetId? = null) =
        resolver.resolve(ScreenPoint(x, y), targets, current)?.id

    @Test
    fun pointInsideATargetSelectsIt() {
        assertEquals(left.id, resolve(50f, 50f, listOf(left, right)))
        assertEquals(right.id, resolve(150f, 50f, listOf(left, right)))
    }

    @Test
    fun disabledTargetsAreNeverReturned() {
        val disabled = left.copy(enabled = false)
        assertNull(resolve(50f, 50f, listOf(disabled)))
        assertNull(resolve(50f, 50f, listOf(disabled), current = disabled.id))
    }

    @Test
    fun overlappingTargetsResolveToTheSmallest() {
        val big = GazeTarget(TargetId("big"), Bounds(0f, 0f, 400f, 400f))
        val small = GazeTarget(TargetId("small"), Bounds(40f, 40f, 60f, 60f))
        assertEquals(small.id, resolve(50f, 50f, listOf(big, small)))
        assertEquals(big.id, resolve(200f, 200f, listOf(big, small)))
    }

    @Test
    fun magnetismPicksTheNearestTargetWithinTheRadius() {
        // 15 px below the left target: within the 20 px radius.
        assertEquals(left.id, resolve(50f, 115f, listOf(left, right)))
        // 25 px away from every target: outside the radius.
        assertNull(resolve(50f, 125f, listOf(left, right)))
        // In the 10 px gap, 3 px from left and 7 px from right.
        assertEquals(left.id, resolve(103f, 50f, listOf(left, right)))
        assertEquals(right.id, resolve(108f, 50f, listOf(left, right)))
    }

    @Test
    fun equalDistanceGoesToTheEarlierTarget() {
        assertEquals(left.id, resolve(105f, 50f, listOf(left, right)))
        assertEquals(right.id, resolve(105f, 50f, listOf(right, left)))
    }

    @Test
    fun hysteresisKeepsTheCurrentTargetNearItsEdge() {
        // Two adjacent keys sharing the edge x = 100.
        val keyOne = GazeTarget(TargetId("one"), Bounds(0f, 0f, 100f, 100f))
        val keyTwo = GazeTarget(TargetId("two"), Bounds(100f, 0f, 200f, 100f))
        val keys = listOf(keyOne, keyTwo)
        // 5 px inside key two, but within key one's 8 px margin: key one is kept.
        assertEquals(keyOne.id, resolve(105f, 50f, keys, current = keyOne.id))
        // Without a current target the same point belongs to key two.
        assertEquals(keyTwo.id, resolve(105f, 50f, keys))
        // Beyond the margin the pointer switches.
        assertEquals(keyTwo.id, resolve(110f, 50f, keys, current = keyOne.id))
    }

    @Test
    fun unknownCurrentTargetIsIgnored() {
        assertEquals(right.id, resolve(150f, 50f, listOf(left, right), current = TargetId("gone")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeRadiusIsRejected() {
        ResolverConfig(magnetismRadiusPx = -1f, hysteresisMarginPx = 0f)
    }
}
