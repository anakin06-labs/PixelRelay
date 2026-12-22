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
turned off. Pause stops everything for a while; it does not set anything
apart. A save deleted on a device is brought back or deleted everywhere, on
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
written there. Nothing is called synced, on a tile, a game or in Disko's
words, while its emulator's folder is not trusted: a save that agrees with
the server is then on the server, and is not called synced.
Decided: 2026-12-20 (as agreed that night: look first, and let the first save correct it)
- app: a folder found alone by looking is trusted at once, and a place pointed at only once a save is seen there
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
Off, in an emulator's settings, stops the app looking after it. Its folder and
its saves are left exactly as they are, its saves leave every list at once,
and its tile says Off.
Decided: 2026-12-14, changed 2026-12-20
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
When an emulator was used and no new save appeared in its folder, the app
looks again where it looks first (R19), for saves of that emulator written
while it was open. One found in another folder moves the emulator there
(R15). None found says nothing new: people often play without saving (R18).
Decided: 2026-12-14, changed 2026-12-16 and 2026-12-20 (before: the user had to change it here too)
- app: an emulator used with no new save in its folder is looked for again, and followed to a save written elsewhere
- app: a look after a use goes by what changed during it, not by what was there before

### R17 RetroArch's folders are the ones in its own settings
RetroArch writes down where it saves, and that is read on every pass, for its
saves and, once added, its save states. When it names another folder that is
there, the app moves to it by itself, without a plan or a question, and says
so afterwards: from where, to where, and why. Nothing recorded about the old
folder is held against the new one, so a different save there is asked about
and an empty folder is filled, never taken for deleted saves. When the folder
it names is not there, or settings that were read before cannot be read any
more, RetroArch alone waits, keeps the folder it had, and that is said. No
usual folder is ever tried in its place. Settings that were never readable
here, or that name no folder (saves kept beside the games), leave the folder
the user gave.
Decided: 2026-12-16
- pc: the folders RetroArch saves to are read from its settings, and nothing is made up
- app: RetroArch's folder is followed by itself, and said afterwards with the reason
- app: a different save in the folder RetroArch moved to is asked about, not overwritten
- app: a folder RetroArch names that is not there stops RetroArch, and the old folder is kept
- app: settings that were read before and cannot be read now stop RetroArch
- app: settings never readable, or that name no folder, leave the folder that was given
- app: the save states folder is followed too, and an empty one is not taken for deleted states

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
is the one. None: the emulator waits for its first save. RetroArch's folder is
the one in its own settings (R17). An emulator whose saves cannot be told from
other files by their names is not found by looking: a place is pointed at for
it (R11), until a way is found to tell its saves apart.
Decided: 2026-12-20, changed the same day (before: the place the user pointed at was looked below, and several folders were asked about)
- pc: saves are found below a place by the emulator's own layout, however deep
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
the same way: it is copied, and the file it was copied from stays. Nothing is
said about any of this. An emulator with one place for each save has nothing to
choose between.
Decided: 2026-12-15 (before: always in the folder of the same name)
- pc: a save arrives in the folder RetroArch played that game from here
- pc: a save for a game not played here arrives in the folder used for its system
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
Decided: 2026-12-19
- app: a Switch emulator is Soon, and one added before is no longer looked after

### R24 A save arrives only for a game that is here
A save is brought to a device only when that game's file is on the device.
Decided: before 2026-12-12
- pc: a save arrives only for a game whose file is on this device
- pc: a state for a game that is not on this device is not fetched

## 4. Safety

### R30 A save that looks wrong is held
A save that went back to an earlier version, was wiped, or was replaced by a
new game is held and the user is asked. Ordinary progress is never held. Empty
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
Decided: before 2026-12-12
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
both are kept.
Decided: 2026-12-14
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
list while its screen is on.
Decided: 2026-12-14
- app: a save sent by another device is noticed without being told
- device: s_idle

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

### R45 The app answers when an emulator opens
The moment an emulator comes to the front, the app asks the server and Disko
answers at the screen's edge, over the emulator. He is one figure, there
whenever an emulator is open, with one of four things to say, and never with
silence: a check mark, the yellow mark, a newer save, or the waiting mark when
the server cannot be reached.

