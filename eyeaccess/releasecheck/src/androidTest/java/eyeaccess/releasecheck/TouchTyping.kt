package eyeaccess.releasecheck

import androidx.test.uiautomator.By

/** Types on the gaze keyboard by touching its keys, which it knows by their descriptions. */
internal class TouchTyping(private val app: AppDriver) {

    /** Waits for the keys. They may be on several pages, so any page will do. */
    fun awaitKeys() {
        app.awaitCondition("the keyboard's keys") { isKey(app.texts["keyboard_key_done"]) || moreKey() != null }
    }

    /** Types [text]: a character has a key of its own (Level A), or its group's key comes first (Level B). */
    fun type(text: String) {
        for (char in text) {
            if (char == ' ') {
                select("keyboard_key_space")
                continue
            }
            val key = char.toString()
            turnPagesTo("a key for the next character") { isKey(key) || groupWith(char) != null }
            if (!isKey(key)) {
                app.clickDescription(checkNotNull(groupWith(char)) { "The group of the next character has gone" })
                turnPagesTo("the next character in its group") { isKey(key) }
            }
            app.clickDescription(key)
        }
    }

    /** Selects the key described by the text called [name]. */
    fun select(name: String, vararg arguments: Any) {
        val description = app.texts.get(name, *arguments)
        turnPagesTo("the key \"$description\"") { isKey(description) }
        app.clickDescription(description)
    }

    /** Removes the text that the field had when the keyboard opened. */
    fun clear() {
        if (preview().isEmpty()) return
        select("keyboard_key_clear_description")
        select("keyboard_key_confirm_clear")
        app.awaitCondition("an empty text") { preview().isEmpty() }
    }

    /** The text typed so far, as accessibility services read it. */
    fun preview(): String {
        val empty = app.texts["keyboard_preview_empty"]
        val beginning = app.texts.beginning("keyboard_preview_description")
        return app.await("the typed text") {
            if (app.all(By.desc(empty)).isNotEmpty()) "" else app.textStarting(beginning)?.removePrefix(beginning)
        }
    }

    /** The suggested words shown now; waits until there is one. */
    fun suggestions(): List<String> {
        val beginning = app.texts.beginning("keyboard_key_suggestion_description")
        return app.await("a suggested word") {
            app.all(By.descStartsWith(beginning)).map { it.contentDescription.removePrefix(beginning) }.ifEmpty { null }
        }
    }

    private fun isKey(description: String): Boolean =
        app.attempt { app.all(By.desc(description)).firstOrNull { it.isClickable && it.isEnabled } } != null

    /** The description of the key for a group of letters, digits or symbols that has [char]. */
    private fun groupWith(char: Char): String? {
        if (!char.isLetter()) {
            val group = app.texts[if (char.isDigit()) "keyboard_key_digits" else "keyboard_key_symbols"]
            return group.takeIf(::isKey)
        }
        val beginning = app.texts.beginning("keyboard_key_letters_description")
        return app.attempt {
            app.all(By.descStartsWith(beginning)).map { it.contentDescription }
                .firstOrNull { char.toString() in it.removePrefix(beginning).split(", ") }
        }
    }

    private fun moreKey(): String? {
        val beginning = app.texts.beginning("keyboard_key_more")
        return app.attempt { app.all(By.descStartsWith(beginning)).firstOrNull { it.isClickable }?.contentDescription }
    }

    /** Turns the pages of keys with the More key until [shown]. */
    private fun turnPagesTo(what: String, shown: () -> Boolean) {
        repeat(MAX_KEY_PAGES) {
            if (shown()) return
            val more = moreKey()
            if (more == null) app.settle() else app.clickDescription(more)
        }
        app.awaitCondition(what, condition = shown)
    }

    private companion object {
        const val MAX_KEY_PAGES = 6
    }
}
