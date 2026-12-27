package eyeaccess.feature.browser.web

import eyeaccess.core.engine.browser.JsLiteral
import eyeaccess.core.engine.browser.PageElementParser

/**
 * The scripts the browser runs inside web pages with `WebView.evaluateJavascript` (ARCHITECTURE
 * §11). They run in the page's own JavaScript world, so the page can see and change what they
 * use: their results are untrusted and go through [PageElementParser]. Nothing typed is ever
 * written into these scripts except as a [JsLiteral] string.
 */
internal object PageScripts {

    /** The name of the page property that holds the token-to-element map: letters, digits, `_`. */
    private val STORE_KEY = Regex("^[A-Za-z_][A-Za-z0-9_]{7,63}$")

    /**
     * Lists the links, buttons, fields and other controls on the visible part of the page, at
     * most [maxItems], as `{"v":1,"more":…,"items":[…]}` (see [PageElementParser]). Rectangles
     * are in the web view's own pixels: the script converts from CSS pixels with the visual
     * viewport's offset and the ratio of the view's width ([viewWidthPx]) to the visual
     * viewport's CSS width, so pinch zoom and page scale are included. A page is scaled alike in
     * both directions, and the height is no measure: while the view changes it, the page still
     * has the old one. Each element gets a token, valid until the next listing, kept in a
     * non-enumerable page property [storeKey].
     *
     * Not listed: hidden or disabled elements, elements whose centre is covered by something
     * else (a banner or a dialog: a tap would not reach them, ADR-029), elements inside frames,
     * file fields (uploads are not supported) and date, time, colour and range fields, whose
     * system pickers gaze cannot operate. Password fields are listed by label only: their
     * content is never read.
     *
     * Websites often hide a checkbox or a round button altogether and draw their own beside its
     * label. Such a control is listed when its label is in reach, and its token stands for the
     * label, which [ActionScripts.clickLabel] clicks.
     */
    fun collectElements(
        storeKey: String,
        viewWidthPx: Int,
        maxItems: Int = PageElementParser.MAX_ELEMENTS,
    ): String {
        require(STORE_KEY.matches(storeKey)) { "invalid store key" }
        require(viewWidthPx > 0) { "the view has no size" }
        require(maxItems in 1..PageElementParser.MAX_ELEMENTS) { "maxItems out of range" }
        return "(" + COLLECT_FUNCTION + ")(" +
            JsLiteral.string(storeKey) + "," + viewWidthPx + "," + maxItems + ")"
    }

    /** Whether a label is in view and not covered: something of it is in the middle of one of its first lines. */
    const val LABEL_IN_REACH = """function (label) {
  var root = label.getRootNode ? label.getRootNode() : document;
  var finder = root && typeof root.elementFromPoint === 'function' ? root : document;
  var lines = label.getClientRects();
  for (var i = 0; i < lines.length && i < 4; i++) {
    var hit = finder.elementFromPoint((lines[i].left + lines[i].right) / 2, (lines[i].top + lines[i].bottom) / 2);
    if (hit && label.contains(hit)) return true;
  }
  return false;
}"""

