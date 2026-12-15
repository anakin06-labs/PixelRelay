"""The ship report: every rule in docs/RULES.md against the checks it names.

    python android/qa/report.py            every tier that has been run
    python android/qa/report.py --strict   also fail when a rule is not covered

It reads results that are already there; it runs nothing:
  pc      android/core/build/test-results   (gradlew :core:test)
  app     android/app/build/test-results    (gradlew :app:testDebugUnitTest)
  device  report.txt written by android/qa/scenarios.sh (QA_OUT, default private/qa/out)
"""
import glob, html, os, re, sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
OUT = os.environ.get("QA_OUT", os.path.join(ROOT, "private", "qa", "out"))


def junit(folder):
    """Every test in a folder of JUnit results: name -> passed."""
    found = {}
    for path in glob.glob(os.path.join(folder, "**", "*.xml"), recursive=True):
        text = open(path, encoding="utf-8", errors="replace").read()
        for case in re.finditer(r"<testcase\b([^>]*?)(/>|>(.*?)</testcase>)", text, re.S):
            name = re.search(r'name="([^"]*)"', case.group(1))
            if not name:
                continue
            body = case.group(3) or ""
            found[html.unescape(name.group(1))] = not re.search(r"<(failure|error)\b", body)
    return found


def device(path):
    """Every scenario in a device report: its name -> passed. A scenario is '== [name] title' and its PASS/FAIL lines."""
    found, now = {}, None
    if not os.path.isfile(path):
        return found
    for line in open(path, encoding="utf-8", errors="replace"):
        start = re.match(r"== \[(\w+)\]", line)
        if start:
            now = start.group(1)
            found[now] = True
        elif now and line.strip().startswith("FAIL"):
            found[now] = False
    return found


def rules(path):
    """Every rule: (id, title, [(tier, text)])."""
    found, now = [], None
    for line in open(path, encoding="utf-8"):
        head = re.match(r"### (R\d+) (.+)", line)
        check = re.match(r"- (pc|app|device): (.+)", line)
        if head:
            now = (head.group(1), head.group(2).strip(), [])
            found.append(now)
        elif check and now:
            now[2].append((check.group(1), check.group(2).strip()))
    return found


def main():
    strict = "--strict" in sys.argv
    results = {
        "pc": junit(os.path.join(ROOT, "android", "core", "build", "test-results")),
        "app": junit(os.path.join(ROOT, "android", "app", "build", "test-results")),
        "device": device(os.path.join(OUT, "report.txt")),
    }
    lines, failed, uncovered, unknown, not_run = [], 0, 0, 0, 0
    for rule, title, checks in rules(os.path.join(ROOT, "docs", "RULES.md")):
        marks, bad, gap = [], False, False
        for tier, text in checks:
            if text == "none":
                marks.append(f"{tier}: not covered"); gap = True
                continue
            hits = [ok for name, ok in results[tier].items() if text in name] if tier != "device" else \
                ([results[tier][text]] if text in results[tier] else [])
            if not hits:
                if not results[tier]:
                    marks.append(f"{tier}: not run"); not_run += 1
                else:
                    marks.append(f"{tier}: NO SUCH CHECK \"{text[:50]}\""); unknown += 1; bad = True
            elif all(hits):
                marks.append(f"{tier} ok")
            else:
                marks.append(f"{tier} FAILED \"{text[:50]}\""); bad = True
        if not checks:
            marks.append("not covered"); gap = True
        failed += bad; uncovered += gap
        sign = "FAIL" if bad else ("part" if gap else " ok ")
        summary = ", ".join(sorted(set(m for m in marks if m.endswith(" ok")))) or ""
        rest = "; ".join(m for m in marks if not m.endswith(" ok"))
        lines.append(f"[{sign}] {rule} {title}" + (f"  ({summary})" if summary else "") + (f"  <- {rest}" if rest else ""))
    total = sum(len(r) for r in results.values())
    verdict = "NOT READY: a check failed" if failed or unknown else \
        "NOT READY: checks that exist have not been run" if not_run else \
        ("Every check passes. NOT READY while rules are not covered" if uncovered else "READY")
    text = "\n".join(lines + ["", f"{len(lines)} rules, {failed} failing, {uncovered} with a gap, {not_run} checks not run. "
                                  f"Results read: {len(results['pc'])} pc, {len(results['app'])} app, {len(results['device'])} device scenarios.",
                              verdict])
    os.makedirs(os.path.join(ROOT, "android", "build"), exist_ok=True)
    open(os.path.join(ROOT, "android", "build", "ship-report.txt"), "w", encoding="utf-8").write(text + "\n")
    print(text)
    sys.exit(1 if failed or unknown or (strict and uncovered) else 0)


if __name__ == "__main__":
    main()
