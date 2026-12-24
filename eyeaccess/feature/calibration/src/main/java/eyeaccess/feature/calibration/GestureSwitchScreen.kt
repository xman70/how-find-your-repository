package eyeaccess.feature.calibration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.core.engine.interaction.FacialGestureSwitch
import eyeaccess.core.engine.interaction.GestureScores
import eyeaccess.core.engine.interaction.GestureSwitchConfig
import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GestureSensitivity
import eyeaccess.core.model.TrackingState
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.DwellOption
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.roundToInt

/**
 * The facial-gesture switch (ADR-040): experimental and off by default. It selects the highlighted
 * row or item in scanning mode, and nowhere else. The person, or a helper, chooses a gesture and a
 * sensitivity and checks it here: the screen shows the gesture's live strength, the level at which
 * it selects, and how often it was detected while the screen was open. Blinking is never offered:
 * a natural blink is shorter than the long eye close (ADR-007).
 *
 * The camera runs while this screen is shown (the caller asks for it). The scores are used in
 * memory and never stored.
 */
@Composable
fun GestureSwitchScreen(
    frames: StateFlow<GazeFrame?>,
    gesture: FacialGesture,
    sensitivity: GestureSensitivity,
    scanningOn: Boolean,
    onGestureChange: (FacialGesture) -> Unit,
    onSensitivityChange: (GestureSensitivity) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permission = rememberCameraPermission()
    val granted = permission.state == CameraPermissionState.GRANTED
    val config = GestureSwitchConfig.of(gesture, sensitivity)
    var detections by remember(gesture, sensitivity) { mutableIntStateOf(0) }
    LaunchedEffect(gesture, sensitivity) {
        if (gesture == FacialGesture.OFF) return@LaunchedEffect
        val switch = FacialGestureSwitch(gesture, config)
        frames.filterNotNull().collect { frame ->
            val tracked = frame.state == TrackingState.TRACKING
            if (switch.onFrame(frame.timestampNanos, if (tracked) frame.blendshapes else null).fired) detections += 1
        }
    }
    val frame by frames.collectAsStateWithLifecycle()
    val current = frame
    val score = if (gesture == FacialGesture.OFF || current == null || current.state != TrackingState.TRACKING) {
        null
    } else {
        GestureScores.score(gesture, current.blendshapes)
    }

    EyeAccessScreen(title = stringResource(R.string.gesture_title), modifier = modifier, onBack = onBack) {
        Text(stringResource(R.string.gesture_explanation), style = MaterialTheme.typography.bodyLarge)
        if (!scanningOn) {
            NoticeCard(title = stringResource(R.string.gesture_scanning_off_title), body = stringResource(R.string.gesture_scanning_off_body))
        }
        Heading(stringResource(R.string.gesture_choice_title))
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FacialGesture.entries.forEach { option ->
                DwellOption(
                    selected = gesture == option,
                    onSelect = { onGestureChange(option) },
                    label = stringResource(option.labelRes()),
                    gazeId = "gesture.${option.name}",
                )
            }
        }
        if (gesture != FacialGesture.OFF) {
            Heading(stringResource(R.string.gesture_sensitivity_title))
            Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GestureSensitivity.entries.forEach { option ->
                    DwellOption(
                        selected = sensitivity == option,
                        onSelect = { onSensitivityChange(option) },
                        label = stringResource(option.labelRes()),
                        gazeId = "gesture.sensitivity.${option.name}",
                    )
                }
            }
            Heading(stringResource(R.string.gesture_test_title))
            Text(stringResource(R.string.gesture_test_help), style = MaterialTheme.typography.bodyMedium)
            if (!granted) {
                PermissionRequest(permission)
            } else {
                val threshold = (config.onThreshold * 100).roundToInt()
                Text(
                    text = if (score == null) {
                        stringResource(R.string.gesture_no_face)
                    } else {
                        stringResource(R.string.gesture_strength, (score * 100).roundToInt(), threshold)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                LinearProgressIndicator(
                    progress = { score ?: 0f },
                    modifier = Modifier.fillMaxWidth().height(16.dp),
                )
                Text(
                    text = stringResource(R.string.gesture_detections, detections),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        DwellButton(onClick = onBack, gazeId = "gesture.done", style = DwellButtonStyle.Secondary, modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.gesture_close))
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

private fun FacialGesture.labelRes(): Int = when (this) {
    FacialGesture.OFF -> R.string.gesture_off
    FacialGesture.OPEN_MOUTH -> R.string.gesture_open_mouth
    FacialGesture.RAISE_EYEBROWS -> R.string.gesture_raise_eyebrows
    FacialGesture.SMILE -> R.string.gesture_smile
    FacialGesture.LONG_EYE_CLOSE -> R.string.gesture_long_eye_close
}

private fun GestureSensitivity.labelRes(): Int = when (this) {
    GestureSensitivity.LOW -> R.string.gesture_sensitivity_low
    GestureSensitivity.MEDIUM -> R.string.gesture_sensitivity_medium
    GestureSensitivity.HIGH -> R.string.gesture_sensitivity_high
}
