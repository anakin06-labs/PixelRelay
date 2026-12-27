"""The QA page: every module of the app, its test plans, their test cases, and how each stands on the app as it is now.

    python android/qa/page.py            writes the page once, from the results there are
    python android/qa/page.py --watch    writes it again every few seconds, until the file named below is gone

It runs nothing and nobody can write a result into it: it only reads what the tests themselves left behind.
  module      plans.json
  test plan   a requirement in docs/REQUIREMENTS.md, with its test cases in docs/TEST-PLAN.md
  test case   a check that rule names
Three private files are read when they are there (QA_NOTES, default private): backlog.md, qa/faults.json, qa/weak.json.
The page is qa/status.html beside them. While tests run, android/build/qa-running.txt holds "<build> <what>".
"""
import datetime, glob, html, importlib.util, json, os, re, sys, time

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location("report", os.path.join(HERE, "report.py"))
report = importlib.util.module_from_spec(_spec); _spec.loader.exec_module(report)

ROOT, OUT, BUILD = report.ROOT, report.OUT, report.BUILD
NOTES = os.environ.get("QA_NOTES", os.path.join(ROOT, "private"))
PAGE = os.path.join(NOTES, "qa", "status.html")
RUNS = os.path.join(NOTES, "qa", "test-runs.jsonl")
RUNNING = os.path.join(ROOT, "android", "build", "qa-running.txt")
KIND = {"pc": "Computer", "app": "Computer", "device": "Handheld", "person": "Person", "server": "Computer"}
FOLDER = {"pc": os.path.join(ROOT, "android", "core", "build", "test-results"),
          "app": os.path.join(ROOT, "android", "app", "build", "test-results")}


def load(path, otherwise):
    return json.load(open(path, encoding="utf-8")) if os.path.isfile(path) else otherwise


def handheld():
    """Every scenario in the device report, its last run: name -> [(title, when, build, passed, failed, ended, lines)]."""
    runs, now = {}, None
    path = os.path.join(OUT, "report.txt")
    if os.path.isfile(path):
        for line in open(path, encoding="utf-8", errors="replace"):
            start = re.match(r"== \[(\w+)\] (.*?) \(([\d-]+ [\d:]+)\)(?: \{(\w+)\})?", line)
            text = line.strip()
            if start:
                now = runs[(start.group(1), start.group(2))] = {"title": start.group(2), "when": start.group(3), "build": start.group(4),
                                                                "pass": 0, "fail": 0, "end": False, "lines": []}
            elif now and text.startswith(("PASS", "FAIL")):
                now["pass" if text.startswith("PASS") else "fail"] += 1
                now["lines"].append((text.startswith("PASS"), text[4:].strip()))
            elif now and text == "END":
                now["end"] = True
    found = {}
    for (name, _), run in runs.items():
        found.setdefault(name, []).append(run)
    return found


def newest(folder):
    times = [os.path.getmtime(p) for p in glob.glob(os.path.join(folder, "**", "*.xml"), recursive=True)]
    return max(times) if times else 0


def backlog():
    """Every item of the private backlog: (id, open, text)."""
    path, found = os.path.join(NOTES, "backlog.md"), []
    if os.path.isfile(path):
        for line in open(path, encoding="utf-8"):
            row = re.match(r"\| \[(.)\] \| (F\d+) \| ([^|]*)", line)
            if row:
                found.append((row.group(2), row.group(1) == " ", row.group(3).strip()))
    return found


def record(results, fresh):
    """Adds the computer run to the history, once for each run."""
    runs = [json.loads(line) for line in open(RUNS, encoding="utf-8")] if os.path.isfile(RUNS) else []
    at = int(max(newest(f) for f in FOLDER.values()))
    if fresh and at and all(r["at"] != at for r in runs):
        every = {**{("pc", k): v for k, v in results["pc"].items()}, **{("app", k): v for k, v in results["app"].items()}}
        if every:
            runs.append({"at": at, "build": BUILD, "passed": sum(1 for v in every.values() if v), "failed": sorted(k[1] for k, v in every.items() if v is False)})
            with open(RUNS, "a", encoding="utf-8") as out:
                out.write(json.dumps(runs[-1], ensure_ascii=False) + "\n")
    return runs


