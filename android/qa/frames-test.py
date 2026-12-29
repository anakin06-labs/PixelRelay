"""Tests of the measure of the movements (PR-PROJECT-3): a move counts only when it ended on the page and the thing it had to.

    python android/qa/frames-test.py

Made-up runs in a folder of its own. check.sh runs it before it prints the report.
"""
import importlib.util, json, os, re, sys, tempfile

_here = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location("frames", os.path.join(_here, "frames.py"))
frames = importlib.util.module_from_spec(_spec); _spec.loader.exec_module(frames)

HOME, ACTIVITY = "Home\t\tHome\tRetroArch @300,200", "Activity\t\tActivity\tGame @300,200"
SETTINGS = "Settings\t\tSettings\tServer @300,120"
EMULATOR = "\tRetroArch\tOn device\tGame @200,200"

# Before, after, what was expected, and whether that is where it ended.
CHECKS = {
    "the tab it had to": (HOME, ACTIVITY, "tab=Activity", True),
    "another tab": (HOME, SETTINGS, "tab=Activity", False),
    "it did not leave": (HOME, HOME, "tab=Activity", False),
    "the highlight stepped": (HOME, HOME.replace("RetroArch @300", "Dolphin @500"), "tab=Home;lit=moved", True),
    "the highlight stood still": (HOME, HOME, "tab=Home;lit=moved", False),
    "the highlight went into the bar": (HOME, HOME.replace("RetroArch @300,200", "Settings @400,20"), "tab=Home;lit=moved", False),
    "the highlight stepped, and the page is another one": (HOME, SETTINGS, "tab=Home;lit=moved", False),
    "nothing is highlighted": (HOME, "Home\t\tHome\t", "tab=Home;lit=some", False),
    "the emulator's page opened": (HOME, EMULATOR, "page=other;tab=", True),
    "the inner tab it had to": (EMULATOR.replace("On device", "Played"), EMULATOR, "chosen=On device", True),
    "another inner tab": (EMULATOR, EMULATOR.replace("On device", "Played"), "chosen=On server", False),
    "the page could not be read": (HOME, "", "tab=Activity", False),
}


def run(move, ended="yes", place=ACTIVITY, wait=9.0):
    return {"move": move, "ended": ended, "place": place, "hz": 60.0, "waits": [wait] * 20, "frames": 20, "late": 0 if wait < 16 else 20,
            "longest": wait, "over34": 0, "over": 1 if wait > 51 else 0, "length": 300, "answer": None, "pace": 16.7}


def told(runs, walk=("one", "two"), heading=("Build: quick.",)):
    with tempfile.TemporaryDirectory() as folder:
        path = os.path.join(folder, "x.runs")
        with open(path, "w", encoding="utf-8") as out:
            out.write("".join(json.dumps(r) + "\n" for r in runs))
        said, good = frames.table(path, list(heading), walk)
        return {line.split("|")[1].strip(): line for line in said.splitlines() if line.startswith("| ")}, good


def main():
    wrong, count = [], 0

    def so(name, held):
        nonlocal count
        count += 1
        if not held:
            wrong.append(name)

    for name, (before, after, expected, good) in CHECKS.items():
        so(name, (frames.check(before, after, expected) == "yes") == good)
    lines, good = told([run("one"), run("two")])
    so("all moves ended where they had to", good and all("PASS" in lines[m] for m in ("one", "two")))
    so("the page and the thing it ended on are named", "Activity > Game" in lines["one"])
    lines, good = told([run("one")] * 9 + [run("one", "no: tab is Settings", SETTINGS), run("two")])
    so("one run of ten ended on another page", not good and "FAIL: ended elsewhere, on Settings > Server" in lines["one"] and "PASS" in lines["two"])
    lines, good = told([run("one", "no: tab is Settings", SETTINGS), run("two")])
    so("no run ended where it had to", not good and "NOT MEASURED" in lines["one"])
    lines, good = told([run("one")])
    so("a move of the walk was never tried", not good and "never tried" in lines["two"] and "NOT MEASURED" in lines["two"])
    so("no move was made at all", not told([])[1])
    lines, good = told([run("one", wait=80.0), run("two")])
    so("a move past the bar", not good and "FAIL" in lines["one"])
    slow = "Build: the debug build"
    so("the debug build is not held to the bar", told([run("one", wait=80.0), run("two")], heading=[slow])[1])
    so("and is held to where it ends", not told([run("one", "no: elsewhere", SETTINGS), run("one"), run("two")], heading=[slow])[1])
    with open(os.path.join(_here, "frames.sh"), encoding="utf-8") as file:
        script = file.read()
    walk = script[script.index("\ns_perf() {"):script.index("\ns_perf_path() {")]
    so("the walk's moves are the ones the table asks for", set(re.findall(r'q_move "([^"]+)"', walk)) == set(frames.WALK))
    so("no move of the walk is without its end", len(re.findall(r'q_move "[^"]+" "[a-z]+=[^"]*" [A-Z]', walk)) == len(re.findall(r"q_move ", walk)))
    for line in wrong:
        print("FAIL  " + line)
    print(f"The measure of the movements: {count - len(wrong)} cases passed, {len(wrong)} failed")
    sys.exit(1 if wrong else 0)


if __name__ == "__main__":
    main()
