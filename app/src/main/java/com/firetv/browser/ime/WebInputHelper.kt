package com.firetv.browser.ime

import org.json.JSONObject

data class WebInputInfo(
    val value: String,
    val placeholder: String,
    val isPassword: Boolean,
    val isMultiline: Boolean,
    val tag: String
)

/**
 * JavaScript bridge helpers for detecting editable fields inside WebView
 * (including shadow DOM and same-origin iframes) and injecting Korean/text input
 * reliably into both standard HTML forms and SPA frameworks (React/Vue/YouTube/Naver).
 */
object WebInputHelper {

    private const val SHARED_JS_HELPERS = """
        function isEditable(el) {
            if (!el || el.nodeType !== 1) return false;
            if (el.disabled || el.readOnly) return false;
            var tag = (el.tagName || '').toUpperCase();
            if (tag === 'TEXTAREA') return true;
            if (tag === 'INPUT') {
                var t = (el.getAttribute('type') || 'text').toLowerCase();
                var nonText = {
                    button:1, submit:1, reset:1, checkbox:1, radio:1,
                    file:1, hidden:1, image:1, range:1, color:1,
                    date:1, 'datetime-local':1, month:1, time:1, week:1
                };
                return !nonText[t];
            }
            return !!el.isContentEditable;
        }
        function deepActiveElement(doc) {
            var cur = doc && doc.activeElement;
            var guard = 0;
            while (cur && guard++ < 12) {
                if (cur.shadowRoot && cur.shadowRoot.activeElement) {
                    cur = cur.shadowRoot.activeElement;
                    continue;
                }
                if ((cur.tagName || '').toUpperCase() === 'IFRAME') {
                    try {
                        if (cur.contentDocument && cur.contentDocument.activeElement) {
                            cur = cur.contentDocument.activeElement;
                            continue;
                        }
                    } catch (e) { break; }
                }
                break;
            }
            return cur;
        }
        function deepElementFromPoint(doc, x, y) {
            if (!doc || !doc.elementFromPoint) return null;
            var cur = doc.elementFromPoint(x, y);
            var guard = 0;
            while (cur && guard++ < 12) {
                if (cur.shadowRoot && cur.shadowRoot.elementFromPoint) {
                    var inner = cur.shadowRoot.elementFromPoint(x, y);
                    if (inner && inner !== cur) {
                        cur = inner;
                        continue;
                    }
                }
                if ((cur.tagName || '').toUpperCase() === 'IFRAME') {
                    try {
                        var rect = cur.getBoundingClientRect();
                        if (cur.contentDocument && cur.contentDocument.elementFromPoint) {
                            var frameEl = cur.contentDocument.elementFromPoint(x - rect.left, y - rect.top);
                            if (frameEl) {
                                cur = frameEl;
                                continue;
                            }
                        }
                    } catch (e) { break; }
                }
                break;
            }
            return cur;
        }
        function resolveEditable(el) {
            if (!el) return null;
            if (isEditable(el)) return el;
            // Check parent label -> associated input
            var p = el;
            for (var i = 0; i < 4 && p; i++) {
                if (isEditable(p)) return p;
                if ((p.tagName || '').toUpperCase() === 'LABEL' && p.control && isEditable(p.control)) {
                    return p.control;
                }
                p = p.parentElement;
            }
            // Check if a small search wrapper contains a single editable input
            if (el.querySelector) {
                var child = el.querySelector('input, textarea, [contenteditable="true"]');
                if (child && isEditable(child)) {
                    var r = el.getBoundingClientRect();
                    if (r.height > 0 && r.height <= 90) return child;
                }
            }
            return null;
        }
        function serializeEditable(el) {
            window.__fireTvActiveInput = el;
            try { el.focus(); } catch (e) {}
            var tag = (el.tagName || '').toUpperCase();
            var val = el.isContentEditable ? (el.innerText || '') : (el.value || '');
            var ph = el.getAttribute('placeholder') || el.getAttribute('aria-label') || el.getAttribute('title') || '';
            var isPw = tag === 'INPUT' && (el.getAttribute('type') || '').toLowerCase() === 'password';
            var isMulti = tag === 'TEXTAREA' || !!el.isContentEditable;
            return JSON.stringify({
                value: val,
                placeholder: ph,
                isPassword: isPw,
                isMultiline: isMulti,
                tag: tag
            });
        }
    """

    fun buildSnapshotActiveElementJs(): String = """
        (function() {
            $SHARED_JS_HELPERS
            window.__fireTvPrevActive = deepActiveElement(document);
        })();
    """.trimIndent()

