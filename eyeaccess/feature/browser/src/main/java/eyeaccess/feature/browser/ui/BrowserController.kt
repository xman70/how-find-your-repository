package eyeaccess.feature.browser.ui

import android.content.res.Resources
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eyeaccess.core.engine.browser.ElementKind
import eyeaccess.core.engine.browser.NavigationPolicy
import eyeaccess.core.engine.browser.PageElement
import eyeaccess.core.engine.browser.PageFieldKind
import eyeaccess.core.engine.browser.SelectOptions
import eyeaccess.core.engine.browser.TypedAddress
import eyeaccess.core.engine.browser.ViewRect
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.BookmarkRepository
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextEntryRequester
import eyeaccess.core.model.TextEntryResult
import eyeaccess.core.model.TextFieldKind
import eyeaccess.feature.browser.R
import eyeaccess.feature.browser.session.BrowserNotice
import eyeaccess.feature.browser.session.BrowserSession
import eyeaccess.feature.browser.session.BrowserTab
import eyeaccess.feature.browser.web.PageDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What covers the page: nothing, or one of the browser's panels. */
internal sealed interface BrowserPanel {
    data object None : BrowserPanel
    data object Menu : BrowserPanel
    data object Tabs : BrowserPanel
    data object Bookmarks : BrowserPanel
    data object ClearData : BrowserPanel

    /**
     * The links and controls found, [PAGE_SIZE] at a time; [elements] is null while the page is
     * being read. [inArea] is true when they come from Area selection.
     */
    data class Elements(
        val elements: List<PageElement>?,
        val incomplete: Boolean,
        val inArea: Boolean,
        val page: Int = 0,
    ) : BrowserPanel {
        override fun toString(): String = "Elements(count=${elements?.size}, inArea=$inArea, page=$page)"
    }

    /** The choices of a page's list, [PAGE_SIZE] at a time; [options] is null while they are read. */
    data class Options(val element: PageElement, val options: SelectOptions?, val page: Int = 0) : BrowserPanel

    companion object {
        /** Elements per panel page: few enough for large targets on a phone. */
        const val PAGE_SIZE = 5
    }
}

/**
 * The browser screen's behaviour, apart from drawing (ARCHITECTURE §11): which panel is open,
 * the address and field flows through the gaze keyboard, and the page actions.
 *
 * Text requests run in [requestScope], which outlives the screen: the screen leaves the
 * composition while the keyboard covers it (ADR-027). Typed text goes only to the page or the
 * address it was typed for; it is never kept here, logged or stored (ADR-015).
 *
 * Main thread only.
 */
