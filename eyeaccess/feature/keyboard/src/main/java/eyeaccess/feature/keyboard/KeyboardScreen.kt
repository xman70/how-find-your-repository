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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardLayouts
import eyeaccess.core.engine.keyboard.KeyboardOutcome
import eyeaccess.core.engine.keyboard.KeyboardRoom
import eyeaccess.core.engine.keyboard.KeyboardSnapshot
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
import eyeaccess.core.ui.components.lineHeightIn
import eyeaccess.core.ui.components.oneLineButtonHeight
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
        header = KeyboardHeader(
            texts = listOf(HeaderText(HeaderText.Kind.NAME, request.label, MaterialTheme.typography.titleLarge)),
            // Optional speech (ADR-041), never for a password. The text goes only to the speech
            // engine and is not kept. Before the first letter the keyboard's language counts.
            speak = speech?.takeIf { request.kind != TextFieldKind.PASSWORD }?.let { output ->
                { place ->
                    val text = state.snapshot.visibleText
                    val language = when {
                        text.any(Char::isLetter) -> VoiceChoice.languageOf(text)
                        state.snapshot.language == KeyboardLanguage.GREEK -> SpeechLanguage.GREEK
                        else -> SpeechLanguage.ENGLISH
                    }
                    SpeakButton(text, language, output, gazeId = "keyboard.speak", modifier = place, brief = true)
                }
            },
        ) { place ->
            DwellButton(
                onClick = { select(Key.Cancel) },
                gazeId = "keyboard.cancel",
                modifier = place,
                style = DwellButtonStyle.Secondary,
            ) {
                ButtonLabel(stringResource(R.string.keyboard_cancel))
            }
        },
    )
}

/**
 * What stands above the keys, or beside them, apart from the typed text.
 *
 * @property texts what is typed into, or the phrase to copy, from top to bottom.
 * @property speak *Speak* or, in its place and in its size, why it cannot.
 * @property control the first control; the gaze pause button is at its right.
 */
internal class KeyboardHeader(
    val texts: List<HeaderText>,
    val speak: (@Composable (Modifier) -> Unit)? = null,
    val control: @Composable (Modifier) -> Unit,
)

/** One text of the header. */
internal data class HeaderText(val kind: Kind, val text: String, val style: TextStyle) {

    enum class Kind {
        /** The name of the text field. One line of it is enough, and none where the room is needed to type. */
        NAME,

        /** What to do. It is shown whole, or not at all where the room is needed to type. */
        INSTRUCTION,

        /** What to copy: nobody can type without it. */
        PHRASE,
    }
}

/**
 * The keyboard's layout, shared by [KeyboardScreen] and the typing test: [header] (the top left
 * is kept for its control; the gaze pause button sits at the top right), the typed text, the line
 * of state, and the keys in all the space that is left. The typed text and the line of state keep
 * their height, so the keys stay in place while the user types.
 *
 * The keys' room comes first ([KeyboardRoom]): on a small phone, or in large type, the texts take
 * fewer lines and then smaller type, but never so much that nobody could type.
 *
 * On a phone held sideways that would leave room for a row of keys at most. There the texts stand
 * in a column at the left, and the keys take the rest of the width and all the height below the
 * pause button. The app never asks for one orientation: some people have their phone mounted on a
 * wheelchair and cannot turn it (W3C, WCAG 2.1, success criterion 1.3.4).
 *
 * When [compact], there is no [header], the text takes one line, and the keys take only the height
 * that the grouped keyboard needs.
 *
 * @param sideShare the share of the width that the texts get beside the keys; more of it in larger type.
 */
