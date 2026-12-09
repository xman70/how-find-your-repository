package eyeaccess.app

import android.content.Context
import eyeaccess.core.data.LocalDataEraser
import eyeaccess.core.data.settings.DataStoreSettingsRepository
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.DataEraser
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.SettingsRepository
import eyeaccess.core.tracking.CameraFaceTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    val dataEraser: DataEraser = LocalDataEraser(settingsRepository)

    /**
     * The current settings, or null until they have been read once. Kept for the life of the
     * process, so a recreated activity gets the current value at once.
     */
    val settings: StateFlow<AppSettings?> =
        settingsRepository.settings.stateIn(applicationScope, SharingStarted.Eagerly, null)

    /**
     * Pointer samples for gaze interaction. Phase 1 has no gaze source: this flow never emits
     * a sample, so gaze selection is inactive and the UI says so. The camera pipeline
     * (Phases 2 and 3) replaces it. EyeAccess never produces simulated samples.
     */
    val gazeSamples: StateFlow<GazeSample?> = MutableStateFlow<GazeSample?>(null).asStateFlow()

    /**
     * The camera face tracker (Phase 2). Creating it opens nothing: the camera runs only while
     * its camera view is on screen and the app is visible (ARCHITECTURE §7). It does not feed
     * [gazeSamples]: mapping the face to a screen point needs calibration (Phase 3).
     */
    val faceTracker: CameraFaceTracker by lazy { CameraFaceTracker(applicationContext) }
}
