package eyeaccess.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.semantics.SemanticsActions
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString

/**
 * Finds and operates screen elements by their text, waiting for each one as AppNavigationTest
 * does: content can appear a moment after an action, and every screen scrolls. A failure
 * message includes the semantics tree of every window.
 *
 * @param context has the texts of the language that the screens are shown in.
 * @param byTouch whether a control is touched, or selected as an accessibility service does it: in
 *   the largest type a control can be higher than the room that shows it, and a touch would miss it.
 */
internal class ScreenDriver(private val compose: ComposeTestRule, private val context: Context, private val byTouch: Boolean = true) {

    fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    fun quantityText(@PluralsRes id: Int, quantity: Int, vararg args: Any): String = context.resources.getQuantityString(id, quantity, *args)

    /** The language of the screens, such as "el". */
    val language: String get() = context.resources.configuration.locales[0].language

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
        val control = compose.onNode(matcher).scrollToIfScrollable()
        if (byTouch) control.performClick() else control.performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /**
     * Waits until [condition] holds while Compose keeps running, as it does in the app; fails with
     * [what] and the screen otherwise. [condition] runs on the test thread.
     *
     * [ComposeTestRule.waitUntil] runs pending composition work first and then advances the test
     * clock frame by frame. A plain sleep loop does not: under the v2 test APIs, recomposition and
     * effects (such as the start of the background camera session after a calibration is saved)
     * run only when the test advances the clock, so such a loop waited for something that could
     * not happen.
     */
    fun awaitCondition(what: String, timeoutMillis: Long = TIMEOUT_MILLIS, condition: () -> Boolean) {
        try {
            compose.waitUntil(timeoutMillis) { condition() }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Timed out after $timeoutMillis ms waiting for $what. Screen:\n${screen()}", timeout)
        }
    }

    companion object {
        const val TIMEOUT_MILLIS = 10_000L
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
