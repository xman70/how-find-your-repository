package eyeaccess.core.data.calibration

import eyeaccess.core.data.LocalDataEraser
import eyeaccess.core.data.bookmarks.DataStoreBookmarkRepository
import eyeaccess.core.data.settings.DataStoreSettingsRepository
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.StoredProfiles
import eyeaccess.core.model.ValidationSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Calibration profile storage on real files (TEST_PLAN TP-UNIT-10 extended to calibration). */
class CalibrationStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun file(): File = File(folder.root, DataStoreCalibrationRepository.FILE_NAME)

    private fun <T> withRepository(block: suspend (DataStoreCalibrationRepository) -> T): T = runBlocking {
        val job = SupervisorJob()
        try {
            block(DataStoreCalibrationRepository(DataStoreCalibrationRepository.createStore(CoroutineScope(Dispatchers.IO + job)) { file() }))
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun axis(c0: Double) = AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.01, -0.02), listOf(0.1, 0.05), listOf(c0, 300.0, -20.0), 14.5)

    private fun profile(rotation: DisplayRotation = DisplayRotation.ROTATION_0, created: Long = 1_700_000_000_000L) = CalibrationProfile(
        screen = ScreenGeometry(1080, 2400, 420.0, rotation),
        model = GazeModel(IrisPoint.RING_MEAN, axis(540.0), axis(1200.0)),
        opennessBaseline = 0.31,
        validation = ValidationSummary(12, 11, 0.9, 1.0, 1.3, 1.4, 0.2, 0.45, 0.29, 0.04, 39.5, List(9) { if (it == 4) null else 0.8 + it / 100.0 }, 2.6),
        createdAtEpochMillis = created,
        appVersion = "0.3.0",
    )

    @Test
    fun codecRoundTripsAProfileExactly() {
        val stored = StoredProfiles(mapOf(DisplayRotation.ROTATION_0 to profile()))
        assertEquals(stored, CalibrationCodec.decode(CalibrationCodec.encode(CalibrationDocument.fromModel(stored))).toModel())
    }

    @Test
    fun storesOneProfilePerRotation() {
        val result = withRepository { repository ->
            repository.save(profile())
            repository.save(profile(DisplayRotation.ROTATION_90))
            repository.save(profile(created = 1_800_000_000_000L))
            repository.profiles.first()
        }
        assertEquals(setOf(DisplayRotation.ROTATION_0, DisplayRotation.ROTATION_90), result.byRotation.keys)
        assertEquals(1_800_000_000_000L, result.byRotation.getValue(DisplayRotation.ROTATION_0).createdAtEpochMillis)
        val screen = profile().screen
        assertEquals(profile(created = 1_800_000_000_000L), result.forScreen(screen))
        assertEquals(null, result.forScreen(screen.copy(widthPx = 1440)))

        val removed = withRepository { repository ->
            repository.remove(DisplayRotation.ROTATION_90)
            repository.profiles.first()
        }
        assertEquals(setOf(DisplayRotation.ROTATION_0), removed.byRotation.keys)
    }

    @Test
    fun damagedUnknownOrInvalidFilesAreReplacedAndFlagged() {
        val valid = CalibrationCodec.encode(CalibrationDocument.fromModel(StoredProfiles(mapOf(DisplayRotation.ROTATION_0 to profile()))))
        val cases = listOf(
            "{not json",
            valid.replace("\"schemaVersion\":1", "\"schemaVersion\":99"),
            valid.replace("[540.0,300.0,-20.0]", "[540.0,300.0]"),
            valid.replace("\"LINEAR\"", "\"CUBIC\""),
        )
        for (text in cases) {
            file().writeText(text)
            val result = withRepository { it.profiles.first() }
            assertTrue("Expected a reset for $text", result.profilesWereReset)
            assertTrue(result.byRotation.isEmpty())
            file().delete()
        }
    }

    @Test
    fun storedFileHoldsParametersOnly() {
        // A privacy check on the format: the stored keys are exactly the parameter fields.
        val text = CalibrationCodec.encode(CalibrationDocument.fromModel(StoredProfiles(mapOf(DisplayRotation.ROTATION_0 to profile()))))
        val root = Json.parseToJsonElement(text).jsonObject
        assertEquals(setOf("schemaVersion", "profiles", "profilesWereReset"), root.keys)
        val stored = root.getValue("profiles").jsonArray.single().jsonObject
        assertEquals(
            setOf(
                "widthPx", "heightPx", "pixelsPerInch", "rotation", "iris", "x", "y", "correction", "opennessBaseline",
                "validation", "createdAtEpochMillis", "appVersion", "quickRecalibrated",
            ),
            stored.keys,
        )
        assertEquals(
            setOf("terms", "lambda", "means", "scales", "coefficients", "crossValidationRmsPx"),
            (stored.getValue("x") as JsonObject).keys,
        )
    }

    @Test
    fun deleteAllDataRemovesProfilesBookmarksAndSettings() = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            val settings = DataStoreSettingsRepository(DataStoreSettingsRepository.createStore(scope) { File(folder.root, "settings.json") })
            val calibration = DataStoreCalibrationRepository(DataStoreCalibrationRepository.createStore(scope) { file() })
            val bookmarks = DataStoreBookmarkRepository(
                DataStoreBookmarkRepository.createStore(scope) { File(folder.root, DataStoreBookmarkRepository.FILE_NAME) },
            )
            settings.update { it.copy(onboardingCompleted = true) }
            calibration.save(profile())
            bookmarks.add(Bookmark("https://example.com/", "Example"))
            LocalDataEraser(settings, calibration, bookmarks).deleteAllData()
            assertEquals(AppSettings.DEFAULT, settings.settings.first())
            val after = calibration.profiles.first()
            assertTrue(after.byRotation.isEmpty())
            assertFalse(after.profilesWereReset)
            val bookmarksAfter = bookmarks.bookmarks.first()
            assertTrue(bookmarksAfter.items.isEmpty())
            assertFalse(bookmarksAfter.wereReset)
        } finally {
            job.cancelAndJoin()
        }
    }
}
