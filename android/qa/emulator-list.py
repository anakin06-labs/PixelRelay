"""Keeps PixelRelay's list of emulators in step with the Obtainium Emulation Pack.

    python android/qa/emulator-list.py           say what the pack has that the list does not
    python android/qa/emulator-list.py --write   add them to the list

The pack (https://github.com/RJNY/Obtainium-Emulation-Pack) is the list of emulators people install on
Android handhelds today. PixelRelay recognizes every emulator in it. Recognizing is not supporting: an
emulator shows as working only after a real save has been through it on a real device, and until then
it is listed as "Soon". How an emulator keeps its saves is never taken from the pack.

Only an app's name and the name it is installed under are read. A new app is added as an emulator of its
own unless it is named in FORKS below as another build of one already listed.
"""
import json, os, re, sys, urllib.request

PACK = "https://raw.githubusercontent.com/RJNY/Obtainium-Emulation-Pack/main/src/applications.json"
LIST = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "resources", "emulators.json"))

# Another build of an emulator already in the list: the same app under another name, keeping its saves the same way.
FORKS = {"dev.eden.eden_nightly": "eden", "dev.nxnative.android.peanuts": "peanuts"}
# Taken out on purpose (PR-FIND-4), and not added again: by the name each is installed under.
LEFT_OUT = {"com.flycast.emulator"}
# The systems an emulator plays, by PixelRelay's own names for them, where that is plain.
PLAYS = {"PlayStation 1": ["psx"], "PlayStation 2": ["ps2"], "Nintendo Switch": ["switch"], "GameCube and Wii": ["ngc", "wii"]}
PACKAGE = re.compile(r"[A-Za-z0-9_]+(\.[A-Za-z0-9_]+){1,9}")


def written(listed):
    """The list as its file has it: an emulator on lines of its own, with whatever else stands in its entry (the builds that are watched) kept."""
    lines = ["{", f'  "version": {listed["version"]},', '  "emulators": [']
    for at, e in enumerate(listed["emulators"]):
        head = ("id", "name", "systems", "plays")
        lines.append("    " + json.dumps({k: e[k] for k in head}, ensure_ascii=False)[:-1] + ",")
        rest = ['"packages": ' + json.dumps(e["packages"])]
        if "builds" in e:
            rest.append('"builds": [' + ",\n                ".join(json.dumps(one, ensure_ascii=False) for one in e["builds"]) + "]")
        rest += [json.dumps(k) + ": " + json.dumps(v, ensure_ascii=False) for k, v in e.items() if k not in head + ("packages", "builds")]
        lines.append("     " + ",\n     ".join(rest) + "}" + ("," if at < len(listed["emulators"]) - 1 else ""))
    return "\n".join(lines + ["  ]", "}", ""])


def main():
    with urllib.request.urlopen(urllib.request.Request(PACK, headers={"User-Agent": "emulator-list"}), timeout=30) as reply:
        apps = json.load(reply)["apps"]
    listed = json.load(open(LIST, encoding="utf-8"))
    emulators = listed["emulators"]
    known = {package for e in emulators for package in e["packages"]}
    added = []
    for app in sorted(apps, key=lambda a: a["name"].lower()):
        # Drivers and the like are tracked by the pack under a number, not installed as an app.
        if "Emulator" not in app.get("categories", []) or not PACKAGE.fullmatch(app["id"]) or app["id"] in known or app["id"] in LEFT_OUT:
            continue
        known.add(app["id"])
        if app["id"] in FORKS:
            next(e for e in emulators if e["id"] == FORKS[app["id"]])["packages"].append(app["id"])
            added.append(f"{app['name']} ({app['id']}) as another build of {FORKS[app['id']]}")
            continue
        settings = app.get("additionalSettings") or {}
        if isinstance(settings, str):
            settings = json.loads(settings or "{}")
        about = re.sub(r"\s*\(.*", "", str(settings.get("about", ""))).strip()
        systems = re.sub(r"\s+(emulator|interpreter|player|frontend)\b.*", "", about, flags=re.I).strip() or app["name"]
        ident = re.sub(r"[^a-z0-9]+", "-", app["name"].lower()).strip("-")[:24]
        emulators.append({"id": ident, "name": app["name"], "systems": systems, "plays": PLAYS.get(systems, []), "packages": [app["id"]]})
        added.append(f"{app['name']} ({app['id']}): {systems}")
    print("\n".join(added) if added else "The list already has every emulator in the pack.")
    if added and "--write" in sys.argv:
        listed["version"] += 1
        open(LIST, "w", encoding="utf-8", newline="\n").write(written(listed))
        print(f"\nWritten: {len(added)} added, list version {listed['version']}.")


if __name__ == "__main__":
    main()
