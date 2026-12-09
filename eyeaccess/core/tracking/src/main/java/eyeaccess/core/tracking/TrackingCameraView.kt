package eyeaccess.core.tracking

import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle

/**
 * Runs [tracker] while this composable is on screen and the app is at least started, and
 * shows the live front-camera preview. Leaving the screen or putting the app in the
 * background stops the camera and releases the face model (TEST_PLAN TP-INST-05): the
 * session follows [rememberCameraLifecycleOwner], which is bounded by both the screen's
 * lifecycle and the activity's.
 *
 * The preview is drawn on screen only. It is never recorded, saved or sent (ADR-006).
 * It is scaled to fit, mirrored ([CameraFaceTracker.PREVIEW_IS_MIRRORED]) and has the analysed
 * image's 4:3 field of view, so an [overlay] in a box with the analysed image's aspect ratio
 * lines up with it.
 */
@Composable
fun TrackingCameraView(
    tracker: CameraFaceTracker,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val lifecycleOwner = rememberCameraLifecycleOwner()
    LaunchedEffect(tracker, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            tracker.run(lifecycleOwner)
        }
    }
    val surfaceRequest by tracker.surfaceRequests.collectAsStateWithLifecycle()
    Box(modifier = modifier.clipToBounds()) {
        surfaceRequest?.let { request ->
            CameraXViewfinder(
                surfaceRequest = request,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
        overlay()
    }
}
