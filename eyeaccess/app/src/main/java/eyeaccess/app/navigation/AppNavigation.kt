package eyeaccess.app.navigation

import eyeaccess.feature.calibration.SelectionTestScreen
import eyeaccess.feature.browser.ui.BrowserScreen
import eyeaccess.feature.browser.WebEngineInfo
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import eyeaccess.core.model.TextEntryResult
import eyeaccess.feature.keyboard.KeyboardPracticeScreen
import eyeaccess.feature.keyboard.KeyboardScreen
import eyeaccess.feature.keyboard.TypingTestScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import eyeaccess.app.notices.NoticeContent
import eyeaccess.app.notices.NoticeRegister
import eyeaccess.app.screens.AboutScreen
import eyeaccess.app.screens.HomeScreen
import eyeaccess.app.screens.NoticeTextScreen
import eyeaccess.app.screens.NoticesScreen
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
import eyeaccess.feature.settings.Publisher
import eyeaccess.feature.settings.SettingsScreen
import eyeaccess.feature.settings.ControlSettingsScreen
import eyeaccess.feature.calibration.GestureSwitchScreen
import eyeaccess.feature.calibration.HeadControlScreen
import eyeaccess.feature.calibration.QuickAnswersScreen
import eyeaccess.feature.calibration.headControlKeepSeconds
import eyeaccess.app.language.AppLanguage
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.SpeechOutput
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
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

    // Sizes that come from the eye-gaze calibration apply to the eye pointer only (ADR-037). With
    // head control the selection test leaves out its calibration-sized grid, and the keyboard and
    // the typing test use the smallest key pitch, because the calibration measured the eyes, not
    // the head.
    fun headPointer(): Boolean = currentSettings.pointerMode == PointerMode.HEAD && currentSettings.headCentre != null
    fun gazePitchCm(): Double? = if (headPointer()) null else activeProfile?.validation?.recommendedPitchCm
    val textEntry by container.textEntry.current.collectAsStateWithLifecycle()

    // Optional speech (ADR-041): the engine starts when speech is turned on and is released when
    // it is turned off. Whenever the app comes to the front, it looks again for voices.
    val speechEnabled = settings.speechEnabled
    val speechOutput: SpeechOutput? = remember(speechEnabled) { if (speechEnabled) container.speech() else null }
    LaunchedEffect(speechEnabled) { if (!speechEnabled) container.releaseSpeech() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { container.refreshSpeech() }
    val speech by rememberUpdatedState(speechOutput)

    // The keyboard screen follows the open text request (TextEntryCoordinator): it opens with a
    // request and closes when the request ends, however it ends.
    LaunchedEffect(textEntry) {
        val shown = backStack.lastOrNull() == KeyboardRoute
        if (textEntry != null && !shown) backStack.add(KeyboardRoute)
        if (textEntry == null && shown) backStack.pop()
    }

    // The practice texts exist only while the practice screen is in the back stack (ADR-015).
    val practiceOpen = KeyboardPracticeRoute in backStack
    LaunchedEffect(practiceOpen) {
        if (!practiceOpen) container.practiceTexts.value = emptyMap()
    }

    NavDisplay(
        backStack = backStack,
        onBack = {
            // The keyboard handles Back itself, asking before it discards text. Should Back reach
            // the navigation on the keyboard screen all the same, the request is cancelled.
            if (backStack.lastOrNull() == KeyboardRoute) container.textEntry.cancelCurrent() else backStack.pop()
        },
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
                        onOpenKeyboardPractice = { backStack.add(KeyboardPracticeRoute) },
                        onOpenTypingTest = { backStack.add(TypingTestRoute) },
                        onOpenBrowser = { backStack.add(BrowserRoute) },
                        headControl = headPointer(),
                        quickAnswers = currentSettings.pursuitPanelEnabled,
                        onOpenQuickAnswers = { backStack.add(QuickAnswersRoute) },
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
                        // A new calibration turns eye control back on (ADR-022).
                        onSaved = { updateSettings { it.copy(eyeControlEnabled = true) } },
                        onTargetsShown = { container.calibrationDotsShown.value = it },
                    )
                }

                SelectionTestRoute -> NavEntry(key) {
                    // With head control, the grid sized from the eye-gaze calibration is not offered.
                    SelectionTestScreen(
                        screen = screen,
                        pitchCm = gazePitchCm(),
                        headControl = headPointer(),
                        onBack = { backStack.pop() },
                    )
                }

                // The keyboard for the open text request. Without one (the process was recreated
                // with this screen on top) it shows nothing and the effect above closes it.
                KeyboardRoute -> NavEntry(key) {
                    val pending = textEntry
                    if (pending != null) {
                        KeyboardScreen(
                            request = pending.request,
                            wordLists = container.wordLists,
                            screen = screen,
                            pitchCm = gazePitchCm(),
                            onResult = { result -> container.textEntry.finish(pending, result) },
                            speech = speech,
                            keyboard = pending.keyboard,
                        )
                    }
                }

                // Requests are made in the app's UI scope: this screen leaves composition while
                // the keyboard covers it (TextEntryCoordinator).
                KeyboardPracticeRoute -> NavEntry(key) {
                    val texts by container.practiceTexts.collectAsStateWithLifecycle()
                    KeyboardPracticeScreen(
                        texts = texts,
                        calibrated = activeProfile?.validation != null,
                        headControl = headPointer(),
                        onEdit = { field, request ->
                            container.uiScope.launch {
                                val result = container.textEntry.requestText(request)
                                if (result is TextEntryResult.Done) {
                                    container.practiceTexts.update { it + (field to result.text) }
                                }
                            }
                        },
                        onBack = { backStack.pop() },
                    )
                }

                TypingTestRoute -> NavEntry(key) {
                    TypingTestScreen(
                        wordLists = container.wordLists,
                        screen = screen,
                        pitchCm = gazePitchCm(),
                        onBack = { backStack.pop() },
                        headControl = headPointer(),
                    )
                }

                // Typed text reaches the browser through the TextEntryRequester port, requested in
                // the app's UI scope: the keyboard covers the browser (ADR-027).
                BrowserRoute -> NavEntry(key) {
                    BrowserScreen(
                        session = container.browserSession,
                        bookmarks = container.bookmarkRepository,
                        textEntry = container.textEntryRequester,
                        requestScope = container.uiScope,
                        safeBrowsing = currentSettings.safeBrowsingEnabled,
                        onClose = { backStack.pop() },
                        speech = speech,
                    )
                }

                // The language is Android's (ADR-042): read when the screen opens, and read again
                // after a change, which also makes Android show the activity again.
                SettingsRoute -> NavEntry(key) {
                    val context = LocalContext.current
                    var language by remember { mutableStateOf(AppLanguage.current(context)) }
                    SettingsScreen(
                        settings = currentSettings,
                        onUpdate = updateSettings,
                        onOpenControls = { backStack.add(ControlSettingsRoute) },
                        language = language,
                        onLanguageChange = { choice ->
                            AppLanguage.set(context, choice)
                            language = AppLanguage.current(context)
                        },
                        speech = speech,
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
                    PrivacyScreen(
                        publisher = Publisher(BuildConfig.DEVELOPER_NAME, BuildConfig.PRIVACY_CONTACT, BuildConfig.PRIVACY_POLICY_ADDRESS),
                        onBack = { backStack.pop() },
                    )
                }

                ControlSettingsRoute -> NavEntry(key) {
                    ControlSettingsScreen(
                        settings = currentSettings,
                        hasEyeCalibration = activeProfile != null,
                        onUpdate = updateSettings,
                        onOpenHeadControl = { backStack.add(HeadControlRoute) },
                        onOpenGestureSwitch = { backStack.add(GestureSwitchRoute) },
                        onOpenCalibration = { backStack.add(CalibrationRoute()) },
                        onBack = { backStack.pop() },
                    )
                }

                // Head control (ADR-037). Going back to eye gaze is written in the app's UI scope,
                // so that it is stored even when this screen closes with the activity.
                HeadControlRoute -> NavEntry(key) {
                    ExtraCameraDemand(container.extraCameraDemand)
                    val scanning = currentSettings.selectionMode == SelectionMode.SCANNING
                    // What head control that is not kept goes back to; it stays when the phone is turned.
                    val eyeControlBefore = rememberSaveable { currentSettings.eyeControlEnabled }
                    HeadControlScreen(
                        frames = container.gazeTracker.frames,
                        hasCentre = currentSettings.headCentre != null,
                        headControlOn = currentSettings.pointerMode == PointerMode.HEAD,
                        rangeDegrees = currentSettings.headRangeDegrees,
                        onCentreCaptured = { centre -> updateSettings { it.withHeadControl(centre) } },
                        onRevert = {
                            container.uiScope.launch {
                                container.settingsRepository.update { it.withoutHeadControl(eyeControlBefore) }
                            }
                        },
                        onRangeChange = { degrees -> updateSettings { it.copy(headRangeDegrees = degrees) } },
                        onBack = { backStack.pop() },
                        keepSeconds = headControlKeepSeconds(if (scanning) currentSettings.scanStepMillis else null),
                    )
                }

                // While this screen is open, the gesture is only counted on it (ADR-040).
                GestureSwitchRoute -> NavEntry(key) {
                    ExtraCameraDemand(container.extraCameraDemand)
                    DisposableEffect(Unit) {
                        container.gesturePractice.value = true
                        onDispose { container.gesturePractice.value = false }
                    }
                    GestureSwitchScreen(
                        frames = container.gazeTracker.frames,
                        gesture = currentSettings.gestureSwitch,
                        sensitivity = currentSettings.gestureSensitivity,
                        scanningOn = currentSettings.selectionMode == SelectionMode.SCANNING,
                        onGestureChange = { gesture -> updateSettings { it.copy(gestureSwitch = gesture) } },
                        onSensitivityChange = { level -> updateSettings { it.copy(gestureSensitivity = level) } },
                        onBack = { backStack.pop() },
                    )
                }

                // Quick answers (ADR-040): pursuits need iris features, so the camera runs here
                // whatever moves the pointer.
                QuickAnswersRoute -> NavEntry(key) {
                    ExtraCameraDemand(container.extraCameraDemand)
                    QuickAnswersScreen(
                        frames = container.gazeTracker.frames,
                        reducedMotion = LocalReducedMotion.current,
                        speech = speech,
                        onRecalibrate = { backStack.add(CalibrationRoute(quick = activeProfile != null)) },
                        onBack = { backStack.pop() },
                    )
                }

                AboutRoute -> NavEntry(key) {
                    val context = LocalContext.current
                    val webEngine = remember(context) { WebEngineInfo.describe(context) }
                    AboutScreen(
                        versionName = BuildConfig.VERSION_NAME,
                        webEngine = webEngine,
                        onOpenNotices = { backStack.add(NoticesRoute) },
                        onBack = { backStack.pop() },
                    )
                }

                NoticesRoute -> NavEntry(key) {
                    val register by produceState<NoticeRegister?>(null) { value = container.notices.register() }
                    NoticesScreen(
                        register = register,
                        onOpenText = { path, title -> backStack.add(NoticeTextRoute(path, title)) },
                        onBack = { backStack.pop() },
                    )
                }

                is NoticeTextRoute -> NavEntry(key) {
                    val content by produceState<NoticeContent?>(null, key) {
                        value = key.lineCount?.let { container.notices.section(key.path, key.firstLine, it) } ?: container.notices.file(key.path)
                    }
                    NoticeTextScreen(
                        title = key.title,
                        content = content,
                        onOpenSection = { section ->
                            backStack.add(NoticeTextRoute(key.path, section.name.ifEmpty { key.title }, section.firstLine, section.lineCount))
                        },
                        onBack = { backStack.pop() },
                    )
                }

                else -> error("There is no screen for this route")
            }
        },
    )
}

/**
 * Runs the camera while the calling entry is shown, leaving gaze control as it is
 * ([AppContainer.extraCameraDemand]).
 */
@Composable
private fun ExtraCameraDemand(demand: MutableStateFlow<Int>) {
    DisposableEffect(demand) {
        demand.update { it + 1 }
        onDispose { demand.update { it - 1 } }
    }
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
