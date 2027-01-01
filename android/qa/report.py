"""The ship report: every requirement in docs/REQUIREMENTS.md against the test cases docs/TEST-PLAN.md names for it.

    python android/qa/report.py            every tier that has been run
    python android/qa/report.py --strict   also fail when a requirement is not covered

It reads results that are already there; it runs nothing:
  pc      android/core/build/test-results   (gradlew :core:test)
  app     android/app/build/test-results    (gradlew :app:testDebugUnitTest)
  device  report.txt written by android/qa/scenarios.sh (QA_OUT, default private/qa/out)
  person  walk.txt in the same folder, written by check.sh --walked after somebody has looked

Each result carries the build it was made on (build-id.py). One from another build does not count: it is shown as "old build".
"""
import glob, hashlib, html, importlib.util, os, re, sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
OUT = os.environ.get("QA_OUT", os.path.join(ROOT, "private", "qa", "out"))


_spec = importlib.util.spec_from_file_location("build_id", os.path.join(os.path.dirname(os.path.abspath(__file__)), "build-id.py"))
_module = importlib.util.module_from_spec(_spec); _spec.loader.exec_module(_module)
BUILD = _module.build_id()


def said(path):
    return open(path, encoding="utf-8", errors="replace").read().strip() if os.path.isfile(path) else ""


def both(one, other):
    """Two results of one check: failed when one failed, not run when one was not run."""
    return False if False in (one, other) else None if None in (one, other) else True


def junit(folder):
    """Every test in a folder of JUnit results: name -> passed, or None for one that was skipped. Two of one name must both pass."""
    found = {}
    for path in glob.glob(os.path.join(folder, "**", "*.xml"), recursive=True):
        text = open(path, encoding="utf-8", errors="replace").read()
        for case in re.finditer(r"<testcase\b([^>]*?)(/>|>(.*?)</testcase>)", text, re.S):
            name = re.search(r'name="([^"]*)"', case.group(1))
            if not name:
                continue
            body = case.group(3) or ""
            # One that was skipped has proved nothing.
            one = None if "<skipped" in body else not re.search(r"<(failure|error)\b", body)
            key = html.unescape(name.group(1)).removesuffix("()")
            found[key] = both(one, found.get(key, True))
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
            runs[now] = [start.group(3) == BUILD, True, False, 0]
        elif now and line.strip().startswith(("PASS", "FAIL")):
            runs[now][1] &= line.strip().startswith("PASS")
            runs[now][3] += 1
        elif now and line.strip() == "END":
            runs[now][2] = True
    found = {}
    for (name, title), (current, passed, ended, looked) in runs.items():
        # One that did not reach its end, or looked at nothing, has not been run, unless it had already failed.
        one = None if not current else False if not passed else True if ended and looked else None
        # Run for one emulator, it is a check of that emulator alone: "s_card_wait (armsx2)". Its name by itself, which
        # says nothing of the others, is then never enough.
        of = re.search(r"\(\w+\)$", title)
        key = f"{name} {of.group(0)}" if of else name
        found[key] = both(one, found.get(key, True))
    return found


def rules(folder):
    """Every requirement: (id, title, [(tier, text)]). The two files must name the same ones."""
    wanted = re.findall(r"^#### (PR-[A-Z]+-\d+) (.+)$", open(os.path.join(folder, "REQUIREMENTS.md"), encoding="utf-8").read(), re.M)
    checks = {rule: named for rule, _, named in checked(os.path.join(folder, "TEST-PLAN.md"))}
    if set(checks) - {rule for rule, _ in wanted}:
        sys.exit(f"docs/TEST-PLAN.md names requirements that do not exist: {sorted(set(checks) - {rule for rule, _ in wanted})}")
    return [(rule, title.strip(), checks.get(rule, [])) for rule, title in wanted]


