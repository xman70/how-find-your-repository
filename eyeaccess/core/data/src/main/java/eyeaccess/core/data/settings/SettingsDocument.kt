package eyeaccess.core.data.settings

import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.DwellTimeLimits
import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.GestureSensitivity
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.HeadRangeOptions
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.RestReminderOptions
import eyeaccess.core.model.ScanStepLimits
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.TargetScale
import kotlinx.serialization.Serializable

/**
 * The stored form of [AppSettings]: one JSON document with a schema version
 * (ARCHITECTURE.md §14). The domain model stays free of persistence concerns.
 *
 * Enums are stored by name, so an unknown value from a newer version of the app falls
 * back to the default instead of making the whole document unreadable.
 */
@Serializable
internal data class SettingsDocument(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val onboardingCompleted: Boolean = false,
    val dwellTimeMillis: Int = DwellTimeLimits.DEFAULT_MILLIS,
    val targetScale: String = TargetScale.LARGE.name,
    val highContrast: Boolean = true,
    val reducedMotion: Boolean = false,
    val settingsWereReset: Boolean = false,
    // Phase 4. A document without it (written by Phase 1 to 3) keeps eye control on, as before.
    val eyeControlEnabled: Boolean = true,
    // Phase 5. A document without it keeps Safe Browsing off, the default (ADR-032).
    val safeBrowsingEnabled: Boolean = false,
    // Phase 6 (ADR-036 to ADR-041). A document without them keeps eye gaze with dwell and every
    // new option off, as before.
    val pointerMode: String = PointerMode.EYES.name,
    val selectionMode: String = SelectionMode.DWELL.name,
    val scanStepMillis: Int = ScanStepLimits.DEFAULT_MILLIS,
    val headRangeDegrees: Int = HeadRangeOptions.DEFAULT_DEGREES,
    // The neutral head pose of head control: two angles in radians, never an image (ADR-037).
    val headCentreYaw: Double? = null,
    val headCentrePitch: Double? = null,
    val driftCorrectionEnabled: Boolean = false,
    val restReminderMinutes: Int = RestReminderOptions.OFF,
    val speechEnabled: Boolean = false,
    val gestureSwitch: String = FacialGesture.OFF.name,
    val gestureSensitivity: String = GestureSensitivity.MEDIUM.name,
    val pursuitPanelEnabled: Boolean = false,
) {
    fun toModel(): AppSettings = AppSettings(
        onboardingCompleted = onboardingCompleted,
        dwellTimeMillis = dwellTimeMillis,
        targetScale = TargetScale.entries.firstOrNull { it.name == targetScale } ?: AppSettings.DEFAULT.targetScale,
        highContrast = highContrast,
        reducedMotion = reducedMotion,
        settingsWereReset = settingsWereReset,
        eyeControlEnabled = eyeControlEnabled,
        safeBrowsingEnabled = safeBrowsingEnabled,
        pointerMode = PointerMode.entries.firstOrNull { it.name == pointerMode } ?: AppSettings.DEFAULT.pointerMode,
        selectionMode = SelectionMode.entries.firstOrNull { it.name == selectionMode }
            ?: AppSettings.DEFAULT.selectionMode,
        scanStepMillis = scanStepMillis,
        headRangeDegrees = headRangeDegrees,
        headCentre = headCentre(headCentreYaw, headCentrePitch),
        driftCorrectionEnabled = driftCorrectionEnabled,
        restReminderMinutes = restReminderMinutes,
        speechEnabled = speechEnabled,
        gestureSwitch = FacialGesture.entries.firstOrNull { it.name == gestureSwitch }
            ?: AppSettings.DEFAULT.gestureSwitch,
        gestureSensitivity = GestureSensitivity.entries.firstOrNull { it.name == gestureSensitivity }
            ?: AppSettings.DEFAULT.gestureSensitivity,
        pursuitPanelEnabled = pursuitPanelEnabled,
    ).normalized()

    companion object {
        /**
         * Version 1 is the first stored schema (Phase 1). Bump it with every incompatible change;
         * a new key with a default, such as eyeControlEnabled in Phase 4, is compatible.
         */
        const val CURRENT_SCHEMA_VERSION = 1

        fun fromModel(settings: AppSettings): SettingsDocument {
            val normalized = settings.normalized()
            return SettingsDocument(
                schemaVersion = CURRENT_SCHEMA_VERSION,
                onboardingCompleted = normalized.onboardingCompleted,
                dwellTimeMillis = normalized.dwellTimeMillis,
                targetScale = normalized.targetScale.name,
                highContrast = normalized.highContrast,
                reducedMotion = normalized.reducedMotion,
                settingsWereReset = normalized.settingsWereReset,
                eyeControlEnabled = normalized.eyeControlEnabled,
                safeBrowsingEnabled = normalized.safeBrowsingEnabled,
                pointerMode = normalized.pointerMode.name,
                selectionMode = normalized.selectionMode.name,
                scanStepMillis = normalized.scanStepMillis,
                headRangeDegrees = normalized.headRangeDegrees,
                headCentreYaw = normalized.headCentre?.yawRadians,
                headCentrePitch = normalized.headCentre?.pitchRadians,
                driftCorrectionEnabled = normalized.driftCorrectionEnabled,
                restReminderMinutes = normalized.restReminderMinutes,
                speechEnabled = normalized.speechEnabled,
                gestureSwitch = normalized.gestureSwitch.name,
                gestureSensitivity = normalized.gestureSensitivity.name,
                pursuitPanelEnabled = normalized.pursuitPanelEnabled,
            )
        }

        /** A stored head centre is used only when both angles are present and finite. */
        private fun headCentre(yaw: Double?, pitch: Double?): HeadCentre? =
            if (yaw != null && pitch != null && yaw.isFinite() && pitch.isFinite()) HeadCentre(yaw, pitch) else null
    }
}
