package eyeaccess.feature.keyboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen

/** The practice fields: one of each kind, so that every keyboard layout can be tried. */
enum class PracticeField(val kind: TextFieldKind, internal val label: Int) {
    MESSAGE(TextFieldKind.TEXT, R.string.practice_field_message),
    SEARCH(TextFieldKind.SEARCH, R.string.practice_field_search),
    ADDRESS(TextFieldKind.URL, R.string.practice_field_address),
    PASSWORD(TextFieldKind.PASSWORD, R.string.practice_field_password),
}

/**
 * A place to try the gaze keyboard before the browser exists (Phase 4). Selecting a field asks
 * the app for text through the TextEntryRequester port ([onEdit]); the app keeps [texts] in
 * memory only, and clears them when this screen is closed (ADR-015).
 *
 * @param calibrated whether there is a validated calibration; without one the keys use the
 *   smallest pitch, and the screen says so.
 * @param headControl whether head control moves the pointer (ADR-037). The keys then use the smallest
 *   pitch with or without a calibration, because that measured the eyes, and the screen says why.
 */
@Composable
fun KeyboardPracticeScreen(
    texts: Map<PracticeField, String>,
    calibrated: Boolean,
    headControl: Boolean,
    onEdit: (PracticeField, TextEntryRequest) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EyeAccessScreen(title = stringResource(R.string.practice_title), modifier = modifier, onBack = onBack) {
        Text(stringResource(R.string.practice_intro), style = MaterialTheme.typography.bodyLarge)
        if (headControl) {
            Text(stringResource(R.string.typing_head_control), style = MaterialTheme.typography.bodyLarge)
        } else if (!calibrated) {
            Text(stringResource(R.string.practice_no_calibration), style = MaterialTheme.typography.bodyLarge)
        }
        PracticeField.entries.forEach { field ->
            val text = texts[field].orEmpty()
            val label = stringResource(field.label)
            val value = when {
                text.isEmpty() -> stringResource(R.string.practice_empty)
                field.kind == TextFieldKind.PASSWORD -> stringResource(R.string.practice_hidden, text.length)
                else -> text
            }
            DwellButton(
                onClick = { onEdit(field, TextEntryRequest(label = label, initialText = text, kind = field.kind)) },
                gazeId = "practice.${field.name}",
                modifier = Modifier.fillMaxWidth(),
                style = DwellButtonStyle.Secondary,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ButtonLabel(label, style = MaterialTheme.typography.titleMedium)
                    ButtonLabel(value, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
