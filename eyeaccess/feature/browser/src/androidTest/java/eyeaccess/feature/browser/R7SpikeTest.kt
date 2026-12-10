package eyeaccess.feature.browser

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewCompat
import eyeaccess.core.engine.browser.ElementKind
import eyeaccess.core.engine.browser.JsLiteral
import eyeaccess.core.engine.browser.PageElement
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The risk-R7 spike (PROJECT_PLAN §3, Phase 5): how should a gaze selection act on a web page?
 *
 * Each case compares a script action (`click()`, `focus()`) with a synthetic finger tap sent to
 * the WebView at the element's centre, as reported by the browser's own element script, and
 * tries ways of putting typed text, English and Greek, into page fields. Results are written to
 * logcat as "R7 …" lines with the tag EyeAccessTest, and CI prints them in the job log. The
 * outcome is recorded in DECISIONS.md before the browser is built on it.
 *
 * The cases assert only that the test itself worked (the page loaded, the elements were found);
 * what each method achieved is a measurement, not a pass or fail. The page is a local test page:
 * every navigation it starts is recorded and cancelled.
 */
@RunWith(AndroidJUnit4::class)
class R7SpikeTest {

    private lateinit var host: WebViewTestHost

    @Before
    fun start() {
        host = WebViewTestHost.start()
        host.loadTestPage(PAGE)
    }

    @After
    fun stop() {
        host.close()
    }

