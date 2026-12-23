package eyeaccess.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * Who publishes EyeAccess, as the privacy policy must say. These are decisions of the app's owner
 * (config/publisher.json, docs/RELEASE_GUIDE.md). An empty text is a decision not made yet.
 */
data class Publisher(val name: String, val contact: String, val policyAddress: String)

/**
 * The sections of the privacy policy, in order (ADR-051). scripts/privacy_policy.py makes the web
 * pages from the same texts in the order of this list, so the app and the web say the same.
 */
private val PolicySections = listOf(
    R.string.privacy_summary_title to R.string.privacy_summary_body,
    R.string.privacy_developer_title to R.string.privacy_developer_body,
    R.string.privacy_stored_title to R.string.privacy_stored_body,
    R.string.privacy_camera_title to R.string.privacy_camera_body,
    R.string.privacy_typing_title to R.string.privacy_typing_body,
    R.string.privacy_network_title to R.string.privacy_network_body,
    R.string.privacy_speech_title to R.string.privacy_speech_body,
    R.string.privacy_android_title to R.string.privacy_android_body,
    R.string.privacy_sharing_title to R.string.privacy_sharing_body,
    R.string.privacy_security_title to R.string.privacy_security_body,
    R.string.privacy_retention_title to R.string.privacy_retention_body,
    R.string.privacy_delete_title to R.string.privacy_delete_body,
    R.string.privacy_changes_title to R.string.privacy_changes_body,
)

/**
 * The privacy policy: what this version does with the user's data. Google Play requires it in the
 * app and on the web. The texts must change with every change in data handling (ARCHITECTURE.md
 * §13.1), and the date in privacy_date with them.
 */
@Composable
fun PrivacyScreen(publisher: Publisher, onBack: () -> Unit, modifier: Modifier = Modifier) {
    EyeAccessScreen(
        title = stringResource(R.string.privacy_title),
        modifier = modifier,
        onBack = onBack,
    ) {
        for (paragraph in listOf(R.string.privacy_intro, R.string.privacy_date)) {
            Text(
                text = stringResource(paragraph),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        for ((title, body) in PolicySections) {
            NoticeCard(title = stringResource(title), body = policyText(body, publisher))
        }
    }
}

/** The text of one section, with the publisher's details where it needs them. */
@Composable
private fun policyText(body: Int, publisher: Publisher): String = when {
    body == R.string.privacy_developer_body && (publisher.name.isBlank() || publisher.contact.isBlank()) ->
        stringResource(R.string.privacy_developer_open_body)
    body == R.string.privacy_developer_body -> stringResource(body, publisher.name, publisher.contact)
    body == R.string.privacy_changes_body && publisher.policyAddress.isNotBlank() ->
        stringResource(body) + " " + stringResource(R.string.privacy_changes_address_body, publisher.policyAddress)
    else -> stringResource(body)
}
