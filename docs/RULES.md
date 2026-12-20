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

### R02 Nothing is worked out for the user
The app does not look for save folders, does not check whether an emulator is
set up, and does not decide by itself that something changed. It takes what
the user points at, exactly as given. The one thing it reads besides the
folder is RetroArch's own list of what was played with which core, how
RetroArch sorts its saves (R22), and which folders it saves to (R17). That is
a record, not a guess: where it says nothing, nothing is made up.
Decided: 2026-12-14, changed 2026-12-15 and 2026-12-16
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
- app: nothing is sent before the first-sync plan, however often a pass runs

### R06 What is added is synced, all of it
You point at where an emulator saves, and every game's save there is the same
on every device you own. That is the whole of what the app does. There is no choice
per game: no save in an added folder is skipped, kept off a device, or kept
off the server. What is not to be synced is not added. Pause stops
everything for a while; it does not set anything apart. A save deleted on a
device is brought back or deleted everywhere, on the user's word.
Decided: 2026-12-15
- pc: no screen and no part of the engine keeps one save out of sync
- pc: a save deleted here is brought back or deleted everywhere, and nothing else
- pc: a save deleted from the card is brought back or deleted everywhere, and nothing else

## 2. Adding an emulator

### R10 Pointing at the saves folder is what adds an emulator
An emulator is looked after from the moment the user points at its saves
folder. There is no other way in, and nothing to tick.
Decided: 2026-12-14
- pc: giving a folder makes it Ready, and removing it offers it again
- pc: an emulator not added is offered and never asks for the user
- app: an emulator is added by pointing at its saves folder, and by nothing else

### R11 One place to pick a folder
Every emulator's saves folder, and RetroArch's save states folder, is picked
in PixelRelay's own browser, locked or not. The browser opens ordinary
storage always, and app storage once the device is unlocked. Android's own
picker is not used for saves. The browser shows the way walked as steps, and
sets the folder stood in apart from the folders inside it, by look and not
in words. A folder says how many saves are in it, however far down, so the
numbers lead to the right one; the one stood in counts only what it would
itself be looked after with.
Decided: 2026-12-14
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

### R14 Removing an emulator touches nothing of its own
Remove stops the app looking after an emulator. Its folder and its saves are
left exactly as they are, and its saves leave every list at once.
Decided: 2026-12-14
- pc: giving a folder makes it Ready, and removing it offers it again
- app: removing an emulator takes its saves off every list at once and leaves its files alone

### R15 Changing a folder starts that emulator afresh
When an emulator's folder is changed, nothing recorded about the old folder
is held against the new one, the plan is shown again before anything moves,
and no other emulator is touched.
Decided: 2026-12-14
- pc: changed to an empty folder, sync goes on and the save comes down into it
- pc: an empty folder is not refused because another emulator has saves
- pc: changed to a folder with a different save, the person is asked and nothing is overwritten
- pc: a folder that lost its saves by itself is not taken for an empty one
- app: changing a folder shows the plan again, and a different save there is asked about, not sent
- app: changing to an empty folder does not stop sync, and the save comes down into it
- app: what was said of the saves in the old folder goes with it

### R16 A folder changed inside an emulator is the user's to change here
The app keeps looking at the folder it was given. It cannot tell that an
emulator was pointed somewhere else, and it does not guess: no counting
plays, no searching. It only stops saying that all is well when it saw no new
save (R18). The Saves page says, in one line, to change it here too. Following it automatically, in one way for every emulator, is a
future goal written in the README, and is not solved. RetroArch is the one
exception (R17).
Decided: 2026-12-14, changed 2026-12-16
- pc: the Saves page says a folder changed in an emulator has to be changed here too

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

