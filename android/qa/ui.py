"""Reads what the app's page says, from the screen as Android describes it (uiautomator's dump, given on standard input).

    <dump> | python android/qa/ui.py <the app's package> <what> [more]

  lines                  every piece of text on the page, one to a line: text | middle across | middle down
  controls               every control that can be pressed: words | across | down | the number beside them | every set of words in it, parted by ';;'
  section                the tab of the app that is shown: Home, Activity or Settings. Nothing on a page without the tabs
  heading                the page's name: its tab; or the name on its Back piece; or, on a page of setup, its heading in capitals
  selected               the words of everything that is marked as chosen: the tab, a choice, a row
  word <words> [n]       where the n-th thing is that says exactly these words, in any case: across down
  node <words> [n] [pressable]    the same, with the words given as a pattern
  oncard <words>         where the first thing to press on the bottom card is whose words fit this pattern: a save to keep, its button
  inside <outer> <words>          the same, for the first such thing inside the thing whose words are <outer>
  lit <words>            yes when the button with these words can be pressed, no when it is dim, none when it is not there
  card                   the bottom card: what it says, then what stands on it, one to a line
  games                  the games a page lists: what each card says | across | down | pressable or still | the game's name
  rows                   the saves and save states a game's page lists: what each row says | across | down
  size                   the app's own room on the screen: across down

Only what is on the screen is read: a page that waits beside the screen is not there for a person either. Nothing is pressed
here, and nothing is written.
"""
import re, sys
import xml.etree.ElementTree as ET

# The letters of the controller's buttons, which stand on the controls they press: no name of anything.
KEYS = {"A", "B", "X", "Y", "LB", "RB", "SEL", "ST"}
SECTIONS = ("Home", "Activity", "Settings")
# What a bottom card says in its middle, first line: by these it is told from a row or a game's card.
CARD = re.compile(r"Ready to download|Two different saves|Older save|Blank save|Smaller save|Missing files|Major change|Different format|"
                  r"Newer save found|Not synced|Games not found|Sync stops in games|No emulators found|Game still open|Not downloaded|"
                  r"Server not reached|Sync failed|Downloading( \d+ of \d+)?|Uploading|Sync off|Synced|Not deleted|Not restored|"
                  r"Cannot be opened|[\d,]+ (saves?|save states?|games?|memory cards?)|No (saves|save states|games) here")


class Node:
    def __init__(self, element, parent):
        self.element, self.parent = element, parent
        self.text = clean(element.get("text"))
        self.desc = clean(element.get("content-desc"))
        found = list(map(int, re.findall(r"-?\d+", element.get("bounds") or "")))
        self.box = tuple(found) if len(found) == 4 else (0, 0, 0, 0)
        self.pressable = element.get("clickable") == "true"
        # A tab that is shown is "selected"; a choice that is not a tab is told to Android as "checked".
        self.selected = element.get("selected") == "true" or element.get("checked") == "true"
        self.enabled = element.get("enabled") != "false"
        # What it stands for on the screen: itself, or the thing it is the description of (see read).
        self.shell = self

    @property
    def said(self):
        return self.text or self.desc

    @property
    def words(self):
        """Its description, then its text when that says something else."""
        own = [w for w in dict.fromkeys((self.desc, self.text)) if w]
        if own or not self.selected:
            return own
        # The mark of what is chosen can lie on a thing that says nothing itself: then its words are the ones inside it.
        inside = [clean(e.get(k)) for e in self.element.iter() if e is not self.element for k in ("content-desc", "text")]
        return [w for w in dict.fromkeys(inside) if w]

    @property
    def at(self):
        a, b, c, d = self.box
        return (a + c) // 2, (b + d) // 2

    def within(self, other):
        """Whether it lies on another thing: its middle is inside what the other stands for."""
        x, y = self.at
        a, b, c, d = other.shell.box
        return self is not other and self is not other.shell and a <= x <= c and b <= y <= d


def clean(words):
    return (words or "").replace("\n", " ").replace("\xa0", " ").replace("\u202f", " ").strip()


