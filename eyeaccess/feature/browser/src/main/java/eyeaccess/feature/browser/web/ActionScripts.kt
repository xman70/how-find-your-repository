package eyeaccess.feature.browser.web

import eyeaccess.core.engine.browser.JsLiteral
import eyeaccess.core.engine.browser.SelectOptionsParser

/**
 * The scripts that act on an element listed by [PageScripts.collectElements], found again by its
 * token in the page property `key`. Like every page script they run in the page's own world, so
 * their results are untrusted and read with ScriptValues and SelectOptionsParser. Typed text
 * enters a script only as a [JsLiteral] string. No script reads a password field's content.
 */
internal object ActionScripts {

    private val STORE_KEY = Regex("^[A-Za-z_][A-Za-z0-9_]{7,63}$")
    private val TOKEN = Regex("^e[0-9]{1,6}$")

    /** Finds the element for `token` in the store, or returns [onMissing] from the function. */
    private fun find(key: String, token: String, onMissing: String): String {
        require(STORE_KEY.matches(key)) { "invalid store key" }
        require(TOKEN.matches(token)) { "invalid token" }
        return "var store = window[" + JsLiteral.string(key) + "];" +
            "var el = store && typeof store.get === 'function' ? store.get(" + JsLiteral.string(token) + ") : null;" +
            "if (!el || !el.isConnected) return " + onMissing + ";"
    }

    /**
     * Brings the element to the middle of the view without animation when it is not wholly in
     * view already, so the page does not jump for an element the user can see.
     */
    private const val SCROLL_INTO_VIEW =
        "var vr = el.getBoundingClientRect(), vw = window.visualViewport;" +
            "var vx = vw ? vw.offsetLeft : 0, vy = vw ? vw.offsetTop : 0;" +
            "var vwid = vw ? vw.width : window.innerWidth, vht = vw ? vw.height : window.innerHeight;" +
            "if (vr.left < vx || vr.top < vy || vr.right > vx + vwid || vr.bottom > vy + vht) {" +
            "  try { el.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'instant' }); }" +
            "  catch (e) { try { el.scrollIntoView(false); } catch (e2) { } } }"

    /**
     * Where to tap the element (DECISIONS.md ADR-029): when it is not wholly in view it is first
     * scrolled to the middle, without animation; then its visible rectangle is measured in the web
     * view's own pixels, as in [PageScripts.collectElements], with whether something else lies
     * over its centre. Read with TapTargetParser; null when the element is gone or out of view.
     */
    fun tapTarget(key: String, token: String, viewWidthPx: Int): String {
        require(viewWidthPx > 0) { "the view has no size" }
        return "(function () { 'use strict';" + find(key, token, "null") +
            "var vv = window.visualViewport;" +
            "function view() { return vv ? { x: vv.offsetLeft, y: vv.offsetTop, w: vv.width, h: vv.height }" +
            "  : { x: 0, y: 0, w: window.innerWidth, h: window.innerHeight }; }" +
            "var g = view(); if (!(g.w > 0) || !(g.h > 0)) return null;" +
            "var r = el.getBoundingClientRect();" +
            "if (r.left < g.x || r.top < g.y || r.right > g.x + g.w || r.bottom > g.y + g.h) {" +
            "  try { el.scrollIntoView({ block: 'center', inline: 'center', behavior: 'instant' }); }" +
            "  catch (e) { try { el.scrollIntoView(true); } catch (e2) { } }" +
            "  g = view(); r = el.getBoundingClientRect(); }" +
            "var left = Math.max(r.left, g.x), top = Math.max(r.top, g.y);" +
            "var right = Math.min(r.right, g.x + g.w), bottom = Math.min(r.bottom, g.y + g.h);" +
            "if (right - left < 1 || bottom - top < 1) return null;" +
            "var root = el.getRootNode ? el.getRootNode() : document;" +
            "var finder = root && typeof root.elementFromPoint === 'function' ? root : document;" +
            "var hit = finder.elementFromPoint((left + right) / 2, (top + bottom) / 2);" +
            "var scale = " + viewWidthPx + " / g.w;" +
            "return { v: 1, x: Math.round((left - g.x) * scale), y: Math.round((top - g.y) * scale)," +
            "  w: Math.max(1, Math.round((right - left) * scale)), h: Math.max(1, Math.round((bottom - top) * scale))," +
            "  covered: !(hit && (hit === el || el.contains(hit))) }; })()"
    }

    /**
     * Works a checkbox or round button that the website hides, by a click on its label
     * (DECISIONS.md ADR-029). A tap would be less certain here: Chromium looks for a link or a
     * control in an area of 20 to 32 density-independent pixels around it, and a label often holds
     * a link. The label is first brought into view. Returns `true` when it was in reach and clicked.
     */
    fun clickLabel(key: String, token: String): String =
        "(function () { 'use strict';" + find(key, token, "false") +
            "if (el.tagName !== 'LABEL') return false;" + SCROLL_INTO_VIEW +
            "if (!(" + PageScripts.LABEL_IN_REACH + ")(el)) return false;" +
            "el.click(); return true; })()"

    /** Focuses a text field after bringing it into view. Returns `true` when the element was found. */
    fun focus(key: String, token: String): String =
        "(function () { 'use strict';" + find(key, token, "false") + SCROLL_INTO_VIEW +
            "el.focus(); return document.activeElement === el || el.contains(document.activeElement); })()"

