package eyeaccess.core.engine.interaction

/**
 * Pause and resume of gaze interaction (ARCHITECTURE.md §9.3).
 *
 * While paused, every target is inert except the pause toggle, which then acts as "Resume"
 * and needs [resumeDwellFactor] times the normal dwell.
 */
class PauseController(private val resumeDwellFactor: Double = DEFAULT_RESUME_DWELL_FACTOR) {

    init {
        require(resumeDwellFactor >= 1.0 && resumeDwellFactor.isFinite()) {
            "resumeDwellFactor must be finite and at least 1"
        }
    }

    var isPaused: Boolean = false
        private set

    fun pause() {
        isPaused = true
    }

    fun resume() {
        isPaused = false
    }

    /** Whether [target] may be selected in the current mode. */
    fun isEligible(target: GazeTarget): Boolean =
        target.enabled && (!isPaused || target.role == TargetRole.PAUSE_TOGGLE)

    /** Multiplier applied to the user's dwell time for [target] in the current mode. */
    fun dwellFactor(target: GazeTarget): Double =
        if (isPaused && target.role == TargetRole.PAUSE_TOGGLE) resumeDwellFactor else 1.0

    /** Updates the mode after [target] was selected. Returns true when the mode changed. */
    fun onSelected(target: GazeTarget): Boolean {
        if (target.role != TargetRole.PAUSE_TOGGLE) return false
        isPaused = !isPaused
        return true
    }

    companion object {
        /** Resume needs 1.5 times the dwell time (ARCHITECTURE.md §9.1). */
        const val DEFAULT_RESUME_DWELL_FACTOR: Double = 1.5
    }
}
