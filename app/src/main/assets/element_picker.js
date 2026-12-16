(function () {
    if (window.__fireTvPickerInstalled) return;
    window.__fireTvPickerInstalled = true;

    var overlayBox = null;
    var labelBox = null;
    var currentEl = null;

    function ensureOverlay() {
        if (!overlayBox && document.documentElement) {
            overlayBox = document.createElement('div');
            overlayBox.id = '__firetv_picker_box';
            overlayBox.style.cssText =
                'position:fixed;pointer-events:none;z-index:2147483646;' +
                'border:3px solid #EF4444;background:rgba(239,68,68,0.18);' +
                'border-radius:4px;box-sizing:border-box;display:none;';
            document.documentElement.appendChild(overlayBox);

            labelBox = document.createElement('div');
            labelBox.id = '__firetv_picker_label';
            labelBox.style.cssText =
                'position:fixed;pointer-events:none;z-index:2147483647;' +
                'background:#111827;color:#F9FAFB;font:600 12px/1.3 sans-serif;' +
                'padding:4px 8px;border-radius:4px;border:1px solid #EF4444;' +
                'max-width:460px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;display:none;';
            document.documentElement.appendChild(labelBox);
        }
    }

    function escapeCss(str) {
        if (window.CSS && typeof window.CSS.escape === 'function') {
            return window.CSS.escape(str);
        }
        return str.replace(/([ #;?%&,.+*~\':"!^$[\]()=>|\/@])/g, '\\$1');
    }

    function validClasses(el) {
        if (!el || !el.classList) return [];
        var list = [];
        for (var i = 0; i < el.classList.length; i++) {
            var c = el.classList[i];
            if (c && c.length < 40 && !/^(active|hover|focus|selected|open|show)$/i.test(c)) {
                list.push(c);
            }
        }
        return list.slice(0, 2);
    }

    function buildSpecificSelector(el) {
        if (!el || el.nodeType !== 1) return '';
        if (el.id) {
            return '#' + escapeCss(el.id);
        }
        var parts = [];
        var cur = el;
        var depth = 0;
        while (cur && cur.nodeType === 1 && cur !== document.documentElement && depth < 4) {
            var tag = cur.tagName.toLowerCase();
            if (cur.id) {
                parts.unshift('#' + escapeCss(cur.id));
                break;
            }
            var classes = validClasses(cur);
            var seg = tag;
            if (classes.length > 0) {
                seg += '.' + classes.map(escapeCss).join('.');
            } else if (cur.parentElement) {
                var siblings = cur.parentElement.children;
                var sameTagCount = 0;
                var index = 0;
                for (var i = 0; i < siblings.length; i++) {
                    if (siblings[i].tagName === cur.tagName) {
                        sameTagCount++;
                        if (siblings[i] === cur) index = sameTagCount;
                    }
                }
                if (sameTagCount > 1) {
                    seg += ':nth-of-type(' + index + ')';
                }
            }
            parts.unshift(seg);
            cur = cur.parentElement;
            depth++;
        }
        return parts.join(' > ');
    }

    function buildBroadSelector(el) {
        if (!el || el.nodeType !== 1) return '';
        var tag = el.tagName.toLowerCase();
        var classes = validClasses(el);
        if (classes.length > 0) {
            return tag + '.' + classes.map(escapeCss).join('.');
        }
        if (tag === 'iframe' && el.getAttribute('src')) {
            try {
                var u = new URL(el.getAttribute('src'), location.href);
                return 'iframe[src*="' + u.hostname + '"]';
            } catch (e) {}
        }
        return buildSpecificSelector(el);
    }

    function highlightElement(el) {
        ensureOverlay();
        if (!el || el === document.documentElement || el === document.body) {
            overlayBox.style.display = 'none';
            labelBox.style.display = 'none';
            currentEl = null;
            return null;
        }
        currentEl = el;
        var rect = el.getBoundingClientRect();
        overlayBox.style.display = 'block';
        overlayBox.style.left = Math.max(0, rect.left) + 'px';
        overlayBox.style.top = Math.max(0, rect.top) + 'px';
        overlayBox.style.width = Math.max(4, rect.width) + 'px';
        overlayBox.style.height = Math.max(4, rect.height) + 'px';

        var specific = buildSpecificSelector(el);
        var broad = buildBroadSelector(el);
        var count = 1;
        try {
            if (broad) count = document.querySelectorAll(broad).length;
        } catch (e) {}

        var iframeSrc = '';
        if (el.tagName && el.tagName.toLowerCase() === 'iframe') {
            iframeSrc = el.getAttribute('src') || '';
        }

        labelBox.style.display = 'block';
        labelBox.textContent = (broad || specific) + ' (' + count + '개 요소)';
        var labelTop = rect.top > 34 ? rect.top - 28 : Math.min(window.innerHeight - 30, rect.bottom + 6);
        labelBox.style.left = Math.max(8, Math.min(window.innerWidth - 260, rect.left)) + 'px';
        labelBox.style.top = Math.max(8, labelTop) + 'px';

        return {
            tag: el.tagName ? el.tagName.toLowerCase() : '',
            specificSelector: specific,
            broadSelector: broad || specific,
            matchCount: count,
            iframeSrc: iframeSrc
        };
    }

    window.__fireTvPickerHoverRatio = function (rx, ry) {
        ensureOverlay();
        var x = Math.max(0, Math.min(window.innerWidth - 1, rx * window.innerWidth));
        var y = Math.max(0, Math.min(window.innerHeight - 1, ry * window.innerHeight));
        var prevBox = overlayBox.style.display;
        var prevLabel = labelBox.style.display;
        overlayBox.style.display = 'none';
        labelBox.style.display = 'none';
        var el = document.elementFromPoint(x, y);
        overlayBox.style.display = prevBox;
        labelBox.style.display = prevLabel;
        var info = highlightElement(el);
        return JSON.stringify(info);
    };

    window.__fireTvPickerExpandParent = function () {
        if (!currentEl || !currentEl.parentElement) return JSON.stringify(null);
        if (currentEl.parentElement === document.body || currentEl.parentElement === document.documentElement) {
            return JSON.stringify(highlightElement(currentEl));
        }
        return JSON.stringify(highlightElement(currentEl.parentElement));
    };

    window.__fireTvPickerGetCurrent = function () {
        if (!currentEl) return JSON.stringify(null);
        return JSON.stringify(highlightElement(currentEl));
    };

    window.__fireTvPickerCleanup = function () {
        if (overlayBox && overlayBox.parentNode) overlayBox.parentNode.removeChild(overlayBox);
        if (labelBox && labelBox.parentNode) labelBox.parentNode.removeChild(labelBox);
        overlayBox = null;
        labelBox = null;
        currentEl = null;
        window.__fireTvPickerInstalled = false;
    };
})();
