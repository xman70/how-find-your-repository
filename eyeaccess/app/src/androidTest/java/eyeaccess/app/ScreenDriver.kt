package eyeaccess.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.semantics.SemanticsActions
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString

/**
 * Finds and operates screen elements by their text, waiting for each one as AppNavigationTest
 * does: content can appear a moment after an action, and every screen scrolls. A failure
 * message includes the semantics tree of every window.
 */
internal class ScreenDriver(private val compose: ComposeTestRule, private val context: Context) {

    fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /** The semantics tree of every window, for failure messages. */
    fun screen(): String =
        runCatching { compose.onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE) }
            .getOrElse { "(semantics tree unavailable: $it)" }

    fun awaitNode(matcher: SemanticsMatcher, what: String, timeoutMillis: Long = TIMEOUT_MILLIS) {
        try {
            compose.waitUntil(timeoutMillis) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (failure: Throwable) {
            throw AssertionError("$what did not appear within $timeoutMillis ms. Screen:\n${screen()}", failure)
        }
    }

    /** Waits for the node, scrolls it into view and checks that it is displayed. */
    fun assertShown(matcher: SemanticsMatcher, what: String) {
        awaitNode(matcher, what)
        try {
            compose.onNode(matcher).scrollToIfScrollable().assertIsDisplayed()
        } catch (failure: Throwable) {
            throw AssertionError("$what is not displayed. Screen:\n${screen()}", failure)
        }
    }

    fun assertHeading(@StringRes id: Int) {
        val title = text(id)
        assertShown(hasText(title) and isHeading(), "Heading \"$title\"")
    }

    fun click(label: String) {
        val matcher = hasText(label) and hasClickAction()
        awaitNode(matcher, "Control \"$label\"")
        compose.onNode(matcher).scrollToIfScrollable().performClick()
        compose.waitForIdle()
    }

    /** Polls [condition] off the main thread until it holds; fails with [what] and the screen otherwise. */
    fun awaitCondition(what: String, timeoutMillis: Long = TIMEOUT_MILLIS, condition: () -> Boolean) {
        val deadline = System.nanoTime() + timeoutMillis * 1_000_000L
        while (!condition()) {
            if (System.nanoTime() > deadline) {
                throw AssertionError("Timed out after $timeoutMillis ms waiting for $what. Screen:\n${screen()}")
            }
            Thread.sleep(POLL_MILLIS)
        }
    }

    companion object {
        const val TIMEOUT_MILLIS = 10_000L
        private const val POLL_MILLIS = 100L
    }
}

/**
 * Scrolls the node into view when it is inside scrolling content. Controls in a screen's fixed
 * header (Back, the heading) or its scroll bar have no scrolling parent and are already shown.
 */
internal fun SemanticsNodeInteraction.scrollToIfScrollable(): SemanticsNodeInteraction {
    var parent = fetchSemanticsNode().parent
    while (parent != null) {
        if (parent.config.contains(SemanticsActions.ScrollBy)) return performScrollTo()
        parent = parent.parent
    }
    return this
}
