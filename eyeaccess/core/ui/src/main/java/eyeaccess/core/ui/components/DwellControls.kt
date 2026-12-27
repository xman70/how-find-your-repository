package eyeaccess.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.ui.R
import eyeaccess.core.ui.gaze.InteractionHostState
import eyeaccess.core.ui.gaze.LocalInteractionHost
import eyeaccess.core.ui.gaze.dwellProgressOutline
import eyeaccess.core.ui.gaze.gazeTarget
import eyeaccess.core.ui.theme.targetHeight

/** Visual weight of a [DwellButton]. */
enum class DwellButtonStyle {
    Primary,

    /** An outline with the surface's fill: the pause button lies over web pages, which can have any colour. */
    Secondary,

    /**
     * An outline through which one sees what lies below, to choose a part of it. A band of the
     * surface's colour lies under the outline and the dwell progress, so both show on any colour.
     */
    Frame,
}

private val ProgressStrokeWidth = 5.dp
private val OutlineWidth = 2.dp

/** The band of [DwellButtonStyle.Frame]: under the progress line, and a little more. */
private val FrameBandWidth = ProgressStrokeWidth + 3.dp
private val LabelPadding = 12.dp
private val DefaultContentPadding = PaddingValues(horizontal = 24.dp, vertical = LabelPadding)
private val CentredLines = TextStyle(textAlign = TextAlign.Center)

/** The width of Material's switch. */
private val SwitchWidth = 52.dp

/** The least width of a switch's label beside its state: the longest word of the app's switches fits. */
private const val MIN_LABEL_EMS = 7.5f

/**
 * A button that can be selected by touch, by accessibility services and, once a gaze source
 * exists (Phase 3), by dwelling on it. It is a normal Material button, so TalkBack, Switch
 * Access and Voice Access work with it without extra code.
 *
 * Every line of its label is centred: the middle of the button is where the eyes should rest.
 *
 * @param gazeId unique among the gaze targets on screen.
 * @param contentPadding the space around the label; toolbars with several buttons in a row
 *   pass a smaller one, so the labels fit (the browser, Phase 5).
 * @param gazeRole [TargetRole.SWITCH] for the Select bar and [TargetRole.PAUSE_TOGGLE] for the pause
 *   button: the controls of gaze interaction itself, which scanning skips and which still respond
 *   to dwell in scanning mode (ADR-036).
 */
@Composable
fun DwellButton(
    onClick: () -> Unit,
    gazeId: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: DwellButtonStyle = DwellButtonStyle.Primary,
    contentPadding: PaddingValues = DefaultContentPadding,
    gazeRole: TargetRole = TargetRole.STANDARD,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val host = LocalInteractionHost.current
    val id = remember(gazeId) { TargetId(gazeId) }
    val padding = contentPadding
    val buttonModifier = modifier
        .gazeTargetIfHosted(host, id, enabled, onClick, gazeRole)
        .heightIn(min = targetHeight())
        .dwellProgress(
            host = host,
            id = id,
            color = if (style == DwellButtonStyle.Primary) colors.onPrimary else colors.primary,
            shape = shape,
        )
    val centred: @Composable RowScope.() -> Unit = { ProvideTextStyle(CentredLines) { content() } }
    when (style) {
        DwellButtonStyle.Primary -> Button(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            shape = shape,
            contentPadding = padding,
            content = centred,
        )
        DwellButtonStyle.Secondary, DwellButtonStyle.Frame -> {
            val frame = style == DwellButtonStyle.Frame
            val fill = if (frame) Color.Transparent else colors.surface
            val outline = if (frame) colors.onSurface else colors.outline
            OutlinedButton(
                onClick = onClick,
                modifier = if (frame) buttonModifier.bandBehind(colors.surface, shape) else buttonModifier,
                enabled = enabled,
                shape = shape,
                border = BorderStroke(OutlineWidth, if (enabled) outline else colors.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = fill,
                    contentColor = colors.onSurface,
                    disabledContainerColor = fill,
                ),
                contentPadding = padding,
                content = centred,
            )
        }
    }
}

/**
 * The height of a [DwellButton] whose label takes one line, in type of [density]'s size and with
 * [target] as the smallest height of a target. For layouts that have to know it beforehand.
 */
fun oneLineButtonHeight(target: Dp, type: Typography, density: Density): Dp =
    maxOf(target, type.labelLarge.lineHeightIn(density) + LabelPadding * 2)

