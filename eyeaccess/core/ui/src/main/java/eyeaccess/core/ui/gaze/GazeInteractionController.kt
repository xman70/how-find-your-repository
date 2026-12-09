package eyeaccess.core.ui.gaze

import eyeaccess.core.engine.interaction.DwellConfig
import eyeaccess.core.engine.interaction.InteractionEngine
import eyeaccess.core.engine.interaction.InteractionFrame
import eyeaccess.core.engine.interaction.ResolverConfig
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.engine.interaction.millisToNanos
import eyeaccess.core.model.DwellTimeLimits
import eyeaccess.core.model.GazeSample

/**
 * Connects the pure [InteractionEngine] to the targets on screen.
 *
 * For every pointer sample it resolves the target, advances the dwell and, when a dwell
 * completes on a standard target, runs that target's action, which is the same action a
 * tap performs. Plain Kotlin, so it is unit-tested on the JVM. Not thread-safe: call it
 * from the main thread.
 */
class GazeInteractionController(
    resolverConfig: ResolverConfig,
    dwellConfig: DwellConfig = DwellConfig(),
) {
    val registry = GazeTargetRegistry()

    private val engine = InteractionEngine(resolverConfig, dwellConfig)

    /** The user's dwell time. Values outside [DwellTimeLimits] are clamped. */
    var dwellTimeMillis: Int = DwellTimeLimits.DEFAULT_MILLIS
        set(value) {
            val clamped = DwellTimeLimits.clamp(value)
            field = clamped
            engine.dwellTimeNanos = millisToNanos(clamped.toLong())
        }

    init {
        engine.dwellTimeNanos = millisToNanos(dwellTimeMillis.toLong())
    }

    val isPaused: Boolean get() = engine.isPaused

    /** Pauses gaze interaction, for example after a tap on the pause control. */
    fun pause() = engine.pause()

    /** Resumes gaze interaction, for example after a tap on the resume control. */
    fun resume() = engine.resume()

    /**
     * Processes one sample and returns the resulting frame.
     *
     * Selecting a [TargetRole.PAUSE_TOGGLE] target changes the pause state inside the engine.
     * Its action is not run as well, so that the state is not toggled twice.
     */
    fun onSample(sample: GazeSample): InteractionFrame {
        val frame = engine.onSample(sample, registry.targets())
        val selected = frame.selected
        if (selected != null && registry.target(selected)?.role == TargetRole.STANDARD) {
            registry.actionFor(selected)?.invoke()
        }
        return frame
    }
}
