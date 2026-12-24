package eyeaccess.feature.keyboard

import eyeaccess.core.engine.speech.VoiceChoice
import eyeaccess.core.ui.components.SpeakButton
import eyeaccess.core.model.SpeechOutput
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardLayouts
import eyeaccess.core.engine.keyboard.KeyboardOutcome
import eyeaccess.core.model.CM_PER_INCH
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.SpeechLanguage
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextEntryResult
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.startHalf
import eyeaccess.core.ui.theme.targetHeight
import kotlin.math.floor

/**
 * The gaze keyboard for one [TextEntryRequest] (ARCHITECTURE §10), full screen. Done returns the
 * text, and Cancel (the on-screen target or the system Back) returns [TextEntryResult.Cancelled]
 * once the user has confirmed that changed text may be discarded. [onResult] is called once.
 *
 * Password fields are masked, get no suggestions, and the window is marked secure while they are
 * shown, so the system keeps them out of screenshots and the recent-apps preview.
 *
 * @param pitchCm the user's validated target pitch (ADR-008); without a calibration the keys use
 *   the smallest pitch, [MINIMUM_PITCH_CM].
 * @param compact for a window that Android sizes to its content, such as an input method's
 *   (ADR-047): the header with Cancel, the label and speech is left out, and the keyboard is only
 *   as high as its grouped keys need to fit on one page, or as high as it may be where that is
 *   less. The caller then offers its own way to cancel and sends it to the Back handling.
 * @param keyboard what is typed so far. A caller that keeps it while the entry is open keeps the
 *   text when Android rebuilds the screen, as it does when the phone is turned.
 */
@Composable
fun KeyboardScreen(
    request: TextEntryRequest,
    wordLists: WordLists?,
    screen: ScreenGeometry?,
    pitchCm: Double?,
    onResult: (TextEntryResult) -> Unit,
    modifier: Modifier = Modifier,
    speech: SpeechOutput? = null,
    compact: Boolean = false,
    keyboard: OpenKeyboard = remember(request) { OpenKeyboard() },
) {
    val state = rememberKeyboardState(
        keyboard = keyboard,
        kind = request.kind,
        initialText = request.initialText,
        maxLength = request.maxLength,
        language = request.language,
        wordLists = wordLists,
    )
    // A dwell can complete on another key before the screen closes; the first result counts.
    var finished by remember(request) { mutableStateOf(false) }
    val select: (Key) -> Unit = select@{ key ->
        if (finished) return@select
        when (val outcome = state.select(key)) {
            is KeyboardOutcome.Finished -> {
                finished = true
                onResult(TextEntryResult.Done(outcome.text))
            }
            KeyboardOutcome.Cancelled -> {
                finished = true
                onResult(TextEntryResult.Cancelled)
            }
            KeyboardOutcome.Continue, KeyboardOutcome.Ignored -> Unit
        }
    }
    BackHandler { select(Key.Cancel) }
    if (request.kind == TextFieldKind.PASSWORD) SecureWindow()

    KeyboardPanel(
        state = state,
        screen = screen,
        pitchCm = pitchCm,
        onKey = select,
        modifier = modifier,
        compact = compact,
    ) { besideKeys ->
        val speaks = speech != null && request.kind != TextFieldKind.PASSWORD
        DwellButton(
            onClick = { select(Key.Cancel) },
            gazeId = "keyboard.cancel",
            modifier = if (besideKeys) Modifier else Modifier.startHalf(),
            style = DwellButtonStyle.Secondary,
        ) {
            ButtonLabel(stringResource(R.string.keyboard_cancel))
        }
        Text(
            text = request.label,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = when {
                !besideKeys -> LABEL_LINES
                speaks -> 1
                else -> LABEL_LINES_BESIDE
            },
            overflow = TextOverflow.Ellipsis,
        )
        // Optional speech (ADR-041), never for a password. The text goes only to the speech
        // engine and is not kept. Before the first letter the keyboard's language counts, so that
        // the note about a missing voice does not appear, and move the keys, with that letter.
        if (speech != null && speaks) {
            val text = state.snapshot.visibleText
            val language = when {
                text.any(Char::isLetter) -> VoiceChoice.languageOf(text)
                state.snapshot.language == KeyboardLanguage.GREEK -> SpeechLanguage.GREEK
                else -> SpeechLanguage.ENGLISH
            }
            SpeakButton(text = text, language = language, speech = speech, gazeId = "keyboard.speak")
        }
    }
}

/**
 * The keyboard's layout, shared by [KeyboardScreen] and the typing test: [header] (the top left
 * is kept for the header's first target; the gaze pause button sits at the top right), the
 * typed text, the status line, and the keys in all the space that is left. The text and the
 * status line keep their height, so the keys stay in place while the user types.
 *
 * On a phone held sideways that would leave room for a row of keys at most. There the texts stand
 * in a column at the left, and the keys take the rest of the width and all the height below the
 * pause button. In that column the header scrolls, by touch, before the typed text would get less
 * than a line. The app never asks for one orientation: some people have their phone mounted on a
 * wheelchair and cannot turn it (W3C, WCAG 2.1, success criterion 1.3.4).
 *
 * When [compact], there is no [header], the text takes one line, and the keys take only the height
 * that the grouped keyboard needs.
 *
 * @param sideShare the share of the width that the texts get beside the keys; more of it in larger type.
 * @param header is told whether it stands beside the keys. Otherwise the gaze pause button is at its
 *   right, so its first control keeps to its half ([startHalf]).
 */
