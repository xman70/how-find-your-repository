package eyeaccess.core.engine.gaze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min

/** TEST_PLAN TP-UNIT-20: where the answers of the pursuit panel move and how large they are. */
class PursuitPanelLayoutTest {

    @Test
    fun anUprightPanelHasSquareAnswersThatReachItsEdge() {
        for ((width, height) in listOf(328f to 328f, 328f to 420f, 700f to 900f)) {
            val layout = layoutOf(width, height)
            assertEquals(0.34f * width, layout.radiusPx, TOLERANCE)
            assertEquals(0.32f * width, layout.answerWidthPx, TOLERANCE)
            assertEquals(0.32f * width, layout.answerHeightPx, TOLERANCE)
        }
    }

    @Test
    fun noAnswerLeavesThePanelOrTouchesAnotherAtAnyAngle() {
        for (width in 90..1200 step 37) {
            for (height in 90..1200 step 37) {
                val layout = layoutOf(width.toFloat(), height.toFloat())
                val shape = "$width x $height"
                val orbits = List(ANSWERS) { PursuitOrbit(width / 2f, height / 2f, layout.radiusPx, PERIOD, it * PI / 2.0) }
                for (time in 0L until PERIOD / ANSWERS step PERIOD / 180) {
                    val places = orbits.map { it.positionAt(time) }
                    for (place in places) {
                        assertTrue("An answer leaves the $shape panel sideways", place.x - layout.answerWidthPx / 2f >= -TOLERANCE)
                        assertTrue("An answer leaves the $shape panel sideways", place.x + layout.answerWidthPx / 2f <= width + TOLERANCE)
                        assertTrue("An answer leaves the $shape panel", place.y - layout.answerHeightPx / 2f >= -TOLERANCE)
                        assertTrue("An answer leaves the $shape panel", place.y + layout.answerHeightPx / 2f <= height + TOLERANCE)
                    }
                    for (first in 0 until ANSWERS) {
                        for (second in 0 until first) {
                            val across = abs(places[first].x - places[second].x) - layout.answerWidthPx
                            val down = abs(places[first].y - places[second].y) - layout.answerHeightPx
                            assertTrue(
                                "Two answers come too close in a $shape panel: $across, $down",
                                maxOf(across, down) >= SMALLEST_GAP * min(width, height),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun onASmallPhoneHeldSidewaysTheAnswersAreWiderThanHigh() {
        // Room for "βαθμονόμηση" (6.26 times its type size) in type of 10 dp, inside a padding of
        // 4 dp, and high enough for touch (48 dp), even with the largest targets.
        val layout = layoutOf(236f, 176f)
        assertTrue("Only ${layout.answerWidthPx} wide", layout.answerWidthPx >= 6.26f * 10f / 0.97f + 8f)
        assertTrue("Only ${layout.answerHeightPx} high", layout.answerHeightPx >= 48f)
    }

    @Test
    fun aPanelWithoutAnAreaHasNoLayout() {
        assertNull(PursuitPanelLayout.of(0f, 100f))
        assertNull(PursuitPanelLayout.of(100f, 0f))
    }

    private fun layoutOf(width: Float, height: Float): PursuitPanelLayout {
        val layout = PursuitPanelLayout.of(width, height)
        assertNotNull(layout)
        return layout!!
    }

    private companion object {
        const val ANSWERS = 4
        const val PERIOD = 3_600_000_000L
        const val TOLERANCE = 0.01f

        /** As a share of the panel's shorter side. */
        const val SMALLEST_GAP = 0.008f
    }
}
