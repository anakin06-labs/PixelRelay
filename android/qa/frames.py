"""Reads what frames.sh brings back from a handheld and says how smoothly the app moved.

  frames.py rate                     (dumpsys display on standard input) the display's refreshes a second
  frames.py place <package>          (the page as Android describes it on standard input) where the player is:
                                     tab <TAB> page <TAB> what is marked as chosen <TAB> what the highlight is on
  frames.py check <before> <after> <expected>   whether a move ended where it had to: "yes", or "no: <why>"
  frames.py burst <refreshes a second> <move> <ended as expected> <where it ended>
                                     (one measured move on standard input) its numbers, as one line of JSON
  frames.py table <file of bursts> <heading>... the table of every move, with the typical and the worst run and the verdict. It ends
                                     with 1 when a move ended anywhere but where it had to, was past the bar, or was not measured
  frames.py walk <file of bursts> <heading>...  the same, for the whole walk: a move of it that was never tried is missed too
  frames.py path <start> <end> <sample>...      where the highlight's outline was in each picture taken during one step

A frame's wait is the time from the moment the display asked for it to the moment it was finished (Android's own two
stamps, IntendedVsync and FrameCompleted). A frame is late when it waited longer than one refresh of the display.
Frames that Android marks as special (a window being laid out again, a first frame) are left out, as Android leaves them
out of its own count.
"""
import json
import os
import re
import statistics
import struct
import sys

# The bar every important move is held to, on the build players get.
LONGEST = 33.0   # ms a frame may wait at most, plus one refresh of the display
LATE = 5.25      # late frames in 100: five, plus a twentieth
OVER = 34.0      # no frame may wait longer than this, plus one refresh

# Every move the walk through the app makes (s_perf). One that is not among the runs was not measured, and that is said.
WALK = (
    "Home to Activity (RB)",
    "Activity to Settings (RB)",
    "Settings to Activity (LB)",
    "Activity to Home (LB)",
    "Home: highlight one step right",
    "Home: highlight one step left",
    "Home: highlight one step down",
    "Home: highlight one step up",
    "Home: right held (6 steps, 50 ms apart)",
    "Home: left held (6 steps, 50 ms apart)",
    "Home: open an emulator (A)",
    "Emulator: back to Home (B)",
    "Emulator: Played to On device (RB)",
    "Emulator: On device to On server (RB)",
    "Emulator: On server to On device (LB)",
    "Emulator: On device to Played (LB)",
    "Emulator: open a game (A)",
    "Game: back to the emulator (B)",
    "Emulator: one step down, the list scrolls",
    "Emulator: one step up",
    "Emulator: down held (3 s, a long list)",
    "Emulator: up held (1.5 s, a long list)",
)


def rate(text):
    for pattern in (r"mActiveRenderFrameRate=([\d.]+)", r"renderFrameRate ([\d.]+)", r"fps=([\d.]+)", r"refreshRate[= ]([\d.]+)"):
        found = re.search(pattern, text)
        if found and float(found.group(1)) > 1:
            return float(found.group(1))
    return 0.0


def place(raw, package):
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import ui
    nodes = ui.read(raw, package)
    chosen = [w for n in nodes if n.selected for w in n.words[:1]]
    # The highlight: the smallest thing Android calls focused. The window itself is focused too, and is no card.
    lit = ""
    whole = max([(n.box[2] - n.box[0]) * (n.box[3] - n.box[1]) for n in nodes] or [0])
    held = [n for n in nodes if n.element.get("focused") == "true" and 0 < (n.box[2] - n.box[0]) * (n.box[3] - n.box[1]) < whole / 2]
    if held:
        n = min(held, key=lambda n: (n.box[2] - n.box[0]) * (n.box[3] - n.box[1]))
        inside = [ui.clean(e.get(k)) for e in n.element.iter() for k in ("content-desc", "text")]
        lit = next((w for w in inside if w), "(no words)") + " @%d,%d" % n.at
    return "\t".join((ui.section(nodes) or "", ui.heading(nodes) or "", ", ".join(chosen), lit))


