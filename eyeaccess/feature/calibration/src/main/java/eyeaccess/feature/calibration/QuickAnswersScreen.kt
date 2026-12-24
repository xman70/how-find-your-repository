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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.gaze.PursuitDetector
import eyeaccess.core.engine.gaze.PursuitOrbit
import eyeaccess.core.engine.gaze.PursuitTarget
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.speech.VoiceChoice
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.FittedLabel
import eyeaccess.core.ui.theme.targetHeight
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt

/** The four quick answers of the pursuit panel (ADR-040). */
enum class QuickAnswer { YES, NO, HELP, RECALIBRATE }

/** One turn of the circle takes this long (ADR-040). */
private const val ORBIT_PERIOD_NANOS = 3_000_000_000L

/** The circle's radius as a share of the panel's shorter side; the answers then reach its edge. */
private const val ORBIT_RADIUS_SHARE = 0.34f

/**
 * The size of each answer as a share of the panel's shorter side. Two neighbours never touch while
 * they turn: their distance along the wider axis is never less than [ORBIT_RADIUS_SHARE].
 */
private const val ANSWER_SIZE_SHARE = 0.32f

/** In portrait the answers get at least this share of the height, unless the screen's width is less. */
private const val PANEL_HEIGHT_SHARE = 0.52f

private val GAP = 8.dp
private val LARGEST_ANSWER_LABEL = 36.dp

/** The chosen answer. It does not follow the phone's font size: it is large already, and has to fit. */
private val CHOSEN_ANSWER_TYPE = 45.dp
private val CHOSEN_ANSWER_LINE = 52.dp

/**
 * Quick answers (ADR-040): an experimental screen, off by default. Yes, No, Help and Recalibrate
 * move together round one circle; following one with the eyes selects it (pursuits), without a
 * calibration. Every answer also works by dwell and by touch. With reduced motion on, the answers
 * stand still and pursuits are off.
 *
 * Yes, No and Help show the word in large letters and speak it when speech is on. Help does not
 * call anyone. Recalibrate opens the calibration.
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
    val orbits = remember(panel) {
        if (panel.width <= 0 || panel.height <= 0) {
            emptyList()
        } else {
            val radius = ORBIT_RADIUS_SHARE * min(panel.width, panel.height)
            QuickAnswer.entries.mapIndexed { index, answer ->
                PursuitTarget(
                    TargetId("quick.${answer.name}"),
                    PursuitOrbit(panel.width / 2f, panel.height / 2f, radius, ORBIT_PERIOD_NANOS, index * PI / 2.0),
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

    // The note comes first: where the help has to scroll, the note is what everyone must see.
    val help = stringResource(R.string.quick_help_note) + " " +
        stringResource(if (reducedMotion) R.string.quick_help_still else R.string.quick_help_moving)
    val answer = shown?.let { words.getValue(it) }
    val texts: @Composable (Modifier) -> Unit = { place -> QuickTexts(answer, help, onBack, place) }
    val answers: @Composable (Modifier) -> Unit = { place ->
        Box(modifier = place.onSizeChanged { panel = it }) {
            val sizePx = ANSWER_SIZE_SHARE * min(panel.width, panel.height)
            val sizeDp = with(LocalDensity.current) { sizePx.toDp() }
            orbits.forEachIndexed { index, target ->
                val option = QuickAnswer.entries[index]
                DwellButton(
                    onClick = { choose(option) },
                    gazeId = target.id.value,
                    modifier = Modifier
                        .offset {
                            val point = target.orbit.positionAt(if (reducedMotion) 0L else now)
                            IntOffset((point.x - sizePx / 2f).roundToInt(), (point.y - sizePx / 2f).roundToInt())
                        }
                        .size(sizeDp),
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
                    texts(Modifier.weight(1f))
                    // The gaze pause button is at the top right.
                    answers(Modifier.weight(1f).fillMaxHeight().padding(top = targetHeight() + GAP))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                    texts(Modifier.heightIn(max = textsHeight))
                    answers(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

/**
 * Back, the title, the help and the chosen answer. The answers beside or below them get their room
 * first, so on a small screen or with large type the help scrolls, by touch.
 */
@Composable
private fun QuickTexts(answer: String?, help: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onBackground
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(GAP)) {
        DwellButton(onClick = onBack, gazeId = "quick.back", style = DwellButtonStyle.Secondary) {
            Text(stringResource(R.string.quick_back))
        }
        Text(
            text = stringResource(R.string.quick_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = color,
        )
        Text(
            text = help,
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            style = MaterialTheme.typography.bodyMedium,
            color = color,
        )
        // The chosen answer, in large type for the person's communication partner, and a live
        // region for a screen reader. Before any answer it says so in words, so that a screen
        // reader never focuses an element with nothing to read (TP-A11Y-01).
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
            color = color,
        )
    }
}

private fun QuickAnswer.labelRes(): Int = when (this) {
    QuickAnswer.YES -> R.string.quick_yes
    QuickAnswer.NO -> R.string.quick_no
    QuickAnswer.HELP -> R.string.quick_help
    QuickAnswer.RECALIBRATE -> R.string.quick_recalibrate
}
