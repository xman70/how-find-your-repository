package eyeaccess.core.data

import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.DataEraser
import eyeaccess.core.model.SettingsRepository

/**
 * Deletes everything EyeAccess stores. In Phase 1 that is only the settings document,
 * which is overwritten with defaults: afterwards it holds nothing specific to the user,
 * and onboarding starts again.
 *
 * Later phases add their stores here (calibration profiles in Phase 3; bookmarks and
 * WebView data in Phase 5).
 */
class LocalDataEraser(private val settings: SettingsRepository) : DataEraser {

    override suspend fun deleteAllData() {
        settings.update { AppSettings.DEFAULT }
    }
}