The check mark is for the whole emulator or it is not shown. It means all of
this: the folder is the emulator's own, which is known only once the emulator
has been seen to save there; every game it has a save for is on the server and
agrees with it; nothing is waiting, has failed or wants a decision; and the
same holds for its save states where the app syncs them. One game short of
that, an emulator that is paused, not set up or not supported yet, and it is
the yellow mark. Why is said in the app, never here (R46): the yellow mark
carries no words.

A newer save is not put in under the open emulator. Disko names the game, or
says how many, with "Load"; pressed, he asks once more with "Restart", and the
app closes the emulator, puts the saves in place, opens the emulator again,
and he says they are loaded. Where the app cannot close an emulator by itself,
he says to close it.

He is one figure: Disko with the mark on his corner, and his words opening
beside him. Once he has answered he shrinks to the screen's edge and fades,
and stays there until he is sent away, by dragging him onto the X that
appears at the bottom, or until the emulator is left. He can be dragged
anywhere. While something needs the user, his words stay open. Pressing him opens the app at that emulator. It works the
same for every emulator: it goes only by which app is in front. An emulator
the app has not met, that keeps its saves in app storage, is added at that
moment (R19). The whole of it can be switched off in Settings.
An emulator still waiting for its first save is told so: one save starts it.
Decided: 2026-12-20, changed the same day (his shape)
- app: an emulator still waiting for its first save is told to save once when it opens
- app: an emulator that opens with its saves in place is told so
- app: one that opens while a newer save is on the server is told which game, and the save lands once it is left
- app: with the server out of reach that is the answer, never that all is well
- app: switched off, nothing is said, and nothing else is ever met with silence
- app: up to date is said only when every game of the emulator is in sync
- app: a folder is the emulator's own only once it has been seen to save there
- person: Disko at the edge when an emulator opens, and the restart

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
that made a state can open it, so another core's is never put over it.
Decided: 2026-12-13, added to 2026-12-16 and 2026-12-22 (another core's state; two files for one slot)
- pc: another core's state is never put over this one's
- pc: a state is not replaced when the copy of it could not be kept
- app: a state goes as soon as the emulator is left, and one sent by another device is noticed
- pc: a state made on one device arrives on another, slot by slot
- pc: a state is left alone while it is being written or the emulator is open, and one deleted here stays deleted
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
undo) are not states and stay where they are. A game with states only does not
upload by itself (R92): it is said to be not on the server.
What has been through a real device, and what has not, is said in the README.
Decided: 2026-12-19, changed 2026-12-22 (before: only after a real state of its own had been through, and in a folder the user added)
- pc: two emulators that name their states alike keep them apart on the server
- pc: a state whose fingerprint on the server is not the file's own is still in step, and moves only when it changes
- app: every emulator's states are found from where its saves are, and sync without being asked about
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

### R71 A check, or a cloud that says why not
An emulator, a game and the top bar carry the same small mark. What is synced
is a plain check, without a cloud. A cloud is for what is not: an arrow in it
for what is on its way to the server, an exclamation for something that needs
the user, and struck through for a game that is not on the server and will not
go there by itself. Only the exclamation is coloured as a warning, and it is kept for a
decision or a failure: what the user has to do nothing about is never raised
as if they had to. The four differ by shape, so that colour is never needed, and the check and the struck cloud, which mean
the opposite of each other, by their whole outline. A card carries the
worst of its games, and the bar the worst of all cards: a game, its emulator
and the bar are judged by one test and never disagree. The mark carries no number; the words on the card say
how many. An emulator waiting for its first save, paused or off carries none
and is dimmed.
Decided: 2026-12-14, changed 2026-12-16, 2026-12-20, 2026-12-21 (one cloud, also on what is synced) and 2026-12-22 (a mark of its own for not on the server, which was an exclamation; the check lost its cloud, because the two looked alike)
- app: an emulator's mark is the worst of its games
- app: a game's card and its emulator's card never disagree on what needs the user
- app: the marks as the app opens are those it closed with, until it has looked again
- pc: synced is a plain check, and every other mark is the same cloud with its own shape in it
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
Disko stays, with his speech bubble, saying the one line that matters most.
Every screen is still understood without reading him: what each thing is and
what to press is on the thing itself. One mascot per screen.
Decided: 2026-12-13, changed 2026-12-20
- person: walk

