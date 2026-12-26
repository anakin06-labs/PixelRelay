# PixelRelay: requirements

What PixelRelay has to do, in one place. If the app does something else, the app
is wrong.

- Each subject has one home here. A new decision changes the requirement it
  belongs to; it is not added beside it.
- What does not hold everywhere is said beside the requirement, or in the table
  of emulators, or under the accepted limits. Nowhere else.
- [CHECKS.md](CHECKS.md) names the tests that prove each requirement.
  [DESIGN.md](DESIGN.md) says how each one is built.

## 1. The goal

**Pick up any of your handhelds and carry on where you left off, without
thinking about PixelRelay. When it says a save is synced, that is always true.**

When two things here pull in different directions, the one higher in this list
wins:

1. Never lose a save.
2. Never say what is not true.
3. Never guess.
4. Work by itself.
5. Work the same for every supported emulator.
6. Keep the screen simple.

Words used below:

| Word | Meaning |
| --- | --- |
| Server | The user's own RomM server at home. PixelRelay never changes RomM itself |
| Game | One game file, or a set of files that belong together (section 2, MATCH-1 and GAME-2) |
| Save | What a game writes when the player saves in it |
| Save state | A snapshot the emulator makes, at any moment |
| Signature | A short code worked out from what is inside a file, and from nothing else (MATCH-1) |
| Unlock | A one-time step in Android's settings that lets PixelRelay reach saves that emulators keep in their own app storage |
| Conflict | Two saves of one game that both went on from an earlier one, or that have nothing in common |

## 2. Requirements

### Setup and server

