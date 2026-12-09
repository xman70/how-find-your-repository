package eyeaccess.core.engine.interaction

import eyeaccess.core.model.DwellTimeLimits
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.TrackingState

/**
 * What the UI needs after one pointer sample.
 *
 * @property focusedTarget the target whose dwell progress is shown, if any.
 * @property progress dwell progress of [focusedTarget], 0..1.
 * @property selected the target selected by this sample, if any.
 * @property paused whether interaction is paused after this sample.
 * @property suspended whether selections are suspended because tracking is unusable.
 */
data class InteractionFrame(
    val timestampNanos: Long,
    val focusedTarget: TargetId?,
    val progress: Float,
    val selected: TargetId?,
    val paused: Boolean,
    val suspended: Boolean,
)

/**
 * Combines target resolution, pause control and the dwell state machine.
 *
 * The UI registers its targets and passes every [GazeSample] to [onSample]. The engine
 * holds no clock and no thread (rule R-3) and is not thread-safe: call it from one thread.
 */
class InteractionEngine(
    resolverConfig: ResolverConfig,
    dwellConfig: DwellConfig = DwellConfig(),
    private val pauseController: PauseController = PauseController(),
) {
    private val resolver = TargetResolver(resolverConfig)
    private val dwell = DwellStateMachine(dwellConfig)

    /** The user's dwell time. Pause-toggle targets use a multiple of it while paused. */
    var dwellTimeNanos: Long = millisToNanos(DwellTimeLimits.DEFAULT_MILLIS.toLong())
        set(value) {
            require(value > 0L) { "dwellTimeNanos must be positive" }
            field = value
        }

    val isPaused: Boolean get() = pauseController.isPaused

    /** Pauses interaction, for example when the user taps the pause control. */
    fun pause() {
        pauseController.pause()
        dwell.reset()
    }

    /** Resumes interaction, for example when the user taps the resume control. */
    fun resume() {
        pauseController.resume()
        dwell.reset()
    }

    fun onSample(sample: GazeSample, targets: List<GazeTarget>): InteractionFrame {
        val t = sample.timestampNanos
        val point = sample.point
        val input: DwellInput = when {
            sample.state != TrackingState.TRACKING -> DwellInput.Unavailable(t)
            point == null -> DwellInput.NoPoint(t)
            else -> {
                val eligible = targets.filter(pauseController::isEligible)
                val hit = resolver.resolve(point, eligible, dwell.currentTarget)
                if (hit == null) {
                    DwellInput.OffTarget(t)
                } else {
                    DwellInput.OnTarget(t, hit.id, requiredDwellNanos(hit))
                }
            }
        }

        val step = dwell.step(input)
        val selected = step.selected?.let { id -> targets.firstOrNull { it.id == id } }
        if (selected != null) pauseController.onSelected(selected)

        return InteractionFrame(
            timestampNanos = t,
            focusedTarget = step.focusedTarget,
            progress = step.progress,
            selected = selected?.id,
            paused = pauseController.isPaused,
            suspended = step.state is DwellState.Suspended,
        )
    }

    private fun requiredDwellNanos(target: GazeTarget): Long =
        (dwellTimeNanos * pauseController.dwellFactor(target)).toLong().coerceAtLeast(1L)
}
