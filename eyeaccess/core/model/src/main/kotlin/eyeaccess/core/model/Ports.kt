package eyeaccess.core.model

import kotlinx.coroutines.flow.Flow

/**
 * Port for reading and changing [AppSettings]. Implemented in :core:data and bound in :app.
 */
interface SettingsRepository {

    /** Emits the current settings and then every change. */
    val settings: Flow<AppSettings>

    /**
     * Atomically replaces the settings with [transform] applied to the current value.
     * The result is normalised before it is stored. Returns the stored value.
     */
    suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings
}

/** Port that removes everything EyeAccess has stored on the device. */
fun interface DataEraser {
    suspend fun deleteAllData()
}
