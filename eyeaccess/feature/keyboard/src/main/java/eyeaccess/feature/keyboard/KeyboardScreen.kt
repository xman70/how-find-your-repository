package eyeaccess.feature.keyboard

import eyeaccess.core.engine.speech.VoiceChoice
import eyeaccess.core.ui.components.SpeakButton
import eyeaccess.core.model.SpeechOutput
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardOutcome
import eyeaccess.core.model.CM_PER_INCH
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextEntryResult
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle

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
) {
    val state = rememberKeyboardState(
        key = request,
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
    ) {
        DwellButton(onClick = { select(Key.Cancel) }, gazeId = "keyboard.cancel", style = DwellButtonStyle.Secondary) {
            Text(stringResource(R.string.keyboard_cancel))
        }
        Text(
            text = request.label,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        // Optional speech (ADR-041), never for a password. The text goes only to the speech
        // engine and is not kept.
        if (speech != null && request.kind != TextFieldKind.PASSWORD) {
            val text = state.snapshot.visibleText
            SpeakButton(text = text, language = VoiceChoice.languageOf(text), speech = speech, gazeId = "keyboard.speak")
        }
    }
}

/**
 * The keyboard's layout, shared by [KeyboardScreen] and the typing test: [header] (the top left
 * is kept for the header's first target; the gaze pause button sits at the top right), the
 * typed text, the status line, and the keys in all the space that is left.
 */
@Composable
internal fun KeyboardPanel(
    state: KeyboardState,
    screen: ScreenGeometry?,
    pitchCm: Double?,
    onKey: (Key) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    // The window's measured density when the gaze root has published it; otherwise the nominal
    // density, which can differ from the physical one by a few per cent.
    val pixelsPerCm = screen?.pixelsPerCm ?: (density * NOMINAL_DPI_PER_DENSITY / CM_PER_INCH)
    var tooSmall by remember { mutableStateOf(false) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            header()
            TextPreview(state.snapshot)
            KeyboardStatus(state.snapshot)
            if (tooSmall) {
                Text(
                    text = stringResource(R.string.keyboard_small_area),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            KeyGrid(
                state = state,
                pixelsPerCm = pixelsPerCm,
                pitchCm = pitchCm ?: MINIMUM_PITCH_CM,
                onKey = onKey,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onTooSmall = { tooSmall = it },
            )
        }
    }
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
