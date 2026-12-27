package eyeaccess.feature.browser.ui

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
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
 * [onTouch] gets the place of each short tap on the page, in the WebView's own pixels.
 */
@Composable
internal fun WebViewHost(
    tab: BrowserTab,
    generation: Int,
    onTouch: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    key(tab.id) {
        AndroidView(
            factory = { context -> PageContainer(context) },
            modifier = modifier,
            update = { container ->
                container.onTouch = onTouch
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

/**
 * Holds a tab's WebView and notices short taps on the page, by a finger, a pen or a mouse. The app's
 * own taps go straight to the WebView (PageActions), so they are not noticed here.
 */
private class PageContainer(context: Context) : FrameLayout(context) {

    var onTouch: (x: Float, y: Float) -> Unit = { _, _ -> }

    private val taps = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(event: MotionEvent): Boolean {
                onTouch(event.x, event.y)
                return false
            }
        },
    )

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        taps.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }
}