@Composable
internal fun KeyboardPanel(
    state: KeyboardState,
    screen: ScreenGeometry?,
    pitchCm: Double?,
    onKey: (Key) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    sideShare: Float = SIDE_SHARE,
    header: @Composable ColumnScope.(besideKeys: Boolean) -> Unit,
) {
    val density = LocalDensity.current.density
    // The window's measured density when the gaze root has published it; otherwise the nominal
    // density, which can differ from the physical one by a few per cent.
    val pixelsPerCm = screen?.pixelsPerCm ?: (density * NOMINAL_DPI_PER_DENSITY / CM_PER_INCH)
    val pitch = pitchCm ?: MINIMUM_PITCH_CM
    var tooSmall by remember { mutableStateOf(false) }
    val note: @Composable () -> Unit = {
        if (tooSmall) {
            Text(
                text = stringResource(R.string.keyboard_small_area),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    val keys: @Composable (Modifier) -> Unit = { place ->
        KeyGrid(
            state = state,
            pixelsPerCm = pixelsPerCm,
            pitchCm = pitch,
            onKey = onKey,
            modifier = place,
            onTooSmall = { tooSmall = it },
        )
    }
    val inside = Modifier.safeDrawingPadding().padding(horizontal = 12.dp, vertical = GAP)
    Surface(
        modifier = if (compact) modifier.fillMaxWidth() else modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (compact) {
            Column(modifier = Modifier.fillMaxWidth().then(inside), verticalArrangement = Arrangement.spacedBy(GAP)) {
                TextPreview(state.snapshot, lines = 1)
                KeyboardStatus(state.snapshot)
                note()
                keys(Modifier.weight(1f, fill = false).groupedKeysHeight(pitch * pixelsPerCm))
            }
            return@Surface
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize().then(inside)) {
            if (maxHeight < LOW_WINDOW && maxWidth > maxHeight) {
                val share = (sideShare * LocalDensity.current.fontScale).coerceIn(sideShare, MAX_SIDE_SHARE)
                val type = MaterialTheme.typography
                val lineOfText = with(LocalDensity.current) { type.headlineSmall.lineHeight.toDp() } + PREVIEW_PADDING * 2 + GAP
                val lineOfStatus = with(LocalDensity.current) { type.titleMedium.lineHeight.toDp() } + GAP
                val headerHeight = (maxHeight - lineOfText - lineOfStatus).coerceAtLeast(0.dp)
                val question = state.snapshot.confirmingClear || state.snapshot.confirmingCancel
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(share).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(GAP)) {
                        Column(
                            modifier = Modifier.heightIn(max = headerHeight).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(GAP),
                        ) {
                            header(true)
                            note()
                        }
                        TextPreview(state.snapshot, Modifier.weight(1f), lines = null)
                        KeyboardStatus(
                            state.snapshot,
                            modifier = if (question) Modifier else Modifier.leavingRoom(lineOfText),
                            lines = SIDE_STATUS_LINES,
                        )
                    }
                    keys(Modifier.weight(1f - share).fillMaxHeight().padding(top = targetHeight() + GAP))
                }
            } else {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GAP)) {
                    header(false)
                    TextPreview(state.snapshot)
                    KeyboardStatus(state.snapshot)
                    note()
                    keys(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

/**
 * All the width, and the height at which the grouped keyboard fits on one page with keys of at
 * least [pitchPx]; less where the window does not allow that much, and the keys then take more
 * pages.
 */
private fun Modifier.groupedKeysHeight(pitchPx: Double): Modifier = layout { measurable, constraints ->
    val columns = floor(constraints.maxWidth / pitchPx).toInt().coerceIn(1, MAX_COLUMNS)
    // A pixel more than the rows need, so that rounding never costs a row.
    val height = ((KeyboardLayouts.groupedRows(columns) * pitchPx).toInt() + 1).coerceAtMost(constraints.maxHeight)
    val keys = measurable.measure(
        constraints.copy(minWidth = constraints.maxWidth, minHeight = height, maxHeight = height),
    )
    layout(keys.width, keys.height) { keys.place(0, 0) }
}

/** Takes at most what [height] leaves of the room, for what the column measures after it. */
private fun Modifier.leavingRoom(height: Dp): Modifier = layout { measurable, constraints ->
    val most = (constraints.maxHeight - height.roundToPx()).coerceAtLeast(constraints.minHeight)
    val placeable = measurable.measure(constraints.copy(maxHeight = most))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Marks the window secure while this is shown (WindowManager.LayoutParams.FLAG_SECURE). */
@Composable
internal fun SecureWindow() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/** The smallest target pitch of ADR-008, used when there is no validated calibration. */
const val MINIMUM_PITCH_CM: Double = 1.2

/** Android's reference density: 160 dpi at density 1. */
private const val NOMINAL_DPI_PER_DENSITY = 160.0

private val GAP = 8.dp

/** A window lower than this is "compact" in Android's terms, as on nearly every phone held sideways. */
private val LOW_WINDOW = 480.dp

/** Beside the texts, a small phone held sideways has room for five keys in a row and three rows. */
private const val SIDE_SHARE = 0.3f
internal const val MAX_SIDE_SHARE = 0.45f

/** Lines for the name of the text field, which a web page can make long. */
private const val LABEL_LINES = 4
private const val LABEL_LINES_BESIDE = 2

/** Beside the keys the line of state is narrow, but may be longer than a line. */
private const val SIDE_STATUS_LINES = 3
