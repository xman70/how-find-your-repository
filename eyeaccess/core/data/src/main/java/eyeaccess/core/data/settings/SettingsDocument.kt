package eyeaccess.core.data.settings

import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.DwellTimeLimits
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
) {
    fun toModel(): AppSettings = AppSettings(
        onboardingCompleted = onboardingCompleted,
        dwellTimeMillis = dwellTimeMillis,
        targetScale = TargetScale.entries.firstOrNull { it.name == targetScale } ?: AppSettings.DEFAULT.targetScale,
        highContrast = highContrast,
        reducedMotion = reducedMotion,
        settingsWereReset = settingsWereReset,
    ).normalized()

    companion object {
        /** Version 1 is the first stored schema (Phase 1). Bump it with every incompatible change. */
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
            )
        }
    }
}