def check(before, after, expected):
    """expected: parts joined by ';'. tab=Activity, page=RetroArch, chosen=On device, lit=moved, lit=<words>, lit=some, page=other."""
    b, a = (before.split("\t") + [""] * 4)[:4], (after.split("\t") + [""] * 4)[:4]
    names = {"tab": 0, "page": 1, "chosen": 2, "lit": 3}
    bars = ("Home", "Activity", "Settings", "Played", "On device", "On server")
    for part in filter(None, expected.split(";")):
        what, _, want = part.partition("=")
        i = names[what]
        if want in ("moved", "other"):
            ok = a[i] != "" and a[i] != b[i]
        elif want == "some":
            ok = a[i] != "" and a[i].rsplit(" @", 1)[0] not in bars
        elif what == "chosen":
            ok = want in [w.strip() for w in a[i].split(",")]
        else:
            ok = a[i] == want
        if what == "lit" and want == "moved" and a[i].rsplit(" @", 1)[0] in bars:
            ok = False
        if not ok:
            return "no: %s is \"%s\", wanted %s (it was \"%s\")" % (what, a[i], want, b[i])
    return "yes"


def rows(text):
    """Every frame in a framestats reading: (flags, asked for, finished, the key that led to it, when it was due), in ns."""
    out = []
    for block in re.findall(r"---PROFILEDATA---\n(.*?)\n---PROFILEDATA---", text, re.S):
        lines = [line.split(",") for line in block.strip().split("\n")]
        head = lines[0]
        if "IntendedVsync" not in head or "FrameCompleted" not in head:
            continue
        f = head.index("Flags") if "Flags" in head else None
        a, b = head.index("IntendedVsync"), head.index("FrameCompleted")
        d = head.index("FrameDeadline") if "FrameDeadline" in head else None
        k = head.index("OldestInputEvent") if "OldestInputEvent" in head else None
        for r in lines[1:]:
            try:
                out.append((int(r[f]) if f is not None else 0, int(r[a]), int(r[b]), int(r[k]) if k is not None else 0, int(r[d]) if d is not None else 0))
            except (ValueError, IndexError):
                pass
    return out


def burst(text, hz):
    text = text.replace("\r", "")
    out = {"front": "#NOTFRONT" not in text and "#FRONT yes" in text, "hz": hz}
    if "#AFTER" not in text:
        return out
    before, after = text.split("#AFTER")[0], text.split("#AFTER")[1]
    mark = max([r[1] for r in rows(before.split("#MARK")[-1])] or [0])
    new = sorted((r for r in rows(after) if r[1] > mark), key=lambda r: r[1])
    seen = [r for r in new if r[0] == 0 and r[2] > r[1]]
    frame = 1000.0 / hz if hz else 0.0
    waits = [(r[2] - r[1]) / 1e6 for r in seen]
    out["waits"] = [round(w, 1) for w in waits]
    out["frames"] = len(waits)
    out["left_out"] = len(new) - len(seen)
    out["late"] = sum(1 for w in waits if w > frame)
    # Android gives each frame its own time to be done by, later than one refresh: a frame past that is one the display showed late.
    out["missed"] = sum(1 for r in seen if r[4] and r[2] > r[4])
    out["longest"] = round(max(waits), 1) if waits else 0.0
    out["over34"] = sum(1 for w in waits if w > OVER)
    out["over"] = sum(1 for w in waits if w > OVER + frame)
    out["length"] = round((max(r[2] for r in seen) - min(r[1] for r in seen)) / 1e6) if seen else 0
    # The key as Android took it in, and the first frame finished after it.
    keyed = [r for r in seen if r[3] > 0]
    out["answer"] = round((keyed[0][2] - keyed[0][3]) / 1e6) if keyed else None
    # How far apart the display asked for frames: the app's real pace, beside what the display says of itself.
    gaps = [(y[1] - x[1]) / 1e6 for x, y in zip(new, new[1:]) if y[1] > x[1]]
    out["pace"] = round(statistics.median(gaps), 1) if gaps else None
    # Android keeps the last 120 frames one by one. A longer move is counted from its own tally, which holds every frame.
    tally = {int(ms): int(n) for ms, n in re.findall(r"(\d+)ms=(\d+)", after.split("HISTOGRAM:")[1].split("\n")[0])} if "HISTOGRAM:" in after else {}
    out["tally_frames"] = sum(tally.values())
    out["tally_longest"] = max([ms for ms, n in tally.items() if n] or [0])
    out["full"] = len(new) >= 118
    if out["full"] and tally:
        out["frames"] = out["tally_frames"]
        out["late"] = sum(n for ms, n in tally.items() if ms > frame)
        out["longest"] = max(out["longest"], float(out["tally_longest"]))
        out["over34"] = sum(n for ms, n in tally.items() if ms > OVER)
        out["over"] = sum(n for ms, n in tally.items() if ms > OVER + frame)
    times = dict(re.findall(r"#(T[01]) (\d+)", text))
    if len(times) == 2:
        out["keys_ms"] = round((int(times["T1"]) - int(times["T0"])) / 1e6)
    return out


