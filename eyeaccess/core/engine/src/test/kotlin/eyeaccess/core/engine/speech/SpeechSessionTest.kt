package eyeaccess.core.engine.speech

import eyeaccess.core.model.SpeechLanguage
import eyeaccess.core.model.SpeechLanguage.ENGLISH
import eyeaccess.core.model.SpeechLanguage.GREEK
import eyeaccess.core.model.SpeechVoices
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TEST_PLAN TP-UNIT-17 (speech): speech outlives the engine, which is another app that Android may
 * update or end at any time, and notices a voice that someone installs (ADR-041).
 */
class SpeechSessionTest {

    /** What an engine was told to say, by the number of the connection: "1 el-voice: Ναι". */
    private val spoken = mutableListOf<String>()
    private val engines = mutableListOf<FakeEngine>()

    /** What the phone's engine offers now; null when there is no engine. */
    private var installed: List<VoiceInfo>? = listOf(ENGLISH_VOICE)

    private inner class FakeEngine(private val number: Int) : SpeechEngine {
        val answer = CompletableDeferred<Unit>()
        var alive = true
        var refusing = false
        var closed = false

        override suspend fun connect(): Boolean {
            answer.await()
            // Without an engine there is never a connection, also not when someone installs one later.
            alive = installed != null
            return alive
        }

        override suspend fun voices(): List<VoiceInfo>? = installed?.takeIf { alive }

        override fun say(text: String, voice: VoiceInfo): Boolean {
            if (alive && !refusing) spoken += "$number ${voice.name}: $text"
            return alive && !refusing
        }

        override fun stop() = Unit

        override fun close() {
            closed = true
        }
    }

    /** A session whose engines answer at once, unless [prompt] is false. */
    private fun session(prompt: Boolean = true, patienceMillis: Long = 5_000): SpeechSession =
        SpeechSession(CoroutineScope(Job() + Dispatchers.Unconfined), patienceMillis) {
            FakeEngine(engines.size + 1).also {
                engines += it
                if (prompt) it.answer.complete(Unit)
            }
        }

    private fun ready(vararg languages: SpeechLanguage) = SpeechVoices.Ready(languages.toSet())

    @Test
    fun aTextIsSpokenWithTheVoiceOfItsLanguage() {
        installed = listOf(ENGLISH_VOICE, GREEK_VOICE)
        val session = session()
        session.speak("Yes", ENGLISH)
        session.speak("Ναι", GREEK)
        session.speak("  ", ENGLISH)
        assertEquals(listOf("1 en-voice: Yes", "1 el-voice: Ναι"), spoken)
        assertEquals(ready(ENGLISH, GREEK), session.voices.value)
    }

    @Test
    fun theLastTextWaitsUntilTheEngineHasAnswered() {
        val session = session(prompt = false)
        assertEquals(SpeechVoices.Checking, session.voices.value)
        session.speak("No", ENGLISH)
        session.speak("Yes", ENGLISH)
        assertEquals(emptyList<String>(), spoken)
        engines.single().answer.complete(Unit)
        assertEquals(listOf("1 en-voice: Yes"), spoken)
        session.stop()
        session.speak("Help", ENGLISH)
        assertEquals(listOf("1 en-voice: Yes", "1 en-voice: Help"), spoken)
    }

    @Test
    fun aTextIsSpokenAgainOverANewConnectionWhenTheEngineHasEnded() {
        val session = session()
        session.speak("Yes", ENGLISH)
        engines.single().alive = false
        session.speak("Help", ENGLISH)
        assertEquals(listOf("1 en-voice: Yes", "2 en-voice: Help"), spoken)
        assertTrue("The old connection was not released", engines.first().closed)
        assertEquals(ready(ENGLISH), session.voices.value)
    }

    @Test
    fun whileANewConnectionIsMadeTheScreenDoesNotChange() {
        val session = session(prompt = false)
        engines.single().answer.complete(Unit)
        engines.single().alive = false
        session.speak("Help", ENGLISH)
        assertEquals("The Speak button would blink", ready(ENGLISH), session.voices.value)
        session.speak("Yes", ENGLISH)
        engines.last().answer.complete(Unit)
        assertEquals(listOf("2 en-voice: Yes"), spoken)
    }

