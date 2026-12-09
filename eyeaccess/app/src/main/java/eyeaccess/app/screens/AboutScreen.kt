package eyeaccess.app.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eyeaccess.app.R
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/** Version, development status and open-source notice. */
@Composable
fun AboutScreen(versionName: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    EyeAccessScreen(title = stringResource(R.string.about_title), modifier = modifier, onBack = onBack) {
        Text(
            text = stringResource(R.string.about_version, versionName),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        NoticeCard(
            title = stringResource(R.string.about_status_title),
            body = stringResource(R.string.about_status_body),
        )
        NoticeCard(
            title = stringResource(R.string.about_licences_title),
            body = stringResource(R.string.about_licences_body),
        )
        NoticeCard(
            title = stringResource(R.string.about_word_lists_title),
            body = stringResource(R.string.about_word_lists_body),
        )
    }
}
