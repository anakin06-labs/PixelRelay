# How PixelRelay works: the rules

Every decision about how the app behaves is one numbered rule here. A rule is
one or two sentences, the date it was decided, and the checks that prove it.

- A new decision is written here first, then built.
- A bug gets a failing check under its rule first, then the fix.
- A rule with no check says `none`, so the gap is plain to see.

Run `bash android/qa/check.sh` to see every rule with how it stands. A result
from an earlier build does not count. [RELEASING.md](RELEASING.md) says when a
version is ready.

Checks are named four ways:

- `pc:` the name of a test in `android/core` (part of the name is enough).
- `app:` the name of a test of the app's engine in `android/app`.
- `device:` a scenario in `android/qa/scenarios.sh`, run on a real device.
- `person:` somebody who looks at every screen. No script can judge that.

## 1. Principles

### R01 One rule for every emulator
How an emulator is added, where its saves are, and how they sync follows the
same rules for every emulator. Where a rule differs, the difference is about
the kind of save (a save file, a shared memory card), never about which
emulator it is.
Decided: 2026-12-14
- pc: whether an emulator is set up is never part of a row
- pc: a decision about one emulator's save is carried out on that emulator's card

### R02 The app works out where saves are, from what emulators do
Nobody is asked where an emulator keeps its saves. The app looks for them
itself, in each emulator's own storage and where the games are kept, and goes
by that emulator's own way of keeping saves (R19). A folder found by looking
is taken; a save the emulator is then seen to write settles it (R15). Besides
saves, the one app whose settings it reads is RetroArch: which folders it
saves to (R17), how it sorts its saves, and what was played with which core
(R22). That is a record, not a guess: where it says nothing, nothing is made up.
Decided: 2026-12-14, changed 2026-12-15, 2026-12-16 and 2026-12-20 (before: it took what the user pointed at, exactly as given)
- pc: counting changes nothing on the storage, and makes no folder
- pc: whether an emulator is set up is never part of a row
- pc: the app reads no settings file but RetroArch's

### R03 Nothing is lost
A save is never overwritten without a copy being kept first, on the device and
on the server. When two saves disagree and the app cannot tell which is
progress, it asks. The last five versions of each save are kept on the device,
or more when the user chose more in Settings.
Decided: before 2026-12-12, added to 2026-12-16
- pc: two or three devices through random plays and syncs never lose a save
- pc: both devices changed one game, and neither is lost
- pc: the version replaced by a fetch is kept on the device
- pc: a new device with its own different save never overwrites the server or itself
- pc: as many versions of a save are kept as the user chose, and never fewer than five
- device: s_clash

### R04 Sync needs no one
Sync is automatic. Nothing is confirmed, and the user is asked only when two
saves clash or a save looks like it went backwards.
Decided: before 2026-12-12
- pc: progress made on one device arrives on the other without being asked for
- pc: normal play is not suspicious
- app: with the server out of reach a change is recorded, and sent when it is back
- device: s_up
- device: s_down

### R05 A server is needed
PixelRelay syncs through the user's own server. There is no mode that works
without one: setup does not finish until a server is connected.
Decided: 2026-12-14
- app: nothing is sent or fetched before a server is connected

### R06 What is looked after is synced, all of it
Once an emulator's saves are found, every game's save there is the same on
every device you own. That is the whole of what the app does. There is no
choice per game: no save in a looked-after folder is skipped, kept off a
device, or kept off the server. An emulator that is not to be synced is
turned off (R14). Pause, in the notification, stops everything for a while; it
does not set anything apart. A save deleted on a device is brought back or deleted everywhere, on
the user's word.
Decided: 2026-12-15, changed 2026-12-20
- pc: no screen and no part of the engine keeps one save out of sync
- pc: a save deleted here is brought back or deleted everywhere, and nothing else
- pc: a save deleted from the card is brought back or deleted everywhere, and nothing else

### R07 An app you almost never open
PixelRelay works in the background. What it needs to do its job, it does
without the user opening it. The app itself is for checking, for moving games
on purpose, and for the rare decision. Its face is Disko when an emulator
opens (R45).
Decided: 2026-12-20
- app: saves sync from the first look after a server is connected, with no plan
- person: walk

### R08 A check mark is earned: by finding the saves, or by seeing one written
An emulator's folder is trusted when the app found that emulator's saves in
that one folder by looking (R19), when it saw the emulator write a save there,
or, for RetroArch, when its own settings name it (R17). A place pointed at by
hand (R11), and a folder among several, is trusted only once a save is seen
written there. Nothing is called synced, on a tile, a game or in Disko's words, while its emulator's folder is not
trusted and its emulator was not seen to write that save (R115). What is known is said instead: when the
save was last written.
Decided: 2026-12-20 (as agreed that night: look first, and let the first save correct it)
- app: a folder found alone by looking is trusted at once, and a place pointed at only once a save is seen there
- app: a version the user decided against sending is not called synced
- app: Disko says the same of a folder not yet trusted, whether or not the game is known
- app: a game is called synced only once its emulator's folder is trusted
- app: an emulator is seen to save by a save that appears or changes after it was first looked at

### R09 Closing the app does not stop it
Taking PixelRelay off the recent apps screen clears its card and nothing else:
saves go on syncing and Disko goes on answering. Some makers' launchers
force-stop an app that is closed there, and Android then lets nothing of it run
until it is opened by hand. Such a launcher keeps the maker's own list of apps
it leaves alone, and an unlocked device has PixelRelay put on it. Whatever else
is on that list stays. Giving up the unlock takes PixelRelay off it again.
"Force stop" in Android's own settings is the user's word and is obeyed.
Decided: 2026-12-22
- app: put on the launcher's list, everything already on it stays, and it is put there once
- app: only a launcher that can force-stop an app is dealt with
- device: s_closed

### R10 An emulator is added by finding its saves
An installed emulator the app can look after is added by itself as soon as its
saves are found (R19). There is nothing to tick and no folder to pick. Until
its saves are found it is shown as waiting for its first save (R46), and
nothing is asked. One the user turned off stays off.
Decided: 2026-12-14, changed 2026-12-20 (before: pointing at its saves folder was the only way in)
- pc: giving a folder makes it Ready, and removing it offers it again
- app: an installed emulator whose saves are found is added by itself, with nothing asked
- app: an installed emulator with no saves found waits, and is added at its first save
- app: an emulator turned off is not added again by finding its saves

### R11 Pointing at a place is the way out
Where the app cannot find an emulator's saves because they are kept somewhere
it does not look, a place can be pointed at in that emulator's settings. Any
level above the saves will do: the app looks below it (R19). Every place,
and RetroArch's save states folder, is picked
in PixelRelay's own browser, locked or not. The browser opens ordinary
storage always, and app storage once the device is unlocked. Android's own
picker is not used for saves. The browser shows the way walked as steps, and
sets the folder stood in apart from the folders inside it, by look and not
in words. A folder says how many saves are in it, however far down, so the
numbers lead to the right one; the one stood in counts only what it would
itself be looked after with.
Decided: 2026-12-14, changed 2026-12-20 (before: it was the way every emulator was added)
- pc: the number on a folder leads to the saves below it, and nothing else is counted
- device: s_screens

### R12 The gate
Emulators that keep saves in app storage are named behind one Unlock while
the device is locked. Unlocking is optional and opens all of them at once.
When it is done the user is back on the Saves page, which shows what was
opened. Each step that is done in Android's settings opens them at the line
to press. Android opens no further than that line, so a step that needs a
second press there names both, in order.
Decided: 2026-12-14 (the second press: 2026-12-19)
- app: the pairing step names both presses, in order
- pc: the gate holds exactly the app-storage emulators that are not added, while the device is locked
- pc: unlocking opens the gate for every emulator behind it at once
- pc: the quiet line and the gate have no button and ask nothing
- device: s_locked_screens

### R13 Two states only
An emulator either works or is "Soon". It shows as working only after a real
save has been through it on a real device. Emulators that are "Soon" are
not listed on the Saves page.
Decided: 2026-12-13
- pc: an emulator the app cannot look after is only ever Soon, in the quiet line
- app: every emulator the app calls working is one the device checks prove with a real save
- device: s_every_emulator
- device: s_card_wait

### R14 Turning an emulator off touches nothing of its own
An emulator's settings begin with one switch, Sync. Off, the app stops looking
after it: its folder and its saves are left exactly as they are, its saves
leave every list at once, and its tile says Off. On again, it goes on in the
folder it had. There is no second way to stop one emulator.
Decided: 2026-12-14, changed 2026-12-20 and 2026-12-22 (before: Pause as well as Off)
- app: an emulator turned off and on again goes on in the folder it had
- app: an emulator that was paused by an earlier version is off, and stays so
- app: removing an emulator takes its saves off every list at once and leaves its files alone

### R15 A folder is changed by a save
When the app holds one folder for an emulator and the emulator is seen to save
in another (R16), the other is its folder from then on. Nothing recorded about
the old folder is held against the new one, a different save there is a clash
for the user (R31), and no other emulator is touched. A place pointed at by
hand (R11) is taken the same way. Nothing waits for a plan.
Decided: 2026-12-14, changed 2026-12-20 (before: the user changed it, and the first-sync plan was shown again)
- pc: changed to an empty folder, sync goes on and the save comes down into it
- pc: an empty folder is not refused because another emulator has saves
- pc: changed to a folder with a different save, the person is asked and nothing is overwritten
- pc: a folder that lost its saves by itself is not taken for an empty one
- app: changing to an empty folder does not stop sync, and the save comes down into it
- app: what was said of the saves in the old folder goes with it
- app: a save seen in another folder moves the emulator there, and a different save there is a clash

