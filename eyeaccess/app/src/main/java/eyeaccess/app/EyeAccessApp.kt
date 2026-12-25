package eyeaccess.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.app.gaze.GazeCursor
import eyeaccess.app.gaze.GazePauseButton
import eyeaccess.app.gaze.RestReminderBanner
import eyeaccess.app.gaze.rememberCameraGranted
import eyeaccess.app.gaze.rememberScreenGeometry
import eyeaccess.app.navigation.AppNavigation
import eyeaccess.core.engine.interaction.FacialGestureSwitch
import eyeaccess.core.engine.interaction.GestureSwitchConfig
import eyeaccess.core.engine.interaction.RestReminder
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.StoredProfiles
import eyeaccess.core.model.TrackingState
import eyeaccess.core.tracking.GazeCameraSession
import eyeaccess.core.ui.components.ScanSelectBar
import eyeaccess.core.ui.components.endHalf
import eyeaccess.core.ui.gaze.InteractionHost
import eyeaccess.core.ui.gaze.ScanHighlight
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.core.ui.theme.targetHeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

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
        GazeRoot(container, current) { controls ->
            // The overlay (pause button, scanning highlight and cursor) and the Select bar are
            // inside the host, so they are gaze targets like any other.
            InteractionHost(
                samples = controls.samples,
                dwellTimeMillis = current.dwellTimeMillis,
                scanStepMillis = controls.scanStepMillis,
                switchPresses = controls.switchPresses,
                onEyeSelection = { mean, bounds -> container.gazeTracker.reportSelection(mean, bounds) },
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // With the Select bar below, the screens no longer reach the bottom edge,
                        // so the bar takes the bottom insets and the screens do not pad for them.
                        val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(if (controls.selectBar) Modifier.consumeWindowInsets(bottom) else Modifier),
                        ) {
                            AppNavigation(settings = current, container = container)
                        }
                        if (controls.selectBar) {
                            ScanSelectBar(
                                paused = controls.paused,
                                modifier = Modifier
                                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                                    .padding(8.dp),
                            )
                        }
                    }
                    controls.overlay(this)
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

/** What the gaze root gives the interaction host and the layout around the screens. */
private class GazeControls(
    val samples: StateFlow<GazeSample?>,
    val scanStepMillis: Int?,
    val switchPresses: Flow<Unit>,
    val selectBar: Boolean,
    val paused: Boolean,
    val overlay: @Composable BoxScope.() -> Unit,
)

/**
 * Gaze control around the whole app (ARCHITECTURE §9): measures the window, sets up the pointer
 * (eye gaze with the calibration profile that fits the window, or head control with its neutral
 * pose, ADR-037), runs the background camera session while the pointer is ready, eye control is
 * on and the camera is allowed, draws the cursor, and offers pause and resume.
 *
 * - While paused, only the resume button reacts to gaze; every other sample loses its point
 *   (ADR-023).
 * - While the camera follows the eyes or the head, also when paused, the screen stays on (ADR-022).
 * - With eye control off (Settings, ADR-022) the camera runs only for screens that ask for it,
 *   the interaction host gets no samples, the cursor and pause button are hidden, and the
 *   calibration is kept.
 * - In scanning mode (ADR-036) it shows the Select bar and the highlight, and passes Space, Enter
 *   and the facial-gesture switch (ADR-040) to the host as the select input.
 * - It counts active control time for the optional rest reminder (ADR-039).
 * - It passes eye-gaze selections to the tracker for the optional drift correction (ADR-038).
 * - Screens that need the camera while gaze control stays as it is (head-control setup, the
 *   facial-gesture switch, Quick answers) run it through [AppContainer.extraCameraDemand]; while
 *   the facial-gesture screen is open, the gesture selects nothing (ADR-040).
 * - While a calibration shows its dots, it hides everything of its own
 *   ([AppContainer.calibrationDotsShown]).
 */
