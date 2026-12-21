package eyeaccess.spike.pointer

/**
 * The targets of the pointer's own action bar (ADR-046). Each needs its own dwell and does one
 * thing: a global action, one swipe, pausing or turning the pointer off.
 */
enum class BarTarget {
    BACK,
    HOME,
    RECENTS,
    NOTIFICATIONS,
    SCROLL_UP,
    SCROLL_DOWN,
    PAUSE,
    TURN_OFF,
}