### R16 A folder changed inside an emulator is followed
When an emulator was used and no new save of the game played appeared where it
is known, the app looks again where it looks first (R19), then on the rest of
the device's storage, for saves of that emulator written while it was open. One
found in another folder is followed there (R15, R115). None found says nothing new: people often play without saving (R18).
Decided: 2026-12-14, changed 2026-12-16 and 2026-12-20 (before: the user had to change it here too)
- app: an emulator used with no new save in its folder is looked for again, and followed to a save written elsewhere
- app: a look after a use goes by what changed during it, not by what was there before
- app: after a use, a save written anywhere on the device is found
- app: every emulator's saves are looked for after a use, wherever it wrote them

### R17 RetroArch's folders are the ones in its own settings
RetroArch writes down where it saves, and that is read on every pass, for its
saves and its save states. When it names another folder that is
there, the app moves to it by itself, without a plan or a question, and says
so afterwards: from where, to where, and why. Nothing recorded about the old
folder is held against the new one, so a different save there is asked about
and an empty folder is filled, never taken for deleted saves. When the folder
it names is not there, or settings that were read before cannot be read any
more, RetroArch alone waits, keeps the folder it had, and that is said. No
usual folder is ever tried in its place. Settings that were never readable
here, or that name no folder, leave the folder the user gave. Where they say
that each save is kept beside its game, the games folders are the place, and only files of RetroArch's own ending
(`.srm`) are its saves there. RetroArch sorts them there as it does anywhere, by the games folder's name and by the core, starting
from the game's own folder. A folder another emulator saves in is that emulator's, beside the games too. Save states kept beside the games are not synced.
Decided: 2026-12-16, changed 2026-12-23 (saves beside the games; before, they were not found)
- app: RetroArch's saves kept beside the games are synced there, in every games folder
- pc: kept with the games, saves are sorted from each game's own folder as RetroArch sorts them anywhere
- pc: a save goes between a device that keeps saves with the games and one that does not, both ways
- app: kept with the games and sorted by core, a save is in the core's folder there, and another emulator's folder there stays its own
- pc: the folders RetroArch saves to are read from its settings, and nothing is made up
- app: RetroArch's folder is followed by itself, and said afterwards with the reason
- app: a different save in the folder RetroArch moved to is asked about, not overwritten
- app: a folder RetroArch names that is not there stops RetroArch, and the old folder is kept
- app: settings that were read before and cannot be read now stop RetroArch
- app: settings never readable, or that name no folder, leave the folder that was given
- app: the save states folder is followed too, and an empty one is not taken for deleted states

### R115 A save is followed where its emulator writes it, game by game
An emulator does not have one saves folder: some choose a place for each game, and may choose another for the
same game later. So the file a game uses is the one its emulator was last seen to write, for that game alone.
A folder counts as an emulator's once it was seen to save there; its other games stay where they are.
What it wrote is seen by comparing its files as it is opened and as it is left, not by their dates alone, as some
date a save back; and once more half a minute later when nothing was seen, as some write it out only then. One that holds nothing is no save, and is never set against one that does.
A save that turns up in another folder is a save of its own, whatever its time says: never the next version
of the one known. With the same content there is nothing to ask; with other content it is a clash (R31), and
the earlier file is left as it is. Where the two were one and the same as the emulator was opened, as when saves
were copied to a new folder, the one it writes goes on from the other, and nothing is asked.
A game's save is kept the same in every folder its emulator was seen to save in, so that whichever it opens
is the right one. Only a copy the app knows is ever replaced by this, and never while the emulator is open.
An emulator that lets no new file be made in its folder has to make it: the save waits for that game alone,
is put in once the file is there and the emulator is closed, and holds up no other game.
Decided: 2026-12-23
- pc: of a game's files in two folders, the one its emulator wrote is the save, and other games stay where they are
- pc: a save that turns up in another folder is a save of its own, however new it is
- pc: a save known in both folders goes on from whichever its emulator writes
- pc: a save is kept the same in every folder its emulator saves in, and a copy that is not known is left alone
- pc: a file the app wrote itself is not taken for the emulator's
- pc: a save its emulator has to make the file for waits alone, and is put in once the file is there
- pc: a save named srm and one named sav are the same save, on every device
- pc: on made-up play, no progress is ever replaced unasked
- app: a save beside its game is followed there, whichever name it has, and a blank one elsewhere is not it
- app: saves copied to another folder and played on there go on from the copy, with nothing asked
- app: a save written elsewhere moves that game alone, and a different save there is a clash
- app: a game whose save lies in two folders is not called synced until its emulator was seen to write one

### R116 One look asks for each thing once
Looking after every emulator takes one list of the server's games, one of its saves and one of its save states. Each
is asked for once in a look, however many emulators there are, and again only after this app has changed something on
the server. So a look costs the battery and the server the same with ten emulators as with one. A quiet look, with
nothing to move, is over within a few seconds.
Decided: 2026-12-23
- app: one look asks the server for each list once, however many emulators there are
- pc: a list is asked for again once something was sent
- pc: memory card saves of many games are asked for in one question, and a game that is gone takes none with it
- app: a device does not answer its own message that something changed

### R118 What a person presses goes first
A press that changes a save, such as Restore or an answer to a save conflict, does not wait for the app's own looking.
A look that is under way stops before the next emulator, what was pressed is done, and the look begins again from the
start, with fresh lists. It is the same for every emulator.
Decided: 2026-12-23
- app: what a person presses is done before a look that is under way goes on, and the look is then finished
- app: a press does not wait for the search of the whole device
- app: only where an emulator can write is searched, not what other apps keep

### R117 What is not known yet is not said
As the app opens it has yet to read the games and the saves on the device, which takes a second or two. Until it has,
an emulator's card has its icon and its name and no mark, and a page of games is empty without a word: it does not say
that there are none, and shows no numbers. Once read, every card and mark is right at once, not only after a look.
Decided: 2026-12-23
- app: as the app opens, an emulator's card has no mark until the games here have been read, and then the right one
- pc: a page says it has no games only once the games have been read

### R114 A design is for every supported emulator, or it is not built
PixelRelay is released with every emulator it lists as supported. A change to
how saves are found, followed or shown is built only once there is a path for
each of them, and is then tested on each of them. One emulator without a path
holds the change back.
Decided: 2026-12-23
- device: s_every_emulator

## 3. Where saves are

### R18 All is well only when a save was seen
When an emulator was opened and left, and no save in its folder has changed
since it was opened, its page says those two facts in place of "All good
here": when it was opened, and when the last save was. That alone asks
nothing: people often play without saving. After five openings in a row
without a new save, each at least 12 hours after the one counted before it,
it is flagged: the facts are lit, Disko says to check the save folder, and he
says it once on the home page, until it is looked at. Openings closer together
count as one. Why is not claimed, as it cannot be known. Nothing is stopped,
changed or popped up, and any new save, or another folder, starts the count
again from nothing. Both numbers can be changed under Developer tools, where
the usual ones are shown beside them. Without usage access only the last save is
said. The same for every emulator; RetroArch, while its folder is followed
(R17), needs none of it.
Decided: 2026-12-16
- pc: an emulator is opened when it comes up from another app, not each time its own pages change
- pc: no new save is said only of an emulator that was left, opened after its last save and after its folder was given
- pc: five openings without a save, each 12 hours after the last counted, are a flag, and openings close together are one
- pc: a new save or another folder starts the count again
- pc: the number of openings and the hours between them can be others
- app: both numbers can be changed, and what was counted is counted again by them
- app: an emulator opened without a new save no longer counts as all good, until a save or a folder comes
- app: it is flagged at the fifth opening in a row, said once on the home page, and a save ends it
- app: without usage access nothing is claimed of an emulator
- app: RetroArch is not asked about while its folder is followed

### R19 Where the app looks, and when
The app looks for an emulator's saves in two places only: the emulator's own
app storage, on the device and on each card, and the places where the games
are kept. It tells an emulator's saves by that emulator's own way of keeping
them, the same one they are synced by. It looks when a server is connected and
when an emulator is newly installed; after that only right after an emulator
that is waiting, or whose folder got no new save, has been used. Never on a
timer. Saves found in one folder: that is the folder. In more than one: none
is chosen and nobody is asked; the one the emulator is next seen to write in
is the one, unless one of them is the folder the emulator made (R120). None: the emulator is known by the folders it made
(R120), or waits for its first save. RetroArch's folder is
the one in its own settings (R17). An emulator whose saves cannot be told from
other files by their names is not found by looking: a place is pointed at for
it (R11), until a way is found to tell its saves apart. Where an emulator files
other things in folders named as its saves are, what it keeps beside a save and
nothing else tells the two apart.
Decided: 2026-12-20, changed the same day (before: the place the user pointed at was looked below, and several folders were asked about)
- pc: saves are found below a place by the emulator's own layout, however deep
- app: a folder that only looks like an emulator's saves is not taken for them
- pc: saves in two folders are two answers, and none is chosen
- pc: where there is no save yet there is no answer
- app: an emulator's saves are looked for in its own storage and where the games are, and nowhere else
- app: saves found in two folders are not asked about, and the one the emulator writes to next is taken
- app: an emulator is not looked for again on a timer, only after it was used

