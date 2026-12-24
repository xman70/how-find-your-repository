package eyeaccess.core.engine.gaze

import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.random.Random

/** TP-UNIT-12 (pursuit selection, ADR-040). */
class PursuitDetectorTest {

    private val period = 3_000_000_000L
    private val frameNanos = 33_000_000L

    /** Yes, No, Help and Recalibrate a quarter turn apart on one circle, as on the panel. */
    private val targets = listOf("yes", "no", "help", "recalibrate").mapIndexed { i, id ->
        PursuitTarget(TargetId(id), PursuitOrbit(500f, 1000f, 400f, period, phaseRadians = i * PI / 2))
    }

    /**
     * Eye features that follow [target] with [noise] (in eye widths) and a [gain]: the iris moves
     * left in the image when the target moves right on the screen, and down when it moves down.
     */
    private fun follow(target: PursuitTarget?, t: Long, noise: Double, random: Random, gain: Double = 0.0004): GazeFrame {
        val p = target?.orbit?.positionAt(t)
        val u = if (p == null) 0.0 else -gain * (p.x - 500f)
        val v = if (p == null) 0.0 else gain * (p.y - 1000f)
        return GazeFrame(t, TrackingState.TRACKING, GazeFixtures.features(u + noise * GazeFixtures.gaussian(random), v + noise * GazeFixtures.gaussian(random), t = t))
    }

    private fun run(detector: PursuitDetector, frames: Int, start: Long = 0L, frame: (Long) -> GazeFrame): List<Pair<Long, TargetId>> {
        val selections = mutableListOf<Pair<Long, TargetId>>()
        for (i in 0 until frames) {
            val t = start + i * frameNanos
            detector.onFrame(frame(t)).selected?.let { selections += t to it }
        }
        return selections
    }

    @Test
    fun pearsonCorrelationBasics() {
        assertEquals(1.0, PursuitDetector.pearson(listOf(1.0, 2.0, 3.0), listOf(10.0, 20.0, 30.0)), 1e-12)
        assertEquals(-1.0, PursuitDetector.pearson(listOf(1.0, 2.0, 3.0), listOf(3.0, 2.0, 1.0)), 1e-12)
        assertEquals(0.0, PursuitDetector.pearson(listOf(1.0, 1.0, 1.0), listOf(3.0, 2.0, 1.0)), 1e-12)
    }

    @Test
    fun orbitsTravelClockwiseOnScreen() {
        val orbit = targets[0].orbit
        val start = orbit.positionAt(0L)
        val quarter = orbit.positionAt(period / 4)
        assertEquals(900f, start.x, 0.01f)
        assertEquals(1000f, start.y, 0.01f)
        // A quarter turn later the point is below the centre: clockwise, as y grows downwards.
        assertEquals(500f, quarter.x, 0.01f)
        assertEquals(1400f, quarter.y, 0.01f)
        assertEquals(start, orbit.positionAt(period))
        assertEquals(orbit.positionAt(period / 4), orbit.positionAt(-3 * period / 4))
    }

    @Test
    fun followingOneTargetSelectsThatTargetOnly() {
        for ((i, target) in targets.withIndex()) {
            val detector = PursuitDetector(targets)
            val selections = run(detector, frames = 60) { t -> follow(target, t, noise = 0.0003, random = Random(i)) }
            assertTrue("$target: $selections", selections.isNotEmpty())
            assertTrue(selections.all { it.second == target.id })
            // A window of at least 0.9 s plus the 300 ms confirmation before the first selection.
            assertTrue(selections.first().first >= 1_200_000_000L)
        }
    }

    @Test
    fun aStillGazeOrNoiseSelectsNothing() {
        val random = Random(5)
        assertTrue(run(PursuitDetector(targets), frames = 300) { t -> follow(null, t, noise = 0.003, random = random) }.isEmpty())
    }

    @Test
    fun aMirroredOrRotatedImageSelectsNothingRatherThanTheWrongTarget() {
        // If the image were mirrored, the horizontal feature would flip: no target follows that path.
        val random = Random(9)
        val selections = run(PursuitDetector(targets), frames = 150) { t ->
            val f = follow(targets[0], t, noise = 0.0002, random = random)
            f.copy(features = f.features!!.copy(centreU = -f.features!!.centreU))
        }
        assertTrue(selections.toString(), selections.isEmpty())
        // A quarter-turned image swaps the two axes.
        val rotated = run(PursuitDetector(targets), frames = 150) { t ->
            val f = follow(targets[0], t, noise = 0.0002, random = random)
            f.copy(features = f.features!!.copy(centreU = f.features!!.centreV, centreV = f.features!!.centreU))
        }
        assertTrue(rotated.toString(), rotated.isEmpty())
    }

    @Test
    fun afterASelectionNothingIsSelectedForTheRefractoryTime() {
        val detector = PursuitDetector(targets)
        val random = Random(2)
        val selections = run(detector, frames = 150) { t -> follow(targets[1], t, noise = 0.0002, random = random) }
        assertTrue(selections.size >= 2)
        assertTrue(selections.zipWithNext().all { (a, b) -> b.first - a.first >= 1_000_000_000L })
    }

    @Test
    fun aLostFaceEmptiesTheWindow() {
        val detector = PursuitDetector(targets)
        val random = Random(4)
        for (i in 0 until 9) detector.onFrame(follow(targets[2], i * frameNanos, 0.0, random))
        detector.onFrame(GazeFrame(9 * frameNanos, TrackingState.FACE_LOST, null))
        // The window starts again: 9 more frames are not enough for a candidate.
        var step: PursuitStep? = null
        for (i in 10 until 19) step = detector.onFrame(follow(targets[2], i * frameNanos, 0.0, random))
        assertNull(step!!.candidate)
    }
}