/** Draws a band of [color] along the inside of the element's outline, under its content. */
private fun Modifier.bandBehind(color: Color, shape: Shape): Modifier = drawBehind {
    val width = FrameBandWidth.toPx()
    inset(width / 2f) { drawOutline(shape.createOutline(size, layoutDirection, this), color, style = Stroke(width)) }
}

/**
 * An on/off setting that can be changed by touch, by accessibility services and, later, by
 * dwell. Accessibility services announce it as a switch with its state.
 *
 * The state and the switch stand beside the label, or below it where they would leave the label
 * less than [MIN_LABEL_EMS] times its type size. Beside it they took so much of a phone's width that
 * Greek words broke, and in the largest type a line of the label had room for one letter.
 */
@Composable
fun DwellToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    gazeId: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val host = LocalInteractionHost.current
    val id = remember(gazeId) { TargetId(gazeId) }
    val color = if (checked) colors.onPrimaryContainer else colors.onSurface
    val labelStyle = MaterialTheme.typography.bodyLarge.copy(color = color)
    val stateStyle = MaterialTheme.typography.labelLarge.copy(color = color, fontWeight = FontWeight.Bold)
    val on = stringResource(R.string.core_ui_state_on)
    val off = stringResource(R.string.core_ui_state_off)
    val stateAndSwitch: @Composable () -> Unit = {
        // The visible state text repeats what the switch semantics already announce,
        // so it is hidden from accessibility services.
        Text(text = if (checked) on else off, modifier = Modifier.clearAndSetSemantics { }, style = stateStyle)
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
    BoxWithConstraints(
        modifier = modifier
            .gazeTargetIfHosted(host, id, enabled = true, onSelect = { onCheckedChange(!checked) })
            .fillMaxWidth()
            .heightIn(min = targetHeight())
            .choiceFrame(host, id, selected = checked, shape = shape, colors = colors)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val measurer = rememberTextMeasurer()
        // The wider of the two states counts, so that the control keeps its form when it is switched.
        val stateWidth = maxOf(measurer.measure(on, stateStyle).size.width, measurer.measure(off, stateStyle).size.width)
        val labelFitsBeside = with(LocalDensity.current) {
            constraints.maxWidth - stateWidth - (SwitchWidth + 24.dp).toPx() >= labelStyle.fontSize.toPx() * MIN_LABEL_EMS
        }
        if (labelFitsBeside) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) { ButtonLabel(label, style = labelStyle) }
                Spacer(Modifier.width(12.dp))
                stateAndSwitch()
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ButtonLabel(label, style = labelStyle)
                Row(modifier = Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) { stateAndSwitch() }
            }
        }
    }
}

/**
 * One choice in a group of mutually exclusive options. Put the options in a container with
 * `Modifier.selectableGroup()`. Accessibility services announce it as a radio button.
 */
@Composable
fun DwellOption(
    selected: Boolean,
    onSelect: () -> Unit,
    label: String,
    gazeId: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val host = LocalInteractionHost.current
    val id = remember(gazeId) { TargetId(gazeId) }
    Row(
        modifier = modifier
            .gazeTargetIfHosted(host, id, enabled = true, onSelect = onSelect)
            .fillMaxWidth()
            .heightIn(min = targetHeight())
            .choiceFrame(host, id, selected = selected, shape = shape, colors = colors)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(16.dp))
        ButtonLabel(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            ),
        )
    }
}

/** Registers the element as a gaze target when an interaction host is present. */
private fun Modifier.gazeTargetIfHosted(
    host: InteractionHostState?,
    id: TargetId,
    enabled: Boolean,
    onSelect: () -> Unit,
    role: TargetRole = TargetRole.STANDARD,
): Modifier = if (host == null) this else gazeTarget(host, id, onSelect = onSelect, role = role, enabled = enabled)

/** Draws the dwell progress of [id] when an interaction host is present. */
private fun Modifier.dwellProgress(host: InteractionHostState?, id: TargetId, color: Color, shape: Shape): Modifier =
    if (host == null) {
        this
    } else {
        dwellProgressOutline(
            progress = { host.progressFor(id) },
            color = color,
            shape = shape,
            strokeWidth = ProgressStrokeWidth,
        )
    }

/** Frame, fill and dwell progress shared by toggles and options. */
private fun Modifier.choiceFrame(
    host: InteractionHostState?,
    id: TargetId,
    selected: Boolean,
    shape: Shape,
    colors: ColorScheme,
): Modifier = this
    .dwellProgress(host, id, colors.primary, shape)
    .clip(shape)
    .border(BorderStroke(if (selected) OutlineWidth * 2 else OutlineWidth, colors.outline), shape)
    .background(if (selected) colors.primaryContainer else colors.surface)
