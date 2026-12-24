package eyeaccess.feature.keyboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardOutcome
import eyeaccess.core.engine.keyboard.TrialResult
import eyeaccess.core.engine.keyboard.TypingTrial
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.DwellOption
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.startHalf
import java.util.Locale

/**
 * The typing test for the typing pilot TP-UX-02 (docs/PILOT_PROTOCOL.md). The participant copies
 * each phrase of a block with the gaze keyboard; for each phrase the screen measures words per
 * minute, selections per character (KSPC), the MSD error rate and the corrections, and shows them
 * at the end of the block for the experimenter to write down.
 *
 * Nothing is stored or sent: the typed text lives in the keyboard's memory only while a phrase is
 * typed, the results hold no text, and both are gone when the screen closes (ADR-015). Phrases
 * are typed in a search-type field, so no capital is added at the start and no measure depends on
 * the Shift key.
 *
 * @param pitchCm the validated target pitch of the eye-gaze calibration, or null without one; the
 *   keys then use the smallest pitch, and the menu says so.
 * @param headControl whether head control moves the pointer (ADR-037). The caller then passes no
 *   [pitchCm], because the calibration measured the eyes, and the menu says why the keys use the
 *   smallest pitch.
 */
@Composable
fun TypingTestScreen(
    wordLists: WordLists?,
    screen: ScreenGeometry?,
    pitchCm: Double?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    headControl: Boolean = false,
) {
    var stage by remember { mutableStateOf<TypingStage>(TypingStage.Menu) }
    val appLanguage = appKeyboardLanguage()
    var language by remember { mutableStateOf(appLanguage) }

    // One handler, always composed (BackHandler's guidance): outside the menu, the system Back
    // does what the screen's own Back target does.
    BackHandler(enabled = stage != TypingStage.Menu) {
        when (val current = stage) {
            is TypingStage.Running -> stage = TypingStage.Confirm(current.session)
            is TypingStage.Confirm -> {
                current.session.restartPhrase()
                stage = TypingStage.Running(current.session)
            }
            is TypingStage.Results -> stage = TypingStage.Menu
            TypingStage.Menu -> Unit
        }
    }

    when (val current = stage) {
        TypingStage.Menu -> TypingMenu(
            language = language,
            calibrated = pitchCm != null,
            headControl = headControl,
            onLanguage = { language = it },
            onStart = { block -> stage = TypingStage.Running(TypingSession(language, block, wordLists)) },
            onBack = onBack,
            modifier = modifier,
        )

        is TypingStage.Running -> {
            val session = current.session
            KeepSuggestionsCurrent(session.keyboard, wordLists)
            KeyboardPanel(
                state = session.keyboard,
                screen = screen,
                pitchCm = pitchCm,
                onKey = { key -> if (session.select(key, System.nanoTime())) stage = TypingStage.Results(session) },
                modifier = modifier,
                // The phrase to copy has to be seen whole.
                sideShare = MAX_SIDE_SHARE,
            ) { besideKeys ->
                DwellButton(
                    onClick = { stage = TypingStage.Confirm(session) },
                    gazeId = "typing.end",
                    modifier = if (besideKeys) Modifier else Modifier.startHalf(),
                    style = DwellButtonStyle.Secondary,
                ) {
                    ButtonLabel(stringResource(R.string.typing_end))
                }
                Text(
                    text = stringResource(R.string.typing_progress, session.index + 1, session.phrases.size) +
                        " · " + stringResource(R.string.typing_copy),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = session.phrases[session.index],
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        is TypingStage.Confirm -> {
            val session = current.session
            val resume = {
                session.restartPhrase()
                stage = TypingStage.Running(session)
            }
            EyeAccessScreen(title = stringResource(R.string.typing_confirm_title), modifier = modifier, onBack = resume) {
                Text(stringResource(R.string.typing_confirm_body), style = MaterialTheme.typography.bodyLarge)
                DwellButton(
                    onClick = { stage = TypingStage.Results(session) },
                    gazeId = "typing.confirm.end",
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ButtonLabel(stringResource(R.string.typing_end))
                }
                DwellButton(
                    onClick = resume,
                    gazeId = "typing.confirm.continue",
                    modifier = Modifier.fillMaxWidth(),
                    style = DwellButtonStyle.Secondary,
                ) {
                    ButtonLabel(stringResource(R.string.typing_continue))
                }
            }
        }

        is TypingStage.Results -> TypingResults(
            results = current.session.results,
            onMenu = { stage = TypingStage.Menu },
            modifier = modifier,
        )
    }
}

@Composable
private fun TypingMenu(
    language: KeyboardLanguage,
    calibrated: Boolean,
    headControl: Boolean,
    onLanguage: (KeyboardLanguage) -> Unit,
    onStart: (TypingPhrases.Block) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EyeAccessScreen(title = stringResource(R.string.typing_title), modifier = modifier, onBack = onBack) {
        Text(stringResource(R.string.typing_intro), style = MaterialTheme.typography.bodyLarge)
        if (headControl) {
            Text(stringResource(R.string.typing_head_control), style = MaterialTheme.typography.bodyLarge)
        } else if (!calibrated) {
            Text(stringResource(R.string.typing_no_calibration), style = MaterialTheme.typography.bodyLarge)
        }
        Column(modifier = Modifier.selectableGroup()) {
            DwellOption(
                selected = language == KeyboardLanguage.ENGLISH,
                onSelect = { onLanguage(KeyboardLanguage.ENGLISH) },
                label = stringResource(R.string.typing_language_english),
                gazeId = "typing.language.ENGLISH",
            )
            DwellOption(
                selected = language == KeyboardLanguage.GREEK,
                onSelect = { onLanguage(KeyboardLanguage.GREEK) },
                label = stringResource(R.string.typing_language_greek),
                gazeId = "typing.language.GREEK",
            )
        }
        TypingPhrases.Block.entries.forEach { block ->
            val count = TypingPhrases.phrases(language, block).size
            DwellButton(onClick = { onStart(block) }, gazeId = "typing.block.${block.name}", modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(
                    if (block == TypingPhrases.Block.PRACTICE) {
                        pluralStringResource(R.plurals.typing_practice, count, count)
                    } else {
                        pluralStringResource(R.plurals.typing_block, count, block.number, count)
                    },
                )
            }
        }
    }
}

@Composable
private fun TypingResults(results: List<TrialResult>, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val notMeasured = stringResource(R.string.typing_not_measured)
    EyeAccessScreen(title = stringResource(R.string.typing_results_title), modifier = modifier, onBack = onMenu) {
        Text(stringResource(R.string.typing_results_intro), style = MaterialTheme.typography.bodyLarge)
        if (results.isEmpty()) {
            Text(stringResource(R.string.typing_results_none), style = MaterialTheme.typography.bodyLarge)
        } else {
            results.forEachIndexed { i, r ->
                Text(
                    stringResource(
                        R.string.typing_result_phrase,
                        i + 1,
                        decimal(r.wordsPerMinute, notMeasured),
                        decimal(r.keystrokesPerCharacter, notMeasured),
                        percent(r.msdErrorRate, notMeasured),
                        r.corrections,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Text(
                stringResource(
                    R.string.typing_result_summary,
                    results.size,
                    decimal(results.mapNotNull { it.wordsPerMinute }.meanOrNull(), notMeasured),
                    decimal(results.mapNotNull { it.keystrokesPerCharacter }.meanOrNull(), notMeasured),
                    percent(results.mapNotNull { it.msdErrorRate }.meanOrNull(), notMeasured),
                ),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        DwellButton(onClick = onMenu, gazeId = "typing.results.menu", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.typing_back_to_menu))
        }
    }
}

private sealed interface TypingStage {
    data object Menu : TypingStage
    class Running(val session: TypingSession) : TypingStage
    class Confirm(val session: TypingSession) : TypingStage
    class Results(val session: TypingSession) : TypingStage
}

/**
 * One block in progress: the phrase being typed, its keyboard and its measures, and the results
 * of the phrases finished so far.
 */
private class TypingSession(
    private val language: KeyboardLanguage,
    block: TypingPhrases.Block,
    private val wordLists: WordLists?,
) {
    val phrases: List<String> = TypingPhrases.phrases(language, block)
    val results = mutableStateListOf<TrialResult>()

    var index by mutableIntStateOf(0)
        private set
    var keyboard by mutableStateOf(newKeyboard())
        private set
    private var trial = TypingTrial(phrases[0])

    /** Passes [key] to the keyboard and records it. Returns true when the block is finished. */
    fun select(key: Key, nanos: Long): Boolean {
        val changesBefore = keyboard.textChanges
        when (val outcome = keyboard.select(key)) {
            is KeyboardOutcome.Finished -> {
                // Done ends the phrase and is not counted (TypingTrial).
                results += trial.result(outcome.text)
                if (index + 1 >= phrases.size) return true
                index++
                restartPhrase()
            }
            KeyboardOutcome.Ignored -> Unit
            KeyboardOutcome.Continue, KeyboardOutcome.Cancelled -> trial.onSelection(
                nanos = nanos,
                changedText = keyboard.textChanges != changesBefore,
                correction = key == Key.Backspace || key == Key.ConfirmClear,
            )
        }
        return false
    }

    /** Starts the current phrase again with an empty field and fresh measures. */
    fun restartPhrase() {
        keyboard = newKeyboard()
        trial = TypingTrial(phrases[index])
    }

    private fun newKeyboard(): KeyboardState =
        newKeyboardState(TextFieldKind.SEARCH, initialText = "", maxLength = MAX_LENGTH, language = language, wordLists = wordLists)

    private companion object {
        const val MAX_LENGTH = 200
    }
}

private fun List<Double>.meanOrNull(): Double? = if (isEmpty()) null else average()

private fun decimal(value: Double?, notMeasured: String): String =
    value?.let { String.format(Locale.ROOT, "%.2f", it) } ?: notMeasured

private fun percent(value: Double?, notMeasured: String): String =
    value?.let { String.format(Locale.ROOT, "%.1f %%", it * 100.0) } ?: notMeasured
