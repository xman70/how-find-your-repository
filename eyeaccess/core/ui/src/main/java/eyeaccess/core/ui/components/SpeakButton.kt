package eyeaccess.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eyeaccess.core.model.SpeechLanguage
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.SpeechVoices
import eyeaccess.core.ui.R

/**
 * Speaks [text] aloud in [language] with an on-device voice (ADR-041). When the phone has no
 * speech engine, or no voice for [language] that works without the internet, the button is
 * disabled and says why. Nothing that is spoken is stored.
 *
 * @param gazeId unique among the gaze targets on screen.
 */
@Composable
fun SpeakButton(
    text: String,
    language: SpeechLanguage,
    speech: SpeechOutput,
    gazeId: String,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.core_ui_speak),
) {
    val problem = speechProblem(speech, language)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DwellButton(
            onClick = { speech.speak(text, language) },
            gazeId = gazeId,
            enabled = problem == null && text.isNotBlank(),
            style = DwellButtonStyle.Secondary,
        ) {
            ButtonLabel(label)
        }
        if (problem != null) {
            Text(text = problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

/** Why [speech] cannot speak [language], for the person to read; null when it can, or has not answered yet. */
@Composable
fun speechProblem(speech: SpeechOutput, language: SpeechLanguage): String? {
    val voices by speech.voices.collectAsState()
    val current = voices
    return when {
        current is SpeechVoices.NoEngine -> stringResource(R.string.core_ui_speech_no_engine)
        current is SpeechVoices.Ready && language !in current.offline ->
            stringResource(R.string.core_ui_speech_no_voice, stringResource(language.nameRes()))
        else -> null
    }
}

/** The name of [this] language in the interface's language. */
fun SpeechLanguage.nameRes(): Int = when (this) {
    SpeechLanguage.ENGLISH -> R.string.core_ui_speech_language_en
    SpeechLanguage.GREEK -> R.string.core_ui_speech_language_el
}