@Composable
internal fun KeyboardPanel(
    state: KeyboardState,
    screen: ScreenGeometry?,
    pitchCm: Double?,
    onKey: (Key) -> Unit,
    header: KeyboardHeader,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    sideShare: Float = SIDE_SHARE,
) {
    val density = LocalDensity.current
    // The window's measured density when the gaze root has published it; otherwise the nominal
    // density, which can differ from the physical one by a few per cent.
    val pixelsPerCm = screen?.pixelsPerCm ?: (density.density * NOMINAL_DPI_PER_DENSITY / CM_PER_INCH)
    val pitch = pitchCm ?: MINIMUM_PITCH_CM
    var smallKeys by remember { mutableStateOf(false) }
    val keys: @Composable (Modifier) -> Unit = { place ->
        KeyGrid(
            state = state,
            pixelsPerCm = pixelsPerCm,
            pitchCm = pitch,
            onKey = onKey,
            modifier = place,
            onTooSmall = { smallKeys = it },
        )
    }
    val inside = Modifier.safeDrawingPadding().padding(horizontal = 12.dp, vertical = GAP)
    // Screen readers say what the keyboard types into, also where there is no room for its name.
    val named = header.texts.firstOrNull { it.kind == HeaderText.Kind.NAME }?.let { name -> Modifier.semantics { paneTitle = name.text } } ?: Modifier
    Surface(
        modifier = (if (compact) modifier.fillMaxWidth() else modifier.fillMaxSize()).then(named),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (compact) {
            Column(modifier = Modifier.fillMaxWidth().then(inside), verticalArrangement = Arrangement.spacedBy(GAP)) {
                TextPreview(state.snapshot, lines = 1)
                KeyboardStatus(state.snapshot, smallKeys)
                keys(Modifier.weight(1f, fill = false).groupedKeysHeight(pitch * pixelsPerCm))
            }
            return@Surface
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize().then(inside)) {
            val question = openQuestion(state.snapshot)
            if (maxHeight < LOW_WINDOW && maxWidth > maxHeight) {
                val share = if (question == null) (sideShare * density.fontScale).coerceIn(sideShare, MAX_SIDE_SHARE) else MAX_SIDE_SHARE
                val plan = rememberTextPlan(header, question, (maxWidth - COLUMN_GAP) * share, maxHeight, pitchAbove = null)
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP)) {
                    KeyboardTexts(header, state.snapshot, smallKeys, plan, Modifier.weight(share).fillMaxHeight(), beside = true)
                    keys(Modifier.weight(1f - share).fillMaxHeight().padding(top = targetHeight() + GAP))
                }
            } else {
                val plan = rememberTextPlan(header, question, maxWidth, maxHeight, pitchAbove = with(density) { (pitch * pixelsPerCm).toFloat().toDp() })
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GAP)) {
                    KeyboardTexts(header, state.snapshot, smallKeys, plan, Modifier.fillMaxWidth().heightIn(max = plan.room), beside = false)
                    keys(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

/**
 * All that is not a key: above the keys, or [beside] them. While a question is open, only its
 * answer matters, so the name of the text field and *Speak* make room for it.
 */
@Composable
private fun KeyboardTexts(
    header: KeyboardHeader, snapshot: KeyboardSnapshot, smallKeys: Boolean, plan: TextPlan, modifier: Modifier, beside: Boolean,
) {
    val question = openQuestion(snapshot) != null
    val speak = header.speak.takeIf { !question }
    CompositionLocalProvider(LocalDensity provides plan.type) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(GAP)) {
            header.control(if (beside) Modifier else Modifier.startHalf())
            if (speak != null && !beside) {
                Row(horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP), verticalAlignment = Alignment.CenterVertically) {
                    HeaderTexts(plan, Modifier.weight(1f))
                    speak(Modifier.weight(1f))
                }
            } else {
                if (plan.texts.isNotEmpty()) HeaderTexts(plan, Modifier)
                speak?.invoke(Modifier)
            }
            TextPreview(snapshot, if (beside) Modifier.weight(1f) else Modifier, lines = if (beside) null else plan.sizes.lines)
            if (plan.sizes.state || question) KeyboardStatus(snapshot, smallKeys, lines = plan.stateLines)
        }
    }
}

