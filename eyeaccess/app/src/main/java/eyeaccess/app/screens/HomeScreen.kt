package eyeaccess.app.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eyeaccess.app.R
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard
import eyeaccess.core.ui.components.TrackingUnavailableNotice

/**
 * Start screen. It states that eye control is not available yet and leads to Camera setup
 * (Phase 2), Settings, Privacy and About. The keyboard (Phase 4) and the browser (Phase 5)
 * are added here when they exist; no placeholder buttons are shown for them.
 */
@Composable
fun HomeScreen(
    settingsWereReset: Boolean,
    onAcknowledgeReset: () -> Unit,
    onOpenCameraSetup: () -> Unit,
    onOpenCalibration: (quick: Boolean) -> Unit,
    hasCalibration: Boolean,
    onOpenSelectionTest: () -> Unit,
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
                    Text(stringResource(R.string.home_settings_reset_ok))
                }
            }
        }
        TrackingUnavailableNotice()
        DwellButton(onClick = onOpenCameraSetup, gazeId = "home.cameraSetup", modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_camera_setup))
        }
        DwellButton(onClick = { onOpenCalibration(false) }, gazeId = "home.calibrate", modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_calibrate))
        }
        if (hasCalibration) {
            DwellButton(onClick = { onOpenCalibration(true) }, gazeId = "home.quickCalibrate", modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.home_quick_calibrate))
            }
            DwellButton(onClick = onOpenSelectionTest, gazeId = "home.selectionTest", modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.home_selection_test))
            }
        }
        DwellButton(onClick = onOpenSettings, gazeId = "home.settings", modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_settings))
        }
        DwellButton(
            onClick = onOpenPrivacy,
            gazeId = "home.privacy",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) {
            Text(stringResource(R.string.home_privacy))
        }
        DwellButton(
            onClick = onOpenAbout,
            gazeId = "home.about",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) {
            Text(stringResource(R.string.home_about))
        }
    }
}
