package eyeaccess.spike.keyboard

import eyeaccess.core.model.TextFieldKind
import eyeaccess.spike.keyboard.FieldPolicy.IME_ACTION_GO
import eyeaccess.spike.keyboard.FieldPolicy.IME_ACTION_SEARCH
import eyeaccess.spike.keyboard.FieldPolicy.IME_FLAG_NO_PERSONALIZED_LEARNING
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_CLASS_DATETIME
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_CLASS_NUMBER
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_CLASS_PHONE
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_CLASS_TEXT
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_NULL
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_NUMBER_VARIATION_PASSWORD
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_FLAG_MULTI_LINE
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_FLAG_NO_SUGGESTIONS
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_VARIATION_PASSWORD
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_VARIATION_URI
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
import eyeaccess.spike.keyboard.FieldPolicy.TYPE_TEXT_VARIATION_WEB_PASSWORD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TEST_PLAN TP-SPIKE-01: the input method's field rules (ADR-047). */
class FieldPolicyTest {

    private fun rules(inputType: Int, imeOptions: Int = 0) = FieldPolicy.rulesFor(inputType, imeOptions)

    @Test
    fun `every password variation is masked, secure and without suggestions`() {
        val passwords = listOf(
            TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD,
            TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_WEB_PASSWORD,
            TYPE_CLASS_NUMBER or TYPE_NUMBER_VARIATION_PASSWORD,
        )
        for (inputType in passwords) {
            assertEquals("inputType $inputType", FieldRules(TextFieldKind.PASSWORD, suggestions = false, secureWindow = true), rules(inputType))
        }
    }

    @Test
    fun `a password stays a password whatever its flags and action`() {
        val inputType = TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD or TYPE_TEXT_FLAG_MULTI_LINE
        assertEquals(TextFieldKind.PASSWORD, rules(inputType, IME_ACTION_SEARCH).kind)
        assertTrue(rules(inputType, IME_ACTION_SEARCH).secureWindow)
    }

    @Test
    fun `the number password variation is read only within the number class`() {
        // TYPE_NUMBER_VARIATION_PASSWORD and TYPE_TEXT_VARIATION_URI have the same value, 0x10.
        assertEquals(TYPE_NUMBER_VARIATION_PASSWORD, TYPE_TEXT_VARIATION_URI)
        assertEquals(TextFieldKind.PASSWORD, rules(TYPE_CLASS_NUMBER or TYPE_NUMBER_VARIATION_PASSWORD).kind)
        assertEquals(TextFieldKind.URL, rules(TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_URI).kind)
    }

    @Test
    fun `web addresses and e-mail addresses open the address layout without suggestions`() {
        for (variation in listOf(TYPE_TEXT_VARIATION_URI, TYPE_TEXT_VARIATION_EMAIL_ADDRESS, TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)) {
            val result = rules(TYPE_CLASS_TEXT or variation, IME_ACTION_GO)
            assertEquals(FieldRules(TextFieldKind.URL, suggestions = false, secureWindow = false), result)
        }
    }

    @Test
    fun `plain text has suggestions unless the field asks for none`() {
        assertEquals(FieldRules(TextFieldKind.TEXT, suggestions = true, secureWindow = false), rules(TYPE_CLASS_TEXT))
        assertTrue(rules(TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE).suggestions)
        assertEquals(
            FieldRules(TextFieldKind.TEXT, suggestions = false, secureWindow = false),
            rules(TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_NO_SUGGESTIONS),
        )
    }

    @Test
    fun `the search action opens the search mode, which keeps the no-suggestions flag`() {
        assertEquals(FieldRules(TextFieldKind.SEARCH, suggestions = true, secureWindow = false), rules(TYPE_CLASS_TEXT, IME_ACTION_SEARCH))
        assertFalse(rules(TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_NO_SUGGESTIONS, IME_ACTION_SEARCH).suggestions)
        // Only the action bits count: other option flags do not hide the search action.
        assertEquals(TextFieldKind.SEARCH, rules(TYPE_CLASS_TEXT, IME_ACTION_SEARCH or IME_FLAG_NO_PERSONALIZED_LEARNING).kind)
    }

    @Test
    fun `numbers, telephone numbers and dates get no word suggestions`() {
        for (inputClass in listOf(TYPE_CLASS_NUMBER, TYPE_CLASS_PHONE, TYPE_CLASS_DATETIME)) {
            assertEquals("class $inputClass", FieldRules(TextFieldKind.TEXT, suggestions = false, secureWindow = false), rules(inputClass))
        }
    }

    @Test
    fun `a null or unknown class is plain text with no variation or flags`() {
        val plain = FieldRules(TextFieldKind.TEXT, suggestions = true, secureWindow = false)
        assertEquals(plain, rules(TYPE_NULL))
        // Class 9 does not exist: its variation and flags are ignored, even ones that would mean
        // "password" or "no suggestions" in the text class.
        assertEquals(plain, rules(9 or TYPE_TEXT_VARIATION_PASSWORD or TYPE_TEXT_FLAG_NO_SUGGESTIONS))
    }

    @Test
    fun `asking for no personalised learning changes nothing, because nothing is learned`() {
        for (inputType in listOf(TYPE_CLASS_TEXT, TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD, TYPE_CLASS_PHONE)) {
            assertEquals(rules(inputType), rules(inputType, IME_FLAG_NO_PERSONALIZED_LEARNING))
        }
    }
}