@Composable
private fun GazeRoot(
    container: AppContainer,
    settings: AppSettings,
    content: @Composable (GazeControls) -> Unit,
) {
    var windowSize by remember { mutableStateOf(IntSize.Zero) }
    val screen = rememberScreenGeometry(windowSize)
    val stored by container.calibrationRepository.profiles.collectAsStateWithLifecycle(initialValue = StoredProfiles.EMPTY)
    val profile = screen?.let { stored.forScreen(it) }
    LaunchedEffect(profile) { container.gazeTracker.setProfile(profile) }
    LaunchedEffect(screen) { container.screenGeometry.value = screen }

    // The pointer: eye gaze, or head control once its neutral pose has been captured (ADR-037).
    val headControl = settings.pointerMode == PointerMode.HEAD
    val pointerConfig = if (headControl && screen != null) {
        PointerConfig.Head(settings.headCentre, settings.headRangeDegrees, screen)
    } else {
        PointerConfig.Eyes
    }
    LaunchedEffect(pointerConfig) { container.gazeTracker.setPointer(pointerConfig) }
    LaunchedEffect(settings.driftCorrectionEnabled) { container.gazeTracker.setDriftCorrection(settings.driftCorrectionEnabled) }
    val pointerReady = if (headControl) settings.headCentre != null && screen != null else profile != null

    val cameraGranted = rememberCameraGranted()
    val demand by container.gazeCameraDemand.collectAsStateWithLifecycle()
    val extraDemand by container.extraCameraDemand.collectAsStateWithLifecycle()
    val calibrating = demand > 0
    val dotsShown by container.calibrationDotsShown.collectAsStateWithLifecycle()
    val eyeControl = settings.eyeControlEnabled
    val following = ((eyeControl && pointerReady) || calibrating || extraDemand > 0) && cameraGranted
    GazeCameraSession(container.faceTracker, active = following)

    var paused by rememberSaveable { mutableStateOf(false) }
    val currentPaused by rememberUpdatedState(paused)
    val resumeBounds = remember { mutableStateOf<Rect?>(null) }
    val scope = rememberCoroutineScope()
    val samples = remember(paused, eyeControl) {
        if (!eyeControl) {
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

    // Scanning (ADR-036) runs while the pointer is ready: it keeps time with the pointer's samples.
    val scanning = eyeControl && pointerReady && !dotsShown && settings.selectionMode == SelectionMode.SCANNING
    LaunchedEffect(scanning) { container.scanningActive.value = scanning }
    val switchPresses = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 4) }
    LaunchedEffect(scanning) {
        if (scanning) container.switchKeyPresses.collect { switchPresses.tryEmit(Unit) }
    }
    val gesture = settings.gestureSwitch
    val sensitivity = settings.gestureSensitivity
    val practising by container.gesturePractice.collectAsStateWithLifecycle()
    LaunchedEffect(scanning, gesture, sensitivity, practising) {
        if (!scanning || gesture == FacialGesture.OFF || practising) return@LaunchedEffect
        val switch = FacialGestureSwitch(gesture, GestureSwitchConfig.of(gesture, sensitivity))
        container.gazeTracker.frames.filterNotNull().collect { frame ->
            val tracked = frame.state == TrackingState.TRACKING
            val fired = switch.onFrame(frame.timestampNanos, if (tracked) frame.blendshapes else null).fired
            if (fired && !currentPaused) switchPresses.tryEmit(Unit)
        }
    }

    // Rest reminders (ADR-039): active time is a tracked pointer while control is not paused.
    var restDue by remember { mutableStateOf(false) }
    val reminder = remember { RestReminder(0L) }
    val reminderMinutes = settings.restReminderMinutes
    LaunchedEffect(reminderMinutes, eyeControl) {
        reminder.intervalNanos = reminderMinutes * NANOS_PER_MINUTE
        if (reminderMinutes == 0 || !eyeControl) {
            restDue = false
            return@LaunchedEffect
        }
        container.gazeSamples.collect { sample ->
            if (sample != null && reminder.onTick(sample.timestampNanos, sample.point != null && !currentPaused)) restDue = true
        }
    }
    LaunchedEffect(restDue, dotsShown) {
        if (restDue && !dotsShown) {
            delay(REST_BANNER_MILLIS)
            restDue = false
        }
    }

    val controlsShown = eyeControl && pointerReady && !dotsShown
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { windowSize = it }
            // Android counts only touches and keys as use of the phone. Without this the screen would go
            // dark after its usual time, and someone who cannot touch it could not get it back.
            .then(if (following) Modifier.keepScreenOn() else Modifier),
    ) {
        content(
            GazeControls(
                samples = samples,
                scanStepMillis = if (scanning && !paused) settings.scanStepMillis else null,
                switchPresses = switchPresses,
                selectBar = scanning,
                paused = paused,
            ) {
                if (controlsShown) {
                    GazePauseButton(
                        paused = paused,
                        headControl = headControl,
                        onToggle = { paused = !paused },
                        onBounds = { resumeBounds.value = it },
                        modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp).endHalf(),
                    )
                    ScanHighlight()
                    GazeCursor(container.gazeSamples)
                }
                if (restDue && !dotsShown) {
                    // Below the pause button, which stays reachable.
                    RestReminderBanner(
                        onDismiss = { restDue = false },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .safeDrawingPadding()
                            .padding(start = 8.dp, end = 8.dp, top = targetHeight() + 16.dp),
                    )
                }
            },
        )
    }
}

private const val NANOS_PER_MINUTE = 60_000_000_000L

/** The rest reminder disappears by itself after this long (ADR-039). */
private const val REST_BANNER_MILLIS = 20_000L
