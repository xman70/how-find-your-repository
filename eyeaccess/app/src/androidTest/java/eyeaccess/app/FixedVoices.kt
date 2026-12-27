package eyeaccess.app

import eyeaccess.core.model.SpeechLanguage
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.SpeechVoices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Speech output for tests of layouts: it always reports the same [voices] and says nothing. */
internal class FixedVoices private constructor(private val name: String, reported: SpeechVoices) : SpeechOutput {

    override val voices: StateFlow<SpeechVoices> = MutableStateFlow(reported)

    override fun speak(text: String, language: SpeechLanguage) = Unit

    override fun stop() = Unit

    override fun toString(): String = name

    companion object {
        val EVERY_LANGUAGE = FixedVoices("with voices", SpeechVoices.Ready(SpeechLanguage.entries.toSet()))
        val NO_LANGUAGE = FixedVoices("without a voice", SpeechVoices.Ready(emptySet()))
        val NO_ENGINE = FixedVoices("without an engine", SpeechVoices.NoEngine)
    }
}
