package eyeaccess.app.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eyeaccess.app.R
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * Version, development status, the safety statement (also shown at the first start) and the way to
 * the third-party licences and notices.
 *
 * @param webEngine the Android System WebView package and version that shows web pages, or null
 *   when the device has none; device test results record it (docs/DEVICE_TESTS.md).
 */
@Composable
fun AboutScreen(
    versionName: String,
    webEngine: String?,
    onOpenNotices: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EyeAccessScreen(title = stringResource(R.string.about_title), modifier = modifier, onBack = onBack) {
        Text(
            text = stringResource(R.string.about_version, versionName),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = if (webEngine != null) {
                stringResource(R.string.about_web_engine, webEngine)
            } else {
                stringResource(R.string.about_web_engine_missing)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        NoticeCard(
            title = stringResource(R.string.about_status_title),
            body = stringResource(R.string.about_status_body),
        )
        NoticeCard(
            title = stringResource(R.string.onboarding_safety_title),
            body = stringResource(R.string.onboarding_safety_body),
        )
        NoticeCard(
            title = stringResource(R.string.about_licences_title),
            body = stringResource(R.string.about_licences_body),
        ) {
            DwellButton(onClick = onOpenNotices, gazeId = "about.notices", style = DwellButtonStyle.Secondary) {
                ButtonLabel(stringResource(R.string.notices_title))
            }
        }
    }
}
