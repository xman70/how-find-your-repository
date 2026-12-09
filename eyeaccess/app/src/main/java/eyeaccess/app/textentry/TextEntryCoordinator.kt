package eyeaccess.app.textentry

import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextEntryRequester
import eyeaccess.core.model.TextEntryResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/**
 * The app's TextEntryRequester (ARCHITECTURE §10, rule R-5): a request becomes [current], the
 * navigation shows the keyboard screen for it, and the keyboard's result completes the request.
 *
 * Callers must request from a scope that outlives their own screen, such as the app's UI scope:
 * the keyboard screen covers the caller, and the navigation disposes covered screens, which would
 * cancel a request made from the caller's composition. A request whose caller is cancelled ends
 * at once, and the keyboard closes.
 *
 * Nothing typed is kept here after the request ends: [Pending] holds the request (with its
 * initial text) only while the keyboard is open (ADR-015).
 */
class TextEntryCoordinator : TextEntryRequester {

    /** A request waiting for the keyboard's result. Identity matters: each request is a new one. */
    class Pending internal constructor(val request: TextEntryRequest) {
        internal val result = CompletableDeferred<TextEntryResult>()

        override fun toString(): String = "Pending($request)"
    }

    private val pending = MutableStateFlow<Pending?>(null)

    /** The open request, or null when the keyboard should be closed. */
    val current: StateFlow<Pending?> = pending.asStateFlow()

    /** Opens the keyboard for [request]. A request that was still open is cancelled. */
    override suspend fun requestText(request: TextEntryRequest): TextEntryResult {
        val next = Pending(request)
        pending.getAndUpdate { next }?.result?.complete(TextEntryResult.Cancelled)
        try {
            return next.result.await()
        } finally {
            pending.compareAndSet(next, null)
        }
    }

    /** The keyboard's [result] for [request]. Later results for the same request are ignored. */
    fun finish(request: Pending, result: TextEntryResult) {
        request.result.complete(result)
        pending.compareAndSet(request, null)
    }

    /** Cancels the open request, if any; used when the keyboard screen has nothing to show. */
    fun cancelCurrent() {
        pending.value?.let { finish(it, TextEntryResult.Cancelled) }
    }
}
