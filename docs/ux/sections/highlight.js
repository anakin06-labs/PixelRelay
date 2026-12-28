// Draws the highlight on what the controller is on, the same in every drawing: a flat outline with stepped pixel corners
// and a thin tint of the accent inside it. It lies round the thing (marked by a plain accent ring, or by the class hl), and the thing keeps its size and its own border.
(function () {
  var U = 3, GAP = 4;   // the width of the outline and of one step, and how far the outline stands out
  var probe = document.createElement('i'); probe.style.cssText = 'position:absolute;border:2px solid var(--border-accent)'; document.body.appendChild(probe);
  var accent = getComputedStyle(probe).borderTopColor; probe.remove();
  var things = [].slice.call(document.querySelectorAll('body *')).filter(function (e) {
    if (e.classList.contains('hl')) return true;
    if (e.matches('.sws i')) return false;   // the color picked, not the highlight
    var c = getComputedStyle(e);
    return (parseFloat(c.borderTopWidth) > 1 && c.borderTopColor === accent) || (c.outlineStyle === 'solid' && c.outlineColor === accent);
  });
  function root(e) { while (e.parentElement !== document.body) e = e.parentElement; return e; }
  function stair(x0, y0, x1, y1, r) {
    var n = Math.floor(r / U), c = [], i, tl = [], back;
    for (i = 0; i < n; i++) { var y = (i + 0.5) * U; c.push(Math.round((r - Math.sqrt(Math.max(0, r * r - (r - y) * (r - y)))) / U) * U); }
    for (i = n - 1; i >= 0; i--) tl.push([c[i], (i + 1) * U], [c[i], i * U]);
    back = tl.slice().reverse();
    var p = [].concat(tl.map(function (q) { return [x0 + q[0], y0 + q[1]]; }), back.map(function (q) { return [x1 - q[0], y0 + q[1]]; }),
      tl.map(function (q) { return [x1 - q[0], y1 - q[1]]; }), back.map(function (q) { return [x0 + q[0], y1 - q[1]]; }));
    if (!p.length) p = [[x0, y0], [x1, y0], [x1, y1], [x0, y1]];
    return 'M' + p.map(function (q) { return q.join(' '); }).join('L') + 'Z';
  }
  things.forEach(function (e) {
    var c = getComputedStyle(e), b = parseFloat(c.borderTopWidth), own = e.classList.contains('hl');
    if (!own && b > 1 && c.borderTopColor === accent) {   // the plain ring becomes the thing's own thin border; what is in it stays where it is
      var pad = ['Top', 'Right', 'Bottom', 'Left'].map(function (s) { return parseFloat(c['padding' + s]) + b; });
      e.style.border = '0.5px solid var(--border)'; b = parseFloat(c.borderTopWidth);
      ['Top', 'Right', 'Bottom', 'Left'].forEach(function (s, i) { e.style['padding' + s] = (pad[i] - b) + 'px'; });
    }
    e.style.outline = 'none';
    if (root(e).querySelector('.dim') && !e.closest('.dim')) return;   // while a warning is up, the highlight is in the warning
    var r = root(e), s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    if (getComputedStyle(r).position === 'static') r.style.position = 'relative';
    s.setAttribute('class', 'hlo'); s.setAttribute('aria-hidden', 'true');
    s.style.cssText = 'position:absolute;pointer-events:none;overflow:visible;z-index:40;margin:0;color:' + (own ? '#E8871E' : 'var(--hl, #378ADD)');
    r.appendChild(s);
    function draw() {
      var a = e.getBoundingClientRect(), o = r.getBoundingClientRect(), w = Math.round(a.width) + 2 * GAP, h = Math.round(a.height) + 2 * GAP;
      s.style.display = a.width ? 'block' : 'none'; if (!a.width) return;
      s.style.left = Math.round(a.left - o.left - r.clientLeft) - GAP + 'px'; s.style.top = Math.round(a.top - o.top - r.clientTop) - GAP + 'px';
      s.setAttribute('width', w); s.setAttribute('height', h);
      var rad = Math.min(parseFloat(getComputedStyle(e).borderTopLeftRadius) || 0, a.height / 2) + GAP, inn = stair(U, U, w - U, h - U, rad - U);
      s.innerHTML = '<path fill="currentColor" fill-opacity=".09" d="' + inn + '"/><path fill="currentColor" fill-rule="evenodd" d="' + stair(0, 0, w, h, rad) + inn + '"/>';
    }
    draw(); new ResizeObserver(draw).observe(e); new ResizeObserver(draw).observe(document.body);
    window.addEventListener('load', draw); setTimeout(draw, 500);
  });
})();
