package eyeaccess.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * [SettingsRepository] backed by one JSON DataStore file in app-private storage.
 *
 * Only one instance may exist per process for the same file (a DataStore rule), so
 * :app creates it once in its container.
 */
class DataStoreSettingsRepository internal constructor(
    private val store: DataStore<SettingsDocument>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = store.data.map { it.toModel() }

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings =
        store.updateData { current -> SettingsDocument.fromModel(transform(current.toModel())) }.toModel()

    companion object {
        /** File name inside the app's private DataStore directory. Excluded from backup and transfer. */
        const val FILE_NAME: String = "settings.json"

        fun create(context: Context, scope: CoroutineScope): DataStoreSettingsRepository {
            val appContext = context.applicationContext
            return DataStoreSettingsRepository(createStore(scope) { appContext.dataStoreFile(FILE_NAME) })
        }

        internal fun createStore(scope: CoroutineScope, produceFile: () -> File): DataStore<SettingsDocument> =
            DataStoreFactory.create(
                serializer = SettingsSerializer,
                // A damaged file is replaced with defaults, and the user is told (ARCHITECTURE.md §14).
                corruptionHandler = ReplaceFileCorruptionHandler { SettingsDocument(settingsWereReset = true) },
                scope = scope,
                produceFile = produceFile,
            )
    }
}