### R19 The app finds an emulator's saves
Nobody is expected to know where an emulator keeps its saves. An emulator
that keeps them in its own app storage is added with one press and no
question: the app looks through that storage, on the device and on each card.
A place the user points at may be any level above the saves: the app looks
below it. It tells an emulator's saves by that emulator's own way of keeping
them, the same one it syncs them by. What it finds, it says. Finding none yet,
it says so, claims nothing, and looks again on later looks; a save that
appears is synced by itself. Finding saves in more than one folder, it does
not choose: the user is asked once, with those folders shown. An emulator
whose saves cannot be told from other files by their names is taken at the
folder given. RetroArch's folder is the one in its own settings (R17).
Decided: 2026-12-20 (before: the folder given was taken exactly as it was)
- pc: saves are found below a place by the emulator's own layout, however deep
- pc: saves in two folders are two answers, and none is chosen
- pc: where there is no save yet there is no answer
- app: an emulator pointed at a place above its saves is synced from where they are, and the place is said
- app: with no save yet nothing is claimed, and a save that appears later is found by itself
- app: saves found in two folders are asked about, and nothing moves until one is chosen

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
own. Each one that is installed is its own row, added by pointing at its saves
folder like any emulator (R10). They share one save for each game: on one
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

### R34 Nothing moves before the first-sync plan
After connecting a server, or changing a folder, nothing is sent or fetched
until the plan has been worked out. If nothing would arrive and nothing
differs, it starts by itself; otherwise the user sees the plan and presses
Start. The plan is worked out once and kept.
Until the first sync has started, no save is called synced.
The plan lists every game under what would happen to its save: sent, fetched,
matching or differing.
Decided: 2026-12-14
- pc: a plan says what would be sent and fetched, and does neither
- pc: a plan shows a save that was changed a moment ago too
- app: nothing is sent before the first-sync plan, however often a pass runs
- app: a plan made before a folder was given is let go of
- app: before the first sync no save is called synced
- app: a plan with nothing to look over starts the first sync by itself
- app: a plan with something to look over waits, is worked out once
- app: a plan that cannot be made says so, starts nothing, and can be tried again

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

He stays until he is sent away, by his close button or a swipe, or until the
emulator is left. Pressing him opens the app at that emulator. It works the
same for every emulator: it goes only by which app is in front. An emulator
the app has not met, that keeps its saves in app storage, is added at that
moment (R19). The whole of it can be switched off in Settings.
Decided: 2026-12-20
- app: an emulator that opens with its saves in place is told so
- app: one that opens while a newer save is on the server is told which game, and the save lands once it is left
- app: with the server out of reach that is the answer, never that all is well
- app: switched off, nothing is said, and nothing else is ever met with silence
- app: up to date is said only when every game of the emulator is in sync
- app: a folder is the emulator's own only once it has been seen to save there
- person: Disko at the edge when an emulator opens, and the restart

### R46 What is not set up is said, until it is
An emulator found on the device that the app could look after and has not
been given is something the user has to do: left alone, its saves do not sync,
and that looks like a fault. So it is said like anything else that needs the
user: Disko names it on the home page, it counts under Review, and its line on
the rail carries the mark and opens its own page. It goes on being said until
the emulator is set up, or the user presses "Do not sync" on that page. The
answer at the edge of the screen when an emulator opens (R45) is not used for
this, or for anything else that needs fixing: what needs fixing is said in the
app, in one place.
Decided: 2026-12-20 (before: such an emulator was offered quietly and never pressed on the user)
- app: an emulator that could be synced and is not is asked for, until it is set up or told not to be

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
Save states are RetroArch's only. The newest one wins on every device. A
state travels as fast as a save does (R43): it goes when the emulator is
left, other devices are told, and one that was not told notices.
Decided: 2026-12-13, added to 2026-12-16
- app: a state goes as soon as the emulator is left, and one sent by another device is noticed
- pc: a state made on one device arrives on another, slot by slot
- pc: a state is left alone while it is being written or the emulator is open, and one deleted here stays deleted
- pc: a state that has not been touched is not read again
- pc: what the last look at the states found is the same when read back

