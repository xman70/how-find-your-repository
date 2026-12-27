package eyeaccess.feature.keyboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.interaction.AdaptiveGrid
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardLayouts
import eyeaccess.core.engine.keyboard.KeyboardSnapshot
import eyeaccess.core.engine.keyboard.ShiftState
import eyeaccess.core.engine.keyboard.isSelectable
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.components.FittedLabel
import eyeaccess.core.ui.components.lineHeightIn
import eyeaccess.core.ui.gaze.LocalInteractionHost
import eyeaccess.core.ui.gaze.dwellProgressOutline
import eyeaccess.core.ui.gaze.gazeTarget

/**
 * The typed text, its end always in view, with a caret. It always takes the height of [lines]
 * lines, or without them all the height it is given, so that the keys below stay in place while
 * the text grows: a longer text loses its first lines or, with one line, its first characters.
 * Only whole lines are shown. Passwords show only bullets; the snapshot never holds their
 * characters in its visible text.
 */
@Composable
internal fun TextPreview(snapshot: KeyboardSnapshot, modifier: Modifier = Modifier, lines: Int? = PREVIEW_LINES) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.headlineSmall
    val lineHeight = style.lineHeightIn(LocalDensity.current)
    val empty = snapshot.length == 0
    val shown = snapshot.visibleText.let { if (it.length > PREVIEW_CHARACTERS) "…" + it.takeLast(PREVIEW_CHARACTERS) else it }
    val description = when {
        empty -> stringResource(R.string.keyboard_preview_empty)
        snapshot.kind == TextFieldKind.PASSWORD -> stringResource(R.string.keyboard_preview_password_description, snapshot.length)
        else -> stringResource(R.string.keyboard_preview_description, snapshot.visibleText)
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .border(BorderStroke(2.dp, colors.outline), MaterialTheme.shapes.medium)
            .padding(horizontal = 12.dp, vertical = PREVIEW_PADDING)
            .then(if (lines == null) Modifier.fillMaxHeight() else Modifier.height(lineHeight * lines))
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        val wholeLines = lines ?: ((maxHeight + 1.dp) / lineHeight).toInt().coerceAtLeast(1)
        if (empty) {
            Text(
                text = stringResource(R.string.keyboard_preview_empty),
                style = style,
                color = colors.onSurfaceVariant,
                maxLines = wholeLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics { },
            )
            return@BoxWithConstraints
        }
        Box(modifier = Modifier.fillMaxWidth().height(lineHeight * wholeLines).clipToBounds()) {
            Text(
                text = shown + CARET,
                style = style,
                color = colors.onSurface,
                softWrap = wholeLines > 1,
                // A text that is larger than the box is aligned to its end; the box cuts the start.
                modifier = Modifier
                    .then(
                        if (wholeLines == 1) {
                            Modifier.wrapContentWidth(Alignment.End, unbounded = true)
                        } else {
                            Modifier.wrapContentHeight(Alignment.Bottom, unbounded = true)
                        },
                    )
                    .clearAndSetSemantics { },
            )
        }
    }
}

/**
 * The state in words: language, capitals, a waiting accent, length, or the open question.
 * Above the keys it stays on one line, so that they stay in place while it changes: where it does
 * not fit, its end is cut, and what matters most comes first. Accessibility services read all of
 * it. Beside the keys it may take [lines] lines. Only a question may take more, because its keys
 * replace the others anyway.
 *
 * @param smallKeys whether the keys are smaller than the user's calibration recommends.
 */