    /**
     * The current text of a field, at most [maxChars] characters, so the user can edit it; null for
     * a password field, whose content is never read.
     */
    fun readText(key: String, token: String, maxChars: Int): String {
        require(maxChars in 1..100_000) { "maxChars out of range" }
        return "(function () { 'use strict';" + find(key, token, "null") +
            "if (el.tagName === 'INPUT' && String(el.type).toLowerCase() === 'password') return null;" +
            "var v = (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA') ? el.value : (el.isContentEditable ? el.innerText : null);" +
            "if (typeof v !== 'string') return null;" +
            "return v.length > " + maxChars + " ? v.substring(0, " + maxChars + ") : v; })()"
    }

    /**
     * Puts [text] into a text field, replacing what was there, the way the R7 spike chose
     * (ADR-029): focus the field, select its content and insert with the browser's own editing
     * command, which pages receive as typing; where that command does nothing, the value is set
     * with the element type's own setter and announced with input and change events. Returns
     * `true` when the field holds the text afterwards.
     */
    fun insertText(key: String, token: String, text: String): String {
        val value = JsLiteral.string(text)
        return "(function () { 'use strict';" + find(key, token, "false") + SCROLL_INTO_VIEW +
            "var editable = el.isContentEditable === true;" +
            "function current() { return editable ? el.innerText.replace(/\\n$/, '') : el.value; }" +
            "el.focus();" +
            "if (editable) { var range = document.createRange(); range.selectNodeContents(el);" +
            "  var sel = window.getSelection(); sel.removeAllRanges(); sel.addRange(range); }" +
            "else if (typeof el.select === 'function') { el.select(); }" +
            "var done = false;" +
            "try { done = document.execCommand('insertText', false, " + value + ") === true && current() === " + value + "; } catch (e) { done = false; }" +
            "if (!done && !editable) {" +
            "  var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;" +
            "  var setter = Object.getOwnPropertyDescriptor(proto, 'value');" +
            "  if (setter && setter.set) { setter.set.call(el, " + value + "); }" +
            "  var ev; try { ev = new InputEvent('input', { bubbles: true, inputType: 'insertText', data: " + value + " }); }" +
            "  catch (e) { ev = new Event('input', { bubbles: true }); }" +
            "  el.dispatchEvent(ev); el.dispatchEvent(new Event('change', { bubbles: true }));" +
            "  done = el.value === " + value + "; }" +
            "else if (!done && editable) { el.textContent = " + value + "; el.dispatchEvent(new Event('input', { bubbles: true })); done = current() === " + value + "; }" +
            "return done; })()"
    }

    /** The choices of a list (`<select>`), read by [SelectOptionsParser]. */
    fun options(key: String, token: String): String =
        "(function () { 'use strict';" + find(key, token, "null") +
            "if (el.tagName !== 'SELECT' || el.disabled) return null;" +
            "var out = []; var opts = el.options;" +
            "for (var i = 0; i < opts.length && out.length < " + SelectOptionsParser.MAX_OPTIONS + "; i++) {" +
            "  var o = opts[i]; if (o.disabled || o.hidden) continue;" +
            "  out.push({ i: i, l: String(o.label || o.text || '').substring(0, " + SelectOptionsParser.MAX_LABEL_CHARS + "), s: o.selected === true }); }" +
            "return { v: 1, multiple: el.multiple === true, options: out }; })()"

    /** Chooses option [index] of a list (toggles it in a multiple-choice list) and announces the change. */
    fun chooseOption(key: String, token: String, index: Int): String {
        require(index in 0..100_000) { "index out of range" }
        return "(function () { 'use strict';" + find(key, token, "false") +
            "if (el.tagName !== 'SELECT' || el.disabled) return false;" +
            "var o = el.options[" + index + "]; if (!o || o.disabled) return false;" +
            "if (el.multiple) { o.selected = !o.selected; } else { el.selectedIndex = " + index + "; }" +
            "el.dispatchEvent(new Event('input', { bubbles: true }));" +
            "el.dispatchEvent(new Event('change', { bubbles: true }));" +
            "return true; })()"
    }

    /**
     * Scrolls by [fraction] of the view's height (negative is up): the scrollable element in the
     * middle of the view if there is one, otherwise the page. Returns `true` when something moved.
     */
    fun scroll(fraction: Double): String {
        require(fraction.isFinite() && kotlin.math.abs(fraction) <= 1.0) { "fraction out of range" }
        return "(function () { 'use strict';" +
            "var h = window.innerHeight || document.documentElement.clientHeight || 0;" +
            "var dy = Math.round(h * " + fraction + ");" +
            "var el = document.elementFromPoint((window.innerWidth || 0) / 2, h / 2);" +
            "while (el && el !== document.body && el !== document.documentElement) {" +
            "  var s = window.getComputedStyle(el);" +
            "  if ((s.overflowY === 'auto' || s.overflowY === 'scroll') && el.scrollHeight > el.clientHeight + 1) {" +
            "    var before = el.scrollTop; el.scrollTop = before + dy; if (el.scrollTop !== before) return true; }" +
            "  el = el.parentElement; }" +
            "var y = window.scrollY;" +
            "try { window.scrollBy({ top: dy, left: 0, behavior: 'instant' }); } catch (e) { window.scrollBy(0, dy); }" +
            "return window.scrollY !== y; })()"
    }
}
