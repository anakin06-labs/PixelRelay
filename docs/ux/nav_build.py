# Rebuilds the guide's left column and the order of its pages. Run from docs/ux:  python nav_build.py
import io, re, json, os
p = 'index.html'; x = io.open(p, encoding='utf-8').read()
m = re.search(r'var ORDER=(\[.*?\]),NAMES=(\{.*?\});', x, flags=re.S); order = json.loads(m.group(1)); nm = json.loads(m.group(2))
# flow pages: one per paths-*.html that exists
FLOWS = [('flow-setup', 'Setup', 'paths-setup'), ('flow-app', "The app's pages", 'paths-app'), ('flow-disko', 'Disko', 'paths-disko')]
x = re.sub(r'<article id="p-flow-[a-z]+" hidden>.*?</article>\n', '', x, flags=re.S)
x = re.sub(r'<article id="p-(?:flows|when)" hidden>.*?</article>\n', '', x, flags=re.S)
flow_ids = []
for fid, name, f in FLOWS:
    if os.path.exists('sections/%s.html' % f):
        art = '<article id="p-%s" hidden><div class="crumb"></div><h1>Flow: %s</h1>\n<iframe data-src="sections/%s.html" data-fit></iframe></article>\n' % (fid, name, f)
        k = x.index('<div id="pn">'); x = x[:k] + art + x[k:]; flow_ids.append(fid); nm[fid] = name
# the screens are no longer pages of their own: each is on top of its UXR page
x = re.sub(r'<article id="p-(?:setup(?:-\d)?|rules|home|home-card|bottom-card|controller|reach|emulator|game|emu-settings|browser|activity|settings|disko|disko-rest)" hidden>.*?</article>\n?', '', x, flags=re.S)
# the requirements: one page per part of docs/REQUIREMENTS.md
x = re.sub(r'<article id="p-req(?:-\d+)?" hidden>.*?</article>\n?', '', x, flags=re.S)
req_ids = []; rk = 0
for l in io.open('../REQUIREMENTS.md', encoding='utf-8').read().split('\n'):
    mm = re.match(r'^(##|###) (.*)$', l)
    if not mm or re.match(r'^## \d+\. Requirements', l): continue
    name = re.sub(r'^\d+\. ', '', mm.group(2)); rid = 'req-%d' % rk
    art = '<article id="p-%s" hidden><div class="crumb"></div><h1>%s</h1><div id="reqbody-%d" class="md">Loading</div></article>\n' % (rid, name, rk)
    kk = x.index('<div id="pn">'); x = x[:kk] + art + x[kk:]; req_ids.append(rid); nm[rid] = name; rk += 1
# the Master Test Plan: one page per part of docs/TEST-PLAN.md
x = re.sub(r'<article id="p-tp-\d+" hidden>.*?</article>\n?', '', x, flags=re.S)
tp_ids = []; tk = 0
if os.path.exists('../TEST-PLAN.md'):
    for l in io.open('../TEST-PLAN.md', encoding='utf-8').read().split('\n'):
        mm = re.match(r'^## (.*)$', l)
        if not mm: continue
        tid = 'tp-%d' % tk
        art = '<article id="p-%s" hidden><div class="crumb"></div><h1>%s</h1><div id="tpbody-%d" class="md">Loading</div></article>\n' % (tid, mm.group(1), tk)
        kk = x.index('<div id="pn">'); x = x[:kk] + art + x[kk:]; tp_ids.append(tid); nm[tid] = mm.group(1); tk += 1
uxr = [o for o in order if o.startswith('uxr')]
uxr = uxr[:2] + ['look'] + uxr[2:] if len(uxr) > 2 else uxr + ['look']
GROUPS = [('Requirements', req_ids),
          ('UX flow', flow_ids),
          ('UXR guide', uxr),
          ('Master Test Plan', tp_ids),
          ]
nm['look'] = 'The look'
have = set(re.findall(r'<article id="p-([a-z0-9-]+)"', x))
nav = ''; new_order = []; nums = {}; gi = 0
for g, ids in GROUPS:
    ids = [i for i in ids if i in have]
    if not ids: continue
    gi += 1
    nav += '<p class="cap"><span class="nn">%d</span>%s</p><ul>' % (gi, g)
    for k, i in enumerate(ids, 1):
        num = '%d.%d' % (gi, k); nums[i] = num
        nav += '<li><a href="#%s" data-id="%s" data-num="%s"><span class="nn">%s</span><span>%s</span></a><ul class="sub" data-for="%s"></ul></li>' % (i, i, num, num, nm[i].replace('&', '&amp;'), i)
        new_order.append(i)
        x = re.sub(r'(<article id="p-%s" hidden><div class="crumb">).*?(</div>)' % re.escape(i), lambda mm: mm.group(1) + '%d %s &raquo; %s %s' % (gi, g, num, nm[i]) + mm.group(2), x, count=1, flags=re.S)
    nav += '</ul>'
a = x.index('<div id="toc">') + len('<div id="toc">'); b = x.index('</div></div>\n<div id="main">')
x = x[:a] + nav + x[b:]
m = re.search(r'var ORDER=(\[.*?\]),NAMES=(\{.*?\});', x, flags=re.S)
x = x[:m.start()] + 'var ORDER=%s,NAMES=%s;' % (json.dumps(new_order), json.dumps({k: v for k, v in nm.items() if k in new_order})) + x[m.end():]
x = re.sub(r'var NUMS=\{.*?\};', '', x); x = x.replace('var ORDER=', 'var NUMS=%s;var ORDER=' % json.dumps(nums), 1)
io.open(p, 'w', encoding='utf-8').write(x)
print('pages', len(new_order), [g for g, _ in GROUPS])
