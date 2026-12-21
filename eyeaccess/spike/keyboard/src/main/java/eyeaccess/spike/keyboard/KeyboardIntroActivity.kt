package eyeaccess.spike.keyboard

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import kotlin.math.roundToInt

/**
 * The keyboard spike's explanation screen (ADR-047): the launcher activity and the input
 * method's settings screen. It says what the keyboard does, what it reads and keeps, and how to
 * turn it on and off, and it has two practice fields. Android saves neither field's text with
 * the screen's state, and neither is offered to autofill services. Plain views, so that the
 * practice fields are the platform's own text fields, as in other apps.
 */
class KeyboardIntroActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = dp(PADDING_DP)
            setPadding(padding, padding, padding, padding)
        }
        column.addView(text(R.string.intro_title, HEADING_SP, heading = true))
        column.addView(text(R.string.intro_experimental, BODY_SP))
        for ((title, body) in SECTIONS) {
            column.addView(text(title, SUBHEADING_SP, heading = true))
            column.addView(text(body, BODY_SP))
        }
        column.addView(button(R.string.intro_open_settings) { openKeyboardSettings() })
        column.addView(button(R.string.intro_choose_keyboard) { getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() })
        column.addView(text(R.string.intro_practice_title, SUBHEADING_SP, heading = true))
        column.addView(text(R.string.intro_practice_body, BODY_SP))
        addPracticeField(column, R.id.practice_text, R.string.intro_practice_text, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        addPracticeField(column, R.id.practice_password, R.string.intro_practice_password, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        // The system bars, and the keyboard (adjustResize), pad the screen instead of covering it.
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(column) })
    }

    private fun openKeyboardSettings() {
        // The reference: "In some cases, a matching Activity may not exist, so ensure you
        // safeguard against this."
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.intro_settings_missing, Toast.LENGTH_LONG).show()
        }
    }

    private fun addPracticeField(column: LinearLayout, @IdRes id: Int, @StringRes label: Int, type: Int) {
        val caption = text(label, BODY_SP).apply { labelFor = id }
        val field = EditText(this).apply {
            this.id = id
            inputType = type
            minHeight = dp(TARGET_DP)
            // Not saved with the screen's state, and not offered to autofill services.
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        column.addView(caption)
        column.addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun text(@StringRes id: Int, sizeSp: Float, heading: Boolean = false) = TextView(this).apply {
        setText(id)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        isAccessibilityHeading = heading
        setPadding(0, dp(GAP_DP), 0, dp(GAP_DP))
    }

    private fun button(@StringRes label: Int, onClick: () -> Unit) = Button(this).apply {
        setText(label)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, BODY_SP)
        minHeight = dp(TARGET_DP)
        setOnClickListener { onClick() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        val SECTIONS = listOf(
            R.string.intro_what_title to R.string.intro_what_body,
            R.string.intro_privacy_title to R.string.intro_privacy_body,
            R.string.intro_turn_on_title to R.string.intro_turn_on_body,
        )
        const val PADDING_DP = 16
        const val GAP_DP = 6
        const val TARGET_DP = 64
        const val HEADING_SP = 26f
        const val SUBHEADING_SP = 22f
        const val BODY_SP = 18f
    }
}
