package eyeaccess.app

import eyeaccess.app.language.AppLanguage
import eyeaccess.app.notices.NoticeLibrary
import eyeaccess.app.speech.AndroidSpeechEngine
import eyeaccess.feature.settings.LanguageChoice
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
import eyeaccess.core.engine.speech.SpeechSession
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.SettingsRepository
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.tracking.CameraFaceTracker
import eyeaccess.feature.browser.session.BrowserSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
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
     * cookies, cache and site storage, then the app's own files are reset and emptied. Last, a
     * language chosen in EyeAccess goes back to the phone's language (ADR-042): Android keeps that
     * choice, not EyeAccess, and changing it recreates the activity, so it comes after the rest.
     */
    val dataEraser: DataEraser = object : DataEraser {
        override suspend fun deleteAllData() {
            browserSession.clearBrowsingData()
            localDataEraser.deleteAllData()
            val language = AppLanguage.current(applicationContext)
            if (language != null && language != LanguageChoice.PHONE) AppLanguage.set(applicationContext, LanguageChoice.PHONE)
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

    /** Calibration adds 1 while shown: it needs the camera for gaze without a preview. */
    val gazeCameraDemand = MutableStateFlow(0)

    /**
     * True while a calibration shows its dots. The pointer, the pause button, scanning and notes are
     * hidden then, because they would pull the eyes away. They come back with the result, which the
     * person has to save, and leave, without a touch.
     */
    val calibrationDotsShown = MutableStateFlow(false)

    /**
     * Screens that need the camera while gaze control stays as it is (head-control setup, the
     * facial-gesture switch and Quick answers) add 1 while shown.
     */
    val extraCameraDemand = MutableStateFlow(0)

    /**
     * True while the facial-gesture screen is open: the gesture is then only counted there and
     * selects nothing (ADR-040).
     */
    val gesturePractice = MutableStateFlow(false)

    /**
     * Whether scanning mode is running now (ADR-036). While it is, MainActivity turns Space and
     * Enter from a keyboard or a switch interface into the scanning select input.
     */
    val scanningActive = MutableStateFlow(false)

    /** Space or Enter presses while scanning; the gaze root passes them to the interaction host. */
    val switchKeyPresses = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    private var speechSession: SpeechSession? = null

    /**
     * The speech output (ADR-041), started on first use while speech is on. Main thread only.
     * Nothing it speaks is kept.
     */
    fun speech(): SpeechOutput = speechSession
        ?: SpeechSession(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { AndroidSpeechEngine(applicationContext) }
            .also { speechSession = it }

    /**
     * For the moment when the app comes back to the front: someone may have installed a voice, as the
     * app itself suggests, or Android may have updated the speech engine. Main thread only.
     */
    fun refreshSpeech() {
        speechSession?.refresh()
    }

    /** Releases the speech engine when speech is turned off. Main thread only. */
    fun releaseSpeech() {
        speechSession?.close()
        speechSession = null
    }

    /** Pointer samples for gaze interaction, from [gazeTracker]. */
    val gazeSamples: StateFlow<GazeSample?> get() = gazeTracker.samples

    /**
     * A main-thread scope for work that must outlive the screen that starts it, such as a text
     * request: the keyboard covers the requesting screen, and covered screens leave composition.
     */
    val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The keyboard's word lists (ADR-016); read in the background when a keyboard is first shown. */
    val wordLists: WordLists by lazy { WordLists(applicationContext.assets, applicationScope) }

    /** The licences and notices of the third-party parts of the app (ADR-050). */
    val notices: NoticeLibrary by lazy { NoticeLibrary(applicationContext.assets) }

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
