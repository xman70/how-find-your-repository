package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The gaze keyboard of the release build, typed on by touching its keys (TP-REL-03), and the typed
 * canary of TP-PRIV-06: scripts/release_check.py searches the app's files and the device log for it.
 */
@RunWith(AndroidJUnit4::class)
class KeyboardTest : ReleaseTest() {

    private val keyboard = TouchTyping(app)

    @Test
    fun wordsAreTypedAndSuggestedInEnglishAndGreek() {
        openPracticeField("practice_field_message")

        // A message starts with a capital: Shift is on for the first letter.
        keyboard.type("Hel")
        assertEquals("Hel", keyboard.preview())
        val english = keyboard.suggestions()
        Screenshots.save("en-14-keyboard")
        keyboard.select("keyboard_key_suggestion_description", english.first())
        assertEquals("${english.first()} ", keyboard.preview())

        keyboard.select("keyboard_key_language_to_greek")
        keyboard.type("κα")
        val greek = keyboard.suggestions()
        assertTrue("No Greek suggestion for κα: $greek", greek.any { word -> word.all { it.code in GREEK_LETTERS } })
        Screenshots.save("en-15-keyboard-greek")
        keyboard.type("ι")
        val typed = "${english.first()} και"
        assertEquals(typed, keyboard.preview())
        report("suggestions", "Hel: ${english.joinToString()}; κα: ${greek.joinToString()}")

        keyboard.select("keyboard_key_done")
        app.awaitHeading(app.texts["practice_title"])
        app.find("the typed text in its field") { app.shown(typed) }
    }

    /**
     * Only the output of `am instrument`, which is not the device log, tells the script what was
     * typed. If this test fails, its message can show the canary, and the log then has it too: the
     * script searches the log only after this test has passed.
     */
    @Test
    fun aCanaryIsTypedAndItsScreenClosed() {
        val canary = "zq" + List(CANARY_RANDOM_LETTERS) { ('a'..'z').random() }.joinToString("")
        openPracticeField("practice_field_search")
        keyboard.type(canary)
        assertTrue("The keyboard does not show what was typed", keyboard.preview() == canary)
        keyboard.select("keyboard_key_done")
        app.awaitHeading(app.texts["practice_title"])
        back()
        awaitHome()
        report("canary", canary)
    }

    private fun openPracticeField(label: String) {
        startAtHome()
        openFromHome("home_keyboard_practice", "practice_title")
        app.click(app.texts[label])
        app.awaitHeading(app.texts[label])
        keyboard.awaitKeys()
    }

    private companion object {
        const val CANARY_RANDOM_LETTERS = 8
        val GREEK_LETTERS = 0x370..0x3FF
    }
}