def read(raw, package):
    """Every thing of the app's that is on the screen, in the order it is drawn, each knowing what it is inside."""
    text = raw.decode("utf-8", "replace")
    text = text[text.find("<"):text.rfind(">") + 1]
    try:
        root = ET.fromstring(text)
    except ET.ParseError:
        return []
    found, tops = [], []

    def walk(element, parent):
        mine = parent
        if element.tag == "node" and element.get("package") == package:
            mine = Node(element, parent)
            found.append(mine)
            if parent is None:
                tops.append(mine)
        for child in element:
            walk(child, mine)

    walk(root, None)
    # What a thing is called for a screen reader is a small thing of its own, lying first inside the thing it describes,
    # beside that thing's texts: the thing that is pressed says nothing itself. So a description stands for the thing it
    # lies in: it can be pressed when that can, and what lies on that thing lies on it.
    for n in found:
        p = n.parent
        if n.desc and len(n.element) == 0 and p is not None and not p.text and not p.desc:
            n.shell = p
            n.pressable = n.pressable or p.pressable
            n.enabled = n.enabled and p.enabled
    # The app's own window is the largest thing it has: what lies beside it is not on the screen.
    if tops:
        a, b, c, d = max(tops, key=lambda n: (n.box[2] - n.box[0]) * (n.box[3] - n.box[1])).box
        if c > a and d > b:
            found = [n for n in found if a <= n.at[0] <= c and b <= n.at[1] <= d]
    return found


def under(node, nodes):
    return [n for n in nodes if below(n, node)]


def below(node, top):
    at = node.parent
    while at is not None:
        if at is top:
            return True
        at = at.parent
    return False


def named(words):
    return [w for w in words if w not in KEYS and not re.fullmatch(r"[0-9!]+", w)]


def section(nodes):
    for n in nodes:
        if n.selected and any(w in SECTIONS for w in n.words):
            return next(w for w in n.words if w in SECTIONS)
    return ""


def back_piece(nodes):
    return next((n for n in nodes if n.desc == "Back" and n.pressable), None)


def heading(nodes):
    tab = section(nodes)
    if tab:
        return tab
    back = back_piece(nodes)
    if back is not None:
        inside = named([n.text for n in nodes if n.text and n.within(back)])
        if inside:
            return inside[0]
    # A page of setup, and a page built like one: its heading is the topmost line in capitals. The app's own name on
    # Disko's side is the heading only where there is no other.
    capitals = [n for n in nodes if n.text and n.text not in KEYS and len(n.text) > 2 and re.search(r"[A-Z]", n.text) and n.text == n.text.upper()]
    own = [n for n in capitals if n.text != "PIXELRELAY"]
    for some in (own, capitals):
        if some:
            return min(some, key=lambda n: (n.at[1], n.at[0])).text
    return ""


def matching(nodes, pattern, pressable=False):
    want = re.compile(pattern, re.I | re.S)
    return [n for n in nodes if any(want.fullmatch(w) for w in n.words) and (not pressable or n.pressable)]


def bottom_card(nodes):
    """The bottom card: the one thing that is not pressed itself and says a card's words, the lowest on the page."""
    # Its name comes first, so what it says is never its first part: a mark that says "Synced" by itself is no card.
    cards = [n for n in nodes if not n.pressable and n.desc and any(CARD.fullmatch(part) for part in n.desc.split(". ")[1:])]
    return max(cards, key=lambda n: n.at[1]) if cards else None


def on_card(node, card):
    """Whether a thing is part of the bottom card. A list scrolls under the card, so lying in its place is not enough:
    where the card is a thing with parts, only its parts are on it."""
    if card.shell is not card:
        return node is not card and below(node, card.shell)
    return node.within(card)


def covered(node, card):
    """Whether the bottom card lies over a thing of the page: it cannot be seen there, and a press there meets the card."""
    return card is not None and node is not card and node is not card.shell and node.within(card) and not on_card(node, card)


