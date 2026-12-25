package eyeaccess.feature.calibration

import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.FaceTracker
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.gaze.CalibrationSample
import eyeaccess.core.engine.gaze.CorrectionFitter
import eyeaccess.core.engine.gaze.CorrectionResult
import eyeaccess.core.engine.gaze.CorrectionSample
import eyeaccess.core.engine.gaze.FitFailure
import eyeaccess.core.engine.gaze.FitResult
import eyeaccess.core.engine.gaze.GazeModelFitter
import eyeaccess.core.engine.gaze.GazePointer
import eyeaccess.core.engine.gaze.SampleTrimming
import eyeaccess.core.engine.gaze.TargetEvent
import eyeaccess.core.engine.gaze.TargetLayouts
import eyeaccess.core.engine.gaze.TargetPoint
import eyeaccess.core.engine.gaze.TargetRun
import eyeaccess.core.engine.gaze.ValidationMetrics
import eyeaccess.core.engine.gaze.ValidationRecording
import eyeaccess.core.engine.gaze.ValidationSample
import eyeaccess.core.engine.gaze.then
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.CalibrationRepository
import eyeaccess.core.model.GazeFeatures
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ValidationSummary
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Where the calibration flow is (ARCHITECTURE §8). */
private sealed interface Stage {
    data object Intro : Stage
    data class Targets(val kind: Kind) : Stage
    data class Report(val profile: CalibrationProfile, val checkOnly: Boolean = false) : Stage
    data class Failed(val message: Int) : Stage
    data object Saved : Stage

    enum class Kind { CALIBRATION, VALIDATION, QUICK }
}

/** What the calibration screen does. */
enum class CalibrationMode {
    /** Nine calibration targets, then twelve validation targets; the result can be saved. */
    FULL,

    /** Five targets fit an output correction on the saved profile; accuracy is not measured. */
    QUICK,

    /** Twelve validation targets through the saved profile; nothing is changed or saved. */
    CHECK,
}

/**
 * Calibration, validation, quick recalibration and the accuracy check on the full window
 * (ARCHITECTURE §8).
 *
 * 1. Calibration: nine targets; frames without a face are not used, and a target with too many
 *    is shown again. The samples are trimmed and the ridge model is fitted by cross-validation.
 * 2. Validation: twelve other targets, looked at through the new model without a visible
 *    pointer. Nothing from validation is used for fitting.
 * 3. Report: accuracy in centimetres and degrees, precision, data loss and the recommended
 *    target size. The user or a caregiver saves the profile or calibrates again.
 *
 * Quick recalibration ([quick] with an [existing] profile) shows five targets and fits an
 * output correction on top of the existing model; its report keeps the last validation and says
 * that accuracy was not measured again.
 *
 * The accuracy check ([CalibrationMode.CHECK] with an [existing] profile) runs the twelve
 * validation targets through the saved profile and reports the numbers without changing anything,
 * for example to measure drift (TP-ACC-05) or to decide whether to recalibrate.
 *
 * [QUICK][CalibrationMode.QUICK] and [CHECK][CalibrationMode.CHECK] need a saved profile that
 * fits the current window; without one the screen runs a full calibration.
 *
 * The intro is step 1 of ARCHITECTURE §8: the camera permission if it is missing, then the live
 * preview with the positioning advice of Camera setup. While the preview is shown its view runs
 * the camera; once the targets start, the caller's background session runs it without a preview.
 *
 * Calibration samples exist only in memory during the run: only the fitted parameters and the
 * summary numbers are saved. Starting needs a touch or switch until a profile exists.
 * [onSaved] is called once a new profile has been saved (the app then turns eye control on).
 * [onTargetsShown] tells when the targets are on screen. Nothing else may be shown then, least of all
 * the pointer: it would pull the eyes away. Before and after them, someone who already has a pointer
 * needs it to start, to save the result and to go back.
 */
