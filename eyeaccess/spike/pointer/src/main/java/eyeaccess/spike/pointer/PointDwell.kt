package eyeaccess.spike.pointer

import eyeaccess.core.engine.interaction.DwellConfig
import eyeaccess.core.engine.interaction.DwellInput
import eyeaccess.core.engine.interaction.DwellStateMachine
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.model.ScreenPoint
import kotlin.math.hypot

/** What a completed dwell asks for. */
sealed interface PointSelection {
    /** A tap at [point], in screen pixels: the mean of the fixation. */
    data class Tap(val point: ScreenPoint) : PointSelection

    /** One of the pointer's own targets (the action bar). */
    data class Target(val target: BarTarget) : PointSelection
}

/**
 * The result of one sample.
 *
 * @property focus where the dwell in progress is, for drawing its progress: the fixation's mean
 *   point, or null when the dwell is on a bar target or there is none.
 * @property focusedTarget the bar target the dwell is on, if any.
 * @property progress the dwell's progress, 0..1.
 * @property selection non-null only on the sample that completes a dwell.
 */
data class PointDwellStep(
    val focus: ScreenPoint?,
    val focusedTarget: BarTarget?,
    val progress: Float,
    val selection: PointSelection?,
)

/**
 * Dwell selection anywhere on the screen (ADR-046), built on the engine's [DwellStateMachine], so
 * a point needs the same dwell, cooldown and look-away as a control inside EyeAccess (ADR-007):
 *
 * - Samples within [radiusPx] of the first point of a fixation (its anchor) build up its dwell.
 * - One sample outside the anchor counts like a blink: the dwell waits (the machine's grace
 *   period) and nothing is re-armed, so a noisy sample cannot start a second tap. A second sample
 *   near that one starts a new fixation, with a new identity.
 * - A completed dwell taps once at the fixation's mean. The same fixation is never tapped again:
 *   the machine needs a new fixation first, so staring at one place gives one tap, never a series.
 * - A sample on a bar target dwells on that target instead.
 * - Unusable tracking suspends everything; a sample without a point (a blink) selects nothing.
 *
 * Pure and not thread-safe: drive it from one thread.
 */
class PointDwell(private val radiusPx: Float, config: DwellConfig = DwellConfig()) {

    init {
        require(radiusPx > 0f && radiusPx.isFinite()) { "radiusPx must be positive and finite" }
    }

    private val machine = DwellStateMachine(config)
    private var serial = 0L
    private var anchor: ScreenPoint? = null
    private var anchorId: TargetId? = null
    private var candidate: ScreenPoint? = null
    private var sumX = 0.0
    private var sumY = 0.0
    private var count = 0

    /** Abandons any dwell in progress, for example when the pointer is paused or restarted. */
    fun reset() {
        machine.reset()
        anchor = null
        anchorId = null
        candidate = null
        count = 0
    }

    /**
     * Advances by one sample.
     *
     * @param usable whether tracking is usable at this instant (the sample's state is TRACKING).
     * @param point the pointer in screen pixels, or null (no estimate, for example a blink).
     * @param targetAt the bar target at a point, or null.
     * @param tapsAllowed false while the pointer is paused: a point off the bar's targets then
     *   counts as looking away from every target, so nothing but a bar target (while paused, the
     *   resume target) can be selected, and looking back at it after a selection re-arms it.
     */
    fun step(
        timestampNanos: Long,
        usable: Boolean,
        point: ScreenPoint?,
        requiredDwellNanos: Long,
        targetAt: (ScreenPoint) -> BarTarget?,
        tapsAllowed: Boolean = true,
    ): PointDwellStep {
        val input: DwellInput = when {
            !usable -> {
                dropFixation()
                DwellInput.Unavailable(timestampNanos)
            }
            point == null -> DwellInput.NoPoint(timestampNanos)
            else -> {
                val target = targetAt(point)
                if (target != null) {
                    dropFixation()
                    DwellInput.OnTarget(timestampNanos, TargetId(BAR_PREFIX + target.name), requiredDwellNanos)
                } else if (!tapsAllowed) {
                    // A real look-away, unlike a blink: after pausing by dwell the user must be
                    // able to look away and back to resume.
                    dropFixation()
                    DwellInput.OffTarget(timestampNanos)
                } else {
                    val id = followFixation(point)
                    if (id == null) DwellInput.NoPoint(timestampNanos) else DwellInput.OnTarget(timestampNanos, id, requiredDwellNanos)
                }
            }
        }
        val step = machine.step(input)
        val selected = step.selected
        val selection = when {
            selected == null -> null
            selected.value.startsWith(BAR_PREFIX) -> PointSelection.Target(BarTarget.valueOf(selected.value.removePrefix(BAR_PREFIX)))
            else -> mean()?.let { PointSelection.Tap(it) }
        }
        val focusedId = step.focusedTarget
        val focusedTarget = focusedId?.value?.takeIf { it.startsWith(BAR_PREFIX) }?.let { BarTarget.valueOf(it.removePrefix(BAR_PREFIX)) }
        val focus = if (focusedId != null && focusedId == anchorId) mean() else null
        return PointDwellStep(focus = focus, focusedTarget = focusedTarget, progress = step.progress, selection = selection)
    }

    /**
     * Updates the fixation with [point] and returns its identity, or null for a sample that is
     * a possible look-away from the current fixation.
     */
    private fun followFixation(point: ScreenPoint): TargetId? {
        val current = anchor
        if (current != null && distance(point, current) <= radiusPx) {
            candidate = null
            add(point)
            return anchorId
        }
        val previous = candidate
        if (current == null || (previous != null && distance(point, previous) <= radiusPx)) {
            startFixation(previous ?: point)
            if (previous != null) add(point)
            return anchorId
        }
        candidate = point
        return null
    }

    private fun startFixation(first: ScreenPoint) {
        serial += 1
        anchor = first
        anchorId = TargetId(POINT_PREFIX + serial)
        candidate = null
        sumX = 0.0
        sumY = 0.0
        count = 0
        add(first)
    }

    private fun dropFixation() {
        anchor = null
        anchorId = null
        candidate = null
        count = 0
    }

    private fun add(point: ScreenPoint) {
        sumX += point.x
        sumY += point.y
        count += 1
    }

    private fun mean(): ScreenPoint? =
        if (count == 0) null else ScreenPoint((sumX / count).toFloat(), (sumY / count).toFloat())

    private fun distance(a: ScreenPoint, b: ScreenPoint): Float = hypot(a.x - b.x, a.y - b.y)

    private companion object {
        const val BAR_PREFIX = "bar:"
        const val POINT_PREFIX = "point:"
    }
}