#### SETUP-1 Setup asks for three things and ends with the truth
Setup asks for the server, for access (Android's permissions), and for where the
games are. The games folder is asked for only when the app found none, and the
step counter always says how many steps there are. It asks nothing about
emulators and picks no folder for saves. It does not finish without a server. It
waits only for the permissions it cannot work without, and says what each is for
before Android asks. Two pages that ask for nothing follow: the game library,
which states how many of this device's games the server knows and where games are
added (SETUP-3), and the look, where the theme and the accent colour can be chosen
or left as they are. Its last step says what is ready: for each emulator found on
the device, that its saves were found, that it starts at its first save, or that
it needs Unlock. It shows nothing the user cannot settle there: a save that needs
a decision is asked about on the home page, right after.
Exception: Unlock can be passed over. It is offered on the last step, where an
emulator needs it, and the emulators that wait for it are named there and on the
home page.

#### SETUP-2 Unlock opens every locked emulator at once
Saves that an emulator keeps in its own app storage are read and written through
Unlock. It is done once and opens all of them together. Until it is done, such an
emulator says that it needs Unlock, never that the user should save once. The app
says everything it uses Unlock for.

#### SETUP-3 The server's games come from the PC
A server is filled on the PC: games are copied into its games folder and the
server scans them. Setup's last step says how many games the server holds, how
many this device has, and how many of those the server lacks, with one sentence
on what to do and nothing to press. It names no folder of the server. The
server's own pages open in the browser, never inside the app. While the app looks
for the saves, that step shows its work: the emulator in hand by name, which one
it is of how many, and each emulator's mark as it is done. Its end is said once, as
a sentence, and the button that leaves setup appears only then; the home page that
follows shows nothing that setup's last step did not.

#### SETUP-4 A server can be set up without knowing how
A helper for Windows installs the server, starts it again when somebody signs in to
the PC, if the user agreed to that, and ends with what is left for the user to do,
in order. It makes no game folders and moves no games: RomM's own setup does the
first, and the user or the game organizer (PROJECT-2) the second. The helper is
downloaded on the PC from the project's own page, whose address the app shows; the
app carries no copy of it, so the newest helper is always the one that is used.

#### SETUP-5 Another server gets everything
After connecting to another server, every save and save state on the device goes
to it, for every emulator. Nothing that was true of the old server is held against
the new one. Disconnect, Sign out and Erase each say, before they are pressed for
good, what will be gone from this device and what stays.

### Finding emulators and saves

#### FIND-1 An emulator is found by itself
A supported emulator that is installed is added as soon as the app knows where it
saves. Nobody ticks anything or picks a folder. The app looks in the emulator's
own storage and where the games are, and tells its saves by that emulator's own
way of keeping them. It looks when a server is connected, when an emulator is
installed, when Unlock is done, when the games folders change, and after an
emulator that is still waiting was used. An emulator that was looked at too early
is looked at again. Until its saves folder is known it is shown as waiting, and
nothing is asked.
Where a folder sits never says whose it is: an emulator's folder may be inside
another emulator's, beside the games or anywhere else, under any name. A folder
belongs to the emulator that uses it, by what that emulator itself wrote or says.
Inside the folder RetroArch saves in, only what a core of RetroArch's keeps under its
own name, or where RetroArch's own record shows that core was played, is RetroArch's.
A folder that was moved or renamed is looked for again where it is now.
Exception: saves kept anywhere else can be pointed at by hand in that emulator's
settings. The app then looks below the place given.

#### FIND-2 A game's save is followed to where its emulator writes it
The save a game uses is the file its emulator was last seen to write, for that
game alone. If an emulator starts to save in another folder, the app follows by
itself. When an emulator was used and no new save appeared where one was expected,
the rest of the device's storage is searched. RetroArch writes down where it
saves; that is read and followed.
Nothing recorded about the old folder is held against the new one: an empty folder
is filled, and a different save there is a conflict.
A folder picked for one game inside the emulator, under whatever name and wherever
it is, is that game's save: it is known by the game that was being played when the
emulator wrote in it and by the file that emulator keeps beside every save folder,
never by its name or its place. What is saved there is the next version of the
game's save, and a save from another device comes there.

#### FIND-3 A save lands where the emulator will open it
A save that arrives is put in the folder, and under the name, that the emulator on
this device uses for that game. For RetroArch that is the folder of the core the
game is played with here.

#### FIND-4 An emulator works fully, or it is "Soon"
An emulator is called working only after a real save has gone through it on a real
device. Its page and the README name the kinds of game file it was checked with.
Every other emulator is "Soon" and is left alone. A new version or fork of a
working emulator is recognised without a new version of the app.
A change to how saves are found, followed or shown is built only when there is a
way to do it for every working emulator. Where one cannot follow, the project's
owner decides that case, and it is written in section 3.

#### FIND-5 Two versions of one emulator share a save
Each installed version of an emulator has its own card. They share one save for
each game, by the same rules as two devices.
Exception: RetroArch, and the PS2 emulators, see section 3.

#### FIND-6 One switch turns an emulator off
Off, the app leaves its folder and its saves exactly as they are, on the device
and on the server, and its card says Off. On again, it goes on where it was. There
is no other way to keep a save out of sync.

#### FIND-7 A change inside an emulator does not go unnoticed
When an emulator was opened several times and no save changed, its page says so,
with when it was opened and when the last save was. No reason is claimed. When an
update of an emulator changes where it saves, the app follows (FIND-2), and nothing
there is called synced until the emulator was seen to write a save (SYNC-5).

### Matching saves to games

#### MATCH-1 A game is known by its signature, never by its name
A game is its file. It is the same game on two devices, or on a device and the
server, when the contents of the file are the same, whatever the file is called.
Different contents are different games, even with the same title: `.chd` and
`.cso`, `.zip` and `.7z`, USA and Europe. Their saves never meet between devices.
The user is never asked which game a file is, and never asked to repair a match.
A short signature is worked out at once from the size and a few parts of the file;
the full one follows in the background. If the full one says they are different games
after all, it wins, and no save is moved between the two: a save waits until the full
one is known. A file that is still being copied in is not a game yet: nothing is
concluded from it, and it is not sent. When a file is replaced, here or on the server,
it is another game from then on, whatever its name or its number there.
A name may be used to put a game on a page, or to look at the likely one first. It
never decides.

#### MATCH-2 A save belongs to the game its emulator made it for
Each emulator has its own way of saying which game a save is for: it names the
save after the game file on this device, after a code inside the game, or after
the game's own signature. That leads to the game file here, and the signature of
that file leads to the game on the server. The app remembers which game each save was
made in, so a save stays with its game when another file takes that game's name. Seeing the emulator write the save
while that game is played settles it.
A save the app cannot tie to a game is not sent, and is never given to another
game. When its game is on this device, it is said to be not synced; nobody is asked.
That is a fault to be solved in the app, not by the user.
Exception: two different files that carry the same code, or the same name where the
emulator goes by that, share the one save the emulator itself keeps for both, on that
device only.

#### MATCH-3 A game has one save in each emulator
RetroArch counts as one emulator, whichever core plays the game. The same game in
two emulators has two saves, each with its own history, and neither is mixed into
the other; ARMSX2 and NetherSX2 are two emulators. A copy of a save that the user made
is left alone. What an emulator
keeps beside a save and reads with it, such as a cartridge's clock, travels with
it.

#### MATCH-4 Only the games on the device count
The game is what is on a device, and its save goes with it. The app looks after the
saves of the games that are here, and of no others.
A save arrives only for a game whose file is here. While the list of games cannot be
read, no save arrives and none is taken for left over.
A save whose game is not here is left where it is: it is not shown, counted, asked
about or sent, and the app does not delete it. When a game is removed, what was last
played in it still reaches the server, without a word. With the game, its save comes back.
Exception: a save without a known game that is still being written belongs to a game the
app has not found. It is said to be not synced (MATCH-2).

### Syncing saves

#### SYNC-1 Saves sync by themselves
From the moment a server is connected, every save of every emulator that is on is
kept the same on all the user's devices. Nothing is confirmed first. The user is
asked in two cases only: a conflict (SAFE-2) and a save that looks wrong (SAFE-3).
Pause, in the notification, stops everything, games too, until it is ended.

#### SYNC-2 A save follows you in seconds
From leaving a game to its save being on the server, and Disko saying so: under five
seconds. It is in place on another device that is awake on the same network a few
seconds after that. Only the emulator that saved is looked at for this; the others
are not gone through. A save is also sent while the emulator stays open.
Waking the device, its network coming back, or opening the app starts no look through
every emulator: the server is asked whether a save changed, and a look follows only
when one did.
Exceptions: a save that is still being written is left until it is finished. A
save that arrives waits while its emulator is on the screen. A PS2 memory card
waits until its emulator is closed. A second save within ten minutes waits for a
quiet minute. A device that could not be told of a new save looks for one while its
screen is on.

#### SYNC-3 A save made just before sleep still goes
A device put to sleep right after a save is kept awake until the save is sent, and
no longer than needed. Without a connection the save goes on waking.

#### SYNC-4 Away from the server, nothing is lost and it is said
The app finds out in seconds that the server cannot be reached, and says so once.
Saves are recorded and go when it is back. An answer that cannot be understood is
never taken for an empty server.

#### SYNC-5 "Synced" is only said when it is true
A save is called synced only when that exact save, for that exact game, is on the
server and is the newest one there, and the app knows that it is the file the
emulator uses. This holds for every place that says it: a game, an emulator's card,
an emulator's page, Disko, and the notification. When the folder, the server or
the save cannot be looked at, that is said instead.

#### SYNC-6 The app is light, and the user goes first
One look asks the server for each list once, however many emulators there are. A
look with nothing to do is over in seconds and is not shown as syncing. What the
user presses does not wait for a look under way.

#### SYNC-7 It keeps running
Closing the app, or not opening it for weeks, does not stop syncing. Some devices stop
an app that is closed: once Unlock is done the app prevents that, and until then it
tells the user.
Exception: "Force stop" in Android's settings is the user's word.

### Keeping saves safe

#### SAFE-1 No save is overwritten without a copy
Before a save is replaced, on the device or on the server, a copy is kept. At
least the last five versions of each save are kept on the device. Whatever is done
to the folders (renamed, moved, copied, emptied), no save is destroyed and no
game's save ends up as another game's. A save of several files is put in place
whole.

#### SAFE-2 In a conflict the user chooses
When two saves of one game both changed, or have nothing in common, nothing is
overwritten. The user chooses which to continue with, and both stay in the history.
When an emulator goes back to a folder it used before, an older save in it that the
server already has from this device is not a conflict: it is brought up to date.

#### SAFE-3 A save that looks wrong is held
A save in use that went back to an earlier version, was wiped, lost some of its files or
was replaced by a new game is not sent until the user has decided. Ordinary
progress is never held.

#### SAFE-4 PixelRelay never deletes a save
There is no option to delete a save, on a device or on the server, because no app
can know every device that has it. A save that is missing on a device comes back
from the server, or from the copies kept here, without a question. That holds for one
save and for all of them at once: after an emulator was installed again, or in a new,
empty folder or card, every game that is here gets its save. A folder or a memory card
that cannot be reached is waited for, and said.
Exception: old versions beyond the number the user chose to keep are cleared from
the device. Before that number is made smaller, the app says so.

#### SAFE-5 An earlier save can be put back
Any version that is kept can be restored. The save it replaces is kept first, so a
restore can be undone. A restore that failed says why and is never shown as done.

#### SAFE-6 One emulator's trouble stops no other
A folder that is gone, a damaged save or an error in one emulator leaves the others
syncing, and one bad save leaves the emulator's other saves syncing.

### PS2 memory cards

#### CARD-1 One game moves, the rest of the card is untouched
On a memory card file, only the save of the game that changed is replaced. The
other games on it stay as they are, to the byte. A card that would come out damaged
is refused. One damaged save on a card is said, and the others go on. A new, empty card takes the server's saves; an emulator that has made
no card yet gets one.

#### CARD-2 Saves on a card are as safe as any other
Everything under "Keeping saves safe" holds for a save on a memory card, one game
at a time: the copy before it is replaced, the save that looks wrong, the missing
save, the older save the server already has.

#### CARD-3 A card is replaced only while its emulator is closed
A running emulator keeps the card open, so a newer save is put in once the emulator
has been closed. While the app is not allowed to see that (Unlock or Usage access),
the save waits, and the emulator's card says what it needs.

### Save states

#### STATE-1 The newest save state wins
The newest state of each slot is the one on every device, and nothing is asked. A
state opens only in the emulator, and in RetroArch the core, that made it, so it is
never put over another's, on a device or on the server. A state deleted on a device
stays deleted there until a newer one is made in that slot. States travel as fast as
saves. Which state is the newer one is told from what the slot held before and from
when each was made, never from where a file lies: an older state found in a folder
the emulator was pointed back to, or put back by hand, never goes over the newer one.
The newer one comes to it instead, and the older is kept once.

#### STATE-2 Every emulator's save states are synced
Where a supported emulator has save states, they are found and synced without
anything being set.
Exceptions: see section 3, and the size limit in section 4.

### Games

#### GAME-1 Games are the files in the games folders
The app finds the games folders itself, and one can be added by hand. Only files
that an emulator of that system can open are games. The folder says which system a
game is for; in a folder that does not, the file's ending does, when only one system
has it. A downloaded game goes to the folder that already holds that system's games,
however its name is written; one is made only when there is none. No front end is
asked for or treated differently.

#### GAME-2 A game of several files is one game
A playlist with its discs, or a disc sheet with its tracks, is listed, sent,
fetched and removed as one game. Discs that no playlist names are separate games.

#### GAME-3 The app does not upload games
The server is filled on the PC (SETUP-3). A game on the device is known as the
server's by what is in its file: once the server has the same file, the game here is
tied to it and its save syncs, with nothing downloaded and nothing asked. A game the
server lacks stays on the device as it is. The page Games lists it apart, under "Not
on your server", with nothing to press and no warning, and says once that its saves
stay on this device until the game is added on the PC. Its saves are kept here with
their earlier versions, and are never called synced. No game is downloaded by itself.

#### GAME-4 A download that was started is finished
Downloads wait in a queue that survives a lost connection, a closed app and a
restart, and go on from where they stopped. Each can be cancelled for good on its
own. One that failed stays, says why in plain words, and is tried again when the
user asks for it, not by itself at every look. A game for a card that is out keeps
its place. A file that arrives is compared with the server's before it is put in
place. Pause holds them all.

#### GAME-5 Games are moved on purpose in one place
The page Games shows what only this device has, what only the server has, and what
both have, with the room left on the device. Its search looks through the list that
is open. A game's picture is the cover the server has for it, and no other: the
app looks for artwork nowhere else, and a game the server has no cover for is shown
without one.

#### GAME-6 A game is removed only when the server holds the same one
A game can be removed from the device to make room. The app asks once, checks that
the server holds the same contents, and otherwise leaves the game and says why. Its
save stays. Nothing on the server is touched.

### Disko

#### DISKO-1 Disko is the save's status light
While an emulator is on the screen, Disko is at its edge and shows how the save of
the game being played stands: safe, on its way, waiting, or needs you. He changes;
he does not pop up. Pressed, he shows the game, its save, when it last synced, and
one button when there is something to do. A newer save that arrives after an emulator
was opened is never put in place by restarting the emulator unasked: he says so and
offers to restart the emulator, in a word that says the emulator will close and open
again, and the user decides. He never opens his words by himself and never comes up over
anything but an emulator: what he has to tell is kept until he is pressed, and a small
mark on him says that there is something. As long as the game is not known he speaks
of the emulator only. He can be moved, pushed aside or turned off; syncing goes on.

#### DISKO-2 Nothing else is put over other apps
Outside an emulator, the app shows only notifications: one silent line that names
the last save that moved, a save that needs a decision, and once for each emulator
that it now syncs. Where Disko may not appear over an emulator, what needs the user
is a notification.

#### DISKO-3 Inside the app he helps, and is not needed
He is in the same corner of every page. Every page is understood without him: how
things stand is said by the page itself, in its own words and where the eye is. On
the home page that is one line above the emulators: what needs the user, what is
being worked on and how far, that the server is away, or that all is synced with
the newest save that moved. His mood shows the same. In the bar he speaks only of
something he asks the user for; everything else of his waits for a press. On every
other page his words stand after the page's name.

### Screens

#### SCREEN-1 A newcomer understands every page
A page is read by someone who was told nothing. A button does what its words say; a
number beside a word is the number of things behind it. A button that does nothing,
or a choice with one answer, is not shown. What the app cannot do for a save is said
where the user meets it.

#### SCREEN-2 Every page says the same, and it is so now
All pages work from the same facts at the same moment. What is not known yet is not
said. A save or a state that arrived is as old as when it was made. A game's page
finds what changed on the device and the server as it opens.
A page never changes what it shows without showing that work is going on: the
button that starts a look turns while one runs, an emulator not yet looked at says
that it is being checked, and the home page's line names the emulator in hand.
The home page's line says one of four things and no other: saves are being checked;
a save is moving, by game; synced; or the one reason the app cannot go on, with one
button when there is something to press. What is true of a game only, such as that
the server does not have it, is said on its emulator and not in the line.
Under the emulators the home page lists the newest saves that moved, by game, with
when.

#### SCREEN-3 One mark says how a save stands
A game and an emulator carry the same mark: synced, on its way, not on the server,
needs you. Marks differ by shape and by colour. An emulator carries the worst of its
games. What the user can do nothing about is never shown as something to do. The
mark is not repeated in words.
A game's card also says where it is: a small icon for the storage (a card that can
be taken out, or the device itself), and, where two cards of one list carry the same
title, the folder each is in, in the place of the system's name. The game's page
says the folder of its save and of its file in full.

