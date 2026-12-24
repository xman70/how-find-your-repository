package eyeaccess.app.screens

import eyeaccess.feature.calibration.CalibrationMode
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eyeaccess.app.R
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard
import eyeaccess.core.ui.components.TrackingUnavailableNotice

/**
 * Start screen. It states that eye control is experimental (and, while head control is on, that
 * the pointer follows the head, not the eyes, ADR-037) and leads to Camera setup, calibration
 * (and, once a calibration exists, quick calibration, the accuracy check and the selection test),
 * keyboard practice and the typing test (Phase 4), the browser (Phase 5), Quick answers once they
 * are turned on (Phase 6, ADR-040), Settings, Privacy and About.
 */
@Composable
fun HomeScreen(
    settingsWereReset: Boolean,
    onAcknowledgeReset: () -> Unit,
    onOpenCameraSetup: () -> Unit,
    onOpenCalibration: (CalibrationMode) -> Unit,
    hasCalibration: Boolean,
    onOpenSelectionTest: () -> Unit,
    onOpenKeyboardPractice: () -> Unit,
    onOpenTypingTest: () -> Unit,
    onOpenBrowser: () -> Unit,
    headControl: Boolean,
    quickAnswers: Boolean,
    onOpenQuickAnswers: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EyeAccessScreen(title = stringResource(R.string.app_name), modifier = modifier) {
        if (settingsWereReset) {
            NoticeCard(
                title = stringResource(R.string.home_settings_reset_title),
                body = stringResource(R.string.home_settings_reset_body),
            ) {
                DwellButton(onClick = onAcknowledgeReset, gazeId = "home.reset.ok", modifier = Modifier.fillMaxWidth()) {
                    ButtonLabel(stringResource(R.string.home_settings_reset_ok))
                }
            }
        }
        TrackingUnavailableNotice()
        if (headControl) {
            NoticeCard(
                title = stringResource(R.string.home_head_control_title),
                body = stringResource(R.string.home_head_control_body),
            )
        }
        if (quickAnswers) {
            DwellButton(onClick = onOpenQuickAnswers, gazeId = "home.quickAnswers", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.home_quick_answers))
            }
        }
        DwellButton(onClick = onOpenCameraSetup, gazeId = "home.cameraSetup", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.home_camera_setup))
        }
        DwellButton(onClick = { onOpenCalibration(CalibrationMode.FULL) }, gazeId = "home.calibrate", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.home_calibrate))
        }
        if (hasCalibration) {
            DwellButton(onClick = { onOpenCalibration(CalibrationMode.QUICK) }, gazeId = "home.quickCalibrate", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.home_quick_calibrate))
            }
            DwellButton(onClick = { onOpenCalibration(CalibrationMode.CHECK) }, gazeId = "home.checkAccuracy", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.home_check_accuracy))
            }
        }
        // The selection test needs a pointer: an eye-gaze calibration, or head control.
        if (hasCalibration || headControl) {
            DwellButton(onClick = onOpenSelectionTest, gazeId = "home.selectionTest", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(stringResource(R.string.home_selection_test))
            }
        }
        DwellButton(onClick = onOpenKeyboardPractice, gazeId = "home.keyboardPractice", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.home_keyboard_practice))
        }
        DwellButton(onClick = onOpenTypingTest, gazeId = "home.typingTest", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.home_typing_test))
        }
        DwellButton(onClick = onOpenBrowser, gazeId = "home.browser", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.home_browser))
        }
        DwellButton(onClick = onOpenSettings, gazeId = "home.settings", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.home_settings))
        }
        DwellButton(
            onClick = onOpenPrivacy,
            gazeId = "home.privacy",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) {
            ButtonLabel(stringResource(R.string.home_privacy))
        }
        DwellButton(
            onClick = onOpenAbout,
            gazeId = "home.about",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) {
            ButtonLabel(stringResource(R.string.home_about))
        }
    }
}
