package eyeaccess.core.tracking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs the camera for gaze control behind every screen while [active] (gaze control is on and a
 * calibration profile fits the screen) and the app is at least started. Only image analysis is
 * bound: no camera image is shown, recorded, saved or sent (ADR-006). Android's own camera
 * indicator stays visible, and the app shows its gaze status with a pause control.
 *
 * While a [TrackingCameraView] is on screen this session steps aside and that view runs the
 * camera with a preview instead; the camera restarts briefly at each switch. As in
 * [TrackingCameraView], the session runs on [Dispatchers.Main] (ARCHITECTURE §3.4).
 */
@Composable
fun GazeCameraSession(tracker: CameraFaceTracker, active: Boolean) {
    val viewfinders by tracker.viewfinders.collectAsStateWithLifecycle()
    if (!active || viewfinders > 0) return
    val lifecycleOwner = rememberCameraLifecycleOwner()
    LaunchedEffect(tracker, lifecycleOwner) {
        withContext(Dispatchers.Main) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                tracker.run(lifecycleOwner, withPreview = false)
            }
        }
    }
}
