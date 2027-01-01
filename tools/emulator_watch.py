#!/usr/bin/env python3
"""Which emulators have a newer version than the one PixelRelay was tested with?

    python tools/emulator_watch.py                       say it
    python tools/emulator_watch.py --out FOLDER          and write FOLDER/watch.json, and an issue for each in
                                                         FOLDER/issues/01: title, label and body.md

The one list of emulators is android/app/src/main/resources/emulators.json, which the app reads too. Every emulator the app
syncs has "builds" there: itself, and each fork that is tested apart. A build has

    name       what it is called
    tested     the versions it was tested with, as the README names them; the newest last
    tag        the release's own name for the newest of them, where that is another
    releases   {"github": "owner/repository"}, {"gitlab": "owner/repository"} or {"none": "why there is no public page"};
               "from": "tags" for a project that publishes no releases, and "only": a pattern, where other things are
               published there as well

RomM is asked about as well: what was tested is server/romm-version.txt.

Only public pages are asked, and nothing of ours is sent. A token in GITHUB_TOKEN is used for api.github.com alone, where
many who ask from one address are turned away without one. Pre-releases, nightly builds and betas are passed by.

It ends with 0 when nothing is newer, 10 when something is, and 20 when nothing is newer among those that answered but a
source did not answer or could not be understood. Standard library only.
"""
import argparse, http.client, json, os, re, sys, time, urllib.error, urllib.parse, urllib.request

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
LIST = os.path.join(ROOT, "android", "app", "src", "main", "resources", "emulators.json")
ROMM = os.path.join(ROOT, "server", "romm-version.txt")
NEWER, UNREAD = 10, 20
# A list of a hundred releases with long notes is far below this.
MOST = 20 * 1024 * 1024
# Some projects mark a pre-release only in its name.
EARLY_TAG = re.compile(r"alpha|beta|nightly|(?<![a-z])(rc|pre|dev|test)(?![a-z])", re.I)
EARLY_NAME = re.compile(r"\b(alpha|beta|nightly|release candidate|dev(elopment)? build|pre-?release)\b", re.I)
NUMBERS = re.compile(r"v?\.?(\d+(?:\.\d+)*)(.*)", re.I | re.S)


class NoAnswer(Exception):
    """A source is away, or says something that is no list of releases."""


def fetch(address):
    """The JSON at a public address. Tried again twice, as a source may be away for a moment."""
    asked = urllib.request.Request(address, headers={"User-Agent": "emulator-watch", "Accept": "application/json"})
    token = os.environ.get("GITHUB_TOKEN")
    if token and urllib.parse.urlsplit(address).hostname == "api.github.com":
        # For this one address: where it is sent on to another, the token does not go along.
        asked.add_unredirected_header("Authorization", "Bearer " + token)
    for wait in (3, 10, None):
        try:
            with urllib.request.urlopen(asked, timeout=30) as reply:
                answer = reply.read(MOST + 1)
            if len(answer) > MOST:
                raise NoAnswer(f"{address}: an answer of more than {MOST // 1024 // 1024} MB")
            return json.loads(answer.decode("utf-8"))
        # An answer that breaks off in the middle is an HTTPException, and neither of the others.
        except (OSError, ValueError, http.client.HTTPException) as error:
            # Not there, or not allowed: asking again changes nothing.
            if wait is None or isinstance(error, urllib.error.HTTPError) and error.code in (401, 403, 404, 410):
                raise NoAnswer(f"{address}: {error}") from error
            time.sleep(wait)


def clean(tag):
    """A release's name with nothing in it but letters, digits and a few signs. Empty for one that has none of them."""
    kept = re.sub(r"[^\w.+-]", "", tag)[:60]
    return kept if re.search(r"\w", kept) else ""