@Composable
internal fun KeyboardStatus(snapshot: KeyboardSnapshot, smallKeys: Boolean, modifier: Modifier = Modifier, lines: Int = 1) {
    val question = openQuestion(snapshot)
    val parts = buildList {
        when {
            question != null -> add(question)
            else -> {
                if (snapshot.isFull) add(stringResource(R.string.keyboard_status_full))
                add(
                    stringResource(
                        if (snapshot.language == KeyboardLanguage.GREEK) R.string.keyboard_status_language_greek else R.string.keyboard_status_language_english,
                    ),
                )
                when (snapshot.shift) {
                    ShiftState.OFF -> Unit
                    ShiftState.ONCE -> add(stringResource(R.string.keyboard_status_shift_once))
                    ShiftState.LOCKED -> add(stringResource(R.string.keyboard_status_shift_locked))
                }
                snapshot.mark?.let { add(markDescription(it)) }
                if (smallKeys) add(stringResource(R.string.keyboard_status_small_keys))
                if (!snapshot.isFull) add(stringResource(R.string.keyboard_status_length, snapshot.length, snapshot.maxLength))
            }
        }
    }
    Text(
        text = parts.joinToString(" · "),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = if (question != null) Int.MAX_VALUE else lines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** What the user has to confirm with one of two keys, or null while they type. */
@Composable
internal fun openQuestion(snapshot: KeyboardSnapshot): String? = when {
    snapshot.confirmingClear -> stringResource(R.string.keyboard_question_clear)
    snapshot.confirmingCancel -> stringResource(R.string.keyboard_question_cancel)
    else -> null
}

/**
 * The keys, as large as the area allows and never smaller than [pitchCm] (ADR-008): the grid
 * comes from AdaptiveGrid, the controller cuts its pages to that many cells, and views with
 * fewer keys (an open group, a question) get larger keys. If even two keys do not fit at
 * [pitchCm], the keys are made smaller and [onTooSmall] is told.
 *
 * Every key is a button for touch and accessibility services and a gaze target. Targets are
 * named by position, so after a selection the key that appears in the same place needs a
 * look-away before it can be selected (the dwell engine's rule).
 */
@Composable
internal fun KeyGrid(
    state: KeyboardState,
    pixelsPerCm: Double,
    pitchCm: Double,
    onKey: (Key) -> Unit,
    modifier: Modifier = Modifier,
    onTooSmall: (Boolean) -> Unit = {},
) {
    var area by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier = modifier.fillMaxSize().onSizeChanged { area = it }) {
        if (area.width <= 0 || area.height <= 0) return@Box
        val width = area.width.toFloat()
        val height = area.height.toFloat()
        val measured = AdaptiveGrid.layout(width, height, pixelsPerCm, pitchCm, MAX_COLUMNS, MAX_ROWS)
        val tooSmall = measured == null || measured.cellCount < KeyboardLayouts.MIN_CELLS
        val grid = if (tooSmall) AdaptiveGrid.inTwo(width, height, pitchCm) else measured
        // Keyed on the state too: a new text entry or typing-test phrase brings a new state.
        LaunchedEffect(state, grid.cellCount, tooSmall) {
            state.setCells(grid.cellCount)
            onTooSmall(tooSmall)
        }
        val snapshot = state.snapshot
        // Until the controller has the cell count, its pages may not fit the grid.
        if (snapshot.firstPageSize > grid.cellCount || snapshot.keys.size > grid.cellCount) return@Box
        val arranged = AdaptiveGrid.fit(snapshot.firstPageSize, grid, width, height)
        Column(modifier = Modifier.fillMaxSize()) {
            for (row in 0 until arranged.rows) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (column in 0 until arranged.columns) {
                        val index = row * arranged.columns + column
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            val key = snapshot.keys.getOrNull(index)
                            if (key != null) KeyCell(key = key, index = index, snapshot = snapshot, onSelect = { onKey(key) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCell(key: Key, index: Int, snapshot: KeyboardSnapshot, onSelect: () -> Unit) {
    val text = keyText(key, snapshot)
    val look = keyLook(key)
    val enabled = key.isSelectable
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val host = LocalInteractionHost.current
    val id = remember(index) { TargetId("keyboard.key.$index") }
    val container = when {
        look == KeyLook.PRIMARY || text.active -> colors.primary
        look == KeyLook.SUGGESTION -> colors.secondaryContainer
        look == KeyLook.EMPTY -> colors.background
        else -> colors.surface
    }
    val content = when {
        look == KeyLook.PRIMARY || text.active -> colors.onPrimary
        look == KeyLook.SUGGESTION -> colors.onSecondaryContainer
        else -> colors.onSurface
    }
    val stateText = if (text.active) stringResource(R.string.keyboard_key_state_on) else null
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(KEY_GAP)
            .then(if (host != null) Modifier.gazeTarget(host, id, onSelect = onSelect, enabled = enabled) else Modifier)
            .then(
                if (host != null) {
                    Modifier.dwellProgressOutline(
                        progress = { host.progressFor(id) },
                        color = if (container == colors.primary) colors.onPrimary else colors.primary,
                        shape = shape,
                        strokeWidth = PROGRESS_WIDTH,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(container)
            .border(BorderStroke(if (look == KeyLook.EMPTY) 1.dp else 2.dp, if (enabled) colors.outline else colors.outlineVariant), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onSelect)
            .semantics {
                contentDescription = text.description
                if (stateText != null) stateDescription = stateText
            },
        contentAlignment = Alignment.Center,
    ) {
        // Hidden from accessibility services, which read the key's description instead.
        FittedLabel(
            text = text.label,
            maxSize = LARGEST_LABEL,
            maxHeightShare = LABEL_HEIGHT_SHARE,
            modifier = Modifier.padding(4.dp).clearAndSetSemantics { },
            color = content,
            fontWeight = if (look == KeyLook.PRIMARY) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

private val KEY_GAP = 3.dp
private val PROGRESS_WIDTH = 5.dp

/** One character fills this share of its key's height; words are smaller where they need to be. */
private const val LABEL_HEIGHT_SHARE = 0.45f
private val LARGEST_LABEL = 56.dp

/** Upper bounds for very large screens: beyond these the keys simply grow. */
internal const val MAX_COLUMNS = 10
private const val MAX_ROWS = 12

private const val PREVIEW_CHARACTERS = 120
internal const val PREVIEW_LINES = 2

/** Above and below the typed text, inside its frame. */
internal val PREVIEW_PADDING = 4.dp
private const val CARET = "▏"
