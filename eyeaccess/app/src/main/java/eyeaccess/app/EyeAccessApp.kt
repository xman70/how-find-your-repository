package eyeaccess.app

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eyeaccess.app.gaze.GazeCursor
import eyeaccess.app.gaze.GazePauseButton
import eyeaccess.app.gaze.rememberCameraGranted
import eyeaccess.app.gaze.rememberScreenGeometry
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.StoredProfiles
import eyeaccess.core.tracking.GazeCameraSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.app.navigation.AppNavigation
import eyeaccess.core.ui.gaze.InteractionHost
import eyeaccess.core.ui.theme.EyeAccessTheme

/** Root composable: theme from the user's settings, the interaction host and navigation. */
@Composable
fun EyeAccessApp(container: AppContainer) {
    val settings by container.settings.collectAsStateWithLifecycle()
    val current = settings
    if (current == null) {
        EyeAccessTheme {
            Loading()
        }
        return
    }
    EyeAccessTheme(
        highContrast = current.highContrast,
        targetScale = current.targetScale,
        reducedMotion = current.reducedMotion,
    ) {
        GazeRoot(container, eyeControlEnabled = current.eyeControlEnabled) { samples, overlay ->
            // The overlay (pause button and cursor) is inside the host, so the pause button
            // is a gaze target like any other.
            InteractionHost(samples = samples, dwellTimeMillis = current.dwellTimeMillis) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AppNavigation(settings = current, container = container)
                    overlay()
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.app_loading), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/**
 * Gaze control around the whole app (ARCHITECTURE §9): measures the window, activates the
 * calibration profile that fits it, runs the background camera session while a profile is
 * active, eye control is on and the camera is allowed, draws the gaze cursor, and offers pause
 * and resume.
 *
 * While paused, only the resume button reacts to gaze; every other sample loses its point.
 * With eye control off (Settings, ADR-022) the camera runs only for calibration, and the
 * interaction host gets no samples, the cursor and pause button are hidden, and the calibration
 * is kept.
 */
@Composable
private fun GazeRoot(
    container: AppContainer,
    eyeControlEnabled: Boolean,
    content: @Composable (samples: StateFlow<GazeSample?>, overlay: @Composable BoxScope.() -> Unit) -> Unit,
) {
    var windowSize by remember { mutableStateOf(IntSize.Zero) }
    val screen = rememberScreenGeometry(windowSize)
    val stored by container.calibrationRepository.profiles.collectAsStateWithLifecycle(initialValue = StoredProfiles.EMPTY)
    val profile = screen?.let { stored.forScreen(it) }
    LaunchedEffect(profile) { container.gazeTracker.setProfile(profile) }
    LaunchedEffect(screen) { container.screenGeometry.value = screen }
    val cameraGranted = rememberCameraGranted()
    val demand by container.gazeCameraDemand.collectAsStateWithLifecycle()
    val calibrating = demand > 0
    GazeCameraSession(container.faceTracker, active = ((eyeControlEnabled && profile != null) || calibrating) && cameraGranted)

    var paused by rememberSaveable { mutableStateOf(false) }
    val resumeBounds = remember { mutableStateOf<Rect?>(null) }
    val scope = rememberCoroutineScope()
    val samples = remember(paused, eyeControlEnabled) {
        if (!eyeControlEnabled) {
            MutableStateFlow<GazeSample?>(null)
        } else if (!paused) {
            container.gazeSamples
        } else {
            container.gazeSamples.map { sample ->
                val point = sample?.point ?: return@map sample
                val bounds = resumeBounds.value
                if (bounds != null && bounds.contains(Offset(point.x, point.y))) sample else sample.copy(point = null, confidence = 0f)
            }.stateIn(scope, SharingStarted.WhileSubscribed(), null)
        }
    }
    Box(modifier = Modifier.fillMaxSize().onSizeChanged { windowSize = it }) {
        content(samples) {
            if (eyeControlEnabled && profile != null && !calibrating) {
                GazePauseButton(
                    paused = paused,
                    onToggle = { paused = !paused },
                    onBounds = { resumeBounds.value = it },
                    modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp),
                )
                GazeCursor(container.gazeSamples)
            }
        }
    }
}