@Composable
fun CalibrationScreen(
    gazeTracker: GazeTracker,
    faceTracker: FaceTracker,
    cameraView: CameraView,
    previewMirrored: Boolean,
    repository: CalibrationRepository,
    screen: ScreenGeometry?,
    existing: CalibrationProfile?,
    mode: CalibrationMode,
    appVersion: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSaved: () -> Unit = {},
    onTargetsShown: (Boolean) -> Unit = {},
) {
    val geometry = screen
    // What was measured belongs to one way of holding the phone. When the phone is turned by a quarter,
    // Android starts this screen anew. When it is flipped over, Android does not, so the screen does.
    val held = geometry?.rotation
    var stage by remember(held) { mutableStateOf<Stage>(Stage.Intro) }
    // True while the result of the targets just shown is calculated. Not a stage of its own: see the
    // effect that runs the targets.
    var working by remember(held) { mutableStateOf(false) }
    var targetIndex by remember(held) { mutableIntStateOf(0) }
    var progress by remember(held) { mutableFloatStateOf(0f) }
    var model by remember { mutableStateOf<GazeModel?>(null) }
    var baseline by remember { mutableDoubleStateOf(0.0) }
    val scope = rememberCoroutineScope()
    val profileFits = existing != null && geometry != null && existing.screen.isCompatibleWith(geometry)
    val effectiveMode = if (profileFits) mode else CalibrationMode.FULL
    var checking by remember { mutableStateOf(false) }
    val targetsShown = stage is Stage.Targets
    val reportTargets by rememberUpdatedState(onTargetsShown)
    DisposableEffect(targetsShown) {
        reportTargets(targetsShown)
        onDispose { reportTargets(false) }
    }

    when (val current = stage) {
        Stage.Intro -> Intro(effectiveMode, geometry != null, faceTracker, cameraView, previewMirrored, onBack) {
            when (effectiveMode) {
                CalibrationMode.FULL -> {
                    checking = false
                    stage = Stage.Targets(Stage.Kind.CALIBRATION)
                }
                CalibrationMode.QUICK -> stage = Stage.Targets(Stage.Kind.QUICK)
                CalibrationMode.CHECK -> {
                    val saved = checkNotNull(existing)
                    model = saved.model
                    baseline = saved.opennessBaseline
                    checking = true
                    stage = Stage.Targets(Stage.Kind.VALIDATION)
                }
            }
        }
        is Stage.Targets -> {
            val g = checkNotNull(geometry) { "Targets need a measured window" }
            val layout = when (current.kind) {
                Stage.Kind.CALIBRATION -> TargetLayouts.CALIBRATION
                Stage.Kind.VALIDATION -> TargetLayouts.VALIDATION
                Stage.Kind.QUICK -> TargetLayouts.QUICK
            }

            /** Shows the targets of [run] until it has finished; false when the camera sent nothing for a while. */
            suspend fun <T> show(run: TargetRun<T>, onFrame: (GazeFrame) -> TargetEvent): Boolean =
                gazeTracker.analysedFrames().collectUntilFinished { frame ->
                    onFrame(frame).also {
                        targetIndex = run.targetIndex
                        progress = run.progress
                    }
                }

            suspend fun calibrate(): Stage {
                val run = TargetRun<GazeFeatures?>(layout.size)
                if (!show(run) { run.onFrame(it.timestampNanos, it.features, it.features != null) }) {
                    return Stage.Failed(R.string.calibration_failed_camera)
                }
                working = true
                val samples = run.results.filter { it.accepted }.flatMap { collected ->
                    collected.samples.filterNotNull().map { CalibrationSample(collected.targetIndex, layout[collected.targetIndex].on(g), it) }
                }
                val trimmed = SampleTrimming.trim(samples)
                val fit = withContext(Dispatchers.Default) { GazeModelFitter.fit(trimmed) }
                val opennessBaseline = SampleTrimming.opennessBaseline(trimmed.map { it.features })
                if (fit !is FitResult.Success || opennessBaseline == null) {
                    return Stage.Failed(failureMessage((fit as? FitResult.Failure)?.reason))
                }
                model = fit.model
                baseline = opennessBaseline
                return Stage.Targets(Stage.Kind.VALIDATION)
            }

            suspend fun validate(): Stage {
                val fitted = checkNotNull(model) { "Validation needs a model" }
                val pointer = GazePointer(fitted, baseline, g)
                val run = TargetRun<ValidationSample>(layout.size, TargetRun.Settings(repeatInvalidTargets = false))
                val complete = show(run) { frame ->
                    val step = pointer.onFrame(frame)
                    val sample = ValidationSample(frame.timestampNanos, step.raw, step.filtered, frame.features?.viewingDistanceCm ?: Double.NaN)
                    run.onFrame(frame.timestampNanos, sample, step.filtered != null)
                }
                if (!complete) return Stage.Failed(R.string.calibration_failed_camera)
                working = true
                val recordings = run.results.map { ValidationRecording(it.targetIndex, layout[it.targetIndex].on(g), it.samples) }
                val summary = withContext(Dispatchers.Default) { ValidationMetrics.summarise(recordings, g) }
                    ?: return Stage.Failed(R.string.calibration_failed_validation)
                return Stage.Report(CalibrationProfile(g, fitted, baseline, summary, System.currentTimeMillis(), appVersion), checkOnly = checking)
            }

            suspend fun correct(): Stage {
                val profile = checkNotNull(existing) { "Quick recalibration needs a profile" }
                val pointer = GazePointer(profile)
                val run = TargetRun<CorrectionSample?>(layout.size)
                val complete = show(run) { frame ->
                    val index = run.targetIndex
                    val sample = pointer.onFrame(frame).raw?.let { CorrectionSample(index, layout[index].on(g), it) }
                    run.onFrame(frame.timestampNanos, sample, sample != null)
                }
                if (!complete) return Stage.Failed(R.string.calibration_failed_camera)
                working = true
                val samples = run.results.filter { it.accepted }.flatMap { it.samples.filterNotNull() }
                return when (val result = withContext(Dispatchers.Default) { CorrectionFitter.fit(samples) }) {
                    is CorrectionResult.Success -> Stage.Report(
                        profile.copy(
                            model = profile.model.copy(correction = profile.model.correction.then(result.correction)),
                            createdAtEpochMillis = System.currentTimeMillis(),
                            appVersion = appVersion,
                            quickRecalibrated = true,
                        ),
                    )
                    is CorrectionResult.Failure -> Stage.Failed(failureMessage(result.reason))
                }
            }

            if (working) {
                Working(modifier)
            } else {
                TargetView(layout[targetIndex.coerceAtMost(layout.lastIndex)], g, progress, modifier)
            }
            // This effect ends as soon as its stage is no longer shown, and the calculation with it.
            // So the stage changes in one place only: here, after everything else has been done.
            LaunchedEffect(current) {
                val next = when (current.kind) {
                    Stage.Kind.CALIBRATION -> calibrate()
                    Stage.Kind.VALIDATION -> validate()
                    Stage.Kind.QUICK -> correct()
                }
                targetIndex = 0
                progress = 0f
                working = false
                stage = next
            }
        }
        is Stage.Report -> Report(
            profile = current.profile,
            checkOnly = current.checkOnly,
            onSave = {
                scope.launch {
                    repository.save(current.profile)
                    stage = Stage.Saved
                    onSaved()
                }
            },
            onRepeat = { checking = false; stage = Stage.Targets(Stage.Kind.CALIBRATION) },
            onBack = onBack,
        )
        is Stage.Failed -> Outcome(stringResource(current.message), onRetry = { stage = Stage.Intro }, onBack = onBack)
        Stage.Saved -> Outcome(stringResource(R.string.calibration_saved), onRetry = null, onBack = onBack)
    }
}

