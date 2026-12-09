package eyeaccess.core.tracking

import androidx.annotation.MainThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner

/**
 * The lifecycle the camera follows: never further on than the screen's lifecycle
 * ([LocalLifecycleOwner], which the navigation library provides) or the lifecycle of the
 * window's host, normally the activity. The camera therefore stops when the screen is left
 * and also when the app is no longer visible, whatever the navigation library does with the
 * screen's lifecycle (TEST_PLAN TP-INST-05).
 */
@Composable
internal fun rememberCameraLifecycleOwner(): LifecycleOwner {
    val screen = LocalLifecycleOwner.current
    val host = LocalView.current.findViewTreeLifecycleOwner()
    val bounded = remember(screen, host) { BoundedLifecycleOwner(listOfNotNull(screen, host).distinct()) }
    DisposableEffect(bounded) {
        bounded.attach()
        onDispose { bounded.detach() }
    }
    return bounded
}

/**
 * A lifecycle that is never further on than any of [sources]: it is started only while all of
 * them are started, and it ends ([Lifecycle.State.DESTROYED]) on [detach]. Main thread only, as
 * for every [LifecycleRegistry].
 */
internal class BoundedLifecycleOwner(private val sources: List<LifecycleOwner>) : LifecycleOwner {

    private val registry = LifecycleRegistry(this)
    private val observer = LifecycleEventObserver { _, _ -> follow() }
    private var attached = false

    override val lifecycle: Lifecycle get() = registry

    /** Starts following the sources. */
    @MainThread
    fun attach() {
        if (attached) return
        attached = true
        sources.forEach { it.lifecycle.addObserver(observer) }
        follow()
    }

    /** Stops following the sources and ends this lifecycle. */
    @MainThread
    fun detach() {
        if (!attached) return
        attached = false
        sources.forEach { it.lifecycle.removeObserver(observer) }
        moveTo(Lifecycle.State.DESTROYED)
    }

    private fun follow() {
        if (attached) moveTo(boundedState(sources.map { it.lifecycle.currentState }))
    }

    private fun moveTo(target: Lifecycle.State) {
        nextState(registry.currentState, target)?.let { registry.currentState = it }
    }
}

/** The state that all of [states] have reached: the earliest of them, or DESTROYED for none. */
internal fun boundedState(states: Collection<Lifecycle.State>): Lifecycle.State =
    states.minOrNull() ?: Lifecycle.State.DESTROYED

/**
 * The state a lifecycle at [current] moves to when it should follow [target], or null when it
 * stays: a destroyed lifecycle never restarts, no lifecycle returns to INITIALIZED, and one that
 * was never created has nothing to destroy ([LifecycleRegistry] rejects those moves).
 */
internal fun nextState(current: Lifecycle.State, target: Lifecycle.State): Lifecycle.State? = when {
    current == target -> null
    current == Lifecycle.State.DESTROYED -> null
    target == Lifecycle.State.INITIALIZED -> null
    current == Lifecycle.State.INITIALIZED && target == Lifecycle.State.DESTROYED -> null
    else -> target
}
