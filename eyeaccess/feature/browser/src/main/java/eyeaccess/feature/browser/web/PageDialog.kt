package eyeaccess.feature.browser.web

import android.webkit.JsPromptResult
import android.webkit.JsResult
import eyeaccess.core.engine.browser.DisplayText

/**
 * A dialog that a page asked for with `alert()`, `confirm()`, `prompt()` or a "leave this page?"
 * check. WebView's own dialogs cannot be operated by gaze and do not inherit FLAG_SECURE
 * (WebChromeClient reference), so the browser shows these itself.
 *
 * The page's JavaScript waits until the dialog is answered, which happens exactly once: later
 * calls are ignored. The message is page text: it is shortened, shown as plain text and never
 * logged; [toString] reveals only the kind.
 */
internal class PageDialog private constructor(
    val kind: Kind,
    message: String?,
    defaultText: String?,
    private val result: JsResult,
) {
    enum class Kind { ALERT, CONFIRM, PROMPT, LEAVE_PAGE }

    /** The page's message, cleaned to plain text and shortened. */
    val message: String = DisplayText.clean(message.orEmpty(), MAX_MESSAGE_CHARS)

    /** For [Kind.PROMPT]: the text the page suggested, shortened to what the keyboard accepts. */
    val defaultText: String = defaultText.orEmpty().take(MAX_ANSWER_CHARS)

    var isAnswered: Boolean = false
        private set

    /** OK, Leave, or (for a prompt) the typed [answer]. */
    fun confirm(answer: String? = null) {
        if (isAnswered) return
        isAnswered = true
        if (kind == Kind.PROMPT && result is JsPromptResult) {
            result.confirm((answer ?: defaultText).take(MAX_ANSWER_CHARS))
        } else {
            result.confirm()
        }
    }

    /** Cancel, Stay, or no answer (the tab closed or the page was left). */
    fun cancel() {
        if (isAnswered) return
        isAnswered = true
        result.cancel()
    }

    override fun toString(): String = "PageDialog($kind)"

    companion object {
        const val MAX_MESSAGE_CHARS = 1_000
        const val MAX_ANSWER_CHARS = 2_000

        fun alert(message: String?, result: JsResult) = PageDialog(Kind.ALERT, message, null, result)

        fun confirm(message: String?, result: JsResult) = PageDialog(Kind.CONFIRM, message, null, result)

        fun prompt(message: String?, defaultText: String?, result: JsPromptResult) =
            PageDialog(Kind.PROMPT, message, defaultText, result)

        fun leavePage(message: String?, result: JsResult) = PageDialog(Kind.LEAVE_PAGE, message, null, result)
    }
}
