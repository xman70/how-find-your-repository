package eyeaccess.core.engine.interaction

/** What the pointer did at one instant, as seen by the dwell state machine. */
sealed interface DwellInput {
    val timestampNanos: Long

    /** The pointer is on [target], which needs [requiredDwellNanos] of dwell to be selected. */
    data class OnTarget(
        override val timestampNanos: Long,
        val target: TargetId,
        val requiredDwellNanos: Long,
    ) : DwellInput {
        init {
            require(requiredDwellNanos > 0L) { "requiredDwellNanos must be positive" }
        }
    }

    /** The pointer is on the screen but on no target. */
    data class OffTarget(override val timestampNanos: Long) : DwellInput

    /** Tracking runs but there is no pointer at this instant, for example during a blink. */
    data class NoPoint(override val timestampNanos: Long) : DwellInput

    /** Tracking is not usable: the face is lost, or the tracker is stopped, paused or failing. */
    data class Unavailable(override val timestampNanos: Long) : DwellInput
}

/** States of the dwell state machine (ARCHITECTURE.md §9.1). */
sealed interface DwellState {

    data object Idle : DwellState

    /** Dwell is building up on [target]. */
    data class Dwelling(
        val target: TargetId,
        val accumulatedNanos: Long,
        val requiredNanos: Long,
        val lastSampleNanos: Long,
    ) : DwellState

    /** The pointer left [target] at [leftAtNanos]; progress decays until it returns or grace ends. */
    data class Grace(
        val target: TargetId,
        val accumulatedNanos: Long,
        val requiredNanos: Long,
        val leftAtNanos: Long,
        val lastSampleNanos: Long,
    ) : DwellState

    /**
     * [target] was just selected. Nothing can be selected before [untilNanos], and [target]
     * itself only after the pointer has left it ([rearmed]).
     */
    data class Cooldown(
        val target: TargetId,
        val untilNanos: Long,
        val rearmed: Boolean,
    ) : DwellState

    /** Tracking is unusable. [stableSinceNanos] is when it became usable again, if it has. */
    data class Suspended(val stableSinceNanos: Long?) : DwellState
}

/** Result of one step. [selected] is non-null only on the step that completes a dwell. */
data class DwellStep(val state: DwellState, val selected: TargetId?) {

    /** The target whose progress is shown, if any. */
    val focusedTarget: TargetId?
        get() = when (state) {
            is DwellState.Dwelling -> state.target
            is DwellState.Grace -> state.target
            else -> null
        }

    /** Dwell progress of [focusedTarget], 0..1. */
    val progress: Float
        get() = when (state) {
            is DwellState.Dwelling -> fraction(state.accumulatedNanos, state.requiredNanos)
            is DwellState.Grace -> fraction(state.accumulatedNanos, state.requiredNanos)
            else -> 0f
        }

    private fun fraction(accumulated: Long, required: Long): Float =
        (accumulated.toDouble() / required.toDouble()).coerceIn(0.0, 1.0).toFloat()
}

/**
 * Dwell selection as a pure state machine. Time is always a parameter (rule R-3).
 *
 * Invariants (TEST_PLAN TP-UNIT-04):
 * - A selection needs accumulated dwell of at least the required time on one target.
 * - Nothing is selected while tracking is unavailable, or before it has been stable again.
 * - Nothing is selected during the cooldown, and the same target needs a look-away first.
 * - Nothing is selected by a sample without a pointer, such as a blink.
 *
 * Not thread-safe: drive it from one thread.
 */
class DwellStateMachine(private val config: DwellConfig = DwellConfig()) {

    var state: DwellState = DwellState.Idle
        private set

    private var lastTimestampNanos: Long = Long.MIN_VALUE

    // Time before which no selection may complete. Kept outside the states so that the
    // cooldown also holds when lost tracking interrupts it.
    private var selectionBlockedUntilNanos: Long = Long.MIN_VALUE

    /** The target the machine is attached to; the resolver keeps it under hysteresis. */
    val currentTarget: TargetId?
        get() = when (val s = state) {
            is DwellState.Dwelling -> s.target
            is DwellState.Grace -> s.target
            is DwellState.Cooldown -> s.target
            else -> null
        }

    /** Abandons any dwell in progress. */
    fun reset() {
        state = DwellState.Idle
    }

    /**
     * Advances the machine by one input. An input older than the previous one is ignored,
     * because the tracker delivers samples in time order and an older one carries no new
     * information.
     */
    fun step(input: DwellInput): DwellStep {
        if (input.timestampNanos < lastTimestampNanos) return DwellStep(state, selected = null)
        lastTimestampNanos = input.timestampNanos
        val (next, selected) = transition(state, input)
        state = next
        return DwellStep(next, selected)
    }

