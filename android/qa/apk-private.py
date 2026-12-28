"""Opens what is about to be published and looks for anything private or unfinished in it (PR-PROJECT-1).
Usage: apk-private.py [--final] FILE [FILE...]     apk-private.py --self-test

FILE is a built app, or a file for the PC (.exe, .cmd). What the app carries as files is named here one by one, so that a
file nobody meant to publish is found. Everything is searched, as plain text and as Windows writes it, for this computer's
user name and name, folders of a computer, email addresses, addresses of a home network, keys, and the values listed in
private/qa/never-publish.txt (one a line: serial numbers, email addresses). Without that list the answer is no, except on
GitHub, which has none of those values.
--final: the app is the one that users get: no debug or test build, and signed with the project's own key.
"""
import base64, getpass, io, os, pathlib, platform, re, subprocess, sys, tempfile, zipfile

CARRIED = {"licenses/PressStart2P-OFL.txt", "licenses/Silkscreen-OFL.txt", "licenses/VT323-OFL.txt"}
ALSO = re.compile(r"dexopt/baseline\.profm?$|composepreference|kotlin")
root = pathlib.Path(__file__).resolve().parents[2]
MAIL = rb"gmail|googlemail|outlook|hotmail|live|yahoo|icloud|proton|protonmail|gmx|aol"


def values():
    """The listed values, also from a second working folder of the same repository. None where there is no list."""
    places = [root]
    try:
        common = subprocess.run(["git", "rev-parse", "--path-format=absolute", "--git-common-dir"], cwd=root, capture_output=True, text=True).stdout.strip()
        if common: places.append(pathlib.Path(common).parent)
    except OSError: pass
    for place in places:
        kept = place / "private" / "qa" / "never-publish.txt"
        if kept.is_file():
            return [v for v in (line.strip() for line in kept.read_text(encoding="utf-8").splitlines()) if len(v) > 3 and not v.startswith("#")]
    return None


def patterns(listed):
    def word(text): return re.compile(rb"(?<![A-Za-z0-9])" + re.escape(text).encode() + rb"(?![A-Za-z0-9])", re.I)
    found = [
        ("a user folder", re.compile(rb"[A-Za-z]:[\\/]+Users[\\/]+\w+|/Users/\w+/|/home/\w+/", re.I)),
        ("a developer's folder", re.compile(rb"(?:[A-Z]|(?<![A-Za-z])[a-z]):[\\/]+(?i:dev|src|work|projects?|repos?)[\\/]")),
        ("an email address", re.compile(rb"[\w.+-]{2,}@(?:" + MAIL + rb")\.[a-z]{2,3}", re.I)),
        ("an address of a home network", re.compile(rb"(?<![\d.])(?:192\.168|10\.\d{1,3})\.\d{1,3}\.\d{1,3}(?![\d.])")),
        ("a key", re.compile(rb"BEGIN [A-Z ]*PRIVATE KEY-+\s*[A-Za-z0-9+/=]{40}|github_pat_\w{20}|gh[pos]_\w{30}")),
        ("the signing settings", re.compile(rb"storePassword|keystore\.properties")),
        ("the user name", word(getpass.getuser())),
    ]
    if len(platform.node()) > 3: found.append(("this computer's name", word(platform.node())))
    return found + [("a private value", re.compile(re.escape(v).encode(), re.I)) for v in listed]


def wrong(path, look, final=False):
    found = []
    raw = pathlib.Path(path).read_bytes()
    def search(name, data):
        # The value itself is not repeated: this is printed, and may be shared.
        plain = data.replace(b"\0", b"")
        found.extend(f"{name}: {what}" for what, pattern in look if pattern.search(data) or len(plain) != len(data) and pattern.search(plain))
    if not zipfile.is_zipfile(path):
        search("the file", raw)
        return found
    with zipfile.ZipFile(path) as inside:
        for name in inside.namelist():
            if name.startswith("assets/") and name[7:] not in CARRIED and not ALSO.search(name):
                found.append(f"{name}: not one of the files the app is meant to carry")
            search(name, inside.read(name))
        if final:
            manifest = inside.read("AndroidManifest.xml").replace(b"\0", b"") if "AndroidManifest.xml" in inside.namelist() else b""
            if not manifest: found.append("no manifest: this is not an app")
            for word in (b"debuggable", b"testOnly"):
                if word in manifest: found.append(f"it is a development build ({word.decode()})")
            if b"pixelrelay.fresh" in manifest: found.append("it is the second copy for trying first launch")
    if final:
        if b"Android Debug" in raw: found.append("it is signed with the debug key")
        elif b"APK Sig Block 42" not in raw: found.append("it is not signed")
    return found