def gather():
    running = report.said(RUNNING).split(" ", 1)
    running = running[1] if len(running) == 2 and running[0] == BUILD else ""
    fresh = report.said(os.path.join(ROOT, "android", "build", "pc-build.txt")) == BUILD
    results = {t: report.junit(FOLDER[t]) if fresh or running else {} for t in ("pc", "app")}
    runs = record(results, fresh and not running)
    device = handheld()
    walk = report.said(os.path.join(OUT, "walk.txt")).split()
    weak = {(w["rule"], w["tier"], w["check"]): w["why"] for w in load(os.path.join(NOTES, "qa", "weak.json"), [])}
    items = backlog()
    links = load(os.path.join(NOTES, "qa", "faults.json"), {})
    faults = {}
    for name, is_open, text in items:
        for rule in links.get(name, []) if is_open else []:
            faults.setdefault(rule, []).append((name, text))

    def case(rule, tier, text):
        """One test case: its state is pass, fail, wait (not on this build) or none (no such test)."""
        why, when, lines = weak.get((rule, tier, text), ""), "", []
        if text == "none":
            state, text = "none", "No test written"
        elif tier == "person":
            state = "pass" if walk[:1] == [BUILD] else "wait"
            when = " ".join(walk[1:3]) if walk else ""
            text = "A person looks at every screen" if text == "walk" else text
        elif tier == "server":
            tried = open(os.path.join(ROOT, "android", "build", "romm-tried.txt")).read().split() if os.path.isfile(os.path.join(ROOT, "android", "build", "romm-tried.txt")) else []
            state = "pass" if tried[1:] == [BUILD] else "wait"
            when = "RomM " + tried[0] if tried else ""
        elif tier == "device":
            # "s_card_wait (armsx2)" is that scenario, run for that emulator.
            name, _, of = text.partition(" (")
            mine = [r for r in device.get(name, []) if not of or r["title"].split(" (")[1:2] == [of]]
            good = [r["end"] and not r["fail"] for r in mine]
            if any(r["fail"] and r["build"] == BUILD for r in mine):
                state = "fail"
            else:
                state = "pass" if mine and all(good) and all(r["build"] == BUILD for r in mine) else "wait"
            if mine:
                when = max(r["when"] for r in mine) + ("" if state != "wait" else ", earlier build, " + ("passed" if all(good) else "failed"))
                lines = [l for r in mine for l in r["lines"]]
            text = mine[0]["title"].split(" (")[0] + (" (" + of if of else "") if mine else text
        else:
            hits = [ok for name, ok in results[tier].items() if text in name]
            state = ("wait" if None in hits else "pass" if all(hits) else "fail") if hits else "wait" if running or not results[tier] else "none"
        return {"kind": KIND[tier], "text": text, "state": state, "weak": why if state == "pass" or state == "wait" else "", "when": when, "lines": lines}

    rules = {r: (title, checks) for r, title, checks in report.rules(os.path.join(ROOT, "docs"))}
    modules = json.load(open(os.path.join(HERE, "plans.json"), encoding="utf-8"))
    placed = {r for m in modules for r in m["rules"]}
    if set(rules) - placed:
        modules.append({"id": "none", "name": "Not placed in a module", "about": "Add these requirements to android/qa/plans.json", "rules": sorted(set(rules) - placed)})
    for module in modules:
        module["plans"] = []
        for rule in module["rules"]:
            title, checks = rules.get(rule, ("No such requirement", []))
            cases = [case(rule, t, x) for t, x in checks] or [{"kind": "", "text": "No test written", "state": "none", "weak": "", "when": "", "lines": []}]
            states, known = {c["state"] for c in cases}, faults.get(rule, [])
            # The worst thing true of a plan is what it is called. Only one with nothing against it has passed.
            state = "fail" if "fail" in states else "fault" if known else "none" if "none" in states else \
                "weak" if any(c["weak"] for c in cases) else "wait" if "wait" in states else "pass"
            module["plans"].append({"id": rule, "title": title, "state": state, "cases": cases, "faults": known})
    named = [(t, x) for _, checks in rules.values() for t, x in checks]
    loose = [n for t in ("pc", "app") for n in results[t] if not any(k == t and x in n for k, x in named)]
    return modules, results, device, runs, items, links, loose, running