def where(run):
    """The page and the highlighted thing a move ended on, as the table names them."""
    tab, page, chosen, lit = (run.get("place", "").split("\t") + [""] * 4)[:4]
    return " > ".join(p for p in (tab or page, chosen if chosen != tab else "", lit.rsplit(" @", 1)[0]) if p) or "nothing that can be read"


def centile(values, p):
    values = sorted(values)
    return values[min(len(values) - 1, int(len(values) * p / 100))] if values else 0.0


def table(path, heading, walk=()):
    """The table, and whether every move is good: it ended where it had to each time, on the page and the thing it names, and kept to the bar."""
    moves = {name: [] for name in walk}; good = True
    for line in open(path, encoding="utf-8"):
        if line.strip():
            run = json.loads(line)
            moves.setdefault(run["move"], []).append(run)
    judged = not any("debug build" in h for h in heading)
    out = list(heading)
    hz = next((r["hz"] for runs in moves.values() for r in runs if r.get("hz")), 0)
    frame = 1000.0 / hz if hz else 0.0
    out.append("The bar: no frame waits longer than %.0f ms (33 and one refresh); at most %.2f late frames in 100; none over %.0f ms (34 and one refresh)."
               % (LONGEST + frame, LATE, OVER + frame))
    out.append("Runs: kept / thrown away. A run is thrown away when the move did not end where it had to, or drew nothing.")
    out.append("")
    head = ("Move", "Runs", "Frames", "Late", "Late in 100", "Shown late", "50th", "90th", "99th", "Longest, typical", "Longest, worst",
            "Over 34 ms", "Length", "Answer", "Ended as expected", "Ended on", "Verdict")
    lines = [head]
    for name, runs in moves.items():
        kept = [r for r in runs if r.get("ended") == "yes" and r.get("frames")]
        thrown = len(runs) - len(kept)
        if not kept:
            why = next((r.get("ended", "") for r in runs if r.get("ended") != "yes"), "nothing was drawn") if runs else "never tried"
            good = False
            lines.append((name, "0 / %d" % thrown, "-", "-", "-", "-", "-", "-", "-", "-", "-", "-", "-", "-", why[:60], where(runs[-1]) if runs else "-", "NOT MEASURED"))
            continue
        frames, late = sum(r["frames"] for r in kept), sum(r["late"] for r in kept)
        waits = [w for r in kept for w in r["waits"]]
        typical = sorted(kept, key=lambda r: r["longest"])[len(kept) // 2]
        worst = max(kept, key=lambda r: r["longest"])
        share = 100.0 * late / frames
        over = sum(r["over"] for r in kept)
        ok = worst["longest"] <= LONGEST + frame and share <= LATE and over == 0
        # One that ended elsewhere is no pass, however smoothly the others went: what was measured may not be this move.
        astray = [r for r in runs if r.get("ended") != "yes"]
        good = good and not astray and (ok or not judged)
        answers = [r["answer"] for r in kept if r.get("answer") is not None]
        lines.append((name, "%d / %d" % (len(kept), thrown), "%d (%d a run)" % (frames, typical["frames"]), str(late), "%.1f" % share, str(sum(r.get("missed", 0) for r in kept)),
                      "%.0f ms" % centile(waits, 50), "%.0f ms" % centile(waits, 90), "%.0f ms" % centile(waits, 99),
                      "%.0f ms" % typical["longest"], "%.0f ms" % worst["longest"],
                      "%d (%d past the bar)" % (sum(r["over34"] for r in kept), over),
                      "%d ms" % typical["length"], ("%d ms" % statistics.median(answers)) if answers else "-",
                      "yes, %d of %d" % (len(kept), len(runs)) + ("; over 120 frames" if any(r.get("full") for r in kept) else ""),
                      where(typical), "FAIL: ended elsewhere, on " + where(astray[0]) if astray else ("PASS" if ok else "FAIL") + ("" if judged else " (not judged)")))
    widths = [max(len(l[i]) for l in lines) for i in range(len(head))]
    for n, l in enumerate(lines):
        out.append("| " + " | ".join(c.ljust(w) for c, w in zip(l, widths)) + " |")
        if n == 0:
            out.append("|" + "|".join("-" * (w + 2) for w in widths) + "|")
    paces = [r["pace"] for runs in moves.values() for r in runs if r.get("pace")]
    if paces:
        out += ["", "The display asked for a frame every %.1f ms while the app moved (the display says %.1f ms)." % (statistics.median(paces), frame)]
    return "\n".join(out), good


def picture(path):
    data = open(path, "rb").read()
    w, h = struct.unpack("<II", data[:8])
    return w, h, data[len(data) - w * h * 4:]


def path_of(start, end, samples):
    """Where the outline was in each picture: between the two cards, as a share of the way, or past either of them."""
    w, h, a = picture(start)
    _, _, b = picture(end)
    top, foot = h // 12, h - h // 12

    def box(one, other, also=None):
        x0, x1, y0, y1 = w, -1, h, -1
        for y in range(top, foot):
            o = y * w * 4
            ro, rb = one[o:o + w * 4], other[o:o + w * 4]
            if ro == rb or (also is not None and ro == also[o:o + w * 4]):
                continue
            for x in range(w):
                p = ro[x * 4:x * 4 + 3]
                if p != rb[x * 4:x * 4 + 3] and (also is None or p != also[o + x * 4:o + x * 4 + 3]):
                    x0, x1, y0, y1 = min(x0, x), max(x1, x), min(y0, y), max(y1, y)
        return (x0, x1, y0, y1) if x1 >= 0 else None

    whole = box(a, b)
    if whole is None:
        return ["The two pictures at rest are the same: the highlight did not move, nothing can be said."]
    out = ["The outline at rest, start and end together, lies across %d to %d and down %d to %d." % whole]
    seen = []
    for name in samples:
        _, _, s = picture(name)
        label = os.path.basename(name)
        if s == a or box(s, a) is None:
            out.append("%s: at the start" % label); seen.append(0.0); continue
        if s == b or box(s, b) is None:
            out.append("%s: at the end" % label); seen.append(1.0); continue
        moving = box(s, a, b)
        if moving is None:
            out.append("%s: only pieces of the start and the end are seen, nothing between" % label); continue
        wide = moving[1] - moving[0]
        room = (whole[1] - wide) - whole[0]
        share = (moving[0] - whole[0]) / room if room > 0 else 0.0
        beyond = moving[0] < whole[0] - 2 or moving[1] > whole[1] + 2 or moving[2] < whole[2] - 2 or moving[3] > whole[3] + 2
        seen.append(share)
        out.append("%s: across %d to %d, down %d to %d: %.0f in 100 of the way%s" % (label, *moving, share * 100, ", PAST THE CARDS" if beyond else ""))
    past = sum(1 for line in out if "PAST THE CARDS" in line)
    rest = sum(1 for line in out if line.endswith(("at the start", "at the end")))
    out.append("%d pictures; %d caught the outline on its way, %d at rest; %d past either card."
               % (len(samples), len(seen) - rest - past, rest, past))
    return out


def main():
    what, more = sys.argv[1], sys.argv[2:]
    if what == "rate":
        print("%.2f" % rate(sys.stdin.read()))
    elif what == "place":
        print(place(sys.stdin.buffer.read(), more[0]))
    elif what == "check":
        print(check(*more[:3]))
    elif what == "burst":
        run = burst(sys.stdin.read(), float(more[0] or 0))
        run.update(move=more[1], ended=more[2], place=more[3])
        print(json.dumps(run))
    elif what in ("table", "walk"):
        said, good = table(more[0], more[1:], WALK if what == "walk" else ())
        print(said)
        sys.exit(0 if good else 1)
    elif what == "path":
        print("\n".join(path_of(more[0], more[1], more[2:])))


if __name__ == "__main__":
    main()