def self_test():
    """Each kind of leak is planted in a made-up app, one at a time, and has to be found; a clean one has to pass."""
    look = patterns(["SERIAL0123456"])
    key = b"-----BEGIN PRIV" + b"ATE KEY-----\n" + base64.b64encode(b"k" * 60)
    # Put together here from pieces, so that this file itself holds nothing that looks private.
    folder = "C:" + "\\Us" + "ers\\somebody\\x"
    leaks = {"user folder": folder.encode(), "developer's folder": b"C:/" + b"dev/app/Main.kt", "email": b"a.person" + b"@" + b"gmail.com", "home address": b"http://192." + b"168.7.9:8080",
             "key": key, "signing": b"storePass" + b"word=x", "user name": b" " + getpass.getuser().encode() + b" ", "serial": b"xxSERIAL0123456xx", "as Windows writes it": folder.encode("utf-16-le")}
    if len(platform.node()) > 3: leaks["computer's name"] = b" " + platform.node().encode() + b" "
    clean = b"-----BEGIN PRIV" + b"ATE KEY----- 127.0.0.1 android" + b"@" + b"androidx.core C:\\RomM\\ 10.0.2"
    failed = []
    with tempfile.TemporaryDirectory() as at:
        def app(data=clean, manifest=b"m", extra=None, tail=b"APK Sig Block 42"):
            path = os.path.join(at, "a.apk")
            with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
                z.writestr("AndroidManifest.xml", manifest); z.writestr("classes.dex", b"\x01" * 50 + data + b"\x01" * 50)
                if extra: z.writestr(extra, b"x")
            # Where a signature stands: before the list of files, which is still found from the end.
            raw = open(path, "rb").read(); open(path, "wb").write(tail + raw)
            return path
        if wrong(app(), look, True): failed.append("a clean app is refused: " + str(wrong(app(), look, True)))
        for name, data in leaks.items():
            if not wrong(app(data), look): failed.append(name + " in the app is not found")
            path = os.path.join(at, "h.exe"); open(path, "wb").write(b"MZ" + data)
            if not wrong(path, look): failed.append(name + " in a file for the PC is not found")
        for name, made in {"a file too many": dict(extra="assets/notes.txt"), "a debug build": dict(manifest="debuggable".encode("utf-16-le")), "a test build": dict(manifest=b"testOnly"),
                           "the debug key": dict(tail=b"APK Sig Block 42 CN=Android Debug"), "no signature": dict(tail=b"")}.items():
            if not wrong(app(**made), look, True): failed.append(name + " is not found")
    print("The search for private data: " + ("finds every planted leak" if not failed else "DOES NOT WORK\n  " + "\n  ".join(failed)))
    return bool(failed)


if __name__ == "__main__":
    if "--self-test" in sys.argv: sys.exit(self_test())
    final = "--final" in sys.argv; files = [a for a in sys.argv[1:] if not a.startswith("--")]
    listed = values()
    if listed is None:
        print("The list of private values (private/qa/never-publish.txt) is not here" + (": only the general search is made." if os.environ.get("GITHUB_ACTIONS") else ". Without it nothing is called clean."))
        if not os.environ.get("GITHUB_ACTIONS"): sys.exit(1)
    look = patterns(listed or [])
    bad = {f: wrong(f, look, final and f.endswith(".apk")) for f in files}
    for f, found in bad.items():
        print(f"{pathlib.Path(f).name}: " + ("nothing private" if not found else "NOT TO BE PUBLISHED"))
        for line in found: print("  " + line)
    sys.exit(any(bad.values()) or not bad)
