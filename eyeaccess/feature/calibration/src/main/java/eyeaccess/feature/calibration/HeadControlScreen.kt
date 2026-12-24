package eyeaccess.feature.calibration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.core.engine.gaze.HeadCentreCapture
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.HeadRangeOptions
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.DwellOption
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.takeWhile
import kotlin.math.roundToInt

/** Where the capture of the neutral head pose stands. */
private sealed interface CaptureStep {
    data object Idle : CaptureStep

    data class Capturing(val fraction: Float) : CaptureStep

    data object Moved : CaptureStep

    data object Done : CaptureStep
}

/** How long head control stays on after its first setup without the person keeping it. */
private const val KEEP_SECONDS = 20

/** In scanning mode the keep window lasts at least this many scanning steps. */
private const val KEEP_SCAN_STEPS = 12

/**
 * How long a first head-control setup waits for "Keep head control": 20 seconds, or, in scanning
 * mode, long enough for about 12 scanning steps, because the button must then be reached by
 * scanning. [scanStepMillis] is null when scanning is off.
 */
fun headControlKeepSeconds(scanStepMillis: Int?): Int =
    if (scanStepMillis == null) KEEP_SECONDS else maxOf(KEEP_SECONDS, (scanStepMillis * KEEP_SCAN_STEPS + 999) / 1_000)

/**
 * Head control setup (ADR-037). Head control moves the pointer by turning the head. It is not eye
 * tracking, and the screen says so.
 *
 * The person sits as they will sit while using EyeAccess, faces the middle of the screen and
 * keeps still for two seconds; the median head pose of those seconds becomes the centre. The
 * range sets how far the head must turn to reach an edge of the screen.
 *
 * When this setup turns head control on for the first time, the person must select "Keep head
 * control" within [keepSeconds] (see [headControlKeepSeconds]), which shows that they can use it;
 * otherwise, or if they leave the screen first, the pointer goes back to eye gaze, as a
 * display-settings change does.
 *
 * The camera runs while this screen is shown (the caller asks for it). Only the two angles of the
 * centre are kept, with the settings; never an image.
 *
 * @param onCentreCaptured stores the centre and turns head control on.
 * @param onRevert turns head control off again, back to eye gaze.
 */
@Composable
fun HeadControlScreen(
    frames: StateFlow<GazeFrame?>,
    hasCentre: Boolean,
    headControlOn: Boolean,
    rangeDegrees: Int,
    onCentreCaptured: (HeadCentre) -> Unit,
    onRevert: () -> Unit,
    onRangeChange: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    keepSeconds: Int = KEEP_SECONDS,
) {
    val permission = rememberCameraPermission()
    val granted = permission.state == CameraPermissionState.GRANTED
    // Whether head control was already in use when the screen opened: then no confirmation is needed.
    val wasOn = remember { headControlOn }
    var step by remember { mutableStateOf<CaptureStep>(CaptureStep.Idle) }
    var kept by remember { mutableStateOf(wasOn) }
    var reverted by remember { mutableStateOf(false) }
    val capturing = step is CaptureStep.Capturing
    val revert by rememberUpdatedState(onRevert)

    LaunchedEffect(capturing) {
        if (!capturing) return@LaunchedEffect
        val capture = HeadCentreCapture()
        var finished = false
        frames.filterNotNull().takeWhile { !finished }.collect { frame ->
            when (val progress = capture.onFrame(frame)) {
                is HeadCentreCapture.Progress.Collecting -> step = CaptureStep.Capturing(progress.fraction)
                HeadCentreCapture.Progress.KeepStill -> {
                    finished = true
                    step = CaptureStep.Moved
                }
                is HeadCentreCapture.Progress.Done -> {
                    finished = true
                    onCentreCaptured(progress.centre)
                    reverted = false
                    step = CaptureStep.Done
                }
            }
        }
    }
    val confirming = step == CaptureStep.Done && !kept
    LaunchedEffect(confirming) {
        if (!confirming) return@LaunchedEffect
        delay(keepSeconds * 1_000L)
        revert()
        reverted = true
        step = CaptureStep.Idle
    }

    // Leaving before keeping it also goes back to eye gaze.
    DisposableEffect(Unit) {
        onDispose {
            if (step == CaptureStep.Done && !kept) revert()
        }
    }

    val frame by frames.collectAsStateWithLifecycle()
    val faceVisible = frame?.features != null

    EyeAccessScreen(title = stringResource(R.string.head_title), modifier = modifier, onBack = onBack) {
        NoticeCard(
            title = stringResource(R.string.head_not_eye_tracking_title),
            body = stringResource(R.string.head_not_eye_tracking_body),
        )
        if (!granted) {
            PermissionRequest(permission)
        } else {
            Text(stringResource(R.string.head_instructions), style = MaterialTheme.typography.bodyLarge)
            if (confirming) {
                NoticeCard(
                    title = stringResource(R.string.head_keep_title),
                    body = pluralStringResource(R.plurals.head_keep_body, keepSeconds, keepSeconds),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    DwellButton(onClick = { kept = true }, gazeId = "head.keep", modifier = Modifier.fillMaxWidth()) {
                        ButtonLabel(stringResource(R.string.head_keep))
                    }
                }
            }
            val status = when (val current = step) {
                CaptureStep.Idle -> when {
                    reverted -> stringResource(R.string.head_status_reverted)
                    hasCentre -> stringResource(R.string.head_status_set)
                    else -> stringResource(R.string.head_status_none)
                }
                is CaptureStep.Capturing -> stringResource(R.string.head_status_capturing, (current.fraction * 100).roundToInt())
                CaptureStep.Moved -> stringResource(R.string.head_status_moved)
                CaptureStep.Done -> stringResource(R.string.head_status_done)
            }
            Text(
                text = status,
                // The percentage changes with every frame; only the outcome is announced.
                modifier = if (capturing) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!faceVisible) {
                Text(
                    text = stringResource(R.string.head_face_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            DwellButton(
                onClick = { step = CaptureStep.Capturing(0f) },
                gazeId = "head.capture",
                enabled = !capturing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ButtonLabel(stringResource(if (hasCentre) R.string.head_capture_again else R.string.head_capture))
            }
        }
        Text(
            text = stringResource(R.string.head_range_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(stringResource(R.string.head_range_help), style = MaterialTheme.typography.bodyMedium)
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HeadRangeOptions.DEGREES.forEach { degrees ->
                DwellOption(
                    selected = rangeDegrees == degrees,
                    onSelect = { onRangeChange(degrees) },
                    label = pluralStringResource(R.plurals.head_range_degrees, degrees, degrees),
                    gazeId = "head.range.$degrees",
                )
            }
        }
        DwellButton(onClick = onBack, gazeId = "head.done", style = DwellButtonStyle.Secondary, modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.head_close))
        }
    }
}