    /**
     * ES5 with `Map`, so it also runs on the old WebView of an unupdated Android 9 device. The
     * name follows the usual order of accessible-name sources (aria-label, aria-labelledby,
     * label, the control's own text, alt, title) without trying to be complete.
     */
    private const val COLLECT_FUNCTION = """function (key, viewW, maxItems) {
  'use strict';
  var vv = window.visualViewport;
  var offX = vv ? vv.offsetLeft : 0;
  var offY = vv ? vv.offsetTop : 0;
  var cssW = vv ? vv.width : window.innerWidth;
  var cssH = vv ? vv.height : window.innerHeight;
  if (!(cssW > 0) || !(cssH > 0)) return { v: 1, more: false, items: [] };
  var scale = viewW / cssW;
  var store = new Map();
  try {
    Object.defineProperty(window, key, { value: store, configurable: true, enumerable: false, writable: false });
  } catch (e) {
    return { v: 1, more: false, items: [] };
  }
  var TEXT_TYPES = { text: 'text', search: 'search', email: 'email', url: 'url', tel: 'tel', number: 'number', password: 'password' };
  function byRole(el, role) {
    switch (role) {
      case 'link': return { k: 'link' };
      case 'button': case 'menuitem': case 'menuitemcheckbox': case 'menuitemradio':
      case 'tab': case 'option': case 'treeitem': return { k: 'button' };
      case 'checkbox': case 'switch': return { k: 'checkbox' };
      case 'radio': return { k: 'radio' };
      case 'textbox': case 'searchbox': return el.isContentEditable ? { k: 'field', f: 'editable' } : { k: 'other' };
      default: return null;
    }
  }
  function classify(el) {
    if (el.disabled === true) return null;
    var tag = el.tagName;
    var role = (el.getAttribute('role') || '').toLowerCase();
    if (tag === 'A' || tag === 'AREA') {
      if (el.hasAttribute('href')) return { k: 'link' };
    } else if (tag === 'BUTTON' || tag === 'SUMMARY') {
      return { k: 'button' };
    } else if (tag === 'SELECT') {
      return { k: 'select' };
    } else if (tag === 'TEXTAREA') {
      return el.readOnly ? null : { k: 'field', f: 'textarea' };
    } else if (tag === 'INPUT') {
      var type = el.type;
      if (TEXT_TYPES.hasOwnProperty(type)) return el.readOnly ? null : { k: 'field', f: TEXT_TYPES[type] };
      if (type === 'checkbox') return { k: 'checkbox' };
      if (type === 'radio') return { k: 'radio' };
      if (type === 'button' || type === 'submit' || type === 'reset' || type === 'image') return { k: 'button' };
      return null;
    }
    if (el.isContentEditable && !(el.parentElement && el.parentElement.isContentEditable)) return { k: 'field', f: 'editable' };
    if (role) {
      var r = byRole(el, role);
      if (r) return r;
    }
    if (el.hasAttribute('onclick') || (el.hasAttribute('tabindex') && el.tabIndex >= 0)) return { k: 'other' };
    return null;
  }
  function textOf(node) {
    var t = node && node.textContent;
    return typeof t === 'string' ? t.slice(0, 400) : '';
  }
  function nameOf(el) {
    var n = el.getAttribute('aria-label');
    if (n && n.trim()) return n;
    var ids = el.getAttribute('aria-labelledby');
    if (ids) {
      var root = el.getRootNode ? el.getRootNode() : document;
      var parts = [];
      ids.split(/\s+/).forEach(function (id) {
        var ref = id && root.getElementById ? root.getElementById(id) : null;
        if (ref) parts.push(textOf(ref));
      });
      if (parts.join('').trim()) return parts.join(' ');
    }
    if (el.labels && el.labels.length) {
      var labels = [];
      for (var i = 0; i < el.labels.length; i++) labels.push(textOf(el.labels[i]));
      if (labels.join('').trim()) return labels.join(' ');
    }
    if (el.tagName === 'INPUT') {
      var t = el.type;
      if ((t === 'submit' || t === 'reset' || t === 'button') && el.value) return el.value;
      if (t === 'image' && el.alt) return el.alt;
      if (el.placeholder) return el.placeholder;
    } else if (el.tagName === 'TEXTAREA' && el.placeholder) {
      return el.placeholder;
    } else if (el.tagName === 'SELECT') {
      var chosen = el.options[el.selectedIndex];
      if (chosen && chosen.text) return chosen.text;
    } else {
      var text = textOf(el);
      if (text.trim()) return text;
      var img = el.querySelector('img[alt]');
      if (img && img.alt) return img.alt;
    }
    return el.getAttribute('title') || '';
  }
  function boundsOf(el) {
    var r = el.getBoundingClientRect();
    if (!(r.width >= 1 && r.height >= 1)) return null;
    var left = Math.max(r.left, offX);
    var top = Math.max(r.top, offY);
    var right = Math.min(r.right, offX + cssW);
    var bottom = Math.min(r.bottom, offY + cssH);
    if (right - left < 1 || bottom - top < 1) return null;
    var style = window.getComputedStyle(el);
    if (style.visibility === 'hidden' || style.visibility === 'collapse') return null;
    // Websites make a checkbox or a list transparent and draw their own under it. A tap still gets it.
    var control = el.tagName === 'INPUT' || el.tagName === 'SELECT' || el.tagName === 'TEXTAREA';
    if (Number(style.opacity) === 0 && !control) return null;
    return {
      x: Math.round((left - offX) * scale),
      y: Math.round((top - offY) * scale),
      w: Math.max(1, Math.round((right - left) * scale)),
      h: Math.max(1, Math.round((bottom - top) * scale)),
      cx: (left + right) / 2,
      cy: (top + bottom) / 2
    };
  }
  // A touch at the centre must reach the element itself (ADR-029): an element under a banner or
  // dialog is not listed, as a finger could not reach it either.
  function reachable(el, cx, cy) {
    var root = el.getRootNode ? el.getRootNode() : document;
    var finder = root && typeof root.elementFromPoint === 'function' ? root : document;
    var hit = finder.elementFromPoint(cx, cy);
    return !!hit && (hit === el || el.contains(hit));
  }
  var inReach = """ + LABEL_IN_REACH + """;
  function labelOf(el) {
    if (el.tagName !== 'INPUT' || (el.type !== 'checkbox' && el.type !== 'radio') || !el.labels) return null;
    for (var i = 0; i < el.labels.length; i++) {
      if (boundsOf(el.labels[i]) && inReach(el.labels[i])) return el.labels[i];
    }
    return null;
  }
  var items = [];
  var more = false;
  var roots = [document];
  var count = 0;
  outer:
  while (roots.length) {
    var all = roots.shift().querySelectorAll('*');
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (el.shadowRoot) roots.push(el.shadowRoot);
      var c = classify(el);
      if (!c) continue;
      var b = boundsOf(el);
      var label = null;
      if (!b || !reachable(el, b.cx, b.cy)) {
        label = labelOf(el);
        if (!label) continue;
        b = boundsOf(label);
      }
      if (items.length >= maxItems) { more = true; break outer; }
      var token = 'e' + (++count);
      store.set(token, label || el);
      var item = { t: token, k: c.k, n: nameOf(el), x: b.x, y: b.y, w: b.w, h: b.h };
      if (label) item.l = true;
      if (c.k === 'link' && typeof el.href === 'string') item.u = el.href;
      if (c.k === 'field') {
        item.f = c.f;
        if (typeof el.maxLength === 'number' && el.maxLength > 0) item.m = el.maxLength;
      }
      items.push(item);
    }
  }
  return { v: 1, more: more, items: items };
}"""
}
