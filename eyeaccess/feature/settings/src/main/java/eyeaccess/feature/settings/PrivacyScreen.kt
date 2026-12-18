package eyeaccess.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * Explains, for this version, what EyeAccess stores and what it does not. The text must be
 * updated in every phase that changes data handling (ARCHITECTURE.md §13.1).
 */
@Composable
fun PrivacyScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    EyeAccessScreen(
        title = stringResource(R.string.privacy_title),
        modifier = modifier,
        onBack = onBack,
    ) {
        Text(
            text = stringResource(R.string.privacy_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        NoticeCard(
            title = stringResource(R.string.privacy_stored_title),
            body = stringResource(R.string.privacy_stored_body),
        )
        NoticeCard(
            title = stringResource(R.string.privacy_camera_title),
            body = stringResource(R.string.privacy_camera_body),
        )
        NoticeCard(
            title = stringResource(R.string.privacy_typing_title),
            body = stringResource(R.string.privacy_typing_body),
        )
        NoticeCard(
            title = stringResource(R.string.privacy_speech_title),
            body = stringResource(R.string.privacy_speech_body),
        )
        NoticeCard(
            title = stringResource(R.string.privacy_network_title),
            body = stringResource(R.string.privacy_network_body),
        )
        NoticeCard(
            title = stringResource(R.string.privacy_backup_title),
            body = stringResource(R.string.privacy_backup_body),
        )
        NoticeCard(
            title = stringResource(R.string.privacy_delete_title),
            body = stringResource(R.string.privacy_delete_body),
        )
    }
}