#### SCREEN-4 Plain words, few of them
Text is formal, short and clear; Disko alone is informal. A label is a name, a
button is one word, and each word means one thing everywhere: games are
downloaded, only saves sync, an earlier save is restored. A decision is a heading
that names what is wrong, at most one short line, the things to choose between, and
the buttons. What cannot be undone is said before it is done. An error is in the app's own words; the
system's words go to the log.

#### SCREEN-5 Every page has the same frame
One frame on every page, and it never moves: a slim bar on top, the content under
it always beginning on the same line, and one line at the bottom. The sections are
Home, Activity and Settings; their tabs are all one size. Home holds one card for
each emulator and, first, the game last played. An emulator opened holds its games
and nothing else, under three tabs where the sections' tabs stand: played, on this
device, on the server. A game that several emulators open is in each of them; a game
that no installed emulator opens is not shown. The bottom line says how things stand
or what is in hand, and names the buttons that work now. Moving from one tab to
another is the same movement for each: a page that was opened stays ready and is only
shown again, with the controller where it stood.
A game's page has the game on one side, and on the other the decision,
if there is one, above one history of every save and save state. A game's page is
one emulator's, the one it was opened from: another emulator's save of the same game
is on that emulator's page, one line away. Each entry has the file's real name, what
made it, when, the device and its size.