@Composable
private fun HeaderTexts(plan: TextPlan, modifier: Modifier) {
    val place = if (plan.mostTexts == null) modifier else modifier.heightIn(max = plan.mostTexts).verticalScroll(rememberScrollState())
    Column(modifier = place, verticalArrangement = Arrangement.spacedBy(GAP)) {
        for (text in plan.texts) {
            if (text.kind == HeaderText.Kind.NAME) {
                // In half a phone's width, a word in very large type would be cut.
                ButtonLabel(text.text, Modifier.semantics { heading() }, text.style, maxLines = plan.nameLines, overflow = TextOverflow.Ellipsis)
            } else {
                Text(text = text.text, style = text.style, color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}

/**
 * How the texts fit into their [room].
 *
 * @property sizes what [KeyboardRoom] chose.
 * @property type the type size as a density for the texts; the phone's own where that fits.
 * @property texts those of the header that are shown.
 * @property nameLines the lines for the name of the text field.
 * @property stateLines the lines for the line of state.
 * @property mostTexts the height of [texts] where they do not fit; a finger can scroll them there.
 */
private class TextPlan(
    val room: Dp,
    val sizes: KeyboardRoom.Texts,
    val type: Density,
    val texts: List<HeaderText>,
    val nameLines: Int,
    val stateLines: Int,
    val mostTexts: Dp?,
)

/**
 * Measures what [header], the typed text and the line of state, or the open [question], need in a
 * column of [width], and fits them into their room.
 *
 * @param available the height for them; above the keys, the height for the keys as well.
 * @param pitchAbove the distance of the keys below the texts, or null when the texts stand beside them.
 */
@Composable
private fun rememberTextPlan(header: KeyboardHeader, question: String?, width: Dp, available: Dp, pitchAbove: Dp?): TextPlan {
    val beside = pitchAbove == null
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val type = MaterialTheme.typography
    val target = targetHeight()
    val speaks = header.speak != null && question == null
    return remember(header.texts, speaks, question, width, available, pitchAbove, density, type, target) {
        fun HeaderText.isShown(sizes: KeyboardRoom.Texts) = kind == HeaderText.Kind.PHRASE || sizes.labels && question == null
        val textWidth = if (speaks && !beside) (width - COLUMN_GAP) / 2 else width
        fun at(size: Float): Density = if (size == density.fontScale) density else Density(density.density, size)
        fun linesOf(text: String, style: TextStyle, width: Dp, size: Float): Int {
            val constraints = Constraints(maxWidth = with(density) { width.roundToPx() })
            return measurer.measure(text, style, constraints = constraints, density = at(size)).lineCount
        }
        fun textsHeight(sizes: KeyboardRoom.Texts, nameLines: Int): Dp = stacked(
            header.texts.filter { it.isShown(sizes) }.map {
                it.style.lineHeightIn(at(sizes.type)) *
                    if (it.kind == HeaderText.Kind.NAME) nameLines else linesOf(it.text, it.style, textWidth, sizes.type)
            },
        )
        fun height(sizes: KeyboardRoom.Texts, nameLines: Int = 1, stateLines: Int = 1): Dp {
            val control = oneLineButtonHeight(target, type, at(sizes.type))
            val ofTexts = textsHeight(sizes, nameLines)
            val state = question?.let { linesOf(it, type.titleMedium, width, sizes.type) } ?: if (sizes.state) stateLines else 0
            return ROUNDING + stacked(
                buildList {
                    add(control)
                    if (speaks && !beside) add(maxOf(control, ofTexts)) else add(ofTexts)
                    if (speaks && beside) add(control)
                    add(type.headlineSmall.lineHeightIn(at(sizes.type)) * sizes.lines + PREVIEW_PADDING * 2)
                    add(type.titleMedium.lineHeightIn(at(sizes.type)) * state)
                },
            )
        }
        val room = if (pitchAbove == null) available else {
            val least = height(KeyboardRoom.leastTexts(density.fontScale))
            val shared = available - GAP
            (shared - KeyboardRoom.forKeys(shared.value, pitchAbove.value, least.value).dp).coerceAtLeast(0.dp)
        }
        val sizes = KeyboardRoom.texts(room.value, density.fontScale, mostLines = if (beside) 1 else PREVIEW_LINES) { height(it).value }
        val stateLines = if (!beside) 1 else (SIDE_STATUS_LINES downTo 2).firstOrNull { height(sizes, nameLines = 1, it) <= room } ?: 1
        val texts = header.texts.filter { it.isShown(sizes) }
        val name = texts.firstOrNull { it.kind == HeaderText.Kind.NAME }
        val nameLines = if (name == null) 1 else {
            val wanted = linesOf(name.text, name.style, textWidth, sizes.type).coerceAtMost(if (beside) LABEL_LINES_BESIDE else LABEL_LINES)
            (wanted downTo 2).firstOrNull { height(sizes, it, stateLines) <= room } ?: 1
        }
        val missing = height(sizes) - room
        TextPlan(
            room = room,
            sizes = sizes,
            type = at(sizes.type),
            texts = texts,
            nameLines = nameLines,
            stateLines = stateLines,
            mostTexts = if (missing > 0.dp && texts.isNotEmpty()) (textsHeight(sizes, 1) - missing).coerceAtLeast(0.dp) else null,
        )
    }
}

/** The height of a column of parts with these [heights] and a gap between them. */
private fun stacked(heights: List<Dp>): Dp {
    val parts = heights.filter { it > 0.dp }
    return parts.fold(0.dp) { sum, part -> sum + part } + GAP * (parts.size - 1).coerceAtLeast(0)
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

/** Between the texts and what stands beside them. */
private val COLUMN_GAP = 12.dp

/** Texts are laid out in whole pixels, which can add up. */
private val ROUNDING = 2.dp

/** Beside the texts, a small phone held sideways has room for five keys in a row and three rows. */
private const val SIDE_SHARE = 0.3f
internal const val MAX_SIDE_SHARE = 0.45f

/** Lines for the name of the text field, which a web page can make long. */
private const val LABEL_LINES = 4
private const val LABEL_LINES_BESIDE = 2

/** Beside the keys the line of state is narrow, but may be longer than a line. */
private const val SIDE_STATUS_LINES = 3
