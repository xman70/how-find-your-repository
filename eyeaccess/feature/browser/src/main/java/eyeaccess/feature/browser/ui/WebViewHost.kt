package eyeaccess.feature.browser.ui

import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import eyeaccess.feature.browser.session.BrowserTab

/**
 * Shows [tab]'s WebView. The WebView belongs to the tab, not to this composable: leaving the
 * screen only detaches it, so the page stays open while the keyboard covers the browser
 * (ADR-031). [generation] changes when the tab replaced its WebView after a renderer crash.
 */
@Composable
internal fun WebViewHost(tab: BrowserTab, generation: Int, modifier: Modifier = Modifier) {
    key(tab.id) {
        AndroidView(
            factory = { context -> FrameLayout(context) },
            modifier = modifier,
            update = { container ->
                // Read so that a new WebView after a crash is attached.
                if (generation >= 0) attach(container, tab.webView)
            },
            onRelease = { container -> container.removeAllViews() },
        )
    }
}

private fun attach(container: FrameLayout, view: WebView?) {
    if (view == null) {
        container.removeAllViews()
        return
    }
    if (view.parent === container) return
    (view.parent as? ViewGroup)?.removeView(view)
    container.removeAllViews()
    container.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
}
