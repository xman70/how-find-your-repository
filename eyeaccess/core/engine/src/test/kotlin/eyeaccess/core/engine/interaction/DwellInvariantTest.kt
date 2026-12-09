package eyeaccess.core.engine.interaction

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * TEST_PLAN TP-UNIT-04: the dwell invariants hold on at least 10,000 generated input sequences.
 *
 * Each sequence is a series of segments: the pointer stays on one target, off target, in a
 * blink or without tracking for a random time, sampled at a jittered camera rate, with rare
 * long gaps. An independent oracle then checks every selection the machine made.
 */
class DwellInvariantTest {

    private val config = DwellConfig(
        graceNanos = millisToNanos(200),
        cooldownNanos = millisToNanos(500),
        decayRate = 1.0,
        maxStepNanos = millisToNanos(100),
        resumeStableNanos = millisToNanos(300),
    )

    private val targets = listOf(TargetId("a"), TargetId("b"), TargetId("c"))
    private val requiredFor = mapOf(
        targets[0] to millisToNanos(400),
        targets[1] to millisToNanos(1_000),
        targets[2] to millisToNanos(1_500),
    )

    private sealed interface Kind {
        data class On(val target: TargetId) : Kind
        data object Off : Kind
        data object Blink : Kind
        data object Lost : Kind
    }

    private fun randomKind(random: Random): Kind {
        val roll = random.nextInt(100)
        return when {
            roll < 60 -> Kind.On(targets[random.nextInt(targets.size)])
            roll < 78 -> Kind.Off
            roll < 92 -> Kind.Blink
            else -> Kind.Lost
        }
    }

    private fun generate(random: Random): List<DwellInput> {
        val inputs = mutableListOf<DwellInput>()
        var t = millisToNanos(random.nextLong(0, 10_000))
        val segments = random.nextInt(5, 40)
        repeat(segments) {
            val kind = randomKind(random)
            val durationMs = when (kind) {
                is Kind.On -> random.nextLong(20, 2_500)
                Kind.Off -> random.nextLong(10, 600)
                Kind.Blink -> random.nextLong(50, 400)
                Kind.Lost -> random.nextLong(10, 1_500)
            }
            val end = t + millisToNanos(durationMs)
            while (t < end) {
                inputs += when (kind) {
                    is Kind.On -> DwellInput.OnTarget(t, kind.target, requiredFor.getValue(kind.target))
                    Kind.Off -> DwellInput.OffTarget(t)
                    Kind.Blink -> DwellInput.NoPoint(t)
                    Kind.Lost -> DwellInput.Unavailable(t)
                }
                // Camera-like sampling (about 15 to 60 fps) with rare long gaps; strictly increasing.
                val stepMs = if (random.nextInt(200) == 0) random.nextLong(150, 3_000) else random.nextLong(16, 70)
                t += millisToNanos(stepMs)
            }
        }
        return inputs
    }

    @Test
    fun invariantsHoldOnTenThousandGeneratedSequences() {
        val random = Random(20_261_208)
        var totalSelections = 0
        repeat(10_000) { index ->
            val inputs = generate(random)
            val machine = DwellStateMachine(config)
            val selections = inputs.mapIndexedNotNull { i, input -> machine.step(input).selected?.let { i to it } }
            totalSelections += selections.size
            checkInvariants(index, inputs, selections)
        }
        // The generator must actually exercise selections, or the invariants are vacuous.
        assertTrue("too few selections generated: $totalSelections", totalSelections > 10_000)
    }

    private fun checkInvariants(sequence: Int, inputs: List<DwellInput>, selections: List<Pair<Int, TargetId>>) {
        fun failAt(i: Int, message: String): Nothing =
            throw AssertionError("sequence $sequence, sample $i: $message")

        var previous: Pair<Int, TargetId>? = null
        for ((i, target) in selections) {
            val input = inputs[i]

            // 1. Selections happen only on a sample that is on the selected target:
            //    never on a blink, off target or while tracking is unavailable.
            if (input !is DwellInput.OnTarget || input.target != target) {
                failAt(i, "selected $target on $input")
            }

            // 2. Accumulated dwell: on-target time on this target, counting only consecutive
            //    on-target pairs and capping each step, since the last event that must restart
            //    the dwell (another target, lost tracking or the previous selection), is at
            //    least the required time. The machine also decays progress, so it can only be
            //    stricter than this bound.
            var onTime = 0L
            var j = i
            while (j > 0) {
                val current = inputs[j]
                val before = inputs[j - 1]
                if (before is DwellInput.Unavailable) break
                if (before is DwellInput.OnTarget && before.target != target) break
                if (previous != null && j - 1 == previous.first) break
                if (current is DwellInput.OnTarget && current.target == target &&
                    before is DwellInput.OnTarget && before.target == target
                ) {
                    onTime += (current.timestampNanos - before.timestampNanos).coerceAtMost(config.maxStepNanos)
                }
                j--
            }
            if (onTime < input.requiredDwellNanos) {
                failAt(i, "selected after only ${onTime / 1_000_000} ms on target")
            }

            // 3. Cooldown: no selection within the cooldown of the previous one.
            if (previous != null) {
                val gap = input.timestampNanos - inputs[previous.first].timestampNanos
                if (gap < config.cooldownNanos) failAt(i, "selected during cooldown")
            }

            // 4. The same target twice in a row needs a look-away (or lost tracking) in between.
            if (previous != null && previous.second == target) {
                val lookedAway = (previous.first + 1 until i).any { k ->
                    val between = inputs[k]
                    between is DwellInput.OffTarget ||
                        between is DwellInput.Unavailable ||
                        (between is DwellInput.OnTarget && between.target != target)
                }
                if (!lookedAway) failAt(i, "re-selected $target without a look-away")
            }

            // 5. After lost tracking, selections wait for stable tracking plus a full dwell.
            val lastLost = (i - 1 downTo 0).firstOrNull { inputs[it] is DwellInput.Unavailable }
            if (lastLost != null && (previous == null || lastLost > previous.first)) {
                val sinceLost = input.timestampNanos - inputs[lastLost].timestampNanos
                if (sinceLost < config.resumeStableNanos + input.requiredDwellNanos) {
                    failAt(i, "selected too soon after lost tracking")
                }
            }

            previous = i to target
        }
    }
}