    private fun transition(current: DwellState, input: DwellInput): Pair<DwellState, TargetId?> {
        if (input is DwellInput.Unavailable) {
            return DwellState.Suspended(stableSinceNanos = null) to null
        }
        return when (current) {
            is DwellState.Idle -> fromIdle(input)
            is DwellState.Dwelling -> fromDwelling(current, input)
            is DwellState.Grace -> fromGrace(current, input)
            is DwellState.Cooldown -> fromCooldown(current, input)
            is DwellState.Suspended -> fromSuspended(current, input)
        }
    }

    private fun fromIdle(input: DwellInput): Pair<DwellState, TargetId?> = when (input) {
        is DwellInput.OnTarget -> startDwelling(input)
        else -> DwellState.Idle to null
    }

    private fun fromDwelling(s: DwellState.Dwelling, input: DwellInput): Pair<DwellState, TargetId?> =
        when (input) {
            is DwellInput.OnTarget ->
                if (input.target == s.target) {
                    val step = (input.timestampNanos - s.lastSampleNanos).coerceIn(0L, config.maxStepNanos)
                    val accumulated = s.accumulatedNanos + step
                    if (accumulated >= input.requiredDwellNanos && input.timestampNanos >= selectionBlockedUntilNanos) {
                        selectionBlockedUntilNanos = input.timestampNanos + config.cooldownNanos
                        DwellState.Cooldown(
                            target = s.target,
                            untilNanos = input.timestampNanos + config.cooldownNanos,
                            rearmed = false,
                        ) to s.target
                    } else {
                        DwellState.Dwelling(s.target, accumulated, input.requiredDwellNanos, input.timestampNanos) to null
                    }
                } else {
                    // Moving to another target restarts the dwell (this also defeats content
                    // that moves under the pointer to capture a dwell).
                    startDwelling(input)
                }

            is DwellInput.OffTarget, is DwellInput.NoPoint ->
                DwellState.Grace(
                    target = s.target,
                    accumulatedNanos = s.accumulatedNanos,
                    requiredNanos = s.requiredNanos,
                    leftAtNanos = input.timestampNanos,
                    lastSampleNanos = input.timestampNanos,
                ) to null

            is DwellInput.Unavailable -> DwellState.Suspended(stableSinceNanos = null) to null
        }

    private fun fromGrace(s: DwellState.Grace, input: DwellInput): Pair<DwellState, TargetId?> {
        val t = input.timestampNanos
        val decay = ((t - s.lastSampleNanos).coerceAtLeast(0L) * config.decayRate).toLong()
        val remaining = (s.accumulatedNanos - decay).coerceAtLeast(0L)
        val expired = t - s.leftAtNanos > config.graceNanos
        return when (input) {
            is DwellInput.OnTarget ->
                if (input.target == s.target && !expired) {
                    DwellState.Dwelling(s.target, remaining, input.requiredDwellNanos, t) to null
                } else {
                    startDwelling(input)
                }

            is DwellInput.OffTarget, is DwellInput.NoPoint ->
                if (expired || remaining == 0L) {
                    DwellState.Idle to null
                } else {
                    s.copy(accumulatedNanos = remaining, lastSampleNanos = t) to null
                }

            is DwellInput.Unavailable -> DwellState.Suspended(stableSinceNanos = null) to null
        }
    }

    private fun fromCooldown(s: DwellState.Cooldown, input: DwellInput): Pair<DwellState, TargetId?> {
        // A blink (no pointer) is not a look-away: only a pointer seen elsewhere re-arms.
        val rearmed = s.rearmed ||
            input is DwellInput.OffTarget ||
            (input is DwellInput.OnTarget && input.target != s.target)
        return if (input.timestampNanos >= s.untilNanos && rearmed) {
            fromIdle(input)
        } else {
            s.copy(rearmed = rearmed) to null
        }
    }

    private fun fromSuspended(s: DwellState.Suspended, input: DwellInput): Pair<DwellState, TargetId?> {
        val stableSince = s.stableSinceNanos ?: input.timestampNanos
        return if (input.timestampNanos - stableSince >= config.resumeStableNanos) {
            fromIdle(input)
        } else {
            DwellState.Suspended(stableSince) to null
        }
    }

    private fun startDwelling(input: DwellInput.OnTarget): Pair<DwellState, TargetId?> =
        DwellState.Dwelling(
            target = input.target,
            accumulatedNanos = 0L,
            requiredNanos = input.requiredDwellNanos,
            lastSampleNanos = input.timestampNanos,
        ) to null
}
