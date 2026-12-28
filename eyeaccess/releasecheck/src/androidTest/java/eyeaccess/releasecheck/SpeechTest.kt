package eyeaccess.releasecheck

import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Speech in the release build, from the button to the speech engine (TP-INST-18, ADR-041). The
 * engine, [TestSpeechEngine], is another app, as engines are, but it makes no sound: how a real
 * engine sounds and behaves is for a phone to show (docs/DEVICE_TESTS.md, D-13).
 */
@RunWith(AndroidJUnit4::class)
class SpeechTest : ReleaseTest() {

    private val context = InstrumentationRegistry.getInstrumentation().context
    private val keyboard = TouchTyping(app)
    private val engineBefore = shell("settings get secure $CHOSEN_ENGINE").trim()

    @Before
    fun chooseTheTestEngine() {
        shell("settings put secure $CHOSEN_ENGINE ${context.packageName}")
    }

    @After
    fun chooseTheEngineOfBeforeAgain() {
        // `settings get` answers "null" when nobody has ever chosen one.
        shell(if (engineBefore == "null") "settings delete secure $CHOSEN_ENGINE" else "settings put secure $CHOSEN_ENGINE $engineBefore")
    }

    /**
     * Android may end the engine's process at any time, for one when it updates the engine. Of the two
     * English voices only the one that works without the internet may be used.
     */
    @Test
    fun theKeyboardSpeaksAgainAfterTheEngineHasEnded() {
        TestSpeechEngine.prepare(context, TestSpeechEngine.ENGLISH_VOICE)
        startWithSpeech()
        back()
        awaitHome()
        openPracticeField("practice_field_message")
        keyboard.type("Hi")
        app.click(app.texts["core_ui_speak"])
        val first = assertSpoken(1, TestSpeechEngine.ENGLISH_VOICE, "Hi")

        Process.killProcess(first.process)
        app.awaitCondition("the end of the engine's process") { first.process.toString() !in engineProcesses() }
        app.click(app.texts["core_ui_speak"])
        val second = assertSpoken(2, TestSpeechEngine.ENGLISH_VOICE, "Hi")
        assertNotEquals("The engine's process had not ended", first.process, second.process)
    }

    /**
     * *Settings* suggests installing a voice, so the app must notice that someone has done it. On the
     * keyboard a few words stand in the place of *Speak* until then.
     */
    @Test
    fun aVoiceInstalledMeanwhileIsUsed() {
        TestSpeechEngine.prepare(context, TestSpeechEngine.ENGLISH_VOICE)
        startWithSpeech()
        val advice = noVoiceFor("core_ui_speech_language_el")
        app.find("the advice about a Greek voice") { app.shown(advice) }
        assertFalse("Settings misses an English voice too", app.shows(noVoiceFor("core_ui_speech_language_en")))
        back()
        awaitHome()
        openPracticeField("practice_field_message")
        keyboard.select("keyboard_key_language_to_greek")
        keyboard.type("Ναι")
        val noVoice = noVoiceFor("core_ui_speech_language_el", brief = true)
        app.awaitCondition("the note that there is no Greek voice") { app.shows(noVoice) }
        Screenshots.save("en-27-no-greek-voice")

        installMeanwhile(TestSpeechEngine.GREEK_VOICE, "practice_field_message")
        app.awaitCondition("that the note has gone") { !app.shows(noVoice) }
        keyboard.awaitText("Ναι")
        app.click(app.texts["core_ui_speak"])
        assertSpoken(1, TestSpeechEngine.GREEK_VOICE, "Ναι")
    }

    @Test
    fun aQuickAnswerIsSpokenAndTheScreenSaysWhenItCannotBe() {
        TestSpeechEngine.prepare(context)
        startWithSpeech()
        // The answers stand still, so that a touch finds them on a slow device too.
        app.click(app.texts["settings_reduced_motion"])
        app.click(app.texts["settings_controls"])
        app.awaitHeading(app.texts["controls_title"])
        app.click(app.texts["controls_quick"])
        back()
        app.awaitHeading(app.texts["settings_title"])
        back()
        awaitHome()
        openFromHome("home_quick_answers", "quick_title")
        val noVoice = noVoiceFor("core_ui_speech_language_en", brief = true)
        fun saysSo() = app.attempt { app.all(By.textContains(noVoice)).firstOrNull() } != null
        app.awaitCondition("the note that there is no English voice") { saysSo() }
        Screenshots.save("en-28-quick-answers-without-a-voice")

        installMeanwhile(TestSpeechEngine.ENGLISH_VOICE, "quick_title")
        app.awaitCondition("that the note has gone") { !saysSo() }
        app.click(app.texts["quick_yes"])
        assertSpoken(1, TestSpeechEngine.ENGLISH_VOICE, app.texts["quick_yes"])
    }

    /** Leaves the app at Settings, with speech turned on there. */
    private fun startWithSpeech() {
        startAtHome()
        openFromHome("home_settings", "settings_title")
        val speech = app.texts["settings_speech"]
        app.click(speech)
        app.awaitCondition("speech to be on") { app.isOn(speech) }
    }

    /** Leaves the app, installs [voice], and comes back to the screen with this [heading]. */
    private fun installMeanwhile(voice: String, heading: String) {
        app.device.pressHome()
        app.awaitCondition("the app in the background") { !app.showsHeading(app.texts[heading]) }
        TestSpeechEngine.install(context, voice)
        app.start()
        app.awaitHeading(app.texts[heading])
    }

    private fun noVoiceFor(language: String, brief: Boolean = false): String =
        app.texts[if (brief) "core_ui_speech_no_voice_brief" else "core_ui_speech_no_voice", app.texts[language]]

    /** The [count]th text at the engine, after making sure that it is the right one and the last. */
    private fun assertSpoken(count: Int, voice: String, text: String): TestSpeechEngine.Spoken {
        val spoken = app.await("text number $count at the speech engine") {
            TestSpeechEngine.spoken(context).takeIf { it.size >= count }
        }
        assertEquals("Texts at the speech engine: $spoken", count, spoken.size)
        assertEquals(voice to text, spoken.last().voice to spoken.last().text)
        return spoken.last()
    }

    private fun engineProcesses(): List<String> =
        shell("pidof ${TestSpeechEngine.processName(context)}").trim().split(' ')

    private companion object {
        /** Android's setting for the engine that its owner has chosen (Settings.Secure.TTS_DEFAULT_SYNTH). */
        const val CHOSEN_ENGINE = "tts_default_synth"
    }
}
