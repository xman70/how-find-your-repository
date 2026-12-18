package eyeaccess.core.engine.interaction

/**
 * Counts active control time and says when a rest reminder is due (ADR-039). Pure: the caller
 * passes the time and whether control is active (a tracked pointer, not paused). The counters live
 * in memory only.
 *
 * A gap of [restNanos] without any call (the camera stopped or the app was hidden), or [restNanos]
 * of inactivity, counts as a rest and starts the count again.
 *
 * @property intervalNanos active time between reminders; 0 turns reminders off.
 */
class RestReminder(intervalNanos: Long, private val restNanos: Long = 60_000_000_000L) {

    init {
        require(restNanos > 0L) { "restNanos must be positive" }
    }

    var intervalNanos: Long = intervalNanos
        set(value) {
            require(value >= 0L) { "intervalNanos must not be negative" }
            if (value != field) clear()
            field = value
        }

    /** Active time counted since the last reminder or rest. */
    var activeNanos: Long = 0L
        private set

    private var lastTickNanos: Long? = null
    private var previousActive = false
    private var inactiveSinceNanos: Long? = null

    init {
        require(intervalNanos >= 0L) { "intervalNanos must not be negative" }
    }

    /** Returns true once when a reminder is due; the count then starts again. */
    fun onTick(nowNanos: Long, active: Boolean): Boolean {
        if (intervalNanos == 0L) {
            clear()
            return false
        }
        val last = lastTickNanos
        lastTickNanos = nowNanos
        if (last == null || nowNanos < last) {
            previousActive = active
            inactiveSinceNanos = if (active) null else nowNanos
            return false
        }
        val gap = nowNanos - last
        if (gap >= restNanos) activeNanos = 0L
        if (active) {
            if (previousActive && gap < restNanos) activeNanos += gap
            inactiveSinceNanos = null
        } else {
            val since = inactiveSinceNanos ?: nowNanos.also { inactiveSinceNanos = it }
            if (nowNanos - since >= restNanos) activeNanos = 0L
        }
        previousActive = active
        if (activeNanos >= intervalNanos) {
            activeNanos = 0L
            return true
        }
        return false
    }

    /** Forgets all counts. */
    fun clear() {
        activeNanos = 0L
        lastTickNanos = null
        previousActive = false
        inactiveSinceNanos = null
    }
}
