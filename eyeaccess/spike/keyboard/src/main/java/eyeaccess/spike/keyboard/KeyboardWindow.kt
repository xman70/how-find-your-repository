package eyeaccess.spike.keyboard

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eyeaccess.core.model.TextEntryResult
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.feature.keyboard.KeyboardScreen
import eyeaccess.feature.keyboard.WordLists

/** What the bar above the keys does to the field, or to the keyboard itself. */
internal enum class BarAction { ENTER, DELETE, NEXT_KEYBOARD, CHOOSE_KEYBOARD, HIDE }

/**
 * The keyboard window: a bar that acts on the field, then the app's own gaze keyboard in its
 * compact form, together only as high as they need to be. The keyboard shows the typed text
 * itself, because the window may cover the field.
 */
@Composable
internal fun KeyboardWindow(
    session: KeyboardSession?,
    wordLists: WordLists,
    backOwner: OnBackPressedDispatcherOwner,
    onResult: (TextEntryResult) -> Unit,
    onAction: (BarAction) -> Unit,
) {
    EyeAccessTheme {
        // The keyboard's Back handling needs a dispatcher; the service forwards the Back key to it.
        CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides backOwner) {
            Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
                if (session != null) {
                    // The insets are applied here for the bar too; the keyboard then adds none.
                    Column(modifier = Modifier.fillMaxWidth().safeDrawingPadding()) {
                        FieldBar(offerNextKeyboard = session.offerNextKeyboard, onAction = onAction)
                        KeyboardScreen(
                            request = session.request,
                            // No suggestions for passwords and for fields that ask for none.
                            wordLists = if (session.rules.suggestions) wordLists else null,
                            // No calibration in the spike: the nominal density and the smallest
                            // key pitch of ADR-008.
                            screen = null,
                            pitchCm = null,
                            onResult = onResult,
                            modifier = Modifier.weight(1f, fill = false),
                            compact = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldBar(offerNextKeyboard: Boolean, onAction: (BarAction) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BarButton(R.string.keyboard_bar_enter, "ime.enter") { onAction(BarAction.ENTER) }
        BarButton(R.string.keyboard_bar_delete, "ime.delete") { onAction(BarAction.DELETE) }
        // The guide: offer the switch to the next keyboard when Android asks for it; otherwise
        // the keyboard list, so that there is always a way to another keyboard.
        if (offerNextKeyboard) {
            BarButton(R.string.keyboard_bar_next, "ime.next") { onAction(BarAction.NEXT_KEYBOARD) }
        } else {
            BarButton(R.string.keyboard_bar_choose, "ime.choose") { onAction(BarAction.CHOOSE_KEYBOARD) }
        }
        BarButton(R.string.keyboard_bar_hide, "ime.hide") { onAction(BarAction.HIDE) }
    }
}

@Composable
private fun RowScope.BarButton(@StringRes label: Int, gazeId: String, onClick: () -> Unit) {
    DwellButton(
        onClick = onClick,
        gazeId = gazeId,
        modifier = Modifier.weight(1f),
        style = DwellButtonStyle.Secondary,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    ) {
        // Smaller than the app's buttons, so that three lines, which the long Greek words need on
        // a phone, still fit the button's height.
        ButtonLabel(
            text = stringResource(label),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp, lineHeight = 20.sp, textAlign = TextAlign.Center),
        )
    }
}
