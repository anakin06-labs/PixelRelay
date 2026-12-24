"""A second device's part in a save-state check: what the server holds for a game, and sending it one.

    python android/qa/state.py sum <rom id> <file name>          the server's sum for that state, or "none"
    python android/qa/state.py put <rom id> <file name> <file> <emulator>   sends the file as that emulator's state, as another device would
    python android/qa/state.py held <rom id>                     the sum of every state of that game, from its contents

The server's address is QA_SERVER; the sign-in is the stand-in device's, in QA_WORK/token.txt. Neither is printed.
"""
import hashlib, json, os, sys, urllib.parse, urllib.request

SERVER = os.environ["QA_SERVER"].rstrip("/")
TOKEN = open(os.path.join(os.environ["QA_WORK"], "token.txt")).read().strip()


def contents(state):
    request = urllib.request.Request(f"{SERVER}/api/states/{state['id']}/content", headers={"Authorization": "Bearer " + TOKEN})
    with urllib.request.urlopen(request, timeout=300) as reply:
        return reply.read()


def ask(method, path, body=None, headers=None):
    request = urllib.request.Request(SERVER + path, data=body, method=method, headers={"Authorization": "Bearer " + TOKEN, **(headers or {})})
    with urllib.request.urlopen(request, timeout=300) as reply:
        return json.loads(reply.read() or b"null")


def main():
    what, rom, name = sys.argv[1], int(sys.argv[2]), (sys.argv[3:] or [""])[0]
    if what == "sum":
        listed = ask("GET", "/api/states")
        listed = listed if isinstance(listed, list) else listed.get("items", [])
        mine = [s for s in listed if s["rom_id"] == rom and s["file_name"] == name]
        print(max(mine, key=lambda s: s.get("updated_at") or "")["content_hash"].lower() if mine else "none")
    elif what == "held":
        # The server's own sum of a state that is an archive is not the sum of its file, so the file itself is read.
        listed = ask("GET", "/api/states")
        for state in listed if isinstance(listed, list) else listed.get("items", []):
            if state["rom_id"] == rom:
                print(hashlib.md5(contents(state)).hexdigest())
    elif what == "put":
        data = open(sys.argv[4], "rb").read()
        mark = "PixelRelayQA" + hashlib.md5(name.encode()).hexdigest()
        body = (f"--{mark}\r\nContent-Disposition: form-data; name=\"stateFile\"; filename=\"{name}\"\r\nContent-Type: application/octet-stream\r\n\r\n").encode() + data + f"\r\n--{mark}--\r\n".encode()
        ask("POST", f"/api/states?rom_id={rom}&emulator={urllib.parse.quote(sys.argv[5])}", body, {"Content-Type": "multipart/form-data; boundary=" + mark})
        print(hashlib.md5(data).hexdigest())


main()