#### SCREEN-6 One look
Every page has the same warm look, the same card for a game and an emulator, and one
scale worked out from the screen. It fits a square and a wide screen.

#### SCREEN-7 A controller is enough
Everything can be reached and pressed with a controller alone, and what it is on is
always marked. A page that is come back to is as it was left.

### The project

#### PROJECT-1 Private things stay private
No serial number, email address, Windows user name, token or key is ever published:
not in the repository, not in the built app, not in a log that is shared. The app
connects to the user's server, and to the public list of emulators; the README says
both.

#### PROJECT-2 The game organizer never guesses
A helper for Windows sorts games into RomM's folders by what is in the files; where
that says nothing, by an ending that only one console has; never by the rest of the
name. What it cannot tell, it asks once for each folder or leaves. It shows a short
plan and waits for a yes. A game RomM has already is known by its files, whatever its
name; another game whose name is taken there is left for the user to rename. It renames, replaces and deletes nothing, and the last run
can be undone.

#### PROJECT-3 What is promised was tested
The README and the app promise only what was seen to work, by emulator and kind of
game file. New versions of RomM are tried with the helper before users meet them.
Every requirement here has a test or a named check by a person, and a version is released only when all of them
passed on that exact build.

## 3. The emulators

Every requirement above holds for each of these, except where this table says
otherwise.

