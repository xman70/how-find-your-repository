package eyeaccess.core.engine.interaction

import eyeaccess.core.model.Bounds

/** Stable identifier of a gaze target. Must be unique among the targets on screen. */
@JvmInline
value class TargetId(val value: String) {
    init {
        require(value.isNotBlank()) { "TargetId must not be blank" }
    }

    override fun toString(): String = value
}

/** What a target does in the interaction model. */
enum class TargetRole {
    /** An ordinary control: a button, a key or a link. */
    STANDARD,

    /**
     * The pause and resume control. While interaction is paused it is the only target
     * that can be selected, and selecting it needs a longer dwell (ARCHITECTURE.md §9.1).
     * Scanning never highlights it, and in scanning mode it still responds to dwell (ADR-036).
     */
    PAUSE_TOGGLE,

    /**
     * The Select bar of scanning mode, which selects the highlighted row or item (ADR-036).
     * Scanning never highlights it, and in scanning mode it still responds to dwell. While
     * interaction is paused it cannot be selected.
     */
    SWITCH,
}

/** A selectable area on screen, in window coordinates. */
data class GazeTarget(
    val id: TargetId,
    val bounds: Bounds,
    val role: TargetRole = TargetRole.STANDARD,
    val enabled: Boolean = true,
)
