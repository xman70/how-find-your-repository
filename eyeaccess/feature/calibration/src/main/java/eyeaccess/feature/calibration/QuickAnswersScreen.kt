package eyeaccess.feature.calibration

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt

/** The four quick answers of the pursuit panel (ADR-040). */
enum class QuickAnswer { YES, NO, HELP, RECALIBRATE }

/** One turn of the circle takes this long (ADR-040). */
private const val ORBIT_PERIOD_NANOS = 3_000_000_000L

/** The circle's radius as a share of the panel's shorter side. */
private const val ORBIT_RADIUS_SHARE = 0.3f

/** The size of each answer as a share of the panel's shorter side. */
private const val ANSWER_SIZE_SHARE = 0.26f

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

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DwellButton(onClick = onBack, gazeId = "quick.back", style = DwellButtonStyle.Secondary) {
                Text(stringResource(R.string.quick_back))
            }
            Text(
                text = stringResource(R.string.quick_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(if (reducedMotion) R.string.quick_help_still else R.string.quick_help_moving) +
                    " " + stringResource(R.string.quick_help_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            // The chosen answer, in large type for the person's communication partner, and a live
            // region for a screen reader. Before any answer it says so in words, so that a screen
            // reader never focuses an element with nothing to read (TP-A11Y-01).
            val answer = shown
            val noAnswer = stringResource(R.string.quick_answer_none)
            Text(
                text = if (answer == null) "" else words.getValue(answer),
                modifier = Modifier.fillMaxWidth().semantics {
                    liveRegion = LiveRegionMode.Assertive
                    if (answer == null) contentDescription = noAnswer
                },
                style = MaterialTheme.typography.displayMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth().onSizeChanged { panel = it }) {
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
                    ) {
                        Text(text = words.getValue(option), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                }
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
