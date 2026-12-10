package eyeaccess.app

import eyeaccess.app.textentry.TextEntryCoordinator
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.TextEntryRequester
import eyeaccess.feature.keyboard.PracticeField
import eyeaccess.feature.keyboard.WordLists
import kotlinx.coroutines.flow.MutableStateFlow
import android.content.Context
import eyeaccess.core.data.LocalDataEraser
import eyeaccess.core.data.bookmarks.DataStoreBookmarkRepository
import eyeaccess.core.data.calibration.DataStoreCalibrationRepository
import eyeaccess.core.data.settings.DataStoreSettingsRepository
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.BookmarkRepository
import eyeaccess.core.model.CalibrationRepository
import eyeaccess.core.model.DataEraser
import eyeaccess.core.engine.gaze.FaceGazeTracker
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.SettingsRepository
import eyeaccess.core.tracking.CameraFaceTracker
import eyeaccess.feature.browser.session.BrowserSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Manual dependency injection (ADR-013). Creates the app-wide objects once and binds the
 * ports declared in :core:model to their implementations (rule R-5).
 */
class AppContainer(context: Context) {

    private val applicationContext: Context = context.applicationContext

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsRepository: SettingsRepository =
        DataStoreSettingsRepository.create(applicationContext, applicationScope)

    /** Calibration profiles: model parameters only, one per display rotation (ARCHITECTURE §8). */
    val calibrationRepository: CalibrationRepository =
        DataStoreCalibrationRepository.create(applicationContext, applicationScope)

    /** Bookmarks: the only browsing data EyeAccess stores itself (ARCHITECTURE §11). */
    val bookmarkRepository: BookmarkRepository =
        DataStoreBookmarkRepository.create(applicationContext, applicationScope)

    /**
     * The browser's tabs (ADR-031): made when first needed and kept until the process ends, so a
     * page stays open while the keyboard covers the browser. Nothing in it is saved.
     */
    val browserSession: BrowserSession get() = browserSessionHolder.value

    private val browserSessionHolder = lazy { BrowserSession(applicationContext) }

    /** The browser session if the browser was used in this process; null otherwise. */
    fun browserSessionIfStarted(): BrowserSession? =
        if (browserSessionHolder.isInitialized()) browserSessionHolder.value else null

    private val localDataEraser = LocalDataEraser(settingsRepository, calibrationRepository, bookmarkRepository)

    /**
     * Delete all data (TEST_PLAN TP-PRIV-06): the browser closes its tabs and clears WebView's
     * cookies, cache and site storage, then the app's own files are reset and emptied.
     */
    val dataEraser: DataEraser = object : DataEraser {
        override suspend fun deleteAllData() {
            browserSession.clearBrowsingData()
            localDataEraser.deleteAllData()
        }
    }

    /**
     * The current settings, or null until they have been read once. Kept for the life of the
     * process, so a recreated activity gets the current value at once.
     */
    val settings: StateFlow<AppSettings?> =
        settingsRepository.settings.stateIn(applicationScope, SharingStarted.Eagerly, null)

    /**
     * The camera face tracker (Phase 2). Creating it opens nothing: the camera runs only while
     * the app is visible and either a camera view is on screen or gaze control is active
     * (ARCHITECTURE §7).
     */
    val faceTracker: CameraFaceTracker by lazy { CameraFaceTracker(applicationContext) }

    /**
     * The gaze port (Phase 3): face frames become iris features, and, once the app activates a
     * calibration profile for the current screen, pointer samples. Before that [gazeSamples]
     * stays null, so gaze selection is inactive and the UI says so. EyeAccess never produces
     * simulated samples.
     */
    val gazeTracker: GazeTracker by lazy {
        FaceGazeTracker(faceTracker, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }

    /** The window's geometry, published by the gaze root once measured; null before that. */
    val screenGeometry = MutableStateFlow<ScreenGeometry?>(null)

    /** Screens that need the camera for gaze without a preview (calibration) add 1 while shown. */
    val gazeCameraDemand = MutableStateFlow(0)

    /** Pointer samples for gaze interaction, from [gazeTracker]. */
    val gazeSamples: StateFlow<GazeSample?> get() = gazeTracker.samples

    /**
     * A main-thread scope for work that must outlive the screen that starts it, such as a text
     * request: the keyboard covers the requesting screen, and covered screens leave composition.
     */
    val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The keyboard's word lists (ADR-016); read in the background when a keyboard is first shown. */
    val wordLists: WordLists by lazy { WordLists(applicationContext.assets, applicationScope) }

    /** Shows the gaze keyboard for a text request; the navigation follows [TextEntryCoordinator.current]. */
    val textEntry = TextEntryCoordinator()

    /** The TextEntryRequester port (rule R-5), for screens that need text, such as the Phase 5 browser. */
    val textEntryRequester: TextEntryRequester get() = textEntry

    /**
     * What was typed on the keyboard practice screen: in memory only, and emptied when that screen
     * is closed (ADR-015).
     */
    val practiceTexts = MutableStateFlow<Map<PracticeField, String>>(emptyMap())
}
