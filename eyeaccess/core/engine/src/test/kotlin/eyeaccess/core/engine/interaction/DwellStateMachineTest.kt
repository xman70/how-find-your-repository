package eyeaccess.core.engine.interaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scenario tests for [DwellStateMachine] (TEST_PLAN TP-UNIT-04, worked examples). */
class DwellStateMachineTest {

    private val a = TargetId("a")
    private val b = TargetId("b")
    private val required = ms(1_000)
    private val config = DwellConfig(
        graceNanos = ms(200),
        cooldownNanos = ms(500),
        decayRate = 1.0,
        maxStepNanos = ms(100),
        resumeStableNanos = ms(300),
    )

    private fun ms(value: Long): Long = millisToNanos(value)

    /** Feeds one input every [periodMs] from [fromMs] to [toMs] inclusive; returns selection times in ms. */
    private fun DwellStateMachine.feed(
        fromMs: Long,
        toMs: Long,
        periodMs: Long = 20,
        input: (Long) -> DwellInput,
    ): List<Pair<Long, TargetId>> {
        val selections = mutableListOf<Pair<Long, TargetId>>()
        var t = fromMs
        while (t <= toMs) {
            val step = step(input(ms(t)))
            step.selected?.let { selections += t to it }
            t += periodMs
        }
        return selections
    }

    private fun on(target: TargetId, requiredNanos: Long = required): (Long) -> DwellInput =
        { t -> DwellInput.OnTarget(t, target, requiredNanos) }

    private val off: (Long) -> DwellInput = { t -> DwellInput.OffTarget(t) }
    private val blink: (Long) -> DwellInput = { t -> DwellInput.NoPoint(t) }
    private val lost: (Long) -> DwellInput = { t -> DwellInput.Unavailable(t) }

    @Test
    fun selectsOnceTheRequiredDwellHasAccumulated() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 2_000, input = on(a))
        assertEquals(listOf(1_000L to a), selections)
    }

    @Test
    fun reportsProgressWhileDwelling() {
        val machine = DwellStateMachine(config)
        machine.feed(0, 480, input = on(a))
        val step = machine.step(DwellInput.OnTarget(ms(500), a, required))
        assertEquals(a, step.focusedTarget)
        assertEquals(0.5f, step.progress, 1e-6f)
    }

    @Test
    fun leavingForLongerThanGraceAbandonsTheDwell() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 900, input = on(a)) +
            machine.feed(920, 1_180, input = off) +
            machine.feed(1_200, 2_000, input = on(a))
        // The second visit starts from zero at 1,200 ms and would finish at 2,200 ms.
        assertTrue(selections.isEmpty())
    }

    @Test
    fun shortExcursionKeepsDecayedProgress() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 800, input = on(a)) +
            machine.feed(820, 900, input = off) +
            machine.feed(920, 2_000, input = on(a))
        // 800 ms built up; 100 ms of decay (820 to 920 ms) leaves 700 ms; 300 ms more ends at 1,220 ms.
        assertEquals(listOf(1_220L to a), selections)
    }

    @Test
    fun blinkNeverSelectsAndKeepsShortDwell() {
        val machine = DwellStateMachine(config)
        val beforeBlink = machine.feed(0, 980, input = on(a))
        val duringBlink = machine.feed(1_000, 1_100, input = blink)
        val afterBlink = machine.feed(1_120, 2_000, input = on(a))
        assertTrue(beforeBlink.isEmpty())
        assertTrue("a blink must never complete a dwell", duringBlink.isEmpty())
        // 980 ms built up; 120 ms of decay (1,000 to 1,120 ms) leaves 860 ms; 140 ms more ends at 1,260 ms.
        assertEquals(listOf(1_260L to a), afterBlink)
    }

    @Test
    fun movingToAnotherTargetRestartsTheDwell() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 900, input = on(a)) + machine.feed(920, 2_000, input = on(b))
        assertEquals(listOf(1_920L to b), selections)
    }

    @Test
    fun staringAtTheSelectedTargetDoesNotRepeat() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 5_000, input = on(a))
        assertEquals(listOf(1_000L to a), selections)
    }

    @Test
    fun lookAwayReArmsTheSameTargetAfterTheCooldown() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 1_000, input = on(a)) +
            machine.feed(1_020, 1_020, input = off) +
            machine.feed(1_040, 3_000, input = on(a))
        // Cooldown ends at 1,500 ms; the new dwell starts there and ends at 2,500 ms.
        assertEquals(listOf(1_000L to a, 2_500L to a), selections)
    }

    @Test
    fun blinkDoesNotReArmTheSameTarget() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 1_000, input = on(a)) +
            machine.feed(1_020, 1_060, input = blink) +
            machine.feed(1_080, 5_000, input = on(a))
        assertEquals(listOf(1_000L to a), selections)
    }

    @Test
    fun anotherTargetCanBeSelectedAfterTheCooldown() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 1_000, input = on(a)) + machine.feed(1_020, 3_000, input = on(b))
        assertEquals(listOf(1_000L to a, 2_500L to b), selections)
    }

    @Test
    fun lostTrackingSuspendsAndNeedsStableTrackingFirst() {
        val machine = DwellStateMachine(config)
        val selections = machine.feed(0, 800, input = on(a)) +
            machine.feed(820, 820, input = lost) +
            machine.feed(840, 3_000, input = on(a))
        // Tracking usable again at 840 ms; stable after 300 ms (1,140 ms); full dwell ends at 2,140 ms.
        assertEquals(listOf(2_140L to a), selections)
    }

    @Test
    fun gapsInTheSampleStreamAreNotCountedAsDwell() {
        val machine = DwellStateMachine(config)
        machine.step(DwellInput.OnTarget(ms(0), a, required))
        val step = machine.step(DwellInput.OnTarget(ms(5_000), a, required))
        assertNull(step.selected)
        assertEquals(0.1f, step.progress, 1e-6f)
    }

    @Test
    fun anOlderSampleIsIgnored() {
        val machine = DwellStateMachine(config)
        machine.feed(0, 980, input = on(a))
        val before = machine.state
        val step = machine.step(DwellInput.OnTarget(ms(500), a, required))
        assertNull(step.selected)
        assertEquals(before, machine.state)
    }

    @Test
    fun resetAbandonsTheDwell() {
        val machine = DwellStateMachine(config)
        machine.feed(0, 900, input = on(a))
        machine.reset()
        assertEquals(DwellState.Idle, machine.state)
        val selections = machine.feed(920, 1_800, input = on(a))
        assertTrue(selections.isEmpty())
    }
}
