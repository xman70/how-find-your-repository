package eyeaccess.core.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.ui.R
import eyeaccess.core.ui.gaze.LocalInteractionHost
import eyeaccess.core.ui.theme.LocalTargetScale

/** Height of the Select bar at the standard target scale; it grows with the scale (ADR-036). */
private val SelectBarHeight = 96.dp

/**
 * The Select bar of scanning mode (ADR-036): a full-width target at the bottom of the screen.
 * Dwelling on it, or tapping it, selects the highlighted row or item. Scanning skips it, and it
 * still responds to dwell in scanning mode ([TargetRole.SWITCH]). While gaze control is paused it
 * reads "Paused" and does nothing; only Resume reacts (ADR-023).
 */
@Composable
fun ScanSelectBar(paused: Boolean, modifier: Modifier = Modifier) {
    val host = LocalInteractionHost.current
    DwellButton(
        onClick = { host?.selectHighlighted() },
        gazeId = "scan.select",
        modifier = modifier.fillMaxWidth().height(SelectBarHeight * LocalTargetScale.current.factor),
        enabled = !paused,
        gazeRole = TargetRole.SWITCH,
    ) {
        Text(
            text = stringResource(if (paused) R.string.core_ui_scan_paused else R.string.core_ui_scan_select),
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}
