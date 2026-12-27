# How each requirement is built

Notes for whoever changes the code. [REQUIREMENTS.md](REQUIREMENTS.md) says what the app
has to do, and wins where the two differ. This file says how it is done, and why that
way.

## The model of a save: four variables

Everything this file says about saves rests on one model.

A save is a unit that an emulator keeps. Four variables describe it.

| Variable | What it says | How it is expressed | Part of the save's identity |
| --- | --- | --- | --- |
| Emulator | Which emulator family reads it | The family | Yes |
| Game | Which games it is for: none, one or several | Each game file's signature (PR-MATCH-1) | Yes |
| Unit | Which piece it is | The whole file or folder, or one entry on a shared card | Yes |
| Location | Where that piece sits on this device | A path | No: it belongs to one device |

**The law.** A save is identified by its emulator, its unit and the games it is for.
Its location only says where to find it on one device. No single variable has to be
unique; the three together are.

**What follows from it.**

- A game is its file, known by its signature and never by its name (PR-MATCH-1). The same
  file on two devices is the same game, whatever it is called and wherever it sits.
- A save belongs to the game its emulator made it for (PR-MATCH-2), and a game has one
  save in each emulator (PR-MATCH-3). Saves of two emulators never meet.
- Location is never identity. A folder can be moved, renamed or chosen anew and the
  save is still the same save; whose a folder is comes from evidence, never from where
  it sits (PR-FIND-1, PR-FIND-2, PR-FIND-3).
- One game's entry on a shared memory card is a unit of its own (PR-CARD-1).

**How each variable is filled in today.**

| Variable | Filled in by |
| --- | --- |
| Emulator | The list of supported emulators |
| Game | What the save itself says (a code inside it, or its name), leading to a game file on the device; that file's signature then decides |
| Unit | What is written down for each emulator about the shape of its saves |
| Location | Evidence, in one decision (`Engine.ownerOf`): the emulator's own app storage, RetroArch's settings, what Android says the emulator may write, a folder it was seen saving in |

**On the server.** A save hangs under the server's own number for its game. The
server's copy carries no label of its own: each device works out which of its games a
save is for, from its own record and the signature of its own file.

## PR-SETUP-1 Setup asks for three things and ends with the truth

**A server is needed.** PixelRelay syncs through the user's own server. There is no mode
that works without one: setup does not finish until a server is connected.

