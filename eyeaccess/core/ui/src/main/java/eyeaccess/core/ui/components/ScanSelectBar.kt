package eyeaccess.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.ui.R
import eyeaccess.core.ui.gaze.LocalInteractionHost
import eyeaccess.core.ui.theme.LocalTargetScale

/** The shorter side of the Select bar at the standard target scale; it grows with the scale (ADR-036). */
private val SelectBarSize = 96.dp

/**
 * The app's [screens], and with [selectBar] the Select bar of scanning mode. It stands below them over
 * the whole width. In a low window ([isLowWindow]), as on a phone held sideways, it stands at their
 * left over the whole height, because there height is what the screens lack. What lies over the
 * screens, such as the gaze pause button, belongs into [screens] too, so that it keeps clear of the
 * bar and of Back.
 *
 * The screens keep one place in every form, so that they keep their state when the bar comes, goes or
 * moves.
 */
@Composable
fun ScreensWithSelectBar(selectBar: Boolean, paused: Boolean, modifier: Modifier = Modifier, screens: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val beside = isLowWindow(maxWidth, maxHeight)
        // The screens no longer reach the edge at which the bar stands. The bar takes its insets,
        // such as those of the navigation bar, and the screens do not pad for them.
        val edge = if (beside) WindowInsetsSides.Left else WindowInsetsSides.Bottom
        val along = if (beside) WindowInsetsSides.Vertical else WindowInsetsSides.Horizontal
        Layout(
            content = {
                Box(if (selectBar) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(edge)) else Modifier) { screens() }
                if (selectBar) {
                    ScanSelectBar(paused, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(edge + along)).padding(8.dp), upright = beside)
                }
            },
        ) { parts, constraints ->
            val bar = parts.getOrNull(1)?.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val left = if (beside) bar?.width ?: 0 else 0
            val below = if (beside) 0 else bar?.height ?: 0
            val shown = parts[0].measure(
                Constraints.fixed((constraints.maxWidth - left).coerceAtLeast(0), (constraints.maxHeight - below).coerceAtLeast(0)),
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                shown.place(left, 0)
                bar?.place(0, constraints.maxHeight - bar.height)
            }
        }
    }
}

/**
 * The Select bar (ADR-036): as wide as its place, or as high if it is [upright]. Dwelling on it, or
 * tapping it, selects the highlighted row or item. Scanning skips it, and it still responds to dwell
 * in scanning mode ([TargetRole.SWITCH]). While gaze control is paused it reads "Paused" and does
 * nothing; only Resume reacts (ADR-023).
 */
@Composable
internal fun ScanSelectBar(paused: Boolean, modifier: Modifier = Modifier, upright: Boolean = false) {
    val host = LocalInteractionHost.current
    val size = SelectBarSize * LocalTargetScale.current.factor
    DwellButton(
        onClick = { host?.selectHighlighted() },
        gazeId = "scan.select",
        modifier = modifier.then(if (upright) Modifier.fillMaxHeight().width(size) else Modifier.fillMaxWidth().height(size)),
        enabled = !paused,
        gazeRole = TargetRole.SWITCH,
    ) {
        ButtonLabel(
            text = stringResource(if (paused) R.string.core_ui_scan_paused else R.string.core_ui_scan_select),
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}
