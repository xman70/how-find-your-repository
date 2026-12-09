package eyeaccess.core.data

import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.CalibrationRepository
import eyeaccess.core.model.DataEraser
import eyeaccess.core.model.SettingsRepository

/**
 * Deletes everything EyeAccess stores: the settings document is overwritten with defaults, so
 * onboarding starts again, and every calibration profile is removed.
 *
 * Phase 5 adds bookmarks and WebView data here.
 */
class LocalDataEraser(
    private val settings: SettingsRepository,
    private val calibration: CalibrationRepository,
) : DataEraser {

    override suspend fun deleteAllData() {
        settings.update { AppSettings.DEFAULT }
        calibration.clear()
    }
}
