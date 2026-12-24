package eyeaccess.app.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import eyeaccess.app.R
import eyeaccess.app.notices.NoticeRegister
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * The third-party software and data in the app: who made each part, its licence, and its authors'
 * notices (ADR-050, TEST_PLAN TP-REL-04). The makers' terms for the face models are here too.
 *
 * @param register null until it has been read.
 * @param onOpenText opens a file of the app's assets by its path, under a title.
 */
@Composable
fun NoticesScreen(
    register: NoticeRegister?,
    onOpenText: (path: String, title: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EyeAccessScreen(title = stringResource(R.string.notices_title), modifier = modifier, onBack = onBack) {
        Text(
            text = stringResource(R.string.notices_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (register == null) return@EyeAccessScreen
        for (component in register.components) {
            val licences = register.licencesOf(component).joinToString { if (it.file == null) "${it.name} (${it.url})" else it.name }
            NoticeCard(
                title = component.name,
                body = stringResource(R.string.notices_copyright, component.copyright) + "\n" + stringResource(R.string.notices_licence, licences),
            ) {
                noteFor(component.id)?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge) }
                component.notices.forEachIndexed { index, path ->
                    TextButton(
                        label = stringResource(R.string.notices_open_notice, component.name),
                        gazeId = "notices.${component.id}.$index",
                        onClick = { onOpenText(path, component.name) },
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.notices_texts_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        for (licence in register.licences) {
            val path = licence.file ?: continue
            TextButton(label = licence.name, gazeId = "notices.licence.${licence.id}", onClick = { onOpenText(path, licence.name) })
        }
    }
}

/** What EyeAccess has to say about a part beyond its licence, in the user's language. */
@StringRes
private fun noteFor(componentId: String): Int? = when (componentId) {
    "mediapipe" -> R.string.notices_mediapipe_note
    "face-models" -> R.string.notices_models_note
    "word-lists" -> R.string.notices_word_lists_note
    else -> null
}

@Composable
private fun TextButton(label: String, gazeId: String, onClick: () -> Unit) {
    DwellButton(onClick = onClick, gazeId = gazeId, modifier = Modifier.fillMaxWidth(), style = DwellButtonStyle.Secondary) {
        ButtonLabel(label)
    }
}