# How a plan or a case is said. The order is the order of the bar and of what matters.
SAID = {"fail": ("Failed", "✕"), "fault": ("Known fault", "!"), "none": ("Test missing", "–"), "weak": ("Weak test", "?"),
        "wait": ("Not run on this build", "○"), "pass": ("Passed", "✓")}
MEANS = {"fail": "A test failed on this build.", "fault": "The tests may pass, but an open backlog item says it is wrong.",
         "none": "Something in the plan has no test.", "weak": "A test passes but does not prove what it says.",
         "wait": "The result is from an earlier build, or there is none.", "pass": "Every test case passed on this build."}
e = html.escape


def tag(state):
    word, sign = SAID[state]
    return f'<span class="tag {state}"><i>{sign}</i>{word}</span>'


def bar(states):
    return '<div class="bar">' + "".join(f'<b class="{s}" style="flex:{states.count(s)}" title="{SAID[s][0]}: {states.count(s)}"></b>'
                                         for s in reversed(list(SAID)) if s in states) + "</div>"


def write():
    modules, results, device, runs, items, links, loose, running = gather()
    plans = [p for m in modules for p in m["plans"]]
    states = [p["state"] for p in plans]
    opened = [i for i in items if i[1]]
    unlinked = [i for i in opened if i[0] not in links]
    count = {s: states.count(s) for s in SAID}
    ready = count["pass"] == len(plans) and not opened and not running
    now = datetime.datetime.now()
    computer = {(t, k): v for t in ("pc", "app") for k, v in results[t].items()}
    scenes = [r for rs in device.values() for r in rs]
    fresh_scenes = [r for r in scenes if r["build"] == BUILD]

    def plan_html(p):
        rows = ""
        for c in p["cases"]:
            detail = "".join(f'<li class="{"ok" if ok else "no"}">{"✓" if ok else "✕"} {e(t)}</li>' for ok, t in c["lines"])
            rows += (f'<tr><td>{tag(c["state"])}</td><td>{e(c["text"][:1].upper() + c["text"][1:])}'
                     + (f'<p class="why"><b>Weak:</b> {e(c["weak"])}</p>' if c["weak"] else "")
                     + (f'<p class="when">{e(c["when"])}</p>' if c["when"] else "")
                     + (f'<details><summary>{len(c["lines"])} steps</summary><ul class="steps">{detail}</ul></details>' if detail else "")
                     + f'</td><td class="kind">{c["kind"]}</td></tr>')
        known = "".join(f'<p class="fault"><b>{n}</b> {e(t)}</p>' for n, t in p["faults"])
        good = sum(c["state"] == "pass" and not c["weak"] for c in p["cases"])
        return (f'<details class="plan" id="{p["id"]}" data-s="{p["state"]}"><summary><span class="id">{p["id"]}</span>'
                f'<span class="name">{e(p["title"])}</span><span class="n">{good} of {len(p["cases"])} cases</span>{tag(p["state"])}</summary>'
                f'<div class="in">{known}<table><tbody>{rows}</tbody></table></div></details>')

    def module_html(m):
        s = [p["state"] for p in m["plans"]]
        return (f'<details class="module" id="{m["id"]}"><summary><span class="name">{e(m["name"])}<small>{e(m["about"])}</small></span>'
                f'{bar(s)}<span class="n"><b>{s.count("pass")}</b> of {len(s)} passed</span></summary>{"".join(plan_html(p) for p in m["plans"])}</details>')

    # The emulators, one by one, from the handheld's own lines.
    names = [("retroarch", "RetroArch"), ("armsx2", "ARMSX2"), ("nethersx2", "NetherSX2"), ("ppsspp", "PPSSPP"), ("dolphin", "Dolphin"), ("azahar", "Azahar"),
             ("melonds", "melonDS"), ("gopher64", "Gopher64"), ("pokedaisy", "PokeDaisy"), ("peanuts", "Peanuts Native")]

    def seen(scenario, key):
        for run in device.get(scenario, []):
            mine = [ok for ok, t in run["lines"] if t.startswith(key + ":")] or ([ok for ok, _ in run["lines"]] if f"({key})" in run["title"] else [])
            if mine:
                state = "fail" if not all(mine) else "pass" if run["build"] == BUILD else "wait"
                return tag(state) + (f'<p class="when">{"Passed" if all(mine) else "Failed"} {run["when"]}, earlier build</p>' if run["build"] != BUILD else f'<p class="when">{run["when"]}</p>')
        return tag("none")
    emulators = "".join(f'<tr><th>{n}</th><td>{seen("s_card_wait" if "sx2" in k else "s_every_emulator", k)}</td>'
                        f'<td>{"Has none" if k == "peanuts" else seen("s_states_held", k)}</td></tr>' for k, n in names)

    todo = "".join(f'<tr><td>{n}</td><td>{e(t)}</td><td>{", ".join(f"""<a href="#{r}">{r}</a>""" for r in links.get(n, [])) or ("Whole app" if n in links else "Not linked to a plan")}</td></tr>'
                   for n, _, t in opened)
    past = "".join(f'<tr><td>{datetime.datetime.fromtimestamp(r["at"]):%d %b %H:%M}</td><td><code>{r["build"]}</code></td><td>{r["passed"]} passed, {len(r["failed"])} failed'
                   + (f'<p class="why">{e("; ".join(r["failed"][:8]))}</p>' if r["failed"] else "") + "</td></tr>" for r in reversed(runs[-20:]))
    key = "".join(f'<button data-f="{s}">{tag(s)}<b>{count[s]}</b><small>{MEANS[s]}</small></button>' for s in SAID)
    verdict = "Tests are running" if running else "Ready to release" if ready else "Not ready to release"
    done = f'{len(computer)} computer tests have reported. {e(running)}' if running else \
        f'{count["pass"]} of {len(plans)} test plans have passed on this build. {len(opened)} backlog items are open.'

    page = TEMPLATE
    for name, value in {
        "VERDICT": verdict, "TONE": "run" if running else "good" if ready else "bad", "DONE": done, "BAR": bar(states), "KEY": key,
        "BUILD": BUILD, "WHEN": f"{now:%d %b %Y, %H:%M}", "STAMP": str(int(time.time())), "RUNNING": "1" if running else "",
        "COMPUTER": f'{sum(1 for v in computer.values() if v)} of {len(computer)} passed' if computer else "Not run on this build",
        "HANDHELD": f'{sum(r["end"] and not r["fail"] for r in fresh_scenes)} of {len(scenes)} scenarios passed' if fresh_scenes else f"Not run on this build ({len(scenes)} scenarios)",
        "PERSON": "Done" if report.said(os.path.join(OUT, "walk.txt")).split()[:1] == [BUILD] else "Not done on this build",
        "MODULES": "".join(module_html(m) for m in modules), "EMULATORS": emulators, "TODO": todo, "PAST": past or '<tr><td colspan="3">No run recorded yet</td></tr>',
        "NOTE": (f'<p class="fault">{len(unlinked)} backlog items are not linked to a test plan: {", ".join(i[0] for i in unlinked)}</p>' if unlinked else "")
                + (f'<p class="note">{len(loose)} tests run that no test plan names.</p>' if loose else ""),
    }.items():
        page = page.replace("{{" + name + "}}", value)
    os.makedirs(os.path.dirname(PAGE), exist_ok=True)
    with open(PAGE + ".new", "w", encoding="utf-8") as out:
        out.write(page)
    os.replace(PAGE + ".new", PAGE)
    return f"{verdict}: " + ", ".join(f"{count[s]} {SAID[s][0].lower()}" for s in SAID) + f"; {len(opened)} backlog items open. {len(loose)} tests in no plan.\n{PAGE}"


