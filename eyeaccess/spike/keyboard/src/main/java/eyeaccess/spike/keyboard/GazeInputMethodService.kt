package eyeaccess.spike.keyboard

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextEntryResult
import eyeaccess.core.model.TextFieldKind
import eyeaccess.feature.keyboard.WordLists
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlin.math.roundToInt

/**
 * Phase 7 Spike B (ADR-047): the gaze keyboard as an Android input method. Not for users.
 *
 * - It shows the app's own `KeyboardScreen`, unchanged, in the keyboard window. The typed text
 *   stays in the keyboard until the user chooses Done, which sends it to the field with
 *   `commitText`; Cancel and Hide close the keyboard and drop it.
 * - From the field it reads only `inputType` and `imeOptions` ([FieldPolicy]). It never reads
 *   the field's text, selection, hint, label or extras, so the keyboard always starts empty.
 * - It stores, logs and sends nothing, and learns nothing; its app has no network permission
 *   (TEST_PLAN TP-PRIV-01 and TP-PRIV-05).
 * - The keys respond to taps: a touch, Switch Access, or Spike A's dwell taps. It has no camera.
 */
class GazeInputMethodService : InputMethodService(), OnBackPressedDispatcherOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val scope = MainScope()
    private lateinit var wordLists: WordLists

    /** The field being typed for; null while the keyboard is hidden. Read by the composition. */
    private var session by mutableStateOf<KeyboardSession?>(null)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    /**
     * The keyboard's Back handling (it asks before dropping typed text). The system Back key
     * reaches it through [onKeyDown] and [onKeyUp]; nothing else calls it.
     */
    override val onBackPressedDispatcher = OnBackPressedDispatcher()

    override fun onCreate() {
        super.onCreate()
        // Nothing is restored, and nothing is ever saved: Compose needs a registry to run.
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        wordLists = WordLists(assets, scope)
        window.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
            decor.setViewTreeOnBackPressedDispatcherOwner(this)
        }
        instance = this
    }

    override fun onCreateInputView(): View {
        val content = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(this@GazeInputMethodService))
            setContent {
                KeyboardWindow(
                    session = session,
                    wordLists = wordLists,
                    backOwner = this@GazeInputMethodService,
                    onResult = ::onResult,
                    onAction = ::onAction,
                )
            }
        }
        return KeyboardFrame(this).apply { addView(content) }
    }

    /**
     * The reference: the default runs in fullscreen in landscape. The gaze keyboard never does,
     * so the framework never copies the field's text into an extract view.
     */
    override fun onEvaluateFullscreenMode(): Boolean = false

    /**
     * Shown even when a physical keyboard is attached: the gaze keyboard is for people who may
     * not be able to use one. The reference recommends calling the default and returning true
     * when it does; this returns true in every case.
     */
    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        val rules = FieldPolicy.rulesFor(editorInfo?.inputType ?: 0, editorInfo?.imeOptions ?: 0)
        val current = session
        // A restart on the same field keeps what the user has typed in the keyboard so far.
        if (!restarting || current == null || current.rules != rules) {
            session = newSession(rules)
        }
        setSecure(rules.secureWindow)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        // The keyboard is hidden: the text typed in it and not sent is dropped.
        session = null
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.repeatCount == 0 && handlesBack()) {
            event.startTracking()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.isTracking && !event.isCanceled && handlesBack()) {
            // The keyboard's own Back: it asks before dropping changed text, as in the app.
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        session = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        scope.cancel()
        super.onDestroy()
    }

    private fun handlesBack(): Boolean = isInputViewShown && session != null && onBackPressedDispatcher.hasEnabledCallbacks()

    private fun newSession(rules: FieldRules): KeyboardSession {
        val label = getString(if (rules.kind == TextFieldKind.PASSWORD) R.string.keyboard_label_password else R.string.keyboard_label_text)
        return KeyboardSession(
            rules = rules,
            request = TextEntryRequest(label = label, kind = rules.kind),
            offerNextKeyboard = shouldOfferSwitchingToNextInputMethod(),
        )
    }

    private fun onResult(result: TextEntryResult) {
        val current = session ?: return
        when (result) {
            is TextEntryResult.Done -> {
                // newCursorPosition 1: the cursor goes after the inserted text (InputConnection).
                if (result.text.isNotEmpty()) currentInputConnection?.commitText(result.text, 1)
                session = newSession(current.rules)
            }
            TextEntryResult.Cancelled -> {
                session = newSession(current.rules)
                requestHideSelf(0)
            }
        }
    }

    private fun onAction(action: BarAction) {
        when (action) {
            // The field's own action (Search, Go, Send), or a new line where it has none.
            BarAction.ENTER -> if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            // One press of the Delete key, as on a physical keyboard: it also deletes a selection,
            // which deleting around the cursor would not, and needs nothing read from the field.
            BarAction.DELETE -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            BarAction.NEXT_KEYBOARD -> if (!switchToNextInputMethod(false)) showPicker()
            BarAction.CHOOSE_KEYBOARD -> showPicker()
            BarAction.HIDE -> requestHideSelf(0)
        }
    }

    private fun showPicker() {
        getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
    }

    private fun setSecure(secure: Boolean) {
        val keyboardWindow = window.window ?: return
        if (secure) {
            keyboardWindow.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            keyboardWindow.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** For the instrumented tests (TEST_PLAN TP-SPIKE-03): the rules of the field being typed for. */
    internal val currentRules: FieldRules? get() = session?.rules

    /** For the instrumented tests: whether the keyboard window is marked secure. */
    internal val windowIsSecure: Boolean
        get() = (window.window?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE != 0

    internal companion object {
        /** The keyboard window's height, as a share of the screen's (ADR-047). */
        const val HEIGHT_FRACTION = 0.6

        /** The running input method, for the instrumented tests. */
        @Volatile
        var instance: GazeInputMethodService? = null
            private set
    }
}

/**
 * One field's keyboard. A new session, with a new [request], starts the keyboard empty: the
 * request's identity is the keyboard's memory key.
 */
internal class KeyboardSession(
    val rules: FieldRules,
    val request: TextEntryRequest,
    val offerNextKeyboard: Boolean,
)

/**
 * The keyboard window's content at a fixed share of the screen height, so the keys stay large
 * enough (ADR-008). The framework adds the input view with a height that wraps its content.
 */
private class KeyboardFrame(context: Context) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = (resources.displayMetrics.heightPixels * GazeInputMethodService.HEIGHT_FRACTION).roundToInt()
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
    }
}