    @Test
    fun webViewVersion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val webViewPackage = WebViewCompat.getCurrentWebViewPackage(context)
        log("environment", "sdk=${Build.VERSION.SDK_INT} webview=${webViewPackage?.packageName}:${webViewPackage?.versionName}")
        val viewport = host.evaluateObject(
            "({dpr: window.devicePixelRatio, scale: window.visualViewport ? window.visualViewport.scale : -1, " +
                "vvWidth: window.visualViewport ? window.visualViewport.width : -1, innerWidth: window.innerWidth, " +
                "requestSubmit: typeof HTMLFormElement.prototype.requestSubmit, " +
                "inputEvent: typeof InputEvent})",
        )
        val width = onMain { host.webView.width }
        log("environment", "viewWidthPx=$width $viewport")
    }

    @Test
    fun linkByScriptClick() {
        val link = find("Link")
        click(link)
        reportNavigation("link script", "followed-link")
    }

    @Test
    fun linkBySyntheticTouch() {
        val link = find("Link")
        host.tap(link)
        reportNavigation("link touch", "followed-link")
    }

    @Test
    fun newWindowLinkByScriptClick() {
        val link = find("New window link")
        click(link)
        reportNavigation("new-window-link script", "new-window")
    }

    @Test
    fun newWindowLinkBySyntheticTouch() {
        val link = find("New window link")
        host.tap(link)
        reportNavigation("new-window-link touch", "new-window")
    }

    @Test
    fun buttonByScriptClick() {
        click(find("Button"))
        reportEvents("button script", "button")
    }

    @Test
    fun buttonBySyntheticTouch() {
        host.tap(find("Button"))
        reportEvents("button touch", "button")
    }

    @Test
    fun fieldFocusByScript() {
        val field = find("Plain field")
        host.evaluate("(function(){var el=${elementRef(field)}; el.focus(); return true;})()")
        Thread.sleep(SETTLE_MILLIS)
        reportFocus("focus script", "plain")
    }

    @Test
    fun fieldFocusBySyntheticTouch() {
        host.tap(find("Plain field"))
        Thread.sleep(SETTLE_MILLIS)
        reportFocus("focus touch", "plain")
    }

    /**
     * A button under a transparent overlay. Run 48612020473 showed that a script `click()`
     * reaches it while a tap reaches the overlay, as a finger would; the element script now
     * leaves such elements out (ADR-029), and this checks that it does.
     */
    @Test
    fun coveredButton() {
        val elements = host.collectElements().elements
        val hit = host.evaluateObject(
            "(function(){var el=document.getElementById('covered'); var r=el.getBoundingClientRect();" +
                "var top=document.elementFromPoint(r.left+r.width/2, r.top+r.height/2);" +
                "return {hit: top ? top.id : null};})()",
        )
        val listed = elements.any { it.name == "Covered" }
        log("covered", "elementAtCentre=${hit.optString("hit")} listed=$listed elements=${elements.size}")
        assertFalse("An element under another one was listed", listed)
        assertTrue("The uncovered button was not listed", elements.any { it.name == "Button" })
    }

    @Test
    fun touchAfterScrolling() {
        host.evaluate("(function(){var el=document.getElementById('far'); window.scrollTo(0, el.offsetTop - 100); return true;})()")
        Thread.sleep(SETTLE_MILLIS)
        val far = find("Far link")
        host.tap(far)
        reportNavigation("scrolled touch", "far-link")
    }

    @Test
    fun touchAfterZoom() {
        onMain { host.webView.zoomBy(2f) }
        val zoomed = waitUntil(5_000) {
            (host.evaluate("window.visualViewport ? window.visualViewport.scale : 1")?.toDoubleOrNull() ?: 1.0) > 1.5
        }
        Thread.sleep(SETTLE_MILLIS)
        val scale = host.evaluate("window.visualViewport ? window.visualViewport.scale : 1")
        val elements = host.collectElements().elements
        val target = elements.firstOrNull { it.kind == ElementKind.BUTTON || it.kind == ElementKind.LINK }
            ?: elements.firstOrNull()
        log("zoom", "zoomed=$zoomed scale=$scale visibleElements=${elements.size} target=${target?.name}")
        if (target == null) return
        val id = idOf(target)
        host.evaluate("window.r7.events.length = 0")
        host.tap(target)
        Thread.sleep(SETTLE_MILLIS)
        val events = host.evaluateObject("({events: window.r7.events.join(' ')})").optString("events")
        log("zoom touch", "targetId=$id downOnTarget=${events.contains("down:$id")} events=[$events]")
    }

    /**
     * Text insertion. For each method and each text, every kind of field is filled, then read
     * back: the field's value, the framework-style model's value and the input events seen.
     */
    @Test
    fun textInsertion() {
        val methods = listOf("naive", "setter", "exec", "exec-focused")
        for (method in methods) {
            for ((language, text) in TEXTS) {
                host.loadTestPage(PAGE)
                if (method == "exec-focused") onMain { host.webView.requestFocus() }
                for ((name, id) in FIELDS) {
                    val field = find(name)
                    val outcome = host.evaluateObject(insertScript(method, field, text))
                    Thread.sleep(100)
                    val state = host.evaluateObject(
                        "(function(){var el=document.getElementById(${JsLiteral.string(id)});" +
                            "var v = el.isContentEditable ? el.textContent : el.value;" +
                            "return {value: v, model: window.r7.model.framework, changes: window.r7.model.changes," +
                            "events: window.r7.events.filter(function(e){return e.indexOf(${JsLiteral.string("$id:")})===0;}).join(' ')," +
                            "focused: document.activeElement === el, pageFocused: document.hasFocus()};})()",
                    )
                    val valueMatches = state.optString("value") == text
                    val modelMatches = if (id == "framework") (state.optString("model") == text).toString() else "n/a"
                    log(
                        "insert",
                        "method=$method language=$language field=$id ok=${outcome.optBoolean("ok")} " +
                            "valueMatches=$valueMatches modelMatches=$modelMatches modelChanges=${state.optInt("changes")} " +
                            "focused=${state.optBoolean("focused")} pageFocused=${state.optBoolean("pageFocused")} " +
                            "events=[${state.optString("events")}] ${host.imeState()}",
                    )
                }
            }
        }
    }

    @Test
    fun formSubmit() {
        val search = find("Search")
        host.evaluateObject(insertScript("setter", search, "eye"))
        val result = host.evaluateObject(
            "(function(){var el=${elementRef(search)}; var form=el.form;" +
                "if (typeof form.requestSubmit === 'function') { form.requestSubmit(); return {how: 'requestSubmit'}; }" +
                "var b=document.createElement('input'); b.type='submit'; b.style.display='none'; form.appendChild(b);" +
                "b.click(); form.removeChild(b); return {how: 'hidden-submit-button'};})()",
        )
        reportNavigation("submit ${result.optString("how")}", "submitted?q=eye")
        reportEvents("submit", "form")
    }

    private fun find(name: String): PageElement {
        val elements = host.collectElements()
        assertTrue("The element script found nothing", elements.elements.isNotEmpty())
        return host.element(elements, name)
    }

    private fun elementRef(element: PageElement): String =
        "window[${JsLiteral.string(WebViewTestHost.STORE_KEY)}].get(${JsLiteral.string(element.token)})"

    private fun click(element: PageElement) {
        val result = host.evaluate("(function(){var el=${elementRef(element)}; el.click(); return true;})()")
        assertEquals("true", result)
    }

    private fun idOf(element: PageElement): String =
        host.evaluateObject("({id: ${elementRef(element)}.id})").optString("id")

    private fun insertScript(method: String, element: PageElement, text: String): String {
        val el = elementRef(element)
        val value = JsLiteral.string(text)
        return when (method) {
            // What most scripts do first: assign the value, then announce it.
            "naive" -> "(function(){var el=$el; if (el.isContentEditable) el.textContent=$value; else el.value=$value;" +
                "el.dispatchEvent(new Event('input', {bubbles: true})); el.dispatchEvent(new Event('change', {bubbles: true}));" +
                "return {ok: true};})()"
            // The element type's own value setter, which framework trackers do not see, then input and change events.
            "setter" -> "(function(){var el=$el; if (el.isContentEditable) { el.textContent=$value; } else {" +
                "var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;" +
                "Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, $value); }" +
                "var ev; try { ev = new InputEvent('input', {bubbles: true, inputType: 'insertText', data: $value}); }" +
                "catch (e) { ev = new Event('input', {bubbles: true}); }" +
                "el.dispatchEvent(ev); el.dispatchEvent(new Event('change', {bubbles: true})); return {ok: true};})()"
            // The browser's own editing command, as if typed: focus, select what is there, insert.
            else -> "(function(){var el=$el; el.focus();" +
                "if (el.isContentEditable) { var range=document.createRange(); range.selectNodeContents(el);" +
                "var sel=window.getSelection(); sel.removeAllRanges(); sel.addRange(range); }" +
                "else if (typeof el.select === 'function') { el.select(); }" +
                "var ok = document.execCommand('insertText', false, $value); return {ok: ok};})()"
        }
    }

    private fun reportNavigation(case: String, expected: String) {
        val navigated = waitUntil(NAVIGATION_WAIT_MILLIS) { host.client.navigations.any { it.url.contains(expected) } }
        val navigation = host.client.navigations.firstOrNull { it.url.contains(expected) }
        log(
            case,
            "navigated=$navigated mainFrame=${navigation?.mainFrame} gesture=${navigation?.gesture} " +
                "redirect=${navigation?.redirect} navigations=${host.client.navigations.size}",
        )
    }

    private fun reportEvents(case: String, vararg ids: String) {
        Thread.sleep(SETTLE_MILLIS)
        val events: JSONObject = host.evaluateObject("({events: window.r7.events.join(' ')})")
        val mine = events.optString("events").split(' ').filter { event -> ids.any { event.startsWith("$it:") } }
        log(case, "events=[${mine.joinToString(" ")}]")
    }

    private fun reportFocus(case: String, id: String) {
        val state = host.evaluateObject(
            "({focused: document.activeElement && document.activeElement.id, pageFocused: document.hasFocus()})",
        )
        val webViewFocused = onMain { host.webView.hasFocus() }
        log(
            case,
            "activeElementIsField=${state.optString("focused") == id} pageFocused=${state.optBoolean("pageFocused")} " +
                "webViewFocused=$webViewFocused ${host.imeState()}",
        )
    }

    private fun log(case: String, details: String) = logResult("R7 $case: $details")

    private companion object {
        const val SETTLE_MILLIS = 500L
        const val NAVIGATION_WAIT_MILLIS = 3_000L

        val TEXTS = listOf(
            "en" to "Hello world",
            // Final sigma, tonos and dialytika with tonos.
            "el" to "Καλημέρα, κόσμε! Ά ΐ ς",
        )

        /** Accessible name on the test page, and element id. */
        val FIELDS = listOf(
            "Plain field" to "plain",
            "Framework field" to "framework",
            "Text area" to "area",
            "Editable" to "editable",
        )

        /**
         * The test page. "Framework field" behaves like an input controlled by React: React
         * redefines the element's value property to remember the last value it set, and on an
         * input event reports a change only when the real value differs from it
         * (react-dom-bindings, inputValueTracking.js). A script that assigns el.value is
         * therefore not noticed.
         */
        val PAGE = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>R7 spike</title>
<style>
  body { margin: 0; font: 16px sans-serif; }
  .t { display: block; box-sizing: border-box; width: 300px; height: 48px; margin: 6px; }
  #covered-wrap { position: relative; width: 300px; height: 48px; margin: 6px; }
  #covered-wrap .t { margin: 0; }
  #overlay { position: absolute; left: 0; top: 0; width: 300px; height: 48px; background: rgba(0, 0, 0, 0.25); }
  #spacer { height: 3000px; }
</style></head><body>
<a id="link" class="t" href="https://eyeaccess.test/followed-link">Link</a>
<a id="blank" class="t" href="https://eyeaccess.test/new-window" target="_blank">New window link</a>
<button id="button" class="t" type="button">Button</button>
<input id="plain" class="t" type="text" aria-label="Plain field">
<input id="framework" class="t" type="text" aria-label="Framework field">
<textarea id="area" class="t" aria-label="Text area"></textarea>
<div id="editable" class="t" contenteditable="true" aria-label="Editable"></div>
<form id="form" action="https://eyeaccess.test/submitted" method="get">
  <input id="search" class="t" name="q" type="search" aria-label="Search">
</form>
<div id="covered-wrap"><button id="covered" class="t" type="button">Covered</button><div id="overlay"></div></div>
<div id="spacer"></div>
<a id="far" class="t" href="https://eyeaccess.test/far-link">Far link</a>
<script>
(function () {
  var r7 = { events: [], painted: false, model: { framework: '', changes: 0 } };
  window.r7 = r7;
  function rec(name, e) { r7.events.push(name + ':' + e.type + ':' + e.isTrusted); }
  document.addEventListener('pointerdown', function (e) {
    r7.events.push('down:' + (e.target && e.target.id ? e.target.id : 'none'));
  }, true);
  ['pointerdown', 'mousedown', 'touchstart', 'click'].forEach(function (type) {
    ['button', 'covered', 'overlay'].forEach(function (id) {
      document.getElementById(id).addEventListener(type, function (e) { rec(id, e); });
    });
  });
  ['plain', 'framework', 'area', 'editable', 'search'].forEach(function (id) {
    var el = document.getElementById(id);
    ['focus', 'beforeinput', 'input', 'change'].forEach(function (type) {
      el.addEventListener(type, function (e) { rec(id, e); });
    });
  });
  var fw = document.getElementById('framework');
  var proto = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
  var tracked = '';
  Object.defineProperty(fw, 'value', {
    configurable: true,
    get: function () { return proto.get.call(this); },
    set: function (v) { tracked = '' + v; proto.set.call(this, v); }
  });
  fw.addEventListener('input', function () {
    var actual = proto.get.call(fw);
    if (actual !== tracked) { tracked = actual; r7.model.framework = actual; r7.model.changes++; }
  });
  document.getElementById('form').addEventListener('submit', function (e) { rec('form', e); });
  requestAnimationFrame(function () { requestAnimationFrame(function () { r7.painted = true; }); });
})();
</script>
</body></html>"""
    }
}