### R20 A game has one save in each emulator
RetroArch is one emulator, whichever core plays the game. The save that counts
is the one in the folder RetroArch plays the game from. Any other file of that
game's, such as a copy the user made, is left exactly as it is: not sent, not
written, not asked about. The same game in two emulators is two saves, each
with its own history, and neither is merged into the other. Versions of one
emulator are not two emulators (R26).
Decided: 2026-12-15 (before: a save was a game and its folder)
- pc: two cores on two devices play one save, and it goes back and forth between them
- pc: a copy the user made beside the save is never sent and never written
- pc: a save started over in another core's folder is asked about, and neither is lost
- pc: an old copy left in the folder of a core used before is brought up to date when it is played again
- pc: what earlier versions kept by folder is carried over with its history
- pc: every send of a game's save is filed under one name on the server, whichever core played it
- app: a game keeps its slot on the server when this device plays it with another core
- app: of what earlier versions filed by folder, the newest is the save
- pc: the same game on two emulators' cards is two saves, each sent to its own line
- pc: each emulator's pass sees only its own records, and neither calls the other's save gone

### R21 Every folder below the saves folder is looked in
The user gives one saves folder. Every folder below it is found afresh on
each look, so a folder that appears later (a new core, a new system) is
picked up by itself.
Decided: 2026-12-14
- pc: saves sorted into core folders are found with their folder
- pc: saves sorted by both ROM folder and core are found
- app: a folder that appears later is picked up by itself and its saves are sent

### R22 A save comes down where this device will open it
RetroArch keeps a list of what was played with which core, and each core can
have its own folder. A save is put in the folder RetroArch last played that
game from on this device; for a game not played here, in the folder it last
used for that system; and when its list says neither, in the one folder this
device has for that system, else in the folder the save came from, which is
made if it is not there. A save already on the device goes
the same way: it is copied, and the file it was copied from stays. Of two games by one name, a save is the one's that the
folder it is in tells, or the only one's that is on this device; where neither tells, it is left alone. A save that is gone
from where it was is missing, also when old copies of it are left in other cores' folders. Nothing is
said about any of this. An emulator with one place for each save has nothing to
choose between.
Decided: 2026-12-15 (before: always in the folder of the same name)
- pc: a save arrives in the folder RetroArch played that game from here
- pc: two games by one name on two systems keep a save each, and each arrives where it is told apart
- pc: of two games by one name in one folder without sorting, the one on this device has the save, and with both here none is guessed
- pc: a save for a game not played here arrives in the folder used for its system
- pc: a save deleted where it is played is missing, whatever old copies other cores' folders still have
- pc: with nothing in RetroArch's list, a save comes down where it went up
- pc: a save already here is copied to the folder the game is now played from, and the old file stays
- pc: RetroArch's list is read newest first, by game and by system
- pc: a folder in RetroArch's list that is not here is not used
- pc: how RetroArch sorts saves decides the folder when its settings can be read
- pc: a damaged or strange list says nothing
- device: s_two_cores
- pc: a save comes down onto the card of the emulator it went up from, and no other
- pc: a folder name that could point outside the saves folder is never used
- pc: a name from the server that could point outside the folder is never used as a file name
- pc: a folder here under other capitals is that folder, not a second one
- app: a save from another device comes down into the folder it went up from, made if it is not there
- app: a save from another device comes down into the folder RetroArch plays the game from
- device: s_join

### R23 App storage is reached through the unlock
A folder inside an emulator's own app storage is read and written through the
unlock, for every emulator alike, RetroArch included.
Decided: 2026-12-14
- pc: a whole sync through the copy sends the folder's save and puts a newer one back in the folder
- pc: a save fetched into the copy on a pass that was cut short is still put in the folder
- pc: a save that could not be put back is put back on the next look
- pc: but not over a save the emulator has written since
- device: s_every_emulator

### R25 An emulator inside RetroArch is handled by that emulator's rule
Most RetroArch cores write one file per game, named after the game, and need
nothing of their own: R21 covers every one of them, known or not. A core that
is a whole emulator packed inside RetroArch keeps that emulator's own folders
instead. Its saves are handled by the same rule as the standalone emulator,
in the folder the core made inside RetroArch's saves folder. Like any
emulator, such a core is supported only after a real save has been through it
(R13). Today that is the PSP and the GameCube and Wii cores.
Decided: 2026-12-14
- pc: a game's folders are packed into one bundle, and a bundle the sync replaced is unpacked over them
- pc: each emulator's rule says which game a save file belongs to, and leaves other files alone
- device: s_every_emulator

### R26 Versions of one emulator share its saves
An emulator and its forks keep saves the same way, each in a folder of its
own. Each one that is installed is its own tile, added when its saves are
found like any emulator (R10). They share one save for each game: on one
device and across devices, a save made in one is put in the others, by the
same rules as between two devices (R30, R31, R41). Which apps are versions of
which emulator is in the list of emulators (R81). That list is data: a new
fork needs a line in it, and no new version of the app.
Decided: 2026-12-18 (before: one version to a device, the first found)
- app: two versions of one emulator are two rows that share one save
- app: a version beside another keeps what the first one was given

### R28 What is kept beside a save goes with it
Some cores keep a second file beside a game's save and read the two together:
a Game Boy cartridge's clock (`.rtc`). It is not a save, has no history and is
never asked about. It is sent when its save is sent and arrives when its save
arrives, and at no other time, so two devices never send theirs back and
forth. A save that is here without it is given it.
Decided: 2026-12-19
- pc: a clock file is sent with its save and arrives with it
- pc: a clock moves only when its save moves, so two devices never send theirs back and forth
- pc: the server is asked once however often a folder is looked at, and a clock is not written under an open emulator
- pc: a save that is here without its clock is given it
- app: a clock file beside a RetroArch save reaches the server with it

### R29 Each emulator says which game files it is checked with
An emulator is never called supported as a whole. Its page in the app and its
line in the README name the kinds of game file a save can be tied to its game
from: "Any" where a save is named after its game, else the kinds the game's
code can be read out of. The two are one list, kept in the app.
Decided: 2026-12-19
- app: the README names the same game files for each emulator as the app does
- person: an emulator's page shows its game files

### R27 Switch is "Soon"
A Switch save is filed under its game's title number, and most Switch game
files give that number only with console keys, which the app does not carry.
An emulator works for every game file of its system or it is "Soon" (R13), so
Eden and its family are "Soon". One that was added before is no longer looked
after; its saves and what the server holds stay as they are.
Peanuts Native is held to the same rule and meets it: the only game file it
plays from is the `.nup` it makes itself, and every `.nup` gives the number.
Decided: 2026-12-19, changed 2026-12-23 (Peanuts Native)
- pc: a Peanuts Native game's number is read from its own game file, whatever comes first in it
- pc: Peanuts Native's saves are told by their number, and what it keeps beside them is left alone
- app: a Switch emulator is Soon, and one added before is no longer looked after

### R24 A save arrives only for a game that is here
A save is brought to a device only when that game's file is on the device.
Decided: before 2026-12-12
- pc: a save arrives only for a game whose file is on this device
- pc: a state for a game that is not on this device is not fetched

## 4. Safety

### R30 A save that looks wrong is held
A save that went back to an earlier version, was wiped, or was replaced by a
new game is held and the user is asked. So is one of several files that lost some of them while the rest are as they were:
a game that saves writes something. Ordinary progress is never held. Empty
space at the end of a save is not part of it: an emulator may write the same
save with it while a game runs and without it when the game is closed, and the
two are one save, not a change, not a clash and not a smaller save.
A new game is told by how much of the save changed, and only where that can be
read: a save whose contents move along when a value gets longer is compared by
its contents and not by their place, and an encrypted or compressed one, which
changes throughout whenever it is written, is not judged this way at all. Every
version is kept in either case.
Decided: before 2026-12-12
- pc: a save that goes back to an earlier backed-up version is held
- pc: a new game started over a save is held and never reaches the other device
- pc: normal progress is uploaded and every version is kept
- pc: playing on after a fetch is still plain progress
- pc: a save of several files where one file grew a little is plain progress
- pc: a save of several files replaced by another game's is still held
- pc: a save of several files that only lost some of them is held, and one a game wrote with fewer files is not
- pc: the same save with or without empty space at its end is no change at all
- pc: a save written without the empty space it had before is ordinary progress
- pc: a save written with empty space it did not have before is not a wiped one
- pc: two devices whose saves differ only by empty space do not clash
- pc: an old save written back without its empty space is still caught
- pc: an old save is caught without its empty space however long ago it was
- pc: a save another core could not read, and wrote its own behind, is held
- pc: a save written as text is plain progress when its values get longer
- pc: an encrypted save that changes throughout is plain progress
- pc: a readable save that turns into noise is still held
- pc: which of two text saves another came from can be told

### R31 Two changed saves are a clash, and the user chooses
A file that this server has already had from this device is not a changed one,
also when it is found in a folder gone back to: the server's newer save is
put in its place, and the old one stays in history.
Decided: before 2026-12-12, added to 2026-12-24
- pc: a saves folder gone back to brings its old saves up to date, and only one never sent is asked about
- pc: devices that start with different saves get a conflict, not an overwrite
- pc: a card that already holds the server's newer save is in step, not a clash
- pc: in a conflict the server's save can be taken, and this device's is kept in history
- device: s_clash
- device: s_clash_keep

### R38 Whatever is done to the folders, nothing is lost
Folders are the user's to rename, swap, copy, empty and move. Whatever they do,
a sync never destroys a save, never puts one game's save in another game's
file, and never stops working.
Decided: 2026-12-15
- pc: whatever is done to the folders, a sync never destroys a save, mixes two games or stops working

