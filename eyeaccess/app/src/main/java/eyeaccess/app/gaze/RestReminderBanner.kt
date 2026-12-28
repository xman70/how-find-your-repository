package eyeaccess.app.gaze

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eyeaccess.app.R
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.isLowWindow
import eyeaccess.core.ui.components.widthAtMost
import eyeaccess.core.ui.theme.targetHeight

/**
 * The rest reminder (ADR-039): a banner over the screens that suggests a short rest, below the gaze
 * pause button, which stays reachable. It never pauses or blocks anything, its OK works by dwell and
 * touch, and the gaze root hides it after 20 seconds. Screen readers announce it when it appears.
 *
 * OK gets its room first, beside the text where the room is low. On a small phone in very large type
 * the end of the text may be missing instead.
 */
@Composable
fun BoxScope.RestReminderBanner(onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .safeDrawingPadding()
            .padding(start = 8.dp, end = 8.dp, top = targetHeight() + 16.dp, bottom = 8.dp)
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 6.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.padding(16.dp)) {
            if (isLowWindow(maxWidth, maxHeight)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReminderText(Modifier.weight(1f))
                    OkButton(onDismiss, Modifier.widthAtMost(0.4f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ReminderText(Modifier.weight(1f, fill = false))
                    OkButton(onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ReminderText(modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ButtonLabel(stringResource(R.string.rest_reminder_title), style = MaterialTheme.typography.titleMedium, overflow = TextOverflow.Ellipsis)
        ButtonLabel(stringResource(R.string.rest_reminder_body), style = MaterialTheme.typography.bodyLarge, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun OkButton(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    DwellButton(onClick = onDismiss, gazeId = "rest.ok", modifier = modifier) {
        ButtonLabel(stringResource(R.string.rest_reminder_ok))
    }
}
