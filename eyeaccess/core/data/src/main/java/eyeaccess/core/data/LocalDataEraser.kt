package eyeaccess.core.data

import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.BookmarkRepository
import eyeaccess.core.model.CalibrationRepository
import eyeaccess.core.model.DataEraser
import eyeaccess.core.model.SettingsRepository

/**
 * Deletes everything EyeAccess stores in its own files: the settings document is overwritten
 * with defaults, so onboarding starts again, and every calibration profile and bookmark is
 * removed. The browser's WebView data (cookies, cache, site storage) is cleared by the browser
 * itself, before this runs (the app's delete-all composes both).
 */
class LocalDataEraser(
    private val settings: SettingsRepository,
    private val calibration: CalibrationRepository,
    private val bookmarks: BookmarkRepository,
) : DataEraser {

    override suspend fun deleteAllData() {
        settings.update { AppSettings.DEFAULT }
        calibration.clear()
        bookmarks.clear()
    }
}