def releases(source, ask=fetch):
    """What a source has published: each with its tag, name, date, address and notes. Without the pre-releases."""
    only = re.compile(source["only"]) if "only" in source else None
    tags = source.get("from") == "tags"
    found, seen = [], 0
    for page in (1, 2, 3):
        if "github" in source:
            address = f"https://api.github.com/repos/{source['github']}/{'tags' if tags else 'releases'}?per_page=100&page={page}"
        elif "gitlab" in source:
            address = f"https://gitlab.com/api/v4/projects/{urllib.parse.quote(source['gitlab'], safe='')}/releases?per_page=100&page={page}"
        else:
            raise NoAnswer("no source that can be asked")
        listed = ask(address)
        if not isinstance(listed, list) or not all(isinstance(one, dict) for one in listed):
            raise NoAnswer(f"{address}: no list of releases")
        for one in listed:
            tag = str(one.get("name" if tags else "tag_name") or "")
            name = str(one.get("name") or tag)
            if not clean(tag) or one.get("draft") or one.get("prerelease") or one.get("upcoming_release"):
                continue
            if only and not only.fullmatch(tag) or EARLY_TAG.search(tag) or EARLY_NAME.search(name):
                continue
            if "github" in source:
                where = f"https://github.com/{source['github']}/{'tree' if tags else 'releases/tag'}/{urllib.parse.quote(tag, safe='')}"
            else:
                where = f"https://gitlab.com/{source['gitlab']}/-/releases/{urllib.parse.quote(tag, safe='')}"
            found.append({"tag": tag, "name": name, "date": str(one.get("published_at") or one.get("released_at") or "")[:10],
                          "when": str(one.get("published_at") or one.get("released_at") or ""), "url": where,
                          "notes": str(one.get("body") or one.get("description") or "")})
        seen += len(listed)
        # Where many early versions are published, the newest finished one may stand further back.
        if len(listed) < 100 or found and not tags:
            break
    if not found:
        raise NoAnswer(f"no finished release among the {seen} that are listed")
    return found


def numbers(version):
    """A version that sorts by numbers, as (1, 2, 10) and what follows them; None for any other, such as a commit's name."""
    parts = NUMBERS.fullmatch(version)
    if not parts or re.match(r"[0-9a-f]*[a-f]", parts[2], re.I) and re.fullmatch(r"[0-9a-f]{7,40}", version, re.I):
        return None
    of = [int(part) for part in parts[1].split(".")]
    while len(of) > 1 and of[-1] == 0:
        of.pop()
    return tuple(of), parts[2]


def newer(tested, listed):
    """Every release that is newer than the tested one, the newest first."""
    own = next((one for one in listed if one["tag"] == tested), None)
    base = numbers(tested)
    if base:
        # By its numbers. The same numbers with another ending are another build of it: newer when it came later.
        def later(one):
            its = numbers(one["tag"])
            if its is None or one["tag"] == tested or its == base:
                return False
            if its[0] != base[0]:
                return its[0] > base[0]
            return one["when"] > own["when"] if own and own["when"] and one["when"] else its[1] > base[1]
        after = [one for one in listed if later(one)]
        return sorted(after, key=lambda one: (numbers(one["tag"])[0], one["when"], numbers(one["tag"])[1]), reverse=True)
    # Not by its numbers: by the day it was published. Where the tested one is not listed any more, only the newest is known to be another.
    by_day = sorted(listed, key=lambda one: one["when"], reverse=True)
    if own:
        return [one for one in by_day if one["when"] > own["when"]]
    return by_day[:1]


def first_lines(notes, lines=12, wide=300):
    """The beginning of the notes, without the empty lines and pictures."""
    kept = [line.rstrip()[:wide] for line in notes.splitlines() if line.strip() and not re.match(r"\s*(!\[|<img|<!--)", line)]
    return kept[:lines] + (["..."] if len(kept) > lines else [])


SAVES = re.compile(r"\b(sav(e|es|ed|ing|efiles?|estates?)|memory ?cards?|storage|director(y|ies)|folders?|sdmc|nand|package name|migrat\w*)\b", re.I)


