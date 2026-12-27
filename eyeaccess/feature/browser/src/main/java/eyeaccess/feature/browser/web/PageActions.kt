package eyeaccess.feature.browser.web

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.webkit.WebView
import eyeaccess.core.engine.browser.PageElement
import eyeaccess.core.engine.browser.PageElementParser
import eyeaccess.core.engine.browser.PageElements
import eyeaccess.core.engine.browser.PageFieldKind
import eyeaccess.core.engine.browser.ScriptValues
import eyeaccess.core.engine.browser.SelectOptions
import eyeaccess.core.engine.browser.SelectOptionsParser
import eyeaccess.core.engine.browser.TapTargetParser
import eyeaccess.feature.browser.session.BrowserTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.random.Random

/**
 * What the gaze browser does inside a page: list the elements, activate one, put typed text into
 * a field, read a field so it can be edited, choose from a list and scroll (ARCHITECTURE §11).
 * Every action runs a script from [PageScripts] or [ActionScripts] in the tab's current page and
 * gives up after [TIMEOUT_MILLIS]; a page that never answers gives null or false, never a hang.
 *
 * Elements are found again by their token, valid until the next [collect]. The page property that
 * holds the tokens gets a new random name per instance; it is not a secret, since the page can
 * list its own properties, only unlikely to collide with the page's own names.
 */
internal class PageActions(private val tab: BrowserTab) {

    private val storeKey: String = "__eyeaccess_" + Random.nextLong().toULong().toString(16)

    /** The elements on the visible part of the page, in the web view's own pixels. */
    suspend fun collect(): PageElements {
        val width = viewWidth() ?: return PageElements.EMPTY
        return PageElementParser.parse(evaluate(PageScripts.collectElements(storeKey, width)))
    }

    private suspend fun viewWidth(): Int? = withContext(Dispatchers.Main.immediate) {
        tab.webView?.takeIf { it.width > 0 && it.height > 0 }?.width
    }

    /**
     * Activates a link, button, checkbox, option or other control with a finger tap at its
     * centre, as the R7 spike chose (DECISIONS.md ADR-029): a tap is a user gesture, so it also
     * follows links that open a new window and gives pages trusted pointer, touch, mouse and
     * click events, which a script's `click()` does not. The element is measured again just
     * before the tap, after scrolling it into view if needed, by its token from the last
     * [collect]; nothing is listed again in between, so the tap cannot land on another element.
     * False when the element is gone, out of view or now covered by something else.
     *
     * A checkbox or round button that the website hides is worked by a click on its label instead.
     */
    suspend fun activate(element: PageElement): Boolean {
        if (element.byLabel) return ScriptValues.isTrue(evaluate(ActionScripts.clickLabel(storeKey, element.token)))
        val width = viewWidth() ?: return false
        val target = TapTargetParser.parse(evaluate(ActionScripts.tapTarget(storeKey, element.token, width)))
        if (target == null || target.covered) return false
        return tap(target.bounds.centerX, target.bounds.centerY)
    }

    /** Focuses a text field, so the page shows it as the one being typed into. */
    suspend fun focus(element: PageElement): Boolean =
        ScriptValues.isTrue(evaluate(ActionScripts.focus(storeKey, element.token)))

    /** The text in a field, at most [maxChars] characters; null for a password field or on failure. */
    suspend fun readText(element: PageElement, maxChars: Int): String? =
        if (element.field == PageFieldKind.PASSWORD) {
            null
        } else {
            ScriptValues.string(evaluate(ActionScripts.readText(storeKey, element.token, maxChars)), maxChars)
        }

    /** Replaces the field's text with [text]. True when the field holds it afterwards. */
    suspend fun insertText(element: PageElement, text: String): Boolean =
        ScriptValues.isTrue(evaluate(ActionScripts.insertText(storeKey, element.token, text)))

    /** The choices of a list element, or null when it is not a list any more. */
    suspend fun options(element: PageElement): SelectOptions? =
        SelectOptionsParser.parse(evaluate(ActionScripts.options(storeKey, element.token)))

    /** Chooses (or, in a multiple-choice list, toggles) the option at [index]. */
    suspend fun chooseOption(element: PageElement, index: Int): Boolean =
        ScriptValues.isTrue(evaluate(ActionScripts.chooseOption(storeKey, element.token, index)))

    /** Scrolls by [fraction] of the view's height, negative for up. True when something moved. */
    suspend fun scroll(fraction: Double): Boolean = ScriptValues.isTrue(evaluate(ActionScripts.scroll(fraction)))

    private suspend fun evaluate(script: String): String? = withContext(Dispatchers.Main.immediate) {
        withTimeoutOrNull(TIMEOUT_MILLIS) {
            suspendCancellableCoroutine<String?> { continuation ->
                tab.evaluate(script) { result -> if (continuation.isActive) continuation.resume(result) }
            }
        }
    }

    private suspend fun tap(x: Float, y: Float): Boolean = withContext(Dispatchers.Main.immediate) {
        val view: WebView = tab.webView ?: return@withContext false
        if (x < 0f || y < 0f || x >= view.width || y >= view.height) return@withContext false
        tab.beforeOwnTap()
        val downTime = SystemClock.uptimeMillis()
        val down = touchEvent(MotionEvent.ACTION_DOWN, downTime, downTime, x, y)
        val handled = try {
            view.dispatchTouchEvent(down)
        } finally {
            down.recycle()
        }
        delay(TAP_MILLIS)
        // The tab may have replaced or lost its view while waiting (renderer gone, tab closed).
        if (tab.webView !== view) return@withContext false
        val up = touchEvent(MotionEvent.ACTION_UP, downTime, SystemClock.uptimeMillis(), x, y)
        try {
            view.dispatchTouchEvent(up)
        } finally {
            up.recycle()
        }
        handled
    }

    private fun touchEvent(action: Int, downTime: Long, eventTime: Long, x: Float, y: Float): MotionEvent {
        val properties = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_FINGER
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = 1f
            size = 1f
        }
        return MotionEvent.obtain(
            downTime, eventTime, action, 1, arrayOf(properties), arrayOf(coords),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
    }

    companion object {
        /** How long a page script may take before the action counts as failed. */
        const val TIMEOUT_MILLIS = 5_000L

        /** How long a synthetic finger stays down: a tap, not a long press. */
        private const val TAP_MILLIS = 60L
    }
}