TEMPLATE = """<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>PixelRelay QA</title><style>
:root{color-scheme:light dark;--bg:light-dark(#fff,#121314);--ink:light-dark(#17181a,#eeeff0);--dim:light-dark(#5b6066,#a3a8ae);--line:light-dark(#dfe1e4,#2e3134);--soft:light-dark(#f5f6f7,#1b1d1f);
--pass:light-dark(#1a7f45,#4cc27d);--fail:light-dark(#c62828,#ff7b72);--fault:light-dark(#c4500a,#ff9d5c);--none:light-dark(#8a3ea8,#d191ea);--weak:light-dark(#8a6a00,#e2bd3f);--wait:light-dark(#6b7178,#98a0a8)}
*{box-sizing:border-box;min-width:0}body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 system-ui,"Segoe UI",sans-serif}
header{padding:32px max(4vw,16px) 28px;color:#fff;background:#9c2415}header.good{background:#14673a}header.run{background:#1c4f86}
header>*,main{max-width:1160px;margin-inline:auto}h1{font-size:clamp(32px,5vw,48px);line-height:1.08;margin:0 auto 8px}header p{margin-block:0 20px;font-size:18px}
dl{display:grid;grid-template-columns:repeat(auto-fit,minmax(180px,1fr));gap:12px 28px;margin-block:0}dt{font-size:14px;opacity:.85}dd{margin:0;font-weight:600}
main{padding:28px max(4vw,16px) 80px}@media(min-width:1260px){main{padding-inline:0}}h2{font-size:24px;margin:44px 0 6px}h2+p{color:var(--dim);margin:0 0 16px;max-width:70ch}
.bar{display:flex;gap:2px;height:14px;border-radius:4px;overflow:hidden}.bar b{min-width:4px}.bar .pass{background:var(--pass)}.bar .fail{background:var(--fail)}.bar .fault{background:var(--fault)}.bar .none{background:var(--none)}.bar .weak{background:var(--weak)}.bar .wait{background:var(--wait)}
.key{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:10px;margin-top:14px}
.key button{font:inherit;color:inherit;text-align:left;background:var(--soft);border:2px solid transparent;border-radius:10px;padding:12px;cursor:pointer;display:grid;align-content:start;gap:2px}.key button[aria-pressed=true]{border-color:var(--ink)}
.key b{font-size:28px;line-height:1.2}.key small{color:var(--dim);font-size:14px;line-height:1.35}
.tag{display:inline-flex;gap:6px;align-items:center;font-size:14px;font-weight:600;white-space:nowrap}.tag i{font-style:normal;width:18px;height:18px;border-radius:50%;display:grid;place-items:center;font-size:12px;color:var(--bg);flex:none}
.tag.pass{color:var(--pass)}.tag.pass i{background:var(--pass)}.tag.fail{color:var(--fail)}.tag.fail i{background:var(--fail)}.tag.fault{color:var(--fault)}.tag.fault i{background:var(--fault)}.tag.none{color:var(--none)}.tag.none i{background:var(--none)}.tag.weak{color:var(--weak)}.tag.weak i{background:var(--weak)}.tag.wait{color:var(--wait)}.tag.wait i{background:var(--wait)}
summary{cursor:pointer;list-style:none}summary::-webkit-details-marker{display:none}:focus-visible{outline:3px solid #3b82d6;outline-offset:2px}
.module{border-top:1px solid var(--line)}.module:last-of-type{border-bottom:1px solid var(--line)}
.module>summary{display:grid;grid-template-columns:minmax(0,1.5fr) minmax(0,1fr) 130px;gap:20px;align-items:center;padding:14px 8px}.module>summary:hover,.plan>summary:hover{background:var(--soft)}
.module .name{font-weight:650;font-size:18px}.module small{display:block;font-weight:400;font-size:14px;color:var(--dim)}.n{font-size:14px;color:var(--dim);white-space:nowrap}.module>summary .n{text-align:right}.module>summary .n b{color:var(--ink);font-size:18px}
.plan{margin-left:16px;border-top:1px solid var(--line)}.plan>summary{display:grid;grid-template-columns:48px minmax(0,1fr) auto 190px;gap:12px;align-items:center;padding:10px 8px}.plan .name{font-weight:500;font-size:16px}.id{color:var(--dim);font-size:14px}
.in{padding:4px 8px 18px 68px}table{width:100%;border-collapse:collapse}td,th{text-align:left;vertical-align:top;padding:9px 12px 9px 0;border-top:1px solid var(--line);font-size:15px;overflow-wrap:anywhere}thead th{border:0;color:var(--dim);font-weight:600;font-size:14px}.in td:first-child{width:190px}.kind{width:90px;color:var(--dim)}
td p{margin:3px 0 0;font-size:14px;color:var(--dim)}.why b{color:var(--weak)}.fault{margin:6px 0;padding:10px 12px;border-radius:8px;background:color-mix(in srgb,var(--fault) 13%,var(--bg));font-size:15px}.fault b{color:var(--fault)}
.steps{margin:6px 0 0;padding:0;list-style:none;font-size:14px}.no{color:var(--fail)}td summary{color:var(--dim);font-size:14px;text-decoration:underline;padding-block:4px}a{color:inherit}.hide{display:none}.note{color:var(--dim)}code{font-size:14px}
@media(max-width:700px){.module>summary{grid-template-columns:minmax(0,1fr) auto}.module>summary .bar{grid-row:2;grid-column:1/-1}.plan{margin-left:0}.plan>summary{grid-template-columns:40px minmax(0,1fr)}.plan>summary .n{display:none}.plan>summary .tag{grid-column:2}.in{padding-left:8px}.in td:first-child{width:auto}.in tr{display:block;padding:8px 0;border-top:1px solid var(--line)}.in td{display:block;border:0;padding:2px 0}}
</style></head><body>
<header class="{{TONE}}"><h1 id="v">{{VERDICT}}</h1><p id="d">{{DONE}}</p><dl><div><dt>Computer tests</dt><dd>{{COMPUTER}}</dd></div><div><dt>Handheld tests</dt><dd>{{HANDHELD}}</dd></div><div><dt>Look at every screen</dt><dd>{{PERSON}}</dd></div><div><dt>Build</dt><dd>{{BUILD}}</dd></div><div><dt>Page updated</dt><dd>{{WHEN}}</dd></div></dl></header>
<main>{{BAR}}<div class="key">{{KEY}}</div>{{NOTE}}
<h2>Modules</h2><p>Open a module to see its test plans, and a plan to see its test cases. Press a count above to show only those plans.</p>{{MODULES}}
<h2>Emulators on a handheld</h2><p>A real save changed on the handheld, uploaded, and put back.</p><table><thead><tr><th>Emulator</th><th>Saves</th><th>Save states</th></tr></thead><tbody>{{EMULATORS}}</tbody></table>
<h2>Open backlog</h2><p>Fixed first, before any planned work.</p><table><thead><tr><th>Item</th><th>What is wrong</th><th>Test plans</th></tr></thead><tbody>{{TODO}}</tbody></table>
<h2>Test runs</h2><p>Every full run of the computer tests, newest first.</p><table><thead><tr><th>When</th><th>Build</th><th>Result</th></tr></thead><tbody>{{PAST}}</tbody></table></main>
<script>{const $=(q)=>[...document.querySelectorAll(q)],S=sessionStorage;let f=S.f||"";
const show=()=>{$(".key button").forEach(b=>b.setAttribute("aria-pressed",b.dataset.f===f));$(".plan").forEach(p=>p.classList.toggle("hide",!!f&&p.dataset.s!==f));$(".module").forEach(m=>m.classList.toggle("hide",!!f&&!m.querySelector(".plan:not(.hide)")))};
$(".key button").forEach(b=>b.onclick=()=>{f=f===b.dataset.f?"":b.dataset.f;S.f=f;show();if(f)$(".module").forEach(m=>m.open=!m.classList.contains("hide"))});show();
const open=JSON.parse(S.o||"[]");$("details[id]").forEach(d=>{if(open.includes(d.id))d.open=true});const keep=()=>S.o=JSON.stringify($("details[id][open]").map(d=>d.id));
const go=()=>{const t=location.hash&&document.getElementById(location.hash.slice(1));if(t){f="";S.f="";show();t.open=true;t.closest(".module").open=true;t.scrollIntoView()}};addEventListener("hashchange",go);
$("a[href^='#']").forEach(a=>a.onclick=()=>setTimeout(go));if(S.y)scrollTo(0,+S.y);
const running="{{RUNNING}}",age=Date.now()/1000-{{STAMP}};if(running&&age>120){document.getElementById("v").textContent="The test run stopped";document.getElementById("d").textContent="It did not finish. Its results do not count."}
setTimeout(()=>{keep();S.y=scrollY;location.reload()},running?5000:30000)}</script></body></html>"""


if __name__ == "__main__":
    print(write())
    while "--watch" in sys.argv and os.path.isfile(RUNNING):
        time.sleep(4)
        try:
            write()
        except (OSError, ValueError):
            pass  # A result file still being written: the next look has it.
