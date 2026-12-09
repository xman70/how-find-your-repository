package eyeaccess.core.engine.interaction

/** Nanoseconds in one millisecond. */
const val NANOS_PER_MILLISECOND: Long = 1_000_000L

/** Converts milliseconds to nanoseconds. */
fun millisToNanos(millis: Long): Long = millis * NANOS_PER_MILLISECOND

/**
 * Timing parameters of the dwell state machine (ARCHITECTURE.md §9.1).
 *
 * The required dwell time is not part of this class: it comes with every on-target input,
 * because it depends on the user's setting and on the target (resume needs a longer dwell).
 *
 * @property graceNanos how long the pointer may leave the target, or disappear in a blink,
 *   before the dwell is abandoned. Design range 150–250 ms.
 * @property cooldownNanos after a selection nothing can be selected for this long, and the
 *   same target needs a look-away first.
 * @property decayRate dwell progress lost per nanosecond spent in grace (1.0 = the rate at
 *   which it builds up).
 * @property maxStepNanos the largest time step credited between two samples, so a gap in the
 *   sample stream never counts as dwell.
 * @property resumeStableNanos tracking must be continuously usable for this long after a face
 *   loss before selections are possible again.
 */
data class DwellConfig(
    val graceNanos: Long = millisToNanos(200),
    val cooldownNanos: Long = millisToNanos(500),
    val decayRate: Double = 1.0,
    val maxStepNanos: Long = millisToNanos(100),
    val resumeStableNanos: Long = millisToNanos(300),
) {
    init {
        require(graceNanos >= 0L) { "graceNanos must not be negative" }
        require(cooldownNanos >= 0L) { "cooldownNanos must not be negative" }
        require(decayRate >= 0.0 && decayRate.isFinite()) { "decayRate must be finite and not negative" }
        require(maxStepNanos > 0L) { "maxStepNanos must be positive" }
        require(resumeStableNanos >= 0L) { "resumeStableNanos must not be negative" }
    }
}
