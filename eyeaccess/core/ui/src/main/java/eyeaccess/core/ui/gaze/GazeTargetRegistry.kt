package eyeaccess.core.ui.gaze

import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.TargetId

/**
 * The gaze targets currently laid out on screen, in window coordinates, with the action
 * each one performs when it is selected by dwell.
 *
 * Every entry has an owner (the modifier node that registered it). When two owners register
 * the same [TargetId], the later registration wins and the earlier owner can no longer
 * remove it. Targets keep the order of their first registration, which is the tie-break
 * order of the target resolver.
 *
 * Not thread-safe: use it from the main thread only, like the rest of the UI.
 */
class GazeTargetRegistry {

    private class Entry(val owner: Any, val target: GazeTarget, val onSelect: () -> Unit)

    private val entries = LinkedHashMap<TargetId, Entry>()

    val size: Int get() = entries.size

    /** Adds or replaces the target with [target]'s id. */
    fun put(owner: Any, target: GazeTarget, onSelect: () -> Unit) {
        entries[target.id] = Entry(owner, target, onSelect)
    }

    /** Removes the target [id] if [owner] registered it. Returns true when it was removed. */
    fun remove(id: TargetId, owner: Any): Boolean {
        val entry = entries[id] ?: return false
        if (entry.owner !== owner) return false
        entries.remove(id)
        return true
    }

    /** A snapshot of the registered targets, in registration order. */
    fun targets(): List<GazeTarget> = entries.values.map { it.target }

    /** The registered target [id], or null. */
    fun target(id: TargetId): GazeTarget? = entries[id]?.target

    /** The action of target [id], or null. */
    fun actionFor(id: TargetId): (() -> Unit)? = entries[id]?.onSelect
}
