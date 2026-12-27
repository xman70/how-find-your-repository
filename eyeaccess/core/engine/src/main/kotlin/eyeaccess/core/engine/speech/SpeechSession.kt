package eyeaccess.core.engine.speech

import eyeaccess.core.model.SpeechLanguage
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.SpeechVoices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One connection to the phone's speech engine, which is another app. */
interface SpeechEngine {

    /** Waits for the engine's answer; false when there is no engine that can be used. */
    suspend fun connect(): Boolean

    /** The engine's voices, or null when this connection is of no use any more. */
    suspend fun voices(): List<VoiceInfo>?

    /** Speaks [text] with [voice], one of [voices]; false when the engine did not take it. */
    fun say(text: String, voice: VoiceInfo): Boolean

    fun stop()

    fun close()
}

/**
 * [SpeechOutput] that goes on when the engine behind it has ended (ADR-041).
 *
 * The engine is another app. Android can update it or end its process at any time, and Android's own
 * connection to it can then stay silent for good; only the result of the next call says so. So when
 * the engine does not take a text, this opens a new connection and speaks the text once more. And when
 * the app comes back to the front, [refresh] looks again, because someone may have installed a voice.
 *
 * It uses only voices that are installed and need no network, chosen by [VoiceChoice]; without one it
 * speaks nothing, and [voices] says why. It keeps no text, except one that waits for the engine to
 * answer.
 *
 * @param scope runs on the thread that calls this object, the main thread.
 * @param patienceMillis after this time without an answer [voices] says that there is no engine, and
 *   a text that has been waiting is dropped, so that nothing is spoken long after it was chosen. An
 *   answer that comes later still counts.
 * @param newEngine starts a new connection.
 */
class SpeechSession(
    private val scope: CoroutineScope,
    private val patienceMillis: Long = PATIENCE_MILLIS,
    private val newEngine: () -> SpeechEngine,
) : SpeechOutput {

    private data class Request(val text: String, val language: SpeechLanguage)

    private val state = MutableStateFlow<SpeechVoices>(SpeechVoices.Checking)
    override val voices: StateFlow<SpeechVoices> = state.asStateFlow()

    private var engine: SpeechEngine? = null
    private var offline: Map<SpeechLanguage, VoiceInfo> = emptyMap()
    private var waiting: Request? = null
    private var connecting: Job? = null
    private var looking: Job? = null

    /** Whether a new connection is being made, and has not taken too long yet. */
    private var expecting = false
    private var closed = false

    init {
        connect()
    }

    override fun speak(text: String, language: SpeechLanguage) {
        if (closed || text.isBlank()) return
        val request = Request(text, language)
        when {
            expecting -> waiting = request
            state.value == SpeechVoices.NoEngine || !say(request) -> connect(request)
        }
    }

    override fun stop() {
        waiting = null
        engine?.stop()
    }

    /**
     * Looks again at what the phone offers, for the moment when the app comes back to the front:
     * meanwhile someone may have installed a voice or chosen another engine, or Android may have
     * updated the engine.
     */
    fun refresh() {
        if (closed || expecting || looking?.isActive == true) return
        looking = scope.launch {
            val found = engine?.voices()
            if (found == null) connect() else take(found)
        }
    }

    /** Releases the engine; this object speaks no more. */
    fun close() {
        closed = true
        waiting = null
        looking?.cancel()
        connecting?.cancel()
        engine?.close()
        engine = null
        take(null)
    }

    /** Replaces the connection, reads the voices, and speaks [request] or what has come after it. */
    private fun connect(request: Request? = null) {
        waiting = request
        expecting = true
        looking?.cancel()
        connecting?.cancel()
        connecting = scope.launch {
            engine?.close()
            val fresh = newEngine().also { engine = it }
            val patience = launch {
                delay(patienceMillis)
                expecting = false
                waiting = null
                take(null)
            }
            val found = if (fresh.connect()) fresh.voices() else null
            patience.cancel()
            expecting = false
            take(found)
            val next = waiting
            waiting = null
            // Once more, and no more: a new connection that does not take the text either is no use.
            if (next != null && found != null && !say(next)) take(null)
        }
    }

    private fun take(found: List<VoiceInfo>?) {
        offline = SpeechLanguage.entries
            .mapNotNull { language -> VoiceChoice.choose(found.orEmpty(), language)?.let { language to it } }
            .toMap()
        state.value = if (found == null) SpeechVoices.NoEngine else SpeechVoices.Ready(offline.keys)
    }

    /** False when the engine did not take the text. Without a voice there is nothing to try again. */
    private fun say(request: Request): Boolean {
        val voice = offline[request.language] ?: return true
        return engine?.say(request.text, voice) == true
    }

    private companion object {
        /** Several times what an engine needs to start on a slow phone. */
        const val PATIENCE_MILLIS = 15_000L
    }
}
