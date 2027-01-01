# Checks the flow sheets. Run from docs/ux:  python paths_check.py
# 1. Every ring text is the exact text of some element in its section file, every drawing is there, also those the UXR guide shows, and every "next" key exists.
# 2. No two differently named buttons of one sheet lead to the same sheet, unless the pair is a real choice and named in CHOICES.
# 3. No path says "the same as": it says what the player sees and where it leads.
# 4. A sheet that waits says what comes when the thing it waits for has happened: a decision with an answer that leads to another sheet.
#    A sheet waits when a word of WAITS is drawn on it, or when one of its answers is "not yet".
# 5. Where a file has HANDS, every sheet has its line there: which device is in the player's hand, and what they know by now.
# With "flow" behind it, it also prints what it found on every sheet that waits:  python paths_check.py flow
import io, glob, re, sys
from html.parser import HTMLParser

# A real choice between two things of the same kind: (sheet, the names on its buttons) and what is chosen.
CHOICES = {
    ('hw40', ('This PC', 'NAS or network')): 'two places to look for a folder',
    ('hw93', ('This PC', 'NAS or network')): 'two places to look for a folder',
    ('hw41', ('This PC', 'NAS or network')): 'two places to look for a folder',
    ('hw66', ('Select', 'Browse')): 'the folder that was found, or another one',
    ('hw67', ('Select', 'Browse')): 'a new folder, or one that is there',
    ('g2', ('Save · Today, 11:10 AM', 'Save · Today, 11:02 AM')): 'two saves',
    ('g3', ('Save · Today, 11:10 AM', 'Save · 25 Dec')): 'two saves',
    ('st8', ('Cancel', 'Keep fewer')): 'the answer to a warning: no change, or fewer saves kept',
}
WAITS = r'searching|waiting|reading|comparing|copying|downloading|updating|syncing|installing|starting|enabling|setting up|checking|looking for|helper in use|account required'
# Words of WAITS that are drawn and mean no waiting: (sheet, the word) and why.
NO_WAIT = {
    ('sUd', 'reading'): 'the strip names what Unlock is used for',
    ('hw28', 'starting'): 'a line of the log',
    ('st12', 'syncing'): 'the name of one of Disko\'s looks',
}
VOID = ('br', 'img', 'input', 'meta', 'link', 'hr', 'path', 'rect', 'circle', 'line', 'use', 'polygon')
def squeeze(t): return re.sub(r'\s+', ' ', t).strip()
class P(HTMLParser):
    """The texts of all elements, and the drawings with their numbers, counted as flow.js counts them."""
    def __init__(s): super().__init__(); s.stack = []; s.texts = set(); s.skip = 0; s.top = []
    def handle_starttag(s, t, a):
        if t in ('style', 'script'): s.skip += 1
        if t not in VOID: s.stack.append((t, dict(a).get('class') or '', []))
    def handle_startendtag(s, t, a): pass
    def handle_endtag(s, t):
        if t in ('style', 'script'): s.skip -= 1
        if s.stack and t not in VOID:
            tag, cls, parts = s.stack.pop(); txt = squeeze(''.join(parts))
            if txt: s.texts.add(txt.lower())
            if s.stack: s.stack[-1][2].append(' ' + txt + ' ')
            else: s.top.append((tag, cls.split(), txt))
    def handle_data(s, d):
        if not s.skip and s.stack: s.stack[-1][2].append(d)
    def drawings(s):
        base = sec = ''; capn = 0; found = []
        for tag, cls, txt in s.top:
            if 'h3' in cls: m = re.match(r'(\d+)\.', txt); sec = base = m.group(1) if m else 'U'
            elif tag == 'p' and 'cap' in cls:
                m = re.match(r'(\d+\.\d+)', txt)
                if m: base = m.group(1)
                elif not sec: capn += 1; base = str(capn)
            elif tag == 'div':
                if not base: capn += 1; base = str(capn)
                found.append((base, txt))
        many = [b for b, _ in found]; seen = {}; out = {}
        for b, txt in found:
            seen[b] = seen.get(b, 0) + 1
            out[b + 'abcdefghijklmnop'[seen[b] - 1] if many.count(b) > 1 else b] = txt
        return out
