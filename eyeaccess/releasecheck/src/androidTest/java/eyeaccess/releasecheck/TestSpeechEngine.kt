package eyeaccess.releasecheck

import android.content.Context
import android.media.AudioFormat
import android.os.Process
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import java.io.File
import java.util.Locale

/**
 * A speech engine for [SpeechTest], because the emulators have none with a voice that works without
 * the internet. Android and EyeAccess treat it like any other engine. Instead of speaking, it writes
 * down which text it got and for which voice.
 *
 * It offers one English voice that needs the internet, and one voice each for English and Greek that
 * does not. Of those two, the ones that the test has not [install]ed are announced as not installed,
 * as real engines do with voices that the owner can download.
 */
class TestSpeechEngine : TextToSpeechService() {

    override fun onGetVoices(): List<Voice> {
        val installed = installedVoices(this)
        fun offline(name: String, locale: Locale): Voice {
            val features = if (name in installed) emptySet() else setOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            return Voice(name, locale, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, features)
        }
        return listOf(
            Voice(NETWORK_VOICE, Locale.US, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_NORMAL, true, emptySet()),
            offline(ENGLISH_VOICE, Locale.US),
            offline(GREEK_VOICE, Locale.forLanguageTag("el-GR")),
        )
    }

    override fun onIsValidVoiceName(voiceName: String?): Int =
        if (onGetVoices().any { it.name == voiceName }) TextToSpeech.SUCCESS else TextToSpeech.ERROR

    override fun onLoadVoice(voiceName: String?): Int = onIsValidVoiceName(voiceName)

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int =
        if (lang == "eng" || lang == "ell") TextToSpeech.LANG_AVAILABLE else TextToSpeech.LANG_NOT_SUPPORTED

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int = onIsLanguageAvailable(lang, country, variant)

    override fun onGetLanguage(): Array<String> = arrayOf("eng", "USA", "")

    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        File(filesDir, SPOKEN).appendText("${Process.myPid()}\t${request.voiceName}\t${request.charSequenceText}\n")
        // A tenth of a second of silence.
        callback.start(SAMPLES_PER_SECOND, AudioFormat.ENCODING_PCM_16BIT, 1)
        val silence = ByteArray(minOf(SAMPLES_PER_SECOND / 10 * 2, callback.maxBufferSize))
        callback.audioAvailable(silence, 0, silence.size)
        callback.done()
    }

    override fun onStop() = Unit

    /** One text that the engine was asked to speak, with [voice], in the process [process]. */
    internal data class Spoken(val process: Int, val voice: String, val text: String)

    internal companion object {
        const val NETWORK_VOICE = "english-that-needs-the-internet"
        const val ENGLISH_VOICE = "english"
        const val GREEK_VOICE = "greek"

        /** The name of the engine's process; see the test's manifest. */
        fun processName(context: Context) = "${context.packageName}:speech"

        /** Forgets everything spoken, and leaves only [voices] installed. */
        fun prepare(context: Context, vararg voices: String) {
            File(context.filesDir, SPOKEN).delete()
            File(context.filesDir, INSTALLED).writeText(voices.joinToString("\n"))
        }

        fun install(context: Context, voice: String) = File(context.filesDir, INSTALLED).appendText("\n$voice")

        fun spoken(context: Context): List<Spoken> {
            val file = File(context.filesDir, SPOKEN)
            if (!file.exists()) return emptyList()
            return file.readLines().map { line -> line.split('\t').let { Spoken(it[0].toInt(), it[1], it[2]) } }
        }

        private fun installedVoices(context: Context): List<String> =
            File(context.filesDir, INSTALLED).takeIf { it.exists() }?.readLines().orEmpty()

        private const val SPOKEN = "spoken-by-the-test-engine"
        private const val INSTALLED = "voices-of-the-test-engine"
        private const val SAMPLES_PER_SECOND = 16_000
    }
}
