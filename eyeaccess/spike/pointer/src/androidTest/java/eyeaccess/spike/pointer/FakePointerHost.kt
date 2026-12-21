package eyeaccess.spike.pointer

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.Bounds
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.StoredProfiles
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Test only: a gaze tracker whose samples the test writes. The emulators have no front camera,
 * and these tests check the pointer, not the tracking (TEST_PLAN TP-SPIKE-02).
 */
class ScriptedGazeTracker : GazeTracker {
    override val frames = MutableStateFlow<GazeFrame?>(null)
    override val samples = MutableStateFlow<GazeSample?>(null)
    override val activeProfile = MutableStateFlow<CalibrationProfile?>(null)
    override val pointerConfig = MutableStateFlow<PointerConfig>(PointerConfig.Eyes)

    override fun setProfile(profile: CalibrationProfile?) {
        activeProfile.value = profile
    }

    override fun setPointer(config: PointerConfig) {
        pointerConfig.value = config
    }

    override fun setDriftCorrection(enabled: Boolean) = Unit

    override fun reportSelection(pointerMean: ScreenPoint, target: Bounds) = Unit
}

/** Test only: the app's side of the pointer, with a camera that only records that it runs. */
class FakePointerHost(settings: AppSettings) : SystemPointerHost {
    val tracker = ScriptedGazeTracker()
    override val gazeTracker: GazeTracker get() = tracker
    override val profiles = MutableStateFlow(StoredProfiles.EMPTY)
    override val settings = MutableStateFlow<AppSettings?>(settings)
    override val appVisible = MutableStateFlow(false)

    @Volatile
    var cameraRunning = false
        private set

    @Volatile
    var cameraLifecycle: Lifecycle.State? = null
        private set

    override fun screenGeometry(widthPx: Int, heightPx: Int) = ScreenGeometry(widthPx, heightPx, 420.0, DisplayRotation.ROTATION_0)

    override fun cameraGranted() = true

    override suspend fun runCamera(lifecycleOwner: LifecycleOwner) {
        cameraLifecycle = lifecycleOwner.lifecycle.currentState
        cameraRunning = true
        try {
            awaitCancellation()
        } finally {
            cameraRunning = false
        }
    }
}
