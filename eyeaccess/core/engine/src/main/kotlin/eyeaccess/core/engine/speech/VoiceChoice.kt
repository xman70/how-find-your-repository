package eyeaccess.core.engine.speech

import eyeaccess.core.model.SpeechLanguage
import java.util.Locale
import java.util.MissingResourceException

/** What EyeAccess needs to know about one voice of the speech engine (ADR-041). */
data class VoiceInfo(
    val name: String,
    val languageCode: String,
    val networkRequired: Boolean,
    val installed: Boolean,
    val quality: Int,
)

/** Chooses the voice and the language to speak with (ADR-041). Pure. */
object VoiceChoice {

    /** Whether [voice] can speak without a network connection and is installed. */
    fun isOffline(voice: VoiceInfo): Boolean = !voice.networkRequired && voice.installed

    /** The best installed, offline voice for [language], or null when there is none. */
    fun choose(voices: Collection<VoiceInfo>, language: SpeechLanguage): VoiceInfo? =
        voices
            .filter { threeLetters(it.languageCode) == threeLetters(language.languageCode) && isOffline(it) }
            .sortedWith(compareByDescending<VoiceInfo> { it.quality }.thenBy { it.name })
            .firstOrNull()

    /**
     * A language code with three letters. Android's interface for speech engines names languages with
     * three ("ell") and most engines name those of their voices with two ("el"); both are the same.
     */
    private fun threeLetters(code: String): String = try {
        Locale.forLanguageTag(code).isO3Language
    } catch (_: MissingResourceException) {
        code
    }

    /** The languages that have an installed, offline voice. */
    fun offlineLanguages(voices: Collection<VoiceInfo>): Set<SpeechLanguage> =
        SpeechLanguage.entries.filter { choose(voices, it) != null }.toSet()

    /**
     * The language of [text]: Greek when it holds a Greek letter, otherwise English. Used where
     * the text's language is not known, such as the links of a web page.
     */
    fun languageOf(text: String): SpeechLanguage =
        if (text.any { it in '\u0370'..'\u03FF' || it in '\u1F00'..'\u1FFF' }) SpeechLanguage.GREEK else SpeechLanguage.ENGLISH
}
