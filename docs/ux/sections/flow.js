// Numbers the drawings of a section, and, when the address says so, shows one drawing alone with numbered rings on what is pressed.
// Address: sections/x.html#d=<json>  with {"d":"3.1","m":[["Set up",1,0]]}  (text on the control, ring number, which match)
(function () {
  var kids = [].slice.call(document.body.children), base = '', sec = '', count = {}, capn = 0, all = [];
  kids.forEach(function (el) {
    if (el.classList.contains('h3')) { var m = el.textContent.match(/^(\d+)\./); sec = m ? m[1] : 'U'; base = sec; }
    else if (el.tagName === 'P' && el.classList.contains('cap')) { var n = el.textContent.match(/^\s*(\d+\.\d+)/); if (n) base = n[1]; else if (!sec) { capn++; base = String(capn); } }
    else if (el.tagName === 'DIV' && el.offsetHeight > 40) { if (!base) { capn++; base = String(capn); } count[base] = (count[base] || 0) + 1; el.dataset.b = base; all.push(el); }
  });
  var seen = {};
  all.forEach(function (el) { var b = el.dataset.b; seen[b] = (seen[b] || 0) + 1; el.dataset.d = count[b] > 1 ? b + 'abcdefghijklmnop'[seen[b] - 1] : b; });
  if (location.hash.indexOf('#p=') === 0) {
    var want = parseInt(location.hash.slice(3), 10), part = 0;
    kids.forEach(function (k) {
      if (k.classList.contains('h3')) { part++; k.style.display = 'none'; return; }
      if (k.tagName === 'STYLE' || k.tagName === 'LINK' || k.tagName === 'SCRIPT') return;
      if (part !== want) k.style.display = 'none';
    });
    return;
  }
  if (location.hash.indexOf('#d=') !== 0) return;
  var q = JSON.parse(decodeURIComponent(location.hash.slice(3)));
  var el = all.filter(function (e) { return e.dataset.d === q.d; })[0];
  if (!el) { document.body.innerHTML = '<p style="font:13px system-ui">No drawing ' + q.d + '</p>'; return; }
  kids.forEach(function (k) { if (k !== el && k.tagName !== 'STYLE' && k.tagName !== 'LINK' && k.tagName !== 'SCRIPT') k.style.display = 'none'; });
  document.body.style.margin = '0'; document.body.style.padding = '0'; document.body.style.background = 'transparent'; el.style.margin = '0'; el.classList.add('shown');
  function txt(e) { var c = e.cloneNode(true); [].slice.call(c.querySelectorAll('.kb')).forEach(function (k) { k.remove(); }); return (c.textContent || '').replace(/\s+/g, ' ').trim().toLowerCase(); }
  function place() {
    [].slice.call(document.querySelectorAll('.fring')).forEach(function (r) { r.remove(); });
    (q.m || []).forEach(function (mk) {
      var want = mk[0].toLowerCase(), hits = [].slice.call(el.querySelectorAll('*')).filter(function (e) {
        if (txt(e) !== want) return false;
        return ![].slice.call(e.children).some(function (c) { return txt(c) === want; });
      });
      var t = hits[mk[2] || 0]; if (!t) return;
      var r = t.getBoundingClientRect(), ring = document.createElement('div');
      ring.className = 'fring';
      ring.style.cssText = 'position:absolute;z-index:99;box-sizing:border-box;border:3px solid #d81b60;border-radius:10px;pointer-events:none;left:' + (r.left + scrollX - 6) + 'px;top:' + (r.top + scrollY - 6) + 'px;width:' + (r.width + 12) + 'px;height:' + (r.height + 12) + 'px';
      var n = document.createElement('span'); n.textContent = mk[1];
      n.style.cssText = 'position:absolute;left:-13px;top:-13px;width:24px;height:24px;border-radius:50%;background:#d81b60;color:#fff;font:700 14px system-ui;display:flex;align-items:center;justify-content:center';
      ring.appendChild(n); document.body.appendChild(ring);
    });
  }
  place(); setTimeout(place, 500); window.addEventListener('load', place);
})();
