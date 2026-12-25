package eyeaccess.core.engine.gaze

import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan

/** TP-UNIT-11: validation metrics against hand-computed values (100 px per cm, 50 cm away). */
class ValidationMetricsTest {

    private val screen = GazeFixtures.SCREEN
    private val frameNanos = 33_333_333L

    private fun degrees(cm: Double) = Math.toDegrees(atan(cm / 50.0))

    /** Target at the centre; pointer steady 0.3 cm right and 0.4 cm down (0.5 cm away); raw pointer jitters by 0.2 cm. */
    private val centre = ValidationRecording(
        targetIndex = 0,
        target = ScreenPoint(500f, 1000f),
        samples = List(12) { i ->
            ValidationSample(i * frameNanos, ScreenPoint(if (i % 2 == 0) 520f else 540f, 1040f), ScreenPoint(530f, 1040f), 50.0)
        },
    )

    /** Target near the top left; pointer alternates 0.1 and 0.3 cm to its right; the last two frames are lost. */
    private val corner = ValidationRecording(
        targetIndex = 1,
        target = ScreenPoint(100f, 200f),
        samples = List(12) { i ->
            val point = if (i >= 10) null else ScreenPoint(if (i % 2 == 0) 110f else 130f, 200f)
            ValidationSample(i * frameNanos, point, point, 50.0)
        },
    )

    @Test
    fun evaluatesOneTarget() {
        val result = ValidationMetrics.evaluateTarget(centre, screen)
        assertEquals(0.5, result.offsetCm!!, 1e-6)
        assertEquals(0.0, result.precisionRmsCm!!, 1e-9)
        assertEquals(0.2, result.rawPrecisionRmsCm!!, 1e-6)
        assertEquals(12, result.stableSamples)
        assertEquals(4, result.region)

        val lossy = ValidationMetrics.evaluateTarget(corner, screen)
        assertEquals(0.2, lossy.offsetCm!!, 1e-6)
        assertEquals(0.2, lossy.precisionRmsCm!!, 1e-6)
        assertEquals(10, lossy.stableSamples)
        assertEquals(2, lossy.missingSamples)
        assertEquals(0, lossy.region)
    }

    @Test
    fun summarisesInCentimetresAndDegrees() {
        val summary = ValidationMetrics.summarise(listOf(centre, corner), screen)!!
        assertEquals(2, summary.validTargetCount)
        assertEquals(0.35, summary.medianOffsetCm, 1e-6)
        assertEquals(0.35, summary.meanOffsetCm, 1e-6)
        assertEquals((degrees(0.5) + degrees(0.2)) / 2, summary.medianOffsetDegrees!!, 1e-6)
        assertEquals(0.1, summary.precisionRmsCm, 1e-6)
        assertEquals(degrees(0.1), summary.precisionRmsDegrees!!, 1e-6)
        assertEquals(2.0 / 24.0, summary.dataLoss, 1e-12)
        assertEquals(50.0, summary.viewingDistanceCm!!, 1e-12)
        assertEquals(0.2, summary.regionOffsetsCm[0]!!, 1e-6)
        assertEquals(0.5, summary.regionOffsetsCm[4]!!, 1e-6)
        assertNull(summary.regionOffsetsCm[8])
        // 2 × (0.35 + 2 × 0.1) = 1.1 cm, below the 1.2 cm floor.
        assertEquals(1.2, summary.recommendedPitchCm, 1e-12)
    }

    @Test
    fun appliesTheSizingRule() {
        assertEquals(2.8, ValidationMetrics.recommendedPitchCm(0.8, 0.3), 1e-12)
        assertEquals(1.2, ValidationMetrics.recommendedPitchCm(0.1, 0.05), 1e-12)
    }

    /** The result of a pointer that covers [share] of the way from the middle of the screen to each target. */
    private fun followed(share: Double) = ValidationMetrics.summarise(
        TargetLayouts.VALIDATION.mapIndexed { index, target ->
            val point = screen.pointAt(0.5 + share * (target.fx - 0.5), 0.5 + share * (target.fy - 0.5))
            ValidationRecording(index, target.on(screen), List(12) { ValidationSample(it * frameNanos, point, point, 50.0) })
        },
        screen,
    )!!

    @Test
    fun tellsWhenThePointerHardlyFollowsTheEyes() {
        // The middle of this screen of 10 × 20 cm is 7.1 cm from half of the targets.
        assertEquals(7.1, followed(0.0).medianOffsetCm, 0.01)
        assertTrue(ValidationMetrics.hardlyFollowsTheEyes(followed(0.0), screen))
        assertTrue(ValidationMetrics.hardlyFollowsTheEyes(followed(0.4), screen))
        assertFalse(ValidationMetrics.hardlyFollowsTheEyes(followed(0.6), screen))
        assertFalse(ValidationMetrics.hardlyFollowsTheEyes(followed(1.0), screen))
        // Looking the wrong way is no better than resting.
        assertTrue(ValidationMetrics.hardlyFollowsTheEyes(followed(-1.0), screen))
    }

    @Test
    fun handlesEdgeCases() {
        assertEquals(2.5, ValidationMetrics.median(listOf(4.0, 1.0, 3.0, 2.0))!!, 1e-12)
        assertNull(ValidationMetrics.median(emptyList()))
        val empty = ValidationRecording(2, ScreenPoint(900f, 1900f), List(5) { ValidationSample(it * frameNanos, null, null, 50.0) })
        val result = ValidationMetrics.evaluateTarget(empty, screen)
        assertNull(result.offsetCm)
        assertEquals(8, result.region)
        assertNull(ValidationMetrics.summarise(listOf(empty), screen))
        assertEquals(8, ValidationMetrics.regionOf(ScreenPoint(1000f, 2000f), screen))
    }
}
