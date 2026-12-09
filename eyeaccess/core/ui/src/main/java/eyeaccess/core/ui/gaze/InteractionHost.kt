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
import eyeaccess.core.model.GazeSample
import kotlinx.coroutines.flow.StateFlow

/**
 * Compose-facing state of gaze interaction: the registered targets and the latest frame.
 * Created by [InteractionHost] and read by gaze-aware components through
 * [LocalInteractionHost].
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

    internal var dwellTimeMillis: Int
        get() = controller.dwellTimeMillis
        set(value) {
            controller.dwellTimeMillis = value
        }

    /** Dwell progress of target [id], 0..1. It is 0 unless [id] is the focused target. */
    fun progressFor(id: TargetId): Float {
        val current = frame ?: return 0f
        return if (current.focusedTarget == id) current.progress else 0f
    }

    fun pause() {
        controller.pause()
        isPaused = true
        frame = null
    }

    fun resume() {
        controller.resume()
        isPaused = false
        frame = null
    }

    internal fun onSample(sample: GazeSample) {
        val next = controller.onSample(sample)
        frame = next
        isPaused = next.paused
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
 * completed dwell runs the action of the target. Null samples are ignored.
 *
 * In Phase 1 the app has no gaze source: the flow it passes never emits a sample, so gaze
 * selection is inactive, and every control works by touch and accessibility services only.
 * The camera pipeline that feeds this flow arrives in Phase 2 and Phase 3.
 */
@Composable
fun InteractionHost(
    samples: StateFlow<GazeSample?>,
    dwellTimeMillis: Int,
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
    }
    LaunchedEffect(state, samples) {
        samples.collect { sample ->
            if (sample != null) state.onSample(sample)
        }
    }
    CompositionLocalProvider(LocalInteractionHost provides state, content = content)
}
