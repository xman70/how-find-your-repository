package eyeaccess.core.model

/** How much larger than the base size every gaze target is drawn. */
enum class TargetScale(val factor: Float) {
    STANDARD(1.0f),
    LARGE(1.25f),
    EXTRA_LARGE(1.5f),
}

/**
 * User settings. This is the only user data EyeAccess stores in Phase 1.
 *
 * @property settingsWereReset true after damaged settings were replaced with defaults,
 *   until the user acknowledges the notice.
 */
data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val dwellTimeMillis: Int = DwellTimeLimits.DEFAULT_MILLIS,
    val targetScale: TargetScale = TargetScale.LARGE,
    val highContrast: Boolean = true,
    val reducedMotion: Boolean = false,
    val settingsWereReset: Boolean = false,
    val eyeControlEnabled: Boolean = true,
    // Phase 5. Off by default: with it on, Android System WebView checks the pages the user opens
    // with Google Safe Browsing, a Google service, and the brief keeps optional cloud services off
    // until the user turns them on (ADR-032).
    val safeBrowsingEnabled: Boolean = false,
) {
    /** Returns a copy with every value inside its allowed range. */
    fun normalized(): AppSettings = copy(dwellTimeMillis = DwellTimeLimits.clamp(dwellTimeMillis))

    companion object {
        val DEFAULT = AppSettings()
    }
}

/** Allowed dwell times (ARCHITECTURE.md §9.1): 1,000 ms by default, adjustable from 400 to 3,000 ms. */
object DwellTimeLimits {
    const val MIN_MILLIS = 400
    const val MAX_MILLIS = 3_000
    const val DEFAULT_MILLIS = 1_000
    const val STEP_MILLIS = 100

    fun clamp(millis: Int): Int = millis.coerceIn(MIN_MILLIS, MAX_MILLIS)

    /** The next whole step above [millis], within the limits. */
    fun longer(millis: Int): Int = clamp((millis / STEP_MILLIS + 1) * STEP_MILLIS)

    /** The next whole step below [millis], within the limits. */
    fun shorter(millis: Int): Int = clamp(((millis + STEP_MILLIS - 1) / STEP_MILLIS - 1) * STEP_MILLIS)
}
