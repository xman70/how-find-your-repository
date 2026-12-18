package eyeaccess.app.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import eyeaccess.core.engine.speech.SpeechChunks
import eyeaccess.core.engine.speech.VoiceChoice
import eyeaccess.core.engine.speech.VoiceInfo
import eyeaccess.core.model.SpeechLanguage
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.SpeechVoices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [SpeechOutput] over Android's TextToSpeech (ADR-041). It uses only voices that are installed
 * and need no network connection, chosen by [VoiceChoice]; without one it speaks nothing.
 *
 * The text goes to the speech engine the person chose in Android's settings, which is another
 * app; EyeAccess keeps no copy and logs nothing. Utterance identifiers are counters, never text.
 * Android 11 and later let EyeAccess see the engines through the TTS_SERVICE query in the
 * manifest.
 */
class AndroidSpeechOutput(context: Context) : SpeechOutput {

    private val state = MutableStateFlow<SpeechVoices>(SpeechVoices.Checking)
    override val voices: StateFlow<SpeechVoices> = state.asStateFlow()

    // The engine answers on another thread on some Android versions; everything it touches is
    // guarded by this lock.
    private val lock = Any()
    private var engine: TextToSpeech? = null
    private var initStatus: Int? = null
    private var ready = false
    private var offlineVoices: Map<SpeechLanguage, Voice> = emptyMap()
    private var pending: Pair<String, SpeechLanguage>? = null
    private var utterances = 0

    init {
        val created = TextToSpeech(context.applicationContext) { status ->
            synchronized(lock) { initStatus = status }
            onInit()
        }
        synchronized(lock) { engine = created }
        // The listener may have run before the engine was assigned.
        onInit()
    }

    private fun onInit() {
        val toSpeak: Pair<String, SpeechLanguage>?
        synchronized(lock) {
            val tts = engine ?: return
            val status = initStatus ?: return
            if (ready) return
            ready = true
            if (status != TextToSpeech.SUCCESS) {
                state.value = SpeechVoices.NoEngine
                pending = null
                return
            }
            val all = tts.voices.orEmpty().toList()
            val infos = all.map { it.info() }
            offlineVoices = SpeechLanguage.entries.mapNotNull { language ->
                val chosen = VoiceChoice.choose(infos, language) ?: return@mapNotNull null
                language to all[infos.indexOf(chosen)]
            }.toMap()
            state.value = SpeechVoices.Ready(offlineVoices.keys)
            toSpeak = pending
            pending = null
        }
        toSpeak?.let { (text, language) -> speak(text, language) }
    }

    override fun speak(text: String, language: SpeechLanguage) {
        if (text.isBlank()) return
        val tts: TextToSpeech
        val voice: Voice
        synchronized(lock) {
            if (!ready) {
                pending = text to language
                return
            }
            tts = engine ?: return
            voice = offlineVoices[language] ?: return
        }
        // setVoice returns a status, so it is not a Kotlin property setter.
        tts.setVoice(voice)
        SpeechChunks.split(text, TextToSpeech.getMaxSpeechInputLength()).forEachIndexed { index, chunk ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts.speak(chunk, mode, null, nextUtteranceId())
        }
    }

    override fun stop() {
        val tts = synchronized(lock) {
            pending = null
            engine
        }
        tts?.stop()
    }

    /** Releases the speech engine; this object speaks no more. */
    fun shutdown() {
        val tts = synchronized(lock) {
            val current = engine
            engine = null
            pending = null
            ready = true
            offlineVoices = emptyMap()
            current
        }
        tts?.shutdown()
        state.value = SpeechVoices.NoEngine
    }

    private fun nextUtteranceId(): String = synchronized(lock) { "eyeaccess-${++utterances}" }

    private fun Voice.info() = VoiceInfo(
        name = name,
        languageCode = locale.language,
        networkRequired = isNetworkConnectionRequired,
        installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty(),
        quality = quality,
    )
}
