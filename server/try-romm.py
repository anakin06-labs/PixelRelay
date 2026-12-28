"""Tries a version of RomM with PixelRelay (PR-PROJECT-3): starts it with the settings the server setup writes, and runs the app's
own server code against it. The server is a throwaway one of its own name and port, and is taken away afterward.

    python server/try-romm.py            the newest version RomM has released
    python server/try-romm.py 5.5.2      that version

Ends with 0 when PixelRelay works with it. Needs Docker and Java.
"""
import json, os, pathlib, re, secrets, shutil, subprocess, sys, tempfile, time, urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
NAME, PORT = "pixelrelay-try", 18080


def newest():
    with urllib.request.urlopen("https://api.github.com/repos/rommapp/romm/releases/latest", timeout=30) as reply:
        return json.load(reply)["tag_name"].lstrip("v")


def settings(version, folder):
    """The settings file as the server setup writes it, for a server of this check's own."""
    text = (ROOT / "server/windows/PixelRelay-Server-Setup.cmd").read_text(encoding="utf-8").replace("\r\n", "\n")
    yaml = re.search(r'\$yaml = @"\n(.*?)\n"@', text, re.S).group(1)
    values = {"version": version, "name": NAME, "mount": folder.as_posix(), "port": f"127.0.0.1:{PORT}",
              "dbPassword": secrets.token_hex(24), "rootPassword": secrets.token_hex(24), "authKey": secrets.token_hex(32)}
    yaml = re.sub(r"\$\{(\w+)\}|\$(\w+)", lambda m: values[m.group(1) or m.group(2)], yaml)
    # Only started for this check: it does not come back with the computer.
    return yaml.replace("restart: unless-stopped", 'restart: "no"')


def main():
    version = sys.argv[1] if len(sys.argv) > 1 else newest()
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        sys.exit(f"Not a version of RomM: {version}")
    print(f"RomM {version}", flush=True)
    folder = pathlib.Path(tempfile.mkdtemp(prefix="pixelrelay-try-"))
    compose = folder / "docker-compose.yml"
    compose.write_text(settings(version, folder), encoding="utf-8")
    docker = ["docker", "compose", "-p", NAME, "-f", str(compose)]
    try:
        subprocess.run(docker + ["up", "-d", "--quiet-pull"], check=True)
        said = None
        for _ in range(120):
            try:
                with urllib.request.urlopen(f"http://127.0.0.1:{PORT}/api/heartbeat", timeout=5) as reply:
                    said = json.load(reply)["SYSTEM"]["VERSION"]
                    break
            except Exception:
                time.sleep(3)
        if said != version:
            subprocess.run(docker + ["logs", "--tail", "40"])
            sys.exit(f"RomM {version} did not start: it answered {said}")
        gradle = [str(ROOT / "android" / ("gradlew.bat" if os.name == "nt" else "gradlew"))]
        ran = subprocess.run(gradle + [":core:test", "--tests", "*RealServerTest"], cwd=ROOT / "android", env={**os.environ, "PIXELRELAY_TRY_ROMM": f"http://127.0.0.1:{PORT}"})
        if ran.returncode == 0:
            build = subprocess.run([sys.executable, str(ROOT / "android/qa/build-id.py")], capture_output=True, text=True).stdout.strip()
            (ROOT / "android/build").mkdir(exist_ok=True)
            (ROOT / "android/build/romm-tried.txt").write_text(f"{version} {build}\n", encoding="utf-8")
        print(f"RomM {version}: " + ("PixelRelay works with it." if ran.returncode == 0 else "PixelRelay does NOT work with it."))
        return ran.returncode
    finally:
        subprocess.run(docker + ["down", "-v"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        shutil.rmtree(folder, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main())
