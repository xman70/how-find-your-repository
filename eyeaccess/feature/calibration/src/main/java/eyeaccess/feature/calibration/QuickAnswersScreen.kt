package eyeaccess.feature.calibration

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.gaze.PursuitDetector
import eyeaccess.core.engine.gaze.PursuitOrbit
import eyeaccess.core.engine.gaze.PursuitPanelLayout
import eyeaccess.core.engine.gaze.PursuitTarget
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.speech.VoiceChoice
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.FittedLabel
import eyeaccess.core.ui.components.speechProblem
import eyeaccess.core.ui.components.startHalf
import eyeaccess.core.ui.theme.targetHeight
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.PI
import kotlin.math.roundToInt

/** The four quick answers of the pursuit panel (ADR-040). */
enum class QuickAnswer { YES, NO, HELP, RECALIBRATE }

/** One turn of the circle takes this long (ADR-040). */
private const val ORBIT_PERIOD_NANOS = 3_000_000_000L

/** In portrait the answers get at least this share of the height, unless the screen's width is less. */
private const val PANEL_HEIGHT_SHARE = 0.52f

private val GAP = 8.dp
private val LARGEST_ANSWER_LABEL = 36.dp

/** The chosen answer. It does not follow the phone's font size: it is large already, and has to fit. */
private val CHOSEN_ANSWER_TYPE = 45.dp
private val CHOSEN_ANSWER_LINE = 52.dp

/** The title and the help get smaller in these steps where the phone's type size leaves no room. */
private const val TYPE_SCALE_STEP = 0.1f

/** The smallest type size that Android's own settings offer. */
private const val SMALLEST_TYPE_SCALE = 0.85f

/**
 * Quick answers (ADR-040): an experimental screen, off by default. Yes, No, Help and Recalibrate
 * move together round one circle; following one with the eyes selects it (pursuits), without a
 * calibration. Every answer also works by dwell and by touch. With reduced motion on, the answers
 * stand still and pursuits are off.
 *
 * Yes, No and Help show the word in large letters and speak it when speech is on; without a voice for
 * it the screen says so (ADR-041). Help does not call anyone. Recalibrate opens the calibration.
 *
 * The camera runs while this screen is shown (the caller asks for it). Nothing is stored.
 */