/** How long the targets wait for a camera frame before the run stops with a message. */
private const val STALL_MILLIS = 10_000L

/**
 * Frames analysed after collection starts. The flow's current value is dropped, because it may
 * come from before the targets were shown (for example from the intro's preview, whose camera
 * session stops when the targets appear). Status frames (camera starting or stopped) are skipped:
 * they carry no new analysis and repeat an earlier timestamp.
 */
private fun GazeTracker.analysedFrames(): Flow<GazeFrame> =
    frames.drop(1).filterNotNull().filter { it.state == TrackingState.TRACKING || it.state == TrackingState.FACE_LOST }

/**
 * Feeds frames to [onFrame] until it reports that the run has finished, then stops collecting.
 * Returns false if no frame arrives for [STALL_MILLIS]: the camera stopped or failed, and the
 * person must not be left in front of a target that never moves.
 */
private suspend fun <F : Any> Flow<F>.collectUntilFinished(onFrame: (F) -> TargetEvent): Boolean = coroutineScope {
    val queue = Channel<F>(Channel.UNLIMITED)
    val pump = launch { this@collectUntilFinished.collect { queue.send(it) } }
    try {
        var finished = false
        while (!finished) {
            val frame = withTimeoutOrNull(STALL_MILLIS) { queue.receive() } ?: return@coroutineScope false
            finished = onFrame(frame) == TargetEvent.RUN_FINISHED
        }
        true
    } finally {
        pump.cancel()
    }
}

private fun failureMessage(reason: FitFailure?): Int = when (reason) {
    FitFailure.TOO_FEW_TARGETS -> R.string.calibration_failed_targets
    FitFailure.NO_FEATURE_VARIATION -> R.string.calibration_failed_variation
    FitFailure.NUMERICAL, null -> R.string.calibration_failed_numerical
}

@Composable
private fun Intro(
    mode: CalibrationMode,
    ready: Boolean,
    faceTracker: FaceTracker,
    cameraView: CameraView,
    previewMirrored: Boolean,
    onBack: () -> Unit,
    onStart: () -> Unit,
) {
    val text = when (mode) {
        CalibrationMode.FULL -> R.string.calibration_intro
        CalibrationMode.QUICK -> R.string.calibration_intro_quick
        CalibrationMode.CHECK -> R.string.calibration_intro_check
    }
    val permission = rememberCameraPermission()
    val granted = permission.state == CameraPermissionState.GRANTED
    EyeAccessScreen(title = stringResource(R.string.calibration_title), onBack = onBack) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        if (granted) {
            Text(stringResource(R.string.calibration_position_hint), style = MaterialTheme.typography.bodyLarge)
        }
        DwellButton(onClick = onStart, gazeId = "calibration.start", enabled = ready && granted, modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.calibration_start))
        }
        if (granted) {
            PositioningPanel(faceTracker, cameraView, previewMirrored, testerTools = false)
        } else {
            PermissionRequest(permission)
        }
    }
}