@Stable
internal class BrowserController(
    private val session: BrowserSession,
    private val bookmarks: BookmarkRepository,
    private val textEntry: TextEntryRequester,
    private val requestScope: CoroutineScope,
    private val screenScope: CoroutineScope,
    private val resources: Resources,
) {
    var panel: BrowserPanel by mutableStateOf(BrowserPanel.None)
        private set

    /** Area selection: a grid over the page; the bottom bar shows only Cancel. */
    var areaMode: Boolean by mutableStateOf(false)
        private set

    private var pageJob: Job? = null

    private val tab: BrowserTab? get() = session.currentTab

    fun openPanel(next: BrowserPanel) {
        areaMode = false
        panel = next
    }

    fun closePanel() {
        pageJob?.cancel()
        panel = BrowserPanel.None
    }

    /** Back: closes what covers the page, else goes back a page; false when there is nothing to go back to. */
    fun back(): Boolean {
        val current = tab
        when {
            panel != BrowserPanel.None -> closePanel()
            areaMode -> areaMode = false
            current != null && current.state.value.dialog != null -> current.answerDialog(confirm = false)
            current != null && current.state.value.canGoBack -> current.goBack()
            else -> return false
        }
        return true
    }

    // Address

    fun editAddress() {
        val current = tab ?: return
        val url = current.state.value.url
        val request = TextEntryRequest(
            label = resources.getString(R.string.browser_address_label),
            initialText = if (url != null && url.length <= ADDRESS_MAX_LENGTH) url else "",
            kind = TextFieldKind.URL,
            language = ADDRESS_LANGUAGE,
            maxLength = ADDRESS_MAX_LENGTH,
        )
        requestScope.launch {
            val result = textEntry.requestText(request)
            if (result is TextEntryResult.Done) openTypedAddress(current, result.text)
        }
    }

    private fun openTypedAddress(target: BrowserTab, text: String) {
        when (val address = NavigationPolicy.forTypedAddress(text)) {
            is TypedAddress.Open -> {
                target.load(address.url)
                if (address.upgradedToHttps) target.showNotice(BrowserNotice.UpgradedToHttps)
            }
            is TypedAddress.Refused -> target.showNotice(BrowserNotice.Blocked(address.reason))
            TypedAddress.NotAnAddress -> target.showNotice(BrowserNotice.NotAnAddress)
            TypedAddress.Empty -> Unit
        }
    }

    // Tabs and bookmarks

    fun newTab() {
        val opened = session.openTab()
        if (opened == null) {
            tab?.showNotice(BrowserNotice.TooManyTabs)
        }
        closePanel()
    }

    fun selectTab(id: Long) {
        session.select(id)
        closePanel()
    }

    fun closeTab(id: Long) {
        session.closeTab(id)
        // The screen opens a new empty tab when the last one closes.
    }

    fun openBookmark(bookmark: Bookmark) {
        val target = tab ?: session.openTab() ?: return
        target.load(bookmark.url)
        closePanel()
    }

    fun removeBookmark(bookmark: Bookmark) {
        requestScope.launch { bookmarks.remove(bookmark.url) }
    }

    fun bookmarkPage() {
        val current = tab ?: return
        val state = current.state.value
        val url = state.url
        val bookmark = if (url != null && !state.loading && current.state.value.notice == null) Bookmark.createOrNull(url, state.title) else null
        closePanel()
        if (bookmark == null) {
            current.showNotice(BrowserNotice.BookmarkNotPossible)
            return
        }
        requestScope.launch {
            val result = bookmarks.add(bookmark)
            current.showNotice(BrowserNotice.BookmarkSaved(result))
        }
    }

    fun clearBrowsingData() {
        closePanel()
        requestScope.launch {
            val cleared = session.clearBrowsingData()
            // The screen opens a new tab once none is left; the notice goes to whichever tab is shown.
            session.showNoticeOnNextTab(BrowserNotice.DataCleared(cleared))
        }
    }

    // Page elements

    /**
     * The tab shown has a new WebView, because its page's process ended. What was read from that
     * page is of no use any more, and it would hide the notice that says so.
     */
    fun pageEnded() {
        areaMode = false
        if (panel is BrowserPanel.Elements || panel is BrowserPanel.Options) closePanel()
    }

    /** Lists the links and controls on the visible part of the page. */
    fun showElements() {
        val current = tab ?: return
        openPanel(BrowserPanel.Elements(elements = null, incomplete = false, inArea = false))
        pageJob?.cancel()
        pageJob = screenScope.launch {
            val found = current.actions.collect()
            panel = BrowserPanel.Elements(found.elements, found.incomplete, inArea = false)
        }
    }

    fun startArea() {
        panel = BrowserPanel.None
        areaMode = true
    }

    fun cancelArea() {
        areaMode = false
    }

    /** Lists the elements that overlap [area], in the web view's own pixels. */
    fun selectArea(area: ViewRect) {
        val current = tab ?: return
        areaMode = false
        openPanel(BrowserPanel.Elements(elements = null, incomplete = false, inArea = true))
        pageJob?.cancel()
        pageJob = screenScope.launch {
            val found = current.actions.collect()
            val inside = found.elements.filter { it.bounds.intersects(area) }
            panel = BrowserPanel.Elements(inside, found.incomplete, inArea = true)
        }
    }

    /** Shows another page of the elements or options list. */
    fun showPage(page: Int) {
        when (val shown = panel) {
            is BrowserPanel.Elements -> {
                val count = shown.elements?.size ?: return
                panel = shown.copy(page = page.coerceIn(0, lastPage(count)))
            }
            is BrowserPanel.Options -> {
                val count = shown.options?.options?.size ?: return
                panel = shown.copy(page = page.coerceIn(0, lastPage(count)))
            }
            else -> Unit
        }
    }

    private fun lastPage(count: Int): Int = if (count == 0) 0 else (count - 1) / BrowserPanel.PAGE_SIZE

    fun goForward() {
        tab?.goForward()
        closePanel()
    }

    /** Stops a page that is loading, or reloads the page shown. */
    fun reloadOrStop() {
        val current = tab ?: return
        if (current.state.value.loading) current.stopLoading() else current.reload()
        closePanel()
    }

    /**
     * Someone touched the page at ([x], [y]), in the web view's own pixels. The phone's own keyboard
     * stays closed in EyeAccess (ADR-054), so a text field there is typed into as a chosen one is.
     */
    fun pageTouched(x: Float, y: Float) {
        val current = tab ?: return
        screenScope.launch {
            val field = current.actions.collect().elements
                .firstOrNull { it.kind == ElementKind.TEXT_FIELD && it.bounds.contains(x, y) }
            if (field != null) typeInto(current, field)
        }
    }

    /** Uses the chosen element: follows or presses it, types into it, or opens its list. */
    fun choose(element: PageElement) {
        val current = tab ?: return
        when (element.kind) {
            ElementKind.TEXT_FIELD -> typeInto(current, element)
            ElementKind.SELECT -> showOptions(current, element)
            else -> {
                closePanel()
                screenScope.launch {
                    if (!current.actions.activate(element)) current.showNotice(BrowserNotice.ActionFailed)
                }
            }
        }
    }

    private fun showOptions(current: BrowserTab, element: PageElement) {
        openPanel(BrowserPanel.Options(element, options = null))
        pageJob?.cancel()
        pageJob = screenScope.launch {
            val options = current.actions.options(element)
            if (options == null) {
                panel = BrowserPanel.None
                current.showNotice(BrowserNotice.ActionFailed)
            } else {
                panel = BrowserPanel.Options(element, options)
            }
        }
    }

    fun chooseOption(element: PageElement, index: Int) {
        val current = tab ?: return
        closePanel()
        screenScope.launch {
            if (!current.actions.chooseOption(element, index)) current.showNotice(BrowserNotice.ActionFailed)
        }
    }

    /**
     * Opens the keyboard for a page field: with the field's current text, except for a password
     * field, whose content is never read; the keyboard masks a password (ADR-027).
     */
    private fun typeInto(current: BrowserTab, element: PageElement) {
        closePanel()
        val password = element.field == PageFieldKind.PASSWORD
        val maxLength = (element.maxLength ?: TextEntryRequest.DEFAULT_MAX_LENGTH)
            .coerceIn(1, TextEntryRequest.MAX_LENGTH_LIMIT)
        screenScope.launch {
            // As a tap on the field would: the page sees its field focused (ADR-029).
            current.actions.focus(element)
            val initial = if (password) "" else current.actions.readText(element, maxLength).orEmpty()
            val kind = keyboardKind(element.field)
            val request = TextEntryRequest(
                label = if (element.name.isBlank()) {
                    resources.getString(R.string.browser_field_label_unnamed)
                } else {
                    resources.getString(R.string.browser_field_label, element.name)
                },
                initialText = initial.take(maxLength),
                kind = kind,
                language = if (kind == TextFieldKind.URL) ADDRESS_LANGUAGE else null,
                maxLength = maxLength,
            )
            requestScope.launch {
                val result = textEntry.requestText(request)
                if (result !is TextEntryResult.Done) return@launch
                val entered = current.awaitAttached(ATTACH_WAIT_MILLIS) && current.actions.insertText(element, result.text)
                if (!entered) current.showNotice(BrowserNotice.TextNotEntered)
            }
        }
    }

    fun dismissNotice() {
        tab?.dismissNotice()
    }

    // Page dialogs

    fun answerDialog(confirm: Boolean) {
        tab?.answerDialog(confirm)
    }

    /** A page's prompt asks for text: the keyboard gives it, Cancel leaves the prompt open. */
    fun typeDialogAnswer(dialog: PageDialog) {
        val current = tab ?: return
        val request = TextEntryRequest(
            label = resources.getString(R.string.browser_dialog_answer_label),
            initialText = dialog.defaultText.take(TextEntryRequest.DEFAULT_MAX_LENGTH),
            kind = TextFieldKind.TEXT,
        )
        requestScope.launch {
            val result = textEntry.requestText(request)
            if (result is TextEntryResult.Done && current.state.value.dialog === dialog) {
                current.answerDialog(confirm = true, answer = result.text)
            }
        }
    }

    // Scrolling

    fun scroll(down: Boolean) {
        val current = tab ?: return
        screenScope.launch { current.actions.scroll(if (down) SCROLL_FRACTION else -SCROLL_FRACTION) }
    }

    private fun keyboardKind(field: PageFieldKind?): TextFieldKind = when (field) {
        PageFieldKind.PASSWORD -> TextFieldKind.PASSWORD
        PageFieldKind.SEARCH -> TextFieldKind.SEARCH
        // Addresses and e-mail addresses: no suggestions or capitals, and the keyboard's @ and dot.
        PageFieldKind.URL, PageFieldKind.EMAIL -> TextFieldKind.URL
        else -> TextFieldKind.TEXT
    }

    companion object {
        /** The longest address the keyboard accepts, as the navigation policy's own limit allows. */
        const val ADDRESS_MAX_LENGTH = 2_000

        /**
         * Web and e-mail addresses start with English letters, in which they are nearly always
         * written; the Language key still switches. Otherwise a Greek user would first page to it.
         */
        val ADDRESS_LANGUAGE = KeyboardLanguage.ENGLISH

        /** How far Up and Down move the page: half the view, so the reader keeps their place. */
        const val SCROLL_FRACTION = 0.5

        /** How long to wait for the page to be on screen again after the keyboard. */
        const val ATTACH_WAIT_MILLIS = 3_000L
    }
}