@Composable
fun QuickAnswersScreen(
    frames: StateFlow<GazeFrame?>,
    reducedMotion: Boolean,
    speech: SpeechOutput?,
    onRecalibrate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableStateOf<QuickAnswer?>(null) }
    val words = QuickAnswer.entries.associateWith { stringResource(it.labelRes()) }
    val recalibrate by rememberUpdatedState(onRecalibrate)
    val choose: (QuickAnswer) -> Unit = { answer ->
        if (answer == QuickAnswer.RECALIBRATE) {
            recalibrate()
        } else {
            shown = answer
            val word = words.getValue(answer)
            speech?.speak(word, VoiceChoice.languageOf(word))
        }
    }
    val currentChoose by rememberUpdatedState(choose)

    var panel by remember { mutableStateOf(IntSize.Zero) }
    val layout = remember(panel) { PursuitPanelLayout.of(panel.width.toFloat(), panel.height.toFloat()) }
    val orbits = remember(panel, layout) {
        if (layout == null) {
            emptyList()
        } else {
            QuickAnswer.entries.mapIndexed { index, answer ->
                PursuitTarget(
                    TargetId("quick.${answer.name}"),
                    PursuitOrbit(panel.width / 2f, panel.height / 2f, layout.radiusPx, ORBIT_PERIOD_NANOS, index * PI / 2.0),
                )
            }
        }
    }

    // The answers move with the screen's frames, timed by the clock that stamps camera frames.
    // The motion never ends, so it is declared as an infinite animation: an InfiniteAnimationPolicy
    // can then stop it, as the Compose test rule does, and the answers stand at their start.
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        while (true) {
            withInfiniteAnimationFrameNanos { now = System.nanoTime() }
        }
    }
    LaunchedEffect(orbits, reducedMotion) {
        if (reducedMotion || orbits.isEmpty()) return@LaunchedEffect
        val detector = PursuitDetector(orbits)
        frames.filterNotNull().collect { frame ->
            val selected = detector.onFrame(frame).selected ?: return@collect
            QuickAnswer.entries.firstOrNull { "quick.${it.name}" == selected.value }?.let { currentChoose(it) }
        }
    }

    // The help begins with what matters most: that Help calls no one, and, when speech is on but the
    // phone has no voice for the answers, that nobody will hear them. Settings says what can be done.
    val note = stringResource(R.string.quick_help_note)
    val silent = speech?.let { speechProblem(it, VoiceChoice.languageOf(words.getValue(QuickAnswer.HELP)), brief = true) }?.let { "$it." }
    val how = stringResource(if (reducedMotion) R.string.quick_help_still else R.string.quick_help_moving)
    val help = listOfNotNull(note, silent, how)
    val answer = shown?.let { words.getValue(it) }
    val texts: @Composable (Modifier, Modifier) -> Unit = { place, backPlace -> QuickTexts(answer, help, onBack, place, backPlace) }
    val answers: @Composable (Modifier) -> Unit = { place ->
        Box(modifier = place.onSizeChanged { panel = it }) {
            val answerWidth = layout?.answerWidthPx ?: 0f
            val answerHeight = layout?.answerHeightPx ?: 0f
            val answerSize = with(LocalDensity.current) { DpSize(answerWidth.toDp(), answerHeight.toDp()) }
            orbits.forEachIndexed { index, target ->
                val option = QuickAnswer.entries[index]
                DwellButton(
                    onClick = { choose(option) },
                    gazeId = target.id.value,
                    modifier = Modifier
                        .offset {
                            val point = target.orbit.positionAt(if (reducedMotion) 0L else now)
                            IntOffset((point.x - answerWidth / 2f).roundToInt(), (point.y - answerHeight / 2f).roundToInt())
                        }
                        .size(answerSize),
                    style = if (option == QuickAnswer.RECALIBRATE) DwellButtonStyle.Secondary else DwellButtonStyle.Primary,
                    contentPadding = PaddingValues(4.dp),
                ) {
                    FittedLabel(text = words.getValue(option), maxSize = LARGEST_ANSWER_LABEL)
                }
            }
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = GAP)) {
            val wide = maxWidth > maxHeight
            val textsHeight = maxHeight - minOf(maxWidth, maxHeight * PANEL_HEIGHT_SHARE) - GAP
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    texts(Modifier.weight(1f), Modifier)
                    // The gaze pause button is at the top right.
                    answers(Modifier.weight(1f).fillMaxHeight().padding(top = targetHeight() + GAP))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                    texts(Modifier.heightIn(max = textsHeight), Modifier.startHalf())
                    answers(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

/** Back, the title, the sentences of the [help] and the chosen answer. The answers beside or below them get their room first. */
@Composable
private fun QuickTexts(answer: String?, help: List<String>, onBack: () -> Unit, modifier: Modifier, backModifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(GAP)) {
        DwellButton(onClick = onBack, gazeId = "quick.back", modifier = backModifier, style = DwellButtonStyle.Secondary) {
            ButtonLabel(stringResource(R.string.quick_back))
        }
        // The answer stands at the bottom. Where there is no room for it below the help, the help also
        // has its place until there is an answer: all of the help can be read before the first one.
        Layout(
            content = { TitleAndHelp(help, answered = answer != null); ChosenAnswer(answer) },
            modifier = Modifier.weight(1f, fill = false),
        ) { parts, constraints ->
            val (text, chosen) = parts.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            val height = (text.height + GAP.roundToPx() + chosen.height).coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(constraints.maxWidth, height) {
                text.place(0, 0)
                chosen.place(0, height - chosen.height)
            }
        }
    }
}

/**
 * The chosen answer, in large type for the person's communication partner, and a live region for a
 * screen reader. Before any answer it says so in words, so that a screen reader never focuses an
 * element with nothing to read (TP-A11Y-01).
 */
@Composable
private fun ChosenAnswer(answer: String?) {
    val noAnswer = stringResource(R.string.quick_answer_none)
    Text(
        text = answer.orEmpty(),
        modifier = Modifier.fillMaxWidth().semantics {
            liveRegion = LiveRegionMode.Assertive
            if (answer == null) contentDescription = noAnswer
        },
        fontSize = with(LocalDensity.current) { CHOSEN_ANSWER_TYPE.toSp() },
        lineHeight = with(LocalDensity.current) { CHOSEN_ANSWER_LINE.toSp() },
        style = MaterialTheme.typography.displayMedium,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

/**
 * The title and the sentences of the [help], the most important first, in the phone's type size, or
 * in smaller type where they would otherwise not be whole: nothing should be left that only a finger
 * can scroll to. Once an answer is shown ([answered]), only the sentences stay that are whole above
 * it, at least the first one, and nothing else on the screen moves.
 */
@Composable
private fun TitleAndHelp(help: List<String>, answered: Boolean) {
    val title = stringResource(R.string.quick_title)
    val titleStyle = MaterialTheme.typography.titleLarge
    val helpStyle = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val phone = LocalDensity.current
    BoxWithConstraints {
        val room = constraints
        val aboveAnswer = room.maxHeight - with(phone) { GAP.roundToPx() + CHOSEN_ANSWER_LINE.roundToPx() }
        val (density, kept) = remember(title, help, titleStyle, helpStyle, measurer, phone, room) {
            fun fits(sentences: Int, density: Density, height: Int): Boolean {
                val heights = listOf(title to titleStyle, help.take(sentences).joinToString(" ") to helpStyle).sumOf { (text, style) ->
                    measurer.measure(text, style, constraints = Constraints(maxWidth = room.maxWidth), density = density).size.height
                }
                return heights + with(density) { GAP.roundToPx() } <= height
            }
            val smallest = if (phone.fontScale <= SMALLEST_TYPE_SCALE) phone else Density(phone.density, SMALLEST_TYPE_SCALE)
            val sizes = generateSequence(phone.fontScale) { it - TYPE_SCALE_STEP }.takeWhile { it > SMALLEST_TYPE_SCALE }
                .map { if (it == phone.fontScale) phone else Density(phone.density, it) }.toList() + smallest
            val firstWhole = sizes.filter { fits(1, it, aboveAnswer) }
            val chosen = firstWhole.firstOrNull { fits(help.size, it, room.maxHeight) } ?: firstWhole.firstOrNull() ?: smallest
            chosen to ((help.size downTo 1).firstOrNull { fits(it, chosen, aboveAnswer) } ?: 1)
        }
        val place = if (kept < help.size) Modifier.heightIn(min = with(phone) { aboveAnswer.toDp() }) else Modifier
        CompositionLocalProvider(LocalDensity provides density) {
            Column(modifier = place.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GAP)) {
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = titleStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = help.take(if (answered) kept else help.size).joinToString(" "),
                    style = helpStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

private fun QuickAnswer.labelRes(): Int = when (this) {
    QuickAnswer.YES -> R.string.quick_yes
    QuickAnswer.NO -> R.string.quick_no
    QuickAnswer.HELP -> R.string.quick_help
    QuickAnswer.RECALIBRATE -> R.string.quick_recalibrate
}
