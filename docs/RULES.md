# How PixelRelay works: the rules

Every decision about how the app behaves is one numbered rule here. A rule is
one or two sentences, the date it was decided, and the checks that prove it.

- A new decision is written here first, then built.
- A bug gets a failing check under its rule first, then the fix.
- A rule with no check says `none`, so the gap is plain to see.

Run `python android/qa/report.py` after the tests to see every rule with a
tick, a cross, or "not covered".

Checks are named three ways:

- `pc:` the name of a test in `android/core` (part of the name is enough).
- `app:` the name of a test of the app's engine in `android/app`.
- `device:` a scenario in `android/qa/scenarios.sh`, run on a real device.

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
The app does not look for save folders, does not read an emulator's or a
front end's settings, does not check whether an emulator is set up, and does
not decide by itself that something changed. It takes what the user points
at, exactly as given.
Decided: 2026-12-14
- pc: counting changes nothing on the storage, and makes no folder
- pc: whether an emulator is set up is never part of a row
- pc: the app reads no emulator's own settings file

### R03 Nothing is lost
A save is never overwritten without a copy being kept first, on the device and
on the server. When two saves disagree and the app cannot tell which is
progress, it asks.
Decided: before 2026-12-12
- pc: two or three devices through random plays and syncs never lose a save
- pc: both devices changed one game, and neither is lost
- pc: the version replaced by a fetch is kept on the device
- pc: a new device with its own different save never overwrites the server or itself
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
picker is not used for saves.
Decided: 2026-12-14
- device: s_screens

### R12 The gate
Emulators that keep saves in app storage are named behind one Unlock while
the device is locked. Unlocking is optional and opens all of them at once.
Decided: 2026-12-14
- pc: the gate holds exactly the app-storage emulators that are not added, while the device is locked
- pc: unlocking opens the gate for every emulator behind it at once
- pc: the quiet line and the gate have no button and ask nothing
- device: s_locked_screens

### R13 Two states only
An emulator either works or is "Soon". It shows as working only after a real
save has been through it on a real device.
Decided: 2026-12-13
- pc: an emulator the app cannot look after is only ever Soon, in the quiet line
- device: none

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
- pc: changed to a folder with a different save, the person is asked and nothing is overwritten
- pc: a folder that lost its saves by itself is not taken for an empty one
- app: changing a folder shows the plan again, and a different save there is asked about, not sent
- app: changing to an empty folder does not stop sync, and the save comes down into it

### R16 A folder changed inside an emulator is the user's to change here
The app keeps looking at the folder it was given. It cannot tell that an
emulator was pointed somewhere else, and it does not try to: no reminders, no
counting plays, no searching. The Saves page says, in one line, to change it
here too. Following it automatically, in one way for every emulator, is a
future goal written in the README, and is not solved.
Decided: 2026-12-14
- pc: the Saves page says a folder changed in an emulator has to be changed here too

## 3. Where saves are

### R20 A save is a game and the place it sits in
The same game saved in two folders, or in two emulators, is two saves. Each
has its own history, and neither is ever moved or merged into the other.
Decided: 2026-12-14
- pc: a game played from two folders is two saves, and both are kept everywhere
- pc: the same game on two emulators' cards is two saves, each sent to its own line
- pc: each emulator's pass sees only its own records, and neither calls the other's save gone

### R21 Every folder below the saves folder is followed
The user gives one saves folder. Every folder below it is found afresh on
each look, so a folder that appears later (a new core, a new system) is
picked up by itself.
Decided: 2026-12-14
- pc: saves sorted into core folders are found with their folder
- pc: saves sorted by both ROM folder and core are found
- pc: a game played from two folders is two saves, and both are kept everywhere
- app: a folder that appears later is picked up by itself and sent under its own name

### R22 A save comes down where it went up
On another device a save is put in the folder of the same name, which is made
if it is not there. Nothing is guessed about which folder an emulator will
use.
Decided: 2026-12-14
- pc: a save comes down onto the card of the emulator it went up from, and no other
- pc: a folder name that could point outside the saves folder is never used
- pc: a folder here under other capitals is that folder, not a second one
- app: a save from another device comes down into the folder it went up from, made if it is not there
- device: s_join

### R23 App storage is reached through the unlock
A folder inside an emulator's own app storage is read and written through the
unlock, for every emulator alike, RetroArch included.
Decided: 2026-12-14
- pc: a whole sync through the copy sends the folder's save and puts a newer one back in the folder
- pc: a save that could not be put back is put back on the next look
- pc: but not over a save the emulator has written since
- device: none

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
- device: none

