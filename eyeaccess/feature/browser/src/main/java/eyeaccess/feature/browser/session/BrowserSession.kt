package eyeaccess.feature.browser.session

import android.content.Context
import android.content.MutableContextWrapper
import android.os.Handler
import android.os.Looper
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * The browser's tabs (ADR-031). The session lives as long as the app process, so a page stays
 * open while the gaze keyboard covers the browser screen. Nothing is saved: when the process
 * ends, the tabs are gone (ARCHITECTURE §11: no history, no saved session).
 *
 * Every tab's WebView is created with one [MutableContextWrapper]: while the browser is on
 * screen it wraps the activity, and afterwards the application, so a WebView never keeps a
 * finished activity alive. After the app's own taps it wraps the application too (ADR-054).
 *
 * Main thread only, except where a function says otherwise.
 */
class BrowserSession(context: Context) {

    private val applicationContext: Context = context.applicationContext
    private val webViewContext = MutableContextWrapper(applicationContext)
    private var activity: Context? = null
    private val mainThread = Handler(Looper.getMainLooper())
    private val giveActivityBack = Runnable { webViewContext.baseContext = activity ?: applicationContext }
    private var nextId = 1L

    private val tabList = MutableStateFlow<List<BrowserTab>>(emptyList())
    private val current = MutableStateFlow<Long?>(null)
    private var appVisible = true
    private var safeBrowsing = false
    private var safeBrowsingStarted = false
    private var pendingNotice: BrowserNotice? = null

    internal val tabs: StateFlow<List<BrowserTab>> = tabList.asStateFlow()
    internal val currentId: StateFlow<Long?> = current.asStateFlow()

    internal val currentTab: BrowserTab?
        get() = tabList.value.firstOrNull { it.id == current.value }

    /** Whether any tab is open. */
    val hasTabs: Boolean get() = tabList.value.isNotEmpty()

    /** The browser screen passes its activity while shown, and null when it leaves. */
    internal fun useActivity(activity: Context?) {
        this.activity = activity
        giveActivityBack.run()
    }

    /**
     * The app itself is about to tap a page. For as long as the page can take that for a touch, its
     * WebView has no activity, and without one it opens no window of the phone's own: no calendar,
     * colour picker or list. The pointer cannot use such a window, nor can EyeAccess close it (ADR-054).
     */
    private fun beforeOwnTap() {
        webViewContext.baseContext = applicationContext
        mainThread.removeCallbacks(giveActivityBack)
        mainThread.postDelayed(giveActivityBack, OWN_TAP_COUNTS_MILLIS)
    }

    /**
     * Follows the user's Safe Browsing setting (ADR-032): off unless the user turned it on. It
     * applies to the open tabs at once and to every tab opened later.
     */
    fun setSafeBrowsing(enabled: Boolean) {
        safeBrowsing = enabled
        if (enabled) startSafeBrowsing()
        tabList.value.forEach { it.setSafeBrowsing(enabled) }
    }

    /**
     * Before WebView 122, pages are not sure to be checked until Safe Browsing has been started;
     * later versions start it themselves and answer this call at once (WebViewCompat reference,
     * `startSafeBrowsing`). Called only once the user turned Safe Browsing on, as the reference
     * asks, and at most once per session.
     */
    @Suppress("DEPRECATION")
    private fun startSafeBrowsing() {
        if (safeBrowsingStarted) return
        safeBrowsingStarted = true
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.START_SAFE_BROWSING)) {
                WebViewCompat.startSafeBrowsing(applicationContext, null)
            }
        } catch (_: RuntimeException) {
            // WebView is missing, disabled or being updated: the tabs say so, and there is nothing to start.
        }
    }

    /** Opens a new tab and shows it; null when [MAX_TABS] are open already. */
    internal fun openTab(): BrowserTab? {
        if (tabList.value.size >= MAX_TABS) return null
        // A WebView is created with the activity, also just after a tap on another page.
        giveActivityBack.run()
        val tab = BrowserTab(nextId++, webViewContext, ::beforeOwnTap) { safeBrowsing }
        tabList.value = tabList.value + tab
        select(tab.id)
        pendingNotice?.let { notice ->
            pendingNotice = null
            tab.showNotice(notice)
        }
        return tab
    }

    /** Shows [notice] on the tab on screen, or on the next tab opened when none is open. */
    internal fun showNoticeOnNextTab(notice: BrowserNotice) {
        val shown = currentTab
        if (shown != null) shown.showNotice(notice) else pendingNotice = notice
    }

    /** Shows the tab with [id]; the others are paused. */
    internal fun select(id: Long) {
        val tabs = tabList.value
        if (tabs.none { it.id == id }) return
        for (tab in tabs) {
            if (tab.id == id && appVisible) tab.onShown() else tab.onHidden()
        }
        current.value = id
    }

    /** Closes the tab with [id] and shows a neighbour, if there is one. */
    internal fun closeTab(id: Long) {
        val tabs = tabList.value
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        tabs[index].destroy()
        val remaining = tabs - tabs[index]
        tabList.value = remaining
        if (current.value == id) {
            val next = remaining.getOrNull(index) ?: remaining.lastOrNull()
            current.value = null
            if (next != null) select(next.id)
        }
    }

    /** Closes every tab. */
    fun closeAllTabs() {
        val tabs = tabList.value
        tabList.value = emptyList()
        current.value = null
        tabs.forEach(BrowserTab::destroy)
    }

    /**
     * Closes every tab and deletes cookies, the cache and site storage. Bookmarks are kept; Delete
     * all data removes them separately. Returns false when WebView is not available on the device.
     * May be called from any thread.
     */
    suspend fun clearBrowsingData(): Boolean = withContext(Dispatchers.Main.immediate) {
        closeAllTabs()
        BrowsingDataCleaner.clear(applicationContext)
    }

    /** The app went to the background: pages stop running. */
    fun onAppHidden() {
        appVisible = false
        val tabs = tabList.value
        tabs.forEach(BrowserTab::onHidden)
        // Timers are global to every WebView in the app; any WebView can pause them.
        tabs.firstNotNullOfOrNull { it.webView }?.pauseTimers()
    }

    /** The app is visible again: the shown tab runs again. */
    fun onAppShown() {
        appVisible = true
        tabList.value.firstNotNullOfOrNull { it.webView }?.resumeTimers()
        currentTab?.onShown()
    }

    companion object {
        /** The most tabs open at once (PROJECT_PLAN Phase 5). */
        const val MAX_TABS: Int = 4

        /** Longer than a tap counts as a touch for the page: 5 seconds (Chromium, `kActivationLifespan`). */
        internal const val OWN_TAP_COUNTS_MILLIS = 6_000L
    }
}
