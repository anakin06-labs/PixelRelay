# Rebuilds the last two parts of docs/TEST-PLAN.md from the guide's own data, so the plan stays in step with it:
# "The screens" (one suite per page of the UXR guide) and "The flows" (one test case per sheet of the UX flow).
# Run from docs/ux:  python testplan_build.py
import io, re, glob
P = '../TEST-PLAN.md'
T = io.open(P, encoding='utf-8').read().replace('\r', '')
k = T.find('\n## The screens')
head = (T[:k] if k >= 0 else T).rstrip() + '\n\n'
HEAD = ['| TCID | Type | Covers | Test case |', '| --- | --- | --- | --- |']
def cell(t): return re.sub(r'\s+', ' ', t.replace('|', '/')).strip()
def ranges(ids):
    res = []; run = [ids[0]]
    def n(x): return int(x.rsplit('-', 1)[1])
    for x in ids[1:]:
        if x.rsplit('-', 1)[0] == run[-1].rsplit('-', 1)[0] and n(x) == n(run[-1]) + 1: run.append(x)
        else: res.append(run); run = [x]
    res.append(run)
    return ', '.join(r[0] if len(r) == 1 else '%s to %s' % (r[0], r[-1]) for r in res)
out = ['## The screens', '',
       'One suite per page of the UXR guide. A test case covers one part of the page: the statements under one heading, with their figures.', '']
ns_tc = 0
for f in sorted(glob.glob('uxr/*.py')):
    ns = {}; exec(io.open(f, encoding='utf-8').read(), ns)
    for cid, name, draws, ps in ns['CHAPTERS']:
        ps = [p for p in ps if p[1]]
        if not ps: continue
        page = ps[0][1][0][0].split('-')[1]
        out += ['### ' + name, '', '#### TS-UX-%s.1 Walk of the page' % page, '',
                '**Objective.** Prove that this page looks and behaves as the UXR guide says.', '',
                '**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.', '',
                '**Steps.**', '', '1. Bring the page into the state the test case names.', '2. Compare the screen with the figures of that part of the UXR guide.',
                '3. Check each statement the test case covers, with touch and with the controller.', '',
                '**Expected result.** Every statement holds, and the screen matches its figures.', ''] + HEAD
        for n, p in enumerate(ps, 1):
            ns_tc += 1
            out.append('| TC-UX-%s-%02d | manual | %s | %s |' % (page, n, ranges([s[0] for s in p[1]]), cell(p[0])))
        out.append('')
out += ['## The flows', '',
        'One test case per sheet of the UX flow. Its steps are the presses and events of the sheet, and each has the outcome the sheet names.', '']
nf = 0; no = 0
for f in sorted(glob.glob('paths/*.py')):
    ns = {}; exec(io.open(f, encoding='utf-8').read(), ns)
    code = ns['NAME'].upper(); title, sheets = ns['SET']
    titles = {sh[0]: sh[1] for sh in sheets}
    out += ['### ' + title, '', '#### TS-FLOW-%s.1 Every press and what it leads to' % code, '',
            '**Objective.** Prove that every press and every event on these screens leads where the UX flow says.', '',
            '**Precondition.** The build is installed on a handheld held sideways. Each test case starts on the screen its sheet shows.', ''] + HEAD
    rows = []
    for n, sh in enumerate(sheets, 1):
        nf += 1; tc = 'TC-FLOW-%s-%03d' % (code, n); rows.append((tc, sh))
        out.append('| %s | manual | %s %s | %s |' % (tc, sh[2], sh[3], cell(sh[1])))
    out.append('')
    def to(key): return (' The screen is then "%s".' % titles[key]) if key and key in titles else ''
    for tc, sh in rows:
        out += ['**%s.** %s.' % (tc, cell(sh[1]).rstrip('.')), '', '**Precondition.** The screen of drawing %s %s is shown.' % (sh[2], sh[3]), '', '**Steps and expected results.**', '']
        n = 0
        for en in sh[4]:
            if en[0] == '?':
                for ans, then, key in en[2]:
                    n += 1; no += 1
                    out.append('%d. When "%s" is answered "%s": %s.%s' % (n, cell(en[1]).rstrip('?') + '?', cell(ans), cell(then).rstrip('.'), to(key)))
            else:
                n += 1; no += 1
                what = cell(en[2]) if en[2] else ('Press "%s"' % cell(en[0] or ''))
                out.append('%d. %s: %s.%s' % (n, what.rstrip('.'), cell(en[3]).rstrip('.'), to(en[4])))
        out.append('')
io.open(P, 'w', encoding='utf-8', newline='\n').write(head + '\n'.join(out).rstrip() + '\n')
print('screens: %d test cases; flows: %d test cases, %d steps with their outcomes' % (ns_tc, nf, no))
