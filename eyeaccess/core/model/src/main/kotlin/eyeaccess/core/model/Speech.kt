package eyeaccess.core.model

import kotlinx.coroutines.flow.StateFlow

/** The languages EyeAccess speaks: those of its interface and its keyboard (ADR-041). */
enum class SpeechLanguage(val languageCode: String) {
    ENGLISH("en"),
    GREEK("el"),
}

/** What the speech engine on the phone offers EyeAccess. */
sealed interface SpeechVoices {
    /** The engine has not answered yet. */
    data object Checking : SpeechVoices

    /** No speech engine is installed or it failed to start. */
    data object NoEngine : SpeechVoices

    /** The languages that have an installed voice that works without a network connection. */
    data class Ready(val offline: Set<SpeechLanguage>) : SpeechVoices
}

/**
 * Speech output (ADR-041). It speaks with an installed, on-device voice only, so the text never
 * needs a network connection, and it stores nothing of what it speaks. The speech engine is
 * another app that the person chooses in Android's settings.
 */
interface SpeechOutput {

    val voices: StateFlow<SpeechVoices>

    /**
     * Speaks [text] in [language], replacing anything still being spoken. Does nothing when
     * [language] has no offline voice; [voices] says so. A request made before the engine has
     * answered is spoken once it has, if a voice exists.
     */
    fun speak(text: String, language: SpeechLanguage)

    /** Stops speaking at once. */
    fun stop()
}
