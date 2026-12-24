package eyeaccess.app.gaze

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eyeaccess.app.R
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton

/**
 * The rest reminder (ADR-039): a banner that suggests a short rest. It never pauses or blocks
 * anything, its OK works by dwell and touch, and the gaze root hides it after 20 seconds.
 * Screen readers announce it when it appears.
 */
@Composable
fun RestReminderBanner(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = stringResource(R.string.rest_reminder_title), style = MaterialTheme.typography.titleMedium)
            Text(text = stringResource(R.string.rest_reminder_body), style = MaterialTheme.typography.bodyLarge)
            DwellButton(onClick = onDismiss, gazeId = "rest.ok") {
                ButtonLabel(stringResource(R.string.rest_reminder_ok))
            }
        }
    }
}
