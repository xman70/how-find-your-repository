package eyeaccess.feature.calibration

import android.content.res.Configuration
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.core.engine.tracking.FaceMeshTopology
import eyeaccess.core.engine.tracking.PositioningAssessor
import eyeaccess.core.engine.tracking.PositioningReport
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.FaceTracker
import eyeaccess.core.model.ProcessingDelegate
import eyeaccess.core.model.TrackedFrame
import eyeaccess.core.model.TrackingDiagnostics
import eyeaccess.core.model.TrackingProblem
import eyeaccess.core.model.TrackingState
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.DwellToggle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * A camera view that shows the live preview and runs the tracker while it is composed. :app
 * supplies it from :core:tracking, so this module needs no camera library (rule R-1). The
 * [overlay] is drawn in a box with the analysed image's aspect ratio, on top of the preview.
 */
typealias CameraView = @Composable (modifier: Modifier, overlay: @Composable BoxScope.() -> Unit) -> Unit

/**
 * Camera setup (Phase 2): the camera permission, the positioning guide and the tester
 * measurements. The calibration intro shows the same positioning guide ([PositioningPanel]).
 *
 * @param previewMirrored whether [cameraView] shows a mirrored preview; overlays flip x if so.
 */
@Composable
fun CameraSetupScreen(
    tracker: FaceTracker,
    cameraView: CameraView,
    previewMirrored: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permission = rememberCameraPermission()
    EyeAccessScreen(title = stringResource(R.string.camera_setup_title), modifier = modifier, onBack = onBack) {
        BodyText(stringResource(R.string.camera_setup_intro))
        if (permission.state == CameraPermissionState.GRANTED) {
            PositioningPanel(tracker, cameraView, previewMirrored)
        } else {
            PermissionRequest(permission)
        }
    }
}

@Composable
internal fun PermissionRequest(permission: CameraPermissionController) {
    when (permission.state) {
        CameraPermissionState.NOT_ASKED -> NoticeCard(
            title = stringResource(R.string.permission_title),
            body = stringResource(R.string.permission_why),
        ) {
            DwellButton(onClick = permission::request, gazeId = "camera.permission.allow", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.permission_allow))
            }
        }

        CameraPermissionState.DENIED -> NoticeCard(
            title = stringResource(R.string.permission_denied_title),
            body = stringResource(R.string.permission_denied_body) + "\n\n" + stringResource(R.string.permission_why),
        ) {
            DwellButton(onClick = permission::request, gazeId = "camera.permission.askAgain", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.permission_ask_again))
            }
        }

        CameraPermissionState.BLOCKED -> NoticeCard(
            title = stringResource(R.string.permission_blocked_title),
            body = stringResource(R.string.permission_blocked_body),
        ) {
            DwellButton(onClick = permission::openAppSettings, gazeId = "camera.permission.settings", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.permission_open_settings))
            }
            DwellButton(
                onClick = permission::request,
                gazeId = "camera.permission.retry",
                modifier = Modifier.fillMaxWidth(),
                style = DwellButtonStyle.Secondary,
            ) {
                ButtonLabel(stringResource(R.string.permission_ask_again))
            }
        }

        CameraPermissionState.GRANTED -> Unit
    }
    NoticeCard(
        title = stringResource(R.string.permission_caregiver_title),
        body = stringResource(R.string.permission_caregiver_body),
    )
}

/**
 * The live preview with the face box, the tracking status and the positioning advice
 * (ARCHITECTURE §8 step 1). [testerTools] adds the tester measurements (Camera setup only).
 */
