# Checks the flow sheets: every ring text must be the exact text of some element in its section file,
# and every "next" key must exist. Run from docs/ux:  python paths_check.py
import io, glob, os, re, sys
from html.parser import HTMLParser
class P(HTMLParser):
    def __init__(s): super().__init__(); s.stack = []; s.texts = set(); s.skip = 0
    def handle_starttag(s, t, a):
        if t in ('style', 'script'): s.skip += 1
        if t not in ('br', 'img', 'input', 'meta', 'link', 'hr'): s.stack.append([])
    def handle_endtag(s, t):
        if t in ('style', 'script'): s.skip -= 1
        if s.stack:
            txt = re.sub(r'\s+', ' ', ''.join(s.stack.pop())).strip().lower()
            if txt: s.texts.add(txt)
            if s.stack: s.stack[-1].append(' ' + txt + ' ')
    def handle_data(s, d):
        if not s.skip and s.stack: s.stack[-1].append(d)
cache = {}
def texts(sec):
    if sec not in cache:
        p = P(); p.feed(io.open('sections/%s.html' % sec, encoding='utf-8').read()); cache[sec] = p.texts
    return cache[sec]
bad = 0
for f in sorted(glob.glob('paths/*.py')):
    ns = {}; exec(io.open(f, encoding='utf-8').read(), ns); title, sheets = ns['SET']; keys = {s[0] for s in sheets}
    for key, t, sec, d, paths in sheets:
        flat = []
        for p in paths:
            if p[0] == '?':
                if len(p[1]) > 44 or not p[1].endswith('?'): print('QUESTION TOO LONG OR NO ?', f, key, repr(p[1])); bad += 1
                flat += [(None, 0, p[1], th, to) for a, th, to in p[2]]
            else: flat.append(p)
        for text, occ, how, then, to in flat:
            w = re.sub(r'\s+', ' ', text or '').strip().lower()
            if text is not None and w not in texts(sec) and not any(re.fullmatch(r'\S{1,3} ' + re.escape(w), x) for x in texts(sec)):
                print('NO SUCH TEXT', f, key, repr(text)); bad += 1
            if to is not None and to not in keys: print('NO SUCH KEY', f, key, to); bad += 1
    print(f, 'sheets', len(sheets), 'paths', sum(len(s[4]) for s in sheets))
print('faults', bad)
