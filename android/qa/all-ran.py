"""Whether every test that is written has run: the checks on GitHub run them in several jobs, and none may be in no job.

    python android/qa/all-ran.py

Counts the tests in the source of both modules, class by class, and the results that are there. A test that was skipped counts as run here:
the ship report says that it proved nothing. One without a result, or a result without a test, ends it with an error.
"""
import collections, glob, html, os, re, sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
wrong = 0
for module in ("core", "app"):
    written, ran = collections.Counter(), collections.Counter()
    for path in glob.glob(os.path.join(ROOT, "android", module, "src", "test", "**", "*.kt"), recursive=True):
        text = open(path, encoding="utf-8").read()
        for test in re.finditer(r"^[ \t]*@Test\b", text, re.M):
            written[re.search(r"\bfun (?:`([^`]+)`|(\w+))", text[test.end():]).group(1, 2)] += 1
    written = collections.Counter({name or word: n for (name, word), n in written.items()})
    for path in glob.glob(os.path.join(ROOT, "android", module, "build", "test-results", "**", "*.xml"), recursive=True):
        for name in re.findall(r'<testcase\b[^>]*?\bname="([^"]*)"', open(path, encoding="utf-8", errors="replace").read()):
            ran[html.unescape(name).removesuffix("()")] += 1
    print(f"{module}: {sum(written.values())} tests written, {sum(ran.values())} ran")
    for name in sorted((written - ran) + (ran - written)):
        print(f"  {'did not run' if written[name] > ran[name] else 'ran more often than it is written'}: {name}"); wrong += 1
    wrong += not written
sys.exit(1 if wrong else 0)