@Composable
internal fun ColumnScope.PositioningPanel(tracker: FaceTracker, cameraView: CameraView, mirrored: Boolean, testerTools: Boolean = true) {
    KeepScreenOn()
    val status by tracker.status.collectAsStateWithLifecycle()
    val frame by tracker.frames.collectAsStateWithLifecycle()
    val diagnostics by tracker.diagnostics.collectAsStateWithLifecycle()
    val preferred by tracker.preferredDelegate.collectAsStateWithLifecycle()
    var showTester by rememberSaveable { mutableStateOf(false) }

    val current = frame
    val report = remember(current, mirrored) { current?.let { PositioningAssessor.assess(it, mirroredPreview = mirrored) } }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val aspect = current?.let { it.imageWidth.toFloat() / it.imageHeight } ?: if (landscape) 4f / 3f else 3f / 4f
    val previewDescription = stringResource(R.string.camera_setup_preview_description)

    cameraView(
        Modifier
            .align(Alignment.CenterHorizontally)
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .aspectRatio(aspect)
            .semantics { contentDescription = previewDescription },
    ) {
        FaceOverlay(frame = current, report = report, mirrored = mirrored, showLandmarks = showTester)
    }

    Text(
        text = stringResource(statusText(status, ready = report?.ready == true)),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
    if (status.state == TrackingState.ERROR) {
        val (title, body) = problemText(status.problem ?: TrackingProblem.CAMERA_FAILED)
        NoticeCard(title = stringResource(title), body = stringResource(body))
    } else if (report != null && status.state != TrackingState.STARTING) {
        Advice(report)
    }
    BodyText(stringResource(R.string.camera_setup_privacy))

    if (testerTools) {
        DwellToggle(
            checked = showTester,
            onCheckedChange = { showTester = it },
            label = stringResource(R.string.tester_toggle),
            gazeId = "camera.tester",
        )
        if (showTester) {
            TesterPanel(
                diagnostics = diagnostics,
                frame = current,
                preferred = preferred,
                onReset = tracker::resetDiagnostics,
                onUseDelegate = tracker::setPreferredDelegate,
            )
        }
    }
}

@Composable
private fun Advice(report: PositioningReport) {
    Text(
        text = stringResource(R.string.advice_title),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    adviceFor(report, lightToggleHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S).forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The word, not only the colour, says whether the check passes.
            Text(
                text = stringResource(if (line.ok) R.string.advice_ok_marker else R.string.advice_fix_marker),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = if (line.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            BodyText(stringResource(line.text))
        }
    }
}

/** Colours of the landmark check; the legend text names them (blue and orange). */
private val LeftLandmarkColour = Color(0xFF2979FF)
private val RightLandmarkColour = Color(0xFFFF9100)

/** The face box and, for testers, the eye landmarks, drawn over the mirrored preview. */
@Composable
private fun BoxScope.FaceOverlay(frame: TrackedFrame?, report: PositioningReport?, mirrored: Boolean, showLandmarks: Boolean) {
    val boxColour = if (report?.ready == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Canvas(modifier = Modifier.matchParentSize()) {
        val face = frame?.face ?: return@Canvas
        val box = report?.faceBox ?: return@Canvas
        val left = screenX(if (mirrored) box.right else box.left, mirrored)
        drawRect(
            color = boxColour,
            topLeft = Offset(left, box.top * size.height),
            size = Size(box.width * size.width, box.height * size.height),
            style = Stroke(width = 3.dp.toPx()),
        )
        if (showLandmarks) {
            drawLandmarks(face, FaceMeshTopology.LEFT_IRIS_RING + FaceMeshTopology.LEFT_IRIS_CENTRE, LeftLandmarkColour, mirrored)
            drawLandmarks(face, listOf(FaceMeshTopology.LEFT_EYE_OUTER_CORNER, FaceMeshTopology.LEFT_EYE_INNER_CORNER), LeftLandmarkColour, mirrored)
            drawLandmarks(face, FaceMeshTopology.RIGHT_IRIS_RING + FaceMeshTopology.RIGHT_IRIS_CENTRE, RightLandmarkColour, mirrored)
            drawLandmarks(face, listOf(FaceMeshTopology.RIGHT_EYE_OUTER_CORNER, FaceMeshTopology.RIGHT_EYE_INNER_CORNER), RightLandmarkColour, mirrored)
        }
    }
}

private fun DrawScope.screenX(x: Float, mirrored: Boolean): Float = (if (mirrored) 1f - x else x) * size.width

private fun DrawScope.drawLandmarks(face: FaceObservation, indices: List<Int>, colour: Color, mirrored: Boolean) {
    val radius = 2.5.dp.toPx()
    indices.forEach { index ->
        drawCircle(colour, radius, Offset(screenX(face.x(index), mirrored), face.y(index) * size.height))
    }
}

@Composable
private fun TesterPanel(
    diagnostics: TrackingDiagnostics?,
    frame: TrackedFrame?,
    preferred: ProcessingDelegate,
    onReset: () -> Unit,
    onUseDelegate: (ProcessingDelegate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { TesterFormat(locale) }
    val missing = stringResource(R.string.tester_not_available)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.tester_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        BodyText(stringResource(R.string.tester_intro))
        if (diagnostics?.delegate == null) BodyText(stringResource(R.string.tester_waiting))
        diagnostics?.let { measured ->
            val statistics = measured.statistics
            BodyText(stringResource(R.string.tester_session, format.duration(statistics.sessionNanos)))
            BodyText(stringResource(R.string.tester_processor, stringResource(processorName(measured.delegate))))
            val modelFailure = measured.modelFailure
            if (modelFailure != null) {
                BodyText(stringResource(R.string.tester_model_failure, modelFailure))
            } else {
                measured.gpuFallbackReason?.let { BodyText(stringResource(R.string.tester_gpu_fallback, it)) }
            }
            // Local copies: properties of a class from another module cannot be smart-cast.
            val analysisWidth = measured.analysisWidth
            val analysisHeight = measured.analysisHeight
            if (analysisWidth != null && analysisHeight != null) {
                BodyText(stringResource(R.string.tester_analysis_size, analysisWidth, analysisHeight))
            }
            BodyText(
                stringResource(
                    R.string.tester_frame_rates,
                    format.decimal(statistics.cameraFpsMedian, missing),
                    format.decimal(statistics.processedFpsMedian, missing),
                ),
            )
            BodyText(
                stringResource(
                    R.string.tester_latency,
                    format.decimal(statistics.latencyMedianMillis, missing),
                    format.decimal(statistics.latencyP95Millis, missing),
                    format.decimal(statistics.latencyMaxMillis, missing),
                ),
            )
            BodyText(
                stringResource(
                    R.string.tester_frames,
                    statistics.cameraFrames,
                    statistics.skippedFrames,
                    statistics.submittedFrames,
                    statistics.processedFrames,
                    statistics.droppedFrames,
                ),
            )
            BodyText(
                stringResource(
                    R.string.tester_rates,
                    format.percent(statistics.dropRate, missing),
                    format.percent(statistics.presenceRate, missing),
                ),
            )
            val thermal = measured.thermal
            if (thermal == null) {
                BodyText(stringResource(R.string.tester_thermal_unavailable))
            } else {
                val limit = if (measured.frameIntervalLimitMillis > 0L) {
                    stringResource(R.string.tester_limit_millis, measured.frameIntervalLimitMillis.toInt())
                } else {
                    stringResource(R.string.tester_limit_none)
                }
                BodyText(stringResource(R.string.tester_thermal, thermal.name, measured.maxThermal?.name ?: missing, limit))
            }
            BodyText(
                stringResource(
                    R.string.tester_battery,
                    format.batteryPercent(measured.batteryAtStartPercent, missing),
                    format.batteryPercent(measured.batteryNowPercent, missing),
                ),
            )
        }
        val face = frame?.face
        if (frame != null && face != null) {
            val consistent = LandmarkChecks.leftIsPersonsLeft(face)
            BodyText(
                stringResource(
                    R.string.tester_left_right_check,
                    stringResource(if (consistent) R.string.tester_left_right_consistent else R.string.tester_left_right_inconsistent),
                ),
            )
            val leftOffset = LandmarkChecks.irisCentreOffsetPixels(
                face, FaceMeshTopology.LEFT_IRIS_RING, FaceMeshTopology.LEFT_IRIS_CENTRE, frame.imageWidth, frame.imageHeight,
            )
            val rightOffset = LandmarkChecks.irisCentreOffsetPixels(
                face, FaceMeshTopology.RIGHT_IRIS_RING, FaceMeshTopology.RIGHT_IRIS_CENTRE, frame.imageWidth, frame.imageHeight,
            )
            BodyText(
                stringResource(
                    R.string.tester_iris_centre_check,
                    format.decimal(leftOffset.toDouble(), missing),
                    format.decimal(rightOffset.toDouble(), missing),
                ),
            )
        }
        BodyText(stringResource(R.string.tester_landmark_legend))
        DwellButton(onClick = onReset, gazeId = "camera.tester.reset", modifier = Modifier.fillMaxWidth(), style = DwellButtonStyle.Secondary) {
            ButtonLabel(stringResource(R.string.tester_reset))
        }
        val other = if (preferred == ProcessingDelegate.GPU) ProcessingDelegate.CPU else ProcessingDelegate.GPU
        DwellButton(
            onClick = { onUseDelegate(other) },
            gazeId = "camera.tester.delegate",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) {
            ButtonLabel(stringResource(if (other == ProcessingDelegate.CPU) R.string.tester_use_cpu else R.string.tester_use_gpu))
        }
    }
}

@StringRes
private fun processorName(delegate: ProcessingDelegate?): Int = when (delegate) {
    ProcessingDelegate.GPU -> R.string.tester_processor_gpu
    ProcessingDelegate.CPU -> R.string.tester_processor_cpu
    null -> R.string.tester_processor_none
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
}

/** Keeps the display on while the camera screen is shown; the previous setting returns on leaving. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
}
