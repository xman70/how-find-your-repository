package eyeaccess.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import eyeaccess.feature.keyboard.R as KeyboardR

/**
 * Types on the gaze keyboard, which shows letters in groups and its keys on several pages.
 *
 * @param press presses the one key that matches: by touch, or with the pointer.
 */
internal class KeyboardDriver(
    private val compose: ComposeTestRule,
    private val screens: ScreenDriver,
    private val press: (SemanticsMatcher) -> Unit,
) {
    /** Types [text] with the keys shown: a key of its own (Level A) or the letter's group (Level B). */
    fun typeText(text: String) {
        for (char in text) {
            if (char == ' ') {
                selectKey(screens.text(KeyboardR.string.keyboard_key_space))
                continue
            }
            val letter = hasContentDescription(char.toString()) and hasClickAction()
            val group = letterGroupWith(char) and hasClickAction()
            onPageWith(letter or group, "a key for '$char'")
            if (exists(letter)) {
                press(letter)
            } else {
                press(group)
                selectKey(char.toString())
            }
        }
    }

    /** Selects the key labelled [description], turning pages with More if it is on another page. */
    fun selectKey(description: String) {
        val key = hasContentDescription(description) and hasClickAction()
        onPageWith(key, "the key \"$description\"")
        press(key)
    }

    private fun onPageWith(matcher: SemanticsMatcher, what: String) {
        screens.awaitNode(hasClickAction() and (matcher or moreKey()), what)
        repeat(MAX_PAGES) {
            if (exists(matcher)) return
            if (!exists(moreKey())) return@repeat
            press(moreKey())
        }
        if (!exists(matcher)) throw AssertionError("No page shows $what. Screen:\n${screens.screen()}")
    }

    private fun exists(matcher: SemanticsMatcher): Boolean = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun moreKey(): SemanticsMatcher {
        val prefix = screens.text(KeyboardR.string.keyboard_key_more, 0, 0).substringBefore("0")
        return SemanticsMatcher("the More key") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(prefix) }
        } and hasClickAction()
    }

    private fun letterGroupWith(char: Char): SemanticsMatcher {
        val prefix = screens.text(KeyboardR.string.keyboard_key_letters_description, "")
        return SemanticsMatcher("the letter group with '$char'") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any {
                it.startsWith(prefix) && char.toString() in it.removePrefix(prefix).split(", ")
            }
        }
    }

    private companion object {
        const val MAX_PAGES = 6
    }
}
