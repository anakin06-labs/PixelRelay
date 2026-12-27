# PixelRelay Master Test Plan

## How this plan is used

[REQUIREMENTS.md](REQUIREMENTS.md) says what the app has to do, and the UXR guide says what
each screen shows. This plan holds the test cases that prove both. A test case belongs to a
test suite, and a suite belongs to one requirement or to one page of the UXR guide.

| ID | What it names | Example |
| --- | --- | --- |
| TS-AREA-n.k | A test suite of requirement PR-AREA-n | TS-SETUP-1.1 |
| TC-AREA-nnn | A test case of that area. A number is never used twice | TC-SETUP-014 |
| TS-UX-PAGE.k, TC-UX-PAGE-nn | A suite and a test case of a page of the UXR guide | TC-UX-HOME-03 |

| Type | How the test case is run |
| --- | --- |
| pc | An automated test of the engine, in `android/core`. Its name states what it proves |
| app | An automated test of the app, in `android/app`. Its name states what it proves |
| device | A scenario in `android/qa/scenarios.sh`, run on a real handheld |
| server | An automated test against a real RomM server |
| person | Somebody looks at every screen of the build |
| manual | A tester follows the steps by hand on a handheld |

The column "Covers" names the line of the requirement that the test case proves, or the
requirement itself when it proves several lines.

`bash android/qa/check.sh` runs the automated suites and prints how every requirement stands
for the build at hand. Results are not kept in this document.

## Setup and server

### PR-SETUP-1 Setup asks for three things and ends with the truth

#### TS-SETUP-1.1 Automated tests

**Objective.** Prove by automated tests that: Setup asks for access, the server and the game library, in that order, and its last step states what is ready for each emulator found.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SETUP-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-001 | app | PR-SETUP-1 | nothing is sent or fetched before a server is connected |
| TC-SETUP-002 | app | PR-SETUP-1.6 | setup asks nothing about emulators, and ends with what the app found |
| TC-SETUP-003 | app | PR-SETUP-1.11 | setup's last page says an emulator is found, starts at its first save, or needs Unlock, and never shows a save's trouble |
| TC-SETUP-004 | app | PR-SETUP-1 | setup's last page says saves sync by themselves only when an emulator's saves were found |
| TC-SETUP-005 | app | PR-SETUP-1.4 | setup skips the games folder step when a folder is already known, and counts its steps honestly |
| TC-SETUP-006 | app | PR-SETUP-1.8 | setup waits only for Files and Background, says why before Android asks, and leaves Unlock to where saves are locked |
| TC-SETUP-007 | pc | PR-SETUP-1 | a plan says what would be sent and fetched, and does neither |
| TC-SETUP-008 | pc | PR-SETUP-1 | a plan shows a save that would arrive for a game not saved here, without creating it |
| TC-SETUP-009 | pc | PR-SETUP-1 | a plan shows a conflict without recording it |
| TC-SETUP-010 | pc | PR-SETUP-1 | a plan shows a save that was changed a moment ago too |
| TC-SETUP-011 | pc | PR-SETUP-1.2 | pairing asks only for the scopes a backup needs and builds the approval address |
| TC-SETUP-012 | pc | PR-SETUP-1.2 | polling reports waiting, refusal, expiry and approval |

#### TS-SETUP-1.2 By hand

**Objective.** Prove by hand, on a handheld, that: Setup asks for access, the server and the game library, in that order, and its last step states what is ready for each emulator found.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-013 | person | PR-SETUP-1 | walk |
| TC-SETUP-014 | manual | PR-SETUP-1.1 | Setup asks for access, then the server, then the game library, in that order |
| TC-SETUP-015 | manual | PR-SETUP-1.3 | A player who needs a server sets it up with the handheld plugged into the PC, and no other way is offered |
| TC-SETUP-016 | manual | PR-SETUP-1.5 | No setup page moves on by itself: a button lights up and the player presses it |
| TC-SETUP-017 | manual | PR-SETUP-1.7 | Setup does not finish without a server |
| TC-SETUP-018 | manual | PR-SETUP-1.9 | The game library step states where the games stand and moves only what the player chooses |
| TC-SETUP-019 | manual | PR-SETUP-1.10 | The appearance step asks for nothing |
| TC-SETUP-020 | manual | PR-SETUP-1.12 | Setup shows nothing the player cannot settle there: a save that needs a decision is asked about on Home, right after |
| TC-SETUP-021 | manual | PR-SETUP-1.13 | The last step starts nothing by itself: the first sync begins when the player presses Sync |
| TC-SETUP-022 | manual | PR-SETUP-1.14 | Setup remembers what was done when the app is closed in the middle |
| TC-SETUP-023 | manual | PR-SETUP-1.15 | Going back and forward repeats no work, and setup opened from Settings shows at once what is known |
| TC-SETUP-024 | manual | PR-SETUP-1.16 | Unlock can be passed over |
| TC-SETUP-025 | manual | PR-SETUP-1.17 | Unlock is offered where an emulator needs it, and the emulators that wait for it are named |

**TC-SETUP-013.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SETUP-014.** Setup asks for access, then the server, then the game library, in that order.

**Precondition.** PixelRelay is newly installed and never set up. A RomM server runs on the same network.

**Steps.**

1. Open PixelRelay.
2. Press Start on Welcome.
3. Note the heading and the counter of the step that opens.
4. Allow Files and Background and press Next.
5. Note the heading and the counter.
6. Connect the server and press Next.
7. Note the heading and the counter.

**Expected result.** The steps open in this order: ACCESS (2 of 6), ROMM SERVER (3 of 6), SET UP GAME LIBRARY (4 of 6). No step asks for the server before access or for the games before the server.

**TC-SETUP-015.** A player who needs a server sets it up with the handheld plugged into the PC, and no other way is offered.

**Precondition.** PixelRelay is newly installed. No RomM server exists. A Windows PC and a USB cable are at hand. The handheld has internet.

**Steps.**

1. Go through setup to the Server step.
2. Press Set up on the card I NEED A SERVER.
3. Wait until the PixelRelay Helper card shows Internal shared storage with a green tick.
4. Read the four numbered steps.
5. Connect the handheld to the PC, copy the helper to the PC and run it.
6. Go back to the first page of the step and look for any other way to set up a server.

**Expected result.** The page names one way: connect the handheld to the PC, copy PixelRelay Helper and run it. The server is installed that way. The Server step offers no second way to set up a server (no link to a website, no installer inside the app).

**TC-SETUP-016.** No setup page moves on by itself: a button lights up and the player presses it.

**Precondition.** PixelRelay is newly installed and never set up. A RomM server runs on the same network.

**Steps.**

1. Go through setup to the Server step and press Connect on the server found.
2. Approve the code on the server's page in the browser and return to the app.
3. Do not press anything for one minute.
4. Press Next.
5. On Set up game library, wait until reading and comparing have ended and do not press anything for one minute.
6. Go on to Your saves, press Sync, wait until the sync has ended and do not press anything for one minute.

**Expected result.** Each time the page stays where it is. On Server the row says Connected and Next lights up; on Set up game library the rows appear and Next is lit; on Your saves the strip says the result and Done is lit. The next page opens only when the button is pressed.

**TC-SETUP-017.** Setup does not finish without a server.

**Precondition.** PixelRelay is newly installed. No server is connected and none is on the network.

**Steps.**

1. Go through setup to the Server step.
2. Wait until the strip says No server found.
3. Try to press Next with A and by tap.
4. Type an address where nothing answers and press Connect.
5. Try to press Next again.

**Expected result.** Next stays dim and cannot be pressed. Under the field stands Server not found. No later step and no Home page can be reached from setup while no server is connected.

**TC-SETUP-018.** The game library step states where the games stand and moves only what the player chooses.

**Precondition.** Setup is at Set up game library. The handheld has games the server lacks, and the server has games the handheld lacks. Note the number of game files on the handheld.

**Steps.**

1. Wait until comparing has ended.
2. Read the rows On both, Upload and Download.
3. Choose nothing and press Next.
4. Finish setup.
5. Count the game files on the handheld and the games on the server.

**Expected result.** The page states the games on both, the games missing on the server and the games on the server only. With nothing chosen no game is copied: the handheld and the server hold the same games as before.

**TC-SETUP-019.** The appearance step asks for nothing.

**Precondition.** Setup is at the Appearance step for the first time.

**Steps.**

1. Look at the main button when the page opens.
2. Press Next without touching Theme or Color.
3. Press Back.
4. Pick Light and another color.
5. Press Next.

**Expected result.** Next is lit from the moment the page opens and leads to Your saves with Dark and the first color kept. After going back, the picked theme and color are taken at once and Next still leads on.

**TC-SETUP-020.** Setup shows nothing the player cannot settle there: a save that needs a decision is asked about on Home, right after.

**Precondition.** Setup is at Your saves. One game has a save on the handheld that differs from a save changed on the server by another device, so it is a conflict.

**Steps.**

1. Press Sync.
2. Wait until the sync has ended.
3. Look for any question about the two saves on the page.
4. Press Done.
5. Look at Home.

**Expected result.** Your saves asks nothing about the conflict and has nothing to press for it. Right after Done, Home asks about that save, on the bottom card, and one press leads to the choice between the two saves.

**TC-SETUP-021.** The last step starts nothing by itself: the first sync begins when the player presses Sync.

**Precondition.** Setup is at the Appearance step. At least one emulator with a save is installed. Note the time of the newest save on the server.

**Steps.**

1. Press Next to open Your saves.
2. Do not press anything for two minutes.
3. Look at the cards and at the server's saves.
4. Press Sync.

**Expected result.** While nothing is pressed the page lists the emulators found, no card has a mark, the strip shows no work, and nothing new is on the server. The first sync starts only after Sync is pressed.

**TC-SETUP-022.** Setup remembers what was done when the app is closed in the middle.

**Precondition.** PixelRelay is newly installed. A server is on the network.

**Steps.**

1. Go through setup until the server is connected and the game library step has compared the games.
2. Close PixelRelay from Android's recent apps.
3. Open PixelRelay again.
4. Go through the steps with Next.

**Expected result.** Access shows its allowed rows ticked, Server shows the Connected row without searching again, and Set up game library shows its rows at once. Nothing has to be allowed, connected or approved a second time.

**TC-SETUP-023.** Going back and forward repeats no work, and setup opened from Settings shows at once what is known.

**Precondition.** Setup is finished on this handheld, with a server, a games folder and emulators with synced saves.

**Steps.**

1. Open Settings, More, and press Open on Setup.
2. Go through the six steps with Next and note what each shows as it opens.
3. On Your saves press Back twice and then Next twice.
4. Leave setup with Done.
5. Install one more supported emulator, open Setup from Settings again and go to Your saves.

**Expected result.** Every step opens in its finished state at once: Access ticked, Server with the Connected row and no search, Set up game library with its rows and no new reading, Appearance with what was picked, Your saves with the emulators, their marks and the result. Going back and forward starts no search, no reading and no sync. After the emulator was installed only what changed is looked at again.

**TC-SETUP-024.** Unlock can be passed over.

**Precondition.** Setup is at Your saves. An emulator that keeps its saves in its own app storage is installed. Unlock is not done.

**Steps.**

1. Press Sync and wait until the sync has ended.
2. Do not press Unlock.
3. Press Done.

**Expected result.** Done is lit and works without Unlock. Setup ends and Home opens. The saves of the emulators that are not locked are synced.

**TC-SETUP-025.** Unlock is offered where an emulator needs it, and the emulators that wait for it are named.

**Precondition.** Setup is at Your saves. Two emulators that keep their saves in their own app storage are installed. Unlock is not done.

**Steps.**

1. Press Sync and wait until the sync has ended.
2. Look at the strip and the cards.
3. Press Done without Unlock.
4. Look at Home.

**Expected result.** On Your saves the strip says how many emulators are locked and carries Unlock, and exactly the locked emulators' cards carry the red lock. On Home the same emulators are named as waiting, with Unlock once for all of them. No Unlock is offered when no emulator is locked.

### PR-SETUP-2 Unlock opens every locked emulator at once

#### TS-SETUP-2.1 Automated tests

**Objective.** Prove by automated tests that: Unlock is done once and opens the saves of every emulator that keeps them in its own app storage.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SETUP-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-026 | app | PR-SETUP-2 | the pairing step names both presses, in order |
| TC-SETUP-027 | app | PR-SETUP-2 | the unlock page names both presses before the user leaves the app |
| TC-SETUP-028 | pc | PR-SETUP-2.1 | the gate holds exactly the app-storage emulators that are not added, while the device is locked |
| TC-SETUP-029 | pc | PR-SETUP-2.1 | unlocking opens the gate for every emulator behind it at once |
| TC-SETUP-030 | pc | PR-SETUP-2 | one that is not supported has nothing to press, and one behind the unlock offers it without asking |
| TC-SETUP-031 | app | PR-SETUP-2.2 | an emulator whose saves Android locks says that it needs Unlock, never that the user should save once |
| TC-SETUP-032 | pc | PR-SETUP-2.1 | a whole sync through the copy sends the folder's save and puts a newer one back in the folder |
| TC-SETUP-033 | pc | PR-SETUP-2.1 | a save fetched into the copy on a pass that was cut short is still put in the folder |
| TC-SETUP-034 | pc | PR-SETUP-2.1 | a save that could not be put back is put back on the next look |
| TC-SETUP-035 | pc | PR-SETUP-2.1 | but not over a save the emulator has written since |
| TC-SETUP-036 | app | PR-SETUP-2.2 | an emulator used with nothing new in the folders that can be read says that it needs Unlock |

#### TS-SETUP-2.2 On a handheld

**Objective.** Prove on a real handheld that: Unlock is done once and opens the saves of every emulator that keeps them in its own app storage.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-037 | device | PR-SETUP-2 | s_locked_screens |
| TC-SETUP-038 | device | PR-SETUP-2 | s_every_emulator |

**TC-SETUP-037.** On a device that was never unlocked, Settings and the home page say that Unlock is needed.

**Precondition.** A handheld with the debug build is connected and signed in. The real unlock is not touched: the app is only opened in the way a never-unlocked device shows it, which ends when the app restarts.

**Steps.**

1. Open the Settings page as a device that was never unlocked shows it, and wait ten seconds.
2. Take a picture and read the page.
3. Open the home page as a device that was never unlocked shows it, and wait ten seconds.
4. Take a picture and read the page.
5. Open the home page in the ordinary way.
6. Read the handheld's log for crashes of the app.

**Expected result.** The Settings page and the home page each show the word Unlock at least once. The log has no crash of the app. Two pictures are kept for a person to look at.

**TC-SETUP-038.** For every emulator that keeps save files, a real save goes up after the emulator is left, Disko says it is synced, and Restore puts the file back byte for byte.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test configuration has one line for each emulator the app calls working with save files: its id, the save's key, one file of that save on the handheld, the game's page, and the emulator's name where a game has saves of several. Each of these emulators is installed and has a real save of its own that is on the server.

**Steps.**

1. Stop the app and turn on its detailed notes for the next hour.
2. For the first emulator, open the game's page as that emulator's page and note the row of the save in use (marked Current).
3. Open the emulator and wait ten seconds.
4. Note the checksum of the save file, then change the file by writing four new bytes at its end.
5. Press Home to leave the emulator.
6. Wait up to 100 seconds for the activity list to say the save was uploaded, and up to 30 seconds more for the save's state.
7. Open the emulator again and wait seven seconds.
8. Wait up to 30 seconds for the detailed notes to say what Disko shows, and take a picture.
9. Press Home and close the emulator.
10. Open the game's page again, scroll to the row noted in step 2, and press Restore in that row.
11. Wait up to 40 seconds for the save file's checksum to be the one noted in step 4, and take a picture.
12. Repeat steps 2 to 11 for every other emulator in the configuration.
13. Compare the emulators that were run with the kit's list of emulators that keep save files.

**Expected result.** For each emulator: the save file can be read before and after the change; the save's state is SENT or IN_SYNC and the activity list says it was uploaded; with the emulator open again, Disko shows the safe state and says the save is synced; after Restore the file is exactly as it was before the change, within 40 seconds. No emulator on the kit's list of those that keep save files is missing from the run.

#### TS-SETUP-2.3 By hand

**Objective.** Prove by hand, on a handheld, that: Unlock is done once and opens the saves of every emulator that keeps them in its own app storage.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-039 | manual | PR-SETUP-2.3 | The app says everything it uses Unlock for |

**TC-SETUP-039.** The app says everything it uses Unlock for.

**Precondition.** PixelRelay is set up. Unlock is not done.

**Steps.**

1. Open Settings, Emulators.
2. Press Unlock on the App storage row.
3. Read the part What Unlock is used for on the Unlock page.
4. Do Unlock.
5. Use the app for a day and note everything it does that needs Unlock (reading and writing saves in app storage, any other).

**Expected result.** The Unlock page lists what Unlock is used for, before Unlock is done. Everything the app is then seen to do through Unlock is on that list.

### PR-SETUP-3 Games move over the cable, in setup

#### TS-SETUP-3.1 Automated tests

**Objective.** Prove by automated tests that: The game library step of setup compares the games on the handheld with the server and moves the games the player chooses over the cable, in both directions.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SETUP-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-040 | app | PR-SETUP-3 | setup's last page says how many games are not on the server in plain gray, with one sentence and nothing to press |
| TC-SETUP-041 | app | PR-SETUP-3 | setup's last page fits every kind of user - a filled server, games only here, games only there, and none anywhere |
| TC-SETUP-042 | pc | PR-SETUP-3.13 | the server's own pages open in the browser, never inside the app |
| TC-SETUP-043 | app | PR-SETUP-3 | two new devices with different games need no first sync between them |
| TC-SETUP-044 | app | PR-SETUP-3 | setup's last page shows its work as it goes, and says what came of it once, as a sentence |

#### TS-SETUP-3.2 By hand

**Objective.** Prove by hand, on a handheld, that: The game library step of setup compares the games on the handheld with the server and moves the games the player chooses over the cable, in both directions.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-045 | person | PR-SETUP-3 | walk |
| TC-SETUP-046 | manual | PR-SETUP-3.1 | What a player needs in order to start, setup does itself |
| TC-SETUP-047 | manual | PR-SETUP-3.2 | The game library step states three numbers: on both, missing on the server, on the server only |
| TC-SETUP-048 | manual | PR-SETUP-3.3 | Games on both need nothing |
| TC-SETUP-049 | manual | PR-SETUP-3.4 | Upload and Download are offered for the games the server lacks and the games the server alone has |
| TC-SETUP-050 | manual | PR-SETUP-3.5 | Games are chosen by system, and nothing is chosen to start with |
| TC-SETUP-051 | manual | PR-SETUP-3.6 | What is chosen is shown with its count and its size, and for Download against the free space |
| TC-SETUP-052 | manual | PR-SETUP-3.7 | No time is promised while games are chosen and moved |
| TC-SETUP-053 | manual | PR-SETUP-3.8 | What was chosen goes into one package, and the helper copies both directions over the cable in one run |
| TC-SETUP-054 | manual | PR-SETUP-3.9 | The handheld counts the games as they arrive |
| TC-SETUP-055 | manual | PR-SETUP-3.10 | The game library step can be passed with nothing moved |
| TC-SETUP-056 | manual | PR-SETUP-3.11 | Setup uses no SD card reader and no download over Wi-Fi, and the handheld never sends a game over the network |
| TC-SETUP-057 | manual | PR-SETUP-3.12 | The same page opens from Settings afterward, by itself, to move more games |
| TC-SETUP-058 | manual | PR-SETUP-3.14 | The last step lists the emulators the app found and starts nothing until Sync is pressed |
| TC-SETUP-059 | manual | PR-SETUP-3.15 | Where saves are locked, Unlock is offered on Your saves, once for all emulators |
| TC-SETUP-060 | manual | PR-SETUP-3.16 | The home page that follows shows nothing that Your saves did not |

**TC-SETUP-045.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SETUP-046.** What a player needs in order to start, setup does itself.

**Precondition.** PixelRelay is newly installed. A server is on the network. Games and emulators with saves are on the handheld.

**Steps.**

1. Go through setup from Welcome to Done on Your saves, doing only what its pages ask.
2. Do not open Settings or any other page.
3. Open an emulator, play, save and leave it.
4. Look at Home.

**Expected result.** After setup alone the save is synced: no folder, permission, server address or emulator has to be set anywhere outside setup before saves sync.

**TC-SETUP-047.** The game library step states three numbers: on both, missing on the server, on the server only.

**Precondition.** Setup is at Set up game library. Counted beforehand by hand: the games on both, the games only on the handheld, the games only on the server.

**Steps.**

1. Wait until the strip has stopped comparing.
2. Read the row On both.
3. Read the row Upload.
4. Read the row Download.

**Expected result.** On both says the number of games on the handheld and the server, Upload says the number missing on the server, Download says the number on the server only. The three numbers equal the counts made by hand.

**TC-SETUP-048.** Games on both need nothing.

**Precondition.** Setup is at Set up game library, compared. Some games are on the handheld and the server.

**Steps.**

1. Look at the group In order.
2. Move the highlight to the row On both and press A.
3. Tap the row.

**Expected result.** On both shows its number and a green tick. It has no button, and pressing it does nothing.

**TC-SETUP-049.** Upload and Download are offered for the games the server lacks and the games the server alone has.

**Precondition.** Setup is at Set up game library, compared. The handheld has games the server lacks and the server has games the handheld lacks.

**Steps.**

1. Look at the group To move.
2. Press Choose on Upload and read the list.
3. Press B.
4. Press Choose on Download and read the list.

**Expected result.** To move has two rows, Upload and Download, each with Choose. The Upload list holds only games missing on the server; the Download list holds only games that are on the server and not on the handheld.

**TC-SETUP-050.** Games are chosen by system, and nothing is chosen to start with.

**Precondition.** Setup is at Set up game library, compared, with games to upload and to download. Nothing was chosen before.

**Steps.**

1. Press Choose on Upload.
2. Look at the tick boxes.
3. Look for a way to tick a single game.
4. Press A on one system, then A again.
5. Press B and do the same for Download.

**Expected result.** Each line is one system with a tick box, its number of games and their size. No box is ticked when the list opens. A ticks a whole system and A again unticks it. No single game can be chosen.

**TC-SETUP-051.** What is chosen is shown with its count and its size, and for Download against the free space.

**Precondition.** Setup is at Set up game library, compared, with games to upload and to download. Note the handheld's free space in Android's settings.

**Steps.**

1. Press Choose on Upload and tick two systems.
2. Read the strip at the foot of the list.
3. Press Done.
4. Press Choose on Download and tick one system.
5. Read the strip at the foot of the list.
6. Tick systems until more is chosen than the handheld has room for.

**Expected result.** The strip says the chosen games by count and size, as in 184 games and 6.1 GB, equal to the sum of the ticked systems. For Download it adds the free space on the handheld, equal to Android's figure. With more ticked than fits it says Not enough room.

**TC-SETUP-052.** No time is promised while games are chosen and moved.

**Precondition.** Setup is at Set up game library with games chosen to upload and to download. A PC with the helper and a cable are at hand.

**Steps.**

1. Read the lists, the strips and the rows for any time.
2. Press Move games.
3. Read the helper's page on the handheld while it waits.
4. Run the helper and read the page while games arrive.

**Expected result.** No page of the step says how long something takes or how long is left. Only counts and sizes are shown.

**TC-SETUP-053.** What was chosen goes into one package, and the helper copies both directions over the cable in one run.

**Precondition.** Setup is at Set up game library with one system chosen to upload and one to download. The PC has PixelRelay Helper. USB debugging is on.

**Steps.**

1. Press Move games.
2. Connect the handheld to the PC with the cable.
3. Run the helper once on the PC and wait until it is done.
4. Press Continue on the handheld.
5. Look at the server's games and the handheld's games folder.

**Expected result.** One run of the helper copies the chosen games to the server and the chosen games to the handheld. The app wrote one package and nothing else is asked on the handheld while the helper runs. Exactly the chosen systems moved.

**TC-SETUP-054.** The handheld counts the games as they arrive.

**Precondition.** Games are chosen to download in Set up game library and Move games was pressed. The helper is ready on the PC.

**Steps.**

1. Run the helper on the PC.
2. Watch the waiting strip on the handheld while it copies.
3. Compare the number with the files appearing in the games folder.
4. Wait until the helper is done.

**Expected result.** The strip says Arriving with a count that grows as each game arrives, as in 88 of 212, and ends at the number chosen. Then it says Done with a green tick and Continue lights up.

**TC-SETUP-055.** The game library step can be passed with nothing moved.

**Precondition.** Setup is at Set up game library, compared, with games to upload and to download.

**Steps.**

1. Tick nothing.
2. Press Next.

**Expected result.** Next is lit and opens Appearance. No game is copied to the handheld or to the server.

**TC-SETUP-056.** Setup uses no SD card reader and no download over Wi-Fi, and the handheld never sends a game over the network.

**Precondition.** A network monitor on the router or the server shows what the handheld sends and fetches. Setup is at Set up game library with games chosen to upload and to download.

**Steps.**

1. Press Move games, without the cable connected.
2. Wait five minutes and watch the network monitor and the games folder.
3. Connect the cable and run the helper.
4. Watch the network monitor while games move.
5. Finish setup.

**Expected result.** Without the cable no game arrives and none leaves. With the helper the games move over the cable only: the network monitor shows no game file sent by the handheld and none downloaded by it. The SD card is never taken out.

**TC-SETUP-057.** The same page opens from Settings afterward, by itself, to move more games.

**Precondition.** Setup is finished. Games remain that were not moved.

**Steps.**

1. Open Settings, Games.
2. Press Open on Set up game library.
3. Look at the page.
4. Choose a system under Download and press Move games.
5. Run the helper on the PC and press Continue.
6. Press Back.

**Expected result.** The game library page opens alone, with no step counter and no Next, showing the same rows as in setup. More games move the same way. Back returns to Settings and no other setup step opens.

**TC-SETUP-058.** The last step lists the emulators the app found and starts nothing until Sync is pressed.

**Precondition.** Setup is at Your saves. Three supported emulators are installed.

**Steps.**

1. Read the strip and count the cards.
2. Wait one minute without pressing.
3. Press Sync.

**Expected result.** The strip says how many emulators were found and each has its card; the page is about saves only and lists no game. Nothing is checked until Sync is pressed; then the app goes through the emulators one after the other.

**TC-SETUP-059.** Where saves are locked, Unlock is offered on Your saves, once for all emulators.

**Precondition.** Setup is at Your saves. Three emulators that keep saves in their own app storage are installed. Unlock is not done.

**Steps.**

1. Press Sync and wait until the sync has ended.
2. Count the Unlock buttons on the page.
3. Press Unlock and do the steps of the Unlock page once.
4. Go back to Your saves.

**Expected result.** The page carries one Unlock, in the strip, and none on a card. After Unlock was done once the app looks through all three emulators and each card gets its tick or the gray mark; no emulator asks for Unlock again.

**TC-SETUP-060.** The home page that follows shows nothing that Your saves did not.

**Precondition.** Setup is at Your saves with the sync ended. Note each emulator's mark and the result in the strip.

**Steps.**

1. Press Done.
2. Compare each emulator's card on Home with its card on Your saves.
3. Read the bottom card on Home.

**Expected result.** Every emulator on Home has the mark it had on Your saves, and Home lists no other emulator. Nothing on Home is new except a question about a save that needs a decision.

### PR-SETUP-4 A server can be set up without knowing how

#### TS-SETUP-4.1 Automated tests

**Objective.** Prove by automated tests that: One helper for Windows installs the server and moves games over the cable, and the app fetches it and hands it to the player.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SETUP-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-061 | pc | PR-SETUP-4.1 | the server helper brings the server back after a restart |
| TC-SETUP-062 | pc | PR-SETUP-4.1 | the server helper leaves the console folders and the games to RomM |
| TC-SETUP-063 | pc | PR-SETUP-4.1 | the server helper ends with the same steps as the README |
| TC-SETUP-064 | app | PR-SETUP-4 | a pairing code that ran out is said, and a new one is given only when asked |
| TC-SETUP-065 | app | PR-SETUP-4.6 | the installer for a server is fetched on the PC from the project's page, and the app carries no copy of it |

#### TS-SETUP-4.2 By hand

**Objective.** Prove by hand, on a handheld, that: One helper for Windows installs the server and moves games over the cable, and the app fetches it and hands it to the player.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-066 | manual | PR-SETUP-4.2 | One helper does both jobs, takes its work from the package the app wrote, and nothing passes between app and helper while it runs |
| TC-SETUP-067 | manual | PR-SETUP-4.3 | A restart of the PC between setting up the server and moving games loses nothing |
| TC-SETUP-068 | manual | PR-SETUP-4.4 | The app fetches the newest helper, puts it in the handheld's storage and says where it is |
| TC-SETUP-069 | manual | PR-SETUP-4.5 | With no internet on the handheld the app says so and offers to try again |
| TC-SETUP-070 | manual | PR-SETUP-4.7 | The app waits for the server to appear on the network and says when it has |
| TC-SETUP-071 | manual | PR-SETUP-4.8 | What Windows asks during the server's installation is answered on the PC |