def about_saves(found, lines=20, wide=300):
    """What the notes of these releases say that may touch a save, each line with its version where there are several."""
    kept = []
    for one in found:
        for line in one["notes"].splitlines():
            if SAVES.search(line):
                kept.append((f"{one['tag']}: " if len(found) > 1 else "") + line.strip()[:wide])
    return kept[:lines] + ([f"... and {len(kept) - lines} more"] if len(kept) > lines else [])


def quoted(lines):
    """Somebody else's text, for an issue: in a block that it cannot leave, where it names nobody and links to nothing."""
    text = "\n".join(re.sub(r"[^\S\n]|[\x00-\x09\x0b-\x1f\x7f]", " ", line) for line in lines) or "(no notes)"
    fence = "`" * max(3, max((len(run) for run in re.findall(r"`+", text)), default=0) + 1)
    return f"{fence}text\n{text}\n{fence}"


CHECKS = [
    "The notes are read for anything about saves, save states, folders, file names or the name the app is installed under",
    "Installed over the version before it, on a handheld whose saves were copied first: its card in PixelRelay is as it was, and every save is still there",
    "A game's file starts the game, and Disko names it",
    "A save made in it goes to the server and is loaded on a second handheld, and one made there comes back",
    "A save state, where the emulator has them, goes the same way, both ways",
    "A newer save that arrives while the emulator is open waits, and is loaded after it was closed",
    "The same game played on two handhelds apart: both saves are kept, and the player is asked",
    "An earlier save is restored from the game's page, and the emulator loads it",
    "Installed anew, with no folder of its own yet: PixelRelay finds where it saves",
]
CARD = "A save on a memory card is put in place only while the emulator is closed, and no other save on the card changes"
ROMM_CHECKS = [
    "`python server/try-romm.py {tag}` passes",
    "The notes are read for anything about saves, save states, devices, sign-in or the folders of consoles",
    "On two handhelds: sign in with the code, a save and a save state both ways, a game downloaded",
    "PixelRelay Helper sets up a new server with it, and brings an older server up to it",
    "`server/romm-version.txt` is changed, and the README when the oldest RomM that works changes",
]


def changes(build, tag):
    """The page with every change between the tested version and this one, for notes that say little."""
    own, new = (urllib.parse.quote(one, safe="") for one in (build["tag"], tag))
    if "github" in build["source"]:
        return f"https://github.com/{build['source']['github']}/compare/{own}...{new}"
    return f"https://gitlab.com/{build['source']['gitlab']}/-/compare/{own}...{new}"


def issue(find):
    """What an issue says of a newer version: its title, its label and its text."""
    release, romm = find["release"], find["label"] == "romm"
    tag = clean(release["tag"])
    checks = [check.format(tag=tag) for check in ROMM_CHECKS] if romm else CHECKS + ([CARD] if find["card"] else []) + [
        f"The version is added to \"tested\" of {find['name']} in `android/app/src/main/resources/emulators.json`, and to the README"]
    # Strangers' words stand in code: there GitHub makes no mention, no link and no reference of them.
    body = [f"{find['name']} `{tag}` is out" + (f", since {release['date']}" if release["date"] else "") + f". PixelRelay was last tested with {find['tested']}. It may work as it is; it was not tested yet.", "",
            f"Its release: {release['url']}", "", f"Every change since the tested one: {find['changes']}", ""] + (["Also published since: " + ", ".join(f"`{clean(one)}`" for one in find["between"][:20]) + ".", ""] if find["between"] else []) + [
            "**What the notes say about saves and folders**", "", quoted(find["saves"] or ["(nothing found by its words: read the notes)"]), "",
            "**The notes begin with**", "", quoted(first_lines(release["notes"])), "",
            "**What is tested before it counts as tested**", ""] + [f"- [ ] {check}" for check in checks] + ["",
            "Each has two answers: does it work, and would a player complain. What does not pass becomes an issue of its own. "
            "How a new version is taken in: [RELEASING.md](../blob/main/docs/RELEASING.md)."]
    return {"title": f"New version: {find['name']} {tag}", "label": find["label"], "body": "\n".join(body) + "\n"}


