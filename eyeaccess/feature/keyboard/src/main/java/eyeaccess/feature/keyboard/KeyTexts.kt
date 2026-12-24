package eyeaccess.feature.keyboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import eyeaccess.core.engine.keyboard.Diacritic
import eyeaccess.core.engine.keyboard.GroupKind
import eyeaccess.core.engine.keyboard.Key
import eyeaccess.core.engine.keyboard.KeyboardLayouts
import eyeaccess.core.engine.keyboard.KeyboardSnapshot
import eyeaccess.core.engine.keyboard.ShiftState
import eyeaccess.core.model.KeyboardLanguage

/**
 * What a key shows ([label]) and what accessibility services read for it ([description]).
 * [active] marks Shift and Accent while they are on.
 */
internal data class KeyText(val label: String, val description: String, val active: Boolean = false)

/** How a key looks: Done stands out; an empty suggestion slot is quiet. */
internal enum class KeyLook { NORMAL, PRIMARY, SUGGESTION, EMPTY }

internal fun keyLook(key: Key): KeyLook = when (key) {
    Key.Done, Key.ConfirmClear, Key.Discard -> KeyLook.PRIMARY
    is Key.Suggestion -> KeyLook.SUGGESTION
    is Key.EmptySuggestion -> KeyLook.EMPTY
    else -> KeyLook.NORMAL
}

@Composable
internal fun keyText(key: Key, snapshot: KeyboardSnapshot): KeyText = when (key) {
    is Key.Insert -> {
        val typed = snapshot.typedChar(key.char).toString()
        KeyText(typed, typed)
    }
    is Key.Group -> when (key.kind) {
        GroupKind.LETTERS -> {
            // Greek groups list the marked vowels too; the label shows the plain letters.
            val plain = KeyboardLayouts.letters(snapshot.language).toSet()
            val letters = key.members.map { it.char }.filter { it in plain }.map { snapshot.typedChar(it) }
            KeyText(letters.joinToString(""), stringResource(R.string.keyboard_key_letters_description, letters.joinToString(", ")))
        }
        GroupKind.SYMBOLS -> KeyText(
            key.members.take(SYMBOLS_IN_LABEL).joinToString("") { it.char.toString() },
            stringResource(R.string.keyboard_key_symbols),
        )
        GroupKind.DIGITS -> KeyText("123", stringResource(R.string.keyboard_key_digits))
    }
    is Key.Suggestion -> KeyText(key.word, stringResource(R.string.keyboard_key_suggestion_description, key.word))
    is Key.EmptySuggestion -> KeyText("", stringResource(R.string.keyboard_key_no_suggestion))
    Key.Space -> stringResource(R.string.keyboard_key_space).let { KeyText(it, it) }
    Key.Backspace -> KeyText(stringResource(R.string.keyboard_key_backspace), stringResource(R.string.keyboard_key_backspace_description))
    Key.Done -> stringResource(R.string.keyboard_key_done).let { KeyText(it, it) }
    Key.Shift -> {
        val label = stringResource(R.string.keyboard_key_shift)
        val state = when (snapshot.shift) {
            ShiftState.OFF -> stringResource(R.string.keyboard_key_state_off)
            ShiftState.ONCE -> stringResource(R.string.keyboard_status_shift_once)
            ShiftState.LOCKED -> stringResource(R.string.keyboard_status_shift_locked)
        }
        KeyText(
            label = if (snapshot.shift == ShiftState.LOCKED) stringResource(R.string.keyboard_key_shift_locked) else label,
            description = "$label: $state",
            active = snapshot.shift != ShiftState.OFF,
        )
    }
    Key.Accent -> {
        val label = stringResource(R.string.keyboard_key_accent)
        val state = snapshot.mark?.let { markDescription(it) } ?: stringResource(R.string.keyboard_key_state_off)
        KeyText(
            label = when (snapshot.mark) {
                null -> label
                Diacritic.TONOS -> "$label ΄"
                Diacritic.DIALYTIKA -> "$label ¨"
                Diacritic.DIALYTIKA_TONOS -> "$label ΅"
            },
            description = "$label: $state",
            active = snapshot.mark != null,
        )
    }
    Key.Language -> when (snapshot.language) {
        KeyboardLanguage.ENGLISH -> KeyText(stringResource(R.string.keyboard_key_language_greek), stringResource(R.string.keyboard_key_language_to_greek))
        KeyboardLanguage.GREEK -> KeyText(stringResource(R.string.keyboard_key_language_english), stringResource(R.string.keyboard_key_language_to_english))
    }
    Key.Clear -> KeyText(stringResource(R.string.keyboard_key_clear), stringResource(R.string.keyboard_key_clear_description))
    Key.ConfirmClear -> stringResource(R.string.keyboard_key_confirm_clear).let { KeyText(it, it) }
    Key.Cancel -> stringResource(R.string.keyboard_cancel).let { KeyText(it, it) }
    Key.Discard -> stringResource(R.string.keyboard_key_discard).let { KeyText(it, it) }
    Key.More -> KeyText(
        label = stringResource(R.string.keyboard_key_more_label, snapshot.page + 1, snapshot.pageCount),
        description = stringResource(R.string.keyboard_key_more, snapshot.page + 1, snapshot.pageCount),
    )
    Key.Close -> when {
        snapshot.confirmingClear -> stringResource(R.string.keyboard_key_keep_text)
        snapshot.confirmingCancel -> stringResource(R.string.keyboard_key_keep_typing)
        else -> stringResource(R.string.keyboard_key_close)
    }.let { KeyText(it, it) }
}

@Composable
internal fun markDescription(mark: Diacritic): String = stringResource(
    when (mark) {
        Diacritic.TONOS -> R.string.keyboard_status_mark_tonos
        Diacritic.DIALYTIKA -> R.string.keyboard_status_mark_dialytika
        Diacritic.DIALYTIKA_TONOS -> R.string.keyboard_status_mark_both
    },
)

private const val SYMBOLS_IN_LABEL = 4
