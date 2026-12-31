# Builds sections/paths-<name>.html: every screen as it is drawn, with a numbered ring on each thing that can be pressed,
# and beside it every way on from that screen: a press, or something that happens.
# A sheet is (key, title, section file, drawing number, [paths]).
# HANDS, where a file has it, says for each sheet which device is in the player's hand and what they know by now.
# A path is (ring text or None, which match, what the player does or what happens, what follows, key of the next sheet or None).
import io, html, json, sys
e = html.escape
SETS = {}; HANDS = {}
import glob, os
for f in sorted(glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'paths', '*.py'))):
    ns = {}
    exec(io.open(f, encoding='utf-8').read(), ns)
    SETS[ns['NAME']] = ns['SET']; HANDS.update(ns.get('HANDS', {}))

SCALE = 0.56
THUMB = 0.27
def norm(paths):
    # old form: a 5-part row whose ring text is None becomes a decision with one answer
    out = []
    for p in paths:
        if p[0] == '?': out.append(p)
        else: out.append(p)
    return out
def then_html(then):
    t = e(then)
    return t
def build(name):
    title, sheets = SETS[name]
    keys = {s[0]: s for s in sheets}
    def result(then, to):
        if to and to in keys:
            k = keys[to]
            q = json.dumps({'d': k[3], 'm': []}, separators=(',', ':'))
            return '<a class="res" href="#%s"><span class="thw"><iframe class="th" scrolling="no" loading="lazy" tabindex="-1" src="%s.html#d=%s"></iframe></span><span class="rt"><b>%s</b>%s</span></a>' % (to, k[2], e(q), e(k[1]), then_html(then))
        return '<span class="res none"><span class="rt">%s</span></span>' % then_html(then)
    arrow = lambda lab: '<span class="ar"><span class="lb">%s</span><span class="ln"></span></span>' % e(lab)
    out = '<p class="cap">Every screen as it is drawn. A numbered ring marks each thing that can be pressed, and the list beside the screen names them. A gray dot stands for a press on something that has no words of its own. Under the screen is what happens: each press with an arrow to the screen it leads to, and each thing that happens without a press as a decision box with its outcomes. Pressing a small screen goes to that screen.</p>'
    for key, t, sec, d, paths in sheets:
        marks, n, idx, proc = [], 0, '', ''
        for p in norm(paths):
            if p[0] == '?':
                _, q, answers = p
                rows = ''.join('<div class="an">%s%s</div>' % (arrow(a), result(th, to)) for a, th, to in answers)
                proc += '<div class="pr dec"><span class="dia"><span>%s</span></span><div class="ans">%s</div></div>' % (e(q), rows)
            else:
                text, occ, how, then, to = p
                if text is None: badge = '<span class="no un">&bull;</span>'
                else:
                    n += 1; marks.append([text, n, occ]); badge = '<span class="no">%d</span>' % n
                idx += '<tr><td>%s</td><td>%s</td></tr>' % (badge, e(how))
                proc += '<div class="pr"><span class="pb">%s<span>%s</span></span>%s%s</div>' % (badge, e(how), arrow(''), result(then, to))
        q = json.dumps({'d': d, 'm': marks}, separators=(',', ':'))
        out += '<div class="h3" id="%s">%s</div>' % (key, e(t))
        if key in HANDS: out += '<p class="who"><b>In hand:</b> %s. <b>Known by now:</b> %s.</p>' % (e(HANDS[key][0]), e(HANDS[key][1]))
        out += '<div class="sh"><div class="scw"><iframe class="sc" scrolling="no" data-src="%s.html#d=%s"></iframe></div>%s</div>' % (sec, e(q), ('<table class="pt"><tr><th></th><th>Can be pressed</th></tr>%s</table>' % idx) if idx else '<p class="cap">Nothing to press on this screen.</p>')
        out += '<div class="proc"><div class="ph">What happens</div>%s</div>' % proc
    css = '''body{margin:0;width:700px;font-family:system-ui,sans-serif;color:#1a1a1a;background:#fcfcfc}
.cap{font-size:13px;line-height:1.55;color:#5e5e5e;margin:6px 0 8px}
.h3{font-size:15px;font-weight:600;margin:34px 0 6px;padding-top:14px;border-top:1px solid #0000001a}.dn{font:12px ui-monospace,Consolas,monospace;color:#185FA5;margin-left:4px;font-weight:400}
.who{font-size:12.5px;line-height:1.5;color:#5e5e5e;margin:0 0 8px}.who b{font-weight:600;color:#1a1a1a}
.sh{display:grid;grid-template-columns:%dpx minmax(0,1fr);column-gap:14px;align-items:start}
.scw{width:%dpx;overflow:hidden;border-radius:10px}
.sc{width:700px;height:400px;border:0;display:block;transform:scale(%s);transform-origin:0 0}
table.pt{border-collapse:collapse;font-size:12.5px;line-height:1.4;width:100%%}
table.pt th{text-align:left;font-weight:600;font-size:11.5px;color:#5e5e5e;padding:0 8px 4px 0;border-bottom:1px solid #0000001a}
table.pt td{vertical-align:top;padding:5px 8px 5px 0;border-bottom:1px solid #0000001a}
.no{flex:none;display:inline-flex;width:20px;height:20px;border-radius:50%%;background:#d81b60;color:#fff;font-weight:700;font-size:12px;align-items:center;justify-content:center}
.no.un{background:#7a7568}
.tbd{display:inline-block;font-size:10.5px;font-weight:600;color:#A35A00;background:#fdf1dc;border-radius:4px;padding:1px 6px;margin-right:4px}
.proc{margin-top:10px;background:#f3f1ea;border-radius:12px;padding:10px 12px 12px;display:flex;flex-direction:column;gap:10px}
.ph{font-size:11px;letter-spacing:.08em;text-transform:uppercase;color:#7a7568;font-weight:600}
.pr{display:grid;grid-template-columns:190px 70px minmax(0,1fr);align-items:center}
.pr.dec{grid-template-columns:190px minmax(0,1fr);align-items:center}
.pb{display:flex;align-items:center;gap:8px;background:#fff;border:1px solid #00000026;border-radius:10px;padding:8px 10px;font-size:12.5px;line-height:1.35}
.dia{position:relative;height:92px;display:flex;align-items:center;justify-content:center}
.dia:before{content:"";position:absolute;inset:0;background:#fff7e8;clip-path:polygon(50%% 0,100%% 50%%,50%% 100%%,0 50%%)}
.dia:after{content:"";position:absolute;inset:0;background:#A35A00;clip-path:polygon(50%% 0,100%% 50%%,50%% 100%%,0 50%%,50%% 0,50%% 2px,2%% 50%%,50%% calc(100%% - 2px),98%% 50%%,50%% 2px)}
.dia span{position:relative;z-index:1;width:112px;text-align:center;font-size:11.5px;line-height:1.25;font-weight:600;color:#5b3200}
.ans{display:flex;flex-direction:column;gap:8px}
.an{display:grid;grid-template-columns:70px minmax(0,1fr);align-items:center}
.ar{display:flex;flex-direction:column;justify-content:center;align-items:center;gap:2px;padding:0 6px}
.ar .lb{font-size:11px;line-height:1.2;color:#A35A00;text-align:center;font-weight:600;min-height:2px}
.ar .ln{position:relative;width:100%%;height:2px;background:#7a7568}
.ar .ln:after{content:"";position:absolute;right:-1px;top:-4px;border-left:8px solid #7a7568;border-top:5px solid transparent;border-bottom:5px solid transparent}
.res{display:grid;grid-template-columns:%dpx minmax(0,1fr);column-gap:10px;align-items:center;background:#fff;border:1px solid #00000026;border-radius:10px;padding:6px;text-decoration:none;color:#1a1a1a}
a.res:hover{border-color:#E8851C}
.res.none{grid-template-columns:minmax(0,1fr);border-style:dashed;padding:8px 10px}
.thw{width:%dpx;height:%dpx;overflow:hidden;border-radius:6px;display:block;background:#efefef}
.th{width:700px;height:400px;border:0;display:block;transform:scale(%s);transform-origin:0 0;pointer-events:none}
.rt{font-size:12px;line-height:1.4;color:#5e5e5e}.rt b{display:block;font-size:12.5px;color:#1a1a1a;font-weight:600;margin-bottom:2px}
:target{scroll-margin-top:10px}''' % (int(700 * SCALE), int(700 * SCALE), SCALE, int(700 * THUMB), int(700 * THUMB), int(400 * THUMB), THUMB)
    js = '''<script>
var S=%s,T=%s;
function grow(){if(window.parent!==window&&window.frameElement)window.frameElement.style.height=(document.documentElement.scrollHeight+8)+'px'}
[].slice.call(document.querySelectorAll('iframe.sc')).forEach(function(f){
  f.addEventListener('load',function(){function fit(){try{var el=f.contentDocument.querySelector('.shown');if(!el)return;var h=el.offsetHeight;f.style.height=h+'px';f.parentNode.style.height=Math.ceil(h*S)+'px';grow()}catch(e){}}fit();setTimeout(fit,700)});
  f.src=f.dataset.src});
[].slice.call(document.querySelectorAll('iframe.th')).forEach(function(f){
  f.addEventListener('load',function(){function fit(){try{var el=f.contentDocument.querySelector('.shown');if(!el)return;var h=el.offsetHeight;f.style.height=h+'px';f.parentNode.style.height=Math.ceil(h*T)+'px'}catch(e){}}fit();setTimeout(fit,700)})});
grow();setTimeout(grow,1500);
document.addEventListener('click',function(ev){var a=ev.target.closest('a[href^="#"]');if(!a)return;ev.preventDefault();var t=document.getElementById(a.getAttribute('href').slice(1));if(!t)return;
  if(window.parent!==window&&window.frameElement){window.parent.scrollTo(0,window.frameElement.getBoundingClientRect().top+window.parent.scrollY+t.getBoundingClientRect().top-12)}else t.scrollIntoView()});
</script>''' % (SCALE, THUMB)
    io.open('sections/paths-%s.html' % name, 'w', encoding='utf-8').write('<!doctype html><meta charset="utf-8"><style>%s</style>%s%s' % (css, out, js))
    print(name, 'sheets', len(sheets), 'entries', sum(len(s[4]) for s in sheets))
for n in (sys.argv[1:] or SETS): build(n)
