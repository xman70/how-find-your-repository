package eyeaccess.spike.pointer

import androidx.lifecycle.LifecycleOwner
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.StoredProfiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the system pointer needs from the app (ADR-046). In the `spike` build the app's own
 * objects provide it, so the pointer and the app share one camera session, one calibration and
 * one set of settings. Other builds contain no host and no pointer.
 */
interface SystemPointerHost {

    /** The app's gaze tracker: its samples move the pointer. */
    val gazeTracker: GazeTracker

    /** The stored calibration profiles. */
    val profiles: Flow<StoredProfiles>

    /** The app's settings, or null until read. */
    val settings: StateFlow<AppSettings?>

    /** True while an EyeAccess screen is visible; the app's own gaze control is then in use. */
    val appVisible: StateFlow<Boolean>

    /** The geometry of a window of this size on the current display, measured as the app does. */
    fun screenGeometry(widthPx: Int, heightPx: Int): ScreenGeometry

    /** Whether the camera permission is granted. */
    fun cameraGranted(): Boolean

    /**
     * Runs the camera for gaze, without a preview, until the calling coroutine is cancelled.
     * The camera follows [lifecycleOwner]. Main thread only.
     */
    suspend fun runCamera(lifecycleOwner: LifecycleOwner)
}

/** Where the `spike` build's application registers its [SystemPointerHost]. */
object SystemPointerHosts {
    @Volatile
    var host: SystemPointerHost? = null
}