def builds(listed, romm):
    """Everything that is asked about, as the list and the server's version file have it."""
    for emulator in listed["emulators"]:
        for build in emulator.get("builds", []):
            yield {"id": emulator["id"], "name": build["name"], "tested": build["tested"][-1], "tag": build.get("tag", build["tested"][-1]),
                   "source": build["releases"], "label": "emulator", "card": emulator["plays"] == ["ps2"]}
    yield {"id": "romm", "name": "RomM", "tested": romm, "tag": romm, "source": {"github": "rommapp/romm"}, "label": "romm", "card": False}


def watch(listed, romm, ask=fetch):
    """Asks every source. One that does not answer keeps no other from being asked."""
    result = {"newer": [], "same": [], "unread": [], "by_hand": []}
    for build in builds(listed, romm):
        if "none" in build["source"]:
            result["by_hand"].append({**build, "why": build["source"]["none"]})
            continue
        try:
            found = newer(build["tag"], releases(build["source"], ask))
        except NoAnswer as error:
            result["unread"].append({**build, "why": str(error)})
            continue
        if found:
            find = {**build, "release": found[0], "changes": changes(build, found[0]["tag"]), "between": [one["tag"] for one in found[1:]], "saves": about_saves(found)}
            result["newer"].append({**find, "issue": issue(find)})
        else:
            result["same"].append(build)
    return result


def said(result):
    lines = []
    for find in result["newer"]:
        release = find["release"]
        lines += [f"NEWER   {find['name']}: {clean(release['tag'])}" + (f" ({' '.join(release['name'].split())[:200]})" if release["name"] != release["tag"] else "") +
                  f", {release['date'] or 'no date given'}. Tested with {find['tested']}.", f"        {release['url']}", f"        every change: {find['changes']}"]
        lines += ["        also since: " + ", ".join(map(clean, find["between"]))] if find["between"] else []
        lines += [f"        | {line}" for line in first_lines(release["notes"])]
        lines += ["        about saves and folders:"] + [f"        > {line}" for line in find["saves"] or ["nothing found by its words"]] + [""]
    lines += [f"same    {one['name']}: {one['tested']} is the newest" for one in result["same"]]
    lines += [f"by hand {one['name']}: {one['why']}" for one in result["by_hand"]]
    lines += [f"UNREAD  {one['name']}: {one['why']}" for one in result["unread"]]
    return "\n".join(lines)


def code(result):
    return NEWER if result["newer"] else UNREAD if result["unread"] else 0


def write(result, folder):
    """The result for a program to read, the same for a person, who did not answer by our own names, and each issue in a folder of its own."""
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, "watch.json"), "w", encoding="utf-8", newline="\n") as file:
        json.dump(result, file, ensure_ascii=False, indent=1)
    for name, text in (("summary.md", quoted(said(result).split("\n")) + "\n"), ("unread", "".join(one["name"] + "\n" for one in result["unread"]))):
        with open(os.path.join(folder, name), "w", encoding="utf-8", newline="\n") as file:
            file.write(text)
    for at, find in enumerate(result["newer"], 1):
        place = os.path.join(folder, "issues", f"{at:02}")
        os.makedirs(place, exist_ok=True)
        for name, text in (("title", find["issue"]["title"]), ("label", find["issue"]["label"]), ("body.md", find["issue"]["body"])):
            with open(os.path.join(place, name), "w", encoding="utf-8", newline="\n") as file:
                file.write(text)


def main():
    parser = argparse.ArgumentParser(description="Which emulators have a newer version than the one that was tested?")
    parser.add_argument("--out", help="a folder for watch.json and the issues")
    folder = parser.parse_args().out
    with open(LIST, encoding="utf-8") as file:
        listed = json.load(file)
    with open(ROMM, encoding="utf-8") as file:
        result = watch(listed, file.read().strip())
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    print(said(result))
    if folder:
        write(result, folder)
    return code(result)


if __name__ == "__main__":
    sys.exit(main())
