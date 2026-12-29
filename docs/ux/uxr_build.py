# Builds the UXR guide's pages into index.html, between the UXR markers.
# Run from docs/ux:  python uxr_build.py
# Chapters live in uxr/*.py, in file-name order. Each file sets CHAPTERS = [(id, name, [(drawing name, guide page id)], [(heading, [(ID, statement, requirement, state)])])].
# The fourth part of a statement is kept empty: the documents say what the app does, never how far the work is.
import io, re, json, html

import glob, os
CH = []
for f in sorted(glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'uxr', '*.py'))):
    ns = {}
    exec(io.open(f, encoding='utf-8').read(), ns)
    CH += ns['CHAPTERS']
have = {c[1] for c in CH}
# "When a card is made" belongs to what holds on every page
cards = [c for c in CH if c[0] == 'uxr-cards']
if cards:
    CH = [c for c in CH if c[0] != 'uxr-cards']
    CH = [(c[0], c[1], c[2], c[3] + cards[0][3]) if c[0] == 'uxr-all' else c for c in CH]
# the drawings each page shows on top (a section file, or one part of setup's)
SC = {'uxr-all': ['controller', 'bottom-card', 'reach'], 'uxr-home': ['home', 'home-card'], 'uxr-emulator': ['emulator'], 'uxr-game': ['game'],
      'uxr-emu-settings': ['settings-emulator'], 'uxr-browser': ['browser'], 'uxr-activity': ['activity'], 'uxr-settings': ['settings'],
      'uxr-disko-game': ['disko'], 'uxr-disko-emulator': ['disko-rest'], 'uxr-notifications': [],
      'uxr-setup': ['setup#p=0'], 'uxr-setup-welcome': ['setup#p=1'], 'uxr-setup-access': ['setup#p=2'], 'uxr-setup-server': ['setup#p=3'],
      'uxr-setup-library': ['setup#p=4'], 'uxr-setup-appearance': ['setup#p=5'], 'uxr-setup-saves': ['setup#p=6'], 'uxr-unlock': ['setup#p=7']}
TODO = ["An emulator's page", "A game's page", "An emulator's settings", "The folder browser", "Activity", "Settings",
        "Disko in a game", "Disko in an emulator", "Notifications outside the app", "Setup: Welcome", "Setup: Access",
        "Setup: Server", "Setup: Set up game library", "Setup: Appearance", "Setup: Your saves", "The Unlock page"]

e = html.escape
def clean(t):
    # the drawings carry no numbers of their own any more: a figure stands beside the statements it belongs to
    t = re.sub(r'\s*\((?:as in )?drawings? [^)]*\)', '', t)
    t = re.sub(r',? as in drawings? \d+\.\d+[a-h]?(?: (?:to|and) \d+\.\d+[a-h]?)?', '', t)
    t = re.sub(r'\b[Dd]rawings? \d+\.\d+[a-h]?(?:(?:, | to | and | or )\d+\.\d+[a-h]?)*', 'the figure', t)
    t = re.sub(r'(^|[.:] )the figure', lambda m: m.group(1) + 'The figure', t)
    return t
def figure(fig):
    if fig[0].endswith('.png'):   # a picture of the app's own look, at its own size
        return '<figure class="fgp"><img src="%s" alt="%s"><figcaption>%s</figcaption></figure>' % (e(fig[0]), e(fig[2]), e(fig[2]))
    sec, d = fig[0], fig[1]; cap = fig[2] if len(fig) > 2 else ''
    q = json.dumps({'d': d, 'm': []}, separators=(',', ':'))
    return '<figure class="fg"><span class="fgw"><iframe class="fgi" scrolling="no" loading="lazy" tabindex="-1" data-src="sections/%s.html#d=%s"></iframe></span><figcaption>%s</figcaption></figure>' % (sec, e(q), e(cap))
def chapter(cid, name, draws, parts):
    n = sum(len(p[1]) for p in parts); tbd = sum(1 for p in parts for x in p[1] if x[3]); nf = sum(len(p[2]) if len(p) > 2 else 0 for p in parts)
    out = '<article id="p-%s" hidden><div class="crumb"></div><h1>%s</h1>' % (cid, e(name))
    out += '<p class="meta">%d statements%s</p>' % (n, (', %d figures. Press a figure to see it large.' % nf) if nf else '.')
    if not nf:
        for src in SC.get(cid, []):   # until the figures are placed, the drawings stay on top
            f, _, h = src.partition('#')
            out += '<iframe data-src="sections/%s.html%s" data-fit></iframe>\n' % (f, '#' + h if h else '')
    for p in parts:
        head, rows = p[0], p[1]; figs = p[2] if len(p) > 2 else []
        out += '<h2 class="uh">%s</h2>' % e(clean(head))
        if figs: out += '<div class="fgs">%s</div>' % ''.join(figure(f) for f in figs)
        out += '<table class="ux"><tr><th>ID</th><th>What the app does</th><th>Requirement</th></tr>'
        for i, st, r, state in rows:
            out += '<tr><td class="id" id="%s">%s</td><td>%s</td><td class="rq">%s</td></tr>' % (i, i, e(clean(st)), e(r))
        out += '</table>'
    return out + '</article>\n'

