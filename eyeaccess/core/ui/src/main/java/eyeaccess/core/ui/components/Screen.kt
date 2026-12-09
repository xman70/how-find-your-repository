package eyeaccess.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eyeaccess.core.ui.R

/**
 * Standard screen layout: an optional on-screen Back target, a heading and scrolling
 * content, kept clear of the system bars and display cutouts.
 *
 * The on-screen Back target is the second back route next to the system back gesture
 * (PROJECT_PLAN.md Phase 1); a gaze user cannot perform the gesture.
 */
@Composable
fun EyeAccessScreen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (onBack != null) {
                DwellButton(onClick = onBack, gazeId = "screen.back", style = DwellButtonStyle.Secondary) {
                    Text(stringResource(R.string.core_ui_back))
                }
            }
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            content()
        }
    }
}

/** A framed block of text for notices and explanations. */
@Composable
fun NoticeCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(text = body, style = MaterialTheme.typography.bodyLarge)
            actions()
        }
    }
}

/**
 * States plainly that eye tracking is not available in this build. Shown until the camera
 * pipeline exists, so that no user is led to believe gaze control works (PROJECT_PLAN.md
 * Phase 1).
 */
@Composable
fun TrackingUnavailableNotice(modifier: Modifier = Modifier) {
    NoticeCard(
        title = stringResource(R.string.core_ui_tracking_unavailable_title),
        body = stringResource(R.string.core_ui_tracking_unavailable_body),
        modifier = modifier,
    )
}