**Setup.** Setup is the same on a first device and an added one: welcome, the server,
access, the games folder, and Ready. Access has two groups: Required (Files and
Background, each with its reason on the row before Android's own screen opens) and
Recommended, which does not hold Next back. The games folder is looked for as soon as
files can be read, and its page is passed over, forwards and backwards, when a folder is
known; the counter then has four steps (`SetupFlow`). Ready starts the first look and
says three things (`Ready`): the server's games, this device's games with those the
server lacks in the gray of that mark, and each emulator in one of four lines (Saves
found, Starts at its first save, Needs Unlock, Not reachable), with no mark and no count.
Unlock is offered there only, beside the first emulator that needs it, and can be passed
over. A save that needs a decision is not on it: the home page asks, right after. On each
page the controller starts on the one thing to press next. A pairing code that was
refused or ran out is said, and a new one is asked for only by its button. Setup asks
nothing about emulators, picks no saves folder and shows no plan. It ends on the status
page.

## PR-SETUP-2 Unlock opens every locked emulator at once

**The gate.** Emulators that keep saves in app storage are named behind one Unlock while
the device is locked. Unlocking is optional and opens all of them at once. Setup and the
home page name the emulators that wait for it. When it is done the user is back where
they came from, which shows what was opened. Each step that is done in Android's
settings opens them at the line to press. Android opens no further than that line, so
the two presses there are two rows of the unlock page, read before the app is left:
Open Wireless debugging, which has the button, and Pair device with pairing code, which
is pressed there. The notification names both, in order.

**App storage is reached through the unlock.** A folder inside an emulator's own app
storage is read and written through the unlock, for every emulator alike, RetroArch
included.

## PR-SETUP-3 The server's games come from the PC

**The server's games come from the PC.** A server is filled from the PC: the games are
copied in bulk into its games folder, one folder per console, and the server scans them.
That is what RomM recommends, and it is the only way that suits a large library.
PixelRelay does not stand in for it, and does not show the server's own pages inside the
app: Settings has Website, which opens them in the device's browser. Setup's last page
counts them: the server's games, this device's, and how many of those the server lacks,
with one sentence on what to do. No folder of the server is named, and the app does not
ask the server to scan. A game only on this device is not
uploaded by the app: it is added to the server on the PC (PR-GAME-3). A game copied to the
server from a file with other contents than the one on a device is a different game, and
their saves do not meet; the README says so. Two devices need no first sync between
them: each settles its own saves, and a save that differs from the server's is asked
about on its own (PR-SYNC-1).

## PR-SETUP-4 A server can be set up without knowing how

**The server comes back after a restart.** The helper that sets a server up on a Windows
PC asks once whether the server should start when the user signs in to Windows, and then
sees to it itself: it does not rely on Docker Desktop's own setting. Run that way, or
run again by hand, the helper only starts the server: it asks nothing, installs nothing
and changes nothing of the server's. Docker Desktop is found wherever it was installed.
The server still needs someone to sign in to Windows.

**RomM's own setup makes the console folders.** RomM asks which consoles a new server is
for and makes their folders, and its guide says how games are laid out in them. The
helper and the README leave that to RomM and point to it: the helper makes no console
folder, and never moves, copies or sorts a game. The helper ends with what is left for
the user to do, in order: the account and the consoles, the games, the handheld. The
README has the same steps.

## PR-SETUP-5 Another server gets everything

This document has no notes of its own for this requirement.

## PR-FIND-1 An emulator is found by itself

**The app works out where saves are, from what emulators do.** Nobody is asked where an
emulator keeps its saves. The app looks for them itself, in each emulator's own storage
and where the games are kept, and goes by that emulator's own way of keeping saves. A
folder found by looking is taken; a save the emulator is then seen to write settles it
(PR-FIND-2). Besides saves, the one app whose settings it reads is RetroArch: which folders
it saves to (PR-FIND-2), how it sorts its saves, and what was played with which core
(PR-FIND-3). That is a record, not a guess: where it says nothing, nothing is made up.

**An emulator is added by finding its saves.** An installed emulator the app can look
after is added by itself as soon as its saves are found. There is nothing to tick and no
folder to pick. Until its saves are found it is shown as waiting for its first save, and
nothing is asked. One the user turned off stays off.

**Pointing at a place is the way out.** Where the app cannot find an emulator's saves
because they are kept somewhere it does not look, a place can be pointed at in that
emulator's settings. Any level above the saves will do: the app looks below it. Every
place, and RetroArch's save states folder, is picked in PixelRelay's own browser, locked
or not. The browser opens ordinary storage always, and app storage once the device is
unlocked. Android's own picker is not used for saves. The browser shows the way walked
as steps, and sets the folder stood in apart from the folders inside it, by look and not
in words. A folder says how many saves are in it, however far down, so the numbers lead
to the right one; the one stood in counts only what it would itself be looked after
with.

**Where the app looks, and when.** The app looks for an emulator's saves in the
emulator's own app storage, on the device and on each card, and in the places where the
games are kept. The rest of the storage is searched only after a use that left no new
save where one was expected (PR-FIND-2). It tells an emulator's saves by that emulator's
own way of keeping them, the same one they are synced by. It looks when a server is
connected, when an emulator is newly installed, when Unlock is done and when the games
folders change; after that only right after an emulator that is waiting, or whose folder
got no new save, has been used. Never on a timer. A look that could not read what it
needed does not count as one. Saves found in one folder: that is the folder. In more
than one: none is chosen and nobody is asked; the one the emulator is next seen to write
in is the one, unless one of them is the folder the emulator made. None: the emulator is
known by the folders it made, or waits for its first save. RetroArch's folder is the one
in its own settings (PR-FIND-2). Where an emulator files other things in folders named as its
saves are, what it keeps beside a save and nothing else tells the two apart.

**Every folder below the saves folder is looked in.** Every folder below an emulator's
saves folder is found afresh on each look, so a folder that appears later (a new core, a
new system) is picked up by itself.

**What is waiting is shown, never asked.** An installed emulator the app can look after
whose saves have not been found is shown on the status page (PR-SCREEN-5) as waiting: its
tile says "Save once to start", dimmed and without a mark. It is not asked about, and
there is nothing to set up. One turned off says Off (PR-FIND-6).

**An emulator is known before its first save.** A new device gets a game's save and its
save states before the game is first played. An emulator's saves folder is known as soon
as the emulator has made it, which it does the first time it is opened: by the folders
it makes, in its own app storage or wherever the user keeps them. One that saves beside
its games is known by where its games are, and is trusted once it is seen to save there.
The folder for save states is made if it is not there yet, and so is the memory card of
a PS2 emulator that has started no game. An emulator opened for the first time is looked
at while it is open. Where it could be more than one folder, the one it writes in as it
is opened is the one, be it only its log; where that does not tell, it waits for its
first save, and Disko says that the server has a save for the game being played.

## PR-FIND-2 A game's save is followed to where its emulator writes it

**A folder is changed by a save.** When an emulator is seen to save a game in another
folder than the one held for it, that folder is that game's from then on; its other
games stay where they are. A folder counts as the emulator's once it was seen to save
there. Nothing recorded about the old folder is held against the new one, a different
save there is a conflict (PR-SAFE-2), and no other emulator is touched. A place pointed at
by hand (PR-FIND-1) is taken the same way. Nothing waits for a plan.

**A folder changed inside an emulator is followed.** When an emulator was used and no
new save of the game played appeared where it is known, the app looks again where it
looks first (PR-FIND-1), then on the rest of the device's storage, for saves of that
emulator written while it was open. One found in another folder is followed there. None
found says nothing new: people often play without saving (PR-FIND-7).

**RetroArch's folders are the ones in its own settings.** RetroArch writes down where it
saves, and that is read on every pass, for its saves and its save states. When it names
another folder that is there, the app moves to it by itself, without a plan or a
question, and says so afterward: from where, to where, and why. Nothing recorded about
the old folder is held against the new one, so a different save there is asked about and
an empty folder is filled. When the folder it names is not there, or settings that were
read before cannot be read any more, RetroArch alone waits, keeps the folder it had, and
that is said. No usual folder is ever tried in its place. Settings that were never
readable here, or that name no folder, leave the folder that is held. Where they say
that each save is kept beside its game, the games folders are the place, and only files
of RetroArch's own ending (`.srm`) are its saves there. RetroArch sorts them there as it
does anywhere, by the games folder's name and by the core, starting from the game's own
folder. A folder another emulator saves in is that emulator's, beside the games too.
Save states kept beside the games are not found yet.

**A save is followed where its emulator writes it, game by game.** An emulator does not
have one saves folder: some choose a place for each game, and may choose another for the
same game later. So the file a game uses is the one its emulator was last seen to write,
for that game alone. A folder counts as an emulator's once it was seen to save there;
its other games stay where they are. What it wrote is seen by comparing its files as it
is opened and as it is left, not by their dates alone, as some date a save back; and
once more half a minute later when nothing was seen, as some write it out only then. One
that holds nothing is no save, and is never set against one that does. A save that turns
up in another folder is a save of its own, whatever its time says: never the next
version of the one known. With the same content there is nothing to ask; with other
content it is a conflict (PR-SAFE-2), and the earlier file is left as it is. Where the two
were one and the same as the emulator was opened, as when saves were copied to a new
folder, the one it writes goes on from the other, and nothing is asked. A game's save is
kept the same in every folder its emulator was seen to save in, so that whichever it
opens is the right one. Only a copy the app knows is ever replaced by this, and never
while the emulator is open. An emulator that lets no new file be made in its folder has
to make it: the save waits for that game alone, is put in once the file is there and the
emulator is closed, and holds up no other game.

## PR-FIND-3 A save lands where the emulator will open it

**A save comes down where this device will open it.** RetroArch keeps a list of what was
played with which core, and each core can have its own folder. A save is put in the
folder RetroArch last played that game from on this device; for a game not played here,
in the folder it last used for that system; and when its list says neither, in the one
folder this device has for that system, else in the folder the save came from, which is
made if it is not there. A save already on the device goes the same way: it is copied,
and the file it was copied from stays. Of two games by one name on this device, a save
is the one's that the folder it is in tells, or that was seen to be played; where
neither tells, it is left alone. A save that is gone from where it was is missing, also
when old copies of it are left in other cores' folders. Nothing is said about any of
this. An emulator with one place for each save has nothing to choose between.

## PR-FIND-4 An emulator works fully, or it is "Soon"

**One rule for every emulator.** How an emulator is added, where its saves are, and how
they sync follows the same rules for every emulator. Where a rule differs, the
difference is about the kind of save (a save file, a shared memory card), never about
which emulator it is.

**Two states only.** An emulator either works or is "Soon". It shows as working only
after a real save has been through it on a real device. Emulators that are "Soon" have
no card.

**A design is for every supported emulator, or it is not built.** PixelRelay is released
with every emulator it lists as supported. A change to how saves are found, followed or
shown is built only once there is a path for each of them, and is then tested on each of
them. One emulator without a path holds the change back, unless the project's owner
accepts the gap for that emulator; it is then written in the table of emulators.

**Each emulator says which game files it is checked with.** An emulator is never called
supported as a whole. Its page in the app and its line in the README name the kinds of
game file a save can be tied to its game from: "Any" where a save is named after its
game, else the kinds the game's code can be read out of. The two are one list, kept in
the app.

**Switch is "Soon".** A Switch save is filed under its game's title number, and most
Switch game files give that number only with console keys, which the app does not carry.
An emulator works for every game file of its system or it is "Soon", so Eden and its
family are "Soon". One that was added before is no longer looked after; its saves and
what the server holds stay as they are. Peanuts Native is held to the same rule and
meets it: the only game file it plays from is the `.nup` it makes itself, and every
`.nup` gives the number.

**The list of emulators follows the Obtainium Emulation Pack.** PixelRelay recognizes
every emulator in the [Obtainium Emulation
Pack](https://github.com/RJNY/Obtainium-Emulation-Pack). `python
android/qa/emulator-list.py` says what the pack has that the list does not, and
`--write` adds it. Recognizing is not supporting: a new one is "Soon" until a real save
has been through it. One that was taken out on purpose is named in that script and is
not added again: Flycast. The app takes a list from outside only when it is
newer than its own, so an older one does not bring back what was taken out.

## PR-FIND-5 Two versions of one emulator share a save

**Versions of one emulator share its saves.** An emulator and its forks keep saves the
same way, each in a folder of its own. Each one that is installed is its own tile, added
when its saves are found like any emulator (PR-FIND-1). Of two versions of RetroArch, or of
one PS2 emulator, only one is looked after for now.
ARMSX2 and NetherSX2 are two emulators, not two versions of one. Versions share one
save for each game: on one device and across devices, a save made in one is put in the
others, by the same rules as between two devices (PR-SAFE-3, PR-SAFE-2, PR-SYNC-2). Which apps
are versions of which emulator is in the list of emulators (PR-FIND-4). That list is data:
a new fork needs a line in it, and no new version of the app.

## PR-FIND-6 One switch turns an emulator off

**Turning an emulator off touches nothing of its own.** An emulator's settings begin
with one switch, Sync. Off, the app stops looking after it: its folder and its saves are
left exactly as they are, its saves leave every list at once, and its tile says Off. On
again, it goes on in the folder it had. There is no second way to stop one emulator.

## PR-FIND-7 A change inside an emulator does not go unnoticed

**All is well only when a save was seen.** When an emulator was opened and left, and no
save in its folder has changed since it was opened, its page says those two facts in
place of "All good here": when it was opened, and when the last save was. That alone
asks nothing: people often play without saving. After five openings in a row without a
new save, each at least 12 hours after the one counted before it, it is flagged: the
facts are lit, Disko says to check the save folder, and he says it once on the home
page, until it is looked at. Openings closer together count as one. Why is not claimed,
as it cannot be known. Nothing is stopped, changed or popped up, and any new save, or
another folder, starts the count again from nothing. Both numbers can be changed under
Developer tools, where the usual ones are shown beside them. Without usage access only
the last save is said. The same for every emulator; RetroArch, while its folder is
followed (PR-FIND-2), needs none of it.

## PR-MATCH-1 A game is known by its signature, never by its name

**Games are listed from the folders the user gives.** The games on a device are the
files in its games folders. A save or a save state kept beside a game is not a game:
whatever name the app knows one by, it does not list.

**What a signature is.** A file is the same game as one on the server when its contents
are the same (`Signature.kt`). The server says the size and the md5 of each file it
holds. A file of the same size is read here and compared with that. Reading a large one
takes minutes, so five parts of it, 64 KB each and spread over the file, are first
compared with the same parts of the server's: that is the short signature, and it is
enough to begin. The whole of the file is read afterward, in the background, and wins if
it disagrees; no save is moved between the two games then. For a `.zip` or a `.7z` the
server's md5 is of the game inside, so such a file is compared with the server's own,
part by part. For a `.chd` it is of the file itself.

**When it is made.** Only when it is needed: when a game first has a save, and before a
game is removed or sent. There is no pass over the whole library. A game that was fetched
or sent by the app is tied by that transfer, and nothing is compared. What was found is
kept with the file's size and time, and found again when either has changed.

**What a page shows before that.** A list of games with nothing compared yet pairs files
with the server's by size and name, and marks nothing on the strength of it: no save is
sent, fetched or shown by a pair made that way, and no game is removed by it.

## PR-MATCH-2 A save belongs to the game its emulator made it for

**From the save to the game, and never by the save's own name on the server.** An
emulator says which of the games on this device a save is of, in its own way: the name of
the game's file, or a code from inside the game. That file's signature says which of the
server's games it is, and the save is filed under that one (`GamesHere.kt`). So one game
may have another file name on every device, and two games of one name never share a save.
A save arriving is given the name this device's own file has.

**A file put in another's place.** When another game's file takes the name of the one
before it, the save lying there is still the earlier game's until the emulator writes it
again. A record made before signatures were kept is taken to be of the file that is here.

**An emulator inside RetroArch is handled by that emulator's rule.** Most RetroArch
cores write one file per game, named after the game, and need nothing of their own:
PR-FIND-1 covers every one of them, known or not. A core that is a whole emulator packed
inside RetroArch keeps that emulator's own folders instead. Its saves are handled by the
same rule as the standalone emulator, in the folder the core made inside RetroArch's
saves folder. Like any emulator, such a core is supported only after a real save has
been through it (PR-FIND-4). Today that is the PSP and the GameCube cores.

## PR-MATCH-3 A game has one save in each emulator

**A game has one save in each emulator.** RetroArch is one emulator, whichever core
plays the game. The save that counts is the one in the folder RetroArch plays the game
from. Any other file of that game's, such as a copy the user made, is left exactly as it
is: not sent, not written, not asked about. The same game in two emulators is two saves,
each with its own history, and neither is merged into the other. Versions of one
emulator are not two emulators (PR-FIND-5).

**What is kept beside a save goes with it.** Some cores keep a second file beside a
game's save and read the two together: a Game Boy cartridge's clock (`.rtc`). It is not
a save, has no history and is never asked about. It is sent when its save is sent and
arrives when its save arrives, so two devices never send theirs back and forth. One that
could not be sent is tried again. Besides that it moves only to a save that is here
without it.

## PR-MATCH-4 Only the games on the device count

**A save arrives only for a game that is here.** A save is brought to a device only when
that game's file is on the device.

**When the games cannot be read, nothing is concluded.** While a games folder cannot be
reached, such as on a card that is out, a game that is not seen is not taken to be gone:
no save arrives, and none is put away.

**Removing a game leaves its save alone.** Removing or moving the game raises no decision.
The save file stays where it is, and how it stands is not shown. What was played before
the game went is still sent; a newer save from elsewhere arrives once the game is back.

**A save that never had a game here is passed over.** What it holds is noted once, so that
the app can tell when it is written again: then somebody plays its game here, from a
folder the app does not know, and that is said.

## PR-SYNC-1 Saves sync by themselves

**Sync needs no one.** Sync is automatic. Nothing is confirmed, and the user is asked
only about a conflict (PR-SAFE-2) and a save that looks wrong (PR-SAFE-3).

**What is looked after is synced, all of it.** Once an emulator's saves are found, every
game's save there is the same on every device you own. That is the whole of what the app
does. There is no choice per game: no save in a looked-after folder is skipped, kept off
a device, or kept off the server. An emulator that is not to be synced is turned off
(PR-FIND-6). Pause, in the notification, stops everything for a while; it does not set
anything apart. A save missing on a device comes back by itself (PR-SAFE-4).

**There is no plan: saves move from the first look.** Once a server is connected, saves
sync from the first look, with nothing to look over first. A game whose save here and on
the server differ, and neither came from the other, is a conflict for the user (PR-SAFE-2),
asked about on its own; nothing is overwritten. So a save made on a new device, in a
game the server already has a different save for, is never an upload over the server's.

## PR-SYNC-2 A save follows you in seconds

**A save being written is left alone.**

**A newer save waits only while its emulator is on screen.** A save file is put in place
as soon as its emulator is not the app on screen. If a game left open in the background
then saves over it, that is a conflict and both are kept. It is one only when the
emulator was running as the save was put in place and has not been closed since, and the
game was not started since: any other has opened the new save, and what it writes goes
on from it.

**A save follows you in seconds.** From leaving a game to its save being on the server:
under five seconds. How: a look can be for one emulator alone. The service watches each
emulator's folders apart, so a write says whose it is; the emulator that leaves the screen
is known by its app. That look uses the games the last whole look listed, goes through
that emulator's saves and no other's, and every other emulator keeps what was last found
of it. A save needs one second of quiet once its emulator has left the screen, two while
it is still on it. The device that sent it tells the others on the network which
emulator's save went, and they look at that one alone, at once. A whole look is still
made at the start, when the screen comes on, when the network or the server's list
changes, and on the slow timer. Measured on two handhelds: see docs/TEST-PLAN.md, PR-SYNC-2.
Not counted: the time a save waits for its emulator to leave the screen there, or a
memory card for its emulator to close. Devices on the same network tell each other at
once. One that was not told, because it is on another network or the message was lost,
sees it by looking at the server's list while its screen is on. A save written as its
emulator closes is a moment old when it is first looked at: it is looked at again in
seconds, not after the wait for a save whose emulator is still open. A save written
while its emulator stays open goes in seconds too: a player may never close it. Once
such a save has been read, its next change within ten minutes waits until it has been
left alone for a minute, so a game that writes all the time does not fill the history
with itself. A memory card always has the minute while its emulator is open, as it is
written in pieces.

## PR-SYNC-3 A save made just before sleep still goes

**A save made just before sleep goes before the device sleeps.** A handheld is put to
sleep with the game open, often right after saving. The device is kept awake for the
seconds it takes to look and to send, then let go: at most two minutes, and not at all
when no emulator is open and nothing is waiting. While the screen is off an emulator
left open counts as left, so no save waits the minute it would wait in play (PR-SYNC-2).
Save states go the same way. Without the server or a network the save goes on waking.

## PR-SYNC-4 Away from the server, nothing is lost and it is said

**Away from the server, the app says so in seconds.** A server that cannot be reached is
found out in seconds, once, and the pass ends saying "Offline". It does not wait on each
thing it would have asked.

## PR-SYNC-5 "Synced" is only said when it is true

**A check mark is earned: by finding the saves, or by seeing one written.** An
emulator's folder is trusted when the app found that emulator's saves in that one folder
by looking (PR-FIND-1), when it saw the emulator write a save there, or, for RetroArch,
when its own settings name it (PR-FIND-2). A place pointed at by hand (PR-FIND-1), and a
folder among several, is trusted only once a save is seen written there. Nothing is
called synced, on a tile, a game or in Disko's words, while its emulator's folder is not
trusted and its emulator was not seen to write that save (PR-FIND-2). What is known is said
instead: when the save was last written.

**Disko calls a save safe only when it was looked for.** Android tells the app at once
of a save in an ordinary folder. It cannot for one in an emulator's own app storage, so
the emulator that is open is asked about every few seconds whether it has written a save
or a save state: it alone, and only for the times of its files. A new save turns Disko
to on its way at once, until a look has sent it. Where the folder cannot be reached, he
says that the saves cannot be checked, and calls nothing safe.

## PR-SYNC-6 The app is light, and the user goes first

**One look asks for each thing once.** Looking after every emulator takes one list of
the server's games, one of its saves and one of its save states. Each is asked for once
in a look, however many emulators there are, and again only after this app has changed
something on the server. So a look costs the battery and the server the same with ten
emulators as with one. A quiet look, with nothing to move, is over within a few seconds.

**What a person presses goes first.** A press that changes a save, such as Restore or an
answer to a save conflict, does not wait for the app's own looking. A look that is under
way stops before the next emulator, what was pressed is done, and the look begins again
from the start, with fresh lists. It is the same for every emulator.

**Syncing is said while a save moves.** A look that finds nothing to do is not a sync
and is not shown: no words, no arrow, no working Disko. They appear from the moment a
save or a save state goes up or comes down, until that look ends, and when the user has
pressed Sync. The start of the app is one look, not two.

## PR-SYNC-7 It keeps running

**An app you almost never open.** PixelRelay works in the background. What it needs to
do its job, it does without the user opening it. The app itself is for checking, for
moving games on purpose, and for the rare decision. Its face is Disko when an emulator
opens (PR-DISKO-1).

**Closing the app does not stop it.** Taking PixelRelay off the recent apps screen
clears its card and nothing else: saves go on syncing and Disko goes on answering. Some
makers' launchers force-stop an app that is closed there, and Android then lets nothing
of it run until it is opened by hand. Such a launcher keeps the maker's own list of apps
it leaves alone, and an unlocked device has PixelRelay put on it. Whatever else is on
that list stays. Until then Settings says that closing the app stops sync there, with
Unlock beside it; on every other device nothing is said. Giving up the unlock takes PixelRelay off it again. "Force stop" in
Android's own settings is the user's word and is obeyed.

## PR-SAFE-1 No save is overwritten without a copy

**Nothing is lost.** A save is never overwritten without a copy being kept first, on the
device and on the server. When two saves disagree and the app cannot tell which is
progress, it asks. The last five versions of each save are kept on the device, or more
when the user chose more in Settings.

**Whatever is done to the folders, nothing is lost.** Folders are the user's to rename,
swap, copy, empty and move. Whatever they do, a sync never destroys a save, never puts
one game's save in another game's file, and never stops working.

**A save arrives whole.** A save made of several files is put in place whole. If that is
stopped halfway, it is finished before the folder is read again, so a half-placed save
is never taken for the user's own and sent.

## PR-SAFE-2 In a conflict the user chooses

**Two changed saves are a conflict, and the user chooses.** A file that this server has
already had from this device is not a changed one, also when it is found in a folder
gone back to: the server's newer save is put in its place, and the old one stays in
history.

## PR-SAFE-3 A save that looks wrong is held

**A save that looks wrong is held.** A save that went back to an earlier version, was
wiped, or was replaced by a new game is held and the user is asked. So is one of several
files that lost some of them while the rest are as they were: a game that saves writes
something. Ordinary progress is never held. Empty space at the end of a save is not part
of it: an emulator may write the same save with it while a game runs and without it when
the game is closed, and the two are one save, not a change, not a conflict and not a
smaller save. A new game is told by how much of the save changed, and only where that
can be read: a save whose contents move along when a value gets longer is compared by
its contents and not by their place, and an encrypted or compressed one, which changes
throughout whenever it is written, is not judged this way at all. Every version is kept
in either case.

## PR-SAFE-4 PixelRelay never deletes a save

**Nothing in the app deletes a save.** There is no button for it and no code behind one,
on the device or toward the server. A save that is missing while its game is here is put
back: the server's, or where the server has none, the last version kept on the device,
which is then sent again. It waits for the emulator to be closed and for the server to be
reached, as every arriving save does.

**A missing folder is never taken for deleted saves.** A folder or a card that is not
there is waited for, and said. One that is there and is empty is like a new one: every
game here gets its save again. Nor is an answer from the server that is not a list taken for an empty server.

## PR-SAFE-5 An earlier save can be put back

**Earlier saves can be put back.** The save that is replaced is kept first, so a restore
can itself be undone. A restore that could not be done says why, and is never shown as
done.

## PR-SAFE-6 One emulator's trouble stops no other

**One emulator's trouble does not stop the others.**

## PR-CARD-1 One game moves, the rest of the card is untouched

**The cards are the card files in the emulator's folder.**

**One game is moved, the rest of the card is untouched.**

**A card the emulator has not formatted yet can take a save.**

## PR-CARD-2 Saves on a card are as safe as any other

**One game on a card is one save.** Every protection of a save in a file holds for it: the
copy of what is replaced is kept in that game's own history first, a save that went back,
was wiped or lost a part is held, one that is missing is put back, and a card that lost
every save at once is waited for (`CardSync.kt`). Two kinds of file of one disc have one
place on the card. The save there belongs to the file that is on this device.

## PR-CARD-3 A card is replaced only while its emulator is closed

**A memory card waits until its emulator is closed.** A running emulator keeps the card
file open, so the card is only replaced when the emulator's process is gone. The first
card made for an emulator that has none is the one case with nothing to wait for.

## PR-STATE-1 The newest save state wins

**Newest wins, nothing is asked.** The newest save state of a slot wins on every device.
A state travels as fast as a save does (PR-SYNC-2): it goes when the emulator is left,
other devices are told, and one that was not told notices. Only the core that made a
state can open it, so another core's is never put over it. A state deleted on a device
stays deleted there; a newer one made in that slot on another device is a new state, and
arrives.

## PR-STATE-2 Every emulator's save states are synced

**Save states of other emulators.** The states of every emulator the app looks after are
synced, as its saves are. Its states folder is not asked for: an emulator keeps it
beside its saves folder, so the one says where the other is. The second folder row on
its page shows it, and there it can be changed or taken away; nothing else is disturbed.
Its states follow PR-STATE-1. A state is tied to its game by the code in its name, and is
put on another device under the name the emulator there reads. Two emulators that name
their states alike keep them apart on the server, because neither opens the other's. The
copies an emulator keeps for its own use (a backup, an undo) are not states and stay
where they are. A game with states only, which the server lacks, is not on the server
like one with a save (PR-GAME-3): its states stay on the device.
What has been through a real device, and what has not, is said in the README. Peanuts
Native has no save states, so there are none to sync.

## PR-GAME-1 Games are the files in the games folders

**Games folders are looked for, and the user can add or scan again.** A folder the user
adds always counts, also while the app is still looking. Scan looks for new folders and
reads the ones there are again, so a game put in or taken out since is seen at once, and
the page says "Updated" beside the button. It says "Nothing new" only when that is so.

**A downloaded game goes where games of its system are.** The user names one main
folder, and the app finds the system's folder in it: the same for every front end and
emulator, and none is asked for. It is the folder that holds this system's games,
however its name is written: short (`gba`), in full (`Game Boy Advance`), with its maker
(`Nintendo - Game Boy Advance`), whatever the capitals, spaces and dashes. No front end
is named or treated apart, so one nobody has heard of works the same. When several
folders do, the one with the most; when none does, the one with the common name. Only
when there is no folder for the system is one made, under the short name in widest use
(`gc`, not `ngc`). A device with no games is a normal start, not a fault. System folders
made ahead by a front end are found while they are still empty: three or more of them
side by side, with nothing in them but lists and notes, and only when no games were
found at all. With no folder at all, a new one is offered on each storage with its free
space, the card first.

**A folder that names no system.** Games are also kept in folders of the user's own
naming ("Pokemon"), or straight in the games folder. There a file is a game when its
ending can only be one system's (`.gba`, `.nds`); one that several systems share
(`.iso`, `.chd`) says nothing, and the file is left out. A `.zip` is looked into, and the
one file in it decides. A download never goes
to such a folder.

**A game is a file its emulators open.** Each system has a list of the kinds of file its
emulators open, and only those are games, here and on the server. Any other file in the
folder is not one. A playlist or a disc sheet is read through to its first disc to learn
which game it is, so its saves are found as a single disc's are. A compressed disc
(`.chd`, `.cso`) says which game it is as a plain one does, for every emulator that
opens it, and only the few parts asked for are unpacked. One that could not be read is
read again once the app has learned more kinds. A playlist the app makes names discs and
nothing else. A file that holds several titles is one game, and the saves of all of them
are its save. PokeDaisy's saves are the files in its saves folder, and not what is below
it. When it was seen to save in a folder for each game, each of those folders counts the
same way.

## PR-GAME-2 A game of several files is one game

**A game of several files is one game.** A game is its entry file and every file the
entry names: a playlist (`.m3u`) names its discs, and a disc sheet (`.cue`, `.gdi`)
names its tracks. The whole set is listed, fetched and removed as one game, and is kept in
one folder on the server. Nothing is taken for part of a game because of its name: discs
that no playlist names are separate games. A playlist whose discs the server already
lists as games of their own is shown disc by disc, as the server has it. A game may have
a folder of its own on the server, of the same name, also when it is one file: it is
fetched as that folder, its files under their own names.

## PR-GAME-3 The app does not upload games

**The server is filled on the PC, and the app sends it no game.** Uploading from a
handheld was removed: a server is set up once, from the PC (PR-SETUP-3). The
app has no code
that sends a game, and when it pairs it does not ask the server for the right to add or
change one. It asks to read games, to read and write saves and save states, to manage
this device, and to have the server scan its games folder.

**A game already on the device is not downloaded again.** A game is known by what is in
its file (PR-MATCH-1). Once the server has the same file, under any name, the game here is
tied to it at the next look and its save syncs, with nothing downloaded, nothing deleted
and nothing asked.

**A game the server lacks stays as it is.** Its saves and save states are kept on the
device with their earlier versions, are not sent, and are never called synced. That is
a fact and not a warning: the game and its emulator carry the struck-through cloud
(PR-SCREEN-3), the emulator's card says how many games are not on the server, nothing is
raised, and what Disko shows over it is in PR-DISKO-1. A save on a memory card is no
different: it is told by the code of the game's own disc. Games lists these games apart,
under "Not on server", with nothing to press, and says once that their saves stay on
this device until the game is added on the PC. No game is downloaded by itself.

**What an earlier version left is cleared.** The lists of games waiting to go up, the
pieces of uploads that were begun and the uploads that had failed are deleted once when
the app starts. The setting Upload played games is gone.

## PR-GAME-4 What was started is finished

**The queue.** Queue, on Games, is every download: what failed first, then what is
moving, then what waits. Each has Cancel, and one that failed has Retry. Cancel takes
that one game off and no other, with what came of it. One that failed stays until it is
tried again or canceled, and says why in plain words, never in the system's own: those
go to the log. Games can be added while others move. Pause holds them all.

**A download goes on from where it stopped.** A game asked for stays in the queue until
it is here, across a lost connection, a closed app and a restart, and is gone on with by
itself, over any connection. What has come of it is kept beside where it will be, under a name of
its own, and only the rest is fetched. It is a game here only once it is whole. Cancel
removes it and what came of it. One the server refuses, or that has no room, ends and
says why.

## PR-GAME-5 Games are moved on purpose in one place

**Games is where games are moved on purpose.** The page for moving games between this
device and the server is called Games, and is opened by name from the status page. It
has three tabs under the bar: Not on server, what only this device has, listed with
nothing to press (PR-GAME-3); Download, what only the server has; Remove, what both have
(PR-GAME-6). Beside them is the room left on this
device. A system is a card; opening it shows its games, on Download and Remove with a
box for each and one for all, and what can be done with them once one is ticked. The bar has Search, Sort (name,
size, last played) and Queue (PR-GAME-4). Search looks through what the open tab lists, so
on Download it finds games that are only on the server; what it finds is ticked and
moved as anywhere on the page. A games folder is asked for on the page itself, and
only while there is none.

## PR-GAME-6 A game is removed only when the server holds the same one

**A game can be removed from this device.** To make room, a game can be removed from
this device: on its own page, or ticked in Games. It is offered only for a game that is
also on the server. The app asks once, then asks the server again, and removes the game
only when the server holds every file of it with the same contents; otherwise it stays
and why is said. Only this device's copy goes. Its save stays here and goes on being
synced (PR-MATCH-4), nothing on the server is touched, and a file another game here also
needs is left.

## PR-DISKO-1 Disko is the save's status light

**Disko is the save's status light.** While an emulator is open, Disko is at the edge of
the screen. He goes when it is left, and he is never over the home screen or another
app. He does not pop up and says nothing by himself: he changes. Faded, the save is
safe. With a moving arrow, a save is on its way. With three gray dots, a save waits for
something that is no one's task, such as a server that cannot be reached. Two bars mean
that sync was turned off, and nothing else. He is there within a second or two of the
emulator opening, also while the app is still asking the server: he then has the gray
mark and says "Checking the server", as nothing may be called synced yet. Bright, with a
red mark, something needs the user. That stays until it is decided: a game writing its
save meanwhile does not turn it into an upload. While he is there the server is asked
every half minute, so that he never calls a save synced that another device has saved
over since.

The emulator is open while it is on the screen. Leaving it, or putting the device to
sleep, is leaving it, and coming back is opening it again: the game is still the one
being played for as long as the emulator was not closed.

What he shows is about the game being played, and about no other. Which game that is
comes from two things: the save the open emulator has written, which settles it, and
before that the game's file being read by itself. Many files read together are a list
being drawn, not a game, and only games the emulator can play count. As long as the game
is not known he speaks of the emulator: a newer save waiting for any of its games is
shown, as it has to be loaded before that game is started, and nothing else is. He gives
no counts, and says that a game is not on the server only of the game in hand.

Pressed, he shows the game, how its save stands, when it last synced, and one button
when there is something to do: "Restart" for a newer save or save state, "Review" for a
decision, "Open" for the game's page, "Resume" when sync is paused. A newer save is not
put in under an open emulator, and never by restarting it unasked: the button is called
"Restart" because that is what happens, and one press does it. The app closes the
emulator, fetches for that emulator alone and ahead of any other look, puts the save and
its save states in place, and opens the emulator again. A save that the emulator was
seen to write and that no look has seen yet is "Checking": nothing is said to be going
up before something is. A game that is not on the server has
the gray mark; pressed, he opens the game's page. A game whose file does not say which saves are its own (PR-FIND-4) has the
gray mark too: that no save was found then says nothing.

He can be moved along either side. At rest he is gray and see-through. Pushed to the
edge, only a thin outline of him stays, quiet over a game, and filled in red only when
something needs the user; the strip that takes a touch there is wider than the outline.
Touched or pulled, he is back, and he stays out until he is pushed away again. He never takes the controller. One
setting turns him off, and sync goes on either way. It works the same for every
emulator.

## PR-DISKO-2 Nothing else is put over other apps

**Trust is earned outside the app.** The app works in the background, and people are not
in it. That a save is safe is seen where they are: on Disko, while the emulator is still
open, seconds after the save was made (PR-SYNC-2, PR-DISKO-1). An arrow is shown up for a save
that goes and down for one that comes, and only what is done is called synced. The
notification names the last save that moved, and when. The icon in the status bar does
not change. The home page is for checking and for the rare decision.

**Nothing is shown over other apps.** Outside the app and an open emulator, the app
shows nothing on the screen but its notification: no pop-up, and no Disko. The
notification is a silent line, says when a save needs a decision, and opens the app. The
one other is said once for each emulator that starts syncing. Where the app may not
appear over others, what Disko would ask over an emulator is Android's own message, once
for each opening.

**An emulator that starts syncing is said once.** The moment the app first knows where
an emulator saves, it says so outside the app: a notification that stays. Activity
writes it down, and the next time the app is opened Disko says it once more. Once per
emulator, never per save.

## PR-DISKO-3 Inside the app he helps, and is not needed

**Disko helps; the screen does not need him.** Disko is at the top left of every page,
in the same place, and speaks only when there is something to say: a decision, something
happening now, or what the page needs. On the home pages his words take the place of the
app's name; on an inner page they stand after the page's name. They are never cut off,
and are gone when they no longer hold. Pressed, he goes to what he speaks of; silent, he
opens Activity. Every screen is still understood without reading him: what each thing is
and what to press is on the thing itself. One mascot per screen.

## PR-SCREEN-1 A newcomer understands every page

**A screen is read by someone who was told nothing.** A person works out what the app
does from what a screen offers. So every control traces to a rule here, and an option
offered for one thing is offered for its counterpart or for neither. A device check
passes only when the screen, looked at as a newcomer would, says what the rules say.

**A control does what its words say.** The words on a control are a promise. A control
that opens a page opens the page those words name: the page carries the same words at
its top, and holds exactly what they name, all of it and nothing else. A number beside
the words is how many things are on that page. Nothing is opened in place of what was
named, however close: an emulator's tile opens that emulator's page, never the list of
all games.
What a control counts and what its page lists are one list. Whether a path makes sense
to a person is still for a person to judge; this rule is the part of it a check can
hold.

## PR-SCREEN-2 Every page says the same, and it is so now

**What is not known yet is not said.** As the app opens it has yet to read the games and
the saves on the device, which takes a second or two. Until it has, an emulator's card
has its icon and its name and no mark, and a page of games is empty without a word: it
does not say that there are none, and shows no numbers. Once read, every card and mark
is right at once, not only after a look.

**Every screen says the same thing.** What the status page says, what an emulator's page
says, and what a card behind a button shows are worked out from the same facts at the
same moment. A save that was downloaded is as old as it was on the server: arriving is
not playing.

**A page says what is so now.** A game's page reads the device and the server as it
opens, and is not said to be missing before that was done. A game that has arrived is
here from that moment. When a game was last played, and in which emulator, comes from
playing: a save or a save state that arrived counts from when it was made, not from when
it came. A save that is gone together with its game is no decision: nothing is asked,
and it comes back with the game (PR-MATCH-4). The page stays with its game when that is
fetched, sent or removed, whatever its file is called on either side.

## PR-SCREEN-3 One mark says how a save stands

**A mark says how it stands, by shape and by color.** An emulator and a game carry the
same small mark, at the start of the line under their name and never on their picture.
There are four: a check in green for synced, two turning arrows in orange for on its
way, a cloud struck through in gray for a game that is not on the server, and an exclamation in red for a decision or a failure. What the user
has to do nothing about is never raised as if they had to. They differ by shape as well
as by color, and each stands out from the card it is on by at least 4.5 to 1. The mark
is not said again in words beside it: after it stand the system, or the emulator where a list has several, and when it
was last saved. A screen reader says the mark in words. The picture of a game that is
not on the server is dimmed. A card carries the worst of its games: a game and its
emulator are judged by one test and never disagree. An emulator waiting for its first
save, or off, carries none and is dimmed. Icons and marks are drawn in one modern set of
the app's own, rounded and filled; the retro look is for Disko, the headings and the
text.

## PR-SCREEN-4 Plain words, few of them

**One row, one button, two words at most.** Every emulator is shown by the same card (PR-SCREEN-6),
and every button in the app is at most two words.

**Words.** The server is called "server". The word "core" does not appear. No other
app's look is copied. Everything the app says is formal: plain, standard words, no
slang, nothing colloquial. The one exception is Disko, whose own speech is informal.
That is his character, and it is given to nothing else. It is said in as few words as
will do, and by what is seen before what is read: nobody stops to read a paragraph.
Every decision about a save is the same card, whatever is wrong. A decision has a
heading that names what is wrong, at most one short line, the things to choose between,
and buttons. The emulator whose save it is is shown by its icon, as a game can have a
save in several. What cannot be undone is said at the moment it is about to be done. And
it is logical: one look, in order, says what is asked and what each button does. A
button names what it does. One action has one word everywhere: Upload and Download for
anything that moves, Restore only for an earlier save, Continue for choosing which of
two saves to go on from, Review for opening what needs a decision. No word has two
meanings, and nothing is said twice on one card. A game is downloaded, never sent and
never synced; only saves sync. A label, a heading and a state are names, not
sentences ("Not on server", not "Going to your server"). Sentences are left to Disko, to
Activity, which is a log, and to the warning before something that cannot be undone. A
page about one thing names it, and so does every line about one game: "1 game downloaded"
does not say which. A label says what it is about ("Last save", "Game file"), and no
words lean on something said elsewhere ("the other one", "needs you").

## PR-SCREEN-5 Every page has the same frame

**A page keeps its shape.** A page has one structure, the same for every game and every
emulator: the same parts, in the same places, each said the same way. A game's page has
two. On the left the game: its picture, its system, when it was last played, how many
saves and how many save states it has, and what can be done with its file. On the right
the decision to make, if there is one, and under the heading Save history one history of
every save and every save state it has on this device and on the server, the save in use
first and then the newest. The page is one emulator's, the one it was opened from (its
route names the emulator; from a place that is no emulator's, the emulator of the save
shown, else the one that plays the system): the icon, the counts, the save in use and the
decision are that emulator's, and so are the rows (`historyFor`). Another emulator on
this device that has saved the same game is one dim line under the history, "Also saved
in" and its name, which opens the game's page for it; a line of saves that belongs to no
emulator here is neither listed nor counted. A mark stands by what it
is about: synced by the save in use, "Not on server" by the game's file, and a decision
by the decision, which names what is wrong ("Save conflict") before it asks. Nobody has
to press Disko to learn what the matter is. Each starts with the file's own name as its
emulator wrote it, because that is how a player knows a save for theirs. Under it: save
or save state, what made it, when, which device, and its size. The device is the one the
save was first seen from, and stays that one when the server lets go of its oldest copy
and another device's copy of the same save is left. The save in use says Current, and
the earlier ones have Restore, where this device can put them back. A name that is not
known until the save is downloaded is said as the server has it. The app ties a file to
the server's game itself (PR-MATCH-1), and does not ask which game a file is. The one part
that comes and goes is a decision the user has to make: it stands above the history,
seen without scrolling.

**An inner page is the home page's frame.** Every page opened from another has one bar,
of the height the sections' bar has, and under it nothing but its content. In the bar:
Disko, the way back and the page's name on the left; its tabs in the middle; its few
actions on the right. There is no second row of controls, no list down the side and no
scene beside the page: what was in one is a tab, an icon in the bar, or a card to open.
The page's name is always there: what Disko says stands after it, never in its place.
Cards are in pages swiped to left and right, as on the status page; a long list has its
letters along the foot. A setting is one line, pressed anywhere on it. LB and RB move
between the tabs in the bar, one step at a time and never round the end, and stand on
either side of them: where they are shown they work, and a page without tabs shows
neither. The tabs are in the middle, and give way sooner than the page's name is cut.
Setup alone keeps Disko's scene, a page at a time.

**The status page.** The app opens on the status page. What the user came for, the
emulators and the games, takes the screen; everything else is one slim bar along the
top, and Android's own bars are hidden. In the bar's middle are the app's five sections
as icons, Emulators, Recent, Games, Activity and Settings, the one on show with its
name, moved between with LB and RB or a touch; the bar and its sections are the same on
each of them. On its left is Disko beside the app's name; what he has to say takes the
name's place, so nothing on the page moves, and pressing him opens it. What a section
adds on the right never reaches the sections or their LB and RB: at most three buttons.
On its right are Search and Sync, two arrows in a circle, lit while something moves. How
things stand is on the cards and with Disko, not on that button. Emulators is one card
per installed emulator the app can look after, those that need the user first; every
other card keeps its place, whatever its saves are doing. Recent is the last games
played. Both are pages of one grid of the same card (PR-SCREEN-6), swiped to left and
right. No page the app opens on is a list of every game.

**Inside an emulator.** An emulator's page has two tabs in its bar. Played is every game
with a save or a save state, what needs the user first and then the last played first.
All games is every game it can open, A to Z, with the letters along the foot; one never
played shows its system and no mark. Each is the one card: its cover, its name, and
under it its mark, its system and when it was last saved. The page opens on Played.
There is no button to sync them all, because they sync by themselves (PR-SYNC-1). Search
and Settings are icons in the bar. Turned off in its settings (PR-FIND-6), its page closes.

**Activity.** Activity is what the app did, by day, newest first. A line about a game is
its picture, its short name, one or two words and the time, and opens that game; a
problem also says why, in the app's words and never the system's. The same thing said
several times on end is one line with how often. It can be narrowed to problems, saves
or games. Sizes, file names and exact times are in the logs that can be shared, not
here. A save state is a line of its game as a save is.

**The devices are listed.** The Server page lists every device that has sent a save, and
when each last did, by what the server says of the saves it holds. RomM names another
device only in the history of a save, and most saves have none: a name seen there once
is remembered, and until then it is "Another device".

## PR-SCREEN-6 One look

**One look.** Every page is drawn the same way: a dark, warm page with an orange glow
behind it and nothing else, no lines or pattern; panels that are flat and
straight-edged, standing off the page by one hard shadow, with no outline; buttons that
are flat with round corners, the same on every page; and the outline in the accent only
around what the controller is on. An emulator and a game are the same card everywhere:
one size, chosen as the largest of which three rows fit the screen, with its picture
filling the same square at the top, whatever shape the picture came in. There is one
scale, chosen from the screen alone: cards are drawn to it, and everything round them
(bars, buttons, text, on every page) is drawn one fixed step larger, so it has the same
proportion to a card on every device. No page has sizes of its own. The keyboard covers
part of a page; it never shrinks it. Text is in the app's pixel faces: blocky capitals
for names and buttons, a terminal face for sentences, the arcade face for the app's
name. Color is the accent for what the controller is on and for the main button, and
orange for what needs the user. The marks (PR-SCREEN-3) and the icons of a save and a save
state have colors of their own, by what they mean. Icons are the app's own set: filled,
with round corners. Pixel art is kept for Disko.

## PR-SCREEN-7 A controller is enough

**A controller is enough.** Everything can be reached and pressed with a controller
alone, and what it is on is always marked. Opening a list stands on its first line.
Coming back to a page, by controller or touch, finds it as it was left.

## PR-PROJECT-1 Private things stay private

**Private things stay private.** No device serial, email, Windows user name, token or
key is ever committed. Notes, device data and logs live in the git-ignored `private/`
folder.

## PR-PROJECT-2 The game organizer never guesses

**The game organizer never guesses.** A helper for Windows puts games the user already
has into RomM's folders. The user names the folders to look in, sorted or not. What
console a game is for is read from what is in the file. Where that says nothing, an
ending that only one console's games have decides; the rest of the name never does. What
cannot be told is asked, once for each folder, and the folder's name is only a
suggestion there. Without an answer it stays where it is. Files that belong together
stay together: discs with their list, a Switch game with its updates and DLC, which go
in RomM's `update` and `dlc` folders. Before anything moves the user says yes to a few
lines, however many games there are: how many go to each console, what becomes of every
file it looked at, and only what is worth a look, which is a game the user's own folder
says otherwise of, and what is left to them. No list has to be read. The same place says
that the games are moved, and that only the last run can be undone. Nothing is renamed,
replaced or deleted, a game the library has is left where it is, and the last run can be
undone. Only a game that passes every check moves, for every console: its console is
known, its kind of file is one the emulators of that console open, its discs, updates
and DLC are with it, and RomM has no such game. The user is told that these are safe to
move, and that a faulty copy is not found this way. What has to be put right is said
after the scan, with what to do about each kind; then the folders are scanned again. The
user may also go on without it, and what did not pass stays. When the games are in place
the helper finds the RomM of that library, says its address and opens it; when it is not
running, it says how to start it. A RomM shortcut on the Desktop is the way back once
the window is closed; one that is there already is not replaced. The helper stands
alone: it is only about RomM, says nothing of what PixelRelay syncs, and no change to
the app or its list of emulators asks for a change to it.

## PR-PROJECT-3 What is promised was tested

This document has no notes of its own for this requirement.
