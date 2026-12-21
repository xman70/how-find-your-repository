package eyeaccess.spike.keyboard

import eyeaccess.core.model.TextFieldKind

/**
 * How the gaze keyboard treats one text field in another app (ADR-047), decided from the two
 * values it reads from the field: `EditorInfo.inputType` and `EditorInfo.imeOptions`. Nothing
 * else about the field is read.
 *
 * @property kind the keyboard's mode: a password masks the text and offers no suggestions.
 * @property suggestions whether word suggestions are shown. Off for passwords, for fields that
 *   ask for none (`TYPE_TEXT_FLAG_NO_SUGGESTIONS`), and for numbers, telephone numbers and dates.
 * @property secureWindow whether the keyboard window is marked secure (`FLAG_SECURE`).
 */
data class FieldRules(
    val kind: TextFieldKind,
    val suggestions: Boolean,
    val secureWindow: Boolean,
)

/**
 * The field rules of ADR-047, in pure Kotlin so that they are tested on the JVM. The constants
 * are the values the Android reference gives for `android.text.InputType` and
 * `android.view.inputmethod.EditorInfo`; an instrumented test checks them against the platform's
 * own (TEST_PLAN TP-SPIKE-03).
 *
 * Nothing is learned from any field. `IME_FLAG_NO_PERSONALIZED_LEARNING` asks an input method
 * not to "update any personalized data such as typing history and personalized language model";
 * the gaze keyboard has no such data for any field, so the flag changes nothing here.
 */
object FieldPolicy {

    fun rulesFor(inputType: Int, imeOptions: Int): FieldRules {
        val inputClass = inputType and TYPE_MASK_CLASS
        val variation = inputType and TYPE_MASK_VARIATION
        val searchAction = imeOptions and IME_MASK_ACTION == IME_ACTION_SEARCH
        return when (inputClass) {
            TYPE_CLASS_TEXT -> when (variation) {
                TYPE_TEXT_VARIATION_PASSWORD,
                TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                TYPE_TEXT_VARIATION_WEB_PASSWORD,
                -> PASSWORD
                TYPE_TEXT_VARIATION_URI,
                TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                -> FieldRules(TextFieldKind.URL, suggestions = false, secureWindow = false)
                else -> FieldRules(
                    kind = if (searchAction) TextFieldKind.SEARCH else TextFieldKind.TEXT,
                    suggestions = inputType and TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0,
                    secureWindow = false,
                )
            }
            // "IME authors: If you do not recognize the variation, normal should be assumed."
            TYPE_CLASS_NUMBER ->
                if (variation == TYPE_NUMBER_VARIATION_PASSWORD) PASSWORD else NO_WORDS
            // The keyboard has no number pad: digits, telephone numbers and dates are typed with
            // its Digits key, and word suggestions would not help.
            TYPE_CLASS_PHONE, TYPE_CLASS_DATETIME -> NO_WORDS
            // TYPE_NULL and any class the spike does not know. The reference: "If the class is
            // not one you understand, assume TYPE_CLASS_TEXT with NO variation or flags." For
            // TYPE_NULL it describes a "generate key events" mode that "some input methods may
            // not support"; the gaze keyboard does not, and sends the text as for any field.
            else -> FieldRules(TextFieldKind.TEXT, suggestions = true, secureWindow = false)
        }
    }

    private val PASSWORD = FieldRules(TextFieldKind.PASSWORD, suggestions = false, secureWindow = true)
    private val NO_WORDS = FieldRules(TextFieldKind.TEXT, suggestions = false, secureWindow = false)

    // android.text.InputType (Android reference, "Constant Value").
    const val TYPE_MASK_CLASS = 0x0000000f
    const val TYPE_MASK_VARIATION = 0x00000ff0
    const val TYPE_NULL = 0
    const val TYPE_CLASS_TEXT = 1
    const val TYPE_CLASS_NUMBER = 2
    const val TYPE_CLASS_PHONE = 3
    const val TYPE_CLASS_DATETIME = 4
    const val TYPE_TEXT_VARIATION_URI = 0x10
    const val TYPE_TEXT_VARIATION_EMAIL_ADDRESS = 0x20
    const val TYPE_TEXT_VARIATION_PASSWORD = 0x80
    const val TYPE_TEXT_VARIATION_VISIBLE_PASSWORD = 0x90
    const val TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS = 0xd0
    const val TYPE_TEXT_VARIATION_WEB_PASSWORD = 0xe0
    const val TYPE_NUMBER_VARIATION_PASSWORD = 0x10
    const val TYPE_TEXT_FLAG_MULTI_LINE = 0x00020000
    const val TYPE_TEXT_FLAG_NO_SUGGESTIONS = 0x00080000

    // android.view.inputmethod.EditorInfo (Android reference, "Constant Value").
    const val IME_MASK_ACTION = 0x000000ff
    const val IME_ACTION_GO = 2
    const val IME_ACTION_SEARCH = 3
    const val IME_FLAG_NO_PERSONALIZED_LEARNING = 0x01000000
}
