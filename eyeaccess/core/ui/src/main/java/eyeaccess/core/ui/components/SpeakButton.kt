package eyeaccess.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eyeaccess.core.model.SpeechLanguage
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.SpeechVoices
import eyeaccess.core.ui.R
import eyeaccess.core.ui.theme.targetHeight

/**
 * Speaks [text] aloud in [language] with an on-device voice (ADR-041). When the phone has no
 * speech engine, or no voice for [language] that works without the internet, the button is
 * disabled and says why. Nothing that is spoken is stored.
 *
 * @param gazeId unique among the gaze targets on screen.
 * @param brief for a place that must keep its size, such as the gaze keyboard, where a longer note
 *   would take the room of the keys: the button fills its width, and where it cannot speak a few
 *   words stand in its place. *Settings* gives the whole reason.
 */
@Composable
fun SpeakButton(
    text: String,
    language: SpeechLanguage,
    speech: SpeechOutput,
    gazeId: String,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.core_ui_speak),
    brief: Boolean = false,
) {
    if (brief) {
        val reason = speechProblem(speech, language, brief = true)
        if (reason == null) {
            DwellButton(
                onClick = { speech.speak(text, language) },
                gazeId = gazeId,
                modifier = modifier.fillMaxWidth(),
                enabled = text.isNotBlank(),
                style = DwellButtonStyle.Secondary,
            ) {
                ButtonLabel(label)
            }
        } else {
            val type = MaterialTheme.typography.bodyMedium
            FittedLabel(
                text = reason,
                maxSize = with(LocalDensity.current) { type.fontSize.toDp() },
                modifier = modifier.fillMaxWidth().height(oneLineButtonHeight(targetHeight(), MaterialTheme.typography, LocalDensity.current)),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        return
    }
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

/**
 * Why [speech] cannot speak [language], for the person to read, with what can be done about it, or
 * in a few words if [brief]; null when it can, or has not answered yet.
 */
@Composable
fun speechProblem(speech: SpeechOutput, language: SpeechLanguage, brief: Boolean = false): String? {
    val voices by speech.voices.collectAsState()
    val current = voices
    return when {
        current is SpeechVoices.NoEngine ->
            stringResource(if (brief) R.string.core_ui_speech_no_engine_brief else R.string.core_ui_speech_no_engine)
        current is SpeechVoices.Ready && language !in current.offline ->
            stringResource(if (brief) R.string.core_ui_speech_no_voice_brief else R.string.core_ui_speech_no_voice, stringResource(language.nameRes()))
        else -> null
    }
}

/** The name of [this] language in the interface's language. */
fun SpeechLanguage.nameRes(): Int = when (this) {
    SpeechLanguage.ENGLISH -> R.string.core_ui_speech_language_en
    SpeechLanguage.GREEK -> R.string.core_ui_speech_language_el
}