def main():
    package, what, more = sys.argv[1], sys.argv[2], sys.argv[3:]
    nodes = read(sys.stdin.buffer.read(), package)
    out = []
    card = bottom_card(nodes)
    # For everything that finds a place to press, and for what a page lists: what the card covers is not there.
    clear = [n for n in nodes if not covered(n, card)]
    if what == "lines":
        out = ["%s | %d | %d" % (w, *n.at) for n in nodes for w in ([n.said] if n.said else [])]
        # A thing that has a description and a text of its own says both.
        out += ["%s | %d | %d" % (n.desc, *n.at) for n in nodes if n.text and n.desc and n.desc != n.text]
    elif what == "controls":
        for n in nodes:
            # The thing itself, once: not its description as well.
            if n.element.get("clickable") != "true":
                continue
            every = [w for m in [n] + under(n, nodes) for w in ([m.said] if m.said else [])]
            name = next(iter(named(every)), "")
            number = next((w for w in every if re.fullmatch(r"[0-9]+", w)), "")
            if name:
                out.append("%s | %d | %d | %s | %s" % (name, *n.at, number, " ;; ".join(named(every))))
    elif what == "section":
        out = [section(nodes)]
    elif what == "heading":
        out = [heading(nodes)]
    elif what == "selected":
        out = [w for n in nodes if n.selected for w in n.words[:1]]
    elif what == "node":
        found = matching(clear, more[0], "pressable" in more[2:])
        which = int(more[1]) if len(more) > 1 and more[1].isdigit() else 1
        if len(found) >= which:
            out = ["%d %d" % found[which - 1].at]
    elif what == "word":
        # Exactly these words, in any case, as a person reads them.
        found = matching(clear, re.escape(more[0]))
        which = int(more[1]) if len(more) > 1 and more[1].isdigit() else 1
        if len(found) >= which:
            out = ["%d %d" % found[which - 1].at]
    elif what == "oncard":
        if card is not None:
            found = [n for n in matching(nodes, more[0], True) if on_card(n, card)]
            if found:
                out = ["%d %d" % found[0].at]
    elif what == "inside":
        for outer in matching(nodes, more[0]):
            found = matching([n for n in nodes if n.within(outer)], more[1])
            if found:
                # The thing that is pressed, when the words stand on one.
                out = ["%d %d" % next((n for n in found if n.pressable), found[0]).at]
                break
    elif what == "lit":
        found = matching(nodes, re.escape(more[0]))
        if not found:
            out = ["none"]
        else:
            at, lit = found[0], True
            while at is not None:
                lit = lit and at.enabled
                if at.pressable:
                    break
                at = at.parent
            out = ["yes" if lit and at is not None else "no"]
    elif what == "card":
        if card is not None:
            out = [card.desc] + [n.desc for n in nodes if n.desc and on_card(n, card)]
    elif what == "games":
        bar = max([n.shell.box[3] for n in nodes if (n.desc == "Back" and n.pressable) or (n.selected and any(w in SECTIONS for w in n.words))] or [0])
        for n in clear:
            if not n.desc or n.at[1] <= bar or n.desc.startswith(("Letter ", "Disko", "Games listed", "Card ")) or n is card or (card is not None and on_card(n, card)):
                continue
            # A game's card says its name and what is so of it, and holds its name as text.
            names = [m.text for m in nodes if m.text and m.within(n) and n.desc.startswith(m.text + ": ")]
            if names:
                out.append("%s | %d | %d | %s | %s" % (n.desc, *n.at, "pressable" if n.pressable else "still", max(names, key=len)))
    elif what == "rows":
        out = ["%s | %d | %d" % (n.desc, *n.at) for n in clear if n.pressable and n.desc.startswith(("Save. ", "Save state. "))]
    elif what == "size":
        tops = [n for n in nodes if n.parent is None]
        if tops:
            a, b, c, d = max(tops, key=lambda n: (n.box[2] - n.box[0]) * (n.box[3] - n.box[1])).box
            out = ["%d %d" % (c - a, d - b)]
    else:
        sys.exit("ui.py: no such reading: " + what)
    sys.stdout.buffer.write(("\n".join(o for o in out if o) + ("\n" if any(out) else "")).encode("utf-8", "replace"))


if __name__ == "__main__":
    main()
