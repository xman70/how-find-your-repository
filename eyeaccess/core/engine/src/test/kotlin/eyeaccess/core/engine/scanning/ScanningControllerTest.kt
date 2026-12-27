package eyeaccess.core.engine.scanning

import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.model.Bounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TP-UNIT-12 (camera-based scanning, ADR-036). */
class ScanningControllerTest {

    private val step = 1_000_000_000L // 1 s
    private val config = ScanConfig(stepNanos = step, firstStepFactor = 1.5, passesPerRow = 2, maxLinearTargets = 6)

    private fun target(id: String, left: Float, top: Float, width: Float = 100f, height: Float = 100f, role: TargetRole = TargetRole.STANDARD) =
        GazeTarget(TargetId(id), Bounds(left, top, left + width, top + height), role)

    /** A 3 × 3 grid of keys, registered in a scrambled order, plus the Select bar and the pause button. */
    private val grid = listOf(
        target("c3", 240f, 240f), target("a1", 0f, 0f), target("b2", 120f, 120f),
        target("a3", 240f, 0f), target("c1", 0f, 240f), target("b1", 0f, 120f),
        target("a2", 120f, 0f), target("c2", 120f, 240f), target("b3", 240f, 120f),
        target("select", 0f, 400f, width = 360f, role = TargetRole.SWITCH),
        target("pause", 360f, 0f, role = TargetRole.PAUSE_TOGGLE),
    )

    private fun ScanFocus?.ids() = this?.members?.map { it.value }

    @Test
    fun groupsTargetsIntoReadingOrderRows() {
        val rows = ScanningController.readingOrderRows(grid.filter { it.role == TargetRole.STANDARD })
        assertEquals(listOf(listOf("a1", "a2", "a3"), listOf("b1", "b2", "b3"), listOf("c1", "c2", "c3")), rows.map { row -> row.map { it.id.value } })
    }

    @Test
    fun targetsOfDifferentHeightsShareARowWhenTheirCentresAlign() {
        val rows = ScanningController.readingOrderRows(listOf(target("tall", 0f, 0f, height = 200f), target("short", 120f, 50f), target("below", 0f, 220f)))
        assertEquals(listOf(listOf("tall", "short"), listOf("below")), rows.map { row -> row.map { it.id.value } })
    }

    @Test
    fun rowsAdvanceAfterAStepAndTheFirstStepIsLonger() {
        val scan = ScanningController(config)
        assertEquals(listOf("a1", "a2", "a3"), scan.update(grid, 0L, hold = false).ids())
        // The first highlight stays 1.5 steps.
        assertEquals(listOf("a1", "a2", "a3"), scan.update(grid, step, hold = false).ids())
        assertEquals(listOf("b1", "b2", "b3"), scan.update(grid, 3 * step / 2, hold = false).ids())
        assertEquals(listOf("c1", "c2", "c3"), scan.update(grid, 5 * step / 2, hold = false).ids())
        assertEquals(listOf("a1", "a2", "a3"), scan.update(grid, 7 * step / 2, hold = false).ids())
    }

    @Test
    fun theSelectBarAndThePauseButtonAreNeverHighlightedAndRowBoundsCoverTheRow() {
        val scan = ScanningController(config)
        val focus = scan.update(grid, 0L, hold = false) as ScanFocus.Row
        assertEquals(Bounds(0f, 0f, 340f, 100f), focus.bounds)
        var t = 0L
        repeat(10) {
            t += step * 2
            assertTrue(scan.update(grid, t, hold = false)!!.members.none { it.value == "select" })
        }
    }

    @Test
    fun selectingARowScansItsItemsThenSelectsOneAndRestarts() {
        val scan = ScanningController(config)
        scan.update(grid, 0L, hold = false)
        scan.update(grid, 3 * step / 2, hold = false) // row b
        assertNull(scan.select(2 * step))
        assertEquals(listOf("b1"), scan.focus.ids())
        // The first item after entering the row also stays 1.5 steps.
        assertEquals(listOf("b1"), scan.update(grid, 3 * step, hold = false).ids())
        assertEquals(listOf("b2"), scan.update(grid, 7 * step / 2, hold = false).ids())
        assertEquals(TargetId("b2"), scan.select(4 * step))
        assertEquals(listOf("a1", "a2", "a3"), scan.focus.ids())
    }