def checked(path):
    """The checks of each requirement, as docs/TEST-PLAN.md lists them."""
    found, now = [], None
    for line in open(path, encoding="utf-8"):
        head = re.match(r"### (PR-[A-Z]+-\d+) (.+)", line)
        # A test case is a row of a suite's table: its ID, its type, the line it covers, its name. One run by hand is a person's.
        check = re.match(r"\| TC-[A-Z-]+-\d+ \| (pc|app|device|person|server|manual) \| [^|]* \| (.+) \|$", line.rstrip())
        if check and check.group(1) == "manual":
            check = re.match(r"(person)(walk)", "personwalk")
        if re.match(r"##? ", line):
            now = None
        if head:
            now = (head.group(1), head.group(2).strip(), [])
            found.append(now)
        elif check and now:
            now[2].append((check.group(1), check.group(2).strip()))
    return found


def built():
    """What is wrong with the app that was built, or nothing: this very build, linted, and searched for private data."""
    note = said(os.path.join(ROOT, "android", "build", "apk-build.txt")).split()
    apk = os.path.join(ROOT, "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk")
    if note[:1] != [BUILD]:
        return "not built and linted as it is now"
    if note[2:] != ["searched"]:
        return "not searched for private data"
    if not os.path.isfile(apk) or hashlib.md5(open(apk, "rb").read()).hexdigest() != note[1]:
        return "built again since it was checked"
    return ""


def main():
    strict = "--strict" in sys.argv
    fresh = said(os.path.join(ROOT, "android", "build", "pc-build.txt")) == BUILD
    walked = said(os.path.join(OUT, "walk.txt")).split()
    tried = said(os.path.join(ROOT, "android", "build", "romm-tried.txt")).split()
    results = {
        "pc": junit(os.path.join(ROOT, "android", "core", "build", "test-results")) if fresh else {},
        "app": junit(os.path.join(ROOT, "android", "app", "build", "test-results")) if fresh else {},
        "device": device(os.path.join(OUT, "report.txt")),
        "person": {"walk": True} if walked[:1] == [BUILD] else {},
        # server/try-romm.py writes the version it tried and the build it tried it with, when they work together.
        "server": {"tried": True} if tried == [said(os.path.join(ROOT, "server", "romm-version.txt")), BUILD] else {},
    }
    lines, failed, uncovered, unknown, not_run = [], 0, 0, 0, 0
    for rule, title, checks in rules(os.path.join(ROOT, "docs")):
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
            if tier == "server":
                if results[tier]:
                    marks.append("server ok")
                else:
                    marks.append("server: not run on this build with the RomM the server setup installs"); not_run += 1
                continue
            # By its whole name: a check that is gone is not covered by another whose name holds its words.
            hits = [results[tier][text]] if text in results[tier] else []
            if None in hits:
                marks.append(f"{tier}: {text} is from an old build, was skipped, or was stopped halfway"); not_run += 1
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
    wrong = built()
    lines.append(f"[{'wait' if wrong else ' ok '}] The app itself" + (f"  <- {wrong}" if wrong else "  (built, linted, searched for private data)"))
    not_run += bool(wrong)
    verdict = "NOT READY: a check failed" if failed or unknown else \
        "NOT READY: checks that exist have not been run" if not_run else \
        ("Every check passes. NOT READY while requirements are not covered" if uncovered else "READY")
    text = "\n".join([f"Build {BUILD}", ""] + lines + ["", f"{len(lines) - 1} requirements, {failed} failing, {uncovered} with a gap, {not_run} checks not run. "
                                  f"Results read: {len(results['pc'])} pc, {len(results['app'])} app, {len(results['device'])} device scenarios.",
                              verdict])
    os.makedirs(os.path.join(ROOT, "android", "build"), exist_ok=True)
    open(os.path.join(ROOT, "android", "build", "ship-report.txt"), "w", encoding="utf-8").write(text + "\n")
    print(text)
    sys.exit(1 if failed or unknown or (strict and verdict != "READY") else 0)


if __name__ == "__main__":
    main()
