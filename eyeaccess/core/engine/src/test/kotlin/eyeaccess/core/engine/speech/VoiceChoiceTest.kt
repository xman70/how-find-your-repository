package eyeaccess.core.engine.speech

import eyeaccess.core.model.SpeechLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** TEST_PLAN TP-UNIT-17 (speech): only installed voices that need no network are ever used (ADR-041). */
class VoiceChoiceTest {

    private fun voice(name: String, language: String, network: Boolean = false, installed: Boolean = true, quality: Int = 300) =
        VoiceInfo(name, language, network, installed, quality)

    @Test
    fun aNetworkVoiceIsNeverChosen() {
        val voices = listOf(voice("el-net", "el", network = true, quality = 500))
        assertNull(VoiceChoice.choose(voices, SpeechLanguage.GREEK))
        assertEquals(emptySet<SpeechLanguage>(), VoiceChoice.offlineLanguages(voices))
    }

    @Test
    fun aVoiceThatIsNotInstalledIsNeverChosen() {
        val voices = listOf(voice("en-download", "en", installed = false))
        assertNull(VoiceChoice.choose(voices, SpeechLanguage.ENGLISH))
    }

    @Test
    fun theBestOfflineVoiceOfTheLanguageIsChosen() {
        val voices = listOf(
            voice("en-low", "en", quality = 200),
            voice("en-net", "en", network = true, quality = 500),
            voice("en-high", "en", quality = 400),
            voice("el-normal", "el", quality = 300),
        )
        assertEquals("en-high", VoiceChoice.choose(voices, SpeechLanguage.ENGLISH)?.name)
        assertEquals("el-normal", VoiceChoice.choose(voices, SpeechLanguage.GREEK)?.name)
        assertEquals(setOf(SpeechLanguage.ENGLISH, SpeechLanguage.GREEK), VoiceChoice.offlineLanguages(voices))
    }

    @Test
    fun equalQualityIsDecidedByNameSoTheChoiceIsStable() {
        val voices = listOf(voice("b", "en"), voice("a", "EN"))
        assertEquals("a", VoiceChoice.choose(voices, SpeechLanguage.ENGLISH)?.name)
    }

    @Test
    fun aLanguageMayBeNamedWithTwoLettersOrWithThree() {
        val voices = listOf(voice("eng-voice", "eng"), voice("ell-voice", "ell"), voice("odd", "x"), voice("none", ""))
        assertEquals("eng-voice", VoiceChoice.choose(voices, SpeechLanguage.ENGLISH)?.name)
        assertEquals("ell-voice", VoiceChoice.choose(voices, SpeechLanguage.GREEK)?.name)
        assertNull("Ancient Greek is another language", VoiceChoice.choose(listOf(voice("grc", "grc")), SpeechLanguage.GREEK))
    }

    @Test
    fun greekLettersMakeTextGreek() {
        assertEquals(SpeechLanguage.GREEK, VoiceChoice.languageOf("Καλημέρα"))
        assertEquals(SpeechLanguage.GREEK, VoiceChoice.languageOf("News: ειδήσεις"))
        assertEquals(SpeechLanguage.GREEK, VoiceChoice.languageOf("ἀρχή"))
        assertEquals(SpeechLanguage.ENGLISH, VoiceChoice.languageOf("Good morning"))
        assertEquals(SpeechLanguage.ENGLISH, VoiceChoice.languageOf("123 !?"))
        assertEquals(SpeechLanguage.ENGLISH, VoiceChoice.languageOf(""))
    }
}