    fun buildDetectInputAtRatioJs(rx: Float, ry: Float): String = """
        (function() {
            $SHARED_JS_HELPERS
            var x = Math.max(0, Math.min(window.innerWidth - 1, Math.round(window.innerWidth * ($rx))));
            var y = Math.max(0, Math.min(window.innerHeight - 1, Math.round(window.innerHeight * ($ry))));
            var atPoint = resolveEditable(deepElementFromPoint(document, x, y));
            if (atPoint) return serializeEditable(atPoint);

            var active = deepActiveElement(document);
            if (active && isEditable(active) && active !== window.__fireTvPrevActive) {
                return serializeEditable(active);
            }
            return null;
        })();
    """.trimIndent()

    fun buildFindFocusedOrSearchInputJs(): String = """
        (function() {
            $SHARED_JS_HELPERS
            var stored = window.__fireTvActiveInput;
            if (stored && stored.isConnected && isEditable(stored)) {
                return serializeEditable(stored);
            }
            var active = deepActiveElement(document);
            if (active && isEditable(active)) {
                return serializeEditable(active);
            }
            var selectors = [
                'input[type="search"]',
                'input[name="q"]',
                'input[name="query"]',
                'input[name="search_query"]',
                'input[type="text"]',
                'textarea'
            ];
            for (var i = 0; i < selectors.length; i++) {
                var nodes = document.querySelectorAll(selectors[i]);
                for (var j = 0; j < nodes.length; j++) {
                    var n = nodes[j];
                    if (!isEditable(n)) continue;
                    var r = n.getBoundingClientRect();
                    if (r.width >= 40 && r.height >= 16 && r.bottom > 0 && r.top < window.innerHeight) {
                        return serializeEditable(n);
                    }
                }
            }
            return null;
        })();
    """.trimIndent()

    fun buildApplyInputJs(text: String, submitEnter: Boolean): String {
        val quotedText = JSONObject.quote(text)
        return """
            (function() {
                $SHARED_JS_HELPERS
                var el = window.__fireTvActiveInput;
                if (!el || !el.isConnected) {
                    el = deepActiveElement(document);
                }
                if (!el || !isEditable(el)) return 'missing';

                var val = $quotedText;
                try { el.focus(); } catch (e) {}

                var win = (el.ownerDocument && el.ownerDocument.defaultView) || window;
                var tag = (el.tagName || '').toUpperCase();
                if (el.isContentEditable) {
                    el.innerText = val;
                } else {
                    var proto = tag === 'TEXTAREA'
                        ? (win.HTMLTextAreaElement && win.HTMLTextAreaElement.prototype)
                        : (win.HTMLInputElement && win.HTMLInputElement.prototype);
                    var desc = proto ? Object.getOwnPropertyDescriptor(proto, 'value') : null;
                    if (desc && desc.set) {
                        desc.set.call(el, val);
                    } else {
                        el.value = val;
                    }
                }

                try {
                    el.dispatchEvent(new InputEvent('input', { bubbles: true, cancelable: true, data: val, inputType: 'insertText' }));
                } catch (e) {
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                }
                el.dispatchEvent(new Event('change', { bubbles: true }));

                if (${if (submitEnter) "true" else "false"}) {
                    var keyOpts = {
                        key: 'Enter',
                        code: 'Enter',
                        keyCode: 13,
                        which: 13,
                        bubbles: true,
                        cancelable: true
                    };
                    var kd = new KeyboardEvent('keydown', keyOpts);
                    var notCanceled = el.dispatchEvent(kd);
                    el.dispatchEvent(new KeyboardEvent('keypress', keyOpts));
                    el.dispatchEvent(new KeyboardEvent('keyup', keyOpts));

                    if (notCanceled && el.form) {
                        try {
                            if (typeof el.form.requestSubmit === 'function') {
                                el.form.requestSubmit();
                            } else {
                                el.form.submit();
                            }
                        } catch (e) {
                            try { el.form.submit(); } catch (e2) {}
                        }
                    }
                }
                return 'ok';
            })();
        """.trimIndent()
    }

    fun parseWebInputInfo(raw: String?): WebInputInfo? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return try {
            val unquoted = if (raw.startsWith("\"")) JSONObject("{\"v\":$raw}").getString("v") else raw
            if (unquoted == "null" || unquoted.isBlank()) return null
            val obj = JSONObject(unquoted)
            WebInputInfo(
                value = obj.optString("value", ""),
                placeholder = obj.optString("placeholder", ""),
                isPassword = obj.optBoolean("isPassword", false),
                isMultiline = obj.optBoolean("isMultiline", false),
                tag = obj.optString("tag", "INPUT")
            )
        } catch (_: Exception) {
            null
        }
    }
}
