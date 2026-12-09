package eyeaccess.core.data.calibration

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.CalibrationRepository
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.StoredProfiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Calibration profiles, one per display rotation, in a private app file that is excluded from
 * backups with the rest of the app's data (ARCHITECTURE §14). A damaged file is replaced with an
 * empty document and the reset is flagged, so the app can tell the user to calibrate again.
 */
class DataStoreCalibrationRepository internal constructor(
    private val store: DataStore<CalibrationDocument>,
) : CalibrationRepository {

    override val profiles: Flow<StoredProfiles> = store.data.map { it.toModel() }

    override suspend fun save(profile: CalibrationProfile) {
        store.updateData { current ->
            val stored = current.toModel()
            CalibrationDocument.fromModel(StoredProfiles(stored.byRotation + (profile.screen.rotation to profile)))
        }
    }

    override suspend fun remove(rotation: DisplayRotation) {
        store.updateData { current ->
            CalibrationDocument.fromModel(StoredProfiles(current.toModel().byRotation - rotation))
        }
    }

    override suspend fun clear() {
        store.updateData { CalibrationDocument() }
    }

    companion object {
        const val FILE_NAME: String = "calibration.json"

        fun create(context: Context, scope: CoroutineScope): DataStoreCalibrationRepository {
            val appContext = context.applicationContext
            return DataStoreCalibrationRepository(createStore(scope) { appContext.dataStoreFile(FILE_NAME) })
        }

        internal fun createStore(scope: CoroutineScope, produceFile: () -> File): DataStore<CalibrationDocument> =
            DataStoreFactory.create(
                serializer = CalibrationSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { CalibrationDocument(profilesWereReset = true) },
                scope = scope,
                produceFile = produceFile,
            )
    }
}