### R76 Trust is earned outside the app
The app works in the background, and people are not in it. So that a save is
safe is said where they are, a moment after a game is closed: an arrow, up
for a save that goes and down for one that comes, beside the game's name,
which turns into a check mark. The check mark is shown only for what is
done; when the connection is lost the arrow turns into a pause mark. Several
saves are one pop-up, with their number. What moved while a game was on
screen is said once it has left. The notification names the last save that
moved, and when. The icon in the status bar does not change. The home page
is for checking and for the rare decision.
Decided: 2026-12-15
- app: a save that goes is an arrow up, then a check mark
- app: a save that comes is an arrow down, then a check mark
- app: several saves are one pop-up, with their number
- app: a save that cannot go for want of a connection is a pause mark, never a check mark
- device: s_popup

### R77 One event, one pop-up, with or without "On top"
Nothing is said twice on the screen. Disko is seen outside the app when an
emulator opens (R45), and otherwise only when a save needs a decision: for a few seconds, and again when a game is closed
or the device is woken, until it is settled. Where the app may not appear
over others, every one of these is Android's own message at the same
moment. The notification is a silent line, never a pop-up, and opens the app.
Decided: 2026-12-15
- app: a save that needs a decision is Disko at the edge alone, for a few seconds, and again at a reminder
- app: where the app may not appear over others, a save that moved is Android's own message
- app: where the app may not appear over others, a connection lost is Android's own message
- app: where the app may not appear over others, a decision is Android's own message, and again at a reminder

### R74 Words
The server is called "server". The word "core" does not appear. No other
app's look is copied. Everything the app says is formal: plain, standard
words, no slang, nothing colloquial. The one exception is Disko, whose own
speech is informal. That is his character, and it is given to nothing else.
It is said in as few words as will do, and by what is seen before what is
read: nobody stops to read a paragraph. A decision has a heading, the things to
choose between, and buttons, and no sentence. The emulator whose save it is
is shown by its icon, as a game can have a save in several. What cannot be undone is said at
the moment it is about to be done. And it is logical: one look, in order, says
what is asked and what each button does. A button names what it
does. One action has one word everywhere: Upload and Download for anything
that moves, Restore only for an earlier save, Keep for choosing between two
saves, Review for opening what needs a decision. No word has two meanings,
and nothing is said twice on one card. A game is uploaded or downloaded, never
sent and never synced; only saves sync. A label, a heading and a state are
names, not sentences ("Not on server", not "Going to your server"). Sentences
are left to Disko, to Activity, which is a log, and to the warning before
something that cannot be undone.
Decided: 2026-12-13, added to 2026-12-21 (games upload and download, labels are names)
- pc: the word core is never shown
- pc: no label or button is slang
- pc: one action has one word on every button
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
same parts, in the same places, each said the same way. What changes is what
is in them. A part with nothing in it says so and stays where it is. A game's
page is always its picture, its file here and on the server, its saves with
the emulator named on each, its save states, and its earlier saves. The app
ties a file to the server's game itself (R90): it does not say how sure it
is, and it does not ask which game a file is. The one part that comes and goes
is a decision the user has to make: it stands directly under the game, above
the save states, so it is seen without scrolling.
Decided: 2026-12-18, added to 2026-12-22 (where a decision stands)
- pc: a game's page has the same parts for every game
- pc: a decision stands directly under the game, above everything else on its page
- person: walk

### R108 An inner page is the home page's frame
Every page opened from another has one bar, of the height the sections' bar
has, and under it nothing but its content. In the bar: the way back and the
page's name on the left, its tabs or what Disko says in the middle, its few
actions on the right. There is no second row of controls, no list down the
side and no scene beside the page: what was in one is a tab, an icon in the
bar, or a card to open. Cards are in pages swiped to left and right, as on the
status page; a long list has its letters along the foot. A setting is one line,
pressed anywhere on it. Setup alone keeps Disko's scene, a page at a time.
Decided: 2026-12-21 (the inner pages still looked like a desktop program)
- pc: every inner page has the one bar, with no list down the side and no second row of controls
- app: the letters along the foot lead to the page that holds them
- person: walk

