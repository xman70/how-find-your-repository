package eyeaccess.core.engine.interaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** AdaptiveGrid.fit: fewer items get larger cells, never smaller than the pitch. */
class AdaptiveGridFitTest {

    // A phone-sized keyboard area: 650 × 1000 px at 100 px/cm, pitch 1.3 cm: 5 columns, 7 rows.
    private val area = AdaptiveGrid.layout(650f, 1000f, 100.0, 1.3)!!

    @Test
    fun theAreaGivesFiveColumnsAndSevenRows() {
        assertEquals(5, area.columns)
        assertEquals(7, area.rows)
    }

    @Test
    fun aFullGridKeepsItsShape() {
        val fitted = AdaptiveGrid.fit(35, area, 650f, 1000f)
        assertEquals(5, fitted.columns)
        assertEquals(7, fitted.rows)
    }

    @Test
    fun fewerItemsGetLargerCells() {
        // 19 keys (Level B): 4 × 5 gives 162.5 × 200 px cells, larger than 5 × 4 or 3 × 7.
        val grouped = AdaptiveGrid.fit(19, area, 650f, 1000f)
        assertEquals(4, grouped.columns)
        assertEquals(5, grouped.rows)
        assertEquals(162.5f, grouped.cellWidthPx, 1e-3f)
        // An open group of four letters and Close: 2 × 3.
        val group = AdaptiveGrid.fit(5, area, 650f, 1000f)
        assertEquals(2, group.columns)
        assertEquals(3, group.rows)
        // A question with two answers: one above the other.
        val question = AdaptiveGrid.fit(2, area, 650f, 1000f)
        assertEquals(1, question.columns)
        assertEquals(2, question.rows)
    }

    @Test
    fun cellsAreNeverSmallerThanThePitchAndEveryItemHasACell() {
        for (count in 1..area.cellCount) {
            val fitted = AdaptiveGrid.fit(count, area, 650f, 1000f)
            assertTrue(fitted.columns <= area.columns && fitted.rows <= area.rows)
            assertTrue(fitted.cellCount >= count)
            assertTrue(fitted.cellWidthPx >= 130f - 1e-3f && fitted.cellHeightPx >= 130f - 1e-3f)
        }
    }

    /** Keys of 2.5 cm on a small phone held sideways: beside each other, each is 1.5 times as high as below each other. */
    @Test
    fun twoCellsWithoutRoomForThePitchAreAsLargeAsTheyCanBe() {
        val sideways = AdaptiveGrid.inTwo(295f, 192f, 2.5)
        assertEquals(GridLayout(2, 1, 147.5f, 192f, 2.5), sideways)
        assertEquals(sideways, AdaptiveGrid.fit(2, sideways, 295f, 192f))
        val upright = AdaptiveGrid.inTwo(150f, 250f, 2.5)
        assertEquals(GridLayout(1, 2, 150f, 125f, 2.5), upright)
        assertEquals(upright, AdaptiveGrid.fit(2, upright, 150f, 250f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun moreItemsThanCellsAreRefused() {
        AdaptiveGrid.fit(36, area, 650f, 1000f)
    }
}