### R32 A missing folder is never taken for deleted saves
Nor is an answer from the server that is not a list taken for an empty server.
Decided: before 2026-12-12, added to 2026-12-16
- pc: an answer that is not a list is trouble, never an empty server
- pc: a missing saves folder is an error and marks nothing as deleted
- pc: a saves folder that lost every save is an error, not a set of deletions
- app: a saves folder that has gone is said, loses nothing, and a pass still finishes

### R33 Earlier saves can be put back
The save that is replaced is kept first, so a restore can itself be undone.
A restore that could not be done says why, and is never shown as done.
Decided: before 2026-12-12, added to 2026-12-16
- pc: restoring and then restoring back gives the original bytes and sync leaves them alone
- pc: a restored version survives an ordinary sync pass
- app: an earlier save kept here is put back, reaches the server, and the one it replaces can be put back too
- app: an earlier save that could not be put back says why, and is never called restored
- device: s_restore

### R34 There is no plan: saves move from the first look
Once a server is connected, saves sync from the first look, with nothing to
look over first. A game whose save here and on the server differ, and neither
came from the other, is a clash for the user (R31), asked about on its own;
nothing is overwritten. So a save made on a new device, in a game the server
already has a different save for, is never an upload over the server's.
Decided: 2026-12-14, changed 2026-12-20 (before: nothing moved until the user had seen the first-sync plan)
- pc: a new device with its own different save never overwrites the server or itself
- app: saves sync from the first look after a server is connected, with no plan
- app: on a new device, a differing save is a clash, not an upload over the server's

### R35 One emulator's trouble does not stop the others
Decided: 2026-12-14
- pc: one save that cannot be packed does not stop the emulator's other saves
- app: an emulator whose folder is gone stops no other, whichever it is
- app: an emulator whose look goes wrong in any way stops no other, and the server is not called away
- app: an error on this device in RetroArch's part of a look stops no other emulator

### R36 A save arrives whole
A save made of several files is put in place whole. If that is stopped
halfway, it is finished before the folder is read again, so a half-placed
save is never taken for the user's own and sent.
Decided: 2026-12-15
- pc: a save of several files stopped halfway is finished before the folder is read again

### R37 Removing a game leaves its save alone
A save is missing only when the save itself has gone. Removing or moving the
game does not raise a decision, and the save keeps syncing under its name.
Decided: 2026-12-15
- pc: removing a game does not make its save look deleted

## 5. Waiting

### R40 A save being written is left alone
Decided: before 2026-12-12
- pc: a file still being written is left alone
- pc: a card that is still being written is left alone

