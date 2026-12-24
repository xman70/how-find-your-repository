package eyeaccess.core.ui.gaze

import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.TargetId

/**
 * The gaze targets currently laid out on screen, in window coordinates, with the action
 * each one performs when it is selected by dwell.
 *
 * Every entry has an owner (the modifier node that registered it). When two owners register
 * the same [TargetId], the one that came later counts until it is removed. That happens when one
 * screen follows another with an animation: both have a Back target for a moment, and the one that
 * goes must not take the name with it, however often it still moves. Targets keep the order of their
 * first registration, which is the tie-break order of the target resolver.
 *
 * Not thread-safe: use it from the main thread only, like the rest of the UI.
 */
class GazeTargetRegistry {

    private class Entry(val owner: Any, val target: GazeTarget, val onSelect: () -> Unit)

    /** The entries of each id in the order in which their owners came. None of the lists is empty. */
    private val entries = LinkedHashMap<TargetId, MutableList<Entry>>()

    val size: Int get() = entries.size

    /** Adds [owner]'s target, or replaces the one that [owner] has under the same id. */
    fun put(owner: Any, target: GazeTarget, onSelect: () -> Unit) {
        val sameId = entries.getOrPut(target.id) { ArrayList(1) }
        val entry = Entry(owner, target, onSelect)
        val index = sameId.indexOfFirst { it.owner === owner }
        if (index < 0) sameId += entry else sameId[index] = entry
    }

    /** Removes what [owner] registered as [id]. Returns true when there was something to remove. */
    fun remove(id: TargetId, owner: Any): Boolean {
        val sameId = entries[id] ?: return false
        val removed = sameId.removeAll { it.owner === owner }
        if (sameId.isEmpty()) entries.remove(id)
        return removed
    }

    /** A snapshot of the registered targets, in registration order. */
    fun targets(): List<GazeTarget> = entries.values.map { it.last().target }

    /** The registered target [id], or null. */
    fun target(id: TargetId): GazeTarget? = entries[id]?.last()?.target

    /** The action of target [id], or null. */
    fun actionFor(id: TargetId): (() -> Unit)? = entries[id]?.last()?.onSelect
}
