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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.interaction.AdaptiveGrid
import eyeaccess.core.engine.interaction.GridLayout
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardLayouts
import eyeaccess.core.engine.keyboard.KeyboardSnapshot
import eyeaccess.core.engine.keyboard.ShiftState
import eyeaccess.core.engine.keyboard.isSelectable
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.gaze.LocalInteractionHost
import eyeaccess.core.ui.gaze.dwellProgressOutline
import eyeaccess.core.ui.gaze.gazeTarget

/**
 * The typed text, its end always in view, with a caret. Passwords show only bullets; the
 * snapshot never holds their characters in its visible text.
 */
@Composable
internal fun TextPreview(snapshot: KeyboardSnapshot, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val empty = snapshot.length == 0
    val shown = snapshot.visibleText.let { if (it.length > PREVIEW_CHARACTERS) "…" + it.takeLast(PREVIEW_CHARACTERS) else it }
    val description = when {
        empty -> stringResource(R.string.keyboard_preview_empty)
        snapshot.kind == TextFieldKind.PASSWORD -> stringResource(R.string.keyboard_preview_password_description, snapshot.length)
        else -> stringResource(R.string.keyboard_preview_description, snapshot.visibleText)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .border(BorderStroke(2.dp, colors.outline), MaterialTheme.shapes.medium)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Text(
            text = if (empty) stringResource(R.string.keyboard_preview_empty) else shown + CARET,
            style = MaterialTheme.typography.headlineSmall,
            color = if (empty) colors.onSurfaceVariant else colors.onSurface,
            maxLines = PREVIEW_LINES,
            overflow = TextOverflow.Clip,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/** One line of state in words: language, capitals, a waiting accent, length, or the open question. */
@Composable
internal fun KeyboardStatus(snapshot: KeyboardSnapshot, modifier: Modifier = Modifier) {
    val parts = buildList {
        when {
            snapshot.confirmingClear -> add(stringResource(R.string.keyboard_question_clear))
            snapshot.confirmingCancel -> add(stringResource(R.string.keyboard_question_cancel))
            else -> {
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
                add(
                    if (snapshot.isFull) {
                        stringResource(R.string.keyboard_status_full)
                    } else {
                        stringResource(R.string.keyboard_status_length, snapshot.length, snapshot.maxLength)
                    },
                )
            }
        }
    }
    Text(
        text = parts.joinToString(" · "),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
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
        val grid = if (tooSmall) GridLayout(1, KeyboardLayouts.MIN_CELLS, width, height / KeyboardLayouts.MIN_CELLS, pitchCm) else measured!!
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
    BoxWithConstraints(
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
        // The label fills the key: about 40 % of its height for one character, less for words.
        val characters = text.label.length.coerceAtLeast(1)
        val sizeDp = minOf(maxHeight.value * 0.4f, maxWidth.value * 1.6f / characters).coerceIn(12f, 56f)
        val fontSize = with(LocalDensity.current) { sizeDp.dp.toSp() }
        Text(
            text = text.label,
            modifier = Modifier.padding(4.dp).clearAndSetSemantics { },
            color = content,
            fontSize = fontSize,
            lineHeight = fontSize * 1.1f,
            fontWeight = if (look == KeyLook.PRIMARY) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val KEY_GAP = 3.dp
private val PROGRESS_WIDTH = 5.dp

/** Upper bounds for very large screens: beyond these the keys simply grow. */
private const val MAX_COLUMNS = 10
private const val MAX_ROWS = 12

private const val PREVIEW_CHARACTERS = 120
private const val PREVIEW_LINES = 3
private const val CARET = "▏"
