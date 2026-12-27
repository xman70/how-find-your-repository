package eyeaccess.app.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import eyeaccess.core.engine.speech.SpeechChunks
import eyeaccess.core.engine.speech.SpeechEngine
import eyeaccess.core.engine.speech.VoiceInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One connection to the speech engine chosen in Android's settings, over Android's TextToSpeech
 * (ADR-041). SpeechSession decides what is spoken, with which voice, and when a new connection is
 * needed: once the engine's process has ended, this one returns errors for good.
 *
 * The text goes to the engine, which is another app; EyeAccess keeps no copy and logs nothing.
 * Utterance identifiers are counters, never text. Android 11 and later let EyeAccess see the engines
 * through the TTS_SERVICE query in the manifest.
 */
class AndroidSpeechEngine(context: Context) : SpeechEngine {

    private val answer = CompletableDeferred<Int>()
    private val tts = TextToSpeech(context.applicationContext) { status -> answer.complete(status) }
    private val chosenEngine: String? = tts.defaultEngine
    private var byName: Map<String, Voice> = emptyMap()
    private var utterances = 0

    override suspend fun connect(): Boolean = answer.await() == TextToSpeech.SUCCESS

    /** Null without a connection, and also when another engine has been chosen since it was made. */
    override suspend fun voices(): List<VoiceInfo>? {
        // Another app answers, some with hundreds of voices, so the main thread does not wait for it.
        val found: List<Voice> = withContext(Dispatchers.IO) {
            if (tts.defaultEngine == chosenEngine) tts.voices?.toList() else null
        } ?: return null
        byName = found.associateBy { it.name }
        return found.map { it.info() }
    }

    override fun say(text: String, voice: VoiceInfo): Boolean {
        val chosen = byName[voice.name] ?: return false
        // setVoice returns a status, so it is not a Kotlin property setter.
        if (tts.setVoice(chosen) != TextToSpeech.SUCCESS) return false
        return SpeechChunks.split(text, TextToSpeech.getMaxSpeechInputLength()).withIndex().all { (index, chunk) ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts.speak(chunk, mode, null, "eyeaccess-${++utterances}") == TextToSpeech.SUCCESS
        }
    }

    override fun stop() {
        tts.stop()
    }

    override fun close() {
        tts.shutdown()
    }

    private fun Voice.info() = VoiceInfo(
        name = name,
        languageCode = locale.language,
        networkRequired = isNetworkConnectionRequired,
        installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty(),
        quality = quality,
    )
}
