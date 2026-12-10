package eyeaccess.core.data.settings

import eyeaccess.core.data.LocalDataEraser
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.TargetScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** TEST_PLAN TP-UNIT-10: the DataStore repository on a real file. */
class DataStoreSettingsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun settingsFile(): File = File(folder.root, DataStoreSettingsRepository.FILE_NAME)

    /** Opens a repository on [file], runs [block] and closes the store again. */
    private fun <T> withRepository(file: File, block: suspend (DataStoreSettingsRepository) -> T): T = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            block(DataStoreSettingsRepository(DataStoreSettingsRepository.createStore(scope) { file }))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun missingFileReadsAsDefaults() {
        assertEquals(AppSettings.DEFAULT, withRepository(settingsFile()) { it.settings.first() })
    }

    @Test
    fun updatesSurviveReopening() {
        val file = settingsFile()
        withRepository(file) { repository ->
            repository.update { it.copy(onboardingCompleted = true, dwellTimeMillis = 1_500, targetScale = TargetScale.EXTRA_LARGE) }
        }
        val reread = withRepository(file) { it.settings.first() }
        assertTrue(reread.onboardingCompleted)
        assertEquals(1_500, reread.dwellTimeMillis)
        assertEquals(TargetScale.EXTRA_LARGE, reread.targetScale)
        assertTrue(file.readText().contains("\"schemaVersion\":1"))
    }

    @Test
    fun updatesAreNormalised() {
        val stored = withRepository(settingsFile()) { repository -> repository.update { it.copy(dwellTimeMillis = 5) } }
        assertEquals(400, stored.dwellTimeMillis)
    }

    @Test
    fun corruptedFileIsReplacedWithDefaultsAndTheUserIsTold() {
        val file = settingsFile()
        file.writeText("{ this is not a settings document")
        val settings = withRepository(file) { it.settings.first() }
        assertEquals(AppSettings.DEFAULT.copy(settingsWereReset = true), settings)
        // The damaged file was replaced by a valid document.
        assertTrue(SettingsCodec.decode(file.readText()).settingsWereReset)
    }

    @Test
    fun acknowledgingTheResetNoticeClearsTheFlag() {
        val file = settingsFile()
        file.writeText("garbage")
        val cleared = withRepository(file) { repository ->
            repository.settings.first()
            repository.update { it.copy(settingsWereReset = false) }
        }
        assertFalse(cleared.settingsWereReset)
    }

    @Test
    fun deleteAllDataRestoresDefaultsAndRestartsOnboarding() {
        val after = withRepository(settingsFile()) { repository ->
            repository.update { it.copy(onboardingCompleted = true, highContrast = false, dwellTimeMillis = 2_000) }
            LocalDataEraser(repository, NoCalibration, NoBookmarks).deleteAllData()
            repository.settings.first()
        }
        assertEquals(AppSettings.DEFAULT, after)
        assertFalse(after.onboardingCompleted)
    }
}

/** Calibration store stand-in for tests that only concern settings. */
private object NoCalibration : eyeaccess.core.model.CalibrationRepository {
    override val profiles = kotlinx.coroutines.flow.flowOf(eyeaccess.core.model.StoredProfiles.EMPTY)
    override suspend fun save(profile: eyeaccess.core.model.CalibrationProfile) = Unit
    override suspend fun remove(rotation: eyeaccess.core.model.DisplayRotation) = Unit
    override suspend fun clear() = Unit
}

/** Bookmark store stand-in for tests that only concern settings. */
private object NoBookmarks : eyeaccess.core.model.BookmarkRepository {
    override val bookmarks = kotlinx.coroutines.flow.flowOf(eyeaccess.core.model.StoredBookmarks())
    override suspend fun add(bookmark: eyeaccess.core.model.Bookmark) = eyeaccess.core.model.BookmarkAddResult.ADDED
    override suspend fun remove(url: String) = Unit
    override suspend fun clear() = Unit
}
