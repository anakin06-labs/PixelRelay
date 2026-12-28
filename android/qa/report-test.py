"""Tests of the ship report (PR-PROJECT-3): READY for a full set of results of this build, and for nothing less.

    python android/qa/report-test.py

Each case is a made-up project with made-up results in a folder of its own. check.sh runs it before it prints the report.
"""
import contextlib, hashlib, importlib.util, io, os, sys, tempfile

_spec = importlib.util.spec_from_file_location("report", os.path.join(os.path.dirname(os.path.abspath(__file__)), "report.py"))
report = importlib.util.module_from_spec(_spec); _spec.loader.exec_module(report)
NOW, OLD = "aaaaaaaaaaaa", "bbbbbbbbbbbb"

REQUIREMENTS = "#### PR-SAVE-1 A save arrives\n\n#### PR-CARD-1 A card waits\n"
PLAN = """### PR-SAVE-1 A save arrives
| TC-SAVE-001 | pc | PR-SAVE-1 | a save arrives |
| TC-SAVE-002 | app | PR-SAVE-1 | the page says so |
| TC-SAVE-003 | device | PR-SAVE-1 | s_up |
| TC-SAVE-004 | manual | PR-SAVE-1 | A person sees it |
### PR-CARD-1 A card waits
| TC-CARD-001 | device | PR-CARD-1.1 | s_card (one) |
| TC-CARD-002 | device | PR-CARD-1.1 | s_card (two) |
| TC-CARD-003 | server | PR-CARD-1 | it works with a real server |
"""


def test(name, inside=""):
    return f'<testcase name="{name}()">{inside}</testcase>'


def run(name, title, build=NOW, lines="  PASS  it is so\n  END\n"):
    return f"== [{name}] {title} (2026-01-01 10:00) {{{build}}}\n{lines}"


def full():
    """Everything there is to pass, passed on this build."""
    return {
        "docs/REQUIREMENTS.md": REQUIREMENTS, "docs/TEST-PLAN.md": PLAN, "server/romm-version.txt": "1.2.3",
        "android/core/build/test-results/test/a.xml": test("a save arrives"),
        "android/app/build/test-results/test/a.xml": test("the page says so"),
        "android/app/build/outputs/apk/debug/app-debug.apk": "the app",
        "android/build/pc-build.txt": NOW,
        "android/build/apk-build.txt": f"{NOW} {hashlib.md5(b'the app').hexdigest()} searched",
        "android/build/romm-tried.txt": f"1.2.3 {NOW}",
        "out/walk.txt": f"{NOW} 2026-01-01 10:00 home",
        "out/report.txt": run("s_up", "A save goes up") + run("s_card", "A card waits (one)") + run("s_card", "A card waits (two)"),
    }


def verdict(files):
    """What the report ends with, and what it hands back when READY is asked for."""
    with tempfile.TemporaryDirectory() as folder:
        for path, text in files.items():
            os.makedirs(os.path.dirname(os.path.join(folder, path)), exist_ok=True)
            with open(os.path.join(folder, path), "w", encoding="utf-8", newline="") as out:
                out.write(text)
        report.ROOT, report.OUT, report.BUILD = folder, os.path.join(folder, "out"), NOW
        said, code, argv = io.StringIO(), 0, sys.argv
        sys.argv = ["report.py", "--strict"]
        try:
            with contextlib.redirect_stdout(said):
                report.main()
        except SystemExit as end:
            code = end.code
        finally:
            sys.argv = argv
        return said.getvalue().strip().splitlines()[-1], code


def changed(path, text):
    return {**full(), path: text}


def without(path):
    return {name: text for name, text in full().items() if name != path}


PC, APP, DEVICE = "android/core/build/test-results/test/a.xml", "android/app/build/test-results/test/a.xml", "out/report.txt"
UP, ONE, TWO = run("s_up", "A save goes up"), run("s_card", "A card waits (one)"), run("s_card", "A card waits (two)")
CASES = {
    "a PC test failed": changed(PC, test("a save arrives", "<failure/>")),
    "an app test failed": changed(APP, test("the page says so", "<failure/>")),
    "a handheld check failed": changed(DEVICE, run("s_up", "A save goes up", lines="  PASS  one\n  FAIL  two\n  END\n") + ONE + TWO),
    "a test failed, and another of the same name passed": changed(PC, test("a save arrives", "<failure/>") + test("a save arrives")),
    "a test was skipped": changed(PC, test("a save arrives", "<skipped/>")),
    "a test is gone, and another whose name holds its words passed": changed(PC, test("a save arrives late")),
    "no PC test was run": without(PC),
    "a handheld check was not run": changed(DEVICE, ONE + TWO),
    "no handheld check was run": without(DEVICE),
    "a handheld check stopped halfway": changed(DEVICE, run("s_up", "A save goes up", lines="  PASS  one\n") + ONE + TWO),
    "a handheld check looked at nothing": changed(DEVICE, run("s_up", "A save goes up", lines="  END\n") + ONE + TWO),
    "one emulator of two is missing": changed(DEVICE, UP + ONE),
    "one emulator of two is missing, and the plan does not name them": {**changed(DEVICE, UP + ONE), "docs/TEST-PLAN.md": PLAN.replace("| s_card (one) |", "| s_card |").replace("| TC-CARD-002 | device | PR-CARD-1.1 | s_card (two) |\n", "")},
    "the tests are of another build": changed("android/build/pc-build.txt", OLD),
    "a handheld check is of another build": changed(DEVICE, run("s_up", "A save goes up", OLD) + ONE + TWO),
    "nobody looked at this build": changed("out/walk.txt", f"{OLD} 2026-01-01 10:00 home"),
    "the server was tried with another build": changed("android/build/romm-tried.txt", f"1.2.3 {OLD}"),
    "another app was built since": changed("android/app/build/outputs/apk/debug/app-debug.apk", "another app"),
    "the app was not searched for private data": changed("android/build/apk-build.txt", f"{NOW} {hashlib.md5(b'the app').hexdigest()}"),
    "a requirement has no test case": changed("docs/REQUIREMENTS.md", REQUIREMENTS + "#### PR-SAFE-1 Nothing is lost\n"),
}


def main():
    wrong = []
    said, code = verdict(full())
    if (said, code) != ("READY", 0):
        wrong.append(f"all passed: {said} ({code})")
    for name, files in CASES.items():
        said, code = verdict(files)
        if said == "READY" or "NOT READY" not in said or code == 0:
            wrong.append(f"{name}: {said} ({code})")
    for line in wrong:
        print("FAIL  " + line)
    print(f"The ship report: {len(CASES) + 1 - len(wrong)} cases passed, {len(wrong)} failed")
    sys.exit(1 if wrong else 0)


if __name__ == "__main__":
    main()
