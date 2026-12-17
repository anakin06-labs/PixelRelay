"""The ship report: every rule in docs/RULES.md against the checks it names.

    python android/qa/report.py            every tier that has been run
    python android/qa/report.py --strict   also fail when a rule is not covered

It reads results that are already there; it runs nothing:
  pc      android/core/build/test-results   (gradlew :core:test)
  app     android/app/build/test-results    (gradlew :app:testDebugUnitTest)
  device  report.txt written by android/qa/scenarios.sh (QA_OUT, default private/qa/out)
  person  walk.txt in the same folder, written by check.sh --walked after somebody has looked

Each result carries the build it was made on (build-id.py). One from another build does not count: it is shown as "old build".
"""
import glob, html, importlib.util, os, re, sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
OUT = os.environ.get("QA_OUT", os.path.join(ROOT, "private", "qa", "out"))


_spec = importlib.util.spec_from_file_location("build_id", os.path.join(os.path.dirname(os.path.abspath(__file__)), "build-id.py"))
_module = importlib.util.module_from_spec(_spec); _spec.loader.exec_module(_module)
BUILD = _module.build_id()


def said(path):
    return open(path, encoding="utf-8", errors="replace").read().strip() if os.path.isfile(path) else ""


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
    """Every scenario in a device report: its name -> passed on this build, failed, or None for another build.

    A scenario is '== [name] title (when) {build}' and its PASS/FAIL lines. Run again, its last run counts; run for several
    emulators, each is a title of its own and all must pass.
    """
    runs, now = {}, None
    if not os.path.isfile(path):
        return {}
    for line in open(path, encoding="utf-8", errors="replace"):
        start = re.match(r"== \[(\w+)\] (.*?) \([\d-]+ [\d:]+\)(?: \{(\w+)\})?", line)
        if start:
            now = (start.group(1), start.group(2))
            runs[now] = [start.group(3) == BUILD, True, False]
        elif now and line.strip().startswith(("PASS", "FAIL")):
            runs[now][1] &= line.strip().startswith("PASS")
        elif now and line.strip() == "END":
            runs[now][2] = True
    found = {}
    for (name, _), (current, passed, ended) in runs.items():
        # One that did not reach its end has not been run, unless it had already failed.
        one = None if not current else False if not passed else True if ended else None
        found[name] = one if name not in found else False if False in (one, found[name]) else None if None in (one, found[name]) else True
    return found


def rules(path):
    """Every rule: (id, title, [(tier, text)])."""
    found, now = [], None
    for line in open(path, encoding="utf-8"):
        head = re.match(r"### (R\d+) (.+)", line)
        check = re.match(r"- (pc|app|device|person): (.+)", line)
        if head:
            now = (head.group(1), head.group(2).strip(), [])
            found.append(now)
        elif check and now:
            now[2].append((check.group(1), check.group(2).strip()))
    return found


def main():
    strict = "--strict" in sys.argv
    fresh = said(os.path.join(ROOT, "android", "build", "pc-build.txt")) == BUILD
    walked = said(os.path.join(OUT, "walk.txt")).split()
    results = {
        "pc": junit(os.path.join(ROOT, "android", "core", "build", "test-results")) if fresh else {},
        "app": junit(os.path.join(ROOT, "android", "app", "build", "test-results")) if fresh else {},
        "device": device(os.path.join(OUT, "report.txt")),
        "person": {"walk": True} if walked[:1] == [BUILD] else {},
    }
    lines, failed, uncovered, unknown, not_run = [], 0, 0, 0, 0
    for rule, title, checks in rules(os.path.join(ROOT, "docs", "RULES.md")):
        marks, bad, gap = [], False, False
        for tier, text in checks:
            if text == "none":
                marks.append(f"{tier}: not covered"); gap = True
                continue
            if tier == "person":
                if results[tier]:
                    marks.append("person ok")
                else:
                    marks.append("person: not looked at on this build"); not_run += 1
                continue
            hits = [ok for name, ok in results[tier].items() if text in name] if tier != "device" else \
                ([results[tier][text]] if text in results[tier] else [])
            if None in hits:
                marks.append(f"{tier}: {text} is from an old build, or was stopped halfway"); not_run += 1
            elif not hits and tier == "device":
                marks.append(f"{tier}: {text} not run"); not_run += 1
            elif not hits:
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
        wanting = any("not run" in m or "old build" in m or "not looked at" in m for m in marks)
        sign = "FAIL" if bad else ("part" if gap else ("wait" if wanting else " ok "))
        summary = ", ".join(sorted(set(m for m in marks if m.endswith(" ok")))) or ""
        rest = "; ".join(m for m in marks if not m.endswith(" ok"))
        lines.append(f"[{sign}] {rule} {title}" + (f"  ({summary})" if summary else "") + (f"  <- {rest}" if rest else ""))
    total = sum(len(r) for r in results.values())
    verdict = "NOT READY: a check failed" if failed or unknown else \
        "NOT READY: checks that exist have not been run" if not_run else \
        ("Every check passes. NOT READY while rules are not covered" if uncovered else "READY")
    text = "\n".join([f"Build {BUILD}", ""] + lines + ["", f"{len(lines)} rules, {failed} failing, {uncovered} with a gap, {not_run} checks not run. "
                                  f"Results read: {len(results['pc'])} pc, {len(results['app'])} app, {len(results['device'])} device scenarios.",
                              verdict])
    os.makedirs(os.path.join(ROOT, "android", "build"), exist_ok=True)
    open(os.path.join(ROOT, "android", "build", "ship-report.txt"), "w", encoding="utf-8").write(text + "\n")
    print(text)
    sys.exit(1 if failed or unknown or (strict and verdict != "READY") else 0)


if __name__ == "__main__":
    main()