    @Test
    fun anIgnoredRowReturnsToTheRowsAfterTwoPasses() {
        val scan = ScanningController(config)
        scan.update(grid, 0L, hold = false)
        assertNull(scan.select(0L)) // row a
        var t = 0L
        val seen = mutableListOf<String>()
        repeat(7) {
            t += 3 * step / 2
            seen += scan.update(grid, t, hold = false).ids()!!.joinToString("+")
        }
        // a1 (1.5 steps), a2, a3, a1, a2, a3, then back to row a among the rows (1.5 steps), then row b.
        assertEquals(listOf("a2", "a3", "a1", "a2", "a3", "a1+a2+a3", "b1+b2+b3"), seen)
    }

    @Test
    fun holdingKeepsTheHighlightAndGivesAFullStepAfterwards() {
        val scan = ScanningController(config)
        scan.update(grid, 0L, hold = false)
        scan.update(grid, 3 * step / 2, hold = false) // row b
        for (t in listOf(2L, 3L, 5L, 8L)) assertEquals(listOf("b1", "b2", "b3"), scan.update(grid, t * step, hold = true).ids())
        assertEquals(listOf("b1", "b2", "b3"), scan.update(grid, 8 * step + step / 2, hold = false).ids())
        assertEquals(listOf("c1", "c2", "c3"), scan.update(grid, 9 * step, hold = false).ids())
    }

    @Test
    fun fewTargetsAreScannedOneAtATime() {
        val few = grid.filter { it.id.value in setOf("a1", "a2", "a3", "b1", "select") }
        val scan = ScanningController(config)
        assertEquals(listOf("a1"), scan.update(few, 0L, hold = false).ids())
        assertEquals(listOf("a2"), scan.update(few, 3 * step / 2, hold = false).ids())
        assertEquals(TargetId("a2"), scan.select(2 * step))
        assertEquals(listOf("a1"), scan.focus.ids())
    }

    @Test
    fun aRowWithOneTargetIsSelectedDirectly() {
        val layout = grid + target("wide", 0f, 600f, width = 360f)
        val scan = ScanningController(config)
        scan.update(layout, 0L, hold = false)
        var t = 0L
        while (scan.focus.ids() != listOf("wide")) {
            t += step
            scan.update(layout, t, hold = false)
            check(t < 20 * step)
        }
        assertEquals(TargetId("wide"), scan.select(t))
    }

    @Test
    fun theHighlightFollowsItsTargetWhenTheLayoutMovesAndRestartsWhenItGoes() {
        val scan = ScanningController(config)
        scan.update(grid, 0L, hold = false)
        scan.update(grid, 3 * step / 2, hold = false) // row b
        scan.select(2 * step) // b1
        scan.update(grid, 7 * step / 2, hold = false) // b2
        val moved = grid.map { it.copy(bounds = Bounds(it.bounds.left, it.bounds.top + 50f, it.bounds.right, it.bounds.bottom + 50f)) }
        assertEquals(listOf("b2"), scan.update(moved, 7 * step / 2 + 1, hold = false).ids())
        val withoutB2 = moved.filter { it.id.value != "b2" }
        assertEquals(listOf("a1", "a2", "a3"), scan.update(withoutB2, 4 * step, hold = false).ids())
    }

    @Test
    fun disabledTargetsAreSkippedAndNothingIsScannedWithoutTargets() {
        val scan = ScanningController(config)
        val oneEnabled = grid.map { if (it.id.value == "b2") it else it.copy(enabled = false) }
        assertEquals(listOf("b2"), scan.update(oneEnabled, 0L, hold = false).ids())
        assertNull(scan.update(emptyList(), step, hold = false))
        assertNull(scan.select(step))
    }

    @Test
    fun aClockThatStartsAgainDoesNotSkipSteps() {
        val scan = ScanningController(config)
        scan.update(grid, 100 * step, hold = false)
        assertEquals(listOf("a1", "a2", "a3"), scan.update(grid, 5L, hold = false).ids())
        assertEquals(listOf("a1", "a2", "a3"), scan.update(grid, 5L + step, hold = false).ids())
        assertEquals(listOf("b1", "b2", "b3"), scan.update(grid, 5L + 2 * step, hold = false).ids())
    }
}
