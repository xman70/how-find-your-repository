package eyeaccess.app.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

// Navigation 3 keys (ADR-019). They are @Serializable so that rememberNavBackStack can save
// the back stack across configuration changes and process death.

@Serializable
data object OnboardingRoute : NavKey

@Serializable
data object HomeRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object PrivacyRoute : NavKey

@Serializable
data object AboutRoute : NavKey

/** The third-party software and data in the app, with their licences and notices (ADR-050). */
@Serializable
data object NoticesRoute : NavKey

/** One licence or notice file from the app's assets, or its section of [lineCount] lines from [firstLine]. */
@Serializable
data class NoticeTextRoute(val path: String, val title: String, val firstLine: Int = 0, val lineCount: Int? = null) : NavKey

@Serializable
data object CameraSetupRoute : NavKey

/**
 * Calibration (ARCHITECTURE §8). [quick] asks for the five-point recalibration and [checkOnly]
 * for the accuracy check, which changes nothing.
 */
@Serializable
data class CalibrationRoute(val quick: Boolean = false, val checkOnly: Boolean = false) : NavKey

/** The TP-UX-01 selection test for the Phase 3 pilot (docs/PILOT_PROTOCOL.md). */
@Serializable
data object SelectionTestRoute : NavKey

/**
 * The gaze keyboard for the open text request (TextEntryCoordinator). It is pushed and popped by
 * the navigation as requests open and end; without an open request (after the process was
 * recreated) it closes at once.
 */
@Serializable
data object KeyboardRoute : NavKey

/** A place to try the keyboard (Phase 4); its texts are kept in memory while it is open. */
@Serializable
data object KeyboardPracticeRoute : NavKey

/** The TP-UX-02 typing test for the Phase 4 pilot (docs/PILOT_PROTOCOL.md). */
@Serializable
data object TypingTestRoute : NavKey

/**
 * The gaze browser (Phase 5, ARCHITECTURE §11). Its tabs belong to the app's browser session, not
 * to this entry, so they stay open while the keyboard covers the browser.
 */
@Serializable
data object BrowserRoute : NavKey

/** Control methods (Phase 6): pointer, selection, drift, rest reminders and Quick answers. */
@Serializable
data object ControlSettingsRoute : NavKey

/** Head-control setup (ADR-037): the centre and the range. */
@Serializable
data object HeadControlRoute : NavKey

/** The facial-gesture switch: choice, sensitivity and a place to try it (ADR-040). */
@Serializable
data object GestureSwitchRoute : NavKey

/** Quick answers, the experimental pursuit panel (ADR-040). */
@Serializable
data object QuickAnswersRoute : NavKey