### R41 A newer save waits only while its emulator is on screen
A save file is put in place as soon as its emulator is not the app on screen.
If a game left open in the background then saves over it, that is a clash and
both are kept. It is one only when the emulator was running as the save was put
in place and has not been closed since, and the game was not started since: any
other has opened the new save, and what it writes goes on from it.
Decided: 2026-12-14, changed 2026-12-23 (before: guessed from the save's contents alone)
- pc: after a fetch, a save is only a clash when its emulator ran all the while and the game was not started since
- pc: a save is not written while its emulator is open, and is written once it closes
- pc: a game that saves its old progress over a save fetched under it is a conflict, not progress
- device: s_open_wait

### R42 A memory card waits until its emulator is closed
A running emulator keeps the card file open, so the card is only replaced
when the emulator's process is gone.
Decided: before 2026-12-12
- pc: the card is never replaced while the emulator is running
- device: s_card_wait

### R43 A save follows you in under a minute
From leaving a game on one device to the save being in place on another
device that is awake and can reach the server: under a minute. Devices on the
same network tell each other at once. One that was not told, because it is on
another network or the message was lost, sees it by looking at the server's
list while its screen is on. A save written as its emulator closes is a moment old
when it is first looked at: it is looked at again in seconds, not after the wait
for a save whose emulator is still open. A save written while its emulator stays
open goes in seconds too: a player may never close it. Once such a save has been
read, its next change within ten minutes waits until it has been left alone for a
minute, so a game that writes all the time does not fill the history with itself.
A memory card always has the minute while its emulator is open, as it is written
in pieces.
Decided: 2026-12-14
- app: a save sent by another device is noticed without being told
- app: a memory card save sent by another device is noticed without being told, and Disko does not call the earlier one synced
- app: a save written as its emulator closes is looked at again in seconds
- app: a save written while its emulator stays open is looked at in seconds, and one written without end once a minute
- pc: an emulator that was left is noticed however late Android says so, and once
- pc: the first change after a rest is read in seconds, and a save written all the time is not read at every write
- device: s_idle

### R113 A save made just before sleep goes before the device sleeps
A handheld is put to sleep with the game open, often right after saving. The
device is kept awake for the seconds it takes to look and to send, then let go:
at most two minutes, and not at all when no emulator is open and nothing is
waiting. While the screen is off an emulator left open counts as left, so no
save waits the minute it would wait in play (R43). Save states go the same way.
Without the server or a network the save goes on waking.
Decided: 2026-12-23
- app: a device put to sleep right after a save is kept awake until it is sent, and no longer
- app: asleep, a second save soon after another is sent without the long wait
- app: a save state made just before sleep goes before the device is let go
- app: the service hears the screen go off, and what is written after it
- device: s_sleep

### R44 Away from the server, the app says so in seconds
A server that cannot be reached is found out in seconds, once, and the pass
ends saying "Offline". It does not wait on each thing it would have asked.
Decided: 2026-12-15
- pc: a server found away is not tried again for a moment, then is
- app: the server being away is one line in the activity list, however many emulators and looks there are
- app: save states found the server away before any look did, and say nothing of their own
- app: a server that goes away in the middle of a look is said the same one way
- device: s_offline
- app: away from the server, the games are its kept list, and no game's files are asked about

## 6. Memory cards (PS2)

### R45 Disko is the save's status light
While an emulator is open, Disko is at the edge of the screen. He goes when it
is left, and he is never over the home screen or another app. He does not pop
up and says nothing by himself: he changes. Faded, the save is safe. With a
moving arrow, a save is on its way. With three grey dots, a save waits for
something that is no one's task, such as a server that cannot be reached. Two
bars mean that sync was turned off, and nothing else.
He is there within a second or two of the emulator opening, also while the app is
still asking the server: he then has the grey mark and says "Checking the
server", as nothing may be called synced yet.
Bright, with a red mark, something needs the user. That stays until it is decided:
a game writing its save meanwhile does not turn it into an upload. While he is there the server
is asked every half minute, so that he never calls a save synced that another
device has saved over since.

The emulator is open while it is on the screen. Leaving it, or putting the device to sleep, is leaving it, and
coming back is opening it again: the game is still the one being played for as long as the emulator was not closed.

What he shows is about the game being played, and about no other. Which game
that is comes from two things: the save the open emulator has written, which settles it, and
before that the game's file being read by itself. Many files read together are a
list being drawn, not a game, and only games the emulator can play count. As long as the game is not known he speaks of the
emulator: a newer save waiting for any of its games is shown, as it has to be
loaded before that game is started, and nothing else is. Pressed, he counts what is synced and what is not on the server.

Pressed, he shows the game, how its save stands, when it last synced, and one
button when there is something to do: "Load" for a newer save, "Review" for a
decision, "Open" for the game's page, "Resume" when sync is paused. A newer save
is not put in under an open emulator: after "Load" he asks with "Restart", as
what was not saved in the game is lost, and the app closes the emulator, puts the
save in place and opens the emulator again. A game that is not on the server is
asked about once, bright; after that it is the grey mark. A game whose file does not say which saves are its own (R29) has
the grey mark too: that no save was found then says nothing.

He can be moved along either side. Pushed to the edge, only a sliver of him
stays, in the colour of how things stand; pulled, he is back. He never takes the
controller. One setting turns him off, and sync goes on either way. It works the
same for every emulator.
Decided: 2026-12-20, replaced 2026-12-22 (before: he answered once, in words, when an emulator opened)
- app: an emulator that opens with its save in place is safe, and one question to the server settles it
- app: Disko is there while the server is still being asked, and does not call the save synced before it has answered
- app: a decision stays in view while the game goes on writing its save
- app: a newer save is shown for the game it belongs to, and lands once the emulator is left
- app: with the server out of reach that is said, never that the save is synced
- app: switched off, nothing is shown, and nothing else is ever met with silence
- app: what is wrong with another game is not said over the game being played
- app: a game that is not on the server is asked about once
- app: two bars mean that sync is off, and a question that was begun stays until it is answered
- app: a game of a file type its emulator's saves cannot be told by is never called safe
- app: the game being played is still the one after going away and coming back, until its emulator was closed
- app: a folder is the emulator's own only once it has been seen to save there
- app: Disko is there while an emulator is open and gone when it is left, and changes without a word
- app: Disko's button opens the page of the game, also when the app is already running
- app: pushed to the edge a sliver of Disko stays, and he is there again when pulled
- app: Disko is dragged by a finger, whatever happens meanwhile
- pc: the game being played is the one read by itself, or the one that saved
- pc: only games the open emulator can play say which one it is playing
- pc: when a save last synced is when it did, not when it was first seen
- device: s_disko

### R46 What is waiting is shown, never asked
An installed emulator the app can look after whose saves have not been found
is shown on the status page (R100) as waiting: its tile says "Save once to
start", dimmed and without a mark. It is not asked about, and there is
nothing to set up. One turned off says Off (R14).
Decided: 2026-12-20, changed the same day (before: it was asked for on the home page until set up or declined)
- app: an emulator waiting for its first save is shown, and nothing is asked

### R50 The cards are the card files in the folder given
Decided: 2026-12-14
- pc: a game on the second card is synced from the second card
- pc: a second card that is not there does not stop the first

### R51 One game is moved, the rest of the card is untouched
Decided: before 2026-12-12
- pc: a game saved on one device arrives on the other's card, and its other games are untouched
- pc: a card the server returns with another game damaged is refused
- device: s_card_join

### R52 A card the emulator has not formatted yet can take a save
Decided: 2026-12-14
- pc: a card nothing has used yet becomes the server's card, and further games are joined onto it
- pc: a card that is neither formatted nor blank is left exactly as it is

## 7. Save states

### R60 Newest wins, nothing is asked
The newest save state of a slot wins on every device. A
state travels as fast as a save does (R43): it goes when the emulator is
left, other devices are told, and one that was not told notices. Only the core
that made a state can open it, so another core's is never put over it. A state
deleted on a device stays deleted there; a newer one made in that slot on
another device is a new state, and arrives.
Decided: 2026-12-13, added to 2026-12-16, 2026-12-22 (another core's state; two files for one slot) and 2026-12-23 (a slot deleted once)
- pc: another core's state is never put over this one's
- pc: a state is not replaced when the copy of it could not be kept
- app: a state goes as soon as the emulator is left, and one sent by another device is noticed
- pc: a state made on one device arrives on another, slot by slot
- pc: a state is left alone while it is being written or the emulator is open, and one deleted here stays deleted
- pc: a slot deleted here takes a newer state made elsewhere, and never the deleted one
- pc: a state that has not been touched is not read again
- pc: what the last look at the states found is the same when read back

### R61 Save states of other emulators
The states of every emulator the app looks after are synced, as its saves are.
Its states folder is not asked for: an emulator keeps it beside its saves
folder, so the one says where the other is. The second folder row on its page
shows it, and there it can be changed or taken away; nothing else is disturbed.
Its states follow R60. A state is tied to its game by the code in its name, and
is put on another device under the name the emulator there reads. Two emulators
that name their states alike keep them apart on the server, because neither
opens the other's. The copies an emulator keeps for its own use (a backup, an
undo) are not states and stay where they are. A game with states only uploads
by itself like one with a save (R92).
What has been through a real device, and what has not, is said in the README.
Peanuts Native has no save states, so there are none to sync.
Decided: 2026-12-19, changed 2026-12-22 (before: only after a real state of its own had been through, and in a folder the user added)
- pc: two emulators that name their states alike keep them apart on the server
- pc: a state whose fingerprint on the server is not the file's own is still in step, and moves only when it changes
- app: every emulator's states are found from where its saves are, and sync without being asked about
- app: a state goes only to the emulator it is filed under, whatever its name looks like
- app: a state in a folder of its own for each game goes back to that folder
- app: states of two emulators for one game are told apart on its page
- app: PS2 states go by the disc's code, and those of a game the server lacks are said to be not on the server
- pc: each emulator's state names give the game and the slot
- pc: a state of another emulator goes to a second device under the name the emulator there reads
- app: a states folder given by the user is the one used, and saves never wait for it
- app: a states folder taken away again leaves the states on both sides as they are
- device: s_states_azahar
- device: s_states_held

## 8. Screens

### R70 One row, one button, one word
Every emulator has the same row. A row has one button, and every button in
the app is one word.
Decided: 2026-12-14
- pc: every button is one word
- pc: every button in the app is one word

### R71 A mark says how it stands, by shape and by colour
An emulator and a game carry the same small mark, at the start of the line
under their name and never on their picture. There are four: a check in green
for synced, two turning arrows in orange for on its way, a cloud struck through
in grey for a game that is not on the server and will not go there by itself,
and an exclamation in red for a decision or a failure. What the user has to do
nothing about is never raised as if they had to. They differ by shape as well as
by colour, and each stands out from the card it is on by at least 4.5 to 1. The
mark is not said again in words beside it: after it stand the system, or the
emulator where a list has several, and when it was last saved. A screen reader
says the mark in words. The picture of a game that is not on the server is
dimmed. A card carries the worst of its games: a game and its emulator are
judged by one test and never disagree. An emulator waiting for its first save,
or off, carries none and is dimmed.
Icons and marks are drawn in one modern set of the app's own, rounded and
filled; the retro look is for Disko, the headings and the text.
Decided: 2026-12-14, changed 2026-12-16, 2026-12-20, 2026-12-21 and 2026-12-22 (before: a pixel check or cloud on a dark square in the picture's corner, with the status in words)
- app: a game whose save cannot be told from its copies is not marked synced for its save states
- app: an emulator's mark is the worst of its games
- app: a game's card and its emulator's card never disagree on what needs the user
- app: every mark has a shape and a colour of its own, and is read easily on its card
- app: a game played on save states alone carries a mark as well
- pc: a mark stands before the line under the name, never on the picture
- pc: an emulator not added is offered and never asks for the user
- pc: Unlock is asked of an added emulator exactly when its saves are locked away

### R103 Syncing is said while a save moves
A look that finds nothing to do is not a sync and is not shown: no words, no
arrow, no working Disko. They appear from the moment a save or a save state
goes up or comes down, until that look ends, and when the user has pressed Sync.
The start of the app is one look, not two.
Decided: 2026-12-22
- app: a look that moves nothing never says syncing, one that moves a save does, and so does one that was asked for

### R72 Every screen says the same thing
What the status page says, what an emulator's page says, and what a card behind a button
shows are worked out from the same facts at the same moment. A save that was
downloaded is as old as it was on the server: arriving is not playing.
Decided: 2026-12-14
- pc: the Saves page and the home screen agree about an added emulator
- pc: what a screen reads of a save does not change while it is being read
- pc: a save that was downloaded is as old as it was on the server
- pc: a state that was downloaded is as old as it was on the server

### R73 Disko helps; the screen does not need him
Disko is at the top left of every page, in the same place, and speaks only when
there is something to say: a decision, something happening now, or what the page
needs. His words take the place of the page's name, are never cut off, and are
gone when they no longer hold. Pressed, he goes to what he speaks of; silent, he opens Activity.
Every screen is still understood without reading him: what each thing is and
what to press is on the thing itself. One mascot per screen.
Decided: 2026-12-13, changed 2026-12-20 and 2026-12-22 (on every page, and silent when there is nothing to say)
- pc: Disko is in the bar of every page, and nowhere else on it
- pc: what Disko says in the bar is made to fit it, never cut off
- person: walk

### R76 Trust is earned outside the app
The app works in the background, and people are not in it. That a save is safe
is seen where they are: on Disko, while the emulator is still open, seconds after
the save was made (R43, R45). An arrow is shown up for a save that goes and down
for one that comes, and only what is done is called synced. The notification
names the last save that moved, and when. The icon in the status bar does not
change. The home page is for checking and for the rare decision.
Decided: 2026-12-15, changed 2026-12-22 (before: a pop-up over the home screen after a game was closed)
- app: a save that goes is an arrow up, and is called synced only once it is
- app: while a look is still going the arrow stays, and nothing is called synced
- app: a save that comes is an arrow down
- app: a save of another emulator that arrives does not say which game is being played
- app: a save that cannot go for want of a connection is waiting, never called synced

### R77 Nothing is shown over other apps
Outside the app and an open emulator, the app shows nothing on the screen but its
notification: no pop-up, and no Disko. The notification is a silent line, says
when a save needs a decision, and opens the app. Where the app may not appear
over others, what Disko would ask over an emulator is Android's own message,
once for each opening.
Decided: 2026-12-15, changed 2026-12-22 (before: Disko and a pop-up over the home screen)
- app: with no emulator open nothing is put over the screen, whatever moved or needs a decision
- app: where the app may not appear over others, what needs the user is Android's own message, once
- app: a save that needs a decision is in the notification

### R74 Words
The server is called "server". The word "core" does not appear. No other
app's look is copied. Everything the app says is formal: plain, standard
words, no slang, nothing colloquial. The one exception is Disko, whose own
speech is informal. That is his character, and it is given to nothing else.
It is said in as few words as will do, and by what is seen before what is
read: nobody stops to read a paragraph. Every decision about a save is the same card, whatever is wrong. A decision has a heading, the things to
choose between, and buttons, and no sentence. The emulator whose save it is
is shown by its icon, as a game can have a save in several. What cannot be undone is said at
the moment it is about to be done. And it is logical: one look, in order, says
what is asked and what each button does. A button names what it
does. One action has one word everywhere: Upload and Download for anything
that moves, Restore only for an earlier save, Continue for choosing which of two
saves to go on from, Review for opening what needs a decision. No word has two meanings,
and nothing is said twice on one card. A game is uploaded or downloaded, never
sent and never synced; only saves sync. A label, a heading and a state are
names, not sentences ("Not on server", not "Going to your server"). Sentences
are left to Disko, to Activity, which is a log, and to the warning before
something that cannot be undone. A page about one thing names it, and so does
every line about one game: "1 game uploaded" does not say which. A label says what it is about
("Last save", "Game file"), and no words lean on something said elsewhere ("the
other one", "needs you").
Decided: 2026-12-13, added to 2026-12-21 (games upload and download, labels are names)
- pc: the word core is never shown
- pc: no label or button is slang
- pc: nothing outside Disko's speech is worded as talk
- pc: a page's name is never replaced by what Disko says
- pc: one action has one word on every button
- app: a choice between two devices names the other one
- pc: no screen has a sentence longer than a glance, and a decision has none
- pc: a game is uploaded or downloaded, never sent, and no label says your server

### R75 A screen is read by someone who was told nothing
A person works out what the app does from what a screen offers. So every
control traces to a rule here, and an option offered for one thing is offered
for its counterpart or for neither. A device check passes only when the
screen, looked at as a newcomer would, says what the rules say.
Decided: 2026-12-15
- person: walk

### R79 A page keeps its shape
A page has one structure, the same for every game and every emulator: the
same parts, in the same places, each said the same way. A game's page has two.
On the left the game: its picture, its system, when it was last
played, how many saves and how many save states it has, and what can be done with
its file. On the right the decision to make, if there is one, and under the heading Save history one history of every save and every save state it has on this
device and on the server, the save in use first and then the newest, whichever emulator or app
made it. A mark stands by what it is about: synced by the save in use, "Not on server" by the game's
file, and a decision by the decision, which names what is wrong ("Save conflict") before it asks. Nobody has to press Disko to learn what the matter is. Each starts with the file's own name as its emulator wrote it, because
that is how a player knows a save for theirs. Under it: save or save state, what
made it, when, which device, and its size. The device is the one the save was
first seen from, and stays that one when the server lets go of its oldest copy
and another device's copy of the same save is left. The save in use says Current, and the
earlier ones have Restore, where this device can put them back. A name that is
not known until the save is downloaded is said as the server has it. The app
ties a file to the server's game itself (R90): it does not say how sure it is,
and it does not ask which game a file is. The one part that comes and goes is a
decision the user has to make: it stands above the history, seen without
scrolling.
Decided: 2026-12-18, changed 2026-12-22 (one history in place of save, states and earlier saves; the real names; every line of saves the server has)
- pc: a game's page has the same parts for every game
- pc: a decision stands above the history on a game's page
- app: a game's history has every save and state, on this device and on the server, whoever sent it
- app: a save is called what its emulator called it, not what it was packed as
- app: a save in a game's history is said to be from the device that sent it
- app: a save keeps its device's name when the server drops its first copy
- person: walk

### R108 An inner page is the home page's frame
Every page opened from another has one bar, of the height the sections' bar
has, and under it nothing but its content. In the bar: Disko, the way back and
the page's name on the left; its tabs
in the middle; its few actions on the right. There is no second row of controls, no list down the
side and no scene beside the page: what was in one is a tab, an icon in the
bar, or a card to open. The page's name is always there: what Disko says stands after it, never in its place. Cards are in pages swiped to left and right, as on the
status page; a long list has its letters along the foot. A setting is one line,
pressed anywhere on it. LB and RB move between the tabs in the bar, one step at
a time and never round the end, and stand on either side of them: where they
are shown they work, and a page without tabs shows neither. The tabs are in the
middle, and give way sooner than the page's name is cut. Setup alone keeps Disko's scene, a page at a time.
Decided: 2026-12-21 (the inner pages still looked like a desktop program)
- pc: every inner page has the one bar, with no list down the side and no second row of controls
- app: the letters along the foot lead to the page that holds them
- app: LB and RB go one tab to the side and stop at the last
- app: the tabs are in the middle of the bar, and move aside before the page's name is cut
- pc: LB and RB move between the tabs of an emulator's page, and are shown beside them
- person: walk

### R107 One look
Every page is drawn the same way: a dark, warm page with an orange glow
behind it and nothing else, no lines or pattern; panels that are flat and straight-edged, standing off the page by
one hard shadow, with no outline; buttons that are flat with round corners, the same on every page; and the outline in the accent only around
what the controller is on. An emulator and a game are the same card
everywhere: one size, chosen as the largest of which three rows fit the
screen, with its picture filling the same square at the top, whatever shape
the picture came in. There is one scale, chosen from the screen alone: cards are
drawn to it, and everything round them (bars, buttons, text, on every page) is
drawn one fixed step larger, so it has the same proportion to a card on every
device. No page has sizes of its own. The keyboard covers part of a page; it never shrinks it. Text is in the app's pixel faces: blocky
capitals for names and buttons, a terminal face for sentences, the arcade face
for the app's name. Colour is the accent for
what the controller is on and for the main button, and orange for what needs
the user. The marks (R71) and the icons of a save and a save state have colours
of their own, by what they mean. Icons are the app's own set: filled, with round corners. Pixel art is
kept for Disko.
Decided: 2026-12-21 (from the landscape mockups: "Warm", with straight edges)
- pc: panels have no outline except around what the controller is on
- pc: every button is flat with round corners
- pc: a button stands out from the panel under it, in the dark theme and the light one
- pc: emulators and games are drawn by the same card
- pc: every page is drawn at the one scale, in the same few sizes of text
- app: a card is the largest of which three rows fit, on a square and on a wide screen
- app: what is round the cards is one fixed step larger than they are, and the cards keep their size and three rows
- pc: the page behind everything is a plain colour and its glow, with no lines across it
- pc: every page stands on the same background, setup too, with no light of its own
- person: walk

### R78 A controller is enough
Everything can be reached and pressed with a controller alone, and what it is
on is always marked. Opening a list stands on its first line. Coming back to a
page, by controller or touch, finds it as it was left.
Decided: 2026-12-15
- device: s_controller

## 9. The project

### R80 Private things stay private
No device serial, email, Windows user name, token or key is ever committed.
Notes, device data and logs live in the git-ignored `private/` folder.
Decided: 2026-12-12
- pc: a changed server copy is a conflict, and errors never contain the token
- pc: nothing private is in the files that are published

### R81 The list of emulators follows the Obtainium Emulation Pack
PixelRelay recognises every emulator in the
[Obtainium Emulation Pack](https://github.com/RJNY/Obtainium-Emulation-Pack).
`python android/qa/emulator-list.py` says what the pack has that the list
does not, and `--write` adds it. Recognising is not supporting: a new one is
"Soon" until a real save has been through it (R13). One that was taken out on
purpose is named in that script and is not added again: Flycast, 2026-12-23. The
app takes a list from outside only when it is newer than its own, so an older one
does not bring back what was taken out.
Decided: 2026-12-14, changed 2026-12-23 (Flycast taken out)
- pc: the list of emulators is well formed, and no app is listed twice
- pc: an emulator taken out on purpose is not in the list, and is not added again
- app: an older list does not bring back an emulator that was taken out

## 10. Games

### R90 Games are listed from the folders the user gives
The games on a device are the files in its games folders. Each is tied to the
server's game by name or by contents. The app does this itself and never asks
which game a file is (R79). A save or a save state kept beside a game is not a
game: whatever name the app knows one by, it does not list.
Decided: before 2026-12-12, changed 2026-12-18 (before: a tie could be made by hand)
- pc: a save or a save state beside a game is not listed as a game, whichever emulator made it
- pc: device and server games are put side by side
- pc: links are kept on the device and dropped only for a reason
- app: games are the files in the folders given, tied to the server's by the app itself
- app: a game with saves in two emulators is the same game for both, and has its picture on each page

### R91 Games folders are looked for, and the user can add or scan again
A folder the user adds always counts, also while the app is still looking.
Scan looks for new folders and reads the ones there are again, so a game put in
or taken out since is seen at once, and the page says
"Updated" beside the button. It says "Nothing new" only when that is so.
Decided: before 2026-12-12
- pc: the games folder is found by what it holds
- app: a games folder added while the app is still looking for one is kept
- app: a games folder added while the app is looking for one is never lost
- app: Scan sees a game put into or taken out of a folder it already has
- pc: a playlist of discs is one game, and a games folder is found on each storage
- device: s_games

### R119 A downloaded game goes where games of its system are
The user names one main folder, and the app finds the system's folder in it: the
same for every front end and emulator, and none is asked for. It is the folder
that holds this system's games, however its name is written: short (`gba`), in
full (`Game Boy Advance`), with its maker (`Nintendo - Game Boy Advance`),
whatever the capitals, spaces and dashes. No front end is named or treated
apart, so one nobody has heard of works the same. When several folders do,
the one with the most; when none does, the one with the common name. Only when
there is no folder for the system is one made, under the short name in widest use
(`gc`, not `ngc`).
A device with no games is a normal start, not a fault. System folders made ahead
by a front end are found while they are still empty: three or more of them side by
side, with nothing in them but lists and notes, and only when no games were found
at all.
With no folder at all, a new one is offered on each storage with its free space,
the card first.
Decided: 2026-12-23
- pc: a game goes to the folder that holds its system's games, then to the common name, then to a new one
- pc: a system's folder is known however its name is written, and no name stands for two systems
- pc: a new system folder has the short name in widest use, and the app reads it back as that system
- pc: system folders are found while still empty, and only when there are no games
- app: with no games folder one is offered on each storage, the card first, and a download goes into it

### R92 A game goes to the server when it has a save
A save cannot sync until its game is on the server, and that is not the user's
to know: they played a game and want to go on with it on another device. So a
game on this device that has a save or a save state, and is not on the server,
is uploaded by itself, its save after it. It makes no difference when it was
played, or whether what it has is a save or a state. A game that was never saved
in is not uploaded by itself: a whole library never goes up unasked, and a
server is filled from the PC (R106).
Settings has Upload played games, which is on until it is turned off. Nothing is
uploaded before setup is finished: its last step says how many games will go and
how large they are together, with the switch beside it. A device where uploads
were turned off before this rule stays off.
It goes only over Wi-Fi, never over mobile data. The save carries the mark of
something on its way, and its emulator's card says "Uploading" and how many
games, or "Waiting for Wi-Fi". When it cannot go by itself (the setting is off,
the the server takes no games from this device, or the user took the game off the
queue), the save stays on this device. That is a fact and not a warning: the
game and its emulator carry the struck-through cloud (R71), nothing is raised,
and what Disko shows over it is in R45. A save on a memory card is no different: it is told by the code of the game's own disc. The game's own page has Sync, with the size,
which sends the game and its save. Any other game moves only when the user picks
it in Games (R97).
No game is downloaded by itself.
Decided: before 2026-12-12, changed 2026-12-20 (before: no game moved by itself), 2026-12-21 (no part of its own), 2026-12-22 (a game that cannot go by itself no longer asks for the user), 2026-12-22 evening (on until turned off, where it had been off since that morning; a state counts as a save; said at the end of setup)
- app: a game with a save uploads on a new device without a setting being touched, and one never saved in does not
- app: nothing is uploaded before setup is finished, and its last step says how many games and how large
- app: a device where uploads were turned off before stays off
- app: a game with only a save state is uploaded by itself as well
- pc: a save on a memory card whose game is here and not on the server is listed as that game's, and becomes the game's own save once it is there
- app: a save on a memory card whose game the server lacks is said to be not on the server, on the emulator's page and by Disko
- app: a game taken off the queue is said to be not on the server
- app: a game on its way is said to be going once, however often the app looks meanwhile
- app: a save whose game cannot go up by itself is said to be not on the server, and never asks
- app: Sync on a game's page is there exactly when the game does not go by itself
- pc: a game is sent in exact pieces and then completed
- pc: a game is fetched into a file
- pc: a refused piece cancels the upload
- app: a game with a save that is not on the server is sent by itself, and its save after it
- app: no game is sent by itself over mobile data
- app: a game without a save, or one already on the server, does not move by itself
- app: a game on its way up is said as an upload, never as a sync
- device: s_games

### R96 Games go up in a queue that survives
Every game on its way to the server waits in one queue kept on the device,
smallest first. One game is sent at a time, several of its pieces side by
side. The server then needs a while to put a large game together and list
it; the next game is sent meanwhile, and each game is done as soon as the
server lists it, never held back by the rest. A game cut off on its way, by the connection,
sleep or a restart, carries on from the last piece the server took while the
server still holds them (a day), and starts again after that. That holds for a game the
user picked whatever Upload played games is set to. Cancel ends it for good
(R110).
Decided: 2026-12-20, changed 2026-12-21 (before: each game waited for the one before it to be listed)
- pc: an upload cut off carries on from the last piece the server took
- pc: an upload the server no longer holds starts again from the first piece
- app: the queue is kept across a restart, and goes smallest first
- app: a picked game that was cut off goes on by itself, with Upload played games off
- pc: pieces go side by side, and each is sent once and whole
- app: the next game is sent while the server puts the last one together
- app: a game is done when the server lists it, not when the whole batch is

### R98 A pick can go up later, while the device charges
In Games, games picked to send can go now, or later: "Later" keeps them in a
queue of their own on the device, across a restart, and they go up, smallest
first, only while the device is charging and on Wi-Fi, so a large upload is
done overnight and not on the battery. Activity says when they were put
there, and the queue lists them (R110).
Decided: 2026-12-21 (agreed on 2026-12-20: the schedule is for bulk uploads in Games)
- app: a game picked for later goes up only while the device charges on Wi-Fi
- app: games picked for later are kept across a restart

### R97 Games is where games are moved on purpose
The page for moving games between this device and the server is called
Games, and is opened by name from the status page. It has three tabs under
the bar: Upload, what only this device has; Download, what only the server
has; Remove, what both have (R111). Beside them is the room left on this
device. A system is a card; opening it shows its games, with a box for each
and one for all, and what can be done with them once one is ticked. The bar
has Search, Sort (name, size, last played) and Queue (R110). Search looks through
what the open tab lists, so on Download it finds games that are only on the server;
what it finds is ticked and moved as anywhere on the page. A games folder or
a server is asked for on the page itself, and only while there is none.
Decided: 2026-12-20, changed 2026-12-21 (before: a list of emulators and systems down the side) and 2026-12-22 (Remove, Search, Sort and Queue; the folder and server buttons left the bar) and 2026-12-23 (Search covers the tab; before, only games on the device)
- app: a search on Games finds what its tab lists, a game only the server has too
- app: Games sorts by name, size and last played
- person: walk

### R110 The queue
Queue, on Games, is every game on its way in either direction: what failed
first, then what is moving, what waits, and what was put off until the device
charges (R98). Each has Cancel, one that failed has Retry, and one put off has
Now. Cancel takes that one game off and no other, for good: what was sent of it
is let go of, and it is not put back by itself. A game the server already holds
whole and is taking in has no Cancel. One that failed stays until it is tried
again or cancelled, and says why in plain words, never in the system's own:
those go to the log. Games can be added while others move. Those that would go
up by themselves are listed only while Upload played games is on (R92).
Decided: 2026-12-22 (before: one Stop for everything, and no list)
- app: cancelling one game leaves the rest going, and says nothing of a failure
- app: a game cancelled is in no queue, and is not put back by itself
- app: a game that failed stays in the queue until it is tried again or cancelled
- app: a game that could not be written here says so in plain words
- app: games put off are in the queue, and those held back by the switch are not

### R111 A game can be removed from this device
To make room, a game can be removed from this device: on its own page, or
ticked in Games. It is offered only for a game that is also on the server. The
app asks once, then asks the server again, and removes the game only when the
server holds every file of it at the same size; otherwise it stays and why is
said. Only this device's copy goes. Its save stays here and goes on being
synced (R37), nothing on the server is touched, and a file another game here
also needs is left.
Decided: 2026-12-22
- app: a game is removed only when the server holds the same file, and its save stays
- app: a game of several files is removed whole, and a file another game needs is left
- app: a game is never removed while the server cannot be asked

### R95 A control does what its words say
The words on a control are a promise. A control that opens a page opens the
page those words name: the page carries the same words at its top, and holds
exactly what they name, all of it and nothing else. A number beside the words
is how many things are on that page. Nothing is opened in place of what was
named, however close: "Local only" opens local-only games, never one
emulator's page. What a control counts and what its page lists are one list.
Whether a path makes sense to a person is still for a person to judge (R75);
this rule is the part of it a check can hold.
Decided: 2026-12-20
- app: every line of the home rail opens the page its words name, holding exactly what they name, for libraries of every shape

### R94 A game of several files is one game
A game is its entry file and every file the entry names: a playlist (`.m3u`)
names its discs, and a disc sheet (`.cue`, `.gdi`) names its tracks. The whole
set is listed, sent and fetched as one game, and is kept in one folder on the
server. Nothing is taken for part of a game because of its name: discs that no
playlist names are separate games. A playlist whose discs the server already
lists as games of their own is shown disc by disc, as the server has it.
A game may have a folder of its own on the server, of the same name, also when it
is one file: it is fetched as that folder, its files under their own names.
Decided: 2026-12-19 (before: a game of several files could not be sent or fetched), 2026-12-24 (a folder with one file in it)
- pc: a playlist is one game with every file it names, down to a disc's tracks
- pc: a disc sheet and its tracks are one game, and a file no sheet names is its own
- pc: a playlist of discs is one game, and a games folder is found on each storage
- pc: a disc's name says which disc it is, and its playlist which game it belongs to
- pc: a game's other files are sent into its folder on the server, and fetched one by one
- app: a game of several files is sent whole into one folder on the server
- app: a game of several files is fetched whole, and is a game here only once every file has arrived
- app: a game of several files that was only partly sent is sent again, and only what is missing
- app: a game with a folder of its own on the server is fetched as the file it is

### R93 The server comes back after a restart
The helper that sets a server up on a Windows PC asks once whether the server
should start when the user signs in to Windows, and then sees to it itself: it
does not rely on Docker Desktop's own setting. Run that way, or run again by
hand, the helper only starts the server: it asks nothing, installs nothing and
changes nothing of the server's. Docker Desktop is found wherever it was
installed. The server still needs someone to sign in to Windows.
Decided: 2026-12-18
- pc: the server helper brings the server back after a restart

### R125 RomM's own setup makes the console folders
RomM asks which consoles a new server is for and makes their folders, and its
guide says how games are laid out in them. The helper and the README leave that
to RomM and point to it: the helper makes no console folder, and never moves,
copies or sorts a game. The helper ends with what is left for the user to do, in
order: the account and the consoles, the games, the handheld. The README has the
same steps.
Decided: 2026-12-24
- pc: the server helper leaves the console folders and the games to RomM
- pc: the server helper ends with the same steps as the README

### R106 The server's games come from the PC
A server is filled from the PC: the games are copied in bulk into its games
folder, one folder per console, and the server scans them. That is what RomM
recommends, and it is the only way that suits a large library. PixelRelay does
not stand in for it, and does not show the server's own pages inside the app:
Settings has Website, which opens them in the device's browser.
Setup has a step for it: how many games the server holds, and this device's
games it lacks, by the folder each goes in. Scan asks the server to look again.
A game only on this device can be uploaded from it, in Games or on its
emulator's page (R92, R97). A game copied to the server from a different file than the one on
a device is a different game, and their saves do not meet; the README says so.
Two devices need no first sync between them: each settles its own saves, and a
save that differs from the server's is asked about on its own (R34).
Decided: 2026-12-21
- app: setup says how many games the server holds, and which of this device's games it lacks, by folder
- app: Scan asks the server to look for games copied to it
- pc: the server's own pages open in the browser, never inside the app
- app: two new devices with different games need no first sync between them
- person: walk

## 11. Not done yet

Known limits, written down so they are not rediscovered. None of these has a
check, because none of them is built.

- An emulator whose saves are kept somewhere other than its own storage and
  the games folders is found only when a place is pointed at (R11).
- PokeDaisy's saves carry nothing of their own to be found by: it is set up by
  pointing at a place (R11). melonDS's are told by their ending alone, and a
  save is tied to its game by the game file's name.
- App storage is reached through Wireless debugging. The goal is a way that
  needs no debugging setting. Some emulators offer their own files to
  Android's folder picker (on the test devices: RetroArch, Dolphin, Eden,
  Cemu), which is a lead and has not been proved.
- Other cores that are whole emulators inside RetroArch, or that share one
  memory card between games (the PS2 core, for one), are not synced.
- A newer PS2 save lands only once its emulator is fully closed (R42).
- Two builds of RetroArch, or two forks of a PS2 emulator, on one device: one
  of them is looked after (R26 covers every other emulator).

## 12. The app's pages

### R100 The status page
The app opens on the status page. What the user came for, the emulators and
the games, takes the screen; everything else is one slim bar along the top,
and Android's own bars are hidden. In the bar's middle are the app's five
sections as icons, Emulators, Recent, Games, Activity and Settings, the one
on show with its name, moved between with LB and RB or a touch; the bar and
its sections are the same on each of them. On its left is Disko beside the
app's name; what he has to say takes the name's place, so nothing on the page
moves, and pressing him opens it. What a section adds on the right never
reaches the sections or their LB and RB: at most three buttons. On its right are Search and
Sync, two arrows in a circle, lit while something moves. How things stand is on
the cards and with Disko, not on that button.
Emulators is one card per installed emulator the app can look after, those
that need the user first; every other card keeps its place, whatever its
saves are doing. Recent is the last games played. Both are pages of
one grid of the same card (R107), swiped to left and right. No page the app
opens on is a list of every game.
Decided: 2026-12-20, changed 2026-12-21 (one slim bar, after NeoStation; no row for Disko) and 2026-12-22 (Sync is a button and no longer a mark)
- pc: the status page is one slim bar with the five sections, and pages of cards under it
- pc: Android's own bars are hidden while the app is open
- app: three buttons in the bar never reach RB, on any width
- app: the status page has one tile per emulator the app can look after, those that need the user first
- app: a card keeps its place on the home page unless it needs the user
- app: a tile says all synced only when everything of that emulator is in sync and its folder is trusted
- person: walk

### R101 Inside an emulator
An emulator's page has two tabs in its bar. Played is every game with a save or
a save state, what needs the user first and then the last played first. All
games is every game it can open, A to Z, with the letters along the foot; one
never played shows its system and no mark. Each is the one card: its cover, its
name, and under it its mark, its system and when it was last saved. The page
opens on Played. There is no button to sync them all, because they sync by
themselves (R06). Search and Settings are icons in the bar. Turned off in its
settings (R14), its page closes.
Decided: 2026-12-20, changed 2026-12-21 and 2026-12-22 (before: a tab called Saves with an Upload card in it, and a card for each system)
- app: an emulator's page is what needs the user, then its saves, a save whose game is uploading among them
- app: Played is what needs the user, then the last played first, a game with only a save state among them
- app: under a game's name stand its system and when it was last saved
- person: walk

### R109 Activity
Activity is what the app did, by day, newest first. A line about a game is its
picture, its short name, one or two words and the time, and opens that game; a
problem also says why. The same thing said several times on end is one line
with how often. It can be narrowed to problems, saves or games. Sizes, file
names and exact times are in the logs that can be shared, not here. A save
state is a line of its game as a save is.
Decided: 2026-12-22 (before: whole sentences in one long list)
- pc: a line about a save is its game and one or two words
- pc: what went wrong with a save is a problem, and says why without sizes or times
- pc: games that move are told apart from saves
- app: a save state that moved is a line of its game, and a save that arrived is said once
- pc: a line about an emulator or the server is no game, and only a failure is a problem
- app: Activity is by day, and the same thing on end is one line

### R120 An emulator is known before its first save
A new device gets a game's save and its save states before the game is first
played. An emulator's saves folder is known as soon as the emulator has made it,
which it does the first time it is opened: by the folders it makes, in its own
app storage or wherever the user keeps them. One that saves beside its games is
known by where its games are, and is trusted once it is seen to save there. The
folder for save states is made if it is not there yet, and so is the memory card
of a PS2 emulator that has started no game. An emulator opened for
the first time is looked at while it is open. Where it could be more than one
folder, the one it writes in as it is opened is the one, be it only its log;
where that does not tell, it waits for its first save (R19), and Disko says that the server has a
save for the game being played.
Decided: 2026-12-23 (before: an emulator was known only by a save found in its folder)
- app: every emulator has a way to be known before its first save
- app: an emulator is known by the folders it made when it was opened, before there is a save
- app: an emulator whose folder the user picks is found by what it made there, wherever that is, and not RetroArch's own
- app: of two folders an emulator could be using, the one it writes in as it is opened is taken
- app: a new device gets the save of a game before the game is first played
- app: RetroArch's save states are looked after from the first look, where its settings say
- pc: a PS2 emulator that has no memory card yet gets one with the server's save on it

### R121 Disko calls a save safe only when it was looked for
Android tells the app at once of a save in an ordinary folder. It cannot for one
in an emulator's own app storage, so the emulator that is open is asked about
every few seconds whether it has written a save or a save state: it alone, and only for the
times of its files. A new save turns Disko to on its way at once, until a look
has sent it. Where the folder cannot be reached, he says that the saves cannot be
checked, and calls nothing safe.
Decided: 2026-12-23 (before: noticed only once the emulator was left, or by the look every five minutes)
- app: a save written behind the unlock is noticed while its emulator is open, and Disko does not call it safe meanwhile
- app: where an emulator saves is not known yet, Disko says that the server has a save for the game

### R122 A download goes on from where it stopped
A game asked for stays in the queue until it is here, across a lost
connection, a closed app and a restart, and is gone on with by itself on Wi-Fi.
What has come of it is kept beside where it will be, under a name of its own,
and only the rest is fetched. It is a game here only once it is whole. Cancel
removes it and what came of it (R110). One the server refuses, or that has no
room, ends and says why.
Decided: 2026-12-23 (before: it started again from nothing, and a restart lost it)
- pc: a file cut off on its way is gone on with from the byte it stopped at
- app: a download that was cut off goes on from where it stopped, also after a restart
- app: a game of several files that was cut off keeps the files that came
- app: cancelling a download removes what came of it, and it does not come back

### R123 A game is a file its emulators open
Each system has a list of the kinds of file its emulators open, and only those
are games, here and on the server. Any other file in the folder is not one. A
playlist or a disc sheet is read through to its first disc to learn which game
it is, so its saves are found as a single disc's are. A compressed disc (`.chd`,
`.cso`) says which game it is as a plain one does, for every emulator that opens
it, and only the few parts asked for are unpacked. One that could not be read is
read again once the app has learnt more kinds. A playlist the app makes
names discs and nothing else. A file that holds several titles is one game,
and the saves of all of them are its save. PokeDaisy's saves are the files in
its saves folder, and not what is below it.
Decided: 2026-12-23 (before: every file was a game but for a list of kinds that were not)
- pc: every system says which files are its games, and any other file is none
- pc: a playlist and a disc sheet are read through to the first disc
- pc: a compressed disc says which game it is, as a plain one does
- pc: a compressed disc that is damaged or packed in an unknown way says nothing, and stops nothing
- app: a compressed disc's save is synced, also when an earlier version could not read it
- app: a game of several files that was cut off keeps the files that came
- app: one game file with two titles has one save, made of both
- pc: a save named srm and one named sav are the same save, on every device

### R124 A page says what is so now
A game's page reads the device and the server as it opens, and is not said to be
missing before that was done. A game that has arrived is here from that moment.
When a game was last played, and in which emulator, comes from playing: a save
or a save state that arrived counts from when it was made, not from when it
came. A save that is gone together with its game is no decision: nothing is
asked, and it comes back with the game (R24). The page stays with its game when
that is fetched, sent or removed, whatever its file is called on either side.
Decided: 2026-12-23 (before: up to some minutes old, and an arrival counted as playing)
- app: a game's page finds a game another device has just uploaded, and one removed outside the app
- app: a game that has arrived is here at once, while others still come
- app: a game's page stays with its game when it is fetched or removed, whatever the file is called
- app: a game is shown under the emulator it was last played in, by a save or a save state
- pc: a save state that arrived is as old as when it was made
- pc: a save that is gone together with its game is not asked about, and comes back with it
- pc: a save gone from a memory card together with its game is not asked about, and comes back with it

### R112 The devices are listed
The Server page lists every device that has sent a save, and when each last
did, by what the server says of the saves it holds. RomM names another device
only in the history of a save, and most saves have none: a name seen there once
is remembered, and until then it is "Another device".
Decided: 2026-12-22
- app: the devices are those that sent a save, each with its last

### R104 An emulator that starts syncing is said once
The moment the app first knows where an emulator saves, it says so outside
the app: a notification that stays. Activity writes it down, and the next time the app is
opened Disko says it once more. Once per emulator, never per save.
Decided: 2026-12-20
- app: an emulator that starts syncing is said once, and not again at its next save
- app: an emulator that starts syncing is written in Activity

### R105 Setup
Setup is the same on a first device and an added one: the server, access (the
permissions and the unlock), where the games are, the server's games (R106),
the app looks, and what it found, with the emulators that wait for a first save. It asks nothing about
emulators, picks no saves folder and shows no plan. It ends on the status page.
Decided: 2026-12-20 (before: each emulator was set up during setup, and the first sync waited for a plan)
- app: setup asks nothing about emulators, and ends with what the app found
- person: walk