### R61 Save states of other emulators
An emulator that makes save states has a second folder row, for its states.
It is optional. Left out, the emulator's saves sync as before; added later,
changed or taken away again, nothing else is disturbed. Its states follow R60.
A state is tied to its game by the same code that emulator's saves go by, and
is put on another device under the name the emulator there reads. An
emulator's states are synced only after a real state of its own has been
through (R13): today Azahar (`.cst`). PPSSPP's (`.ppst`) and melonDS's
(`.ml0` to `.ml9`) are read and checked, and wait for that.
Decided: 2026-12-19
- pc: each emulator's state names give the game and the slot
- pc: a state of another emulator goes to a second device under the name the emulator there reads
- app: an emulator's states sync once its states folder is given, and its saves never wait for it
- app: a states folder taken away again leaves the states on both sides as they are
- device: s_states_azahar

## 8. Screens

### R70 One row, one button, one word
Every emulator has the same row. A row has one button, and every button in
the app is one word.
Decided: 2026-12-14
- pc: every button is one word
- pc: every button in the app is one word

### R71 Only what needs the user is marked
An emulator not added never asks for anything. A mark means the user gave a
folder and something is now in the way. A save that cannot sync because its
game is not on the server asks nothing either, but is never only a number: where
the home page counts it, there is a line to press that opens those games.
Decided: 2026-12-14, added to 2026-12-16
- pc: the home page has a line that opens the games that are only on this device
- pc: an emulator not added is offered and never asks for the user
- pc: Unlock is asked of an added emulator exactly when its saves are locked away

### R72 Every screen says the same thing
What home says, what the Saves page says, and what a card behind a button
shows are worked out from the same facts at the same moment. A save that was
downloaded is as old as it was on the server: arriving is not playing.
Decided: 2026-12-14
- pc: the Saves page and the home screen agree about an added emulator
- pc: what a screen reads of a save does not change while it is being read
- pc: a save that was downloaded is as old as it was on the server
- pc: a state that was downloaded is as old as it was on the server
- app: a plan with something to look over waits, is worked out once

### R73 Disko is in charge
Guidance and the next thing to do come through the mascot. One mascot per
screen.
Decided: 2026-12-13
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
and nothing is said twice on one card.
Decided: 2026-12-13
- pc: the word core is never shown
- pc: no label or button is slang
- pc: one action has one word on every button
- pc: no screen has a sentence longer than a glance, and a decision has none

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
is, and it does not ask which game a file is.
Decided: 2026-12-18
- pc: a game's page has the same parts for every game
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
This is the one place the app looks for something by itself.
Decided: before 2026-12-12
- pc: the games folder is found by what it holds
- pc: a playlist of discs is one game, and a games folder is found on each storage
- device: s_games

### R92 Games move only when asked
A game is sent to the server or fetched from it only when the user picks it.
Saves sync by themselves; games never do.
Decided: before 2026-12-12
- pc: a game is sent in exact pieces and then completed
- pc: a game is fetched into a stream
- pc: a refused piece cancels the upload
- app: no game moves by itself, and one that is picked moves alone
- device: s_games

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

## 11. Not done yet

Known limits, written down so they are not rediscovered. None of these has a
check, because none of them is built.

- A save folder changed inside an emulator is not followed (R16). The goal is
  a link between the app and the emulators that is not one piece of code per
  emulator.
- App storage is reached through Wireless debugging. The goal is a way that
  needs no debugging setting. Some emulators offer their own files to
  Android's folder picker (on the test devices: RetroArch, Dolphin, Eden,
  Cemu), which is a lead and has not been proved.
- Other cores that are whole emulators inside RetroArch, or that share one
  memory card between games (the PS2 core, for one), are not synced.
- A newer PS2 save lands only once its emulator is fully closed (R42).
- Two builds of RetroArch, or two forks of a PS2 emulator, on one device: one
  of them is looked after (R26 covers every other emulator).
