package eyeaccess.app

import eyeaccess.core.model.ScreenGeometry
import kotlinx.coroutines.flow.MutableStateFlow
import android.content.Context
import eyeaccess.core.data.LocalDataEraser
import eyeaccess.core.data.calibration.DataStoreCalibrationRepository
import eyeaccess.core.data.settings.DataStoreSettingsRepository
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.CalibrationRepository
import eyeaccess.core.model.DataEraser
import eyeaccess.core.engine.gaze.FaceGazeTracker
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.SettingsRepository
import eyeaccess.core.tracking.CameraFaceTracker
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

    val dataEraser: DataEraser = LocalDataEraser(settingsRepository, calibrationRepository)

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
}