**TC-SETUP-066.** One helper does both jobs, takes its work from the package the app wrote, and nothing passes between app and helper while it runs.

**Precondition.** A Windows PC with no server. The handheld is in setup at the Server step.

**Steps.**

1. Fetch the helper with I NEED A SERVER, copy the one file to the PC and run it to set up the server.
2. Connect the server and go on to Set up game library.
3. Choose games and press Move games.
4. Put the handheld in airplane mode, with the cable connected.
5. Run the same helper file on the PC.

**Expected result.** The same single file sets up the server and moves the games; no second program is asked for. For the games it does what the package says without asking on the PC what to move, and it finishes with the handheld in airplane mode.

**TC-SETUP-067.** A restart of the PC between setting up the server and moving games loses nothing.

**Precondition.** The helper has set up the server on the PC. The handheld is connected to that server and has games chosen in Set up game library, with Move games pressed.

**Steps.**

1. Restart the PC.
2. Sign in to Windows.
3. Connect the handheld with the cable.
4. Run the helper.

**Expected result.** The server is running again after the restart, and the helper moves the chosen games as if the PC had not been restarted. Nothing has to be set up or chosen again.

**TC-SETUP-068.** The app fetches the newest helper, puts it in the handheld's storage and says where it is.

**Precondition.** PixelRelay is in setup at the Server step. The handheld has internet. Note the version of the newest helper on the project's page from another device.

**Steps.**

1. Press Set up on I NEED A SERVER.
2. Wait until the card shows a green tick.
3. Read where the card says the file is.
4. Connect the handheld to the PC and open it in File Explorer.
5. Copy PixelRelay Helper to the PC and run it.

**Expected result.** The app downloads the helper without opening a website. The card says Internal shared storage, and the file is there when the PC opens the handheld. It is one file, it is the newest version, and it runs on the PC.

**TC-SETUP-069.** With no internet on the handheld the app says so and offers to try again.

**Precondition.** PixelRelay is in setup at the Server step. The handheld's Wi-Fi has no internet.

**Steps.**

1. Press Set up on I NEED A SERVER.
2. Read the helper's card.
3. Press Retry while there is still no internet.
4. Give the handheld internet.
5. Press Retry.

**Expected result.** The card says No internet with the button Retry, and the page goes no further. After internet is back, Retry fetches the helper and the card shows where the file is.

**TC-SETUP-070.** The app waits for the server to appear on the network and says when it has.

**Precondition.** The helper is fetched and copied to a PC with no server. The handheld shows the helper's page of the Server step.

**Steps.**

1. Read the strip before the helper is run.
2. Run the helper on the PC and watch the handheld while it installs.
3. Wait until the server runs.
4. Press Continue.

**Expected result.** The strip says Waiting for your server and shows nothing of the helper's progress. When the server is on the network the strip says Server found with a green tick and Continue lights up. Continue leads to the first page of the step with the new server found.

**TC-SETUP-071.** What Windows asks during the server's installation is answered on the PC.

**Precondition.** The helper is on a PC with no server. The handheld shows the helper's page of the Server step.

**Steps.**

1. Run the helper on the PC.
2. Answer each question Windows asks on the PC.
3. Watch the handheld's page meanwhile.

**Expected result.** Every question of Windows appears and is answered on the PC. The handheld's page asks nothing and says nothing about those questions; it keeps Waiting for your server.

### PR-SETUP-5 Another server gets everything

#### TS-SETUP-5.1 Automated tests

**Objective.** Prove by automated tests that: After connecting to another server, the app sends every save and save state on the device to it, for every emulator.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SETUP-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-072 | app | PR-SETUP-5.1 | every emulator's states are found from where its saves are, and sync without being asked about |
| TC-SETUP-073 | app | PR-SETUP-5.2 | nothing of the old server is left after another is connected |
| TC-SETUP-074 | pc | PR-SETUP-5 | after a new server or folder, a save missing here arrives from the server |
| TC-SETUP-075 | pc | PR-SETUP-5.1 | another server gets every save under its own game, and none is put in place for another |
| TC-SETUP-076 | pc | PR-SETUP-5.2 | another server with other numbers, and both games have a save here |
| TC-SETUP-077 | app | PR-SETUP-5.2 | connected to another server, nothing goes on that was on its way to the one before |
| TC-SETUP-078 | pc | PR-SETUP-5.2 | what one server agreed to says nothing on another server, also after the folder was changed |

#### TS-SETUP-5.2 By hand

**Objective.** Prove by hand, on a handheld, that: After connecting to another server, the app sends every save and save state on the device to it, for every emulator.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-079 | manual | PR-SETUP-5.3 | Sign out and Erase everything each say what will be gone and what stays before they are done |

**TC-SETUP-079.** Sign out and Erase everything each say what will be gone and what stays before they are done.

**Precondition.** PixelRelay is set up and connected to a server, with synced saves and earlier saves kept.

**Steps.**

1. Open Settings, More.
2. Read the Sign out row and press Sign out.
3. Read the warning and press Cancel.
4. Read the Erase everything row and press Erase.
5. Read the warning and press Cancel.
6. Check that the server, the folders and the saves are as before.

**Expected result.** Before anything happens a warning comes up. Sign out? says the app forgets the server and that saves, games and earlier saves stay. Erase everything? says the app forgets the server, the folders, Unlock and the earlier saves it kept, and that saves and games stay. Cancel leaves everything as it was. What is then gone after pressing the red button is exactly what the warning named.

## Finding emulators and saves

### PR-FIND-1 An emulator is found by itself

#### TS-FIND-1.1 Automated tests

**Objective.** Prove by automated tests that: The app adds a supported emulator that is installed by itself, as soon as it knows where that emulator saves.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-001 | pc | PR-FIND-1 | counting changes nothing on the storage, and makes no folder |
| TC-FIND-002 | pc | PR-FIND-1 | whether an emulator is set up is never part of a row |
| TC-FIND-003 | pc | PR-FIND-1 | the app reads no settings file but RetroArch's |
| TC-FIND-004 | pc | PR-FIND-1.10 | giving a folder makes it Ready, and removing it offers it again |
| TC-FIND-005 | app | PR-FIND-1.1 | an installed emulator whose saves are found is added by itself, with nothing asked |
| TC-FIND-006 | app | PR-FIND-1.5 | an installed emulator with no saves found waits, and is added at its first save |
| TC-FIND-007 | app | PR-FIND-1 | an emulator turned off is not added again by finding its saves |
| TC-FIND-008 | pc | PR-FIND-1.11 | the number on a folder leads to the saves below it, and nothing else is counted |
| TC-FIND-009 | pc | PR-FIND-1.11 | saves are found below a place by the emulator's own layout, however deep |
| TC-FIND-010 | app | PR-FIND-1.7 | a folder that only looks like an emulator's saves is not taken for them |
| TC-FIND-011 | pc | PR-FIND-1 | saves in two folders are two answers, and none is chosen |
| TC-FIND-012 | pc | PR-FIND-1 | where there is no save yet there is no answer |
| TC-FIND-013 | app | PR-FIND-1.3 | an emulator's saves are looked for in its own storage and where the games are, and nowhere else |
| TC-FIND-014 | app | PR-FIND-1.7 | saves found in two folders are not asked about, and the one the emulator writes to next is taken |
| TC-FIND-015 | app | PR-FIND-1.3 | an emulator is not looked for again on a timer, only after it was used |
| TC-FIND-016 | pc | PR-FIND-1 | saves sorted into core folders are found with their folder |
| TC-FIND-017 | pc | PR-FIND-1 | saves sorted by both ROM folder and core are found |
| TC-FIND-018 | app | PR-FIND-1.4 | a folder that appears later is picked up by itself and its saves are sent |
| TC-FIND-019 | app | PR-FIND-1.5 | an emulator waiting for its first save is shown, and nothing is asked |
| TC-FIND-020 | app | PR-FIND-1 | every emulator has a way to be known before its first save |
| TC-FIND-021 | app | PR-FIND-1.4 | RetroArch is looked for until its settings can be read, however long that takes |
| TC-FIND-022 | app | PR-FIND-1.7 | an emulator is known by the folders it made when it was opened, before there is a save |
| TC-FIND-023 | app | PR-FIND-1.6 | an emulator whose folder the user picks is found by what it made there, wherever that is, and not RetroArch's own |
| TC-FIND-024 | app | PR-FIND-1.7 | of two folders an emulator could be using, the one it writes in as it is opened is taken |
| TC-FIND-025 | app | PR-FIND-1 | a new device gets the save of a game before the game is first played |
| TC-FIND-026 | app | PR-FIND-1 | RetroArch's save states are looked after from the first look, where its settings say |
| TC-FIND-027 | pc | PR-FIND-1 | a PS2 emulator that has no memory card yet gets one with the server's save on it |
| TC-FIND-028 | app | PR-FIND-1.11 | an emulator pointed at a place above its saves is synced from where they are, and the place is said |
| TC-FIND-029 | app | PR-FIND-1.4 | with no save yet nothing is claimed, and a save that appears later is found by itself |
| TC-FIND-030 | app | PR-FIND-1 | an emulator still waiting for its first save is told to save once when it opens |
| TC-FIND-031 | pc | PR-FIND-1 | saves in one flat folder are found without a folder |
| TC-FIND-032 | pc | PR-FIND-1 | an empty or missing folder gives an empty result |
| TC-FIND-033 | pc | PR-FIND-1 | the saves folder shows the saves that are in it |
| TC-FIND-034 | pc | PR-FIND-1.11 | a folder counted from further up gives the same count as the folder itself |
| TC-FIND-035 | pc | PR-FIND-1 | every emulator has a layout for never having been opened, and there is then nothing to point at |
| TC-FIND-036 | app | PR-FIND-1.6 | an emulator's own folder inside the folder RetroArch saves in is that emulator's, as on a card with one saves folder |
| TC-FIND-037 | app | PR-FIND-1.8 | RetroArch's own PSP core keeps its folder, under its own name or where RetroArch's record shows it played |
| TC-FIND-038 | app | PR-FIND-1.9 | wherever a folder is put and wherever it is moved to, its emulator's saves are found and followed |
| TC-FIND-039 | app | PR-FIND-1.7 | the folder the user gave an emulator in Android's folder picker is its folder, whatever else looks like one |
| TC-FIND-040 | app | PR-FIND-1.7 | whose a folder is comes from evidence, and another emulator's folder inside RetroArch's is not read as RetroArch's |
| TC-FIND-041 | app | PR-FIND-1 | while RetroArch keeps its saves beside the games, a save beside a game is not taken for another emulator's |
| TC-FIND-042 | app | PR-FIND-1.6 | every emulator is found by its own evidence, on whichever storage and in whatever folder that is |
| TC-FIND-043 | pc | PR-FIND-1 | a PlayStation 3 or Vita game folder is not taken for a PSP save |

#### TS-FIND-1.2 On a handheld

**Objective.** Prove on a real handheld that: The app adds a supported emulator that is installed by itself, as soon as it knows where that emulator saves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-044 | device | PR-FIND-1 | s_screens |

**TC-FIND-044.** Every page that can be reached without changing anything opens under its own name, without a crash.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. RetroArch is one of the emulators the app shows.

**Steps.**

1. Open the home page, wait up to ten seconds for its heading, take a picture, and read the heading.
2. Do the same for the Games page.
3. Do the same for the Activity page.
4. Do the same for the Settings page.
5. Do the same for the Queue page.
6. Do the same for the Server page.
7. Do the same for the game folders page.
8. Do the same for the About page.
9. Do the same for the three RetroArch pages: its settings, its own page, and its list of games.
10. Read the handheld's log for crashes of the app.

**Expected result.** Each page's heading begins with its name: home with Emulators, Games with Games, Activity with Activity, Settings with Settings, Queue with Queue, Server with Server, game folders with Games, About with About, and each of the three RetroArch pages with RetroArch. The log has no crash of the app. Eleven pictures are kept for a person to look over.

#### TS-FIND-1.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app adds a supported emulator that is installed by itself, as soon as it knows where that emulator saves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-045 | manual | PR-FIND-1.2 | An emulator is added with nobody ticking anything or picking a folder |

**TC-FIND-045.** An emulator is added with nobody ticking anything or picking a folder.

**Precondition.** PixelRelay is set up. A supported emulator that keeps its saves in a readable folder is not installed yet.

**Steps.**

1. Install the emulator.
2. Open it, play a game, save and leave.
3. Open PixelRelay and look at Home.
4. Open the emulator's page and its settings.

**Expected result.** The emulator has its card on Home and its save is synced. At no point did the app show a list to tick, a question or the folder browser; the Saves row shows the folder found.

### PR-FIND-2 A game's save is followed to where its emulator writes it

#### TS-FIND-2.1 Automated tests

**Objective.** Prove by automated tests that: The app takes as a game's save the file its emulator was last seen to write, and follows the emulator when it saves in another folder.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-046 | pc | PR-FIND-2.5 | changed to an empty folder, sync goes on and the save comes down into it |
| TC-FIND-047 | pc | PR-FIND-2.5 | an empty folder is not refused because another emulator has saves |
| TC-FIND-048 | pc | PR-FIND-2.5 | changed to a folder with a different save, the person is asked and nothing is overwritten |
| TC-FIND-049 | pc | PR-FIND-2 | a folder that lost its saves by itself is filled again |
| TC-FIND-050 | app | PR-FIND-2.5 | changing to an empty folder does not stop sync, and the save comes down into it |
| TC-FIND-051 | app | PR-FIND-2.5 | what was said of the saves in the old folder goes with it |
| TC-FIND-052 | app | PR-FIND-2.2 | a save seen in another folder moves the emulator there, and a different save there is a clash |
| TC-FIND-053 | app | PR-FIND-2.3 | an emulator used with no new save in its folder is looked for again, and followed to a save written elsewhere |
| TC-FIND-054 | app | PR-FIND-2.3 | a look after a use goes by what changed during it, not by what was there before |
| TC-FIND-055 | app | PR-FIND-2.3 | after a use, a save written anywhere on the device is found |
| TC-FIND-056 | app | PR-FIND-2.3 | every emulator's saves are looked for after a use, wherever it wrote them |
| TC-FIND-057 | app | PR-FIND-2.4 | RetroArch's saves kept beside the games are synced there, in every games folder |
| TC-FIND-058 | pc | PR-FIND-2 | kept with the games, saves are sorted from each game's own folder as RetroArch sorts them anywhere |
| TC-FIND-059 | pc | PR-FIND-2 | a save goes between a device that keeps saves with the games and one that does not, both ways |
| TC-FIND-060 | app | PR-FIND-2 | kept with the games and sorted by core, a save is in the core's folder there, and another emulator's folder there stays its own |
| TC-FIND-061 | pc | PR-FIND-2.4 | the folders RetroArch saves to are read from its settings, and nothing is made up |
| TC-FIND-062 | app | PR-FIND-2.4 | RetroArch's folder is followed by itself, and said afterward with the reason |
| TC-FIND-063 | app | PR-FIND-2.5 | a different save in the folder RetroArch moved to is asked about, not overwritten |
| TC-FIND-064 | app | PR-FIND-2.4 | a folder RetroArch names that is not there stops RetroArch, and the old folder is kept |
| TC-FIND-065 | app | PR-FIND-2.4 | settings that were read before and cannot be read now stop RetroArch |
| TC-FIND-066 | app | PR-FIND-2.4 | settings never readable, or that name no folder, leave the folder that was given |
| TC-FIND-067 | app | PR-FIND-2.4 | the save states folder is followed too, and an empty one is not taken for deleted states |
| TC-FIND-068 | pc | PR-FIND-2.1 | of a game's files in two folders, the one its emulator wrote is the save, and other games stay where they are |
| TC-FIND-069 | pc | PR-FIND-2 | a save that turns up in another folder is a save of its own, however new it is |
| TC-FIND-070 | pc | PR-FIND-2.1 | a save known in both folders goes on from whichever its emulator writes |
| TC-FIND-071 | pc | PR-FIND-2 | a save is kept the same in every folder its emulator saves in, and a copy that is not known is left alone |
| TC-FIND-072 | pc | PR-FIND-2.1 | a file the app wrote itself is not taken for the emulator's |
| TC-FIND-073 | pc | PR-FIND-2 | a save its emulator has to make the file for waits alone, and is put in once the file is there |
| TC-FIND-074 | pc | PR-FIND-2 | a save named srm and one named sav are the same save, on every device |
| TC-FIND-075 | pc | PR-FIND-2 | on made-up play, no progress is ever replaced unasked |
| TC-FIND-076 | app | PR-FIND-2.2 | a save beside its game is followed there, whichever name it has, and a blank one elsewhere is not it |
| TC-FIND-077 | app | PR-FIND-2.2 | saves copied to another folder and played on there go on from the copy, with nothing asked |
| TC-FIND-078 | app | PR-FIND-2.1 | a save written elsewhere moves that game alone, and a different save there is a clash |
| TC-FIND-079 | app | PR-FIND-2.1 | a game whose save lies in two folders is not called synced until its emulator was seen to write one |
| TC-FIND-080 | pc | PR-FIND-2.2 | a save that moves to another folder keeps its history and is still checked |
| TC-FIND-081 | app | PR-FIND-2.2 | a saves folder switched inside an emulator is followed as the emulator is left, by the look at that emulator alone |
| TC-FIND-082 | app | PR-FIND-2.6 | a save folder picked for one game inside the emulator is that game's save, wherever it is and whatever it is called |
| TC-FIND-083 | app | PR-FIND-2 | the copies an emulator makes of its saves under other names are not a place it saves in |

#### TS-FIND-2.2 By hand

**Objective.** Prove by hand, on a handheld, that: The app takes as a game's save the file its emulator was last seen to write, and follows the emulator when it saves in another folder.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-084 | manual | PR-FIND-2.7 | What is saved in a folder picked for one game is the next version of that game's save, and a save from another device comes there |

**TC-FIND-084.** What is saved in a folder picked for one game is the next version of that game's save, and a save from another device comes there.

**Precondition.** Two handhelds are set up with the same game in an emulator that lets a save folder be picked per game. The game's save is synced on both.

**Steps.**

1. On handheld A, pick another save folder for that game inside the emulator.
2. Play the game on A, save and leave.
3. Open the game's page in PixelRelay on A.
4. Open PixelRelay on handheld B and wait for the save.
5. Play on B, save and leave.
6. On A, wait for the sync and look in the picked folder.
7. Open the game in the emulator on A.

**Expected result.** On A the game's page shows one save, with the save from the picked folder as its newest version and the earlier ones behind it. B receives it. The save made on B arrives on A in the picked folder, and the emulator on A opens it.

### PR-FIND-3 A save lands where the emulator will open it

#### TS-FIND-3.1 Automated tests

**Objective.** Prove by automated tests that: The app puts a save that arrives in the folder, and under the name, that the emulator on this device uses for that game.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-085 | pc | PR-FIND-3.2 | a save arrives in the folder RetroArch played that game from here |
| TC-FIND-086 | pc | PR-FIND-3.1 | two games by one name on two systems keep a save each, and each arrives where it is told apart |
| TC-FIND-087 | pc | PR-FIND-3.1 | of two games by one name in one folder without sorting, the one on this device has the save, and with both here none is guessed |
| TC-FIND-088 | pc | PR-FIND-3.2 | a save for a game not played here arrives in the folder used for its system |
| TC-FIND-089 | pc | PR-FIND-3.2 | a save missing where it is played is put back there, whatever old copies other cores' folders still have |
| TC-FIND-090 | pc | PR-FIND-3.2 | with nothing in RetroArch's list, a save comes down where it went up |
| TC-FIND-091 | pc | PR-FIND-3.2 | a save already here is copied to the folder the game is now played from, and the old file stays |
| TC-FIND-092 | pc | PR-FIND-3.2 | RetroArch's list is read newest first, by game and by system |
| TC-FIND-093 | pc | PR-FIND-3.2 | a folder in RetroArch's list that is not here is not used |
| TC-FIND-094 | pc | PR-FIND-3.2 | how RetroArch sorts saves decides the folder when its settings can be read |
| TC-FIND-095 | pc | PR-FIND-3.2 | a damaged or strange list says nothing |
| TC-FIND-096 | pc | PR-FIND-3.1 | a save comes down onto the card of the emulator it went up from, and no other |
| TC-FIND-097 | pc | PR-FIND-3.1 | a folder name that could point outside the saves folder is never used |
| TC-FIND-098 | pc | PR-FIND-3.1 | a name from the server that could point outside the folder is never used as a file name |
| TC-FIND-099 | pc | PR-FIND-3.1 | a folder here under other capitals is that folder, not a second one |
| TC-FIND-100 | app | PR-FIND-3.1 | a save from another device comes down into the folder it went up from, made if it is not there |
| TC-FIND-101 | app | PR-FIND-3.2 | a save from another device comes down into the folder RetroArch plays the game from |
| TC-FIND-102 | pc | PR-FIND-3.1 | a save arrives in the folder it was sent from when this device has no folder for its system |
| TC-FIND-103 | pc | PR-FIND-3.1 | a folder this app has no list entry for is still the place, because the save says so |
| TC-FIND-104 | pc | PR-FIND-3.1 | an empty saves folder takes the save where it was sent from |
| TC-FIND-105 | pc | PR-FIND-3.1 | a device that keeps its saves flat takes the save at the top, whatever folder it was sent from |
| TC-FIND-106 | pc | PR-FIND-3.1 | this device's own single folder for the system is used, and the server is not asked |
| TC-FIND-107 | pc | PR-FIND-3.1 | with two folders here for the system, the one the save was sent from is used |
| TC-FIND-108 | pc | PR-FIND-3.1 | a save sent from the top of a saves folder comes down at the top when nothing here says where |
| TC-FIND-109 | pc | PR-FIND-3.1 | the save is named as this device's game file is, when that is the same name in other capitals |
| TC-FIND-110 | pc | PR-FIND-3.1 | a file already where the save would go is never written over |
| TC-FIND-111 | pc | PR-FIND-3.1 | a folder this app made for a download does not make it look as if saves are sorted here |
| TC-FIND-112 | pc | PR-FIND-3.2 | saves sorted by both games folder and core come down in both |
| TC-FIND-113 | pc | PR-FIND-3.1 | the name of the game's file on this device counts, and what the server calls it does not |
| TC-FIND-114 | pc | PR-FIND-3.1 | a save arrives for a game never played here when its place is certain |
| TC-FIND-115 | pc | PR-FIND-3.1 | a save does not arrive when its place would be a guess |
| TC-FIND-116 | pc | PR-FIND-3.1 | an empty saves folder takes arriving saves when the emulator's own settings say how it is laid out |
| TC-FIND-117 | pc | PR-FIND-3 | each layout, set up and synced against a device that was there first |

#### TS-FIND-3.2 On a handheld

**Objective.** Prove on a real handheld that: The app puts a save that arrives in the folder, and under the name, that the emulator on this device uses for that game.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-118 | device | PR-FIND-3.2 | s_two_cores |
| TC-FIND-119 | device | PR-FIND-3 | s_join |

**TC-FIND-118.** Two devices that play the same game with different RetroArch cores share one save, each holding it where its own core looks.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test save is in sync with the server and the stand-in second device. The other core's folder (gpSP unless the configuration names another) is not in the handheld's RetroArch saves folder.

**Steps.**

1. On the stand-in device, write a RetroArch play history that names the test game with the other core, and make that core's folder in its saves folder.
2. Run one sync pass on the stand-in device.
3. Compare the save in the other core's folder there with the test save on the handheld.
4. Change the save in the other core's folder on the stand-in device and run one sync pass there.
5. Restart the app on the handheld and wait until it finishes a pass.
6. Compare the test save on the handheld with the save in the other core's folder on the stand-in device.
7. Change the test save on the handheld, restart the app, and wait for a pass.
8. Run one sync pass on the stand-in device and compare the two saves again.
9. List the handheld's RetroArch saves folder.
10. Remove the play history, the saves and the record of saves from the stand-in device, and run one sync pass there so it uses the handheld's core again.

**Expected result.** The stand-in device has the save in its own core's folder, identical to the handheld's. Changed there, exactly one save is sent, and it arrives on the handheld at the test save's own path. Changed on the handheld, it arrives in the other core's folder on the stand-in device. No folder named after the other core is made on the handheld.

**TC-FIND-119.** A second device that joins with an empty saves folder receives every save, in the folder it went up from, and sends nothing.

