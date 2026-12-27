package eyeaccess.core.ui.gaze

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.interaction.InteractionFrame
import eyeaccess.core.engine.interaction.ResolverConfig
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.engine.interaction.millisToNanos
import eyeaccess.core.engine.scanning.ScanConfig
import eyeaccess.core.engine.scanning.ScanFocus
import eyeaccess.core.engine.scanning.ScanningController
import eyeaccess.core.model.Bounds
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.ScreenPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Compose-facing state of gaze interaction: the registered targets, the latest frame and, in
 * scanning mode (ADR-036), the highlighted row or item. Created by [InteractionHost] and read by
 * gaze-aware components through [LocalInteractionHost].
 */
@Stable
class InteractionHostState internal constructor(private val controller: GazeInteractionController) {

    internal val registry: GazeTargetRegistry get() = controller.registry

    /** The result of the latest pointer sample, or null before the first sample. */
    var frame: InteractionFrame? by mutableStateOf(null)
        private set

    /** Whether gaze interaction is paused. */
    var isPaused: Boolean by mutableStateOf(false)
        private set

    /** Whether scanning mode is on (ADR-036). */
    var isScanning: Boolean by mutableStateOf(false)
        private set

    /** The highlighted row or item in scanning mode, or null when nothing is highlighted. */
    var scanFocus: ScanFocus? by mutableStateOf(null)
        private set

    internal var dwellTimeMillis: Int
        get() = controller.dwellTimeMillis
        set(value) {
            controller.dwellTimeMillis = value
        }

    internal var onEyeSelection: ((pointerMean: ScreenPoint, target: Bounds) -> Unit)?
        get() = controller.onEyeSelection
        set(value) {
            controller.onEyeSelection = value
        }

    private var scanner: ScanningController? = null
    private var scanStepMillis: Int? = null
    private var lastSampleNanos: Long? = null

    /** Dwell progress of target [id], 0..1. It is 0 unless [id] is the focused target. */
    fun progressFor(id: TargetId): Float {
        val current = frame ?: return 0f
        return if (current.focusedTarget == id) current.progress else 0f
    }

    /**
     * Pauses or resumes for the app, for example after a touch on the pause button. After a dwell
     * on that button nothing is left to do here: the engine has changed by itself, and it must keep
     * its memory of that dwell, or the button would change back while the pointer still rests on it.
     */
    internal fun setPaused(paused: Boolean) {
        if (paused == controller.isPaused) return
        if (paused) controller.pause() else controller.resume()
        isPaused = paused
        frame = null
    }

    /**
     * Turns scanning mode on with a step of [stepMillis], or off with null. Turning it on again
     * starts at the top.
     */
    internal fun setScanStep(stepMillis: Int?) {
        if (stepMillis == scanStepMillis) return
        scanStepMillis = stepMillis
        if (stepMillis == null) {
            scanner = null
            controller.scanning = false
            isScanning = false
            scanFocus = null
            return
        }
        val config = ScanConfig(stepNanos = millisToNanos(stepMillis.toLong()))
        val current = scanner
        if (current == null) scanner = ScanningController(config) else current.config = config
        controller.scanning = true
        isScanning = true
    }

    /**
     * The select input of scanning mode, used by the Select bar, a key and the facial-gesture
     * switch: selects the highlighted row or item and runs the item's action, which is the same
     * action a tap performs. Does nothing outside scanning mode or when nothing is highlighted.
     */
    fun selectHighlighted() {
        val scanner = scanner ?: return
        val now = lastSampleNanos ?: return
        val selected = scanner.select(now)
        scanFocus = scanner.focus
        if (selected != null) controller.registry.actionFor(selected)?.invoke()
    }

    internal fun onSample(sample: GazeSample) {
        // Set first: a dwell on the Select bar selects through selectHighlighted() during onSample.
        lastSampleNanos = sample.timestampNanos
        val next = controller.onSample(sample)
        frame = next
        isPaused = next.paused
        val scanner = scanner ?: return
        // While the pointer rests on the Select bar or the pause button, the highlight stays.
        val role = next.focusedTarget?.let { controller.registry.target(it)?.role }
        val holding = role != null && role != TargetRole.STANDARD
        scanFocus = scanner.update(controller.registry.targets(), sample.timestampNanos, hold = holding)
    }
}

/** The [InteractionHostState] of the enclosing [InteractionHost], or null outside one. */
val LocalInteractionHost = staticCompositionLocalOf<InteractionHostState?> { null }

/** Distance within which a pointer just outside every target still selects the nearest one. */
private val MagnetismRadius: Dp = 16.dp

/** Margin by which the focused target is grown before the pointer counts as having left it. */
private val HysteresisMargin: Dp = 12.dp

/**
 * Hosts gaze interaction for [content].
 *
 * Every sample from [samples] is passed through target resolution and the dwell engine; a
 * completed dwell runs the action of the target. Null samples are ignored. The samples come from
 * the camera pipeline; EyeAccess never simulates them.
 *
 * @param paused whether interaction is paused (ADR-023). Then only the pause button
 *   ([TargetRole.PAUSE_TOGGLE]) can be selected, with a longer dwell. Its action must change this
 *   value, as a tap on it does. Keep passing every sample: the button can be selected again only
 *   after the pointer was seen elsewhere.
 * @param scanStepMillis the scanning step (ADR-036), or null for dwell, the default. In scanning
 *   mode the highlight moves on with the samples, and only the Select bar ([TargetRole.SWITCH])
 *   and the pause button respond to dwell.
 * @param switchPresses presses of the scanning select input from outside the screen: a key or
 *   the facial-gesture switch. Pass a remembered flow.
 * @param onEyeSelection called after a dwell with eye gaze selects an ordinary target, with the
 *   mean pointer position during the dwell and the target's bounds (drift correction, ADR-038).
 */
@Composable
fun InteractionHost(
    samples: StateFlow<GazeSample?>,
    dwellTimeMillis: Int,
    paused: Boolean = false,
    scanStepMillis: Int? = null,
    switchPresses: Flow<Unit>? = null,
    onEyeSelection: ((pointerMean: ScreenPoint, target: Bounds) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val state = remember(density) {
        val config = with(density) {
            ResolverConfig(
                magnetismRadiusPx = MagnetismRadius.toPx(),
                hysteresisMarginPx = HysteresisMargin.toPx(),
            )
        }
        InteractionHostState(GazeInteractionController(config))
    }
    SideEffect {
        state.dwellTimeMillis = dwellTimeMillis
        state.setPaused(paused)
        state.setScanStep(scanStepMillis)
        state.onEyeSelection = onEyeSelection
    }
    LaunchedEffect(state, samples) {
        samples.collect { sample ->
            if (sample != null) state.onSample(sample)
        }
    }
    LaunchedEffect(state, switchPresses) {
        switchPresses?.collect { state.selectHighlighted() }
    }
    CompositionLocalProvider(LocalInteractionHost provides state, content = content)
}
