package eyeaccess.core.ui.components

import androidx.compose.foundation.ScrollState
import kotlinx.coroutines.launch
import eyeaccess.core.ui.theme.LocalReducedMotion
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eyeaccess.core.ui.R
import eyeaccess.core.ui.theme.targetHeight

/**
 * Standard screen layout, kept clear of the system bars and display cutouts:
 *
 * - a fixed header with the on-screen Back target and the heading, which never scrolls out of
 *   reach (the Back target is the second back route next to the system gesture, which a gaze
 *   user cannot perform; PROJECT_PLAN.md Phase 1);
 * - the content, which scrolls;
 * - when the content is taller than the space, fixed "Scroll up" and "Scroll down" targets that
 *   move it by most of a screen, so that it can be read and reached by gaze alone.
 */
@Composable
fun EyeAccessScreen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (onBack != null) {
                    DwellButton(onClick = onBack, gazeId = "screen.back", modifier = Modifier.startHalf(), style = DwellButtonStyle.Secondary) {
                        ButtonLabel(stringResource(R.string.core_ui_back))
                    }
                }
                Text(
                    text = title,
                    // Without Back the heading is as high as a button, so that the content begins and
                    // scrolls below the gaze pause button at the top right.
                    modifier = Modifier
                        .then(if (onBack == null) Modifier.heightIn(min = targetHeight()).wrapContentHeight() else Modifier)
                        .semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
            if (scrollState.maxValue > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    DwellButton(
                        onClick = { scope.launch { scrollState.page(down = false, reducedMotion) } },
                        gazeId = "screen.scrollUp",
                        enabled = scrollState.canScrollBackward,
                        style = DwellButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    ) {
                        ButtonLabel(stringResource(R.string.core_ui_scroll_up))
                    }
                    DwellButton(
                        onClick = { scope.launch { scrollState.page(down = true, reducedMotion) } },
                        gazeId = "screen.scrollDown",
                        enabled = scrollState.canScrollForward,
                        style = DwellButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    ) {
                        ButtonLabel(stringResource(R.string.core_ui_scroll_down))
                    }
                }
            }
        }
    }
}

/**
 * At most the left half of the width: for the control at the top left of a screen, which is Back or
 * what stands in its place. The gaze pause button keeps to the other half ([endHalf]), so that
 * neither covers the other in any language or type size. Before Phase 8 the Greek pause button was
 * so wide that it lay over Back on nearly every phone.
 */
fun Modifier.startHalf(): Modifier = fillMaxWidth(0.5f).wrapContentWidth(Alignment.Start)

/** At most the right half of the width: for the gaze pause button, at the top right of every screen. */
fun Modifier.endHalf(): Modifier = fillMaxWidth(0.5f).wrapContentWidth(Alignment.End)

/**
 * At most this [share] of the width that is free: for the smaller of two controls side by side, such
 * as Close beside the name of a tab, which in the largest type left the name hardly any room.
 */
fun Modifier.widthAtMost(share: Float): Modifier = layout { measurable, constraints ->
    val most = if (constraints.hasBoundedWidth) (constraints.maxWidth * share).roundToInt() else constraints.maxWidth
    val control = measurable.measure(constraints.copy(minWidth = minOf(constraints.minWidth, most), maxWidth = most))
    layout(control.width, control.height) { control.placeRelative(0, 0) }
}

/** Scrolls by most of what is visible, without animation when the user asked for reduced motion. */
suspend fun ScrollState.page(down: Boolean, reducedMotion: Boolean) {
    val distance = viewportSize * PageFraction * if (down) 1 else -1
    if (reducedMotion) scrollBy(distance) else animateScrollBy(distance)
}

/** How far one gaze scroll moves the content: most of the visible height, so some lines stay for context. */
private const val PageFraction = 0.8f

/**
 * A framed block of text for notices and explanations. With [scroll], for a card of limited height,
 * the text scrolls and the [actions] below it stay in view, as in Android's own dialogs.
 */
@Composable
fun NoticeCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    scroll: ScrollState? = null,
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
            Column(
                modifier = if (scroll == null) Modifier else Modifier.weight(1f, fill = false).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(text = body, style = MaterialTheme.typography.bodyLarge)
            }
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