**Precondition.** A handheld with the debug build is connected, signed in to the server and unlocked. The test save (a RetroArch save of the test game) is on the handheld and on the server. The stand-in second device (the app's own sync code on the computer) is signed in to the same server.

**Steps.**

1. Empty the stand-in device's saves folder and remove its record of saves.
2. Run one sync pass on the stand-in device.
3. Compare the test save on the stand-in device with the one on the handheld, leaving out the empty space at the end of the file.
4. Run a second sync pass on the stand-in device.

**Expected result.** The first pass receives at least one save and reports nothing sent, no conflict and no failure. The test save is at the same path below the saves folder and has the same size and contents as on the handheld. The second pass sends nothing, receives nothing and reports no conflict or failure.

### PR-FIND-4 An emulator works fully, or it is "Soon"

#### TS-FIND-4.1 Automated tests

**Objective.** Prove by automated tests that: The app calls an emulator working only after a real save has gone through it on a real device, and every other emulator is "Soon".

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-120 | pc | PR-FIND-4 | whether an emulator is set up is never part of a row |
| TC-FIND-121 | pc | PR-FIND-4 | a decision about one emulator's save is carried out on that emulator's card |
| TC-FIND-122 | pc | PR-FIND-4.2 | an emulator the app cannot look after is only ever Soon, in the quiet line |
| TC-FIND-123 | app | PR-FIND-4.1 | every emulator the app calls working is one the device checks prove with a real save |
| TC-FIND-124 | app | PR-FIND-4.1 | the README names the same game files for each emulator as the app does |
| TC-FIND-125 | pc | PR-FIND-4 | a Peanuts Native game's number is read from its own game file, whatever comes first in it |
| TC-FIND-126 | pc | PR-FIND-4 | Peanuts Native's saves are told by their number, and what it keeps beside them is left alone |
| TC-FIND-127 | app | PR-FIND-4.2 | a Switch emulator is Soon, and one added before is no longer looked after |
| TC-FIND-128 | pc | PR-FIND-4 | the list of emulators is well formed, and no app is listed twice |
| TC-FIND-129 | pc | PR-FIND-4 | an emulator taken out on purpose is not in the list, and is not added again |
| TC-FIND-130 | app | PR-FIND-4 | an older list does not bring back an emulator that was taken out |
| TC-FIND-131 | app | PR-FIND-4.3 | a newer list of emulators is taken once a day, also on a device where that was once switched off |
| TC-FIND-132 | app | PR-FIND-4.2 | a system whose saves are Soon is never called safe, and its saves are left alone |

#### TS-FIND-4.2 On a handheld

**Objective.** Prove on a real handheld that: The app calls an emulator working only after a real save has gone through it on a real device, and every other emulator is "Soon".

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-133 | device | PR-FIND-4.1 | s_every_emulator |
| TC-FIND-134 | device | PR-FIND-4.1 | s_card_wait (armsx2) |
| TC-FIND-135 | device | PR-FIND-4.1 | s_card_wait (nethersx2) |

**TC-FIND-133.** For every emulator that keeps save files, a real save goes up after the emulator is left, Disko says it is synced, and Restore puts the file back byte for byte.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test configuration has one line for each emulator the app calls working with save files: its id, the save's key, one file of that save on the handheld, the game's page, and the emulator's name where a game has saves of several. Each of these emulators is installed and has a real save of its own that is on the server.

**Steps.**

1. Stop the app and turn on its detailed notes for the next hour.
2. For the first emulator, open the game's page as that emulator's page and note the row of the save in use (marked Current).
3. Open the emulator and wait ten seconds.
4. Note the checksum of the save file, then change the file by writing four new bytes at its end.
5. Press Home to leave the emulator.
6. Wait up to 100 seconds for the activity list to say the save was uploaded, and up to 30 seconds more for the save's state.
7. Open the emulator again and wait seven seconds.
8. Wait up to 30 seconds for the detailed notes to say what Disko shows, and take a picture.
9. Press Home and close the emulator.
10. Open the game's page again, scroll to the row noted in step 2, and press Restore in that row.
11. Wait up to 40 seconds for the save file's checksum to be the one noted in step 4, and take a picture.
12. Repeat steps 2 to 11 for every other emulator in the configuration.
13. Compare the emulators that were run with the kit's list of emulators that keep save files.

**Expected result.** For each emulator: the save file can be read before and after the change; the save's state is SENT or IN_SYNC and the activity list says it was uploaded; with the emulator open again, Disko shows the safe state and says the save is synced; after Restore the file is exactly as it was before the change, within 40 seconds. No emulator on the kit's list of those that keep save files is missing from the run.

**TC-FIND-134.** ARMSX2: a newer save for a game on a memory card waits while the emulator runs, on screen or behind the home screen, and is put on the card once it is closed.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. ARMSX2 is installed with a memory card that holds a real save of the test game, and that save is on the server. The test configuration has a line for ARMSX2: its id, its app, the card's path on the handheld, and the game's key. The stand-in second device is signed in to the same server.

**Steps.**

1. Copy the memory card from the handheld to the computer and compare the copy's checksum with the card's. If they differ, stop.
2. If the stand-in device has no card for ARMSX2, make a blank one; then run one pass over its card.
3. Close ARMSX2 on the handheld, restart the app, and wait until it finishes a pass.
4. Note the saves on the handheld's card, each with its sum, and the card's checksum.
5. Open ARMSX2 and wait eight seconds.
6. On the stand-in device, swap the test game's save on its card and send it.
7. Ask the app for a look, with the message another device sends after it uploads a save.
8. Wait up to 60 seconds for the app to record the game's save as waiting for the emulator.
9. Read the card's checksum.
10. Press Home, wait five seconds, ask the app for a look again, and wait 25 seconds.
11. Check that ARMSX2 is still running, and read the card's checksum.
12. Close ARMSX2.
13. Wait up to 60 seconds for the save's state to change, then note the saves on the card again.
14. On the stand-in device, swap the game's save back and send it; ask the app for a look.
15. Wait up to 180 seconds for the saves on the handheld's card to be as noted in step 4.

**Expected result.** A copy of the card is kept before anything is changed, identical to the card. The stand-in device's changed save is sent. The app records the save as WAITING_FOR_EMULATOR within 60 seconds. The card is unchanged while ARMSX2 is on screen, and still unchanged while it runs behind the home screen. Within 60 seconds of ARMSX2 being closed the save is RECEIVED or IN_SYNC. Exactly one save on the card changed, and it is the other device's save. After the save is changed back on the other device, the saves on the card are as they were at the start.

**TC-FIND-135.** NetherSX2: a newer save for a game on a memory card waits while the emulator runs, on screen or behind the home screen, and is put on the card once it is closed.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. NetherSX2 is installed with a memory card that holds a real save of the test game, and that save is on the server. The test configuration has a line for NetherSX2: its id, its app, the card's path on the handheld, and the game's key. The stand-in second device is signed in to the same server.

**Steps.**

1. Copy the memory card from the handheld to the computer and compare the copy's checksum with the card's. If they differ, stop.
2. If the stand-in device has no card for NetherSX2, make a blank one; then run one pass over its card.
3. Close NetherSX2 on the handheld, restart the app, and wait until it finishes a pass.
4. Note the saves on the handheld's card, each with its sum, and the card's checksum.
5. Open NetherSX2 and wait eight seconds.
6. On the stand-in device, swap the test game's save on its card and send it.
7. Ask the app for a look, with the message another device sends after it uploads a save.
8. Wait up to 60 seconds for the app to record the game's save as waiting for the emulator.
9. Read the card's checksum.
10. Press Home, wait five seconds, ask the app for a look again, and wait 25 seconds.
11. Check that NetherSX2 is still running, and read the card's checksum.
12. Close NetherSX2.
13. Wait up to 60 seconds for the save's state to change, then note the saves on the card again.
14. On the stand-in device, swap the game's save back and send it; ask the app for a look.
15. Wait up to 180 seconds for the saves on the handheld's card to be as noted in step 4.

**Expected result.** A copy of the card is kept before anything is changed, identical to the card. The stand-in device's changed save is sent. The app records the save as WAITING_FOR_EMULATOR within 60 seconds. The card is unchanged while NetherSX2 is on screen, and still unchanged while it runs behind the home screen. Within 60 seconds of NetherSX2 being closed the save is RECEIVED or IN_SYNC. Exactly one save on the card changed, and it is the other device's save. After the save is changed back on the other device, the saves on the card are as they were at the start.

#### TS-FIND-4.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app calls an emulator working only after a real save has gone through it on a real device, and every other emulator is "Soon".

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-136 | person | PR-FIND-4.1 | an emulator's page shows its game files |

**TC-FIND-136.** An emulator's page names the kinds of game file that emulator works with.

**Precondition.** The build under test is installed on a handheld, signed in and unlocked. At least one emulator is shown on the app's home page.

**Steps.**

1. Open the app's home page.
2. Open an emulator's page.
3. Read the kinds of game file the page names for that emulator.

**Expected result.** The emulator's page names the kinds of game file for that emulator, where a person can read them.

### PR-FIND-5 Two versions of one emulator share a save

#### TS-FIND-5.1 Automated tests

**Objective.** Prove by automated tests that: Each installed version of an emulator has its own card, and the versions share one save for each game.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-137 | app | PR-FIND-5.1 | two versions of one emulator are two rows that share one save |
| TC-FIND-138 | app | PR-FIND-5.1 | a version beside another keeps what the first one was given |

### PR-FIND-6 One switch turns an emulator off

#### TS-FIND-6.1 Automated tests

**Objective.** Prove by automated tests that: One switch turns an emulator off, and the app then leaves its folder and its saves exactly as they are.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-6 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-139 | app | PR-FIND-6.2 | an emulator turned off and on again goes on in the folder it had |
| TC-FIND-140 | app | PR-FIND-6 | an emulator that was paused by an earlier version is off, and stays so |
| TC-FIND-141 | app | PR-FIND-6.1 | removing an emulator takes its saves off every list at once and leaves its files alone |

#### TS-FIND-6.2 By hand

**Objective.** Prove by hand, on a handheld, that: One switch turns an emulator off, and the app then leaves its folder and its saves exactly as they are.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-142 | manual | PR-FIND-6.3 | There is no way but the Sync switch to keep a save out of sync |

**TC-FIND-142.** There is no way but the Sync switch to keep a save out of sync.

**Precondition.** PixelRelay is set up with several emulators and games with saves.

**Steps.**

1. Open an emulator's settings and read every row.
2. Open a game's page and read everything that can be pressed.
3. Open Settings and go through all six parts.
4. Open Disko over an emulator and read his bubble.

**Expected result.** The only control that keeps saves out of sync is the Sync switch in an emulator's settings. No game, save or folder has a switch, a tick box, a pause or an exclude of its own.

### PR-FIND-7 A change inside an emulator does not go unnoticed

#### TS-FIND-7.1 Automated tests

**Objective.** Prove by automated tests that: When an emulator was opened five times and no save changed, the app says "Not synced" for it and gives the one action that resolves it.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-7 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-143 | pc | PR-FIND-7.1 | an emulator is opened when it comes up from another app, not each time its own pages change |
| TC-FIND-144 | pc | PR-FIND-7.1 | no new save is said only of an emulator that was left, opened after its last save and after its folder was given |
| TC-FIND-145 | pc | PR-FIND-7.1 | five openings without a save, each 12 hours after the last counted, are a flag, and openings close together are one |
| TC-FIND-146 | pc | PR-FIND-7.1 | a new save or another folder starts the count again |
| TC-FIND-147 | pc | PR-FIND-7 | the number of openings and the hours between them can be others |
| TC-FIND-148 | app | PR-FIND-7 | both numbers can be changed, and what was counted is counted again by them |
| TC-FIND-149 | app | PR-FIND-7 | an emulator opened without a new save no longer counts as all good, until a save or a folder comes |
| TC-FIND-150 | app | PR-FIND-7.2 | it is flagged at the fifth opening in a row, said once on the home page, and a save ends it |
| TC-FIND-151 | app | PR-FIND-7 | without usage access nothing is claimed of an emulator |
| TC-FIND-152 | app | PR-FIND-7 | RetroArch is not asked about while its folder is followed |
| TC-FIND-153 | app | PR-FIND-7 | a wrong folder given here is put right, and the reason is that one |

#### TS-FIND-7.2 By hand

**Objective.** Prove by hand, on a handheld, that: When an emulator was opened five times and no save changed, the app says "Not synced" for it and gives the one action that resolves it.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-154 | manual | PR-FIND-7.3 | Before the fifth opening without a new save nothing is shown |
| TC-FIND-155 | manual | PR-FIND-7.4 | When an update of an emulator changes where it saves, the app follows, and nothing there is called synced before the emulator wrote a save |

**TC-FIND-154.** Before the fifth opening without a new save nothing is shown.

**Precondition.** PixelRelay is set up with usage access allowed. An emulator's saves are synced. In Developer tools, No new save: hours apart is set to 0 and No new save: openings is 5 in a row.

**Steps.**

1. Open the emulator and leave it without saving.
2. Look at Home, the emulator's page, its settings and Disko.
3. Repeat three more times, four openings in all.
4. Open and leave the emulator a fifth time.
5. Look at the same places.

**Expected result.** After each of the first four openings the emulator keeps its green tick, its Saves row has no mark, no bottom card is up and Disko is not red. Only after the fifth opening does it say Not synced.

**TC-FIND-155.** When an update of an emulator changes where it saves, the app follows, and nothing there is called synced before the emulator wrote a save.

**Precondition.** PixelRelay is set up. An emulator's saves are synced. An update of that emulator that saves in another folder is at hand (or the older and the newer version that differ in this).

**Steps.**

1. Install the update.
2. Open PixelRelay before the emulator is opened and look at the emulator's card and its games.
3. Open the emulator, play, save and leave.
4. Look at the emulator's settings and the game's page.

**Expected result.** After the update no save in the new folder is shown as synced until the emulator has written one. After the save, the Saves row shows the new folder and the game is synced, with nothing asked.

## Matching saves to games

### PR-MATCH-1 A game is known by its signature, never by its name

#### TS-MATCH-1.1 Automated tests

**Objective.** Prove by automated tests that: The app knows a game by the signature of its file, never by its name.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-MATCH-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-001 | app | PR-MATCH-1 | a server that does not hand over pieces of a game still has it recognized, or nothing is claimed |
| TC-MATCH-002 | pc | PR-MATCH-1 | a save or a save state beside a game is not listed as a game, whichever emulator made it |
| TC-MATCH-003 | pc | PR-MATCH-1 | device and server games are put side by side |
| TC-MATCH-004 | pc | PR-MATCH-1 | links are kept on the device and dropped only for a reason |
| TC-MATCH-005 | app | PR-MATCH-1.3 | games are the files in the folders given, tied to the server's by the app itself |
| TC-MATCH-006 | app | PR-MATCH-1 | a game with saves in two emulators is the same game for both, and has its picture on each page |
| TC-MATCH-007 | pc | PR-MATCH-1 | the same contents under another name are the same game, and the same name with other contents is not |
| TC-MATCH-008 | pc | PR-MATCH-1.2 | a compressed copy is another game than the plain one, and so is one packed otherwise |
| TC-MATCH-009 | pc | PR-MATCH-1.5 | a difference anywhere in a large file is found, by the whole of it, and that wins over the pieces |
| TC-MATCH-010 | pc | PR-MATCH-1.1 | the same game twice on the server is one game for every device |
| TC-MATCH-011 | pc | PR-MATCH-1 | with the server away nothing is concluded, and what was found before still holds |
| TC-MATCH-012 | pc | PR-MATCH-1.7 | a file replaced under the same name is looked at anew |
| TC-MATCH-013 | pc | PR-MATCH-1 | nothing is read of games that are not asked about, and nothing is read twice |
| TC-MATCH-014 | pc | PR-MATCH-1 | a game of several files is known by the files that hold it, whatever its sheet is called |
| TC-MATCH-015 | pc | PR-MATCH-1.1 | in any library each file is tied to the server's game of the same contents, and to no other |
| TC-MATCH-016 | pc | PR-MATCH-1.8 | what a file was found to be goes before any name, and a likely one is only called likely |
| TC-MATCH-017 | pc | PR-MATCH-1.2 | a file of the same name that is another game stands beside the server's |
| TC-MATCH-018 | pc | PR-MATCH-1.7 | the server's file of a game is replaced by another version, and the one here is that game no longer |
| TC-MATCH-019 | pc | PR-MATCH-1 | a game the server had a wrong file of is found once that is put right |
| TC-MATCH-020 | pc | PR-MATCH-1 | a server that answers oddly does not hide a game for good |
| TC-MATCH-021 | pc | PR-MATCH-1.4 | every piece of a file counts, wherever it differs |
| TC-MATCH-022 | pc | PR-MATCH-1 | a file that is gone is not compared, and is the same game when it is back |
| TC-MATCH-023 | pc | PR-MATCH-1 | some of a game's files are that game's begun upload only under the name it was begun with |
| TC-MATCH-024 | pc | PR-MATCH-1 | a file that arrived is held to the server's, a checksum where there is one and its pieces otherwise |
| TC-MATCH-025 | pc | PR-MATCH-1 | a small file is held to the server's checksum at once, so a difference between its pieces is seen |
| TC-MATCH-026 | pc | PR-MATCH-1.6 | a game changed while the whole of it is read is not concluded on |

### PR-MATCH-2 A save belongs to the game its emulator made it for

#### TS-MATCH-2.1 Automated tests

**Objective.** Prove by automated tests that: The app ties each save to the game its emulator made it for, by that emulator's own way of saying which game a save is for.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-MATCH-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-027 | app | PR-MATCH-2 | a game here beside another one of its name on the server stays apart, and its save does not go to the other |
| TC-MATCH-028 | app | PR-MATCH-2 | a game comes down beside another one of its name, and its save comes to it and not to the other |
| TC-MATCH-029 | app | PR-MATCH-2.1 | saves and save states reach a game that has another name here, both ways |
| TC-MATCH-030 | app | PR-MATCH-2 | two different files of one title are two games on every page, each with its own save |
| TC-MATCH-031 | app | PR-MATCH-2 | two games of one name are counted as two, and neither is opened or shown in place of the other |
| TC-MATCH-032 | pc | PR-MATCH-2 | a game's folders are packed into one bundle, and a bundle the sync replaced is unpacked over them |
| TC-MATCH-033 | pc | PR-MATCH-2.1 | each emulator's rule says which game a save file belongs to, and leaves other files alone |
| TC-MATCH-034 | pc | PR-MATCH-2.1 | a save reaches a device where the game has another name, both ways |
| TC-MATCH-035 | pc | PR-MATCH-2 | saves of two games that share a name never meet |
| TC-MATCH-036 | pc | PR-MATCH-2.2 | a game renamed on the device keeps its save, and its history |
| TC-MATCH-037 | pc | PR-MATCH-2.2 | another game's file put under the same name does not get the old game's save sent as its own |
| TC-MATCH-038 | pc | PR-MATCH-2.1 | a game inside an archive is found by the name the emulator gives the save |
| TC-MATCH-039 | pc | PR-MATCH-2 | with the server away a save waits, and is sent to its own game afterward |
| TC-MATCH-040 | pc | PR-MATCH-2 | two games of one name on two systems each keep their own save when the folder says which |
| TC-MATCH-041 | pc | PR-MATCH-2.1 | an emulator's bundle goes to the same game under each device's own name for it |
| TC-MATCH-042 | pc | PR-MATCH-2 | whatever two devices call their games, each game has one save, the one last played |
| TC-MATCH-043 | pc | PR-MATCH-2.1 | a save is named as this device's game file is, whatever the game is called on the server |
| TC-MATCH-044 | pc | PR-MATCH-2.1 | a game's code is read from its disc image |
| TC-MATCH-045 | pc | PR-MATCH-2.1 | in a folder of saves named after their games any file or folder is its game's save |
| TC-MATCH-046 | pc | PR-MATCH-2 | a switch save is filed under this device's own profile |
| TC-MATCH-047 | pc | PR-MATCH-2 | the profile is read from the emulator's own list |
| TC-MATCH-048 | pc | PR-MATCH-2.1 | a switch game's number comes from its ticket or its name |
| TC-MATCH-049 | pc | PR-MATCH-2.1 | the rules for melonDS and Gopher64 name the game each save file is for |
| TC-MATCH-050 | pc | PR-MATCH-2.1 | an n64 game's fingerprint is read from the game file |
| TC-MATCH-051 | pc | PR-MATCH-2 | a record kept under the file's path is carried over |
| TC-MATCH-052 | pc | PR-MATCH-2.4 | a game of the same name on a system the core cannot run is not the save's |
| TC-MATCH-053 | pc | PR-MATCH-2 | a save from a core this app does not know is its file's all the same |
| TC-MATCH-054 | pc | PR-MATCH-2 | progress in the version here does not go to the one the server has now |
| TC-MATCH-055 | pc | PR-MATCH-2 | a server set up anew at the same address gets every save under its own game |
| TC-MATCH-056 | pc | PR-MATCH-2.2 | two games that take turns under one name each keep their own save |
| TC-MATCH-057 | pc | PR-MATCH-2.2 | a game is renamed and another gets its name, and the save goes with the first |
| TC-MATCH-058 | pc | PR-MATCH-2.4 | an old copy of a save in another core's folder is not the save of the game that comes next |
| TC-MATCH-059 | pc | PR-MATCH-2 | a game replaced and played with the server away has a save of its own |
| TC-MATCH-060 | pc | PR-MATCH-2.4 | a game replaced by one of the same size and time sends nothing to the one before |
| TC-MATCH-061 | pc | PR-MATCH-2 | two kinds of file of one disc take turns under one memory card, each with its own save |
| TC-MATCH-062 | pc | PR-MATCH-2 | a game still being copied in is not taken for another game |
| TC-MATCH-063 | pc | PR-MATCH-2 | the save of a patched disc of the same size is not sent before all of the file was read |
| TC-MATCH-064 | pc | PR-MATCH-2 | nor does the original's save come for it |
| TC-MATCH-065 | pc | PR-MATCH-2.2 | a game removed from here, its save changed, comes back under another name with that save |
| TC-MATCH-066 | pc | PR-MATCH-2.4 | the save of a replaced game is not taken for that of the next one, which the server does not have |
| TC-MATCH-067 | pc | PR-MATCH-2.2 | the history kept for a game the server lacks does not become the next game's |
| TC-MATCH-068 | pc | PR-MATCH-2 | a game whose save made way has none here until it is back |
| TC-MATCH-069 | pc | PR-MATCH-2.2 | a state recorded before its game's signature was known stays that game's when another takes the name |
| TC-MATCH-070 | pc | PR-MATCH-2.2 | saves of two games the server lacks that take turns under one name are kept apart |

#### TS-MATCH-2.2 On a handheld

**Objective.** Prove on a real handheld that: The app ties each save to the game its emulator made it for, by that emulator's own way of saying which game a save is for.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-071 | device | PR-MATCH-2 | s_every_emulator |

**TC-MATCH-071.** For every emulator that keeps save files, a real save goes up after the emulator is left, Disko says it is synced, and Restore puts the file back byte for byte.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test configuration has one line for each emulator the app calls working with save files: its id, the save's key, one file of that save on the handheld, the game's page, and the emulator's name where a game has saves of several. Each of these emulators is installed and has a real save of its own that is on the server.

**Steps.**

1. Stop the app and turn on its detailed notes for the next hour.
2. For the first emulator, open the game's page as that emulator's page and note the row of the save in use (marked Current).
3. Open the emulator and wait ten seconds.
4. Note the checksum of the save file, then change the file by writing four new bytes at its end.
5. Press Home to leave the emulator.
6. Wait up to 100 seconds for the activity list to say the save was uploaded, and up to 30 seconds more for the save's state.
7. Open the emulator again and wait seven seconds.
8. Wait up to 30 seconds for the detailed notes to say what Disko shows, and take a picture.
9. Press Home and close the emulator.
10. Open the game's page again, scroll to the row noted in step 2, and press Restore in that row.
11. Wait up to 40 seconds for the save file's checksum to be the one noted in step 4, and take a picture.
12. Repeat steps 2 to 11 for every other emulator in the configuration.
13. Compare the emulators that were run with the kit's list of emulators that keep save files.

**Expected result.** For each emulator: the save file can be read before and after the change; the save's state is SENT or IN_SYNC and the activity list says it was uploaded; with the emulator open again, Disko shows the safe state and says the save is synced; after Restore the file is exactly as it was before the change, within 40 seconds. No emulator on the kit's list of those that keep save files is missing from the run.

#### TS-MATCH-2.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app ties each save to the game its emulator made it for, by that emulator's own way of saying which game a save is for.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-072 | manual | PR-MATCH-2.3 | Seeing the emulator write a save while a game is played settles which game the save is for |
| TC-MATCH-073 | manual | PR-MATCH-2.5 | A save the app cannot tie to a game, whose game is on the device, is said to be not synced, and nobody is asked |
| TC-MATCH-074 | manual | PR-MATCH-2.6 | Two different files with the same code share the one save the emulator keeps for both, on that device only |

**TC-MATCH-072.** Seeing the emulator write a save while a game is played settles which game the save is for.

**Precondition.** PixelRelay is set up with usage access allowed. A game is on the handheld and on the server and has no save. Its emulator names saves in a way that does not carry the game file's name (for example by a code).

**Steps.**

1. Open the game in the emulator.
2. Play and save inside the game.
3. Leave the emulator.
4. Open the game's page in PixelRelay.
5. Open the save on the server's page in the browser.

**Expected result.** The save is shown on that game's page as synced, and on the server it is filed under that game. Nothing was asked.

**TC-MATCH-073.** A save the app cannot tie to a game, whose game is on the device, is said to be not synced, and nobody is asked.

**Precondition.** PixelRelay is set up. A save file is put by hand into an emulator's saves folder under a name that matches no game, while its game is on the handheld.

**Steps.**

1. Open PixelRelay and press Sync.
2. Look at the emulator's card and page.
3. Look for any question or list that asks which game the save belongs to.
4. Look at the server's saves.

**Expected result.** The emulator says Not synced for that save. No page asks which game it is for and nothing offers to repair it. The save is not on the server and no other game received it.

**TC-MATCH-074.** Two different files with the same code share the one save the emulator keeps for both, on that device only.

**Precondition.** Two handhelds are set up. Handheld A has two different files of one disc that carry the same code (for example a .chd and an .iso) in an emulator that names saves by code. Handheld B has one of them.

**Steps.**

1. On A, play the first file, save and leave.
2. On A, open the second file in the emulator and check that it loads the same save.
3. Open both games' pages in PixelRelay on A.
4. Wait for the sync and look at B and at the server.

**Expected result.** On A both games show the one save the emulator keeps, and nothing is asked. The save is sent for the game that was played, B receives it only for the file it has, and the other file's game on the server gets no save from it.

### PR-MATCH-3 A game has one save in each emulator

#### TS-MATCH-3.1 Automated tests

**Objective.** Prove by automated tests that: A game has one save in each emulator, and the saves of two emulators are never mixed.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-MATCH-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-075 | pc | PR-MATCH-3.1 | two cores on two devices play one save, and it goes back and forth between them |
| TC-MATCH-076 | pc | PR-MATCH-3.3 | a copy the user made beside the save is never sent and never written |
| TC-MATCH-077 | pc | PR-MATCH-3.1 | a save started over in another core's folder is asked about, and neither is lost |
| TC-MATCH-078 | pc | PR-MATCH-3.1 | an old copy left in the folder of a core used before is brought up to date when it is played again |
| TC-MATCH-079 | pc | PR-MATCH-3 | what earlier versions kept by folder is carried over with its history |
| TC-MATCH-080 | pc | PR-MATCH-3.1 | every send of a game's save is filed under one name on the server, whichever core played it |
| TC-MATCH-081 | app | PR-MATCH-3.1 | a game keeps its slot on the server when this device plays it with another core |
| TC-MATCH-082 | app | PR-MATCH-3 | of what earlier versions filed by folder, the newest is the save |
| TC-MATCH-083 | pc | PR-MATCH-3.2 | the same game on two emulators' cards is two saves, each sent to its own line |
| TC-MATCH-084 | pc | PR-MATCH-3.2 | each emulator's pass sees only its own records, and neither calls the other's save gone |
| TC-MATCH-085 | pc | PR-MATCH-3.4 | a clock file is sent with its save and arrives with it |
| TC-MATCH-086 | pc | PR-MATCH-3.4 | a clock moves only when its save moves, so two devices never send theirs back and forth |
| TC-MATCH-087 | pc | PR-MATCH-3.4 | the server is asked once however often a folder is looked at, and a clock is not written under an open emulator |
| TC-MATCH-088 | pc | PR-MATCH-3.4 | a save that is here without its clock is given it |
| TC-MATCH-089 | app | PR-MATCH-3.4 | a clock file beside a RetroArch save reaches the server with it |
| TC-MATCH-090 | pc | PR-MATCH-3.4 | a clock that was cut off on its way is sent at the next look, also after a restart |
| TC-MATCH-091 | pc | PR-MATCH-3 | saves with other endings are found, and a file kept beside the usual save is not a second save |
| TC-MATCH-092 | pc | PR-MATCH-3 | the same save folders always pack to the same bytes, and unpack to what went in |
| TC-MATCH-093 | pc | PR-MATCH-3 | a save that is one file among many is bundled and put back without touching its neighbors |
| TC-MATCH-094 | pc | PR-MATCH-3 | a save that is one file at the top of its folder is bundled and put back |
| TC-MATCH-095 | pc | PR-MATCH-3 | a mapped tree keeps saves under shared names |
| TC-MATCH-096 | pc | PR-MATCH-3 | two saves for one game are not both uploaded |
| TC-MATCH-097 | pc | PR-MATCH-3.2 | progress in one emulator is sent on its line and leaves the other's save alone |
| TC-MATCH-098 | pc | PR-MATCH-3.2 | two emulators' saves of one name, for a game not on the server, keep apart |
| TC-MATCH-099 | pc | PR-MATCH-3.4 | two clocks cut off in one look are both sent at the next |
| TC-MATCH-100 | pc | PR-MATCH-3.4 | a clock that could not be fetched or put in place yet comes at a later look, over the old one and after a restart |
| TC-MATCH-101 | pc | PR-MATCH-3.4 | a clock still owed is given up when another device's save arrives, and that one's clock comes |
| TC-MATCH-102 | pc | PR-MATCH-3.1 | of a game's saves in several lines of RetroArch's the newest is the save |
| TC-MATCH-103 | pc | PR-MATCH-3.4 | the clock that arrives is the one sent with the save that arrived, not one the server had before |

### PR-MATCH-4 Only the games on the device count

#### TS-MATCH-4.1 Automated tests

**Objective.** Prove by automated tests that: The app looks after the saves of the games that are on the device, and of no others.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-MATCH-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-104 | pc | PR-MATCH-4.5 | a save whose game is not on this device is not shown, kept or sent, and its file is left alone |
| TC-MATCH-105 | pc | PR-MATCH-4.9 | a save with no known game that is written again is said to be not synced |
| TC-MATCH-106 | pc | PR-MATCH-4.6 | what was played before a game was removed is still sent, and nothing is shown of it |
| TC-MATCH-107 | pc | PR-MATCH-4.5 | a save on a card whose game is not on this device is not shown or kept |
| TC-MATCH-108 | pc | PR-MATCH-4.5 | a save state whose game is not on this device is not shown |
| TC-MATCH-109 | pc | PR-MATCH-4.3 | a save arrives only for a game whose file is on this device |
| TC-MATCH-110 | pc | PR-MATCH-4.3 | a state for a game that is not on this device is not fetched |
| TC-MATCH-111 | pc | PR-MATCH-4.7 | a save that is gone together with its game stays away, and comes back with it |
| TC-MATCH-112 | pc | PR-MATCH-4.7 | a save gone from a memory card together with its game stays away, and comes back with it |
| TC-MATCH-113 | pc | PR-MATCH-4.4 | no save arrives, and none is taken for gone, while the games cannot all be read |
| TC-MATCH-114 | pc | PR-MATCH-4.4 | the card with the games is out and comes back, with a save changed meanwhile |
| TC-MATCH-115 | pc | PR-MATCH-4.3 | a newer save waits on the server for a game that is not here, though its old save is |
| TC-MATCH-116 | pc | PR-MATCH-4.4 | with a games folder out, a game that is not seen is neither here nor gone |
| TC-MATCH-117 | pc | PR-MATCH-4.3 | a newer card save waits on the server for a game that is not here |
| TC-MATCH-118 | pc | PR-MATCH-4.5 | nothing is said of a state whose game has made way for another |
| TC-MATCH-119 | app | PR-MATCH-4.5 | no page lists saves without a game |

#### TS-MATCH-4.2 By hand

**Objective.** Prove by hand, on a handheld, that: The app looks after the saves of the games that are on the device, and of no others.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-120 | manual | PR-MATCH-4.1 | A save goes with its game: where the game is, its save is |
| TC-MATCH-121 | manual | PR-MATCH-4.2 | The app looks after the saves of the games on the device, and of no others |
| TC-MATCH-122 | manual | PR-MATCH-4.8 | A save with no known game that is still being written belongs to a game the app has not found, and is said to be not synced |

**TC-MATCH-120.** A save goes with its game: where the game is, its save is.

**Precondition.** Two handhelds are set up. A game with a synced save is on handheld A and not on handheld B.

**Steps.**

1. Look for the game and its save in PixelRelay on B.
2. Download the game on B under its emulator's On server tab.
3. Wait for the download to end.
4. Open the game's page on B.

**Expected result.** While the game is not on B, B shows neither the game's save nor anything about it. Once the game is on B its save is there with it, without being asked for.

**TC-MATCH-121.** The app looks after the saves of the games on the device, and of no others.

**Precondition.** PixelRelay is set up. The server holds saves for ten games; three of those games are on the handheld.

**Steps.**

1. Press Sync and wait until it has ended.
2. Count the saves the app shows, on Home and on each emulator's page.
3. Look in each emulator's saves folder.
4. Read Activity.

**Expected result.** The app shows, counts and moves saves for the three games only. The folders hold no save for the other seven, and Activity has no row for them.

**TC-MATCH-122.** A save with no known game that is still being written belongs to a game the app has not found, and is said to be not synced.

**Precondition.** PixelRelay is set up. A game file lies outside the games folders, so the app does not know it. Its emulator opens it from there.

**Steps.**

1. Open that game in the emulator, play, save and leave.
2. Open PixelRelay and look at the emulator's card and page.
3. Play and save again.
4. Look at the saves folder and at the server.
5. Add the game's folder under Settings, Games, Add folder, and wait.

**Expected result.** The app does not treat the new save as left over: it leaves the file alone, shows the emulator as Not synced, and sends the save to no game. Once the game's folder is added the save is tied to that game and synced.

## Syncing saves

### PR-SYNC-1 Saves sync by themselves

#### TS-SYNC-1.1 Automated tests

**Objective.** Prove by automated tests that: From the moment a server is connected, the app keeps every save of every emulator that is on the same on all the user's devices, by itself.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SYNC-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-001 | pc | PR-SYNC-1.1 | progress made on one device arrives on the other without being asked for |
| TC-SYNC-002 | pc | PR-SYNC-1.3 | normal play is not suspicious |
| TC-SYNC-003 | app | PR-SYNC-1 | with the server out of reach a change is recorded, and sent when it is back |
| TC-SYNC-004 | pc | PR-SYNC-1.1 | no screen and no part of the engine keeps one save out of sync |
| TC-SYNC-005 | pc | PR-SYNC-1.3 | a new device with its own different save never overwrites the server or itself |
| TC-SYNC-006 | app | PR-SYNC-1.2 | saves sync from the first look after a server is connected, with no plan |
| TC-SYNC-007 | app | PR-SYNC-1.3 | on a new device, a differing save is a clash, not an upload over the server's |
| TC-SYNC-008 | pc | PR-SYNC-1.1 | a save that could not arrive while the emulator was open arrives on a later pass |
| TC-SYNC-009 | pc | PR-SYNC-1 | devices that start with the same save agree without sending anything |
| TC-SYNC-010 | pc | PR-SYNC-1 | a first save is uploaded and then not uploaded again |
| TC-SYNC-011 | pc | PR-SYNC-1 | a refused upload is stored when the server already holds the same bytes |
| TC-SYNC-012 | pc | PR-SYNC-1.4 | a paused device records changes but sends and fetches nothing |
| TC-SYNC-013 | pc | PR-SYNC-1.1 | a device whose save already matched the server's can still send its next change |
| TC-SYNC-014 | app | PR-SYNC-1.4 | Pause counts in the middle of a look, and Resume goes on |
| TC-SYNC-015 | pc | PR-SYNC-1.4 | Pause in the middle of a look at a memory card stops the rest of it |
| TC-SYNC-016 | pc | PR-SYNC-1.4 | Pause in the middle of a look at save states stops the rest of it |

#### TS-SYNC-1.2 On a handheld

**Objective.** Prove on a real handheld that: From the moment a server is connected, the app keeps every save of every emulator that is on the same on all the user's devices, by itself.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-017 | device | PR-SYNC-1 | s_up |
| TC-SYNC-018 | device | PR-SYNC-1 | s_down |

**TC-SYNC-017.** A save that changes on the handheld reaches the second device.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test save is in sync between the handheld, the server and the stand-in second device.

**Steps.**

1. Change the test save on the handheld: write four new bytes at its end and date the file five minutes ago.
2. Stop the app, start it again, and wait until it finishes a pass.
3. Read the state the app records for the test save.
4. Run one sync pass on the stand-in device.
5. Compare the checksum of the test save on both devices.

**Expected result.** The app records the save as SENT or IN_SYNC. The stand-in device receives exactly one save. Both devices hold the same file.

**TC-SYNC-018.** A save that changes on another device reaches the handheld.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test save is in sync between the handheld, the server and the stand-in second device.

**Steps.**

1. Change the test save on the stand-in device: write four new bytes at its end.
2. Run one sync pass on the stand-in device.
3. Stop the app on the handheld, start it again, and wait until it finishes a pass.
4. Read the state the app records for the test save.
5. Read the last four bytes of the test save on the handheld.
6. Compare the checksum of the test save on both devices.

**Expected result.** The stand-in device sends exactly one save. The app records the save as RECEIVED or IN_SYNC. The save on the handheld ends with the new bytes, and both devices hold the same file.

### PR-SYNC-2 A save follows you in seconds

#### TS-SYNC-2.1 Automated tests

**Objective.** Prove by automated tests that: A save is on the server, and Disko says so, under five seconds after the player leaves a game.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SYNC-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-019 | pc | PR-SYNC-2.5 | a file still being written is left alone |
| TC-SYNC-020 | pc | PR-SYNC-2.5 | a card that is still being written is left alone |
| TC-SYNC-021 | pc | PR-SYNC-2 | after a fetch, a save is only a clash when its emulator ran all the while and the game was not started since |
| TC-SYNC-022 | pc | PR-SYNC-2.6 | a save is not written while its emulator is open, and is written once it closes |
| TC-SYNC-023 | pc | PR-SYNC-2 | a game that saves its old progress over a save fetched under it is a conflict, not progress |
| TC-SYNC-024 | app | PR-SYNC-2.9 | a save sent by another device is noticed without being told |
| TC-SYNC-025 | app | PR-SYNC-2.9 | a memory card save sent by another device is noticed without being told, and Disko does not call the earlier one synced |
| TC-SYNC-026 | app | PR-SYNC-2.1 | a save written as its emulator closes is looked at again in seconds |
| TC-SYNC-027 | app | PR-SYNC-2.3 | a save written while its emulator stays open is looked at in seconds, and one written without end once a minute |
| TC-SYNC-028 | app | PR-SYNC-2.2 | a look asked for one emulator sees to that emulator alone, and asks the server for no games again |
| TC-SYNC-029 | app | PR-SYNC-2 | a save is read a second after its emulator was left, and two seconds after it was written while open |
| TC-SYNC-030 | app | PR-SYNC-2 | a save written while everything is being looked at is seen to before the rest, and the rest still is |
| TC-SYNC-031 | app | PR-SYNC-2.2 | another device is told which emulator's save went, and looks at that one alone |
| TC-SYNC-032 | pc | PR-SYNC-2.1 | an emulator that was left is noticed however late Android says so, and once |
| TC-SYNC-033 | pc | PR-SYNC-2.8 | the first change after a rest is read in seconds, and a save written all the time is not read at every write |
| TC-SYNC-034 | pc | PR-SYNC-2.5 | a file time ahead of the clock is confirmed by a second look, not waited on forever |
| TC-SYNC-035 | pc | PR-SYNC-2.5 | a file time ahead of the clock that keeps changing keeps waiting |
| TC-SYNC-036 | pc | PR-SYNC-2 | the old save being taken away as this app puts the new one in its place is not news of the emulator |
| TC-SYNC-037 | app | PR-SYNC-2.4 | waking the device or its network coming back starts no look unless a save changed |

#### TS-SYNC-2.2 On a handheld

**Objective.** Prove on a real handheld that: A save is on the server, and Disko says so, under five seconds after the player leaves a game.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-038 | device | PR-SYNC-2.6 | s_open_wait |
| TC-SYNC-039 | device | PR-SYNC-2.9 | s_idle |

**TC-SYNC-038.** A newer save that arrives while its emulator is on screen waits, and is put in place by itself once the emulator is left.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The emulator named in the test configuration (the one that uses the test save) is installed. The test save is in sync with the server and the stand-in second device.

**Steps.**

1. Wake the handheld, open the emulator, and wait eight seconds.
2. Read the last four bytes of the test save on the handheld.
3. Change the test save on the stand-in device and run one sync pass there, which sends it.
4. Ask the app for a look, with the message another device sends after it uploads a save.
5. Wait 25 seconds and read the last four bytes of the test save on the handheld again.
6. Press Home to leave the emulator, and note the time.
7. Read the last four bytes of the test save on the handheld every three seconds, for up to 400 seconds, until they are the new bytes.

**Expected result.** While the emulator is on screen the save on the handheld is unchanged. After the emulator is left the save ends with the other device's bytes without anything being pressed, less than 60 seconds after leaving. The report states how many seconds it took.

**TC-SYNC-039.** A newer save from another device reaches an awake, idle handheld by itself within a minute, even when the handheld was not told.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked, with the app running in the background. The test save's emulator is not open. The stand-in second device is signed in to the same server.

**Steps.**

1. Run one sync pass on the stand-in device.
2. Wake the handheld, press Home, and wait five seconds.
3. Change the test save on the stand-in device.
4. Run one sync pass on the stand-in device, which sends the save, and note the time. The stand-in device does not tell the handheld.
5. Read the last four bytes of the test save on the handheld every three seconds, for up to six minutes, until they are the new bytes.

**Expected result.** The save on the handheld ends with the new bytes without anything being opened or pressed. It arrives less than 60 seconds after the other device sent it. The report states how many seconds it took.

#### TS-SYNC-2.3 By hand

**Objective.** Prove by hand, on a handheld, that: A save is on the server, and Disko says so, under five seconds after the player leaves a game.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-040 | manual | PR-SYNC-2.7 | A newer PS2 save from another handheld is put on the memory card only after the PS2 emulator is closed |

**TC-SYNC-040.** A newer PS2 save from another handheld is put on the memory card only after the PS2 emulator is closed.

**Precondition.** Two handhelds, A and B, connected to the same server, both with the same PS2 game and a memory card save for it, both showing the game as synced. Unlock is done on B.

**Steps.**

1. On B, open the PS2 emulator (ARMSX2 or NetherSX2) and start any game, then leave it running.
2. On A, play the PS2 game, save to the memory card and close the emulator.
3. On A, wait until Disko or the game's page shows the save as synced.
4. On B, wait one minute with the emulator still open.
5. On B, pull the memory card file to a PC and note its time, or open the game's page in PixelRelay and read the save's row.
6. On B, close the PS2 emulator.
7. On B, wait ten seconds and open the game's page in PixelRelay.

**Expected result.** While the emulator on B is open, the memory card on B is not changed and the newer save is shown as waiting. After the emulator is closed, the newer save from A is on B's card and the game shows as synced.

### PR-SYNC-3 A save made just before sleep still goes

#### TS-SYNC-3.1 Automated tests

**Objective.** Prove by automated tests that: The app keeps a device that is put to sleep right after a save awake until the save is sent, and no longer than needed.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SYNC-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-041 | app | PR-SYNC-3.1 | a device put to sleep right after a save is kept awake until it is sent, and no longer |
| TC-SYNC-042 | app | PR-SYNC-3 | asleep, a second save soon after another is sent without the long wait |
| TC-SYNC-043 | app | PR-SYNC-3.1 | a save state made just before sleep goes before the device is let go |
| TC-SYNC-044 | app | PR-SYNC-3.1 | the service hears the screen go off, and what is written after it |

#### TS-SYNC-3.2 On a handheld

**Objective.** Prove on a real handheld that: The app keeps a device that is put to sleep right after a save awake until the save is sent, and no longer than needed.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-045 | device | PR-SYNC-3.1 | s_sleep |

**TC-SYNC-045.** A handheld put to sleep right after a save still sends it, and nothing keeps the handheld awake afterward.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The emulator named in the test configuration is installed. The test save is in sync with the server and the stand-in second device. On a cable a handheld may not sleep deeply; unplugged, the case is tried by hand.

**Steps.**

1. Run one sync pass on the stand-in device.
2. Wake the handheld, open the emulator, and wait eight seconds.
3. Change the test save on the handheld.
4. Press the sleep key and note the time.
5. Within five seconds, read whether the app holds the handheld awake for a save.
6. Run sync passes on the stand-in device, one after another for up to 40 seconds, until its test save ends with the new bytes.
7. Wait until the app no longer holds the handheld awake, up to 120 seconds from the moment it was put to sleep.
8. Read whether the handheld is asleep.
9. Wake the handheld and press Home.

**Expected result.** Within five seconds of sleep the app holds the handheld awake to send the save. The stand-in device holds the new save. No later than 120 seconds after the handheld was put to sleep, the app no longer holds it awake. The handheld is asleep or dozing at the end. The report states how many seconds each took.

#### TS-SYNC-3.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app keeps a device that is put to sleep right after a save awake until the save is sent, and no longer than needed.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-046 | manual | PR-SYNC-3.2 | A save made just before sleep with no connection is sent when the handheld wakes |

**TC-SYNC-046.** A save made just before sleep with no connection is sent when the handheld wakes.

**Precondition.** One handheld connected to a server, with a game whose save is synced. A second device or the server's web page is at hand to see the server's saves.

**Steps.**

1. Turn Wi-Fi off on the handheld.
2. Open the emulator, play the game and save in the game.
3. Press the power button at once to put the handheld to sleep.
4. Wait two minutes.
5. Turn the screen on and turn Wi-Fi on.
6. Wait ten seconds without opening PixelRelay.
7. Look at the game's save on the server, and at the game's page in PixelRelay.

**Expected result.** The handheld is not kept awake while there is no connection. After waking with the network back, the save made before sleep is on the server and the game shows as synced, with nothing pressed.

### PR-SYNC-4 Away from the server, nothing is lost and it is said

#### TS-SYNC-4.1 Automated tests

**Objective.** Prove by automated tests that: The app finds out in seconds that the server cannot be reached, says so once, and sends the recorded saves when it is back.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SYNC-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-047 | pc | PR-SYNC-4.1 | a server found away is not tried again for a moment, then is |
| TC-SYNC-048 | pc | PR-SYNC-4.1 | a server that takes the call and says nothing is given up on, not waited for without end |
| TC-SYNC-049 | app | PR-SYNC-4.1 | the server being away is one line in the activity list, however many emulators and looks there are |
| TC-SYNC-050 | app | PR-SYNC-4.1 | save states found the server away before any look did, and say nothing of their own |
| TC-SYNC-051 | app | PR-SYNC-4.1 | a server that goes away in the middle of a look is said the same one way |
| TC-SYNC-052 | app | PR-SYNC-4 | away from the server, the games are its kept list, and no game's files are asked about |
| TC-SYNC-053 | pc | PR-SYNC-4.2 | away from the server a change waits, and while paused nothing moves |
| TC-SYNC-054 | pc | PR-SYNC-4.2 | a save is captured on the device even when the upload cannot reach the server |
| TC-SYNC-055 | pc | PR-SYNC-4.2 | a save made away from the server is recorded and sent later |
| TC-SYNC-056 | pc | PR-SYNC-4.2 | a save changed away from the server and then missing comes back as it was played, not as the server has it |
| TC-SYNC-057 | pc | PR-SYNC-4.3 | an answer that is not a list is trouble, never an empty server |

#### TS-SYNC-4.2 On a handheld

**Objective.** Prove on a real handheld that: The app finds out in seconds that the server cannot be reached, says so once, and sends the recorded saves when it is back.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-058 | device | PR-SYNC-4 | s_offline |

**TC-SYNC-058.** With the server out of reach the app says so within seconds, the save waits without being called synced, and it goes by itself when the server is back.

**Precondition.** A handheld with the debug build is connected by a USB cable (its Wi-Fi is switched off during the test), signed in and unlocked. The test save is in sync with the server and the stand-in second device.

**Steps.**

1. Open the app's home page.
2. Switch the handheld's Wi-Fi off and wait four seconds.
3. Change the test save on the handheld.
4. Stop the app and start it again.
5. Wait up to 20 seconds for the home page to say 'out of reach' or 'Offline', and take a picture.
6. Wait ten seconds and read the state the app records for the test save.
7. Open the test game's page, scroll until it says 'Server cannot be reached', and take a picture.
8. Switch the Wi-Fi on again and press Home.
9. Wait up to 90 seconds for the save's state to change.
10. Run one sync pass on the stand-in device and read the last four bytes of its test save.
11. Stop the app, start it again, and wait until it finishes a pass; then read the Wi-Fi setting and the activity list since that moment.
12. Open the Activity page and count the lines about being offline or the server not being reached.

**Expected result.** The home page says the server is out of reach within 20 seconds. The save is recorded as WAITING_FOR_SERVER, not as synced. The game's page opens and says 'Server cannot be reached'. With Wi-Fi back, the save becomes SENT or IN_SYNC within 90 seconds without anything being pressed, and the stand-in device holds the new save. Afterward Wi-Fi is on and the activity list reports nothing about a folder for the last pass, so the unlock still works. The Activity page shows at most one line about being offline.

### PR-SYNC-5 "Synced" is only said when it is true

#### TS-SYNC-5.1 Automated tests

**Objective.** Prove by automated tests that: The app calls a save synced only when that exact save, for that exact game, is the newest on the server and is the file the emulator uses.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SYNC-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-059 | app | PR-SYNC-5.1 | a folder found alone by looking is trusted at once, and a place pointed at only once a save is seen there |
| TC-SYNC-060 | app | PR-SYNC-5.1 | a version the user decided against sending is not called synced |
| TC-SYNC-061 | app | PR-SYNC-5.1 | Disko says the same of a folder not yet trusted, whether or not the game is known |
| TC-SYNC-062 | app | PR-SYNC-5.1 | a game is called synced only once its emulator's folder is trusted |
| TC-SYNC-063 | app | PR-SYNC-5.1 | an emulator is seen to save by a save that appears or changes after it was first looked at |
| TC-SYNC-064 | app | PR-SYNC-5.1 | a save written behind the unlock is noticed while its emulator is open, and Disko does not call it safe meanwhile |
| TC-SYNC-065 | app | PR-SYNC-5.2 | where an emulator saves is not known yet, Disko says that the server has a save for the game |
| TC-SYNC-066 | pc | PR-SYNC-5 | what a person is shown after each thing they may do to a folder |
| TC-SYNC-067 | pc | PR-SYNC-5 | Ready means it can sync right now |
| TC-SYNC-068 | pc | PR-SYNC-5 | the same game here under two names, and the save of the second is kept and said |
| TC-SYNC-069 | app | PR-SYNC-5.2 | an emulator that lost every save at once gets them back, and one whose look failed is not called synced until a look goes well |
| TC-SYNC-070 | app | PR-SYNC-5.2 | while the server is away or refuses this device nothing is called synced, and its games are still known |

### PR-SYNC-6 The app is light, and the user goes first

#### TS-SYNC-6.1 Automated tests

**Objective.** Prove by automated tests that: A look asks the server for each list once, is over in seconds when there is nothing to do, and never makes the user wait.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SYNC-6 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-071 | app | PR-SYNC-6.1 | one look asks the server for each list once, however many emulators there are |
| TC-SYNC-072 | pc | PR-SYNC-6.1 | a list is asked for again once something was sent |
| TC-SYNC-073 | pc | PR-SYNC-6.1 | memory card saves of many games are asked for in one question, and a game that is gone takes none with it |
| TC-SYNC-074 | app | PR-SYNC-6 | a device does not answer its own message that something changed |
| TC-SYNC-075 | app | PR-SYNC-6.3 | what a person presses is done before a look that is under way goes on, and the look is then finished |
| TC-SYNC-076 | app | PR-SYNC-6.3 | a press does not wait for the search of the whole device |
| TC-SYNC-077 | app | PR-SYNC-6 | only where an emulator can write is searched, not what other apps keep |
| TC-SYNC-078 | app | PR-SYNC-6.2 | a look that moves nothing never says syncing, one that moves a save does, and so does one that was asked for |
| TC-SYNC-079 | pc | PR-SYNC-6 | the copy holds the folder's saves, with their own times, and nothing else |
| TC-SYNC-080 | pc | PR-SYNC-6 | a file that has not changed is not read again, and one that has is |
| TC-SYNC-081 | pc | PR-SYNC-6 | only what changed in the copy is put back, and a look that changed nothing writes nothing |
| TC-SYNC-082 | pc | PR-SYNC-6 | a save gone from the folder is gone from the copy, and one removed from the copy is removed there |
| TC-SYNC-083 | pc | PR-SYNC-6 | and not over a save the emulator has written since that pass |

### PR-SYNC-7 It keeps running

#### TS-SYNC-7.1 Automated tests

**Objective.** Prove by automated tests that: Syncing goes on when the app is closed or has not been opened for weeks.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SYNC-7 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-084 | app | PR-SYNC-7 | saves sync from the first look after a server is connected, with no plan |
| TC-SYNC-085 | app | PR-SYNC-7.2 | put on the launcher's list, everything already on it stays, and it is put there once |
| TC-SYNC-086 | app | PR-SYNC-7.2 | only a launcher that can force-stop an app is dealt with |
| TC-SYNC-087 | pc | PR-SYNC-7 | a damaged record is set aside and the app starts again instead of failing for good |
| TC-SYNC-088 | pc | PR-SYNC-7 | the record survives a restart of the app |

#### TS-SYNC-7.2 On a handheld

**Objective.** Prove on a real handheld that: Syncing goes on when the app is closed or has not been opened for weeks.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-089 | device | PR-SYNC-7.1 | s_closed |

**TC-SYNC-089.** Swiped away from the recent apps screen, the app keeps running and keeps looking after saves.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The app is running.

**Steps.**

1. Bring the app to the front without restarting it.
2. Note the number of the app's process.
3. Read the screen's size.
4. Open the recent apps screen and take a picture of it.
5. Swipe the card in the middle of the screen upward, as a person does; repeat up to three times while the app's card is still the first one.
6. Read the list of recent apps.
7. Read the number of the app's process again.
8. Read the state of the app's service.
9. Press Home and let the handheld's screen switch off by itself again.

**Expected result.** The app's card is gone from the recent apps. The app was running before the swipe, and the same process is still running after it. The app's service still runs in the foreground.

#### TS-SYNC-7.3 By hand

**Objective.** Prove by hand, on a handheld, that: Syncing goes on when the app is closed or has not been opened for weeks.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-090 | person | PR-SYNC-7 | walk |
| TC-SYNC-091 | manual | PR-SYNC-7.3 | After "Force stop" in Android's settings the app stays stopped until the user opens it |

**TC-SYNC-090.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SYNC-091.** After "Force stop" in Android's settings the app stays stopped until the user opens it.

**Precondition.** One handheld connected to a server, Unlock done, with a game whose save is synced.

**Steps.**

1. Open Android's settings, then Apps, then PixelRelay.
2. Press "Force stop" and confirm.
3. Check that PixelRelay's notification is gone.
4. Open the emulator, play the game, save and leave the emulator.
5. Wait one minute and look at the game's save on the server.
6. Open PixelRelay.
7. Wait ten seconds and look at the game's page and at the save on the server.

**Expected result.** After "Force stop" the app does not start again by itself: no notification, no Disko over the emulator, and the new save is not on the server. When the user opens PixelRelay, the save is sent and the game shows as synced.

## Keeping saves safe

### PR-SAFE-1 No save is overwritten without a copy

#### TS-SAFE-1.1 Automated tests

**Objective.** Prove by automated tests that: The app keeps a copy of a save before it replaces it, on the device or on the server.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SAFE-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-001 | pc | PR-SAFE-1 | of two saves the server took in the same second the later one is current, in whatever order it lists them |
| TC-SAFE-002 | pc | PR-SAFE-1 | two or three devices through random plays and syncs never lose a save |
| TC-SAFE-003 | pc | PR-SAFE-1 | both devices changed one game, and neither is lost |
| TC-SAFE-004 | pc | PR-SAFE-1.1 | the version replaced by a fetch is kept on the device |
| TC-SAFE-005 | pc | PR-SAFE-1 | a new device with its own different save never overwrites the server or itself |
| TC-SAFE-006 | pc | PR-SAFE-1.2 | as many versions of a save are kept as the user chose, and never fewer than five |
| TC-SAFE-007 | pc | PR-SAFE-1.3 | whatever is done to the folders, a sync never destroys a save, mixes two games or stops working |
| TC-SAFE-008 | pc | PR-SAFE-1.4 | a save of several files stopped halfway is finished before the folder is read again |
| TC-SAFE-009 | pc | PR-SAFE-1.3 | a save arriving for a game whose name two games share is never written over a file here |
| TC-SAFE-010 | pc | PR-SAFE-1.1 | the version a fetch replaced is still there after many more versions |
| TC-SAFE-011 | pc | PR-SAFE-1 | an upload goes to the autosave slot with its hash and never asks to overwrite |
| TC-SAFE-012 | pc | PR-SAFE-1 | a damaged download changes nothing |
| TC-SAFE-013 | pc | PR-SAFE-1 | one run can be replayed by its seed |
| TC-SAFE-014 | pc | PR-SAFE-1.3 | progress nobody looked at before the game was replaced goes to neither game |
| TC-SAFE-015 | pc | PR-SAFE-1 | a clock that was wrong twice does not stop a save |
| TC-SAFE-016 | pc | PR-SAFE-1.3 | a save left behind by a renamed game makes way for the one of the game that has its name |
| TC-SAFE-017 | pc | PR-SAFE-1.3 | a save the server does not have as it is does not make way for another game's |
| TC-SAFE-018 | pc | PR-SAFE-1.3 | on a memory card, a save makes way only when the server has it, and is kept as its own game's |
| TC-SAFE-019 | app | PR-SAFE-1 | a save the emulator makes while a newer one arrives is left as it is, and the user chooses |
| TC-SAFE-020 | app | PR-SAFE-1 | the same in RetroArch, where its saves are reached through a copy of their folder |
| TC-SAFE-021 | pc | PR-SAFE-1 | what the emulator wrote since the copy was made is not written over, and is read at the next look |
| TC-SAFE-022 | pc | PR-SAFE-1 | a look cut short leaves what was played after it, and says which |
| TC-SAFE-023 | pc | PR-SAFE-1 | a bundled save played while a newer one was fetched stays as it was played |
| TC-SAFE-024 | pc | PR-SAFE-1 | a first save made while the server's was fetched stays, and a file that holds nothing makes way |
| TC-SAFE-025 | pc | PR-SAFE-1 | a save still owed to the folder is not put over what was played since |
| TC-SAFE-026 | pc | PR-SAFE-1 | a save that is put back never goes over a file that was not seen before |
| TC-SAFE-027 | pc | PR-SAFE-1.3 | an older save found where the emulator went back to never goes over the newer one |
| TC-SAFE-028 | pc | PR-SAFE-1.3 | whichever folders an emulator is moved between, with older saves lying in them, the server never goes back unasked |

#### TS-SAFE-1.2 On a handheld

**Objective.** Prove on a real handheld that: The app keeps a copy of a save before it replaces it, on the device or on the server.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-029 | device | PR-SAFE-1 | s_clash |

**TC-SAFE-029.** When both devices change the same save, the app asks and overwrites neither.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test save is in sync between the handheld, the server and the stand-in second device.

**Steps.**

1. Stop the app on the handheld so that it cannot fetch anything, and confirm that it is off.
2. Change the test save on the stand-in device with one mark.
3. Run one sync pass on the stand-in device, which sends that save.
4. Change the test save on the handheld with a different mark.
5. Start the app on the handheld and wait until it finishes a pass.
6. Read the state the app records for the test save.
7. Read the last four bytes of the test save on the handheld.
8. Open the app's home page and take a picture of it.

**Expected result.** The app is off before the other device sends. After the pass the app records the save as CONFLICT. The save on the handheld still ends with the handheld's own mark. A picture of the home page is kept for a person to look at.

### PR-SAFE-2 In a conflict the user chooses

#### TS-SAFE-2.1 Automated tests

**Objective.** Prove by automated tests that: When two saves of one game both changed, or have nothing in common, the app overwrites nothing and the user chooses which to continue with.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SAFE-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-030 | pc | PR-SAFE-2.3 | a saves folder gone back to brings its old saves up to date, and only one never sent is asked about |
| TC-SAFE-031 | pc | PR-SAFE-2.1 | devices that start with different saves get a conflict, not an overwrite |
| TC-SAFE-032 | pc | PR-SAFE-2 | a card that already holds the server's newer save is in step, not a clash |
| TC-SAFE-033 | pc | PR-SAFE-2.2 | in a conflict the server's save can be taken, and this device's is kept in history |
| TC-SAFE-034 | pc | PR-SAFE-2 | a version set aside does not hide a newer save from another device |
| TC-SAFE-035 | pc | PR-SAFE-2.1 | both devices played offline, and neither save is lost |
| TC-SAFE-036 | pc | PR-SAFE-2.1 | a held save is a conflict once another device has saved, and an approval does not go over what was never shown |
| TC-SAFE-037 | pc | PR-SAFE-2.3 | an old card taken up again gets the later save, and is not asked about |
| TC-SAFE-038 | pc | PR-SAFE-2.1 | a first save is not sent beside one another device sent since the look began, whatever folder that came from |
| TC-SAFE-039 | pc | PR-SAFE-2.1 | a save made while the server's is being fetched is asked about, whether it is the first here or not |
| TC-SAFE-040 | pc | PR-SAFE-2.1 | this device's save does not go over one that was sent after the user was asked |
| TC-SAFE-041 | pc | PR-SAFE-2.1 | a version kept only here is not restored over a save another device has sent since |

#### TS-SAFE-2.2 On a handheld

**Objective.** Prove on a real handheld that: When two saves of one game both changed, or have nothing in common, the app overwrites nothing and the user chooses which to continue with.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-042 | device | PR-SAFE-2 | s_clash |
| TC-SAFE-043 | device | PR-SAFE-2.2 | s_clash_keep |

**TC-SAFE-042.** When both devices change the same save, the app asks and overwrites neither.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test save is in sync between the handheld, the server and the stand-in second device.

**Steps.**

1. Stop the app on the handheld so that it cannot fetch anything, and confirm that it is off.
2. Change the test save on the stand-in device with one mark.
3. Run one sync pass on the stand-in device, which sends that save.
4. Change the test save on the handheld with a different mark.
5. Start the app on the handheld and wait until it finishes a pass.
6. Read the state the app records for the test save.
7. Read the last four bytes of the test save on the handheld.
8. Open the app's home page and take a picture of it.

**Expected result.** The app is off before the other device sends. After the pass the app records the save as CONFLICT. The save on the handheld still ends with the handheld's own mark. A picture of the home page is kept for a person to look at.

**TC-SAFE-043.** Keeping this device's save in a clash sends it, and the other device takes it.

**Precondition.** s_clash has just run on the same handheld: the test save stands as a conflict, and the handheld holds its own version of it.

**Steps.**

1. Read the last four bytes of the test save on the handheld.
2. Open the test game's page in the app.
3. Take a picture of the page.
4. Without scrolling, press Continue in the row headed 'This device' (or Keep in the column headed so).
5. Read the state the app records for the test save.
6. Run one sync pass on the stand-in device.
7. Read the last four bytes of the test save on the stand-in device.

**Expected result.** The app records the save as SENT or IN_SYNC. The stand-in device receives exactly one save. The save on the stand-in device ends with the bytes of the save that was kept.

### PR-SAFE-3 A save that looks wrong is held

#### TS-SAFE-3.1 Automated tests

**Objective.** Prove by automated tests that: The app does not send a save that went back, was wiped, lost files or was replaced by a new game until the user has decided.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SAFE-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-044 | pc | PR-SAFE-3.1 | a save that goes back to an earlier backed-up version is held |
| TC-SAFE-045 | pc | PR-SAFE-3.1 | a new game started over a save is held and never reaches the other device |
| TC-SAFE-046 | pc | PR-SAFE-3.2 | normal progress is uploaded and every version is kept |
| TC-SAFE-047 | pc | PR-SAFE-3.2 | playing on after a fetch is still plain progress |
| TC-SAFE-048 | pc | PR-SAFE-3.2 | a save of several files where one file grew a little is plain progress |
| TC-SAFE-049 | pc | PR-SAFE-3.1 | a save of several files replaced by another game's is still held |
| TC-SAFE-050 | pc | PR-SAFE-3.1 | a save of several files that only lost some of them is held, and one a game wrote with fewer files is not |
| TC-SAFE-051 | pc | PR-SAFE-3.2 | the same save with or without empty space at its end is no change at all |
| TC-SAFE-052 | pc | PR-SAFE-3.2 | a save written without the empty space it had before is ordinary progress |
| TC-SAFE-053 | pc | PR-SAFE-3.2 | a save written with empty space it did not have before is not a wiped one |
| TC-SAFE-054 | pc | PR-SAFE-3 | two devices whose saves differ only by empty space do not clash |
| TC-SAFE-055 | pc | PR-SAFE-3.1 | an old save written back without its empty space is still caught |
| TC-SAFE-056 | pc | PR-SAFE-3.1 | an old save is caught without its empty space however long ago it was |
| TC-SAFE-057 | pc | PR-SAFE-3.1 | a save another core could not read, and wrote its own behind, is held |
| TC-SAFE-058 | pc | PR-SAFE-3.2 | a save written as text is plain progress when its values get longer |
| TC-SAFE-059 | pc | PR-SAFE-3.2 | an encrypted save that changes throughout is plain progress |
| TC-SAFE-060 | pc | PR-SAFE-3.1 | a readable save that turns into noise is still held |
| TC-SAFE-061 | pc | PR-SAFE-3 | which of two text saves another came from can be told |
| TC-SAFE-062 | pc | PR-SAFE-3.1 | a fresh game of the same size is flagged as rewritten |
| TC-SAFE-063 | pc | PR-SAFE-3.1 | a blanked save is flagged |
| TC-SAFE-064 | pc | PR-SAFE-3.1 | a sharply smaller save is flagged |
| TC-SAFE-065 | pc | PR-SAFE-3.2 | tiny saves are not checked for rewriting |
| TC-SAFE-066 | pc | PR-SAFE-3 | a first file with no data is ignored and not recorded |
| TC-SAFE-067 | pc | PR-SAFE-3.2 | a first save that is mostly filler is still uploaded |
| TC-SAFE-068 | pc | PR-SAFE-3.1 | a sparse save that is wiped is held |
| TC-SAFE-069 | pc | PR-SAFE-3.1 | an accidental new game is held even though it is the newest file |
| TC-SAFE-070 | pc | PR-SAFE-3.1 | approving a held change uploads it and keeps the old version |
| TC-SAFE-071 | pc | PR-SAFE-3.1 | declining a held change keeps the previous backup and is not asked again |
| TC-SAFE-072 | pc | PR-SAFE-3.1 | a decision about a save that has since changed is not applied |
| TC-SAFE-073 | pc | PR-SAFE-3.1 | a new game over a small save in a large file is held |
| TC-SAFE-074 | pc | PR-SAFE-3.2 | normal play on a small save in a large file is not held |
| TC-SAFE-075 | pc | PR-SAFE-3.2 | a save with very little data is not judged as rewritten |
| TC-SAFE-076 | pc | PR-SAFE-3.1 | an emulator that writes its old save over a fetched one is held, not sent back as progress |
| TC-SAFE-077 | pc | PR-SAFE-3 | a new device whose emulator made an empty save receives the real one |
| TC-SAFE-078 | pc | PR-SAFE-3.1 | a held new game can be sent on purpose, and then syncs like any other save |
| TC-SAFE-079 | pc | PR-SAFE-3 | an empty save on the server is never put over a real one |
| TC-SAFE-080 | pc | PR-SAFE-3.1 | a held save approved with the server away goes when it is back, and is not asked about again |
| TC-SAFE-081 | pc | PR-SAFE-3.1 | a save on a card that went back to an earlier one is held |
| TC-SAFE-082 | pc | PR-SAFE-3.1 | a save that goes back to one never sent is held as one that was sent is |
| TC-SAFE-083 | pc | PR-SAFE-3 | a held save the user declined does not come back when the file goes missing |
| TC-SAFE-084 | pc | PR-SAFE-3 | a save that is held does not come back when the file goes missing |

### PR-SAFE-4 PixelRelay never deletes a save

#### TS-SAFE-4.1 Automated tests

**Objective.** Prove by automated tests that: The app has no option to delete a save, on a device or on the server, and brings a missing save back without a question.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SAFE-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-085 | pc | PR-SAFE-4.2 | a save that is missing is put back as the server has it, and nothing is asked or deleted |
| TC-SAFE-086 | pc | PR-SAFE-4.2 | a missing save the server has lost too is put back from the versions kept here, and sent again |
| TC-SAFE-087 | pc | PR-SAFE-4 | a missing save is not put back while its emulator is open or the server is away |
| TC-SAFE-088 | pc | PR-SAFE-4.2 | a save missing where it is played is put back there, whatever old copies other cores' folders still have |
| TC-SAFE-089 | pc | PR-SAFE-4.2 | a save missing from the card is put back, and nothing is asked or deleted |
| TC-SAFE-090 | pc | PR-SAFE-4.3 | a missing saves folder is an error and marks nothing as deleted |
| TC-SAFE-091 | pc | PR-SAFE-4.2 | a saves folder that lost every save gets them all back |
| TC-SAFE-092 | app | PR-SAFE-4.3 | a saves folder that has gone is said, loses nothing, and a pass still finishes |
| TC-SAFE-093 | pc | PR-SAFE-4 | scanning changes nothing |
| TC-SAFE-094 | pc | PR-SAFE-4 | the save file on the device is never changed |
| TC-SAFE-095 | pc | PR-SAFE-4 | removing a game does not make its save look deleted |
| TC-SAFE-096 | pc | PR-SAFE-4.3 | a missing saves folder is an error, not an empty result |
| TC-SAFE-097 | pc | PR-SAFE-4.1 | no screen offers to delete a save |
| TC-SAFE-098 | app | PR-SAFE-4.5 | fewer earlier saves are taken one step at a time |
| TC-SAFE-099 | pc | PR-SAFE-4.4 | only a handful of versions of a save are kept on the device |

### PR-SAFE-5 An earlier save can be put back

#### TS-SAFE-5.1 Automated tests

**Objective.** Prove by automated tests that: Any version of a save that is kept can be restored, and the save it replaces is kept first.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SAFE-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-100 | pc | PR-SAFE-5.2 | restoring and then restoring back gives the original bytes and sync leaves them alone |
| TC-SAFE-101 | pc | PR-SAFE-5.1 | a restored version survives an ordinary sync pass |
| TC-SAFE-102 | app | PR-SAFE-5 | an earlier save kept here is put back, reaches the server, and the one it replaces can be put back too |
| TC-SAFE-103 | app | PR-SAFE-5.3 | an earlier save that could not be put back says why, and is never called restored |
| TC-SAFE-104 | pc | PR-SAFE-5.2 | 2 the save that was current before a restore is still in history |
| TC-SAFE-105 | pc | PR-SAFE-5.2 | 2b a current save the app had not yet looked at is kept in history by a restore |
| TC-SAFE-106 | pc | PR-SAFE-5.2 | 3b a round trip with a pass in between gives the original bytes |
| TC-SAFE-107 | pc | PR-SAFE-5.2 | 4 with five versions in history restoring the oldest keeps both it and the one replaced |
| TC-SAFE-108 | pc | PR-SAFE-5.2 | 4b with five versions in history and a current save not yet looked at restoring the oldest keeps both |
| TC-SAFE-109 | pc | PR-SAFE-5 | 4d the restore in 4b reports truthfully that the server has the restored save |
| TC-SAFE-110 | pc | PR-SAFE-5.2 | 4c after the restore in 4b a pass settles and the replaced save is still there |
| TC-SAFE-111 | pc | PR-SAFE-5 | a restore pins the copy it sends so it takes no place in the server's history |
| TC-SAFE-112 | pc | PR-SAFE-5 | ordinary progress is never pinned |
| TC-SAFE-113 | pc | PR-SAFE-5 | a restore made offline is pinned once it is finally sent |
| TC-SAFE-114 | pc | PR-SAFE-5 | a server-only version put back is not pinned because this device never sent it before |
| TC-SAFE-115 | pc | PR-SAFE-5 | 5 a server-only version put back survives a pass and the replaced save stays in history |
| TC-SAFE-116 | pc | PR-SAFE-5.2 | 5b a server-only version put back over a full history and an unseen current save loses neither |
| TC-SAFE-117 | pc | PR-SAFE-5.1 | 5c a very different server-only version put back is not held |
| TC-SAFE-118 | pc | PR-SAFE-5 | 6 a restore while uploads fail is sent on a later pass and not pulled back |
| TC-SAFE-119 | pc | PR-SAFE-5 | 6b a restore while the server is wholly unreachable is sent once it is back |
| TC-SAFE-120 | pc | PR-SAFE-5 | 6c a server-only version restored while uploads fail is sent on a later pass |
| TC-SAFE-121 | pc | PR-SAFE-5.3 | 7 a restore while the emulator is open changes nothing and says so |
| TC-SAFE-122 | pc | PR-SAFE-5.3 | 7b a server-only restore while the emulator is open changes nothing and says so |
| TC-SAFE-123 | pc | PR-SAFE-5 | 8 a newer save from another device after a restore is fetched and nothing is lost |
| TC-SAFE-124 | pc | PR-SAFE-5 | 8b a newer save from another device after an unsent restore is not silently lost |
| TC-SAFE-125 | pc | PR-SAFE-5.2 | 8c a restore made after another device uploaded a save this device never saw keeps that save first |
| TC-SAFE-126 | pc | PR-SAFE-5 | 8d in the case of 8c the other device's save is at least still in the server's history |
| TC-SAFE-127 | pc | PR-SAFE-5.1 | 9 restoring a version the server confirmed before is not held as going backwards |
| TC-SAFE-128 | pc | PR-SAFE-5 | 9b playing on from a restored version is sent as plain progress |
| TC-SAFE-129 | pc | PR-SAFE-5.1 | 9c restoring a version that was held and set aside sends it and stops holding it |
| TC-SAFE-130 | pc | PR-SAFE-5 | pinning a save pins the version that holds it and nothing else |
| TC-SAFE-131 | pc | PR-SAFE-5 | a save the server does not list is not pinned |
| TC-SAFE-132 | pc | PR-SAFE-5 | a pin is kept while its version is current |
| TC-SAFE-133 | pc | PR-SAFE-5 | a pin is kept while a counted copy of the same content is still there |
| TC-SAFE-134 | pc | PR-SAFE-5 | a pin is let go once its version is the only copy and no longer current |
| TC-SAFE-135 | pc | PR-SAFE-5 | a pin this app did not make is never touched |
| TC-SAFE-136 | pc | PR-SAFE-5 | clearing old versions never takes one that waits for a decision or was replaced under an open emulator |
| TC-SAFE-137 | pc | PR-SAFE-5 | a version of a card's save that only this device has can be restored, and the restore undone |
| TC-SAFE-138 | pc | PR-SAFE-5 | a version kept only here is not restored over a save on the card that was never sent |

#### TS-SAFE-5.2 On a handheld

**Objective.** Prove on a real handheld that: Any version of a save that is kept can be restored, and the save it replaces is kept first.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-139 | device | PR-SAFE-5 | s_restore |

**TC-SAFE-139.** An earlier save is put back with the Restore button, reaches the other device, and the save it replaced can be put back again.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test save is in sync with the server and the stand-in second device.

**Steps.**

1. Change the test save on the handheld, restart the app, wait for a pass, and note the save's checksum (version one).
2. Change the test save again, restart the app, wait for a pass, and note the save's checksum (version two).
3. Open the test game's page and scroll until a Restore button is on screen.
4. Press the first Restore button.
5. Wait up to 15 seconds for the page to say 'Restored', and take a picture.
6. Wait up to 20 seconds for the save on the handheld to have the checksum of version one.
7. Run one sync pass on the stand-in device and read its save's checksum.
8. Restart the app, wait for a pass, and read the save's checksum and state on the handheld.
9. Open the test game's page again, scroll to Restore, and press the first Restore button.
10. Wait up to 20 seconds for the save on the handheld to have the checksum of version two.
11. Run one sync pass on the stand-in device and read its save's checksum.

**Expected result.** The game's page offers Restore. After the first Restore the handheld holds version one within 20 seconds, and the stand-in device gets version one. An ordinary pass leaves version one in place with the state SENT or IN_SYNC. After the second Restore the handheld holds version two within 20 seconds, and the stand-in device follows with version two.

### PR-SAFE-6 One emulator's trouble stops no other

#### TS-SAFE-6.1 Automated tests

**Objective.** Prove by automated tests that: A fault in one emulator or in one save leaves every other emulator and every other save syncing.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SAFE-6 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SAFE-140 | pc | PR-SAFE-6.1 | one save that cannot be packed does not stop the emulator's other saves |
| TC-SAFE-141 | app | PR-SAFE-6.1 | an emulator whose folder is gone stops no other, whichever it is |
| TC-SAFE-142 | app | PR-SAFE-6.1 | an emulator whose look goes wrong in any way stops no other, and the server is not called away |
| TC-SAFE-143 | app | PR-SAFE-6.1 | an error on this device in RetroArch's part of a look stops no other emulator |

## PS2 memory cards

### PR-CARD-1 One game moves, the rest of the card is untouched

#### TS-CARD-1.1 Automated tests

**Objective.** Prove by automated tests that: On a memory card file, the app replaces only the save of the game that changed and leaves the other games on it as they are.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-CARD-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-CARD-001 | pc | PR-CARD-1 | a game on the second card is synced from the second card |
| TC-CARD-002 | pc | PR-CARD-1 | a second card that is not there does not stop the first |
| TC-CARD-003 | pc | PR-CARD-1.2 | a game saved on one device arrives on the other's card, and its other games are untouched |
| TC-CARD-004 | pc | PR-CARD-1.3 | a card the server returns with another game damaged is refused |
| TC-CARD-005 | pc | PR-CARD-1.5 | a card nothing has used yet becomes the server's card, and further games are joined onto it |
| TC-CARD-006 | pc | PR-CARD-1 | a card that is neither formatted nor blank is left exactly as it is |
| TC-CARD-007 | pc | PR-CARD-1 | memory card games are left alone by the file sync |
| TC-CARD-008 | pc | PR-CARD-1.1 | progress goes back and forth, one game at a time |
| TC-CARD-009 | pc | PR-CARD-1 | every game's saves are found, with their files |
| TC-CARD-010 | pc | PR-CARD-1 | card files with spare bytes after each page read the same |
| TC-CARD-011 | pc | PR-CARD-1 | a game's fingerprint changes only when that game's saves do |
| TC-CARD-012 | pc | PR-CARD-1 | a game with no save on the card has no fingerprint, and a blank card has no games |
| TC-CARD-013 | pc | PR-CARD-1 | a real card, when one is available on this machine, lists its games |
| TC-CARD-014 | pc | PR-CARD-1 | a newer save arrives on the card its game is on, and the other card is not written |
| TC-CARD-015 | pc | PR-CARD-1 | a save for a game on neither card goes to the first card |
| TC-CARD-016 | pc | PR-CARD-1 | a game moved to the other card is not reported gone |
| TC-CARD-017 | pc | PR-CARD-1 | a game on both cards is followed where it was before, and the other copy is mentioned |
| TC-CARD-018 | pc | PR-CARD-1 | a card that cannot be read is not replaced, whoever asks for it |
| TC-CARD-019 | pc | PR-CARD-1.4 | one damaged save on a card leaves the others syncing, and is itself neither sent nor replaced |
| TC-CARD-020 | pc | PR-CARD-1 | a server's card of another size is not put in place of a new card |
| TC-CARD-021 | pc | PR-CARD-1.3 | a card the server returns in another size is refused |
| TC-CARD-022 | pc | PR-CARD-1 | every PS2 game is read, however many the server has |
| TC-CARD-023 | pc | PR-CARD-1 | a file on a card that holds nothing is no save, for a game the server lacks |
| TC-CARD-024 | pc | PR-CARD-1 | a good card of another size from the server is not put in place of the card here |

#### TS-CARD-1.2 On a handheld

**Objective.** Prove on a real handheld that: On a memory card file, the app replaces only the save of the game that changed and leaves the other games on it as they are.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-CARD-025 | device | PR-CARD-1 | s_card_join |

**TC-CARD-025.** A second device with empty PS2 memory cards receives one emulator's saves on that emulator's card, and none of them on another emulator's card.

**Precondition.** The server holds PS2 saves of the first emulator (ARMSX2 unless two others are named). The stand-in second device is signed in to the same server. The handheld is not changed by this test.

**Steps.**

1. On the stand-in device, make a blank memory card of full size for the first emulator and remove its record of saves.
2. Do the same for the second emulator (NetherSX2 unless named).
3. Run one pass over the first emulator's card on the stand-in device.
4. Run a second pass over the first emulator's card.
5. Run one pass over the second emulator's card.

**Expected result.** The first pass receives the first emulator's saves on its empty card. The second pass receives nothing, sends nothing, and reports no conflict or failure. The pass over the second emulator's card names no save of the first emulator.

### PR-CARD-2 Saves on a card are as safe as any other

#### TS-CARD-2.1 Automated tests

**Objective.** Prove by automated tests that: Everything under "Keeping saves safe" holds for a save on a memory card, one game at a time.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-CARD-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-CARD-026 | pc | PR-CARD-2.1 | a card that lost every save at once gets them all back |
| TC-CARD-027 | pc | PR-CARD-2.1 | the save a newer one replaces on the card is kept here first |
| TC-CARD-028 | pc | PR-CARD-2.1 | a save missing from the card waits for the server and for the emulator to be closed |
| TC-CARD-029 | pc | PR-CARD-2.1 | a save on a card that lost a part of itself is held |
| TC-CARD-030 | pc | PR-CARD-2.1 | a new game started over a save is held, and the server's save can be put back |
| TC-CARD-031 | pc | PR-CARD-2.1 | a save on a card whose game the server lacks is kept with its versions, and nothing is sent |
| TC-CARD-032 | pc | PR-CARD-2.1 | two kinds of file of one disc are two games, and their saves on two devices never meet |
| TC-CARD-033 | pc | PR-CARD-2.1 | a save on a card is kept here at once, also with the server away and while paused |
| TC-CARD-034 | pc | PR-CARD-2.1 | a server save with nothing in it does not replace a real one, and a real one replaces it |
| TC-CARD-035 | pc | PR-CARD-2.1 | of two cards the one that lost every save gets them back, and the other goes on |
| TC-CARD-036 | pc | PR-CARD-2.1 | an earlier save is not restored over one that was never sent, and a restore that cannot be sent is undone |
| TC-CARD-037 | pc | PR-CARD-2.1 | a save on a card that was never sent and goes missing comes back as it was played |
| TC-CARD-038 | pc | PR-CARD-2.1 | a save gone from the card and from the server is put back from the copy kept here |
| TC-CARD-039 | pc | PR-CARD-2.1 | the copy kept of one game's save holds that save whole and nothing of the others |
| TC-CARD-040 | pc | PR-CARD-2.1 | a save on a card that lost a part of itself is held, and that a part is gone is said |
| TC-CARD-041 | pc | PR-CARD-2.1 | what was played on a card after a conflict was shown is kept when the server's save is taken |

### PR-CARD-3 A card is replaced only while its emulator is closed

#### TS-CARD-3.1 Automated tests

**Objective.** Prove by automated tests that: The app puts a newer save on a memory card only once its emulator has been closed.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-CARD-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-CARD-042 | pc | PR-CARD-3.1 | the card is never replaced while the emulator is running |
| TC-CARD-043 | app | PR-CARD-3.2 | a memory card is left alone where nothing tells whether its emulator is running, and the user is told what is missing |
| TC-CARD-044 | pc | PR-CARD-3 | a card changed or opened while the server joins a save to it is not written over |
| TC-CARD-045 | pc | PR-CARD-3 | a save that vanished from the card a moment ago is not put back while the card may still be in use |

#### TS-CARD-3.2 On a handheld

**Objective.** Prove on a real handheld that: The app puts a newer save on a memory card only once its emulator has been closed.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-CARD-046 | device | PR-CARD-3.1 | s_card_wait (armsx2) |
| TC-CARD-047 | device | PR-CARD-3.1 | s_card_wait (nethersx2) |

**TC-CARD-046.** ARMSX2: a newer save for a game on a memory card waits while the emulator runs, on screen or behind the home screen, and is put on the card once it is closed.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. ARMSX2 is installed with a memory card that holds a real save of the test game, and that save is on the server. The test configuration has a line for ARMSX2: its id, its app, the card's path on the handheld, and the game's key. The stand-in second device is signed in to the same server.

**Steps.**

1. Copy the memory card from the handheld to the computer and compare the copy's checksum with the card's. If they differ, stop.
2. If the stand-in device has no card for ARMSX2, make a blank one; then run one pass over its card.
3. Close ARMSX2 on the handheld, restart the app, and wait until it finishes a pass.
4. Note the saves on the handheld's card, each with its sum, and the card's checksum.
5. Open ARMSX2 and wait eight seconds.
6. On the stand-in device, swap the test game's save on its card and send it.
7. Ask the app for a look, with the message another device sends after it uploads a save.
8. Wait up to 60 seconds for the app to record the game's save as waiting for the emulator.
9. Read the card's checksum.
10. Press Home, wait five seconds, ask the app for a look again, and wait 25 seconds.
11. Check that ARMSX2 is still running, and read the card's checksum.
12. Close ARMSX2.
13. Wait up to 60 seconds for the save's state to change, then note the saves on the card again.
14. On the stand-in device, swap the game's save back and send it; ask the app for a look.
15. Wait up to 180 seconds for the saves on the handheld's card to be as noted in step 4.

**Expected result.** A copy of the card is kept before anything is changed, identical to the card. The stand-in device's changed save is sent. The app records the save as WAITING_FOR_EMULATOR within 60 seconds. The card is unchanged while ARMSX2 is on screen, and still unchanged while it runs behind the home screen. Within 60 seconds of ARMSX2 being closed the save is RECEIVED or IN_SYNC. Exactly one save on the card changed, and it is the other device's save. After the save is changed back on the other device, the saves on the card are as they were at the start.

**TC-CARD-047.** NetherSX2: a newer save for a game on a memory card waits while the emulator runs, on screen or behind the home screen, and is put on the card once it is closed.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. NetherSX2 is installed with a memory card that holds a real save of the test game, and that save is on the server. The test configuration has a line for NetherSX2: its id, its app, the card's path on the handheld, and the game's key. The stand-in second device is signed in to the same server.

**Steps.**

1. Copy the memory card from the handheld to the computer and compare the copy's checksum with the card's. If they differ, stop.
2. If the stand-in device has no card for NetherSX2, make a blank one; then run one pass over its card.
3. Close NetherSX2 on the handheld, restart the app, and wait until it finishes a pass.
4. Note the saves on the handheld's card, each with its sum, and the card's checksum.
5. Open NetherSX2 and wait eight seconds.
6. On the stand-in device, swap the test game's save on its card and send it.
7. Ask the app for a look, with the message another device sends after it uploads a save.
8. Wait up to 60 seconds for the app to record the game's save as waiting for the emulator.
9. Read the card's checksum.
10. Press Home, wait five seconds, ask the app for a look again, and wait 25 seconds.
11. Check that NetherSX2 is still running, and read the card's checksum.
12. Close NetherSX2.
13. Wait up to 60 seconds for the save's state to change, then note the saves on the card again.
14. On the stand-in device, swap the game's save back and send it; ask the app for a look.
15. Wait up to 180 seconds for the saves on the handheld's card to be as noted in step 4.

**Expected result.** A copy of the card is kept before anything is changed, identical to the card. The stand-in device's changed save is sent. The app records the save as WAITING_FOR_EMULATOR within 60 seconds. The card is unchanged while NetherSX2 is on screen, and still unchanged while it runs behind the home screen. Within 60 seconds of NetherSX2 being closed the save is RECEIVED or IN_SYNC. Exactly one save on the card changed, and it is the other device's save. After the save is changed back on the other device, the saves on the card are as they were at the start.

## Save states

### PR-STATE-1 The newest save state wins

#### TS-STATE-1.1 Automated tests

**Objective.** Prove by automated tests that: The newest save state of each slot is the one on every device, and nothing is asked.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-STATE-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-STATE-001 | pc | PR-STATE-1.2 | another core's state is never put over this one's |
| TC-STATE-002 | pc | PR-STATE-1 | a state is not replaced when the copy of it could not be kept |
| TC-STATE-003 | app | PR-STATE-1.4 | a state goes as soon as the emulator is left, and one sent by another device is noticed |
| TC-STATE-004 | pc | PR-STATE-1.1 | a state made on one device arrives on another, slot by slot |
| TC-STATE-005 | pc | PR-STATE-1 | a state is left alone while it is being written or the emulator is open, and one deleted here stays deleted |
| TC-STATE-006 | pc | PR-STATE-1.3 | a slot deleted here takes a newer state made elsewhere, and never the deleted one |
| TC-STATE-007 | pc | PR-STATE-1 | a state that has not been touched is not read again |
| TC-STATE-008 | pc | PR-STATE-1 | what the last look at the states found is the same when read back |
| TC-STATE-009 | pc | PR-STATE-1 | state files are told from their names |
| TC-STATE-010 | pc | PR-STATE-1 | a state arrives in the folder it was sent from on a device with no states yet |
| TC-STATE-011 | pc | PR-STATE-1 | a device that sorts its states and has no folder for the system takes the folder the state was sent from |
| TC-STATE-012 | pc | PR-STATE-1 | a state goes in the folder it was sent from, whatever this device's own states look like |
| TC-STATE-013 | pc | PR-STATE-1 | a state is never put in a folder whose name could point outside the states folder |
| TC-STATE-014 | pc | PR-STATE-1.1 | a change goes across, and when both changed the newer one wins and the older is kept once |
| TC-STATE-015 | pc | PR-STATE-1 | states of two games of one size and one second stay apart |
| TC-STATE-016 | pc | PR-STATE-1 | a state of a game that was replaced and comes back stays that game's |
| TC-STATE-017 | pc | PR-STATE-1 | a state sent on the first look does not become the next game's |
| TC-STATE-018 | pc | PR-STATE-1 | a state another game wrote over comes back with its own game |
| TC-STATE-019 | pc | PR-STATE-1 | a state made while a newer one is being fetched is not written over |
| TC-STATE-020 | pc | PR-STATE-1.5 | an older state found where the emulator went back to never goes over the newer one |
| TC-STATE-021 | pc | PR-STATE-1.5 | an older copy put back by hand does not go up, and one made since does |
| TC-STATE-022 | pc | PR-STATE-1.5 | whichever folders an emulator is moved between, with older states lying in them, the server never goes back |
| TC-STATE-023 | app | PR-STATE-1.4 | a look asked for one emulator sees to its save states alone, and the other devices are told whose went |
| TC-STATE-024 | pc | PR-STATE-1.1 | of two states the server took in the same second, the one it took last is the slot's |

#### TS-STATE-1.2 By hand

**Objective.** Prove by hand, on a handheld, that: The newest save state of each slot is the one on every device, and nothing is asked.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-STATE-025 | manual | PR-STATE-1.6 | An older save state found on a handheld is replaced by the newer one, and the older one is kept once |

**TC-STATE-025.** An older save state found on a handheld is replaced by the newer one, and the older one is kept once.

**Precondition.** Two handhelds, A and B, connected to the same server, with the same game in the same emulator. A copy of an older save state of slot 1 is kept aside on a PC. Both handhelds hold a newer state in slot 1 that shows as synced.

**Steps.**

1. On B, with the emulator closed, copy the older state file from the PC over the state of slot 1 in the emulator's states folder.
2. Open PixelRelay on B and wait until Home shows no bottom card.
3. Open the game's page on B and look at the save states.
4. Pull the state file of slot 1 from B to the PC and compare it with the newer state.
5. On A, open the game's page and look at slot 1.
6. On B, open and leave PixelRelay two more times, then count the kept copies of the older state on the game's page.

**Expected result.** Nothing is asked. Slot 1 on B holds the newer state again, byte for byte. The older state is listed once among the kept versions on B, and still once after further looks. The state on the server and on A is the newer one throughout.

### PR-STATE-2 Every emulator's save states are synced

#### TS-STATE-2.1 Automated tests

**Objective.** Prove by automated tests that: Where a supported emulator has save states, the app finds and syncs them without anything being set.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-STATE-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-STATE-026 | pc | PR-STATE-2.1 | two emulators that name their states alike keep them apart on the server |
| TC-STATE-027 | pc | PR-STATE-2.1 | a state whose fingerprint on the server is not the file's own is still in step, and moves only when it changes |
| TC-STATE-028 | app | PR-STATE-2.1 | every emulator's states are found from where its saves are, and sync without being asked about |
| TC-STATE-029 | app | PR-STATE-2.1 | a state goes only to the emulator it is filed under, whatever its name looks like |
| TC-STATE-030 | app | PR-STATE-2.1 | a state in a folder of its own for each game goes back to that folder |
| TC-STATE-031 | app | PR-STATE-2.1 | states of two emulators for one game are told apart on its page |
| TC-STATE-032 | app | PR-STATE-2.1 | PS2 states go by the disc's code, and those of a game the server lacks are said to be not on the server |
| TC-STATE-033 | pc | PR-STATE-2.1 | each emulator's state names give the game and the slot |
| TC-STATE-034 | pc | PR-STATE-2.1 | a state of another emulator goes to a second device under the name the emulator there reads |
| TC-STATE-035 | app | PR-STATE-2.1 | a states folder given by the user is the one used, and saves never wait for it |
| TC-STATE-036 | app | PR-STATE-2.1 | a states folder taken away again leaves the states on both sides as they are |
| TC-STATE-037 | pc | PR-STATE-2.1 | states go between devices that name the game otherwise |

#### TS-STATE-2.2 On a handheld

**Objective.** Prove on a real handheld that: Where a supported emulator has save states, the app finds and syncs them without anything being set.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-STATE-038 | device | PR-STATE-2.1 | s_states_azahar |
| TC-STATE-039 | device | PR-STATE-2.1 | s_states_held |

**TC-STATE-038.** Azahar's save states go up, a newer one from another device comes down, and the original is put back.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. Azahar is installed and has made a real save state. The test configuration names that state's path on the handheld and its game's number on the server. Azahar's states folder is given in the app.

**Steps.**

1. Read the app's setting for Azahar's states folder.
2. Copy the state from the handheld to the computer and note its checksum.
3. Restart the app and wait until it finishes a pass.
4. Ask the server for the checksum of the state of that name for that game.
5. Make a copy of the state with one byte added, and put it on the server as a state from another device's Azahar.
6. Restart the app, wait for a pass, and wait up to 90 seconds for the state on the handheld to be the other device's.
7. Put the original state back on the handheld, dated now, and wait 65 seconds.
8. Restart the app, wait for a pass, and wait up to 120 seconds for the server to hold the original state again.
9. Read the checksum of the state on the handheld.
10. Delete the two copies on the computer.

**Expected result.** The app's setting holds the folder the state is in. After a pass the server holds the state exactly as it is on the handheld. The other device's newer state arrives on the handheld within 90 seconds. Put back, the original goes up again within 120 seconds, and the handheld holds the state it had at the start.

**TC-STATE-039.** Every save state the app calls synced is the same on the handheld and on the server.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The app records at least one save state as IN_SYNC, SENT or RECEIVED; with none, the scenario counts as not run. Nothing is changed by this test.

**Steps.**

1. Read the app's latest record of save states on the handheld.
2. Take every state recorded as IN_SYNC, SENT or RECEIVED that has a path: all of those from emulators other than RetroArch, and the first five of RetroArch's.
3. For each of them, find the state's file in the handheld's shared storage or on its card and note its checksum.
4. For each of them, ask the server for the checksums of the states it holds for that game.
5. Compare the two.
6. Read the handheld's log for crashes of the app.

**Expected result.** For each state taken, the checksum of the file on the handheld is among those the server holds for its game. The log has no crash of the app.

#### TS-STATE-2.3 By hand

**Objective.** Prove by hand, on a handheld, that: Where a supported emulator has save states, the app finds and syncs them without anything being set.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-STATE-040 | manual | PR-STATE-2.2 | A save state over 128 MB is not sent, an emulator without save states shows none, and other states still sync |

**TC-STATE-040.** A save state over 128 MB is not sent, an emulator without save states shows none, and other states still sync.

**Precondition.** Two handhelds, A and B, connected to the same server, with the same games. On A one emulator holds a save state file larger than 128 MB (for example a Dolphin state of a Wii game) and a second, smaller state of another game. Peanuts Native is installed with a game that has a save.

**Steps.**

1. On A, check the size of the large state file in a file manager.
2. On A, open PixelRelay and wait until Home shows no bottom card.
3. Open the page of the game with the large state and read its save state row.
4. Open the page of the game with the small state and read its save state row.
5. On B, open PixelRelay, wait until Home shows no bottom card, and look in the emulator's states folder for both states.
6. On A, open the page of the Peanuts Native game.

**Expected result.** The state over 128 MB is not on the server and does not arrive on B, and it is not called synced on A. The smaller state shows as synced on A and is in place on B. The Peanuts Native game lists its save and no save state.

## Games

### PR-GAME-1 Games are the files in the games folders

#### TS-GAME-1.1 Automated tests

**Objective.** Prove by automated tests that: The app finds the games folders itself and counts as games only the files that an emulator of that system can open.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-001 | pc | PR-GAME-1.3 | a game in a folder that is named after no system is found by an ending only one system has |
| TC-GAME-002 | pc | PR-GAME-1.1 | the games folder is found by what it holds |
| TC-GAME-003 | app | PR-GAME-1.1 | a games folder added while the app is still looking for one is kept |
| TC-GAME-004 | app | PR-GAME-1.1 | a games folder added while the app is looking for one is never lost |
| TC-GAME-005 | app | PR-GAME-1 | Scan sees a game put into or taken out of a folder it already has |
| TC-GAME-006 | pc | PR-GAME-1 | a playlist of discs is one game, and a games folder is found on each storage |
| TC-GAME-007 | pc | PR-GAME-1.4 | a game goes to the folder that holds its system's games, then to the common name, then to a new one |
| TC-GAME-008 | pc | PR-GAME-1.3 | a system's folder is known however its name is written, and no name stands for two systems |
| TC-GAME-009 | pc | PR-GAME-1.4 | a new system folder has the short name in widest use, and the app reads it back as that system |
| TC-GAME-010 | pc | PR-GAME-1 | system folders are found while still empty, and only when there are no games |
| TC-GAME-011 | app | PR-GAME-1.4 | with no games folder one is offered on each storage, the card first, and a download goes into it |
| TC-GAME-012 | pc | PR-GAME-1.2 | every system says which files are its games, and any other file is none |
| TC-GAME-013 | pc | PR-GAME-1 | a playlist and a disc sheet are read through to the first disc |
| TC-GAME-014 | pc | PR-GAME-1 | a compressed disc says which game it is, as a plain one does |
| TC-GAME-015 | pc | PR-GAME-1 | a compressed disc that is damaged or packed in an unknown way says nothing, and stops nothing |
| TC-GAME-016 | app | PR-GAME-1 | a compressed disc's save is synced, also when an earlier version could not read it |
| TC-GAME-017 | app | PR-GAME-1 | a game of several files that was cut off keeps the files that came |
| TC-GAME-018 | app | PR-GAME-1 | one game file with two titles has one save, made of both |
| TC-GAME-019 | pc | PR-GAME-1 | a save named srm and one named sav are the same save, on every device |
| TC-GAME-020 | pc | PR-GAME-1.3 | folder names in any spelling are one system |
| TC-GAME-021 | pc | PR-GAME-1.2 | games are listed by system and clutter is left out |
| TC-GAME-022 | pc | PR-GAME-1 | one system's own folder can be linked by itself |
| TC-GAME-023 | pc | PR-GAME-1 | roms are listed page by page with the token |

#### TS-GAME-1.2 On a handheld

**Objective.** Prove on a real handheld that: The app finds the games folders itself and counts as games only the files that an emulator of that system can open.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-024 | device | PR-GAME-1 | s_games |

**TC-GAME-024.** A game found by a scan that the server lacks is listed as not on the server, with nothing to press, and is never sent.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The games folder named in the test configuration is given in the app and has a 'gba' folder.

**Steps.**

1. Make a made-up game on the handheld: a file of 4,096 random bytes named 'PixelRelay test game' with a fresh mark and the ending .gba, in the 'gba' folder.
2. Open the app's game folders page and press Scan.
3. Wait up to 60 seconds for the page to say 'Nothing new' or 'Updated', and take a picture.
4. Stop the app, start it again, and wait until it finishes a pass.
5. Read the activity list from the moment the file was made.
6. Open the app's Games page and read it.
7. Open the made-up game's own page, take a picture, and read its controls.
8. Stop the app, start it again, and wait until it finishes a pass.
9. Read the activity list from the moment the file was made.
10. Delete the made-up game from the handheld.
11. Open the game folders page and press Scan again.

**Expected result.** The scan ends and says what it found. The activity list reports no game uploaded or downloaded since the file was made. The Games page has a part that says 'not on server'. The made-up game's page has no control that begins with Sync, Upload, Send or Later. After its page was opened and another pass ran, the activity list still reports no game uploaded.

#### TS-GAME-1.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app finds the games folders itself and counts as games only the files that an emulator of that system can open.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-025 | manual | PR-GAME-1.5 | The games are found the same way whether or not a front end is installed |

**TC-GAME-025.** The games are found the same way whether or not a front end is installed.

**Precondition.** A handheld with games in a games folder and no front end installed; the app is installed and not set up. A front end app is at hand to install later.

**Steps.**

1. Run setup to the end.
2. Open Settings, then "Games", and note the "Games folder" row and its number of games.
3. Install a front end and let it list the same games folder.
4. Open Settings, then "Games" again.
5. Press "Change" on the "Games folder" row and press "Select" on the same folder.

**Expected result.** Setup and Settings never ask which front end is used and show no choice of front end. The folder and the number of games are the same before and after the front end is installed.

### PR-GAME-2 A game of several files is one game

#### TS-GAME-2.1 Automated tests

**Objective.** Prove by automated tests that: A game of several files is listed, sent, fetched and removed as one game.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-026 | pc | PR-GAME-2.1 | a playlist is one game with every file it names, down to a disc's tracks |
| TC-GAME-027 | pc | PR-GAME-2.1 | a disc sheet and its tracks are one game, and a file no sheet names is its own |
| TC-GAME-028 | pc | PR-GAME-2 | a playlist of discs is one game, and a games folder is found on each storage |
| TC-GAME-029 | pc | PR-GAME-2 | a disc's name says which disc it is, and its playlist which game it belongs to |
| TC-GAME-030 | pc | PR-GAME-2.1 | a game's files on the server are listed by their place in its folder, and fetched one by one |
| TC-GAME-031 | app | PR-GAME-2.1 | a game of several files is fetched whole, and is a game here only once every file has arrived |
| TC-GAME-032 | app | PR-GAME-2 | a game with a folder of its own on the server is fetched as the file it is |

#### TS-GAME-2.2 By hand

**Objective.** Prove by hand, on a handheld, that: A game of several files is listed, sent, fetched and removed as one game.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-033 | manual | PR-GAME-2.2 | Discs that no playlist names are listed as separate games |

**TC-GAME-033.** Discs that no playlist names are listed as separate games.

**Precondition.** A games folder of a disc system holds two disc files of one game, such as "Game (Disc 1).chd" and "Game (Disc 2).chd", and no playlist (.m3u) that names them. An emulator for that system is installed.

**Steps.**

1. Open the emulator's page from Home.
2. Open the tab "On device".
3. Look for the two discs in the list.

**Expected result.** Each disc has a card of its own, so the game appears twice, once per disc. Neither card shows "Discs".

### PR-GAME-3 The app does not upload games

#### TS-GAME-3.1 Automated tests

**Objective.** Prove by automated tests that: The app itself sends no game to the server, and ties a game on the device to the server's by what is in its file.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-034 | pc | PR-GAME-3 | a save on a memory card whose game is here and not on the server is listed as that game's, and becomes the game's own save once it is there |
| TC-GAME-035 | app | PR-GAME-3.3 | a save on a memory card whose game the server lacks is said to be not on the server, on the emulator's page and by Disko |
| TC-GAME-036 | app | PR-GAME-3.3 | a save whose game is not on the server is said to be so, and never asks |
| TC-GAME-037 | app | PR-GAME-3 | a save whose game the server lacks is never sent and never called synced, and no game is ever uploaded |
| TC-GAME-038 | app | PR-GAME-3.2 | a game already on this device is tied to the server's once the server has the same file, with nothing downloaded |
| TC-GAME-039 | app | PR-GAME-3.7 | the upload lists an earlier version left are cleared |
| TC-GAME-040 | app | PR-GAME-3 | Not on server stands apart from Download and Remove, and the shoulder keys reach all three |
| TC-GAME-041 | pc | PR-GAME-3 | a game is fetched into a file |
| TC-GAME-042 | pc | PR-GAME-3.3 | a file that holds nothing is no save, for a game the server lacks |

#### TS-GAME-3.2 On a handheld

**Objective.** Prove on a real handheld that: The app itself sends no game to the server, and ties a game on the device to the server's by what is in its file.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-043 | device | PR-GAME-3 | s_games |

**TC-GAME-043.** A game found by a scan that the server lacks is listed as not on the server, with nothing to press, and is never sent.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The games folder named in the test configuration is given in the app and has a 'gba' folder.

**Steps.**

1. Make a made-up game on the handheld: a file of 4,096 random bytes named 'PixelRelay test game' with a fresh mark and the ending .gba, in the 'gba' folder.
2. Open the app's game folders page and press Scan.
3. Wait up to 60 seconds for the page to say 'Nothing new' or 'Updated', and take a picture.
4. Stop the app, start it again, and wait until it finishes a pass.
5. Read the activity list from the moment the file was made.
6. Open the app's Games page and read it.
7. Open the made-up game's own page, take a picture, and read its controls.
8. Stop the app, start it again, and wait until it finishes a pass.
9. Read the activity list from the moment the file was made.
10. Delete the made-up game from the handheld.
11. Open the game folders page and press Scan again.

**Expected result.** The scan ends and says what it found. The activity list reports no game uploaded or downloaded since the file was made. The Games page has a part that says 'not on server'. The made-up game's page has no control that begins with Sync, Upload, Send or Later. After its page was opened and another pass ran, the activity list still reports no game uploaded.

#### TS-GAME-3.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app itself sends no game to the server, and ties a game on the device to the server's by what is in its file.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-044 | manual | PR-GAME-3.1 | A game put on the server from the PC appears in the app, and the app offers no way to add it itself |
| TC-GAME-045 | manual | PR-GAME-3.4 | A game the server lacked is looked after from the moment the server has it |
| TC-GAME-046 | manual | PR-GAME-3.5 | No game is downloaded unless the player asks for it |
| TC-GAME-047 | manual | PR-GAME-3.6 | A game goes from the handheld to the server only over the cable, by the helper, when chosen in the game library step |

**TC-GAME-044.** A game put on the server from the PC appears in the app, and the app offers no way to add it itself.

**Precondition.** The app is set up and connected to the server. A game for an installed emulator is neither on the handheld nor on the server. The PC that runs the server is at hand.

**Steps.**

1. Open the emulator's page and the tab "On server", and confirm the game is not listed.
2. Look through the emulator's page, the game pages and Settings for a button that sends a game to the server.
3. On the PC, add the game to the server's library and let the server scan it.
4. On the handheld, open the tab "On server" again.

**Expected result.** No page of the app has a button that sends a game to the server. After the game is added on the PC, it is listed under "On server" with "Download".

**TC-GAME-045.** A game the server lacked is looked after from the moment the server has it.

**Precondition.** A game on the handheld carries the badge "Missing on server" under "On device" and has a save made in its emulator. The PC that runs the server is at hand.

**Steps.**

1. On the PC, add the same game file to the server's library and let the server scan it.
2. On the handheld, open the emulator's page and the tab "On device".
3. Open the game's page.
4. Read the list of saves on the right.
5. Open the game in the emulator, save, and leave the emulator.
6. Open the game's page again.

**Expected result.** The badge "Missing on server" is gone and the game carries a mark like any other. Its page opens, the save syncs, and the list of saves begins with the save synced now; no earlier versions from before the server had the game are listed.

**TC-GAME-046.** No game is downloaded unless the player asks for it.

**Precondition.** The app is set up. The server has games for an installed emulator that are not on the handheld. Note the free room shown in a game's details.

**Steps.**

1. Open the emulator's page and the tab "On server", and note the games listed.
2. Press nothing there and go back to Home.
3. Play a game in the emulator, save, and leave it.
4. Leave the handheld connected for 30 minutes, then restart it.
5. Open the tab "On server" and the tab "On device" again.
6. Open Activity.

**Expected result.** The same games are still under "On server", none of them has moved to "On device", the free room is unchanged, and Activity shows no game downloaded.

**TC-GAME-047.** A game goes from the handheld to the server only over the cable, by the helper, when chosen in the game library step.

**Precondition.** The handheld holds a game the server lacks. The PC with the helper and a cable are at hand. The app is set up.

**Steps.**

1. Leave the handheld on Wi-Fi for 10 minutes without the cable, and check the server on the PC for the game.
2. Open Settings, then "Games", and press "Open" on "Set up game library".
3. Under "Upload", choose the system of that game.
4. Press "Move games".
5. Connect the cable and run the helper on the PC as its page says.
6. When the helper is done, look for the game on the server from the PC.

**Expected result.** Without the cable the game never reaches the server. After it is chosen in the game library step and the helper has run over the cable, the server has the game.

### PR-GAME-4 A download that was started is finished

#### TS-GAME-4.1 Automated tests

**Objective.** Prove by automated tests that: Downloads wait in a queue that survives a lost connection, a closed app and a restart, and go on from where they stopped.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-048 | app | PR-GAME-4.2 | canceling one game leaves the rest going, and says nothing of a failure |
| TC-GAME-049 | app | PR-GAME-4.3 | a game that failed stays in the queue until it is tried again or canceled |
| TC-GAME-050 | app | PR-GAME-4.3 | a game that could not be written here says so in plain words |
| TC-GAME-051 | pc | PR-GAME-4.1 | a file cut off on its way is gone on with from the byte it stopped at |
| TC-GAME-052 | app | PR-GAME-4.1 | a download that was cut off goes on from where it stopped, also after a restart |
| TC-GAME-053 | app | PR-GAME-4.1 | a game of several files that was cut off keeps the files that came |
| TC-GAME-054 | app | PR-GAME-4.2 | canceling a download removes what came of it, and it does not come back |
| TC-GAME-055 | app | PR-GAME-4.6 | a download is held by Pause in the middle of it, and one asked for meanwhile waits |
| TC-GAME-056 | app | PR-GAME-4.5 | a file that arrives other than the server lists it is not put in place, and comes when it is tried again |
| TC-GAME-057 | app | PR-GAME-4.4 | the games card taken out during a download leaves the others waiting, not moving |
| TC-GAME-058 | app | PR-GAME-4.3 | what could not be moved is still said after a restart, until it is tried again and goes |

### PR-GAME-5 Games are moved on purpose in one place

#### TS-GAME-5.1 Automated tests

**Objective.** Prove by automated tests that: Games are downloaded inside an emulator's page, under its tab On server, and a game's picture is the cover the server has for it.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-059 | app | PR-GAME-5.1 | a search on Games finds what its tab lists, a game only the server has too |
| TC-GAME-060 | app | PR-GAME-5 | Games sorts by name, size and last played |
| TC-GAME-061 | app | PR-GAME-5 | no game moves by itself, and one that is picked moves alone |
| TC-GAME-062 | pc | PR-GAME-5.2 | a game's cover is asked for at the address the server gives, whichever way it writes it |

#### TS-GAME-5.2 By hand

**Objective.** Prove by hand, on a handheld, that: Games are downloaded inside an emulator's page, under its tab On server, and a game's picture is the cover the server has for it.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-063 | person | PR-GAME-5 | walk |

**TC-GAME-063.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

### PR-GAME-6 A game is deleted only when the server holds the same one

#### TS-GAME-6.1 Automated tests

**Objective.** Prove by automated tests that: The app deletes a game from the device's storage only after checking that the server holds the same contents.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-6 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-064 | app | PR-GAME-6 | a game is removed only when the server holds the same file, and its save stays |
| TC-GAME-065 | pc | PR-GAME-6.2 | a game is removed from here only when the server holds the same one to the last byte |
| TC-GAME-066 | app | PR-GAME-6 | a game of several files is removed whole, and a file another game needs is left |
| TC-GAME-067 | app | PR-GAME-6.2 | a game is never removed while the server cannot be asked |
| TC-GAME-068 | pc | PR-GAME-6.2 | a game is not removed from here when the server's file was cut short since its last scan |
| TC-GAME-069 | pc | PR-GAME-6.2 | nor for a zip, nor for one disc of two |
| TC-GAME-070 | app | PR-GAME-6 | while one system's game is being removed, the games of the others are still known |
| TC-GAME-071 | pc | PR-GAME-6.2 | before a game is removed from here the server's file is read anew, not from memory |

#### TS-GAME-6.2 By hand

**Objective.** Prove by hand, on a handheld, that: The app deletes a game from the device's storage only after checking that the server holds the same contents.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-072 | manual | PR-GAME-6.1 | A game on the device can be deleted from its page to make room |
| TC-GAME-073 | manual | PR-GAME-6.3 | A deleted game's save stays on the device |
| TC-GAME-074 | manual | PR-GAME-6.4 | Deleting a game from the device changes nothing on the server |
| TC-GAME-075 | manual | PR-GAME-6.5 | A deleted game can be downloaded again |

**TC-GAME-072.** A game on the device can be deleted from its page to make room.

**Precondition.** A game that is on the handheld and on the server. Note the free room shown in a game's details.

**Steps.**

1. Open the emulator's page and the tab "On device".
2. Open the game's page.
3. Press "Delete".
4. In the warning, press "Delete".
5. Open the tab "On device", then a file manager at the games folder.

**Expected result.** The game is no longer under "On device", its file is gone from the games folder, and the free room has grown by about the game's size.

**TC-GAME-073.** A deleted game's save stays on the device.

**Precondition.** A game that is on the handheld and on the server, with a save in its emulator's saves folder. Note the save file's name, size and time in a file manager.

**Steps.**

1. Open the game's page.
2. Press "Delete".
3. In the warning, press "Delete".
4. Open a file manager at the emulator's saves folder.

**Expected result.** The save file is still there with the same name, size and time.

**TC-GAME-074.** Deleting a game from the device changes nothing on the server.

**Precondition.** A game that is on the handheld and on the server, with saves on the server. On the PC, note the game's file, its size and its list of saves on the server.

**Steps.**

1. On the handheld, open the game's page.
2. Press "Delete".
3. In the warning, press "Delete".
4. On the PC, open the game on the server.

**Expected result.** The server still has the game with the same file and size, and the same saves as before.

**TC-GAME-075.** A deleted game can be downloaded again.

**Precondition.** A game that is on the handheld and on the server.

**Steps.**

1. Open the game's page and press "Delete".
2. In the warning, press "Delete".
3. Open the emulator's tab "On server".
4. Find the game and press "Download".
5. Wait for the download to end and open the tab "On device".
6. Open the game in the emulator.

**Expected result.** After Delete the game is listed under "On server". After "Download" it is under "On device" again, starts in the emulator, and its save is in place.

## Disko

### PR-DISKO-1 Disko is the save's status light

#### TS-DISKO-1.1 Automated tests

**Objective.** Prove by automated tests that: While an emulator is on the screen, Disko is at its edge and shows how the save of the game being played stands.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-DISKO-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-DISKO-001 | app | PR-DISKO-1.1 | an emulator that opens with its save in place is safe, and one question to the server settles it |
| TC-DISKO-002 | app | PR-DISKO-1.1 | Disko is there while the server is still being asked, and does not call the save synced before it has answered |
| TC-DISKO-003 | app | PR-DISKO-1.1 | a decision stays in view while the game goes on writing its save |
| TC-DISKO-004 | app | PR-DISKO-1.5 | a newer save is shown for the game it belongs to, and lands once the emulator is left |
| TC-DISKO-005 | app | PR-DISKO-1.1 | with the server out of reach that is said, never that the save is synced |
| TC-DISKO-006 | app | PR-DISKO-1.8 | switched off, nothing is shown, and nothing else is ever met with silence |
| TC-DISKO-007 | app | PR-DISKO-1.1 | what is wrong with another game is not said over the game being played |
| TC-DISKO-008 | app | PR-DISKO-1 | a game that is not on the server is said to be so by Disko, and never asked about |
| TC-DISKO-009 | app | PR-DISKO-1.5 | two bars mean that sync is off, and the button for a newer save is called Restart and pressed once |
| TC-DISKO-010 | app | PR-DISKO-1.1 | a game of a file type its emulator's saves cannot be told by is never called safe |
| TC-DISKO-011 | app | PR-DISKO-1 | the game being played is still the one after going away and coming back, until its emulator was closed |
| TC-DISKO-012 | app | PR-DISKO-1 | a folder is the emulator's own only once it has been seen to save there |
| TC-DISKO-013 | app | PR-DISKO-1.2 | Disko is there while an emulator is open, changes without a word, and goes with it without a word |
| TC-DISKO-014 | app | PR-DISKO-1.1 | Disko says a save is synced the moment it is on the server, before the rest of the look is over |
| TC-DISKO-015 | app | PR-DISKO-1 | Disko's button opens the page of the game, also when the app is already running |
| TC-DISKO-016 | app | PR-DISKO-1.8 | pushed to the edge a sliver of Disko stays, and he is there again when pulled |
| TC-DISKO-017 | app | PR-DISKO-1.8 | Disko is dragged by a finger, whatever happens meanwhile |
| TC-DISKO-018 | pc | PR-DISKO-1 | the game being played is the one read by itself, or the one that saved |
| TC-DISKO-019 | pc | PR-DISKO-1 | only games the open emulator can play say which one it is playing |
| TC-DISKO-020 | pc | PR-DISKO-1 | when a save last synced is when it did, not when it was first seen |
| TC-DISKO-021 | app | PR-DISKO-1.5 | Restart fetches for its emulator alone and ahead of a look at everything, its save states too |
| TC-DISKO-022 | app | PR-DISKO-1.1 | a game is not called synced while a newer save state waits on the server for its emulator to be closed |
| TC-DISKO-023 | pc | PR-DISKO-1 | an app that comes up on a second screen has not taken the place of an emulator still shown on the first |
| TC-DISKO-024 | app | PR-DISKO-1.8 | touched at the edge Disko comes out at once and stays out, and the strip there is large enough for a finger |
| TC-DISKO-025 | app | PR-DISKO-1.3 | pressed with nothing to do, Disko offers to sync now, and a press looks at that emulator's saves |

#### TS-DISKO-1.2 On a handheld

**Objective.** Prove on a real handheld that: While an emulator is on the screen, Disko is at its edge and shows how the save of the game being played stands.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-DISKO-026 | device | PR-DISKO-1 | s_disko |

**TC-DISKO-026.** Disko is shown over an open emulator and over nothing else.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The emulator named in the test configuration is installed. The test save is in sync with the server and the stand-in second device.

**Steps.**

1. Run one sync pass on the stand-in device.
2. Wake the handheld, press Home, and wait three seconds.
3. Change the test save on the handheld.
4. Ask the app for a look, with the message another device sends after it uploads a save, and wait four seconds.
5. Count the app's windows on screen.
6. Open the emulator.
7. Wait up to 12 seconds for a window of the app to appear, and take a picture.
8. Press Home.
9. Wait up to 6 seconds for the app's window to go.

**Expected result.** No window of the app is over the home screen while the save goes. A window of the app appears within 12 seconds after the emulator opens. It is gone within 6 seconds after the emulator is left.

#### TS-DISKO-1.3 By hand

**Objective.** Prove by hand, on a handheld, that: While an emulator is on the screen, Disko is at its edge and shows how the save of the game being played stands.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-DISKO-027 | manual | PR-DISKO-1.4 | Disko says nothing of a game the server lacks |
| TC-DISKO-028 | manual | PR-DISKO-1.6 | Disko never opens by himself and never comes up outside an emulator |
| TC-DISKO-029 | manual | PR-DISKO-1.7 | Before the game is known Disko speaks of the emulator only |

**TC-DISKO-027.** Disko says nothing of a game the server lacks.

**Precondition.** A game on the handheld carries the badge "Missing on server". Disko is on in Settings and may appear over other apps.

**Steps.**

1. Open that game in its emulator.
2. Play and save in the game.
3. Watch Disko at the edge for one minute.
4. Tap Disko.

**Expected result.** Disko stays resting: gray, with no badge, no arrow and no tick. Opened, he shows no card, no line and no button for that game.

**TC-DISKO-028.** Disko never opens by himself and never comes up outside an emulator.

**Precondition.** Two handhelds on the same server, Disko on. A game with different saves on each, so that a choice between two saves is waiting.

**Steps.**

1. On the first handheld, open the emulator with that game and do not touch Disko.
2. Wait one minute and watch Disko.
3. Tap Disko.
4. Close the bubble and go to the launcher.
5. Open another app that is not an emulator, such as the browser.

**Expected result.** Over the emulator Disko stays closed and carries a small red badge until he is tapped; only the tap opens his bubble. On the launcher and over the other app Disko is not shown.

**TC-DISKO-029.** Before the game is known Disko speaks of the emulator only.

**Precondition.** An emulator the app syncs, with several games played. Disko is on.

**Steps.**

1. Open the emulator and stay on its own menu, starting no game.
2. Tap Disko.
3. Read what the bubble shows.
4. Close the bubble and start a game.
5. Save in the game and tap Disko again.

**Expected result.** On the emulator's menu the bubble names the emulator and no game as the one being played, and its sync button is for the whole emulator. After a game is started and has saved, the bubble speaks of that game.

### PR-DISKO-2 Nothing else is put over other apps

#### TS-DISKO-2.1 Automated tests

**Objective.** Prove by automated tests that: Outside an emulator, the app shows only notifications and puts nothing else over other apps.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-DISKO-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-DISKO-030 | app | PR-DISKO-2 | a save that goes is an arrow up, and is called synced only once it is |
| TC-DISKO-031 | app | PR-DISKO-2 | while a look is still going the arrow stays, and nothing is called synced |
| TC-DISKO-032 | app | PR-DISKO-2 | a save that comes is an arrow down |
| TC-DISKO-033 | app | PR-DISKO-2 | a save of another emulator that arrives does not say which game is being played |
| TC-DISKO-034 | app | PR-DISKO-2 | a save that cannot go for want of a connection is waiting, never called synced |
| TC-DISKO-035 | app | PR-DISKO-2.1 | with no emulator open nothing is put over the screen, whatever moved or needs a decision |
| TC-DISKO-036 | app | PR-DISKO-2.2 | where the app may not appear over others, what needs the user is Android's own message, once |
| TC-DISKO-037 | app | PR-DISKO-2.1 | a save that needs a decision is in the notification |
| TC-DISKO-038 | app | PR-DISKO-2.1 | an emulator that starts syncing is said once, and not again at its next save |
| TC-DISKO-039 | app | PR-DISKO-2 | an emulator that starts syncing is written in Activity |

### PR-DISKO-3 Inside the app he helps, and is not needed

#### TS-DISKO-3.1 Automated tests

**Objective.** Prove by automated tests that: Disko is in the same corner of every page, and every page is understood without him.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-DISKO-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-DISKO-040 | pc | PR-DISKO-3.1 | Disko is in the bar of every page, and nowhere else on it |
| TC-DISKO-041 | pc | PR-DISKO-3 | what Disko says in the bar is made to fit it, never cut off |

#### TS-DISKO-3.2 By hand

**Objective.** Prove by hand, on a handheld, that: Disko is in the same corner of every page, and every page is understood without him.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-DISKO-042 | person | PR-DISKO-3 | walk |
| TC-DISKO-043 | manual | PR-DISKO-3.2 | Every page says how things stand without Disko |

**TC-DISKO-042.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-DISKO-043.** Every page says how things stand without Disko.

**Precondition.** The app is set up with at least one emulator that needs the player (locked, or with two different saves) and one that is synced. A sheet of paper or tape to cover the top left corner.

**Steps.**

1. Cover Disko in the top left corner of the screen.
2. Open Home and read how each emulator stands.
3. Open the emulator that needs the player.
4. Open the game that needs the player.
5. Open Activity, then Settings.

**Expected result.** On each page what stands and what is to be done is read from the page itself: the marks on the cards, and the bottom card with its line and button. Nothing needed to understand or act is only in Disko's corner.

## Screens

### PR-SCREEN-1 A newcomer understands every page

#### TS-SCREEN-1.1 Automated tests

**Objective.** Prove by automated tests that: Every page is understood by someone who was told nothing.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-001 | app | PR-SCREEN-1 | every emulator's page holds exactly the games played in it, and home every one of them, for libraries of every shape |

#### TS-SCREEN-1.2 By hand

**Objective.** Prove by hand, on a handheld, that: Every page is understood by someone who was told nothing.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-002 | person | PR-SCREEN-1 | walk |
| TC-SCREEN-003 | manual | PR-SCREEN-1.1 | A person who was told nothing says what each page is for |
| TC-SCREEN-004 | manual | PR-SCREEN-1.2 | Every button does what its words say, and a number counts what is behind it |
| TC-SCREEN-005 | manual | PR-SCREEN-1.3 | No button does nothing and no choice has one answer |
| TC-SCREEN-006 | manual | PR-SCREEN-1.4 | What the app cannot do for a save is said where the player meets it |

**TC-SCREEN-002.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SCREEN-003.** A person who was told nothing says what each page is for.

**Precondition.** The app is set up with games and saves. A person who has never seen the app and is told nothing about it.

**Steps.**

1. Hand the handheld to the person on Home.
2. Ask them to say what the page shows and what each mark means.
3. Ask them to open an emulator, then a game, and say the same of each page.
4. Ask them to open Activity and Settings and say the same.
5. Write down every thing they cannot explain or explain wrongly.

**Expected result.** The person explains each page, its marks and its buttons correctly without being told. Nothing is written down.

**TC-SCREEN-004.** Every button does what its words say, and a number counts what is behind it.

**Precondition.** The app is set up with several games folders, games and saves.

**Steps.**

1. Open Settings and note every number beside a word, such as the games in "Games folder".
2. Open what each number stands beside and count the things there.
3. On Home, an emulator's page, a game's page, Settings and the folder browser, press each button once and note what happens.

**Expected result.** Each number equals the count of the things behind it. Each button does what its words say and nothing else.

**TC-SCREEN-005.** No button does nothing and no choice has one answer.

**Precondition.** The app is set up; one emulator is synced with nothing to do, and the handheld has one storage only.

**Steps.**

1. Open Home, each emulator's page, a game's page, each emulator's settings, Activity and every part of Settings.
2. Press every button and switch shown on each page.
3. Open every choice (a list to pick from) and count its answers.

**Expected result.** Every button that is shown does something when pressed. No choice is shown that has one answer only.

**TC-SCREEN-006.** What the app cannot do for a save is said where the player meets it.

**Precondition.** A game on the handheld that the server lacks, and an emulator whose saves are locked away (not unlocked).

**Steps.**

1. Open the emulator's tab "On device" and find the game the server lacks.
2. Read what stands on its card.
3. Open Home and find the locked emulator's card.
4. Open that emulator's page and read the bottom card.

**Expected result.** The game's card itself carries "Missing on server". The locked emulator's card carries the needs-you mark and its page says that it is locked, with "Unlock". Neither is said only on another page.

### PR-SCREEN-2 Every page says the same, and it is so now

#### TS-SCREEN-2.1 Automated tests

**Objective.** Prove by automated tests that: All pages work from the same facts at the same moment, and a page says only what is known now.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-007 | app | PR-SCREEN-2.2 | as the app opens, an emulator's card has no mark until the games here have been read, and then the right one |
| TC-SCREEN-008 | pc | PR-SCREEN-2.2 | a page says it has no games only once the games have been read |
| TC-SCREEN-009 | pc | PR-SCREEN-2.1 | the Saves page and the home screen agree about an added emulator |
| TC-SCREEN-010 | pc | PR-SCREEN-2.1 | what a screen reads of a save does not change while it is being read |
| TC-SCREEN-011 | pc | PR-SCREEN-2.3 | a save that was downloaded is as old as it was on the server |
| TC-SCREEN-012 | pc | PR-SCREEN-2.3 | a state that was downloaded is as old as it was on the server |
| TC-SCREEN-013 | app | PR-SCREEN-2.4 | a game's page finds a game just added to the server, and one removed outside the app |
| TC-SCREEN-014 | app | PR-SCREEN-2 | a game that has arrived is here at once, while others still come |
| TC-SCREEN-015 | app | PR-SCREEN-2 | a game's page stays with its game when it is fetched or removed, whatever the file is called |
| TC-SCREEN-016 | app | PR-SCREEN-2 | a game is shown under the emulator it was last played in, by a save or a save state |
| TC-SCREEN-017 | pc | PR-SCREEN-2.3 | a save state that arrived is as old as when it was made |
| TC-SCREEN-018 | pc | PR-SCREEN-2 | a save that is gone together with its game stays away, and comes back with it |
| TC-SCREEN-019 | pc | PR-SCREEN-2 | a save gone from a memory card together with its game stays away, and comes back with it |
| TC-SCREEN-020 | app | PR-SCREEN-2.1 | an emulator's settings page says of its saves what its card says |
| TC-SCREEN-021 | app | PR-SCREEN-2.2 | the notification says what is known, and never that all is in sync |
| TC-SCREEN-022 | pc | PR-SCREEN-2 | every combination is covered |
| TC-SCREEN-023 | app | PR-SCREEN-2.8 | the home page's line is one of four - checking, moving, synced, or the one reason it cannot go on |
| TC-SCREEN-024 | pc | PR-SCREEN-2 | a save found on the device is as old as its file, not as new as the app's first look at it |

#### TS-SCREEN-2.2 By hand

**Objective.** Prove by hand, on a handheld, that: All pages work from the same facts at the same moment, and a page says only what is known now.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-025 | manual | PR-SCREEN-2.5 | A page shows that work is going on whenever what it shows changes |
| TC-SCREEN-026 | manual | PR-SCREEN-2.6 | A page waits for the player's press and never moves on by itself |
| TC-SCREEN-027 | manual | PR-SCREEN-2.7 | No page shows a time the app cannot know |
| TC-SCREEN-028 | manual | PR-SCREEN-2.9 | That the server lacks a game is said on that game and nowhere else |

**TC-SCREEN-025.** A page shows that work is going on whenever what it shows changes.

**Precondition.** The app is set up; the server has a game to download and a newer save for a game here.

**Steps.**

1. Open the emulator's tab "On server", tick a game and press "Download".
2. Watch the game's row and the bottom card until it is done.
3. Open Home and press Sync so that the newer save comes down.
4. Watch the emulator's card and the bottom card.
5. Open a game's page and watch it as it opens.

**Expected result.** Each change is led by a sign of work: the bar and "Downloading" for the game, the moving mark and the line that a save is moving for the save, the checking line while saves are being checked. Nothing on a page changes without one of these being shown first.

**TC-SCREEN-026.** A page waits for the player's press and never moves on by itself.

**Precondition.** The app is not set up; a server is reachable on the network. The game library step with games to move is at hand.

**Steps.**

1. Start setup and go to the Server step.
2. Let the search for the server end and touch nothing for one minute.
3. Press the lit button to go on.
4. In the game library step, press "Move games" and let the move end; touch nothing for one minute.
5. On an emulator's page, download a game and touch nothing when it ends.

**Expected result.** When what was waited for has happened, one line changes and a button lights up; the page stays as it is until the button is pressed. No page goes to the next step, swaps its content or jumps to another page by itself.

**TC-SCREEN-027.** No page shows a time the app cannot know.

**Precondition.** The app is set up; a large game is ready to download; games are ready to move in the game library step.

**Steps.**

1. Download the large game and read the row and the bottom card while it runs.
2. Open "Set up game library" and read the page before and during a move.
3. Press Sync on Home and read the line while saves are checked.
4. Open a game's page whose saves came from another device and read the times in the list.

**Expected result.** No page shows time left, an estimated end or a duration for a download, a move or a check. The only times shown are when a save was made or last saved.

**TC-SCREEN-028.** That the server lacks a game is said on that game and nowhere else.

**Precondition.** An emulator with several synced games and one game the server lacks.

**Steps.**

1. Open Home and read the emulator's card and the bottom card.
2. Open the emulator's page and read the tabs and the bottom card.
3. Open the tab "On device" and find the game.
4. Open Activity.
5. Pull down the notifications.

**Expected result.** Only the game's own card carries "Missing on server". The emulator's card on Home keeps the mark of its other games, and no bottom card, tab, Activity row or notification speaks of the missing game.

### PR-SCREEN-3 One mark says how a save stands

#### TS-SCREEN-3.1 Automated tests

**Objective.** Prove by automated tests that: A game and an emulator carry the same mark, which says how a save stands.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-029 | app | PR-SCREEN-3 | a game whose save cannot be told from its copies is not marked synced for its save states |
| TC-SCREEN-030 | app | PR-SCREEN-3.3 | an emulator's mark is the worst of its games |
| TC-SCREEN-031 | app | PR-SCREEN-3.1 | a game's card and its emulator's card never disagree on what needs the user |
| TC-SCREEN-032 | app | PR-SCREEN-3.2 | every mark has a shape and a color of its own, and is read easily on its card |
| TC-SCREEN-033 | app | PR-SCREEN-3.1 | a game played on save states alone carries a mark as well |
| TC-SCREEN-034 | pc | PR-SCREEN-3 | a mark stands before the line under the name, never on the picture |
| TC-SCREEN-035 | pc | PR-SCREEN-3.4 | an emulator not added is offered and never asks for the user |
| TC-SCREEN-036 | pc | PR-SCREEN-3 | Unlock is asked of an added emulator exactly when its saves are locked away |
| TC-SCREEN-037 | app | PR-SCREEN-3 | an emulator whose folder cannot be reached is not called synced anywhere, and is again once it is back |
| TC-SCREEN-038 | app | PR-SCREEN-3.6 | a game's card and page say where it is - the storage by an icon, the folder in words, and two of one title by their folders |

#### TS-SCREEN-3.2 By hand

**Objective.** Prove by hand, on a handheld, that: A game and an emulator carry the same mark, which says how a save stands.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-039 | manual | PR-SCREEN-3.5 | A mark is not repeated in words beside it |

**TC-SCREEN-039.** A mark is not repeated in words beside it.

**Precondition.** The app is set up with a synced game, a game whose save is moving, and a game that needs the player.

**Steps.**

1. Open Home and read the line on each emulator's card.
2. Open an emulator's page in the grid view and read the line on each game's card.
3. Switch to the list view and read each row.
4. Open a game's page and read the line beside its name.

**Expected result.** Beside each mark stand only other facts (the storage icon, the console, the day it was last saved). No card, row or page writes the mark's meaning, such as "Synced", next to the mark.

### PR-SCREEN-4 Plain words, few of them

#### TS-SCREEN-4.1 Automated tests

**Objective.** Prove by automated tests that: Text in the app is formal, short and clear, and each word means one thing everywhere.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-040 | pc | PR-SCREEN-4.2 | every button is at most two words |
| TC-SCREEN-041 | pc | PR-SCREEN-4.2 | every button in the app is at most two words |
| TC-SCREEN-042 | pc | PR-SCREEN-4 | the word core is never shown |
| TC-SCREEN-043 | pc | PR-SCREEN-4.1 | no label or button is slang |
| TC-SCREEN-044 | pc | PR-SCREEN-4.1 | nothing outside Disko's speech is worded as talk |
| TC-SCREEN-045 | pc | PR-SCREEN-4 | a page's name is never replaced by what Disko says |
| TC-SCREEN-046 | pc | PR-SCREEN-4.2 | one action has one word on every button |
| TC-SCREEN-047 | app | PR-SCREEN-4 | a choice between two devices names the other one |
| TC-SCREEN-048 | pc | PR-SCREEN-4.1 | no screen has a sentence longer than a glance, and a decision has none |
| TC-SCREEN-049 | pc | PR-SCREEN-4.2 | a game is uploaded or downloaded, never sent, and no label says your server |
| TC-SCREEN-050 | app | PR-SCREEN-4.4 | an error is said in the app's words, whatever the system calls it |
| TC-SCREEN-051 | app | PR-SCREEN-4.3 | what a press will forget or let go is said before the press that does it, and what stays is said first |

### PR-SCREEN-5 Every page has the same frame

#### TS-SCREEN-5.1 Automated tests

**Objective.** Prove by automated tests that: Every page has one frame that never moves: a slim bar on top and the content under it, with nothing fixed at the bottom.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-052 | pc | PR-SCREEN-5 | a game's page has the same parts for every game |
| TC-SCREEN-053 | pc | PR-SCREEN-5 | a decision stands above the history on a game's page |
| TC-SCREEN-054 | app | PR-SCREEN-5 | a game's history has every save and state, on this device and on the server, whoever sent it |
| TC-SCREEN-055 | app | PR-SCREEN-5.3 | a game's page shows the saves of the emulator it was opened from, and none of another emulator's |
| TC-SCREEN-056 | app | PR-SCREEN-5.3 | a game saved in another emulator as well says so in one line, and nothing of it can be restored from here |
| TC-SCREEN-057 | app | PR-SCREEN-5.3 | a game opened from an emulator's search opens that emulator's page for it |
| TC-SCREEN-058 | app | PR-SCREEN-5 | a save is called what its emulator called it, not what it was packed as |
| TC-SCREEN-059 | app | PR-SCREEN-5 | a save in a game's history is said to be from the device that sent it |
| TC-SCREEN-060 | app | PR-SCREEN-5 | a save keeps its device's name when the server drops its first copy |
| TC-SCREEN-061 | pc | PR-SCREEN-5.1 | every inner page has the one bar, with no list down the side and no second row of controls |
| TC-SCREEN-062 | app | PR-SCREEN-5 | the letters along the foot lead to the page that holds them |
| TC-SCREEN-063 | app | PR-SCREEN-5 | LB and RB go one tab to the side and stop at the last |
| TC-SCREEN-064 | app | PR-SCREEN-5 | the tabs are in the middle of the bar, and move aside before the page's name is cut |
| TC-SCREEN-065 | pc | PR-SCREEN-5 | LB and RB move between the tabs of an emulator's page, and are shown beside them |
| TC-SCREEN-066 | pc | PR-SCREEN-5.1 | the status page is one slim bar with the five sections, and pages of cards under it |
| TC-SCREEN-067 | pc | PR-SCREEN-5 | Android's own bars are hidden while the app is open |
| TC-SCREEN-068 | app | PR-SCREEN-5 | three buttons in the bar never reach RB, on any width |
| TC-SCREEN-069 | app | PR-SCREEN-5 | the status page has one tile per emulator the app can look after, those that need the user first |
| TC-SCREEN-070 | app | PR-SCREEN-5 | a card keeps its place on the home page unless it needs the user |
| TC-SCREEN-071 | app | PR-SCREEN-5 | a tile says all synced only when everything of that emulator is in sync and its folder is trusted |
| TC-SCREEN-072 | app | PR-SCREEN-5 | an emulator's page is what needs the user, then its saves, a save whose game is not on the server among them |
| TC-SCREEN-073 | app | PR-SCREEN-5 | Played is what needs the user, then the last played first, a game with only a save state among them |
| TC-SCREEN-074 | app | PR-SCREEN-5 | under a game's name stand its system and when it was last saved |
| TC-SCREEN-075 | pc | PR-SCREEN-5 | a line about a save is its game and one or two words |
| TC-SCREEN-076 | pc | PR-SCREEN-5 | what went wrong with a save is a problem, and says why without sizes or times |
| TC-SCREEN-077 | pc | PR-SCREEN-5 | games that move are told apart from saves |
| TC-SCREEN-078 | app | PR-SCREEN-5 | a save state that moved is a line of its game, and a save that arrived is said once |
| TC-SCREEN-079 | pc | PR-SCREEN-5 | a line about an emulator or the server is no game, and only a failure is a problem |
| TC-SCREEN-080 | app | PR-SCREEN-5 | Activity is by day, and the same thing on end is one line |
| TC-SCREEN-081 | app | PR-SCREEN-5 | the devices are those that sent a save, each with its last |
| TC-SCREEN-082 | app | PR-SCREEN-5 | a save state's history says which device made it, as a save's does |
| TC-SCREEN-083 | app | PR-SCREEN-5 | a memory card save on the server is never said to be RetroArch's |
| TC-SCREEN-084 | app | PR-SCREEN-5 | the five sections stay ready side by side, and only the one shown answers Back |

#### TS-SCREEN-5.2 By hand

**Objective.** Prove by hand, on a handheld, that: Every page has one frame that never moves: a slim bar on top and the content under it, with nothing fixed at the bottom.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-085 | person | PR-SCREEN-5 | walk |
| TC-SCREEN-086 | manual | PR-SCREEN-5.2 | A game is in every emulator that opens it, and a game no installed emulator opens is not shown |

**TC-SCREEN-085.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SCREEN-086.** A game is in every emulator that opens it, and a game no installed emulator opens is not shown.

**Precondition.** Two installed emulators open the same system (such as RetroArch and a standalone emulator), with a game of that system on the handheld. The games folder also holds a game of a system for which no emulator is installed.

**Steps.**

1. Open the first emulator's page and the tab "On device".
2. Open the second emulator's page and the tab "On device".
3. Search on Home for the game of the system that has no emulator.
4. Look through every emulator's "On device" tab for it.

**Expected result.** The shared game is listed in both emulators. The game that no installed emulator opens is in no list and no search result.

### PR-SCREEN-6 One look

#### TS-SCREEN-6.1 Automated tests

**Objective.** Prove by automated tests that: Every page has the same look, the same card for a game and an emulator, and one scale worked out from the screen.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-6 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-087 | pc | PR-SCREEN-6 | panels have no outline except around what the controller is on |
| TC-SCREEN-088 | pc | PR-SCREEN-6.2 | every button is flat with round corners |
| TC-SCREEN-089 | pc | PR-SCREEN-6 | a button stands out from the panel under it, in the dark theme and the light one |
| TC-SCREEN-090 | pc | PR-SCREEN-6.1 | emulators and games are drawn by the same card |
| TC-SCREEN-091 | pc | PR-SCREEN-6.1 | every page is drawn at the one scale, in the same few sizes of text |
| TC-SCREEN-092 | app | PR-SCREEN-6.1 | a card is the largest of which three rows fit, on a square and on a wide screen |
| TC-SCREEN-093 | app | PR-SCREEN-6.1 | what is round the cards is one fixed step larger than they are, and the cards keep their size and three rows |
| TC-SCREEN-094 | pc | PR-SCREEN-6 | the page behind everything is a plain color and its glow, with no lines across it |
| TC-SCREEN-095 | pc | PR-SCREEN-6.1 | every page stands on the same background, setup too, with no light of its own |

#### TS-SCREEN-6.2 By hand

**Objective.** Prove by hand, on a handheld, that: Every page has the same look, the same card for a game and an emulator, and one scale worked out from the screen.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-096 | person | PR-SCREEN-6 | walk |
| TC-SCREEN-097 | manual | PR-SCREEN-6.3 | The app is laid out for a handheld held sideways |

**TC-SCREEN-096.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at the games screen.
5. Look at the queue screen.
6. Look at the add screen.
7. Look at the settings screen.
8. Look at the folders screen.
9. Look at the about screen.
10. Look at the setup screens.
11. Look at Disko.
12. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
13. If all are right, record the walk with the check command's 'walked' option, naming all eleven screens: home, emulator, game, games, queue, add, settings, folders, about, setup, disko.

**Expected result.** Every one of the eleven screens is right in both themes and on both screen shapes. The record is written only when all eleven are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SCREEN-097.** The app is laid out for a handheld held sideways.

**Precondition.** The app is set up. Auto-rotate is on in Android.

**Steps.**

1. Hold the handheld sideways and open Home, an emulator's page, a game's page, Activity and Settings.
2. Turn the handheld upright on each of these pages.
3. Turn it sideways again.

**Expected result.** Every page is laid out for the wide side: the bar on top, the cards in rows across. Turned upright, the app keeps its sideways layout and does not rearrange or cut off its content.

### PR-SCREEN-7 A controller is enough

#### TS-SCREEN-7.1 Automated tests

**Objective.** Prove by automated tests that: Everything in the app can be reached and pressed with a controller alone.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-7 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-098 | app | PR-SCREEN-7 | Settings opens on a short page of its parts, each with one line on how it stands, and the Games page says what each tab is for |

#### TS-SCREEN-7.2 On a handheld

**Objective.** Prove on a real handheld that: Everything in the app can be reached and pressed with a controller alone.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-099 | device | PR-SCREEN-7 | s_controller |

**TC-SCREEN-099.** With a controller alone, a page opened from Settings and left again returns to the same line.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked.

**Steps.**

1. Open the app's Settings page and note what the screen shows.
2. Press D-pad down four times, one second apart, and note what the screen shows.
3. Press A, wait three seconds, and note what the screen shows.
4. Press B, wait three seconds, and note what the screen shows.

**Expected result.** The screen after the four presses differs from the screen at the top, so the highlight moved. The screen after A differs from it, so a page opened. The screen after B is exactly the screen as it was before A: the same page with the highlight on the same line.

#### TS-SCREEN-7.3 By hand

**Objective.** Prove by hand, on a handheld, that: Everything in the app can be reached and pressed with a controller alone.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-100 | manual | PR-SCREEN-7.1 | Everything in the app is reached and pressed with the controller alone, and the highlight is always visible |
| TC-SCREEN-101 | manual | PR-SCREEN-7.2 | A controller button does the same on every page, and its letter is on the control it presses |
| TC-SCREEN-102 | manual | PR-SCREEN-7.3 | A page that is come back to is as it was left |
| TC-SCREEN-103 | manual | PR-SCREEN-7.4 | Disko over an emulator answers to touch only, and the controller stays with the game |

**TC-SCREEN-100.** Everything in the app is reached and pressed with the controller alone, and the highlight is always visible.

**Precondition.** The app is set up with games, a game that needs the player, and a game to download. The screen is not touched during the test.

**Steps.**

1. With the D-pad, A, B, LB, RB, X and Y only, open Home, Activity and Settings.
2. Open an emulator, each of its tabs, Search, Sort, View and the gear.
3. Open a game's page, press "Delete" and then "Cancel" in the warning.
4. Download a game under "On server" and cancel it.
5. Open each part of Settings, the folder browser and "Set up game library", and change one setting.
6. On every page, check where the highlight is after each move.

**Expected result.** Every page, button, switch, row and card is reached and pressed without touching the screen. At every moment exactly one thing carries the highlight, and it is visible.

**TC-SCREEN-101.** A controller button does the same on every page, and its letter is on the control it presses.

**Precondition.** The app is set up; a bottom card with a button is shown on Home and on an emulator's page.

**Steps.**

1. On Home, an emulator's page, a game's page, Activity, Settings and the folder browser, press B and note what happens.
2. On the pages with tabs, press LB and RB.
3. On the pages with a bottom card, press X.
4. On Home and an emulator's page, press Y.
5. Look at Back, the ends of the tabs, the bottom card's button and Search for their letters.
6. Look at the foot of every page.

**Expected result.** B goes back one level everywhere; LB and RB go one tab to the side; X presses the bottom card's button; Y opens Search. Each of these controls shows its letter on itself, and no page has a strip of button hints.

**TC-SCREEN-102.** A page that is come back to is as it was left.

**Precondition.** An emulator with enough games that its list scrolls.

**Steps.**

1. Open the emulator's page, choose the tab "On device" and the list view.
2. Move the highlight far down the list so that it has scrolled.
3. Press A to open that game's page.
4. Press B.
5. Go to Home with B, open Settings, then go back and open the same emulator.

**Expected result.** After B from the game's page, the emulator's page shows the same tab, the same view and the same place in the list, with the highlight on the game that was opened.

**TC-SCREEN-103.** Disko over an emulator answers to touch only, and the controller stays with the game.

**Precondition.** A game is running in an emulator; Disko is at the edge; a controller is in use.

**Steps.**

1. Press every controller button and move the sticks while watching Disko.
2. Tap Disko.
3. With the bubble open, press A, B and the D-pad.
4. Tap the sync button in the bubble.
5. Tap outside the bubble.

**Expected result.** No controller button opens, moves in, answers or closes Disko; each press goes to the game. Disko opens on a tap, his button answers a tap, and a tap outside closes him.

## The project

### PR-PROJECT-1 Private things stay private

#### TS-PROJECT-1.1 Automated tests

**Objective.** Prove by automated tests that: No serial number, email address, Windows user name, token or key is ever published.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-PROJECT-1 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-001 | pc | PR-PROJECT-1.1 | a changed server copy is a conflict, and errors never contain the token |
| TC-PROJECT-002 | pc | PR-PROJECT-1.1 | nothing private is in the files that are published |

#### TS-PROJECT-1.2 By hand

**Objective.** Prove by hand, on a handheld, that: No serial number, email address, Windows user name, token or key is ever published.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-003 | manual | PR-PROJECT-1.2 | The app connects only to the user's server and to the public list of emulators, and the README says both |

**TC-PROJECT-003.** The app connects only to the user's server and to the public list of emulators, and the README says both.

**Precondition.** A network monitor on the router shows every address the handheld contacts. PixelRelay is set up. The README is open.

**Steps.**

1. Find in the README what the app connects to.
2. Clear the monitor's list.
3. Use PixelRelay for a day: sync saves, download a game, leave it running overnight.
4. Read the addresses PixelRelay contacted.

**Expected result.** The README names two connections: the user's server and the public list of emulators. The monitor shows PixelRelay contacting those two and no other address.

### PR-PROJECT-2 The game organizer never guesses

#### TS-PROJECT-2.1 Automated tests

**Objective.** Prove by automated tests that: The game organizer sorts games into RomM's folders by what is in the files, never by the rest of the name.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-PROJECT-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-004 | pc | PR-PROJECT-2.1 | the game organizer sorts a mixed pile by what is in the files |
| TC-PROJECT-005 | pc | PR-PROJECT-2.1 | the game organizer is not misled by a file's name |
| TC-PROJECT-006 | pc | PR-PROJECT-2 | the game organizer keeps the files of one game together |
| TC-PROJECT-007 | pc | PR-PROJECT-2.2 | the game organizer leaves and lists what it cannot tell or already has |
| TC-PROJECT-008 | pc | PR-PROJECT-2.4 | the game organizer knows a game that is there by its files, never by its name |
| TC-PROJECT-009 | pc | PR-PROJECT-2.3 | the game organizer asks for a yes in a few lines, however many games there are |
| TC-PROJECT-010 | pc | PR-PROJECT-2 | the game organizer says what to put right before anything moves |
| TC-PROJECT-011 | pc | PR-PROJECT-2 | the game organizer keeps a 3DS game's updates and DLC with it |
| TC-PROJECT-012 | pc | PR-PROJECT-2 | the game organizer says where RomM is once the games are there |
| TC-PROJECT-013 | pc | PR-PROJECT-2.5 | the game organizer moves nothing in a preview, and undoes a run |
| TC-PROJECT-014 | pc | PR-PROJECT-2.5 | the game organizer never undoes a copy that is the last there is |
| TC-PROJECT-015 | pc | PR-PROJECT-2 | the game organizer goes on after a copy that was cut off |
| TC-PROJECT-016 | pc | PR-PROJECT-2 | the game organizer looks through every folder that was chosen |
| TC-PROJECT-017 | pc | PR-PROJECT-2.5 | the game organizer keeps the way back when a later run moves nothing |
| TC-PROJECT-018 | pc | PR-PROJECT-2.4 | the game organizer knows a game that RomM has with its update, and one it has only some of |

#### TS-PROJECT-2.2 By hand

**Objective.** Prove by hand, on a handheld, that: The game organizer sorts games into RomM's folders by what is in the files, never by the rest of the name.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-019 | manual | PR-PROJECT-2.6 | Before it copies, the organizer says how many games the server already has and how many it will add |
| TC-PROJECT-020 | manual | PR-PROJECT-2.7 | With a handheld plugged in the helper does what the app's package says and nothing else, and says when the PC has no room |
| TC-PROJECT-021 | manual | PR-PROJECT-2.8 | With no handheld plugged in the helper asks for folders |

**TC-PROJECT-019.** Before it copies, the organizer says how many games the server already has and how many it will add.

**Precondition.** A Windows PC with RomM and the helper. A folder with twenty games, eight of which the server has already. No handheld is plugged in.

**Steps.**

1. Run the helper and choose the folder.
2. Read the plan it shows.
3. Answer no.

**Expected result.** Before anything is copied the plan says that the server already has 8 of the 20 games and that 12 will be added. After no, nothing was copied.

**TC-PROJECT-020.** With a handheld plugged in the helper does what the app's package says and nothing else, and says when the PC has no room.

**Precondition.** A handheld in Set up game library with one system chosen to upload and one to download, Move games pressed. The PC has the helper. A second run is prepared with a PC drive that has less room than the upload needs.

**Steps.**

1. Connect the handheld with the cable and run the helper.
2. Note whether it asks for folders or for what to move.
3. When it is done, compare what moved with what was chosen on the handheld.
4. Choose more to upload than the PC has room for, press Move games and run the helper again.
5. Read the helper's window.

**Expected result.** The helper reads the package and asks for no folder and no choice. Exactly the chosen games move, over the cable, in both directions, and no other file on the PC or the handheld is touched. In the second run the helper's own window says the PC has no room for what was chosen, and nothing is copied part way.

**TC-PROJECT-021.** With no handheld plugged in the helper asks for folders.

**Precondition.** A Windows PC with RomM and the helper. No handheld is connected.

**Steps.**

1. Run the helper.
2. Read what it asks first.
3. Choose a folder of games.

**Expected result.** The helper asks which folders hold the games and goes on with the folders chosen. It does not wait for a handheld.

### PR-PROJECT-3 What is promised was tested

#### TS-PROJECT-3.1 Automated tests

**Objective.** Prove by automated tests that: The README and the app promise only what was seen to work, by emulator and kind of game file.

**Precondition.** The project builds on the PC. No handheld is needed. A test case of type `server` needs a RomM server to try against.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-PROJECT-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-022 | pc | PR-PROJECT-3.3 | every test says which requirement it protects, and every requirement has its checks |
| TC-PROJECT-023 | server | PR-PROJECT-3 | pairing, a game, its saves and its save states work with a real server |
| TC-PROJECT-024 | app | PR-PROJECT-3 | pages that no screen opens any more are not in the app |

#### TS-PROJECT-3.2 By hand

**Objective.** Prove by hand, on a handheld, that: The README and the app promise only what was seen to work, by emulator and kind of game file.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-025 | manual | PR-PROJECT-3.1 | The README and the app promise only what was seen to work, by emulator and kind of game file |
| TC-PROJECT-026 | manual | PR-PROJECT-3.2 | A new version of RomM is tried with the helper before users meet it |

**TC-PROJECT-025.** The README and the app promise only what was seen to work, by emulator and kind of game file.

**Precondition.** The release build is on two handhelds. The README is open. The results of the device checks for this build are at hand.

**Steps.**

1. List every emulator and kind of game file the README names as working.
2. List the game files each emulator's page in the app names.
3. For each pair of emulator and kind of game file, find the passed device check for this build.
4. For one pair taken at random, save on one handheld and open the save on the other.

**Expected result.** Every emulator and kind of game file promised in the README or the app has a passed check on this build, and neither promises one that has none. The pair tried by hand syncs both ways.

**TC-PROJECT-026.** A new version of RomM is tried with the helper before users meet it.

**Precondition.** A new version of RomM is out. A Windows PC with no server, and a handheld with the current release of PixelRelay newly installed.

**Steps.**

1. Set up the server on the PC with the helper, so that it installs the new version of RomM.
2. Connect the handheld in setup's Server step with the code.
3. Move one game with Set up game library.
4. Play, save and leave; check the save and a save state on the server.
5. Change the save on a second device and check that it arrives.

**Expected result.** With the new version of RomM the helper installs the server, the code is approved, the game moves, and saves and save states go both ways. Any failure is recorded before the version is named as supported.

## The screens

One suite per page of the UXR guide. A test case covers one part of the page: the statements under one heading, with their figures.

### For every page

#### TS-UX-ALL.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-ALL-01 | manual | UX-ALL-01 to UX-ALL-05, UX-ALL-53 to UX-ALL-54 | The frame |
| TC-UX-ALL-02 | manual | UX-ALL-06 to UX-ALL-11 | Scrolling |
| TC-UX-ALL-03 | manual | UX-ALL-12 to UX-ALL-25 | The highlight and the controller |
| TC-UX-ALL-04 | manual | UX-ALL-26 to UX-ALL-29 | Movement |
| TC-UX-ALL-05 | manual | UX-ALL-30 to UX-ALL-33, UX-ALL-52 | States and marks |
| TC-UX-ALL-06 | manual | UX-ALL-34 to UX-ALL-37 | The bottom card |
| TC-UX-ALL-07 | manual | UX-ALL-38 to UX-ALL-40 | Warnings and pop-ups |
| TC-UX-ALL-08 | manual | UX-ALL-41 to UX-ALL-46 | Words |
| TC-UX-ALL-09 | manual | UX-ALL-47 to UX-ALL-51 | Sound, vibration, screen sizes |

### Home

#### TS-UX-HOME.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-HOME-01 | manual | UX-HOME-01 to UX-HOME-07 | What is on it, grid view |
| TC-UX-HOME-02 | manual | UX-HOME-08 to UX-HOME-11 | Carousel view |
| TC-UX-HOME-03 | manual | UX-HOME-12 to UX-HOME-13 | Scrolling |
| TC-UX-HOME-04 | manual | UX-HOME-14 to UX-HOME-17 | What a press does |
| TC-UX-HOME-05 | manual | UX-HOME-18 to UX-HOME-26 | The bottom card on Home |
| TC-UX-HOME-06 | manual | UX-HOME-27 to UX-HOME-30 | What is not on Home |
| TC-UX-HOME-07 | manual | UX-HOME-31 to UX-HOME-34 | Empty and first moments |
| TC-UX-HOME-08 | manual | UX-HOME-35 to UX-HOME-40 | Search |
| TC-UX-HOME-09 | manual | UX-HOME-41 to UX-HOME-42 | An emulator whose sync is switched off |

### An emulator's page

#### TS-UX-EMU.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-EMU-01 | manual | UX-EMU-01 to UX-EMU-08 | What is on it |
| TC-UX-EMU-02 | manual | UX-EMU-09 to UX-EMU-13 | Grid view |
| TC-UX-EMU-03 | manual | UX-EMU-14 to UX-EMU-17 | List view |
| TC-UX-EMU-04 | manual | UX-EMU-18 to UX-EMU-28 | The On server tab |
| TC-UX-EMU-05 | manual | UX-EMU-29 to UX-EMU-31 | Scrolling |
| TC-UX-EMU-06 | manual | UX-EMU-32 to UX-EMU-48 | What a press does |
| TC-UX-EMU-07 | manual | UX-EMU-49 to UX-EMU-56, UX-EMU-80 to UX-EMU-82 | The bottom card on this page |
| TC-UX-EMU-08 | manual | UX-EMU-57 to UX-EMU-65, UX-EMU-83, UX-EMU-86 to UX-EMU-88, UX-EMU-84 to UX-EMU-85, UX-EMU-89 | States and marks |
| TC-UX-EMU-09 | manual | UX-EMU-66 to UX-EMU-69 | Warnings |
| TC-UX-EMU-10 | manual | UX-EMU-70 to UX-EMU-74 | What is not on this page |
| TC-UX-EMU-11 | manual | UX-EMU-75 to UX-EMU-79 | Empty and first moments |

### A game's page

#### TS-UX-GAME.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-GAME-01 | manual | UX-GAME-01 to UX-GAME-14 | What is on it |
| TC-UX-GAME-02 | manual | UX-GAME-15 to UX-GAME-16 | Scrolling |
| TC-UX-GAME-03 | manual | UX-GAME-17 to UX-GAME-27 | What a press does |
| TC-UX-GAME-04 | manual | UX-GAME-28 to UX-GAME-40 | The bottom card on this page |
| TC-UX-GAME-05 | manual | UX-GAME-41 to UX-GAME-44, UX-GAME-56 to UX-GAME-57 | States and marks |
| TC-UX-GAME-06 | manual | UX-GAME-45 to UX-GAME-47, UX-GAME-58 to UX-GAME-59 | Warnings |
| TC-UX-GAME-07 | manual | UX-GAME-48 to UX-GAME-52 | What is not on this page |
| TC-UX-GAME-08 | manual | UX-GAME-53 to UX-GAME-55 | Empty and first moments |

### An emulator's settings

#### TS-UX-ESET.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-ESET-01 | manual | UX-ESET-01 to UX-ESET-10 | What is on it |
| TC-UX-ESET-02 | manual | UX-ESET-11 to UX-ESET-12, UX-ESET-56, UX-ESET-13 | RetroArch |
| TC-UX-ESET-03 | manual | UX-ESET-14 to UX-ESET-25 | The states of a folder row |
| TC-UX-ESET-04 | manual | UX-ESET-26 | Scrolling |
| TC-UX-ESET-05 | manual | UX-ESET-27 to UX-ESET-36 | What a press does |
| TC-UX-ESET-06 | manual | UX-ESET-37 to UX-ESET-41 | The bottom card on this page |
| TC-UX-ESET-07 | manual | UX-ESET-42 to UX-ESET-45 | How the state shows at the other levels |
| TC-UX-ESET-08 | manual | UX-ESET-46 | Warnings |
| TC-UX-ESET-09 | manual | UX-ESET-47 to UX-ESET-51 | What is not on this page |
| TC-UX-ESET-10 | manual | UX-ESET-52 to UX-ESET-55 | Empty and first moments |

### The folder browser

#### TS-UX-BROW.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-BROW-01 | manual | UX-BROW-01 to UX-BROW-06, UX-BROW-51, UX-BROW-50, UX-BROW-52 | What is on it |
| TC-UX-BROW-02 | manual | UX-BROW-07 to UX-BROW-12 | The places to start from |
| TC-UX-BROW-03 | manual | UX-BROW-13 to UX-BROW-19 | Inside a folder |
| TC-UX-BROW-04 | manual | UX-BROW-20 to UX-BROW-21 | Scrolling |
| TC-UX-BROW-05 | manual | UX-BROW-22 to UX-BROW-30, UX-BROW-53 to UX-BROW-54, UX-BROW-31 | What a press does |
| TC-UX-BROW-06 | manual | UX-BROW-32 to UX-BROW-38 | The bottom card on this page |
| TC-UX-BROW-07 | manual | UX-BROW-39 to UX-BROW-42 | States and marks |
| TC-UX-BROW-08 | manual | UX-BROW-43 to UX-BROW-44 | Warnings |
| TC-UX-BROW-09 | manual | UX-BROW-45 to UX-BROW-47 | What is not on this page |
| TC-UX-BROW-10 | manual | UX-BROW-48 to UX-BROW-49 | Empty and first moments |

### Activity

#### TS-UX-ACT.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-ACT-01 | manual | UX-ACT-01 to UX-ACT-10 | What is on it |
| TC-UX-ACT-02 | manual | UX-ACT-11 to UX-ACT-21 | The kinds of row and their words |
| TC-UX-ACT-03 | manual | UX-ACT-22 to UX-ACT-25 | The four choices |
| TC-UX-ACT-04 | manual | UX-ACT-26 to UX-ACT-28 | Scrolling |
| TC-UX-ACT-05 | manual | UX-ACT-29 to UX-ACT-35 | What a press does |
| TC-UX-ACT-06 | manual | UX-ACT-36 to UX-ACT-39 | Problems and what needs the player |
| TC-UX-ACT-07 | manual | UX-ACT-40 to UX-ACT-41 | What is not on Activity |
| TC-UX-ACT-08 | manual | UX-ACT-42 to UX-ACT-44 | Empty and first moments |

### Settings

#### TS-UX-SET.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SET-01 | manual | UX-SET-01 to UX-SET-06 | What is on it |
| TC-UX-SET-02 | manual | UX-SET-07 to UX-SET-10 | Inside a part |
| TC-UX-SET-03 | manual | UX-SET-11 to UX-SET-12, UX-SET-56, UX-SET-13 to UX-SET-17 | Emulators |
| TC-UX-SET-04 | manual | UX-SET-18 to UX-SET-21 | Server |
| TC-UX-SET-05 | manual | UX-SET-22 to UX-SET-23, UX-SET-57 to UX-SET-58, UX-SET-55 | Games |
| TC-UX-SET-06 | manual | UX-SET-24 to UX-SET-25 | Appearance |
| TC-UX-SET-07 | manual | UX-SET-26 to UX-SET-29 | Permissions |
| TC-UX-SET-08 | manual | UX-SET-30 to UX-SET-34, UX-SET-59 to UX-SET-61 | More |
| TC-UX-SET-09 | manual | UX-SET-64 to UX-SET-72 | Developer tools |
| TC-UX-SET-10 | manual | UX-SET-35 to UX-SET-41, UX-SET-62 | Warnings |
| TC-UX-SET-11 | manual | UX-SET-42 | Scrolling |
| TC-UX-SET-12 | manual | UX-SET-43 to UX-SET-50 | What a press does |
| TC-UX-SET-13 | manual | UX-SET-51 to UX-SET-52 | What needs the player |
| TC-UX-SET-14 | manual | UX-SET-53, UX-SET-63, UX-SET-54 | Empty and first moments |

### Disko in a game

#### TS-UX-DGAME.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-DGAME-01 | manual | UX-DGAME-01 to UX-DGAME-03 | Where he is |
| TC-UX-DGAME-02 | manual | UX-DGAME-04 to UX-DGAME-05 | The bubble |
| TC-UX-DGAME-03 | manual | UX-DGAME-06 to UX-DGAME-11, UX-DGAME-44 to UX-DGAME-45 | The status form |
| TC-UX-DGAME-04 | manual | UX-DGAME-47 | The status form, not synced |
| TC-UX-DGAME-05 | manual | UX-DGAME-12 to UX-DGAME-22 | The action form |
| TC-UX-DGAME-06 | manual | UX-DGAME-23 to UX-DGAME-25 | The Sync button |
| TC-UX-DGAME-07 | manual | UX-DGAME-26 to UX-DGAME-33 | When a thing appears and when it goes |
| TC-UX-DGAME-08 | manual | UX-DGAME-34 to UX-DGAME-38 | What a press does |
| TC-UX-DGAME-09 | manual | UX-DGAME-39 to UX-DGAME-41 | What is not there |
| TC-UX-DGAME-10 | manual | UX-DGAME-42 to UX-DGAME-43, UX-DGAME-46 | Empty and first moments |

### Disko in an emulator

#### TS-UX-DEMU.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-DEMU-01 | manual | UX-DEMU-01 to UX-DEMU-09 | His looks at rest |
| TC-UX-DEMU-02 | manual | UX-DEMU-10 to UX-DEMU-15 | At the edge |
| TC-UX-DEMU-03 | manual | UX-DEMU-16 to UX-DEMU-18 | The two forms and the one size |
| TC-UX-DEMU-04 | manual | UX-DEMU-19 to UX-DEMU-26, UX-DEMU-65 | The emulator open, no game yet |
| TC-UX-DEMU-05 | manual | UX-DEMU-27 to UX-DEMU-38, UX-DEMU-66, UX-DEMU-68 | When a save needs the player |
| TC-UX-DEMU-06 | manual | UX-DEMU-39 to UX-DEMU-49, UX-DEMU-67 | When the emulator itself needs the player |
| TC-UX-DEMU-07 | manual | UX-DEMU-50 to UX-DEMU-54 | The Sync button |
| TC-UX-DEMU-08 | manual | UX-DEMU-55 to UX-DEMU-59 | What a press does |
| TC-UX-DEMU-09 | manual | UX-DEMU-60 to UX-DEMU-62 | What is not there |
| TC-UX-DEMU-10 | manual | UX-DEMU-63 to UX-DEMU-64 | Where Disko cannot show |

### Notifications outside the app

#### TS-UX-NOTE.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-NOTE-01 | manual | UX-NOTE-01 to UX-NOTE-06, UX-NOTE-17 | What the app shows outside itself |
| TC-UX-NOTE-02 | manual | UX-NOTE-07 to UX-NOTE-09, UX-NOTE-18 | What a press does |
| TC-UX-NOTE-03 | manual | UX-NOTE-10 to UX-NOTE-16, UX-NOTE-19 to UX-NOTE-20 | Words, and when a thing appears and goes |

### Setup: every step

#### TS-UX-SUP.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SUP-01 | manual | UX-SUP-01 to UX-SUP-05 | The steps |
| TC-UX-SUP-02 | manual | UX-SUP-06 to UX-SUP-16 | The layout |
| TC-UX-SUP-03 | manual | UX-SUP-17 to UX-SUP-21 | The buttons at the foot |
| TC-UX-SUP-04 | manual | UX-SUP-22 to UX-SUP-25 | A page never moves by itself |
| TC-UX-SUP-05 | manual | UX-SUP-26 to UX-SUP-33 | The controller in setup |
| TC-UX-SUP-06 | manual | UX-SUP-34 to UX-SUP-37 | Memory |
| TC-UX-SUP-07 | manual | UX-SUP-38 to UX-SUP-43 | Disko in setup |
| TC-UX-SUP-08 | manual | UX-SUP-44 to UX-SUP-47 | What is not in setup |

### Setup: Welcome

#### TS-UX-SWEL.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SWEL-01 | manual | UX-SWEL-01 to UX-SWEL-07 | What is on it |
| TC-UX-SWEL-02 | manual | UX-SWEL-08 to UX-SWEL-09 | The main button |
| TC-UX-SWEL-03 | manual | UX-SWEL-10 to UX-SWEL-12 | What a press does |
| TC-UX-SWEL-04 | manual | UX-SWEL-13 to UX-SWEL-15 | What it hands on, and what is not on it |

### Setup: Access

#### TS-UX-SACC.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SACC-01 | manual | UX-SACC-01 to UX-SACC-08 | What is on it |
| TC-UX-SACC-02 | manual | UX-SACC-09 to UX-SACC-11 | The states of a row |
| TC-UX-SACC-03 | manual | UX-SACC-12 to UX-SACC-18 | What Disko says |
| TC-UX-SACC-04 | manual | UX-SACC-19 to UX-SACC-23 | What a press does |
| TC-UX-SACC-05 | manual | UX-SACC-24 to UX-SACC-28 | The main button |
| TC-UX-SACC-06 | manual | UX-SACC-29 to UX-SACC-35 | What it hands on, memory, and what is not on it |

### Setup: Server

#### TS-UX-SSRV.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SSRV-01 | manual | UX-SSRV-01 to UX-SSRV-07 | The first page (drawing 3.1) |
| TC-UX-SSRV-02 | manual | UX-SSRV-08 to UX-SSRV-11 | A server is found (drawing 3.2) |
| TC-UX-SSRV-03 | manual | UX-SSRV-12 to UX-SSRV-14, UX-SSRV-56 | No server, several servers, a server with no account (drawings 3.10 to 3.12) |
| TC-UX-SSRV-04 | manual | UX-SSRV-15 to UX-SSRV-17, UX-SSRV-55 | I have a server: typing the address |
| TC-UX-SSRV-05 | manual | UX-SSRV-18 to UX-SSRV-26, UX-SSRV-57 | Connect, the code, connected (drawing 3.2) |
| TC-UX-SSRV-06 | manual | UX-SSRV-27 to UX-SSRV-28 | The main button |
| TC-UX-SSRV-07 | manual | UX-SSRV-29 to UX-SSRV-49 | I need a server: the helper's page (drawings 3.3 to 3.6) |
| TC-UX-SSRV-08 | manual | UX-SSRV-50 to UX-SSRV-54 | What it hands on, memory, and what is not on it |

### Setup: Set up game library

#### TS-UX-SLIB.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SLIB-01 | manual | UX-SLIB-01 to UX-SLIB-04 | The step as a whole |
| TC-UX-SLIB-02 | manual | UX-SLIB-05 to UX-SLIB-08 | Reading the games (drawing 4.1) |
| TC-UX-SLIB-03 | manual | UX-SLIB-09 to UX-SLIB-13 | No games found (drawing 4.2) |
| TC-UX-SLIB-04 | manual | UX-SLIB-14 to UX-SLIB-16 | A folder whose console is not known (drawing 4.3) |
| TC-UX-SLIB-05 | manual | UX-SLIB-17 to UX-SLIB-19 | Comparing with the server (drawing 4.4) |
| TC-UX-SLIB-06 | manual | UX-SLIB-20 to UX-SLIB-27 | Where the games stand (drawing 4.5) |
| TC-UX-SLIB-07 | manual | UX-SLIB-28 to UX-SLIB-38 | Choosing what moves (drawings 4.6 and 4.7) |
| TC-UX-SLIB-08 | manual | UX-SLIB-39 to UX-SLIB-41 | With something chosen (drawing 4.8) |
| TC-UX-SLIB-09 | manual | UX-SLIB-42 to UX-SLIB-50 | Move games: the helper's page (drawing 4.9) |
| TC-UX-SLIB-10 | manual | UX-SLIB-51 to UX-SLIB-61 | While the games move, and after (drawings 4.10 to 4.12) |
| TC-UX-SLIB-11 | manual | UX-SLIB-71 to UX-SLIB-72 | Back at the rows after a stop (drawing 4.16) |
| TC-UX-SLIB-12 | manual | UX-SLIB-62 to UX-SLIB-63, UX-SLIB-73 | The same page from Settings |
| TC-UX-SLIB-13 | manual | UX-SLIB-64 to UX-SLIB-70 | What it hands on, memory, and what is not on it |

### Setup: Appearance

#### TS-UX-SAPP.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SAPP-01 | manual | UX-SAPP-01 to UX-SAPP-05 | What is on it |
| TC-UX-SAPP-02 | manual | UX-SAPP-06 to UX-SAPP-10 | What a press does |
| TC-UX-SAPP-03 | manual | UX-SAPP-11 to UX-SAPP-13 | The main button |
| TC-UX-SAPP-04 | manual | UX-SAPP-14 to UX-SAPP-16 | What it hands on, and what is not on it |

### Setup: Your saves

#### TS-UX-SSAV.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-SSAV-01 | manual | UX-SSAV-01 to UX-SSAV-04 | What is on it |
| TC-UX-SSAV-02 | manual | UX-SSAV-05 to UX-SSAV-08 | It opens (drawing 6.1) |
| TC-UX-SSAV-03 | manual | UX-SSAV-09 to UX-SSAV-13 | After Sync is pressed (drawing 6.2) |
| TC-UX-SSAV-04 | manual | UX-SSAV-14 to UX-SSAV-19 | Ended, with emulators locked (drawing 6.3) |
| TC-UX-SSAV-05 | manual | UX-SSAV-20 to UX-SSAV-23 | Ended, with nothing locked (drawing 6.4) |
| TC-UX-SSAV-06 | manual | UX-SSAV-24 to UX-SSAV-26 | What a press does |
| TC-UX-SSAV-07 | manual | UX-SSAV-27 to UX-SSAV-32 | What it hands on, memory, and what is not on it |

### The Unlock page

#### TS-UX-UNL.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-UNL-01 | manual | UX-UNL-01 to UX-UNL-08 | What is on it |
| TC-UX-UNL-02 | manual | UX-UNL-09 to UX-UNL-14, UX-UNL-29 | The states of a row |
| TC-UX-UNL-03 | manual | UX-UNL-15 to UX-UNL-20, UX-UNL-30 | What a press does |
| TC-UX-UNL-04 | manual | UX-UNL-21 to UX-UNL-22 | What Disko says |
| TC-UX-UNL-05 | manual | UX-UNL-23 to UX-UNL-26, UX-UNL-31 | Where it opens from, and what it hands on |
| TC-UX-UNL-06 | manual | UX-UNL-27 to UX-UNL-28 | What is not on it |

### When a card is made

#### TS-UX-CARD.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-CARD-01 | manual | UX-CARD-01 to UX-CARD-02 | What makes a card |
| TC-UX-CARD-02 | manual | UX-CARD-03 to UX-CARD-09 | What starts a check, and where the player is then |
| TC-UX-CARD-03 | manual | UX-CARD-10 to UX-CARD-16 | Each card: when it is made, and where the player meets it first |
| TC-UX-CARD-04 | manual | UX-CARD-17 to UX-CARD-21 | What follows for every page |
