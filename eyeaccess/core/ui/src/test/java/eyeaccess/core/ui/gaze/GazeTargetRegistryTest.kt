package eyeaccess.core.ui.gaze

import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.model.Bounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GazeTargetRegistryTest {

    private val ownerA = Any()
    private val ownerB = Any()

    private fun target(id: String, left: Float) = GazeTarget(TargetId(id), Bounds(left, 0f, left + 10f, 10f))

    @Test
    fun targetsKeepTheOrderOfFirstRegistration() {
        val registry = GazeTargetRegistry()
        registry.put(ownerA, target("a", 0f)) {}
        registry.put(ownerB, target("b", 20f)) {}
        registry.put(ownerA, target("a", 40f)) {}

        assertEquals(listOf("a", "b"), registry.targets().map { it.id.value })
        assertEquals(40f, registry.target(TargetId("a"))!!.bounds.left)
    }

    @Test
    fun onlyTheOwnerCanRemoveATarget() {
        val registry = GazeTargetRegistry()
        registry.put(ownerA, target("a", 0f)) {}

        assertFalse(registry.remove(TargetId("a"), ownerB))
        assertEquals(1, registry.size)
        assertTrue(registry.remove(TargetId("a"), ownerA))
        assertEquals(0, registry.size)
        assertFalse(registry.remove(TargetId("a"), ownerA))
    }

    @Test
    fun aLaterOwnerOfTheSameIdCountsHoweverTheEarlierOneMovesAndGoes() {
        val registry = GazeTargetRegistry()
        val back = TargetId("a")
        var calls = ""
        fun assertLaterOwnerCounts() {
            registry.actionFor(back)!!.invoke()
            assertEquals("B", calls)
            calls = ""
            assertEquals(50f, registry.target(back)!!.bounds.left)
            assertEquals(1, registry.targets().size)
        }
        registry.put(ownerA, target("a", 0f)) { calls += "A" }
        registry.put(ownerB, target("a", 50f)) { calls += "B" }
        assertLaterOwnerCounts()
        registry.put(ownerA, target("a", 5f)) { calls += "A" }
        assertLaterOwnerCounts()
        assertTrue(registry.remove(back, ownerA))
        assertLaterOwnerCounts()
    }

    @Test
    fun anEarlierOwnerOfTheSameIdCountsAgainWhenTheLaterOneGoes() {
        val registry = GazeTargetRegistry()
        registry.put(ownerA, target("a", 0f)) {}
        registry.put(ownerB, target("a", 50f)) {}
        registry.put(ownerA, target("a", 5f)) {}

        assertTrue(registry.remove(TargetId("a"), ownerB))
        assertEquals(5f, registry.target(TargetId("a"))!!.bounds.left)
        assertTrue(registry.remove(TargetId("a"), ownerA))
        assertEquals(0, registry.size)
    }

    @Test
    fun unknownIdsHaveNoTargetAndNoAction() {
        val registry = GazeTargetRegistry()
        assertNull(registry.target(TargetId("missing")))
        assertNull(registry.actionFor(TargetId("missing")))
    }
}
