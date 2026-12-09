package eyeaccess.app.navigation

import eyeaccess.feature.calibration.SelectionTestScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultPredictivePopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import eyeaccess.app.AppContainer
import eyeaccess.app.BuildConfig
import eyeaccess.app.screens.AboutScreen
import eyeaccess.app.screens.HomeScreen
import eyeaccess.app.screens.OnboardingScreen
import eyeaccess.core.model.AppSettings
import eyeaccess.core.tracking.CameraFaceTracker
import eyeaccess.core.tracking.TrackingCameraView
import eyeaccess.core.ui.theme.LocalReducedMotion
import eyeaccess.feature.calibration.CalibrationMode
import eyeaccess.feature.calibration.CalibrationScreen
import eyeaccess.feature.calibration.CameraSetupScreen
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.flow.update
import eyeaccess.feature.settings.PrivacyScreen
import eyeaccess.feature.settings.SettingsScreen
import kotlinx.coroutines.launch

/**
 * The app's back stack and destinations (ADR-019).
 *
 * There are two back routes: the system back gesture or button, handled by [NavDisplay]
 * (with predictive back), and the on-screen Back target of every secondary screen, which
 * gaze users need because they cannot perform the gesture.
 *
 * Entry content reads the settings through [rememberUpdatedState], never as a value captured
 * when the entry was created. An open screen then recomposes when the settings change. In
 * the Phase 1 emulator tests, an open Settings screen kept showing the dwell time it was
 * opened with after Longer was pressed.
 */
@Composable
fun AppNavigation(settings: AppSettings, container: AppContainer) {
    val backStack = rememberNavBackStack(if (settings.onboardingCompleted) HomeRoute else OnboardingRoute)
    val currentSettings by rememberUpdatedState(settings)
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current

    val updateSettings: ((AppSettings) -> AppSettings) -> Unit = { transform ->
        scope.launch { container.settingsRepository.update(transform) }
    }
    val screen by container.screenGeometry.collectAsStateWithLifecycle()
    val activeProfile by container.gazeTracker.activeProfile.collectAsStateWithLifecycle()

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.pop() },
        transitionSpec = if (reducedMotion) {
            { EnterTransition.None togetherWith ExitTransition.None }
        } else {
            defaultTransitionSpec()
        },
        popTransitionSpec = if (reducedMotion) {
            { EnterTransition.None togetherWith ExitTransition.None }
        } else {
            defaultPopTransitionSpec()
        },
        predictivePopTransitionSpec = if (reducedMotion) {
            { _ -> EnterTransition.None togetherWith ExitTransition.None }
        } else {
            defaultPredictivePopTransitionSpec()
        },
        entryProvider = { key ->
            when (key) {
                OnboardingRoute -> NavEntry(key) {
                    OnboardingScreen(
                        onContinue = {
                            scope.launch {
                                container.settingsRepository.update { it.copy(onboardingCompleted = true) }
                                backStack.resetTo(HomeRoute)
                            }
                        },
                    )
                }

                HomeRoute -> NavEntry(key) {
                    HomeScreen(
                        settingsWereReset = currentSettings.settingsWereReset,
                        onAcknowledgeReset = { updateSettings { it.copy(settingsWereReset = false) } },
                        onOpenCameraSetup = { backStack.add(CameraSetupRoute) },
                        onOpenCalibration = { mode ->
                            backStack.add(CalibrationRoute(quick = mode == CalibrationMode.QUICK, checkOnly = mode == CalibrationMode.CHECK))
                        },
                        hasCalibration = activeProfile != null,
                        onOpenSelectionTest = { backStack.add(SelectionTestRoute) },
                        onOpenSettings = { backStack.add(SettingsRoute) },
                        onOpenPrivacy = { backStack.add(PrivacyRoute) },
                        onOpenAbout = { backStack.add(AboutRoute) },
                    )
                }

                // The camera view comes from :core:tracking and is passed in, so that
                // :feature:calibration needs no camera library (rule R-1).
                CameraSetupRoute -> NavEntry(key) {
                    CameraSetupScreen(
                        tracker = container.faceTracker,
                        cameraView = { modifier, overlay -> TrackingCameraView(container.faceTracker, modifier, overlay) },
                        previewMirrored = CameraFaceTracker.PREVIEW_IS_MIRRORED,
                        onBack = { backStack.pop() },
                    )
                }

                // The intro's preview runs the camera; while targets are shown the gaze root
                // runs it without a preview, for as long as this entry is on screen
                // (gazeCameraDemand).
                is CalibrationRoute -> NavEntry(key) {
                    DisposableEffect(Unit) {
                        container.gazeCameraDemand.update { it + 1 }
                        onDispose { container.gazeCameraDemand.update { it - 1 } }
                    }
                    CalibrationScreen(
                        gazeTracker = container.gazeTracker,
                        faceTracker = container.faceTracker,
                        cameraView = { modifier, overlay -> TrackingCameraView(container.faceTracker, modifier, overlay) },
                        previewMirrored = CameraFaceTracker.PREVIEW_IS_MIRRORED,
                        repository = container.calibrationRepository,
                        screen = screen,
                        existing = activeProfile,
                        mode = when {
                            key.checkOnly -> CalibrationMode.CHECK
                            key.quick -> CalibrationMode.QUICK
                            else -> CalibrationMode.FULL
                        },
                        appVersion = BuildConfig.VERSION_NAME,
                        onBack = { backStack.pop() },
                    )
                }

                SelectionTestRoute -> NavEntry(key) {
                    SelectionTestScreen(
                        screen = screen,
                        pitchCm = activeProfile?.validation?.recommendedPitchCm,
                        onBack = { backStack.pop() },
                    )
                }

                SettingsRoute -> NavEntry(key) {
                    SettingsScreen(
                        settings = currentSettings,
                        onUpdate = updateSettings,
                        onOpenPrivacy = { backStack.add(PrivacyRoute) },
                        onDeleteAllData = {
                            scope.launch {
                                container.dataEraser.deleteAllData()
                                backStack.resetTo(OnboardingRoute)
                            }
                        },
                        onBack = { backStack.pop() },
                    )
                }

                PrivacyRoute -> NavEntry(key) {
                    PrivacyScreen(onBack = { backStack.pop() })
                }

                AboutRoute -> NavEntry(key) {
                    AboutScreen(versionName = BuildConfig.VERSION_NAME, onBack = { backStack.pop() })
                }

                else -> error("No destination for $key")
            }
        },
    )
}

/** Goes back one screen. The last entry is never removed, so the back stack is never empty. */
private fun NavBackStack<NavKey>.pop() {
    if (size > 1) removeAt(lastIndex)
}

/** Replaces the whole back stack with [route]. The new entry is added first, so the stack is never empty. */
private fun NavBackStack<NavKey>.resetTo(route: NavKey) {
    add(route)
    while (size > 1) removeAt(0)
}