### R107 One look
Every page is drawn the same way: a dark, warm page with an orange glow
behind it and nothing else, no lines or pattern; panels that are flat and straight-edged, standing off the page by
one hard shadow, with no outline; and the outline in the accent only around
what the controller is on. An emulator and a game are the same card
everywhere: one size, chosen as the largest of which three rows fit the
screen, with its picture filling the same square at the top, whatever shape
the picture came in. There is one scale: every page, bar, card, button and
line of text is drawn to it, chosen from the screen alone, and no page has
sizes of its own. The keyboard covers part of a page; it never shrinks it. Text is in the app's pixel faces: blocky
capitals for names and buttons, a terminal face for sentences, the arcade face
for the app's name. Colour is the accent for
what the controller is on and for the main button, and orange for what needs
the user; nothing else is coloured.
Decided: 2026-12-21 (from the landscape mockups: "Warm", with straight edges)
- pc: panels have no outline except around what the controller is on
- pc: emulators and games are drawn by the same card
- pc: every page is drawn at the one scale, in the same few sizes of text
- app: a card is the largest of which three rows fit, on a square and on a wide screen
- pc: the page behind everything is a plain colour and its glow, with no lines across it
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
"Soon" until a real save has been through it (R13).
Decided: 2026-12-14
- pc: the list of emulators is well formed, and no app is listed twice

## 10. Games

### R90 Games are listed from the folders the user gives
The games on a device are the files in its games folders. Each is tied to the
server's game by name or by contents. The app does this itself and never asks
which game a file is (R79).
Decided: before 2026-12-12, changed 2026-12-18 (before: a tie could be made by hand)
- pc: device and server games are put side by side
- pc: links are kept on the device and dropped only for a reason
- app: games are the files in the folders given, tied to the server's by the app itself
- app: a game with saves in two emulators is the same game for both, and has its picture on each page

### R91 Games folders are looked for, and the user can add or scan again
Decided: before 2026-12-12
- pc: the games folder is found by what it holds
- pc: a playlist of discs is one game, and a games folder is found on each storage
- device: s_games

### R92 A game goes to the server when it has a save
A save cannot sync until its game is on the server. A game is large, and which
of them go to the server is the user's to say: nothing is uploaded unasked.
Settings has Automatic game upload, which is off until it is turned on. On, a
game on this device that has a save and is not on the server is uploaded by
itself, its save after it. This is a convenience, not the way a server is
filled (R106). It is not a part of any page: the save carries the mark of something on its way, and its
emulator's card says "Uploading" and how many games, or "Waiting for Wi-Fi".
It goes only over Wi-Fi, never over mobile data. When it cannot go by itself
(automatic upload is off, or the server takes no games from this device), the
save stays on this device. That is a fact and not a warning: the game and its
emulator carry the struck-through cloud (R71) and the words "Not on server",
nothing is raised, and Disko does not speak of it. The emulator's page has one
Upload for all of them, which shows how much they are before anything goes.
Any other game moves only when the user picks it in Games (R97).
No game is downloaded by itself.
Decided: before 2026-12-12, changed 2026-12-20 (before: no game moved by itself), 2026-12-21 (no part of its own), 2026-12-22 (a game that cannot go by itself no longer asks for the user; automatic upload is off until it is turned on, where it was on)
- app: nothing is uploaded unasked on a new device, and Settings turns it on
- app: a save whose game cannot go up by itself is said to be not on the server, and never asks
- app: Upload on an emulator's page has the games its cards say are not on the server
- pc: a game is sent in exact pieces and then completed
- pc: a game is fetched into a stream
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
user picked whatever Automatic game upload is set to. Stop ends it for good.
Decided: 2026-12-20, changed 2026-12-21 (before: each game waited for the one before it to be listed)
- pc: an upload cut off carries on from the last piece the server took
- pc: an upload the server no longer holds starts again from the first piece
- app: the queue is kept across a restart, and goes smallest first
- app: a picked game that was cut off goes on by itself, with automatic upload off
- pc: pieces go side by side, and each is sent once and whole
- app: the next game is sent while the server puts the last one together
- app: a game is done when the server lists it, not when the whole batch is

