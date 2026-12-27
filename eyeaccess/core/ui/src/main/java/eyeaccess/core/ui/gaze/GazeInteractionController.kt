package eyeaccess.core.ui.gaze

import eyeaccess.core.engine.interaction.DwellConfig
import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.InteractionEngine
import eyeaccess.core.engine.interaction.InteractionFrame
import eyeaccess.core.engine.interaction.ResolverConfig
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.engine.interaction.millisToNanos
import eyeaccess.core.model.Bounds
import eyeaccess.core.model.DwellTimeLimits
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint

/**
 * Connects the pure [InteractionEngine] to the targets on screen.
 *
 * For every pointer sample it resolves the target, advances the dwell and, when a dwell
 * completes, runs the target's action, which is the same action a tap performs. A dwell on the
 * pause button has then already paused or resumed the engine; its action tells the app. Plain
 * Kotlin, so it is unit-tested on the JVM. Not thread-safe: call it from the main thread.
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

    /**
     * Scanning mode (ADR-036): only the Select bar ([TargetRole.SWITCH]) and the pause button
     * ([TargetRole.PAUSE_TOGGLE]) respond to dwell; the screen's own controls are reached by
     * scanning.
     */
    var scanning: Boolean = false

    /**
     * Called after a dwell selects a standard target with the eye pointer, with the mean pointer
     * position during the dwell and the target's bounds, for drift correction (ADR-038).
     */
    var onEyeSelection: ((pointerMean: ScreenPoint, target: Bounds) -> Unit)? = null

    private var dwellTarget: TargetId? = null
    private var sumX = 0.0
    private var sumY = 0.0
    private var pointCount = 0

    val isPaused: Boolean get() = engine.isPaused

    fun pause() = engine.pause()

    fun resume() = engine.resume()

    /** The targets that respond to dwell now. */
    fun dwellTargets(): List<GazeTarget> {
        val all = registry.targets()
        return if (scanning) all.filter { it.role != TargetRole.STANDARD } else all
    }

    fun onSample(sample: GazeSample): InteractionFrame {
        val frame = engine.onSample(sample, dwellTargets())
        val selected = frame.selected
        if (selected == null) {
            accumulate(frame.focusedTarget, sample)
            return frame
        }
        accumulate(selected, sample)
        val target = registry.target(selected)
        if (target != null) {
            if (target.role == TargetRole.STANDARD && sample.inputKind == InputKind.EYE_GAZE && pointCount > 0) {
                onEyeSelection?.invoke(ScreenPoint((sumX / pointCount).toFloat(), (sumY / pointCount).toFloat()), target.bounds)
            }
            registry.actionFor(selected)?.invoke()
        }
        clearDwellPoints(null)
        return frame
    }

    /** Sums the pointer positions of the current dwell, for its mean. */
    private fun accumulate(focused: TargetId?, sample: GazeSample) {
        if (focused != dwellTarget) clearDwellPoints(focused)
        val point = sample.point ?: return
        if (focused == null) return
        sumX += point.x
        sumY += point.y
        pointCount += 1
    }

    private fun clearDwellPoints(target: TargetId?) {
        dwellTarget = target
        sumX = 0.0
        sumY = 0.0
        pointCount = 0
    }
}