### R24 A save arrives only for a game that is here
A save is brought to a device only when that game's file is on the device.
Decided: before 2026-12-12
- pc: a save arrives only for a game whose file is on this device
- pc: a state for a game that is not on this device is not fetched

## 4. Safety

### R30 A save that looks wrong is held
A save that went back to an earlier version, was wiped, or was replaced by a
new game is held and the user is asked. Ordinary progress is never held.
Decided: before 2026-12-12
- pc: a save that goes back to an earlier backed-up version is held
- pc: a new game started over a save is held and never reaches the other device
- pc: normal progress is uploaded and every version is kept
- pc: playing on after a fetch is still plain progress

### R31 Two changed saves are a clash, and the user chooses
Decided: before 2026-12-12
- pc: devices that start with different saves get a conflict, not an overwrite
- pc: in a conflict the server's save can be taken, and this device's is kept in history
- device: s_clash
- device: s_clash_keep

### R32 A missing folder is never taken for deleted saves
Decided: before 2026-12-12
- pc: a missing saves folder is an error and marks nothing as deleted
- pc: a saves folder that lost every save is an error, not a set of deletions
- app: a saves folder that has gone is said, loses nothing, and a pass still finishes

### R33 Earlier saves can be put back
Decided: before 2026-12-12
- pc: restoring and then restoring back gives the original bytes and sync leaves them alone
- pc: a restored version survives an ordinary sync pass
- device: none

### R34 Nothing moves before the first-sync plan
After connecting a server, or changing a folder, nothing is sent or fetched
until the plan has been worked out. If nothing would arrive and nothing
differs, it starts by itself; otherwise the user sees the plan and presses
Start. The plan is worked out once and kept.
Decided: 2026-12-14
- pc: a plan says what would be sent and fetched, and does neither
- pc: a save skipped in the first-sync plan does not arrive
- app: nothing is sent before the first-sync plan, however often a pass runs
- app: a plan with nothing to look over starts the first sync by itself
- app: a plan with something to look over waits, is worked out once
- app: a plan that cannot be made says so, starts nothing, and can be tried again

### R35 One emulator's trouble does not stop the others
Decided: 2026-12-14
- app: none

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
- device: none

### R43 A save follows you in under a minute
From leaving a game on one device to the save being in place on another
device that is awake and on the same network: under a minute.
Decided: 2026-12-14
- device: none

## 6. Memory cards (PS2)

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
Save states are RetroArch's only. The newest one wins on every device.
Decided: 2026-12-13
- pc: a state made on one device arrives on another, slot by slot
- pc: a state is left alone while it is being written or the emulator is open, and one deleted here stays deleted

## 8. Screens

### R70 One row, one button, one word
Every emulator has the same row. A row has one button, and every button in
the app is one word.
Decided: 2026-12-14
- pc: every button is one word
- pc: every button in the app is one word

### R71 Only what needs the user is marked
An emulator not added never asks for anything. A mark means the user gave a
folder and something is now in the way.
Decided: 2026-12-14
- pc: an emulator not added is offered and never asks for the user
- pc: Unlock is asked of an added emulator exactly when its saves are locked away

### R72 Every screen says the same thing
What home says, what the Saves page says, and what a card behind a button
shows are worked out from the same facts at the same moment.
Decided: 2026-12-14
- pc: the Saves page and the home screen agree about an added emulator
- app: a plan with something to look over waits, is worked out once

### R73 Disko is in charge
Guidance and the next thing to do come through the mascot. One mascot per
screen.
Decided: 2026-12-13
- device: none

### R74 Words
The server is called "server". The word "core" does not appear. No other
app's look is copied.
Decided: 2026-12-13
- pc: the word core is never shown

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
server's game by name or by contents, and a tie made by hand stays.
Decided: before 2026-12-12
- pc: device and server games are put side by side
- pc: a game file tied by hand stays tied, and one said to be none is left untied
- pc: links are kept on the device and dropped only for a reason
- app: none

### R91 Games folders are looked for, and the user can add or scan again
This is the one place the app looks for something by itself.
Decided: before 2026-12-12
- pc: the games folder is found by what it holds
- pc: a playlist of discs is one game, and a games folder is found on each storage
- device: none

### R92 Games move only when asked
A game is sent to the server or fetched from it only when the user picks it.
Saves sync by themselves; games never do.
Decided: before 2026-12-12
- pc: a game is sent in exact pieces and then completed
- pc: a game is fetched into a stream
- pc: a refused piece cancels the upload
- app: none
- device: none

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
- Files that sit beside a save, such as a Game Boy clock file, are not synced.
- A newer PS2 save lands only once its emulator is fully closed (R42).