### R98 A pick can go up later, while the device charges
In Games, games picked to send can go now, or later: "Later" keeps them in a
queue of their own on the device, across a restart, and they go up, smallest
first, only while the device is charging and on Wi-Fi, so a large upload is
done overnight and not on the battery. Activity says when they were put
there.
Decided: 2026-12-21 (agreed on 2026-12-20: the schedule is for bulk uploads in Games)
- app: a game picked for later goes up only while the device charges on Wi-Fi
- app: games picked for later are kept across a restart

### R97 Games is where games are moved on purpose
The page for moving games between this device and the server is called
Games, and is opened by name from the status page. It lists them by system,
to send and to fetch, with a box for each and one for all, and shows the
queue. A system is a card; opening it shows its games.
Decided: 2026-12-20, changed 2026-12-21 (before: a list of emulators and systems down the side)
- person: walk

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
Decided: 2026-12-19 (before: a game of several files could not be sent or fetched)
- pc: a playlist is one game with every file it names, down to a disc's tracks
- pc: a disc sheet and its tracks are one game, and a file no sheet names is its own
- pc: a playlist of discs is one game, and a games folder is found on each storage
- pc: a disc's name says which disc it is, and its playlist which game it belongs to
- pc: a game's other files are sent into its folder on the server, and fetched one by one
- app: a game of several files is sent whole into one folder on the server
- app: a game of several files is fetched whole, and is a game here only once every file has arrived
- app: a game of several files that was only partly sent is sent again, and only what is missing

### R93 The server comes back after a restart
The helper that sets a server up on a Windows PC asks once whether the server
should start when the user signs in to Windows, and then sees to it itself: it
does not rely on Docker Desktop's own setting. Run that way, or run again by
hand, the helper only starts the server: it asks nothing, installs nothing and
changes nothing of the server's. Docker Desktop is found wherever it was
installed. The server still needs someone to sign in to Windows.
Decided: 2026-12-18
- pc: the server helper brings the server back after a restart

### R106 The server's games come from the PC
A server is filled from the PC: the games are copied in bulk into its games
folder, one folder per console, and the server scans them. That is what RomM
recommends, and it is the only way that suits a large library. PixelRelay does
not stand in for it, and does not show the server's own pages inside the app:
Settings has Server page, which opens them in the device's browser.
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
moves, and pressing him opens it. On its right are search and the cloud
(R71), which syncs when pressed.
Emulators is one card per installed emulator the app can look after, those
that need the user first; Recent is the last games played. Both are pages of
one grid of the same card (R107), swiped to left and right. No page the app
opens on is a list of every game.
Decided: 2026-12-20, changed 2026-12-21 (one slim bar, after NeoStation; no row for Disko)
- pc: the status page is one slim bar with the five sections, and pages of cards under it
- pc: Android's own bars are hidden while the app is open
- app: the status page has one tile per emulator the app can look after, those that need the user first
- app: a tile says all synced only when everything of that emulator is in sync and its folder is trusted
- person: walk

### R101 Inside an emulator
An emulator's page has two tabs in its bar. Saves is every game with a save, in
one run of cards: what needs the user first, then what is not on the server,
then the rest, told by their marks and not by a heading. In front of the games
that are not on the server stands a card that says Upload and how many they
are, and opens the page where they are uploaded: the page shows what to do, and
not only how things stand. A save whose game is uploading is among them, with its mark; the
upload itself is on the game's page. All games is every game it can open. An
emulator of several systems shows a card for each system there, and opening one
shows its games; an emulator of one system shows its games at once, because
there is nothing to choose. Each game is its cover, its name, its mark and when
it last moved. Search, pause and settings are icons in the bar.
Decided: 2026-12-20, changed 2026-12-21 (before: headings, a second row of controls, and a list of systems down the side)
- app: an emulator's page is what needs the user, then its saves, a save whose game is uploading among them
- app: an emulator's page lists what needs the user, then what is not on the server, then the rest
- app: systems are a choice only where there is more than one
- person: walk

### R104 An emulator that starts syncing is said once
The moment the app first knows where an emulator saves, it says so outside
the app: Disko at the edge for a few seconds, gone by himself, and a
notification that stays. Activity writes it down, and the next time the app is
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
