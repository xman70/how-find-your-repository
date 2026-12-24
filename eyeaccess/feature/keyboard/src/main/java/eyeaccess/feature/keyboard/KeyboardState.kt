package eyeaccess.feature.keyboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardController
import eyeaccess.core.engine.keyboard.KeyboardOutcome
import eyeaccess.core.engine.keyboard.KeyboardSnapshot
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.TextFieldKind

/**
 * Compose state around the pure [KeyboardController]: every change publishes a new
 * [snapshot]. The text lives only here and in the controller, in memory; it is deliberately not
 * saved with the screen's state, so it never reaches a saved-state bundle (ADR-015).
 */
@Stable
class KeyboardState internal constructor(private val controller: KeyboardController) {

    var snapshot: KeyboardSnapshot by mutableStateOf(controller.snapshot())
        private set

    /** Selections of selectable keys so far, for KSPC (TP-UX-02). */
    val selections: Int get() = controller.selections

    /** Changes of the text so far. */
    val textChanges: Int get() = controller.textChanges

    fun select(key: Key): KeyboardOutcome {
        val outcome = controller.select(key)
        snapshot = controller.snapshot()
        return outcome
    }

    internal fun setCells(count: Int) {
        controller.setCells(count)
        snapshot = controller.snapshot()
    }

    internal fun refresh() {
        controller.refresh()
        snapshot = controller.snapshot()
    }
}

/**
 * The keyboard of one text entry. Whoever asked for the text may hold it while the entry is open:
 * the keyboard then goes on where it was when Android rebuilds the screen, for example because the
 * phone was turned. It is in memory only, like the text itself (ADR-015); whoever holds it lets it
 * go when the entry ends.
 */
class OpenKeyboard {
    internal var state: KeyboardState? = null
}

/**
 * The [KeyboardState] of the text entry [keyboard]: the one it already has, or a new one that
 * starts with [initialText]. Suggestions come from [wordLists], which load in the background; the
 * suggestion slots are there from the start, so no key moves when a list arrives.
 */
@Composable
fun rememberKeyboardState(
    keyboard: OpenKeyboard,
    kind: TextFieldKind,
    initialText: String,
    maxLength: Int,
    language: KeyboardLanguage?,
    wordLists: WordLists?,
): KeyboardState {
    val appLanguage = appKeyboardLanguage()
    val state = remember(keyboard) {
        keyboard.state
            ?: newKeyboardState(kind, initialText, maxLength, language ?: appLanguage, wordLists).also { keyboard.state = it }
    }
    KeepSuggestionsCurrent(state, wordLists)
    return state
}

internal fun newKeyboardState(
    kind: TextFieldKind,
    initialText: String,
    maxLength: Int,
    language: KeyboardLanguage,
    wordLists: WordLists?,
): KeyboardState = KeyboardState(
    KeyboardController(
        kind = kind,
        initialText = initialText,
        maxLength = maxLength,
        startLanguage = language,
        suggestionSlots = wordLists != null,
    ) { wordLists?.predictorFor(it) },
)

/** Starts loading the word lists and refreshes [state]'s suggestions as each list arrives. */
@Composable
internal fun KeepSuggestionsCurrent(state: KeyboardState, wordLists: WordLists?) {
    if (wordLists == null) return
    LaunchedEffect(state, wordLists) {
        wordLists.load()
        wordLists.predictors.collect { state.refresh() }
    }
}

/** Greek when the app is shown in Greek, otherwise English. */
@Composable
internal fun appKeyboardLanguage(): KeyboardLanguage {
    val locales = LocalConfiguration.current.locales
    return if (!locales.isEmpty && locales[0].language == "el") KeyboardLanguage.GREEK else KeyboardLanguage.ENGLISH
}