about = '''<article id="p-uxr" hidden><div class="crumb"></div><h1>How to read this</h1>
<p class="meta">The written spec of everything the player sees and does. The drawings show a flow; this says the rest.</p>
<h2 class="uh">How to read it</h2>
<table class="ux"><tr><th>Part</th><th>What it is</th></tr>
<tr><td>A page</td><td>One screen of the app, or what holds on every screen: its drawings, then its statements</td></tr>
<tr><td>A statement</td><td>One thing the app does, in one or two sentences, with an ID of its own that is never used twice</td></tr>
<tr><td>Requirement</td><td>The requirement the statement serves, by its ID in the requirements document. Empty where no requirement says it yet</td></tr>
<tr><td>Figures</td><td>Under a heading: the screens that heading is about, as they are drawn. Press one to see it large</td></tr></table>
<h2 class="uh">Pages</h2>
<table class="ux"><tr><th>Page</th><th>Statements</th></tr>%s%s</table></article>
'''
rows = ''.join('<tr><td><a href="#%s">%s</a></td><td>%d</td></tr>' % (c, e(n), sum(len(q[1]) for q in p)) for c, n, d, p in CH)
rows2 = ''
pages = about % (rows, rows2) + ''.join(chapter(*c) for c in CH)
ids = ['uxr'] + [c[0] for c in CH]; names = dict([('uxr', 'How to read this')] + [(c[0], c[1]) for c in CH])
nav = '<p class="cap">UXR guide</p><ul>' + ''.join('<li><a href="#%s" data-id="%s">%s</a><ul class="sub" data-for="%s"></ul></li>' % (i, i, e(names[i]), i) for i in ids) + '</ul>'
css = '''<style id="uxr-css">.uh{font-size:15px;font-weight:600;margin:22px 0 6px}table.ux{width:100%}.fgs{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;margin:6px 0 10px}.fg{margin:0;background:#f3f1ea;border-radius:10px;padding:8px;cursor:zoom-in}.fgp{margin:0;grid-column:1 / -1;background:#f3f1ea;border-radius:10px;padding:8px}.fgp img{display:block;width:100%;max-width:760px;margin:0 auto;border-radius:6px}.fgp figcaption{font-size:12px;line-height:1.35;color:#5e5e5e;margin-top:6px}.fg.big{grid-column:1 / -1;cursor:zoom-out}.fgw{display:block;overflow:hidden;border-radius:6px;background:#efefef;height:120px}.fgi{width:700px;height:400px;border:0;display:block;transform-origin:0 0;pointer-events:none}.fg figcaption{font-size:12px;line-height:1.35;color:#5e5e5e;margin-top:6px}table.ux td.id{white-space:nowrap;font-family:ui-monospace,Consolas,monospace;font-size:12px;color:#5e5e5e;padding-right:16px}table.ux td.rq{white-space:nowrap;font-family:ui-monospace,Consolas,monospace;font-size:12px;color:#185FA5}.tbd{display:inline-block;font-size:10.5px;font-weight:600;letter-spacing:.04em;color:#A35A00;background:#fdf1dc;border-radius:4px;padding:1px 6px;margin-right:4px}article a{color:#185FA5}</style>'''

p = 'index.html'; x = io.open(p, encoding='utf-8').read()
x = re.sub(r'<!--UXR-NAV-->.*?<!--/UXR-NAV-->', '', x, flags=re.S); x = re.sub(r'<!--UXR-PAGES-->.*?<!--/UXR-PAGES-->', '', x, flags=re.S); x = re.sub(r'<style id="uxr-css">.*?</style>', '', x, flags=re.S)
k = x.index('<div id="pn">'); x = x[:k] + '<!--UXR-PAGES-->' + css + pages + '<!--/UXR-PAGES-->' + x[k:]
m = re.search(r'var ORDER=(\[.*?\]),NAMES=(\{.*?\});', x, flags=re.S); order = json.loads(m.group(1)); nm = json.loads(m.group(2))
order = [o for o in order if not o.startswith('uxr')] + ids; nm = {k: v for k, v in nm.items() if not k.startswith('uxr')}; nm.update(names)
x = x[:m.start()] + 'var ORDER=%s,NAMES=%s;' % (json.dumps(order), json.dumps(nm)) + x[m.end():]
io.open(p, 'w', encoding='utf-8').write(x)
exec(io.open('nav_build.py', encoding='utf-8').read())
print('chapters', len(CH), 'statements', sum(len(q[1]) for c in CH for q in c[3]), 'figures', sum(len(q[2]) for c in CH for q in c[3] if len(q) > 2))
