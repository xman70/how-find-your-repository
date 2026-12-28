package eyeaccess.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eyeaccess.core.ui.R
import eyeaccess.core.ui.theme.LocalReducedMotion
import eyeaccess.core.ui.theme.targetHeight
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Standard screen layout, kept clear of the system bars and display cutouts:
 *
 * - a fixed header with the on-screen Back target and the heading (the Back target is the second
 *   back route next to the system gesture, which a gaze user cannot perform; PROJECT_PLAN.md Phase 1);
 * - the content, which scrolls;
 * - when the content is taller than the space, fixed "Scroll up" and "Scroll down" targets that
 *   move it by most of a screen, so that it can be read and reached by gaze alone.
 *
 * The content's room comes first. In very large type, or on a small phone, the heading scrolls with
 * the content. On a phone held sideways the scroll targets stand beside the content too. Back and the
 * scroll targets are always in view, because without a touch nothing else leads out of a screen or
 * through it. Where the gaze pause button is shown and there is no Back, the heading stands beside the
 * pause button, in smaller type if need be ([LocalPauseButtonShown]).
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
    val scroll: (Boolean) -> Unit = { down -> scope.launch { scrollState.page(down, reducedMotion) } }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            val low = isLowWindow(maxWidth, maxHeight)
            val besidePause = onBack == null && LocalPauseButtonShown.current
            val titleStays = !low && !besidePause && titleLeavesRoom(title, hasBack = onBack != null, maxWidth, maxHeight)
            Column(modifier = Modifier.fillMaxSize()) {
                ScreenTop(title, onBack, titleStays, besidePause)
                // One place for the content in every form, so that it keeps what it remembers when the
                // phone is turned.
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(scrollState)
                            .padding(horizontal = SIDE_PADDING, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (!titleStays && !besidePause) ScreenTitle(title)
                        content()
                    }
                    if (low && scrollState.maxValue > 0) {
                        Column(
                            modifier = Modifier.fillMaxWidth(BESIDE_SHARE).fillMaxHeight().padding(end = 8.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ScrollButton(down = false, scrollState, scroll, Modifier.weight(1f).fillMaxWidth(), fitted = true)
                            ScrollButton(down = true, scrollState, scroll, Modifier.weight(1f).fillMaxWidth(), fitted = true)
                        }
                    }
                }
                if (!low && scrollState.maxValue > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE_PADDING, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ScrollButton(down = false, scrollState, scroll, Modifier.weight(1f))
                        ScrollButton(down = true, scrollState, scroll, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * Whether the gaze pause button lies over the top right corner of the screens. Only the app's root
 * knows it, and it says so here, so that a heading without Back above it keeps out of its way.
 */
val LocalPauseButtonShown = compositionLocalOf { false }

/**
 * Back, and the heading where [titleStays] or where it stands [besidePause]. With Back or the pause
 * button it is at least as high as they are, so that nothing scrolls below them.
 */
@Composable
private fun ScreenTop(title: String, onBack: (() -> Unit)?, titleStays: Boolean, besidePause: Boolean) {
    Column(
        modifier = Modifier.padding(start = SIDE_PADDING, end = SIDE_PADDING, top = if (titleStays) 16.dp else 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (onBack != null) {
            DwellButton(onClick = onBack, gazeId = "screen.back", modifier = Modifier.startHalf(), style = DwellButtonStyle.Secondary) {
                ButtonLabel(stringResource(R.string.core_ui_back))
            }
        }
        if (titleStays) {
            ScreenTitle(title, if (onBack == null) Modifier.heightIn(min = targetHeight()).wrapContentHeight() else Modifier)
        } else if (besidePause) {
            val style = MaterialTheme.typography.headlineMedium
            FittedLabel(
                text = title,
                maxSize = with(LocalDensity.current) { style.fontSize.toDp() },
                // Text and heading on one node, as in any other heading: Android reads both from the node itself.
                modifier = Modifier.startHalf().height(targetHeight()).clearAndSetSemantics {
                    text = AnnotatedString(title)
                    heading()
                },
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = style.fontWeight ?: FontWeight.Normal,
            )
        }
    }
}

/** In very large type a long word is wider than a small phone; it then gets smaller and stays whole. */
@Composable
private fun ScreenTitle(title: String, modifier: Modifier = Modifier) {
    ButtonLabel(title, modifier.semantics { heading() }, MaterialTheme.typography.headlineMedium)
}

/** @param fitted for a button whose height does not follow its label. */
@Composable
private fun ScrollButton(down: Boolean, state: ScrollState, onScroll: (Boolean) -> Unit, modifier: Modifier, fitted: Boolean = false) {
    DwellButton(
        onClick = { onScroll(down) },
        gazeId = if (down) "screen.scrollDown" else "screen.scrollUp",
        enabled = if (down) state.canScrollForward else state.canScrollBackward,
        style = DwellButtonStyle.Secondary,
        modifier = modifier,
    ) {
        val label = stringResource(if (down) R.string.core_ui_scroll_down else R.string.core_ui_scroll_up)
        if (fitted) FittedLabel(label, with(LocalDensity.current) { LocalTextStyle.current.fontSize.toDp() }) else ButtonLabel(label)
    }
}

/**
 * Whether the content keeps room for two buttons when the heading stays above it: less can hardly be
 * read or used. The scroll targets count with labels of two lines, which they have in large type.
 */
@Composable
private fun titleLeavesRoom(title: String, hasBack: Boolean, width: Dp, height: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val type = MaterialTheme.typography
    val target = targetHeight()
    return remember(title, hasBack, width, height, measurer, density, type, target) {
        val ofTitle = with(density) {
            val lines = Constraints(maxWidth = (width - SIDE_PADDING * 2).roundToPx().coerceAtLeast(0))
            measurer.measure(title, type.headlineMedium, constraints = lines).size.height.toDp()
        }
        val top = if (hasBack) target + 16.dp + ofTitle else maxOf(target, ofTitle)
        val scrollButtons = maxOf(target, type.labelLarge.lineHeightIn(density) * 2 + 24.dp)
        height - (24.dp + top) - (scrollButtons + 16.dp) >= target * 2 + 32.dp
    }
}

/**
 * Whether a window is so low that the controls belong beside the content, as on nearly every phone
 * held sideways. Android calls a height of less than 480 dp "compact".
 */
fun isLowWindow(width: Dp, height: Dp): Boolean = height < 480.dp && width > height

private val SIDE_PADDING = 24.dp

/** The share of the width for the scroll targets beside the content. */
private const val BESIDE_SHARE = 0.3f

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
                ButtonLabel(title, Modifier.semantics { heading() }, MaterialTheme.typography.titleMedium)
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
