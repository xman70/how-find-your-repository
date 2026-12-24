package eyeaccess.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.RestReminderOptions
import eyeaccess.core.model.ScanStepLimits
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.DwellOption
import eyeaccess.core.ui.components.DwellToggle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * Control methods (Phase 6): what moves the pointer (eye gaze, or head control, ADR-037), how a
 * control is selected (dwell, or scanning with its step time, ADR-036), the facial-gesture switch
 * (ADR-040), drift correction (ADR-038), rest reminders (ADR-039) and Quick answers (ADR-040).
 * Each new method stays off until it is chosen here. Stateless: [settings] comes from the
 * repository and every change goes through [onUpdate].
 *
 * The pointer never switches to a method that cannot work yet. Choosing head control before its
 * centre is set opens the head-control setup instead, and choosing eye gaze without a
 * calibration for this screen orientation keeps head control and offers calibration.
 *
 * While eye control is off there is no pointer at all, so most choices here would do nothing: the
 * screen says so first, and offers to turn eye control on (ADR-022).
 */
@Composable
fun ControlSettingsScreen(
    settings: AppSettings,
    hasEyeCalibration: Boolean,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenHeadControl: () -> Unit,
    onOpenGestureSwitch: () -> Unit,
    onOpenCalibration: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EyeAccessScreen(
        title = stringResource(R.string.controls_title),
        modifier = modifier,
        onBack = onBack,
    ) {
        if (!settings.eyeControlEnabled) {
            NoticeCard(
                title = stringResource(R.string.controls_eye_control_off_title),
                body = stringResource(R.string.controls_eye_control_off_body),
            ) {
                DwellButton(
                    onClick = { onUpdate { it.copy(eyeControlEnabled = true) } },
                    gazeId = "controls.eyeControl.on",
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ButtonLabel(stringResource(R.string.controls_eye_control_turn_on))
                }
            }
        }
        PointerSection(
            mode = settings.pointerMode,
            headCentreSet = settings.headCentre != null,
            hasEyeCalibration = hasEyeCalibration,
            onChange = { mode -> onUpdate { it.copy(pointerMode = mode) } },
            onOpenHeadControl = onOpenHeadControl,
            onOpenCalibration = onOpenCalibration,
        )
        SelectionSection(
            mode = settings.selectionMode,
            stepMillis = settings.scanStepMillis,
            gesture = settings.gestureSwitch,
            onChange = { mode -> onUpdate { it.copy(selectionMode = mode) } },
            onStepChange = { millis -> onUpdate { it.copy(scanStepMillis = millis) } },
            onOpenGestureSwitch = onOpenGestureSwitch,
        )

        SectionHeading(stringResource(R.string.controls_drift_title))
        Text(
            text = stringResource(R.string.controls_drift_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        DwellToggle(
            checked = settings.driftCorrectionEnabled,
            onCheckedChange = { value -> onUpdate { it.copy(driftCorrectionEnabled = value) } },
            label = stringResource(R.string.controls_drift),
            gazeId = "controls.drift",
        )

        RestSection(
            minutes = settings.restReminderMinutes,
            onChange = { value -> onUpdate { it.copy(restReminderMinutes = value) } },
        )

        SectionHeading(stringResource(R.string.controls_quick_title))
        Text(
            text = stringResource(R.string.controls_quick_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        DwellToggle(
            checked = settings.pursuitPanelEnabled,
            onCheckedChange = { value -> onUpdate { it.copy(pursuitPanelEnabled = value) } },
            label = stringResource(R.string.controls_quick),
            gazeId = "controls.quickAnswers",
        )
    }
}

@Composable
private fun PointerSection(
    mode: PointerMode,
    headCentreSet: Boolean,
    hasEyeCalibration: Boolean,
    onChange: (PointerMode) -> Unit,
    onOpenHeadControl: () -> Unit,
    onOpenCalibration: () -> Unit,
) {
    var needsCalibration by rememberSaveable { mutableStateOf(false) }
    SectionHeading(stringResource(R.string.controls_pointer_title))
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DwellOption(
            selected = mode == PointerMode.EYES,
            onSelect = {
                when {
                    mode == PointerMode.EYES -> Unit
                    hasEyeCalibration -> {
                        needsCalibration = false
                        onChange(PointerMode.EYES)
                    }
                    else -> needsCalibration = true
                }
            },
            label = stringResource(R.string.controls_pointer_eyes),
            gazeId = "controls.pointer.EYES",
        )
        DwellOption(
            selected = mode == PointerMode.HEAD,
            onSelect = {
                needsCalibration = false
                when {
                    mode == PointerMode.HEAD -> Unit
                    headCentreSet -> onChange(PointerMode.HEAD)
                    else -> onOpenHeadControl()
                }
            },
            label = stringResource(R.string.controls_pointer_head),
            gazeId = "controls.pointer.HEAD",
        )
    }
    Text(
        text = stringResource(if (mode == PointerMode.HEAD) R.string.controls_pointer_head_help else R.string.controls_pointer_eyes_help),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    if (needsCalibration && mode == PointerMode.HEAD) {
        NoticeCard(
            title = stringResource(R.string.controls_needs_calibration_title),
            body = stringResource(R.string.controls_needs_calibration_body),
        ) {
            DwellButton(onClick = onOpenCalibration, gazeId = "controls.calibrate", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.controls_calibrate))
            }
        }
    }
    DwellButton(
        onClick = onOpenHeadControl,
        gazeId = "controls.headSetup",
        modifier = Modifier.fillMaxWidth(),
        style = DwellButtonStyle.Secondary,
    ) {
        ButtonLabel(stringResource(R.string.controls_head_setup))
    }
}

@Composable
private fun SelectionSection(
    mode: SelectionMode,
    stepMillis: Int,
    gesture: FacialGesture,
    onChange: (SelectionMode) -> Unit,
    onStepChange: (Int) -> Unit,
    onOpenGestureSwitch: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    SectionHeading(stringResource(R.string.controls_selection_title))
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DwellOption(
            selected = mode == SelectionMode.DWELL,
            onSelect = { onChange(SelectionMode.DWELL) },
            label = stringResource(R.string.controls_selection_dwell),
            gazeId = "controls.selection.DWELL",
        )
        DwellOption(
            selected = mode == SelectionMode.SCANNING,
            onSelect = { onChange(SelectionMode.SCANNING) },
            label = stringResource(R.string.controls_selection_scanning),
            gazeId = "controls.selection.SCANNING",
        )
    }
    Text(
        text = stringResource(R.string.controls_scanning_help),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = stringResource(R.string.controls_scan_step_value, formatStepSeconds(stepMillis, locale)),
        // Announce the new value after Shorter or Longer is pressed.
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DwellButton(
            onClick = { onStepChange(ScanStepLimits.shorter(stepMillis)) },
            gazeId = "controls.scan.shorter",
            modifier = Modifier.weight(1f),
            enabled = stepMillis > ScanStepLimits.MIN_MILLIS,
        ) {
            ButtonLabel(stringResource(R.string.controls_scan_shorter))
        }
        DwellButton(
            onClick = { onStepChange(ScanStepLimits.longer(stepMillis)) },
            gazeId = "controls.scan.longer",
            modifier = Modifier.weight(1f),
            enabled = stepMillis < ScanStepLimits.MAX_MILLIS,
        ) {
            ButtonLabel(stringResource(R.string.controls_scan_longer))
        }
    }
    Text(
        text = stringResource(
            R.string.controls_scan_step_help,
            formatStepSeconds(ScanStepLimits.MIN_MILLIS, locale),
            formatStepSeconds(ScanStepLimits.MAX_MILLIS, locale),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    DwellButton(
        onClick = onOpenGestureSwitch,
        gazeId = "controls.gesture",
        modifier = Modifier.fillMaxWidth(),
        style = DwellButtonStyle.Secondary,
    ) {
        ButtonLabel(
            stringResource(
                if (gesture == FacialGesture.OFF) R.string.controls_gesture_off else R.string.controls_gesture_on,
            ),
        )
    }
}

@Composable
private fun RestSection(minutes: Int, onChange: (Int) -> Unit) {
    SectionHeading(stringResource(R.string.controls_rest_title))
    Text(
        text = stringResource(R.string.controls_rest_help),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RestReminderOptions.MINUTES.forEach { option ->
            DwellOption(
                selected = minutes == option,
                onSelect = { onChange(option) },
                label = if (option == RestReminderOptions.OFF) {
                    stringResource(R.string.controls_rest_off)
                } else {
                    pluralStringResource(R.plurals.controls_rest_minutes, option, option)
                },
                gazeId = "controls.rest.$option",
            )
        }
    }
}