/** A target that shrinks while it is shown; nothing else is on screen. */
@Composable
private fun TargetView(target: TargetPoint, screen: ScreenGeometry, progress: Float, modifier: Modifier) {
    val outer = with(LocalDensity.current) { 18.dp.toPx() }
    val inner = with(LocalDensity.current) { 4.dp.toPx() }
    val description = stringResource(R.string.calibration_target_description)
    Surface(modifier = modifier.fillMaxSize(), color = Color.Black) {
        Canvas(modifier = Modifier.fillMaxSize().semantics { contentDescription = description }) {
            val point = target.on(screen)
            val centre = Offset(point.x, point.y)
            drawCircle(Color.White, radius = inner + (outer - inner) * (1f - progress), center = centre)
            drawCircle(Color.Red, radius = inner, center = centre)
        }
    }
}

/** Between the targets and their result: on black like the targets, so that the screen does not flash. */
@Composable
private fun Working(modifier: Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
        Box(contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.calibration_working), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun Report(profile: CalibrationProfile, checkOnly: Boolean, onSave: () -> Unit, onRepeat: () -> Unit, onBack: () -> Unit) {
    val s: ValidationSummary = profile.validation
    EyeAccessScreen(title = stringResource(R.string.calibration_report_title), onBack = onBack) {
        if (checkOnly) {
            Text(stringResource(R.string.calibration_report_check), style = MaterialTheme.typography.bodyLarge)
        } else if (profile.quickRecalibrated) {
            Text(stringResource(R.string.calibration_report_quick), style = MaterialTheme.typography.bodyLarge)
        }
        // A quick recalibration did not measure again, so it cannot say this.
        val poor = !profile.quickRecalibrated && ValidationMetrics.hardlyFollowsTheEyes(s, profile.screen)
        if (poor) {
            NoticeCard(title = stringResource(R.string.calibration_report_poor_title), body = stringResource(R.string.calibration_report_poor_body))
        }
        ReportLine(R.string.calibration_report_accuracy, "%.1f cm".format(Locale.ROOT, s.medianOffsetCm) + (s.medianOffsetDegrees?.let { " (%.1f°)".format(Locale.ROOT, it) } ?: ""))
        ReportLine(R.string.calibration_report_precision, "%.2f cm".format(Locale.ROOT, s.precisionRmsCm))
        ReportLine(R.string.calibration_report_loss, "%.0f %%".format(Locale.ROOT, s.dataLoss * 100))
        ReportLine(R.string.calibration_report_targets, "${s.validTargetCount} / ${s.targetCount}")
        ReportLine(R.string.calibration_report_pitch, "%.1f cm".format(Locale.ROOT, s.recommendedPitchCm))
        s.viewingDistanceCm?.let { ReportLine(R.string.calibration_report_distance, "%.0f cm".format(Locale.ROOT, it)) }
        Text(stringResource(R.string.calibration_report_note), style = MaterialTheme.typography.bodyMedium)
        // The better choice comes first.
        val save = Triple(R.string.calibration_save, "calibration.save", onSave)
        val repeat = Triple(R.string.calibration_repeat, "calibration.repeat", onRepeat)
        val choices = when {
            checkOnly -> listOf(repeat)
            poor -> listOf(repeat, save)
            else -> listOf(save, repeat)
        }
        choices.forEachIndexed { index, (label, gazeId, onClick) ->
            val style = if (index == 0 && !checkOnly) DwellButtonStyle.Primary else DwellButtonStyle.Secondary
            DwellButton(onClick = onClick, gazeId = gazeId, style = style, modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(label))
            }
        }
    }
}

/** One result. The value stays together: no line ends between a number and its unit. */
@Composable
private fun ReportLine(label: Int, value: String) {
    Text("${stringResource(label)}: ${value.replace(' ', '\u00A0')}", style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Outcome(text: String, onRetry: (() -> Unit)?, onBack: () -> Unit) {
    EyeAccessScreen(title = stringResource(R.string.calibration_title), onBack = onBack) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        if (onRetry != null) {
            DwellButton(onClick = onRetry, gazeId = "calibration.retry", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.calibration_retry))
            }
        }
    }
}
