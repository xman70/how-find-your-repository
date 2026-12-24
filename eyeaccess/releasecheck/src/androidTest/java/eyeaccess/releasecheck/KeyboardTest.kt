package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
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
        val english = keyboard.suggestions()
        keyboard.select("keyboard_key_suggestion_description", english.first())
        keyboard.awaitText("${english.first()} ")

        keyboard.select("keyboard_key_language_to_greek")
        keyboard.type("κα")
        val greek = keyboard.suggestions()
        assertTrue("No Greek suggestion for κα: $greek", greek.any { word -> word.all { it.code in GREEK_LETTERS } })
        Screenshots.save("en-15-keyboard-greek")
        keyboard.type("ι")
        val typed = "${english.first()} και"
        keyboard.awaitText(typed)
        report("suggestions", "Hel: ${english.joinToString()}; κα: ${greek.joinToString()}")

        keyboard.select("keyboard_key_done")
        app.awaitHeading(app.texts["practice_title"])
        app.find("the typed text in its field") { app.shown(typed) }
    }

    /** Android builds the screen anew when the phone is turned. What was typed so far has to stay (ADR-027). */
    @Test
    fun aHalfTypedTextStaysWhenTheDeviceIsTurned() {
        openPracticeField("practice_field_message")
        keyboard.type("Hel")
        try {
            app.turn(sideways = true)
            app.awaitHeading(app.texts["practice_field_message"])
            keyboard.awaitKeys()
            keyboard.awaitText("Hel")
            Screenshots.save("en-16-keyboard-sideways")
            keyboard.type("p")
            app.turn(sideways = false)
            app.awaitHeading(app.texts["practice_field_message"])
            keyboard.awaitKeys()
            keyboard.awaitText("Help")
        } finally {
            app.device.unfreezeRotation()
        }
        keyboard.select("keyboard_key_done")
        app.awaitHeading(app.texts["practice_title"])
        app.find("the typed text in its field") { app.shown("Help") }
    }

    /**
     * Only the output of `am instrument`, which is not the device log, tells the script what was
     * typed. If this test fails, its message can show the canary, and the log then has it too: the
     * script searches the log only after this test has passed.
     */
    @Test
    fun aCanaryIsTypedAndItsScreenClosed() {
        // A letter twice in a row needs the same key of the same group twice.
        val canary = "zqss" + List(CANARY_RANDOM_LETTERS) { ('a'..'z').random() }.joinToString("")
        openPracticeField("practice_field_search")
        keyboard.type(canary)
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