| Emulator | A save says its game by | Kinds of game file | Save states | Where it differs |
| --- | --- | --- | --- | --- |
| RetroArch | The game file's name on this device; for the PSP and GameCube cores, the game's code | Any; PSP .iso .chd .cso; GameCube .iso .gcm .rvz .wia | Yes, by core | One installed RetroArch is looked after. States kept beside the games, and folders set for one core or one game, are not found yet (section 5). Arcade games are "Soon": their saves are not synced |
| ARMSX2 | The disc's code, on the memory card | .iso .chd .cso | Yes | Memory card rules (CARD). One PS2 emulator of a kind is looked after |
| NetherSX2 | The disc's code, on the memory card | .iso .chd | Yes | As ARMSX2 |
| PPSSPP | The game's code | .iso .chd .cso | Yes | A game may keep several save folders; together they are one save |
| Dolphin | The game's code | .iso .gcm .rvz .wia | Yes | GameCube only, one file for each save. Wii is "Soon" |
| Azahar | The game's number | .3ds .cci | Yes | |
| melonDS | The game file's name on this device | Any | Yes, beside the save | |
| Gopher64 | The game's own full signature | .z64 .n64 .v64 | Yes | |
| PokeDaisy | The game file's name on this device | Any | Yes, for Game Boy, Advance and DS games | May keep a folder for each game, which is followed. 3DS games are "Soon" |
| Peanuts Native | The game's number | .nup | It has none | The first user's saves |

