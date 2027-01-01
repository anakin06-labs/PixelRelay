"""Prints the coverage table from the reports qa/coverage.sh makes: module, class group, lines %, branches %."""
import os, sys
import xml.etree.ElementTree as ET

# The groups of the app, by what a file is. A file not named here is "screens": what draws.
APP = {
    "engine": "Engine Library OpenDisko Emulators History Sources GameMove GameLibrary GamePage Notes RetroArchRecord Warning Asleep Nudge Highlight Pad",
    "background and server": "SyncService ServerLink Discovery StayRunning Diag Grants",
    "unlock and pairing": "Protected Unlock PairingService",
}
CORE = {
    "server client": "RommClient RommSaves Links AskedOnce RomCache",
    "sync": "Sync CardSync StateSync Mirror BackupLedger LastSave Persist Suspicion",
    "games and matching": "Library Matcher Signature DiscImage GamesHere GameInPlay PlaysFrom Beside",
    "saves and places": "Homes SaveFinder SaveScanner SaveRows SavePlaces PspSaves Ps2Card ActivityLine Plainly",
}


def group_of(module, name):
    stem = name.rsplit(".", 1)[0]
    for group, names in (APP if module == "app" else CORE).items():
        if stem in names.split(): return group
    return "screens" if module == "app" else "other"


def counts(node):
    got = {c.get("type"): (int(c.get("covered")), int(c.get("missed"))) for c in node.findall("counter")}
    return got.get("LINE", (0, 0)), got.get("BRANCH", (0, 0))


def pct(pair):
    done, missed = pair
    return "    -" if done + missed == 0 else "%4d%%" % round(100.0 * done / (done + missed))


def add(a, b): return (a[0] + b[0], a[1] + b[1])


def main():
    android, args = sys.argv[1], sys.argv[2:]
    if "--lines" in args:
        wanted = args[args.index("--lines") + 1]
    else: wanted = None
    if "--class" in args:
        # One class with everything written inside it, where a file holds more than one: "--class ServerLink".
        name = args[args.index("--class") + 1]
        for module in ("core", "app"):
            path = os.path.join(android, module, "build", "coverage", "coverage.xml")
            if not os.path.exists(path): continue
            total = ((0, 0), (0, 0))
            for one in ET.parse(path).getroot().iter("class"):
                short = one.get("name").rsplit("/", 1)[-1]
                if short == name or short.startswith(name + "$"):
                    lines, branches = counts(one)
                    total = (add(total[0], lines), add(total[1], branches))
            if sum(total[0]): print("%-6s %-34s %9s %7s %9s" % (module, name, "%d/%d" % (total[0][0], sum(total[0])), pct(total[0]), pct(total[1])))
        return
    rows, missing = [], []
    for module in ("core", "app"):
        path = os.path.join(android, module, "build", "coverage", "coverage.xml")
        if not os.path.exists(path): missing.append(module); continue
        groups, files, total = {}, [], ((0, 0), (0, 0))
        for source in ET.parse(path).getroot().iter("sourcefile"):
            name = source.get("name")
            if wanted:
                if name == wanted:
                    lines = [int(l.get("nr")) for l in source.findall("line") if int(l.get("ci")) == 0]
                    partly = [int(l.get("nr")) for l in source.findall("line") if int(l.get("mb")) > 0 and int(l.get("ci")) > 0]
                    print("%s %s\n  lines no test runs: %s\n  lines with a branch no test takes: %s" % (module, name, lines, partly))
                continue
            lines, branches = counts(source)
            # A file of a library that only lent a function to this code has no lines of its own here.
            if sum(lines) == 0: continue
            group = group_of(module, name)
            was = groups.get(group, ((0, 0), (0, 0)))
            groups[group] = (add(was[0], lines), add(was[1], branches))
            files.append((group, name, lines, branches))
            total = (add(total[0], lines), add(total[1], branches))
        if wanted: continue
        for group in sorted(groups, key=lambda g: -sum(groups[g][0])):
            rows.append((module, group, groups[group]))
            if "--files" in args:
                for _, name, lines, branches in sorted((f for f in files if f[0] == group), key=lambda f: -sum(f[2])):
                    rows.append((module, "  " + name, (lines, branches)))
        rows.append((module, "ALL", total))
    if wanted: return
    print("%-6s %-34s %9s %7s %9s" % ("module", "class group", "lines", "lines %", "branches %"))
    for module, group, (lines, branches) in rows:
        print("%-6s %-34s %9s %7s %9s" % (module, group, "%d/%d" % (lines[0], sum(lines)), pct(lines), pct(branches)))
    for module in missing: print("%-6s no report: its tests were not run with coverage" % module)


main()
