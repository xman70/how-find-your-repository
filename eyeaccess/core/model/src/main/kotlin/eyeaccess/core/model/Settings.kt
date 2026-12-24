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
    // Phase 6 (ADR-036 to ADR-041). Every new mode starts off: dwell with eye gaze stays the default.
    val pointerMode: PointerMode = PointerMode.EYES,
    val selectionMode: SelectionMode = SelectionMode.DWELL,
    val scanStepMillis: Int = ScanStepLimits.DEFAULT_MILLIS,
    val headRangeDegrees: Int = HeadRangeOptions.DEFAULT_DEGREES,
    val headCentre: HeadCentre? = null,
    val driftCorrectionEnabled: Boolean = false,
    val restReminderMinutes: Int = RestReminderOptions.OFF,
    val speechEnabled: Boolean = false,
    val gestureSwitch: FacialGesture = FacialGesture.OFF,
    val gestureSensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    val pursuitPanelEnabled: Boolean = false,
) {
    /** Returns a copy with every value inside its allowed range. */
    fun normalized(): AppSettings = copy(
        dwellTimeMillis = DwellTimeLimits.clamp(dwellTimeMillis),
        scanStepMillis = ScanStepLimits.normalize(scanStepMillis),
        headRangeDegrees = HeadRangeOptions.normalize(headRangeDegrees),
        restReminderMinutes = RestReminderOptions.normalize(restReminderMinutes),
    )

    /**
     * Head control has been set up: its [centre] is stored, it moves the pointer, and eye control is
     * on, as after a calibration (ADR-022, ADR-037). Someone who had turned eye control off would
     * otherwise get no pointer, and so could not confirm that they can use head control.
     */
    fun withHeadControl(centre: HeadCentre): AppSettings =
        copy(headCentre = centre, pointerMode = PointerMode.HEAD, eyeControlEnabled = true)

    /**
     * Head control was not kept after its setup: the pointer goes back to eye gaze, and eye control
     * to what it was before the setup ([eyeControlBefore]).
     */
    fun withoutHeadControl(eyeControlBefore: Boolean): AppSettings =
        copy(pointerMode = PointerMode.EYES, eyeControlEnabled = eyeControlBefore)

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

/**
 * What moves the pointer (ADR-037). [HEAD] is "head control" everywhere in the interface and is
 * never presented as eye tracking.
 */
enum class PointerMode { EYES, HEAD }

/** How a target is selected: dwell, the default (ADR-007), or camera-based scanning (ADR-036). */
enum class SelectionMode { DWELL, SCANNING }

/** The optional facial-gesture switch (ADR-040). It works only in scanning mode. */
enum class FacialGesture { OFF, OPEN_MOUTH, RAISE_EYEBROWS, SMILE, LONG_EYE_CLOSE }

/** How easily the facial-gesture switch fires (ADR-040). */
enum class GestureSensitivity { LOW, MEDIUM, HIGH }

/**
 * The neutral head pose of head control: the head angles that point at the middle of the screen,
 * in radians, with the signs of [GazeFeatures.headYaw] and [GazeFeatures.headPitch] (ADR-037).
 */
data class HeadCentre(val yawRadians: Double, val pitchRadians: Double) {
    init {
        require(yawRadians.isFinite() && pitchRadians.isFinite()) { "Head centre angles must be finite" }
    }
}

/** Allowed scanning step times (ADR-036): 1,500 ms by default, 500 to 5,000 ms in 250 ms steps. */
object ScanStepLimits {
    const val MIN_MILLIS = 500
    const val MAX_MILLIS = 5_000
    const val DEFAULT_MILLIS = 1_500
    const val STEP_MILLIS = 250

    /** [millis] rounded to the nearest step, within the limits. */
    fun normalize(millis: Int): Int {
        val clamped = millis.coerceIn(MIN_MILLIS, MAX_MILLIS)
        val steps = (clamped - MIN_MILLIS + STEP_MILLIS / 2) / STEP_MILLIS
        return (MIN_MILLIS + steps * STEP_MILLIS).coerceAtMost(MAX_MILLIS)
    }

    fun longer(millis: Int): Int = normalize(normalize(millis) + STEP_MILLIS)

    fun shorter(millis: Int): Int = normalize(normalize(millis) - STEP_MILLIS)
}

/** Head turn, in degrees, that moves the head-control pointer from the middle to an edge (ADR-037). */
object HeadRangeOptions {
    val DEGREES: List<Int> = listOf(10, 15, 20, 25, 30)
    const val DEFAULT_DEGREES = 15

    /** The allowed value nearest to [degrees]. */
    fun normalize(degrees: Int): Int = DEGREES.minBy { kotlin.math.abs(it - degrees) }
}

/** Rest-reminder intervals in minutes of active control; 0 means off, the default (ADR-039). */
object RestReminderOptions {
    const val OFF = 0
    val MINUTES: List<Int> = listOf(OFF, 10, 20, 30, 45, 60)

    /** The allowed value nearest to [minutes]; anything not positive is off. */
    fun normalize(minutes: Int): Int =
        if (minutes <= 0) OFF else MINUTES.filter { it > OFF }.minBy { kotlin.math.abs(it - minutes) }
}