Recognised versions of these (forks and builds under another name) are treated as
the emulator they come from.

Soon: Eden and its family, ARMSX1, ARMSX3, hakuX. Not planned: Play!, and Flycast
outside RetroArch.

## 4. Accepted limits

Settled; they are not faults. The README names those a user has to know before setting
up. The app will say them where they are met (section 5).

- **Memory shared by all games**: Dreamcast, Sega CD and Saturn in RetroArch,
  Dolphin's single memory card file, folder cards on PS2.
- **PS2 and 3DS games in RetroArch**: not synced. Their cores are whole emulators. PS1
  games are synced.
- **Save states** over 128 MB are not sent. A state made by another version of an
  emulator may not open.
- **An older save state** opened after a newer save takes the game back; the app
  cannot stop that. Said nowhere.
- **Files that do not say which game they are**: encrypted Nintendo files, and the
  other kinds missing from the table (.gcz and .ciso in Dolphin; .cia, .cxi and .zcci
  in Azahar).
- **App storage** needs Unlock, which uses Android's wireless debugging. After a restart
  of the device, the emulators behind it wait until Wi-Fi has been on once, and say so.
- **A game the server lacks** is not uploaded by the app (decided 2026-12-25). Its
  saves stay on the device until the game is added to the server on the PC.
- **Different copies of one game are different games** (MATCH-1), so their saves do
  not meet.

## 5. Decided, not built yet

Not faults. Each changes the requirement named when it is built.

| What | Changes |
| --- | --- |
| Disko rests as a translucent figure with a small mark when he has something to tell; pressed, he lists what moved, by game, with when and from which device; a button on him syncs now. He says what the app finds it cannot do: which game, what it means for its save, what to do. No list of gaps is built in | DISKO-1, DISKO-2 |
| The accepted limits are said in the app | SCREEN-1 |
| RetroArch: save states beside the games; folders set for one core or one game | FIND-2, STATE-2 |
| Two versions of RetroArch or of a PS2 emulator on one device | FIND-5 |
| A disc opened without its playlist | GAME-2 |
| A save states folder moved inside another emulator is followed | STATE-2 |
| Joey64 as a working emulator | Section 3 |
| Switch updates and DLC for Eden | GAME-2 |
| Setup stops a user who has nothing set up yet | SETUP-1 |
| 3DS games in PokeDaisy | Section 3 |
| Arcade games in RetroArch | Section 3 |
| Lower power use, measured | SYNC-6 |
| Setup guide and tested versions for each emulator in the README | PROJECT-3 |
