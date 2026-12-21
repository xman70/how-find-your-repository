package eyeaccess.spike.keyboard

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.annotation.IdRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.model.TextFieldKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.net.DatagramSocket
import java.net.SocketException
import eyeaccess.feature.keyboard.R as KeyboardR

/**
 * TEST_PLAN TP-SPIKE-03: Spike B, the gaze keyboard as an input method (ADR-047), on an emulator.
 * The keyboard is turned on and chosen with the shell's `ime` command, as a user would in
 * Android's keyboard settings, and typed on by touch through the keys' accessibility labels:
 * - the app requests no permission and cannot open a network socket;
 * - the input method is declared as ADR-047 says, and its field rules use the platform's values
 *   and read real text fields correctly;
 * - typed text reaches the field only with Done, and the keyboard never shows the field's text;
 * - passwords are masked, offered no suggestions, and the keyboard window is secure only then;
 * - the bar deletes in the field and hides the keyboard, and Back asks before dropping text.
 *
 * Every typed text here is test text. The log lines (tag EyeAccessTest) hold states and counts.
 */
@RunWith(AndroidJUnit4::class)
class GazeInputMethodTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var scenario: ActivityScenario<KeyboardIntroActivity>
    private lateinit var info: InputMethodInfo

    @Before
    fun chooseTheGazeKeyboard() {
        val ours = ComponentName(context, GazeInputMethodService::class.java)
        info = context.getSystemService(InputMethodManager::class.java).inputMethodList.single { it.component == ours }
        shell("ime enable ${info.id}")
        shell("ime set ${info.id}")
        scenario = ActivityScenario.launch(KeyboardIntroActivity::class.java)
    }

    @After
    fun restoreTheKeyboards() {
        if (::scenario.isInitialized) scenario.close()
        // Back to the emulator's own keyboards, with this one turned off again.
        shell("ime reset")
    }

    @Test
    fun theAppHasNoPermissionAndNoNetwork() {
        val requested = packageInfo().requestedPermissions.orEmpty().toList()
        // Only the signature-protected permission that AndroidX Core declares for the app itself.
        assertTrue("Requested permissions: $requested", requested.all { it == "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" })
        assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission(Manifest.permission.INTERNET))
        assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission(Manifest.permission.CAMERA))
        // Without INTERNET, Android refuses to create a network socket for the app's process.
        val refused = assertThrows(SocketException::class.java) { DatagramSocket().close() }
        Log.i(TAG, "TP-SPIKE-03 network: requested=${requested.size} socket refused (${refused.message})")
    }

    @Test
    fun theInputMethodIsDeclaredAsTheSpikeSays() {
        assertEquals(KeyboardIntroActivity::class.java.name, info.settingsActivity)
        assertEquals(Manifest.permission.BIND_INPUT_METHOD, info.serviceInfo.permission)
        Log.i(TAG, "TP-SPIKE-03 declared: id=${info.id} subtypes=${info.subtypeCount}")
    }

    @Test
    fun fieldRulesUseThePlatformValuesAndReadRealFields() {
        assertEquals(InputType.TYPE_MASK_CLASS, FieldPolicy.TYPE_MASK_CLASS)
        assertEquals(InputType.TYPE_MASK_VARIATION, FieldPolicy.TYPE_MASK_VARIATION)
        assertEquals(InputType.TYPE_NULL, FieldPolicy.TYPE_NULL)
        assertEquals(InputType.TYPE_CLASS_TEXT, FieldPolicy.TYPE_CLASS_TEXT)
        assertEquals(InputType.TYPE_CLASS_NUMBER, FieldPolicy.TYPE_CLASS_NUMBER)
        assertEquals(InputType.TYPE_CLASS_PHONE, FieldPolicy.TYPE_CLASS_PHONE)
        assertEquals(InputType.TYPE_CLASS_DATETIME, FieldPolicy.TYPE_CLASS_DATETIME)
        assertEquals(InputType.TYPE_TEXT_VARIATION_URI, FieldPolicy.TYPE_TEXT_VARIATION_URI)
        assertEquals(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, FieldPolicy.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD, FieldPolicy.TYPE_TEXT_VARIATION_PASSWORD)
        assertEquals(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, FieldPolicy.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        assertEquals(InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, FieldPolicy.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
        assertEquals(InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, FieldPolicy.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        assertEquals(InputType.TYPE_NUMBER_VARIATION_PASSWORD, FieldPolicy.TYPE_NUMBER_VARIATION_PASSWORD)
        assertEquals(InputType.TYPE_TEXT_FLAG_MULTI_LINE, FieldPolicy.TYPE_TEXT_FLAG_MULTI_LINE)
        assertEquals(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, FieldPolicy.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        assertEquals(EditorInfo.IME_MASK_ACTION, FieldPolicy.IME_MASK_ACTION)
        assertEquals(EditorInfo.IME_ACTION_GO, FieldPolicy.IME_ACTION_GO)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, FieldPolicy.IME_ACTION_SEARCH)
        assertEquals(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING, FieldPolicy.IME_FLAG_NO_PERSONALIZED_LEARNING)

        // Platform text fields fill in the EditorInfo the input method receives.
        val text = InputType.TYPE_CLASS_TEXT
        val cases = listOf(
            Field(text or InputType.TYPE_TEXT_VARIATION_PASSWORD, 0, FieldRules(TextFieldKind.PASSWORD, false, true)),
            Field(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, 0, FieldRules(TextFieldKind.PASSWORD, false, true)),
            Field(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, 0, FieldRules(TextFieldKind.PASSWORD, false, true)),
            Field(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, 0, FieldRules(TextFieldKind.PASSWORD, false, true)),
            Field(text or InputType.TYPE_TEXT_VARIATION_URI, EditorInfo.IME_ACTION_GO, FieldRules(TextFieldKind.URL, false, false)),
            Field(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 0, FieldRules(TextFieldKind.URL, false, false)),
            Field(text, EditorInfo.IME_ACTION_SEARCH, FieldRules(TextFieldKind.SEARCH, true, false)),
            Field(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 0, FieldRules(TextFieldKind.TEXT, false, false)),
            Field(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, 0, FieldRules(TextFieldKind.TEXT, true, false)),
            Field(InputType.TYPE_CLASS_PHONE, 0, FieldRules(TextFieldKind.TEXT, false, false)),
        )
        var read = emptyList<FieldRules>()
        instrumentation.runOnMainSync {
            read = cases.map { case ->
                val field = EditText(context).apply {
                    inputType = case.inputType
                    imeOptions = case.imeOptions
                }
                val editorInfo = EditorInfo()
                field.onCreateInputConnection(editorInfo)
                FieldPolicy.rulesFor(editorInfo.inputType, editorInfo.imeOptions)
            }
        }
        cases.zip(read).forEach { (case, rules) -> assertEquals("inputType ${case.inputType}, imeOptions ${case.imeOptions}", case.expected, rules) }
    }

    @Test
    fun typedTextReachesTheFieldOnlyWithDone() {
        openKeyboardOn(R.id.practice_text, TextFieldKind.TEXT)
        // Ordinary text: the suggestion slots are there.
        awaitNode(suggestionSlot(), "a suggestion slot")
        typeText("Hi")
        assertEquals("Nothing reaches the field before Done", "", fieldText(R.id.practice_text))
        selectKey(text(KeyboardR.string.keyboard_key_done))
        awaitCondition("the text to reach the field") { fieldText(R.id.practice_text) == "Hi" }
        // The keyboard starts again, empty.
        awaitNode(hasContentDescription(text(KeyboardR.string.keyboard_preview_empty)), "the empty preview")
        Log.i(TAG, "TP-SPIKE-03 typing: committed on Done only")
    }

    @Test
    fun theKeyboardNeverShowsTheFieldsText() {
        setFieldText(R.id.practice_text, FIELD_CANARY)
        openKeyboardOn(R.id.practice_text, TextFieldKind.TEXT)
        awaitNode(hasContentDescription(text(KeyboardR.string.keyboard_preview_empty)), "the empty preview")
        assertTrue(
            "The keyboard shows the field's text",
            compose.onAllNodes(hasText(FIELD_CANARY, substring = true) or hasContentDescription(FIELD_CANARY, substring = true))
                .fetchSemanticsNodes().isEmpty(),
        )
        typeText("X")
        selectKey(text(KeyboardR.string.keyboard_key_done))
        // Inserted at the cursor, after the field's own text, which stays as it was.
        awaitCondition("the text to reach the field") { fieldText(R.id.practice_text) == FIELD_CANARY + "X" }
        Log.i(TAG, "TP-SPIKE-03 field text: never shown by the keyboard")
    }

    @Test
    fun passwordsAreMaskedWithoutSuggestionsInASecureWindow() {
        openKeyboardOn(R.id.practice_password, TextFieldKind.PASSWORD)
        awaitCondition("the keyboard window to be secure") { GazeInputMethodService.instance?.windowIsSecure == true }
        assertFalse("A password field offers suggestions", exists(suggestionSlot()))
        typeText("qz")
        awaitNode(hasContentDescription(text(KeyboardR.string.keyboard_preview_password_description, 2)), "the masked password preview")
        assertTrue(
            "The typed password is exposed",
            compose.onAllNodes(hasText("qz", substring = true) or hasContentDescription("qz", substring = true)).fetchSemanticsNodes().isEmpty(),
        )
        selectKey(text(KeyboardR.string.keyboard_key_done))
        awaitCondition("the password to reach the field") { fieldText(R.id.practice_password) == "qz" }

        // An ordinary field next: the window is no longer secure.
        openKeyboardOn(R.id.practice_text, TextFieldKind.TEXT)
        awaitCondition("the keyboard window to be no longer secure") { GazeInputMethodService.instance?.windowIsSecure == false }
        Log.i(TAG, "TP-SPIKE-03 password: masked, no suggestions, secure window only for the password field")
    }

    @Test
    fun theBarDeletesInTheFieldAndHidesTheKeyboard() {
        setFieldText(R.id.practice_text, "abc")
        openKeyboardOn(R.id.practice_text, TextFieldKind.TEXT)
        clickNode(hasText(text(R.string.keyboard_bar_delete)) and hasClickAction())
        awaitCondition("one character to be deleted in the field") { fieldText(R.id.practice_text) == "ab" }
        clickNode(hasText(text(R.string.keyboard_bar_hide)) and hasClickAction())
        awaitCondition("the keyboard to hide") { GazeInputMethodService.instance?.isInputViewShown != true }
        Log.i(TAG, "TP-SPIKE-03 bar: delete in field and hide work")
    }

    @Test
    fun backAsksBeforeDroppingTypedText() {
        openKeyboardOn(R.id.practice_text, TextFieldKind.TEXT)
        typeText("A")
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitNode(hasText(text(KeyboardR.string.keyboard_question_cancel), substring = true), "the discard question")
        assertTrue("Back closed the keyboard without asking", GazeInputMethodService.instance?.isInputViewShown == true)
        selectKey(text(KeyboardR.string.keyboard_key_discard))
        awaitCondition("the keyboard to hide") { GazeInputMethodService.instance?.isInputViewShown != true }
        assertEquals("Discarded text reached the field", "", fieldText(R.id.practice_text))
        Log.i(TAG, "TP-SPIKE-03 back: asks before dropping typed text")
    }

    // --- Helpers ---

    private class Field(val inputType: Int, val imeOptions: Int, val expected: FieldRules)

    private fun packageInfo(): PackageInfo {
        val manager = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
    }

    /** Focuses the practice field and asks for the keyboard until the gaze keyboard is shown for it. */
    private fun openKeyboardOn(@IdRes fieldId: Int, kind: TextFieldKind) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (true) {
            scenario.onActivity { activity ->
                val field = activity.findViewById<EditText>(fieldId)
                field.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(field, 0)
            }
            if (awaitShown(kind, RETRY_MILLIS)) break
            if (SystemClock.uptimeMillis() > deadline) {
                val ime = GazeInputMethodService.instance
                throw AssertionError("The gaze keyboard was not shown for a $kind field: running=${ime != null}, shown=${ime?.isInputViewShown}, rules=${ime?.currentRules}")
            }
        }
        compose.waitForIdle()
        awaitNode(hasContentDescription(text(KeyboardR.string.keyboard_key_done)) and hasClickAction(), "the Done key")
    }

    private fun awaitShown(kind: TextFieldKind, timeoutMillis: Long): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            val ime = GazeInputMethodService.instance
            if (ime != null && ime.isInputViewShown && ime.currentRules?.kind == kind) return true
            SystemClock.sleep(POLL_MILLIS)
        }
        return false
    }

    private fun setFieldText(@IdRes fieldId: Int, value: String) {
        scenario.onActivity { activity ->
            activity.findViewById<EditText>(fieldId).apply {
                setText(value)
                setSelection(value.length)
            }
        }
    }

    private fun fieldText(@IdRes fieldId: Int): String {
        var value = ""
        scenario.onActivity { value = it.findViewById<EditText>(fieldId).text.toString() }
        return value
    }

    private fun awaitCondition(what: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (!condition()) {
            if (SystemClock.uptimeMillis() > deadline) throw AssertionError("Timed out waiting for $what")
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    private fun awaitNode(matcher: SemanticsMatcher, what: String) {
        try {
            compose.waitUntil(TIMEOUT_MILLIS) { exists(matcher) }
        } catch (timeout: Throwable) {
            throw AssertionError("Timed out waiting for $what", timeout)
        }
    }

    private fun exists(matcher: SemanticsMatcher): Boolean = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun clickNode(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performClick()
        compose.waitForIdle()
    }

    /** Types [value] with the keys shown: a key of its own, or the letter's group and then the letter. */
    private fun typeText(value: String) {
        for (char in value) {
            val letter = hasContentDescription(char.toString()) and hasClickAction()
            val group = letterGroupWith(char) and hasClickAction()
            onPageWith(letter or group, "a key for '$char'")
            if (exists(letter)) {
                clickNode(letter)
            } else {
                clickNode(group)
                selectKey(char.toString())
            }
        }
    }

    /** Selects the key labelled [description], turning pages with More if it is on another page. */
    private fun selectKey(description: String) {
        val key = hasContentDescription(description) and hasClickAction()
        onPageWith(key, "the key \"$description\"")
        clickNode(key)
    }

    private fun onPageWith(matcher: SemanticsMatcher, what: String) {
        awaitNode(hasClickAction() and (matcher or moreKey()), what)
        repeat(MAX_PAGES) {
            if (exists(matcher)) return
            if (!exists(moreKey())) return@repeat
            clickNode(moreKey())
        }
        if (!exists(matcher)) throw AssertionError("No page shows $what")
    }

    private fun moreKey(): SemanticsMatcher {
        val prefix = text(KeyboardR.string.keyboard_key_more, 0, 0).substringBefore("0")
        return SemanticsMatcher("the More key") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(prefix) }
        } and hasClickAction()
    }

    private fun letterGroupWith(char: Char): SemanticsMatcher {
        val prefix = text(KeyboardR.string.keyboard_key_letters_description, "")
        return SemanticsMatcher("the letter group with '$char'") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any {
                it.startsWith(prefix) && char.toString() in it.removePrefix(prefix).split(", ")
            }
        }
    }

    private fun suggestionSlot(): SemanticsMatcher {
        val suggested = text(KeyboardR.string.keyboard_key_suggestion_description, "")
        val none = text(KeyboardR.string.keyboard_key_no_suggestion)
        return SemanticsMatcher("a suggestion slot") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == none || it.startsWith(suggested) }
        }
    }

    private fun text(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun shell(command: String): String {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private companion object {
        const val TAG = "EyeAccessTest"
        const val TIMEOUT_MILLIS = 15_000L
        const val RETRY_MILLIS = 2_000L
        const val POLL_MILLIS = 50L
        const val MAX_PAGES = 6
        const val FIELD_CANARY = "fieldcanary"
    }
}
