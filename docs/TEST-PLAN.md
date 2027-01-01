# PixelRelay test register

## How this register is used

[REQUIREMENTS.md](REQUIREMENTS.md) says what the app has to do, and the UXR guide says what
each screen shows. This register holds the test cases that prove both. A test case belongs to a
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
| TC-SETUP-003 | app | PR-SETUP-1.11 | setup's last step gives each emulator the mark Home gives it - synced, waiting for its first save, or locked |
| TC-SETUP-007 | pc | PR-SETUP-1 | a plan says what would be sent and fetched, and does neither |
| TC-SETUP-008 | pc | PR-SETUP-1 | a plan shows a save that would arrive for a game not saved here, without creating it |
| TC-SETUP-009 | pc | PR-SETUP-1 | a plan shows a conflict without recording it |
| TC-SETUP-010 | pc | PR-SETUP-1 | a plan shows a save that was changed a moment ago too |
| TC-SETUP-011 | pc | PR-SETUP-1.2 | pairing asks only for the scopes a backup needs and builds the approval address |
| TC-SETUP-012 | pc | PR-SETUP-1.2 | polling reports waiting, refusal, expiry and approval |
| TC-SETUP-601 | app | PR-SETUP-1.15 | setup begins at Welcome, and an app that lost its file access or its server opens at the step that gives it back |
| TC-SETUP-603 | app | PR-SETUP-1.8 | on Access the highlight starts on the first open row, moves on as a row ticks itself, and Next lights up with the two required rows |
| TC-SETUP-604 | app | PR-SETUP-1.7 | the server step says how its search stands, lists the servers found newest first, and its Next is dim until a server is connected |
| TC-SETUP-605 | app | PR-SETUP-1.2 | the code is approved in the browser, and a code that was refused or ran out has its own row with Try again |
| TC-SETUP-606 | app | PR-SETUP-1.15 | the game library step shows what is known at once, and reads and compares again only when a folder or the server has changed |
| TC-SETUP-607 | app | PR-SETUP-1.15 | setup remembers - what a step found or settled is kept above the steps, and no step searches or syncs again on the way back |
| TC-SETUP-609 | app | PR-SETUP-1.13 | the last step starts nothing by itself - it shows the emulators found with no marks, and Sync is pressed by the player |
| TC-SETUP-610 | app | PR-SETUP-1.11 | the last step ends with what is true - saves synced, emulators locked with one Unlock for all, or a save that waits for Home |
| TC-SETUP-1000 | pc | PR-SETUP-1.2 | a pairing code is asked for without a token, and what the server leaves out takes the usual values |
| TC-SETUP-1001 | pc | PR-SETUP-1.2 | a server too old to pair a device answers that it has no such page, and that is an error with its number |
| TC-SETUP-1002 | pc | PR-SETUP-1.2 | an approved code gives the token, the device and what it may do, and an answer the app does not know is an error |
| TC-SETUP-1004 | app | PR-SETUP-1.2 | an address is a server only when it answers as RomM does and names its version |
| TC-SETUP-1006 | app | PR-SETUP-1.2 | an address where nothing answers, or nothing answers in time, is no server and is given up on |
| TC-SETUP-1007 | app | PR-SETUP-1.2 | RomM before 5_5 is too old, by its numbers and not by how they are written |
| TC-SETUP-1008 | app | PR-SETUP-1.2 | of the servers found the newest is first, by its numbers, in the same order whichever answered first |
| TC-SETUP-1013 | app | PR-SETUP-1.2 | an address typed without what stands before it is asked whether it is RomM, and then for a code |
| TC-SETUP-1014 | app | PR-SETUP-1.2 | this handheld's own address is not the server's, and nothing is asked of it |
| TC-SETUP-1015 | app | PR-SETUP-1.2 | an address where no RomM answers is said to be not found, and no code is asked for |
| TC-SETUP-1016 | app | PR-SETUP-1.2 | a server that is too old is said with its version and what is needed, and no code is asked for |
| TC-SETUP-1018 | app | PR-SETUP-1.2 | a server that does not start the approval is said in the app's own words, and can be asked again |
| TC-SETUP-1019 | app | PR-SETUP-1.2 | the code is asked about as often as the server said, and once it is approved this device is connected |
| TC-SETUP-1020 | app | PR-SETUP-1.2 | told to slow down, the app asks five seconds later each time from then on |
| TC-SETUP-1021 | app | PR-SETUP-1.2 | a code that was refused or ran out is taken off the page and said, and no new one is asked for |
| TC-SETUP-1022 | app | PR-SETUP-1.5 | a new code is asked for only when it is pressed for, of the server the last one was for |
| TC-SETUP-1023 | app | PR-SETUP-1.2 | the server gone in the middle of the wait is said, the wait goes on, and it is no longer said once the server answers |
| TC-SETUP-1024 | app | PR-SETUP-1.2 | one search of the network lists every server once, and a second is not started while the first goes on |
| TC-SETUP-1025 | app | PR-SETUP-1.2 | a search that finds nothing ends, and the page knows it was looked |
| TC-SETUP-1028 | app | PR-SETUP-1.2 | while a code is shown or an address is being asked, the search stands still |
| TC-SETUP-1032 | app | PR-SETUP-1.12 | the last step shows nothing to settle there but Unlock, and a save that needs a decision is left for the home page |
| TC-SETUP-1033 | app | PR-SETUP-1.16 | setup is finished whether or not Unlock was done |
| TC-SETUP-1100 | app | PR-SETUP-1.8 | Permissions has its five rows, each with what it is for and Allow, and the red mark only on what sync cannot do without |
| TC-SETUP-1101 | app | PR-SETUP-1 | with no server connected the bottom card shows Server and Not connected with the red mark, then Not synced and Connect your server, and Connect |
| TC-SETUP-1102 | app | PR-SETUP-1 | with no server connected, X or a tap on the card's Connect and A on the row's Connect all open the server step |
| TC-SETUP-1103 | app | PR-SETUP-1.8 | Allow on each permission opens Android's own screen for it, and one that was allowed says so in its place |
| TC-SETUP-1104 | app | PR-SETUP-1.15 | Open on Setup runs setup again, and nothing is erased |
| TC-SETUP-1712 | app | PR-SETUP-1 | the six steps of setup can be read and pressed in both shapes |
| TC-SETUP-2050 | app | PR-SETUP-1 | on Welcome the three pictures stand equally far apart, each label under the middle of its own, on the nearly square screen |
| TC-SETUP-2051 | app | PR-SETUP-1 | on Welcome the three pictures stand equally far apart, each label under the middle of its own, on the wide screen |
| TC-SETUP-1713 | app | PR-SETUP-1.2 | the code to approve is shown whole on the nearly square screen |
| TC-SETUP-1714 | app | PR-SETUP-1.2 | the code to approve is shown whole on the wide screen |
| TC-SETUP-2080 | app | PR-SETUP-1.18 | the page of the code is whole on both screens, in both themes, in setup and from Settings, also with larger text and without the server |
| TC-SETUP-2081 | app | PR-SETUP-1.18 | the QR code read back from the page is the address Open here opens, on both screens and in both themes, large and with a white margin |
| TC-SETUP-2082 | app | PR-SETUP-1.18 | a code that was refused or ran out has its own row with Try again, and no QR code |
| TC-SETUP-2052 | app | PR-SETUP-1.2 | the first server page goes on searching for as long as it is open, says so, and shows a server that is switched on later |
| TC-SETUP-2061 | app | PR-SETUP-1.2 | nothing is searched for while another app is in front, and the search goes on when the page is come back to |
| TC-SETUP-2063 | app | PR-SETUP-1.2 | with Wi-Fi off the server step says to turn it on, and searches once it is |
| TC-SETUP-2053 | app | PR-SETUP-1.2 | closing the keyboard keeps the address that was typed and its field, with the highlight on Connect, and an empty field leads back to the two cards |
| TC-SETUP-1716 | app | PR-SETUP-1.4 | of several folders the one the player picks is the games folder, and back from the next page it is ticked still |
| TC-SETUP-2069 | app | PR-GAME-1.9 | with none found Browse picks one, and a folder above the games folder leads to the one inside |
| TC-SETUP-2070 | app | PR-SETUP-1.4 | the only folder found is confirmed with Next |
| TC-SETUP-2071 | app | PR-SETUP-1.4 | every state of the page is whole on both screens, also with a path on two lines |
| TC-SETUP-2072 | app | PR-GAME-1.9 | with several games folders in the picked one all are listed, and the player says which |
| TC-SETUP-2073 | app | PR-SETUP-1.4, PR-GAME-1.1 | in the first setup the folder picked is the only one, and the others are found once setup is done |
| TC-SETUP-2074 | app | PR-SETUP-1.4 | setup run again on a device with several folders keeps them all, whichever is picked |
| TC-SETUP-2075 | app | PR-GAME-1.11 | another folder picked in setup while games come down takes them all, and nothing of them stays in the one before |
| TC-SETUP-2076 | app | PR-SETUP-1.4, PR-SETUP-5 | another server connected in setup and another folder picked keep the folders the device had, by whichever build it was set up |
| TC-SETUP-2079 | app | PR-SETUP-1.4 | on a device that was set up a folder that was only passed on the page does not stay in the list, and the main one of before does |
| TC-SETUP-2085 | app | PR-SETUP-1.4 | the button B leaves the page as Back does - the folder picked before it stays in the list of a device that was set up |
| TC-SETUP-2086 | app | PR-SETUP-1.4 | a folder picked while games come down or the helper moves some stays in the list, whatever is picked after it |
| TC-SETUP-2078 | app | PR-SETUP-1.4 | a folder picked with Browse takes the row of the one picked with Browse before, and Rescan keeps the row of the one that is ticked |
| TC-SETUP-1717 | app | PR-SETUP-1.5 | Access stays on the screen once everything is allowed, and Next lights up |
| TC-SETUP-1718 | app | PR-SETUP-1.5 | the server step stays on the screen once the code is approved, and Next lights up |
| TC-SETUP-1719 | app | PR-SETUP-1.5 | the page for a player without a server stays on the screen once the new server is found, and Continue lights up |
| TC-SETUP-2054 | app | PR-SETUP-4.7 | Continue on the page for a player without a server goes on to the code of the server that was found |
| TC-SETUP-2060 | app | PR-SETUP-4.7 | Continue leads to the list where the network has an old server and the new one still waits for its account |
| TC-SETUP-2062 | app | PR-SETUP-4.7 | a server that cannot be connected from the page for a player without one is not called found |
| TC-SETUP-1720 | app | PR-SETUP-1.5 | Set up game library stays on the screen once the ticked console is downloaded, and Next is there to press |
| TC-SETUP-1721 | app | PR-SETUP-1.5 | the last step stays on the screen once the first sync is over, and Done lights up |
| TC-SETUP-1722 | app | PR-SETUP-1.5 | the Unlock page stays on the screen once Unlock is done, and Done lights up |
| TC-SETUP-1207 | app | PR-SETUP-1.15 | a code being approved is still there after Android has closed the app, until it runs out or ends |
| TC-SETUP-1723 | app | PR-SETUP-1.13 | while setup is open nothing goes up before its Sync is pressed, also when it is run again with another server, and a device that was synced goes on |
| TC-SETUP-1724 | app | PR-SETUP-1.14 | Setup opened again is a page and not a state of the app - sync goes on, B leads back, and closed there the app opens on Home |
| TC-SETUP-1725 | app | PR-SETUP-1.13 | another server connected in setup waits for Sync there, one connected from Settings does not, and nothing else in the app undoes setup |
| TC-SETUP-2027 | app | PR-SETUP-1.11 | setup counts the saves that were passed over, and by themselves the games here that the server lacks |
| TC-SETUP-2028 | app | PR-SETUP-1.11 | where saves were passed over, the last step does not say that all is set |
| TC-SETUP-2058 | app | PR-SETUP-1.11 | where the server lacks games of this handheld, the last step names them and offers the helper, and never says that all is set |
| TC-SETUP-2059 | app | PR-SETUP-1.11 | the last step names the games the server lacks, Use helper leads to the helper and back, and once they are there Sync ends it with all set |
| TC-SETUP-2077 | app | PR-SETUP-1.11 | a game the server has under another name is recognized after the sync without a second Sync, and one copied there afterward brings Sync back |

#### TS-SETUP-1.2 By hand

**Objective.** Prove by hand, on a handheld, that: Setup asks for access, the server and the game library, in that order, and its last step states what is ready for each emulator found.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-013 | person | PR-SETUP-1 | walk |
| TC-SETUP-014 | manual | PR-SETUP-1.1 | Setup asks for access, then the server, then the game library, in that order |
| TC-SETUP-015 | manual | PR-SETUP-1.3 | A player who needs a server gets PixelRelay Helper from the app and copies it to the PC |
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
| TC-SETUP-2083 | manual | PR-SETUP-1.18 | A phone scans the QR code from the handheld's screen, and the handheld is approved with no password typed on it |

**TC-SETUP-013.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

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

**TC-SETUP-015.** A player who needs a server gets PixelRelay Helper from the app and copies it to the PC.

**Precondition.** PixelRelay is newly installed. No RomM server exists. A Windows PC and a USB cable are at hand. The handheld has internet.

**Steps.**

1. Go through setup to the Server step.
2. Press Set up on the card I NEED A SERVER.
3. Wait until the card PixelRelay Helper says "Internal storage › PixelRelay" with a green tick.
4. Read the four numbered steps and follow them.
5. Go back to the first page of the step and look for any other way to set up a server.

**Expected result.** The four steps are enough: the handheld is there on the PC, the file is in the folder that was named, and "Set up server" is where step 4 says. The server is installed that way. The Server step offers no second way to set up a server (no link to a website, no installer inside the app).

**TC-SETUP-016.** No setup page moves on by itself: a button lights up and the player presses it.

**Precondition.** PixelRelay is newly installed and never set up. A RomM server runs on the same network.

**Steps.**

1. Go through setup to the Server step and press Connect on the server found.
2. Approve the code on the server's page in the browser and return to the app.
3. Do not press anything for one minute.
4. Press Next. On Games folder, wait until the search has ended and do not press anything for one minute. Pick the folder and go on.
5. On Set up game library, wait until reading and comparing have ended and do not press anything for one minute.
6. Go on to Your saves, press Sync, wait until the sync has ended and do not press anything for one minute.

**Expected result.** Each time the page stays where it is. On Server the row says Connected and Next lights up; on Games folder the folders appear; on Set up game library the rows appear, and Skip and Use helper are lit; on Your saves the strip says the result and Done is lit. The next page opens only when the button is pressed.

**TC-SETUP-017.** Setup does not finish without a server.

**Precondition.** PixelRelay is newly installed. No server is connected and none is on the network.

**Steps.**

1. Go through setup to the Server step.
2. Wait a minute. The strip says "Searching the network" all the time.
3. Try to press Next with A and by tap.
4. Type an address where nothing answers and press Connect.
5. Try to press Next again.

**Expected result.** Next stays dim and cannot be pressed. Under the field stands Server not found. No later step and no Home page can be reached from setup while no server is connected.

**TC-SETUP-018.** The game library step states where the games stand and moves only what the player chooses.

**Precondition.** Setup is at Set up game library. The handheld has games the server lacks, and the server has games the handheld lacks. Note the number of game files on the handheld.

**Steps.**

1. Wait until comparing has ended.
2. Read the rows under "Download" and under "Upload".
3. Tick nothing and press Skip.
4. Finish setup.
5. Count the game files on the handheld and the games on the server.

**Expected result.** The page states, by console, the games the server has and the handheld lacks, and the games that are missing on the server. With nothing ticked no game is copied: the handheld and the server hold the same games as before.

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

**TC-SETUP-2083.** A phone scans the QR code from the handheld's screen, and the handheld is approved with no password typed on it.

**Precondition.** Setup is at Server, with no server connected. A phone is on the same Wi-Fi with its VPN off, and signed in to RomM in its browser.

**Steps.**

1. Connect the server, so that the code is shown.
2. Scan the QR code with the phone's camera, at arm's length, and open the address it reads.
3. Compare the code on the phone with the one on the handheld, and approve it.
4. Repeat steps 1 and 2 in the other theme.

**Expected result.** The phone reads the QR code at once in both themes and opens RomM's page for this very code. Once it is approved, the handheld says "Connected" and Next lights up.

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
| TC-SETUP-031 | app | PR-SETUP-2.2 | an emulator whose saves Android locks says that it needs Unlock, never that the user should save once |
| TC-SETUP-032 | pc | PR-SETUP-2.1 | a whole sync through the copy sends the folder's save and puts a newer one back in the folder |
| TC-SETUP-033 | pc | PR-SETUP-2.1 | a save fetched into the copy on a pass that was cut short is still put in the folder |
| TC-SETUP-034 | pc | PR-SETUP-2.1 | a save that could not be put back is put back on the next look |
| TC-SETUP-035 | pc | PR-SETUP-2.1 | but not over a save the emulator has written since |
| TC-SETUP-036 | app | PR-SETUP-2.2 | an emulator used with nothing new in the folders that can be read says that it needs Unlock |
| TC-SETUP-611 | app | PR-SETUP-2 | the Unlock page has four numbered rows that tick as Android reports them, and Done stands in the place of Back when all are ticked |
| TC-SETUP-612 | app | PR-SETUP-2 | without Wi-Fi the row for Wireless debugging has no button, and gets it back once Wi-Fi is on |
| TC-SETUP-1105 | app | PR-SETUP-2 | while app storage is locked its row says Locked by Android with the red lock and Unlock, and the card that says the same stands on every other page |
| TC-SETUP-1106 | app | PR-SETUP-2 | App storage is always the first row of Emulators, unlocked or not needed with nothing to press |
| TC-SETUP-1710 | app | PR-SETUP-2 | before it is unlocked the Unlock page shows every step in full words and everything Unlock is used for |
| TC-SETUP-1711 | app | PR-SETUP-2 | once unlocked the Unlock page shows every step ticked and everything Unlock is used for |
| TC-SETUP-2020 | app | PR-SETUP-2.4 | only a key that the device turns down twice takes Unlock away, and nothing that may be a matter of Wi-Fi does |
| TC-SETUP-2021 | app | PR-SETUP-2.4 | an emulator whose pairing was taken away in Android is locked everywhere, and unlocked again its save made meanwhile goes up |
| TC-SETUP-2090 | app | PR-SETUP-2.5 | where no connection opens for minutes although Wi-Fi is there, Unlock is offered whatever the reason, and goes by itself with a connection |
| TC-SETUP-2091 | app | PR-SETUP-2.5 | no Wi-Fi, a restart, a handheld that just woke and a single failure never lead to Unlock |
| TC-SETUP-2092 | app | PR-SETUP-2.5 | an emulator that no connection reaches for minutes is locked everywhere, and its save made meanwhile goes up once one opens |
| TC-SETUP-2093 | app | PR-SETUP-2.5 | app storage that is out of reach is tried for again by itself while the screen is on, and as a network comes back |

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
2. For the first emulator, open the game's page as that emulator's page and note the row of the save in use (marked "In use").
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

### PR-SETUP-3 Games are brought over by console, in setup

#### TS-SETUP-3.1 Automated tests

**Objective.** Prove by automated tests that: The game library step of setup compares the games on the handheld with the server. The consoles the player ticks are downloaded in the app. PixelRelay Helper on the PC copies games to and from the handheld, one way at a time, as the player chooses there.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SETUP-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-042 | pc | PR-SETUP-3.13 | the server's own pages open in the browser, never inside the app |
| TC-SETUP-043 | app | PR-SETUP-3 | two new devices with different games need no first sync between them |
| TC-SETUP-044 | app | PR-SETUP-3.14 | the first sync says where it stands - the emulator in hand, and which one it is of how many |
| TC-SETUP-617 | app | PR-SETUP-3.14 | while the first sync runs each card gains its mark in turn, the button reads Syncing, and B does nothing |
| TC-SETUP-902 | app | PR-SETUP-3.8 | every game missing on either side can be copied, whatever its console, and a game that is several files here stays |
| TC-SETUP-912 | pc | PR-SETUP-3.9 | a game that is still arriving is not a game - a name ending in pixelrelay-partial is never listed |
| TC-SETUP-1003 | pc | PR-SETUP-3 | the server is asked to look at its games folder again for the systems named, and the job is over when it ended either way |
| TC-SETUP-1037 | app | PR-SETUP-3.15 | where emulators are locked, Unlock is offered on the last step once, for all of them together |
| TC-SETUP-1038 | app | PR-SETUP-3.16 | the cards of the last step are Home's own cards, each with the mark Home gives it |
| TC-SETUP-1107 | app | PR-SETUP-3.12 | with no games folder, Games folder says so and has Choose, and Set up game library stands under it |
| TC-SETUP-1108 | app | PR-SETUP-3.13 | Change on Address opens the server page with Use another and leads back to Server, and Open on Server website opens the browser |
| TC-SETUP-1700 | app | PR-SETUP-3.8 | with Upload or Download pressed on the PC the games go that way, and before it nothing moves |
| TC-SETUP-1701 | app | PR-SETUP-3.23 | stopped in the middle, the games that arrived stay, half ones go, and the next run moves only what is left |
| TC-SETUP-1702 | app | PR-SETUP-3.8 | a game that arrives damaged or is cut off is not kept, and the others are |
| TC-SETUP-1703 | app | PR-SETUP-3.8 | a file of the same name that is another game is never replaced by one that comes |
| TC-SETUP-1704 | app | PR-SETUP-3.22 | leaving the page before games move ends the looking, and once they move they go on without it |
| TC-SETUP-1705 | app | PR-SETUP-3.18 | downloads begun in setup arrive and sync no save, and unticking a console stops its games and no others |
| TC-SETUP-1706 | app | PR-SETUP-3.18 | games on their way when the app was closed in setup go on when setup is opened again |
| TC-SETUP-1707 | app | PR-SETUP-3.6 | consoles that do not fit cannot be downloaded, with what is already on its way counted, and one no emulator here plays is a console like any other |
| TC-SETUP-2033 | app | PR-SETUP-3.6 | opened from Settings the storage at the foot is pressed by finger and by controller, and another folder takes the place of the first |
| TC-SETUP-1708 | app | PR-SETUP-3.4 | on the page itself a console is ticked and downloaded, and the page says what is missing on the server |
| TC-SETUP-1709 | app | PR-SETUP-3.20 | with no games folder Create makes one on the card and the consoles can be ticked |
| TC-SETUP-1727 | app | PR-SETUP-3.27 | with its page still open the handheld is back after a run, with what is left, and what the run came to is said until the next one begins |
| TC-SETUP-1728 | app | PR-SETUP-3.22 | a page left while games are copied is not looked for after the run, and one opened again meanwhile is |
| TC-SETUP-1729 | app | PR-SETUP-3.26 | the handheld stays awake while the helper's page is open, and the library is read again after it, whichever way the games came |
| TC-SETUP-1730 | app | PR-SETUP-3.8 | the helper is told of every console and of the free room, one game that cannot be read is left out, and without a games folder nothing is to come |
| TC-SETUP-1731 | app | PR-SETUP-3.21 | what the helper answers is told apart, that it is connected, that another handheld is on, and that its version is another |
| TC-SETUP-1732 | app | PR-SETUP-3.8 | the bar goes by what has come and the count by whole games, and only the consoles of this run are shown as coming |
| TC-SETUP-1733 | app | PR-SETUP-3.25 | games copied from the PC to the server are said by their own number once no more are coming, never those that were there before, and the helper then has the new lists |
| TC-SETUP-2064 | app | PR-SETUP-3.25 | while the server looks through its library already it is not counted and is asked again, and one that takes no order is counted all the same |
| TC-SETUP-2065 | app | PR-SETUP-3.25 | games copied just before the page was opened, and not listed by the server yet, are new |
| TC-SETUP-1734 | app | PR-SETUP-3.8 | the helper's page shows every state as it is drawn, on both screens, in setup and from Settings, and with larger text nothing is lost |
| TC-SETUP-1736 | app | PR-SETUP-3.4 | Use helper is there until a console is ticked, on the second tab always, and with an empty server it has the highlight and Disko says what it is for |
| TC-SETUP-2055 | app | PR-SETUP-3.17 | in setup the foot has Skip and one orange button, Use helper or Download, and once games are on their way Next with Use helper beside it |
| TC-SETUP-2100 | app | PR-SETUP-3.2, PR-SETUP-3.3 | the consoles with games to get stand first and can be ticked, and the complete ones last, which the highlight passes by |
| TC-SETUP-2102 | app | PR-SETUP-3.2 | with more consoles than the page has room for the list scrolls with the highlight and goes on under the foot |
| TC-SETUP-2103 | app | PR-SETUP-3.9, PR-SCREEN-5.7 | a console that becomes complete stays in its place with the highlight, and stands among the complete ones when the page is opened again |
| TC-SETUP-2104 | app | PR-SETUP-3.2, PR-SCREEN-7.1 | down on the last console that can be pressed shows the complete ones to the end of the list, and a highlighted row is clear of the fade |
| TC-SETUP-2105 | app | PR-SETUP-3.2, PR-SCREEN-7.1 | with a few complete consoles below, the last one that can be pressed is still in sight after down, is ticked at once, and up leads to the one above |
| TC-SETUP-2106 | app | PR-SETUP-3.2, PR-SCREEN-5.7 | the first time the library page is opened its consoles are listed once the games in the picked folder were compared, the complete ones last |
| TC-SETUP-2107 | app | PR-SETUP-1.4 | games copied into the picked folder while setup is open are found with Rescan, and when the same folder is picked again |
| TC-SETUP-2108 | app | PR-SETUP-3.4, PR-SETUP-3.9 | a download that fails is said on its console's row until that is ticked again, and is not said when the page is opened anew |
| TC-SETUP-2109 | app | PR-SETUP-3.2, PR-SCREEN-7.1 | a long list in which no console can be pressed scrolls to its end and back with the controller, with every game in place and without a games folder |
| TC-SETUP-2110 | app | PR-SETUP-3.6, PR-SCREEN-7.1 | with more ticked than there is room for, down goes on to the end of the list and the highlight is on Back meanwhile |
| TC-SETUP-2113 | app | PR-SETUP-3.4, PR-SCREEN-7.1 | in a list that fits, down from the last console leads to the button with the accent, and never to the one that passes the page |
| TC-SETUP-2114 | app | PR-SETUP-3.20, PR-SCREEN-6 | Create folder is said whole beside every pair of buttons, and no word of it is broken |
| TC-SETUP-2115 | app | PR-SETUP-4.7, PR-SCREEN-6 | the address of a server is never broken inside its port or its numbers, however long it is |
| TC-SETUP-2116 | app | PR-SETUP-3.2, PR-SCREEN-6 | beside the longest console name the line about the saves of its missing games is whole, in both shapes |
| TC-SETUP-2101 | app | PR-SETUP-3.9, PR-SETUP-3.20 | the server away, no games folder and every game in place are whole on both screens, and a second console waits for its turn |
| TC-SETUP-2056 | app | PR-SETUP-3.17 | Set up game library is skipped or done, one button at most is what comes next, and Next stands there only once nothing is left to skip |
| TC-SETUP-2057 | app | PR-SETUP-3.29 | games copied to the server on the PC come onto the page by themselves, before and while it is open |
| TC-SETUP-2022 | app | PR-SETUP-3.28 | Set up game library says that the server is not reached for as long as that is so, never that it is reading, and goes on by itself once it answers |
| TC-SETUP-2023 | app | PR-SETUP-3.28 | in the last step the strip, Disko and the cards say the same of the server, no card is without a word, and it ends by itself once a look got through |
| TC-SETUP-2024 | app | PR-SETUP-3.28 | the last step opened again while the server is away says so in its line, by Disko and on the cards alike, and can still be left with Done |

#### TS-SETUP-3.2 By hand

**Objective.** Prove by hand, on a handheld, that: The game library step of setup compares the games on the handheld with the server. The consoles the player ticks are downloaded in the app. PixelRelay Helper on the PC copies games to and from the handheld, one way at a time, as the player chooses there.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-045 | person | PR-SETUP-3 | walk |
| TC-SETUP-046 | manual | PR-SETUP-3.1 | What a player needs in order to start, setup does itself |
| TC-SETUP-047 | manual | PR-SETUP-3.2 | The game library step states by console what is on the server and not on the handheld, and what only the handheld has |
| TC-SETUP-2031 | manual | PR-SETUP-3.2, PR-SETUP-3.4, PR-SETUP-3.6 | Somebody looks what is on the server and what only the handheld has, and brings the rest over |
| TC-SETUP-2032 | manual | PR-SETUP-3.2, PR-GAME-1.2 | The consoles and the numbers of games are those a count of the files gives |
| TC-SETUP-048 | manual | PR-SETUP-3.3 | Games on both need nothing |
| TC-SETUP-049 | manual | PR-SETUP-3.4 | The games the server alone has are offered two ways, Download and the helper, and the ticks are for Download alone |
| TC-SETUP-050 | manual | PR-SETUP-3.5 | Games are chosen by whole consoles, and nothing is chosen to start with |
| TC-SETUP-051 | manual | PR-SETUP-3.6 | What is ticked is shown with its count and its size against the room where the games go, and nothing is downloaded that does not fit |
| TC-SETUP-052 | manual | PR-SETUP-3.7 | No time is promised while games are ticked, downloaded and moved |
| TC-SETUP-053 | manual | PR-SETUP-3.8 | With the helper the way and the consoles are chosen on the PC, over Wi-Fi and one way at a time |
| TC-SETUP-054 | manual | PR-SETUP-3.9 | The handheld counts the games as they arrive |
| TC-SETUP-055 | manual | PR-SETUP-3.10 | The game library step can be passed with nothing downloaded and nothing moved |
| TC-SETUP-056 | manual | PR-SETUP-3.11 | Setup uses no SD card reader, and a game leaves the handheld only for the helper |
| TC-SETUP-2111 | manual | PR-SETUP-3.21 | Somebody who presses "Wi-Fi" for the first time reads that the helper waits for Windows' question |
| TC-SETUP-1300 | manual | PR-SETUP-3.21 | The app and the helper find each other, whichever is opened first, and the page says so |
| TC-SETUP-1301 | manual | PR-SETUP-3.22 | Setup goes on while the helper moves games |
| TC-SETUP-1302 | manual | PR-SETUP-3.23 | Copying that stopped early leaves whole games only, and is told apart from a run with failed games |
| TC-SETUP-2030 | manual | PR-SETUP-3.21, PR-SETUP-3.22 | Somebody with both screens before them always knows on which one to go on |
| TC-SETUP-2017 | manual | PR-SETUP-3.26 | Back from the helper's page the game library stands as the games stand now |
| TC-SETUP-2018 | manual | PR-SETUP-3.27 | The next run can be started on the PC while the handheld lies aside |
| TC-SETUP-2000 | manual | PR-SETUP-3.25 | With an empty server the step leads to the helper, and goes on with the games it brought |
| TC-SETUP-057 | manual | PR-SETUP-3.12 | The same page opens from Settings afterward, by itself, to get more games |
| TC-SETUP-058 | manual | PR-SETUP-3.14 | The last step lists the emulators the app found and starts nothing until Sync is pressed |
| TC-SETUP-059 | manual | PR-SETUP-3.15 | Where saves are locked, Unlock is offered on Your saves, once for all emulators |
| TC-SETUP-060 | manual | PR-SETUP-3.16 | The home page that follows shows nothing that Your saves did not |
| TC-SETUP-1111 | manual | PR-SETUP-3.17 | The step can be skipped and done later |
| TC-SETUP-1112 | manual | PR-SETUP-3.18 | Downloads started in the step go on while setup goes on, and one console can be stopped on its own |
| TC-SETUP-1113 | manual | PR-SETUP-3.19 | A console that no emulator on this handheld plays is a console like any other |
| TC-SETUP-1114 | manual | PR-SETUP-3.20 | On a handheld with no games folder the step offers to make one |

**TC-SETUP-045.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SETUP-046.** What a player needs in order to start, setup does itself.

**Precondition.** PixelRelay is newly installed. A server is on the network. Games and emulators with saves are on the handheld.

**Steps.**

1. Go through setup from Welcome to Done on Your saves, doing only what its pages ask.
2. Do not open Settings or any other page.
3. Open an emulator, play, save and leave it.
4. Look at Home.

**Expected result.** After setup alone the save is synced: no folder, permission, server address or emulator has to be set anywhere outside setup before saves sync.

**TC-SETUP-047.** The game library step states by console what is on the server and not on the handheld, and what only the handheld has.

**Precondition.** Setup is at Set up game library. Counted beforehand by hand, for each console: the games only on the server and the games only on the handheld.

**Steps.**

1. Wait until the strip has stopped comparing.
2. Read the rows under "Download".
3. Press RB and read the rows under "Upload".

**Expected result.** Under "Download" each console the server has games for is one row with its name, the number of games the handheld lacks and their size. Under "Upload" each console with games the server lacks is one outlined row with its name and the number of those games. The numbers equal the counts made by hand.

**TC-SETUP-2031.** Somebody looks what is on the server and what only the handheld has, and brings the rest over.

**Priority.** B. **Minutes.** 4.

**Precondition.** Somebody opens "Set up game library" from Settings for the first time and knows neither tab. The server has games of a dozen consoles that the handheld lacks, one of them small, and the handheld has games of three consoles that the server lacks. The games folder is on an SD card.

**Steps.**

1. Say what is on the server, what only the handheld has, and what "SD card" on the page means.
2. Press RB and LB, then tap "Download" and "Upload". Tick a console between, and look whether it stays ticked.
3. Say which button comes next with nothing ticked, and which with one console ticked.
4. Press "Download" for the small console, and then "Use helper".
5. Look at the page once more within setup.

**Expected result.** Does it work: one side is open at a time, and a tick is kept while the other is open. The storage and its room stand at the foot of "Download", and "Saves of these games are not synced" stands below the rows of "Upload". "Use helper" has the accent with nothing ticked, "Download" with a console ticked, and in setup "Skip" stands beside it. Would a player complain: no. The person never takes the SD card for the server, sees at least nine consoles without scrolling, and does not look for the next button.

**TC-SETUP-2032.** The consoles and the numbers of games are those a count of the files gives.

**Priority.** A. **Minutes.** 3.

**Precondition.** Somebody looks at the library page and trusts its numbers. A real library is on the server and on two handhelds, and one console's folder has another name than on the server, as "sfc" for "snes" or "n3ds" for "3ds". Text files, pictures and saves lie among the games. This is run in every round of tests.

**Steps.**

1. Without the app and without the helper, count the games of each console in the server's library and in the games folder of each handheld.
2. On each handheld open "Set up game library" and compare the consoles and the numbers of both tabs with that count.
3. In the helper open "Sync with handheld" with each handheld, and compare the three rows and the consoles for a download with that count.

**Expected result.** Does it work: every console is there once, under its one name, and none is there that has no games. Each number is the counted one, in the app and in the helper alike. A game of several files counts once, and no text file, picture or save counts. A file with other contents under the same name is another game: such a difference is looked at by hand. Would a player complain: no. No number is one the person could prove wrong by looking into the folder.

**TC-SETUP-048.** Games on both need nothing.

**Precondition.** Setup is at Set up game library, compared. Every game of one console on the server is also on the handheld.

**Steps.**

1. Look at that console's row under "Download".
2. Move the highlight to it and press A.
3. Tap the row.

**Expected result.** The row stands after the ones with games to get, is translucent, carries a gray tick and says its number of games. Pressing it does nothing, and it cannot be ticked or unticked.

**TC-SETUP-049.** The games the server alone has are offered two ways, Download and the helper, and the ticks are for Download alone.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. PixelRelay Helper is on the server's PC.

**Steps.**

1. Look at the tab "On server".
2. Tick one console and read the buttons at the foot.
3. Move the highlight to "Use helper" and read Disko's line.
4. Press "Use helper", read the page, and press Back.
5. Tick more than fits, and look at both buttons.
6. Untick everything and look at "Upload".

**Expected result.** Each row under "Download" with games to get can be ticked. The foot has "Use helper" beside "Download". Disko says "My helper copies games from your PC." The helper's page has no count and names no console, and nothing has moved. Back at the page the tick is as it was. With more than fits "Download" is dim and "Use helper" is lit, and with nothing ticked it is lit as well. The tab "Only on device" has no button of its own, and its tiles cannot be ticked.

**TC-SETUP-050.** Games are chosen by whole consoles, and nothing is chosen to start with.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. Nothing was ticked before.

**Steps.**

1. Look at the tick boxes of the rows under "Download".
2. Look for a way to choose a single game.
3. Press A on one row, then A again.

**Expected result.** No row is ticked when the page opens. A ticks a whole console and A again unticks it. No single game can be chosen, and no list opens to choose from.

**TC-SETUP-051.** What is ticked is shown with its count and its size against the room where the games go, and nothing is downloaded that does not fit.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. Note the free space of the storage with the games folder in Android's settings.

**Steps.**

1. Read the storage, at the foot, with nothing ticked.
2. Tick two consoles and read it again.
3. Tick consoles until more is ticked than fits.
4. Read the storage and the main button.
5. Untick one console so that the rest fits.
6. Press Back, pick a folder on the other storage on Games folder, and press Next.

**Expected result.** With nothing ticked it says the storage and what is free, as in "SD card · 203 GB free", equal to Android's figure. With two ticked it says their size against the room, as in "SD card · 12.9 of 203 GB", equal to the sum of the two rows. With more than fits it says "Not enough storage", in red, and "Download" is dim. With the rest fitting again "Download" is lit. After another folder was picked the page reads and compares again, and says the storage of that folder and its room.

**TC-SETUP-052.** No time is promised while games are ticked, downloaded and moved.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. PixelRelay Helper is on the server's PC.

**Steps.**

1. Tick two consoles and read the page for any time.
2. Press "Download" and read the page while games arrive.
3. Press "Use helper" and read the helper's page while it waits.
4. Press "Upload" in the helper's window, and read the page and the window while games are copied.

**Expected result.** Neither the pages of the step nor the helper's window say how long something takes or how long is left. Only counts and sizes are shown.

**TC-SETUP-053.** With the helper the way and the consoles are chosen on the PC, over Wi-Fi and one way at a time.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. PixelRelay Helper is on the server's PC. USB debugging is off, and no cable is connected.

**Steps.**

1. Tick one console in the app and press "Use helper".
2. In the helper choose "Transfer games", "Sync with handheld" and "Wi-Fi". Compare the name in the list with the name on the handheld's page, and select it.
3. Press "Download", tick two other consoles there, and press "Download".
4. Leave the handheld as it is. In the helper press "Upload".
5. Press "Continue" on the handheld, and look at the rows, at the server's games and at the games folder.

**Expected result.** The list has the handheld under the very name its page says. All consoles the handheld lacks are offered, not only the one ticked in the app. Only the two consoles that were ticked on the PC came. The second run starts without a press on the handheld, and only the games the server lacked went. Each run has its own count on the handheld. Back at the page, the two tiles are green, "Only on device" says "None", and the console ticked in the app is still ticked. No setting of Android was asked for.

**TC-SETUP-054.** The handheld counts the games as they arrive.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks.

**Steps.**

1. Tick two consoles and press "Download".
2. Watch the two rows.
3. Compare the number on the first row with the files appearing in the games folder.
4. Wait until the first console is complete.

**Expected result.** The first row says how many of its games have arrived, as in "88 of 212 games", and fills from the left, also within one game. The second says "Waiting" until its turn. When the last game of a console has arrived its row is translucent, with a gray tick and its number of games, and stays in its place.

**TC-SETUP-055.** The game library step can be passed with nothing downloaded and nothing moved.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks.

**Steps.**

1. Tick nothing.
2. Press "Next".

**Expected result.** "Next" is lit and opens Appearance. No game is copied to the handheld or to the server.

**TC-SETUP-056.** Setup uses no SD card reader, and a game leaves the handheld only for the helper.

**Precondition.** A network monitor on the router or the server shows what the handheld sends. Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks.

**Steps.**

1. Press "Use helper", with no helper open on the PC.
2. Wait five minutes and watch the network monitor and the server's games.
3. Open the helper, choose "Transfer games", "Sync with handheld" and "Wi-Fi", select the handheld, and wait one minute. Then press "Upload".
4. Watch the network monitor while games move.
5. Finish setup.

**Expected result.** Before "Upload" no game leaves the handheld. After it the games go to the server's PC and to no other address. The SD card is never taken out.

**TC-SETUP-2111.** Somebody who presses "Wi-Fi" for the first time reads that the helper waits for Windows' question.

**Priority.** B. **Minutes.** 3.

**Precondition.** Windows was never asked about PixelRelay Helper on this PC. The server runs on it.

**Steps.**

1. Choose "Transfer games", "Sync with handheld" and "Wi-Fi", and read the page beside Windows' question.
2. Answer Windows with no, and read the page again.
3. Allow PixelRelay Helper in Windows' firewall.

**Expected result.** Does it work: while the question is open the page says "Waiting for permission". After the no it says "Blocked by Windows Firewall" and where to allow it. Once it is allowed the search goes on. Would a player complain: no. The page never says blocked before the question was answered.

**TC-SETUP-1300.** The app and the helper find each other, whichever is opened first, and the page says so.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. PixelRelay Helper is on the server's PC. A second handheld with PixelRelay is at hand.

**Steps.**

1. Open the helper first, choose "Transfer games", "Sync with handheld" and "Wi-Fi". Wait one minute, then press "Use helper" on the handheld.
2. Close both. Press "Use helper" first, wait one minute, then do the same in the helper.
3. Press "Use helper" on the second handheld as well, and read its page.
4. Lay the first handheld aside for five minutes without touching it.

**Expected result.** Both times the handheld is in the list by itself, and nothing was typed on either side. Its page says "Helper connected", and that this handheld is selected on the PC next. The second one says "Helper in use", "Another handheld connected". The screen of the first stays on, and it is still in the list after five minutes.

**TC-SETUP-1301.** Setup goes on while the helper moves games.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. The helper is moving games.

**Steps.**

1. Press "Continue", then "Next", and go on to Your saves.
2. Go back to Set up game library and press "Use helper".

**Expected result.** Back and "Continue" are lit all the time. The games go on moving, and the page shows how far they are when it is opened again.

**TC-SETUP-1302.** Copying that stopped early leaves whole games only, and is told apart from a run with failed games.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. PixelRelay Helper is on the server's PC. The helper is copying games to the handheld over Wi-Fi.

**Steps.**

1. Switch the handheld's Wi-Fi off when about half was copied.
2. Read the page and the helper's window.
3. Switch Wi-Fi on, and press "Download" in the helper when the handheld is back.
4. Do another run in which one game cannot be read on the PC, and read the page.

**Expected result.** Both say "Stopped" with how many arrived. No file that was cut short is listed as a game. The next run copies what is left, and no game is there twice. The run with the failed game goes to its end, and the page does not say "Stopped" but how many of how many were copied, how many failed, and that the details are on the PC.

**TC-SETUP-2030.** Somebody with both screens before them always knows on which one to go on.

**Priority.** A. **Minutes.** 5.

**Precondition.** Somebody has pressed "Use helper" for the first time and looks from the handheld to the PC and back. PixelRelay Helper is on the server's PC and closed. The handheld has a few small games the server lacks, and is on the same Wi-Fi.

**Steps.**

1. Read the handheld's page and do what it says, on the device it names, until the page changes.
2. Choose "Wi-Fi" there. Do again what the handheld's page says, and press "Upload" in the helper.
3. Watch both screens until the games have arrived, and press what is to be pressed on the handheld.
4. Open "Use helper" again, choose "USB cable" in the helper, and read the handheld's page.

**Expected result.** Does it work: the page has one thing at a time. First three steps, from "Open PixelRelay Helper on your PC" with the address where it is got, to "Add to server" and "Sync with handheld", which are the very names on the helper's cards. Then the name the helper lists this handheld under, with "Select". Then the count of the games, and at the end how many were copied. "Continue" is there only at the end, with the highlight on it; before that Back is the one button. With the cable the page keeps the three steps and nothing on it turns red. Would a player complain: no. At every moment the person says without a pause which of the two devices waits for them.

**TC-SETUP-2017.** Back from the helper's page the game library stands as the games stand now.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. PixelRelay Helper is on the server's PC.

**Steps.**

1. Press "Use helper" on the handheld, and leave its page open.
2. In the helper download one console to the handheld by cable, and copy a folder of games with "Add to server".
3. Read the page on the handheld for three minutes, then press "Continue".

**Expected result.** The page counts nothing of the copy by cable. Once the server has looked through its library it says "Server library updated", with the number of games, and no step gets a tick. Back at the game library the console that came has its complete row, and the new games of the server stand there as consoles to tick, without a press.

**TC-SETUP-2018.** The next run can be started on the PC while the handheld lies aside.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks. PixelRelay Helper is on the server's PC. The handheld turns its screen off after one minute.

**Steps.**

1. Press "Use helper", lay the handheld aside, and copy one console to it over Wi-Fi.
2. Wait three minutes. In the helper select the handheld again.
3. Copy a second console, and read the page.

**Expected result.** The screen stays on while the page is open. The handheld is in the list again without a touch, and the console that was copied is not offered any more. The strip keeps the result of the first run until the second begins, and then counts the second alone.

**TC-SETUP-2000.** With an empty server the step leads to the helper, and goes on with the games it brought.

**Precondition.** A new server with no games. The handheld has no games either. A folder on the server's PC has games of three consoles.

**Steps.**

1. Go through setup to Set up game library and read the page.
2. Press "Use helper" and read the helper's page.
3. On the PC open the helper, choose "Transfer games", "Add to server" and the folder, and press "Copy".
4. Wait on the handheld until the page changes, up to three minutes after the helper is done, and press "Continue". Do not press Scan in RomM.

**Expected result.** The highlight is on "Use helper" with "Skip" beside it, Disko says "Games on your PC? My helper copies them." and "Download" and "Upload" are not there. The helper's page has its three steps. Once the server has the games, and no more are coming, it says "Server library updated" with how many are new. The step then shows the three consoles as rows.

**TC-SETUP-057.** The same page opens from Settings afterward, by itself, to get more games.

**Precondition.** Setup is finished. The server has games of a console that the handheld lacks.

**Steps.**

1. Open Settings, Games.
2. Press "Open" on "Set up game library".
3. Look at the page.
4. Tick a console and press "Download".
5. Press Back.

**Expected result.** The game library page opens alone, with no step counter and no "Next", and the two tabs stand right under the heading. "Use helper" has the accent. With a console ticked, "Download" stands where "Next" was and has it alone, and its games arrive. Back returns to Settings and no other setup step opens.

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

**TC-SETUP-1111.** The step can be skipped and done later.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks.

**Steps.**

1. Read the buttons at the foot.
2. Press "Skip" with nothing ticked and finish setup.
3. Open Settings, Games, and press "Open" on "Set up game library".
4. Open an emulator's page and its tab "On server".

**Expected result.** "Skip" stands beside "Use helper", which has the accent, and no line explains it. After setup the same page opens from Settings with the same consoles to tick, and a single game can be downloaded under "On server".

**TC-SETUP-1112.** Downloads started in the step go on while setup goes on, and one console can be stopped on its own.

**Precondition.** Setup is at Set up game library, compared. The server has games of several consoles that the handheld lacks, and the handheld has games of several consoles that the server lacks.

**Steps.**

1. Tick two consoles and press "Download".
2. While the first console arrives, press A on the second row.
3. Press "Next" and go on through Appearance to Your saves.
4. Go back to Set up game library.

**Expected result.** While games download the main button is "Next", lit. Unticking the second console stops its downloads, and the first goes on. The first console keeps arriving while the other steps are open, and its row shows a higher count, or the gray tick, on return.

**TC-SETUP-1113.** A console that no emulator on this handheld plays is a console like any other.

**Precondition.** Setup is at Set up game library, compared. The server has games of a console for which no emulator is installed on the handheld.

**Steps.**

1. Look at that console's row beside the others.
2. Tick it and press "Download".
3. Look at the games folder and at Home.
4. In the helper open "Sync with handheld" and look for the console's games.

**Expected result.** The row looks like every other, with its tick box, its number of games and their size, and says nothing of emulators. Once ticked its games arrive whole in a folder for that console. Home gets no card for it, and nothing says that a save of it is synced. In the helper its games are counted like any other console's.

**TC-SETUP-1114.** On a handheld with no games folder the step offers to make one.

**Precondition.** A handheld with an SD card and no games folder on the card or on internal storage. Games folder was passed with "Skip", and setup is at Set up game library, compared. The server has games.

**Steps.**

1. Read the buttons at the foot and look at the rows.
2. Try to tick a row.
3. Press "Create folder".
4. Look at the SD card in a file manager.
5. Repeat on a handheld with no SD card.

**Expected result.** The button is "Create folder", filled, with the highlight on it, and the rows are dim and cannot be ticked. It makes a folder named ROMs on the SD card, then says the storage and its free room, and the rows can be ticked. With no card the folder ROMs is made on internal storage.

### PR-SETUP-4 A server can be set up without knowing how

#### TS-SETUP-4.1 Automated tests

**Objective.** Prove by automated tests that: PixelRelay Helper, a program for a Windows PC, sets up a RomM server on that PC, and says before each step what it does and why.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SETUP-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-061 | pc | PR-SETUP-4.1 | the server setup brings the server back after a restart |
| TC-SETUP-062 | pc | PR-SETUP-4.1 | the server setup leaves the console folders and the games to RomM |
| TC-SETUP-2009 | pc | PR-SETUP-4.9 | PixelRelay Helper - All is asked before anything is changed, and Docker's terms are not ticked beforehand |
| TC-SETUP-2010 | pc | PR-SETUP-4.10 | PixelRelay Helper - A folder the server cannot use is refused with its one reason |
| TC-SETUP-2011 | pc | PR-SETUP-4.11 | PixelRelay Helper - A server that is there is used or left as it is |
| TC-SETUP-2012 | pc | PR-SETUP-4.13 | PixelRelay Helper - Every known problem has its page, and trying again begins at the step where it stopped |
| TC-SETUP-2013 | pc | PR-SETUP-4.14 | PixelRelay Helper - A public network is changed only after Allow |
| TC-SETUP-2014 | pc | PR-SETUP-4.15 | PixelRelay Helper - The address is shown at the end and each time Set up server is chosen |
| TC-SETUP-2015 | pc | PR-SETUP-4.16 | PixelRelay Helper - Stop asks first and says what stays |
| TC-SETUP-064 | app | PR-SETUP-4 | a pairing code that ran out is said, and a new one is given only when asked |
| TC-SETUP-618 | app | PR-SETUP-4.7 | the page for a player without a server waits for the server and its account, and Continue lights up only then |
| TC-SETUP-1005 | app | PR-SETUP-4.7 | a server newly set up, with no account yet, is told from one that has one |
| TC-SETUP-1009 | app | PR-SETUP-4.7 | every address on the network is asked on each of RomM's ports, the usual one twice when nothing was found |
| TC-SETUP-1010 | app | PR-SETUP-4.7 | the two usual home ranges are asked as well, on the usual ports only, for a server on the router behind a mesh |
| TC-SETUP-1011 | app | PR-SETUP-4.7 | with no network to be on, nothing is asked and nothing is found |
| TC-SETUP-1012 | app | PR-SETUP-4.7 | every server that answers is found once, told the moment it answers, and listed in one order |
| TC-SETUP-1017 | app | PR-SETUP-4.7 | a server that still waits for its first account is not asked for a code |
| TC-SETUP-1026 | app | PR-SETUP-4.7 | while a page is open a known server is asked again, so the one whose account was made since gets its button |
| TC-SETUP-1027 | app | PR-SETUP-4.7 | with no server known the network is searched again and again while a page is open, and one that is switched on later is listed |
| TC-SETUP-1737 | app | PR-SETUP-4.4 | the page for a player without a server shows every state as it is drawn, on both screens, in setup and from Settings, and with larger text nothing is lost |

#### TS-SETUP-4.2 By hand

**Objective.** Prove by hand, on a handheld, that: PixelRelay Helper, a program for a Windows PC, sets up a RomM server on that PC, and says before each step what it does and why.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-066 | manual | PR-SETUP-4.2 | Set up server runs on the PC alone, and nothing passes between it and the app while it runs |
| TC-SETUP-067 | manual | PR-SETUP-4.3 | A restart loses nothing, in the middle of the setup and after it |
| TC-SETUP-070 | manual | PR-SETUP-4.7 | The app waits for the server to appear on the network and says when it has, and when its account is missing |
| TC-SETUP-071 | manual | PR-SETUP-4.8 | What Windows and Docker ask is answered on the PC, and the helper says when it waits |
| TC-SETUP-2001 | manual | PR-SETUP-4.9 | Everything is asked before it begins, and each step and option is named |
| TC-SETUP-2002 | manual | PR-SETUP-4.10 | The server gets a folder of its own, and one it cannot use is refused with its reason |
| TC-SETUP-2003 | manual | PR-SETUP-4.11 | A server and a Docker that are there are used as they are, and nothing of theirs changes |
| TC-SETUP-2004 | manual | PR-SETUP-4.12 | On a PC with another administrator the server belongs to the person who is signed in |
| TC-SETUP-2005 | manual | PR-SETUP-4.13 | What stands in the way is said by its name, and trying again begins there |
| TC-SETUP-2006 | manual | PR-SETUP-4.14 | Handhelds reach the server only when they are allowed to |
| TC-SETUP-2007 | manual | PR-SETUP-4.15 | The current address is there at the end and whenever Set up server is chosen |
| TC-SETUP-2008 | manual | PR-SETUP-4.16 | The setup can be stopped at any step, and says first what stays |
| TC-SETUP-2019 | manual | PR-SETUP-4.17 | No installation is broken off, and the PC stays awake until it is over |
| TC-SETUP-2025 | manual | PR-SETUP-4.18 | A press is answered at once, also while Docker answers late, and no page jumps |
| TC-SETUP-2026 | manual | PR-SETUP-4.19, PR-SETUP-4.20, PR-SETUP-4.21, PR-SETUP-4.22 | A server on another device is connected once, and said when it does not answer |
| TC-SETUP-2029 | manual | PR-SETUP-4.19, PR-SETUP-4.20 | Somebody whose RomM is on this PC presses "Connect server" and has it, with nothing typed |
| TC-SETUP-2112 | manual | PR-SETUP-4.10 | Somebody who wants to open the server days later finds it on the Desktop |
| TC-SETUP-2084 | manual | PR-SETUP-4.11, PR-SETUP-4.19 | Somebody with an older RomM is told before a game is copied, on every way |
| TC-SETUP-2164 | manual | PR-SETUP-4.15, PR-PROJECT-2.26 | Somebody who has set up a server presses "Done", and the start page shows that it is done |
| TC-SETUP-2165 | manual | PR-SETUP-4.20, PR-PROJECT-2.26 | Somebody who connects a server on another device sees where its games folder is, and "Done" leads back to the start page |

**TC-SETUP-066.** Set up server runs on the PC alone, and nothing passes between it and the app while it runs.

**Precondition.** A Windows PC that can be set up anew afterward, with no server, no Docker and virtualization off in Windows. The handheld is in setup at the Server step, in airplane mode.

**Steps.**

1. Open PixelRelay Helper, choose "Set up server" and go through it to the end.
2. Switch airplane mode off.

**Expected result.** The server is set up without the handheld. Afterward the handheld says that the server is found. No page of "Set up server" asks about games.

**TC-SETUP-067.** A restart loses nothing, in the middle of the setup and after it.

**Precondition.** A Windows PC that can be set up anew afterward, with no server, no Docker and virtualization off in Windows.

**Steps.**

1. Choose "Set up server", change the folder and one option, and install until "Restart required" stands there. Read it and press "Later".
2. Open the helper, choose "Set up server" and read the page. Shut the PC down, turn it on, and do the same.
3. Restart the PC with "Restart", and wait two minutes without touching anything.
4. Open the helper, choose "Set up server", and go on to the end.
5. Restart the PC once more, sign in, and copy a game to the server with "Transfer games".

**Expected result.** Without a restart, and after shutting down, the page for the restart stands there again. After the restart the helper does not open by itself. Opened, it goes on with Docker, with the folder and the option as they were set, and without asking for them again. After the last restart the server is running and the game is copied.

**TC-SETUP-070.** The app waits for the server to appear on the network and says when it has, and when its account is missing.

**Precondition.** PixelRelay Helper is fetched and copied to a PC with no server. The handheld shows the page of "I need a server" with its four steps.

**Steps.**

1. Read the strip before the helper is opened.
2. Choose "Set up server" on the PC and watch the handheld while it installs.
3. Wait until RomM runs, and make no account yet. Read the strip.
4. Make the account on the PC, and read the strip.
5. Press Continue.

**Expected result.** The strip says "Waiting for server" and shows nothing of the setup's progress. When RomM answers it says "Account required", and Continue is still dim. When the account is there it says "Server found" with a green tick, and Continue lights up. Continue leads to the first page of the step, with the new server and "Connect".

**TC-SETUP-071.** What Windows and Docker ask is answered on the PC, and the helper says when it waits.

**Precondition.** A Windows PC that can be set up anew afterward, with no server, no Docker and virtualization off in Windows. The handheld shows the page of "I need a server".

**Steps.**

1. Press "Install" and leave the question of Windows open for a minute. Read the helper's window.
2. Answer no. Read the window and try again with yes.
3. Go on until Docker opens a window of its own. Read the helper's window and press "Show Docker".
4. Watch the handheld's page meanwhile.

**Expected result.** "Installation steps" had a shield with "Administrator" before. While it waits the window says "Windows prompt". After no it says "Permission denied", "No changes made". While Docker is installed a note says that its sign-in can be skipped. When Docker waits, "Docker action required" says what for, and the helper goes on by itself afterward. The handheld says nothing about any of it.

**TC-SETUP-2001.** Everything is asked before it begins, and each step and option is named.

**Precondition.** A Windows PC that can be set up anew afterward, with no server, no Docker and virtualization off in Windows.

**Steps.**

1. Choose "Set up server" and read each page until "Installation steps". Look at "Install", and at the box "Accept Docker terms" and where it stands.
2. Press "Options", read both, turn one off, and go back.
3. Press "View", accept the terms, and press "Install". Read the page while it works, and touch nothing until the account is asked for.

**Expected result.** The folder is asked for first. Then "Enable virtualization" and "Install Docker" stand there before anything is done. The box is in the row of Docker, empty, and "Install" is dim until it is ticked. Each option says what holds as it is set, and stays as it was set. While it works the same rows show what is done, and the line of the running one says whether it is downloaded, installed or started, with no bar, no number of steps and no time. After Docker the page with "Install RomM" and "Create RomM account" comes and goes on by itself. From "Install" on nothing is asked but what Windows, Docker and RomM ask themselves.

**TC-SETUP-2002.** The server gets a folder of its own, and one it cannot use is refused with its reason.

**Precondition.** A PC with a folder of games, a USB stick, a network folder, a folder the Windows user cannot write in, a folder with another program's "docker-compose.yml", a drive with less than 5 GB free, and one with between 5 and 20 GB free. In a second run the drive with Windows has less than 5 GB free.

**Steps.**

1. Choose "Set up server". Choose each of these folders in turn with "Browse" and read the line under the field.
2. Choose the folder with games, go on to the end, and look at the field, the folder and the Desktop.

**Expected result.** Each folder that cannot be used has its one reason under the field, and "Next" is dim. With less than 5 GB free it names the measured room. When that is the drive Docker goes to, it says so, whichever folder is chosen. With 5 to 20 GB the room stands in orange, and "Next" is lit. For the folder with games the field shows a new folder inside it. Nothing of the server lies between the games, no file that was there changed, and the only thing new on the Desktop is the shortcut "RomM".

**TC-SETUP-2112.** Somebody who wants to open the server days later finds it on the Desktop.

**Priority.** A. **Minutes.** 3.

**Precondition.** Somebody has set up the server with PixelRelay Helper, closed the browser, and wants to look at their games on the PC some days later.

**Steps.**

1. Look at the Desktop and open "RomM".
2. Delete the shortcut, open PixelRelay Helper and choose "Set up server".
3. Connect a server on another device on a second PC, and look at the Desktop there.

**Expected result.** Does it work: one shortcut "RomM" is on the Desktop and opens the server in the browser. Deleted, it does not come back. For the server on another device there is none. Would a player complain: no. Nobody has to remember an address.

**TC-SETUP-2003.** A server and a Docker that are there are used as they are, and nothing of theirs changes.

**Precondition.** A PC with Docker, a RomM server set up by hand, and a container of another program. The server's settings file and folders are recorded by checksum, and the containers are listed.

**Steps.**

1. Choose "Set up server" with the server running and read the page.
2. Stop the server, choose "Set up server" again, read the page, and press "Start server".
3. Close Docker and stop the server. Choose "Set up server", another folder, and "Install". Press "Select" at "Install new server", and finish the setup.
4. Start the first server again and compare with the record.

**Expected result.** With the server running "Server ready" comes straight away, with its address and folder, and no page of installation steps. Stopped, it is "Server stopped" with its folder, and one press starts it. Found only once Docker was opened, it is "Existing server found". Afterward both are there, each in its own folder, and both answer. Docker was not installed again. The first server's settings, its accounts and the other program's container are as they were.

**TC-SETUP-2004.** On a PC with another administrator the server belongs to the person who is signed in.

**Precondition.** A Windows PC that can be set up anew afterward, with no server, no Docker and virtualization off in Windows. The person who is signed in is no administrator, and somebody else knows an administrator's password.

**Steps.**

1. Choose "Set up server" and read "Installation steps".
2. Press "Install", and have the administrator's password typed when Windows asks. Go on to the end.
3. Look at who owns the server's folder, where Docker is, and what starts at sign-in for each person.

**Expected result.** The page has a shield with "Administrator password". The server, Docker and the start at sign-in belong to the person who is signed in, who can open and change the games folder. Nothing was put into the administrator's account.

**TC-SETUP-2005.** What stands in the way is said by its name, and trying again begins there.

**Precondition.** A Windows PC that can be set up anew afterward, with no server, no Docker and virtualization off in Windows. Virtualization can be turned off in the PC's own settings.

**Steps.**

1. Turn virtualization off there, start the setup, read the page with its first step, and follow it.
2. Cut the internet while Docker is fetched. Read the page, press "Details", give the internet back, and press "Try again".
3. Do the same while RomM is fetched.
4. Close Docker while the account is awaited, and read the page.

**Expected result.** With virtualization off the page says where it is off and how to turn it on, before Docker is installed, and the setup goes on afterward. Without internet the page says "No internet connection" and at which step it paused, and it goes on at the step where it stopped, with no page asked again. With Docker closed it says so and has the button that opens it. No page ends without a way on, and no text names a user of this PC.

**TC-SETUP-2006.** Handhelds reach the server only when they are allowed to.

**Precondition.** A PC with a new server from "Set up server", on a home network that Windows treats as public, and a handheld on the same network.

**Steps.**

1. Set the server up with "Sync over Wi-Fi" on. Read the last page, and open its address in the handheld's browser.
2. Press "Allow" and try again. Delete the server's rule in Windows' firewall, choose "Set up server" again, and press "Allow".
3. Stop the server in Docker, set up another with "Install new server" and the option off, and open its address on the PC and on the handheld.

**Expected result.** While the network is public the page says "Handheld access blocked", and why. After "Allow" the handheld opens it. When the rule in Windows' firewall is deleted on the now private network, the page says "Windows firewall", "Allow adds a rule", and "Allow" puts it back. With the option off the PC opens the server and the handheld does not, the address stands under "Address on this PC", and the page names no address for handhelds.

**TC-SETUP-2007.** The current address is there at the end and whenever Set up server is chosen.

**Precondition.** A server from "Set up server" that runs. The router can give the PC another address.

**Steps.**

1. Read the address on the last page, press "Copy", and paste it in a browser. Press "Options", read the folder there, and press "Open folder".
2. Give the PC another address, open the helper again and choose "Set up server". Press "Options", turn "Sync over Wi-Fi" off and on, and go back.

**Expected result.** The address opens the server, and the button said "Copied". Under "Server location" stands the folder the server is in, and Windows opens that one. Afterward the page has the new address, and it opens the server as well. The page says that the PC has to stay on and signed in for saves to sync.

**TC-SETUP-2008.** The setup can be stopped at any step, and says first what stays.

**Precondition.** A Windows PC that can be set up anew afterward, with no server, no Docker and virtualization off in Windows.

**Steps.**

1. Press "Cancel" while Docker is being installed. Read the page and press "Continue".
2. Press "Cancel" again, then "Stop". Close the window and open it again. Choose "Set up server".
3. Close the window with its X while RomM is fetched.

**Expected result.** "Stop installation?" says what is done and stays, and what Windows finishes by itself. "Continue" changes nothing. After "Stop", and after the window was closed, what is done has its tick and the rest is done when the setup goes on. When nothing that is left needs an administrator, "Installation steps" has no shield. No half installation is left that keeps it from going on.

**TC-SETUP-2019.** No installation is broken off, and the PC stays awake until it is over.

**Precondition.** A Windows PC that can be set up anew afterward, with no server and no Docker. Windows puts it to sleep after two minutes. The connection to the internet is slow.

**Steps.**

1. Choose "Set up server", press "Install", and touch nothing until Docker is installed.
2. In a second run press "Cancel" and "Stop" while Docker is being installed. Look at the PC's running programs, and wait.
3. Choose "Install" again when it is over.

**Expected result.** The PC does not go to sleep while it installs, and does so afterward as before. After "Stop" the installer goes on to its end, and the row says "Finishing in Windows". Docker is whole afterward, and the setup goes on with RomM without installing it again. However long it takes, no page says that it failed.

**TC-SETUP-2025.** A press is answered at once, also while Docker answers late, and no page jumps.

**Precondition.** A PC with a server from "Set up server" that is stopped. Docker is closed, or a stand-in for it answers after 40 seconds.

**Steps.**

1. Open Docker, and at once choose "Set up server" in the helper. Press the same place again.
2. Press "Back" while the page waits, and choose "Set up server" again.
3. Wait for the next page without touching anything, and press "Start server". Watch until "Server ready".

**Expected result.** The first press brings the page "Set up server" with "Checking this PC" at once, and its ring turns until the next page comes. The second press does nothing. "Back" leads to the start page, and no page comes up there by itself. After "Start server" Docker, RomM and the server's address get their ticks one after the other, each when it has answered. The heading and Disko stay in their place, and "Server ready" comes after the third tick. Every ring turned without a stop.

**TC-SETUP-2026.** A server on another device is connected once, and said when it does not answer.

**Precondition.** A RomM server on another device of the network, with an account, whose library is a shared folder that wants a sign-in. A second shared folder that is no library. No RomM is on the PC with the helper.

**Steps.**

1. Choose "Connect server". Press "RomM guide" and go back.
2. Give an address where nothing answers, then the right one. Choose the wrong folder, then the right one, and press "Connect".
3. Close the helper, switch the server off, open the helper and choose "Connect server". Move the window while it waits.
4. Switch the server on and press "Try again". Then press "Other server".

**Expected result.** The guide opens in the browser. Each wrong entry has one line under its field, and "Connect" is dim until both are right. Windows asks for the sign-in, and the helper does not. "Server connected" names the device. Later "Server not reached" says it for the address and the folder, and the window can be moved. "Try again" leads to "Server connected" with nothing typed, and "Other server" to both fields, with the address filled in. Nothing on that server was changed.

**TC-SETUP-2029.** Somebody whose RomM is on this PC presses "Connect server" and has it, with nothing typed.

**Priority.** A. **Minutes.** 4.

**Precondition.** RomM runs on this PC. Somebody opens the helper for the first time there, and no server was connected before. A second RomM server is on another device of the network.

**Steps.**

1. Open the helper and press "Connect server", since a server is there. Say what the page offers.
2. Press "This PC", read the page, and go "Back" to the start page.
3. Stop the server. Press "Connect server" and "This PC" again.
4. Press "Connect server" and "NAS or another PC", go "Back", choose it again and connect the second server. Then press "Other server".
5. Do step 1 on a PC that has no RomM.

**Expected result.** Does it work: the cards "This PC" and "NAS or another PC" come at once, or after a page that says that it is looked for. "This PC" has the folder the server is really in and leads to "Server ready" with its address, or to "Server stopped", which was not started by the looking. Nothing was typed. "Back" from the two fields and "Other server" lead to the two cards. Without RomM on the PC the two fields come, and no card names this PC. Would a player complain: no. The person takes "This PC" without a doubt, and is never asked for an address the helper could find itself.

**TC-SETUP-2084.** Somebody with an older RomM is told before a game is copied, on every way.

**Priority.** A. **Minutes.** 5.

**Precondition.** A test server on this PC with a RomM older than 5.5, and an account in it. Somebody has had it for a while and wants to copy games.

**Steps.**

1. Open the helper and press "Transfer games". Read the page and say what is to be done.
2. Press "RomM guide" and "Open folder".
3. Go "Back". Press "Set up server", and then "Connect server" and "This PC".
4. Press "Try again". Go "Back" and press "Transfer games". Update RomM, and press "Try again".
5. Put the older RomM back and open the helper again. Press "Set up server", update RomM, and press "Try again".

**Expected result.** Does it work: while RomM is too old every way leads to "RomM 5.5 or newer required" with the version that is there, never to "Server ready", and no game could be chosen before. The guide and the server's folder open. "Try again" stays on the page until RomM is updated. Then the person goes on where they pressed: from "Transfer games" to its two cards, and from "Set up server" to "Server ready". Would a player complain: no. The person knows that RomM is what has to be updated, and has lost no time with copying.

**TC-SETUP-2164.** Somebody who has set up a server presses "Done", and the start page shows that it is done.

**Priority.** A. **Minutes.** 4.

**Precondition.** Somebody goes through "Set up server" for the first time on a PC in a home network, with "Sync over Wi-Fi" on, and has just made the RomM account.

**Steps.**

1. Read "Server ready" and say what is left to do on the PC.
2. Press "Done" and read the start page.
3. Press "Set up server" again, read the page, and press "Done".
4. Stop the server in Docker, and look at the start page for half a minute.

**Expected result.** Does it work: "Server ready" has the address under "Address, if PixelRelay asks", one note, "Keep on and signed in to sync", and "Back", "Options" and "Done". "Done" leads to the start page, where "Set up server" has a green tick and the other two cards have none. The second time "Server ready" comes straight away with the same address. With the server stopped the tick goes. Would a player complain: no. The person sees that the server part is over, and nothing on the page sends them elsewhere.

**TC-SETUP-2165.** Somebody who connects a server on another device sees where its games folder is, and "Done" leads back to the start page.

**Priority.** B. **Minutes.** 4.

**Precondition.** A RomM server on another device of the network, with an account and games, whose library is a shared folder. Somebody has typed its address and chosen its games folder in "Connect server", and both have their ticks.

**Steps.**

1. Press "Connect" and read the page.
2. Press "Done" and read the start page.
3. Press "Transfer games" and read the right end of the bar on the next pages.
4. Go back to the start page, press "Connect server", and read the page.

**Expected result.** Does it work: "Server connected" has the row "RomM" with the device and its address, the row "Games folder" with where it is, each with a green tick, the note "Keep server on to sync", and "Back", "Other server" and "Done". "Done" leads to the start page, where "Connect server" has a green tick. The games go to that server. Pressed again, the card leads to "Server connected". Would a player complain: no. The person sees which server and which folder were taken, and that this part is over.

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
| TC-SETUP-900 | app | PR-SETUP-5.3 | signed out, the app stays where it is and says that no server is connected |
| TC-SETUP-1109 | app | PR-SETUP-5 | with no server connected, Server holds Address alone, saying Not connected with the red mark and Connect |
| TC-SETUP-1110 | app | PR-SETUP-5.3 | Sign out asks first with Cancel highlighted and B as Cancel, and only its own red button signs out, and its row then says Not connected with Connect |
| TC-SETUP-1726 | app | PR-SETUP-5.3 | Reset app takes the server, the folders, Unlock and the earlier saves, leaves every save and game as it was, and the app opens at More with Connect |
| TC-SETUP-3101 | app | PR-SETUP-5.5 | a device the server refuses is not connected on every page, and Connect asks for a code of that server, after which all is as before |
| TC-SETUP-3102 | app | PR-SETUP-5.5 | a save made while the server refuses this device is not called synced after it was approved again before it went up |
| TC-SETUP-3103 | app | PR-SETUP-5.5 | the same of a save on a memory card - made while the server refuses this device, it is not called synced before it went up |
| TC-SETUP-3104 | app | PR-SETUP-5.5 | setup opened again while the server refuses this device does not call it connected, and does not go on with it |
| TC-SETUP-3105 | app | PR-SETUP-5.5 | the server page asks for a code only after Connect was pressed, and leaves it when the server takes this device again |
| TC-SETUP-3106 | app | PR-SETUP-5.5 | between the approval and the end of the first look a page says Checking, and not that the server refuses this device |
| TC-SETUP-3107 | app | PR-SETUP-3.9 | the bar of a console counts the games that are whole and the bytes of the one on its way |
| TC-SETUP-3108 | app | PR-SETUP-3.9 | the row of a console fills while its one game arrives, on both screens |
| TC-SETUP-3111 | app | PR-SETUP-2.1 | a wrong code is told where it was typed, and the field is offered again by itself, now and with Android's next code |
| TC-SETUP-3112 | app | PR-SETUP-2.1 | nothing but an answer that cannot be read is called a wrong code |
| TC-SETUP-3113 | app | PR-SETUP-2.1 | a wrong pairing code is told on the Unlock page, in the row of the code, on both screens |

#### TS-SETUP-5.2 By hand

**Objective.** Prove by hand, on a handheld, that: After connecting to another server, the app sends every save and save state on the device to it, for every emulator.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SETUP-079 | manual | PR-SETUP-5.3 | Sign out and Reset app each say what will be gone and what stays before they are done |

**TC-SETUP-079.** Sign out and Reset app each say what will be gone and what stays before they are done.

**Precondition.** PixelRelay is set up and connected to a server, with synced saves and earlier saves kept.

**Steps.**

1. Open Settings, More.
2. Read the Sign out row and press Sign out.
3. Read the warning and press Cancel.
4. Read the Reset app row and press Reset.
5. Read the warning and press Cancel.
6. Check that the server, the folders and the saves are as before.

**Expected result.** Before anything happens a warning comes up. Sign out? says the app forgets the server and that saves, games and earlier saves stay. Reset app? says the app forgets the server, the folders, Unlock and the earlier saves it kept, and that saves and games stay. Cancel leaves everything as it was. What is then gone after pressing the red button is exactly what the warning named.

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
| TC-FIND-036 | app | PR-FIND-1.6 | an emulator's own folder inside the folder RetroArch saves in is that emulator's, as on a card with one saves folder |
| TC-FIND-037 | app | PR-FIND-1.8 | RetroArch's own PSP core keeps its folder, under its own name or where RetroArch's record shows it played |
| TC-FIND-038 | app | PR-FIND-1.9 | wherever a folder is put and wherever it is moved to, its emulator's saves are found and followed |
| TC-FIND-039 | app | PR-FIND-1.7 | the folder the user gave an emulator in Android's folder picker is its folder, whatever else looks like one |
| TC-FIND-040 | app | PR-FIND-1.7 | whose a folder is comes from evidence, and another emulator's folder inside RetroArch's is not read as RetroArch's |
| TC-FIND-041 | app | PR-FIND-1 | while RetroArch keeps its saves beside the games, a save beside a game is not taken for another emulator's |
| TC-FIND-042 | app | PR-FIND-1.6 | every emulator is found by its own evidence, on whichever storage and in whatever folder that is |
| TC-FIND-043 | pc | PR-FIND-1 | a PlayStation 3 or Vita game folder is not taken for a PSP save |
| TC-FIND-807 | app | PR-FIND-1 | the folder browser opens on the places to start from, the emulator's own first, and lists no SD card where there is none |
| TC-FIND-808 | app | PR-FIND-1.3 | a folder says how many saves, save states, memory cards or games the app finds in it, else how many files, or empty |
| TC-FIND-809 | app | PR-FIND-1.3 | saves are in the folder stood in or in the folders below it, by the emulator's own way of keeping them |
| TC-FIND-810 | app | PR-FIND-1 | the card of the folder stood in says where the saves are, and has Select |
| TC-FIND-950 | app | PR-FIND-1 | the saves of RetroArch's PSP core are no longer listed once their folder is PPSSPP's own |
| TC-FIND-1000 | pc | PR-FIND-1.3 | saves kept beside the games are one tree over every games folder, and only RetroArch's own files in it are saves |
| TC-FIND-1502 | app | PR-FIND-1.10 | the player walks to the folder the saves are in, up and down and by the steps, selects it, and it is the one in use with nothing moved |
| TC-FIND-2007 | app | PR-FIND-1.11 | an emulator is found where it makes its folders in the one the player picked, whether it was installed again or is new, and whatever lies beside |
| TC-FIND-2008 | app | PR-FIND-1.11 | where an emulator's folders lie in a picked one is said once for each, and the others use the picked one itself |
| TC-FIND-2017 | app | PR-FIND-1.9 | a picked folder that was renamed is followed by the saves in it, and a copy with an older save is not taken for it |
| TC-FIND-2018 | app | PR-FIND-1.12 | at a first setup a folder that Android does not name is not taken for an emulator's, whatever is in it |
| TC-FIND-2034 | app | PR-FIND-1.12 | a record of picked folders that cannot be read says nothing, and one that can says also that none was picked |
| TC-FIND-2035 | app | PR-FIND-1.12 | where Android's record of picked folders cannot be read, an emulator is found as without Unlock, at setup and after its folder was moved |
| TC-FIND-2036 | app | PR-FIND-1.12 | whose a picked folder is stays known while Android's record cannot be read, and ends when it says that none was picked |
| TC-FIND-2019 | app | PR-FIND-1.7 | what RetroArch writes 28 seconds after another emulator was left is RetroArch's, though that one is asked about again after it |
| TC-FIND-2020 | app | PR-FIND-1.7 | a file is of the emulator that alone was open when it was written, whichever two follow each other 5, 20 or 40 seconds apart |
| TC-FIND-2021 | app | PR-FIND-1.7 | a folder of RetroArch's that an earlier version took for another emulator's is RetroArch's again at the first look, with no file written |
| TC-FIND-2022 | app | PR-FIND-1.7 | beside the games, a save that is followed for one emulator is never taken for another's, and each one's own is found |
| TC-FIND-2023 | app | PR-FIND-1.7 | and the other way round, a save that is followed for one emulator beside the games is never taken for another's |
| TC-FIND-2024 | app | PR-FIND-1.7 | an emulator that saves in a folder of its own inside RetroArch's is still found there |
| TC-FIND-2025 | app | PR-FIND-1.14 | while an emulator's own folder cannot be read, a folder goes back to RetroArch and nothing is let go of the emulator's own records |
| TC-FIND-2026 | app | PR-FIND-1 | a game that is copied into a games folder is noticed once it is whole |

#### TS-FIND-1.2 On a handheld

**Objective.** Prove on a real handheld that: The app adds a supported emulator that is installed by itself, as soon as it knows where that emulator saves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-044 | device | PR-FIND-1 | s_screens |

**TC-FIND-044.** Every page that can be reached without changing anything opens under its own name, without a crash.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. RetroArch is one of the emulators the app shows.

**Steps.**

1. Open Home, wait up to ten seconds for its heading, take a picture, and read the heading.
2. Do the same for Activity and Settings.
3. Do the same for About and Developer tools.
4. Do the same for the Server step, the game library page and the Unlock page.
5. Do the same for RetroArch's page, its settings and its folder browser.
6. Read the handheld's log for crashes of the app.

**Expected result.** Each page stands under its own name, and a page opened from Settings has its name at the right of the bar. RetroArch's three pages begin with RetroArch and say "Played", "Settings" and "Saves folder". The log has no crash of the app. The pictures are kept for a person to look over.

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
| TC-FIND-2160 | app | PR-FIND-2.4, PR-MATCH-1 | another main games folder picked while a look runs waits for it, and two games of one file name in two folders keep a save each |
| TC-FIND-2161 | app | PR-FIND-2.4 | with another main games folder picked every save beside its game is synced on, each as its own game's |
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
| TC-FIND-801 | app | PR-FIND-2.4 | RetroArch's folder rows have no button, and its cores that keep their own folder stand under Save states |
| TC-FIND-1001 | pc | PR-FIND-2.6 | a folder picked for one game is shown under the game's own name, and what is written to that name lands in the folder |
| TC-FIND-1302 | pc | PR-FIND-2 | a save of another game is never put into the folder that was picked for one game |
| TC-FIND-1300 | pc | PR-FIND-2.8 | the cards in the emulator's slots are followed, and no other card in its folder |
| TC-FIND-1301 | app | PR-FIND-2.9 | a card the player named is left alone, and an older save on the standard card never goes over the one that was synced from it |
| TC-FIND-1504 | app | PR-FIND-2.5 | an emulator installed again and pointed at another folder has the server's saves there before it is played, and the old folder is left as it is |
| TC-FIND-1505 | app | PR-FIND-2.5 | an emulator installed again in a folder with another save asks, and sends no older one as progress |
| TC-FIND-1506 | app | PR-FIND-2.5 | installed again in the same folder an emulator goes on as before, an update changes nothing, and without the unlock its next save says where it is |
| TC-FIND-1507 | app | PR-FIND-2.5 | RetroArch and an emulator that saves in its own app storage are not looked for afresh when they are installed again |
| TC-FIND-2002 | app | PR-FIND-2.5 | an emulator installed again and not opened yet waits for its first save at every place, however sure its old folder was, and its settings name no folder |
| TC-FIND-2003 | app | PR-FIND-2.5 | one save in the new folder of an emulator installed again says where all its saves are now, and none is called synced that is not there |
| TC-FIND-2004 | app | PR-FIND-2.5 | an emulator installed again that saves in its old folder goes on there, and a place without its own folders around it stays that one game's |
| TC-FIND-2005 | app | PR-FIND-2.2 | a folder changed inside the emulator is followed whole by the first save there, and changing it back puts no older save or state over a newer one |
| TC-FIND-2006 | app | PR-FIND-2.2 | an emulator lives where its own folders lie around the saves, by what is there, and a saves folder alone says nothing of its others |
| TC-FIND-2009 | app | PR-FIND-2.8 | the memory cards ARMSX2's own settings name in its two slots are followed through a change of cards and back, and every other card stays as it is |
| TC-FIND-2010 | app | PR-FIND-2.9 | the memory cards ARMSX2's own settings name in its two slots are followed through a change of cards and back, and every other card stays as it is |
| TC-FIND-2011 | app | PR-FIND-2.6 | a folder picked for one game before this app came is that game's by the save in it, and a different one is asked about |
| TC-FIND-2012 | app | PR-FIND-2.6 | a folder that is picked later is seen as the emulator is opened, and one that is no save's folder says nothing |
| TC-FIND-2013 | app | PR-FIND-2.2 | a folder changed inside the emulator is followed before anything is saved there, by the settings it writes, and so is the change back |
| TC-FIND-2014 | app | PR-FIND-2.2 | Azahar's folder is told by the log it makes at every start, not by its settings |
| TC-FIND-2015 | app | PR-FIND-2.2 | which folder an emulator uses is not decided by a copy the player made, by dates that are alike or missing, by this app's own writing, or against a save made since |
| TC-FIND-2016 | app | PR-FIND-2.5 | an emulator taken off together with its folder takes no other that lies on the card, writes in none, and goes on in the one that is picked |

#### TS-FIND-2.2 By hand

**Objective.** Prove by hand, on a handheld, that: The app takes as a game's save the file its emulator was last seen to write, and follows the emulator when it saves in another folder.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-084 | manual | PR-FIND-2.7 | What is saved in a folder picked for one game is the next version of that game's save, and a save from another device comes there |
| TC-FIND-1900 | manual | PR-FIND-2.5 | An emulator installed again with another folder gets its saves there before it is played |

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

**TC-FIND-1900.** An emulator installed again with another folder gets its saves there before it is played.

**Precondition.** Unlock is done. An emulator whose folder the user picks is synced, with saves of two games.

**Steps.**

1. Note the files in its saves folder.
2. Uninstall it, install it again and give it another, empty folder.
3. Open PixelRelay and wait one minute.
4. Look in both folders, and start one of the games.
5. Do the same once more on a handheld without Unlock, and look at the emulator's card before anything is saved.

**Expected result.** With Unlock the saves are in the new folder before a game is started, and the game goes on where it was. The old folder is as it was. Without Unlock the card does not say "Synced" until a game has been saved.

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
| TC-FIND-2027 | pc | PR-FIND-3.1 | after a rename the server's save is put where the emulator reads it, and what it replaces is kept |
| TC-FIND-2028 | pc | PR-FIND-3.3 | a game's file is renamed, and its save lies under the new name with the core it was played with, and no other save moves |
| TC-FIND-2029 | pc | PR-FIND-3.3 | one try of another core moves the save of that game alone, though its line is the newest |
| TC-FIND-2030 | pc | PR-FIND-3.3 | a save that was deleted, alone or with its folder, comes back where it lay, and only a game that never had one here goes by its console's last core |
| TC-FIND-2031 | pc | PR-FIND-3.4 | on a new handheld the saves that came for a core it never used go to the one its console is played with, before they are opened, and stay there |
| TC-FIND-2032 | pc | PR-FIND-3.2 | a game opened in another core for the first time has its save there once RetroArch is closed, in silence, though the core made an empty one |
| TC-FIND-2033 | pc | PR-FIND-3.3 | saves that were taken to another core's folder go on where they came from, with nothing asked, sent, written over or deleted |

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

### PR-FIND-4 An emulator works fully, or it is not synced

#### TS-FIND-4.1 Automated tests

**Objective.** Prove by automated tests that: The app calls an emulator working only after a real save has gone through it on a real device, and every other emulator is not synced.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-121 | pc | PR-FIND-4 | a decision about one emulator's save is carried out on that emulator's card |
| TC-FIND-125 | pc | PR-FIND-4 | a Peanuts Native game's number is read from its own game file, whatever comes first in it |
| TC-FIND-126 | pc | PR-FIND-4 | Peanuts Native's saves are told by their number, and what it keeps beside them is left alone |
| TC-FIND-127 | app | PR-FIND-4.2 | a Switch emulator is Soon, and one added before is no longer looked after |
| TC-FIND-128 | pc | PR-FIND-4 | the list of emulators is well formed, and no app is listed twice |
| TC-FIND-130 | app | PR-FIND-4 | an older list does not bring back an emulator that was taken out |
| TC-FIND-2090 | app | PR-FIND-4.4 | every emulator that is synced says where its versions are published and which one was tested, as the README does |
| TC-FIND-2091 | app | PR-FIND-4.4 | a newer list that names the tested versions is taken as one that does not |
| TC-FIND-131 | app | PR-FIND-4.3 | a newer list of emulators is taken once a day, also on a device where that was once switched off |
| TC-FIND-132 | app | PR-FIND-4.2 | a system whose saves are Soon is never called safe, and its saves are left alone |
| TC-FIND-1100 | app | PR-FIND-4.1 | Emulators holds App storage, Save states, Disko and Earlier saves, and nothing else |

#### TS-FIND-4.2 On a handheld

**Objective.** Prove on a real handheld that: The app calls an emulator working only after a real save has gone through it on a real device, and every other emulator is not synced.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-133 | device | PR-FIND-4.1 | s_every_emulator |
| TC-FIND-134 | device | PR-FIND-4.1 | s_card_wait (armsx2) |
| TC-FIND-135 | device | PR-FIND-4.1 | s_card_wait (nethersx2) |

**TC-FIND-133.** For every emulator that keeps save files, a real save goes up after the emulator is left, Disko says it is synced, and Restore puts the file back byte for byte.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test configuration has one line for each emulator the app calls working with save files: its id, the save's key, one file of that save on the handheld, the game's page, and the emulator's name where a game has saves of several. Each of these emulators is installed and has a real save of its own that is on the server.

**Steps.**

1. Stop the app and turn on its detailed notes for the next hour.
2. For the first emulator, open the game's page as that emulator's page and note the row of the save in use (marked "In use").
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

**Objective.** Prove by hand, on a handheld, that: The app calls an emulator working only after a real save has gone through it on a real device, and every other emulator is not synced.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-136 | person | PR-FIND-4.1 | the README names, for each emulator, the kinds of game file it was checked with |

**TC-FIND-136.** The README names, for each emulator, the kinds of game file it was checked with.

**Precondition.** The README of the build under test is open. The app is open on a handheld, signed in and unlocked, with its home page shown.

**Steps.**

1. Find the blocks of the synced emulators in the README.
2. For each emulator shown on the app's home page, find its block.
3. Read the kinds of game file the block names.

**Expected result.** Every emulator the app shows as working has a block in the README, and the block names the kinds of game file that emulator was checked with.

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
| TC-FIND-802 | app | PR-FIND-6 | with Sync off the rows keep their folders and their buttons, and no row carries a mark |
| TC-FIND-803 | app | PR-FIND-6.2 | an emulator turned off in its settings keeps its folder and its saves, and goes on there when turned on again |
| TC-FIND-1500 | app | PR-FIND-6.1 | sync switched off in the settings is said the same on Home, on the emulator's page and in the settings, and Turn on ends it everywhere |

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
| TC-FIND-149 | app | PR-FIND-7 | an opening without a new save is counted and nothing is shown for it, and a save or a folder chosen ends the count |
| TC-FIND-150 | app | PR-FIND-7.2 | it is flagged at the fifth opening in a row, stays so at every opening after, and a save ends it |
| TC-FIND-151 | app | PR-FIND-7 | without usage access nothing is claimed of an emulator |
| TC-FIND-152 | app | PR-FIND-7 | RetroArch is not asked about while its folder is followed |
| TC-FIND-153 | app | PR-FIND-7 | a wrong folder given here is put right, and Activity says so |
| TC-FIND-800 | app | PR-FIND-7.2 | a folder row is found, waiting or needs the player, and one that needs the player has Unlock or Choose |
| TC-FIND-804 | app | PR-FIND-7.2 | what an emulator needs is one reason, and Unlock comes before Choose |
| TC-FIND-805 | app | PR-FIND-7.2 | an emulator with no new save after five openings is Not synced with Choose at every level, until its folder is chosen |
| TC-FIND-806 | app | PR-FIND-7.2 | a save folder that cannot be reached is Not synced with Choose on the card and on its row, and an emulator switched off asks for nothing |
| TC-FIND-1501 | app | PR-FIND-7.2 | saves found in two folders are said with the same reason and button on Home, on the emulator's page and in its settings, and X opens the browser from each |
| TC-FIND-1503 | app | PR-FIND-7.2 | a locked emulator is unlocked from its row and with X, both leading to the same page, and B back to the settings |
| TC-FIND-3101 | app | PR-FIND-7.5 | after a restart without Wi-Fi and with the SD card out, Home, the emulator and its settings say what the saves wait for, and none asks for a folder |
| TC-FIND-3102 | app | PR-FIND-7.5 | with the SD card out, and after a restart before Wi-Fi was on, Disko stays gray, says what the saves wait for, and asks for no folder |

#### TS-FIND-7.2 By hand

**Objective.** Prove by hand, on a handheld, that: When an emulator was opened five times and no save changed, the app says "Not synced" for it and gives the one action that resolves it.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-154 | manual | PR-FIND-7.3 | Before the fifth opening without a new save nothing is shown |
| TC-FIND-155 | manual | PR-FIND-7.4 | When an update of an emulator changes where it saves, the app follows, and nothing there is called synced before the emulator wrote a save |

**TC-FIND-154.** Before the fifth opening without a new save nothing is shown.

**Precondition.** A development build of PixelRelay is set up with usage access allowed. An emulator's saves are synced. In Developer tools, No new save: hours apart is set to 0 and No new save: openings is 5 in a row.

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

### PR-FIND-8 A game whose saves cannot be synced says so

#### TS-FIND-8.1 By hand

**Objective.** Prove by hand, on a handheld, that: A game that an emulator plays and whose saves the app cannot sync is "Not supported", wherever the game is shown.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-2000 | manual | PR-FIND-8.1 | A game whose saves cannot be synced says "Not supported" everywhere, and is played, downloaded and deleted like any other |
| TC-FIND-2001 | manual | PR-FIND-8.2 | A game that has a save the app syncs is never called not supported |

**TC-FIND-2000.** A game whose saves cannot be synced says "Not supported" everywhere, and is played, downloaded and deleted like any other.

**Precondition.** RetroArch has a Dreamcast game and synced games of other consoles on the handheld. The server has all of them.

**Steps.**

1. Open RetroArch in PixelRelay and find the game in the list, in the grid and with Search.
2. Open its page.
3. Start the game in RetroArch, save in it, and look at Disko beside the game and at the edge. Tap him.
4. Leave RetroArch. Look at its card on Home, at the bottom card and at the notifications.
5. Delete the game on its page and download it again.

**Expected result.** In every place the game has the gray crossed-out cloud, its name in gray and "Not supported", and its page says "Saves stay on this device". Disko has the gray mark and a broken strip, and says "Not supported. Saves won't sync." with nothing to press. RetroArch's card has the mark of its other games, and no card or notification speaks of this one. Deleting and downloading work as for any game.

**TC-FIND-2001.** A game that has a save the app syncs is never called not supported.

**Precondition.** RetroArch has two Sega CD games on the handheld and on the server. None was played.

**Steps.**

1. Look at both games in PixelRelay.
2. Play one with a core that keeps a save for each game, save and leave. Play the other with Genesis Plus GX, save and leave.
3. Look at both games again.

**Expected result.** Before they were played both say "No save yet". Afterward the first is synced and has its save in the list, and the second says "Not supported".

#### TS-FIND-8.2 Automated tests

**Objective.** Prove by automated tests that: A game that an emulator plays and whose saves the app cannot sync is "Not supported", wherever the game is shown.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-FIND-8 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FIND-1508 | app | PR-FIND-8.1 | a game whose saves cannot be synced is not supported, by its emulator, its console, the core it was played with and its kind of file, and any other has no save yet |
| TC-FIND-1509 | app | PR-FIND-8.2 | a save of its own or a save state comes before any list, and one the server lacks says that first |
| TC-FIND-1510 | app | PR-FIND-8.7 | with any one line of the table taken out that console alone changes, and every other game, mark and save is as before |
| TC-FIND-1511 | app | PR-FIND-8.7 | a device that ran while a console was not supported finds and sends its saves once it is, keeps nothing of the time before, and overwrites nothing |
| TC-FIND-1512 | app | PR-FIND-8.7 | no other file of the app names a console, a core or a kind of file as not supported |
| TC-FIND-1513 | app | PR-FIND-8.4 | an emulator used for games that are not supported alone is not said to save somewhere else |
| TC-FIND-1514 | app | PR-FIND-8.4 | a game that is not supported looks the same in the list, the grid, Search, its details and on its page, is opened, downloaded and deleted like any other, and its saves stay on this device |
| TC-DISKO-1734 | app | PR-FIND-8.4 | the bubble of a game that is not supported has its cover, its console and the gray mark, and nothing to press |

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
| TC-MATCH-1000 | pc | PR-MATCH-1.4 | a piece of a game file is exactly the bytes asked for, also from a server that sends the whole file all the same |
| TC-MATCH-1001 | pc | PR-MATCH-1.4 | a page in place of the file, a file that ends too soon, or a refusal is no piece of the game |
| TC-MATCH-1219 | pc | PR-MATCH-1 | an archive renamed on the device takes its save along, though what is in it still has the old name |
| TC-MATCH-1220 | pc | PR-MATCH-1 | an archive renamed and opened before the app saw it has its save back, and an empty start never takes its place |
| TC-MATCH-1221 | pc | PR-MATCH-1 | a game in an archive that is opened the other way is followed where it is written, and gets its saves there |
| TC-MATCH-1222 | pc | PR-MATCH-1 | a game renamed and named back again opens with its newest save, and nothing is asked |
| TC-MATCH-2004 | pc | PR-MATCH-1.9 | a game renamed while one of the games folders cannot be read opens with its save the first time, and nothing is ever asked |
| TC-MATCH-2005 | pc | PR-MATCH-1.9 | whatever a player does one after another with a game that is renamed, its newest progress is in the game and what is called synced is |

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
| TC-MATCH-067 | pc | PR-MATCH-2.2 | nothing is kept for a game the server lacks, and its save does not become the next game's |
| TC-MATCH-068 | pc | PR-MATCH-2 | a game whose save made way has none here until it is back |
| TC-MATCH-069 | pc | PR-MATCH-2.2 | a state recorded before its game's signature was known stays that game's when another takes the name |
| TC-MATCH-1300 | pc | PR-MATCH-2.6 | of two files with one code the one its save is recorded for stays, and before that one the server has |
| TC-MATCH-1301 | pc | PR-MATCH-2.6 | a card save an earlier version noted for the patched copy goes up once as its game's, and never a second time |
| TC-MATCH-1302 | app | PR-MATCH-2.6 | the save of a game and its patched copy goes up though the copy comes first and is not on the server, and not a second time |
| TC-MATCH-1303 | app | PR-MATCH-2.6 | the save of a game and its patched copy is on both games' pages, and is one save |
| TC-MATCH-1316 | app | PR-MATCH-2 | two games of one name that one core plays keep a save each, whichever was played last, and each save arrives with its own game |
| TC-MATCH-1317 | pc | PR-MATCH-2 | a line of RetroArch's list is about the file at its path, and is told by its name only while that file is not here |
| TC-MATCH-1318 | pc | PR-MATCH-2 | saves are counted by game - once for copies in several cores' folders, and twice for one name on two systems |
| TC-MATCH-1319 | app | PR-MATCH-2 | a cover kept from one server is not shown for the game that has its number on the next |

#### TS-MATCH-2.2 On a handheld

**Objective.** Prove on a real handheld that: The app ties each save to the game its emulator made it for, by that emulator's own way of saying which game a save is for.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-071 | device | PR-MATCH-2 | s_every_emulator |

**TC-MATCH-071.** For every emulator that keeps save files, a real save goes up after the emulator is left, Disko says it is synced, and Restore puts the file back byte for byte.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The test configuration has one line for each emulator the app calls working with save files: its id, the save's key, one file of that save on the handheld, the game's page, and the emulator's name where a game has saves of several. Each of these emulators is installed and has a real save of its own that is on the server.

**Steps.**

1. Stop the app and turn on its detailed notes for the next hour.
2. For the first emulator, open the game's page as that emulator's page and note the row of the save in use (marked "In use").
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
| TC-MATCH-074 | manual | PR-MATCH-2.6 | A game and its patched copy with the same code have one save between them: it is on the page of each, and goes up once |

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

1. Open the emulator, tap Disko, press "Sync" and wait until it has ended.
2. Look at the emulator's card and page in PixelRelay.
3. Look for any question or list that asks which game the save belongs to.
4. Look at the server's saves.

**Expected result.** The emulator says Not synced for that save. No page asks which game it is for and nothing offers to repair it. The save is not on the server and no other game received it.

**TC-MATCH-074.** A game and its patched copy with the same code have one save between them: it is on the page of each, and goes up once.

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
| TC-MATCH-098 | pc | PR-MATCH-3.2 | two emulators' saves of one name, for a game the server lacks, are left as they are, and keep apart once the server has the game |
| TC-MATCH-099 | pc | PR-MATCH-3.4 | two clocks cut off in one look are both sent at the next |
| TC-MATCH-100 | pc | PR-MATCH-3.4 | a clock that could not be fetched or put in place yet comes at a later look, over the old one and after a restart |
| TC-MATCH-101 | pc | PR-MATCH-3.4 | a clock still owed is given up when another device's save arrives, and that one's clock comes |
| TC-MATCH-102 | pc | PR-MATCH-3.1 | of a game's saves in several lines of RetroArch's the newest is the save |
| TC-MATCH-103 | pc | PR-MATCH-3.4 | the clock that arrives is the one sent with the save that arrived, not one the server had before |
| TC-MATCH-1002 | pc | PR-MATCH-3.2 | one emulator's line of saves is asked and written as this device, and a pin is noted only when one was made |
| TC-MATCH-1003 | pc | PR-MATCH-3.1 | RetroArch's save of a game is the newest in any of its folders' lines, and each save says which folder it came from |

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
| TC-MATCH-1320 | app | PR-MATCH-4.6 | the last save on a PS2 memory card still goes up after its emulator was taken off, and nothing is written on that card |
| TC-SCREEN-1242 | app | PR-MATCH-4.5 | an emulator that was taken off stands gray with a minus on its corner, is hidden after a question, and nothing in the app leads to a page of it |
| TC-SCREEN-1243 | app | PR-MATCH-4.5 | a page of an emulator that is open as it is taken off the device leads home |
| TC-MATCH-2006 | pc | PR-MATCH-4.4 | a game is deleted while one of the games folders cannot be read, and its save is never called waiting for it, nor is one whose game was never here |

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

1. Open each emulator, tap Disko, press "Sync" and wait until it has ended.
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

### PR-MATCH-5 Only the emulators on the device count

#### TS-MATCH-5.1 By hand

**Objective.** Prove by hand, on a handheld, that: The app looks after the saves of the emulators that are on the device, and of no others.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-1900 | manual | PR-MATCH-5.3 | An emulator that is uninstalled keeps its card, gray, until the player hides it |
| TC-MATCH-1901 | manual | PR-MATCH-5.2 | What was saved last in an emulator still reaches the server when it is uninstalled |
| TC-MATCH-1902 | manual | PR-MATCH-5.6 | Nothing in the app leads to an emulator that is not installed, or counts it |
| TC-MATCH-1903 | manual | PR-MATCH-5.7 | Installed again, an emulator is back by itself with its history and its saves |
| TC-MATCH-1904 | manual | PR-MATCH-5.9 | A card that is out, a lock or an update does not make an emulator uninstalled |

**TC-MATCH-1900.** An emulator that is uninstalled keeps its card, gray, until the player hides it.

**Precondition.** An emulator with synced saves of two games is installed. Its saves on the server, and its folder where it keeps one outside its app storage, are listed with their sizes and dates.

**Steps.**

1. Uninstall the emulator and open PixelRelay on Home, in both views.
2. Move the highlight onto its card, and away from it.
3. Press A on the card, then B.
4. Tap the minus on its corner and choose "Hide".
5. Close the app and open it again.
6. List the saves on the server and in the folder again.

**Expected result.** The card stays in its place, gray, with "Not installed" and no tick. The minus is there only while the highlight is on the card. A and the minus ask "Hide" or "Cancel", and B leaves the card. After "Hide" the card is gone and stays away. The saves on the server and in the folder are the same as before.

**TC-MATCH-1901.** What was saved last in an emulator still reaches the server when it is uninstalled.

**Precondition.** An emulator that keeps its saves in a folder of the handheld is installed and synced. Wi-Fi is off.

**Steps.**

1. Play a game in it, save and leave.
2. Uninstall the emulator.
3. Switch Wi-Fi on and wait one minute.
4. Look at the game's saves on the server.

**Expected result.** The last save is on the server. No other save is changed.

**TC-MATCH-1902.** Nothing in the app leads to an emulator that is not installed, or counts it.

**Precondition.** One game has a save in two emulators, and a row in Activity for each. One of the two is uninstalled.

**Steps.**

1. Open the game in the other emulator, in the list and on its page.
2. Search on Home for a game that only the uninstalled emulator plays.
3. Read the row "Emulators" in Settings.
4. Send a newer save of the game for the uninstalled emulator from a second handheld, and wait one minute.
5. Open Activity and press A on the row of the uninstalled emulator.

**Expected result.** "Also in" does not name the uninstalled emulator and does not count it. Search does not find the game. The number of emulators found is one less. No save arrives, and no card, mark or notification speaks of it. Its row in Activity is there, says that it is not installed, and opens nothing.

**TC-MATCH-1903.** Installed again, an emulator is back by itself with its history and its saves.

**Precondition.** An emulator was uninstalled and its card was hidden. The server has saves of two games of it, and both games are on the handheld.

**Steps.**

1. Install the emulator again, open it once and set it up.
2. Open PixelRelay on Home.
3. Open one of the games in the app, and then in the emulator.

**Expected result.** The card is back in its place with its usual mark. The earlier saves of the game are listed. The newest save of each game is in the emulator. No question was asked.

**TC-MATCH-1904.** A card that is out, a lock or an update does not make an emulator uninstalled.

**Precondition.** An emulator keeps its saves on a card that can be taken out.

**Steps.**

1. Take the card out and open PixelRelay on Home.
2. Put the card back.
3. Update the emulator to another version, and look at Home while it is updated and after.

**Expected result.** At no moment does its card say "Not installed". With the card out it says that the folder cannot be reached.

#### TS-MATCH-5.2 Automated tests

**Objective.** Prove by automated tests that: The app looks after the saves of the emulators that are on the device, and of no others.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-MATCH-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-MATCH-1304 | app | PR-MATCH-5.9 | an emulator is gone only when Android has said so twice some time apart, or says that it was removed |
| TC-MATCH-1305 | app | PR-MATCH-5.5 | for an emulator that is not installed nothing is written, and the other emulator of the same game goes on unchanged |
| TC-MATCH-1306 | app | PR-MATCH-5.2 | what was last saved in an emulator still reaches the server after it was taken off, and before that it cannot be hidden |
| TC-MATCH-1307 | app | PR-MATCH-5.7 | installed again an emulator is back by itself, hidden or not, with its missing save, and a new empty one never goes over the server's |
| TC-MATCH-1308 | app | PR-MATCH-5.5 | RetroArch that is not installed is left alone in the same way |
| TC-MATCH-1309 | app | PR-MATCH-5.11 | an emulator whose sync was off when it was taken off keeps its gray card, says that its saves are on this device, and sends nothing |
| TC-MATCH-1310 | app | PR-MATCH-5.10 | a last save that went with its emulator is never said to be on the server, and its card can be hidden all the same |
| TC-MATCH-1311 | app | PR-MATCH-5.12 | a locked last save that cannot be read does not keep the gray card for good |
| TC-MATCH-1312 | app | PR-MATCH-5.12 | a save that waits for a choice, or fails at every look, is not said to be on the server when its emulator is gone, and does not keep its card |
| TC-MATCH-1313 | app | PR-MATCH-5.12 | a save state that never goes up does not keep the gray card, and nothing says that everything is on the server |
| TC-MATCH-1315 | app | PR-MATCH-5.12 | the gray card and its question say where the saves are when sync was off or when some may not have reached the server |
| TC-MATCH-2000 | pc | PR-MATCH-5.10 | a card's last save that never went up is sent from the copy kept here, without its card, and over no other save |
| TC-MATCH-2001 | app | PR-MATCH-5.10 | a last save that went with its emulator's own storage goes up by itself from the copy the app kept, and nothing is written here |
| TC-MATCH-2002 | app | PR-MATCH-5.10 | the copy kept of a save whose emulator is gone never goes over another save, and one that looks wrong stays |
| TC-MATCH-2003 | app | PR-MATCH-5.7 | installed again before the server is back, its last save is put back and goes up once, with no question |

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
| TC-SYNC-1007 | pc | PR-SYNC-1.1 | a save is fetched as this device, and a fetch the server refuses is an error |
| TC-SYNC-1016 | app | PR-SYNC-1.4 | Pause from the notification holds every save and says so, and Resume sends what waited |
| TC-SYNC-3101 | app | PR-SYNC-1.4 | while everything is paused one card says so on every page, no emulator says that its sync is off, and Resume ends it |
| TC-SYNC-3103 | app | PR-SYNC-1.4 | what answers the player's own press stands above Paused while everything is paused, and never above Unlock, Choose or Games not found otherwise |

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
| TC-SYNC-021 | pc | PR-SYNC-2 | old progress written after a fetch is asked about unless the emulator was closed then, or it or the game was started before the write |
| TC-SYNC-2091 | pc | PR-SAFE-2.7 | progress made from the save that was put in place is never asked about, however the emulator was closed |
| TC-SYNC-2092 | app | PR-SAFE-2.7 | a game left open behind a newer save that writes its old progress only as it quits is asked about, and the newer save stays on the server |
| TC-SYNC-022 | pc | PR-SYNC-2.6 | a save is not written while its emulator is open, and is written once it closes |
| TC-SYNC-023 | pc | PR-SYNC-2 | a game that saves its old progress over a save fetched under it is a conflict, not progress |
| TC-SYNC-2090 | pc | PR-SYNC-2 | old progress over a save fetched under a game that may still be open is a conflict, where the device does not say whether it is |
| TC-SYNC-024 | app | PR-SYNC-2.9 | a save sent by another device is noticed without being told |
| TC-SYNC-025 | app | PR-SYNC-2.9 | a memory card save sent by another device is noticed without being told, and Disko does not call the earlier one synced |
| TC-SYNC-026 | app | PR-SYNC-2.1 | a save written as its emulator closes is looked at again in seconds |
| TC-SYNC-027 | app | PR-SYNC-2.3 | a save written while its emulator stays open is looked at in seconds, every time |
| TC-SYNC-028 | app | PR-SYNC-2.2 | a look asked for one emulator sees to that emulator alone, and asks the server for no games again |
| TC-SYNC-029 | app | PR-SYNC-2 | a save is read a second after its emulator was left, and two seconds after it was written while open |
| TC-SYNC-030 | app | PR-SYNC-2 | a save written while everything is being looked at is seen to before the rest, and the rest still is |
| TC-SYNC-031 | app | PR-SYNC-2.2 | another device is told which emulator's save went, and looks at that one alone |
| TC-SYNC-032 | pc | PR-SYNC-2.1 | an emulator that was left is noticed however late Android says so, and once |
| TC-SYNC-033 | pc | PR-SYNC-2.8 | the first change after a rest is read in seconds, and so is every change after it |
| TC-SYNC-034 | pc | PR-SYNC-2.5 | a file time ahead of the clock is confirmed by a second look, not waited on forever |
| TC-SYNC-035 | pc | PR-SYNC-2.5 | a file time ahead of the clock that keeps changing keeps waiting |
| TC-SYNC-036 | pc | PR-SYNC-2 | the old save being taken away as this app puts the new one in its place is not news of the emulator |
| TC-SYNC-037 | app | PR-SYNC-2.4 | waking the device or its network coming back starts no look unless a save changed |
| TC-SYNC-1005 | pc | PR-SYNC-2.2 | the newest save of one game is asked for by that game alone, and another game's or another line's is not it |
| TC-SYNC-1006 | pc | PR-SYNC-2.4 | the mark of the server's saves changes when a save is added or replaced, and not with the order they are listed in |
| TC-SYNC-1010 | pc | PR-SYNC-2.4 | the mark of the server's card saves changes when a game's current save does, and not with their order |
| TC-SYNC-1015 | app | PR-SYNC-2 | Sync asked of the service is a look at once, and the service stays to be started again |
| TC-SYNC-1017 | app | PR-SYNC-2.4 | the screen coming on asks the server whether a save changed, and a look follows only when one did |
| TC-SYNC-1018 | app | PR-SYNC-2.4 | the network coming back asks the same question, and the network that was there at the start is not one coming back |
| TC-SYNC-1200 | pc | PR-SYNC-2.7 | a save on a card goes up two seconds after it was written while its emulator is open, and a newer one still waits for it to close |
| TC-SYNC-1201 | pc | PR-SYNC-2.5 | a save on a card that looks half written is neither sent nor asked about before a quiet minute |
| TC-SYNC-1202 | pc | PR-SYNC-2.8 | a second save on a card soon after the first goes in seconds too |
| TC-SYNC-1203 | app | PR-SYNC-2.3 | a save on a memory card is noticed and sent while its emulator is open, and Sync pressed at once waits out the writing and sends it |
| TC-SYNC-1206 | app | PR-SYNC-2.7 | an emulator counts as open while it has a screen, and an empty process of it holds nothing |
| TC-SYNC-1207 | app | PR-SYNC-2.9 | a save another device sends right after this one's own is noticed |
| TC-SYNC-1208 | app | PR-SYNC-2.8 | the few seconds a save waits count from its writing, not from its being noticed |
| TC-SYNC-1209 | app | PR-SYNC-2.3 | a save an emulator writes in an ordinary folder is asked about while it is open, and one that a look has seen is no news |
| TC-SYNC-1211 | app | PR-SYNC-2.1 | a look for one PS2 emulator leaves the other's memory cards alone |
| TC-SYNC-1216 | app | PR-SYNC-2 | a look at one emulator goes before a look at everything, whether both are due or one waits for the other |
| TC-SYNC-1217 | app | PR-SYNC-2 | a memory card comes whole through its packed form, and one that is cut short, damaged or of another size does not |
| TC-SYNC-1204 | app | PR-SYNC-2.9 | with Disko switched off a save another device sent is noticed while a game is open |
| TC-SYNC-2026 | app | PR-SYNC-2.9 | whose saves another device changed is told, so that no other emulator is gone through, and what is more than that is a look at everything |
| TC-SYNC-2028 | app | PR-SYNC-2.2 | a save from another device waits for no other emulator, is in place at once, and is said to be |
| TC-SYNC-2030 | app | PR-SYNC-2.8 | a save written while everything is being looked at goes once it was left alone, and not after everything was begun again |
| TC-SYNC-2031 | app | PR-SYNC-2.8 | a look at everything makes way before it asks for the games or reads the saves |
| TC-SYNC-2032 | app | PR-SYNC-2.8 | what a look has seen to while others waited for it is not gone through once more for each of them |
| TC-SYNC-2033 | app | PR-SYNC-2.8 | an emulator that saves again and again keeps nothing else waiting for ever, and no save of it is read half |
| TC-SYNC-2034 | app | PR-SYNC-2.10 | everybody who asked for a folder hears of it, each the kinds it asked for, in whatever order they asked and ask again |
| TC-SYNC-2035 | app | PR-SYNC-2.10 | what one no longer asks for is still heard by the other, a folder nobody asks for is let go of, and one that stays is never set anew |
| TC-SYNC-2036 | app | PR-SYNC-2.10 | one folder written in two ways is one folder |
| TC-SYNC-2037 | app | PR-SYNC-2.10 | a folder that is gone is told to all, and heard again once it is back |
| TC-SYNC-2038 | app | PR-SYNC-2.10 | a save that lies beside its game is heard as it is written, also after the watch on the games was set anew |
| TC-SYNC-2040 | app | PR-SYNC-2.11 | without Usage access an emulator nobody tells of is asked about now and then and as the screen goes off, and looked at alone when it saved |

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

**Objective.** Prove by automated tests that: The app finds out in seconds that the server cannot be reached, says so once when it lasts, and sends the recorded saves when it is back.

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
| TC-SYNC-1021 | app | PR-SYNC-4.1 | a short break of the connection is not shown, and a server that stays away is said once, everywhere together, also while a look still goes through the emulators |
| TC-SYNC-052 | app | PR-SYNC-4 | away from the server, the games are its kept list, and no game's files are asked about |
| TC-SYNC-053 | pc | PR-SYNC-4.2 | away from the server a change waits, and while paused nothing moves |
| TC-SYNC-054 | pc | PR-SYNC-4.2 | a save is captured on the device even when the upload cannot reach the server |
| TC-SYNC-055 | pc | PR-SYNC-4.2 | a save made away from the server is recorded and sent later |
| TC-SYNC-056 | pc | PR-SYNC-4.2 | a save changed away from the server and then missing comes back as it was played, not as the server has it |
| TC-SYNC-2093 | app | PR-SYNC-4.4 | away from the server a locked emulator is left alone, and home again its newest save goes up by itself |
| TC-SYNC-2094 | app | PR-SYNC-4.4 | a locked emulator played on both handhelds while this one was away is asked about at home |
| TC-SYNC-2095 | app | PR-SYNC-4.4 | a locked emulator is asked about while it is open and its save goes up during the game, and not while the server is away |
| TC-SYNC-2096 | app | PR-MATCH-5 | an emulator that was left alone while away and is taken off before it was looked at is never said to be on the server |
| TC-SYNC-057 | pc | PR-SYNC-4.3 | an answer that is not a list is trouble, never an empty server |
| TC-SYNC-1000 | pc | PR-SYNC-4 | a call that needs a paired device is not made without one |
| TC-SYNC-1001 | pc | PR-SYNC-4.3 | a refused question is an error with the server's number and reason, and never the token |
| TC-SYNC-1002 | pc | PR-SYNC-4.3 | an answer with a part missing is an error that names the part |
| TC-SYNC-1003 | pc | PR-SYNC-4 | the server is not followed to another address |
| TC-SYNC-1011 | pc | PR-SYNC-4 | what is sent arrives as it was sent, and an answer that is an error is given with its number and its words |
| TC-SYNC-1020 | pc | PR-SYNC-4.2 | the server's lists kept on the device come back as they were written, and a list that is missing or damaged is none |
| TC-SYNC-1210 | app | PR-SYNC-4 | a network that is back before the server can be reached is asked through again, and the save that waited goes |
| TC-SYNC-2002 | pc | PR-SYNC-4.1 | short breaks of the connection change nothing, and a long one changes all once, and so does its end |
| TC-SYNC-2007 | pc | PR-SYNC-4.1 | the player's own question is answered at once, and an app started anew goes on with what it said |
| TC-SYNC-2008 | pc | PR-SYNC-4.1 | a handheld that slept does not wake with a warning, and one that was away before it slept still says so |
| TC-SYNC-2010 | app | PR-SYNC-4.1 | short breaks change nothing on any place, a long one changes all once, and so does its end |
| TC-SYNC-2012 | app | PR-SYNC-4.1 | a save made in a break is on its way at once and says that the server is away only once the break has lasted, and with the server known to be away from the beginning |
| TC-SYNC-2014 | app | PR-SYNC-4.1 | an answer that is an error counts as none, for the save files as for the list of games |
| TC-SYNC-2015 | app | PR-SYNC-4.1 | the player's own Sync is answered as soon as its tries are over |
| TC-SYNC-2016 | app | PR-SYNC-4.1 | an app started anew while the server is away goes on saying so, and one that knew it reached does not start with a warning |
| TC-SYNC-2018 | app | PR-SYNC-4.1 | the app counts by a clock that no change of the time of day moves |
| TC-SYNC-2023 | app | PR-SYNC-4.1 | the network is back before the server can be reached - it is asked again within seconds, also after the break was said, and not for ever nor with the screen off |

#### TS-SYNC-4.2 On a handheld

**Objective.** Prove on a real handheld that: The app finds out in seconds that the server cannot be reached, says so once when it lasts, and sends the recorded saves when it is back.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SYNC-058 | device | PR-SYNC-4 | s_offline |

**TC-SYNC-058.** With the server out of reach the app says so once the break has lasted, the save waits without being called synced, and it goes by itself when the server is back.

**Precondition.** A handheld with the debug build is connected by a USB cable (its Wi-Fi is switched off during the test), signed in and unlocked. The test save is in sync with the server and the stand-in second device.

**Steps.**

1. Open the app's home page.
2. Switch the handheld's Wi-Fi off and wait four seconds.
3. Change the test save on the handheld.
4. Stop the app and start it again.
5. Wait up to 50 seconds for the bottom card on Home to say "Server not reached", and take a picture.
6. Wait ten seconds and read the state the app records for the test save.
7. Open the test game's page, read its bottom card, and take a picture.
8. Switch the Wi-Fi on again and press Home.
9. Wait up to 90 seconds for the save's state to change.
10. Run one sync pass on the stand-in device and read the last four bytes of its test save.
11. Stop the app, start it again, and wait until it finishes a pass; then read the Wi-Fi setting and the activity list since that moment.
12. Open the Activity page and count the lines about being offline or the server not being reached.

**Expected result.** The bottom card on Home says "Server not reached" and "Saves sync when it is back" within 50 seconds. The save is recorded as WAITING_FOR_SERVER, not as synced. The game's page opens and its bottom card says the same. With Wi-Fi back, the save becomes SENT or IN_SYNC within 90 seconds without anything being pressed, and the stand-in device holds the new save. Afterward Wi-Fi is on and the activity list reports nothing about a folder for the last pass, so the unlock still works. The Activity page shows at most one line about being offline.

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
| TC-SYNC-068 | pc | PR-SYNC-5 | the same game here under two names, and the save of the second is kept and said |
| TC-SYNC-069 | app | PR-SYNC-5.2 | an emulator that lost every save at once gets them back, and one whose look failed is not called synced until a look goes well |
| TC-SYNC-070 | app | PR-SYNC-5.2 | while the server is away or refuses this device nothing is called synced, and its games are still known |
| TC-SYNC-950 | app | PR-SYNC-5.2 | app storage that could not be opened since a restart is not within reach, and its emulator is not called synced until it opens again |
| TC-SYNC-1004 | pc | PR-SYNC-5.1 | the server's saves are read by line, the newest of each game, and one without a checksum is passed over |
| TC-SYNC-1008 | pc | PR-SYNC-5.1 | the server is told that a device holds a save it did not fetch |
| TC-MATCH-1314 | app | PR-SYNC-5.1 | the saves of an installed emulator are not called synced once its folder in app storage is gone |
| TC-DISKO-1610 | app | PR-SYNC-5 | over its own list an emulator with a save that waits for the player is not called synced |
| TC-SYNC-1219 | app | PR-SYNC-5 | an emulator counts as open only while it is on the screen, and a save just made there is on its way until it was looked at |
| TC-SCREEN-1721 | app | PR-SYNC-5.1 | an emulator's card says nothing is synced from the moment a save is written until the look that saw to it, nor while a save is on its way |
| TC-SCREEN-1722 | app | PR-SYNC-5.1 | Home in view on a second screen follows a save from the moment it is written |
| TC-SYNC-2000 | pc | PR-SYNC-5.1 | a save is synced with proof alone, whatever else is so of it |
| TC-SYNC-2001 | pc | PR-SYNC-5.3 | what is said of a save is its one reason, and of several the one that matters most to the player |
| TC-SYNC-2003 | pc | PR-SYNC-5.4 | one save makes two changes, and several in a row stay on their way until it is quiet |
| TC-SYNC-2004 | pc | PR-SYNC-5.5 | synced goes the moment a save is written, also in the middle of a break, and never comes before the proof |
| TC-SYNC-2005 | pc | PR-SYNC-5.6 | a transfer that fails is tried again before it is said, and one that is through at the second try was never failed |
| TC-SYNC-2006 | pc | PR-SYNC-5.4 | work that is over within a second is not shown, and what is shown stands for two |
| TC-SYNC-2009 | pc | PR-SYNC-5.4 | it is known when something shown may change by itself |
| TC-SYNC-2011 | app | PR-SYNC-5.3 | one save makes two changes at every place, and is not called synced before the server has it |
| TC-SYNC-2013 | app | PR-SYNC-5.6 | a transfer that breaks off is tried again before anything is said, and said after three tries |
| TC-SYNC-2017 | app | PR-SYNC-5.1 | a memory card's save the server gives no answer for is not called synced once the break has lasted |
| TC-SYNC-2019 | pc | PR-SYNC-5.4 | the clock it was given is the only one it goes by, and what is gone is forgotten |
| TC-SYNC-2020 | app | PR-SYNC-5.3 | a game with several saves of which none is known to be in use is not synced, the same at every place |
| TC-SYNC-2021 | app | PR-SYNC-5.3 | a save state that cannot go is not synced, the same at every place, and never a game with no save yet |
| TC-SYNC-2022 | app | PR-SYNC-5.6 | a save that was gone and comes back starts anew, and its old failures do not speak for it |
| TC-SYNC-2024 | pc | PR-SYNC-5.4 | a save whose game was not compared with the server's is on its way only while they are being compared |
| TC-SYNC-2025 | app | PR-SYNC-5.7 | saves in a folder its emulator was never seen to write in are said to be not synced in the same way on Home, on the game and at Disko, until one save in the game |
| TC-SYNC-2029 | app | PR-SYNC-5.7 | while it is not known for which game a folder was picked only the games saved since are called synced, and one save in that game settles it for all |
| TC-SYNC-2039 | app | PR-SYNC-5.1 | an emulator nobody tells the app of is looked at as the app is opened, and is not called synced before |
| TC-SYNC-3102 | app | PR-SYNC-5.7 | after a folder was chosen by hand Home and the game say to save once in the game, until one save there settles it |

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
| TC-SYNC-1009 | pc | PR-SYNC-6.1 | the card saves of many games are asked for together, a hundred to a question, each game once |
| TC-SYNC-1212 | pc | PR-SYNC-6 | a card is read again only when it has changed, and always while its time is of the last seconds |
| TC-SYNC-1218 | pc | PR-SYNC-6 | a card that is kept takes a small part of its size, and is read back as it was |
| TC-STATE-1308 | pc | PR-SYNC-6.2 | a state in step whose record does not say where it lies is noted once, and is no new one at every look |
| TC-SYNC-2027 | app | PR-SYNC-6.4 | what this device sends itself is no news from the server, also when it is asked in the middle of the look that sends it |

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
| TC-SYNC-1012 | app | PR-SYNC-7.1 | the service looks as it starts, with nothing pressed, and a save that waited is sent |
| TC-SYNC-1013 | app | PR-SYNC-7.1 | until setup is finished the service is not started, and from then on every start of the device starts it |
| TC-SYNC-1014 | app | PR-SYNC-7 | a look or a pause asked for from anywhere in the app reaches the service as its own word |
| TC-SYNC-1019 | app | PR-SYNC-7 | a service that was stopped asks nothing more when the screen comes on |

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
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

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
| TC-SAFE-002 | pc | PR-SAFE-1 | two or three devices through random plays and syncs never lose a save, never repeat themselves, never fail |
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
| TC-SAFE-1100 | app | PR-SAFE-1.2 | on Earlier saves right is plus and left is minus through 5, 10, 20 and 50, with minus dimmed at 5 and plus at 50 |
| TC-SAFE-2017 | pc | PR-SAFE-1.3 | with their folder out of the look, no save that lies there is written over, a newer one goes up, and two that changed are asked about |
| TC-SAFE-2018 | pc | PR-SAFE-1.3 | a save that lies where the server's would go is compared with it, though nothing is recorded of it |
| TC-SAFE-2019 | pc | PR-SAFE-1.3 | an emulator's own folder that falls out of the look has nothing written over in it, and a save that is gone still comes back |
| TC-SAFE-2020 | pc | PR-SAFE-1.3 | a save state whose folder falls out of the look is not written over either |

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
9. Open the test game's page and read its bottom card.

**Expected result.** The app is off before the other device sends. After the pass the app records the save as CONFLICT. The save on the handheld still ends with the handheld's own mark. The bottom card on the game's page says "Two different saves" and "Pick the one to play · Both are kept", with this device's save and the other one as tiles. A picture of the home page is kept for a person to look at.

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
| TC-SAFE-144 | app | PR-SAFE-2.2 | the two saves of a choice are each named by its time, then its device, then its size |
| TC-SAFE-145 | app | PR-SAFE-2.2 | a waiting choice comes up in the bottom card with its two saves, and goes once it is answered |
| TC-SAFE-1000 | pc | PR-SAFE-2.1 | a save is sent to its emulator's line, with overwrite only when that was chosen, and a name with a quote in it stays one name |
| TC-SAFE-1001 | pc | PR-SAFE-2.1 | a refused save is a conflict when the server's newest is another, also when its list cannot be read |
| TC-SAFE-1008 | pc | PR-SAFE-2.1 | RetroArch's save goes to the line of the folder it was made in, and a first save is not sent beside another device's |
| TC-SAFE-1501 | app | PR-SAFE-2.2 | of two different saves the one that is pressed is the one in use, the other stays in the list, and the card goes |
| TC-SAFE-1213 | app | PR-SAFE-2 | the server's save picked while the emulator is open is put in place once it is closed, and not asked about again |
| TC-DISKO-1611 | pc | PR-SAFE-2 | an app that was closed by this one is off the screen at once, until it comes up again |
| TC-SAFE-2000 | app | PR-SAFE-2.2 | a choice made without the server is kept and carried out once it answers, and asked again when one of the two has changed |
| TC-SAFE-2001 | app | PR-SAFE-2.4 | the server's empty save is put in place when the player picks it, and the one here is kept in the history first |
| TC-SAFE-2002 | pc | PR-SAFE-2.2 | a choice about a card's save made without the server is kept, carried out later, and asked again when either has changed |
| TC-SAFE-2004 | app | PR-SAFE-2.5 | a save that was picked is on its way at once at every place, without the whole list of games, and nothing stays so once the pick is over |
| TC-SAFE-2006 | pc | PR-SAFE-2.4 | the server's save can be picked over the one on the card also when nothing is in it, and the one that was there can be put back |
| TC-SAFE-2022 | app | PR-SAFE-2.1 | a save of melonDS made where an older one lay is asked about, with nothing sent or written |
| TC-SAFE-2023 | app | PR-SAFE-2.1 | a save of melonDS made where a newer one lay is asked about, with nothing sent or written |
| TC-SAFE-2024 | app | PR-SAFE-2.1 | a save of melonDS made where none lay is asked about, with nothing sent or written |
| TC-SAFE-2025 | app | PR-SAFE-2.1 | a save of melonDS made where the same one lay goes up unasked |
| TC-SAFE-2026 | app | PR-SAFE-2.1 | a save of PokeDaisy made where an older one lay is asked about, with nothing sent or written |
| TC-SAFE-2027 | app | PR-SAFE-2.1 | a save of PokeDaisy made where a newer one lay is asked about, with nothing sent or written |
| TC-SAFE-2028 | app | PR-SAFE-2.1 | a save of PokeDaisy made where none lay is asked about, with nothing sent or written |
| TC-SAFE-2029 | app | PR-SAFE-2.1 | a save of PokeDaisy made where the same one lay goes up unasked |
| TC-SAFE-2030 | app | PR-SAFE-2.1 | a save made in RetroArch's new folder, where an older one lay, is asked about, and nothing is sent or written |
| TC-SAFE-2031 | app | PR-SAFE-2.1 | a save made in RetroArch's new folder, where none lay, is asked about, and nothing is sent or written |
| TC-SAFE-2032 | app | PR-SAFE-2.1 | a save made in a folder that was picked for one game, where an older save lay, is asked about and written over nothing |
| TC-SAFE-2036 | pc | PR-SAFE-2.2 | the save of a card that was shown is the one sent, whatever the card holds by then |
| TC-SAFE-2037 | pc | PR-SAFE-2.2 | after a rename the save that was shown is the one sent, the emulator's file holds it, and the file from before is left |
| TC-SAFE-2039 | pc | PR-SAFE-2.2 | a save made since the question is neither sent for the one that was shown nor written over, and it is asked again with it |
| TC-SAFE-2040 | pc | PR-SAFE-2.2 | a save made since the question is never written over by the one that was shown, also when it is kept already |
| TC-SAFE-2041 | pc | PR-SAFE-2.2 | a save made since another was held is never written over by it, also when a look has kept it |
| TC-SAFE-2042 | pc | PR-SAFE-2.2 | the save that was shown is put back from what is kept when the file holds an older one again |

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
9. Open the test game's page and read its bottom card.

**Expected result.** The app is off before the other device sends. After the pass the app records the save as CONFLICT. The save on the handheld still ends with the handheld's own mark. The bottom card on the game's page says "Two different saves" and "Pick the one to play · Both are kept", with this device's save and the other one as tiles. A picture of the home page is kept for a person to look at.

**TC-SAFE-043.** Keeping this device's save in a clash sends it, and the other device takes it.

**Precondition.** s_clash has just run on the same handheld: the test save stands as a conflict, and the handheld holds its own version of it.

**Steps.**

1. Read the last four bytes of the test save on the handheld.
2. Open the test game's page in the app.
3. Take a picture of the page.
4. On the bottom card, press the tile that says "This device".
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
| TC-SAFE-066 | pc | PR-SAFE-3 | a first file with no data is no save, and the first real one after it goes up |
| TC-SAFE-067 | pc | PR-SAFE-3.2 | a first save that is mostly filler is still uploaded |
| TC-SAFE-068 | pc | PR-SAFE-3.1 | a sparse save that is wiped is held |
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
| TC-SAFE-1218 | pc | PR-SAFE-3 | a save cut short that still holds data is smaller, and one that holds nothing is blank |
| TC-SAFE-2007 | pc | PR-SAFE-3.2 | a new save that is nothing but filler and is then cleared or written in for the first time is ordinary progress |
| TC-SAFE-2008 | pc | PR-SAFE-3.2 | the first minute of a game that was never saved in does not send the filled file, holds nothing and asks nothing |
| TC-SAFE-2009 | pc | PR-SAFE-3.2 | a real save on the server goes over the filled file without a question, and nothing is held where an earlier version had sent one |
| TC-SAFE-2010 | pc | PR-SAFE-3.1 | a real save that is wiped is held, whatever it is wiped with and whatever its empty space is made of |
| TC-SAFE-2011 | pc | PR-SAFE-3.2 | a file of nothing but filling holds nothing, whatever it is filled with, and one with a few real bytes is a save |
| TC-SAFE-2012 | pc | PR-SAFE-3.2 | a handheld where the game was only opened gives way to the save of the one where it was played, with nothing asked, whichever came first |
| TC-SAFE-2013 | pc | PR-SAFE-3.2 | an untouched file that is on the server already gives way to a real save, and is never put over one |
| TC-SAFE-2014 | pc | PR-SAFE-3.2 | the first real save on an empty card or behind a game's header goes up with nothing held, and a full one replaced by another is held |
| TC-SAFE-2015 | pc | PR-SAFE-3.2 | whatever a new save is filled with and whatever header stands in it, its first real save is never held, and a real one that is lost always is |
| TC-SAFE-2016 | pc | PR-SAFE-3.2 | a small real save in such a file is sent, and two of them are asked about |
| TC-SAFE-2044 | pc | PR-SAFE-3.2 | a new game started and first saved in without a connection goes up once it is back, with nothing asked |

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
| TC-SAFE-1101 | app | PR-SAFE-4.5 | a smaller number of earlier saves asks once, naming the number, with the row as it was, and not again until the part was left |
| TC-SYNC-1205 | pc | PR-SAFE-4.4 | a game that saves all the time does not push the saves of other days out of the history |
| TC-SAFE-1502 | pc | PR-SAFE-4.2 | an empty save that was deleted is not put back, and one with something in it is |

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
| TC-SAFE-100 | pc | PR-SAFE-5.2 | 3 restoring and then restoring back gives the original bytes and sync leaves them alone |
| TC-SAFE-101 | pc | PR-SAFE-5.1 | 1 a restored version survives an ordinary sync pass |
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
| TC-SAFE-146 | app | PR-SAFE-5 | the right side of a save's row holds In use, Restore, a bar or Restored, and a save state's row holds nothing |
| TC-SAFE-147 | app | PR-SAFE-5.3 | a restore that cannot start says Game still open, and one that failed says Not restored with the one reason |
| TC-SAFE-1002 | pc | PR-SAFE-5.1 | a game's versions are listed newest first under their own name, each with the device that sent it |
| TC-SAFE-1003 | pc | PR-SAFE-5.1 | versions are still listed when the server no longer knows this device |
| TC-SAFE-1004 | pc | PR-SAFE-5 | a version is kept by pinning the place in the history that holds it, and one that cannot be found is not pinned |
| TC-SAFE-1005 | pc | PR-SAFE-5 | a pin is let go of only once its version is an ordinary earlier one, and stays when the server cannot say |
| TC-SAFE-1006 | pc | PR-SAFE-5 | a save's own name is its file name without the time the server wrote into it |
| TC-SAFE-1500 | app | PR-SAFE-5.2 | an earlier save is restored with one press, the save it replaced can be restored in turn, and the page opened again says which is in use |
| TC-SAFE-2003 | app | PR-SAFE-5.4 | after Restore the highlight is on the save that was restored, whole on the screen, and a second press of A does nothing |
| TC-SAFE-2021 | app | PR-SAFE-5.1 | after its game's file was renamed, a restored save and a picked one are in the file the emulator reads, for a save that is sent as a package too |
| TC-SAFE-2033 | app | PR-SAFE-5.6 | after Restore the page that stays open says Synced once the server has the save, and with the time things are shown on a handheld |
| TC-SAFE-2034 | app | PR-SAFE-5.5 | a finger restores a save by its button alone, however it touches the row besides or scrolls over it, and the controller by A on the row |
| TC-SAFE-2035 | app | PR-SAFE-5.5 | a finger scrolls the list of saves wherever on a row it begins, slowly and as a fling, and restores none |
| TC-SAFE-2038 | pc | PR-SAFE-5.1 | after a rename a restored save is in the file the emulator reads, before the game was opened under its new name and after |
| TC-SAFE-2043 | pc | PR-SAFE-5.7 | a game left open behind a restore that saves its old progress over it is a conflict, not progress |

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
5. Wait up to 15 seconds for the row to say "Restored", and take a picture.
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
| TC-SAFE-1007 | pc | PR-SAFE-6.1 | one game gone from the server does not hide the card saves of the others |
| TC-SAFE-2005 | app | PR-SAFE-6.2 | a save on a memory card is noticed and sent while its emulator is open, and Sync pressed at once waits out the writing and sends it |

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
| TC-CARD-014 | pc | PR-CARD-1 | a newer save arrives on the card its game is on, and the other card is not written |
| TC-CARD-015 | pc | PR-CARD-1 | a save for a game on neither card goes to the first card |
| TC-CARD-016 | pc | PR-CARD-1 | a game moved to the other card is not reported gone |
| TC-CARD-017 | pc | PR-CARD-1 | a game on both cards is followed where it was before, and the other copy is mentioned |
| TC-CARD-018 | pc | PR-CARD-1 | a card that cannot be read is not replaced, whoever asks for it |
| TC-CARD-019 | pc | PR-CARD-1.4 | one damaged save on a card leaves the others syncing, and is itself neither sent nor replaced |
| TC-CARD-020 | pc | PR-CARD-1 | a server's card of another size is not put in place of a new card |
| TC-CARD-021 | pc | PR-CARD-1.3 | a card the server returns in another size is refused |
| TC-CARD-022 | pc | PR-CARD-1 | every PS2 game is read, however many the server has |
| TC-CARD-024 | pc | PR-CARD-1 | a good card of another size from the server is not put in place of the card here |
| TC-CARD-1004 | pc | PR-CARD-1.1 | the server puts one game's save into the card it is sent, and what it gives back is the card |
| TC-CARD-1005 | pc | PR-CARD-1 | the PS2 games are those the server read a save code from, and a game listed without its files is asked about by itself |
| TC-CARD-2000 | pc | PR-CARD-1.6 | after an emulator ended in the middle of a write, a save put on the card is still there at the console's next start, and so is every other game's |
| TC-CARD-2001 | pc | PR-CARD-1.6 | a write whose copy was not whole is dropped as the console drops it, and one that only changed times asks nothing and sends nothing |
| TC-CARD-2002 | pc | PR-CARD-1.7 | a note that cannot be trusted is never carried out, and its card is neither written nor called synced |
| TC-CARD-2003 | app | PR-CARD-1.5 | a PS2 card that is missing in a slot is made again with its own saves, whatever the other slot holds, and what is out of reach is not taken for missing |
| TC-CARD-2004 | pc | PR-CARD-1 | a card game's save has the time it was sent, which the server says of the snapshot alone |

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
| TC-CARD-1000 | pc | PR-CARD-2.1 | a card game's save is the current one of this emulator's own line, and a game with no line or an empty one has none |
| TC-CARD-1001 | pc | PR-CARD-2.1 | a card game's versions are listed newest first with who sent each, and a game without a line has none |
| TC-CARD-1002 | pc | PR-CARD-2.1 | a game's first card save starts this emulator's line, and a later one names the save it follows |
| TC-CARD-1003 | pc | PR-CARD-2.1 | a card the server's save has moved on from is set aside there and not stored, and any other refusal is an error |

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
| TC-CARD-1200 | pc | PR-CARD-3 | a card this app has just written is not called still being written because of another save on it that waits for a choice |
| TC-CARD-2090 | app | PR-CARD-3.3 | a memory card stays as it is while the device does not say clearly that its emulator is closed, and is replaced once it does |
| TC-CARD-2091 | app | PR-CARD-3.3 | a save is not restored under a RetroArch that may be open, and is once it is closed |
| TC-CARD-2092 | app | PR-CARD-3.3 | an answer that does not say whether an emulator runs is neither a new run of it nor its end |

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
| TC-STATE-1001 | pc | PR-STATE-1.2 | a save state is sent under its emulator and fetched whole, and one the server does not take is an error |
| TC-STATE-1002 | pc | PR-STATE-1.5 | a time is read as the server writes it, with a zone or without, and what is no time is none |
| TC-STATE-1003 | pc | PR-STATE-1.1 | RetroArch's state says its game and its slot by its name, and a slot's name leads back to the slot |
| TC-STATE-1005 | pc | PR-STATE-1.2 | states that two emulators name alike are kept apart on the server by a mark, which comes off again as it was put on |
| TC-STATE-1007 | pc | PR-STATE-1.5 | a folder of states opened as plain files says how each file stands, and a state put there is as old as it was made |
| TC-STATE-1008 | pc | PR-STATE-1 | a state that waits for its emulator to be closed is told from one that waits for anything else |
| TC-STATE-1725 | app | PR-STATE-1.8 | a state in no core's folder is sent with the core RetroArch's list has for its game, and another core's of that slot stays beside it |
| TC-STATE-1727 | pc | PR-STATE-1.2 | with one core on both, the newer state arrives and opens, however each sorts its states |
| TC-STATE-1728 | pc | PR-STATE-1.2 | with two cores, neither state goes over the other, on a handheld or on the server, however each sorts its states |
| TC-STATE-1729 | pc | PR-STATE-1.2 | two handhelds whose settings cannot be read and that sort alike go on exchanging the states of one core |
| TC-STATE-1730 | pc | PR-STATE-1.8 | where nothing tells the core, no state goes over another, and one that arrived goes on being brought up to date |
| TC-STATE-1731 | pc | PR-STATE-1.2 | the core of a state is noted once, and a second core tried later does not make it an unknown one |
| TC-STATE-1732 | pc | PR-STATE-1.2 | states synced before their core was sent along go on, with one core on both |
| TC-STATE-1733 | pc | PR-STATE-1.2 | a state that arrived before cores were sent along, on a handheld that never played its game, still gets its newer version |
| TC-STATE-1734 | pc | PR-STATE-1.8 | an old state of a game played with two cores is of an unknown one, and nothing goes over it or over another's |
| TC-STATE-1735 | pc | PR-STATE-1.8 | RetroArch's list tells the core of a state written since it was, and of an older one only where it is whole and one core was played |
| TC-STATE-1736 | pc | PR-STATE-1.2 | the server is told the core beside the folder, and a console's folder is no core |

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
| TC-STATE-033 | pc | PR-STATE-2.1 | each emulator's state names give the game and the slot |
| TC-STATE-034 | pc | PR-STATE-2.1 | a state of another emulator goes to a second device under the name the emulator there reads |
| TC-STATE-035 | app | PR-STATE-2.1 | a states folder given by the user is the one used, and saves never wait for it |
| TC-STATE-036 | app | PR-STATE-2.1 | a states folder taken away again leaves the states on both sides as they are |
| TC-STATE-037 | pc | PR-STATE-2.1 | states go between devices that name the game otherwise |
| TC-STATE-800 | app | PR-STATE-2 | Remove stands beside Select only in a save states folder or a games folder that is in use, and never for saves |
| TC-STATE-1000 | pc | PR-STATE-2.1 | save states are read with their emulator and folder, and a game's are its own alone |
| TC-STATE-1004 | pc | PR-STATE-2.1 | every other emulator's state is known by that emulator's own way of naming it, and what it keeps beside its states is not one |
| TC-STATE-1006 | pc | PR-STATE-2.1 | states are found down to the depth saves are, a file that holds nothing is none, and a state may go by its folder |
| TC-STATE-1300 | app | PR-STATE-2.3 | save states whose folder RetroArch's settings no longer name are held until the player chooses it, and the saves go on |
| TC-STATE-1301 | pc | PR-STATE-2.4 | a save state goes between a device that keeps states with the games and one that has a folder for them, both ways, however each sorts them |
| TC-STATE-1302 | pc | PR-STATE-2.4 | a state that came without its core goes to the core its game is played with here, and waits while nothing tells which |
| TC-STATE-1303 | pc | PR-STATE-2.4 | in two games folders each state is with its own game, and two games of one name keep theirs apart |
| TC-STATE-1304 | pc | PR-STATE-2.5 | while a games folder is out no state is sent, fetched, written over or taken for deleted |
| TC-STATE-1305 | pc | PR-STATE-2.4 | beside the games only files named as RetroArch names a state are its states |
| TC-STATE-1306 | app | PR-STATE-2.4 | RetroArch's save states kept beside the games are synced there, in every games folder, and nothing is asked |
| TC-STATE-1307 | app | PR-STATE-2.4 | RetroArch switched to keep states beside the games and back is followed, and no state is taken for deleted or lost |
| TC-STATE-1723 | app | PR-STATE-2 | Remove on the card of a save states folder is reached with the d-pad, and the app then looks there no more, with every file where it was |
| TC-STATE-1726 | pc | PR-STATE-2.6 | a state that came without its core goes to the core whose folder has its game's states, though another game was tried with another core since |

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
| TC-STATE-1724 | pc | PR-STATE-2.4 | of two games of one name that one core could play, a state that arrives goes to the core its own game was played with, whichever was played last |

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
| TC-GAME-1019 | pc | PR-GAME-1.3 | a folder that is never looked into for games is shown as holding none, as the app itself finds none there |
| TC-GAME-002 | pc | PR-GAME-1.1 | the games folder is found by what it holds |
| TC-GAME-003 | app | PR-GAME-1.1 | a games folder added while the app is still looking for one is kept |
| TC-GAME-004 | app | PR-GAME-1.1 | a games folder added while the app is looking for one is never lost |
| TC-GAME-006 | pc | PR-GAME-1 | a playlist of discs is one game, and a games folder is found on each storage |
| TC-GAME-007 | pc | PR-GAME-1.4 | a game goes to the main folder's one that holds its system's games, then to the common name, then to a new one |
| TC-GAME-008 | pc | PR-GAME-1.3 | a system's folder is known however its name is written, and no name stands for two systems |
| TC-GAME-009 | pc | PR-GAME-1.4 | a new system folder has the short name in widest use, and the app reads it back as that system |
| TC-GAME-010 | pc | PR-GAME-1 | system folders are found while still empty, and only when there are no games |
| TC-GAME-011 | app | PR-GAME-1.4 | with no games folder one is offered on each storage, the card first, and a download goes into it |
| TC-GAME-2162 | app | PR-GAME-1.4 | where a game goes is the main games folder in the list and on the card, also when another folder has more of that console |
| TC-GAME-2161 | app | PR-GAME-1.4 | what the helper brings goes into the main games folder, also when another one has more of that console |
| TC-GAME-2160 | app | PR-GAME-1.4 | a new game goes into the main games folder, however many games of its console lie in another one, and nowhere while that is away |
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
| TC-GAME-1018 | pc | PR-GAME-1.3 | a system's folder is known however its name is written, and a folder the app does not know is a system of its own |
| TC-GAME-1100 | app | PR-GAME-1 | Games holds a row named by the games folder with its games, then Add folder and Set up game library, and no button removes |
| TC-GAME-1101 | app | PR-GAME-1 | with several games folders Games holds a row for each, and its row among the seven counts the folders and all their games |
| TC-GAME-1715 | app | PR-GAME-1.1 | Change on the second of two games folders puts another in its place and leaves the first |
| TC-GAME-2163 | app | PR-GAME-1.1, PR-GAME-1.4 | Change on the main games folder makes the picked one the main one, in its place, and leaves the others as they are |
| TC-GAME-1102 | app | PR-GAME-1.1 | Change opens the folder browser in that folder and under its name, Choose opens it as Add folder, and Set up game library opens by itself and leads back to Games |
| TC-GAME-1604 | app | PR-GAME-1.1 | a games folder the user gave an emulator is a games folder here too, once |
| TC-GAME-1700 | app | PR-GAME-1 | a games folder nobody named is found and taken in once, its games are known, and the same file in two folders is one game |
| TC-GAME-2000 | app | PR-GAME-1.8 | a console's games stand with the emulator that works, and not with one that is only planned |
| TC-GAME-3115 | app | PR-GAME-1.1, PR-SETUP-1.4 | in setup the browser counts what the app reads after Select, and no more, on both screens |
| TC-GAME-3116 | app | PR-GAME-1.1 | Add folder counts what the app reads in the folder, and no more |

#### TS-GAME-1.2 On a handheld

**Objective.** Prove on a real handheld that: The app finds the games folders itself and counts as games only the files that an emulator of that system can open.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-024 | device | PR-GAME-1 | s_games |

**TC-GAME-024.** A game the server lacks is grayed, has no page, and is never sent.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The games folder named in the test configuration is given in the app and has a 'gba' folder.

**Steps.**

1. Make a made-up game on the handheld: a file of 4,096 random bytes named 'PixelRelay test game' with a fresh mark and the ending .gba, in the 'gba' folder.
2. Ask the app for that game's own page, and take a picture.
3. Open the page of the emulator that plays it, in the grid, on "On device", and go to the game.
4. Press the game, and read which page is shown.
5. Open "Played" and read its games.
6. Wait until the app finishes a look, and read the activity list from the moment the file was made.
7. Delete the made-up game from the handheld.

**Expected result.** The game has no page: the app is on Home. It stands in its place among the games on the device with the badge "Missing on server" and no mark. It cannot be pressed, and a press on it opens nothing. It is not under "Played". No game was uploaded or downloaded, and the app keeps no state of it.

#### TS-GAME-1.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app finds the games folders itself and counts as games only the files that an emulator of that system can open.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-025 | manual | PR-GAME-1.5 | The games are found the same way whether or not a front end is installed |
| TC-GAME-1720 | manual | PR-GAME-1.6 | A games folder the app finds is added once, and nothing in it is moved or changed |
| TC-GAME-1721 | manual | PR-GAME-1.7 | The same file in two games folders is one game in the lists |

**TC-GAME-025.** The games are found the same way whether or not a front end is installed.

**Precondition.** A handheld with games in a games folder and no front end installed; the app is installed and not set up. A front end app is at hand to install later.

**Steps.**

1. Run setup to the end.
2. Open Settings, then "Games", and note the folder's row and its number of games.
3. Install a front end and let it list the same games folder.
4. Open Settings, then "Games" again.
5. Press "Change" on that row. The folder browser opens in that folder. Press "Select".

**Expected result.** Setup and Settings never ask which front end is used and show no choice of front end. The folder and the number of games are the same before and after the front end is installed.

**TC-GAME-1720.** A games folder the app finds is added once, and nothing in it is moved or changed.

**Precondition.** The app is set up. A second folder with folders named after consoles, and games in them, lies in the storage and is not among the games folders. Its files are listed with their sizes and dates.

**Steps.**

1. Close the app, open it again and wait for the first look to end.
2. Open Activity, and press A on the row "Folder added". Then press B.
3. List the files of the folder again.
4. In Settings, "Games", take the folder out with "Change" and "Remove". Close the app, open it again and wait.

**Expected result.** Activity has one row "Folder added" with the folder's name and place. A opens the part "Games" of Settings, where the folder has its row, and B leads back to the row. The files are the same, with the same sizes and dates. Taken out, the folder does not come back.

**TC-GAME-1721.** The same file in two games folders is one game in the lists.

**Precondition.** Two games folders hold the same file of one game that is on the server and has a save.

**Steps.**

1. Open an emulator that plays it, and go through "Played" and "On device".
2. Switch to the other view with Select, and look again.

**Expected result.** The game is there once on each tab, in both views, with its save.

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
| TC-GAME-1001 | pc | PR-GAME-2.1 | a game of one file goes by its name without the ending, and a game kept as a folder by the folder's whole name |
| TC-GAME-1003 | pc | PR-GAME-2.1 | a game's files are listed by their place below the game's own folder, without the ones the server has lost |
| TC-GAME-1009 | pc | PR-GAME-2.1 | one file of a game kept as a folder is asked for by its number, and goes on from what is there of it |
| TC-GAME-1012 | pc | PR-GAME-2.2 | discs that no playlist names are separate games, and the ones a playlist names are one |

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

**Expected result.** Each disc has a card of its own, so the game appears twice, once per disc. The details of neither say how many discs are here.

### PR-GAME-3 The app does not upload games

#### TS-GAME-3.1 Automated tests

**Objective.** Prove by automated tests that: The app uploads no game to the server, and ties a game on the device to the server's by what is in its file.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-3 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-034 | pc | PR-GAME-3.4 | a save on a memory card whose game the server lacks is not looked after, and is the game's own save from the moment the server has the game |
| TC-GAME-035 | app | PR-GAME-3.3 | a save on a memory card whose game is missing on the server is not listed and has no state, and Disko says only that it is missing |
| TC-GAME-036 | app | PR-GAME-3.3 | a game that is missing on the server has no state, on its emulator's card or anywhere, and never asks |
| TC-GAME-037 | app | PR-GAME-3.3 | a game the server lacks is not looked after - its save is not listed, kept or sent, it has no state, and no game is ever uploaded |
| TC-GAME-038 | app | PR-GAME-3.2 | a game already on this device is tied to the server's once the server has the same file, with nothing downloaded |
| TC-GAME-039 | app | PR-GAME-3.7 | the upload lists an earlier version left are cleared |
| TC-GAME-041 | pc | PR-GAME-3 | a game is fetched into a file |
| TC-GAME-042 | pc | PR-GAME-3.3 | a save whose game the server lacks is not kept in versions and nothing is said of it, whether it holds anything or not |
| TC-GAME-076 | pc | PR-GAME-3.3 | nothing is kept or said of two games the server lacks that take turns under one name |
| TC-GAME-077 | pc | PR-GAME-3.3 | nothing is said of a save on a card whose game the server lacks, whether it holds anything or not |
| TC-GAME-078 | pc | PR-GAME-3.3 | a save on a card whose game the server lacks is not kept in versions, not listed and not sent, and stays on the card |
| TC-GAME-079 | pc | PR-GAME-3.4 | a save of a game the server lacks syncs from the moment the server has the game, and its history begins then |
| TC-GAME-080 | pc | PR-GAME-3.3 | a save state of a game the server lacks is not listed and not sent, and is looked after once the server has the game |
| TC-GAME-084 | app | PR-GAME-3.3 | the save states of a PS2 game that is missing on the server are not listed, not counted and not sent |
| TC-GAME-950 | app | PR-GAME-3.4 | a game the server took in while the app was stopped is on the server as soon as the app runs again, with no scan asked for |
| TC-GAME-951 | app | PR-GAME-3.4 | a game the server takes in while the app runs is on the server after the next look, with no scan asked for |
| TC-GAME-1017 | app | PR-GAME-3.5 | no game the server alone has is downloaded by a look, however many are made |

#### TS-GAME-3.2 On a handheld

**Objective.** Prove on a real handheld that: The app uploads no game to the server, and ties a game on the device to the server's by what is in its file.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-043 | device | PR-GAME-3 | s_games |

**TC-GAME-043.** A game the server lacks is grayed, has no page, and is never sent.

**Precondition.** A handheld with the debug build is connected, signed in and unlocked. The games folder named in the test configuration is given in the app and has a 'gba' folder.

**Steps.**

1. Make a made-up game on the handheld: a file of 4,096 random bytes named 'PixelRelay test game' with a fresh mark and the ending .gba, in the 'gba' folder.
2. Ask the app for that game's own page, and take a picture.
3. Open the page of the emulator that plays it, in the grid, on "On device", and go to the game.
4. Press the game, and read which page is shown.
5. Open "Played" and read its games.
6. Wait until the app finishes a look, and read the activity list from the moment the file was made.
7. Delete the made-up game from the handheld.

**Expected result.** The game has no page: the app is on Home. It stands in its place among the games on the device with the badge "Missing on server" and no mark. It cannot be pressed, and a press on it opens nothing. It is not under "Played". No game was uploaded or downloaded, and the app keeps no state of it.

#### TS-GAME-3.3 By hand

**Objective.** Prove by hand, on a handheld, that: The app uploads no game to the server, and ties a game on the device to the server's by what is in its file.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-044 | manual | PR-GAME-3.1 | A game put on the server from the PC appears in the app, and the app offers no way to add it itself |
| TC-GAME-045 | manual | PR-GAME-3.4 | A game the server lacked is looked after from the moment the server has it |
| TC-GAME-046 | manual | PR-GAME-3.5 | No game is downloaded unless the player asks for it |
| TC-GAME-047 | manual | PR-GAME-3.6 | A game goes from the handheld to the server only with PixelRelay Helper, after Upload was pressed, or by the player's own copy |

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

**TC-GAME-047.** A game goes from the handheld to the server only with PixelRelay Helper, after Upload was pressed, or by the player's own copy.

**Precondition.** The handheld holds a game the server lacks. PixelRelay Helper is on the server's PC. The app is set up.

**Steps.**

1. Leave the handheld on Wi-Fi for 10 minutes, and check the server on the PC for the game.
2. Open Settings, then "Games", and press "Open" on "Set up game library".
3. Find the game's console under "Upload" and press "Use helper".
4. Open PixelRelay Helper, choose "Transfer games", "Sync with handheld" and "Wi-Fi", and select the handheld. Look for the game in the server's folder on the PC, then press "Upload".
5. When the helper is done, look for the game on the server from the PC.

**Expected result.** Before "Upload" the game never reaches the PC. After the run the server has the game, and its console is no longer under "Upload". The app has no button that uploads a game.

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
| TC-GAME-081 | app | PR-GAME-4 | a download that runs is shown by its game, its place in the queue and how far it is, and a game that waits says Waiting and has no box to tick |
| TC-GAME-085 | app | PR-GAME-4 | Delete keeps its place, and Download stands beside it only while discs are missing and none is downloading |
| TC-GAME-086 | app | PR-GAME-4 | a disc that downloads is shown on its game's page by the game, the disc and its size, with Cancel |
| TC-GAME-1004 | pc | PR-GAME-4 | a game is fetched whole into its file under its own name, and the count of what arrived ends at its size |
| TC-GAME-1005 | pc | PR-GAME-4.1 | a game that is here already is not fetched again |
| TC-GAME-1006 | pc | PR-GAME-4.1 | a game partly here goes on from what is there, and is fetched whole when the server sends the whole or says that part is no part of it |
| TC-GAME-1007 | pc | PR-GAME-4.3 | a game the server does not hand over is an error with its number, and nothing is written for it |
| TC-GAME-1008 | pc | PR-GAME-4.1 | a connection lost in the middle of a game keeps what arrived, and the next try goes on from there |
| TC-GAME-1010 | pc | PR-GAME-4.1 | a large answer is written as it comes, into what is there when the server gives a part and afresh when it gives the whole |
| TC-GAME-1011 | pc | PR-GAME-4.1 | a transport that gives a whole answer at once writes a part into what is there, and nothing for an answer that is no file |
| TC-GAME-1502 | app | PR-GAME-4 | Delete asks first, and A pressed at once, B and a tap beside the warning all delete nothing |
| TC-GAME-1503 | app | PR-GAME-4 | Delete takes the game and nothing else, its save stays, and the player is led to the game under On server |
| TC-GAME-1504 | app | PR-GAME-4 | a Delete the server cannot be asked about leaves the game where it is and says so |
| TC-GAME-1722 | app | PR-GAME-4.1 | a game that is renamed on the server while it waits in the queue keeps its place, what has come of it and its failure |

### PR-GAME-5 Games are moved on purpose in one place

#### TS-GAME-5.1 Automated tests

**Objective.** Prove by automated tests that: A game is downloaded inside an emulator's page, under its tab On server, or brought over with its whole console on the game library page, and a game's picture is the cover the server has for it.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-GAME-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-059 | app | PR-GAME-5.1 | Search in an emulator looks through its games on all three tabs and shows played games first |
| TC-GAME-060 | app | PR-GAME-5 | each tab of an emulator has one order - Played by last played, the others by name |
| TC-GAME-061 | app | PR-GAME-5 | no game moves by itself, and one that is picked moves alone |
| TC-GAME-062 | pc | PR-GAME-5.2 | a game's cover is asked for at the address the server gives, whichever way it writes it |
| TC-GAME-083 | app | PR-GAME-5.1 | a game on the server is under On server until its download ends, then under On device, and after Delete it is under On server again |
| TC-GAME-1400 | app | PR-GAME-5.2 | a cover the server has got since is shown, in Disko's bubble too, without the app starting again |
| TC-GAME-1000 | pc | PR-GAME-5.1 | a system goes by the name the user gave it on the server, and by its own when that is empty |
| TC-GAME-1002 | pc | PR-GAME-5.1 | the list of games ends at an empty page, and at a page that gives no total |
| TC-GAME-1500 | app | PR-GAME-5.1 | games ticked under On server are downloaded with X from anywhere on the page, leave that tab, and stand under On device |
| TC-GAME-1501 | app | PR-GAME-5.1 | with the server away the emulator's page still lists what the server had, and says that it is away |
| TC-GAME-3102 | app | PR-GAME-5.1 | Search on Home finds a game that is only on the server, as Search in an emulator does, and leads to it under On server, where it is downloaded |
| TC-GAME-3101 | app | PR-GAME-5.4 | a tick under On server is gone with its card once the player leaves the tab, the grid or the emulator, and in the list X does nothing of its own |
| TC-GAME-3103 | app | PR-GAME-5.4 | the card of the games ticked on one emulator's page stays when the room on the device changes while another emulator's page lies under it |

#### TS-GAME-5.2 By hand

**Objective.** Prove by hand, on a handheld, that: A game is downloaded inside an emulator's page, under its tab On server, or brought over with its whole console on the game library page, and a game's picture is the cover the server has for it.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-GAME-063 | person | PR-GAME-5 | walk |
| TC-GAME-1103 | manual | PR-GAME-5.3 | Whole consoles are brought over on the game library page, and single games are downloaded on an emulator's page |

**TC-GAME-063.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-GAME-1103.** Whole consoles are brought over on the game library page, and single games are downloaded on an emulator's page.

**Precondition.** The app is set up. The server has games of two consoles that the handheld lacks, and an emulator for each is installed.

**Steps.**

1. Open Settings, Games, and press "Open" on "Set up game library".
2. Tick one console, press "Download" and wait until its row is complete.
3. Open the emulator of the other console and its tab "On server".
4. Download one game there.

**Expected result.** On the game library page a console is taken whole and no single game can be chosen. Every game of the ticked console is then under "On device" of its emulator. Under "On server" a single game is downloaded on its own.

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
| TC-GAME-064 | app | PR-GAME-6 | a game is deleted only when the server holds the same file, and its save stays |
| TC-GAME-065 | pc | PR-GAME-6.2 | a game is deleted from here only when the server holds the same one to the last byte |
| TC-GAME-066 | app | PR-GAME-6 | a game of several files is deleted whole, and a file another game needs is left |
| TC-GAME-067 | app | PR-GAME-6.2 | a game is never deleted while the server cannot be asked |
| TC-GAME-068 | pc | PR-GAME-6.2 | a game is not deleted from here when the server's file was cut short since its last scan |
| TC-GAME-069 | pc | PR-GAME-6.2 | nor for a zip, nor for one disc of two |
| TC-GAME-070 | app | PR-GAME-6 | while one system's game is being deleted, the games of the others are still known |
| TC-GAME-071 | pc | PR-GAME-6.2 | before a game is deleted from here the server's file is read anew, not from memory |
| TC-GAME-082 | app | PR-GAME-6 | Delete brings up the warning with the game's name, Cancel first, and deletes nothing before Delete is pressed - a Delete that is refused is said until the next press |
| TC-GAME-1013 | app | PR-GAME-6.1 | a game is deleted from this device's storage, its file and nothing beside it |
| TC-GAME-1014 | app | PR-GAME-6.3 | the save of a deleted game stays where it is, on the device and on the server |
| TC-GAME-1015 | app | PR-GAME-6.4 | deleting a game only asks the server what it holds, and changes nothing there |
| TC-GAME-1016 | app | PR-GAME-6.5 | a deleted game is listed as the server's, and comes back whole when it is downloaded again |
| TC-GAME-2001 | app | PR-GAME-6.5 | a game that was deleted stands on the server alone, whatever save it left, and with it its save comes back |
| TC-GAME-2002 | app | PR-GAME-6.5 | a game of several discs that was deleted stands on the server alone, and comes back whole with its save |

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

**Objective.** Prove by automated tests that: While an emulator is on the screen, Disko is at its edge and shows how the save of the game being played stands, and that he is at work on it.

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
| TC-DISKO-1200 | app | PR-DISKO-1.8 | with Disko switched off an emulator that opens is synced all the same |
| TC-DISKO-007 | app | PR-DISKO-1.1 | what is wrong with another game is not said over the game being played |
| TC-DISKO-008 | app | PR-DISKO-1.4 | Disko says of a running game that it is missing on the server, and nothing of its save |
| TC-DISKO-009 | app | PR-DISKO-1.5 | the button for a newer save is called Restart, and a second tap on Disko closes his bubble |
| TC-DISKO-010 | app | PR-DISKO-1.1 | a game of a file type its emulator's saves cannot be told by is never called safe |
| TC-DISKO-011 | app | PR-DISKO-1 | the game being played is still the one after going away and coming back, until its emulator was closed |
| TC-DISKO-012 | app | PR-DISKO-1 | a folder is the emulator's own only once it has been seen to save there |
| TC-DISKO-013 | app | PR-DISKO-1.2 | Disko is there while an emulator is open, never opens by himself, and goes five seconds after it is left |
| TC-DISKO-014 | app | PR-DISKO-1.1 | Disko says a save is synced the moment it is on the server, before the rest of the look is over |
| TC-DISKO-015 | app | PR-DISKO-1 | Disko's button for an emulator opens the page that settles it, also when the app is already running |
| TC-DISKO-016 | app | PR-DISKO-1.8 | pushed to the edge a sliver of Disko stays, and he is there again when pulled |
| TC-DISKO-017 | app | PR-DISKO-1.8 | Disko is dragged by a finger, whatever happens meanwhile |
| TC-DISKO-018 | pc | PR-DISKO-1 | the game being played is the one opened by itself, or the one that saved |
| TC-DISKO-019 | pc | PR-DISKO-1 | only games the open emulator can play say which one it is playing |
| TC-DISKO-020 | pc | PR-DISKO-1 | when a save last synced is when it did, not when it was first seen |
| TC-DISKO-021 | app | PR-DISKO-1.5 | Restart fetches for its emulator alone and ahead of a look at everything, its save states too |
| TC-DISKO-022 | app | PR-DISKO-1.1 | a game is not called synced while a newer save state waits on the server for its emulator to be closed |
| TC-DISKO-023 | pc | PR-DISKO-1 | an app that comes up on a second screen has not taken the place of an emulator still shown on the first |
| TC-DISKO-024 | app | PR-DISKO-1.8 | touched at the edge Disko comes out at once and stays out, and the strip there is large enough for a finger |
| TC-DISKO-025 | app | PR-DISKO-1.3 | in a game Disko has one Sync button, for this game only, and it is not there where a choice is asked |
| TC-DISKO-700 | pc | PR-DISKO-1.3 | a look at one game sends that game's save and no other's |
| TC-DISKO-701 | pc | PR-DISKO-1.3 | a look at one game fetches that game's newer save and leaves every other game's as it is |
| TC-DISKO-702 | pc | PR-DISKO-1.3 | a look at one game never sends an older save over a newer one, and asks as a look at everything does |
| TC-DISKO-703 | pc | PR-DISKO-1.3 | a look at one game sends and fetches that game's save states and no other's |
| TC-DISKO-704 | pc | PR-DISKO-1.3 | a look at one game on a memory card sends and fetches that game's save and no other's |
| TC-DISKO-705 | app | PR-DISKO-1.3 | Disko's Sync in a game looks at that game alone, and a write of another game is still owed its look |
| TC-DISKO-706 | app | PR-DISKO-1 | Disko lists the open emulator's own games only, the newest synced first |
| TC-DISKO-707 | app | PR-DISKO-1.7 | with no game known Disko lists the last saves synced, and a card that needs the player opens its choice in the same bubble |
| TC-DISKO-708 | app | PR-DISKO-1 | a tap on a tile picks that save, the bubble closes, and nothing is overwritten before the pick |
| TC-DISKO-709 | app | PR-DISKO-1.2 | the tick is shown for three seconds once a save arrived, and then he rests |
| TC-DISKO-710 | app | PR-DISKO-1.1 | the status form shows the game, one line and one mark, and Sync for that game |
| TC-DISKO-711 | app | PR-DISKO-1.1 | while he is at work the line says at what, and a moving bar stands in the place of Sync |
| TC-DISKO-712 | app | PR-DISKO-1.5 | a newer save, two different saves and a save held back are the action form, where the choice is the only thing to press |
| TC-DISKO-3101 | app | PR-DISKO-1.5 | before Restart closes the emulator the card says that it does, on Home, on the emulator's page and on the game's, on both screens |
| TC-DISKO-3102 | app | PR-DISKO-1.5 | without Unlock a newer save says to close the emulator, never speaks of a restart, and has nothing to press |
| TC-DISKO-3103 | app | PR-DISKO-1.5 | with Unlock done and no connection to this device Restart is not offered |
| TC-DISKO-713 | app | PR-DISKO-1.7 | with no game the bubble holds three cards, what needs the player first and then the newest synced saves |
| TC-DISKO-714 | app | PR-DISKO-1 | a tap on the card that needs the player opens that game's choice under it, and the header's icon is Back |
| TC-DISKO-715 | app | PR-DISKO-1 | an emulator that needs the player has its own bubble, alone, with Unlock or Choose and never Sync |
| TC-DISKO-717 | app | PR-DISKO-1.2 | Disko rests, shows a save that is found, an arrow, a tick, or red, and red stays while a save moves |
| TC-DISKO-718 | app | PR-DISKO-1.1 | how the engine says a save stands is one of the bubble's states |
| TC-DISKO-1100 | app | PR-DISKO-1.8 | A, Enter or a tap flips Save states and Show Disko, and the row says On or Off |
| TC-DISKO-1400 | app | PR-DISKO-1.9 | from the moment a save is found until it is synced Disko shows it, at the edge as well |
| TC-DISKO-1401 | app | PR-DISKO-1.3 | a press on Sync is answered at once, and he is at work until the look is over |
| TC-DISKO-1600 | pc | PR-DISKO-1 | a game its emulator keeps open is known from its start, and one let go of is no game being started |
| TC-DISKO-1601 | pc | PR-DISKO-1 | the game being played stays known while its emulator reads its file again |
| TC-DISKO-1602 | pc | PR-DISKO-1.7 | a game file this app opens is told apart from one an emulator opens, for that moment only |
| TC-DISKO-1603 | app | PR-DISKO-1.7 | in a game Disko never names another game's save, also while the game is not known |
| TC-DISKO-1700 | app | PR-DISKO-1.7 | a game RetroArch started from a folder that is not linked is known by its contents, and no other game's save is named while it is not |
| TC-DISKO-1701 | app | PR-DISKO-1.7 | a save state made in a game that was started unseen says which game it is, and one that came from the server does not |
| TC-DISKO-1704 | app | PR-DISKO-1 | Disko's first answer has the emulator's logo, before the server is asked |
| TC-DISKO-1721 | app | PR-DISKO-1.1 | started in the middle of a game Disko is back by himself, though Android tells of no app being opened |
| TC-DISKO-1723 | app | PR-DISKO-1.6 | once an emulator is left Disko goes on speaking of the game he spoke of, and never of the emulator's menu |
| TC-DISKO-1724 | app | PR-DISKO-1.8 | at the edge an unsteady touch brings Disko out, a slide along the edge moves the strip, and it never stands in the middle |
| TC-DISKO-1725 | app | PR-DISKO-1.8 | at the edge Disko stands clear of the menu a handheld pulls in from the middle, on every screen |
| TC-DISKO-1726 | app | PR-DISKO-1.7 | a game handed to an emulator that opens its game screen itself is named, and never one of an earlier start |
| TC-DISKO-1727 | app | PR-DISKO-1 | Disko's list with the longest names is whole on a nearly square screen |
| TC-DISKO-1728 | app | PR-DISKO-1 | Disko's list with the longest names is whole on a wide screen |
| TC-DISKO-1729 | app | PR-DISKO-1 | Disko's list with the longest names is whole on a low screen |
| TC-DISKO-2090 | app | PR-DISKO-1.10 | wherever Disko stands his whole bubble clears the screen's edges and Android's bars, on a nearly square screen |
| TC-DISKO-2091 | app | PR-DISKO-1.10 | wherever Disko stands his whole bubble clears the screen's edges and Android's bars, on a wide screen |
| TC-DISKO-1730 | app | PR-DISKO-1.8 | Disko starts as the player chose at every opening, and is as large and as see-through as chosen |
| TC-DISKO-1731 | app | PR-DISKO-1.8 | Disko's page holds his five choices, each changed by left and right or a tap, kept at once, and in step with where he was dragged |
| TC-DISKO-1722 | app | PR-DISKO-1.7 | the game being played is known again when this app was stopped in the middle of it and started anew |
| TC-DISKO-1702 | app | PR-DISKO-1.7 | in every emulator a game that runs is told from the menu before any save is made, and an unknown one is said to be unknown |
| TC-DISKO-1703 | app | PR-DISKO-1.7 | Android's record of how an app was opened tells its menu from a game a front end started, and names the file |
| TC-DISKO-1605 | app | PR-DISKO-1.7 | a game file the app reads in a look is not taken for the game being played |
| TC-DISKO-1606 | app | PR-DISKO-1.7 | a file of a system PokeDaisy only looks through is not called the game being played, and no other game is spoken of |
| TC-DISKO-1607 | pc | PR-DISKO-1.7 | a game started while its emulator opens every other game of its list is the one that was read |
| TC-DISKO-1608 | app | PR-DISKO-1.7 | a DS game that melonDS starts from its own copy is told by its save being opened, and not by the app's own reading of it |
| TC-DISKO-1609 | app | PR-DISKO-1.9 | a save written as its emulator is left goes up while Disko is there, and he says synced only then |
| TC-DISKO-1402 | app | PR-DISKO-1.4 | a running game that is missing on the server is said on Disko, and is the usual one once the server has it |
| TC-DISKO-1403 | app | PR-DISKO-1.4 | a game is not called missing while the server's games are not known |
| TC-DISKO-1404 | app | PR-DISKO-1.4 | the bubble of a game that is missing on the server has that game alone, and nothing of a save |
| TC-DISKO-1405 | app | PR-DISKO-1.9 | over a game Disko moves only while he is at work, at most ten times a second, and is not drawn again otherwise |
| TC-DISKO-1407 | app | PR-DISKO-1.9 | a file an emulator writes is a save that is found only where that emulator keeps its saves |
| TC-DISKO-1406 | app | PR-DISKO-1 | every word of Disko's bubbles is on the screen whole, in both themes |
| TC-DISKO-1612 | app | PR-DISKO-1.9 | after an emulator is left Disko goes in five seconds, also when the look at its saves is not over, and shows a save that is found meanwhile |
| TC-DISKO-1732 | app | PR-DISKO-1.9 | the arrow is the played game's by its number on the server, whatever its file is called here, and never another game's of that name |
| TC-DISKO-1733 | app | PR-DISKO-1.7 | back at an emulator's own list after a game, the game just left is not named any more, and its last saves are listed again |
| TC-DISKO-2000 | app | PR-DISKO-1.7 | a game and the newer save that waits for it are known again though nothing can be asked in the first seconds after this app was stopped |
| TC-DISKO-2001 | app | PR-DISKO-1.7 | without a way to ask for its run a game is known again only while nothing came to the front since |
| TC-DISKO-2002 | app | PR-DISKO-1.7 | in RetroArch's own menu the game that was closed is not named any more, and a game that runs is |
| TC-DISKO-2003 | app | PR-DISKO-1.7 | a game started while the emulator still looks through its list is named, and one that nothing names is looked for again |
| TC-DISKO-2004 | pc | PR-DISKO-1.7 | a game started while its list is still looked through is told by the screen it runs on, and never guessed |
| TC-DISKO-2005 | pc | PR-DISKO-1.7 | an app stayed in front only while nothing came up after it |
| TC-DISKO-2006 | app | PR-DISKO-1.7 | ended by Android in the middle of a game he is back with that game and what waits for it at once, whatever is read late, and though the first look never ends |
| TC-DISKO-2007 | app | PR-DISKO-1.9 | a save written anew without a change is no save found, and one with a change is |
| TC-DISKO-2008 | app | PR-DISKO-1.9 | the same is told of RetroArch's own saves, and of no file that nothing is known of |
| TC-DISKO-2009 | app | PR-DISKO-1.7 | after this app itself has started RetroArch again the game that was closed is not named, until one is started |
| TC-DISKO-2010 | app | PR-DISKO-1.9 | while the emulator starts again after a pick Disko shows that the save is on its way, and red no more |
| TC-DISKO-2011 | app | PR-DISKO-1.13 | a game is said to be unknown only once its screen has stood for some seconds, in every emulator, and until then he says Checking |
| TC-DISKO-2012 | app | PR-DISKO-1.1 | a save made while the server is out of reach has a mark from the moment it is made until it is on the server, and nothing else has one |
| TC-DISKO-2013 | app | PR-DISKO-1.13 | a game whose save lies beside it is seen to start, also after the watch on the saves was set anew |
| TC-DISKO-2014 | app | PR-DISKO-1.14 | Disko says that there is no save only where that is known |
| TC-DISKO-2015 | app | PR-DISKO-1.14 | at an emulator's menu Disko does not say that there are no saves while the server is away or sync is off |

#### TS-DISKO-1.2 On a handheld

**Objective.** Prove on a real handheld that: While an emulator is on the screen, Disko is at its edge and shows how the save of the game being played stands, and that he is at work on it.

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

**Objective.** Prove by hand, on a handheld, that: While an emulator is on the screen, Disko is at its edge and shows how the save of the game being played stands, and that he is at work on it.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-DISKO-027 | manual | PR-DISKO-1.4 | Disko says that the game being played is missing on the server |
| TC-DISKO-028 | manual | PR-DISKO-1.6 | Disko never opens by himself and never comes up outside an emulator |
| TC-DISKO-029 | manual | PR-DISKO-1.7 | In the emulator's menu Disko speaks of the emulator, and in a game of that game, however it was started |
| TC-DISKO-1720 | manual | PR-DISKO-1.4 | A game from a folder the player took out is named, and said to be not in the games folders |
| TC-DISKO-1300 | manual | PR-DISKO-1.9 | Disko shows that he works from the moment a save is found until it is synced |
| TC-DISKO-1900 | manual | PR-DISKO-1.12 | After the emulator is left Disko shows what became of its save, and nothing else |
| TC-DISKO-1901 | manual | PR-DISKO-1.7 | After Android ended the app in the middle of a game Disko is back with the same game |
| TC-DISKO-1902 | manual | PR-DISKO-1.10 | Disko's list at an emulator's menu is whole on every screen |
| TC-DISKO-1903 | manual | PR-DISKO-1.11 | The strip at the edge leaves the handheld's own menu alone and is easy to touch |
| TC-DISKO-1904 | manual | PR-DISKO-1.8 | The player's choices for Disko hold over every emulator |

**TC-DISKO-027.** Disko says that the game being played is missing on the server.

**Precondition.** A game on the handheld carries the badge "Missing on server". Disko is on in Settings and may appear over other apps.

**Steps.**

1. Open that game in its emulator.
2. Play and save in the game.
3. Watch Disko at the edge for one minute.
4. Push him to the edge, pull him out and tap him.
5. Add the game to the server, wait for the next look, and tap Disko again with the game running.

**Expected result.** Disko is gray and carries a gray mark, with no arrow and no tick, and does not open by himself. At the edge his strip is broken into pieces. Opened, he shows the usual card with a gray disc or cartridge in the place of the box art, the game's name, its console, the gray mark, and "Not on your server. Saves won't sync." in the place of Sync. There is no tick, no Sync and no other game. Once the server has the game, the mark is gone and the bubble is the usual one.

**TC-DISKO-028.** Disko never opens by himself and never comes up outside an emulator.

**Precondition.** Two handhelds on the same server, Disko on. A game with different saves on each, so that a choice between two saves is waiting.

**Steps.**

1. On the first handheld, open the emulator with that game and do not touch Disko.
2. Wait one minute and watch Disko.
3. Tap Disko.
4. Close the bubble, go to Android's home app and wait ten seconds.
5. Open another app that is not an emulator, such as the browser.

**Expected result.** Over the emulator Disko stays closed and carries a small red badge until he is tapped; only the tap opens his bubble. On the home app he goes after five seconds and says nothing else in between. Over the other app he is not shown.

**TC-DISKO-029.** In the emulator's menu Disko speaks of the emulator, and in a game of that game, however it was started.

**Precondition.** An emulator the app syncs, with several games played, and a front end that starts games in it. Disko is on.

**Steps.**

1. Open the emulator and stay on its own menu, starting no game. Tap Disko.
2. Close the bubble, start a game that has a synced save, and make no save in it. Tap Disko.
3. Leave the emulator, close it, and start another game from the front end. Make no save in it. Tap Disko.

**Expected result.** On the emulator's menu the bubble names the emulator and lists its last synced saves, and its Sync is for the whole emulator. In both games the bubble names the game being played and says how its save stands, before any save is made. No other game is named while a game runs. Where he cannot tell which game it is, the card says "Unknown game" and his line is "I can't tell which game this is."

**TC-DISKO-1720.** A game from a folder the player took out is named, and said to be not in the games folders.

**Precondition.** RetroArch is set up and Disko is on. A folder of games was added by the app and then taken out in Settings, Games.

**Steps.**

1. Start a game of that folder in RetroArch that is in no other games folder.
2. Tap Disko.
3. Close the bubble and open Settings, then "Games".

**Expected result.** The bubble has the game's name, a gray cartridge, the gray mark and "Not in your games folders. Saves won't sync." There is no Sync and no other game. The folder was not added again.

**TC-DISKO-1300.** Disko shows that he works from the moment a save is found until it is synced.

**Precondition.** A game with a synced save is running. Disko is on.

**Steps.**

1. Save in the game and watch Disko without touching him.
2. Push him to the edge, save again and watch the strip.
3. Tap him, save again and watch the bubble.
4. Press "Sync" while the game runs.

**Expected result.** A turning mark comes, then the arrow, then the tick; at no moment in between is there no mark. The strip moves and turns green at the end. The bubble says "Save found", "Uploading" and "Synced", with a moving bar in the place of "Sync". The press on "Sync" is answered at once.

**TC-DISKO-1900.** After the emulator is left Disko shows what became of its save, and nothing else.

**Precondition.** A game with a synced save. Disko is on.

**Steps.**

1. Start the game, make no save, and press Home.
2. Start it again, save in it, and press Home at once.
3. Do the same once more, and open another app in place of the home app.

**Expected result.** With nothing saved he goes after five seconds. With a save he stays until the tick was shown, and then goes. After the emulator was left he speaks of no other game and never lists the emulator's saves.

**TC-DISKO-1901.** After Android ended the app in the middle of a game Disko is back with the same game.

**Precondition.** A game is running and Disko names it.

**Steps.**

1. End the app from Android while the game goes on, as Android does when memory is short.
2. Wait until the app runs again, and do not touch the screen.
3. Tap Disko.

**Expected result.** He is back by himself. His bubble names the same game and says how its save stands.

**TC-DISKO-1902.** Disko's list at an emulator's menu is whole on every screen.

**Precondition.** An emulator with at least three synced saves, one of a game with a long name. A wide and a nearly square handheld.

**Steps.**

1. Open the emulator, stay at its menu and tap Disko at once, on each handheld.

**Expected result.** The emulator's icon is there from the first moment. Three cards of one height and "Sync" are whole on the screen, with nothing to scroll. A name takes two lines at most, and every other line one.

**TC-DISKO-1903.** The strip at the edge leaves the handheld's own menu alone and is easy to touch.

**Precondition.** A handheld that has a menu of its own at the middle of the edge. A game is running.

**Steps.**

1. Push Disko to that edge at the middle of its height.
2. Swipe the handheld's own menu in and close it.
3. Touch the strip. Push him back, and slide a finger on the strip toward the middle of the screen.
4. Use Android's own gesture at the edge, away from the strip.

**Expected result.** The strip stands just above or below the middle quarter. The menu opens as always. The touch and the slide each bring Disko out. Android's gesture works as always.

**TC-DISKO-1904.** The player's choices for Disko hold over every emulator.

**Precondition.** Disko is on. A game has a newer save on the server than on the handheld, ready to be sent while the game runs.

**Steps.**

1. In Settings, Emulators, open "Disko". Choose "Left", "Edge strip", "Large" and "High".
2. Open an emulator. Touch the strip, leave the emulator and open it again.
3. Drag him to the right side and read "Side" in Settings.
4. With the choices as they are, let the newer save arrive while the game runs.

**Expected result.** He starts as the strip on the left, and comes out large and more see-through. Opened again, he starts as the strip. After the drag "Side" says "Right". The newer save is shown on him in red.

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
| TC-DISKO-036 | app | PR-DISKO-2.2 | where the app may not appear over others, what needs the player is a notification |
| TC-DISKO-037 | app | PR-DISKO-2.1 | a save that needs a decision is a notification by its game, unless Disko shows it over its emulator |
| TC-DISKO-038 | app | PR-DISKO-2.1 | an emulator that starts syncing is said once, and not again at its next save |
| TC-DISKO-039 | app | PR-DISKO-2 | an emulator that starts syncing is written in Activity |
| TC-DISKO-719 | app | PR-DISKO-2.1 | every notification is a title and a text in the words of its kind |
| TC-DISKO-720 | app | PR-DISKO-2.2 | a decision Disko shows over its emulator is not a notification as well |
| TC-DISKO-721 | app | PR-DISKO-2.2 | turned off in Settings Disko is not shown, and an emulator that needs the player is a notification |
| TC-DISKO-722 | app | PR-DISKO-2.1 | the one notification names the last save that moved, and says Paused with Resume while everything is paused |
| TC-DISKO-950 | app | PR-DISKO-2.1 | a press on the notification that names the last save that moved opens that game's page |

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
| TC-DISKO-044 | app | PR-DISKO-3 | Disko's mood is how things stand, as the bottom card has it |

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
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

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
| TC-SCREEN-1004 | app | PR-SCREEN-1.2 | a number beside a word is the number of games behind it, in any library |
| TC-SCREEN-1005 | app | PR-SCREEN-1.3 | a button that would do nothing is not on the page |
| TC-SCREEN-1128 | app | PR-SCREEN-1 | with nothing left to allow Permissions still has its five rows, each saying Allowed with nothing to press |
| TC-SCREEN-1523 | app | PR-SCREEN-1.3 | every kind of row leads to its game, its emulator or the server, and B back to that row |
| TC-SCREEN-1731 | app | PR-SCREEN-1 | a row of Activity is told as pressable only where a press does something |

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
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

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

1. Open Settings and note every number beside a word, such as the games beside a games folder.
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
| TC-SCREEN-009 | pc | PR-SCREEN-2.1 | an emulator is ready exactly when its saves can sync, and otherwise asks for the one thing in the way |
| TC-SCREEN-010 | pc | PR-SCREEN-2.1 | what a screen reads of a save does not change while it is being read |
| TC-SCREEN-011 | pc | PR-SCREEN-2.3 | a save that was downloaded is as old as it was on the server |
| TC-SCREEN-012 | pc | PR-SCREEN-2.3 | a state that was downloaded is as old as it was on the server |
| TC-SCREEN-013 | app | PR-SCREEN-2.4 | a game's page finds a game just added to the server, and one put in or removed outside the app |
| TC-SCREEN-014 | app | PR-SCREEN-2 | a game that has arrived is here at once, while others still come |
| TC-SCREEN-015 | app | PR-SCREEN-2 | a game's page stays with its game when it is fetched or removed, whatever the file is called |
| TC-SCREEN-016 | app | PR-SCREEN-2 | a game is shown under the emulator it was last played in, by a save or a save state |
| TC-SCREEN-017 | pc | PR-SCREEN-2.3 | a save state that arrived is as old as when it was made |
| TC-SCREEN-018 | pc | PR-SCREEN-2 | a save that is gone together with its game stays away, and comes back with it |
| TC-SCREEN-019 | pc | PR-SCREEN-2 | a save gone from a memory card together with its game stays away, and comes back with it |
| TC-SCREEN-023 | app | PR-SCREEN-2.8 | the bottom card is the most pressing thing there is to show, one at a time, and never says that all is synced |
| TC-SCREEN-024 | pc | PR-SCREEN-2 | a save found on the device is as old as its file, not as new as the app's first look at it |
| TC-SCREEN-108 | app | PR-SCREEN-2 | on an emulator's page the bottom card is that emulator's and its games', in the order the page gives, each with its own words and its one button |
| TC-SCREEN-115 | app | PR-SCREEN-2 | on a game's page the bottom card is kept to that game and its emulator, and a stop shows the game |
| TC-SCREEN-802 | app | PR-SCREEN-2 | inside a folder the bottom card is the folder's, and the browser does not ask again for the folder it is choosing |
| TC-SCREEN-900 | app | PR-SCREEN-2 | Activity has its kinds of row and no others, each with its one or two words |
| TC-SCREEN-901 | app | PR-SCREEN-2 | a save that moved is told by Save or Save state, the device it came from and the name of its file |
| TC-SCREEN-905 | app | PR-SCREEN-2 | a game that arrived or went is logged with its size and its folder, and a chosen folder with its place |
| TC-SCREEN-950 | app | PR-SCREEN-2.1 | a save the player kept as this device's own is from this device on Last played, whichever device first sent the same contents |
| TC-SCREEN-1000 | pc | PR-SCREEN-2 | the devices that sent saves are listed latest first, each once, named from wherever the server names them |
| TC-SCREEN-1001 | pc | PR-SCREEN-2 | what the last look found is shown again after a restart, and a file from a newer version of the app is still read |
| TC-SCREEN-1002 | pc | PR-SCREEN-2 | the list of what the app did is read newest first, keeps only its last lines, and a line that cannot be written stops nothing |
| TC-SCREEN-1006 | app | PR-SCREEN-2.5 | while a page works its strip shows the bar, and at rest it does not |
| TC-SCREEN-1507 | app | PR-SCREEN-2.1 | with the server away Home says so at once with nothing to press, its games can still be opened, and the card goes when the server is back |
| TC-SCREEN-1515 | app | PR-SCREEN-2.1 | two different saves are said the same on Home, on the emulator's page and on the game's page, and X brings the highlight to the two |
| TC-SCREEN-1522 | app | PR-SCREEN-2.1 | the filter shows each choice's own rows, by the controller and by a tap, and is kept when the player comes back from another tab |
| TC-SCREEN-1231 | app | PR-SCREEN-2.10 | a folder's names are there before its counts, and counting moves nothing under a player who has moved |

#### TS-SCREEN-2.2 By hand

**Objective.** Prove by hand, on a handheld, that: All pages work from the same facts at the same moment, and a page says only what is known now.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-025 | manual | PR-SCREEN-2.5 | A page shows that work is going on whenever what it shows changes |
| TC-SCREEN-026 | manual | PR-SCREEN-2.6 | A page waits for the player's press and never moves on by itself |
| TC-SCREEN-027 | manual | PR-SCREEN-2.7 | No page shows a time the app cannot know |
| TC-SCREEN-028 | manual | PR-SCREEN-2.9 | That the server lacks a game is said of that game alone |
| TC-SCREEN-1591 | manual | PR-SCREEN-2.10 | A page that is still reading says so, and says that there is nothing only once it is known |
| TC-SCREEN-1720 | manual | PR-SCREEN-2.11 | Every row of Activity opens what it is about, and B leads back to it |

**TC-SCREEN-025.** A page shows that work is going on whenever what it shows changes.

**Precondition.** The app is set up; the server has a game to download and a newer save for a game here.

**Steps.**

1. Open the emulator's tab "On server", tick a game and press "Download".
2. Watch the game's row and the bottom card until it is done.
3. Open Home, and send the newer save from a second handheld.
4. Watch the emulator's card and the bottom card.
5. Open a game's page and watch it as it opens.

**Expected result.** Each change is led by a sign of work: the bar and "Downloading" for the game, the moving mark and the line that a save is moving for the save, the checking line while saves are being checked. Nothing on a page changes without one of these being shown first.

**TC-SCREEN-026.** A page waits for the player's press and never moves on by itself.

**Precondition.** The app is not set up; a server is reachable on the network. The handheld has games that are missing on the server.

**Steps.**

1. Start setup and go to the Server step.
2. Let the search for the server end and touch nothing for one minute.
3. Press the lit button to go on.
4. In the game library step, press "Use helper", let the helper end, and touch nothing for one minute.
5. On an emulator's page, download a game and touch nothing when it ends.

**Expected result.** When what was waited for has happened, one line changes and a button lights up; the page stays as it is until the button is pressed. No page goes to the next step, swaps its content or jumps to another page by itself.

**TC-SCREEN-027.** No page shows a time the app cannot know.

**Precondition.** The app is set up; a large game is ready to download; the server has a console to download in the game library step.

**Steps.**

1. Download the large game and read the row and the bottom card while it runs.
2. Open "Set up game library" and read the page before and during a download.
3. Read the cards on Home and Disko's bubble while saves are checked.
4. Open a game's page whose saves came from another device and read the times in the list.

**Expected result.** No page shows time left, an estimated end or a duration for a download, a move or a check. The only times shown are when a save was made or last saved.

**TC-SCREEN-028.** That the server lacks a game is said of that game alone.

**Precondition.** An emulator with several synced games and one game the server lacks.

**Steps.**

1. Open Home and read the emulator's card and the bottom card.
2. Open the emulator's page and read the tabs and the bottom card.
3. Open the tab "On device" and find the game.
4. Open Activity.
5. Pull down the notifications.

**Expected result.** Only the game's own card carries "Missing on server". The emulator's card on Home keeps the mark of its other games, and no bottom card, tab, Activity row or notification speaks of the missing game.

**TC-SCREEN-1591.** A page that is still reading says so, and says that there is nothing only once it is known.

**Precondition.** The app is set up. The server holds a save of a game that has none on this device. A folder with many games is on the device and is not a games folder of the app.

**Steps.**

1. Open the page of the game whose save is only on the server, and watch the place of its saves.
2. Turn Wi-Fi off, close the app, open it again and open the same page.
3. Turn Wi-Fi on. In Settings, Games, press "Choose" on "Add folder" and walk to the folder with many games. Watch the rows and the bottom card in each folder on the way.
4. Press "Select" and read the folder's row at once.
5. Open an emulator that plays those games, on "On device", before the folder has been read.

**Expected result.** The page of the game never says "No saves yet": it shows "Reading the saves" with the moving bar, or the saves at once, and with Wi-Fi off "Server not reached" or the saves it knew last. In the browser the names come first and the counts follow, and the bottom card always names the folder stood in, with "Counting" until its count is known. The folder's row says "reading" and never "0 games". The emulator's page says "Reading your games" and never "No games found" before the folder has been read.

**TC-SCREEN-1720.** Every row of Activity opens what it is about, and B leads back to it.

**Precondition.** Activity has a row for a save that moved, a game that was deleted, an emulator whose sync was turned off, and the server. One game with a save is played in two emulators.

**Steps.**

1. Press A on the row of the save, then B.
2. Press A on the row of the deleted game, then B.
3. Press A on the row of the emulator, then B.
4. Press A on the row of the server, then B.
5. Save in the game that is played in two emulators, once in each, and press A on each of the two rows.

**Expected result.** The save's row opens the game's page in the emulator it was played in. The deleted game's row opens that emulator on "On server". The emulator's row opens that emulator, and the server's row the part "Server" of Settings. Each of the two rows of step 5 opens the page of its own emulator. B leads back to the row each time.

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
| TC-SCREEN-037 | app | PR-SCREEN-3 | an emulator whose folder cannot be reached is not called synced anywhere, and is again once it is back |
| TC-SCREEN-038 | app | PR-SCREEN-3.6 | a game's card and page say where it is - the storage by an icon, the folder in words, and two of one title by their folders |
| TC-SCREEN-113 | app | PR-SCREEN-3 | a game carries one mark on its page, gray with no save yet, the arrow down while a disc downloads, and none while sync is off |
| TC-SCREEN-907 | app | PR-SCREEN-3 | Permissions always has the five permissions in the words of setup, and marks only what sync cannot do without |
| TC-SCREEN-954 | app | PR-SCREEN-3 | a game with no save yet carries the gray mark on its card and its row, as on its page |
| TC-SCREEN-1100 | app | PR-SCREEN-3 | with nothing set up, Server and Permissions say what is missing and carry the red mark, and no other row does |
| TC-SCREEN-1101 | app | PR-SCREEN-3 | while app storage is locked Emulators says so and carries the red lock, and one permission to allow is counted |
| TC-SCREEN-1506 | app | PR-SCREEN-3.3 | an emulator locked by Android is said on Home, and X leads to the page that unlocks it and B back |
| TC-SCREEN-1593 | app | PR-SCREEN-3.7 | when the saves folder or a game is moved, the open page shows the new place of each, and the place of its first save state |
| TC-SCREEN-1244 | app | PR-SCREEN-3 | versions of one game in one folder have what tells them apart beside their name everywhere, and any other name stays short |
| TC-SCREEN-1723 | app | PR-SCREEN-3.6 | three versions of a game with a long name are told apart at a glance in the list, the grid and the details, on both screens |
| TC-SCREEN-1726 | app | PR-SCREEN-3.1 | each mark is read out once, a row with nothing to press is not told as one to press, and a switch says that it is one |
| TC-SCREEN-2005 | app | PR-SCREEN-3.8 | no device is named for a save of which it is not known where it was made |
| TC-SCREEN-2006 | app | PR-SCREEN-3.8 | the time beside Synced is that of the save in use, also after an earlier one was put back |
| TC-SCREEN-3105 | app | PR-SCREEN-3.8 | a save and a save state that moved are named by their files, on both screens |
| TC-SCREEN-3106 | app | PR-SCREEN-3.8 | the bottom card names the file of the save it asks about on one line, also a long one, on both screens |
| TC-SCREEN-3107 | app | PR-SCREEN-3.8 | a package on this device is named by its headers alone as by all of it, and one that is broken has no name |

#### TS-SCREEN-3.2 By hand

**Objective.** Prove by hand, on a handheld, that: A game and an emulator carry the same mark, which says how a save stands.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-039 | manual | PR-SCREEN-3.5 | A mark stands with its words on an emulator's card and on a game's page, and alone everywhere else |
| TC-SCREEN-1900 | manual | PR-SCREEN-3.8 | A save is said in the same way on every page and at Disko |
| TC-SCREEN-1901 | manual | PR-SCREEN-3.6 | Two games of one name in a list are told apart |

**TC-SCREEN-039.** A mark stands with its words on an emulator's card and on a game's page, and alone everywhere else.

**Precondition.** The app is set up with a synced game, a game whose save is moving, and a game that needs the player.

**Steps.**

1. Open Home and read each emulator's card.
2. Open an emulator's page in the list view and read each row, then the details on the right.
3. Switch to the grid view and read each game's card.
4. Open a game's page and read the line under its name.

**Expected result.** On an emulator's card and on a game's page the mark stands with its words: "Synced", "Uploading", "Downloading", "Checking", "No save yet", "Sync off", "Not installed" or "Not synced", and the words agree with the mark. In the list and on a game's card the mark stands alone, beside other facts only (the storage icon, the console, the day it was last saved). In the list view the details on the right carry no mark: they say "Last played" with the time, or the words of a game that is not synced.

**TC-SCREEN-1900.** A save is said in the same way on every page and at Disko.

**Precondition.** A game has a save from this device, one from another device, and a save state. The two devices have different saves, so that a choice waits.

**Steps.**

1. Read the saves on the emulator's page beside the list.
2. Read them on the game's page.
3. Read the two saves on the bottom card and in Disko's bubble.
4. Read the rows of the game in Activity, and Disko's list at the emulator's menu.

**Expected result.** Each says "Save" or "Save state" and its time, then "This device" or the other device's name and the size, and last the name of its file as a file manager shows it on this handheld. In Activity the time stands at the right, and there and in Disko's list there is no size. Where a name is too long its ending is in sight all the same. On the bottom card the name stands under the game's.

**TC-SCREEN-1901.** Two games of one name in a list are told apart.

**Precondition.** Two different games of one name are in two folders, and two more of one name are in one folder.

**Steps.**

1. Open the emulator that plays them, in the list and in the grid.
2. Find them with Search on Home.

**Expected result.** The two in different folders each show their folder. The two in one folder each show the part of the file's name that differs.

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
| TC-SCREEN-047 | app | PR-SCREEN-4 | a choice between two devices names the other one |
| TC-SCREEN-050 | app | PR-SCREEN-4.4 | an error is said in the app's words, whatever the system calls it |
| TC-SCREEN-1003 | pc | PR-SCREEN-4.4 | every kind of error is said in the app's own words, and one it has no words for goes to the logs |
| TC-SCREEN-1102 | app | PR-SCREEN-4 | More holds Setup, Sign out, Reset app and About, each with what it does and its button, red on the two that take something away |
| TC-SCREEN-1103 | app | PR-SCREEN-4.3 | Reset app asks first, naming what the app forgets and what stays, and Cancel, B or a second press of A reset nothing |
| TC-SETUP-1735 | app | PR-SCREEN-4.5 | no word on the page of the helper is a sentence or speaks to the player, but for Disko's |

#### TS-SCREEN-4.2 By hand

**Objective.** Prove by hand that: Text in the app is formal, short and clear, and each word means one thing everywhere.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-2000 | manual | PR-SCREEN-4.5 | Text on a screen is a label, in the app and in PixelRelay Helper |
| TC-SCREEN-2001 | manual | PR-SCREEN-4.6 | Nothing that is needed is said by Disko alone |

**TC-SCREEN-2000.** Text on a screen is a label, in the app and in PixelRelay Helper.

**Precondition.** The app and PixelRelay Helper, with every page and state that can be brought up.

**Steps.**

1. Read every title.
2. Read every line under a title, in a row and on a button.
3. Look for "you", "your", "it", for full sentences and for questions.

**Expected result.** A title is a name or a state of two to four words. A line is a label, a value or a short instruction, with " · " between its parts. No full sentence and no question stands there but the one that asks to confirm. Each page still says what it is, why, and what comes next.

**TC-SCREEN-2001.** Nothing that is needed is said by Disko alone.

**Precondition.** The app and PixelRelay Helper.

**Steps.**

1. Cover Disko's bubble on every page and go through setup, "I need a server", "Use helper" and "Set up server".

**Expected result.** Every page is understood and every step can be done without his line.

### PR-SCREEN-5 Every page has the same frame

#### TS-SCREEN-5.1 Automated tests

**Objective.** Prove by automated tests that: Every page has one frame that never moves: a slim bar on top, which is fixed, and the content below it, with nothing fixed at the bottom.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-SCREEN-5 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-054 | app | PR-SCREEN-5 | a game's history has every save and state, on this device and on the server, whoever sent it |
| TC-SCREEN-055 | app | PR-SCREEN-5.3 | a game's page shows the saves of the emulator it was opened from, and none of another emulator's |
| TC-SCREEN-056 | app | PR-SCREEN-5.3 | a game saved in another emulator as well says so in one line, and nothing of it can be restored from here |
| TC-SCREEN-057 | app | PR-SCREEN-5.3 | a game opened from an emulator's search opens that emulator's page for it |
| TC-SCREEN-058 | app | PR-SCREEN-5 | a save is called what its emulator called it, not what it was packed as |
| TC-SCREEN-059 | app | PR-SCREEN-5 | a save in a game's history is said to be from the device that sent it |
| TC-SCREEN-060 | app | PR-SCREEN-5 | a save keeps its device's name when the server drops its first copy |
| TC-SCREEN-062 | app | PR-SCREEN-5 | a letter at the edge of the games leads to the first game of that letter |
| TC-SCREEN-063 | app | PR-SCREEN-5 | LB and RB go one tab to the side and stop at the last |
| TC-SCREEN-064 | app | PR-SCREEN-5 | the tabs are in the middle of the bar, and move aside before the page's name is cut |
| TC-SCREEN-065 | pc | PR-SCREEN-5 | LB and RB move between the tabs of an emulator's page, and are shown beside them |
| TC-SCREEN-067 | pc | PR-SCREEN-5 | Android's own bars are hidden while the app is open |
| TC-SCREEN-069 | app | PR-SCREEN-5 | Home has one card for each emulator the app can look after, and one that needs the player keeps its place |
| TC-SCREEN-070 | app | PR-SCREEN-5 | a card never changes its place on Home |
| TC-SCREEN-071 | app | PR-SCREEN-5 | a tile says all synced only when everything of that emulator is in sync and its folder is trusted |
| TC-SCREEN-072 | app | PR-SCREEN-5 | an emulator's saves are what needs the user, then the others, and none of a game that is missing on the server |
| TC-SCREEN-073 | app | PR-SCREEN-5 | Played is the games played in the emulator, the one played last first, a game with only a save state among them and none that is missing on the server |
| TC-SCREEN-074 | app | PR-SCREEN-5 | under a game's name stand its system and when it was last saved |
| TC-SCREEN-075 | pc | PR-SCREEN-5 | a line about a save is its game and one or two words |
| TC-SCREEN-076 | pc | PR-SCREEN-5 | what went wrong with a save is a problem, and says why without sizes or times |
| TC-SCREEN-077 | pc | PR-SCREEN-5 | games that move are told apart from saves |
| TC-SCREEN-078 | app | PR-SCREEN-5 | a save state that moved is a line of its game, and a save that arrived is said once |
| TC-SCREEN-079 | pc | PR-SCREEN-5 | a line about an emulator or the server is no game, and only a failure is a problem |
| TC-SCREEN-080 | app | PR-SCREEN-5 | Activity is by day, the newest first, and the same thing on end is one row with the time of the last |
| TC-SCREEN-081 | app | PR-SCREEN-5 | the devices are those that sent a save, each with its last |
| TC-SCREEN-082 | app | PR-SCREEN-5 | a save state's history says which device made it, as a save's does |
| TC-SCREEN-083 | app | PR-SCREEN-5 | a memory card save on the server is never said to be RetroArch's |
| TC-SCREEN-084 | app | PR-SCREEN-5 | the three tabs stay ready side by side, and only the one shown answers Back |
| TC-SCREEN-104 | app | PR-SCREEN-5 | Home is the emulators only, each card with the one mark, and Search finds the games of every emulator |
| TC-SCREEN-105 | app | PR-SCREEN-5 | a list scrolls until the row the highlight is on is clear of the floating pieces and the bottom card |
| TC-SCREEN-109 | app | PR-SCREEN-5 | the details of a game in the list view use the words of the game's page, and those of a game on the server say where it goes and the room left |
| TC-SCREEN-110 | app | PR-SCREEN-5 | an emulator's page has the three tabs Played, On device and On server |
| TC-SCREEN-111 | app | PR-SCREEN-5 | a game's page shows the game by its lines, with Discs for a game in several |
| TC-SCREEN-112 | app | PR-SCREEN-5 | a save's row says its time, its device, its file, what made it and its size, and the rows are the newest first |
| TC-SCREEN-116 | app | PR-SCREEN-5 | the bottom card stands aside while the keyboard is open |
| TC-SCREEN-800 | app | PR-SCREEN-5 | an emulator's settings have one row for each thing, in the order Sync, Saves, Save states, Access |
| TC-SCREEN-902 | app | PR-SCREEN-5 | a day's heading is Today, Yesterday or its weekday and date, and the record goes back thirty days |
| TC-SCREEN-903 | app | PR-SCREEN-5 | the three choices narrow the rows, what went wrong stands with what it is about, and a row about an emulator or a connection stands under All |
| TC-SCREEN-1104 | app | PR-SCREEN-5 | Settings shows seven rows in their order with how each stands, under Disko and the three tabs and nothing else |
| TC-SCREEN-1105 | app | PR-SCREEN-5 | inside every part the bar holds Disko, Back with Settings and B, and the part's name, and no tabs |
| TC-SCREEN-1106 | app | PR-SCREEN-5 | Server holds Address with Change, Server website with Open, and Devices with a line for each device, its last save at the right, and nothing to press |
| TC-SCREEN-1107 | app | PR-SCREEN-5 | rows that do not fit scroll up and down, and the row the highlight goes to is brought clear of the bar and of the bottom card |
| TC-SCREEN-1508 | app | PR-SCREEN-5.1 | on both screens Home, its carousel and its search results have no word cut and nothing out of reach, with the bottom card up |
| TC-SCREEN-1514 | app | PR-SCREEN-5.1 | on both screens an emulator's page has no word cut and nothing out of reach, in the grid, the list, On server and Search, with the bottom card up |
| TC-SCREEN-1592 | app | PR-SCREEN-5.1 | from game to game down the list the details stand still, each line at its height and all at one distance |
| TC-SCREEN-1700 | app | PR-SCREEN-5.4 | Select turns the list into the grid and back, by the controller and by a tap, and the next emulator opens the same way |
| TC-SCREEN-1516 | app | PR-SCREEN-5.3 | a game saved in two emulators shows each one's saves apart, and Also in leads to the other and B back |
| TC-SCREEN-1518 | app | PR-SCREEN-5.1 | on both screens a game's page has no word cut and nothing out of reach, with many saves, a choice and the warning |
| TC-SCREEN-1521 | app | PR-SCREEN-5.1 | on both screens an emulator's settings and the folder browser have no word cut and nothing out of reach |
| TC-SCREEN-1214 | app | PR-SCREEN-5 | a save that waits for the server is the one in use on its game's page, and not one to restore |
| TC-SCREEN-1225 | app | PR-SCREEN-5 | in the carousel Last played is a wide card among the emulators, and no card ever lies on another |
| TC-SCREEN-1227 | app | PR-SCREEN-5.1 | the three tabs stand in the middle of the nearly square screen, in one place on Home, Activity and Settings |
| TC-SCREEN-1228 | app | PR-SCREEN-5.1 | the three tabs stand in the middle of the wide screen, in one place on Home, Activity and Settings |
| TC-SCREEN-1240 | app | PR-SCREEN-5 | Also in in the list view keeps the view, and brings the same game of the other emulator into the middle of its list, lit up once |
| TC-SCREEN-1241 | app | PR-SCREEN-5 | Also in lights up the game it leads to for a moment, ends with any press, and never piles up pages |
| TC-SCREEN-1133 | app | PR-SCREEN-5 | every move on Settings ends in the page as it settles, and is kept frame by frame |
| TC-SCREEN-1405 | app | PR-SCREEN-5 | with thousands of games, a tab of an emulator's page is there at once |
| TC-SCREEN-1408 | app | PR-SCREEN-5.1 | nothing that scrolls is seen behind the bar, in the grid and in the list |
| TC-SCREEN-1409 | app | PR-SCREEN-5 | in the list view the details are those of the game the highlight rests on, and right goes into no other game's |
| TC-SCREEN-1724 | app | PR-SCREEN-5.1 | of two different saves from a device with a long name both sizes stay in sight, on both screens |
| TC-SCREEN-1725 | app | PR-SCREEN-5.1 | after a pick on the bottom card the save in use is in view with the highlight on it, and without the server it is not said to be checked |
| TC-SCREEN-1729 | app | PR-SCREEN-5 | however far a list is scrolled nothing of it is drawn over the bar or above where it begins |
| TC-SCREEN-2002 | app | PR-SCREEN-5.6 | Help has Questions, which the browser opens, and Logs, which are shared, and B leads back to its row |
| TC-SCREEN-2003 | app | PR-SCREEN-5.6 | a handheld without a browser, a file being made and one that could not be made are said on the rows of Help |
| TC-SCREEN-2004 | app | PR-SCREEN-5.6 | the row of the logs says that the file is made, and why it was not where that is known |
| TC-SCREEN-1730 | app | PR-SCREEN-5 | a name longer than its place fades at its end and is never cut hard, on a card, a row and a folder's card |
| TC-SCREEN-2007 | app | PR-SCREEN-5.7 | a row that arrives leaves the highlight on the row it stands on, on the first and further down, also when it is the same thing once more |
| TC-SCREEN-2009 | app | PR-SCREEN-5.7 | at a cold start Last played stands there with the first cards and the highlight on it, and nothing moves when the games have been read |
| TC-SCREEN-2011 | app | PR-SCREEN-5.7 | at the very first opening the game last played may come after the emulators, and the highlight is on it unless the player went to an emulator, which stays theirs |
| TC-SCREEN-3101 | app | PR-SCREEN-5.1 | with ten emulators and the carousel at its last card, Activity, Settings and its parts are drawn as from the first card, and a tap beside their rows does nothing on Home |
| TC-SCREEN-3102 | app | PR-SCREEN-5.8 | Back carries the name of the page it leads to or none, and whose game a page is about stays on it |
| TC-SCREEN-3103 | app | PR-SCREEN-5.8 | the folder browser's Back names the emulator only where it leads to it, and whose folder is chosen stays in the bar |
| TC-SCREEN-3104 | app | PR-SCREEN-5.1 | what the bottom card says is whole for two saves and for a newer one, with the longest name of an emulator and with larger text, on both screens |
| TC-SCREEN-2010 | app | PR-SCREEN-5.7 | a game last played that is gone at the next start takes its card with it, and a highlight the player moved stays on its emulator |

#### TS-SCREEN-5.2 By hand

**Objective.** Prove by hand, on a handheld, that: Every page has one frame that never moves: a slim bar on top, which is fixed, and the content below it, with nothing fixed at the bottom.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-SCREEN-085 | person | PR-SCREEN-5 | walk |
| TC-SCREEN-086 | manual | PR-SCREEN-5.2 | A game is in every emulator that opens it, and a game no installed emulator opens is not shown |
| TC-SCREEN-1134 | manual | PR-SCREEN-5.4 | Home opens as the carousel and an emulator as the list, and a view the player chose is kept |
| TC-SCREEN-1902 | manual | PR-SCREEN-5.5 | "Also in" leads to the same game in the other emulator and back |

**TC-SCREEN-085.** A person has looked at every screen of this exact build, in both themes and on both screen shapes, and found them right.

**Precondition.** The build under test is installed, and the app has not been changed since it was built. A wide screen and a square screen are at hand, and the app can be switched between the light theme and the dark theme.

**Steps.**

1. Look at the home screen as somebody who was told nothing about the app.
2. Look at an emulator's screen.
3. Look at a game's screen.
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

**TC-SCREEN-086.** A game is in every emulator that opens it, and a game no installed emulator opens is not shown.

**Precondition.** Two installed emulators open the same system (such as RetroArch and a standalone emulator), with a game of that system on the handheld. The games folder also holds a game of a system for which no emulator is installed.

**Steps.**

1. Open the first emulator's page and the tab "On device".
2. Open the second emulator's page and the tab "On device".
3. Search on Home for the game of the system that has no emulator.
4. Look through every emulator's "On device" tab for it.

**Expected result.** The shared game is listed in both emulators. The game that no installed emulator opens is in no list and no search result.

**TC-SCREEN-1134.** Home opens as the carousel and an emulator as the list, and a view the player chose is kept.

**Precondition.** The app was set up afresh and no view was chosen in it yet. Two emulators have games.

**Steps.**

1. Open the app on Home.
2. Open an emulator.
3. Press Select there, then open the other emulator.
4. On Home press Select, close the app and open it again.

**Expected result.** Home opens as the carousel, and the emulator opens as the list with the game beside it. After Select it is the grid, and the other emulator opens as the grid too, and after the restart Home opens as the grid.

**TC-SCREEN-1902.** "Also in" leads to the same game in the other emulator and back.

**Precondition.** A game far down the list has a save in two emulators.

**Steps.**

1. In the list view of the first, go to the game, press right and press A on "Also in".
2. Watch the page as it comes. Press B.
3. Press "Also in" again, and press down at once.
4. Switch to the grid, open the game's page and press "Also in", then B.

**Expected result.** The other emulator's list comes with the game in its middle, its row filled with the accent for a moment, the highlight on it and its details beside it. B leads back to the same game in the first list. A press in that moment ends it and moves the highlight. From the game's page the game's page in the other emulator opens, and B leads back.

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
| TC-SCREEN-089 | pc | PR-SCREEN-6 | a button stands out from the panel under it, in the dark theme and the light one |
| TC-SCREEN-1108 | app | PR-SCREEN-6 | every row is drawn with its picture at the left and its one control at the right, a switch in the accent while it is on, and nothing at the right of a row with nothing to press |
| TC-SCREEN-1109 | app | PR-SCREEN-6 | Appearance holds Theme with Dark and Light and Color with eight colors, each with the chosen one marked |
| TC-SCREEN-1110 | app | PR-SCREEN-6.1 | on the nearly square screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1111 | app | PR-SCREEN-6.1 | on the nearly square screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1112 | app | PR-SCREEN-6.1 | on the wide screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1113 | app | PR-SCREEN-6.1 | on the wide screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1114 | app | PR-SCREEN-6.1 | with nothing set up, on the nearly square screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1115 | app | PR-SCREEN-6.1 | with nothing set up, on the nearly square screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1116 | app | PR-SCREEN-6.1 | with nothing set up, on the wide screen in the dark look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1117 | app | PR-SCREEN-6.1 | with nothing set up, on the wide screen in the light look nothing of Settings or its parts is cut, covered, overlapping, too small or unnamed |
| TC-SCREEN-1727 | app | PR-SCREEN-6 | each of the eight colors can be told from what it stands on, as a color to pick, as the highlight, as the chosen tab and in a switch, in both looks |
| TC-SCREEN-1728 | app | PR-SCREEN-6 | the bar is whole and stands still on every page, after a change of view and back, after another page, after Search, and with larger text |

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
4. Look at an emulator's settings.
5. Look at the folder browser.
6. Look at Activity.
7. Look at Settings and each of its parts.
8. Look at About.
9. Look at the setup screens.
10. Look at the Unlock page.
11. Look at the game library page, opened from Settings.
12. Look at Disko.
13. See each of them in the light theme and in the dark theme, on the wide screen and on the square screen.
14. If all are right, record the walk with the check command's 'walked' option, naming all twelve screens: home, emulator, game, emulator-settings, folders, activity, settings, about, setup, unlock, library, disko.

**Expected result.** Every one of the twelve screens is right in both themes and on both screen shapes. The record is written only when all twelve are named; otherwise the command lists the screens not looked at yet and records nothing. The record holds the build it was made on, the date and time, and the screens, and counts only for that build.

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
| TC-SCREEN-098 | app | PR-SCREEN-7 | Settings opens on seven rows, each with how it stands, and a mark only when it needs the player |
| TC-SCREEN-106 | app | PR-SCREEN-7.1 | there is one highlight, on exactly one thing, and it glides from the thing it left |
| TC-SCREEN-107 | app | PR-SCREEN-7.2 | a button of the controller does the same thing on every page |
| TC-SCREEN-114 | app | PR-SCREEN-7 | on a game's details left and right go along the row of buttons, and the page opens with the highlight on the save in use |
| TC-SCREEN-801 | app | PR-SCREEN-7 | the way walked leads back step by step, and B from the top of a place leads to the places |
| TC-SCREEN-904 | app | PR-SCREEN-7 | a row opens what it is about by its identifiers, and one that does not say what it is about is no row |
| TC-SCREEN-908 | app | PR-SCREEN-7 | left is minus and right is plus, and a number stops at its end |
| TC-SCREEN-601 | app | PR-SCREEN-7 | on every setup page the highlight starts on what is still to do, or on the main button, and each button is named in at most two words |
| TC-SCREEN-602 | app | PR-SCREEN-7.2 | in setup too LB, RB, X, Y, Select and Start do what the control with their letter does, and are never read as A or B |
| TC-SCREEN-2150 | app | PR-SCREEN-7.2 | no button of setup or of Unlock carries the letter A, wherever the highlight is |
| TC-SCREEN-2152 | app | PR-SCREEN-7.1 | the highlight is seen round the main button of every step as the step opens |
| TC-SCREEN-2151 | app | PR-SCREEN-7.2 | in setup LB and RB go from tab to tab wherever the highlight is |
| TC-SCREEN-953 | app | PR-SCREEN-7.1 | where only Back can be pressed on a setup page, the highlight stands on Back |
| TC-SCREEN-1118 | app | PR-SCREEN-7 | A on each of the seven rows opens its part, and B comes back to the seven rows with the highlight on the row that was opened |
| TC-SCREEN-1119 | app | PR-SCREEN-7.1 | a tap on a row opens its part and a tap on Back leaves it, and the next button of the controller shows the highlight again |
| TC-SCREEN-1120 | app | PR-SCREEN-7.1 | the D-pad moves the highlight row by row and stops at the last row, and left and right leave it where it is |
| TC-SCREEN-1121 | app | PR-SCREEN-7.2 | up from the first row leaves the highlight where it is, and it never goes into the bar, the same before and after a part was opened |
| TC-SCREEN-1122 | app | PR-SCREEN-7.2 | after the parts were opened one after another, up stops at the first row and down still moves the highlight |
| TC-SCREEN-1123 | app | PR-SCREEN-7.3 | LB leads from Settings to Activity and to Home, RB back, and Settings is come back to with the highlight where it stood |
| TC-SCREEN-1124 | app | PR-SCREEN-7.2 | inside a part LB, RB, X, Y, Select and Start do nothing |
| TC-SCREEN-1125 | app | PR-SCREEN-7 | on Theme and on Color left and right move the choice, A takes the next one and begins again after the last, the look changes at once, and a tap chooses as well |
| TC-SCREEN-1126 | app | PR-SCREEN-7.3 | when a warning closes, by Cancel or by its act, the highlight is on the row it came from |
| TC-SCREEN-1127 | app | PR-SCREEN-7 | Open on About opens it with Back to More, its two rows, and the developer tools in a development build alone, and B leads back to More with the highlight on About |
| TC-SCREEN-1129 | app | PR-SCREEN-7.1 | in an app opened by a finger, a section come to by RB has the highlight on its own things, and the first Down never leads to another section's tab |
| TC-SCREEN-1130 | app | PR-SCREEN-7.1 | in an app opened by a finger, Activity come to by RB has the highlight on its own things, and the first Down never leads to another section's tab |
| TC-SCREEN-1131 | app | PR-SCREEN-7.1 | opened by a finger straight on Settings, the first Down leads to its first row and never to another section's tab |
| TC-SCREEN-1132 | app | PR-SCREEN-7.1 | in an app held by its controller, Settings and Activity come to by RB and LB have the highlight on their own things, at once and after the tabs were made ready |
| TC-SCREEN-1500 | app | PR-SCREEN-7.1 | Home is walked with the d-pad, in the grid, and every card is reached and left again |
| TC-SCREEN-1501 | app | PR-SCREEN-7.1 | opened by a player who holds the controller, Home has its highlight on its first card, in the grid and in the carousel |
| TC-SCREEN-1590 | app | PR-SCREEN-7.1 | opened for the first time as the grid, Home has its highlight on Last played and not on the emulator beside it |
| TC-SCREEN-1502 | app | PR-SCREEN-7.1 | everything that is pressed on Home, on an emulator's page, a game's page and Activity is large enough for a finger, on both screens |
| TC-SCREEN-1503 | app | PR-SCREEN-7.3 | each card of Home opens what it shows, by A and by a tap, and B comes back to that card |
| TC-SCREEN-1504 | app | PR-SCREEN-7.1 | the carousel shows each card in turn, A opens the one in the middle, B comes back to it, and the view is still chosen when the app is opened again |
| TC-SCREEN-1505 | app | PR-SCREEN-7.1 | Search on Home finds a game in each emulator that has it, a result opens its page, and B leads back to the results and then to Home |
| TC-SCREEN-1509 | app | PR-SCREEN-7.1 | down a long list the highlight keeps its column and every game on the handheld is reached, always whole on the screen, one missing on the server is passed over, and up leads back to the first |
| TC-SCREEN-1510 | app | PR-SCREEN-7.3 | a game deep in the list is opened by A and by a tap, and B comes back to that game where it stood |
| TC-SCREEN-1511 | app | PR-SCREEN-7.2 | LB and RB lead through Played, On device and On server, each lists its own games, and the highlight is on a game each time |
| TC-SCREEN-1512 | app | PR-SCREEN-7.2 | a letter brings its games in the grid and in the list, and the view chosen with Select is that of every emulator |
| TC-SCREEN-1513 | app | PR-SCREEN-7.1 | Search on an emulator's page finds games of all its tabs, a result acts as on its tab, and B leads back to the results and then to the tab |
| TC-SCREEN-1517 | app | PR-SCREEN-7.1 | everything on a game's page is reached with the d-pad and left again, also after a finger opened it |
| TC-SCREEN-1519 | app | PR-SCREEN-7.1 | every row of an emulator's settings is reached with the d-pad and left again, and B leads back to the emulator's page |
| TC-SCREEN-1520 | app | PR-SCREEN-7.3 | a folder left with B changes nothing |
| TC-SCREEN-1524 | app | PR-SCREEN-7.1 | on both screens a long record is walked to its last row and back to its first, with no word cut and the bottom card up |
| TC-SCREEN-1400 | app | PR-SCREEN-7.1 | the highlight goes from one game to the next without showing at its goal first, going back or going past it, and in the time of one glide |
| TC-SCREEN-1401 | app | PR-SCREEN-7.1 | a press that comes while the highlight is on its way turns it from where it is drawn, and never sends it back to the thing left |
| TC-SCREEN-1402 | app | PR-SCREEN-7.1 | with down held in a long list the highlight goes down and then stands still while the games pass under it |
| TC-SCREEN-1403 | app | PR-SCREEN-7.1 | when a list scrolls to bring a game into view, the highlight and the list arrive together, and the highlight never leaves its game behind |
| TC-SCREEN-1404 | app | PR-SCREEN-7.2 | opened again while its last screen is still being put away, the app answers to LB and RB |
| TC-SCREEN-1406 | app | PR-SCREEN-7.2 | inside an emulator RB and LB go one tab at each press, also pressed faster than the page is drawn, and with the highlight on a letter |
| TC-SCREEN-1407 | app | PR-SCREEN-7.1 | on every page the highlight has a place as the page opens, and the D-pad never takes it into the bar |
| TC-SCREEN-1223 | app | PR-SCREEN-7 | on another page the highlight does not glide, but is on its thing from the start, goes with it, and fades in |
| TC-SCREEN-1224 | app | PR-SCREEN-7 | from one tab or page to another the highlight is never seen on its way, only where it stood and on its new thing |
| TC-SCREEN-1229 | app | PR-SCREEN-7.1 | on every page of the nearly square screen the highlight never goes into the header |
| TC-SCREEN-1230 | app | PR-SCREEN-7.1 | on every page of the wide screen the highlight never goes into the header |
| TC-SCREEN-1226 | app | PR-SCREEN-7.2 | with the filter's menu open the highlight is in it at once and never leaves it, and B leads back to the row it came from |
| TC-SCREEN-2008 | app | PR-SCREEN-7.1 | down and up lead over a stretch of missing games longer than the screen, in the grid and in the list, and stop whole on the screen before one that ends the list |
| TC-SCREEN-2012 | app | PR-SCREEN-7.1 | however fast down and up are pressed in the grid, the highlight stays in its column, and up leads back to the game it came from |
| TC-SCREEN-2013 | app | PR-SCREEN-7.1 | with down and up held in any column, at any speed, the outline has the sides of that column in every frame |
| TC-SCREEN-2100 | app | PR-SCREEN-7.1 | in a folder that is gone into the highlight stands on its first folder, and B goes up onto the folder just come out of |
| TC-SCREEN-2101 | app | PR-SCREEN-7.1 | B out of a folder leads onto that folder, also while the folders above are still being counted |
| TC-SCREEN-2102 | app | PR-SCREEN-7.1 | B leads onto the folder just come out of also in a long list, where that folder moves far as the counts come in |
| TC-SCREEN-2103 | app | PR-SCREEN-7.1 | B in a games folder that Change opened goes up onto that folder |
| TC-SCREEN-2104 | app | PR-SCREEN-7.1 | after a Delete the highlight stands on a game of the page that is led to |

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

1. With the D-pad and the controller's buttons only, open Home, Activity and Settings.
2. Open an emulator, each of its tabs, Search and the gear.
3. Open a game's page, press "Delete" and then "Cancel" in the warning.
4. Download a game under "On server" and cancel it.
5. Open each part of Settings, the folder browser and "Set up game library", and change one setting.
6. On every page, check where the highlight is after each move, and press up from the first thing of the page.

**Expected result.** Every page, button, switch, row and card is reached and pressed without touching the screen. At every moment exactly one thing of the page carries the highlight, and it is visible. It never goes into the bar: up from the first thing leaves it where it is.

**TC-SCREEN-101.** A controller button does the same on every page, and its letter is on the control it presses.

**Precondition.** The app is set up; a bottom card with a button is shown on Home and on an emulator's page.

**Steps.**

1. On Home, an emulator's page, a game's page, Activity, Settings and the folder browser, press B and note what happens.
2. On the pages with tabs, press LB and RB.
3. On the pages with a bottom card, press X.
4. On Home and an emulator's page, press Y, type a name, then B once. On Home press Select as well, and on an emulator's page Start. On Activity press Y, then B.
5. Look at Back, the ends of the tabs, the bottom card's button, Search, Filter, View and the gear for their letters.
6. Look at the foot of every page.

**Expected result.** B goes back one level everywhere; LB and RB go one tab to the side; X presses the bottom card's button; Y opens Search, and on Activity the menu of Filter; one B closes Search, also while the keyboard is up; Select switches the view on Home and inside an emulator; Start opens the emulator's settings. Each of these controls shows its letter on itself, and no page has a strip of button hints.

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
| TC-PROJECT-1304 | app | PR-PROJECT-1.4 | in the app users get nothing but a page to open is taken from what another app hands it, and a development build takes its switches |
| TC-PROJECT-1314 | pc | PR-PROJECT-1.5 | each way a save can end is in the record, with every step before it |
| TC-PROJECT-1315 | pc | PR-PROJECT-1.5 | a save that stands as it stood writes nothing, also after a restart and after a list that was emptied |
| TC-PROJECT-1316 | pc | PR-PROJECT-1.5 | the record stays within its size, the oldest goes first, and the last step of a save that stopped stays known |
| TC-PROJECT-1317 | pc | PR-PROJECT-1.5 | the record goes on after a restart and after a last line that was cut off |
| TC-PROJECT-1318 | pc | PR-PROJECT-1.5 | a save that leaves the list before it was confirmed keeps its last step, with the reason |
| TC-PROJECT-1319 | pc | PR-PROJECT-1.5 | a look the player asked for says so on its line, and is not said again by the next look |
| TC-PROJECT-1320 | app | PR-PROJECT-1.5 | a save that goes up and one that comes down have each step in the record, tied by the server's number of them |
| TC-PROJECT-1321 | app | PR-PROJECT-1.5 | an emulator switched off keeps the last step of a save that was not confirmed, with the reason |
| TC-PROJECT-1322 | app | PR-PROJECT-1.5 | what the player pressed is told from what a look did |
| TC-PROJECT-1323 | app | PR-PROJECT-1.5 | a file an emulator was seen to write, in which the look after it found no new save, is in the record |
| TC-PROJECT-1324 | app | PR-PROJECT-1.6 | a save the server does not take has the reason with the server's own answer, and its way goes on once it is taken |
| TC-PROJECT-1325 | pc | PR-PROJECT-1.7 | where nothing can be written nothing is thrown, and the steps go on once there is room |
| TC-PROJECT-1326 | app | PR-PROJECT-1.7 | where the record cannot be written, saves are synced all the same |
| TC-PROJECT-1327 | app | PR-PROJECT-1.7 | thousands of lines of the routine push out no error and no step, and stay within their size |
| TC-PROJECT-1328 | app | PR-PROJECT-1.8 | no address, token or identifier is in the report after three servers, one of them a plain name, and the names of games are |
| TC-PROJECT-1329 | app | PR-PROJECT-1.8 | nothing of the record leaves the device before Share |
| TC-PROJECT-2021 | app | PR-PROJECT-1.7 | four hours of a game whose file is opened without a pause are in the routine from their first minute |
| TC-PROJECT-2022 | pc | PR-PROJECT-1.7 | an evening of a game whose file is opened without a pause leaves room in the notes, and what was seen is still told |
| TC-PROJECT-2023 | app | PR-PROJECT-1.8 | an app's version that looks like an address stays, and every address is taken out |
| TC-PROJECT-2024 | app | PR-PROJECT-1.5 | a save from another device waits for no other emulator, is in place at once, and is said to be |

#### TS-PROJECT-1.2 By hand

**Objective.** Prove by hand, on a handheld, that: No serial number, email address, Windows user name, token or key is ever published.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-003 | manual | PR-PROJECT-1.2 | The app connects only to the user's server and to the project's page, and the README says so |
| TC-PROJECT-1303 | manual | PR-PROJECT-1.3 | On the network PixelRelay Helper talks only to the handheld, the server, and what the setup needs |
| TC-PROJECT-1330 | manual | PR-PROJECT-1.6 | What is shared shows how far each save came, on both handhelds |
| TC-PROJECT-1331 | manual | PR-PROJECT-1.5 | The record costs next to nothing, in play and asleep |

**TC-PROJECT-003.** The app connects only to the user's server and to the project's page, and the README says so.

**Precondition.** A network monitor on the router shows every address the handheld contacts. PixelRelay is set up. The README is open.

**Steps.**

1. Find in the README what the app connects to.
2. Clear the monitor's list.
3. Use PixelRelay for a day: sync saves, download a game, leave it running overnight.
4. Read the addresses PixelRelay contacted.

**Expected result.** The README names two connections: the user's server, and the project's page for the list of emulators, PixelRelay Helper and newer versions. The monitor shows PixelRelay contacting those two and no other address.

**TC-PROJECT-1303.** On the network PixelRelay Helper talks only to the handheld, the server, and what the setup needs.

**Precondition.** A network monitor shows every address the server's PC contacts, by program.

**Steps.**

1. Open PixelRelay Helper, copy one game each way over Wi-Fi, and copy a folder of the PC to the server. Close it.
2. Set up a server with it.
3. Read the addresses the helper contacted.

**Expected result.** While it copied, the helper contacted the handheld and no other address. While it set up the server it contacted the sources of Docker and RomM and the server itself, and sent nothing about the player or the PC.

**TC-PROJECT-1330.** What is shared shows how far each save came, on both handhelds.

**Precondition.** Two handhelds are connected to one server and sync the same game. The server can be stopped. Nothing was switched on for the logs.

**Steps.**

1. Save in the game on the first handheld, leave the emulator, and wait until the save is on the second one.
2. Play and sync as usual on both for two days.
3. Stop the server. Save in another game on the first handheld and leave the emulator.
4. On each handheld open Settings, Help, and press Share beside Logs. Keep the file on the PC.
5. Open the first page of the first handheld's file.
6. Look in both files for the save of step 1.
7. Search both files for the server's address, the account's name and the serial number of each handheld.

**Expected result.** The first page has a summary and names the save of step 3 with its game, its emulator, its last step and the reason. The save of step 1 has each of its steps in both files, noticed to confirmed in one and received to put in place in the other, with the same server's number. None of what was searched for in step 7 is found. The names of the games are there.

**TC-PROJECT-1331.** The record costs next to nothing, in play and asleep.

**Precondition.** A handheld with the version to be judged, and the version before it, which keeps no such record. The same emulators, games and settings for both. The battery is full at each start, and no cable is in.

**Steps.**

1. With the version before it, play one game for an hour with a save every ten minutes. Note the battery.
2. Leave the handheld asleep for a night. Note the battery and how often it woke for the app.
3. Do the same with the version to be judged. Note as well how much the app's record grew in the hour and in the night.
4. Compare.

**Expected result.** The battery used in play and asleep is the same with both versions, within what two runs of one version differ. The app does not wake the handheld more often. The record stays within its size.

### PR-PROJECT-2 PixelRelay Helper puts every game in its right folder

#### TS-PROJECT-2.1 Automated tests

**Objective.** Prove by automated tests that: PixelRelay Helper brings games from a PC, a drive or the network to the server, and between a handheld and the server, each into the folder of its console, told by what is in the file and never by the rest of its name.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-PROJECT-2 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-004 | pc | PR-PROJECT-2.1 | PixelRelay Helper sorts a mixed pile by what is in the files |
| TC-PROJECT-005 | pc | PR-PROJECT-2.1 | PixelRelay Helper is not misled by a file's name |
| TC-PROJECT-006 | pc | PR-PROJECT-2.14 | PixelRelay Helper keeps the files of one game together |
| TC-PROJECT-007 | pc | PR-PROJECT-2.2 | PixelRelay Helper asks what it cannot tell, and passes over what is there |
| TC-PROJECT-008 | pc | PR-PROJECT-2.4 | PixelRelay Helper knows a game that is there by its files, never by its name |
| TC-PROJECT-009 | pc | PR-PROJECT-2.3 | PixelRelay Helper tells what it found by console, however many games there are |
| TC-PROJECT-010 | pc | PR-PROJECT-2.3 | PixelRelay Helper says what is wrong with a file, and the file stays |
| TC-PROJECT-011 | pc | PR-PROJECT-2.14 | PixelRelay Helper keeps a 3DS game's updates and DLC with it |
| TC-PROJECT-013 | pc | PR-PROJECT-2.5 | PixelRelay Helper copies nothing before its button is pressed, and leaves the player's files as they were |
| TC-PROJECT-015 | pc | PR-PROJECT-2.15 | PixelRelay Helper goes on after a copy that was cut off |
| TC-PROJECT-016 | pc | PR-PROJECT-2.8 | PixelRelay Helper looks through every folder that was chosen |
| TC-PROJECT-018 | pc | PR-PROJECT-2.4 | PixelRelay Helper knows a game that RomM has with its update, and one it has only some of |
| TC-PROJECT-027 | app | PR-PROJECT-2.2 | a folder whose console the app cannot tell has a row of its own with Choose, and one press on the list of consoles answers it |
| TC-PROJECT-028 | pc | PR-PROJECT-2.2 | a folder whose console cannot be told is named with its count, and its games are listed once the console is chosen |
| TC-PROJECT-2006 | pc | PR-PROJECT-2.17 | PixelRelay Helper is used with the keyboard alone |
| TC-PROJECT-2007 | pc | PR-PROJECT-2.18 | PixelRelay Helper copies whole consoles to a handheld without PixelRelay, and none is ticked to start with |
| TC-PROJECT-2014 | pc | PR-PROJECT-2.11 | PixelRelay Helper uses the folder a console has under any of its names, and gives a new one the right name |
| TC-PROJECT-2015 | pc | PR-PROJECT-2.20 | PixelRelay Helper goes on when a game cannot be copied, and says why |
| TC-PROJECT-2016 | pc | PR-PROJECT-2.9 | PixelRelay Helper never cuts a handheld's name |
| TC-PROJECT-2019 | pc | PR-PROJECT-2.21 | PixelRelay Helper - What is found fills a field or a list and opens nothing |
| TC-PROJECT-2020 | pc | PR-PROJECT-2 | every other case of PixelRelay Helper holds as well |

#### TS-PROJECT-2.2 By hand

**Objective.** Prove by hand, on a handheld, that: PixelRelay Helper brings games from a PC, a drive or the network to the server, and between a handheld and the server, each into the folder of its console, told by what is in the file and never by the rest of its name.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-019 | manual | PR-PROJECT-2.6 | Before it copies, the helper says how many games it will copy, and passes over those the server has |
| TC-PROJECT-020 | manual | PR-PROJECT-2.9 | Over Wi-Fi the helper copies what was chosen for the handheld that was picked, with no folder to choose |
| TC-PROJECT-021 | manual | PR-PROJECT-2.8 | Games in folders on the PC need no handheld, and the player's own files stay where they are |
| TC-PROJECT-1300 | manual | PR-PROJECT-2.10 | Nothing is copied before the button for it is pressed, and nothing begins by itself |
| TC-PROJECT-1301 | manual | PR-PROJECT-2.11 | Games land in the right folder in both layouts, nothing there is replaced, and their saves start to sync |
| TC-PROJECT-1302 | manual | PR-PROJECT-2.13 | The helper says where there is not enough storage |
| TC-PROJECT-2002 | manual | PR-PROJECT-2.16 | A handheld without PixelRelay gives and gets games by cable, by the consoles the player ticks |
| TC-PROJECT-2003 | manual | PR-PROJECT-2.15 | A run that was stopped leaves whole games only, and the next one copies the rest |
| TC-PROJECT-2004 | manual | PR-PROJECT-2.17 | The helper is used with the keyboard alone, and with the mouse alone |
| TC-PROJECT-2005 | manual | PR-PROJECT-2.18 | The player ticks which consoles go to a handheld |
| TC-PROJECT-2008 | manual | PR-PROJECT-2.16 | With several handhelds the player picks one, and only that one is touched |
| TC-PROJECT-2009 | manual | PR-PROJECT-2.19 | The bar shows the server the games go to, wherever it is, and a folder that cannot be used is said |
| TC-PROJECT-2010 | manual | PR-PROJECT-2.7 | Each of its tasks can be used without the others, and nothing is remembered but the server |
| TC-PROJECT-2011 | manual | PR-PROJECT-2.12 | After games were copied to the server the app asks it to look, and their saves start to sync |
| TC-PROJECT-2012 | manual | PR-PROJECT-2.20 | A game that cannot be copied does not end the run, and its reason is said |
| TC-PROJECT-2013 | manual | PR-PROJECT-2.6 | While it looks the helper says so, and when nothing is left to copy it says that too |
| TC-PROJECT-2017 | manual | PR-PROJECT-2.21 | The pages of Transfer games stay as they are, whatever comes and goes |
| TC-PROJECT-2018 | manual | PR-PROJECT-2.22 | No sentence in the helper can become untrue when Docker, RomM or Windows change |
| TC-PROJECT-2026 | manual | PR-PROJECT-2.23, PR-PROJECT-2.24 | A move loses no game, also when it is broken off, and leaves saves and other files |
| TC-PROJECT-2027 | manual | PR-PROJECT-2.25 | What is missing where adds up on both sides |
| TC-PROJECT-2028 | manual | PR-PROJECT-2.16, PR-PROJECT-2.21 | Somebody new connects a handheld, by each way, with nobody to ask |
| TC-PROJECT-2029 | manual | PR-PROJECT-2.8, PR-PROJECT-2.21 | Games in a folder, on a NAS and on a USB drive are each found by the card for them |
| TC-PROJECT-2030 | manual | PR-PROJECT-2.20 | Over Wi-Fi a game that was not copied is named with its reason |
| TC-PROJECT-2031 | manual | PR-PROJECT-2.25 | Over Wi-Fi the games that need a cable are counted as missing, once |
| TC-PROJECT-2151 | manual | PR-PROJECT-2.19 | Somebody who picks the folder above the server's library is told why nothing is copied |
| TC-PROJECT-2152 | manual | PR-PROJECT-2.15 | Somebody whose handheld leaves the Wi-Fi in the middle of a copy sees it on the PC within seconds |
| TC-PROJECT-2166 | manual | PR-PROJECT-2.12, PR-PROJECT-2.26 | After a copy and after a way with a handheld "Done" leads back to the start page, and the window stays open |

**TC-PROJECT-019.** Before it copies, the helper says how many games it will copy, and passes over those the server has.

**Precondition.** PixelRelay Helper is on the PC that holds the server's games. A folder has twenty games, eight of which the server has already.

**Steps.**

1. Open the helper, choose "Transfer games", "Add to server" and the folder.
2. Read the bar, the consoles and what is behind "Show".
3. Press "Back" and look at the server's folder.

**Expected result.** The helper says "12 games", by console, and "8 already on server". The eight are not among the files that are not included. "Back" leads to the choice of the source. Nothing was copied.

**TC-PROJECT-020.** Over Wi-Fi the helper copies what was chosen for the handheld that was picked, with no folder to choose.

**Precondition.** A handheld with PixelRelay that lacks games of three consoles the server has, and that has two games the server lacks. PixelRelay Helper is on the server's PC, with no cable connected. Every file is recorded by checksum.

**Steps.**

1. Open the helper, choose "Transfer games", "Sync with handheld" and "Wi-Fi". Read the page, then open "Use helper" on the handheld.
2. Select the handheld. With the three rows on the page leave "Use helper" on the handheld, read the page, and do what it says.
3. Press "Download", tick one console and press "Download". Then press "Upload".
4. Connect the helper to a server on another device, and choose "Sync with handheld" again.

**Expected result.** The search runs from the choice of "Wi-Fi" on, with nothing more to press, and ends when the row of the handheld comes. Nothing goes on until it is selected. No folder is asked for. With the handheld gone the page says so and where to press on it, and its buttons are dim; with "Use helper" open again they are lit, and nothing was copied meanwhile. Only the games of the ticked console are on the handheld, in the folders it has for them, and its two games are on the server. No other file was touched. With a server on another device the card "Wi-Fi" is paler, says "Not with this server", and cannot be pressed.

**TC-PROJECT-021.** Games in folders on the PC need no handheld, and the player's own files stay where they are.

**Precondition.** A Windows PC with the server's games and PixelRelay Helper. No handheld is near. Two folders of unsorted games, some with misleading names, one game of several discs with its list, and one damaged file. Every file is recorded by checksum.

**Steps.**

1. Open the helper, choose "Transfer games", "Add to server" and the first folder. Press "Add folder" and choose the second.
2. Press "Show" at the folders, give a console to the one that is asked about, and press "Back".
3. Press "Copy" and wait until it is done.
4. Compare the two folders and the server's folder with the record.

**Expected result.** Each game is in its console's folder on the server, the discs with their list. The damaged file is behind "Show" with its reason and was not copied. Both folders of the player are unchanged, and no file that was on the server changed.

**TC-PROJECT-1300.** Nothing is copied before the button for it is pressed, and nothing begins by itself.

**Precondition.** A handheld has "Use helper" open, and another is connected by cable. PixelRelay Helper is on the server's PC. A folder on the PC has games the server lacks.

**Steps.**

1. Open the helper and wait two minutes without pressing anything.
2. Then choose "Transfer games", "Add to server" and the folder. Wait two minutes and look at the server's folder.
3. Press "Copy".

**Expected result.** The window stays on the start page although two handhelds are there. What was found stands there by console, with one count, and nothing was copied before the press. After it only those games were copied, and neither handheld was touched.

**TC-PROJECT-1301.** Games land in the right folder in both layouts, nothing there is replaced, and their saves start to sync.

**Precondition.** Two libraries, one laid out as `roms/<console>` and one as `<console>/roms`. One game to be moved has a file of the same name but another size in the library. In one library the folder of a console has another of its names, such as "megadrive", and neither has a folder for Neo Geo Pocket, of which there is a game to be moved. Every file is recorded by checksum.

**Steps.**

1. Run the helper once with each library.
2. Compare both libraries and the handheld with the record.
3. Play a moved game, save, and leave the emulator.

**Expected result.** Each game is in its console's folder of that layout. The folder with the other name was used, and there is no second one for that console. The new folder has RomM's name, "neo-geo-pocket". No file that was there changed, on either side. At the end the helper says "Next: Set up game library in the PixelRelay app", and asks for nothing in RomM. With that page open on the handheld the server lists the new games, and the save is on the server.

**TC-PROJECT-1302.** The helper says where there is not enough storage.

**Precondition.** The drive with the server's games has less room than the games on the PC need. A handheld on the cable has less room than one of the server's consoles needs.

**Steps.**

1. Open the helper, choose "Transfer games", "Add to server" and the folder. Read the bar, "Copy" and "Move".
2. Then choose "Transfer games" and "Sync with handheld", select the handheld, press "Download", tick the console that does not fit, and read the bar.
3. Take its tick off and tick a smaller one.

**Expected result.** On the way to the server the server's part of the bar keeps its name and says how little is free under it, as in "Only 3.0 GB free", the count has the number of games and their size, and "Copy" is dim. "Move" is lit only where the games are on the server's own drive. On the way to the handheld it is the handheld's part that says so, until the tick is off. On the page with the three rows nothing was picked yet: the bar has the free room alone, and the row "Missing on server" says "Not enough storage" when its games do not fit. Nothing was copied.

**TC-PROJECT-2002.** A handheld without PixelRelay gives and gets games by cable, by the consoles the player ticks.

**Precondition.** A handheld without PixelRelay, with a folder "GBA" in its games folder and two games the server lacks. The server has games of three consoles that the handheld lacks. Game Boy Advance and Neo Geo Pocket are among them, and the handheld has no folder for Neo Geo Pocket. Developer options are off. No handheld is connected. Every file is recorded by checksum.

**Steps.**

1. Open the helper, choose "Transfer games", "Sync with handheld" and "USB cable", and read the page.
2. Connect the handheld by cable with its USB set to charging only, and wait. Then choose "File transfer" on it.
3. Select it and the games folder that was found, read the page, and press "Upload".
4. Press "Download", tick Game Boy Advance and Neo Geo Pocket and read the count. Look at the handheld's games folder, and press "Download".
5. Compare the handheld and the server with the record.

**Expected result.** With none connected, and with the USB set to charging only, the page says what to do on the handheld, and no ring turns. With "File transfer" chosen its row comes by itself, and nothing goes on until it is selected. The two games stand under "Missing on server" before anything is copied, and reach the server, each in its console's folder. For the way back no console is ticked at first and "Download" is dim; the count and the size are those of the two ticked consoles. Only their games are on the handheld, those of the Game Boy Advance in the folder "GBA", with no second folder made, and those of the Neo Geo Pocket in a new folder "ngp", which was not there before. The third console got no folder. Every copy is equal by checksum, and nothing that was there changed.

**TC-PROJECT-2003.** A run that was stopped leaves whole games only, and the next one copies the rest.

**Precondition.** PixelRelay Helper is copying games from a folder on the PC. A second run copies to a handheld by cable.

**Steps.**

1. Press "Stop" when about half was copied. Read the window and look at the server's folder.
2. Press "Copy" again and wait until it is done.
3. In the run to the handheld, pull the cable out in the middle of a game. Read the window and look at the handheld's folder. Connect it again and press "Download".

**Expected result.** Disko stops where the games are, the count says "Stopped" with how many were copied, and only consoles with a copied game have their color. No file that was cut short stands under a game's name, on the PC or on the handheld. With the cable out the window says "Not connected" under the handheld's name, with the count, and "Download" is dim until it is connected again. The next run copies what is left, and no game is there twice.

**TC-PROJECT-2004.** The helper is used with the keyboard alone, and with the mouse alone.

**Precondition.** PixelRelay Helper is on the server's PC. A folder on the PC has games of several consoles and a file to check. A controller is connected to the PC.

**Steps.**

1. Open the helper and look at the page. Press buttons on the controller.
2. With Tab, Shift+Tab, Space, Enter and Esc alone, choose "Transfer games", "Add to server" and the folder, open "Show", give a folder its console, go back, press "Move" and then Enter, go back and copy the games. Press Esc while they are copied.
3. Do the same with the mouse alone. Click beside a tick box, on its console.

**Expected result.** Nothing is marked when a page opens, and the controller does nothing. With the keyboard every step can be done; a thin frame shows where it is from the first press of Tab and goes with the next click. Enter presses the main button and never "Move", Esc goes back, and does nothing while games are copied. With the mouse each thing gets lighter under the pointer, and a click anywhere on it counts.

**TC-PROJECT-2005.** The player ticks which consoles go to a handheld.

**Precondition.** A handheld is connected by cable, with "File transfer" chosen, and has three of the server's Game Boy Advance games. The server has games of several consoles, and those of one are more than the handheld has room for.

**Steps.**

1. Open the helper, choose "Transfer games", "Sync with handheld" and "USB cable", select the handheld and its games folder, and press "Download".
2. Read the consoles, the count and "Download".
3. Tick Game Boy Advance and read the count. Tick a second console, then take its tick off again.
4. Tick the console that does not fit, read the bar, and take its tick off.
5. Press "Download".

**Expected result.** No console is ticked at first, and "Download" is dim. The count and the size follow each tick at once and are those of the ticked consoles. With the console that does not fit the handheld's part of the bar says how little is free under its name, and "Download" is dim until the tick is off. Only the games of the Game Boy Advance are copied; the three that were there are passed over and unchanged.

**TC-PROJECT-2008.** With several handhelds the player picks one, and only that one is touched.

**Precondition.** Two handhelds with files that are recorded by checksum. One is connected by cable, with "File transfer" chosen, and the other has "Use helper" open over Wi-Fi.

**Steps.**

1. Open the helper, choose "Transfer games", "Sync with handheld" and "Wi-Fi", and read the page. Go "Back", choose "USB cable" and read that one.
2. Select the one on the cable and its games folder, and press "Upload".
3. Press "Download", tick a console and copy its games.
4. Compare both handhelds with the record.

**Expected result.** Each handheld has a row with its own name, on the page of its way and not on the other. Nothing is picked beforehand. The bar has the name of the one that was selected. Its games went where they should, and nothing on the other was read into the count or changed.

**TC-PROJECT-2009.** The bar shows the server the games go to, wherever it is, and a folder that cannot be used is said.

**Precondition.** A PC with a server, and a second PC on which the helper finds no server. A folder with games and a USB drive with games.

**Steps.**

1. On the first PC choose "Transfer games", "Add to server" and read the bar.
2. On the second PC choose "Transfer games". Choose "Connect server" and connect the first PC's server by its address and its shared folder. Read the bar again.
3. Go "Back", press "This PC" and choose the server's own folder.
4. Go "Back", press "USB drive", choose a folder on it, and pull the drive out while it is looked through.

**Expected result.** On the first PC the bar shows the server and its folder, and the games go there. On the second "Server required" comes first, and afterward the bar has the first PC's name. For each folder that cannot be used one line says why, and nothing is copied. The shared folder is taken like any other.

**TC-PROJECT-2010.** Each of its tasks can be used without the others, and nothing is remembered but the server.

**Precondition.** A folder with games on the PC, a handheld connected by cable, and a server that was not set up with the helper. The files in the helper's own folder and in the Windows user's application folders are listed.

**Steps.**

1. Open the helper, choose "Connect server", connect the server, and copy the folder with "Add to server".
2. With "Sync with handheld" upload the handheld's games, then download a console.
3. Press "Done", close the window, compare the list, and open the helper again. Choose "Transfer games".

**Expected result.** Each way brings the games to where they were to go, without a server being set up. After "Done" the start page is there, and the program ends when its window is closed. It has kept the address and the folder of the server and nothing else, and no sign-in. Opened again it has the start page, and "Not selected" stands where the source was.

**TC-PROJECT-2011.** After games were copied to the server the app asks it to look, and their saves start to sync.

**Precondition.** A handheld with PixelRelay and a game that is missing on the server, with a save of it on the handheld. RomM's own scheduled scan is off.

**Steps.**

1. Press "Use helper" on the handheld. In the helper upload the game. Do not press Scan in RomM.
2. Leave the page open and look at RomM until the game is there, up to three minutes.
3. Open the game's page in PixelRelay. Play the game, save, and leave the emulator.

**Expected result.** RomM shows the game without a scan by hand. The game is no longer under "Missing on server", and its save is on the server and says "Synced".

**TC-PROJECT-2012.** A game that cannot be copied does not end the run, and its reason is said.

**Precondition.** A folder on the PC with twelve games of two consoles. One of the first is held open by another program so that it cannot be read.

**Steps.**

1. Open the helper, choose "Transfer games", "Add to server" and the folder, and press "Copy" while that program still holds the file.
2. Read the window when it is done, and press "Show".
3. Close the other program. Press "Back" and "Add more", and copy the folder again.

**Expected result.** The run goes on to its end. The count says "11 of 12 copied", the console says how many of its games were, and "Show" has the game with "Read error". "Done" is the main button, and nothing is said of a scan. No file of it is on the server under its name. The second run copies that one game.

**TC-PROJECT-2013.** While it looks the helper says so, and when nothing is left to copy it says that too.

**Precondition.** A folder on the PC with more than a thousand files, whose games are all on the server, and one file that cannot be placed.

**Steps.**

1. Open the helper, choose "Transfer games", "Add to server" and the folder, and read the window while it looks.
2. Read it when it is done, and press "Show".

**Expected result.** The count says "Searching" with a number that grows. Then it says "Comparing", and a ring turns in the workspace with a number of files under it that grows. Then it says "0 games", one line says how many are on the server already, and "Copy" and "Move" are dim. "Show" has the one file, and none of the games.

**TC-PROJECT-2017.** The pages of Transfer games stay as they are, whatever comes and goes.

**Precondition.** PixelRelay Helper is on the server's PC. Two handhelds are at hand, one with PixelRelay.

**Steps.**

1. Open the helper, choose "Transfer games", "Add to server", and leave the page with the three cards open. Do step 2, and then once more on the page "USB drive".
2. Connect a USB drive and one handheld by cable, open "Use helper" on the other, and take all three away again.
3. Then choose "Transfer games" and "Sync with handheld", and do the same on the page with the two cards, under "USB cable" and under "Wi-Fi".

**Expected result.** No page opens, closes or changes by itself, and nothing is selected. Only the lists of drives and handhelds and the numbers on the cards "USB drive" and "USB cable" follow what is there.

**TC-PROJECT-2018.** No sentence in the helper can become untrue when Docker, RomM or Windows change.

**Precondition.** PixelRelay Helper, with the guide's pages of it at hand.

**Steps.**

1. Read every page of the three tasks, with "Details" and the pages for a problem.
2. Compare each number with the PC: the free room, the address, the counts and the sizes of games.

**Expected result.** Every number was measured. No page names the size of a download, how long something takes, or what something costs.

**TC-PROJECT-2026.** A move loses no game, also when it is broken off, and leaves saves and other files.

**Precondition.** A made-up folder of games with saves and a text file beside them, one game of two discs, and one the server has already. The folder and the server's library are on drives of this PC. Every file is recorded by checksum.

**Steps.**

1. Open the helper, choose "Transfer games", "Add to server" and the folder. Press "Move", then Enter, then "Cancel".
2. Press "Move" twice, and "Stop" in the middle. Once more, and end the program in the middle. Compare with the record each time.
3. Let the move run to its end, and compare.
4. Choose a folder in the network, and one in OneDrive.

**Expected result.** It says beforehand that the games are deleted and that saves and other files remain. Enter and "Cancel" move nothing. After each break every game is whole in at least one of the two places. In the end the moved games are on the server alone, equal by checksum. The saves, the text file and the game the server had already lie where they were. For the last two folders only "Copy" is there.

**TC-PROJECT-2027.** What is missing where adds up on both sides.

**Precondition.** A made-up library on a handheld and one on the server: games on both, one of them under another name, a disc of two files, a folder that asks for its console. A handheld on the cable.

**Steps.**

1. Open the helper, choose "Transfer games" and "Sync with handheld", select the handheld and its games folder, and read the three rows and what is not included.
2. Press "Upload", read the rows, then download everything, and read them again.

**Expected result.** "On both" and what the other side lacks add up to the games each side has. The disc counts once, and the game of another name is on both. After each way the numbers follow what was done, and what cannot go is still named with its reason.

**TC-PROJECT-2028.** Somebody new connects a handheld, by each way, with nobody to ask.

**Priority.** A. **Minutes.** 5.

**Precondition.** Somebody presses "Sync with handheld" for the first time, and nothing is connected. The person has never seen the helper. PixelRelay Helper is on the server's PC. Two handhelds lie there, both locked, one of them with PixelRelay. Their USB is set to charging only. A cable lies beside each.

**Steps.**

1. Open the helper, choose "Transfer games" and "Sync with handheld". Say what is to be done now.
2. Choose "USB cable", and do what the page says until the first handheld can be selected. Connect the second one as well, and wait one minute.
3. Go "Back", choose "Wi-Fi", and do what the page says until the handheld can be selected.
4. Select it.

**Expected result.** Does it work: both handhelds get a row by themselves by cable, and the one with PixelRelay over Wi-Fi. Nothing turns or says "Searching" on the page of the cable, and on that of Wi-Fi only until the handheld is there. Each page is about one way alone, and nothing is selected before the person does it. Would a player complain: no. At every page the person says at once what comes next and on which of the two devices, waits for nothing that does not come, and asks nobody.

**TC-PROJECT-2029.** Games in a folder, on a NAS and on a USB drive are each found by the card for them.

**Priority.** B. **Minutes.** 4.

**Precondition.** Somebody has games in a folder on the PC, in a shared folder of the network and on a USB drive, and wants them on the server. The person has never seen this page. The USB drive is not plugged in. A handheld is connected by cable.

**Steps.**

1. Open the helper, choose "Transfer games" and "Add to server". Say what each card is for and what it wants.
2. Press "This PC", close Windows' window with nothing chosen, press it again and choose the folder. Go "Back".
3. Press "NAS or network", choose the shared folder, and go "Back".
4. Press "USB drive", do what the page says, and choose the folder on the drive. Go "Back" until the three cards are there, and read them.

**Expected result.** Does it work: "This PC" and "NAS or network" open Windows' own window at once, the second at the network, and a closed window changes nothing. The drive gets its row by itself, with its name and "Browse", and afterward its card says "1 connected". The games of each source are counted. The handheld is on none of these pages, and nothing was copied. Would a player complain: no. The person takes the right card each time, and knows what to do on it without asking.

**TC-PROJECT-2030.** Over Wi-Fi a game that was not copied is named with its reason.

**Priority.** A. **Minutes.** 4.

**Precondition.** A handheld with PixelRelay and three games the server lacks. The server has another file with the name of one of them, in the same console's folder.

**Steps.**

1. Choose "Transfer games", "Sync with handheld" and "Wi-Fi", select the handheld, and press "Upload".
2. Read the page when it is over, and press "Show".
3. Go "Back", leave "Use helper" on the handheld and open it again, and read the foot of the helper's page.
4. Take the other file away from the server, and press "Upload" again.

**Expected result.** Does it work: the bar says "2 of 3 copied", never "Stopped", and the foot "1 file not included". "Show" has the game with "Name used by another game", also after the handheld called again. The other file on the server is as it was. After the second upload the game is there, and nothing is said of it any more. Would a player complain: no. The person knows which game is missing and why, without trying again for nothing.

**TC-PROJECT-2031.** Over Wi-Fi the games that need a cable are counted as missing, once.

**Priority.** A. **Minutes.** 4.

**Precondition.** A handheld with PixelRelay. The server lacks two of its games of one file and three of several files, as a disc with its tracks.

**Steps.**

1. Choose "Transfer games", "Sync with handheld" and "Wi-Fi", select the handheld, and read the row "Missing on server" and the foot. Press "Show".
2. Go "Back" and press "Upload". Read the row again.
3. Connect the handheld by cable, choose "USB cable", and press "Upload".

**Expected result.** Does it work: the row says two games with their size and "3 more: Use cable", and the foot "Several files" with no number. "Show" has the three by name. After the upload the row says "3 games · Use cable", with no green tick and no "Upload". By cable the three go as well, and the row has its tick. Would a player complain: no. The person never believes that every game is on the server while three are missing, and knows what to do for them.

**TC-PROJECT-2151.** Somebody who picks the folder above the server's library is told why nothing is copied.

**Priority.** C. **Minutes.** 2.

**Precondition.** The server runs on this PC, with games in its library and no other games in the folder above it.

**Steps.**

1. Choose "Transfer games", "Add to server", "This PC" and the folder the server is in.
2. Read the line on the page.

**Expected result.** Does it work: the page says "Folder is the server's games folder", and nothing is copied. Would a player complain: no. It is clear that these games are on the server already.

**TC-PROJECT-2152.** Somebody whose handheld leaves the Wi-Fi in the middle of a copy sees it on the PC within seconds.

**Priority.** B. **Minutes.** 5.

**Precondition.** Several games go from a handheld to the server over Wi-Fi, one of them large.

**Steps.**

1. Switch the handheld's Wi-Fi off in the middle of the large game, and look at the PC for up to 15 seconds.
2. Switch it on again, open "Use helper" and press "Upload" once more.
3. Compare the games on the server with those on the handheld by checksum.

**Expected result.** Does it work: the PC says "Stopped" with how many games were uploaded, and "Not connected" under the handheld, within 15 seconds. The second run brings what was left, and every game is the same on both sides. Would a player complain: no. Nobody waits before a count that stands still.

**TC-PROJECT-2166.** After a copy and after a way with a handheld "Done" leads back to the start page, and the window stays open.

**Priority.** A. **Minutes.** 5.

**Precondition.** A server on this PC, a folder with a few games the server lacks, and a handheld on the cable with a few games the server lacks. Somebody wants all of them on the server.

**Steps.**

1. Choose "Transfer games", "Add to server", "This PC" and the folder, and press "Copy". Read the page when it is done.
2. Press "Done" and read the start page.
3. Choose "Transfer games", "Sync with handheld" and "USB cable", select the handheld and its folder, and press "Upload". Read the page when it is done.
4. Press "Done".

**Expected result.** Does it work: after the copy the count says how many were copied, and the foot has "Add more" and "Done", the main button. After the upload the three rows are back with their new numbers, with "Back" and "Done". "Done" leads to the start page both times, the window stays open, and "Transfer games" has no tick. Would a player complain: no. The person sees that each way is over, and is back where the next one begins.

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
| TC-PROJECT-023 | server | PR-PROJECT-3 | pairing, a game, its saves and its save states work with a real server |

#### TS-PROJECT-3.2 By hand

**Objective.** Prove by hand, on a handheld, that: The README and the app promise only what was seen to work, by emulator and kind of game file.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-025 | manual | PR-PROJECT-3.1 | The README and the app promise only what was seen to work, by emulator and kind of game file |
| TC-PROJECT-026 | manual | PR-PROJECT-3.2 | A new version of RomM is tried with PixelRelay Helper before users meet it |
| TC-PROJECT-029 | person | PR-PROJECT-3.4 | the three gates passed in their order on the build that is released: the automated tests, the look at every page and every move between pages on a handheld, the final test |

**TC-PROJECT-025.** The README and the app promise only what was seen to work, by emulator and kind of game file.

**Precondition.** The release build is on two handhelds. The README is open. The results of the device checks for this build are at hand.

**Steps.**

1. List every emulator and kind of game file the README names as working.
2. For each pair of emulator and kind of game file, find the passed device check for this build.
3. For one pair taken at random, save on one handheld and open the save on the other.

**Expected result.** Every emulator and kind of game file promised in the README has a passed check on this build. The pair tried by hand syncs both ways.

**TC-PROJECT-026.** A new version of RomM is tried with PixelRelay Helper before users meet it.

**Precondition.** A new version of RomM is out. A Windows PC with no server, and a handheld with the current release of PixelRelay newly installed.

**Steps.**

1. Set up the server on the PC with "Set up server" of PixelRelay Helper, so that it installs the new version of RomM.
2. Connect the handheld in setup's Server step with the code.
3. Move one game with Set up game library.
4. Play, save and leave; check the save and a save state on the server.
5. Change the save on a second device and check that it arrives.

**Expected result.** With the new version of RomM the helper installs the server, the code is approved, the game moves, and saves and save states go both ways. Any failure is recorded before the version is named as supported.

### PR-PROJECT-4 The app keeps itself up to date

#### TS-PROJECT-4.1 By hand

**Objective.** Prove by hand, on a handheld, that: The app finds a newer version of itself, says so, and installs it when the user presses Update.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-2000 | manual | PR-PROJECT-4 | A newer version is offered, installed with Update, and everything the app kept is there afterward |
| TC-PROJECT-2001 | manual | PR-PROJECT-4.7 | An update that is refused, canceled or broken off changes nothing, and the app says the one reason |

**TC-PROJECT-2000.** A newer version is offered, installed with Update, and everything the app kept is there afterward.

**Precondition.** The version before the newest one is installed, set up and synced. Nothing needs the player.

**Steps.**

1. Open the app and read the card on Home. Go to another page and come back.
2. Open Settings, More, About.
3. Press Update, and answer what Android asks.
4. Wait until the app is back, without opening it. Then open it.
5. Save in a game and leave the emulator.

**Expected result.** Home says "Update ready" with the version and the size, once. About names the version and has Update. No notification and no word of Disko's speaks of it. Android asks only in its own window. The app is back by itself in the new version, connected, with its folders, Unlock and history, and the save is synced.

**TC-PROJECT-2001.** An update that is refused, canceled or broken off changes nothing, and the app says the one reason.

**Precondition.** The version before the newest one is installed.

**Steps.**

1. Press Update and then Cancel.
2. Press Update again, and say no in Android's window.
3. Press Update again and switch Wi-Fi off while it downloads.
4. Switch Wi-Fi on and press Retry.

**Expected result.** After Cancel and after the no, the app is as before and still offers the version. With Wi-Fi off the card says "Not updated" and "Download failed", with Retry. Retry installs the version.

#### TS-PROJECT-4.2 Automated tests

**Objective.** Prove by automated tests that: The app finds a newer version of itself, says so, and installs it when the user presses Update.

**Precondition.** The project builds on the PC. No handheld is needed.

**Steps.**

1. Run `bash android/qa/check.sh`.
2. Read the line of PR-PROJECT-4 in the report it prints.

**Expected result.** Every test case of this suite passes. The name of a test case states what it proves.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-PROJECT-1305 | app | PR-PROJECT-4.1 | a version is newer by its numbers, and one still being tried, without a checksum or from elsewhere is not offered |
| TC-PROJECT-1306 | app | PR-PROJECT-4.1 | the page is asked once a day and as About is opened, never while an emulator is open, and says nothing of the device |
| TC-PROJECT-1307 | app | PR-PROJECT-4.3 | nothing is fetched before Update is pressed, what is fetched is handed over whole once no save is on its way, and Cancel throws it away |
| TC-PROJECT-1308 | app | PR-PROJECT-4.4 | a file that is not what the page names, not this app, not newer or signed by another is deleted, never installed, and not tried again |
| TC-PROJECT-1309 | app | PR-PROJECT-4.7 | an update that failed says its one reason and is tried again, and a no to Android's question leaves it as before |
| TC-PROJECT-1310 | app | PR-PROJECT-4.2 | the card of an update comes after every other, that of one that failed after a failed download, and each has its one button |
| TC-PROJECT-1311 | app | PR-PROJECT-4.2 | a newer version is offered on Home once a day after everything that needs the player, goes when the player goes on, and About offers it too |
| TC-PROJECT-1312 | app | PR-PROJECT-4.6 | the file is handed over only when no emulator is open and no save moves, however long that takes, and when the emulator is closed it goes on by itself |
| TC-PROJECT-1313 | app | PR-PROJECT-4.5 | when Android's question is left open the version is offered as before once the app is looked at again, and a late answer does no harm |
| TC-PROJECT-2150 | app | PR-PROJECT-4 | a newer version of the app is asked for somewhere else only by a debug build, and only on this handheld itself |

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
| TC-UX-ALL-01 | manual | UX-ALL-01 to UX-ALL-02, UX-ALL-68, UX-ALL-03 to UX-ALL-04, UX-ALL-78, UX-ALL-55 to UX-ALL-56, UX-ALL-70, UX-ALL-57, UX-ALL-05 | The frame |
| TC-UX-ALL-02 | manual | UX-ALL-06 to UX-ALL-11 | Scrolling |
| TC-UX-ALL-03 | manual | UX-ALL-12, UX-ALL-63, UX-ALL-69, UX-ALL-13 to UX-ALL-16, UX-ALL-79, UX-ALL-17 to UX-ALL-25 | The highlight and the controller |
| TC-UX-ALL-04 | manual | UX-ALL-64 to UX-ALL-65, UX-ALL-59 to UX-ALL-61, UX-ALL-26 to UX-ALL-29, UX-ALL-66 to UX-ALL-67 | Movement |
| TC-UX-ALL-05 | manual | UX-ALL-30 to UX-ALL-31, UX-ALL-72 to UX-ALL-77, UX-ALL-62, UX-ALL-32, UX-ALL-71, UX-ALL-33, UX-ALL-52 | States and marks |
| TC-UX-ALL-06 | manual | UX-ALL-34 to UX-ALL-37, UX-ALL-80 to UX-ALL-82 | The bottom card |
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
| TC-UX-HOME-01 | manual | UX-HOME-01 to UX-HOME-07 | What is on it |
| TC-UX-HOME-02 | manual | UX-HOME-08 to UX-HOME-11 | Carousel view |
| TC-UX-HOME-03 | manual | UX-HOME-12 to UX-HOME-13 | Scrolling |
| TC-UX-HOME-04 | manual | UX-HOME-14 to UX-HOME-17 | What a press does |
| TC-UX-HOME-05 | manual | UX-HOME-18, UX-HOME-52, UX-HOME-19 to UX-HOME-23, UX-HOME-51, UX-HOME-24, UX-HOME-56, UX-HOME-60, UX-HOME-25, UX-HOME-53 to UX-HOME-55, UX-HOME-26 | The bottom card on Home |
| TC-UX-HOME-06 | manual | UX-HOME-27 to UX-HOME-30 | What is not on Home |
| TC-UX-HOME-07 | manual | UX-HOME-57, UX-HOME-31 to UX-HOME-33, UX-HOME-58, UX-HOME-61 to UX-HOME-62, UX-HOME-59, UX-HOME-34 | Empty and first moments |
| TC-UX-HOME-08 | manual | UX-HOME-35 to UX-HOME-40 | Search |
| TC-UX-HOME-09 | manual | UX-HOME-41 to UX-HOME-42, UX-HOME-63 | An emulator whose sync is switched off |
| TC-UX-HOME-10 | manual | UX-HOME-43 to UX-HOME-47, UX-HOME-50, UX-HOME-48 to UX-HOME-49 | An emulator that is not installed |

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
| TC-UX-EMU-02 | manual | UX-EMU-09 to UX-EMU-11, UX-EMU-96, UX-EMU-103, UX-EMU-12 to UX-EMU-13 | Grid view |
| TC-UX-EMU-03 | manual | UX-EMU-14 to UX-EMU-16, UX-EMU-90, UX-EMU-94 to UX-EMU-95, UX-EMU-97 to UX-EMU-98, UX-EMU-91 to UX-EMU-92, UX-EMU-17 | List view |
| TC-UX-EMU-04 | manual | UX-EMU-18 to UX-EMU-21, UX-EMU-25 to UX-EMU-28 | The On server tab |
| TC-UX-EMU-05 | manual | UX-EMU-29 to UX-EMU-31 | Scrolling |
| TC-UX-EMU-06 | manual | UX-EMU-32 to UX-EMU-45, UX-EMU-47 to UX-EMU-48 | What a press does |
| TC-UX-EMU-07 | manual | UX-EMU-49 to UX-EMU-56, UX-EMU-80 to UX-EMU-82 | The bottom card on this page |
| TC-UX-EMU-08 | manual | UX-EMU-57 to UX-EMU-59, UX-EMU-102, UX-EMU-60 to UX-EMU-62, UX-EMU-99 to UX-EMU-101, UX-EMU-63 to UX-EMU-65, UX-EMU-83, UX-EMU-86 to UX-EMU-88, UX-EMU-84 to UX-EMU-85, UX-EMU-89 | States and marks |
| TC-UX-EMU-09 | manual | UX-EMU-66 to UX-EMU-69 | Warnings |
| TC-UX-EMU-10 | manual | UX-EMU-70 to UX-EMU-74 | What is not on this page |
| TC-UX-EMU-11 | manual | UX-EMU-75 to UX-EMU-79, UX-EMU-93 | Empty and first moments |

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
| TC-UX-GAME-01 | manual | UX-GAME-01 to UX-GAME-05, UX-GAME-61 to UX-GAME-63, UX-GAME-06 to UX-GAME-14 | What is on it |
| TC-UX-GAME-02 | manual | UX-GAME-15 to UX-GAME-16 | Scrolling |
| TC-UX-GAME-03 | manual | UX-GAME-17 to UX-GAME-27 | What a press does |
| TC-UX-GAME-04 | manual | UX-GAME-28 to UX-GAME-40 | The bottom card on this page |
| TC-UX-GAME-05 | manual | UX-GAME-41 to UX-GAME-44, UX-GAME-66 to UX-GAME-67, UX-GAME-65, UX-GAME-56 to UX-GAME-57 | States and marks |
| TC-UX-GAME-06 | manual | UX-GAME-45 to UX-GAME-47, UX-GAME-58 to UX-GAME-59 | Warnings |
| TC-UX-GAME-07 | manual | UX-GAME-48 to UX-GAME-52 | What is not on this page |
| TC-UX-GAME-08 | manual | UX-GAME-53, UX-GAME-64, UX-GAME-60, UX-GAME-55 | Empty and first moments |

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
| TC-UX-ESET-10 | manual | UX-ESET-57, UX-ESET-52 to UX-ESET-55 | Empty and first moments |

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
| TC-UX-BROW-02 | manual | UX-BROW-07 to UX-BROW-12, UX-BROW-60, UX-BROW-55 | The places to start from |
| TC-UX-BROW-03 | manual | UX-BROW-13 to UX-BROW-19, UX-BROW-56 to UX-BROW-58 | Inside a folder |
| TC-UX-BROW-04 | manual | UX-BROW-20 to UX-BROW-21 | Scrolling |
| TC-UX-BROW-05 | manual | UX-BROW-22 to UX-BROW-30, UX-BROW-53 to UX-BROW-54, UX-BROW-61 to UX-BROW-62, UX-BROW-31 | What a press does |
| TC-UX-BROW-06 | manual | UX-BROW-32, UX-BROW-59, UX-BROW-33 to UX-BROW-38 | The bottom card on this page |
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
| TC-UX-ACT-02 | manual | UX-ACT-11 to UX-ACT-19, UX-ACT-49 to UX-ACT-50, UX-ACT-20 to UX-ACT-21 | The kinds of row and their words |
| TC-UX-ACT-03 | manual | UX-ACT-22 to UX-ACT-25, UX-ACT-45 to UX-ACT-46 | Filter and its three choices |
| TC-UX-ACT-04 | manual | UX-ACT-26 to UX-ACT-28 | Scrolling |
| TC-UX-ACT-05 | manual | UX-ACT-29 to UX-ACT-31, UX-ACT-51 to UX-ACT-52, UX-ACT-32 to UX-ACT-33, UX-ACT-53, UX-ACT-47 to UX-ACT-48, UX-ACT-34 to UX-ACT-35 | What a press does |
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
| TC-UX-SET-01 | manual | UX-SET-01 to UX-SET-03, UX-SET-84, UX-SET-04 to UX-SET-06 | What is on it |
| TC-UX-SET-02 | manual | UX-SET-07 to UX-SET-10 | Inside a part |
| TC-UX-SET-03 | manual | UX-SET-11 to UX-SET-12, UX-SET-56, UX-SET-13 to UX-SET-17 | Emulators |
| TC-UX-SET-04 | manual | UX-SET-77 to UX-SET-83 | Disko |
| TC-UX-SET-05 | manual | UX-SET-18 to UX-SET-21 | Server |
| TC-UX-SET-06 | manual | UX-SET-22 to UX-SET-23, UX-SET-74, UX-SET-94, UX-SET-57 to UX-SET-58, UX-SET-76, UX-SET-55 | Games |
| TC-UX-SET-07 | manual | UX-SET-24 to UX-SET-25 | Appearance |
| TC-UX-SET-08 | manual | UX-SET-26 to UX-SET-29 | Permissions |
| TC-UX-SET-09 | manual | UX-SET-86 to UX-SET-89, UX-SET-59, UX-SET-90 to UX-SET-91 | Help |
| TC-UX-SET-10 | manual | UX-SET-30 to UX-SET-34, UX-SET-85, UX-SET-60 to UX-SET-61 | More |
| TC-UX-SET-11 | manual | UX-SET-64 to UX-SET-72 | Developer tools, in a development build |
| TC-UX-SET-12 | manual | UX-SET-35 to UX-SET-41, UX-SET-62 | Warnings |
| TC-UX-SET-13 | manual | UX-SET-42 | Scrolling |
| TC-UX-SET-14 | manual | UX-SET-43 to UX-SET-50 | What a press does |
| TC-UX-SET-15 | manual | UX-SET-51 to UX-SET-52 | What needs the player |
| TC-UX-SET-16 | manual | UX-SET-53, UX-SET-92 to UX-SET-93, UX-SET-63, UX-SET-54 | Empty and first moments |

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
| TC-UX-DGAME-01 | manual | UX-DGAME-01, UX-DGAME-51, UX-DGAME-57, UX-DGAME-02 to UX-DGAME-03 | Where he is |
| TC-UX-DGAME-02 | manual | UX-DGAME-04 to UX-DGAME-05 | The bubble |
| TC-UX-DGAME-03 | manual | UX-DGAME-06 to UX-DGAME-11, UX-DGAME-44 to UX-DGAME-45 | The status form |
| TC-UX-DGAME-04 | manual | UX-DGAME-47 | The status form, not synced |
| TC-UX-DGAME-05 | manual | UX-DGAME-12 to UX-DGAME-22 | The action form |
| TC-UX-DGAME-06 | manual | UX-DGAME-48 to UX-DGAME-50 | A game that is missing on the server |
| TC-UX-DGAME-07 | manual | UX-DGAME-58 to UX-DGAME-59 | A game that is not supported |
| TC-UX-DGAME-08 | manual | UX-DGAME-52, UX-DGAME-62, UX-DGAME-53 to UX-DGAME-55 | A game he cannot place |
| TC-UX-DGAME-09 | manual | UX-DGAME-23 to UX-DGAME-25 | The Sync button |
| TC-UX-DGAME-10 | manual | UX-DGAME-26 to UX-DGAME-28, UX-DGAME-56, UX-DGAME-29 to UX-DGAME-33 | When a thing appears and when it goes |
| TC-UX-DGAME-11 | manual | UX-DGAME-34 to UX-DGAME-38 | What a press does |
| TC-UX-DGAME-12 | manual | UX-DGAME-39 to UX-DGAME-41 | What is not there |
| TC-UX-DGAME-13 | manual | UX-DGAME-60 to UX-DGAME-61, UX-DGAME-42 to UX-DGAME-43, UX-DGAME-46 | Empty and first moments |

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
| TC-UX-DEMU-01 | manual | UX-DEMU-01 to UX-DEMU-02, UX-DEMU-69, UX-DEMU-03 to UX-DEMU-06, UX-DEMU-70, UX-DEMU-07 to UX-DEMU-09, UX-DEMU-76 | His looks at rest |
| TC-UX-DEMU-02 | manual | UX-DEMU-10 to UX-DEMU-11, UX-DEMU-74 to UX-DEMU-75, UX-DEMU-12 to UX-DEMU-13, UX-DEMU-71, UX-DEMU-14 to UX-DEMU-15 | At the edge |
| TC-UX-DEMU-03 | manual | UX-DEMU-16 to UX-DEMU-18, UX-DEMU-78 | The two forms and the one size |
| TC-UX-DEMU-04 | manual | UX-DEMU-19 to UX-DEMU-24, UX-DEMU-77, UX-DEMU-25 to UX-DEMU-26, UX-DEMU-65, UX-DEMU-72 to UX-DEMU-73 | The emulator open, no game yet |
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
| TC-UX-NOTE-01 | manual | UX-NOTE-01 to UX-NOTE-04, UX-NOTE-22, UX-NOTE-05 to UX-NOTE-06, UX-NOTE-17 | What the app shows outside itself |
| TC-UX-NOTE-02 | manual | UX-NOTE-07 to UX-NOTE-09, UX-NOTE-18 | What a press does |
| TC-UX-NOTE-03 | manual | UX-NOTE-10 to UX-NOTE-14, UX-NOTE-21, UX-NOTE-16, UX-NOTE-19 to UX-NOTE-20 | Words, and when a thing appears and goes |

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
| TC-UX-SUP-07 | manual | UX-SUP-38 to UX-SUP-40, UX-SUP-42, UX-SUP-48, UX-SUP-43 | Disko in setup |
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
| TC-UX-SSRV-02 | manual | UX-SSRV-08 to UX-SSRV-11, UX-SSRV-65 | A server is found (drawing 3.2) |
| TC-UX-SSRV-03 | manual | UX-SSRV-12 to UX-SSRV-14, UX-SSRV-56 | No server, several servers, a server with no account (drawings 3.11 and 3.12) |
| TC-UX-SSRV-04 | manual | UX-SSRV-15 to UX-SSRV-17, UX-SSRV-55, UX-SSRV-63 | I have a server: typing the address |
| TC-UX-SSRV-05 | manual | UX-SSRV-18 to UX-SSRV-24, UX-SSRV-64, UX-SSRV-25 to UX-SSRV-26, UX-SSRV-57 | Connect, the code, connected (drawing 3.2) |
| TC-UX-SSRV-06 | manual | UX-SSRV-27 to UX-SSRV-28 | The main button |
| TC-UX-SSRV-07 | manual | UX-SSRV-29 to UX-SSRV-30, UX-SSRV-36 to UX-SSRV-39, UX-SSRV-62, UX-SSRV-40 to UX-SSRV-45, UX-SSRV-47 | I need a server: PixelRelay Helper (drawings 3.5, 3.6 and 3.16) |
| TC-UX-SSRV-08 | manual | UX-SSRV-50 to UX-SSRV-54 | What it hands on, memory, and what is not on it |
| TC-UX-SSRV-09 | manual | UX-SSRV-58 to UX-SSRV-61 | The same page from Settings (drawings 3.14 and 3.15) |

### Setup: Games folder

#### TS-UX-GFOL.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-GFOL-01 | manual | UX-GFOL-01 to UX-GFOL-11 | What is on it |
| TC-UX-GFOL-02 | manual | UX-GFOL-12 to UX-GFOL-15 | Several folders found |
| TC-UX-GFOL-03 | manual | UX-GFOL-16 to UX-GFOL-19 | One is picked |
| TC-UX-GFOL-04 | manual | UX-GFOL-20 to UX-GFOL-22 | Only one folder found |
| TC-UX-GFOL-05 | manual | UX-GFOL-23, UX-GFOL-52, UX-GFOL-24 to UX-GFOL-27 | While it searches |
| TC-UX-GFOL-06 | manual | UX-GFOL-28 to UX-GFOL-31 | No folder found |
| TC-UX-GFOL-07 | manual | UX-GFOL-32 to UX-GFOL-37 | What a press does |
| TC-UX-GFOL-08 | manual | UX-GFOL-40 to UX-GFOL-44 | Which folders are listed |
| TC-UX-GFOL-09 | manual | UX-GFOL-53 to UX-GFOL-54, UX-GFOL-46 | What it hands on, and memory |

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
| TC-UX-SLIB-01 | manual | UX-SLIB-01 to UX-SLIB-04, UX-SLIB-74 | The step as a whole |
| TC-UX-SLIB-02 | manual | UX-SLIB-05 to UX-SLIB-08 | Reading the games (drawing 4.1) |
| TC-UX-SLIB-03 | manual | UX-SLIB-14 to UX-SLIB-16 | A folder whose console is not known (drawing 4.2) |
| TC-UX-SLIB-04 | manual | UX-SLIB-17 to UX-SLIB-19 | Comparing with the server (drawings 4.3 and 4.4) |
| TC-UX-SLIB-05 | manual | UX-SLIB-20, UX-SLIB-130, UX-SLIB-25, UX-SLIB-131, UX-SLIB-21 to UX-SLIB-22, UX-SLIB-128 to UX-SLIB-129, UX-SLIB-23, UX-SLIB-26, UX-SLIB-75, UX-SLIB-24, UX-SLIB-127, UX-SLIB-38, UX-SLIB-133 | The page: the consoles on your server (drawing 4.5) |
| TC-UX-SLIB-06 | manual | UX-SLIB-30 to UX-SLIB-32, UX-SLIB-34 to UX-SLIB-36, UX-SLIB-41 | Ticking consoles (drawings 4.6 and 4.7) |
| TC-UX-SLIB-07 | manual | UX-SLIB-76 to UX-SLIB-78, UX-SLIB-132, UX-SLIB-79 to UX-SLIB-82 | Downloading (drawings 4.8 and 4.9) |
| TC-UX-SLIB-08 | manual | UX-SLIB-09 to UX-SLIB-10, UX-SLIB-83, UX-SLIB-11 to UX-SLIB-13 | A new handheld with no games folder (drawing 4.10) |
| TC-UX-SLIB-09 | manual | UX-SLIB-84, UX-SLIB-117, UX-SLIB-85 | A server with no games (drawing 4.11) |
| TC-UX-SLIB-10 | manual | UX-SLIB-86 to UX-SLIB-87, UX-SLIB-89 to UX-SLIB-90, UX-SLIB-27 | The side Upload (drawings 4.28 and 4.12) |
| TC-UX-SLIB-11 | manual | UX-SLIB-88, UX-SLIB-91, UX-SLIB-94, UX-SLIB-96 | Use helper |
| TC-UX-SLIB-12 | manual | UX-SLIB-42 to UX-SLIB-43, UX-SLIB-101, UX-SLIB-116, UX-SLIB-102, UX-SLIB-48, UX-SLIB-103, UX-SLIB-123 to UX-SLIB-125, UX-SLIB-49, UX-SLIB-104 | The helper's page (drawings 4.14 and 4.24) |
| TC-UX-SLIB-13 | manual | UX-SLIB-121 to UX-SLIB-122 | More games on the server (drawing 4.25) |
| TC-UX-SLIB-14 | manual | UX-SLIB-51, UX-SLIB-105, UX-SLIB-53, UX-SLIB-52, UX-SLIB-126, UX-SLIB-55, UX-SLIB-54, UX-SLIB-71 to UX-SLIB-72, UX-SLIB-59 | While the helper works, and after (drawings 4.15 to 4.17 and 4.26) |
| TC-UX-SLIB-15 | manual | UX-SLIB-92 | Everything in place (drawing 4.18) |
| TC-UX-SLIB-16 | manual | UX-SLIB-62 to UX-SLIB-63, UX-SLIB-73, UX-SLIB-93 | The same page from Settings (drawing 4.19) |
| TC-UX-SLIB-17 | manual | UX-SLIB-64 to UX-SLIB-67, UX-SLIB-69 | What it hands on, and memory |

### PixelRelay Helper, on the PC

#### TS-UX-HELP.1 Walk of the page

**Objective.** Prove that this page looks and behaves as the UXR guide says.

**Precondition.** The build is installed on a handheld held sideways, set up, and connected to a server that has games and saves.

**Steps.**

1. Bring the page into the state the test case names.
2. Compare the screen with the figures of that part of the UXR guide.
3. Check each statement the test case covers, with touch and with the controller.

**Expected result.** Every statement holds, and the screen matches its figures.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-UX-HELP-01 | manual | UX-HELP-01 to UX-HELP-02, UX-HELP-162, UX-HELP-03, UX-HELP-69 to UX-HELP-70, UX-HELP-148, UX-HELP-216 to UX-HELP-217 | What it is |
| TC-UX-HELP-02 | manual | UX-HELP-07 to UX-HELP-08, UX-HELP-215 | Start |
| TC-UX-HELP-03 | manual | UX-HELP-71 to UX-HELP-73 | The scene beside the pages |
| TC-UX-HELP-04 | manual | UX-HELP-156 to UX-HELP-158 | After the press on Set up server |
| TC-UX-HELP-05 | manual | UX-HELP-74 to UX-HELP-77, UX-HELP-88 | Set up server: where it goes |
| TC-UX-HELP-06 | manual | UX-HELP-78, UX-HELP-145, UX-HELP-79 to UX-HELP-80 | A folder that does not fit |
| TC-UX-HELP-07 | manual | UX-HELP-81, UX-HELP-154, UX-HELP-82 to UX-HELP-83 | A server that is there already |
| TC-UX-HELP-08 | manual | UX-HELP-84 to UX-HELP-87, UX-HELP-89 | The installation steps, each with its reason |
| TC-UX-HELP-09 | manual | UX-HELP-90 to UX-HELP-92 | Options |
| TC-UX-HELP-10 | manual | UX-HELP-93 to UX-HELP-94, UX-HELP-163, UX-HELP-95, UX-HELP-164, UX-HELP-96 | While it is installed |
| TC-UX-HELP-11 | manual | UX-HELP-159 to UX-HELP-161 | A server that is started |
| TC-UX-HELP-12 | manual | UX-HELP-97 to UX-HELP-99 | The restart |
| TC-UX-HELP-13 | manual | UX-HELP-100, UX-HELP-102 to UX-HELP-103 | Virtualization that is off in the PC itself |
| TC-UX-HELP-14 | manual | UX-HELP-104 to UX-HELP-105, UX-HELP-197 | Docker wants an answer |
| TC-UX-HELP-15 | manual | UX-HELP-106 to UX-HELP-107 | The account |
| TC-UX-HELP-16 | manual | UX-HELP-108, UX-HELP-155, UX-HELP-209, UX-HELP-214, UX-HELP-165, UX-HELP-109 to UX-HELP-110, UX-HELP-210, UX-HELP-111 to UX-HELP-112, UX-HELP-211 | The server is ready |
| TC-UX-HELP-17 | manual | UX-HELP-113 to UX-HELP-128 | When something is in the way: one page |
| TC-UX-HELP-18 | manual | UX-HELP-129 to UX-HELP-130, UX-HELP-149 | Something went wrong |
| TC-UX-HELP-19 | manual | UX-HELP-206 to UX-HELP-208, UX-HELP-166 to UX-HELP-170, UX-HELP-195 | Connect server |
| TC-UX-HELP-20 | manual | UX-HELP-171 to UX-HELP-172, UX-HELP-198, UX-HELP-173 to UX-HELP-174 | The connected server |
| TC-UX-HELP-21 | manual | UX-HELP-175, UX-HELP-221 to UX-HELP-222, UX-HELP-176 | Transfer games |
| TC-UX-HELP-22 | manual | UX-HELP-41, UX-HELP-203, UX-HELP-42, UX-HELP-59, UX-HELP-43 to UX-HELP-44 | The bar of Transfer games |
| TC-UX-HELP-23 | manual | UX-HELP-177 to UX-HELP-179, UX-HELP-205, UX-HELP-137 | Add to server: from where |
| TC-UX-HELP-24 | manual | UX-HELP-60, UX-HELP-218 | Looking through a folder |
| TC-UX-HELP-25 | manual | UX-HELP-11 to UX-HELP-14, UX-HELP-04 to UX-HELP-06, UX-HELP-15, UX-HELP-61, UX-HELP-66 | What was found |
| TC-UX-HELP-26 | manual | UX-HELP-180 to UX-HELP-182 | Move |
| TC-UX-HELP-27 | manual | UX-HELP-16 to UX-HELP-18, UX-HELP-219 to UX-HELP-220, UX-HELP-150 to UX-HELP-152, UX-HELP-142, UX-HELP-19 | The folders to check, and the files that are not included |
| TC-UX-HELP-28 | manual | UX-HELP-28 to UX-HELP-31, UX-HELP-62, UX-HELP-68, UX-HELP-67, UX-HELP-32 | While games go over |
| TC-UX-HELP-29 | manual | UX-HELP-33, UX-HELP-143, UX-HELP-63, UX-HELP-213, UX-HELP-34 | Copied or moved |
| TC-UX-HELP-30 | manual | UX-HELP-45, UX-HELP-199, UX-HELP-184, UX-HELP-46, UX-HELP-200, UX-HELP-183, UX-HELP-24, UX-HELP-201 to UX-HELP-202, UX-HELP-140 | Sync with handheld: which one |
| TC-UX-HELP-31 | manual | UX-HELP-139, UX-HELP-185 | Its games folder, by cable |
| TC-UX-HELP-32 | manual | UX-HELP-186 to UX-HELP-189, UX-HELP-212, UX-HELP-204, UX-HELP-190 to UX-HELP-191, UX-HELP-23 | What is missing where |
| TC-UX-HELP-33 | manual | UX-HELP-192 to UX-HELP-193, UX-HELP-196 | Upload |
| TC-UX-HELP-34 | manual | UX-HELP-47 to UX-HELP-48, UX-HELP-194 | Download |
| TC-UX-HELP-35 | manual | UX-HELP-50 to UX-HELP-53, UX-HELP-144 | Mouse and keyboard |
| TC-UX-HELP-36 | manual | UX-HELP-35 to UX-HELP-39 | The look of the window |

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
| TC-UX-SSAV-05 | manual | UX-SSAV-20 to UX-SSAV-23, UX-SSAV-33 to UX-SSAV-36 | Ended, with nothing locked (drawing 6.4) |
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
| TC-UX-UNL-01 | manual | UX-UNL-01 to UX-UNL-05, UX-UNL-07 to UX-UNL-08 | What is on it |
| TC-UX-UNL-02 | manual | UX-UNL-09 to UX-UNL-14, UX-UNL-29 | The states of a row |
| TC-UX-UNL-03 | manual | UX-UNL-15 to UX-UNL-20, UX-UNL-30 | What a press does |
| TC-UX-UNL-04 | manual | UX-UNL-21 to UX-UNL-22 | What Disko says |
| TC-UX-UNL-05 | manual | UX-UNL-23 to UX-UNL-26, UX-UNL-31 | Where it opens from, and what it hands on |
| TC-UX-UNL-06 | manual | UX-UNL-27, UX-UNL-32, UX-UNL-28 | What is not on it |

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
| TC-UX-CARD-03 | manual | UX-CARD-10 to UX-CARD-16, UX-CARD-22 | Each card: when it is made, and where the player meets it first |
| TC-UX-CARD-04 | manual | UX-CARD-17 to UX-CARD-21 | What follows for every page |

## The flows

One test case per sheet of the UX flow. Its steps are the presses and events of the sheet, and each has the outcome the sheet names.

### Setup

#### TS-FLOW-SETUP.1 Every press and what it leads to

**Objective.** Prove that every press and every event on these screens leads where the UX flow says.

**Precondition.** The build is installed on a handheld held sideways. Each test case starts on the screen its sheet shows.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FLOW-SETUP-001 | manual | setup 1 | Welcome |
| TC-FLOW-SETUP-002 | manual | setup 2.1 | Access |
| TC-FLOW-SETUP-003 | manual | setup 2.2 | Access, on the nearly square screen |
| TC-FLOW-SETUP-004 | manual | setup 3.1 | Server: searching |
| TC-FLOW-SETUP-005 | manual | setup 3.2a | Server: found |
| TC-FLOW-SETUP-006 | manual | setup 3.2b | Server: approve this code |
| TC-FLOW-SETUP-007 | manual | setup 3.2c | Server: connected |
| TC-FLOW-SETUP-008 | manual | setup 3.5 | I need a server: the two steps |
| TC-FLOW-SETUP-009 | manual | setup 3.16 | I need a server: a server with no account yet |
| TC-FLOW-SETUP-010 | manual | setup 3.6 | I need a server: server found |
| TC-FLOW-SETUP-011 | manual | setup 3.8 | Server: typing the address |
| TC-FLOW-SETUP-012 | manual | setup 3.17 | Server: the address is typed |
| TC-FLOW-SETUP-013 | manual | setup 3.9 | Server: nothing answers at the address |
| TC-FLOW-SETUP-014 | manual | setup 3.11 | Server: several servers found |
| TC-FLOW-SETUP-015 | manual | setup 3.12 | Server: a new server with no account yet |
| TC-FLOW-SETUP-016 | manual | setup 3.18 | Server: the connection is lost while the code waits |
| TC-FLOW-SETUP-017 | manual | setup 3.19 | Server: Wi-Fi is off |
| TC-FLOW-SETUP-018 | manual | setup 3.20 | I need a server: Wi-Fi is off |
| TC-FLOW-SETUP-019 | manual | setup 3.13 | Server: the code is refused |
| TC-FLOW-SETUP-020 | manual | setup 4.32 | Games folder: searching |
| TC-FLOW-SETUP-021 | manual | setup 4.31 | Games folder: only one found |
| TC-FLOW-SETUP-022 | manual | setup 4.29 | Games folder: several found |
| TC-FLOW-SETUP-023 | manual | setup 4.30 | Games folder: one is picked |
| TC-FLOW-SETUP-024 | manual | setup 4.33 | Games folder: none found |
| TC-FLOW-SETUP-025 | manual | browser 11 | Games folder: Browse, on the storages |
| TC-FLOW-SETUP-026 | manual | browser 12 | Games folder: Browse, in a folder |
| TC-FLOW-SETUP-027 | manual | setup 4.1 | Set up game library: reading |
| TC-FLOW-SETUP-028 | manual | setup 4.2 | Set up game library: a console is not known |
| TC-FLOW-SETUP-029 | manual | setup 4.3 | Set up game library: comparing |
| TC-FLOW-SETUP-030 | manual | setup 4.4 | Set up game library: server not reached |
| TC-FLOW-SETUP-031 | manual | setup 4.5 | Set up game library: the consoles |
| TC-FLOW-SETUP-032 | manual | setup 4.28 | Set up game library: Upload |
| TC-FLOW-SETUP-033 | manual | setup 4.6 | Set up game library: consoles ticked |
| TC-FLOW-SETUP-034 | manual | setup 4.7 | Set up game library: not enough storage |
| TC-FLOW-SETUP-035 | manual | setup 4.8 | Set up game library: downloading |
| TC-FLOW-SETUP-036 | manual | setup 4.35 | Set up game library: a download failed |
| TC-FLOW-SETUP-037 | manual | setup 4.9 | Set up game library: a console has arrived |
| TC-FLOW-SETUP-038 | manual | setup 4.10 | Set up game library: no games folder |
| TC-FLOW-SETUP-039 | manual | setup 4.11 | Set up game library: a server with no games |
| TC-FLOW-SETUP-040 | manual | setup 4.12 | Set up game library: the games of a console missing on the server |
| TC-FLOW-SETUP-041 | manual | setup 4.14 | Use helper: the three steps |
| TC-FLOW-SETUP-042 | manual | setup 4.24 | Use helper: the helper sees this handheld |
| TC-FLOW-SETUP-043 | manual | setup 4.27 | Use helper: the helper works with another handheld |
| TC-FLOW-SETUP-044 | manual | setup 4.15 | Use helper: games are being copied |
| TC-FLOW-SETUP-045 | manual | setup 4.16 | Use helper: every game has arrived |
| TC-FLOW-SETUP-046 | manual | setup 4.26 | Use helper: some games were not copied |
| TC-FLOW-SETUP-047 | manual | setup 4.17 | Use helper: the copying stopped early |
| TC-FLOW-SETUP-048 | manual | setup 4.25 | Use helper: the server has more games |
| TC-FLOW-SETUP-049 | manual | setup 4.18 | Set up game library: everything in place |
| TC-FLOW-SETUP-050 | manual | setup 4.19 | Set up game library, opened from Settings |
| TC-FLOW-SETUP-051 | manual | setup 5 | Appearance |
| TC-FLOW-SETUP-052 | manual | setup 6.1 | Your saves |
| TC-FLOW-SETUP-053 | manual | setup 6.2 | Your saves: syncing |
| TC-FLOW-SETUP-054 | manual | setup 6.3 | Your saves: some are locked |
| TC-FLOW-SETUP-055 | manual | setup 6.4 | Your saves: done |
| TC-FLOW-SETUP-056 | manual | setup 6.5 | Your saves: server not reached |
| TC-FLOW-SETUP-057 | manual | setup 6.6 | Your saves: an emulator with no save yet |
| TC-FLOW-SETUP-058 | manual | setup 6.7 | Your saves: no emulator found |
| TC-FLOW-SETUP-059 | manual | setup 6.8 | Your saves: a save needs a decision |
| TC-FLOW-SETUP-060 | manual | setup 6.9 | Your saves: some saves not synced |
| TC-FLOW-SETUP-061 | manual | setup 6.10 | Your saves: games missing on the server |
| TC-FLOW-SETUP-062 | manual | setup 6.11 | Your saves: some synced, games missing on the server |
| TC-FLOW-SETUP-063 | manual | setup Ua | The Unlock page |
| TC-FLOW-SETUP-064 | manual | setup Ub | The Unlock page: every row ticked |
| TC-FLOW-SETUP-065 | manual | setup Uc | The Unlock page: no Wi-Fi |
| TC-FLOW-SETUP-066 | manual | setup Ud | The Unlock page: what Unlock is used for |
| TC-FLOW-SETUP-067 | manual | setup Ue | The Unlock page: a wrong code |
| TC-FLOW-SETUP-068 | manual | setup 3.14 | The server page, opened from Settings |
| TC-FLOW-SETUP-069 | manual | setup 3.15 | The server page from Settings: not connected |
| TC-FLOW-SETUP-070 | manual | helper 1 | PixelRelay Helper: start |
| TC-FLOW-SETUP-071 | manual | helper 2 | PixelRelay Helper: looking at the PC |
| TC-FLOW-SETUP-072 | manual | helper 3 | PixelRelay Helper: where the server goes |
| TC-FLOW-SETUP-073 | manual | helper 4 | PixelRelay Helper: installation steps, first page |
| TC-FLOW-SETUP-074 | manual | helper 5 | PixelRelay Helper: virtualization is on already |
| TC-FLOW-SETUP-075 | manual | helper 6 | PixelRelay Helper: installation steps, second page |
| TC-FLOW-SETUP-076 | manual | helper 7 | PixelRelay Helper: options |
| TC-FLOW-SETUP-077 | manual | helper 8 | PixelRelay Helper: permission required |
| TC-FLOW-SETUP-078 | manual | helper 9 | PixelRelay Helper: turning on virtualization |
| TC-FLOW-SETUP-079 | manual | helper 10 | PixelRelay Helper: installing Docker |
| TC-FLOW-SETUP-080 | manual | helper 11 | PixelRelay Helper: installing, second page |
| TC-FLOW-SETUP-081 | manual | helper 12 | PixelRelay Helper: the restart |
| TC-FLOW-SETUP-082 | manual | helper 13 | PixelRelay Helper: the account |
| TC-FLOW-SETUP-083 | manual | helper 14 | PixelRelay Helper: a new server is ready |
| TC-FLOW-SETUP-084 | manual | helper 15 | PixelRelay Helper: a server that is stopped |
| TC-FLOW-SETUP-085 | manual | helper 16 | PixelRelay Helper: starting, Docker |
| TC-FLOW-SETUP-086 | manual | helper 17 | PixelRelay Helper: starting, RomM |
| TC-FLOW-SETUP-087 | manual | helper 18 | PixelRelay Helper: starting, the address |
| TC-FLOW-SETUP-088 | manual | helper 19 | PixelRelay Helper: stop the installation |
| TC-FLOW-SETUP-089 | manual | helper 20 | PixelRelay Helper: a folder that does not fit |
| TC-FLOW-SETUP-090 | manual | helper 21 | PixelRelay Helper: a server is there already |
| TC-FLOW-SETUP-091 | manual | helper 22 | PixelRelay Helper: data of an earlier server |
| TC-FLOW-SETUP-092 | manual | helper 23 | PixelRelay Helper: virtualization is off |
| TC-FLOW-SETUP-093 | manual | helper 24 | PixelRelay Helper: Docker action required |
| TC-FLOW-SETUP-094 | manual | helper 25 | PixelRelay Helper: handhelds cannot reach it yet |
| TC-FLOW-SETUP-095 | manual | helper 26 | PixelRelay Helper: ready, for this PC only |
| TC-FLOW-SETUP-096 | manual | helper 27 | PixelRelay Helper: a known problem |
| TC-FLOW-SETUP-097 | manual | helper 28 | PixelRelay Helper: something went wrong |
| TC-FLOW-SETUP-098 | manual | helper 29 | PixelRelay Helper: connect server, RomM is on this PC |
| TC-FLOW-SETUP-099 | manual | helper 30 | PixelRelay Helper: connect server, looking on this PC |
| TC-FLOW-SETUP-100 | manual | helper 31 | PixelRelay Helper: connect server |
| TC-FLOW-SETUP-101 | manual | helper 32 | PixelRelay Helper: connect server, both are right |
| TC-FLOW-SETUP-102 | manual | helper 33 | PixelRelay Helper: connect server, not reached |
| TC-FLOW-SETUP-103 | manual | helper 34 | PixelRelay Helper: connect server, another folder |
| TC-FLOW-SETUP-104 | manual | helper 35 | PixelRelay Helper: server connected |
| TC-FLOW-SETUP-105 | manual | helper 36 | PixelRelay Helper: looking for the connected server |
| TC-FLOW-SETUP-106 | manual | helper 37 | PixelRelay Helper: server not reached |
| TC-FLOW-SETUP-107 | manual | helper 38 | PixelRelay Helper: transfer games |
| TC-FLOW-SETUP-108 | manual | helper 93 | PixelRelay Helper: organize game folders, the source |
| TC-FLOW-SETUP-109 | manual | helper 39 | PixelRelay Helper: transfer games, no server yet |
| TC-FLOW-SETUP-110 | manual | helper 40 | PixelRelay Helper: add to server, the source |
| TC-FLOW-SETUP-111 | manual | helper 41 | PixelRelay Helper: add to server, a USB drive is there |
| TC-FLOW-SETUP-112 | manual | helper 42 | PixelRelay Helper: USB drive, none there yet |
| TC-FLOW-SETUP-113 | manual | helper 43 | PixelRelay Helper: USB drive, which drive |
| TC-FLOW-SETUP-114 | manual | helper 44 | PixelRelay Helper: searching |
| TC-FLOW-SETUP-115 | manual | helper 92 | PixelRelay Helper: comparing with the server |
| TC-FLOW-SETUP-116 | manual | helper 45 | PixelRelay Helper: what was found |
| TC-FLOW-SETUP-117 | manual | helper 46 | PixelRelay Helper: what was found, the second time |
| TC-FLOW-SETUP-118 | manual | helper 47 | PixelRelay Helper: move asks first |
| TC-FLOW-SETUP-119 | manual | helper 48 | PixelRelay Helper: games go to the server |
| TC-FLOW-SETUP-120 | manual | helper 49 | PixelRelay Helper: copied |
| TC-FLOW-SETUP-121 | manual | helper 50 | PixelRelay Helper: moved |
| TC-FLOW-SETUP-122 | manual | helper 51 | PixelRelay Helper: not enough storage |
| TC-FLOW-SETUP-123 | manual | helper 52 | PixelRelay Helper: nothing to copy |
| TC-FLOW-SETUP-124 | manual | helper 53 | PixelRelay Helper: folders to check |
| TC-FLOW-SETUP-125 | manual | helper 54 | PixelRelay Helper: files not included |
| TC-FLOW-SETUP-126 | manual | helper 55 | PixelRelay Helper: stopped |
| TC-FLOW-SETUP-127 | manual | helper 56 | PixelRelay Helper: cable or Wi-Fi |
| TC-FLOW-SETUP-128 | manual | helper 57 | PixelRelay Helper: cable or Wi-Fi, handhelds on the cable |
| TC-FLOW-SETUP-129 | manual | helper 58 | PixelRelay Helper: cable or Wi-Fi, the server on another device |
| TC-FLOW-SETUP-130 | manual | helper 59 | PixelRelay Helper: cable, no handheld yet |
| TC-FLOW-SETUP-131 | manual | helper 60 | PixelRelay Helper: cable, which handheld |
| TC-FLOW-SETUP-132 | manual | helper 61 | PixelRelay Helper: cable, more than three |
| TC-FLOW-SETUP-133 | manual | helper 62 | PixelRelay Helper: Wi-Fi, searching |
| TC-FLOW-SETUP-134 | manual | helper 63 | PixelRelay Helper: Wi-Fi, the handheld is there |
| TC-FLOW-SETUP-135 | manual | helper 64 | PixelRelay Helper: Wi-Fi, blocked by Windows |
| TC-FLOW-SETUP-136 | manual | helper 89 | PixelRelay Helper: Wi-Fi, while Windows asks |
| TC-FLOW-SETUP-137 | manual | helper 65 | PixelRelay Helper: Wi-Fi, the port in use |
| TC-FLOW-SETUP-138 | manual | helper 66 | PixelRelay Helper: its games folder |
| TC-FLOW-SETUP-139 | manual | helper 67 | PixelRelay Helper: a handheld with no games |
| TC-FLOW-SETUP-140 | manual | helper 68 | PixelRelay Helper: comparing |
| TC-FLOW-SETUP-141 | manual | helper 69 | PixelRelay Helper: what is missing where |
| TC-FLOW-SETUP-142 | manual | helper 70 | PixelRelay Helper: the games do not fit on the server |
| TC-FLOW-SETUP-143 | manual | helper 71 | PixelRelay Helper: the handheld on Wi-Fi has gone |
| TC-FLOW-SETUP-144 | manual | helper 72 | PixelRelay Helper: upload |
| TC-FLOW-SETUP-145 | manual | helper 73 | PixelRelay Helper: uploaded |
| TC-FLOW-SETUP-146 | manual | helper 74 | PixelRelay Helper: uploaded, over Wi-Fi |
| TC-FLOW-SETUP-147 | manual | helper 75 | PixelRelay Helper: download, which consoles |
| TC-FLOW-SETUP-148 | manual | helper 76 | PixelRelay Helper: download, more is ticked than fits |
| TC-FLOW-SETUP-149 | manual | helper 77 | PixelRelay Helper: download |
| TC-FLOW-SETUP-150 | manual | helper 78 | PixelRelay Helper: downloaded, by cable |
| TC-FLOW-SETUP-151 | manual | helper 79 | PixelRelay Helper: downloaded, over Wi-Fi |
| TC-FLOW-SETUP-152 | manual | helper 80 | PixelRelay Helper: cable pulled out |
| TC-FLOW-SETUP-153 | manual | helper 81 | PixelRelay Helper: a RomM the app cannot use |
| TC-FLOW-SETUP-154 | manual | helper 82 | PixelRelay Helper: a server that was ready before |
| TC-FLOW-SETUP-155 | manual | helper 83 | PixelRelay Helper: options of a server that is ready |
| TC-FLOW-SETUP-156 | manual | helper 84 | PixelRelay Helper: what is missing where, over Wi-Fi |
| TC-FLOW-SETUP-157 | manual | helper 85 | PixelRelay Helper: Allow, permission required |
| TC-FLOW-SETUP-158 | manual | helper 86 | PixelRelay Helper: some games were not copied |
| TC-FLOW-SETUP-159 | manual | helper 87 | PixelRelay Helper: games of several files |
| TC-FLOW-SETUP-160 | manual | helper 88 | PixelRelay Helper: games that were not copied |
| TC-FLOW-SETUP-161 | manual | helper 90 | PixelRelay Helper: start, a server on this PC is ready |
| TC-FLOW-SETUP-162 | manual | helper 91 | PixelRelay Helper: start, a connected server answers |

**TC-FLOW-SETUP-001.** Welcome.

**Precondition.** The screen of drawing setup 1 is shown.

**Steps and expected results.**

1. Presses Start: Access opens. The screen is then "Access".

**TC-FLOW-SETUP-002.** Access.

**Precondition.** The screen of drawing setup 2.1 is shown.

**Steps and expected results.**

1. Presses Allow on a row: Android's own screen opens. Back in the app the row has its tick and the highlight is on the next open row.
2. When "Files and Background allowed?" is answered "yes": Next lights up.
3. When "Files and Background allowed?" is answered "no": Next stays dim.
4. Presses Next: The server step opens. The screen is then "Server: searching".
5. Presses Back: Welcome. The screen is then "Welcome".

**TC-FLOW-SETUP-003.** Access, on the nearly square screen.

**Precondition.** The screen of drawing setup 2.2 is shown.

**Steps and expected results.**

1. Presses Allow on a row: Android's own screen opens. Back in the app the row has its tick and the highlight is on the next open row.
2. When "Files and Background allowed?" is answered "yes": Next lights up.
3. When "Files and Background allowed?" is answered "no": Next stays dim.
4. Presses Next: The server step opens. The screen is then "Server: searching".
5. Presses Back: Welcome. The screen is then "Welcome".

**TC-FLOW-SETUP-004.** Server: searching.

**Precondition.** The screen of drawing setup 3.1 is shown.

**Steps and expected results.**

1. When "Server found on the network?" is answered "yes": It is shown on top, with Connect. The screen is then "Server: found".
2. When "Server found on the network?" is answered "several": Each has a row of its own with its own Connect, the newest first. The screen is then "Server: several servers found".
3. When "Server found on the network?" is answered "one with no account yet": Its row says "Make your account on the PC" and has no button. The screen is then "Server: a new server with no account yet".
4. When "Server found on the network?" is answered "not yet": The page goes on searching for as long as it is open. A server that is switched on now is found. The highlight is on "I HAVE A SERVER".
5. When "Is Wi-Fi on?" is answered "yes": The page searches.
6. When "Is Wi-Fi on?" is answered "no": The strip says "Turn Wi-Fi on". The screen is then "Server: Wi-Fi is off".
7. Presses Type: One field for the address stands in place of the two cards, the on-screen keyboard opens, and the main button is Connect. The screen is then "Server: typing the address".
8. Presses Set up: The two steps that are done on the PC. The screen is then "I need a server: the two steps".
9. Presses Back: Access. The screen is then "Access".

**TC-FLOW-SETUP-005.** Server: found.

**Precondition.** The screen of drawing setup 3.2a is shown.

**Steps and expected results.**

1. Presses Connect: The app asks the server for a code and shows it. The screen is then "Server: approve this code".
2. Presses Type: The field for the address, with the keyboard. The screen is then "Server: typing the address".
3. Presses Set up: The two steps that are done on the PC. The screen is then "I need a server: the two steps".
4. Presses Back: Access. The screen is then "Access".

**TC-FLOW-SETUP-006.** Server: approve this code.

**Precondition.** The screen of drawing setup 3.2b is shown.

**Steps and expected results.**

1. Presses Open here: RomM's own page opens in the browser of this handheld, with the code filled in. The player signs in and approves.
2. Scans the QR code with a phone on the same Wi-Fi: RomM's page opens on the phone, with the code filled in. The player signs in and approves there.
3. When "Code approved?" is answered "yes": The row says Connected and Next lights up. The screen is then "Server: connected".
4. When "Code approved?" is answered "refused, or run out": The card says "Code refused" or "Code expired" and its button is "Try again". The screen is then "Server: the code is refused".
5. When "Code approved?" is answered "not yet": The strip goes on saying "Waiting for approval".
6. When "Does the server answer?" is answered "yes": The page goes on waiting for the approval.
7. When "Does the server answer?" is answered "no": "Connection to the server lost." stands under the strip, as the last line. The screen is then "Server: the connection is lost while the code waits".
8. Presses Back: The page it was opened from: this one, or "I need a server". The screen is then "Server: searching".

**TC-FLOW-SETUP-007.** Server: connected.

**Precondition.** The screen of drawing setup 3.2c is shown.

**Steps and expected results.**

1. Presses Next: Games folder opens, and the handheld is searched. The screen is then "Games folder: searching".

**TC-FLOW-SETUP-008.** I need a server: the two steps.

**Precondition.** The screen of drawing setup 3.5 is shown.

**Steps and expected results.**

1. When "New server on the network?" is answered "yes": The strip says "Server found" and Continue lights up. The screen is then "I need a server: server found".
2. When "New server on the network?" is answered "yes, with no account yet": The strip says "Account required". The screen is then "I need a server: a server with no account yet".
3. When "New server on the network?" is answered "not yet": The page stays as it is. Continue stays dim.
4. When "Is Wi-Fi on?" is answered "yes": The page waits for the server.
5. When "Is Wi-Fi on?" is answered "no": The strip says "Turn Wi-Fi on". The screen is then "I need a server: Wi-Fi is off".
6. Presses Back: The first server page. The screen is then "Server: searching".

**TC-FLOW-SETUP-009.** I need a server: a server with no account yet.

**Precondition.** The screen of drawing setup 3.16 is shown.

**Steps and expected results.**

1. When "Account made on the PC?" is answered "yes": The strip says "Server found" and Continue lights up. The screen is then "I need a server: server found".
2. When "Account made on the PC?" is answered "not yet": The page stays as it is. Continue stays dim.
3. Presses Back: The first server page. The screen is then "Server: searching".

**TC-FLOW-SETUP-010.** I need a server: server found.

**Precondition.** The screen of drawing setup 3.6 is shown.

**Steps and expected results.**

1. Presses Continue: The app connects to that server: it asks for a code and shows it. The screen is then "Server: approve this code".
2. When "More than one server there?" is answered "no": Continue leads to the code. The screen is then "Server: approve this code".
3. When "More than one server there?" is answered "yes": Continue leads to the first server page, where the player chooses. The screen is then "Server: several servers found".
4. Presses Back: The first server page, with the new server in a row of its own. The screen is then "Server: found".

**TC-FLOW-SETUP-011.** Server: typing the address.

**Precondition.** The screen of drawing setup 3.8 is shown.

**Steps and expected results.**

1. Presses Connect: The app asks at that address.
2. When "Server at that address?" is answered "yes": The app asks it for a code and shows it. The screen is then "Server: approve this code".
3. When "Server at that address?" is answered "nothing answers": "Server not found" stands under the field. The screen is then "Server: nothing answers at the address".
4. When "Is the keyboard closed?" is answered "yes, with an address typed": The field keeps what was typed, and Connect has the highlight. The screen is then "Server: the address is typed".
5. When "Is the keyboard closed?" is answered "yes, with nothing typed": The two cards are back. The screen is then "Server: searching".
6. Presses Back: The keyboard closes, and what was typed stays. The screen is then "Server: the address is typed".

**TC-FLOW-SETUP-012.** Server: the address is typed.

**Precondition.** The screen of drawing setup 3.17 is shown.

**Steps and expected results.**

1. Presses the address: The keyboard opens again, with the address in the field. The screen is then "Server: typing the address".
2. Presses Connect: The app asks at that address.
3. When "Server at that address?" is answered "yes": The app asks it for a code and shows it. The screen is then "Server: approve this code".
4. When "Server at that address?" is answered "nothing answers": "Server not found" stands under the field. The screen is then "Server: nothing answers at the address".
5. Presses Back: The two cards are back. "Type" brings the address again. The screen is then "Server: searching".

**TC-FLOW-SETUP-013.** Server: nothing answers at the address.

**Precondition.** The screen of drawing setup 3.9 is shown.

**Steps and expected results.**

1. Presses Connect, with the address changed: The app asks at that address.
2. When "Server at that address?" is answered "yes": The app asks it for a code and shows it. The screen is then "Server: approve this code".
3. When "Server at that address?" is answered "nothing answers": The page stays as it is.
4. Presses Back: The keyboard closes, and what was typed stays. The screen is then "Server: the address is typed".

**TC-FLOW-SETUP-014.** Server: several servers found.

**Precondition.** The screen of drawing setup 3.11 is shown.

**Steps and expected results.**

1. Presses Connect, on the first row: The app asks that server for a code and shows it. The screen is then "Server: approve this code".
2. Presses Connect, on the second row: The app asks that server for a code and shows it. The screen is then "Server: approve this code".
3. Presses Type: The field for the address, with the keyboard. The screen is then "Server: typing the address".
4. Presses Set up: The two steps that are done on the PC. The screen is then "I need a server: the two steps".
5. Presses Back: Access. The screen is then "Access".

**TC-FLOW-SETUP-015.** Server: a new server with no account yet.

**Precondition.** The screen of drawing setup 3.12 is shown.

**Steps and expected results.**

1. When "Account made on the PC?" is answered "yes": The row has Connect and the highlight moves to it. The screen is then "Server: found".
2. When "Account made on the PC?" is answered "not yet": The row says "Make your account on the PC" and has no button.
3. Presses Type: The field for the address, with the keyboard. The screen is then "Server: typing the address".
4. Presses Set up: The two steps that are done on the PC. The screen is then "I need a server: the two steps".
5. Presses Back: Access. The screen is then "Access".

**TC-FLOW-SETUP-016.** Server: the connection is lost while the code waits.

**Precondition.** The screen of drawing setup 3.18 is shown.

**Steps and expected results.**

1. Presses Open here: RomM's page opens in the browser, once the server answers.
2. When "Does the server answer again?" is answered "yes": The line goes, and the page waits for the approval. The screen is then "Server: approve this code".
3. When "Does the server answer again?" is answered "not yet": The code stays, and the app goes on asking by itself.
4. Presses Back: The page it was opened from: the first one, or "I need a server". The screen is then "Server: searching".

**TC-FLOW-SETUP-017.** Server: Wi-Fi is off.

**Precondition.** The screen of drawing setup 3.19 is shown.

**Steps and expected results.**

1. When "Is Wi-Fi on now?" is answered "yes": The search goes on by itself. The screen is then "Server: searching".
2. When "Is Wi-Fi on now?" is answered "not yet": The strip goes on saying "Turn Wi-Fi on".
3. Presses Type: The field for the address, with the keyboard. The screen is then "Server: typing the address".
4. Presses Set up: The two steps that are done on the PC. The screen is then "I need a server: Wi-Fi is off".
5. Presses Back: Access. The screen is then "Access".

**TC-FLOW-SETUP-018.** I need a server: Wi-Fi is off.

**Precondition.** The screen of drawing setup 3.20 is shown.

**Steps and expected results.**

1. When "Is Wi-Fi on now?" is answered "yes": The page waits for the server. The screen is then "I need a server: the two steps".
2. When "Is Wi-Fi on now?" is answered "not yet": The strip goes on saying "Turn Wi-Fi on". Continue stays dim.
3. Presses Back: The first server page. The screen is then "Server: Wi-Fi is off".

**TC-FLOW-SETUP-019.** Server: the code is refused.

**Precondition.** The screen of drawing setup 3.13 is shown.

**Steps and expected results.**

1. Presses Try again: The app asks the server for a new code and shows it, with Open here and a new QR code. The screen is then "Server: approve this code".
2. Presses Back: The first page of the step. The screen is then "Server: searching".

**TC-FLOW-SETUP-020.** Games folder: searching.

**Precondition.** The screen of drawing setup 4.32 is shown.

**Steps and expected results.**

1. When "What was found?" is answered "one folder": It is ticked already. The screen is then "Games folder: only one found".
2. When "What was found?" is answered "several": Each has a row, and none is ticked. The screen is then "Games folder: several found".
3. When "What was found?" is answered "none": The page says "No games folder found". The screen is then "Games folder: none found".
4. When "What was found?" is answered "one was picked before": The tick stays on it. The screen is then "Games folder: one is picked".
5. When "Is it the first search?" is answered "yes": The page has no rows yet, and Next is dim.
6. When "Is it the first search?" is answered "no": The rows and the tick stay, and Next stays as it was.
7. Presses Next: Set up game library, which reads the games in that folder. The screen is then "Set up game library: reading".
8. Presses Back: The server step. The screen is then "Server: connected".

**TC-FLOW-SETUP-021.** Games folder: only one found.

**Precondition.** The screen of drawing setup 4.31 is shown.

**Steps and expected results.**

1. Presses Next: Set up game library, which reads the games in that folder. The screen is then "Set up game library: reading".
2. Presses Browse: The folder browser opens on the storages. Select there leads back here, with that folder ticked. The screen is then "Games folder: Browse, on the storages".
3. Presses Rescan: This handheld is searched again. The folders found have their rows, and the ticked one keeps its own. The screen is then "Games folder: searching".
4. Presses Back: The server step. The screen is then "Server: connected".

**TC-FLOW-SETUP-022.** Games folder: several found.

**Precondition.** The screen of drawing setup 4.29 is shown.

**Steps and expected results.**

1. Presses A on the first folder: It is picked: the tick stands in the place of Select. The screen is then "Games folder: one is picked".
2. Presses A on the second folder: It is picked. The screen is then "Games folder: one is picked".
3. Presses A on the third folder: It is picked. The screen is then "Games folder: one is picked".
4. Presses Browse: The folder browser opens on the storages. Select there leads back here, with that folder ticked. The screen is then "Games folder: Browse, on the storages".
5. Presses Rescan: This handheld is searched again. The folders found have their rows, and the ticked one keeps its own. The screen is then "Games folder: searching".
6. Presses Back: The server step. The screen is then "Server: connected".

**TC-FLOW-SETUP-023.** Games folder: one is picked.

**Precondition.** The screen of drawing setup 4.30 is shown.

**Steps and expected results.**

1. Presses Next: Set up game library, which reads the games in that folder. The screen is then "Set up game library: reading".
2. Presses A on another folder: The tick moves there. The rows stay.
3. Presses Browse: The folder browser opens on the storages. Select there leads back here, with that folder ticked. The screen is then "Games folder: Browse, on the storages".
4. Presses Rescan: This handheld is searched again. The folders found have their rows, and the ticked one keeps its own. The screen is then "Games folder: searching".
5. When "What was picked in Browse?" is answered "the games folder": Its row has the tick. A folder picked with Browse before it has no row any more.
6. When "What was picked in Browse?" is answered "a folder above it": The games folder inside is taken, and its row shows that path.
7. When "What was picked in Browse?" is answered "a folder with several inside": All of them are listed, and none is ticked. The screen is then "Games folder: several found".
8. When "What was picked in Browse?" is answered "the folder of one console": The folder above it is taken, and its row shows that path.
9. Presses Back: The server step. The screen is then "Server: connected".

**TC-FLOW-SETUP-024.** Games folder: none found.

**Precondition.** The screen of drawing setup 4.33 is shown.

**Steps and expected results.**

1. Presses Browse: The folder browser opens on the storages. Select there leads back here, with that folder ticked. The screen is then "Games folder: Browse, on the storages".
2. Presses Rescan: This handheld is searched again. The folders found have their rows, and the ticked one keeps its own. The screen is then "Games folder: searching".
3. Presses Skip: Set up game library, which offers to make a folder. The screen is then "Set up game library: no games folder".
4. Presses Back: The server step. The screen is then "Server: connected".

**TC-FLOW-SETUP-025.** Games folder: Browse, on the storages.

**Precondition.** The screen of drawing browser 11 is shown.

**Steps and expected results.**

1. Presses A on a place: The place opens. Its folders are listed, each with how many games the app finds in it. The screen is then "Games folder: Browse, in a folder".
2. Presses A on SD card: The place opens.
3. Presses B, Back: Games folder. Nothing is changed. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-026.** Games folder: Browse, in a folder.

**Precondition.** The screen of drawing browser 12 is shown.

**Steps and expected results.**

1. Presses X, Select: Games folder again, with the folder stood in ticked. The screen is then "Games folder: one is picked".
2. Presses A on a folder: The folder opens. The card says how many games the app finds, with "in this folder".
3. Presses B, Back: Up one folder. From the first folder that is the storages. The screen is then "Games folder: Browse, on the storages".
4. When "Is the folder empty?" is answered "yes": It can be picked too.
5. When "Is the folder empty?" is answered "no": The card says how many games are in it and below.

**TC-FLOW-SETUP-027.** Set up game library: reading.

**Precondition.** The screen of drawing setup 4.1 is shown.

**Steps and expected results.**

1. When "Is a games folder picked?" is answered "yes": The page compares the games with the server. The screen is then "Set up game library: comparing".
2. When "Is a games folder picked?" is answered "no, it was skipped": The page looks at the server alone, then offers Create folder. The screen is then "Set up game library: no games folder".
3. When "Is a games folder picked?" is answered "a console not known": That folder asks, with Choose. The screen is then "Set up game library: a console is not known".

**TC-FLOW-SETUP-028.** Set up game library: a console is not known.

**Precondition.** The screen of drawing setup 4.2 is shown.

**Steps and expected results.**

1. Presses Choose: A list of consoles opens, and one press answers it.
2. Presses Change: Games folder opens. With another folder picked, the page reads it. The screen is then "Games folder: one is picked".
3. Presses Next: The page goes on. Those games are left out until the console is chosen. The screen is then "Set up game library: comparing".

**TC-FLOW-SETUP-029.** Set up game library: comparing.

**Precondition.** The screen of drawing setup 4.3 is shown.

**Steps and expected results.**

1. When "Comparing done?" is answered "yes": The consoles on the server stand as rows, on the side Download. The screen is then "Set up game library: the consoles".
2. When "Comparing done?" is answered "yes, and the server has no games": The place of the rows says "No games on your server yet", and the highlight is on Use helper. The screen is then "Set up game library: a server with no games".
3. When "Comparing done?" is answered "yes, and every game is in both places": Every row is complete, Upload says "None", and the highlight is on Next. The screen is then "Set up game library: everything in place".
4. When "Comparing done?" is answered "server not reached": The strip says "Server not reached" and carries Retry. Next goes on without the comparison. The screen is then "Set up game library: server not reached".

**TC-FLOW-SETUP-030.** Set up game library: server not reached.

**Precondition.** The screen of drawing setup 4.4 is shown.

**Steps and expected results.**

1. Presses Retry: The page compares again. The screen is then "Set up game library: comparing".
2. Presses Next: Appearance. Nothing is compared and nothing is downloaded. The screen is then "Appearance".
3. Presses Back: Games folder, with the pick ticked. The screen is then "Games folder: one is picked".
4. When "Does the server answer again?" is answered "yes": The page compares by itself. The screen is then "Set up game library: comparing".
5. When "Does the server answer again?" is answered "not yet": The strip goes on saying "Server not reached".

**TC-FLOW-SETUP-031.** Set up game library: the consoles.

**Precondition.** The screen of drawing setup 4.5 is shown.

**Steps and expected results.**

1. Presses Use helper: Nothing is copied yet. The helper's page opens. Which way games go is chosen on the PC. The screen is then "Use helper: the three steps".
2. Presses Skip: Appearance. Nothing is downloaded and nothing is moved. The screen is then "Appearance".
3. Presses A on a console: Its row is ticked, and Download stands where Use helper was. The screen is then "Set up game library: consoles ticked".
4. Presses RB, wherever the highlight is, or taps the word: The other side opens. The screen is then "Set up game library: Upload".
5. When "Do new games come to the server?" is answered "yes": They come onto the page by themselves.
6. When "Do new games come to the server?" is answered "no": The page stays as it is.
7. Presses Back: Games folder, with the pick ticked. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-032.** Set up game library: Upload.

**Precondition.** The screen of drawing setup 4.28 is shown.

**Steps and expected results.**

1. Presses Use helper: Nothing is copied yet. The helper's page opens. Which way games go is chosen on the PC. The screen is then "Use helper: the three steps".
2. Presses Skip: Appearance. Nothing is downloaded and nothing is moved. The screen is then "Appearance".
3. Presses LB, wherever the highlight is, or taps the word: The first side is open again. The screen is then "Set up game library: the consoles".
4. Presses A on a console: Its games that the server lacks, by name. Nothing is ticked there. The screen is then "Set up game library: the games of a console missing on the server".
5. When "Is something on its way?" is answered "yes": Next stands there with the accent, and Use helper beside it as a plain button.
6. When "Is something on its way?" is answered "no": Skip and Use helper.
7. Presses Back: Games folder, with the pick ticked. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-033.** Set up game library: consoles ticked.

**Precondition.** The screen of drawing setup 4.6 is shown.

**Steps and expected results.**

1. Presses A on a ticked console: Its tick is taken away. With nothing ticked Use helper stands there again.
2. Presses A on another console: It is ticked too, and the storage adds it up.
3. When "Room for what is ticked?" is answered "yes": Download is lit.
4. When "Room for what is ticked?" is answered "no": The storage says "Not enough storage", and Download is dim. The screen is then "Set up game library: not enough storage".
5. Presses Download: The games of the ticked consoles are fetched in the app, over the network. Each row fills by how much has come. The screen is then "Set up game library: downloading".
6. Presses Skip: Appearance. Nothing is downloaded and nothing is moved. The screen is then "Appearance".
7. Presses Back: Games folder, with the pick ticked. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-034.** Set up game library: not enough storage.

**Precondition.** The screen of drawing setup 4.7 is shown.

**Steps and expected results.**

1. Presses A on a ticked console: Its tick is taken away. When the rest fits, the room is stated again and Download is lit. The screen is then "Set up game library: consoles ticked".
2. Presses Skip: Appearance. Nothing is downloaded and nothing is moved. The screen is then "Appearance".
3. Presses Back: Games folder. A folder with more room can be picked there. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-035.** Set up game library: downloading.

**Precondition.** The screen of drawing setup 4.8 is shown.

**Steps and expected results.**

1. Presses A on a console that is downloading: Its downloads stop, and its tick is gone. The other consoles go on.
2. When "Every game of a console arrived?" is answered "yes": Its row is translucent, with a gray tick, and cannot be pressed. The screen is then "Set up game library: a console has arrived".
3. When "Every game of a console arrived?" is answered "one failed": The row says "Not downloaded · Try again". The screen is then "Set up game library: a download failed".
4. When "Every game of a console arrived?" is answered "not yet": The row says how many have arrived, as in "88 of 212 games", and fills by how much has come, also within one game.
5. Presses Use helper: The helper's page opens, for more games. What is on its way goes on. The screen is then "Use helper: the three steps".
6. Presses Next: Appearance. The downloads go on. The screen is then "Appearance".
7. Presses Back: Games folder. The downloads go on. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-036.** Set up game library: a download failed.

**Precondition.** The screen of drawing setup 4.35 is shown.

**Steps and expected results.**

1. Presses A on that console: It is ticked, its games and their size are there again, and Download stands where Use helper was. The screen is then "Set up game library: consoles ticked".
2. Presses Use helper: Nothing is copied yet. The helper's page opens. The screen is then "Use helper: the three steps".
3. Presses Skip: Appearance. The games that arrived stay. The screen is then "Appearance".
4. Presses Back: Games folder, with the pick ticked. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-037.** Set up game library: a console has arrived.

**Precondition.** The screen of drawing setup 4.9 is shown.

**Steps and expected results.**

1. Presses A on the complete row: Nothing happens. It cannot be pressed.
2. Presses A on the console that is still downloading: Its downloads stop, and its tick is gone.
3. Presses Use helper: The helper's page opens, for more games. What is on its way goes on. The screen is then "Use helper: the three steps".
4. Presses Next: Appearance. The downloads go on. The screen is then "Appearance".
5. Presses Back: Games folder. The downloads go on. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-038.** Set up game library: no games folder.

**Precondition.** The screen of drawing setup 4.10 is shown.

**Steps and expected results.**

1. Presses Create folder: A folder named ROMs is made on the SD card, or on internal storage when there is no card. The storage and the room there stand in its place, and the rows can be ticked. The screen is then "Set up game library: the consoles".
2. Presses Use helper: Nothing is copied yet. The helper's page opens. The screen is then "Use helper: the three steps".
3. Presses Skip: Appearance. No folder is made and nothing is downloaded. The screen is then "Appearance".
4. Presses Back: Games folder, where none was found. The screen is then "Games folder: none found".

**TC-FLOW-SETUP-039.** Set up game library: a server with no games.

**Precondition.** The screen of drawing setup 4.11 is shown.

**Steps and expected results.**

1. When "Has this handheld games to bring?" is answered "no": The page has no Download and Upload to switch.
2. When "Has this handheld games to bring?" is answered "yes": Download and Upload stand as always, and Download says that the server has none.
3. Presses Use helper: Nothing is copied yet. The helper's page opens. Games on the PC are chosen there. The screen is then "Use helper: the three steps".
4. When "Do new games come to the server?" is answered "yes": Their consoles stand there as rows, by themselves. The screen is then "Set up game library: the consoles".
5. When "Do new games come to the server?" is answered "not yet": The page stays as it is.
6. Presses Skip: Appearance. Nothing is copied. The screen is then "Appearance".
7. Presses Back: Games folder, with the pick ticked. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-040.** Set up game library: the games of a console missing on the server.

**Precondition.** The screen of drawing setup 4.12 is shown.

**Steps and expected results.**

1. Presses Use helper: Nothing is copied yet. The helper's page opens. Which way games go is chosen on the PC. The screen is then "Use helper: the three steps".
2. Presses Back: The side Upload, as it was left. The screen is then "Set up game library: Upload".

**TC-FLOW-SETUP-041.** Use helper: the three steps.

**Precondition.** The screen of drawing setup 4.14 is shown.

**Steps and expected results.**

1. When "Is the helper opened on the PC?" is answered "yes": "Transfer games" leads to the three ways. The screen is then "PixelRelay Helper: transfer games".
2. When "Is the helper opened on the PC?" is answered "not yet": The page stays as it is. Nothing has to be typed or pressed here.
3. When "Does the helper see this handheld?" is answered "yes, over Wi-Fi": The page says what to press there next, and "Helper connected". The screen is then "Use helper: the helper sees this handheld".
4. When "Does the helper see this handheld?" is answered "it works with another handheld": The page says "Helper in use". The screen is then "Use helper: the helper works with another handheld".
5. When "Does the helper see this handheld?" is answered "no": The three steps stay. A handheld on a cable, or a server on another device, needs nothing here.
6. When "Has the server new games?" is answered "yes, and no more come": The page says how many are new, with a tick, and has Continue. The screen is then "Use helper: the server has more games".
7. When "Has the server new games?" is answered "yes, and the number still grows": The three steps stay until one more look finds the same number.
8. When "Has the server new games?" is answered "not yet": The app asks the server to look through its library every two minutes.
9. Presses Back: The page "Use helper" was pressed on. The game library reads and compares again. The screen is then "Set up game library: the consoles".

**TC-FLOW-SETUP-042.** Use helper: the helper sees this handheld.

**Precondition.** The screen of drawing setup 4.24 is shown.

**Steps and expected results.**

1. When "A button pressed for this handheld?" is answered "yes": The page counts the games as they arrive. The screen is then "Use helper: games are being copied".
2. When "A button pressed for this handheld?" is answered "not yet": The page stays as it is.
3. When "Is the helper still there?" is answered "yes": The page stays as it is.
4. When "Is the helper still there?" is answered "no": The three steps are back. The screen is then "Use helper: the three steps".
5. Presses Back: The page "Use helper" was pressed on. The game library reads and compares again. The screen is then "Set up game library: the consoles".

**TC-FLOW-SETUP-043.** Use helper: the helper works with another handheld.

**Precondition.** The screen of drawing setup 4.27 is shown.

**Steps and expected results.**

1. When "Is the helper free?" is answered "yes": The page says "Helper connected". The screen is then "Use helper: the helper sees this handheld".
2. When "Is the helper free?" is answered "not yet": The page stays as it is.
3. Presses Back: The page "Use helper" was pressed on. The game library reads and compares again. The screen is then "Set up game library: the consoles".

**TC-FLOW-SETUP-044.** Use helper: games are being copied.

**Precondition.** The screen of drawing setup 4.15 is shown.

**Steps and expected results.**

1. When "Every game arrived?" is answered "yes": The page says "Complete" with how many. The screen is then "Use helper: every game has arrived".
2. When "Every game arrived?" is answered "all but some": The page says how many failed, with "Details on PC". The screen is then "Use helper: some games were not copied".
3. When "Every game arrived?" is answered "Stop pressed, or the helper closed": The page says "Stopped" with how many arrived. The screen is then "Use helper: the copying stopped early".
4. When "Every game arrived?" is answered "Wi-Fi lost, or the handheld asleep": The page says "Stopped". The games that arrived whole are kept. The screen is then "Use helper: the copying stopped early".
5. Presses Back: The page "Use helper" was pressed on. The games go on moving, also when the player goes on with setup. The screen is then "Set up game library: the consoles".

**TC-FLOW-SETUP-045.** Use helper: every game has arrived.

**Precondition.** The screen of drawing setup 4.16 is shown.

**Steps and expected results.**

1. When "Upload or Download pressed again on the PC?" is answered "yes": The page counts the games of the new run. The screen is then "Use helper: games are being copied".
2. When "Upload or Download pressed again on the PC?" is answered "no": The page keeps the result.
3. Presses Continue: The game library, which reads and compares again, with the new games in it. The screen is then "Set up game library: the consoles".
4. Presses Back: The three steps, for more games. The screen is then "Use helper: the three steps".

**TC-FLOW-SETUP-046.** Use helper: some games were not copied.

**Precondition.** The screen of drawing setup 4.26 is shown.

**Steps and expected results.**

1. When "Upload or Download pressed again on the PC?" is answered "yes": The page counts the games of the new run. The screen is then "Use helper: games are being copied".
2. When "Upload or Download pressed again on the PC?" is answered "no": The page keeps the result.
3. Presses Continue: The game library, which reads and compares again, with the new games in it. The screen is then "Set up game library: the consoles".
4. Presses Back: The three steps, for more games. The screen is then "Use helper: the three steps".

**TC-FLOW-SETUP-047.** Use helper: the copying stopped early.

**Precondition.** The screen of drawing setup 4.17 is shown.

**Steps and expected results.**

1. When "Upload or Download pressed again on the PC?" is answered "yes": It goes on with what is left. The screen is then "Use helper: games are being copied".
2. When "Upload or Download pressed again on the PC?" is answered "no": The page keeps the result.
3. Presses Continue: The game library, which reads and compares again, with the new games in it. The screen is then "Set up game library: the consoles".
4. Presses Back: The three steps, for more games. The screen is then "Use helper: the three steps".

**TC-FLOW-SETUP-048.** Use helper: the server has more games.

**Precondition.** The screen of drawing setup 4.25 is shown.

**Steps and expected results.**

1. When "Has the server still more games?" is answered "yes": The number grows.
2. When "Has the server still more games?" is answered "no": The page stays as it is.
3. Presses Continue: The game library, which reads and compares again, with the new games in it. The screen is then "Set up game library: the consoles".
4. Presses Back: The three steps, for more games. The screen is then "Use helper: the three steps".

**TC-FLOW-SETUP-049.** Set up game library: everything in place.

**Precondition.** The screen of drawing setup 4.18 is shown.

**Steps and expected results.**

1. Presses Next: Appearance. The screen is then "Appearance".
2. Presses Back: Games folder, with the pick ticked. The screen is then "Games folder: one is picked".

**TC-FLOW-SETUP-050.** Set up game library, opened from Settings.

**Precondition.** The screen of drawing setup 4.19 is shown.

**Steps and expected results.**

1. Presses A on a console: Its row is ticked, and Download stands where Use helper was. The screen is then "Set up game library: consoles ticked".
2. Presses the storage: The folder browser opens, for a folder on the SD card or on this device. With another folder chosen, the page reads and compares again.
3. Presses RB, wherever the highlight is, or taps the word: The other side opens. The screen is then "Set up game library: Upload".
4. Presses Use helper: Nothing is copied yet. The helper's page opens. Which way games go is chosen on the PC. The screen is then "Use helper: the three steps".
5. Presses Back: Settings, at "Games".

**TC-FLOW-SETUP-051.** Appearance.

**Precondition.** The screen of drawing setup 5 is shown.

**Steps and expected results.**

1. Presses Next: Your saves. What was picked is kept. With nothing picked the look stays as it is. The screen is then "Your saves".
2. Presses Back: Set up game library, as it was left. The screen is then "Set up game library: the consoles".

**TC-FLOW-SETUP-052.** Your saves.

**Precondition.** The screen of drawing setup 6.1 is shown.

**Steps and expected results.**

1. When "Any emulator found?" is answered "yes": They stand as cards, and the main button is Sync.
2. When "Any emulator found?" is answered "no": The strip says "No emulators found" and the main button is Done. The screen is then "Your saves: no emulator found".
3. Presses Sync: The app looks through each emulator and shows it as it goes. The screen is then "Your saves: syncing".
4. Presses Back: Appearance. The screen is then "Appearance".

**TC-FLOW-SETUP-053.** Your saves: syncing.

**Precondition.** The screen of drawing setup 6.2 is shown.

**Steps and expected results.**

1. When "Any emulator locked?" is answered "no": Every emulator has its mark. The button is Done. The screen is then "Your saves: done".
2. When "Any emulator locked?" is answered "yes": They carry the lock. Unlock is offered once, for all of them. The screen is then "Your saves: some are locked".
3. When "Any emulator locked?" is answered "a save needs a decision": Its emulator's card carries the red mark. The button is Done. The screen is then "Your saves: a save needs a decision".
4. When "Any emulator locked?" is answered "a save was passed over": The strip counts it, with the gray mark. The button is Done. The screen is then "Your saves: some saves not synced".
5. When "Any emulator locked?" is answered "games are missing on the server": The strip says how many, with "Use helper". The screen is then "Your saves: games missing on the server".
6. When "Any emulator locked?" is answered "some saves synced, and games missing": The strip says both, with "Use helper". The screen is then "Your saves: some synced, games missing on the server".
7. When "Any emulator locked?" is answered "server not reached": The strip says "Server not reached" and the main button is "Sync", as when the page opened. The screen is then "Your saves: server not reached".
8. When "An emulator with no save yet?" is answered "yes": Its card carries the gray mark. The screen is then "Your saves: an emulator with no save yet".
9. When "An emulator with no save yet?" is answered "no": Its card has its tick.

**TC-FLOW-SETUP-054.** Your saves: some are locked.

**Precondition.** The screen of drawing setup 6.3 is shown.

**Steps and expected results.**

1. Presses Unlock: The Unlock page. The screen is then "The Unlock page".
2. When "Are games missing on the server as well?" is answered "yes": Unlock comes first. The games are said once nothing is locked.
3. When "Are games missing on the server as well?" is answered "no": Nothing is said of games.
4. Presses Done: Home. The locked emulators stay locked, and Home says so.

**TC-FLOW-SETUP-055.** Your saves: done.

**Precondition.** The screen of drawing setup 6.4 is shown.

**Steps and expected results.**

1. Presses Done: Home.

**TC-FLOW-SETUP-056.** Your saves: server not reached.

**Precondition.** The screen of drawing setup 6.5 is shown.

**Steps and expected results.**

1. Presses Sync: The app tries again. The screen is then "Your saves: syncing".
2. Presses Back: Appearance. The screen is then "Appearance".
3. When "Does the server answer again?" is answered "yes, and a look got through": The step has its result by itself. The screen is then "Your saves: done".
4. When "Does the server answer again?" is answered "not yet": The page stays as it is.
5. When "Did a sync go through here before?" is answered "yes, and the step was opened again": The strip says "Server not reached", and the main button is "Done". Setup ends and Home opens.
6. When "Did a sync go through here before?" is answered "no": The main button is "Sync".

**TC-FLOW-SETUP-057.** Your saves: an emulator with no save yet.

**Precondition.** The screen of drawing setup 6.6 is shown.

**Steps and expected results.**

1. Presses Done: Home. The emulator with the gray mark waits for its first save.

**TC-FLOW-SETUP-058.** Your saves: no emulator found.

**Precondition.** The screen of drawing setup 6.7 is shown.

**Steps and expected results.**

1. Presses Done: Home, which says "No emulators found".
2. Presses Back: Appearance. The screen is then "Appearance".

**TC-FLOW-SETUP-059.** Your saves: a save needs a decision.

**Precondition.** The screen of drawing setup 6.8 is shown.

**Steps and expected results.**

1. Presses Done: Home. Its bottom card shows the game and "Two different saves", with the two saves to press.
2. Presses Back: Appearance. The screen is then "Appearance".

**TC-FLOW-SETUP-060.** Your saves: some saves not synced.

**Precondition.** The screen of drawing setup 6.9 is shown.

**Steps and expected results.**

1. Presses Done: Home. The app tries those saves again by itself.
2. Presses Back: Appearance. The screen is then "Appearance".

**TC-FLOW-SETUP-061.** Your saves: games missing on the server.

**Precondition.** The screen of drawing setup 6.10 is shown.

**Steps and expected results.**

1. Presses Use helper: The helper's page opens, with its three steps. Back leads here again. The screen is then "Use helper: the three steps".
2. When "Back from the helper: more games there?" is answered "yes": The main button is "Sync" again. The screen is then "Your saves".
3. When "Back from the helper: more games there?" is answered "no": The page stands as it was.
4. When "Does a save need a decision as well?" is answered "yes": Disko says "One save needs you. I'll show you on Home.".
5. When "Does a save need a decision as well?" is answered "no": Disko says "Your server needs these games.".
6. Presses Done: Home. The saves of those games sync once the server has the games.
7. Presses Back: Appearance. The screen is then "Appearance".

**TC-FLOW-SETUP-062.** Your saves: some synced, games missing on the server.

**Precondition.** The screen of drawing setup 6.11 is shown.

**Steps and expected results.**

1. Presses Use helper: The helper's page opens, with its three steps. Back leads here again. The screen is then "Use helper: the three steps".
2. When "Back from the helper: more games there?" is answered "yes": The main button is "Sync" again. The screen is then "Your saves".
3. When "Back from the helper: more games there?" is answered "no": The page stands as it was.
4. When "Does a save need a decision as well?" is answered "yes": Disko says "One save needs you. I'll show you on Home.".
5. When "Does a save need a decision as well?" is answered "no": Disko says "Your server needs these games.".
6. Presses Done: Home. The saves of those games sync once the server has the games.
7. Presses Back: Appearance. The screen is then "Appearance".

**TC-FLOW-SETUP-063.** The Unlock page.

**Precondition.** The screen of drawing setup Ua is shown.

**Steps and expected results.**

1. When "Is the code the one Android shows?" is answered "yes": Row 4 ticks itself.
2. When "Is the code the one Android shows?" is answered "no": Row 4 and the notification say so. The screen is then "The Unlock page: a wrong code".
3. Presses Open, on Enter the pairing code: Android's own page opens and PixelRelay waits for the code. Wireless debugging is tapped there, then "Pair device with pairing code", and the code is typed into the PixelRelay notification.
4. When "Every step done?" is answered "yes": Every row has its tick and the main button Done stands beside Back. The screen is then "The Unlock page: every row ticked".
5. When "Every step done?" is answered "not yet": Each row ticks by itself as Android reports it.
6. When "Every step done?" is answered "no Wi-Fi": Row 3 says "Turn Wi-Fi on" and has no button until it is on. The screen is then "The Unlock page: no Wi-Fi".
7. Presses Back: Your saves, as it was. The screen is then "Your saves: some are locked".

**TC-FLOW-SETUP-064.** The Unlock page: every row ticked.

**Precondition.** The screen of drawing setup Ub is shown.

**Steps and expected results.**

1. Presses Done: Back to where it was opened from. Your saves shows the unlocked emulators being looked at, then their marks. The screen is then "Your saves: syncing".
2. Presses B: Done is pressed with it. The screen is then "Your saves: syncing".

**TC-FLOW-SETUP-065.** The Unlock page: no Wi-Fi.

**Precondition.** The screen of drawing setup Uc is shown.

**Steps and expected results.**

1. When "Wi-Fi on?" is answered "yes": Row 3 says "Needs Wi-Fi" and has Open again. The screen is then "The Unlock page".
2. When "Wi-Fi on?" is answered "not yet": Row 3 says "Turn Wi-Fi on" and has no button.
3. Presses Back: Your saves, as it was. The screen is then "Your saves: some are locked".

**TC-FLOW-SETUP-066.** The Unlock page: what Unlock is used for.

**Precondition.** The screen of drawing setup Ud is shown.

**Steps and expected results.**

1. Presses Open, on Enter the pairing code: Android's own page for Wireless debugging opens. Nothing in the strip under the rows can be pressed.
2. Presses Back: Your saves, as it was. The screen is then "Your saves: some are locked".

**TC-FLOW-SETUP-067.** The Unlock page: a wrong code.

**Precondition.** The screen of drawing setup Ue is shown.

**Steps and expected results.**

1. Presses A on Open in row 4: Android's own page for Wireless debugging, where its next code is opened.
2. Presses Back: Your saves, as it was. The screen is then "Your saves: some are locked".
3. When "Is the right code typed now?" is answered "yes": Row 4 has its tick, and Done is there. The screen is then "The Unlock page: every row ticked".
4. When "Is the right code typed now?" is answered "not yet": The notification comes up again by itself with its field.

**TC-FLOW-SETUP-068.** The server page, opened from Settings.

**Precondition.** The screen of drawing setup 3.14 is shown.

**Steps and expected results.**

1. Presses Use another: The warning of Sign out comes up, with Cancel highlighted.
2. Presses Back: Settings, at "Server". Nothing is changed.
3. When "What is pressed in the warning?" is answered "Cancel, or B": The warning closes. The server stays connected.
4. When "What is pressed in the warning?" is answered "Sign out": The app forgets the server. Saves, games and earlier saves stay. The page shows the two ways to a server. The screen is then "The server page from Settings: not connected".

**TC-FLOW-SETUP-069.** The server page from Settings: not connected.

**Precondition.** The screen of drawing setup 3.15 is shown.

**Steps and expected results.**

1. Presses Type: The field for the address, with the keyboard. The screen is then "Server: typing the address".
2. Presses Set up: The two steps that are done on the PC. The screen is then "I need a server: the two steps".
3. Presses Back: The part of Settings the page was opened from, which says "Not connected".
4. When "Server found on the network?" is answered "yes": A row for it comes up with Connect, as in setup.
5. When "Server found on the network?" is answered "no": The strip says so. The two ways stay.
6. When "Code approved?" is answered "yes": The page shows the "Connected" row, with "Use another". The screen is then "The server page, opened from Settings".
7. When "Code approved?" is answered "refused, or run out": The row says so, with "Try again".

**TC-FLOW-SETUP-070.** PixelRelay Helper: start.

**Precondition.** The screen of drawing helper 1 is shown.

**Steps and expected results.**

1. Clicks the card Set up server: A page comes at once: the helper looks at the PC. The screen is then "PixelRelay Helper: looking at the PC".
2. Clicks the card Connect server: A server that is there is used.
3. When "Is a server connected already?" is answered "yes": It is looked for. The screen is then "PixelRelay Helper: looking for the connected server".
4. When "Is a server connected already?" is answered "no, but RomM is on this PC": Two cards: this PC, or another. The screen is then "PixelRelay Helper: connect server, RomM is on this PC".
5. When "Is a server connected already?" is answered "no, and none is on this PC": The two fields are empty. The screen is then "PixelRelay Helper: connect server".
6. When "Is a server connected already?" is answered "not known after a moment": The page says that it is looked for. The screen is then "PixelRelay Helper: connect server, looking on this PC".
7. Clicks the card Transfer games: The three ways games go. The screen is then "PixelRelay Helper: transfer games".
8. When "Is there a server for the games?" is answered "yes": The three ways. The screen is then "PixelRelay Helper: transfer games".
9. When "Is there a server for the games?" is answered "no": The page says that one is needed. The screen is then "PixelRelay Helper: transfer games, no server yet".
10. When "Is there a server for the games?" is answered "its RomM is older than 5.5": The page says which version is needed. The screen is then "PixelRelay Helper: a RomM the app cannot use".
11. When "Is there a server for the games?" is answered "it does not answer": The page says what is not reached. The screen is then "PixelRelay Helper: server not reached".
12. When "Is the job of a card done already?" is answered "a server on this PC is ready": The card Set up server has a green tick. The screen is then "PixelRelay Helper: start, a server on this PC is ready".
13. When "Is the job of a card done already?" is answered "a connected server answers": The card Connect server has a green tick. The screen is then "PixelRelay Helper: start, a connected server answers".
14. When "Is the job of a card done already?" is answered "neither": No card has a tick.
15. Presses Tab, then Space: Tab goes from one thing to the next, with a thin frame on it. Space presses it.

**TC-FLOW-SETUP-071.** PixelRelay Helper: looking at the PC.

**Precondition.** The screen of drawing helper 2 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The start page. No other page comes up there by itself. The screen is then "PixelRelay Helper: start".
2. When "What is on this PC?" is answered "no server": The page with the folder. The screen is then "PixelRelay Helper: where the server goes".
3. When "What is on this PC?" is answered "a server that runs": Its address, straight away. The screen is then "PixelRelay Helper: a server that was ready before".
4. When "What is on this PC?" is answered "one whose RomM is older than 5.5": The page says which version is needed. The screen is then "PixelRelay Helper: a RomM the app cannot use".
5. When "What is on this PC?" is answered "one that runs, with no account": The page for the account. The screen is then "PixelRelay Helper: the account".
6. When "What is on this PC?" is answered "a server that is stopped": The page with Start server. The screen is then "PixelRelay Helper: a server that is stopped".
7. When "What is on this PC?" is answered "a setup that was begun": It goes on at the step it was at. The screen is then "PixelRelay Helper: installing Docker".

**TC-FLOW-SETUP-072.** PixelRelay Helper: where the server goes.

**Precondition.** The screen of drawing helper 3 is shown.

**Steps and expected results.**

1. Clicks Browse: Windows' own window for choosing a folder opens.
2. Clicks Next, or presses Enter: The first page of the installation steps. The screen is then "PixelRelay Helper: installation steps, first page".
3. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".
4. When "Can the folder be used?" is answered "yes": A line says what happens to it, with the free room.
5. When "Can the folder be used?" is answered "no": One line says what is wrong, and Next is dim. The screen is then "PixelRelay Helper: a folder that does not fit".
6. When "Is a server there that does not run?" is answered "yes": The player is asked which one. The screen is then "PixelRelay Helper: a server is there already".
7. When "Is a server there that does not run?" is answered "no": It goes on.
8. When "Can this PC run it?" is answered "yes": It goes on.
9. When "Can this PC run it?" is answered "no": The page for a known problem says the one reason. The screen is then "PixelRelay Helper: a known problem".
10. When "Is Docker there, and virtualization on?" is answered "yes": The first page does not come. The second has Install. The screen is then "PixelRelay Helper: installation steps, second page".
11. When "Is Docker there, and virtualization on?" is answered "no": The first page. The screen is then "PixelRelay Helper: installation steps, first page".

**TC-FLOW-SETUP-073.** PixelRelay Helper: installation steps, first page.

**Precondition.** The screen of drawing helper 4 is shown.

**Steps and expected results.**

1. Clicks the tick box: Install lights up.
2. Clicks View: Docker's terms open in the browser.
3. Clicks Options: The two options. The screen is then "PixelRelay Helper: options".
4. Clicks Install, once it is lit: Windows asks for permission. The screen is then "PixelRelay Helper: permission required".
5. Clicks Back, or presses Esc: The page with the folder. The screen is then "PixelRelay Helper: where the server goes".
6. When "Is virtualization on already?" is answered "yes": Its row has a tick. The screen is then "PixelRelay Helper: virtualization is on already".
7. When "Is virtualization on already?" is answered "no": It is the first thing to do.
8. When "Is Docker on this PC already?" is answered "yes": Its row has a tick, and there are no terms to accept.
9. When "Is Docker on this PC already?" is answered "no": The tick box in its row is empty, and Install is dim.
10. When "Is Docker there, but closed?" is answered "yes": Install opens it first, and looks again before anything is written.
11. When "Is Docker there, but closed?" is answered "it finds a server": The player is asked which one. The screen is then "PixelRelay Helper: a server is there already".
12. When "Is Docker there, but closed?" is answered "it finds data of an earlier one": The player is asked what to do with it. The screen is then "PixelRelay Helper: data of an earlier server".

**TC-FLOW-SETUP-074.** PixelRelay Helper: virtualization is on already.

**Precondition.** The screen of drawing helper 5 is shown.

**Steps and expected results.**

1. Clicks the tick box: Install lights up.
2. Clicks Install, once it is lit: Docker is installed. The screen is then "PixelRelay Helper: installing Docker".
3. Clicks Back, or presses Esc: The page with the folder. The screen is then "PixelRelay Helper: where the server goes".

**TC-FLOW-SETUP-075.** PixelRelay Helper: installation steps, second page.

**Precondition.** The screen of drawing helper 6 is shown.

**Steps and expected results.**

1. Clicks Install, or presses Enter: RomM is set up. The screen is then "PixelRelay Helper: installing, second page".
2. Clicks Options: The two options. The screen is then "PixelRelay Helper: options".
3. Clicks Back, or presses Esc: The page with the folder. The screen is then "PixelRelay Helper: where the server goes".

**TC-FLOW-SETUP-076.** PixelRelay Helper: options.

**Precondition.** The screen of drawing helper 7 is shown.

**Steps and expected results.**

1. Clicks the row: Its switch changes, and its line says what holds now.
2. Clicks the row: Its switch changes, and its line says what holds now.
3. Clicks Back, or presses Esc: The page it was opened from. The switches stay as they are. The screen is then "PixelRelay Helper: installation steps, first page".

**TC-FLOW-SETUP-077.** PixelRelay Helper: permission required.

**Precondition.** The screen of drawing helper 8 is shown.

**Steps and expected results.**

1. Clicks Cancel: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
2. When "What does the player tell Windows?" is answered "yes": The steps of the first page begin. The screen is then "PixelRelay Helper: turning on virtualization".
3. When "What does the player tell Windows?" is answered "yes, but only after Cancel and Stop": Nothing is changed.
4. When "What does the player tell Windows?" is answered "no": The page "Permission denied". Nothing was changed. The screen is then "PixelRelay Helper: a known problem".

**TC-FLOW-SETUP-078.** PixelRelay Helper: turning on virtualization.

**Precondition.** The screen of drawing helper 9 is shown.

**Steps and expected results.**

1. Clicks Cancel, or closes the window: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
2. When "Is virtualization on in the PC itself?" is answered "yes": It goes on.
3. When "Is virtualization on in the PC itself?" is answered "no": The page says how to turn it on. The screen is then "PixelRelay Helper: virtualization is off".
4. When "Does Windows need a restart?" is answered "yes": The page for the restart. The screen is then "PixelRelay Helper: the restart".
5. When "Does Windows need a restart?" is answered "no": Docker is installed. The screen is then "PixelRelay Helper: installing Docker".
6. When "Did something go wrong?" is answered "a known problem": Its own heading, line and button. The screen is then "PixelRelay Helper: a known problem".
7. When "Did something go wrong?" is answered "anything else": The step is named, with the log. The screen is then "PixelRelay Helper: something went wrong".
8. When "Did something go wrong?" is answered "no": It goes on.

**TC-FLOW-SETUP-079.** PixelRelay Helper: installing Docker.

**Precondition.** The screen of drawing helper 10 is shown.

**Steps and expected results.**

1. Clicks Cancel, or closes the window: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
2. When "Does Docker wait for an answer?" is answered "yes": The page says what it may ask. The screen is then "PixelRelay Helper: Docker action required".
3. When "Does Docker wait for an answer?" is answered "no": It goes on.
4. When "Did something go wrong?" is answered "a known problem": Its own heading, line and button. The screen is then "PixelRelay Helper: a known problem".
5. When "Did something go wrong?" is answered "anything else": The step is named, with the log. The screen is then "PixelRelay Helper: something went wrong".
6. When "Did something go wrong?" is answered "no": It goes on.
7. When "Does Docker run?" is answered "yes": The second page comes and goes on by itself. The screen is then "PixelRelay Helper: installing, second page".
8. When "Does Docker run?" is answered "not yet": The ring at Docker turns.

**TC-FLOW-SETUP-080.** PixelRelay Helper: installing, second page.

**Precondition.** The screen of drawing helper 11 is shown.

**Steps and expected results.**

1. Clicks Cancel, or closes the window: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
2. When "Did something go wrong?" is answered "a known problem": Its own heading, line and button. The screen is then "PixelRelay Helper: a known problem".
3. When "Did something go wrong?" is answered "anything else": The step is named, with the log. The screen is then "PixelRelay Helper: something went wrong".
4. When "Did something go wrong?" is answered "no": It goes on.
5. When "Does RomM have an account?" is answered "not yet": RomM opens in the browser. The screen is then "PixelRelay Helper: the account".
6. When "Does RomM have an account?" is answered "yes": The page with the address. The screen is then "PixelRelay Helper: a new server is ready".

**TC-FLOW-SETUP-081.** PixelRelay Helper: the restart.

**Precondition.** The screen of drawing helper 12 is shown.

**Steps and expected results.**

1. Clicks Restart: The PC restarts. The helper does not open by itself.
2. Clicks Later: The window closes. Nothing is lost.
3. When "Opened again, was the PC restarted?" is answered "yes": Set up server goes on with Docker. The screen is then "PixelRelay Helper: installing Docker".
4. When "Opened again, was the PC restarted?" is answered "no, or only shut down": Set up server leads to this page again.

**TC-FLOW-SETUP-082.** PixelRelay Helper: the account.

**Precondition.** The screen of drawing helper 13 is shown.

**Steps and expected results.**

1. Clicks Open again: RomM opens in the browser once more.
2. Clicks Close: The window closes. Set up server leads back to this page.
3. When "Is the account made?" is answered "yes": It goes on by itself. The screen is then "PixelRelay Helper: a new server is ready".
4. When "Is the account made?" is answered "not yet": The page waits.

**TC-FLOW-SETUP-083.** PixelRelay Helper: a new server is ready.

**Precondition.** The screen of drawing helper 14 is shown.

**Steps and expected results.**

1. Clicks Copy: The address is copied, and the button says Copied.
2. Clicks Done: The path ends. The start page comes back, and Set up server has its tick. The screen is then "PixelRelay Helper: start, a server on this PC is ready".
3. Clicks Options: The two options, and the folder the server is in. The screen is then "PixelRelay Helper: options of a server that is ready".
4. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".
5. When "Is PixelRelay opened on the handheld?" is answered "yes": It finds the server by itself. The screen is then "Server: found".
6. When "Is PixelRelay opened on the handheld?" is answered "it waits at "I need a server"": It says "Server found", and Continue connects. The screen is then "I need a server: server found".
7. When "Is PixelRelay opened on the handheld?" is answered "not yet": The page stays as it is.
8. When "Can handhelds reach it?" is answered "yes": The page stays as it is.
9. When "Can handhelds reach it?" is answered "no": The page says what blocks them, with Allow. The screen is then "PixelRelay Helper: handhelds cannot reach it yet".
10. When "Can handhelds reach it?" is answered "they are not to": The address is for this PC only. The screen is then "PixelRelay Helper: ready, for this PC only".

**TC-FLOW-SETUP-084.** PixelRelay Helper: a server that is stopped.

**Precondition.** The screen of drawing helper 15 is shown.

**Steps and expected results.**

1. Clicks Start server, or presses Enter: Docker is opened and the server is started. The screen is then "PixelRelay Helper: starting, Docker".
2. Clicks Open folder: The folder opens in Windows.
3. Clicks Options: The two options, or one for a server somebody else set up. The screen is then "PixelRelay Helper: options".
4. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-085.** PixelRelay Helper: starting, Docker.

**Precondition.** The screen of drawing helper 16 is shown.

**Steps and expected results.**

1. Clicks Cancel, or closes the window: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
2. When "Does Docker answer?" is answered "yes": Its row has the tick, and RomM is started. The screen is then "PixelRelay Helper: starting, RomM".
3. When "Does Docker answer?" is answered "it waits for the player": The page says what it may ask. The screen is then "PixelRelay Helper: Docker action required".
4. When "Does Docker answer?" is answered "no": The page for a known problem. The screen is then "PixelRelay Helper: a known problem".

**TC-FLOW-SETUP-086.** PixelRelay Helper: starting, RomM.

**Precondition.** The screen of drawing helper 17 is shown.

**Steps and expected results.**

1. Clicks Cancel, or closes the window: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
2. When "Does RomM answer?" is answered "yes": Its row has the tick, and the address is looked up. The screen is then "PixelRelay Helper: starting, the address".
3. When "Does RomM answer?" is answered "no": The page for a known problem. The screen is then "PixelRelay Helper: a known problem".

**TC-FLOW-SETUP-087.** PixelRelay Helper: starting, the address.

**Precondition.** The screen of drawing helper 18 is shown.

**Steps and expected results.**

1. Clicks Cancel, or closes the window: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
2. When "Is there an account?" is answered "yes": The third tick, and then the page with the address. The screen is then "PixelRelay Helper: a server that was ready before".
3. When "Is there an account?" is answered "no": RomM opens in the browser. The screen is then "PixelRelay Helper: the account".
4. When "Is there an account?" is answered "its RomM is older than 5.5": The page says which version is needed. The screen is then "PixelRelay Helper: a RomM the app cannot use".

**TC-FLOW-SETUP-088.** PixelRelay Helper: stop the installation.

**Precondition.** The screen of drawing helper 19 is shown.

**Steps and expected results.**

1. Clicks Stop: The installation steps, where those that are done have their ticks. The screen is then "PixelRelay Helper: installation steps, first page".
2. Clicks Continue, or presses Enter: The installation goes on. The screen is then "PixelRelay Helper: installing Docker".

**TC-FLOW-SETUP-089.** PixelRelay Helper: a folder that does not fit.

**Precondition.** The screen of drawing helper 20 is shown.

**Steps and expected results.**

1. Clicks Browse: Windows' own window for choosing a folder opens. With one that fits, Next is lit. The screen is then "PixelRelay Helper: where the server goes".
2. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-090.** PixelRelay Helper: a server is there already.

**Precondition.** The screen of drawing helper 21 is shown.

**Steps and expected results.**

1. Clicks Select at Use existing server: Nothing in it is changed. The page with Start. The screen is then "PixelRelay Helper: a server that is stopped".
2. Clicks Select at Install new server: The setup goes on with a folder of its own. Both stay. The screen is then "PixelRelay Helper: installation steps, first page".
3. Clicks Back, or presses Esc: The page with the folder. The screen is then "PixelRelay Helper: where the server goes".

**TC-FLOW-SETUP-091.** PixelRelay Helper: data of an earlier server.

**Precondition.** The screen of drawing helper 22 is shown.

**Steps and expected results.**

1. Clicks Select at Install new server: The setup goes on with a folder of its own. The previous data is kept. The screen is then "PixelRelay Helper: installation steps, first page".
2. Clicks Browse at Use existing server: Windows' own window for choosing a folder opens. With the folder of that server, it is used as it is.
3. Clicks Back, or presses Esc: The page with the folder. The screen is then "PixelRelay Helper: where the server goes".

**TC-FLOW-SETUP-092.** PixelRelay Helper: virtualization is off.

**Precondition.** The screen of drawing helper 23 is shown.

**Steps and expected results.**

1. Clicks Restart: Windows asks for permission, and the PC restarts into its BIOS.
2. Clicks Back, or presses Esc: The installation steps. The screen is then "PixelRelay Helper: installation steps, first page".
3. When "Is it on afterward?" is answered "yes": Set up server goes on. The screen is then "PixelRelay Helper: installing Docker".
4. When "Is it on afterward?" is answered "no": The same page, and its heading is "Virtualization still disabled".

**TC-FLOW-SETUP-093.** PixelRelay Helper: Docker action required.

**Precondition.** The screen of drawing helper 24 is shown.

**Steps and expected results.**

1. Clicks Show Docker: Docker's window comes to the front.
2. Clicks Cancel: The question whether to stop here. The screen is then "PixelRelay Helper: stop the installation".
3. When "Does Docker run now?" is answered "yes": It goes on by itself with RomM. The screen is then "PixelRelay Helper: installing, second page".
4. When "Does Docker run now?" is answered "its window was closed": The page "Docker not running". The screen is then "PixelRelay Helper: a known problem".

**TC-FLOW-SETUP-094.** PixelRelay Helper: handhelds cannot reach it yet.

**Precondition.** The screen of drawing helper 25 is shown.

**Steps and expected results.**

1. Clicks Allow, or presses Enter: "Permission required" comes at once, and Windows asks. The screen is then "PixelRelay Helper: Allow, permission required".
2. Clicks Options: The two options. The screen is then "PixelRelay Helper: options".
3. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-095.** PixelRelay Helper: ready, for this PC only.

**Precondition.** The screen of drawing helper 26 is shown.

**Steps and expected results.**

1. Clicks Copy: The address is copied, and the button says Copied.
2. Clicks Done, or presses Enter: The path ends. The start page comes back, and Set up server has its tick. The screen is then "PixelRelay Helper: start, a server on this PC is ready".
3. Clicks Options: The two options, and the folder the server is in. The screen is then "PixelRelay Helper: options of a server that is ready".
4. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-096.** PixelRelay Helper: a known problem.

**Precondition.** The screen of drawing helper 27 is shown.

**Steps and expected results.**

1. Clicks Try again, or presses Enter: It goes on at the step where it stopped. The screen is then "PixelRelay Helper: installing Docker".
2. Clicks Details: The last lines of the log.
3. Clicks Back, or presses Esc: The installation steps. The screen is then "PixelRelay Helper: installation steps, first page".

**TC-FLOW-SETUP-097.** PixelRelay Helper: something went wrong.

**Precondition.** The screen of drawing helper 28 is shown.

**Steps and expected results.**

1. Clicks Try again, or presses Enter: It begins at the step that is named. The screen is then "PixelRelay Helper: installing Docker".
2. Clicks Copy: The lines are copied, without the name of the Windows user.
3. Clicks Open log: The whole log opens.
4. Clicks Back, or presses Esc: The installation steps. The screen is then "PixelRelay Helper: installation steps, first page".

**TC-FLOW-SETUP-098.** PixelRelay Helper: connect server, RomM is on this PC.

**Precondition.** The screen of drawing helper 29 is shown.

**Steps and expected results.**

1. Clicks the card This PC: Its address, with nothing typed. The screen is then "PixelRelay Helper: a server that was ready before".
2. Clicks the card NAS or another PC: The address and the games folder. The screen is then "PixelRelay Helper: connect server".
3. Clicks Back, or presses Esc: The start page, or the connected server. The screen is then "PixelRelay Helper: start".
4. When "Does the server on this PC run?" is answered "yes": "Server ready". The screen is then "PixelRelay Helper: a server that was ready before".
5. When "Does the server on this PC run?" is answered "no": "Server stopped", with one press to start it. The screen is then "PixelRelay Helper: a server that is stopped".
6. When "Does the server on this PC run?" is answered "its RomM is older than 5.5": The page says which version is needed. The screen is then "PixelRelay Helper: a RomM the app cannot use".

**TC-FLOW-SETUP-099.** PixelRelay Helper: connect server, looking on this PC.

**Precondition.** The screen of drawing helper 30 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The start page. The looking ends. The screen is then "PixelRelay Helper: start".
2. When "Is RomM on this PC?" is answered "yes": Two cards: this PC, or another. The screen is then "PixelRelay Helper: connect server, RomM is on this PC".
3. When "Is RomM on this PC?" is answered "no": The two fields. The screen is then "PixelRelay Helper: connect server".
4. When "Is RomM on this PC?" is answered "not known yet": The ring goes on turning.

**TC-FLOW-SETUP-100.** PixelRelay Helper: connect server.

**Precondition.** The screen of drawing helper 31 is shown.

**Steps and expected results.**

1. Clicks Check, or leaves the field: The helper asks at that address.
2. Clicks Browse: Windows' own window for choosing a folder.
3. Clicks RomM guide: RomM's own guide opens in the browser.
4. Clicks Back, or presses Esc: The two cards when RomM is on this PC, else the start page. The screen is then "PixelRelay Helper: start".
5. When "Is it a RomM server that can be used?" is answered "yes": A green tick, with its version.
6. When "Is it a RomM server that can be used?" is answered "nothing answers": One line under the field. The screen is then "PixelRelay Helper: connect server, not reached".
7. When "Is it a RomM server that can be used?" is answered "no account, too old, or a certificate": One line names the one reason, as in "RomM 5.5 or newer required". Connect stays dim.
8. When "Is the folder this server's library?" is answered "yes": A green tick, with the free room. The screen is then "PixelRelay Helper: connect server, both are right".
9. When "Is the folder this server's library?" is answered "no": One line under the field says what it is. The screen is then "PixelRelay Helper: connect server, another folder".
10. When "Is the folder this server's library?" is answered "it cannot be written in": The line says "No write access".

**TC-FLOW-SETUP-101.** PixelRelay Helper: connect server, both are right.

**Precondition.** The screen of drawing helper 32 is shown.

**Steps and expected results.**

1. Clicks Connect, or presses Enter: The server is connected and remembered. The screen is then "PixelRelay Helper: server connected".
2. Clicks Back, or presses Esc: The two cards when RomM is on this PC, else the start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-102.** PixelRelay Helper: connect server, not reached.

**Precondition.** The screen of drawing helper 33 is shown.

**Steps and expected results.**

1. Changes the address and clicks Check: The helper asks again. The screen is then "PixelRelay Helper: connect server".
2. Clicks Back, or presses Esc: The two cards when RomM is on this PC, else the start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-103.** PixelRelay Helper: connect server, another folder.

**Precondition.** The screen of drawing helper 34 is shown.

**Steps and expected results.**

1. Clicks Browse: Another folder can be chosen. The screen is then "PixelRelay Helper: connect server".
2. Clicks Back, or presses Esc: The two cards when RomM is on this PC, else the start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-104.** PixelRelay Helper: server connected.

**Precondition.** The screen of drawing helper 35 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and Connect server has its tick. The screen is then "PixelRelay Helper: start, a connected server answers".
2. Clicks Other server: The two cards when RomM is on this PC, else the two fields with the address of today. The screen is then "PixelRelay Helper: connect server".
3. When "Is RomM on this PC as well?" is answered "yes": "Other server" leads to the two cards. The screen is then "PixelRelay Helper: connect server, RomM is on this PC".
4. When "Is RomM on this PC as well?" is answered "no": It leads to the two fields. The screen is then "PixelRelay Helper: connect server".
5. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-105.** PixelRelay Helper: looking for the connected server.

**Precondition.** The screen of drawing helper 36 is shown.

**Steps and expected results.**

1. When "Do the address and the folder answer?" is answered "both": "Server connected", with the server and its games folder. The screen is then "PixelRelay Helper: server connected".
2. When "Do the address and the folder answer?" is answered "one of them, or neither": The page says what is not reached. The screen is then "PixelRelay Helper: server not reached".
3. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-106.** PixelRelay Helper: server not reached.

**Precondition.** The screen of drawing helper 37 is shown.

**Steps and expected results.**

1. Clicks Try again, or presses Enter: The helper asks again.
2. When "Do the address and the folder answer?" is answered "both": It goes on where it was to go. The screen is then "PixelRelay Helper: server connected".
3. When "Do the address and the folder answer?" is answered "one of them": That one has a green tick and "Reached".
4. When "Do the address and the folder answer?" is answered "neither": The page stays as it is.
5. Clicks Other server: The two cards when RomM is on this PC, else the two fields with the address of today. The screen is then "PixelRelay Helper: connect server".
6. When "Is RomM on this PC as well?" is answered "yes": "Other server" leads to the two cards. The screen is then "PixelRelay Helper: connect server, RomM is on this PC".
7. When "Is RomM on this PC as well?" is answered "no": It leads to the two fields. The screen is then "PixelRelay Helper: connect server".
8. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-107.** PixelRelay Helper: transfer games.

**Precondition.** The screen of drawing helper 38 is shown.

**Steps and expected results.**

1. Clicks the card Add to server: Where the games are. The screen is then "PixelRelay Helper: add to server, the source".
2. Clicks the card Sync with handheld: Which handheld. The screen is then "PixelRelay Helper: cable or Wi-Fi".
3. Clicks the card Organize game folders: Where the games are, for a folder of the player's own. The screen is then "PixelRelay Helper: organize game folders, the source".
4. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-108.** PixelRelay Helper: organize game folders, the source.

**Precondition.** The screen of drawing helper 93 is shown.

**Steps and expected results.**

1. Clicks the card This PC: Windows' own window, and then once more for the folder the games go to. The screen is then "PixelRelay Helper: searching".
2. Clicks the card NAS or network: Windows' own window, at the network, and then once more for the folder the games go to. The screen is then "PixelRelay Helper: searching".
3. Clicks the card USB drive: The page of the USB drive alone. The screen is then "PixelRelay Helper: USB drive, none there yet".
4. Clicks Back, or presses Esc: The three tasks. The screen is then "PixelRelay Helper: transfer games".
5. When "Is a destination chosen?" is answered "yes": The source is looked through, and the bar names the folder where the server stands on the other way. The screen is then "PixelRelay Helper: searching".
6. When "Is a destination chosen?" is answered "no, the window was closed": The three cards are there as before, and nothing is kept.
7. When "Can the folder be used?" is answered "yes": The search begins. The screen is then "PixelRelay Helper: searching".
8. When "Can the folder be used?" is answered "no": One line says why: "Entire drive not supported", "No write access", or "Folder is the destination" for a source that lies in it or holds it.

**TC-FLOW-SETUP-109.** PixelRelay Helper: transfer games, no server yet.

**Precondition.** The screen of drawing helper 39 is shown.

**Steps and expected results.**

1. Clicks the card Set up server: The helper looks at the PC. The screen is then "PixelRelay Helper: looking at the PC".
2. Clicks the card Connect server: The address and the games folder, since no RomM is on this PC. The screen is then "PixelRelay Helper: connect server".
3. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-110.** PixelRelay Helper: add to server, the source.

**Precondition.** The screen of drawing helper 40 is shown.

**Steps and expected results.**

1. Clicks the card This PC: Windows' own window. What is chosen is looked through. The screen is then "PixelRelay Helper: searching".
2. Clicks the card NAS or network: Windows' own window, at the network. The screen is then "PixelRelay Helper: searching".
3. Clicks the card USB drive: The page of the USB drive alone. The screen is then "PixelRelay Helper: USB drive, none there yet".
4. Clicks Back, or presses Esc: The three tasks. The screen is then "PixelRelay Helper: transfer games".
5. When "Is a folder chosen in Windows' window?" is answered "yes": It is looked through. The screen is then "PixelRelay Helper: searching".
6. When "Is a folder chosen in Windows' window?" is answered "no, the window was closed": The three cards are there as before.
7. When "Can the folder be used?" is answered "yes": It is looked through. The screen is then "PixelRelay Helper: searching".
8. When "Can the folder be used?" is answered "no": One line says why.
9. When "Is a USB drive there already?" is answered "yes": Its card says how many. The screen is then "PixelRelay Helper: add to server, a USB drive is there".
10. When "Is a USB drive there already?" is answered "no": It says "Not connected".

**TC-FLOW-SETUP-111.** PixelRelay Helper: add to server, a USB drive is there.

**Precondition.** The screen of drawing helper 41 is shown.

**Steps and expected results.**

1. Clicks the card This PC: Windows' own window. What is chosen is looked through. The screen is then "PixelRelay Helper: searching".
2. Clicks the card NAS or network: Windows' own window, at the network. The screen is then "PixelRelay Helper: searching".
3. Clicks the card USB drive: Its list. The screen is then "PixelRelay Helper: USB drive, which drive".
4. Clicks Back, or presses Esc: The three tasks. The screen is then "PixelRelay Helper: transfer games".

**TC-FLOW-SETUP-112.** PixelRelay Helper: USB drive, none there yet.

**Precondition.** The screen of drawing helper 42 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The three cards. The screen is then "PixelRelay Helper: add to server, the source".
2. When "Is a drive plugged in?" is answered "yes": Its row comes by itself. The screen is then "PixelRelay Helper: USB drive, which drive".
3. When "Is a drive plugged in?" is answered "not yet": The page stays as it is.

**TC-FLOW-SETUP-113.** PixelRelay Helper: USB drive, which drive.

**Precondition.** The screen of drawing helper 43 is shown.

**Steps and expected results.**

1. Clicks Browse at the drive: Windows' own window, at that drive. The screen is then "PixelRelay Helper: searching".
2. Clicks Back, or presses Esc: The three cards. The screen is then "PixelRelay Helper: add to server, the source".
3. When "Can the folder be used?" is answered "yes": It is looked through. The screen is then "PixelRelay Helper: searching".
4. When "Can the folder be used?" is answered "no": One line says why.
5. When "Was the last drive taken out?" is answered "yes": The page says again what to do. The screen is then "PixelRelay Helper: USB drive, none there yet".
6. When "Was the last drive taken out?" is answered "no": The list stays.

**TC-FLOW-SETUP-114.** PixelRelay Helper: searching.

**Precondition.** The screen of drawing helper 44 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The choice of the source. The searching ends. The screen is then "PixelRelay Helper: add to server, the source".
2. When "Is every file looked at?" is answered "yes": The games are compared with the server's. The screen is then "PixelRelay Helper: comparing with the server".
3. When "Is every file looked at?" is answered "not yet": The number of files grows.

**TC-FLOW-SETUP-115.** PixelRelay Helper: comparing with the server.

**Precondition.** The screen of drawing helper 92 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The choice of the source. The comparing ends. The screen is then "PixelRelay Helper: add to server, the source".
2. When "What was found?" is answered "games": They stand there by console. The screen is then "PixelRelay Helper: what was found".
3. When "What was found?" is answered "some, and others are there already": The new ones, with how many are there already. The screen is then "PixelRelay Helper: what was found, the second time".
4. When "What was found?" is answered "every game is there already": One line says how many are there already. The screen is then "PixelRelay Helper: nothing to copy".
5. When "What was found?" is answered "no games": The line says "No games in folder".

**TC-FLOW-SETUP-116.** PixelRelay Helper: what was found.

**Precondition.** The screen of drawing helper 45 is shown.

**Steps and expected results.**

1. Clicks Show at the folders: The folders to check. The screen is then "PixelRelay Helper: folders to check".
2. Clicks Show at the files: The files that are not included. The screen is then "PixelRelay Helper: files not included".
3. Clicks Add folder: Another folder is looked through as well, and the numbers grow. The screen is then "PixelRelay Helper: searching".
4. Clicks Copy, or presses Enter: The games are copied. The files in the player's folder stay. The screen is then "PixelRelay Helper: games go to the server".
5. Clicks Move: It asks first. The screen is then "PixelRelay Helper: move asks first".
6. Clicks Back, or presses Esc: The choice of the source. Nothing was copied. The screen is then "PixelRelay Helper: add to server, the source".
7. When "Room for the games?" is answered "yes": Copy is lit.
8. When "Room for the games?" is answered "no": The server's part says how little is free. The screen is then "PixelRelay Helper: not enough storage".
9. When "May they be moved?" is answered "both folders on drives of this PC": Move stands beside Copy.
10. When "May they be moved?" is answered "network, OneDrive, or a server elsewhere": Copy stands alone.

**TC-FLOW-SETUP-117.** PixelRelay Helper: what was found, the second time.

**Precondition.** The screen of drawing helper 46 is shown.

**Steps and expected results.**

1. Clicks Copy, or presses Enter: Only the new games are copied. The screen is then "PixelRelay Helper: games go to the server".
2. Clicks Move: It asks first. The screen is then "PixelRelay Helper: move asks first".
3. Clicks Add folder: Another folder is looked through as well, and the numbers grow. The screen is then "PixelRelay Helper: searching".
4. Clicks Back, or presses Esc: The choice of the source. Nothing was copied. The screen is then "PixelRelay Helper: add to server, the source".

**TC-FLOW-SETUP-118.** PixelRelay Helper: move asks first.

**Precondition.** The screen of drawing helper 47 is shown.

**Steps and expected results.**

1. Clicks Move. Enter does not press it: The games are copied and compared, and each is then deleted in its old folder. The screen is then "PixelRelay Helper: games go to the server".
2. Clicks Cancel, or presses Esc: What was found. Nothing was copied or deleted. The screen is then "PixelRelay Helper: what was found".
3. When "Is the copy the same as the game?" is answered "yes": The game leaves its old folder.
4. When "Is the copy the same as the game?" is answered "no, or it cannot be compared": The game stays, with its reason.

**TC-FLOW-SETUP-119.** PixelRelay Helper: games go to the server.

**Precondition.** The screen of drawing helper 48 is shown.

**Steps and expected results.**

1. Clicks Stop: Disko stands still. What arrived whole stays. The screen is then "PixelRelay Helper: stopped".
2. When "Is every game there?" is answered "yes, copied": Disko has arrived. The screen is then "PixelRelay Helper: copied".
3. When "Is every game there?" is answered "yes, moved": Disko has arrived. The screen is then "PixelRelay Helper: moved".
4. When "Is every game there?" is answered "all but some": The count has both numbers, and each game has its reason behind Show. The screen is then "PixelRelay Helper: copied".
5. When "Is every game there?" is answered "not yet": He goes on along the line, and each console gets its color with its first game.
6. When "Is a folder or a drive gone?" is answered "yes": It stops, and "Not found" stands on that side. The screen is then "PixelRelay Helper: stopped".
7. When "Is a folder or a drive gone?" is answered "no": It goes on.

**TC-FLOW-SETUP-120.** PixelRelay Helper: copied.

**Precondition.** The screen of drawing helper 49 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and the window stays open. The screen is then "PixelRelay Helper: start".
2. Clicks Add more: The choice of the source. The screen is then "PixelRelay Helper: add to server, the source".
3. Clicks Show at the folders: The folders to check. The screen is then "PixelRelay Helper: folders to check".
4. Clicks Show at the files: The files that are not included. The screen is then "PixelRelay Helper: files not included".

**TC-FLOW-SETUP-121.** PixelRelay Helper: moved.

**Precondition.** The screen of drawing helper 50 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and the window stays open. The screen is then "PixelRelay Helper: start".
2. Clicks Add more: The choice of the source. The screen is then "PixelRelay Helper: add to server, the source".
3. Clicks Show at the folders: The folders to check. The screen is then "PixelRelay Helper: folders to check".
4. Clicks Show at the files: The files that are not included. The screen is then "PixelRelay Helper: files not included".

**TC-FLOW-SETUP-122.** PixelRelay Helper: not enough storage.

**Precondition.** The screen of drawing helper 51 is shown.

**Steps and expected results.**

1. Clicks Add folder: Another folder is looked through as well, and the numbers grow. The screen is then "PixelRelay Helper: searching".
2. Clicks Back, or presses Esc: The choice of the source. Nothing was copied. The screen is then "PixelRelay Helper: add to server, the source".
3. When "Are both folders on the same drive?" is answered "yes": Move is lit when the largest game fits. The screen is then "PixelRelay Helper: move asks first".
4. When "Are both folders on the same drive?" is answered "no": Copy and Move are dim.

**TC-FLOW-SETUP-123.** PixelRelay Helper: nothing to copy.

**Precondition.** The screen of drawing helper 52 is shown.

**Steps and expected results.**

1. Clicks Add folder: Another folder is looked through as well, and the numbers grow. The screen is then "PixelRelay Helper: searching".
2. Clicks Back, or presses Esc: The choice of the source. The screen is then "PixelRelay Helper: add to server, the source".

**TC-FLOW-SETUP-124.** PixelRelay Helper: folders to check.

**Precondition.** The screen of drawing helper 53 is shown.

**Steps and expected results.**

1. Clicks Console and picks one: One answer is for the whole folder, and its games are counted.
2. Clicks Back, or presses Esc: The page from which Show was pressed. The screen is then "PixelRelay Helper: what was found".
3. When "Was a console picked?" is answered "yes": Back compares the games with the server's once more. The screen is then "PixelRelay Helper: comparing with the server".
4. When "Was a console picked?" is answered "no": Nothing is compared again.

**TC-FLOW-SETUP-125.** PixelRelay Helper: files not included.

**Precondition.** The screen of drawing helper 54 is shown.

**Steps and expected results.**

1. Clicks Open folder at a file: Its folder opens in Windows, with the file selected. The list stays.
2. Clicks Back, or presses Esc: The page from which Show was pressed. The screen is then "PixelRelay Helper: what was found".
3. When "Is the folder there?" is answered "yes": It opens. With the file gone, the folder alone.
4. When "Is the folder there?" is answered "no": The row says "Folder not found" in the place of its reason.

**TC-FLOW-SETUP-126.** PixelRelay Helper: stopped.

**Precondition.** The screen of drawing helper 55 is shown.

**Steps and expected results.**

1. Clicks Copy, or presses Enter: It goes on with what is left. The screen is then "PixelRelay Helper: games go to the server".
2. Clicks Back, or presses Esc: The choice of the source. The games that arrived stay. The screen is then "PixelRelay Helper: add to server, the source".

**TC-FLOW-SETUP-127.** PixelRelay Helper: cable or Wi-Fi.

**Precondition.** The screen of drawing helper 56 is shown.

**Steps and expected results.**

1. Clicks the card USB cable: The page of the cable alone. The screen is then "PixelRelay Helper: cable, no handheld yet".
2. Clicks the card Wi-Fi: The search begins. Windows may ask about the network. The screen is then "PixelRelay Helper: Wi-Fi, searching".
3. Clicks Back, or presses Esc: The three tasks. The screen is then "PixelRelay Helper: transfer games".
4. When "Is a handheld on the cable already?" is answered "yes": The first card says how many. The screen is then "PixelRelay Helper: cable or Wi-Fi, handhelds on the cable".
5. When "Is a handheld on the cable already?" is answered "no": It says "Not connected".
6. When "Is the server on this PC?" is answered "yes": Both ways can be taken.
7. When "Is the server on this PC?" is answered "no": The card Wi-Fi is paler. The screen is then "PixelRelay Helper: cable or Wi-Fi, the server on another device".

**TC-FLOW-SETUP-128.** PixelRelay Helper: cable or Wi-Fi, handhelds on the cable.

**Precondition.** The screen of drawing helper 57 is shown.

**Steps and expected results.**

1. Clicks the card USB cable: Their list. The screen is then "PixelRelay Helper: cable, which handheld".
2. Clicks the card Wi-Fi: The search begins. Windows may ask about the network. The screen is then "PixelRelay Helper: Wi-Fi, searching".
3. Clicks Back, or presses Esc: The three tasks. The screen is then "PixelRelay Helper: transfer games".

**TC-FLOW-SETUP-129.** PixelRelay Helper: cable or Wi-Fi, the server on another device.

**Precondition.** The screen of drawing helper 58 is shown.

**Steps and expected results.**

1. Clicks the card USB cable: The page of the cable alone. The screen is then "PixelRelay Helper: cable, no handheld yet".
2. Clicks the paler card: Nothing.
3. Clicks Back, or presses Esc: The three tasks. The screen is then "PixelRelay Helper: transfer games".

**TC-FLOW-SETUP-130.** PixelRelay Helper: cable, no handheld yet.

**Precondition.** The screen of drawing helper 59 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".
2. When "Is a handheld set to File transfer?" is answered "yes, connected and unlocked": Its row comes by itself. The screen is then "PixelRelay Helper: cable, which handheld".
3. When "Is a handheld set to File transfer?" is answered "not yet": The page stays as it is.

**TC-FLOW-SETUP-131.** PixelRelay Helper: cable, which handheld.

**Precondition.** The screen of drawing helper 60 is shown.

**Steps and expected results.**

1. Clicks Select at the handheld: Its games folder. The screen is then "PixelRelay Helper: its games folder".
2. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".
3. When "Is one more connected?" is answered "yes": It gets a row by itself. From the fourth on there is a scroll bar. The screen is then "PixelRelay Helper: cable, more than three".
4. When "Is one more connected?" is answered "no": The list stays as it is.
5. When "Has it a games folder?" is answered "yes": It stands on top. The screen is then "PixelRelay Helper: its games folder".
6. When "Has it a games folder?" is answered "no": A new one is offered for each storage. The screen is then "PixelRelay Helper: a handheld with no games".
7. When "Was the last one disconnected?" is answered "yes": The page says again where to press. The screen is then "PixelRelay Helper: cable, no handheld yet".
8. When "Was the last one disconnected?" is answered "no": The list stays.

**TC-FLOW-SETUP-132.** PixelRelay Helper: cable, more than three.

**Precondition.** The screen of drawing helper 61 is shown.

**Steps and expected results.**

1. Clicks Select at the handheld: Its games folder. The screen is then "PixelRelay Helper: its games folder".
2. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".

**TC-FLOW-SETUP-133.** PixelRelay Helper: Wi-Fi, searching.

**Precondition.** The screen of drawing helper 62 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".
2. When "Has the handheld called?" is answered "yes": Its row stands there. The screen is then "PixelRelay Helper: Wi-Fi, the handheld is there".
3. When "Has the handheld called?" is answered "not yet": The ring goes on turning.
4. When "May the helper use the network?" is answered "yes": The handheld can call.
5. When "May the helper use the network?" is answered "Windows is asking just now": The page says "Waiting for permission". The screen is then "PixelRelay Helper: Wi-Fi, while Windows asks".
6. When "May the helper use the network?" is answered "Windows was told no": The page says where to allow it. The screen is then "PixelRelay Helper: Wi-Fi, blocked by Windows".
7. When "May the helper use the network?" is answered "another program has the port": The page says so. The screen is then "PixelRelay Helper: Wi-Fi, the port in use".

**TC-FLOW-SETUP-134.** PixelRelay Helper: Wi-Fi, the handheld is there.

**Precondition.** The screen of drawing helper 63 is shown.

**Steps and expected results.**

1. Clicks Select at the handheld: No folder is asked for. The two are compared. The screen is then "PixelRelay Helper: comparing".
2. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".

**TC-FLOW-SETUP-135.** PixelRelay Helper: Wi-Fi, blocked by Windows.

**Precondition.** The screen of drawing helper 64 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".
2. When "Is the helper allowed in the firewall now?" is answered "yes": The search goes on. The screen is then "PixelRelay Helper: Wi-Fi, searching".
3. When "Is the helper allowed in the firewall now?" is answered "no": The page stays as it is.

**TC-FLOW-SETUP-136.** PixelRelay Helper: Wi-Fi, while Windows asks.

**Precondition.** The screen of drawing helper 89 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".
2. When "What does the player tell Windows?" is answered "yes": The search goes on. The screen is then "PixelRelay Helper: Wi-Fi, searching".
3. When "What does the player tell Windows?" is answered "no": The page says where to allow it. The screen is then "PixelRelay Helper: Wi-Fi, blocked by Windows".

**TC-FLOW-SETUP-137.** PixelRelay Helper: Wi-Fi, the port in use.

**Precondition.** The screen of drawing helper 65 is shown.

**Steps and expected results.**

1. Clicks Try again: The helper asks for the port once more. The screen is then "PixelRelay Helper: Wi-Fi, searching".
2. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".

**TC-FLOW-SETUP-138.** PixelRelay Helper: its games folder.

**Precondition.** The screen of drawing helper 66 is shown.

**Steps and expected results.**

1. Clicks Select: The handheld and the server are compared. The screen is then "PixelRelay Helper: comparing".
2. Clicks Browse: Windows' own window, at the handheld. The screen is then "PixelRelay Helper: comparing".
3. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: cable, which handheld".

**TC-FLOW-SETUP-139.** PixelRelay Helper: a handheld with no games.

**Precondition.** The screen of drawing helper 67 is shown.

**Steps and expected results.**

1. Clicks Select at SD card: The two are compared. The folder is made with the first game. The screen is then "PixelRelay Helper: comparing".
2. Clicks Select at Internal storage: The two are compared. The folder is made on the internal storage, with the first game. The screen is then "PixelRelay Helper: comparing".
3. Clicks Browse: Windows' own window, at the handheld. The screen is then "PixelRelay Helper: comparing".
4. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: cable, which handheld".

**TC-FLOW-SETUP-140.** PixelRelay Helper: comparing.

**Precondition.** The screen of drawing helper 68 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: Which handheld. The comparing ends. The screen is then "PixelRelay Helper: cable, which handheld".
2. When "Done?" is answered "yes": Three rows say what is missing where. The screen is then "PixelRelay Helper: what is missing where".
3. When "Done?" is answered "not yet": The count goes on.

**TC-FLOW-SETUP-141.** PixelRelay Helper: what is missing where.

**Precondition.** The screen of drawing helper 69 is shown.

**Steps and expected results.**

1. Clicks Upload, or presses Enter: The games the server lacks go to it. The screen is then "PixelRelay Helper: upload".
2. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
3. Clicks Show: The files that are not included. The screen is then "PixelRelay Helper: files not included".
4. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: cable, which handheld".
5. When "Games of several files, over Wi-Fi?" is answered "yes": The row says how many more there are, with "Use cable". The screen is then "PixelRelay Helper: what is missing where, over Wi-Fi".
6. When "Games of several files, over Wi-Fi?" is answered "no": The row has one number.
7. When "Does every game fit on the server?" is answered "yes": Upload is lit.
8. When "Does every game fit on the server?" is answered "no": The row says "Not enough storage", and Upload is dim. The screen is then "PixelRelay Helper: the games do not fit on the server".
9. When "Is the handheld still there?" is answered "yes": The buttons are lit.
10. When "Is the handheld still there?" is answered "no, over Wi-Fi": The foot says where to press on it. The screen is then "PixelRelay Helper: the handheld on Wi-Fi has gone".
11. When "Is the handheld still there?" is answered "no, by cable": Under its name stands "Not connected", and the buttons are dim.

**TC-FLOW-SETUP-142.** PixelRelay Helper: the games do not fit on the server.

**Precondition.** The screen of drawing helper 70 is shown.

**Steps and expected results.**

1. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
2. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".
3. When "Is there room on the server now?" is answered "yes": Upload is lit. The screen is then "PixelRelay Helper: what is missing where".
4. When "Is there room on the server now?" is answered "no": The page stays as it is.

**TC-FLOW-SETUP-143.** PixelRelay Helper: the handheld on Wi-Fi has gone.

**Precondition.** The screen of drawing helper 71 is shown.

**Steps and expected results.**

1. Clicks Show: The files that are not included. The screen is then "PixelRelay Helper: files not included".
2. Clicks Back, or presses Esc: The two ways, cable and Wi-Fi. The screen is then "PixelRelay Helper: cable or Wi-Fi".
3. When "Is "Use helper" open on it again?" is answered "yes": The buttons are lit again. The screen is then "PixelRelay Helper: what is missing where".
4. When "Is "Use helper" open on it again?" is answered "not yet": The page stays as it is.

**TC-FLOW-SETUP-144.** PixelRelay Helper: upload.

**Precondition.** The screen of drawing helper 72 is shown.

**Steps and expected results.**

1. Clicks Stop: Disko stands still. What arrived whole stays.
2. When "Is every game there?" is answered "yes, by cable": The three rows, with new numbers. The screen is then "PixelRelay Helper: uploaded".
3. When "Is every game there?" is answered "yes, over Wi-Fi": The three rows, with new numbers, and "Wi-Fi" under the handheld. The screen is then "PixelRelay Helper: uploaded, over Wi-Fi".
4. When "Is every game there?" is answered "all but some, over Wi-Fi": The three rows, with "305 of 308 copied" at the bar. The screen is then "PixelRelay Helper: some games were not copied".
5. When "Is every game there?" is answered "all but some, by cable": The three rows, with both numbers at the bar. Show has each reason. The screen is then "PixelRelay Helper: uploaded".
6. When "Is every game there?" is answered "not yet": Disko goes on along the line.
7. When "Was the cable pulled out?" is answered "yes": It stops. What arrived whole stays. The screen is then "PixelRelay Helper: cable pulled out".
8. When "Was the cable pulled out?" is answered "no": It goes on.

**TC-FLOW-SETUP-145.** PixelRelay Helper: uploaded.

**Precondition.** The screen of drawing helper 73 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and the window stays open. The screen is then "PixelRelay Helper: start".
2. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
3. Clicks Show: The files that are not included. The screen is then "PixelRelay Helper: files not included".
4. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: cable, which handheld".

**TC-FLOW-SETUP-146.** PixelRelay Helper: uploaded, over Wi-Fi.

**Precondition.** The screen of drawing helper 74 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and the helper goes on listening. The screen is then "PixelRelay Helper: start".
2. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
3. Clicks Show: The files that are not included. The screen is then "PixelRelay Helper: files not included".
4. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: cable, which handheld".

**TC-FLOW-SETUP-147.** PixelRelay Helper: download, which consoles.

**Precondition.** The screen of drawing helper 75 is shown.

**Steps and expected results.**

1. Clicks a console: Its tick goes or comes, and the count with it.
2. Clicks Select all: Every console is ticked.
3. Clicks Download, or presses Enter: The games of the ticked consoles go to the handheld, each into its console's folder. The screen is then "PixelRelay Helper: download".
4. Clicks Back, or presses Esc: The three rows. Nothing was copied. The screen is then "PixelRelay Helper: what is missing where".
5. When "Is a console ticked, and does it fit?" is answered "yes": Download is lit.
6. When "Is a console ticked, and does it fit?" is answered "none is ticked": Download is dim.
7. When "Is a console ticked, and does it fit?" is answered "it does not fit": The handheld's part says how little is free, and Download is dim until a tick is taken off. The screen is then "PixelRelay Helper: download, more is ticked than fits".

**TC-FLOW-SETUP-148.** PixelRelay Helper: download, more is ticked than fits.

**Precondition.** The screen of drawing helper 76 is shown.

**Steps and expected results.**

1. Clicks a console: Its tick goes, and the count with it.
2. When "Does the rest fit?" is answered "yes": Download is lit. The screen is then "PixelRelay Helper: download, which consoles".
3. When "Does the rest fit?" is answered "no": Download stays dim.
4. Clicks Back, or presses Esc: The three rows. Nothing was copied. The screen is then "PixelRelay Helper: what is missing where".

**TC-FLOW-SETUP-149.** PixelRelay Helper: download.

**Precondition.** The screen of drawing helper 77 is shown.

**Steps and expected results.**

1. Clicks Stop: Disko stands still. What arrived whole stays.
2. When "Is every game there?" is answered "yes, by cable": The three rows, with new numbers. The screen is then "PixelRelay Helper: downloaded, by cable".
3. When "Is every game there?" is answered "yes, over Wi-Fi": The three rows, with new numbers, and "Wi-Fi" under the handheld. The screen is then "PixelRelay Helper: downloaded, over Wi-Fi".
4. When "Is every game there?" is answered "all but some, over Wi-Fi": The three rows, with "305 of 308 copied" at the bar. The screen is then "PixelRelay Helper: some games were not copied".
5. When "Is every game there?" is answered "all but some, by cable": The three rows, with both numbers at the bar. Show has each reason. The screen is then "PixelRelay Helper: downloaded, by cable".
6. When "Is every game there?" is answered "not yet": Disko goes on, from the right to the left.
7. When "Was the cable pulled out?" is answered "yes": It stops. What arrived whole stays. The screen is then "PixelRelay Helper: cable pulled out".
8. When "Was the cable pulled out?" is answered "no": It goes on.

**TC-FLOW-SETUP-150.** PixelRelay Helper: downloaded, by cable.

**Precondition.** The screen of drawing helper 78 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and the window stays open. The screen is then "PixelRelay Helper: start".
2. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
3. Clicks Show: The files that are not included. The screen is then "PixelRelay Helper: files not included".
4. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: cable, which handheld".

**TC-FLOW-SETUP-151.** PixelRelay Helper: downloaded, over Wi-Fi.

**Precondition.** The screen of drawing helper 79 is shown.

**Steps and expected results.**

1. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
2. Clicks Done, or presses Enter: The path ends. The start page comes back, and the helper goes on listening. The screen is then "PixelRelay Helper: start".
3. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: cable, which handheld".

**TC-FLOW-SETUP-152.** PixelRelay Helper: cable pulled out.

**Precondition.** The screen of drawing helper 80 is shown.

**Steps and expected results.**

1. Connects the cable again: The button is lit, and goes on with what is left. The screen is then "PixelRelay Helper: upload".
2. Clicks Back, or presses Esc: Which handheld. The games that arrived stay. The screen is then "PixelRelay Helper: cable, which handheld".

**TC-FLOW-SETUP-153.** PixelRelay Helper: a RomM the app cannot use.

**Precondition.** The screen of drawing helper 81 is shown.

**Steps and expected results.**

1. Clicks Try again, or presses Enter: The server is looked at once more.
2. When "Is its RomM 5.5 or newer now?" is answered "yes, from Set up server": "Server ready". The screen is then "PixelRelay Helper: a server that was ready before".
3. When "Is its RomM 5.5 or newer now?" is answered "yes, with a connected server": "Server connected". The screen is then "PixelRelay Helper: server connected".
4. When "Is its RomM 5.5 or newer now?" is answered "yes, from Transfer games": The three ways games go. The screen is then "PixelRelay Helper: transfer games".
5. When "Is its RomM 5.5 or newer now?" is answered "not yet": The page stays as it is.
6. Clicks RomM guide: RomM's own guide opens in the browser.
7. Clicks Open folder: The server's folder opens in Windows, for the update.
8. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-154.** PixelRelay Helper: a server that was ready before.

**Precondition.** The screen of drawing helper 82 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and Set up server has its tick. The screen is then "PixelRelay Helper: start, a server on this PC is ready".
2. Clicks Copy: The address is copied, and the button says Copied.
3. Clicks Options: The two options, and the folder the server is in. The screen is then "PixelRelay Helper: options of a server that is ready".
4. Clicks Back, or presses Esc: The start page. The screen is then "PixelRelay Helper: start".
5. When "Can handhelds reach it?" is answered "yes": The page stays as it is.
6. When "Can handhelds reach it?" is answered "no": The page says what blocks them, with Allow. The screen is then "PixelRelay Helper: handhelds cannot reach it yet".
7. When "Can handhelds reach it?" is answered "they are not to": The address is for this PC only. The screen is then "PixelRelay Helper: ready, for this PC only".

**TC-FLOW-SETUP-155.** PixelRelay Helper: options of a server that is ready.

**Precondition.** The screen of drawing helper 83 is shown.

**Steps and expected results.**

1. Clicks Start with Windows: Its switch changes, and its line says what holds now.
2. Clicks Sync over Wi-Fi: Its switch changes, and its line says what holds now.
3. Clicks Open folder: The folder opens in Windows.
4. Clicks Back, or presses Esc: The page it was opened from. The switches stay as they are. The screen is then "PixelRelay Helper: a server that was ready before".

**TC-FLOW-SETUP-156.** PixelRelay Helper: what is missing where, over Wi-Fi.

**Precondition.** The screen of drawing helper 84 is shown.

**Steps and expected results.**

1. Clicks Upload, or presses Enter: The games that can go over Wi-Fi go to the server. The screen is then "PixelRelay Helper: upload".
2. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
3. Clicks Show at Several files: The games that need the cable, by name. The screen is then "PixelRelay Helper: games of several files".
4. When "Can any game go over Wi-Fi?" is answered "yes": The row has both numbers, and Upload.
5. When "Can any game go over Wi-Fi?" is answered "no": The row says "3 games · Use cable" and has no button.
6. When "Is the handheld still there?" is answered "yes": The buttons are lit.
7. When "Is the handheld still there?" is answered "no": The foot says where to press on it. The screen is then "PixelRelay Helper: the handheld on Wi-Fi has gone".
8. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: Wi-Fi, the handheld is there".

**TC-FLOW-SETUP-157.** PixelRelay Helper: Allow, permission required.

**Precondition.** The screen of drawing helper 85 is shown.

**Steps and expected results.**

1. Clicks Cancel: The page before. A late Yes to Windows changes nothing. The screen is then "PixelRelay Helper: handhelds cannot reach it yet".
2. When "What does the player tell Windows?" is answered "yes, for a new server": Its address is there. The screen is then "PixelRelay Helper: a new server is ready".
3. When "What does the player tell Windows?" is answered "yes, for one that was there": Its address is there. The screen is then "PixelRelay Helper: a server that was ready before".
4. When "What does the player tell Windows?" is answered "no, or it did not go through": The page before is back, with "Change failed". The screen is then "PixelRelay Helper: handhelds cannot reach it yet".
5. When "What does the player tell Windows?" is answered "not yet": The ring goes on turning.

**TC-FLOW-SETUP-158.** PixelRelay Helper: some games were not copied.

**Precondition.** The screen of drawing helper 86 is shown.

**Steps and expected results.**

1. Clicks Done, or presses Enter: The path ends. The start page comes back, and the helper goes on listening. The screen is then "PixelRelay Helper: start".
2. Clicks Show: The games that were not copied, each with its reason. The screen is then "PixelRelay Helper: games that were not copied".
3. Clicks Upload: The games the server still lacks go to it. The screen is then "PixelRelay Helper: upload".
4. Clicks Download: Which consoles. The screen is then "PixelRelay Helper: download, which consoles".
5. Clicks Back, or presses Esc: Which handheld. The screen is then "PixelRelay Helper: Wi-Fi, the handheld is there".

**TC-FLOW-SETUP-159.** PixelRelay Helper: games of several files.

**Precondition.** The screen of drawing helper 87 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The three rows. The screen is then "PixelRelay Helper: what is missing where, over Wi-Fi".

**TC-FLOW-SETUP-160.** PixelRelay Helper: games that were not copied.

**Precondition.** The screen of drawing helper 88 is shown.

**Steps and expected results.**

1. Clicks Back, or presses Esc: The three rows. The screen is then "PixelRelay Helper: some games were not copied".

**TC-FLOW-SETUP-161.** PixelRelay Helper: start, a server on this PC is ready.

**Precondition.** The screen of drawing helper 90 is shown.

**Steps and expected results.**

1. Clicks the card Set up server: The helper looks at the PC, and "Server ready" comes with the address of today. The screen is then "PixelRelay Helper: looking at the PC".
2. Clicks the card Connect server: Two cards: this PC, or another. The screen is then "PixelRelay Helper: connect server, RomM is on this PC".
3. Clicks the card Transfer games: The three ways games go, with this server. The screen is then "PixelRelay Helper: transfer games".
4. When "Is the server still ready?" is answered "yes": The tick stays.
5. When "Is the server still ready?" is answered "no, it was stopped": The tick goes within seconds. The screen is then "PixelRelay Helper: start".

**TC-FLOW-SETUP-162.** PixelRelay Helper: start, a connected server answers.

**Precondition.** The screen of drawing helper 91 is shown.

**Steps and expected results.**

1. Clicks the card Connect server: The connected server is looked for. The screen is then "PixelRelay Helper: looking for the connected server".
2. Clicks the card Set up server: A page comes at once: the helper looks at the PC. The screen is then "PixelRelay Helper: looking at the PC".
3. Clicks the card Transfer games: The three ways games go, with the server that was used last. The screen is then "PixelRelay Helper: transfer games".
4. When "Does the server still answer?" is answered "yes": The tick stays.
5. When "Does the server still answer?" is answered "no": The tick goes within seconds. The screen is then "PixelRelay Helper: start".

### The app's pages

#### TS-FLOW-APP.1 Every press and what it leads to

**Objective.** Prove that every press and every event on these screens leads where the UX flow says.

**Precondition.** The build is installed on a handheld held sideways. Each test case starts on the screen its sheet shows.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FLOW-APP-001 | manual | home 1 | Home: grid view |
| TC-FLOW-APP-002 | manual | home 2 | Home: emulators are locked |
| TC-FLOW-APP-003 | manual | home 3 | Home: carousel view, as Home opens |
| TC-FLOW-APP-004 | manual | home 6 | Home: no emulator found |
| TC-FLOW-APP-005 | manual | home 7 | Home: before any game was played |
| TC-FLOW-APP-006 | manual | home 8 | Home: the nearly square screen |
| TC-FLOW-APP-007 | manual | home 9 | Home: Search open |
| TC-FLOW-APP-008 | manual | home 10 | Home: an emulator with sync off |
| TC-FLOW-APP-009 | manual | emulator 1 | An emulator: grid view |
| TC-FLOW-APP-010 | manual | emulator 2 | An emulator: list view, as it opens |
| TC-FLOW-APP-011 | manual | emulator 3 | An emulator: On server |
| TC-FLOW-APP-012 | manual | emulator 4 | An emulator: a game missing on the server |
| TC-FLOW-APP-013 | manual | emulator 5 | An emulator: Delete and its warning |
| TC-FLOW-APP-014 | manual | emulator 6 | An emulator: On server, several ticked |
| TC-FLOW-APP-015 | manual | emulator 7 | An emulator: Search open |
| TC-FLOW-APP-016 | manual | emulator 8a | An emulator: not ready |
| TC-FLOW-APP-017 | manual | emulator 9 | An emulator: On server, downloads running |
| TC-FLOW-APP-018 | manual | emulator 10 | An emulator: sync switched off |
| TC-FLOW-APP-019 | manual | emulator 11 | An emulator: On server, list view, downloads running |
| TC-FLOW-APP-020 | manual | game 1 | A game: its page |
| TC-FLOW-APP-021 | manual | game 2 | A game: two different saves |
| TC-FLOW-APP-022 | manual | game 3 | A game: a save held back |
| TC-FLOW-APP-023 | manual | game 4 | A game: several discs |
| TC-FLOW-APP-024 | manual | game 6a | A game: the game is still open |
| TC-FLOW-APP-025 | manual | game 6b | A game: the server is not reached |
| TC-FLOW-APP-026 | manual | game 6c | A game: a sync failed |
| TC-FLOW-APP-027 | manual | game 7 | A game: no save yet |
| TC-FLOW-APP-028 | manual | game 8a | A game: a download failed |
| TC-FLOW-APP-029 | manual | game 8b | A game: a restore failed |
| TC-FLOW-APP-030 | manual | game 8c | A game: a Delete was refused |
| TC-FLOW-APP-031 | manual | game 9 | A game: several discs, before the download |
| TC-FLOW-APP-032 | manual | settings-emulator 1 | An emulator's settings |
| TC-FLOW-APP-033 | manual | settings-emulator 2 | An emulator's settings: RetroArch |
| TC-FLOW-APP-034 | manual | settings-emulator 4 | A folder row: found |
| TC-FLOW-APP-035 | manual | settings-emulator 5 | A folder row: waiting |
| TC-FLOW-APP-036 | manual | settings-emulator 6 | A folder row: needs you |
| TC-FLOW-APP-037 | manual | settings-emulator 7a | An emulator's settings: the bottom card |
| TC-FLOW-APP-038 | manual | settings-emulator 8 | An emulator's settings: Access while locked |
| TC-FLOW-APP-039 | manual | settings-emulator 9 | An emulator's settings: RetroArch needs you |
| TC-FLOW-APP-040 | manual | browser 1 | The folder browser: places to start from |
| TC-FLOW-APP-041 | manual | browser 2 | The folder browser: inside a folder |
| TC-FLOW-APP-042 | manual | browser 3 | The folder browser: the folder that holds the saves |
| TC-FLOW-APP-043 | manual | browser 5a | The folder browser: no saves here |
| TC-FLOW-APP-044 | manual | browser 5b | The folder browser: an added save states folder |
| TC-FLOW-APP-045 | manual | browser 5c | The folder browser: a place cannot be opened |
| TC-FLOW-APP-046 | manual | browser 6 | The folder browser: a save states folder |
| TC-FLOW-APP-047 | manual | browser 7 | The folder browser: a games folder, changed |
| TC-FLOW-APP-048 | manual | browser 8 | The folder browser: no save states here |
| TC-FLOW-APP-049 | manual | activity 1 | Activity |
| TC-FLOW-APP-050 | manual | activity 2 | Activity: Saves |
| TC-FLOW-APP-051 | manual | activity 4 | Activity: nothing in it |
| TC-FLOW-APP-052 | manual | activity 5 | Activity: older days and "Sync on" |
| TC-FLOW-APP-053 | manual | settings 1 | Settings |
| TC-FLOW-APP-054 | manual | settings 2 | Settings: inside a part, Emulators |
| TC-FLOW-APP-055 | manual | settings 3a | Settings: Server |
| TC-FLOW-APP-056 | manual | settings 3b | Settings: Games |
| TC-FLOW-APP-057 | manual | settings 3c | Settings: Appearance |
| TC-FLOW-APP-058 | manual | settings 3d | Settings: Permissions |
| TC-FLOW-APP-059 | manual | settings 3e | Settings: More |
| TC-FLOW-APP-060 | manual | settings 4 | Settings: the warning |
| TC-FLOW-APP-061 | manual | settings 5 | Settings: Games, several folders |
| TC-FLOW-APP-062 | manual | settings 6 | Settings: About |
| TC-FLOW-APP-063 | manual | settings 7 | Settings: the Sign out warning |
| TC-FLOW-APP-064 | manual | settings 8 | Settings: the warning for fewer earlier saves |
| TC-FLOW-APP-065 | manual | settings 9 | Settings: Server, no server connected |
| TC-FLOW-APP-066 | manual | settings 20 | Settings: Server, it no longer accepts this device |
| TC-FLOW-APP-067 | manual | settings 10 | Settings: Emulators, app storage locked |
| TC-FLOW-APP-068 | manual | settings 11 | Settings: Developer tools, development build |
| TC-FLOW-APP-069 | manual | settings 12 | Settings: Mascot |
| TC-FLOW-APP-070 | manual | home 12 | Home: carousel view, an emulator in the middle |
| TC-FLOW-APP-071 | manual | emulator 15 | An emulator: the games are being read |
| TC-FLOW-APP-072 | manual | emulator 16 | An emulator: On server, server not reached |
| TC-FLOW-APP-073 | manual | game 11 | A game: the saves are being read |
| TC-FLOW-APP-074 | manual | browser 9 | The folder browser: being counted |
| TC-FLOW-APP-075 | manual | activity 6 | Activity: the menu of Filter |
| TC-FLOW-APP-076 | manual | home 13 | Home: an emulator that is not installed |
| TC-FLOW-APP-077 | manual | home 14 | Home: not installed, grid view |
| TC-FLOW-APP-078 | manual | home 15 | Home: hide the card? |
| TC-FLOW-APP-079 | manual | settings 13 | Settings: Disko |
| TC-FLOW-APP-080 | manual | emulator 18 | An emulator: led to by Also in |
| TC-FLOW-APP-081 | manual | settings 14 | Settings: More, no server connected |
| TC-FLOW-APP-082 | manual | settings 15 | Settings: Emulators, nothing to unlock |
| TC-FLOW-APP-083 | manual | browser 10 | The folder browser: add a games folder |
| TC-FLOW-APP-084 | manual | emulator 19 | An emulator: a game that is not supported |
| TC-FLOW-APP-085 | manual | emulator 20 | An emulator: not supported, in the grid |
| TC-FLOW-APP-086 | manual | game 13 | A game: its page, opened from Home |
| TC-FLOW-APP-087 | manual | game 12 | A game: not supported |
| TC-FLOW-APP-088 | manual | home 16 | Home: a newer version of the app |
| TC-FLOW-APP-089 | manual | settings 17 | Settings: Help |
| TC-FLOW-APP-090 | manual | settings 18 | Settings: Help, the file is being made |
| TC-FLOW-APP-091 | manual | settings 19 | Settings: Help, no browser, and a file that could not be made |
| TC-FLOW-APP-092 | manual | settings 16 | Settings: About, a newer version |
| TC-FLOW-APP-093 | manual | home 17 | Home: a folder was chosen, no save seen there yet |
| TC-FLOW-APP-094 | manual | bottom-card 1d | Any page: a newer save, with Restart |
| TC-FLOW-APP-095 | manual | bottom-card 1i | Any page: a newer save, without Unlock |
| TC-FLOW-APP-096 | manual | bottom-card 1j | Any page: everything is paused |
| TC-FLOW-APP-097 | manual | bottom-card 1k | Any page: locked after a restart |
| TC-FLOW-APP-098 | manual | bottom-card 1l | Any page: the SD card is out |
| TC-FLOW-APP-099 | manual | home 18 | Home: everything is paused |

**TC-FLOW-APP-001.** Home: grid view.

**Precondition.** The screen of drawing home 1 is shown.

**Steps and expected results.**

1. Presses A on Last played: That game's page opens. The screen is then "A game: its page".
2. Presses A on an emulator's card: The emulator opens, on its Played tab, as a list. The screen is then "An emulator: list view, as it opens".
3. Presses RB: Activity. The screen is then "Activity".
4. Presses RB twice: Settings. The screen is then "Settings".
5. Presses Y, Search, top right: Search opens in the place of the tabs. It looks through the games of every emulator. The screen is then "Home: Search open".
6. Presses Select, View, top right: The same cards as a carousel. The view the player chose is kept. The screen is then "Home: carousel view, as Home opens".
7. Taps Disko, top left: Nothing. He cannot be pressed, and the highlight never stands on him.
8. When "What does the bottom card show?" is answered "nothing to say": No card. The card never comes up to say that all is synced.
9. When "What does the bottom card show?" is answered "two different saves": The game and "Two different saves", with the two saves to press. X moves the highlight onto them, and A on one keeps that save. The screen is then "A game: two different saves".
10. When "What does the bottom card show?" is answered "a save held back": The same card with the same two tiles. Its first line is the reason, such as "Smaller save". The screen is then "A game: a save held back".
11. When "What does the bottom card show?" is answered "a newer save": The game, "Newer save found" and "Closes RetroArch to load it", with Restart. The screen is then "Any page: a newer save, with Restart".
12. When "What does the bottom card show?" is answered "a newer save, without Unlock": So too with Unlock done while the app has no connection to the emulator. The line is "Close RetroArch to load it", and there is nothing to press. The screen is then "Any page: a newer save, without Unlock".
13. When "What does the bottom card show?" is answered "no server": "Not synced", "Connect your server", with Connect. Connect opens the server step of setup, by itself.
14. When "What does the bottom card show?" is answered "everything is paused": "PixelRelay" and "Paused", with Resume. Every emulator's card says "Paused", and none says "Sync off" for it. The screen is then "Home: everything is paused".
15. When "What does the bottom card show?" is answered "emulators locked": The emulators, "Not synced", with one Unlock for all of them. The screen is then "Home: emulators are locked".
16. When "What does the bottom card show?" is answered "save folder to choose": The emulator, "Not synced", with Choose. Choose opens the folder browser at once, for that emulator's save folder. The screen is then "The folder browser: places to start from".
17. When "What does the bottom card show?" is answered "locked after a restart": The emulator, "Not synced" and "Turn Wi-Fi on once". Nothing to press. The screen is then "Any page: locked after a restart".
18. When "What does the bottom card show?" is answered "the SD card is out": The emulator, "Not synced" and "SD card not found". Nothing to press. The screen is then "Any page: the SD card is out".
19. When "What does the bottom card show?" is answered "no games folder": "Games not found", with Choose. Choose opens the folder browser for the games folder. The screen is then "The folder browser: places to start from".
20. When "What does the bottom card show?" is answered "background not allowed": "Sync stops in games", with Allow. Allow opens Android's own screen.
21. When "What does the bottom card show?" is answered "app stopped when closed": "Sync stops when closed", with Unlock. Unlock opens the Unlock page.
22. When "What does the bottom card show?" is answered "the app itself failed": "This device", "Sync failed", "Trying again by itself". Nothing to press.
23. When "What does the bottom card show?" is answered "server not reached": After a short break nothing is said. When it lasts: "Server not reached", "Saves sync when it is back". Nothing to press.
24. When "What does the bottom card show?" is answered "a save is moving": The game and "Uploading" with its bar. Nothing to press. Once the server has confirmed the save the card says "Synced" for a moment and goes.
25. When "What does the bottom card show?" is answered "a newer version": "PixelRelay" with its version, "Update ready" and the size, with Update. The screen is then "Home: a newer version of the app".
26. When "What does the bottom card show?" is answered "several at once": One card at a time, in the order of this list.
27. When "Any emulator found?" is answered "yes": One card for each emulator, in the order of the list of supported emulators. Its mark stands with its words. One with no save yet has a gray mark and "No save yet". One that has saves, but was not yet seen to write where they are, or whose folder was chosen by hand, says "Save once in the game". The screen is then "Home: a folder was chosen, no save seen there yet".
28. When "Any emulator found?" is answered "no": No cards. The bottom card says "No emulators found" and has nothing to press. The screen is then "Home: no emulator found".
29. When "Any game played yet?" is answered "yes": Last played shows the game, its mark and when it was last played.
30. When "Any game played yet?" is answered "no": There is no "Last played" card. The emulator cards start first. The screen is then "Home: before any game was played".
31. When "Was an emulator uninstalled?" is answered "yes": Its card stays in its place, gray, with "Not installed" and no tick, until it is hidden. The screen is then "Home: not installed, grid view".
32. When "Was an emulator uninstalled?" is answered "installed again": Its card is as before, hidden or not. The saves it is missing come from the server.
33. When "Was an emulator uninstalled?" is answered "no": Nothing changes.
34. When "Is an emulator's sync switched off?" is answered "yes": Its card carries a gray pause mark and "Sync off", where it stands. The other cards keep their marks. No bottom card comes up on Home for it. The screen is then "Home: an emulator with sync off".
35. When "Is an emulator's sync switched off?" is answered "no": Every card carries its usual mark.
36. When "Is the screen nearly square?" is answered "yes": Three cards stand in a row, and "Last played" is as wide as two of them. The next row is cut off at the edge and scrolls up. The screen is then "Home: the nearly square screen".
37. When "Is the screen nearly square?" is answered "no": Four cards stand in a row, and "Last played" is as wide as two of them. Rows that do not fit are cut off at the edge and scroll up.

**TC-FLOW-APP-002.** Home: emulators are locked.

**Precondition.** The screen of drawing home 2 is shown.

**Steps and expected results.**

1. Presses X, Unlock: The Unlock page opens. Unlock is done once, for every locked emulator.
2. Presses A on an emulator's card: The emulator opens. A locked one has nothing to list and shows the same card. The screen is then "An emulator: not ready".
3. Presses A on Last played: That game's page opens. The screen is then "A game: its page".
4. Presses RB: Activity. The screen is then "Activity".
5. Presses RB twice: Settings. The screen is then "Settings".
6. Presses Select, View, top right: The same cards as a carousel. The screen is then "Home: carousel view, as Home opens".
7. When "Are the emulators unlocked?" is answered "yes": The locks and the card are gone. No card changes its place. The screen is then "Home: grid view".
8. When "Are the emulators unlocked?" is answered "no": The page stays as it is.

**TC-FLOW-APP-003.** Home: carousel view, as Home opens.

**Precondition.** The screen of drawing home 3 is shown.

**Steps and expected results.**

1. Presses left or right: The cards move by one. The dots show the place. The first stop is Last played, then the emulators.
2. Presses A on Last played: That game's page opens. The screen is then "A game: its page".
3. Presses right, or taps the card at the side: The card at the side comes to the middle and is the large one. The screen is then "Home: carousel view, an emulator in the middle".
4. Presses RB: Activity. The screen is then "Activity".
5. Presses RB twice: Settings. The screen is then "Settings".
6. Presses Y, Search, top right: Search opens in the place of the tabs. It looks through the games of every emulator. The screen is then "Home: Search open".
7. Presses Select, View, top right: The cards as a grid. The view the player chose is kept. The screen is then "Home: grid view".
8. When "Which view does Home open with?" is answered "none chosen yet": The carousel.
9. When "Which view does Home open with?" is answered "the player chose the grid": The grid. The screen is then "Home: grid view".
10. When "Anything for the bottom card?" is answered "yes": The same card as in the grid view. The screen is then "Home: grid view".
11. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-004.** Home: no emulator found.

**Precondition.** The screen of drawing home 6 is shown.

**Steps and expected results.**

1. Presses RB: Activity. The screen is then "Activity".
2. Presses RB twice: Settings. "Emulators" says "No emulators found". The screen is then "Settings".
3. Presses Y, Search, top right: Search opens in the place of the tabs. With no game on this device it finds nothing. The screen is then "Home: Search open".
4. Presses Select, View, top right: The view changes, and the view the player chose is kept. With no cards the page looks the same.
5. Presses A: Nothing. No card is there to press, and there is no highlight.
6. Presses X: Nothing. The bottom card has nothing to press.
7. Taps Disko, top left: Nothing. He cannot be pressed, and the highlight never stands on him.
8. When "Is an emulator found now?" is answered "yes": One card for it, in the order of the list of supported emulators. The card "No emulators found" goes. It carries the gray mark until its first save. The screen is then "Home: before any game was played".
9. When "Is an emulator found now?" is answered "no": The page stays as it is: no cards, and the bottom card with "No emulators found".
10. When "Does another matter need the card?" is answered "yes, with a button": That card comes first: Connect, Choose or Allow. "No emulators found" comes after it. The screen is then "Home: grid view".
11. When "Does another matter need the card?" is answered "no": The card shows "This device" and "No emulators found". Nothing to press.

**TC-FLOW-APP-005.** Home: before any game was played.

**Precondition.** The screen of drawing home 7 is shown.

**Steps and expected results.**

1. Presses A on an emulator's card: The emulator opens, on its Played tab. With nothing played, "Played" shows the one line "No games played". The screen is then "An emulator: list view, as it opens".
2. Presses RB: Activity. The screen is then "Activity".
3. Presses RB twice: Settings. The screen is then "Settings".
4. Presses Y, Search, top right: Search opens in the place of the tabs. It looks through the games of every emulator. The screen is then "Home: Search open".
5. Presses Select, View, top right: The same cards as a carousel. With no "Last played" card, the first stop is the first emulator. The screen is then "Home: carousel view, as Home opens".
6. Taps Disko, top left: Nothing. He cannot be pressed, and the highlight never stands on him.
7. When "Is a game played now?" is answered "yes": The "Last played" card stands first, with the game, its mark and when it was last played. The screen is then "Home: grid view".
8. When "Is a game played now?" is answered "no": There is no "Last played" card. The emulator cards start first.
9. When "Has an emulator saved yet?" is answered "yes": Its card carries the tick once the save is synced.
10. When "Has an emulator saved yet?" is answered "no": Its card carries the gray mark. Nothing is asked.
11. When "Anything for the bottom card?" is answered "yes": The same card as on Home with games played. The screen is then "Home: grid view".
12. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-006.** Home: the nearly square screen.

**Precondition.** The screen of drawing home 8 is shown.

**Steps and expected results.**

1. Presses A on Last played: That game's page opens. The screen is then "A game: its page".
2. Presses A on an emulator's card: The emulator opens, on its Played tab, as a list. The screen is then "An emulator: list view, as it opens".
3. Presses RB: Activity. The screen is then "Activity".
4. Presses RB twice: Settings. The screen is then "Settings".
5. Presses Y, Search, top right: Search opens in the place of the tabs. The screen is then "Home: Search open".
6. Presses Select, View, top right: The same cards as a carousel. The view the player chose is kept. The screen is then "Home: carousel view, as Home opens".
7. Moves the highlight down, onto the row cut off at the edge: The cards scroll up, below the bar, and the highlight glides, as one movement.
8. Taps Disko, top left: Nothing. He cannot be pressed, and the highlight never stands on him.
9. When "Do the cards fit the screen?" is answered "yes": Nothing scrolls.
10. When "Do the cards fit the screen?" is answered "no": Three cards stand in a row, and "Last played" is as wide as two of them. The next row is cut off at the edge, which shows that there is more.
11. When "Anything for the bottom card?" is answered "yes": The same card as on the wide screen. The cards pass under it. The screen is then "Home: grid view".
12. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-007.** Home: Search open.

**Precondition.** The screen of drawing home 9 is shown.

**Steps and expected results.**

1. Types a name in the field: The results stand under the field as game cards, grouped under each emulator's name, with played games first in each group.
2. Presses A on a result: That game's page opens, in that emulator. The screen is then "A game: its page".
3. Presses A on a result that is only on the server: Its emulator opens under "On server", with the highlight on that game. The screen is then "An emulator: On server".
4. Presses A on a result under another emulator: That game's page opens, in that emulator. The screen is then "A game: its page".
5. Presses B, or taps the cross at the end of the field: One press closes the keyboard and Search. The tabs are back. The screen is then "Home: grid view".
6. Presses LB or RB: Nothing. The tabs are not there while Search is open. B closes Search first.
7. Presses Y or Select: Nothing. Search is open already, and the results have one view.
8. When "Anything typed?" is answered "no": The place of the results shows "Results appear here, played games first".
9. When "Anything typed?" is answered "yes, with results": Game cards under each emulator's name. The names stand in the order of Home's cards. An emulator with no result is not named.
10. When "Anything typed?" is answered "yes, no results": The place of the results shows "No results".
11. When "Anything typed?" is answered "yes, still reading": The place of the results shows "Reading your games" with the moving bar. "No results" is said only once the games have been read.
12. When "Is the game on this device?" is answered "yes": It is found. The result is the game's card as in its emulator's grid.
13. When "Is the game on this device?" is answered "only on the server": It is found too, with its dimmed cover. A on it opens its emulator under "On server", with the highlight on it, where it is downloaded. The screen is then "An emulator: On server".
14. When "Is the game on this device?" is answered "here, missing on the server": Its card is grayed, with the badge "Missing on server". The highlight passes over it, and a tap on it does nothing.
15. When "Anything for the bottom card?" is answered "yes": It comes up as on every page. X presses its button.
16. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-008.** Home: an emulator with sync off.

**Precondition.** The screen of drawing home 10 is shown.

**Steps and expected results.**

1. Presses A on the card with the pause mark: The emulator opens, on its Played tab. Its games carry no mark. The bottom card says "Sync off" and has "Turn on". The screen is then "An emulator: sync switched off".
2. Presses A on another emulator's card: The emulator opens, on its Played tab, as a list. The screen is then "An emulator: list view, as it opens".
3. Presses A on Last played: That game's page opens. The screen is then "A game: its page".
4. Presses RB: Activity. It has a row "Sync off" for that emulator. The screen is then "Activity: older days and "Sync on"".
5. Presses RB twice: Settings. The screen is then "Settings".
6. Presses Y, Search, top right: Search opens in the place of the tabs. The screen is then "Home: Search open".
7. Presses Select, View, top right: The same cards as a carousel. The card keeps its pause mark. The screen is then "Home: carousel view, as Home opens".
8. Presses X: Nothing. No bottom card comes up on Home for an emulator whose sync is switched off.
9. When "Is its sync turned on again?" is answered "yes": The pause mark goes. The card carries its usual mark, where it stands. The screen is then "Home: grid view".
10. When "Is its sync turned on again?" is answered "no": The card keeps the gray pause mark. No card changes its place.
11. When "Was the last game played in it?" is answered "yes": The "Last played" card carries no mark.
12. When "Was the last game played in it?" is answered "no": The "Last played" card carries its usual mark.
13. When "Anything for the bottom card?" is answered "yes": A card for another emulator or another matter comes up as usual. The screen is then "Home: grid view".
14. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-009.** An emulator: grid view.

**Precondition.** The screen of drawing emulator 1 is shown.

**Steps and expected results.**

1. Presses B, Back: Home. The emulator closes back to its card. The screen is then "Home: grid view".
2. Presses A on a game's card: That game's page opens. The screen is then "A game: its page".
3. Presses RB: The games on this device that this emulator opens. The screen is then "An emulator: a game missing on the server".
4. Presses RB twice: The games the server has for this emulator that are not on this device. The screen is then "An emulator: On server".
5. Presses Y, Search, top right: Search takes the place of the tabs. The screen is then "An emulator: Search open".
6. Presses Select, View, top right: The same games as a list. The view the player chose is kept. It is one choice for all emulators. The screen is then "An emulator: list view, as it opens".
7. Presses Start, or the gear, top right: The emulator's settings open. The screen is then "An emulator's settings".
8. When "Any game played here?" is answered "yes": One card for each game played, the game played last first.
9. When "Any game played here?" is answered "no": The one line "No games played".
10. When "Any game played here?" is answered "not known yet": "Reading your games" with the moving bar, after a quarter of a second. The screen is then "An emulator: the games are being read".
11. When "Is the emulator ready?" is answered "yes": No card for the emulator. The gear is plain.
12. When "Is the emulator ready?" is answered "locked": Nothing to list. The bottom card comes up with Unlock. The gear carries a red dot. The screen is then "An emulator: not ready".
13. When "Is the emulator ready?" is answered "folder to choose": Nothing to list. The bottom card comes up with "Not synced" and "Choose its save folder", with Choose. The gear carries a red dot. The screen is then "An emulator: not ready".
14. When "Is the emulator ready?" is answered "sync switched off": The games are listed as usual and carry no mark. The bottom card shows the emulator and "Saves stay on this device", the gray pause mark, then "Sync off" and "Turn on to sync its saves", with "Turn on". The gear carries no dot. The screen is then "An emulator: sync switched off".
15. When "A save moves, or the server is out?" is answered "yes": The bottom card comes up on this page, for this emulator and its games.
16. When "A save moves, or the server is out?" is answered "no": No card. A synced game shows its tick on its own card.

**TC-FLOW-APP-010.** An emulator: list view, as it opens.

**Precondition.** The screen of drawing emulator 2 is shown.

**Steps and expected results.**

1. Presses B, Back: Home. The screen is then "Home: grid view".
2. Moves the highlight onto another game: The right side keeps what it shows until that game is ready. Then its cover, details and saves fade over in place, with the saves at the top. "Delete" and the saves stay in the same place.
3. Holds the D-pad down: The highlight runs through the list. Only the game it stops on is loaded on the right.
4. Presses right, then A on Delete: Right moves the highlight from the game to its details. A on a game moves it there too. A on "Delete" brings up the warning. The screen is then "An emulator: Delete and its warning".
5. Presses right, then A on Also in: The other emulator's list opens, with the same game in its middle, the highlight on it and its details beside it. B leads back. With two or more others it is the next one. The screen is then "An emulator: led to by Also in".
6. Presses right, then A on Restore on a save: That save is restored. The save it replaces is kept first. The highlight stays on it, and a second A does nothing. Left moves the highlight back to the game.
7. Presses RB: The games on this device. The screen is then "An emulator: a game missing on the server".
8. Presses RB twice: The games on the server only. The screen is then "An emulator: On server".
9. Presses Y, Search, top right: Search takes the place of the tabs. The screen is then "An emulator: Search open".
10. Presses Select, View, top right: The same games as a grid. The view the player chose is kept. It is one choice for all emulators. The screen is then "An emulator: grid view".
11. Presses Start, or the gear, top right: The emulator's settings open. The screen is then "An emulator's settings".
12. When "Which view does an emulator open with?" is answered "none chosen yet": The list.
13. When "Which view does an emulator open with?" is answered "the player chose the grid": The grid, for every emulator. The screen is then "An emulator: grid view".
14. When "Do the rows fit the screen?" is answered "yes": Nothing scrolls.
15. When "Do the rows fit the screen?" is answered "no": The list of games and the saves scroll apart. Each scrolls only while the highlight is in it. The game's details stay.

**TC-FLOW-APP-011.** An emulator: On server.

**Precondition.** The screen of drawing emulator 3 is shown.

**Steps and expected results.**

1. Presses B, Back: Home. The screen is then "Home: grid view".
2. Presses A on a game: The highlight moves to the game's details. In the list view no game is ticked.
3. Presses A on Download, in the details: That one game is downloaded. "Download" goes from its details, and the highlight stands on its row again. The bottom card shows the game, how far the queue is and the bar, with Cancel. The screen is then "An emulator: On server, list view, downloads running".
4. Presses X, Cancel, on the bottom card, while a download runs: The game that is downloading is canceled. The next one waiting begins by itself. No other Cancel is on the page.
5. Presses LB twice: The games played. The screen is then "An emulator: grid view".
6. Presses LB: The games on this device. The screen is then "An emulator: a game missing on the server".
7. Presses Y, Search, top right: Search takes the place of the tabs. The screen is then "An emulator: Search open".
8. Presses Select, View, top right: The same games as a grid, each with a box to tick. The screen is then "An emulator: On server, several ticked".
9. Presses Start, or the gear, top right: The emulator's settings open. The screen is then "An emulator's settings".
10. When "Is the server reached?" is answered "yes": The games are listed, grayed. The room left on the device stands beside "Download" in the details.
11. When "Is the server reached?" is answered "yes, and it has no other game": The one line "No games found".
12. When "Is the server reached?" is answered "no": The tab lists the games it knew last. The bottom card says "Server not reached".
13. When "Is the server reached?" is answered "no, and no list is known": The one line "Server not reached", never "No games found". The screen is then "An emulator: On server, server not reached".
14. When "Download finished?" is answered "yes": The game leaves "On server" and stands under "On device". Activity has a row "Game downloaded".
15. When "Download finished?" is answered "still running": The card says how far the queue is, with the bar and Cancel. The game stays under "On server". The line under its name shows a bar in the place of its size, and a game waiting shows "Waiting" there. Its details have no "Download". The screen is then "An emulator: On server, list view, downloads running".
16. When "Download finished?" is answered "failed": The bottom card shows the game, "Not downloaded" and the one reason, with Retry. Activity has a row "Not downloaded" with the same reason. The screen is then "A game: a download failed".

**TC-FLOW-APP-012.** An emulator: a game missing on the server.

**Precondition.** The screen of drawing emulator 4 is shown.

**Steps and expected results.**

1. Presses B, Back: Home. The screen is then "Home: grid view".
2. Moves the highlight toward the grayed game, or taps it: Nothing. The highlight passes over it, and a tap on it does nothing. It has no page, no saves listed and no "Delete".
3. Presses A on another game's card: That game's page opens. The screen is then "A game: its page".
4. Presses LB: The games played. The screen is then "An emulator: grid view".
5. Presses RB: The games on the server only. The screen is then "An emulator: On server".
6. Presses Select, View, top right: The same games as a list. The screen is then "An emulator: list view, as it opens".
7. Presses Start, or the gear, top right: The emulator's settings open. The screen is then "An emulator's settings".
8. When "Does the server have the game now?" is answered "yes": The badge goes. The game is like any other.
9. When "Does the server have the game now?" is answered "no": The game stays grayed with its badge, in its place in the order. Nothing of it is synced.
10. When "Any game on this device?" is answered "yes": One card for each game.
11. When "Any game on this device?" is answered "no": The one line "No games found".
12. When "Any game on this device?" is answered "not known yet": "Reading your games" with the moving bar. The screen is then "An emulator: the games are being read".

**TC-FLOW-APP-013.** An emulator: Delete and its warning.

**Precondition.** The screen of drawing emulator 5 is shown.

**Steps and expected results.**

1. Presses A on Cancel, or B: The warning closes. Nothing is deleted. Cancel is highlighted first. The screen is then "An emulator: list view, as it opens".
2. Moves to Delete and presses A: The game is deleted from storage. Its save stays, and nothing on the server is touched. The game is under "On server" again, and no longer under "Played" or "On device". The screen is then "An emulator: On server".
3. When "Does the server hold the same game?" is answered "yes": The game is deleted. Activity has a row "Game deleted". The screen is then "An emulator: On server".
4. When "Does the server hold the same game?" is answered "no, or it cannot be asked": The game stays. The bottom card shows the game, "Not deleted" and the one reason, such as "The server does not have this game". Nothing to press. The card goes with the next press. The screen is then "A game: a Delete was refused".

**TC-FLOW-APP-014.** An emulator: On server, several ticked.

**Precondition.** The screen of drawing emulator 6 is shown.

**Steps and expected results.**

1. Presses B, Back: Home. The screen is then "Home: grid view".
2. Presses A on a game: Its tick is set or taken away. The card adds up the count and the size.
3. Presses X, Download: The ticked games are downloaded. The bottom card shows the game that is downloading, how far the queue is, such as "Downloading 2 of 3", and the bar, with Cancel. The screen is then "An emulator: On server, downloads running".
4. Presses X, Cancel, on the bottom card, while a download runs: The game that is downloading is canceled. The next one waiting begins by itself. No other Cancel is on the page.
5. Presses right, onto the letters, and chooses one: The first game of that letter comes to the top, with the highlight on it. A letter without a game is dimmed and passed over.
6. Presses LB twice: The games played. The ticks and their card are gone. The screen is then "An emulator: grid view".
7. Presses LB: The games on this device. The ticks and their card are gone. The screen is then "An emulator: a game missing on the server".
8. Presses Y, Search, top right: Search takes the place of the tabs. The ticks and their card are gone. The screen is then "An emulator: Search open".
9. Presses Select, View, top right: The same games as a list, with nothing ticked. The screen is then "An emulator: On server".
10. Presses Start, or the gear, top right: The emulator's settings open. The screen is then "An emulator's settings".
11. When "Any game ticked?" is answered "yes": The bottom card shows the count, the size and the room left, then "Ready to download" and where they go, with Download.
12. When "Any game ticked?" is answered "no": No card.
13. When "Download finished?" is answered "yes": Each game leaves "On server" when its download ends and stands under "On device". Activity has a row for each.
14. When "Download finished?" is answered "still running": The card says how far the queue is, with the bar and Cancel. The game that is downloading shows a bar in the place of its size, and a game waiting shows "Waiting" there. Neither has a box to tick. The screen is then "An emulator: On server, downloads running".
15. When "Download finished?" is answered "failed": The bottom card shows the game, "Not downloaded" and the one reason, such as "Not enough storage", with Retry. Activity has a row "Not downloaded" with the same reason. The screen is then "A game: a download failed".

**TC-FLOW-APP-015.** An emulator: Search open.

**Precondition.** The screen of drawing emulator 7 is shown.

**Steps and expected results.**

1. Presses B, or taps the cross at the end of the field: One press closes the keyboard and Search. The tabs are back. The screen is then "An emulator: On server, several ticked".
2. Types a name: The results take the place of the line.
3. When "Anything typed?" is answered "no": The line "Results appear here, played games first".
4. When "Anything typed?" is answered "yes, with results": The games found among this emulator's games on all three tabs, played games first.
5. When "Anything typed?" is answered "yes, no results": The line "No results".
6. When "Anything typed?" is answered "yes, still reading": "Reading your games" with the moving bar.
7. When "A result is pressed?" is answered "yes": The result acts as it does on its tab. A game under "Played" or "On device" opens its page. The screen is then "A game: its page".
8. When "A result is pressed?" is answered "no": The page stays as it is.

**TC-FLOW-APP-016.** An emulator: not ready.

**Precondition.** The screen of drawing emulator 8a is shown.

**Steps and expected results.**

1. Presses X, Unlock: The Unlock page opens. Unlock is done once and opens every locked emulator together.
2. Presses B, Back: Home. The emulator's card carries the lock. The screen is then "Home: emulators are locked".
3. Presses Start, or the gear with its dot, top right: The emulator's settings open. The row that is the cause has the same button. The screen is then "A folder row: needs you".
4. Presses RB: The On device tab. The card stays.
5. Presses RB twice: The On server tab. The card stays.
6. When "Why is the emulator not ready?" is answered "locked by Android": The emulator, "Saves locked by Android" and the red lock, then "Not synced" and "Unlock to sync its saves", with Unlock.
7. When "Why is the emulator not ready?" is answered "found in 2 folders": The emulator, "Saves found in 2 folders" and the red mark, then "Not synced" and "Choose its save folder", with Choose.
8. When "Why is the emulator not ready?" is answered "folder not reached": Its storage is there. The emulator, "Saves cannot be reached" and the red mark, then "Not synced" and "Choose its save folder", with Choose.
9. When "Why is the emulator not ready?" is answered "after a restart, no Wi-Fi yet": The gray hourglass and "Turn Wi-Fi on once", without Choose. The screen is then "Any page: locked after a restart".
10. When "Why is the emulator not ready?" is answered "the SD card is out": The gray hourglass and "SD card not found", without Choose. The screen is then "Any page: the SD card is out".
11. When "Why is the emulator not ready?" is answered "no new saves": The emulator, "No new saves here" and the red mark, then "Not synced" and "Choose its save folder", with Choose. It comes after five openings, at least twelve hours apart.
12. When "Is Choose pressed?" is answered "yes": The folder browser opens at once, for this emulator's save folder. The screen is then "The folder browser: places to start from".
13. When "Is Choose pressed?" is answered "no": The card stays.
14. When "Is it settled?" is answered "yes": The card and the gear's dot are gone. The screen is then "An emulator: grid view".
15. When "Is it settled?" is answered "no": The page stays as it is.

**TC-FLOW-APP-017.** An emulator: On server, downloads running.

**Precondition.** The screen of drawing emulator 9 is shown.

**Steps and expected results.**

1. Presses X, Cancel: The game that is downloading is canceled. It has its size and its box to tick again. The next one waiting begins by itself. No other Cancel is on the page.
2. Presses A on the game that is downloading: Nothing. It has no box to tick.
3. Presses A on a game that waits: Nothing. It has no box to tick.
4. Presses A on another game: Its tick is set or taken away. The other games keep their boxes while a download runs. With a game ticked, the card of the ticked games comes first, with Download. The screen is then "An emulator: On server, several ticked".
5. Presses B, Back: Home. The download goes on, and the same card is up there. The screen is then "Home: grid view".
6. Presses LB twice: The games played. The card stays. The screen is then "An emulator: grid view".
7. Presses LB: The games on this device. The card stays. The screen is then "An emulator: a game missing on the server".
8. Presses right, onto the letters, and chooses one: The first game of that letter comes to the top, with the highlight on it. A letter without a game is dimmed and passed over.
9. Presses Y, Search, top right: Search takes the place of the tabs. The screen is then "An emulator: Search open".
10. Presses Select, View, top right: The same games as a list. The line under a game's name shows the bar or "Waiting", and its details have no "Download". The screen is then "An emulator: On server, list view, downloads running".
11. Presses Start, or the gear, top right: The emulator's settings open. The screen is then "An emulator's settings".
12. When "How does the download end?" is answered "finished, others wait": The game leaves "On server" and stands under "On device". The next one waiting begins by itself, and the card shows it. Activity has a row "Game downloaded".
13. When "How does the download end?" is answered "finished, it was the last": The game leaves "On server" and stands under "On device". The card goes. Activity has a row "Game downloaded". The screen is then "An emulator: On server, several ticked".
14. When "How does the download end?" is answered "failed": The bottom card shows the game, "Not downloaded" and the one reason, with Retry. The game has its size and its box again. The next one waiting begins by itself. Activity has a row "Not downloaded". The screen is then "A game: a download failed".
15. When "Is Download pressed for more games?" is answered "yes": They wait in the queue, each with "Waiting" in the place of its size. The card counts them in.
16. When "Is Download pressed for more games?" is answered "no": The queue stays as it is.

**TC-FLOW-APP-018.** An emulator: sync switched off.

**Precondition.** The screen of drawing emulator 10 is shown.

**Steps and expected results.**

1. Presses X, Turn on: The emulator's sync is switched on again. The card goes, and the games carry their marks again. Activity has a row "Sync on". The screen is then "An emulator: grid view".
2. Presses B, Back: Home. The emulator's card carries the gray pause mark. The screen is then "Home: an emulator with sync off".
3. Presses A on a game's card: That game's page opens. The game carries no mark there. The screen is then "A game: its page".
4. Presses RB: The games on this device, without marks. The card stays.
5. Presses RB twice: The games on the server only. They are downloaded as usual. The screen is then "An emulator: On server".
6. Presses Y, Search, top right: Search takes the place of the tabs. The screen is then "An emulator: Search open".
7. Presses Select, View, top right: The same games as a list, without marks. The screen is then "An emulator: list view, as it opens".
8. Presses Start, or the gear, top right: The emulator's settings open. "Sync" is off there. The gear carries no dot. The screen is then "An emulator's settings".
9. When "Is the sync on again?" is answered "yes": The card goes. The games carry their marks again. The screen is then "An emulator: grid view".
10. When "Is the sync on again?" is answered "no": The card "Sync off" stays up for as long as the sync is off and no other card applies.
11. When "Does another card apply?" is answered "yes": That card comes first. "Sync off" is the last in the order.
12. When "Does another card apply?" is answered "no": The card shows the emulator and "Saves stay on this device", the gray pause mark, then "Sync off" and "Turn on to sync its saves".
13. When "Locked, or a folder to choose?" is answered "yes": While the sync is off no card comes up for it, and the gear carries no dot. It comes up once the sync is on again.
14. When "Locked, or a folder to choose?" is answered "no": Nothing more is shown.

**TC-FLOW-APP-019.** An emulator: On server, list view, downloads running.

**Precondition.** The screen of drawing emulator 11 is shown.

**Steps and expected results.**

1. Presses X, Cancel: The game that is downloading is canceled. Its row has its size again, and its details have "Download" again. The next one waiting begins by itself. No other Cancel is on the page.
2. Presses A on the game that is downloading: Nothing. Its details have no "Download" and hold nothing to press.
3. Moves the highlight onto a game that waits: The right side shows that game's cover and details, without "Download". A does nothing.
4. Presses right, from a game without "Download" or from the details, onto the letters, and chooses one: The first game of that letter comes to the top, with the highlight on it.
5. Moves the highlight onto another game: The right side shows that game's cover and details, with "Download". A or right moves the highlight to its details. The screen is then "An emulator: On server".
6. Presses A on Download, in another game's details: That game waits in the queue. Its row says "Waiting" in the place of its size, "Download" goes from its details, and the card counts it in.
7. Presses B, Back: Home. The download goes on, and the same card is up there. The screen is then "Home: grid view".
8. Presses LB twice: The games played. The card stays. The screen is then "An emulator: grid view".
9. Presses LB: The games on this device. The card stays. The screen is then "An emulator: a game missing on the server".
10. Presses Y, Search, top right: Search takes the place of the tabs. The screen is then "An emulator: Search open".
11. Presses Select, View, top right: The same games as a grid. The game that is downloading and the games that wait have no box to tick. The screen is then "An emulator: On server, downloads running".
12. Presses Start, or the gear, top right: The emulator's settings open. The screen is then "An emulator's settings".
13. When "How does the download end?" is answered "finished, others wait": The game leaves "On server" and stands under "On device". The next one waiting begins by itself, and the card shows it. Activity has a row "Game downloaded".
14. When "How does the download end?" is answered "finished, it was the last": The game leaves "On server" and stands under "On device". The card goes. Activity has a row "Game downloaded". The screen is then "An emulator: On server".
15. When "How does the download end?" is answered "failed": The bottom card shows the game, "Not downloaded" and the one reason, with Retry. The row has its size again, and the details have "Download" again. The next one waiting begins by itself. Activity has a row "Not downloaded". The screen is then "A game: a download failed".
16. When "Do the rows fit the screen?" is answered "yes": Nothing scrolls.
17. When "Do the rows fit the screen?" is answered "no": The list of games and the saves scroll apart. Each scrolls only while the highlight is in it. The game's details stay.

**TC-FLOW-APP-020.** A game: its page.

**Precondition.** The screen of drawing game 1 is shown.

**Steps and expected results.**

1. Presses B, Back: The emulator as it was left. The screen is then "An emulator: grid view".
2. When "Was it opened from elsewhere?" is answered "no, from its emulator": Back carries the emulator's icon and name.
3. When "Was it opened from elsewhere?" is answered "yes, from Home, Activity or a notification": Back has no name, and the emulator's icon and name stand at the right. The screen is then "A game: its page, opened from Home".
4. Presses A on Delete: The warning comes up, over the page. The screen is then "An emulator: Delete and its warning".
5. Presses A on Also in: The same game's page in the other emulator. B leads back. With two or more others it is the next one, whose own line leads on. The screen is then "A game: its page".
6. Presses A on a save that shows Restore: That save is restored. It does not ask first. The save it replaces is kept first and can be restored in turn. The row shows a bar, then "Restored". The highlight stays on it, and a second A does nothing.
7. Presses A on the save in use: Nothing.
8. Presses A on a save state: Nothing. A save state's row holds nothing on its right side.
9. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search, no View and no gear.
10. When "Game still open at Restore?" is answered "yes": The restore cannot start. The bottom card says so. The screen is then "A game: the game is still open".
11. When "Game still open at Restore?" is answered "no": The restore runs. The row shows a bar, then "Restored". "Restored" stays on the row until the page is left.
12. When "Did the restore work?" is answered "yes": The row says "Restored". Activity has a row "Restored".
13. When "Did the restore work?" is answered "no": The bottom card shows the game, "Not restored" and the one reason, such as "Save folder not reached". Nothing to press. The row shows "Restore" again and never "Restored". The screen is then "A game: a restore failed".
14. When "What stops the page?" is answered "nothing": No bottom card.
15. When "What stops the page?" is answered "two different saves": The bottom card comes up with the two saves to press. The screen is then "A game: two different saves".
16. When "What stops the page?" is answered "a save looks wrong": The save is held back. The card has the same two tiles. The screen is then "A game: a save held back".
17. When "What stops the page?" is answered "server not reached": The card says "Server not reached". The screen is then "A game: the server is not reached".
18. When "What stops the page?" is answered "sync failed": The card says "Sync failed". The screen is then "A game: a sync failed".
19. When "What stops the page?" is answered "several at once": One card at a time, the most pressing first, kept to this game and its emulator.
20. When "Any save or save state yet?" is answered "yes": One list, the newest first. Only the list scrolls.
21. When "Any save or save state yet?" is answered "no": The place of the saves shows the one line "No saves yet". The game carries the gray mark and "No save yet". The screen is then "A game: no save yet".
22. When "Any save or save state yet?" is answered "not known yet": The place of the saves shows "Reading the saves" with the moving bar. The screen is then "A game: the saves are being read".
23. When "Any save or save state yet?" is answered "none here, server away": The place of the saves shows "Server not reached", never "No saves yet".

**TC-FLOW-APP-021.** A game: two different saves.

**Precondition.** The screen of drawing game 2 is shown.

**Steps and expected results.**

1. Presses the first save on the card: That save is kept. Both saves stay in the list. The card is gone. The screen is then "A game: its page".
2. Presses the second save on the card: That save is kept. Both saves stay in the list. The card is gone. The screen is then "A game: its page".
3. Presses X: The highlight moves onto the two saves of the card.
4. Presses A on one of the two top rows: Nothing. The two rows hold nothing on their right side. The choice is made on the bottom card.
5. Presses A on Delete: The warning comes up. The screen is then "An emulator: Delete and its warning".
6. Presses B, Back: Back one level, to the emulator. The choice still waits, and the bottom card shows it there and on Home. The screen is then "An emulator: grid view".
7. When "Is a save picked?" is answered "yes": The game's mark is the arrow at once, then the tick, with "Synced". The screen is then "A game: its page".
8. When "Is a save picked?" is answered "no": The card stays. The game's mark is red, with "Not synced".

**TC-FLOW-APP-022.** A game: a save held back.

**Precondition.** The screen of drawing game 3 is shown.

**Steps and expected results.**

1. Presses the first tile, the save of this device: That save is kept. The card is gone. The screen is then "A game: its page".
2. Presses the second tile, the save last synced: The save last synced is kept. The card is gone. The screen is then "A game: its page".
3. Presses X: The highlight moves onto the two tiles.
4. When "Why is the save held back?" is answered "it is blank": The first line says "Blank save".
5. When "Why is the save held back?" is answered "it is smaller": The first line says "Smaller save".
6. When "Why is the save held back?" is answered "files are missing": The first line says "Missing files".
7. When "Why is the save held back?" is answered "it changed a lot": The first line says "Major change".
8. When "Why is the save held back?" is answered "another format": The first line says "Different format".
9. When "Why is the save held back?" is answered "it is older": The first line says "Older save".
10. When "Is a save picked?" is answered "yes": The card is gone. The screen is then "A game: its page".
11. When "Is a save picked?" is answered "no": The save stays held back. The card stays.

**TC-FLOW-APP-023.** A game: several discs.

**Precondition.** The screen of drawing game 4 is shown.

**Steps and expected results.**

1. Presses X, Cancel, on the bottom card: The download stops. The card is gone. "Download" stands beside "Delete" again. No other Cancel is on the page. The screen is then "A game: several discs, before the download".
2. Presses B, Back: Back one level. The screen is then "An emulator: grid view".
3. Presses A on the save in use: Nothing.
4. When "Are all discs here?" is answered "yes": The page is like any other game's. The screen is then "A game: its page".
5. When "Are all discs here?" is answered "no": The line with the size says how many are here, such as "1 of 2 discs". The top part offers "Download" beside "Delete". Before the download no bottom card is up. The screen is then "A game: several discs, before the download".
6. When "Is Download pressed?" is answered "yes": The bottom card shows the game, the disc and its size, then "Downloading" with a bar, and Cancel. "Download" is not shown while it runs. "Delete" keeps its place. The mark is the arrow down.
7. When "Is Download pressed?" is answered "no": The page stays as it is.
8. When "Download finished?" is answered "yes": The card is gone. With all discs here, the page is like any other game's. The screen is then "A game: its page".
9. When "Download finished?" is answered "still running": The card shows the bar. To press: Cancel, with X.
10. When "Download finished?" is answered "failed": The card shows the game, "Not downloaded" and the one reason, such as "Not enough storage", with Retry. The screen is then "A game: a download failed".

**TC-FLOW-APP-024.** A game: the game is still open.

**Precondition.** The screen of drawing game 6a is shown.

**Steps and expected results.**

1. When "Is the game closed?" is answered "yes": The card goes. The restore does not start by itself. The row shows "Restore", and the player presses it again. The screen is then "A game: its page".
2. When "Is the game closed?" is answered "no": The card stays: "Game still open", "Close it to restore". Nothing to press.

**TC-FLOW-APP-025.** A game: the server is not reached.

**Precondition.** The screen of drawing game 6b is shown.

**Steps and expected results.**

1. When "Is the server back?" is answered "yes": The saves sync. The card is gone. The screen is then "A game: its page".
2. When "Is the server back?" is answered "no": The card stays: "Server not reached", "Saves sync when it is back". Nothing to press.

**TC-FLOW-APP-026.** A game: a sync failed.

**Precondition.** The screen of drawing game 6c is shown.

**Steps and expected results.**

1. When "Did the next try go through?" is answered "yes": The save is synced. The card is gone. The screen is then "A game: its page".
2. When "Did the next try go through?" is answered "no": The card stays: "Sync failed", "Trying again by itself". Nothing to press.

**TC-FLOW-APP-027.** A game: no save yet.

**Precondition.** The screen of drawing game 7 is shown.

**Steps and expected results.**

1. Presses B, Back: Back one level, to the emulator as it was left. The screen is then "An emulator: grid view".
2. Presses A on Delete: The warning comes up, over the page. The screen is then "An emulator: Delete and its warning".
3. Moves the highlight toward the line: Nothing. The line cannot be pressed. The highlight stays on "Delete".
4. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search, no View and no gear.
5. When "Is a first save made?" is answered "yes": When the page is opened again, the save is in the list, and the mark is the tick with "Synced" and the time. The screen is then "A game: its page".
6. When "Is a first save made?" is answered "no": The place of the saves shows the one line "No saves yet". The game carries the gray mark and "No save yet".
7. When "Is a first save made?" is answered "its saves cannot be synced": The game says "Not supported", and its saves stay on this device. The screen is then "A game: not supported".
8. When "Saved in another emulator?" is answered "yes": A line "Also in" with that emulator's name stands above "Delete". A on it opens the same game's page in that emulator. The screen is then "A game: its page".
9. When "Saved in another emulator?" is answered "no": No such line.
10. When "Anything for the bottom card?" is answered "yes": It comes up as on any game's page. The screen is then "A game: its page".
11. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-028.** A game: a download failed.

**Precondition.** The screen of drawing game 8a is shown.

**Steps and expected results.**

1. Presses X, Retry: The download starts again. The card shows the bar and Cancel. The screen is then "An emulator: On server, downloads running".
2. Presses B, Back: Back one level. The card stays up.
3. When "Does the retry go through?" is answered "yes, a game from "On server"": The game shows a bar in the place of its size. The card says "Downloading" with the bar and Cancel. The screen is then "An emulator: On server, downloads running".
4. When "Does the retry go through?" is answered "yes, a disc of this game": The card shows the game, the disc and its size, then "Downloading" with a bar, and Cancel. The screen is then "A game: several discs".
5. When "Does the retry go through?" is answered "no": The card stays: the game with its console and size, "Not downloaded" and the one reason, such as "Not enough storage", with Retry.
6. When "Is the card left alone?" is answered "yes": It stays up on every page until Retry is pressed, also after the app was closed.
7. When "Is the card left alone?" is answered "a more pressing matter": That card comes first. The row "Not downloaded" in Activity has the same reason. The screen is then "Activity: Saves".
8. When "Several cards at once?" is answered "yes": One card at a time, the most pressing first.
9. When "Several cards at once?" is answered "no": This card is up. Its red mark shows that a download failed.

**TC-FLOW-APP-029.** A game: a restore failed.

**Precondition.** The screen of drawing game 8b is shown.

**Steps and expected results.**

1. Presses X: Nothing. The card has nothing to press.
2. Presses A on the save's row, which shows Restore again: The restore is tried again. The card goes with the press. The screen is then "A game: its page".
3. Presses B, Back: Back one level. The card goes with the press. The screen is then "An emulator: grid view".
4. When "Did the next try work?" is answered "yes": The row shows a bar, then "Restored". Activity has a row "Restored". The screen is then "A game: its page".
5. When "Did the next try work?" is answered "no": The card comes up again: the game, "Not restored" and the one reason, such as "Save folder not reached". The row shows "Restore" and never "Restored".
6. When "Was a save replaced?" is answered "no": The save in use stays as it was.
7. When "Was a save replaced?" is answered "several cards at once": One card at a time, the most pressing first, kept to this game and its emulator.

**TC-FLOW-APP-030.** A game: a Delete was refused.

**Precondition.** The screen of drawing game 8c is shown.

**Steps and expected results.**

1. Presses X: Nothing. The card has nothing to press.
2. Presses any button: The card goes with the next press. The game stays. The screen is then "A game: its page".
3. When "Why was Delete refused?" is answered "the server lacks the game": The card shows the game with its console and size, then "Not deleted" and "The server does not have this game".
4. When "Why was Delete refused?" is answered "the server cannot be asked": The card shows the game with its console and size, then "Not deleted" and "Server not reached".
5. When "Where was Delete pressed?" is answered "on the game's page": The page stays as it was, with the game and its saves. The screen is then "A game: its page".
6. When "Where was Delete pressed?" is answered "in the list view": The emulator's page stays as it was, with the game in its list. The screen is then "An emulator: list view, as it opens".

**TC-FLOW-APP-031.** A game: several discs, before the download.

**Precondition.** The screen of drawing game 9 is shown.

**Steps and expected results.**

1. Presses A on Download: The missing disc is downloaded. The bottom card shows the game, the disc and its size, then "Downloading" with a bar, and Cancel. "Download" is not shown while it runs. "Delete" keeps its place. The screen is then "A game: several discs".
2. Presses A on Delete: The warning comes up, over the page. The screen is then "An emulator: Delete and its warning".
3. Presses A on the save in use: Nothing.
4. Presses B, Back: Back one level, to the emulator as it was left. The screen is then "An emulator: grid view".
5. Presses X: Nothing. No bottom card is up before the download.
6. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search, no View and no gear.
7. When "Are all discs here?" is answered "yes": The page is like any other game's. "Download" is not shown. The screen is then "A game: its page".
8. When "Are all discs here?" is answered "no": The line with the size says how many are here, such as "1 of 2 discs". "Download" stands beside "Delete", to its left. The game carries the tick while its save is synced.
9. When "Does the download start?" is answered "yes": The card comes up with the bar and Cancel. The mark is the arrow down. The screen is then "A game: several discs".
10. When "Does the download start?" is answered "no": The card shows the game, "Not downloaded" and the one reason, with Retry. The screen is then "A game: a download failed".
11. When "More than one disc missing?" is answered "yes": "Download" downloads the missing discs one after another. The card shows the disc that is downloading. The screen is then "A game: several discs".
12. When "More than one disc missing?" is answered "no": The one missing disc is downloaded.

**TC-FLOW-APP-032.** An emulator's settings.

**Precondition.** The screen of drawing settings-emulator 1 is shown.

**Steps and expected results.**

1. Presses B, Back: The emulator's page. The screen is then "An emulator: grid view".
2. Presses A on Sync: The switch flips. It does not ask first. Off: the app leaves this emulator's folder and saves as they are, on the device and on the server. On again: it goes on where it was.
3. Presses A on Saves: The folder browser opens for the saves folder. The screen is then "The folder browser: places to start from".
4. Presses A on Save states: The folder browser opens for the save states folder. Its right piece says "Save states folder". The screen is then "The folder browser: places to start from".
5. Presses A on Access: The Unlock page opens.
6. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search and no View, and the settings are open.
7. When "Has the emulator saved yet?" is answered "yes": The folder rows show the folder, with Change. The screen is then "A folder row: found".
8. When "Has the emulator saved yet?" is answered "no": The folder rows say "Waiting for a first save", with Choose. The screen is then "A folder row: waiting".
9. When "Does a row need the player?" is answered "no": No mark on any row and no bottom card.
10. When "Does a row need the player?" is answered "yes": The row carries the red mark and Unlock or Choose. The bottom card has the same reason and button. The screen is then "A folder row: needs you".
11. When "Does a row need the player?" is answered "two rows at once": One card is up. Unlock comes before Choose. When the first is settled, the card for the next comes up. The screen is then "An emulator's settings: the bottom card".
12. When "Is Sync off?" is answered "yes": The rows keep their folders and their buttons, and no row carries a mark. The one bottom card for this emulator says "Sync off", with "Turn on". It is the same card as on the emulator's page. The screen is then "An emulator: sync switched off".
13. When "Is Sync off?" is answered "no": The rows are as drawn.
14. When "Is the emulator locked?" is answered "yes": "Access" shows "Locked by Android" with the red lock, and its button is "Unlock". The screen is then "An emulator's settings: Access while locked".
15. When "Is the emulator locked?" is answered "no": "Access" shows "Unlocked" and "on this handheld", with "Manage".

**TC-FLOW-APP-033.** An emulator's settings: RetroArch.

**Precondition.** The screen of drawing settings-emulator 2 is shown.

**Steps and expected results.**

1. Presses B, Back: The emulator's page. The screen is then "An emulator: grid view".
2. Presses A on Sync: The switch flips.
3. Moves the highlight onto Saves or Save states: The highlight stops on the row. The row has no button, and A does nothing.
4. Moves the highlight onto a core's row: The highlight stops on the row. The row has no button, and A does nothing.
5. Presses A on Access: The Unlock page opens.
6. When "Did RetroArch change its folder?" is answered "yes": The app follows it by itself. The row shows the new folder. Activity has a row "Folder followed" with the reason.
7. When "Did RetroArch change its folder?" is answered "no": The rows stay as they are.
8. When "Folder and settings reached?" is answered "yes": The rows show the folder and "Set in RetroArch".
9. When "Folder and settings reached?" is answered "no": The row keeps its folder and says "Cannot be reached" in the place of "Set in RetroArch", with the red mark. It has no button, since its folders are set in RetroArch. The one button, Unlock or Choose, is on the bottom card. The screen is then "An emulator's settings: RetroArch needs you".
10. When "Does a core keep its own folder?" is answered "yes": It has a row under Save states, indented, with its folder and count.
11. When "Does a core keep its own folder?" is answered "no": No row for it.

**TC-FLOW-APP-034.** A folder row: found.

**Precondition.** The screen of drawing settings-emulator 4 is shown.

**Steps and expected results.**

1. Presses A on the row: The folder browser opens, on the places to start from. The screen is then "The folder browser: places to start from".
2. When "Is the folder still reached?" is answered "yes": The row stays: the folder and how many saves. No mark.
3. When "Is the folder still reached?" is answered "no": The row says "Cannot be reached" with the red mark and Choose. The screen is then "A folder row: needs you".
4. When "Five openings, no new save?" is answered "yes": The emulator was opened five times, each at least twelve hours after the one before, and no save changed. The row says "No new saves here" with the red mark and Choose. The screen is then "A folder row: needs you".
5. When "Five openings, no new save?" is answered "no": Nothing is shown.

**TC-FLOW-APP-035.** A folder row: waiting.

**Precondition.** The screen of drawing settings-emulator 5 is shown.

**Steps and expected results.**

1. Presses A on the row: The folder browser opens, on the places to start from. The screen is then "The folder browser: places to start from".
2. When "Is a first save made?" is answered "yes": The app finds the folder. The row shows it. The screen is then "A folder row: found".
3. When "Is a first save made?" is answered "in 2 folders": The row says "Found in 2 folders" with the red mark and Choose. The screen is then "A folder row: needs you".
4. When "Is a first save made?" is answered "no": The row stays. No mark. Nothing is asked.

**TC-FLOW-APP-036.** A folder row: needs you.

**Precondition.** The screen of drawing settings-emulator 6 is shown.

**Steps and expected results.**

1. Presses A on the locked row: The Unlock page opens. Unlock is done once, for every locked emulator.
2. Presses A on the row found in 2 folders: The folder browser opens. The screen is then "The folder browser: places to start from".
3. Presses A on the row that cannot be reached: The folder browser opens. The screen is then "The folder browser: places to start from".
4. Presses A on the row with no new saves: The folder browser opens. The screen is then "The folder browser: places to start from".
5. When "Is the row settled?" is answered "yes": The row shows the folder. The mark and the bottom card are gone. The screen is then "A folder row: found".
6. When "Is the row settled?" is answered "no": The row keeps its mark. The bottom card has the same reason and button. The screen is then "An emulator's settings: the bottom card".

**TC-FLOW-APP-037.** An emulator's settings: the bottom card.

**Precondition.** The screen of drawing settings-emulator 7a is shown.

**Steps and expected results.**

1. Presses X, Unlock: The Unlock page opens.
2. When "Which reason does the row give?" is answered "locked by Android": The emulator, "Saves locked by Android" and the red lock, then "Not synced" and "Unlock to sync its saves", with Unlock.
3. When "Which reason does the row give?" is answered "one of the Choose reasons": The emulator, its reason and the red mark, then "Not synced" and "Choose its save folder", with Choose. X opens the folder browser. The screen is then "The folder browser: places to start from".
4. When "Which reason does the row give?" is answered "two rows at once": One card is up. Unlock comes before Choose. When the first is settled, the card for the next comes up.
5. When "Which reason does the row give?" is answered "no row needs the player": No card for this emulator. The screen is then "An emulator's settings".

**TC-FLOW-APP-038.** An emulator's settings: Access while locked.

**Precondition.** The screen of drawing settings-emulator 8 is shown.

**Steps and expected results.**

1. Presses A on Access: The Unlock page opens. Unlock is done once and opens every locked emulator together.
2. Presses X, Unlock, on the bottom card: The same page opens. The card has the same reason and the same button as the row.
3. Presses B, Back: The emulator's page. Nothing is listed, and the same card is up there. The screen is then "An emulator: not ready".
4. When "Is the emulator unlocked now?" is answered "yes": "Access" shows "Unlocked" and "on this handheld", with "Manage". The red lock and the bottom card are gone. The screen is then "An emulator's settings".
5. When "Is the emulator unlocked now?" is answered "no": The row stays: "Locked by Android" with the red lock and "Unlock". The bottom card stays. The screen is then "An emulator's settings: the bottom card".
6. When "Are the folder rows locked too?" is answered "yes": Each says "Locked by Android" with the red lock and has "Unlock". One Unlock opens them all. The screen is then "A folder row: needs you".
7. When "Are the folder rows locked too?" is answered "no": The folder rows are as they were.

**TC-FLOW-APP-039.** An emulator's settings: RetroArch needs you.

**Precondition.** The screen of drawing settings-emulator 9 is shown.

**Steps and expected results.**

1. Presses X, Choose: The folder browser opens at once, for RetroArch's save folder. The screen is then "The folder browser: places to start from".
2. Moves the highlight onto Saves: The highlight stops on the row. The row has no button, and A does nothing. The one button is on the bottom card.
3. Moves the highlight onto Save states: The highlight stops on the row. The row has no button, and A does nothing.
4. Presses A on Sync: The switch flips. It does not ask first. With "Sync" off no row carries a mark, and the one card says "Sync off", with "Turn on".
5. Presses A on Access: The Unlock page opens.
6. Presses B, Back: The emulator's page. The same card is up there, and the gear carries a red dot. The screen is then "An emulator: not ready".
7. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search and no View, and the settings are open.
8. When "Which button is on the card?" is answered "a folder cannot be reached": The card shows "RetroArch", "Saves cannot be reached" and the red mark, then "Not synced" and "Choose its save folder", with Choose.
9. When "Which button is on the card?" is answered "the SD card is out": The card shows "RetroArch", "Saves cannot be reached" and the gray hourglass, then "Not synced" and "SD card not found". Nothing to press. The screen is then "Any page: the SD card is out".
10. When "Which button is on the card?" is answered "locked by Android": The card shows "RetroArch", "Saves locked by Android" and the red lock, then "Not synced" and "Unlock to sync its saves", with Unlock.
11. When "Is the row settled?" is answered "yes": The row shows the folder and "Set in RetroArch". The mark and the bottom card are gone. The screen is then "An emulator's settings: RetroArch".
12. When "Is the row settled?" is answered "no": The row keeps its folder, "Cannot be reached" and the red mark. The card stays.
13. When "Is it a core's row?" is answered "yes": The core's row shows the folder, under it "Cannot be reached", and the red mark. It has no button.
14. When "Is it a core's row?" is answered "no": The cores' rows are as they were.

**TC-FLOW-APP-040.** The folder browser: places to start from.

**Precondition.** The screen of drawing browser 1 is shown.

**Steps and expected results.**

1. Presses A on a place: The place opens. Its folders are listed. The screen is then "The folder browser: inside a folder".
2. Presses A on SD card: The place opens.
3. Presses A on App storage: The place opens, if it can be opened.
4. Presses B, Back: Back to the page the browser was opened from. Nothing is changed.
5. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search and no View.
6. When "Can the place be opened?" is answered "yes": Its folders are listed, those that hold saves first. The screen is then "The folder browser: inside a folder".
7. When "Can the place be opened?" is answered "no": The bottom card says "Cannot be opened". The screen is then "The folder browser: a place cannot be opened".
8. When "Does the handheld have an SD card?" is answered "yes": The four places, the one this emulator normally saves in first. No bottom card.
9. When "Does the handheld have an SD card?" is answered "no": The two places on the SD card are not listed.
10. When "Is app storage still being asked for?" is answered "yes": The other places are there at once and can be opened. What is found joins the list, and the highlight stays where it is.
11. When "Is app storage still being asked for?" is answered "no": Every place is listed.
12. When "Was it opened from the emulator's settings?" is answered "yes": Back carries the emulator's icon and name.
13. When "Was it opened from the emulator's settings?" is answered "no, from a bottom card or Disko": Back has no name, and the emulator's icon and name stand at the right, before "Saves folder".
14. When "Which folder is being chosen?" is answered "a saves folder": The right piece says "Saves folder". A folder says how many saves the app finds in it. The screen is then "The folder browser: inside a folder".
15. When "Which folder is being chosen?" is answered "a save states folder": The right piece says "Save states folder". A folder says how many save states the app finds in it. The screen is then "The folder browser: a save states folder".
16. When "Which folder is being chosen?" is answered "a games folder": Opened from Settings, Back says "Settings" at the places to start from. The right piece says "Add folder", or the name of the folder that is changed. A folder says how many games the app finds in it. The screen is then "The folder browser: add a games folder".

**TC-FLOW-APP-041.** The folder browser: inside a folder.

**Precondition.** The screen of drawing browser 2 is shown.

**Steps and expected results.**

1. Presses A on a folder: The folder opens. The screen is then "The folder browser: the folder that holds the saves".
2. Presses A on a dimmed folder: The folder opens. The card says "No saves here". The screen is then "The folder browser: no saves here".
3. Taps a step of the way walked: That folder is shown. The highlight never stands on a step.
4. Presses X, Select: The folder stood in is chosen. The app looks for saves in it and below it. The page the browser was opened from is shown again. In the emulator's settings the folder row is found: it shows the chosen folder, and how many saves when there are some. The screen is then "A folder row: found".
5. Presses B, Back: Up one folder.
6. When "Are the folders counted?" is answered "yes": Those that hold saves stand first, and each row has its count.
7. When "Are the folders counted?" is answered "not yet": The names are there, A to Z, and the counts are filled in as they come. The card is this folder, with "Counting". The screen is then "The folder browser: being counted".
8. When "Where are the saves?" is answered "in folders below": The card shows the count and "in the folders below", with the folder mark.
9. When "Where are the saves?" is answered "in this folder": The card shows the count and "in this folder", with the tick. The screen is then "The folder browser: the folder that holds the saves".
10. When "Where are the saves?" is answered "none here or below": The card says "No saves here". The screen is then "The folder browser: no saves here".
11. When "Where are the saves?" is answered "an added save states folder": The card shows the count, with Remove and Select. The screen is then "The folder browser: an added save states folder".
12. When "Is it the top of a storage?" is answered "yes": It has no card of its own and no Select. A storage is not a folder to take.
13. When "Is it the top of a storage?" is answered "no": The card is the folder stood in.
14. When "May the app read the folder?" is answered "yes": The row says how many saves or files it holds, or "empty".
15. When "May the app read the folder?" is answered "no": The folder is not listed. An emulator's own storage is reached through the two App storage places.
16. When "Another matter needs the card?" is answered "yes": The card stays the folder's. The other card comes up on the page the player goes back to.
17. When "Another matter needs the card?" is answered "no": The card is the folder stood in.

**TC-FLOW-APP-042.** The folder browser: the folder that holds the saves.

**Precondition.** The screen of drawing browser 3 is shown.

**Steps and expected results.**

1. Presses X, Select: This folder is chosen. The app looks for saves in it and below it. The page the browser was opened from is shown again, with the row found. Choosing another folder than the one in use does not ask first. The saves in the folder left behind stay where they are. The screen is then "A folder row: found".
2. Presses A on a folder: The folder opens. A folder that holds no folders has no rows. The way walked and the card with Select are there, and the highlight stands on nothing. With Remove on the card it stands there.
3. Taps a step of the way walked: That folder is shown. The highlight never stands on a step. The screen is then "The folder browser: inside a folder".
4. Taps the first step: That folder is shown.
5. Presses B, Back: Up one folder. The screen is then "The folder browser: inside a folder".
6. When "Is the way longer than its line?" is answered "yes": It wraps onto a second line.
7. When "Is the way longer than its line?" is answered "no": The way stands on one line, the step stood in marked.

**TC-FLOW-APP-043.** The folder browser: no saves here.

**Precondition.** The screen of drawing browser 5a is shown.

**Steps and expected results.**

1. Presses X, Select: The folder is chosen. It does not ask first. The app finds the saves there once the emulator writes one. The page the browser was opened from is shown again.
2. When "Is the folder left with B?" is answered "yes": Up one folder. The card is that folder's. The screen is then "The folder browser: inside a folder".
3. When "Is the folder left with B?" is answered "no": The card stays.

**TC-FLOW-APP-044.** The folder browser: an added save states folder.

**Precondition.** The screen of drawing browser 5b is shown.

**Steps and expected results.**

1. Presses down from the last row, onto Remove, and presses A: The app no longer looks in that folder for save states. The folder and its files stay on the handheld. It does not ask first.
2. Presses X, Select: This folder is chosen. The app looks for save states in it and below it. The page the browser was opened from is shown again.

**TC-FLOW-APP-045.** The folder browser: a place cannot be opened.

**Precondition.** The screen of drawing browser 5c is shown.

**Steps and expected results.**

1. When "Connected to Wi-Fi once?" is answered "yes": The card is gone. The place opens when it is pressed. The screen is then "The folder browser: places to start from".
2. When "Connected to Wi-Fi once?" is answered "no": The card stays: "Cannot be opened", "Connect to Wi-Fi once". Nothing to press.

**TC-FLOW-APP-046.** The folder browser: a save states folder.

**Precondition.** The screen of drawing browser 6 is shown.

**Steps and expected results.**

1. Presses A on a folder: The folder opens. The card counts its save states, such as "4 save states", with "in this folder" and the tick.
2. Presses A on a dimmed folder: The folder opens. The app finds no save states in it, and the card says "No save states here". The screen is then "The folder browser: no save states here".
3. Taps a step of the way walked: That folder is shown. The highlight never stands on a step.
4. Presses X, Select: The folder stood in is chosen. The app looks for save states in it and below it. The emulator's settings are shown again, with the "Save states" row found. The screen is then "A folder row: found".
5. Presses B, Back: Up one folder. From the first folder that is the places to start from. The screen is then "The folder browser: places to start from".
6. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search and no View.
7. When "Where are the save states?" is answered "in folders below": The card shows the count and "in the folders below", with the folder mark.
8. When "Where are the save states?" is answered "in this folder": The card shows the count and "in this folder", with the tick.
9. When "Where are the save states?" is answered "none here or below": The card says "No save states here". A folder that holds none says how many files it holds, as any other. The screen is then "The folder browser: no save states here".
10. When "Where are the save states?" is answered "an added save states folder": The card shows the count, with Remove and Select. The screen is then "The folder browser: an added save states folder".

**TC-FLOW-APP-047.** The folder browser: a games folder, changed.

**Precondition.** The screen of drawing browser 7 is shown.

**Steps and expected results.**

1. Presses down from the last row, onto Remove, and presses A: The app no longer looks in that folder for games. The folder and its games stay on the handheld. It does not ask first. The "Games" part of Settings is shown again without that folder. The screen is then "Settings: Games".
2. Presses X, Select: The folder stood in takes the place of that row's folder. The "Games" part of Settings is shown again. The screen is then "Settings: Games, several folders".
3. Presses A on a folder: The folder opens. The card says how many games the app finds, with "in this folder".
4. Presses A on a dimmed folder: The folder opens. The app finds no games in it. The card has Select.
5. Taps a step of the way walked: That folder is shown. The highlight never stands on a step.
6. Presses B, Back: Up one folder. On the places to start from, B goes back to "Games" in Settings, and nothing is changed. The screen is then "The folder browser: places to start from".
7. Presses LB, RB, Y, Select or Start: Nothing. This page has no tabs, no Search and no View.
8. When "Is the folder in use?" is answered "yes": "Remove" stands on the card beside "Select".
9. When "Is the folder in use?" is answered "no": The card has "Select" and nothing else.
10. When "Was it the last games folder?" is answered "yes": In "Games", "Games folder" says "No games folder" and has Choose. On the other pages the bottom card says "Games not found", with Choose. The screen is then "Settings: Games".
11. When "Was it the last games folder?" is answered "no": "Games" lists the folders that are left. The screen is then "Settings: Games".

**TC-FLOW-APP-048.** The folder browser: no save states here.

**Precondition.** The screen of drawing browser 8 is shown.

**Steps and expected results.**

1. Presses X, Select: The folder is chosen. It does not ask first. The app finds the save states there once the emulator writes one. The emulator's settings are shown again, with the "Save states" row found. The screen is then "A folder row: found".
2. When "Is the folder left with B?" is answered "yes": Up one folder. The card is that folder's. The screen is then "The folder browser: a save states folder".
3. When "Is the folder left with B?" is answered "no": The card stays.

**TC-FLOW-APP-049.** Activity.

**Precondition.** The screen of drawing activity 1 is shown.

**Steps and expected results.**

1. Presses A on a row about a game: That game's page opens, in the emulator it was played in. When the game is not on this device, that emulator opens on its "On server" tab. B leads back to the row. The screen is then "A game: its page".
2. Presses A on a row about an emulator: That emulator opens. The screen is then "An emulator: grid view".
3. Presses Y, or taps Filter: The menu of Filter opens under it, with the highlight on the choice that is on. The screen is then "Activity: the menu of Filter".
4. Presses LB: Home. The screen is then "Home: grid view".
5. Presses RB: Settings. The screen is then "Settings".
6. Presses Select: Nothing. Activity has one view.
7. Taps Disko, top left: Nothing. He cannot be pressed, and the highlight never stands on him.
8. When "Has the app done anything yet?" is answered "yes": One row for each thing, by day, the newest first.
9. When "Has the app done anything yet?" is answered "no": The page shows the one line "No activity". Filter is there. The screen is then "Activity: nothing in it".
10. When "Is a day older than yesterday?" is answered "yes": Its heading is its date, the weekday and the day, such as "Monday, December 21". The screen is then "Activity: older days and "Sync on"".
11. When "Is a day older than yesterday?" is answered "no": Its heading is "Today" or "Yesterday".
12. When "Is the emulator of a row not installed?" is answered "yes": Nothing opens. "Not installed" stands in the row for a moment, in the place of what happened.
13. When "Is the emulator of a row not installed?" is answered "no": The row opens what it is about.
14. When "Did the app find a games folder?" is answered "yes": A row "Folder added" with its name and where it is. A on it opens the part Games of Settings, and B leads back to the row. The screen is then "Settings: Games".
15. When "Did the app find a games folder?" is answered "no": No such row.
16. When "Same thing several times on end?" is answered "yes": One row, with the number after the word, such as "Uploaded ×3". It shows the time of the last of them.
17. When "Same thing several times on end?" is answered "no": One row each.
18. When "Anything for the bottom card?" is answered "yes": It comes up as on every page. X presses its button.
19. When "Anything for the bottom card?" is answered "no": No card. No row has a button.

**TC-FLOW-APP-050.** Activity: Saves.

**Precondition.** The screen of drawing activity 2 is shown.

**Steps and expected results.**

1. Presses Y, or taps the button, which says the choice that is on: The menu opens, with the highlight on "Saves". "All" brings back every row. The screen is then "Activity: the menu of Filter".
2. Presses A on a row about a game: That game's page opens, in the emulator it was played in. When the game is not on this device, that emulator opens on its "On server" tab. B leads back to the row. The screen is then "A game: its page".
3. Presses A on the row about the server: The part Server of Settings opens. B leads back to the row. The screen is then "Settings: Server".
4. Presses LB: Home. The screen is then "Home: grid view".
5. Presses RB: Settings. The screen is then "Settings".
6. When "Did anything go wrong?" is answered "yes": A row in red for each, with its one reason, among the others. No row has a button.
7. When "Did anything go wrong?" is answered "no": Only the other rows.
8. When "Does it still need the player?" is answered "yes": It is in the bottom card, on Home and at Disko, with its button. The screen is then "Home: grid view".
9. When "Does it still need the player?" is answered "no": The row is a record only. It stays as it is once the problem is settled. What happened after it is a row of its own.

**TC-FLOW-APP-051.** Activity: nothing in it.

**Precondition.** The screen of drawing activity 4 is shown.

**Steps and expected results.**

1. Presses Y, or taps Filter: The menu opens, with the highlight in it. A choice without rows shows the same one line. The screen is then "Activity: the menu of Filter".
2. Presses the D-pad or A: Nothing. The line cannot be pressed, and the highlight stands on nothing.
3. Presses LB: Home. The screen is then "Home: grid view".
4. Presses RB: Settings. The screen is then "Settings".
5. Presses Select: Nothing. Activity has one view.
6. Taps Disko, top left: Nothing. He cannot be pressed, and the highlight never stands on him.
7. When "Has the app done anything now?" is answered "yes": One row for it, under "Today". The screen is then "Activity".
8. When "Has the app done anything now?" is answered "no": The page is the one line "No activity".
9. When "Anything for the bottom card?" is answered "yes": It comes up as on every page. X presses its button.
10. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-052.** Activity: older days and "Sync on".

**Precondition.** The screen of drawing activity 5 is shown.

**Steps and expected results.**

1. Presses A on the row "Sync on": That emulator opens. The screen is then "An emulator: grid view".
2. Presses A on the row "Sync off": That emulator opens, as it stands now. The row is a record. The screen is then "An emulator: grid view".
3. Presses A on a row about a game: That game's page opens, in the emulator it was played in. When the game is not on this device, that emulator opens on its "On server" tab. B leads back to the row. The screen is then "A game: its page".
4. Presses Y, or taps Filter: The menu opens. "Sync off" and "Sync on" stand under "All" only. The screen is then "Activity: the menu of Filter".
5. Presses LB: Home. The screen is then "Home: grid view".
6. Presses RB: Settings. The screen is then "Settings".
7. Presses Select: Nothing. Activity has one view.
8. When "How old is the day?" is answered "today or yesterday": Its heading is "Today" or "Yesterday".
9. When "How old is the day?" is answered "older": Its heading is its date, the weekday and the day, such as "Monday, December 21".
10. When "How old is the day?" is answered "more than thirty days": Its rows leave the record without a word.
11. When "Is an emulator turned on again?" is answered "yes": A row of its own: the emulator's mark and name, no second line, and "Sync on". The row "Sync off" stays as it is.
12. When "Is an emulator turned on again?" is answered "no": The row "Sync off" is the last about it. The screen is then "An emulator: sync switched off".
13. When "Anything for the bottom card?" is answered "yes": It comes up as on every page. X presses its button.
14. When "Anything for the bottom card?" is answered "no": No card. No row has a button.

**TC-FLOW-APP-053.** Settings.

**Precondition.** The screen of drawing settings 1 is shown.

**Steps and expected results.**

1. Presses A on Server: That part opens. The screen is then "Settings: Server".
2. Presses A on Emulators: That part opens. The screen is then "Settings: inside a part, Emulators".
3. Presses A on Games: That part opens. The screen is then "Settings: Games".
4. Presses A on Appearance: That part opens. The screen is then "Settings: Appearance".
5. Presses A on Permissions: That part opens. The screen is then "Settings: Permissions".
6. Presses A on Help: That part opens. The screen is then "Settings: Help".
7. Presses A on More: That part opens. The screen is then "Settings: More".
8. Presses LB: Activity. The screen is then "Activity".
9. Presses LB twice: Home. The screen is then "Home: grid view".
10. When "Is a permission still to allow?" is answered "yes, one that sync needs": Permissions says how many, such as "2 to allow", with the red mark before it.
11. When "Is a permission still to allow?" is answered "yes, only others": Permissions says how many, without a mark.
12. When "Is a permission still to allow?" is answered "no": No mark. The row says "All allowed".
13. When "Server, emulators, games found?" is answered "yes": Each row says how it stands in a few words.
14. When "Server, emulators, games found?" is answered "some emulators locked": "Emulators" says how many, such as "4 found · 2 locked", with the red lock before it. The screen is then "Settings: Emulators, app storage locked".
15. When "Server, emulators, games found?" is answered "no server connected": "Server" says "Not connected" and carries the red mark.
16. When "Server, emulators, games found?" is answered "no emulator found": "Emulators" says "No emulators found".
17. When "Server, emulators, games found?" is answered "no games folder": "Games" says "No games folder".
18. When "Anything for the bottom card?" is answered "yes": It comes up as on every page. An emulator that needs the player is not settled in Settings. The card carries Unlock or Choose, and one press leads to the Unlock page or to the folder browser. A part whose own row has the button leaves the card out.
19. When "Anything for the bottom card?" is answered "no": No card.

**TC-FLOW-APP-054.** Settings: inside a part, Emulators.

**Precondition.** The screen of drawing settings 2 is shown.

**Steps and expected results.**

1. Presses B, Back: The seven rows, with the highlight on the row that was opened. The screen is then "Settings".
2. Presses A on App storage: Nothing. It is unlocked, and the row has no button.
3. Presses A on Save states: The switch flips, for all supported emulators. The row says "On" or "Off".
4. Presses A on Disko: His own page opens. The screen is then "Settings: Disko".
5. Presses left or right on Earlier saves: Left is minus, right is plus. The number stands between the two. It is one of four numbers: 5, 10, 20 or 50. At 5 minus is dimmed, and at 50 plus is dimmed.
6. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back to the seven rows first.
7. When "Is the number made smaller?" is answered "yes": A warning asks first, with Cancel highlighted. It names the number, as in "Keep 5?", with Cancel and "Keep fewer". It comes at the first press of minus. Further presses of minus do not ask again while the player stays in the part. The screen is then "Settings: the warning for fewer earlier saves".
8. When "Is the number made smaller?" is answered "no": The number changes at once.
9. When "Is app storage unlocked?" is answered "yes": The row says "Unlocked" and has no button.
10. When "Is app storage unlocked?" is answered "no emulator needs it": The row says "Not needed" and has no button. The screen is then "Settings: Emulators, nothing to unlock".
11. When "Is app storage unlocked?" is answered "no": The row says "Locked by Android" with the red lock. Its button is Unlock, which opens the Unlock page. The screen is then "Settings: Emulators, app storage locked".
12. When "Is Disko switched off?" is answered "yes": His row says "Off · saves still sync". The screen is then "Settings: Emulators, nothing to unlock".
13. When "Is Disko switched off?" is answered "no": His row says "On · while an emulator is open".

**TC-FLOW-APP-055.** Settings: Server.

**Precondition.** The screen of drawing settings 3a is shown.

**Steps and expected results.**

1. Presses A on Address: The server page opens, by itself, showing the server that is connected, with "Use another" (Setup, drawing 3.14).
2. Presses A on Server website: The server's website opens in the browser.
3. Moves the highlight onto Devices: Nothing to press. One line for each device: its name, and its last save at the right.
4. When "Opened from a row of Activity?" is answered "yes": B leads back to that row. The screen is then "Activity".
5. When "Opened from a row of Activity?" is answered "no": B leads back to the seven rows. The screen is then "Settings".
6. When "Is a server connected?" is answered "yes": Address shows it. Devices lists each device.
7. When "Is a server connected?" is answered "it no longer accepts this device": A row "Server" stands first, with the red mark, "Not connected" and Connect. The screen is then "Settings: Server, it no longer accepts this device".
8. When "Is a server connected?" is answered "no": "Address" says "Not connected", carries the red mark and has the button Connect, which opens the server page. "Server website" and "Devices" are not shown. The screen is then "Settings: Server, no server connected".

**TC-FLOW-APP-056.** Settings: Games.

**Precondition.** The screen of drawing settings 3b is shown.

**Steps and expected results.**

1. Presses A on a games folder: The folder browser opens in that folder, with Remove and Select in view. Its right piece is the folder's name. The screen is then "The folder browser: a games folder, changed".
2. Presses A on Add folder: The folder browser opens, named "Add folder". "Select" there adds the folder to the games folders. The screen is then "The folder browser: add a games folder".
3. Presses A on Set up game library: The game library page of setup opens, by itself. Leaving that page leads back to "Games".
4. When "Did the app find a folder by itself?" is answered "yes": It has its row here like any other, and Activity has a row "Folder added". One that was taken away is not added again by the app.
5. When "Did the app find a folder by itself?" is answered "no": The rows stay as they are.
6. When "How many games folders?" is answered "one": One row, named by the folder, with the icon of its storage and how many games are in it. Under it stand "Add folder" and "Set up game library".
7. When "How many games folders?" is answered "several": One such row for each, with "Change". Under them stand "Add folder" and "Set up game library". A folder is taken away in the folder browser. The screen is then "Settings: Games, several folders".
8. When "How many games folders?" is answered "none found": "Games folder" says "No games folder" and has the button Choose, which opens the folder browser. The screen is then "The folder browser: add a games folder".
9. When "Has the folder been read yet?" is answered "yes": Its row says how many games are in it. "0 games" is said only then.
10. When "Has the folder been read yet?" is answered "no, it was just added": Its row says "reading" in the place of the number, as in "ROMs" with "reading".

**TC-FLOW-APP-057.** Settings: Appearance.

**Precondition.** The screen of drawing settings 3c is shown.

**Steps and expected results.**

1. Presses A on Theme: The other one is taken. The look changes at once.
2. Presses right on Theme, or taps Light: The choice moves. The look changes at once. The chosen one is marked.
3. Presses left on Theme, or taps Dark: The choice moves. The look changes at once. The chosen one is marked.
4. Presses left or right on Color, or taps one of the eight colors: The choice moves. The look changes at once. The chosen one is marked. A goes to the next color, and from the last to the first.

**TC-FLOW-APP-058.** Settings: Permissions.

**Precondition.** The screen of drawing settings 3d is shown.

**Steps and expected results.**

1. Presses A on Background: Android's own screen opens. Back in the app, an allowed row has a gray check and "Allowed", and no button.
2. Presses A on Usage access: Android's own screen opens, the same for this row.
3. Presses A on a row that is allowed: Nothing. It has nothing to press.
4. When "Can sync do without it?" is answered "no: Files, Background": While it is to allow, the row has the red mark and Allow.
5. When "Can sync do without it?" is answered "yes: the other three": While it is to allow, the row has Allow and no mark.

**TC-FLOW-APP-059.** Settings: More.

**Precondition.** The screen of drawing settings 3e is shown.

**Steps and expected results.**

1. Presses A on Setup: Setup opens again. Nothing is erased.
2. Presses A on Sign out: A warning asks first, with Cancel highlighted: "Sign out?", "The app forgets the server. Your saves, games and earlier saves stay.", with Cancel and "Sign out". The screen is then "Settings: the Sign out warning".
3. Presses A on Reset app: The warning comes up. The screen is then "Settings: the warning".
4. Presses A on About: About opens, with Back and "More", and "About" on the right. It holds two rows: the app's name with its version, and "License". The screen is then "Settings: About".
5. When "Is a server connected?" is answered "yes": The row "Sign out" has its button.
6. When "Is a server connected?" is answered "no": The row "Sign out" says "Not connected" and has Connect. The screen is then "Settings: More, no server connected".

**TC-FLOW-APP-060.** Settings: the warning.

**Precondition.** The screen of drawing settings 4 is shown.

**Steps and expected results.**

1. Presses A on Cancel, or B: The warning closes. Nothing is forgotten. Cancel is highlighted first. The screen is then "Settings: More".
2. Moves to Reset and presses A: The app forgets the server, the folders, Unlock and the earlier saves it kept. The saves and games stay. The warning closes, and "More" is shown, with "Not connected" and Connect on the row "Sign out". The screen is then "Settings: More, no server connected".
3. When "Is the button pressed a second time?" is answered "yes": Nothing more. No act is confirmed by a second press.
4. When "Is the button pressed a second time?" is answered "no": The warning waits in the middle, the page behind it dimmed.

**TC-FLOW-APP-061.** Settings: Games, several folders.

**Precondition.** The screen of drawing settings 5 is shown.

**Steps and expected results.**

1. Presses A on the first folder: The folder browser opens in that folder. "Select" puts the folder stood in in the place of this row's folder. The screen is then "The folder browser: a games folder, changed".
2. Presses A on the second folder: The folder browser opens in that folder, the same for this row. The screen is then "The folder browser: a games folder, changed".
3. Presses A on Add folder: The folder browser opens, named "Add folder". "Select" there adds the folder to the games folders. The screen is then "The folder browser: add a games folder".
4. Presses A on Set up game library: The game library page of setup opens, by itself. Leaving that page leads back to "Games".
5. Presses B, Back: The seven rows, with the highlight on "Games". The row says the number of folders and the games of all of them, such as "2 folders · 4,229 games". The screen is then "Settings".
6. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back to the seven rows first.
7. When "Is a folder to be taken away?" is answered "yes": "Change" on its row, and then "Remove" on the card of that folder in the folder browser. No row of "Games" has a button that removes. The screen is then "The folder browser: a games folder, changed".
8. When "Is a folder to be taken away?" is answered "no": The rows stay as they are.
9. When "How many folders are left?" is answered "several": One row for each.
10. When "How many folders are left?" is answered "one": One row. "Add folder" and "Set up game library" stay under it. The screen is then "Settings: Games".
11. When "How many folders are left?" is answered "none": "Games folder" says "No games folder" and has the button Choose, which opens the folder browser. The screen is then "Settings: Games".

**TC-FLOW-APP-062.** Settings: About.

**Precondition.** The screen of drawing settings 6 is shown.

**Steps and expected results.**

1. Moves the highlight onto the name: The highlight stops on the row. With no newer version the row has nothing to press, and A does nothing.
2. When "Is a newer version there?" is answered "yes": The row names it and has Update. The screen is then "Settings: About, a newer version".
3. When "Is a newer version there?" is answered "no, or no answer": The row shows the app's version alone. Nothing is said.
4. Moves the highlight onto License: The highlight stops on the row. The row has nothing to press, and A does nothing.
5. Presses B, Back: "More", with the highlight on "About". The screen is then "Settings: More".
6. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back first.
7. When "Is it a development build?" is answered "yes": A third row, "Developer tools", with Open. The screen is then "Settings: Developer tools, development build".
8. When "Is it a development build?" is answered "no": The three rows. The app users get has no developer tools.

**TC-FLOW-APP-063.** Settings: the Sign out warning.

**Precondition.** The screen of drawing settings 7 is shown.

**Steps and expected results.**

1. Presses A on Cancel, or B: The warning closes. Nothing is changed. Cancel is highlighted first. The screen is then "Settings: More".
2. Moves to Sign out and presses A: The app forgets the server. The saves, games and earlier saves stay. The warning closes, and "More" is shown, with "Not connected" and Connect on the row "Sign out". The screen is then "Settings: More, no server connected".
3. When "Is the button pressed a second time?" is answered "yes": Nothing more. No act is confirmed by a second press.
4. When "Is the button pressed a second time?" is answered "no": The warning waits in the middle, the page behind it dimmed.
5. When "Is another server wanted?" is answered "yes": Connect opens the server page, where another server is connected. "Change" beside the address leads there too, with "Use another" (Setup, drawing 3.15).
6. When "Is another server wanted?" is answered "no": The app stays signed out. Saves are not synced until a server is connected.

**TC-FLOW-APP-064.** Settings: the warning for fewer earlier saves.

**Precondition.** The screen of drawing settings 8 is shown.

**Steps and expected results.**

1. Presses A on Cancel, or B: The warning closes. The number stays as it was. Cancel is highlighted first. The screen is then "Settings: inside a part, Emulators".
2. Moves to Keep fewer and presses A: The number goes one step down. Earlier saves beyond the number kept are cleared from this handheld. The saves stay. The warning closes. The screen is then "Settings: inside a part, Emulators".
3. When "Is minus pressed again?" is answered "yes, in the same visit": The number goes down at once. It does not ask again while the player stays in the part. The screen is then "Settings: inside a part, Emulators".
4. When "Is minus pressed again?" is answered "yes, after the part was left": The warning asks again, at the first press of minus.
5. When "Is minus pressed again?" is answered "no": The number stays.
6. When "Is the button pressed a second time?" is answered "yes": Nothing more. No act is confirmed by a second press.
7. When "Is the button pressed a second time?" is answered "no": The warning waits in the middle, the page behind it dimmed. The row still shows the number as it was.

**TC-FLOW-APP-065.** Settings: Server, no server connected.

**Precondition.** The screen of drawing settings 9 is shown.

**Steps and expected results.**

1. Presses A on Address: The server page opens, by itself, with the two ways to a server. Back leads to "Server" (Setup, drawing 3.15).
2. Presses B, Back: The seven rows. "Server" says "Not connected" and carries the red mark. The screen is then "Settings".
3. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back to the seven rows first.
4. When "Is a server connected now?" is answered "yes": "Address" shows the server's address and has "Change". "Server website" and "Devices" are shown. The mark is gone. The screen is then "Settings: Server".
5. When "Is a server connected now?" is answered "no": "Address" says "Not connected" with the red mark and Connect. No bottom card says it here a second time.

**TC-FLOW-APP-066.** Settings: Server, it no longer accepts this device.

**Precondition.** The screen of drawing settings 20 is shown.

**Steps and expected results.**

1. Presses A on Server: The server page opens, by itself, with a code for that same server. Back leads to "Server".
2. Presses A on Address: The warning "Sign out?" comes up. After Sign out the server page opens, for another server. Cancel changes nothing.
3. Presses A on Server website: The server's website opens in the browser.
4. Presses B, Back: The seven rows. "Server" says "Not connected" and carries the red mark. The screen is then "Settings".
5. When "Is the code approved?" is answered "yes": The row "Server" is gone, and "Devices" lists each device. The screen is then "Settings: Server".
6. When "Is the code approved?" is answered "no": The rows stay as they are.

**TC-FLOW-APP-067.** Settings: Emulators, app storage locked.

**Precondition.** The screen of drawing settings 10 is shown.

**Steps and expected results.**

1. Presses A on App storage: The Unlock page opens. Unlock is done once, for all emulators.
2. Presses A on Save states: The switch flips, for all supported emulators. The row says "On" or "Off".
3. Presses A on Disko: His own page opens. The screen is then "Settings: Disko".
4. Presses left or right on Earlier saves: Left is minus, right is plus. A smaller number asks first. The screen is then "Settings: the warning for fewer earlier saves".
5. Presses B, Back: The seven rows. "Emulators" says how many are locked, as in "4 found · 2 locked", with the red lock. The screen is then "Settings".
6. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back to the seven rows first.
7. When "Is app storage unlocked now?" is answered "yes": The row says "Unlocked" and has no button. The red lock is gone. The screen is then "Settings: inside a part, Emulators".
8. When "Is app storage unlocked now?" is answered "no": The row says "Locked by Android" with the red lock and "Unlock". No bottom card says it here a second time.

**TC-FLOW-APP-068.** Settings: Developer tools, development build.

**Precondition.** The screen of drawing settings 11 is shown.

**Steps and expected results.**

1. Presses A on Disko at the edge: Disko is shown at the edge of the screen in the next of his answers, and the row names it. Nothing is changed by it.
2. Presses A on Detailed logging: The switch flips. On: the app also writes into its logs how long the parts of a look take, for one hour, and the row says "On" and the minutes left. After the hour the switch is off again by itself.
3. Presses left or right on No new save: openings: Left is minus, right is plus, one at a time between 1 and 20. At any number but 5 the row adds "usually 5".
4. Presses left or right on No new save: hours apart: Left is minus, right is plus, from 0 to 72 hours. At 0 the row says "Every opening". At any number but 12 the row adds "usually 12".
5. Presses A on Mascot: A page named "Mascot" opens. It shows Disko in each of his seven looks, each with its name. The screen is then "Settings: Mascot".
6. Presses A on Setup: Setup opens again, as from "More". No data is erased.
7. Presses A on Test crash: The app closes at once, as a crash does. It does not ask first. The saves, the games and the settings stay.
8. Presses B, Back: About, with the highlight on "Developer tools". The screen is then "Settings: About".
9. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back first.
10. When "Is a number at its end?" is answered "yes": Minus is dimmed at the lowest number, and plus at the highest. The press does nothing.
11. When "Is a number at its end?" is answered "no": The number goes one step, and the row shows it at once.
12. When "Is it a development build?" is answered "yes": About has the row that opens this page.
13. When "Is it a development build?" is answered "no": There is no way to this page, and it is not in the app.

**TC-FLOW-APP-069.** Settings: Mascot.

**Precondition.** The screen of drawing settings 12 is shown.

**Steps and expected results.**

1. Presses B, Back: Developer tools, with the highlight on "Mascot". The screen is then "Settings: Developer tools, development build".
2. Presses A, or taps a card: Nothing. The cards cannot be pressed, and nothing is highlighted.
3. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back first.
4. When "Which screen is it?" is answered "wide": Four cards in a row, then three. In order: "Playing", "Syncing", "Carrying", "Done", "Decision needed", "Asleep", "Happy".
5. When "Which screen is it?" is answered "nearly square": Three cards in a row, then three, then one, in the same order.

**TC-FLOW-APP-070.** Home: carousel view, an emulator in the middle.

**Precondition.** The screen of drawing home 12 is shown.

**Steps and expected results.**

1. Presses A on the emulator in the middle: The emulator opens, on its Played tab, as a list. The screen is then "An emulator: list view, as it opens".
2. Presses left, or taps Last played: Last played comes to the middle and is the large one. It stays wide at the side and in the middle. The screen is then "Home: carousel view, as Home opens".
3. Presses right, or taps the next card: The next emulator comes to the middle.
4. Presses RB: Activity. The screen is then "Activity".
5. Presses Select, View, top right: The cards as a grid. The view the player chose is kept. The screen is then "Home: grid view".
6. When "What does the middle card add?" is answered "it is an emulator": How many games were played in it, and its last save.
7. When "What does the middle card add?" is answered "it is Last played": Nothing more than its mark, "Last played" and the time. The screen is then "Home: carousel view, as Home opens".

**TC-FLOW-APP-071.** An emulator: the games are being read.

**Precondition.** The screen of drawing emulator 15 is shown.

**Steps and expected results.**

1. Presses B, Back: Home. The screen is then "Home: grid view".
2. Presses RB: The On device tab. It says the same until the games have been read.
3. Presses RB twice: The On server tab. It says the same until the games have been read.
4. When "Have the games been read?" is answered "yes, and there are some": The games are listed. The screen is then "An emulator: list view, as it opens".
5. When "Have the games been read?" is answered "yes, and there are none": The one line of the tab: "No games played" or "No games found".
6. When "Have the games been read?" is answered "not yet": "Reading your games" stays, with the moving bar.
7. When "Does it take longer than a moment?" is answered "yes": The sign comes up after a quarter of a second.
8. When "Does it take longer than a moment?" is answered "no": The games are there and no sign is seen. The screen is then "An emulator: list view, as it opens".

**TC-FLOW-APP-072.** An emulator: On server, server not reached.

**Precondition.** The screen of drawing emulator 16 is shown.

**Steps and expected results.**

1. Presses B, Back: Home. The screen is then "Home: grid view".
2. Presses LB twice: The games played. The screen is then "An emulator: list view, as it opens".
3. Presses LB: The games on this device. The screen is then "An emulator: a game missing on the server".
4. Presses X: Nothing. The card has nothing to press.
5. When "Is the server back?" is answered "yes": The games of the server are listed, and the card goes. The screen is then "An emulator: On server".
6. When "Is the server back?" is answered "no": The line and the card stay. "No games found" is never said while the server cannot be asked.

**TC-FLOW-APP-073.** A game: the saves are being read.

**Precondition.** The screen of drawing game 11 is shown.

**Steps and expected results.**

1. Presses B, Back: Back one level, to the emulator as it was left. The screen is then "An emulator: grid view".
2. Presses A on Delete: The warning comes up, over the page. The screen is then "An emulator: Delete and its warning".
3. When "What does the server answer?" is answered "it holds saves": They are listed, the newest first. The screen is then "A game: its page".
4. When "What does the server answer?" is answered "it holds none": The one line "No saves yet". The screen is then "A game: no save yet".
5. When "What does the server answer?" is answered "it cannot be asked": The one line "Server not reached".
6. When "Is a save on this device?" is answered "yes": It is listed at once, and what the server holds joins it. No sign is shown. The screen is then "A game: its page".
7. When "Is a save on this device?" is answered "no": The sign stands until the server has answered.

**TC-FLOW-APP-074.** The folder browser: being counted.

**Precondition.** The screen of drawing browser 9 is shown.

**Steps and expected results.**

1. Presses A on a folder that is not counted yet: The folder opens, and the card is that folder's at once.
2. Presses X, Select: The folder stood in is chosen. The count is not waited for. The screen is then "A folder row: found".
3. Presses B, Back: Up one folder. The card is that folder's at once.
4. When "Are all folders counted?" is answered "yes, nothing was moved": Those that hold saves come first, and the highlight stands on the first. The screen is then "The folder browser: inside a folder".
5. When "Are all folders counted?" is answered "yes, the player has moved": Every folder stays where it is, with its count.
6. When "Are all folders counted?" is answered "not yet": A row that is not counted has the moving bar. The card says "Counting".
7. When "Are the names read yet?" is answered "yes": They are listed, A to Z.
8. When "Are the names read yet?" is answered "no": After a quarter of a second the place of the rows says "Reading the folder" with the moving bar. "Select" is on the card once the folder is known to open.

**TC-FLOW-APP-075.** Activity: the menu of Filter.

**Precondition.** The screen of drawing activity 6 is shown.

**Steps and expected results.**

1. Presses A on All: The menu closes. Every row is shown, with the highlight on the first. The screen is then "Activity".
2. Presses A on Saves: The menu closes. The rows about saves and save states are shown: uploaded, downloaded, restored, not synced. The highlight is on the first, and the button is filled and says "Saves". The screen is then "Activity: Saves".
3. Presses A on Games: The menu closes. The rows about games are shown: downloaded, deleted, not downloaded, and the games folders that were added. The highlight is on the first, and the button is filled and says "Games".
4. Presses up or down: The highlight moves among the three and stops at both ends. It does not leave the menu.
5. Presses B or Y, or taps beside the menu: The menu closes and nothing is changed. The highlight is back on the row it was on. The screen is then "Activity".
6. When "Has the picked choice any rows?" is answered "yes": The highlight is on the first row.
7. When "Has the picked choice any rows?" is answered "no": The one line "No activity", and the highlight stands on nothing. The screen is then "Activity: nothing in it".
8. When "Is Activity left and come back to?" is answered "while the app stays open": The choice is still on, and the button says it.
9. When "Is Activity left and come back to?" is answered "after the app was closed": Activity opens on "All", and the button says "Filter". The screen is then "Activity".

**TC-FLOW-APP-076.** Home: an emulator that is not installed.

**Precondition.** The screen of drawing home 13 is shown.

**Steps and expected results.**

1. Presses A on the card: The app asks whether to hide the card. The card opens no page. The screen is then "Home: hide the card?".
2. Taps the minus on its corner: The same question. The screen is then "Home: hide the card?".
3. Presses left, or taps the card at the side: That emulator comes to the middle. The minus is gone from the other card. The screen is then "Home: carousel view, an emulator in the middle".
4. Presses Select, View, top right: The cards as a grid. The screen is then "Home: not installed, grid view".
5. When "What becomes of its saves?" is answered "saved in it last": That save still reaches the server. One that Android deleted with the emulator goes up from the version the app kept. Only one the app never got to read, or one whose kept version Reset app removed first, is gone.
6. When "What becomes of its saves?" is answered "all of them": Nothing is deleted, on this device or on the server. No save arrives for it.
7. When "Is it installed again?" is answered "yes": Its card is as before, by itself, with its history. The saves it is missing come from the server. The screen is then "Home: carousel view, as Home opens".
8. When "Is it installed again?" is answered "no": The card stays until it is hidden.
9. When "Is it only being updated, or a card out?" is answered "yes": It counts as installed. Its card does not say "Not installed".

**TC-FLOW-APP-077.** Home: not installed, grid view.

**Precondition.** The screen of drawing home 14 is shown.

**Steps and expected results.**

1. Presses A on the card, or taps the minus: The app asks whether to hide the card. The screen is then "Home: hide the card?".
2. Moves the highlight to another card: The minus goes. It is there only while the highlight is on the card.
3. Presses Select, View, top right: The same cards as a carousel. The screen is then "Home: an emulator that is not installed".
4. When "Is it named anywhere else?" is answered ""Also in", Search, counts, cards": No. Nothing leads to it.
5. When "Is it named anywhere else?" is answered "Activity": Its rows stay and say that it is not installed. The screen is then "Activity".

**TC-FLOW-APP-078.** Home: hide the card?.

**Precondition.** The screen of drawing home 15 is shown.

**Steps and expected results.**

1. Presses A on Cancel, or B: The question closes. The card stays. Cancel is highlighted first. The screen is then "Home: not installed, grid view".
2. Moves to Hide and presses A: The card is gone. Nothing is deleted, on this device or on the server. The screen is then "Home: grid view".
3. When "Is the emulator installed again?" is answered "yes": Its card is back by itself. The screen is then "Home: grid view".
4. When "Is the emulator installed again?" is answered "no": The card stays hidden.

**TC-FLOW-APP-079.** Settings: Disko.

**Precondition.** The screen of drawing settings 13 is shown.

**Steps and expected results.**

1. Presses B, Back: "Emulators", with the highlight on "Disko". The screen is then "Settings: inside a part, Emulators".
2. Presses A on Show Disko: The switch flips. Off: Disko does not come up over emulators, and syncing goes on.
3. Presses left or right on Side: He stands on that side of the screen.
4. Presses left or right on Starts as: He starts as himself or as the strip at the edge, every time an emulator is opened.
5. Presses left or right on Size: Small, medium or large. The pictures show him in each.
6. Presses left or right on Transparency: Low, medium or high. The pictures show him with each.
7. When "Is he moved over an emulator?" is answered "to the other side": "Side" changes with it.
8. When "Is he moved over an emulator?" is answered "to the edge, or out from it": That holds until the emulator is left. "Starts as" does not change.
9. When "Does a save need the player?" is answered "yes": That is shown on him, whatever is chosen here.
10. When "Does a save need the player?" is answered "yes, and he is not shown": It is a notification.

**TC-FLOW-APP-080.** An emulator: led to by Also in.

**Precondition.** The screen of drawing emulator 18 is shown.

**Steps and expected results.**

1. Presses B, Back: The list "Also in" was pressed in, as it was left. The screen is then "An emulator: list view, as it opens".
2. Presses any button in that moment: The moment ends at once, and the button does what it always does.
3. When "Is the moment over?" is answered "yes, after about half a second": The page is as always, with the highlight on the game. The screen is then "An emulator: list view, as it opens".
4. When "Is the moment over?" is answered "no": The game's row is filled with the accent, and everything else is dim.
5. When "Do more emulators have a save of it?" is answered "yes": "Also in" on this page leads to the next one. The screen is then "An emulator: led to by Also in".
6. When "Do more emulators have a save of it?" is answered "no": "Also in" leads back to the first one. The screen is then "An emulator: list view, as it opens".

**TC-FLOW-APP-081.** Settings: More, no server connected.

**Precondition.** The screen of drawing settings 14 is shown.

**Steps and expected results.**

1. Presses A on Sign out: The server page opens, with the two ways to a server. Back leads to "More" (Setup, drawing 3.15).
2. Presses A on Reset app: The warning comes up. The screen is then "Settings: the warning".
3. Presses B, Back: The seven rows, with the highlight on "More". The screen is then "Settings".
4. When "Is a server connected now?" is answered "yes": The row says "Saves, games and earlier saves stay" and has the button "Sign out". The screen is then "Settings: More".
5. When "Is a server connected now?" is answered "no": The row stays as it is. No bottom card says it here a second time.

**TC-FLOW-APP-082.** Settings: Emulators, nothing to unlock.

**Precondition.** The screen of drawing settings 15 is shown.

**Steps and expected results.**

1. Presses A on App storage: Nothing. The row has no button.
2. Presses A on Disko: His own page opens, where he is switched on again. The screen is then "Settings: Disko".
3. Presses B, Back: The seven rows, with the highlight on "Emulators". The screen is then "Settings".
4. When "Is an emulator found that needs it?" is answered "yes": The row says "Locked by Android" with the red lock and Unlock. The screen is then "Settings: Emulators, app storage locked".
5. When "Is an emulator found that needs it?" is answered "no": The row stays in its place and says "Not needed".

**TC-FLOW-APP-083.** The folder browser: add a games folder.

**Precondition.** The screen of drawing browser 10 is shown.

**Steps and expected results.**

1. Presses A on a place: The place opens. Its folders are listed, each with how many games the app finds in it.
2. Presses A on SD card: The place opens.
3. Presses B, Back: "Games" in Settings. Nothing is changed. The screen is then "Settings: Games".
4. When "Is "Select" pressed in a folder?" is answered "yes": The folder is added to the games folders, and "Games" is shown with its row. The screen is then "Settings: Games, several folders".
5. When "Is "Select" pressed in a folder?" is answered "no": Nothing is added.

**TC-FLOW-APP-084.** An emulator: a game that is not supported.

**Precondition.** The screen of drawing emulator 19 is shown.

**Steps and expected results.**

1. Moves the highlight onto the game: Its details say "Not supported". In the place of the saves stands "Saves stay on this device".
2. Presses right, then A on Delete: The warning comes up, as for any game. The screen is then "An emulator: Delete and its warning".
3. Moves the highlight toward the line: Nothing. The line cannot be pressed.
4. Presses Select, View, top right: The same games as a grid. The screen is then "An emulator: not supported, in the grid".
5. When "Has the game a save the app can sync?" is answered "yes, or a save state": It is a game like any other, with its mark and its saves. The screen is then "An emulator: list view, as it opens".
6. When "Has the game a save the app can sync?" is answered "no": "Not supported" stays.
7. When "Has the game a save the app can sync?" is answered "that is not known": It says "No save yet".
8. When "Is the game missing on the server?" is answered "yes": It says "Missing on server" and cannot be pressed. The screen is then "An emulator: a game missing on the server".
9. When "Is the game missing on the server?" is answered "no": It is as drawn.

**TC-FLOW-APP-085.** An emulator: not supported, in the grid.

**Precondition.** The screen of drawing emulator 20 is shown.

**Steps and expected results.**

1. Presses A on the game: Its page opens. The screen is then "A game: not supported".
2. Presses Select, View, top right: The same games as a list. The screen is then "An emulator: a game that is not supported".
3. When "Does the emulator's card on Home change?" is answered "no": Its mark is that of the other games. No bottom card and no notification speaks of this one. The screen is then "Home: grid view".

**TC-FLOW-APP-086.** A game: its page, opened from Home.

**Precondition.** The screen of drawing game 13 is shown.

**Steps and expected results.**

1. Presses B, Back: The page it was opened from, as it was left.
2. Taps the emulator at the right: Nothing. It says whose saves these are.
3. Presses A on Delete: The warning comes up, over the page. The screen is then "An emulator: Delete and its warning".
4. When "What else can be done here?" is answered "all that the page has": It is the one page of this game in this emulator. The screen is then "A game: its page".

**TC-FLOW-APP-087.** A game: not supported.

**Precondition.** The screen of drawing game 12 is shown.

**Steps and expected results.**

1. Presses B, Back: Back one level, to the emulator as it was left. The screen is then "An emulator: not supported, in the grid".
2. Presses A on Delete: The warning comes up, as for any game. The screen is then "An emulator: Delete and its warning".
3. Moves the highlight toward the line: Nothing. The line cannot be pressed. The highlight stays on "Delete".
4. When "Is the game played?" is answered "yes": Its saves stay on this device. Disko says so when he is tapped.
5. When "Is the game played?" is answered "no": Nothing changes.

**TC-FLOW-APP-088.** Home: a newer version of the app.

**Precondition.** The screen of drawing home 16 is shown.

**Steps and expected results.**

1. Presses X, Update: The card says "Downloading" with its bar, and has Cancel.
2. Goes on without pressing it: The card goes. It comes back the next day at the earliest. About has the version meanwhile. The screen is then "Settings: About, a newer version".
3. When "What becomes of the download?" is answered "it is whole and genuine": A sync on its way ends first. Android installs the version, and asks where it wants an answer. The app is back by itself, with everything it kept.
4. When "What becomes of the download?" is answered "Cancel is pressed": The download stops. Nothing of it is kept.
5. When "What becomes of the download?" is answered "no storage, or it broke off": "Not updated" with the one reason, and Retry.
6. When "What becomes of the download?" is answered "the file is not genuine": "Not updated", "The file is not genuine". Nothing to press. The file is deleted and never installed.
7. When "What is answered in Android's window?" is answered "yes": The new version is installed.
8. When "What is answered in Android's window?" is answered "no": The card is back as before.
9. When "Does anything need the player?" is answered "yes": That card comes first. The screen is then "Home: grid view".
10. When "Does anything need the player?" is answered "no": The card is as drawn.

**TC-FLOW-APP-089.** Settings: Help.

**Precondition.** The screen of drawing settings 17 is shown.

**Steps and expected results.**

1. Presses A on Questions: The page of questions opens in the browser. The app itself fetches nothing. Without a connection the browser says so.
2. Presses A on Logs: "Preparing file", with a turning circle in the place of the button. The screen is then "Settings: Help, the file is being made".
3. Presses B, Back: The seven rows, with the highlight on "Help". The screen is then "Settings".
4. Presses LB or RB: Nothing. Inside a part there are no tabs. B goes back to the seven rows first.
5. When "Is there a browser?" is answered "yes": The page of questions opens.
6. When "Is there a browser?" is answered "no": "Questions" says "No browser found". The button stays Open. The screen is then "Settings: Help, no browser, and a file that could not be made".

**TC-FLOW-APP-090.** Settings: Help, the file is being made.

**Precondition.** The screen of drawing settings 18 is shown.

**Steps and expected results.**

1. Presses A on Questions: The page of questions opens in the browser. The app itself fetches nothing. Without a connection the browser says so.
2. Presses B, Back: The seven rows, with the highlight on "Help". The screen is then "Settings".
3. When "Is the file made?" is answered "yes": It is handed, as one file, to Android's own page for sharing. The file begins with a summary and with the saves whose last step was not an arrival.
4. When "Is the file made?" is answered "no": "File not created" with the one reason, and Retry. The screen is then "Settings: Help, no browser, and a file that could not be made".
5. When "Back from Android's page?" is answered "yes": Help is shown as it was left, with the highlight on "Logs". The screen is then "Settings: Help".
6. When "Back from Android's page?" is answered "no": Android's own page stays open.

**TC-FLOW-APP-091.** Settings: Help, no browser, and a file that could not be made.

**Precondition.** The screen of drawing settings 19 is shown.

**Steps and expected results.**

1. Presses A on Questions: With a browser there, the page of questions opens. Without one the row stays as it is.
2. Presses A on Logs: "Preparing file", with a turning circle in the place of the button. The screen is then "Settings: Help, the file is being made".
3. Presses B, Back: The seven rows, with the highlight on "Help". The screen is then "Settings".

**TC-FLOW-APP-092.** Settings: About, a newer version.

**Precondition.** The screen of drawing settings 16 is shown.

**Steps and expected results.**

1. Presses A on PixelRelay: The new version is fetched. The bottom card shows the download, with Cancel.
2. Presses B, Back: "More", with the highlight on "About". The screen is then "Settings: More".
3. When "Is it installed?" is answered "yes": The row shows the new version alone. The screen is then "Settings: About".
4. When "Is it installed?" is answered "no": The row keeps Update.

**TC-FLOW-APP-093.** Home: a folder was chosen, no save seen there yet.

**Precondition.** The screen of drawing home 17 is shown.

**Steps and expected results.**

1. Presses A on that emulator: The emulator opens. Its games say "Not synced · Save once in the game". The screen is then "An emulator: list view, as it opens".
2. When "Is a save made in a game?" is answered "yes": The card has the tick. The screen is then "Home: grid view".
3. When "Is a save made in a game?" is answered "not yet": It goes on saying "Save once in the game". Nothing else is asked.

**TC-FLOW-APP-094.** Any page: a newer save, with Restart.

**Precondition.** The screen of drawing bottom-card 1d is shown.

**Steps and expected results.**

1. Presses X, Restart: RetroArch closes, the save is put in place, and it opens again. The screen is then "Home: grid view".
2. When "Is the emulator closed by the player?" is answered "yes": The newer save is put in place then, and the card goes. The screen is then "Home: grid view".
3. When "Is the emulator closed by the player?" is answered "no": The card stays.

**TC-FLOW-APP-095.** Any page: a newer save, without Unlock.

**Precondition.** The screen of drawing bottom-card 1i is shown.

**Steps and expected results.**

1. When "Can the app reach the emulator again?" is answered "yes, Unlock is done and it is connected": The card has Restart. The screen is then "Any page: a newer save, with Restart".
2. When "Can the app reach the emulator again?" is answered "not yet": The card asks to close the emulator.
3. When "Is the emulator closed by the player?" is answered "yes": The newer save is put in place, and the card goes. The screen is then "Home: grid view".
4. When "Is the emulator closed by the player?" is answered "not yet": The card stays. There is nothing to press.

**TC-FLOW-APP-096.** Any page: everything is paused.

**Precondition.** The screen of drawing bottom-card 1j is shown.

**Steps and expected results.**

1. Presses X, Resume: The pause ends, and what waits is synced. The card goes. The screen is then "Home: grid view".
2. When "Is Resume pressed in the notification?" is answered "yes": The card goes here too. The screen is then "Home: grid view".
3. When "Is Resume pressed in the notification?" is answered "no": The card stays, on every page.

**TC-FLOW-APP-097.** Any page: locked after a restart.

**Precondition.** The screen of drawing bottom-card 1k is shown.

**Steps and expected results.**

1. When "Was Wi-Fi on once?" is answered "yes": The saves are reached again. The card goes by itself. The screen is then "Home: grid view".
2. When "Was Wi-Fi on once?" is answered "not yet": The card stays. There is nothing to press.

**TC-FLOW-APP-098.** Any page: the SD card is out.

**Precondition.** The screen of drawing bottom-card 1l is shown.

**Steps and expected results.**

1. When "Is the SD card back?" is answered "yes": The saves are reached again. The card goes by itself. The screen is then "Home: grid view".
2. When "Is the SD card back?" is answered "not yet": The card stays. There is nothing to press.

**TC-FLOW-APP-099.** Home: everything is paused.

**Precondition.** The screen of drawing home 18 is shown.

**Steps and expected results.**

1. Presses X, Resume: The pause ends, and what waits is synced. Every card has its usual mark again, and the bottom card goes. The screen is then "Home: grid view".
2. Presses A on an emulator's card: The emulator opens. The same bottom card is up there. The screen is then "Any page: everything is paused".
3. When "Is an emulator switched off itself?" is answered "yes": Its card goes on saying "Sync off", also after Resume.
4. When "Is an emulator switched off itself?" is answered "no": Its card says "Paused".
5. When "Does a card answer a press of the player?" is answered "yes": Its card comes first: the game still open, or the update with its bar or its failure. A game download that failed waits below "Paused".
6. When "Does a card answer a press of the player?" is answered "no": The card "Paused" stays.

### Disko, over an emulator

#### TS-FLOW-DISKO.1 Every press and what it leads to

**Objective.** Prove that every press and every event on these screens leads where the UX flow says.

**Precondition.** The build is installed on a handheld held sideways. Each test case starts on the screen its sheet shows.

| TCID | Type | Covers | Test case |
| --- | --- | --- | --- |
| TC-FLOW-DISKO-001 | manual | disko-rest 8 | Disko at rest: resting |
| TC-FLOW-DISKO-002 | manual | disko-rest 25 | Disko at rest: a save found |
| TC-FLOW-DISKO-003 | manual | disko-rest 9 | Disko at rest: moving |
| TC-FLOW-DISKO-004 | manual | disko-rest 10 | Disko at rest: done |
| TC-FLOW-DISKO-005 | manual | disko-rest 29 | Disko at rest: the game is missing on the server |
| TC-FLOW-DISKO-006 | manual | disko-rest 11 | Disko at rest: needs you |
| TC-FLOW-DISKO-007 | manual | disko-rest 12 | At the edge: nothing needs you |
| TC-FLOW-DISKO-008 | manual | disko-rest 26 | At the edge: at work |
| TC-FLOW-DISKO-009 | manual | disko-rest 27 | At the edge: done |
| TC-FLOW-DISKO-010 | manual | disko-rest 30 | At the edge: the game is missing on the server |
| TC-FLOW-DISKO-011 | manual | disko-rest 13 | At the edge: needs you |
| TC-FLOW-DISKO-012 | manual | disko-rest 14 | Emulator open, no game: the last three saves |
| TC-FLOW-DISKO-013 | manual | disko-rest 28 | Emulator open, no game: Sync was pressed |
| TC-FLOW-DISKO-014 | manual | disko-rest 15 | Emulator open, no game: a save needs you |
| TC-FLOW-DISKO-015 | manual | disko-rest 15 | Tapping the card that needs you: the list |
| TC-FLOW-DISKO-016 | manual | disko-rest 16 | Tapping the card that needs you: the choice |
| TC-FLOW-DISKO-017 | manual | disko-rest 17 | The emulator needs you: locked by Android |
| TC-FLOW-DISKO-018 | manual | disko-rest 18 | The emulator needs you: no new saves |
| TC-FLOW-DISKO-019 | manual | disko 2 | A game: synced |
| TC-FLOW-DISKO-020 | manual | disko 11 | A game: a save found |
| TC-FLOW-DISKO-021 | manual | disko 3 | A game: a save is moving |
| TC-FLOW-DISKO-022 | manual | disko 12 | A game: missing on the server |
| TC-FLOW-DISKO-023 | manual | disko 4 | A game: a newer save found |
| TC-FLOW-DISKO-024 | manual | disko 5 | A game: two different saves |
| TC-FLOW-DISKO-025 | manual | disko-rest 19 | Emulator open, no game: fewer than three saves |
| TC-FLOW-DISKO-026 | manual | disko-rest 20 | Emulator open, no game: no saves yet |
| TC-FLOW-DISKO-027 | manual | disko-rest 21 | Emulator open, no game: two games need you |
| TC-FLOW-DISKO-028 | manual | disko-rest 22 | The emulator needs you: saves in more than one folder |
| TC-FLOW-DISKO-029 | manual | disko-rest 23 | The emulator needs you: the folder cannot be reached |
| TC-FLOW-DISKO-030 | manual | disko 6 | A game: a save held back |
| TC-FLOW-DISKO-031 | manual | disko 7 | A game: checking |
| TC-FLOW-DISKO-032 | manual | disko 8 | A game: not synced, server not reached |
| TC-FLOW-DISKO-033 | manual | disko 9 | A game: no save yet |
| TC-FLOW-DISKO-034 | manual | disko 10 | A game: not synced, sync failed |
| TC-FLOW-DISKO-035 | manual | disko-rest 24 | Tapping the card that needs you: a save held back |
| TC-FLOW-DISKO-036 | manual | disko 14 | A game: he cannot tell which |
| TC-FLOW-DISKO-037 | manual | disko 15 | A game: from a folder taken out |
| TC-FLOW-DISKO-038 | manual | disko-rest 31 | At the edge: where the strip stands |
| TC-FLOW-DISKO-039 | manual | disko 16 | A game: not supported |

**TC-FLOW-DISKO-001.** Disko at rest: resting.

**Precondition.** The screen of drawing disko-rest 8 is shown.

**Steps and expected results.**

1. Taps Disko. The emulator is open and no game runs: His bubble opens with the last three saves synced in this emulator. The screen is then "Emulator open, no game: the last three saves".
2. Taps Disko. A game is running: His bubble opens and is about that game. The screen is then "A game: synced".
3. Taps Disko while a save of the game is moving: His bubble opens with the line "Uploading" or "Downloading", and the moving bar in the place of Sync. The screen is then "A game: a save is moving".
4. Taps Disko. The game is missing on the server: His bubble opens with the game's name, its console and the line that it is not on the server. The screen is then "A game: missing on the server".
5. Taps Disko. A game has run for about ten seconds, and nothing has named it: His bubble opens with "Unknown game" and the line that he cannot tell which game it is. The screen is then "A game: he cannot tell which".
6. Moves Disko to another place: He is moved by dragging, along the left or the right side of the screen. He stays where he is put, also the next time. Syncing goes on.
7. Drags Disko against the edge of the screen: He becomes the see-through strip there until the emulator is left. Syncing goes on. The screen is then "At the edge: nothing needs you".
8. When "Game played missing on the server?" is answered "yes": His badge is the gray mark. He stays gray and does not open by himself. The screen is then "Disko at rest: the game is missing on the server".
9. When "Game played missing on the server?" is answered "no": Nothing changes.
10. When "Emulator wrote a save?" is answered "yes": His badge is the turning mark. He stays gray. The screen is then "Disko at rest: a save found".
11. When "Emulator wrote a save?" is answered "no": Nothing changes.
12. When "Save or save state moving?" is answered "yes": His badge is an arrow, up or down, and it moves. The screen is then "Disko at rest: moving".
13. When "Save or save state moving?" is answered "no": He is resting: gray, see-through, no badge.
14. When "Save reached the server?" is answered "yes": His badge is a tick, shown once for three seconds. Then he is resting again. The screen is then "Disko at rest: done".
15. When "Save reached the server?" is answered "server not reached, or sync failed": The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card. He shows needs you only for what the player can do something about.
16. When "Something needs the player?" is answered "yes": His badge is red and stays. He does not open by himself. The screen is then "Disko at rest: needs you".
17. When "Something needs the player?" is answered "no": Nothing changes.
18. When "Game closed, emulator still open?" is answered "yes": No game runs any more, so he speaks of the emulator only. His bubble is the emulator's. The screen is then "Emulator open, no game: the last three saves".
19. When "Game closed, emulator still open?" is answered "no": His bubble stays about that game.
20. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
21. When "Emulator left?" is answered "no": He stays at the edge of the screen.
22. When "May Disko appear over this emulator?" is answered "yes": He is there, at rest.
23. When "May Disko appear over this emulator?" is answered "turned off in Settings": He is not shown. Syncing goes on. What needs the player is a notification.
24. When "May Disko appear over this emulator?" is answered "may not appear": What needs the player is a notification.

**TC-FLOW-DISKO-002.** Disko at rest: a save found.

**Precondition.** The screen of drawing disko-rest 25 is shown.

**Steps and expected results.**

1. Taps Disko. A game is running: His bubble opens with the line "Save found" and the moving bar in the place of Sync. The screen is then "A game: a save found".
2. Taps Disko. The emulator is open and no game runs: His bubble opens with the saves synced in this emulator and the moving bar at its foot. The screen is then "Emulator open, no game: Sync was pressed".
3. Drags Disko against the edge of the screen: He becomes the strip there, with the light running along it. The screen is then "At the edge: at work".
4. When "Save on its way?" is answered "yes": His badge is the arrow. The screen is then "Disko at rest: moving".
5. When "Save on its way?" is answered "not yet": The mark goes on turning.
6. When "Save on its way?" is answered "server not reached, or sync failed": The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card. The screen is then "Disko at rest: resting".
7. When "Save on its way?" is answered "it looks wrong, or there are two": His badge is red. The screen is then "Disko at rest: needs you".

**TC-FLOW-DISKO-003.** Disko at rest: moving.

**Precondition.** The screen of drawing disko-rest 9 is shown.

**Steps and expected results.**

1. Taps Disko. A game is running: His bubble opens with the line "Uploading" or "Downloading", and the moving bar in the place of Sync. The screen is then "A game: a save is moving".
2. Taps Disko. The emulator is open and no game runs: His bubble opens with the saves synced in this emulator. The moving bar stands in the place of Sync. The screen is then "Emulator open, no game: Sync was pressed".
3. Drags Disko against the edge of the screen: He becomes the strip there, with the light running along it. The screen is then "At the edge: at work".
4. When "Save reached the server?" is answered "yes": His badge is a tick, shown once for three seconds. The screen is then "Disko at rest: done".
5. When "Save reached the server?" is answered "not yet": The arrow stays, up or down.
6. When "Save reached the server?" is answered "server not reached, or sync failed": The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card. The screen is then "Disko at rest: resting".
7. When "Something needs the player?" is answered "yes": His badge is red and stays. He carries one badge at most, so it is red while the save moves. The screen is then "Disko at rest: needs you".
8. When "Something needs the player?" is answered "no": The arrow stays.
9. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
10. When "Emulator left?" is answered "no": He stays at the edge of the screen.

**TC-FLOW-DISKO-004.** Disko at rest: done.

**Precondition.** The screen of drawing disko-rest 10 is shown.

**Steps and expected results.**

1. Taps Disko. A game is running: His bubble opens and is about that game. Its line says Synced. The screen is then "A game: synced".
2. Taps Disko. The emulator is open and no game runs: His bubble opens, and the save that arrived is the newest card. The screen is then "Emulator open, no game: the last three saves".
3. Drags Disko against the edge of the screen: He becomes the strip there, green until the three seconds are over. The screen is then "At the edge: done".
4. When "Three seconds over?" is answered "yes": The tick goes. He is resting again. The screen is then "Disko at rest: resting".
5. When "Three seconds over?" is answered "no": The tick stays.
6. When "Another save moving?" is answered "yes": His badge is an arrow, up or down, and it moves. The screen is then "Disko at rest: moving".
7. When "Another save moving?" is answered "no": Nothing changes.
8. When "Something needs the player?" is answered "yes": His badge is red and stays. He does not open by himself. The screen is then "Disko at rest: needs you".
9. When "Something needs the player?" is answered "no": Nothing changes.
10. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
11. When "Emulator left?" is answered "no": He stays at the edge of the screen.

**TC-FLOW-DISKO-005.** Disko at rest: the game is missing on the server.

**Precondition.** The screen of drawing disko-rest 29 is shown.

**Steps and expected results.**

1. Taps Disko: His bubble opens with the game's name, its console and the line that it is not on the server. The screen is then "A game: missing on the server".
2. Drags Disko against the edge of the screen: He becomes the strip there, broken into pieces. The screen is then "At the edge: the game is missing on the server".
3. When "Game writes a save?" is answered "yes": The save stays on this device. It is not sent, and the gray mark stays.
4. When "Game writes a save?" is answered "no": The gray mark stays.
5. When "Server has the game now?" is answered "yes": The gray mark goes. He shows how its save stands, as for any game. The screen is then "Disko at rest: resting".
6. When "Server has the game now?" is answered "no": The gray mark stays while the game runs.
7. When "Game closed, emulator still open?" is answered "yes": The gray mark goes. He speaks of the emulator only. The screen is then "Disko at rest: resting".
8. When "Game closed, emulator still open?" is answered "no": The gray mark stays.

**TC-FLOW-DISKO-006.** Disko at rest: needs you.

**Precondition.** The screen of drawing disko-rest 11 is shown.

**Steps and expected results.**

1. Taps Disko. A game is running and a newer save is found: His bubble opens with the newer save and Restart. The screen is then "A game: a newer save found".
2. Taps Disko. A game is running and it has two different saves: His bubble opens with the two saves as tiles. The screen is then "A game: two different saves".
3. Taps Disko. No game runs and a save of this emulator needs the player: His bubble opens with that game's card apart on top. The screen is then "Emulator open, no game: a save needs you".
4. Taps Disko. The emulator is locked by Android: The emulator's bubble opens, with Unlock. The screen is then "The emulator needs you: locked by Android".
5. Taps Disko. No new saves come from the emulator's folder: The emulator's bubble opens, with Choose. The screen is then "The emulator needs you: no new saves".
6. Taps Disko. The emulator's saves are found in more than one folder: The emulator's bubble opens, with Choose. The screen is then "The emulator needs you: saves in more than one folder".
7. Taps Disko. The emulator's save folder cannot be reached: The emulator's bubble opens, with Choose. The screen is then "The emulator needs you: the folder cannot be reached".
8. Taps Disko. A game is running and its save is held back: His bubble opens with the same tiles as two different saves, and the line that names what looks wrong. The screen is then "A game: a save held back".
9. Drags Disko against the edge of the screen: The strip is solid red and slightly wider. The screen is then "At the edge: needs you".
10. When "Matter answered?" is answered "yes, here or on the app's pages": The red badge goes when the check after the answer finds nothing left to ask. He is resting again. The screen is then "Disko at rest: resting".
11. When "Matter answered?" is answered "no": The red badge stays, also after his bubble is closed.
12. When "Save moving while he needs you?" is answered "yes": The badge stays red. He carries one badge at most.
13. When "Save moving while he needs you?" is answered "no": The red badge stays.

**TC-FLOW-DISKO-007.** At the edge: nothing needs you.

**Precondition.** The screen of drawing disko-rest 12 is shown.

**Steps and expected results.**

1. Touches the see-through strip, or slides a finger on it: Disko comes out, at rest, and he stays out until the emulator is left. The screen is then "Disko at rest: resting".
2. Slides up or down along the edge: The strip moves there. It never stands in the middle quarter of the edge. The screen is then "At the edge: where the strip stands".
3. Swipes in the handheld's own menu, from the middle of the edge: That menu opens as always. Disko is not touched.
4. When "Save found, or moving?" is answered "yes": A light runs along the strip until the save is there. The screen is then "At the edge: at work".
5. When "Save found, or moving?" is answered "no": Nothing changes.
6. When "Game played missing on the server?" is answered "yes": The strip is broken into pieces. The screen is then "At the edge: the game is missing on the server".
7. When "Game played missing on the server?" is answered "no": Nothing changes.
8. When "Something needs the player?" is answered "yes": The strip turns solid red and slightly wider. The screen is then "At the edge: needs you".
9. When "Something needs the player?" is answered "no": The strip stays see-through, with no outline.
10. When "Emulator left?" is answered "yes": With nothing saved the strip stays five seconds. With a save on its way it stays until it was green. Then it goes.
11. When "Emulator left?" is answered "no": The strip stays.

**TC-FLOW-DISKO-008.** At the edge: at work.

**Precondition.** The screen of drawing disko-rest 26 is shown.

**Steps and expected results.**

1. Taps the strip: Disko comes out, with his badge, and he stays out. The screen is then "Disko at rest: moving".
2. When "Save there?" is answered "yes": The strip is green for three seconds. The screen is then "At the edge: done".
3. When "Save there?" is answered "not yet": The light goes on running.
4. When "Save there?" is answered "server not reached, or sync failed": The strip is broken into pieces until the save is there. The app tries again by itself. The screen is then "At the edge: the game is missing on the server".
5. When "Something needs the player?" is answered "yes": The strip turns solid red and slightly wider. The screen is then "At the edge: needs you".
6. When "Something needs the player?" is answered "no": The light goes on running.

**TC-FLOW-DISKO-009.** At the edge: done.

**Precondition.** The screen of drawing disko-rest 27 is shown.

**Steps and expected results.**

1. Taps the strip: Disko comes out, with the tick, and he stays out. The screen is then "Disko at rest: done".
2. When "Three seconds over?" is answered "yes": The strip is see-through again. The screen is then "At the edge: nothing needs you".
3. When "Three seconds over?" is answered "no": The strip stays green.

**TC-FLOW-DISKO-010.** At the edge: the game is missing on the server.

**Precondition.** The screen of drawing disko-rest 30 is shown.

**Steps and expected results.**

1. Taps the broken strip: Disko comes out, with the gray mark, and he stays out. The screen is then "Disko at rest: the game is missing on the server".
2. When "Server has the game now?" is answered "yes": The strip is whole again. The screen is then "At the edge: nothing needs you".
3. When "Server has the game now?" is answered "no": The strip stays in pieces while the game runs.
4. When "Game closed, emulator still open?" is answered "yes": The strip is whole again. He speaks of the emulator only. The screen is then "At the edge: nothing needs you".
5. When "Game closed, emulator still open?" is answered "no": The strip stays in pieces.

**TC-FLOW-DISKO-011.** At the edge: needs you.

**Precondition.** The screen of drawing disko-rest 13 is shown.

**Steps and expected results.**

1. Taps the red strip: Disko comes out, with the red badge, and he stays out. The screen is then "Disko at rest: needs you".
2. When "Matter answered on the app's pages?" is answered "yes": The strip is see-through again when the check after the answer finds nothing left to ask. The screen is then "At the edge: nothing needs you".
3. When "Matter answered on the app's pages?" is answered "no": The strip stays red.

**TC-FLOW-DISKO-012.** Emulator open, no game: the last three saves.

**Precondition.** The screen of drawing disko-rest 14 is shown.

**Steps and expected results.**

1. Taps Sync: Everything of this emulator is synced. The moving bar stands in the place of Sync until it is done. His badge shows the turning mark, the arrow when a save moves, and then the tick. The list stays as it is, and a save that arrives is the newest card and stands first. The screen is then "Emulator open, no game: Sync was pressed".
2. Taps a synced card: Nothing. The card is complete in itself and leads nowhere.
3. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. He is at rest again, gray. The screen is then "Disko at rest: resting".
4. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
5. When "Three saves synced in this emulator?" is answered "yes": The three newest are shown, the newest first.
6. When "Three saves synced in this emulator?" is answered "fewer than three": The bubble holds as many cards as there are. The screen is then "Emulator open, no game: fewer than three saves".
7. When "Three saves synced in this emulator?" is answered "none, and that is known": The bubble says "No saves yet". The screen is then "Emulator open, no game: no saves yet".
8. When "Three saves synced in this emulator?" is answered "that is not known": The line in its place is "Not synced" with the reason, such as "Server not reached", "Paused", "Sync off" or "Save once in the game".
9. When "Three saves synced in this emulator?" is answered "a game is missing on the server": It is not among the cards.
10. When "A save needs the player?" is answered "yes": Its card stands apart on top, and the two newest synced saves follow. The screen is then "Emulator open, no game: a save needs you".
11. When "A save needs the player?" is answered "no": The list stays as it is.
12. When "Emulator itself needs the player?" is answered "locked by Android": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: locked by Android".
13. When "Emulator itself needs the player?" is answered "no new saves": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: no new saves".
14. When "Emulator itself needs the player?" is answered "saves found in more than one folder": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: saves in more than one folder".
15. When "Emulator itself needs the player?" is answered "folder cannot be reached": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: the folder cannot be reached".
16. When "Emulator itself needs the player?" is answered "no": The list is shown.
17. When "Game started and known?" is answered "yes": His bubble is about that game, whichever way it was started, before it has made a save. The screen is then "A game: synced".
18. When "Game started and known?" is answered "started, and he cannot tell which": The bubble says so. The screen is then "A game: he cannot tell which".
19. When "Game started and known?" is answered "started from a folder taken out": The bubble names the game and says that it is not in the games folders. The screen is then "A game: from a folder taken out".
20. When "Game started and known?" is answered "no": He speaks of the emulator only.
21. When "Server reached?" is answered "yes": A save that is synced is the newest card and stands first.
22. When "Server reached?" is answered "no, or sync failed": The list stays as it is. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card.
23. When "Way to a game's earlier saves?" is answered "from Disko": There is none. Earlier saves are on the game's page in the app.
24. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
25. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-013.** Emulator open, no game: Sync was pressed.

**Precondition.** The screen of drawing disko-rest 28 is shown.

**Steps and expected results.**

1. Taps the moving bar: Nothing. He is at work already.
2. Taps anywhere else: The bubble closes. The sync goes on, and his badge shows it. The screen is then "Disko at rest: a save found".
3. When "Everything of the emulator synced?" is answered "yes": Sync is back in the place of the bar. His badge is a tick for three seconds. The screen is then "Emulator open, no game: the last three saves".
4. When "Everything of the emulator synced?" is answered "not yet": The bar goes on moving.
5. When "Everything of the emulator synced?" is answered "server not reached, or sync failed": Sync is back. The app tries again by itself, and the reason is in the app's bottom card. The screen is then "Emulator open, no game: the last three saves".

**TC-FLOW-DISKO-014.** Emulator open, no game: a save needs you.

**Precondition.** The screen of drawing disko-rest 15 is shown.

**Steps and expected results.**

1. Taps the card on top: That game's choice opens in the same bubble. The screen is then "Tapping the card that needs you: the choice".
2. Taps Sync: Everything of this emulator is synced. His badge stays red. The card on top stays until it is answered.
3. Taps a synced card: Nothing. Only a card that needs the player can be tapped.
4. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The red badge stays. The screen is then "Disko at rest: needs you".
5. When "What does the card on top say?" is answered "two different saves": A tap opens the two saves as tiles. The screen is then "Tapping the card that needs you: the choice".
6. When "What does the card on top say?" is answered "a newer save": A tap opens his line and the save with Restart. The screen is then "A game: a newer save found".
7. When "What does the card on top say?" is answered "a save held back": The card names what looks wrong, as in "Older save". A tap opens the same tiles as for two different saves, the second being the save last synced. The screen is then "Tapping the card that needs you: a save held back".
8. When "What does the card on top say?" is answered "several games at once": The newest stands on top and the others follow as cards that can be pressed, before the synced ones. The bubble still holds three cards. The screen is then "Emulator open, no game: two games need you".
9. When "Matter answered on the app's pages?" is answered "yes": The card on top goes when the check after the answer finds nothing left to ask. The three newest synced saves are shown. The screen is then "Emulator open, no game: the last three saves".
10. When "Matter answered on the app's pages?" is answered "no": The card stays on top, red.
11. When "That game started?" is answered "yes": His bubble is about that game, with the same choice. The screen is then "A game: two different saves".
12. When "That game started?" is answered "no": The list stays.

**TC-FLOW-DISKO-015.** Tapping the card that needs you: the list.

**Precondition.** The screen of drawing disko-rest 15 is shown.

**Steps and expected results.**

1. Taps the card that needs the player: The card stays where it is. The synced cards slide out and the choice slides in under it, in one short movement. The bubble keeps its place and its width, and the header's icon becomes Back. The screen is then "Tapping the card that needs you: the choice".
2. Taps Sync: Every save of this emulator is looked at now. The moving bar stands in the place of Sync until it is done.
3. Taps a synced card: Nothing.
4. Taps anywhere else: The bubble closes. The red badge stays. The screen is then "Disko at rest: needs you".
5. When "Sync at the foot of the list?" is answered "yes": Sync stands at the foot of the list. It is not in the choice. The screen is then "Emulator open, no game: a save needs you".

**TC-FLOW-DISKO-016.** Tapping the card that needs you: the choice.

**Precondition.** The screen of drawing disko-rest 16 is shown.

**Steps and expected results.**

1. Taps the tile of the save from this device: That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game's history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick. The screen is then "Disko at rest: moving".
2. Taps the tile of the save from the other device: That save is picked and kept. Both saves stay in the game's history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place.
3. Taps Back, the arrow in the bubble's header: The list is shown again, with the card on top. The screen is then "Emulator open, no game: a save needs you".
4. Taps anywhere else: The bubble closes. Nothing is picked and nothing is overwritten. The red badge stays. The screen is then "Disko at rest: needs you".
5. When "Which choice is it?" is answered "two different saves": His line and the two saves as tiles. Sync is not there.
6. When "Which choice is it?" is answered "a newer save": His line and the save with Restart. The screen is then "A game: a newer save found".
7. When "Which choice is it?" is answered "a save held back": The same tiles, with the line that names what looks wrong and his line "Pick the one to play. Both are kept." The first tile is the save on this device, the second the save last synced. The screen is then "Tapping the card that needs you: a save held back".

**TC-FLOW-DISKO-017.** The emulator needs you: locked by Android.

**Precondition.** The screen of drawing disko-rest 17 is shown.

**Steps and expected results.**

1. Taps Unlock: PixelRelay opens on the Unlock page.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The red badge stays. The screen is then "Disko at rest: needs you".
3. When "Emulator unlocked?" is answered "yes": The red badge goes. His bubble is the list of saves again. The screen is then "Emulator open, no game: the last three saves".
4. When "Emulator unlocked?" is answered "no": This bubble is the only one, also with a game running. No games are listed, because none of them is syncing.
5. When "Sync in the emulator's bubble?" is answered "no": Sync is not shown in the emulator's bubble that asks for Unlock or Choose.

**TC-FLOW-DISKO-018.** The emulator needs you: no new saves.

**Precondition.** The screen of drawing disko-rest 18 is shown.

**Steps and expected results.**

1. Taps Choose: PixelRelay opens on this emulator's save folder page.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The red badge stays. The screen is then "Disko at rest: needs you".
3. When "Why is the folder in doubt?" is answered "five openings, no new save seen": This bubble comes, with the folder under the name. The openings are at least twelve hours apart. Before that nothing is shown.
4. When "Why is the folder in doubt?" is answered "saves found in 2 folders": The same bubble with Choose. The line under the name is "Found in 2 folders", and his line is "Its saves are in more than one folder.". The screen is then "The emulator needs you: saves in more than one folder".
5. When "Why is the folder in doubt?" is answered "folder cannot be reached": The same bubble with Choose. The line under the name is "Cannot be reached", and his line is "I can't reach this folder.". The screen is then "The emulator needs you: the folder cannot be reached".
6. When "Folder chosen in PixelRelay?" is answered "yes": The red badge goes when the check after the answer finds nothing left to ask. The screen is then "Emulator open, no game: the last three saves".
7. When "Folder chosen in PixelRelay?" is answered "no": The red badge stays.
8. When "Sync in the emulator's bubble?" is answered "no": Sync is not shown in the emulator's bubble that asks for Unlock or Choose.

**TC-FLOW-DISKO-019.** A game: synced.

**Precondition.** The screen of drawing disko 2 is shown.

**Steps and expected results.**

1. Taps Sync: Only this game is synced, never the whole library. At once the line says "Checking" and the bar moves in the place of Sync, also while the game runs. The screen is then "A game: checking".
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. He is at rest again, gray. The screen is then "Disko at rest: resting".
3. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
4. When "Emulator wrote a save?" is answered "yes": The line says "Save found", and the moving bar stands in the place of Sync. The screen is then "A game: a save found".
5. When "Emulator wrote a save?" is answered "no": The line stays: Synced, and the time.
6. When "Newer save arrived from elsewhere?" is answered "yes": It is not put in place while the emulator is on the screen. His badge is red, and the bubble asks for Restart. The screen is then "A game: a newer save found".
7. When "Newer save arrived from elsewhere?" is answered "no": Nothing changes.
8. When "Two different saves found?" is answered "yes, at the first check after being offline": His badge is red, and the bubble asks for a pick. The screen is then "A game: two different saves".
9. When "Two different saves found?" is answered "no": Nothing changes.
10. When "How does the save stand otherwise?" is answered "held back": His badge is red. The bubble has the same tiles as two different saves, and the line that names what looks wrong. The screen is then "A game: a save held back".
11. When "How does the save stand otherwise?" is answered "being checked": The line is "Checking". The screen is then "A game: checking".
12. When "How does the save stand otherwise?" is answered "waiting for the server, or server not reached": The line is "Not synced · Server not reached". Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card. The screen is then "A game: not synced, server not reached".
13. When "How does the save stand otherwise?" is answered "the sync failed": The line is "Not synced · Sync failed". The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card. The screen is then "A game: not synced, sync failed".
14. When "How does the save stand otherwise?" is answered "the server has a save, and it is not known yet where the emulator saves": The line is "Not synced · Save once in the game".
15. When "How does the save stand otherwise?" is answered "the game has no save yet": The bubble shows the game's cover and name and the line "No save yet". The screen is then "A game: no save yet".
16. When "Way to the game's earlier saves?" is answered "from Disko": There is none. Earlier saves are on the game's page in the app.
17. When "Game closed, emulator still open?" is answered "yes": No game runs any more, so he speaks of the emulator only. His bubble is the emulator's. The screen is then "Emulator open, no game: the last three saves".
18. When "Game closed, emulator still open?" is answered "no": The bubble stays about this game.
19. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
20. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-020.** A game: a save found.

**Precondition.** The screen of drawing disko 11 is shown.

**Steps and expected results.**

1. Taps anywhere else: The bubble closes. The mark on Disko goes on turning. The screen is then "Disko at rest: a save found".
2. Taps the moving bar: Nothing. He is at work already.
3. When "What follows?" is answered "the save goes up": The line says "Uploading", and the mark is the arrow. The screen is then "A game: a save is moving".
4. When "What follows?" is answered "server not reached": The line is "Not synced · Server not reached", and Sync is back. The screen is then "A game: not synced, server not reached".
5. When "What follows?" is answered "the save looks wrong": His badge is red, and the bubble asks for a pick, naming what looks wrong. The screen is then "A game: a save held back".
6. When "What follows?" is answered "another device has a different one": His badge is red, and the bubble asks for a pick. The screen is then "A game: two different saves".

**TC-FLOW-DISKO-021.** A game: a save is moving.

**Precondition.** The screen of drawing disko 3 is shown.

**Steps and expected results.**

1. Taps anywhere else: The bubble closes. The save goes on moving, and his badge is the arrow. Nothing in this bubble has to be tapped: the moving bar stands in the place of Sync. The screen is then "Disko at rest: moving".
2. When "Save reached the server?" is answered "yes": The line says Synced, with the time. The mark is the tick, and Sync is back. The screen is then "A game: synced".
3. When "Save reached the server?" is answered "not yet": The line stays "Uploading" or "Downloading", with the arrow, and the bar goes on moving.
4. When "Save reached the server?" is answered "server not reached": The line is "Not synced · Server not reached". Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card. The screen is then "A game: not synced, server not reached".
5. When "Save reached the server?" is answered "sync failed": The line is "Not synced · Sync failed". The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card. The screen is then "A game: not synced, sync failed".
6. When "Emulator left while it moves?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
7. When "Emulator left while it moves?" is answered "no": He stays.

**TC-FLOW-DISKO-022.** A game: missing on the server.

**Precondition.** The screen of drawing disko 12 is shown.

**Steps and expected results.**

1. Taps the game or his line: Nothing. There is nothing to press in this bubble.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The gray mark stays. The screen is then "Disko at rest: the game is missing on the server".
3. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: the game is missing on the server".
4. When "Server has the game now?" is answered "yes": The bubble is the usual one for a game. The screen is then "A game: synced".
5. When "Server has the game now?" is answered "no": The bubble says the same.
6. When "Game closed, emulator still open?" is answered "yes": He speaks of the emulator only. The screen is then "Emulator open, no game: the last three saves".
7. When "Game closed, emulator still open?" is answered "no": The bubble stays about this game.

**TC-FLOW-DISKO-023.** A game: a newer save found.

**Precondition.** The screen of drawing disko 4 is shown.

**Steps and expected results.**

1. Taps Restart: The bubble closes. The emulator closes and opens again, so that the newer save is put in place, and his badge is the arrow until that is over. It is never restarted unasked.
2. Taps the tile, beside Restart: Nothing. Only Restart is pressed, not the tile.
3. Taps anywhere else: The bubble closes. The newer save is not put in place while the emulator is on the screen. The red badge stays. Sync is not in this bubble. The screen is then "Disko at rest: needs you".
4. Taps Back in the header, when the bubble was opened from the emulator's list: The list is shown again. The screen is then "Emulator open, no game: a save needs you".
5. When "Can the app reach the emulator?" is answered "yes, Unlock is done and it is connected": His line says that Restart closes the emulator to load the save.
6. When "Can the app reach the emulator?" is answered "no": His line is "Found a newer save. Close RetroArch to load it." There is no Restart.
7. When "Game writes a save before Restart?" is answered "yes": The two are two different saves, and the player picks. Nothing is overwritten. The screen is then "A game: two different saves".
8. When "Game writes a save before Restart?" is answered "no": The bubble stays as it is, red.
9. When "Emulator left without Restart?" is answered "yes": The newer save is put in place then, and the red badge goes.
10. When "Emulator left without Restart?" is answered "no": The newer save waits. It is not put in place.

**TC-FLOW-DISKO-024.** A game: two different saves.

**Precondition.** The screen of drawing disko 5 is shown.

**Steps and expected results.**

1. Taps the tile of this device's save: That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game's history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick. The screen is then "Disko at rest: moving".
2. Taps the tile of the other device's save: That save is picked and kept. Both saves stay in the game's history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place.
3. Taps anywhere else: The bubble closes. Nothing is picked and nothing is overwritten. The red badge stays. Sync is not in this bubble, and a tile has no button. The screen is then "Disko at rest: needs you".
4. When "Will the emulator be closed?" is answered "yes, for the other device's save": His line ends with "This closes RetroArch.".
5. When "Will the emulator be closed?" is answered "no": That sentence is not there.
6. When "Answered on the app's pages?" is answered "yes, in the bottom card": It is answered here too. The red badge goes when the check after the answer finds nothing left to ask. The screen is then "A game: synced".
7. When "Answered on the app's pages?" is answered "no": The choice waits, red.
8. When "Game writes a save before the pick?" is answered "yes": Nothing is overwritten. The tile of this device shows the save just written, and the choice waits.
9. When "Game writes a save before the pick?" is answered "no": The two tiles stay.
10. When "Found while no emulator is open?" is answered "yes": It does not wait for Disko. It is a notification and stands in the bottom card of the app's pages. At Disko it is met when this emulator is opened.
11. When "Found while no emulator is open?" is answered "no": The player meets it at Disko, on opening the game.
12. When "Is the save held back?" is answered "yes": In the place of "Two different saves" stands the line that names what looks wrong, as in "Older save". His line is "Pick the one to play. Both are kept." The first tile is the save on this device, the second the save last synced. The screen is then "A game: a save held back".
13. When "Is the save held back?" is answered "no": The bubble is as drawn.

**TC-FLOW-DISKO-025.** Emulator open, no game: fewer than three saves.

**Precondition.** The screen of drawing disko-rest 19 is shown.

**Steps and expected results.**

1. Taps Sync: Everything of this emulator is synced. The moving bar stands in the place of Sync until it is done. His badge shows the turning mark, the arrow when a save moves, and then the tick.
2. Taps the synced card: Nothing. The card is complete in itself and leads nowhere.
3. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. He is at rest again, gray. The screen is then "Disko at rest: resting".
4. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
5. When "Another save synced in this emulator?" is answered "yes": It is the newest card and stands first. From three on, the three newest are shown. The screen is then "Emulator open, no game: the last three saves".
6. When "Another save synced in this emulator?" is answered "no": The bubble holds as many cards as there are.
7. When "A save needs the player?" is answered "yes": Its card stands apart on top, and the synced cards follow. The screen is then "Emulator open, no game: a save needs you".
8. When "A save needs the player?" is answered "no": The list stays as it is.
9. When "Emulator itself needs the player?" is answered "locked by Android": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: locked by Android".
10. When "Emulator itself needs the player?" is answered "no new saves": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: no new saves".
11. When "Emulator itself needs the player?" is answered "saves found in more than one folder": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: saves in more than one folder".
12. When "Emulator itself needs the player?" is answered "folder cannot be reached": The emulator's bubble stands alone. No games are listed. The screen is then "The emulator needs you: the folder cannot be reached".
13. When "Emulator itself needs the player?" is answered "no": The list is shown.
14. When "Game started and known?" is answered "yes": His bubble is about that game, whichever way it was started, before it has made a save. The screen is then "A game: synced".
15. When "Game started and known?" is answered "started, and he cannot tell which": The bubble says so. The screen is then "A game: he cannot tell which".
16. When "Game started and known?" is answered "started from a folder taken out": The bubble names the game and says that it is not in the games folders. The screen is then "A game: from a folder taken out".
17. When "Game started and known?" is answered "no": He speaks of the emulator only.
18. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
19. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-026.** Emulator open, no game: no saves yet.

**Precondition.** The screen of drawing disko-rest 20 is shown.

**Steps and expected results.**

1. Taps Sync: Everything of this emulator is looked at now. With no save found the bubble stays as it is.
2. Taps the line "No saves yet": Nothing. The line leads nowhere.
3. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. He is at rest again, gray. The screen is then "Disko at rest: resting".
4. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
5. When "First save synced in this emulator?" is answered "yes": Its card stands in the place of the line. The screen is then "Emulator open, no game: fewer than three saves".
6. When "First save synced in this emulator?" is answered "no": The bubble says "No saves yet".
7. When "Game started and known?" is answered "yes, and it has no save yet": His bubble is about that game, with the line "No save yet". The screen is then "A game: no save yet".
8. When "Game started and known?" is answered "yes, and it has a save": His bubble is about that game. The screen is then "A game: synced".
9. When "Game started and known?" is answered "no": He speaks of the emulator only.
10. When "Emulator itself needs the player?" is answered "locked by Android": The emulator's bubble stands alone. The screen is then "The emulator needs you: locked by Android".
11. When "Emulator itself needs the player?" is answered "no new saves": The emulator's bubble stands alone. The screen is then "The emulator needs you: no new saves".
12. When "Emulator itself needs the player?" is answered "saves found in more than one folder": The emulator's bubble stands alone. The screen is then "The emulator needs you: saves in more than one folder".
13. When "Emulator itself needs the player?" is answered "folder cannot be reached": The emulator's bubble stands alone. The screen is then "The emulator needs you: the folder cannot be reached".
14. When "Emulator itself needs the player?" is answered "no": This bubble is shown.
15. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
16. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-027.** Emulator open, no game: two games need you.

**Precondition.** The screen of drawing disko-rest 21 is shown.

**Steps and expected results.**

1. Taps the first card on top: That game's choice opens in the same bubble: his line and the two saves as tiles. The screen is then "Tapping the card that needs you: the choice".
2. Taps the second card on top: That game's choice opens in the same bubble: the same tiles, with his line "Pick the one to play. Both are kept." The first tile is the save on this device, the second the save last synced. The screen is then "Tapping the card that needs you: a save held back".
3. Taps Sync: Everything of this emulator is synced. His badge stays red. The cards on top stay until they are answered.
4. Taps the synced card: Nothing. Only a card that needs the player can be tapped.
5. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The red badge stays. The screen is then "Disko at rest: needs you".
6. When "In which order do the cards stand?" is answered "two games": The newest matter stands on top and the other follows. One synced card stands under them.
7. When "In which order do the cards stand?" is answered "three games or more": The bubble still holds three cards: the three newest that need the player. No synced card is shown.
8. When "One of them answered?" is answered "yes, one": Its card goes when the check after the answer finds nothing left to ask. The other stays on top, and the two newest synced saves follow. The screen is then "Emulator open, no game: a save needs you".
9. When "One of them answered?" is answered "yes, both": The three newest synced saves are shown. The red badge goes. The screen is then "Emulator open, no game: the last three saves".
10. When "One of them answered?" is answered "no": Both cards stay on top, red.
11. When "One of those games started?" is answered "the one with two different saves": His bubble is about that game, with the same choice. The screen is then "A game: two different saves".
12. When "One of those games started?" is answered "the one with the save held back": His bubble is about that game, with the same choice. The screen is then "A game: a save held back".
13. When "One of those games started?" is answered "no": The list stays.

**TC-FLOW-DISKO-028.** The emulator needs you: saves in more than one folder.

**Precondition.** The screen of drawing disko-rest 22 is shown.

**Steps and expected results.**

1. Taps Choose: PixelRelay opens on this emulator's save folder page.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The red badge stays. The screen is then "Disko at rest: needs you".
3. When "Folder chosen in PixelRelay?" is answered "yes": The red badge goes when the check after the answer finds nothing left to ask. His bubble is the list of saves again. The screen is then "Emulator open, no game: the last three saves".
4. When "Folder chosen in PixelRelay?" is answered "no": The red badge stays. This bubble is the only one, also with a game running. No games are listed, because none of them is syncing.
5. When "Sync in the emulator's bubble?" is answered "no": Sync is not shown in the emulator's bubble that asks for Unlock or Choose.

**TC-FLOW-DISKO-029.** The emulator needs you: the folder cannot be reached.

**Precondition.** The screen of drawing disko-rest 23 is shown.

**Steps and expected results.**

1. Taps Choose: PixelRelay opens on this emulator's save folder page.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The red badge stays. The screen is then "Disko at rest: needs you".
3. When "Folder chosen in PixelRelay?" is answered "yes": The red badge goes when the check after the answer finds nothing left to ask. His bubble is the list of saves again. The screen is then "Emulator open, no game: the last three saves".
4. When "Folder chosen in PixelRelay?" is answered "no": The red badge stays. This bubble is the only one, also with a game running. No games are listed, because none of them is syncing.
5. When "Is the storage itself there?" is answered "yes": The bubble is as drawn, with Choose.
6. When "Is the storage itself there?" is answered "the SD card is out": He stays gray and says "Not synced · SD card not found". There is no Choose.
7. When "Is the storage itself there?" is answered "locked after a restart": He stays gray and says "Not synced · Turn Wi-Fi on once". There is no Choose.
8. When "Folder reached again by itself?" is answered "yes": The red badge goes when the next check finds the folder. His bubble is the list of saves again. The screen is then "Emulator open, no game: the last three saves".
9. When "Folder reached again by itself?" is answered "no": The bubble stays.
10. When "Sync in the emulator's bubble?" is answered "no": Sync is not shown in the emulator's bubble that asks for Unlock or Choose.

**TC-FLOW-DISKO-030.** A game: a save held back.

**Precondition.** The screen of drawing disko 6 is shown.

**Steps and expected results.**

1. Taps the tile of the save on this device: That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game's history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick. The screen is then "Disko at rest: moving".
2. Taps the tile of the save last synced: That save is picked and kept. Both saves stay in the game's history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place.
3. Taps anywhere else: The bubble closes. Nothing is picked and nothing is overwritten. The red badge stays. Sync is not in this bubble, and a tile has no button. The screen is then "Disko at rest: needs you".
4. When "What looks wrong?" is answered "one of six": The top line names it: "Blank save", "Smaller save", "Missing files", "Major change", "Different format" or "Older save". The rest of the bubble is the same.
5. When "Answered on the app's pages?" is answered "yes, in the bottom card": It is answered here too. The red badge goes when the check after the answer finds nothing left to ask. The screen is then "A game: synced".
6. When "Answered on the app's pages?" is answered "no": The choice waits, red. The held save is not sent.
7. When "Game writes a save before the pick?" is answered "yes": Nothing is overwritten. The tile of this device shows the save just written, and the choice waits.
8. When "Game writes a save before the pick?" is answered "no": The two tiles stay.
9. When "Opened from the emulator's list?" is answered "yes": The same choice stands under the game's card, and the header's icon is Back. The screen is then "Tapping the card that needs you: a save held back".
10. When "Opened from the emulator's list?" is answered "no": The bubble is as drawn.

**TC-FLOW-DISKO-031.** A game: checking.

**Precondition.** The screen of drawing disko 7 is shown.

**Steps and expected results.**

1. Taps the moving bar: Nothing. He is at work already.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The look goes on. The screen is then "Disko at rest: resting".
3. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
4. When "What does the look find?" is answered "the save is on the server and the newest": The line says Synced, with the time. The mark is the tick. The screen is then "A game: synced".
5. When "What does the look find?" is answered "a save to send": The line says "Uploading", and the mark is the arrow. The screen is then "A game: a save is moving".
6. When "What does the look find?" is answered "a newer save from elsewhere": His badge is red, and the bubble asks for Restart. The screen is then "A game: a newer save found".
7. When "What does the look find?" is answered "two different saves": His badge is red, and the bubble asks for a pick. The screen is then "A game: two different saves".
8. When "What does the look find?" is answered "a save that looks wrong": His badge is red, and the bubble asks for a pick, naming what looks wrong. The screen is then "A game: a save held back".
9. When "What does the look find?" is answered "the server is not reached": The line is "Not synced · Server not reached". The screen is then "A game: not synced, server not reached".
10. When "What does the look find?" is answered "the sync fails": The line is "Not synced · Sync failed". The screen is then "A game: not synced, sync failed".
11. When "What does the look find?" is answered "no save of this game, here or on the server": The line is "No save yet". The screen is then "A game: no save yet".
12. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between. The look goes on.
13. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-032.** A game: not synced, server not reached.

**Precondition.** The screen of drawing disko 8 is shown.

**Steps and expected results.**

1. Taps Sync: This game is looked at again now. The screen is then "A game: checking".
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. He is gray, with the gray mark while a save waits: nothing is asked of the player. The screen is then "Disko at rest: resting".
3. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
4. When "Server reached again?" is answered "yes": The app tries again by itself. A save that waited goes up, and the line says "Uploading". The screen is then "A game: a save is moving".
5. When "Server reached again?" is answered "no": The line stays. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card.
6. When "Server reached, but the sync failed?" is answered "yes": The line is "Not synced · Sync failed". The app tries again by itself. Nothing in the bubble is red. The screen is then "A game: not synced, sync failed".
7. When "Server reached, but the sync failed?" is answered "no": The line is as drawn.
8. When "Emulator writes a save meanwhile?" is answered "yes": The save stays on this device and goes up when the server is reached. Nothing is lost.
9. When "Emulator writes a save meanwhile?" is answered "no": Nothing changes.
10. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between. The reason is in the app's bottom card.
11. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-033.** A game: no save yet.

**Precondition.** The screen of drawing disko 9 is shown.

**Steps and expected results.**

1. Taps Sync: Only this game is looked at. The line says "Checking" and the bar moves. With no save found the line is "No save yet" again.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. He is at rest again, gray. The screen is then "Disko at rest: resting".
3. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
4. When "Emulator wrote the first save?" is answered "yes": The line says "Save found", and the save goes up. The screen is then "A game: a save found".
5. When "Emulator wrote the first save?" is answered "no": The line stays "No save yet".
6. When "Save arrived from another device?" is answered "yes": It is not put in place while the emulator is on the screen. His badge is red, and the bubble asks for Restart. The screen is then "A game: a newer save found".
7. When "Save arrived from another device?" is answered "no": Nothing changes.
8. When "Game closed, emulator still open?" is answered "yes": No game runs any more, so he speaks of the emulator only. His bubble is the emulator's. The screen is then "Emulator open, no game: the last three saves".
9. When "Game closed, emulator still open?" is answered "no": The bubble stays about this game.
10. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between.
11. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-034.** A game: not synced, sync failed.

**Precondition.** The screen of drawing disko 10 is shown.

**Steps and expected results.**

1. Taps Sync: This game is looked at again now. The screen is then "A game: checking".
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. He is gray, with the gray mark while a save waits: nothing is asked of the player. The screen is then "Disko at rest: resting".
3. Taps Disko a second time: The bubble closes. A tap anywhere else closes it too. The screen is then "Disko at rest: resting".
4. When "App tried again by itself?" is answered "yes, and the save goes up": The line says "Uploading", and the moving bar stands in the place of Sync. The screen is then "A game: a save is moving".
5. When "App tried again by itself?" is answered "yes, and it failed again": The line stays. Nothing in the bubble is red.
6. When "App tried again by itself?" is answered "not yet": The line stays. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app's bottom card.
7. When "Server not reached any more?" is answered "yes": The line is "Not synced · Server not reached". The screen is then "A game: not synced, server not reached".
8. When "Server not reached any more?" is answered "no": The line is as drawn.
9. When "Emulator writes a save meanwhile?" is answered "yes": The save stays on this device and goes up when a sync goes through. Nothing is lost.
10. When "Emulator writes a save meanwhile?" is answered "no": Nothing changes.
11. When "Game closed, emulator still open?" is answered "yes": No game runs any more, so he speaks of the emulator only. His bubble is the emulator's. The screen is then "Emulator open, no game: the last three saves".
12. When "Game closed, emulator still open?" is answered "no": The bubble stays about this game.
13. When "Emulator left?" is answered "yes": With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between. The reason is in the app's bottom card.
14. When "Emulator left?" is answered "no": He stays.

**TC-FLOW-DISKO-035.** Tapping the card that needs you: a save held back.

**Precondition.** The screen of drawing disko-rest 24 is shown.

**Steps and expected results.**

1. Taps the tile of the save on this device: That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game's history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick. The screen is then "Disko at rest: moving".
2. Taps the tile of the save last synced: That save is picked and kept. Both saves stay in the game's history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place.
3. Taps Back, the arrow in the bubble's header: The list is shown again, with the card on top. The screen is then "Emulator open, no game: a save needs you".
4. Taps the card on top: Nothing. The choice stands open under it.
5. Taps anywhere else: The bubble closes. Nothing is picked and nothing is overwritten. The held save is not sent. The red badge stays. The screen is then "Disko at rest: needs you".
6. When "What looks wrong?" is answered "one of six": The card on top names it: "Blank save", "Smaller save", "Missing files", "Major change", "Different format" or "Older save". The rest of the bubble is the same.
7. When "Answered on the app's pages?" is answered "yes, in the bottom card": The card goes when the check after the answer finds nothing left to ask. The newest synced saves are shown. The screen is then "Emulator open, no game: the last three saves".
8. When "Answered on the app's pages?" is answered "no": The choice waits, red. The held save is not sent.
9. When "That game started?" is answered "yes": His bubble is about that game, with the same choice. The screen is then "A game: a save held back".
10. When "That game started?" is answered "no": The choice stays.
11. When "Sync in the choice?" is answered "no": Sync is not there. The choice is the only thing to press.

**TC-FLOW-DISKO-036.** A game: he cannot tell which.

**Precondition.** The screen of drawing disko 14 is shown.

**Steps and expected results.**

1. Taps the card or his line: Nothing. There is nothing to press in this bubble.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The gray mark stays. The screen is then "Disko at rest: the game is missing on the server".
3. When "Is the game known now?" is answered "yes": The bubble is the usual one for that game. The screen is then "A game: synced".
4. When "Is the game known now?" is answered "no": The bubble stays as it is. No other game is named.
5. When "Game closed, emulator still open?" is answered "yes": He speaks of the emulator only. The screen is then "Emulator open, no game: the last three saves".
6. When "Game closed, emulator still open?" is answered "no": The bubble stays.

**TC-FLOW-DISKO-037.** A game: from a folder taken out.

**Precondition.** The screen of drawing disko 15 is shown.

**Steps and expected results.**

1. Taps the game or his line: Nothing. There is nothing to press in this bubble.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The gray mark stays. The screen is then "Disko at rest: the game is missing on the server".
3. When "Is the folder added again?" is answered "yes, by the player in Settings": The game is one of the games here, and the bubble is the usual one. The screen is then "A game: synced".
4. When "Is the folder added again?" is answered "no": The bubble stays as it is. The app does not add the folder by itself.
5. When "Game closed, emulator still open?" is answered "yes": He speaks of the emulator only. The screen is then "Emulator open, no game: the last three saves".
6. When "Game closed, emulator still open?" is answered "no": The bubble stays about this game.

**TC-FLOW-DISKO-038.** At the edge: where the strip stands.

**Precondition.** The screen of drawing disko-rest 31 is shown.

**Steps and expected results.**

1. Touches the dashed part, or slides a finger in it: Disko comes out, and he stays out until the emulator is left. The screen is then "Disko at rest: resting".
2. Swipes in from the middle of the edge: The handheld's own menu opens. The strip is not there.
3. When "How does he start next time?" is answered ""Starts as" is Disko": He is beside the game, at rest. The screen is then "Disko at rest: resting".
4. When "How does he start next time?" is answered ""Starts as" is Edge strip": He is the strip at the edge. The screen is then "At the edge: nothing needs you".
5. When "App ended by Android in the game?" is answered "yes, and started again": He is back by himself, where he was put or as he starts, and names the same game.
6. When "App ended by Android in the game?" is answered "no": Nothing changes.

**TC-FLOW-DISKO-039.** A game: not supported.

**Precondition.** The screen of drawing disko 16 is shown.

**Steps and expected results.**

1. Taps the game or his line: Nothing. There is nothing to press in this bubble.
2. Taps anywhere else: The bubble closes. The tap is not passed to the emulator. The gray mark stays. The screen is then "Disko at rest: the game is missing on the server".
3. When "Game closed, emulator still open?" is answered "yes": He speaks of the emulator only. The screen is then "Emulator open, no game: the last three saves".
4. When "Game closed, emulator still open?" is answered "no": The bubble stays about this game.