cache = {}
def section(sec):
    if sec not in cache:
        p = P(); p.feed(io.open('sections/%s.html' % sec, encoding='utf-8').read()); cache[sec] = (p.texts, p.drawings())
    return cache[sec]
bad = 0; count = dict(sheets=0, paths=0, waits=0, choices=0); used = set()
def fault(kind, f, key, what):
    global bad
    bad += 1; print(kind, f.replace('\\', '/'), key, what)
for f in sorted(glob.glob('paths/*.py')):
    ns = {}; exec(io.open(f, encoding='utf-8').read(), ns); title, sheets = ns['SET']; keys = {s[0] for s in sheets}
    hands = ns.get('HANDS')
    if hands is not None:
        for key in [k for k in keys if not all(hands.get(k, ('', '')))]: fault('NOBODY IN HAND', f, key, 'which device, and what is known by now')
        for key in [k for k in hands if k not in keys]: fault('NO SUCH KEY', f, key, 'in HANDS')
    for sheet in sheets:
        key, t, sec, d, paths = sheet[:5]
        texts, drawings = section(sec); drawn = drawings.get(d)
        if drawn is None: fault('NO SUCH DRAWING', f, key, d); drawn = ''
        flat = []; leads = {}; asks = [p for p in paths if p[0] == '?']
        for p in paths:
            if p[0] == '?':
                if len(p[1]) > 44 or not p[1].endswith('?'): fault('QUESTION TOO LONG OR NO ?', f, key, repr(p[1]))
                flat += [(None, 0, a, th, to) for a, th, to in p[2]]
            else:
                flat.append(p)
                if p[0] and p[4]: leads.setdefault(p[4], []).append(p[0])
        for text, occ, how, then, to in flat:
            w = squeeze(text or '').lower()
            if text is not None and w not in texts and not any(re.fullmatch(r'\S{1,3} ' + re.escape(w), x) for x in texts): fault('NO SUCH TEXT', f, key, repr(text))
            if to is not None and to not in keys: fault('NO SUCH KEY', f, key, to)
            for said in (how, then):
                if re.search(r'\bthe same( as\b|[.,])', said, re.I): fault('SAYS "THE SAME AS"', f, key, repr(said))
        for to, names in leads.items():
            if len({n.lower() for n in names}) < 2: continue
            if any(k == key and set(names) <= set(n) for k, n in CHOICES): count['choices'] += 1; used |= {c for c in CHOICES if c[0] == key and set(names) <= set(c[1])}
            else: fault('TWO BUTTONS, ONE PLACE', f, key, '%s both lead to %s' % (' and '.join(dict.fromkeys(names)), to))
        words = [w for w in dict.fromkeys(re.findall(r'\b(%s)\b' % WAITS, drawn.lower())) if (key, w) not in NO_WAIT]
        used |= {n for n in NO_WAIT if n[0] == key and n[1] in drawn.lower()}
        if any(a[0].startswith('not yet') for p in asks for a in p[2]): words.append('not yet')
        if words:
            count['waits'] += 1; ways = [(p[1], a[0], a[2]) for p in asks for a in p[2] if a[2] and not a[0].startswith('not yet')]
            if not ways: fault('WAITS WITH NO WAY ON', f, key, '%s (%s)' % (t, ', '.join(words)))
            elif 'flow' in sys.argv: print('  waits', key, '|', ', '.join(words), '|', '; '.join('%s %s: %s' % w for w in ways))
        count['sheets'] += 1; count['paths'] += len(paths)
for f in sorted(glob.glob('uxr/*.py')):
    ns = {}; exec(io.open(f, encoding='utf-8').read(), ns)
    for chapter in ns['CHAPTERS']:
        for part in chapter[3]:
            for fig in (part[2] if len(part) > 2 else []):
                if not fig[0].endswith('.png') and fig[1] not in section(fig[0])[1]: fault('NO SUCH DRAWING', f, chapter[0], '%s %s' % (fig[0], fig[1]))
for c in [c for c in list(CHOICES) + list(NO_WAIT) if c not in used]: fault('EXCEPTION NOT NEEDED', '', c[0], repr(c[1]))
print('sheets %(sheets)d, paths %(paths)d, sheets that wait %(waits)d, real choices %(choices)d' % count)
print('faults', bad)
sys.exit(1 if bad else 0)