    @Test
    fun anEngineThatTakesNothingIsTriedOnceMoreAndThenReported() {
        val session = session(prompt = false)
        engines[0].answer.complete(Unit)
        engines[0].refusing = true
        session.speak("Help", ENGLISH)
        engines[1].refusing = true
        engines[1].answer.complete(Unit)
        assertEquals(2, engines.size)
        assertEquals(SpeechVoices.NoEngine, session.voices.value)

        // The next text tries again, because the engine may have been in the middle of an update.
        session.speak("Yes", ENGLISH)
        engines[2].answer.complete(Unit)
        assertEquals(listOf("3 en-voice: Yes"), spoken)
        assertEquals(ready(ENGLISH), session.voices.value)
    }

    @Test
    fun aVoiceThatSomeoneInstallsIsFoundWhenTheAppIsBackInFront() {
        val session = session()
        session.speak("Ναι", GREEK)
        assertEquals("There is no Greek voice yet", emptyList<String>(), spoken)
        installed = listOf(ENGLISH_VOICE, GREEK_VOICE)
        session.refresh()
        assertEquals(ready(ENGLISH, GREEK), session.voices.value)
        session.speak("Ναι", GREEK)
        assertEquals(listOf("1 el-voice: Ναι"), spoken)
    }

    @Test
    fun anEngineThatSomeoneInstallsIsFoundWhenTheAppIsBackInFront() {
        installed = null
        val session = session()
        assertEquals(SpeechVoices.NoEngine, session.voices.value)
        installed = listOf(ENGLISH_VOICE)
        session.refresh()
        assertEquals(ready(ENGLISH), session.voices.value)
        session.speak("Yes", ENGLISH)
        assertEquals(listOf("2 en-voice: Yes"), spoken)
    }

    @Test
    fun anEngineThatEndedMeanwhileIsReplacedWhenTheAppIsBackInFront() {
        val session = session()
        engines.single().alive = false
        session.refresh()
        session.speak("Yes", ENGLISH)
        assertEquals(listOf("2 en-voice: Yes"), spoken)
    }

    @Test
    fun anEngineThatDoesNotAnswerIsReportedAndStillCountsWhenItAnswersLate() {
        val session = session(prompt = false, patienceMillis = 50)
        session.speak("Help", ENGLISH)
        runBlocking { withTimeout(5_000) { session.voices.first { it == SpeechVoices.NoEngine } } }
        engines.single().answer.complete(Unit)
        assertEquals(ready(ENGLISH), session.voices.value)
        assertEquals("Nothing may be spoken long after it was chosen", emptyList<String>(), spoken)
        session.speak("Yes", ENGLISH)
        assertEquals(listOf("1 en-voice: Yes"), spoken)
    }

    @Test
    fun afterAnEngineThatDoesNotAnswerTheNextTextTriesANewConnection() {
        val session = session(prompt = false, patienceMillis = 50)
        runBlocking { withTimeout(5_000) { session.voices.first { it == SpeechVoices.NoEngine } } }
        session.speak("Yes", ENGLISH)
        assertTrue("The old connection was not released", engines.first().closed)
        engines.first().answer.complete(Unit)
        assertEquals("The old connection has no say any more", SpeechVoices.NoEngine, session.voices.value)
        engines.last().answer.complete(Unit)
        assertEquals(listOf("2 en-voice: Yes"), spoken)
    }

    @Test
    fun nothingIsSpokenOnceSpeechIsTurnedOff() {
        val session = session(prompt = false)
        session.speak("Yes", ENGLISH)
        session.close()
        engines.single().answer.complete(Unit)
        session.speak("No", ENGLISH)
        session.refresh()
        assertEquals(emptyList<String>(), spoken)
        assertEquals(1, engines.size)
        assertTrue("The engine was not released", engines.single().closed)
    }

    private companion object {
        val ENGLISH_VOICE = VoiceInfo("en-voice", "en", networkRequired = false, installed = true, quality = 300)
        val GREEK_VOICE = VoiceInfo("el-voice", "el", networkRequired = false, installed = true, quality = 300)
    }
}
