"""Opens the built app and looks for anything private in it (PROJECT-1). Usage: apk-private.py APK [APK...]

What the app carries as files is named here one by one, so that a file nobody meant to publish is found. Everything
in it is searched for this computer's own user name, the paths of its user folders, and the values listed in
private/qa/never-publish.txt (one a line: serial numbers, email addresses), where there is one.
"""
import getpass, io, pathlib, re, sys, zipfile

CARRIED = {"PixelRelay-Server-Setup.cmd", "licenses/PressStart2P-OFL.txt", "licenses/Silkscreen-OFL.txt", "licenses/VT323-OFL.txt"}
ALSO = re.compile(r"dexopt/baseline\.profm?$|composepreference|kotlin")
root = pathlib.Path(__file__).resolve().parents[2]


def values():
    kept = root / "private" / "qa" / "never-publish.txt"
    listed = [line.strip() for line in kept.read_text(encoding="utf-8").splitlines()] if kept.is_file() else []
    return [value for value in listed if len(value) > 3 and not value.startswith("#")]


def wrong(apk):
    found = []
    user = re.escape(getpass.getuser()).encode()
    patterns = [("a user folder", re.compile(rb"[A-Za-z]:[\\\\/]+Users[\\\\/]+\w+|/Users/\w+/|/home/\w+/", re.I)), ("the user name", re.compile(rb"(?<![A-Za-z0-9])" + user + rb"(?![A-Za-z0-9])", re.I))]
    patterns += [("a private value", re.compile(re.escape(value).encode(), re.I)) for value in values()]
    with zipfile.ZipFile(apk) as inside:
        for name in inside.namelist():
            if name.startswith("assets/") and name[7:] not in CARRIED and not ALSO.search(name):
                found.append(f"{name}: not one of the files the app is meant to carry")
            data = inside.read(name)
            # The value itself is not repeated: this is printed, and may be shared.
            found += [f"{name}: {what}" for what, pattern in patterns if pattern.search(data)]
    return found


bad = {apk: wrong(apk) for apk in sys.argv[1:]}
for apk, found in bad.items():
    print(f"{pathlib.Path(apk).name}: " + ("nothing private" if not found else "PRIVATE DATA"))
    for line in found:
        print("  " + line)
sys.exit(any(bad.values()) or not bad)
