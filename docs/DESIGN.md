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

**How each variable is filled in.**

| Variable | Filled in by |
| --- | --- |
| Emulator | The list of supported emulators |
| Game | What the save itself says (a code inside it, or its name), leading to a game file on the device; that file's signature then decides |
| Unit | What is written down for each emulator about the shape of its saves |
| Location | Evidence, in one decision (`Engine.ownerOf`): the emulator's own app storage, RetroArch's settings, what Android says the emulator may write, a folder it was seen saving in |

**On the server.** A save hangs under the server's own number for its game. The
server's copy carries no label of its own: each device works out which of its games a
save is for, from its own record and the signature of its own file.

## How a page is built

**Logic apart from drawing.** What a page lists, in which order, what each line says and
what a press does is worked out in a plain Kotlin object, from what the last check of
the saves left. The Composables under it only draw that. So what a page says can be
tested without a screen, and two pages that show the same thing use the same code.

| Page | Logic | Drawn in |
| --- | --- | --- |
| Home | `HomePage` | `HomePage.kt` |
| An emulator | `EmulatorPage`, `PageCards` | `EmulatorPage.kt` |
| A game | `GamePage` | `Games.kt`, `History.kt` |
| An emulator's settings | `EmulatorSettings`, `Engine.needOf` | `EmulatorSettings.kt` |
| The folder browser | `FolderBrowser`, `FolderCards` | `FolderBrowser.kt` |
| Activity | `ActivityRows` | `ActivityPage.kt`, `Settings.kt` |
| Settings and its parts | `SettingsParts` | `Settings.kt`, `About.kt` |
| The bottom card | `BottomCards` | `BottomCard.kt` |
| Disko over an emulator | `DiskoBubbles` | `OpenDisko.kt` |
| Notifications | `Notes` | `Notes.kt` |
| Setup | `SetupSteps` and one object for each step | `Setup.kt`, `Stage.kt` |
| Unlock | `UnlockRows` | `Unlock.kt` |
| The game library and the helper's page | `LibraryStep`, `LibraryTiles`, `MovePage` | `Setup.kt`, `GameLibrary.kt` |

**Pages are routes.** `MainActivity` keeps the pages the player came through as a list of
routes: `home`, `history`, `settings`, `emu|<id>`, `game|...`, `link|<id>` (an
emulator's settings), `browse|...`, `pairing` (Unlock), `server`, `library`, `about`,
`developer`. Back goes one step up. A notification and Disko open a page by its route.

## PR-SETUP-1 Setup asks for three things and ends with the truth

**A server is needed.** PixelRelay syncs through the user's own server. There is no mode
that works without one: the Server step has "Next" lit only once a server is connected.

**Six steps.** Setup is the same on a first device and an added one (`Onboarding` in
`Setup.kt`). The steps and their order are in `SetupSteps`: Welcome, Access, Server, Set
up game library, Appearance, Your saves. The counter says "N of 6". What each page says
is in an object of its own in `SetupSteps.kt`: `WelcomeStep`, `AccessStep`, `ServerStep`,
`HelperPage`, `LibraryStep`, `LibraryTiles`, `LookStep`, `SavesStep`. Each gives the rows,
the one strip under them (`Strip`: where things stand, a count, a bar while work goes
on, a mark when it has ended, at most one button), Disko's line, the main button
(`Main`: its word, and whether it is lit) and where the highlight stands. Setup has no
frame of the app's: it keeps Disko's scene (`Stage.kt`).

| Step | What it asks | Its main button |
| --- | --- | --- |
| Welcome | Nothing | Start |
| Access | Files and Background are required; Notifications, Over other apps and Usage access are recommended | Next, lit when both required rows are ticked |
| Server | A server found on the network, an address typed, or "I need a server" | Next, lit when a server is connected |
| Set up game library | Nothing has to be ticked (PR-SETUP-3) | Use helper, with Skip beside it; Download when a console is ticked; Next once games are on their way or all in place |
| Appearance | Nothing: the theme and the accent color | Next |
| Your saves | A press of Sync | Sync, then Done |

**Access.** Each row says what it is for before Android's own screen opens. A row that
is allowed has its tick and nothing to press. The highlight opens on the first row
still open and moves to the next open row as one ticks itself.

**Server.** The page is one of five (`ServerStep.Page`): the first page with the servers
found on the network, typing an address, the code to approve, connected, or the page of
"I need a server". A code that was refused or ran out is said on its row, and a new one is
asked for only by its button. The code stands on a card of its own (`ApprovalCard`) with
the two ways to approve it: a QR code for a phone, drawn by the app itself, and "Open
here", which opens RomM's own page in the browser. Both use the one address the server
gave with the code. An address that means the handheld itself is refused before a code is
asked for, so the QR code never holds one.

**A page never moves on by itself.** When what the player waited for has happened, a
line changes and the main button lights up (`Main.lit`); the player presses it.

**Your saves.** The step starts nothing by itself (`SavesStep.phase`): it lists the
emulators found, on the same card Home uses (`HomePage.Card`, drawn still), with no
mark. Sync starts the first look. While it runs, the emulator in hand has the turning
mark, those done have their mark, and the others wait, dimmed. The strip then says how
many saves were synced, and offers Unlock when emulators are locked by Android. A save
that needs a decision is counted on the strip and asked about on Home, right after. Once a sync
went through or Sync was pressed, the strip, Disko and the cards go by how the server stands now.
With the server away the main button is Sync, or Done where a sync went through before.

**Setup remembers.** `SetupSession` is kept above the steps. It holds what setup has
found and settled since it was opened: the servers found, whether the games were read
and compared and for which folders, the systems ticked to move, the run of a move and
what moved, and the emulators' marks. Going back and forward repeats no work. The game
library page reads and compares again only when it was not compared yet or another
games folder was chosen since (`LibraryStep.looksAgain`). What lasts longer is kept by
the app itself: the server, the permissions, the games folder and the saves. An app
that was set up and has lost what it cannot work without opens at the step that gives
it back (`SetupSteps.opensAt`).

**Setup asks nothing about emulators** and picks no saves folder.

## PR-SETUP-2 Unlock opens every locked emulator at once

**The gate.** Emulators that keep saves in app storage are locked by Android. Unlock is
done once and opens all of them together. It can be passed over.

**The one reason.** Until it is done, such an emulator needs Unlock, and never says that
the user should save once. `Engine.needOf` gives "Locked by Android" for it
(PR-FIND-7), so its card on Home, the bottom card, its settings and Disko all say the
same, each with the button "Unlock".

**The Unlock page** (`Unlock.kt`, route `pairing`) is four numbered rows
(`UnlockRows.rows`), each named for what to do and ticked as Android reports it: Enable
Developer options, Allow notifications, Enable Wireless debugging, Enter the pairing
code. The last is the pairing, whole: it has its button once the first three are
ticked, starts the wait for the code and opens Android's page, and keeps its button
until the code was taken. Android opens no further than the line "Wireless debugging",
so the presses there are read on the Unlock page before the app is left. The page also says the three things Unlock
is used for (`UnlockRows.USED_FOR`). Done leads back to where the player came from.

**Unlock can be taken away in Android** (`ProtectedAccess`). When the device turns the app's key
down in the sign-in, it is asked a second time after a pause. Turned down again, the app is not
unlocked any more: the emulators are "Locked by Android", and the last row of the Unlock page is
to do again. No Wi-Fi, a port that is gone, no answer and any other fault mean nothing of the
kind. That it was turned down is kept until a connection opens again.

**App storage is reached through the unlock.** A folder inside an emulator's own app storage is
read and written through the unlock, for every emulator alike, RetroArch included.

## PR-SETUP-3 Games are brought over by console, in setup

**In setup the games folder comes first** (`GamesFolderPage`). The step begins with a page that
lists the folders with games, two folders deep on each storage, and the player picks one. It is
the main games folder: the first setup reads it alone, and every new game goes into it. A
folder found alone is picked already. A pick above the games folder leads to the one inside it, and
one of a single console to the folder above (`GamesFolderPage.meant`). Nothing is added behind the
player before the first setup is over. After it the app finds other folders by itself (PR-GAME-1),
and setup run again on a device with several folders keeps them all. The list has the folders the
search found and at most one more, the last one picked with "Browse"; one that was picked and
replaced in the same visit is kept nowhere. Onboarding and everyday use
are two workflows: this page is never opened outside setup.

**The step.** "Set up game library" reads the games on the handheld, compares them with
the server, and shows two sides by console, "Download" and "Upload": what the server has and the handheld lacks,
and what only this handheld has. One is open at a time, so neither is taken for the other.
The page goes by console and knows nothing of emulators: one console can have several, or none.
Where downloads go stands at the foot, with the room there. In setup it is
plain text (`StorageLine`), since the folder was picked on the page before. Opened from Settings it
is a button that chooses the folder (`StorageButton`). With no folder, a button makes one. What stands at the foot is worked out in one
place (`LibraryStep.foot`): one button is what comes next, and "Skip" is beside it while there is
something to skip. While the consoles are shown, the server is asked to look through its folders
every two minutes (`SetupSession.lookAgain`), so games copied on the PC come onto the page. A folder whose console cannot be told
(`RomFolders.unknown`) is asked about first, with a list of consoles, and can be left as
it is.

**Two ways to the handheld.** "Download" puts the games of the ticked consoles into the
app's own download queue. "Use helper" leaves the copying to PixelRelay Helper on the PC, where
the player chooses the way and the consoles. The ticks are for the download alone.
The app uploads no game (PR-GAME-3).

**One page for every way.** The app cannot know what is chosen on the PC, so the helper's page
is the same for all of it: three steps at the PC (`MovePage.STEPS`), with Back alone. "Continue"
comes once games have come. What the app sees for itself it says (`MovePage.said`):
the helper that answers, a run over Wi-Fi with this handheld, and how many new games the server has.
The server is counted after each look through its folders, from the first one on, and the new games
are said when a further look has found no more (`HelperMover.counted`).
Of a cable, and of games that go from the PC to the server, it sees nothing else. It asks the
server to look through its library as the page opens and then every two minutes, never while a
look is going on. Coming back, the page before it reads and compares again.

**Who calls whom.** Over Wi-Fi the app calls the server's own address, so it finds a helper that
is open on the PC the server runs on. The handheld calls the helper and never the other
way round: a PC cannot be sure to reach a handheld, and the player would have to find an
address. With a server on a NAS or another PC nobody answers there, and the helper offers the
cable alone (PR-PROJECT-2.9). Neither has to be there first. The app goes on calling while the helper's page
is open, and the helper listens from the moment a handheld is wanted in it.

**What passes between them.** The app tells the helper the handheld's name, the games of every
console that could go each way, with their consoles, names and sizes, and the free room. The
helper answers that it is ready, that another handheld is connected, or that the two are too far
apart in version, and the page says which. No game's contents pass before "Upload" or "Download" is
pressed in the helper's window. That press is the permission for the one handheld that was picked. The
app puts a game that comes into its console's folder itself. A game that cannot be read is left
out of the lists and does not end the talk.

**The talk itself** is `HelperMover` in the app and `Talk.cs` in the helper: one
connection to one fixed port. A message is its length and that many bytes of JSON. The
answer to that press carries a random key, and every later request has to bring it. A file is
its bytes and then the SHA-256 the sender made while it read them, so no game is read
twice. The receiver keeps a file only when the size and that sum are right, and the app
holds a game that came against the server's list as it does a download (`Library.takeIn`).
The helper lets a handheld go after thirty silent seconds. One that has left its Wi-Fi is noticed
sooner: Windows itself asks whether the other side is there (`Helper.Watch`), so a line that has
gone ends within seconds, and a handheld that is only slow is kept. Without games on their way
the app calls once a second, and only while the helper's page is open, which keeps the screen
on. After a run it calls again, with lists made anew.

**Counting.** The page on the handheld and the status in the window show one count: the
games of this run that arrived whole. The bar moves with the bytes, so that one large game does
not look like standing still.

**A file on its way** is named `<name>.pixelrelay-partial` and gets its own name only
once it is whole, on both sides. The app never lists a file with that ending as a game
and does not count it as arrived.

**The end.** The copying is complete when every game has arrived. It went to its end with some
not copied when single games failed, and it has stopped when Stop was pressed or when the two
cannot reach each other any more. The page tells the three apart. What arrived whole stays, and
the next run compares again and copies what is left. After games
went to the PC the app asks the server to look through its library, and the saves of
those games are looked after from then on (PR-GAME-3).

**Away from the server** both the game library step and the last step go by what the engine
knows. The library step asks the server every five seconds while it is not reached, compares by
itself once it answers, and never says that it is reading meanwhile. In the last step the strip,
Disko and the cards have one source, and the step ends by itself once a look, also one in the
background, had every answer.

**Setup does not wait.** The copying belongs to the app and not to the page: Back and "Continue"
leave the page and the games go on moving. `GamesService` keeps the app running for that, and
for downloads while setup is not over, when `SyncService` does not run yet. It syncs nothing: no
save moves before Sync is pressed on the last step. A queue that was left when the app was
closed goes on when setup is opened again.

**The same page from Settings.** Settings, Games, "Set up game library" opens the page
by itself (`SetupLibraryPage`, route `library`). There it has no "Skip" and no "Next".

**The server's own pages** open in the device's browser, never inside the app.

## PR-SETUP-4 A server can be set up without knowing how

**PixelRelay Helper does it.** "Set up server" is one of the three things it does (PR-PROJECT-2).
It is got on the PC, from the latest release on the project's page. The app names that address,
fetches nothing and carries no copy.

**The app does not follow the helper's work.** On "I need a server" it waits for a
server to appear on the network (`ServerLink.watch`, only while the page is in front), says
"Server found", and lights "Continue", which asks that server for its code. A server that answers and has no account yet is said to need one, and
"Continue" stays dim.

**The order.** This PC, permission, virtualization, a restart if Windows needs one, Docker,
RomM, the network, the account. Virtualization comes before Docker, which does not run without
it. Whether it runs already is asked first, because Windows says that the PC's own setting is
off while it is in use. What is there is not done again.

**Two pages, one press.** The first page has virtualization and Docker, with Docker's terms in
Docker's row; the second has RomM and the account. All that is asked is known before the press on
the first page, so the second begins by itself: after a long installation nobody comes back only
to press again. It has a press of its own where the first page does not come, because Docker is
there, and for a server that is stopped.

**It says what it does.** The look at the PC at the start (`PcSetup.Look`) can take long while
Docker starts, so it has a page of its own (`At.Looking`), without a bar, since nobody knows how
far it is. Back leaves it, and an answer that comes later is dropped. While a server that is there
is started, a part has its tick only when it has answered: Docker, then RomM, then the address,
for which the network and the account are looked at. The bars move by the parts that are over.

**Each step answers with a fixed result,** and the window has a page for each. It never reads
the sentences of another program. A result nobody foresaw leads to one page that names the step
and shows the log.

**No installation is broken off.** An installer that has begun is waited for without an end,
also after "Stop". The PC is kept awake meanwhile, as it is while games are copied.

**Two sets of rights.** What needs an administrator is a small part of its own that is started
for that work alone and named to Windows: Windows' features, the installation or update of
Windows' own Linux layer, the restart into the BIOS, the rule in the firewall and the kind of the
network. The window and all else run as the person who is signed in, so that Docker, the
server and the games belong to that person.

**A Yes that comes too late does nothing.** Windows' question cannot be taken back, and it may be
answered long after the player pressed Cancel. So the program holds a mark in Windows for each
question (`Wanted.cs`, a named event with a number of its own), and the part with administrator
rights looks for it before each thing it does. Cancel, Stop, a newer question and the end of the
program take the mark away. Without it, or where it cannot be read, nothing is done. The mark
says only that the question is still wanted. What is to be done stands in the words Windows
showed.

**Docker that is closed is opened first.** What it holds cannot be seen while it is closed. So
the press on Install opens it before Windows is asked, and the program looks once more before
anything is written. A server, or the data of an earlier one, that shows only then is asked
about like any other. Where Docker is missing, or Windows' features are off, it cannot be opened
first, and Windows is asked at the start.

**What it keeps.** The PC itself says how far the setup is: the features, Docker, the settings
file, the containers and RomM's answer. What the PC cannot say is kept in one small file in the
Windows user's own application folder: the folder, the two options, the agreement to Docker's
terms, and that a restart was asked for. A second one beside it, `shortcut.txt`, has the addresses
that were given a shortcut. The helper does not start itself after a restart.

**The server.** It gets a folder of its own with its settings, and passwords made up on the
spot. RomM's own three folders are made and no console folder: RomM's setup makes those. A
`README.txt` about the server lies in that folder too. On the Desktop stands one shortcut,
`RomM.url`, which opens the server by this PC's own name for itself (`PcSetup.Shortcut`). It is made
once for each address, when the server is ready: one that was deleted or renamed does not come
back, except with a new server. A shortcut of that name that leads elsewhere is the player's own and
stays. For a server on another device none is made.
The start at sign-in is an entry of the Windows user, asks nothing and needs no
administrator rights. It runs a copy of the program that "Start with Windows" keeps in the
person's own application folder. The server still needs someone to be signed in to Windows.
The version of RomM is the one that was last tried (PR-PROJECT-3). RomM says itself whether
it has an account.

**What belongs to somebody else.** A settings file that is not RomM's is not taken for a server.
A RomM that is there is started as it is, with its settings kept, and never gets a second one
beside it without being asked. A database whose settings are gone is left alone, and the new
server gets another name. A port that another program uses, or that Windows keeps, is passed over.

**Where it is.** The last page has the address and the server's folder, as it is on the PC, and
opens it in Windows. A path too long for its field is shortened in its middle, and the pointer
shows all of it.

**Who can reach it.** With "Handheld access" on, the firewall has a rule for the
server's port on private networks. With it off, the port is tied to this PC, because Docker has
rules of its own that would let other devices in.

It never changes the settings or the database of a RomM that is there, and sends nothing
about the PC anywhere.

## PR-SETUP-5 Another server gets everything

**Nothing of the old server is held against the next one.** Connecting to another
server and Sign out go through `Engine.forgetServer`: what was
agreed about every save and every emulator's save states is forgotten
(`BackupLedger.forgetServer`, and the same for the state ledgers), with the lists of
the server's games. The versions kept on this device stay. A record whose server
number no longer stands for its game is kept under the game's own signature, with every
version (`BackupLedger.setAside`). With nothing recorded as agreed, the next look finds
every save and save state on the device as not yet on that server, and sends it or asks
about it by the same rules as any look (PR-SYNC-1). The same server approved again
forgets nothing. Reset app clears all of the app's own records, Unlock included.

**Transfers stop.** `Library.anotherServer` ends every download that was on its way from
the old server, removes the pieces that had arrived, and reads the games afresh.

**Sign out and Reset app say first what goes.** Each is asked in the one warning
(`SettingsParts`), with what the app forgets and what
stays. Sign out forgets the server and leaves the app where it is: no server is
connected, and one button connects one: on the row in Settings, and on the bottom card
everywhere else. "Use another", on the server page that Settings opens, asks the same and
then shows the two ways to a server.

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
whose saves have not been found is shown on Home (PR-SCREEN-5) as waiting: its card
carries the gray hourglass mark. It is not asked about, and there is nothing to set up.
One turned off carries the pause mark (PR-FIND-6).

**An emulator is known before its first save.** A new device gets a game's save and its save
states before the game is first played. An emulator's saves folder is known as soon as the
emulator has made it, which it does the first time it is opened: by the folders it makes, in its
own app storage or wherever the user keeps them. One that saves beside its games is known by
where its games are, and is trusted once it is seen to save there. Where the user picks the folder
(PPSSPP, Azahar), Android's record of what was picked, read through the unlock, comes first and
alone: a folder that only looks like one is not taken beside it, and none is where the record names
none, for it may be a copy the player keeps. Without the unlock the record cannot be read, and at
the first setup the one folder that looks like the emulator's is taken. The folder for save states is
made if it is not there yet, and so is the memory card of a PS2 emulator that has started no
game. An emulator opened for the first time is looked at while it is open. Where it could be
more than one folder, the one it writes in as it is opened is the one, be it only its log; where
that does not tell, it waits for its first save, and Disko says that the server has a save for
the game being played.

**Where an emulator makes its folders is said once** (`FirstRun`). For each emulator there is
one line: the folders it makes, which of them holds the saves, and whether it makes them right
in the folder that is picked or in one of its own inside it, unless the picked one has that name
already. Everything that judges a picked folder goes by that line.

## PR-FIND-2 A game's save is followed to where its emulator writes it

**Whose a written file is** is said in one place (`Engine.ownWork`). The emulators that came to the
front and were left are noted one after the other, also over an end of the app. A file counts as an
emulator's while that one was open and no other was; the moments after it was left count until the
next one is opened, less two seconds, as a card tells no finer. In the first ten seconds after
another was left, a file that this other one would name so may still be its own. A file in which
another emulator's save is followed, by that one's records, is never taken. Nor does a game count
for an emulator that does not play its console. What the player pointed at is taken at their word.

**A folder in the wrong hand heals** (`Engine.giveBack`). A folder in which RetroArch's saves are
followed is let go of by any other emulator, before anything is compared, and no file is written.
What was recorded of a save that was seen there alone is let go of as well, but only once every
folder of that emulator's own can be read. Where it was its only folder, its saves are looked for
anew.

**The folder in use is known before a save, where the emulator says it** (`FirstRun.tells`,
`Engine.livesNow`). PPSSPP writes its settings, and Azahar a new log at every start, in the folder it
uses and in no other. Among the folders Android names as picked, its own storage and the one that
is followed, the one where that file is the newest is in use. Nothing is concluded where a file is
missing, where two are within two seconds of each other, as a card tells no finer, where this app
wrote the file, or where a save was made since in the folder that is followed. It is looked for as
the emulator is opened and left, in a whole look, and when the file changes: its place is watched.

**A picked folder that is gone** (`Engine.renamedTo`) may have been renamed: Android's record, where
it can be read, still has the name it had. The one that holds every synced save just as it was is
taken for it, with the unlock and without. Where none does, nothing is taken, and the next save
tells where the emulator lives. An exact copy that is up to date looks the same as a renamed
folder. An emulator of which nothing was ever synced has nothing to be known by, and is found as at
the first setup.

**A folder is changed by a save.** When an emulator is seen to save a game in another folder
than the one held for it, that folder is that game's from then on. Where the emulator's own
folders lie around the saves (`FirstRun.around`), it lives there now, and all its saves are
looked after there. Without them its other games stay where they are. A folder counts as the
emulator's once it was seen to save there. Nothing recorded about the old folder is held against
the new one, a different save there is a conflict (PR-SAFE-2), and no other emulator is touched.
A place pointed at by hand (PR-FIND-1) is taken the same way.

**An emulator that was installed again knows nothing of its old folder.** Android keeps when an
app was installed, and an update does not change that (`Engine.noteInstall`). After a new
install the folder held before is not trusted: Android's record of the folder the emulator was
given, read through the unlock, says which it is now, and the server's saves are put there
before it is played. Where nothing says it, the emulator has no place (`Engine.unplaced`): it
waits for its first save at every place, its settings name no folder, and nothing of it is
called synced (PR-SYNC-5). The next save it is seen to make settles that for all its saves: in
another folder, that is the one; in the old one, only when it was written after the new install
and not by this app. The old folder is left as it is.

**Save states go with the saves.** Where they lie beside them and have no folder of their own,
they are looked for in the new place too. What each slot held stays known, so that an older
state found there is told from a new one, and one that is not there is not taken for deleted.

**A folder changed inside an emulator is followed.** When an emulator was used and no
new save of the game played appeared where it is known, the app looks again where it
looks first (PR-FIND-1), then on the rest of the device's storage, for saves of that
emulator written while it was open. One found in another folder is followed there. None
found says nothing new: people often play without saving (PR-FIND-7).

**A folder that was picked for one game before the app came** (`Engine.tiePicked`). Android's record,
read through the unlock, says which folders the emulator was given. One with the emulator's own
file beside it (`SaveSource.beside`) and a save in it was picked for a game. Which game is told by
the save alone: it has to be a version of exactly one game, among those kept here or on the server.
Then the folder is that game's, its save is one of its own, and what differs from the server's is
asked about. Without every answer from the server nothing is concluded. While the game is not
known, a game of that emulator is called synced only when it was seen to be saved in the
emulator's own folder after the pick, by the date of that file (`HomeBook.sawAt`). It is looked for
in a whole look and as the emulator is opened. Peanuts Native keeps such a file. With an emulator
that keeps none, the folder is known from the first save written in it.

**A PS2 emulator's cards are the ones in its two slots.** `CardsInUse` reads the names from
the settings ARMSX2 keeps beside its cards, and takes the standard names (`Mcd001.ps2`,
`Mcd002.ps2`) where nothing says so, as with NetherSX2. A card named by a disc code is one
game's own and is not followed. When a card is no longer in use, what was agreed with the
server stays known and only its place is forgotten: an older save on the card now in use is
asked about, never sent as progress (PR-FIND-2.8, PR-FIND-2.9).

**RetroArch's folders are the ones in its own settings.** RetroArch writes down where it
saves, and that is read on every pass, for its saves and its save states. When it names
another folder that is there, the app moves to it by itself, without a question, and says
so afterward: from where, to where, and why. Nothing recorded about the old folder is held
against the new one, so a different save there is asked about and an empty folder is
filled. When the folder it names is not there, or settings that were read before cannot be
read any more, RetroArch alone waits, keeps the folder it had, and that is said. No usual
folder is ever tried in its place. Settings that were never readable here, or that name no
folder for the saves, leave the folder that is held. Settings that put the save states'
folder at "default" hold the states alone until the player chooses their folder
(PR-STATE-2.3). Where they say that each save is kept beside its game, the games folders
are the place, and only files of RetroArch's own ending (`.srm`) are its saves there.
RetroArch sorts them there as it does anywhere, by the games folder's name and by the
core, starting from the game's own folder. A folder another emulator saves in is that
emulator's, beside the games too.

**Save states beside the games** are a setting of their own in RetroArch, apart from the one
for saves, with a sorting of their own. The games folders are then one tree, named and
walked as for saves, and only a file named as RetroArch names a state is one (PR-STATE-2.4).
The console's folder a game is in says nothing to another device, so a state is sent with
the core that made it, also where RetroArch does not sort by core. One that arrives goes
into its game's own folder, and where RetroArch sorts by core into the folder of the core that
made it. If it came without a core, it goes to the core the game was last played with here,
and stays on the server, shown as waiting, while nothing tells which that is. A state is of
the game in whose folder it is, and never of one that only has the same name. When the
setting is changed, what was recorded of the states in the former place is let go of, so none
is taken for deleted. The folders of the games on the device are watched, and those a state
was found in; no folder is walked for that. With a games folder out of reach the look at
states ends before anything is compared (PR-STATE-2.5).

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
were seen to be one and the same as the emulator was opened, as when saves were copied to a new
folder, the one it writes goes on from the other, and nothing is asked (`Engine.wereSame`). That
holds for every folder alike, one that was picked for a single game too: what lay there was seen,
or it is asked. A game's save is
kept the same in every folder its emulator was seen to save in, so that whichever it
opens is the right one. Only a copy the app knows is ever replaced by this, and never
while the emulator is open. An emulator that lets no new file be made in its folder has
to make it: the save waits for that game alone, is put in once the file is there and the
emulator is closed, and holds up no other game.

## PR-FIND-3 A save lands where the emulator will open it

**A save comes down where this device will open it.** RetroArch keeps a list of what was
played with which core, and each core can have its own folder. A save is put in the
folder RetroArch last played that game from on this device. For a game its list does not
have, the folder its save lies in here is the place, as long as that folder's core was used on
this device for that system: what another game was played with moves no save (PR-FIND-3.3).
One that was deleted, or whose folder was emptied, comes back to where it last lay. Where that
core was never used here, as when the saves arrived on a new device before anything was played,
and for a game that never had a save here, it is the folder last used for that
system (PR-FIND-3.4), and when the list does not say that either, the one folder this device has for that
system, else the folder the save came from, which is made if it is not there. Where
RetroArch has played a game with another core since, its save is copied there, and the file it
was copied from stays. A game whose file was renamed keeps its line of the list
(PR-MATCH-1.9). Of two games by one name on this device, a save
is the one's that the folder it is in tells, or that was seen to be played; where
neither tells, it is left alone. A save that is gone from where it was is missing, also
when old copies of it are left in other cores' folders. Nothing is said about any of
this. An emulator with one place for each save has nothing to choose between.

## PR-FIND-4 An emulator works fully, or it is not synced

**One rule for every emulator.** How an emulator is added, where its saves are, and how
they sync follows the same rules for every emulator. Where a rule differs, the
difference is about the kind of save (a save file, a shared memory card), never about
which emulator it is.

**Two states only.** An emulator either works or is not synced. It shows as working only
after a real save has been through it on a real device. Emulators that are not synced have
no card.

**A design is for every supported emulator, or it is not built.** PixelRelay is released
with every emulator it lists as supported. A change to how saves are found, followed or
shown is built only once there is a path for each of them, and is then tested on each of
them. One emulator without a path holds the change back, unless the project's owner
accepts the gap for that emulator; it is then written in the table of emulators.

**Each emulator says which game files it is checked with.** An emulator is never called
supported as a whole. Its line in the README names the kinds of game file a save can be
tied to its game from: "Any" where a save is named after its game, else the kinds the
game's code can be read out of. The app holds the same list (`SaveSources`).

**Switch emulators but one are not synced.** A Switch save is filed under its game's title number, and most
Switch game files give that number only with console keys, which the app does not carry.
An emulator works for every game file of its system or it is not synced, so Eden and its
family are not. Peanuts Native is held to the same rule and
meets it: the only game file it plays from is the `.nup` it makes itself, and every
`.nup` gives the number.

**The list of emulators follows the Obtainium Emulation Pack.** PixelRelay recognizes
every emulator in the [Obtainium Emulation
Pack](https://github.com/RJNY/Obtainium-Emulation-Pack). `python
android/qa/emulator-list.py` says what the pack has that the list does not, and
`--write` adds it. Recognizing is not supporting: a new one is not synced until a real save
has been through it. The script names what of the pack is left out: Flycast. The app takes a
list from outside only when it is newer than its own.

## PR-FIND-5 Two versions of one emulator share a save

**Versions of one emulator share its saves.** An emulator and its forks keep saves the
same way, each in a folder of its own. Each one that is installed is its own card, added
when its saves are found like any emulator (PR-FIND-1). Of two versions of RetroArch, or of
one PS2 emulator, only one is looked after.
ARMSX2 and NetherSX2 are two emulators, not two versions of one. Versions share one
save for each game: on one device and across devices, a save made in one is put in the
others, by the same rules as between two devices (PR-SAFE-3, PR-SAFE-2, PR-SYNC-2). Which apps
are versions of which emulator is in the list of emulators (PR-FIND-4). That list is data:
a new fork needs a line in it, and no new version of the app.

## PR-FIND-6 One switch turns an emulator off

**Turning an emulator off touches nothing of its own.** An emulator's settings begin
with one switch, Sync. The switch does not ask. Off, the app stops looking after the
emulator: its folder and its saves are left exactly as they are, `Engine.needOf` gives
no reason for it, and no row of its settings carries a mark. Its card on Home has the
gray pause mark. Its page still opens, and there the bottom card says "Sync off" with
the button "Turn on", last of all cards. On again, it goes on in the folder it had.
There is no second way to stop one emulator.

## PR-FIND-7 A change inside an emulator does not go unnoticed

**The check.** When an emulator was opened and left and no save in its folder has
changed since, that opening is counted (`LastSave`). After five openings in a row
without a new save, each at least 12 hours after the one counted before it, the
emulator is flagged. Openings closer together count as one. Why is not claimed, as it
cannot be known. Before that point nothing is shown. Any new save, or a folder chosen,
starts the count again from nothing; choosing the same folder again settles it too
(`Engine.useChosen`). In a development build both numbers can be changed under Developer
tools, where the usual ones are shown beside them. RetroArch, while its folder is followed (PR-FIND-2),
needs none of it.

**One place says what an emulator needs.** `Engine.needOf(id)` gives the one reason that
stands in the way of an emulator's saves, the most pressing first
(`EmulatorSettings.reason`):

| Reason | The row says | Button |
| --- | --- | --- |
| Its saves are in app storage and the device is locked | Locked by Android | Unlock |
| Its saves were found in several folders | Found in N folders | Choose |
| Its folder, or for RetroArch the folder its settings name, cannot be reached | Cannot be reached | Choose |
| It was flagged by the check above | No new saves here | Choose |

An emulator whose sync is off has none. The settings row, the bottom card, the dot on
the gear of the emulator's page, the mark on Home, Disko's bubble and the notification
all read this one answer, so they never disagree.

**"Not synced", one press away.** The app does not report that it noticed something.
The bottom card says "Not synced" with the emulator's name, the reason under it, and
the button of the table. "Choose" opens the folder browser for that emulator (route
`browse|<id>`); "Unlock" opens the Unlock page.

**An emulator's settings** (`EmulatorSettings.rows`, route `link|<id>`) are rows in one
layout: Sync, Saves, Save states, a row for each core of RetroArch's that keeps its own
folder, and Access. A folder row is found, waiting for a first save, or needs the
player, and nothing else. RetroArch's folders are set in RetroArch: its folder rows say
so and have no button.

**The folder browser** (`FolderBrowser`) opens on the places to start from. Inside a
folder it lists the folders there, each with what the app finds in it; those that hold
saves come first. The names are shown before the counts, and the counts are filled in as
they come; the order changes only while the player has not moved (`FolderBrowser.settled`).
The bottom card is the folder stood in, with "Select", and says "Counting" until its count
is known. A whole
storage is where to start looking, not a folder to take. Choosing a folder only tells
the app where to look: nothing in a folder is moved or deleted.

## PR-FIND-8 A game whose saves cannot be synced says so

**One rule, asked in one place.** Everything that shows a game asks the same function, by the
game's emulator, its console, the core it was played with and its kind of file. The answer is
worked out in this order:

1. The server lacks the game: "Missing on server" (PR-GAME-3).
2. A save of its own, or a save state the app syncs, is there: a game like any other.
3. The app knows that no save of its own can be tied to it: "Not supported".
4. Anything else: "No save yet".

**What the app knows is one table** (`SaveSources`), a line for each emulator with its console,
its cores or its kinds of file, beside what says which systems a core runs (`Matcher`). No
other place names one of these consoles, and no page has a condition of its own: Dreamcast, arcade and Wii in RetroArch, Wii in Dolphin, 3DS in PokeDaisy, and
the kinds of file an emulator's row does not name. Sega CD depends on the core: Genesis Plus GX
keeps one memory for all games, others keep one for each. So a Sega CD game is not supported
only once RetroArch's own list says that it was played with that core.

**To support one of them is to take its line out** and to add what reads its saves. Nothing is
stored about it, on the device or on the server, so nothing old is left to clear. Its saves then
go through the same first look as in an emulator that is new to the app: one that is only here
goes up, one that is only there comes down, and two different ones are asked about (PR-SAFE-2).

**It is counted nowhere.** Such a game is left out when an emulator's mark is worked out
(PR-SCREEN-3), and it makes no bottom card and no notification.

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
game is deleted. There is no pass over the whole library. A game that was downloaded by
the app is tied by that transfer, and nothing is compared. What was found is
kept with the file's size and time, and found again when either has changed.

**A renamed file** is known by its contents, so its record goes on. The save in use is copied to the
new name, whatever its state, and the old file is no longer looked at. While one of the games
folders cannot be read, a game that is seen under its new name counts as here. Which of two saves
is the later one is told by the order in which the server had them (`BackupLedger.wasSince`).

**What a page shows before that.** A list of games with nothing compared yet pairs files
with the server's by size and name, and marks nothing on the strength of it: no save is
sent, fetched or shown by a pair made that way, and no game is deleted by it.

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
been through it (PR-FIND-4). The PSP and the GameCube cores are.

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

## PR-MATCH-5 Only the emulators on the device count

**Gone is only what is known to be gone.** An emulator that is being updated, a lock of
Android's or a card that is out says nothing about whether the emulator is installed.

**Uninstalled, it is left out, and nothing is thrown away.** What was saved in it last is
sent. After that nothing is written for it. Its record and its earlier saves stay, so it goes
on where it was once it is installed again. Hiding its card is about the card and nothing
else, and installing it again ends that.

**What Android deleted with it goes up from the kept version.** The app keeps a version of every
save it reads. Where an emulator's own storage goes with it, a last save that had not reached
the server is sent from that version, once the server answers. If another device saved meanwhile,
the server cannot take it, and the version stays on this device. Lost is
only a save the app never got to read, and one whose version Reset app removes before the server
is back.

**Every list asks the same question.** The way to another emulator, Search, the counts, the
marks, the cards and the notifications go through the emulators that are installed.

## PR-SYNC-1 Saves sync by themselves

**Sync needs no one.** Sync is automatic. Nothing is confirmed, and the user is asked
only about a conflict (PR-SAFE-2) and a save that looks wrong (PR-SAFE-3).

**What is looked after is synced, all of it.** Once an emulator's saves are found, every
game's save there is the same on every device you own. That is the whole of what the app
does. There is no choice per game: no save in a looked-after folder is skipped, kept off
a device, or kept off the server. An emulator that is not to be synced is turned off
(PR-FIND-6). Pause, in the notification, stops everything for a while; it does not set
anything apart. A save missing on a device comes back by itself (PR-SAFE-4).

**Saves move from the first look.** Once a server is connected, saves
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
is known by its app. Android keeps one watch for a folder in an app, and a second one silently
takes the place of the first. So the app has one watch for each folder, for the games and for
every emulator's saves together, and what happens there is told to all who asked
(PR-SYNC-2.10, PR-DISKO-1.13). That look uses the games the last whole look listed, goes through
that emulator's saves and no other's, and every other emulator keeps what was last found
of it. A save needs one second of quiet once its emulator has left the screen, two while
it is still on it, counted from the writing. The device that sent it tells the others on the network, each by its
address once they have greeted each other, which
emulator's save went, and they look at that one alone, at once. A whole look is made when
the app's service starts and every fifteen minutes. When the screen comes on or the network
comes back, the server is first asked whether its saves changed, and a look follows only
when they did, when the server had been away, or when a save here waits to be read.
Not counted: the time a newer save waits for its emulator to leave the screen there, or,
for a memory card, for its emulator to close. Devices on the same network tell each other at
once. One that was not told, because it is on another network or the message was lost,
sees it by looking at the server's list every half minute while its screen is on.
Without Usage access nothing says which app is on the screen, and Android tells the app nothing of
files behind the lock, nor of those written through its file picker (`Engine.unseenEmulators`).
Those emulators are looked at as the app is opened (`appOpened`). While the screen is on, the
times of their files are asked for every two minutes, and once as it goes off (`changedUnseen`),
and an emulator is looked at only when one changed. Behind the lock that is asked only while the
connection stands (`ProtectedAccess.standing`): nothing is switched on for it. What is left waits
for the whole look.
That list also tells whose saves changed (`Engine.movedIn`), by the line each is filed under, and
those emulators alone are looked at. Everything is looked at when a save state changed, when a
game is not known here yet, or when a line belongs to nothing here. What this device sent itself is
known by its number and its contents, and starts no look (`ownDoing`). A save written as its
emulator closes is a moment old when it is first looked at: it is looked at again in
seconds. A save written while its emulator stays open goes in seconds too: a player may
never close it. Each
change after it is treated the same. When old versions are cleared, those that were
followed by another within ten minutes go first, so a game that writes all the time does
not push out the saves of other days. Disko's Sync, pressed while a save is being written,
waits for the two seconds of quiet and then sends the save.

A save on a memory card goes up the same way, while its emulator is open. The emulator
keeps the card open, and Android tells of a written file only once it is closed, so the
cards of an open emulator are asked about every few seconds. A card is written in
pieces. A save that is missing, cannot be read, holds nothing, or is less than the save
before it may be half of one: it is read only after a quiet minute, and is neither sent
nor asked about before. A card on which every save is already known is owed no wait: the app has just written it
itself, or another save on it waits for the player's choice.

## PR-SYNC-3 A save made just before sleep still goes

**A save made just before sleep goes before the device sleeps.** A handheld is put to
sleep with the game open, often right after saving. The device is kept awake for the
seconds it takes to look and to send, then let go: at most two minutes, and not at all
when no emulator is open and nothing is waiting. While the screen is off an emulator
left open counts as left (PR-SYNC-2).
Save states go the same way. Without the server or a network the save goes on waking.

## PR-SYNC-4 Away from the server, nothing is lost and it is said

**Away from the server, the app says so in seconds.** A server that cannot be reached is
found out in seconds, once, and the look ends there: it does not wait on each thing it
would have asked.

**A short break is not shown.** A question without an answer is asked again after about 2, 7, 17
and 37 seconds, and the same after the network is back, until a whole look had every answer; not
while the screen is off. Only after 30 seconds without any answer do the pages say "Server not
reached": once, everywhere together. The same 30 seconds hold when Android says that there is no
network at all, when the server answers with an error, and when something that is no RomM
answers in its place. The way back is one change as well, when a whole look has had every
answer. A save made in those 30 seconds stays on its way until it is through or they are over.
While the server is known to be away, a new save is "Not synced" from the beginning, which is no
change of the status. A press on Sync does not wait for the 30 seconds: it is answered once its
own tries are over. A handheld that sleeps lets its network go, so the 30 seconds begin when it
is awake again. An app that is started anew while the server is away goes on saying so. A device
that the server no longer accepts, and files that Android does not give, are said at once: only
the user can mend them.

**Who is to blame is told apart** (`LookEnd`, `answerOf`). No answer and an answer that is an error
are both "Server not reached" to the user, and the record has the error itself. A fault of the app
is "Sync failed", and a file that cannot be read is no fault of the server.

## PR-SYNC-5 "Synced" is only said when it is true

**One place decides** (`Standing`). How a save, a memory card's save and a save state stand is
decided once, from the save here, the save on the server and whether the server answered. There
are four answers, each with its one reason: synced, on its way, not synced, and needs the user.
The pages, the bottom card, Disko, the notification and Activity show that answer. A save whose
game is not compared with the server's is on its way only while the games are being compared.
"Synced" needs proof: the server confirmed this very save, or was asked and has the same one. An
error, no answer and anything unknown are "Not synced".

**The status is calm** (`Calm`). It stands between the decision and what is shown. A look in the
background is not seen, and changes only what has another result. "Checking" is for the user's
own press, for where nothing is known yet, and for a save on its way. A save the user makes
changes the status at once: on its way, then synced. Several saves in a row stay on their way
until it is quiet. A transfer is tried three times within about 30 seconds before it is said to
have failed. What is shown stands for at least 2 seconds, and a save that comes from the server
and is there within 1 second is not shown on its way. None of this holds back the other side:
"Synced" goes the moment the save changes on the device. A change of the status makes no
notification; only what needs the user does.

**A check mark is earned: by finding the saves, or by seeing one written.** An
emulator's folder is trusted when the app found that emulator's saves in that one folder
by looking (PR-FIND-1), when it saw the emulator write a save there, or, for RetroArch,
when its own settings name it (PR-FIND-2). A place pointed at by hand (PR-FIND-1), and a
folder among several, is trusted only once a save is seen written there. Nothing is
called synced, on a card, a game or in Disko's words, while its emulator's folder is not
trusted and its emulator was not seen to write that save (PR-FIND-2). Until then the
emulator's card and the game have the gray mark with "Not synced", and Disko says "Not synced ·
Save once in the game" (`Because.UNSEEN`). It is not "No save yet", for saves are there.

**Disko calls a save safe only when it was looked for.** Android tells the app at once
of a save in an ordinary folder. It cannot for one in an emulator's own app storage, so
the emulator that is open is asked about every few seconds whether it has written a save
or a save state: it alone, and only for the times of its files. A new save turns Disko
to "Save found" at once, until a look has sent it. Where the folder cannot be asked about,
he says "Not synced", and calls nothing safe.

## PR-SYNC-6 The app is light, and the user goes first

**One look asks for each thing once.** Looking after every emulator takes one list of
the server's games, one of its saves and one of its save states. Each is asked for once
in a look, however many emulators there are, and again only after this app has changed
something on the server. So a look costs the battery and the server the same with ten
emulators as with one. A quiet look, with nothing to move, is over within a few seconds.

**What a person presses goes first.** A press that changes a save, such as Restore or an
answer to a save conflict, does not wait for the app's own looking. A look that is under
way stops before the next emulator, what was pressed is done, and the look begins again
from the start, with fresh lists. It is the same for every emulator. In RetroArch's part, which
can hold many saves, every look stops between two of them for it (`giveWay`).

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
makers' home apps force-stop an app that is closed there, and Android then lets nothing
of it run until it is opened by hand. Such a home app keeps the maker's own list of apps
it leaves alone, and an unlocked device has PixelRelay put on it. Whatever else is on
that list stays. Giving up the unlock takes PixelRelay off it again. "Force stop" in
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

**A choice made without the server is kept** (`Picked`). It stands for exactly the two saves the
user saw, by their contents. Once the server answers it is carried out, if both are still the
same. If one has changed, the question comes again. The same holds for a save on a memory card.
An empty save of the server's can be chosen like any other; the one here is kept first.

**A choice is about the save that was shown** (`SyncRunner.withShown`), by its contents and never by
a file name that was recorded: after a rename that name is the one from before. The file the
emulator reads now is worked out anew (`readNow`). If the save shown is in it, it is sent. If an
older one is there again, which this device and the server had in common or which was seen before
it (`BackupLedger.wasBefore`), the one shown is put back from the versions and sent. Anything else
was made since, or cannot be told: it stays in the game, and the question comes again with it. A
held save, a save on a memory card and one sent as a package go the same way.

**The first save of a game** has nothing before it that the server could compare it with, so two
devices can each send one before either knows of the other's. After a first save was sent, the
list is therefore read once more. If another device's first save stands beside it, the two are a
conflict like any other (PR-SAFE-2.6), on a memory card too.

**A choice is shown at once** (`Engine.deciding`). From the press until the choice is carried
out, however that ends, the save counts as on its way: up for the one here, down for the other.
The pages, the bottom card, Disko and the notifications ask no more (`toDecide`). After that the
save is shown as it stands. The save of another device that is chosen at Disko is put in place
with the emulator closed, so there he says "Restarting" first. To carry it out the app uses the
list of the server's games it had from its last look, while the server answers.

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

**Only what was there before can be lost** (`Suspicion.lost`). How much of a save changed is
measured over the data it held before. So a save that grew has lost nothing, and a first real
save is not held, whatever stood in the file. A save that held less than 512 bytes of data is not
judged by how much of it changed, as so little changes as a whole in ordinary play.

**Empty space is whatever fills the file** (`Suspicion.emptyIn`). Emulators and games make a file
at a game's first start and fill it with a value of their own. In a file of the size of a memory
chip or a card, a power of two from 512 bytes up, the value that makes up at least half of it is
filling, as 0x00 and 0xFF are in every file. A file of nothing else holds no save
(`Suspicion.hasNoData`). One with a few real bytes in it is a save. In a file of any other size
only 0x00 and 0xFF are empty: a game wrote it itself, and an even value in it can be data. Where a
change is measured, a long stretch of one value in a chip's file counts as empty too, so that
clearing it is no loss. No emulator has a rule of its own.

A game that was only started on a device without a connection, and saved in on another, can have
two files with something in them. That is a conflict, and it is asked about once (PR-SAFE-2).

## PR-SAFE-4 PixelRelay never deletes a save

**Nothing in the app deletes a save.** There is no button for it and no code behind one,
on the device or toward the server. A save that is missing while its game is here is put
back: the server's, or where the server has none, the last version kept on the device,
which is then sent again. Missing means that its file is not there (`SyncRunner.unlisted`): the look
at the folders not having listed it is no proof. A save that lies in its place all the same is
compared with what was last agreed, as any other. It waits for the emulator to be closed and for the server to be
reached, as every arriving save does.

**A missing folder is never taken for deleted saves.** A folder or a card that is not
there is waited for, and said. One that is there and is empty is like a new one: every
game here gets its save again. Nor is an answer from the server that is not a list taken for an empty server.

## PR-SAFE-5 An earlier save can be put back

**Earlier saves can be put back.** The save that is replaced is kept first, so a restore
can itself be undone. A restore that could not be done says why, and is never shown as
done.

**It goes where the emulator reads.** The file is worked out anew for each restore, as for a choice
(PR-SAFE-2), and what lies there is kept first.

**A game left open behind a restore** (`BackupLedger.replacedBy`). The save that was replaced is
noted with the run of the emulator, as for a save that arrived. When that same run then writes a
save that is plainly closer to the replaced one than to the restored one, it is a conflict. One
that is as far from both is taken for progress.

**A finger restores by the button alone.** A touch counts only when it goes down and up on
"Restore". Nothing is taken from the list on the way, so it scrolls from anywhere on a row.

**The highlight stays on what was restored** (`Restoring.follow`). The list is made anew after a
restore, and the save can stand in another place in it. The highlight goes with it, and the row
is brought whole into view. It is left alone once the player has moved on.

## PR-SAFE-6 One emulator's trouble stops no other

**One emulator's trouble does not stop the others.**

**A card that cannot be read is no missing folder** (`CardUnreadable`). Its emulator is "Not
synced", and there is no "Choose": the folder is the right one.

## PR-CARD-1 One game moves, the rest of the card is untouched

**The cards are the card files in the emulator's folder.**

**One game is moved, the rest of the card is untouched.**

**A card the emulator has not formatted yet can take a save.**

**A card that is missing in a slot is made again** (`Engine.inSlots`). The slots that are on and
their cards' names come from the emulator's settings. A card counts as missing only when the place
of the cards was read, and the settings, or a save that was on it, say its name. The app then puts
each save on the card it was on. With no card in any slot no game can be running, so it does not
wait for the emulator to close; with a card in the other slot it does.

**A write that was left open is taken into account** (`Ps2Card.asSeen`). Before the console
writes a block it puts the new content into a block kept for that, and the block's number into
another, once before and once after the copy. When the write is over that note is erased. An
emulator that ends in between leaves it on the card, and the console finishes the write at its
next start, whatever game that is. So a card is read as it will be then: with both numbers the
copy goes to its block, with the first alone the copy was not whole and goes nowhere, and the
note is erased. Everything that is compared, sent or put on the card goes by that. Without it a
block of a save that was just put there would be put back. The copy kept before a write is of
the card as it is, byte by byte. A note that cannot be trusted, by its numbers or by the check
codes of its pages, is never carried out: the card counts as one that cannot be read, until the
next start of a game has settled it.

## PR-CARD-2 Saves on a card are as safe as any other

**One game on a card is one save.** Every protection of a save in a file holds for it: the
copy of what is replaced is kept in that game's own history first, a save that went back,
was wiped or lost a part is held, one that is missing is put back, and a card that lost
every save at once is waited for (`CardSync.kt`). Two kinds of file of one disc have one
place on the card. The save there belongs to the file that is on this device.

## PR-CARD-3 A card is replaced only while its emulator is closed

**A newer save waits until the emulator is closed.** A running emulator keeps the card
file open, so the card is only replaced when the emulator's process is gone, however long
the card has been quiet. A save made on this device does not wait for that: it is only
read (PR-SYNC-2). The first
card made for an emulator that has none is the one case with nothing to wait for.

## PR-STATE-1 The newest save state wins

**Newest wins, nothing is asked.** The newest save state of a slot wins on every device.
A state travels as fast as a save does (PR-SYNC-2): it goes when the emulator is left,
other devices are told, and one that was not told notices. Only the core that made a
state can open it, so another core's is never put over it. The core is told by the folder
a state is in, else by RetroArch's own list of what was played and its play logs
(`StateCores`), is sent along and is noted once. Not known is not the same: a state of an
unknown core goes up only where the server has none of its slot, and else stays where it is
(PR-STATE-1.8). The very same state is in step, whoever made it, and one that was in step and
is untouched since still takes its newer version. A state deleted on a device
stays deleted there; a newer one made in that slot on another device is a new state, and
arrives.

## PR-STATE-2 Every emulator's save states are synced

**Save states of other emulators.** The states of every emulator the app looks after are
synced, as its saves are. Its states folder is not asked for: an emulator keeps it
beside its saves folder, so the one says where the other is. The row "Save states" of
its settings shows it, and there it can be changed or taken away; nothing else is disturbed.
Its states follow PR-STATE-1. A state is tied to its game by the code in its name, and is
put on another device under the name the emulator there reads. Two emulators that name
their states alike keep them apart on the server, because neither opens the other's. The
copies an emulator keeps for its own use (a backup, an undo) are not states and stay
where they are. A game with states only, which the server lacks, is not on the server
like one with a save (PR-GAME-3): its states stay on the device.
What has been through a real device, and what has not, is said in the README. Peanuts
Native has no save states, so there are none to sync.

## PR-GAME-1 Games are the files in the games folders

**Games folders are looked for, and the user can add one.** A folder the user adds always
counts, also while the app is still looking. The folders are read again as a page of games
is opened, so a game put in or taken out since is seen without a press.

**Folders nobody named are found** (`Engine.findGamesFolders`). Android's record of the
folders given to apps names those any app was given, a front end as well as an emulator; it
is read through the unlock. A look through the storage, two folders deep, finds those that
hold folders of consoles with games in them. RetroArch's list names the folder a game was
started from. A saves or BIOS folder is none, and nothing inside a folder that is linked
already is linked again. Each folder is added once and said in Activity ("Folder added");
one the user takes out is remembered and not added again. Nothing in it is moved or changed.

**The same file in two folders is one game** in the lists: both are the server's same game
and of one size (`Library.entries`).

**Whose a console's games are** (`Library.owner`). The emulator that is looked after comes
first, then an installed one that is synced, then RetroArch for the systems its cores run. An
emulator that is not synced has no page, so it is never one of them.

**New games go to one place, and games are known in every place.** Every new game goes into the
main games folder, the one picked in setup or made there: a download from any page, and a game
the helper brings over Wi-Fi. The other games folders are read and never written to. So where a
game goes never depends on how many games lie where. In the main folder the app finds the
system's folder (`RomFolders.folderFor`), the same for every front end and emulator, and none is
asked for. It is known however its name is written: short (`gba`), in full (`Game Boy Advance`),
with its maker (`Nintendo - Game Boy Advance`), whatever the capitals, spaces and dashes. No front
end is named or treated apart, so one nobody has heard of works the same. When several there are the
system's, it is the one with the most games. When there is no folder for the system one is made, under the short name in widest use (`gc`, not `ngc`). A game in
another folder is tied to the server's by its contents, as any game is: its save syncs, and one
the server lacks is missing there until it is added, from where it lies.

**Which folder is the main one changes only by the player.** "Change" on it puts the picked folder
in its place and leaves the others as they are (`Library.changeMain`), and "Create folder" makes
the main one. While its card is out a new game waits, and goes into no other folder (PR-GAME-4.4).

A device with no games is a normal start, not a fault. System folders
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
names its tracks. The whole set is listed, downloaded and deleted as one game, and is kept in
one folder on the server. Nothing is taken for part of a game because of its name: discs
that no playlist names are separate games. A playlist whose discs the server already
lists as games of their own is shown disc by disc, as the server has it. A game may have
a folder of its own on the server, of the same name, also when it is one file: it is
fetched as that folder, its files under their own names.

## PR-GAME-3 The app does not upload games

**The server is filled on the PC, and the app sends it no game.** The app has no code
that sends a game, and when it pairs it does not ask the server for the right to add or
change one. It asks to read games, to read and write saves and save states, to manage
this device, and to have the server scan its games folder. The one way a game goes from
a handheld to the server is PixelRelay Helper, over Wi-Fi or by cable. It writes the game into
the server's games folder after "Upload" was pressed on the PC (PR-SETUP-3).

**A game already on the device is not downloaded again.** A game is known by what is in
its file (PR-MATCH-1). Once the server has the same file, under any name, the game here
is tied to it at the next look and its save syncs, with nothing downloaded, nothing
deleted and nothing asked.

**A game the server lacks is passed over in the engine.** A save whose game is here and
that the server lacks is skipped by the look itself (`Sync.kt`: an owner of the kind
`Whose.Nobody` with `missing`; `CardSync.kt` does the same for a save on a memory card,
told by the code of the game's own disc). No version is kept, no status is made, and
nothing is sent. A save state of such a game gets no status either (`StateSync.kt`).
The one thing still written is the note of which game a save file belongs to
(PR-MATCH-2): it holds a checksum and no copy of the save, and keeps the save from
being sent as another game's when a game of the same name takes its place. The moment
the server is found to have the game, the save is looked after like any other, and its
history begins then.

**In the app.** Such a game has no mark (`Engine.markOf`) and is not counted on its
emulator's card. Disko says that it is not on the server while it is played (PR-DISKO-1).
On an emulator's page
it stands in its place under "On device", gray, with the badge "Missing on server"
(`EmulatorPage.MISSING`). The highlight passes over it, it has no page of its own, and
"Delete" is not offered for it. It is not under "Played". `Engine.syncGame` does
nothing for it.

**No game is downloaded by itself.**

## PR-GAME-4 A download that was started is finished

**Downloads are followed on the bottom card.** The game that is downloading is one card:
its name, its place in the queue ("Downloading 2 of 5"), a bar, and Cancel. Cancel
takes that one game off and no other, with what came of it; the next one waiting begins
by itself. One that failed is a card of its own, "Not downloaded", with why in plain
words, never in the system's own, and Retry. It stays until it is tried again. On the
"On server" tab a game on its way says "Waiting" or shows its bar in the place of its
size. Games can be added while others move.

**A download goes on from where it stopped.** A game asked for stays in the queue until
it is here, across a lost connection, a closed app and a restart, and is gone on with by
itself, over any connection. What has come of it is kept beside where it will be, under a name of
its own, and only the rest is fetched. It is a game here only once it is whole. Cancel
removes it and what came of it. One the server refuses, or that has no room, ends and
says why.

## PR-GAME-5 Games are moved on purpose in one place

**Games are downloaded inside an emulator's page.** The page has three tabs
(`EmulatorPage.Tab`): Played, On device and On server. On server lists what the server
has for this emulator that is not on this device, and is the one place a game is
downloaded. In the grid a game there has a box to tick; in the list its details have
the button. The games ticked are handed to the frame (`PageCards.ticked`), and the
bottom card says how many are chosen, their size, the room left and where they go, with
the button "Download". A game that is downloading or waiting cannot be ticked.

**Up and down in the grid** go to a card by its place in the list. The card has the highlight at
the press itself, also one that was not made yet (`Made.goTo`), and the grid scrolls after it. So
the highlight stays in its column at any speed, and is drawn in every frame while a direction is
held. A grid keeps a card with the highlight that is out of view at its left edge, whatever its
column, so the outline takes no sides from there: it keeps those it had until the card comes into
view (`Highlight.kt`).

**Search.** Search on an emulator's page looks through that emulator's games on all
three tabs, played games first (`EmulatorPage.found`). Search on Home looks through the
games of every emulator, under each emulator's name, and a result is drawn by the same
card as in the emulator's grid (`HomePage.found`).

**The order and the letters.** A tab has one order (`EmulatorPage.order`): Played by last
played, the other two by name. There is no control for it.
In the order of the names, a page has the letter index at its right edge, in the grid and in the
list alike: # and A to Z, always all of them, each in its fixed place and of one size. A
letter without a game is dimmed and cannot be pressed; the letter of the game the
highlight is on is marked. Under Played and in Search the letters are not shown, and their room
stays free, so nothing moves. The bottom card stands beside them, never over them.

**Covers.** A game's picture is the cover the server has for it. The app looks for
artwork nowhere else. On a card the cover is shown whole, on a plate in a soft tint of
the cover's own color; under On server the plate is gray. A game without a cover shows its
console's small pixel picture on the console's own color.

## PR-GAME-6 A game is deleted only when the server holds the same one

**Delete, with a warning.** "Delete" is on a game's page and in the details of the list
view, for a game that has a file on this device and that the server has. A press
brings up the one warning (`Warnings`), with Cancel first. On the act the app asks the
server again and removes the game only when the server holds every file of it with the
same contents (`Library.removeHere`). Otherwise the game stays, and the bottom card
says "Not deleted" with why (`BottomCards.deleteReason`), until the next press.

**What stays.** Only this device's copy goes. Its save stays here and goes on being
synced (PR-MATCH-4), nothing on the server is touched, and a file another game here
also needs is left. A game's page closes with the game, which is then under "On server" and
nowhere else: the lists of this device hold only games whose file is here (`Entry.here`),
whatever save is left of others.

## PR-DISKO-1 Disko is the save's status light

**Disko is the save's status light.** While an emulator is on the screen, Disko is at
its edge (`OpenDisko.kt`). Once it is left he goes (see below), and he never comes up over
the home screen or another app. He never opens by himself: he changes. What he shows is
worked out in `DiskoBubbles`, from what the last check left (`Engine.diskoFacts`), and
only drawn in `OpenDisko`.

**His looks at rest** (`DiskoBubbles.look`). He carries one badge at most, and stays gray
while he works.

| Look | When |
| --- | --- |
| Gray and see-through, no badge | Nothing needs the player. The server out of reach and a sync that failed are nothing the player can do something about: he rests, unless a save just made waits |
| A turning mark | A save was found and has not left yet, or Sync was pressed |
| An arrow, up or down, moving | A save or save state of this emulator moves |
| A tick, for three seconds | A save has arrived |
| A gray mark | The game being played cannot be synced: missing on the server, in a folder taken out, or not recognized. Or a save just made is not on the server yet, because the server is out of reach or the sending failed |
| Red | The bubble he opens has something to press |

Pushed to the edge he is a see-through strip, and a red one when something needs the
player. A light runs along the strip while he works, and it is green for as long as the
tick would be shown. It is broken into pieces while he would carry the gray mark. The part
that takes a touch is larger than what is drawn.

**The strip leaves the middle of the edge free** (`DiskoEdge`). Many handhelds have a menu of
their own that is pulled in from there, over whatever stands there. He is placed just above or
below the middle quarter. Any touch brings him out, however unsteady; only a slide along the
edge moves the strip.

**When the emulator is left** (`OpenDisko.left`) he stays five seconds, in which most saves
written at that moment are found. With a save on its way he stays until the tick was shown,
and twenty seconds at most, since a server may not answer. A look alone does not keep him.
The emulator is not there any more, so what he says is held (`OpenDisko.held`): only what
became of the save he had in hand is taken from a later answer. The device going to sleep is
no leaving.

**The player's choices for him** (Settings, Emulators, Disko): shown or not, his side, whether
he starts as himself or as the strip, his size, and how see-through he is. How he starts holds
at every opening. Where he was pushed to over an emulator holds until that emulator is left.

**When a save counts as found.** A save or save state the emulator wrote since the last
look that saw to it, told from other files by its place in the emulator's folders
(`Engine.found`, and `Engine.peek` for a folder Android does not report on). Another file
written there is a check in his bubble and nothing on him.

**When a game counts as missing.** Its file was read by the open emulator, the server's
games are known, and none of them has its contents (`Library.missing`). A game that could
not be compared is not called missing: he names it and says "Checking".

**He is drawn over a running game.** Nothing is drawn again while nothing changes. What
moves while he works moves in steps, ten a second at most, all in the same drawing
(`OpenDisko.Beat`), and stops with the work.

**The game being played.** What he shows is about the game being played, and about no other.
Which game that is comes from the save or save state the open emulator has written, which
settles it, and before that from the game's file being read by itself. Many files read together
are a list being drawn, not a game, and only games the emulator can play count. It is the same
whichever app started the game. RetroArch's own list names the file it started
(`Engine.askRetroArch`): the game is the one here with the same contents. For the others
Android's record of open apps says with which file one was opened (`Grants.kt`), also where the
emulator is handed the game on one screen and opens another for it: the task before it names the
file then. Which game runs is noted with the run of its emulator (`Engine.noteRunning`) and the
time, the moment it is known, so that it is known again when Android ended the app and started it
in the middle of the game, however soon after the game's start. The note has what it takes to name
the game and to know its save (`Noted`): he speaks from it until the games are read, and does not
wait for the first look to end. A note of an earlier opening is put away at the next one. In the first seconds after a start the run cannot always be asked for. That is no answer
and not another run: it is asked again, less and less often, and until then nothing is named and
no other game is listed. Where the run cannot be asked for at all, the note holds only while
nothing came to the front since (`OnScreen.stayed`).

While no game is known, the screen the emulator shows tells whether one runs
(`Engine.onGameScreen`): most emulators have a screen of their own for the game. Then he says
"Checking", and "Unknown game" only once that screen has stood for about ten seconds, one time
for all emulators, and nothing has named the game (PR-DISKO-1.13). A game started while the
emulator still draws or looks through its list is told by that screen
(`GameInPlay.underScreen`): it is the one file opened with the screen that stays in use under
it. A file that was let go of names nobody, nor do two. Where nothing names the game, its folder
is looked for again, less and less often. ARMSX2, PPSSPP and RetroArch have one screen for their
menu and for a game. With them a game is taken to run when another app opened the emulator with
one; a game picked in the emulator itself that nothing has named is not told from the menu,
and until its file is opened, a second or two, the menu's words stand.
RetroArch writes down how long a game was played as it closes it: with no game started since, it
is at its menu, and the closed game is not named any more. Where it is set to keep no such
notes, that cannot be told. Other games' saves are listed only over a menu (`Engine.atItsMenu`).
A game RetroArch started from a folder the player took out is named by its file, with "Not in
your games folders". Only the open emulator's own games are among his facts. Of a game that is
missing on the server (PR-GAME-3) he knows only that: he says so while it is played, and it is
never among the cards of the list.

**One bubble, of two forms** (`DiskoBubbles.bubble`). A tap opens one bubble, of one
width and one card size. A status bubble has nothing to press but Sync, which is as wide as the bubble. While he
works a moving bar stands in its place. An action
bubble has his one line and what is to be pressed.

| The bubble | When | What is in it |
| --- | --- | --- |
| The emulator's own | The emulator needs the player (`Engine.needOf`) | The emulator's card with the reason, his line, and one button: Unlock or Choose |
| The game's, status | A game is known and its save needs nothing | The game's card: cover, name, how the save stands and when it synced. Sync, or the moving bar |
| The game's, not recognized or not in the games folders | A game runs that is none of the games here | The card with "Unknown game" or the name of its file, a gray cartridge and the gray mark, and his line that says which of the two it is. Nothing to press |
| The game's, missing | The game being played is missing on the server | The game's card with a gray disc or cartridge in the place of the cover, its console and the gray mark, and his line that says so. Nothing to press |
| The game's, not supported | The game being played is one whose saves cannot be synced (PR-FIND-8) | The game's card with its cover, its console and the gray mark, and his line that says so. Nothing to press |
| The game's, action | The game's save needs the player | The card, his line, and the save tiles |
| The list | No game runs | The emulator's name; up to three cards, what needs the player first, then the saves synced last. Sync, or the moving bar |

**The list is whole on every screen** (`DiskoBubbles.fit`). Its cards share the height that the
header and Sync leave, up to a limit, and are all as high as each other. On a low screen a
game's name has one line in place of two.

**Every bubble is whole wherever he stands** (`OpenDisko.Room`). His window lies between Android's bars
while they are on the screen, and takes all of it over a game. It places the bubble by its own height
as it is laid out, at his height or as near to it as the bubble stays whole.

A card of the list that needs the player opens its choice in the same bubble. A synced
save's card cannot be pressed. A newer save is one tile with "Restart"; two different
saves are two tiles, and a tap on a tile picks it. While the bubble is open his window
is the whole screen, so a tap anywhere else closes it and is not passed to the
emulator.

**Restart.** A newer save is not put in under an open emulator, and never by restarting
it unasked. One press of "Restart" does it (`Engine.restartToLoad`): the app closes the
emulator, lets a look put the save and its save states in place, and opens the emulator
again. The button stands only where the app can restart the emulator.

**The one-game look.** Sync in a game's bubble calls `Engine.syncGame(emulator,
game)`. The look is then for that game's save and save states in that emulator and
nothing else: the three runners of the engine library (`SyncRunner`, `CardSyncRunner`,
`StateSyncRunner`) take the parameter `only`, the game's number on the server, and pass
every other game by. What was last found of every other game stands. Nothing is forced
either way: what is newer here goes up, what is newer there comes down or is asked
about, as in every look. The game asked for is known only to the thread that asked, so
no other look is narrowed by it. A look at one game does not count as a look at its
emulator, so a write of another game stays owed its look. While the server is out of
reach, or before the games were listed once, the look is the one the app makes by
itself. Sync in the emulator's own list is a look at that emulator alone (PR-SYNC-2).

**Touch only.** He is opened, answered and closed by touch, is moved along either side
by dragging, and never takes the controller. One setting turns him off, and sync goes
on either way. It works the same for every emulator.

## PR-DISKO-2 Nothing else is put over other apps

**Nothing is shown over other apps.** Outside the app and an open emulator, the app
shows notifications and nothing else: no pop-up, and no Disko once he has gone
(PR-DISKO-1). What each notification
says, and when there is one, is worked out in `Notes.kt`; Android only shows it. Every
one has the same form: the app's small icon, a title line and a text line. All are
silent, on three quiet channels.

| Notification | Title and text | Button | A press opens |
| --- | --- | --- | --- |
| The one that is always there | The game of the last save that moved, and "Save uploaded" or "Newer save downloaded" with the device it came from. Before any save moved, "No saves synced yet"; paused, "Paused" | Pause, or Resume | The app |
| A save that needs a decision | The game's name, and what the matter is | None | The game's page |
| An emulator that now syncs | The emulator's name, and "Saves sync from now on" | None | The emulator's page |
| An emulator that needs the player | The emulator's name, and the reason of `Engine.needOf` | None | The emulator's page |
| Android gives the app no files | "File access is off", and "Open PixelRelay to allow it" | None | The app, at the Access step of setup |

**Said once, not twice.** A decision about a save of the emulator Disko is shown over is
not a notification: there he has it, red. It becomes one when that emulator is left
unanswered (`Notes.decisions`). A notification goes when its save is answered. An
emulator that needs the player is a notification only where Disko cannot show it, and
goes once nothing stands in the way. An emulator that starts syncing is said once for
each emulator, never per save.

**"Save uploaded" is said of a save the server has taken,** and of no other (PR-SYNC-5).
When the last save moved is shown by Android itself, so it is never a stale time.

## PR-DISKO-3 Inside the app he helps, and is not needed

**Disko helps; the screen does not need him.** Disko is at the top left of every page,
the same size in the same place (`Frame.kt`). His mood is how things stand, as the
bottom card has it (`BottomCards.mood`). He has no words in the bar, and a tap on him does
nothing and moves nothing: what the player is asked for stands on the bottom card. The
highlight never stands on him. Every page is understood without him: how things stand is
on the cards and on the bottom card. One mascot per screen.

## PR-SCREEN-1 A newcomer understands every page

**A screen is read by someone who was told nothing.** A person works out what the app
does from what a screen offers. So every control traces to a requirement, and an option
offered for one thing is offered for its counterpart or for neither. A device check
passes only when the screen, looked at as a newcomer would, says what the requirements
say.

**A control does what its words say.** The words on a control are a promise. A control
that opens a page opens the page those words name. Nothing is opened in place of what
was named, however close: an emulator's card opens that emulator's page. A row or a
button that would do nothing is not listed: a row of Settings whose page cannot be
opened is left out (`SettingsParts`), and a folder row of RetroArch's, which is set in
RetroArch, has no button.

## PR-SCREEN-2 Every page says the same, and it is so now

**One set of facts.** What the bottom card shows is worked out once, in the frame, for
every page (`cardFacts` in `BottomCard.kt`, read in `MainActivity`). What an emulator
needs comes from the one place `Engine.needOf` (PR-FIND-7). So Home, an emulator's
page, its settings, Disko and the notifications say the same at the same moment.

**The bottom card and its fixed order.** `BottomCards.all` lists every card there is to
show now, the most pressing first, and the frame shows the first (`BottomCards.first`).
The order is the order of `BottomCards.Kind`:

1. A "Delete" that was refused, and a restore that failed. They go with the next press.
2. The games ticked under "On server".
3. Two different saves, and a save that is held: the two saves to pick from.
4. A newer save that waits for its emulator to be closed: Restart.
5. No server connected: Connect.
6. Saves locked by Android: Unlock. One card for one emulator, one for several.
7. A save folder to choose: Choose.
8. No games folder: Choose. The app may not run in the background: Allow. Sync that stops
   when the app is closed: Unlock. No emulators found.
9. A restore that cannot start because the game is still open.
10. A download that failed, or an update of the app that failed: Retry.
11. The server is not reached, or the app itself failed in the whole look: "Sync failed", for
    this device.
12. A sync that failed, and is tried again by itself.
13. The download that is running: Cancel.
14. A save that is moving.
15. A newer version of the app, on Home: Update. Its download: Cancel.
16. On an emulator's own page, and last: its sync is off, Turn on.

The card never comes up to say that all is synced. At the end of a move it says
"Synced" for a moment (`BottomCards.synced`) and goes; what the player can press is
never kept waiting by that.

**Kept to the page.** On an emulator's page the cards are that emulator's and its
games'. On a game's page they are that game's and its emulator's, and a stop shows the
game on the left. A download is shown on every page. No card
comes up over a page that settles what it asks for (Unlock, the server page, the game
library), and none while the keyboard is open. In the folder browser the card is the
folder stood in (`FolderCards`).

**One size, three places.** The card is one size in every case. Left: what it is about,
with its picture and its mark. Middle: two short lines, or one line and a bar. Right:
the one button, or the two saves to pick from, or nothing. What the button does is in
`BottomCards.act`: it leads in one press to the page where the matter is settled, or
does the thing itself.

**What is not known yet is not said.** As the app opens it has yet to read the games and
the saves on the device. Until it has, an emulator's card shows that it is being
checked, and a page of games says that it is being read (PR-SCREEN-5).

**A page says what is so now.** A game's page reads the device and the server as it
opens. A save or a save state that arrived is as old as when it was made. A setup page
never changes what it shows without the bar that shows work going on (`Strip.bar`), and
no page shows a time the app cannot know.

## PR-SCREEN-3 One mark says how a save stands

**One mark.** `Sign` in `Icons.kt` is the one round mark. It is the same on a game, on
its emulator, on the bottom card and at Disko. Each differs from the others by its
shape and by its color, and a screen reader says it in words. It has four tones: fine
(green), moving (the accent), quiet (gray) and needs the player (red).

**On Home** (`HomePage.sign`): a check when every save is synced; the turning arrows while it is
checked after a press, or a save moves; the hourglass for an emulator that waits for its first
save; the pause sign when its sync is off; the gray cloud when the server is not reached, when a
whole look failed and is tried again by itself, when Android gives the app no files, when the
emulator was not seen to write where its saves are, and when a
game has several saves of which none is known to be the one in use; the lock when its saves are
locked by Android; the red exclamation when something needs the player; a gray struck-through
mark when the emulator is not installed. An emulator carries what matters most of its games and
their save states: what needs the user, then what is on its way, then what is not synced. A
failed transfer is gray: the app tries again by itself. That a game is missing on the server is
said on that game, never on its emulator.

**The mark and its words** stand together in two places: on an emulator's card, and under
the name in a game's details. The words are "Synced", "Checking", "Uploading",
"Downloading", "Newer save found", "No save yet", "Sync off", "Not supported", "Not installed"
and "Not synced"; the mark's shape and color say which kind of "Not synced" it is. In a game's
details the time of the last save follows them. Everywhere else the mark stands alone.

**What the player can do nothing about is never red.**

**Where a game is.** A game's card also has a small icon for the storage its file is on:
a card that can be taken out, or the device itself (`EmulatorPage.storage`). Where two
games of one list carry the same name, each says the folder it is in
(`EmulatorPage.twins`). In one folder, what differs in the brackets of their file names
stands after the name, wherever the name stands (`SameName`).

## PR-SCREEN-4 Plain words, few of them

**Two words at most.** Every button in the app is at most two words; a check reads the
pages' words for it. A label, a heading and a state are names, not sentences. One
action has one word everywhere: Download for a game, Delete for taking a game off this
device, Restore for an earlier save, Sync for saves, Choose for a folder, Unlock for
app storage. A game is downloaded, never synced; only saves sync.

**Words.** The server is called "server". Everything the app says is formal: plain,
standard words. The one exception is Disko, whose own speech is informal. No other
app's look is copied.

**Rows hold no sentence.** A row of Activity is the thing it is about, one line under
it, and one or two words for what happened (`ActivityRows.Kind`). Whole sentences are
in the logs that can be shared.

**The one warning.** What cannot be undone is said before it is done, in the one pop-up
the app has (`Warning.kt`): a heading, what will go, Cancel and the act. Cancel is
highlighted first, and B is Cancel. Delete, Sign out, Reset app and keeping
fewer earlier saves use it, each with a red button for the act, of one red in both themes. Hiding the card of an
emulator that is not installed uses it too, with a plain button, since it can be undone.
Nothing else ever covers a page.

**Errors.** A reason on a card is in the app's own few words
(`BottomCards.downloadReason`, `deleteReason`, `restoreReason`, `heldReason`). The
system's words go to the log.

## PR-SCREEN-5 Every page has the same frame

**The frame** (`Frame.kt`). Every page of the app is drawn in one frame: the bar along the
top, made of pieces of one height, and below it the user's own things. The bar is fixed on
every page, and nothing is drawn under it: what scrolls ends below it. Nothing is fixed at
the bottom; the bottom card floats there only while there is something to show. Android's
own bars are hidden.

**The bar has three places** (`BarPlaces`). Left: Disko and what stands beside him. Middle: the
tabs. Right: the page's own controls. The three share the width so that nothing in the bar
is cut or overlapped, on a wide screen and on a nearly square one.

- On Home, Activity and Settings (`TopBar`) the left is Disko and the name PixelRelay, and
  the middle is the app's three tabs (`Section`), moved between with LB and RB. The tabs
  are in the exact middle of the screen on all three: the left and the right piece are
  equally wide, and on a nearly square screen the name is a little smaller. The right is
  Search and View on Home, Filter on Activity, and nothing on Settings.
- Inside an emulator the left is Disko and Back with the emulator's icon, without its name;
  the middle is its three tabs; the right is Search, View and Settings. While
  Search is open the letter B stands in the search field and not on Back.
- On every other page opened from another (`PageBar`) the left is Disko and Back, as one
  piece with the letter B, the arrow and the page's name. A game's page has the emulator's
  icon and its name there.
- A control in a piece shows its picture and the letter of the controller's button that
  presses it (`PieceControl`, `KeyCap`). Every key cap has one size, whatever it says, and
  the bar has one set of distances (`PieceEnd`, `PieceNear`, `PieceFar`). A red dot on it says that something behind it
  needs the player.

**The three tabs are kept ready.** `Sections.Kept` builds a tab's page the first time it
is gone to and then keeps it beside the others, so moving between them builds nothing.
Activity and Settings are each one page on top of Home.

**Content passes under the bottom card**, never under the bar. The pages that scroll keep
room for the card themselves (`Sections.UNDER_CARD`); the others get room at their foot.

**Every part has a fixed place and height**, whatever game is shown. A game's details keep
their lines, their button and the start of the saves in one place for every game: a name
or a folder that is too long never pushes what is under it. A folder is shown whole on both
pages, and a long one goes on below.

**One way of loading** (PR-SCREEN-2.10). What is known is drawn at once. Where nothing is
known yet, `Reading` shows what is being read and a moving bar, after a quarter of a second
(`SOON`), so a quick page does not flicker. That there is nothing is said only once it is
known (`LibraryState.known`, `GamePage.none`, `EmulatorPage.empty`), and "Server not
reached" while the server cannot be asked.

**Three movements, and no others.** The highlight glides, contents fade over in place, and
tabs slide. When the highlight goes to another game, the details shown stay until the next
game's are ready, then they fade over in about 180 milliseconds, and its saves start at the top. While the D-pad is
held, only the game it stops on is loaded.

**Home** (`HomePage`). "Last played" comes first, then one card for each emulator. Every card
has one form, everything in it centered: a plate with a picture in its middle, under it the
name, then the mark with its words. An emulator's plate is a soft tint of its icon's own color,
with the icon on it. "Last played" has the game's cover, the words "Last played" and the time,
and lies wide: two cards wide in the grid, and wider than an emulator's card in the carousel, in
the middle and at the side (`Turn`). The cards are in the order of the list of supported
emulators, and a card never changes its place. The game last played is kept on the device, so
that its card stands there from the first moment; how its save stands is not kept, and is
"Checking" until it is known. Home opens as the carousel: one card at a time in the middle,
large, with the next cards smaller at its sides. An emulator's card in the middle adds how many
games were played in it and its last save. View switches to the grid, four cards across on a
wide screen and three on a nearly square one, which scrolls. The view the player chose is kept.
A card opens the emulator's page.

**An emulator's page** (`EmulatorPage`) is that emulator's games under three tabs: Played, On
device, On server (PR-GAME-5). It opens as the list: the games on the left, and on the right the
game the highlight is on, in the form of the game's page, with its details on top and its saves
under them. The game's mark is on its row only. The highlight goes over games that are missing
on the server, however many follow, to the next one that can be stood on (`EmulatorPage.over`),
and stays where it is when there is none. View switches to the grid, where a card has the cover,
the name and one row (the mark, the place, the console and the date), centered. The view the
player chose is kept, as one choice for all emulators. Search, View and Settings are in the bar.
A game that several emulators open is in each of them.

**A game's page** (`GamePage`, `Games.kt`) is one game in one emulator, the one it was opened
from, top down. On top, fixed: its cover, its name, its mark with its words and the time of the
save in use (`Engine.usedAt`), its console with the size and, for a game in several discs, how
many are here; then Game, Saves and States, each with the icon of its storage and every folder
on the way (`GamePage.way`), with Delete at the right. A folder in an emulator's own app storage
begins with the emulator's name in place of Android's way to it (`GamePage.steps`). Below, and
scrolling: one list of its saves and save states in this emulator, the newest first
(`History.kt`). A save is said as everywhere (`SaveWords`): what it is and when, then its device
and its size. A third line, on this page alone, is the file's real name and what made it. The
right side of a save's row holds one of four things: "In use", "Restore", a bar while it is
restored, or "Restored". A save state's row holds nothing there. A restore that fails or cannot
start is said on the bottom card (PR-SAFE-5). Another emulator on this device that has saved the
same game is one line in the top part, "Also in" and its name, which opens the game's page for
it. In the list view it opens the other emulator's list (`AlsoIn`), which begins with that game
in its middle and lights its row up for a moment (`Arrival`). Emulators that are open already
are gone back to, so that pages do not pile up. With several, it says how many and opens the
next one (`GamePage.others`).

**Activity** (`ActivityRows`). The record of what the app did, as rows by day, the newest first.
A row is about a game, an emulator, a games folder or the server, and is one of a fixed set of
kinds: Uploaded, Downloaded, Restored, Game downloaded, Game deleted, Not downloaded, Folder
chosen, Folder followed, Folder added, Sync off, Sync on, Connected, Not synced. Nothing else
the app does makes a row. The same thing several times on end is one row with how often. Each
row has a name of its own that stays the same for as long as it stands there, so a row that
arrives moves the highlight nowhere. Filter, in the bar, opens a menu of three choices that
narrow it: All, Saves, Games; what failed stands with what it is about. The log keeps, beside
each sentence, the server's number of the game and the emulator it was about
(`ActivityRows.About`): a sentence about a game or an emulator without them makes no row, and
nothing is looked up by a name. A row opens what it is about (`ActivityRows.route`): the game's
page in that emulator, or, for a game that is not here, the emulator's "On server"; the
emulator; or a part of Settings, for the server and for a games folder. B leads back to it.
Thirty days are kept.

**Settings** (`SettingsParts`). The first page has seven rows, one for each part: Server,
Emulators, Games, Appearance, Permissions, Help, More. Every row is the same row: its icon,
its name, how it stands now in a few words, a mark directly before those words only when
something in it needs the player, and one control at the right. The rows of a part are
always the same: what does not apply says so and has no button. A part is a page of such rows. Server has the
address, the server's website, which opens in the browser, and the devices that sync with
the server, one to a line. Games names each row by its folder. Permissions has all five, and
the red mark only on one that sync cannot do without. What a row of the open part has the
button for is left out of the bottom card there. Help has the questions, which
open in the browser, and the logs with Share. About has the version and the license.
Developer tools stand under them in a development build only, and are not in
the app users get.

## PR-SCREEN-6 One look

**One look.** Every page is drawn from the same few pieces (`Pixel.kt`, `Glass.kt`,
`Icons.kt`): rounded cards, buttons and pills, plates in soft tints, and one round mark. A
card is rounder than a button. In the light theme the cards are white with a soft shadow on
a warm light page; in the dark theme they are dark gray with a thin border and no shadow on
a nearly black page, and the plates are dark tints. The accent is the player's choice of
eight colors. It marks the chosen tab, the highlight and the main button, and it glows
softly from the top edge of every page, in both themes.

**One card, one scale.** A game is the same card everywhere it is listed: in an
emulator's grid, and in Search on Home. The card's size is worked out from the screen
alone (`cardSize` in `Frame.kt`), and everything round the cards (bars, buttons, text)
is drawn to one scale, so it has the same proportion to a card on every device. There
is one set of sizes for text, key caps, corners and gaps, the same on every page, and
nothing is scaled down to fit its room: the name PixelRelay in the bar has one size for each
of the two shapes of screen. A name
that is too long scrolls sideways while its card is highlighted.

**Text** is in the handheld's own typeface, in a few sizes and two weights. Icons are the
app's own set, smooth. Pixel graphics are kept for Disko, the name PixelRelay in the bar,
the corners of the highlight, and the app's own small pictures: the disc, the cartridge,
the picture of the helper.

**Sideways.** The app is laid out for a handheld held sideways. The keyboard covers part
of a page; it never shrinks it.

## PR-SCREEN-7 A controller is enough

**The controller map** (`Pad.kt`). There is one map for the whole app. D-pad or left
stick moves the highlight, A presses what it is on and B goes back: those three are
Android's own. The others are named in `PadKey`, and each does the same thing on every
page:

| Button | Does |
| --- | --- |
| LB, RB | The tab to the left, the tab to the right |
| X | The bottom card's button, from anywhere on the page |
| Y | Search where games are listed; Filter on Activity |
| Select | Switches the view, on Home and inside an emulator |
| Start | Inside an emulator: its settings |
| B | Back one level; Cancel in the warning |

A page says what a button does only for the controls it has (`OnPad`), and the control
shows the button's letter on itself. There is no strip of hints. A button with nothing
to do on a page does nothing: it never does another button's work. `MainActivity`
hands these keys to `Pad.press`. In setup, which has no frame, they do nothing.

**The bar is not for the highlight.** The D-pad and the stick move among the things of the
page and stop below the bar. Each thing in the bar has its own button and can also be
tapped; Disko and a page's name are not controls. The same holds for what belongs to the
bar under it: a step of the way walked in the folder browser is tapped, and B goes up. Only
a menu opened from the bar takes the highlight, until it closes.

**The one highlight** (`Highlight.kt`). What the controller is on is marked by one
outline, drawn once over the whole app (`HighlightLayer`). It is on exactly one thing:
only the thing it is on can take it away, so it is never on two things and never lost
to a third. With touch alone it is on nothing.

It is flat: an outline in the accent color with stepped pixel corners, a little outside the
thing's own edge, and a thin tint of the accent inside it. It has no glow and no shadow, and
nothing under it rises or changes its size. It is the same on every page and in both themes.
This see-through look is the highlight's alone: what is chosen or on in the bar is filled
with the accent.

It glides to the next thing in about 200 milliseconds, fast at first and slowing as it
arrives, without passing it. Each of its four edges is a spring that does not swing over, so
a press on the way changes only where it is going: it goes on from where it is drawn, at the
speed it has, never back to the thing it left and never from the start. While a list
scrolls, the list and the outline are one movement. Every frame of the display draws it
anew, at the rate the display runs.

Between two pages, tabs or sections it does not glide: each says which page it is
(`LocalHighlightPage`), and on another one the highlight is on its thing from the start and
fades in as the page has come.

**Where the controller stands** (`Place` in `Pixel.kt`). Each page has a `Place`. As a
page opens it asks the controller onto its first thing (`ask`), so the highlight always
stands on something of the page. A page with nothing to press has no highlight; the bar's
buttons and X work there as everywhere. A game's page opens with the highlight on the save
in use. A thing that leads
to another page is marked with `Modifier.place`, and coming back the controller stands
on it again. What a page was showing, its search and how far it was scrolled, is kept
while a page opened from it is on top.

**Passed over.** The highlight does not stand on what cannot be pressed: a game missing
on the server, a synced save's card, Disko.

**Disko over an emulator is touch only** (PR-DISKO-1): the game has every button there.

## PR-PROJECT-1 Private things stay private

**Private things stay private.** No device serial, email, Windows user name, token or
key is ever committed. Notes, device data and logs live in the git-ignored `private/`
folder.

**The way of each save is recorded** (`Recorder`), always and in every build. There is one line
for each step (`Step`): a file was seen to be written, and no new save was found in it; a save
was noticed, sent, confirmed by the server; received, put in place; or it stopped, or is not
looked after any more, with the reason. A line has the time, the emulator, the game, and a tie:
the beginning of the save's fingerprint and the server's number of it. The server's number is
the same on every device, so the records of two handhelds can be read against each other. What a
look finds is compared with what the record last said, not with the list on the screen: a save
that stands as it stood writes nothing, also after a restart. "Put in place" is
written when the save is in place, not when the look that brought it is over (`Recorder.placed`).
The record says what happened, and does not judge it.

**Lines are added, never written anew** (`RollingLog`). A record is two files of one size: the
one written to, and the full one before it. When the first is full it takes the place of the
second, so the oldest lines go first and the size stays fixed. Before they go, the last step of
every save whose way is not over is written to a small file of its own, and so it stays known. A
last line that was cut off is taken away before the next is added. A line that cannot be written
is lost, and no sync waits for it.

**Errors and routine are apart** (`Diag`). Errors, crashes and what is rare have one record,
what an ordinary hour is made of has another, and the way of the saves a third, each with a size
of its own. So no number of routine lines pushes out an error or a step. Routine lines are
gathered and written together. Some emulators open their game's file many times a second: one
line stands for a minute of that, with how often each file was opened and let go of
(`GameFileNotes`).

**No server address is written.** Lines go through `Diag.scrub` before they are written: a
server's address, its name, the token and the device's identifier are taken out. Activity's file
names a server by a tag, and its row on the screen puts the address in its place. What is shared
is gone through once more, for the servers that lines of earlier versions name and for the name
of the card. The version of an installed app can look like an address: it is known to be a
version and stays. `Diag.parts` puts the summary first, with the saves whose last step was not
an arrival, then the record, how the app stands, the last crash, the errors, the routine and
Activity. Nothing is put together before Share is pressed.

## PR-PROJECT-2 PixelRelay Helper puts every game in its right folder

**One program, three things to do.** `server/windows/helper` is one window: "Set up server" and
"Connect server" (PR-SETUP-4), and "Transfer games". It is opened, used and closed. It is about
games and RomM: nothing in it depends on the app.

**Every path comes back to the start page** (PR-PROJECT-2.26). Each of the three ends on a page
with "Done": "Server ready" (`Setup.Ready`), "Server connected" (`Connect.Show`) and the page
after a copy or a way with a handheld (`Window.Ends`). "Done" on a server's page makes that
server the one the games go to, and after a copy it puts the work away as "Back" does; over
Wi-Fi the helper goes on listening. The ticks of the start page are asked for beside the window
(`Window.Now`), when the page opens and every ten seconds while it is open: whether RomM
answers on this PC with its account and no handheld is kept out that is meant to get in
(`Window.ReadyHere`), and whether the connected server answers (`Connect.Answers`). Nothing is
started for it, and Windows is asked nothing.

**The server is an address and a games folder, wherever it runs.** That both are on this PC is one
case. The address answers without a sign-in (`/api/heartbeat`): the version of RomM, whether an
account is there, and which console folders the server sees. By those the folder that was chosen
is known to be this server's. A server that was connected is remembered with both. Whoever waits
for a server never holds up the window: room, right and reach are asked beside it, and the last
answer is shown. A sign-in to a folder in the network is Windows' own.

**"Connect server" looks on this PC first** (`Connect.Search`), by the finder "Transfer games" uses
(`GamesFolder.Find`): somebody who has a server does not think of setting one up. The answer is
there at once as a rule, so the page that says that it is looked for comes only after a moment. The
server on this PC is no connected one: its card leads to the pages of "Set up server".

**The player says what is to be done, and that decides the rest.** "Add to server" asks only where
the games are. "Sync with handheld" asks only which handheld, and then compares. No game goes from
a PC to a handheld past the server: only what the server has gets its saves synced. What the helper
finds fills a list, and never opens a page or starts anything. Windows' question about the network
comes only once a handheld is searched for over Wi-Fi.

**One comparison for both ways.** A handheld and the server are read once, a game is known by its
contents on both sides, and a game of several files is one game whichever way it goes. So what is
on both and what is missing on the other side add up to what each side has. What cannot go is
counted apart. After a run the numbers follow from what was done.

**It never guesses a console.** What console a game is for is read from what is in the file.
Where that says nothing, an ending that only one console's games have decides; the rest of
the name never does. What cannot be told is asked, once for each folder, and the folder's name
is only a suggestion there. Without an answer it stays where it is. Files that belong together
stay together: discs with their list, a Switch game with its updates and DLC, which go in
RomM's `update` and `dlc` folders. Only a game that passes every check is copied: its console is
known, its kind of file is one the emulators of that console open, its discs, updates and DLC
are with it, and RomM has no such game. What did not pass is behind "Show", each with one
reason. A faulty copy of a game is not found this way.

**Copy or move.** A copy leaves the player's folder as it is. Nothing on the server or on a
handheld is replaced or deleted, whichever of the two it is. A game that is there already is known
by its files, is passed over, and is counted. A file on its way has a name of its own until it is
whole.

**A move loses no game** (PR-PROJECT-2.23). It is a copy, and a deletion for each game after it: the
copy on the server is read again and compared with the game, and only when every file of the game
is the same does the game leave its old folder. A move that is broken off at any moment leaves
each game whole in the old place, in the new one, or in both. It is offered only between drives of
this PC. Over a network Windows may answer from its own memory in place of the other device, so
that reading again would prove less. A folder that OneDrive keeps is left out, since deleting there
deletes elsewhere too. On one and the same drive the room of the largest game is enough.

**One game's failure is its own.** A game that cannot be read or written is left out with its
reason, and the run goes on. Only Stop, a handheld that is gone and a full target end it, and the
next run copies what is left.

**Where a game goes.** On the server into the folder of its console, in either of RomM's two
layouts, `roms/<console>` and `<console>/roms`. On a handheld into the folder that is there for the
console. A folder is known by any of the console's names in the app's own table. A new one on
the server has the server's name for the console (`neo-geo-pocket`), and one on a handheld the
short name of that table (`ngp`). It is made when the console's first game is copied, and not
before.

**Two ways to a handheld.** By cable the helper reads and writes the handheld through Windows' own
way to a device in Android's "File transfer" mode, with no developer setting. The storage of the
device and its SD card are both there. While the handheld's USB is set to charging only, Windows
lists no storage, and the handheld is not in the list. Over Wi-Fi the app calls the helper
(PR-SETUP-3) and says which games the handheld has and lacks; the helper decides what goes, and
the app knows where its console folders are. The player chooses one of the two ways first, and the
page after it has that way alone. The helper opens its port when Wi-Fi is chosen, so Windows asks
about the network at that moment and never before. "Add to server" begins in the same way, with
three sources: for this PC and for the network Windows' own window opens at once, and a USB drive
has a page of its own, since it may have to be plugged in first.

**What came from outside is checked before it is used.** A console is one plain folder name, and no
name leads out of the games folder. Room is checked where the games go before the first copy;
when the games do not all fit, none is copied.

**The window** has the look of the app's dark theme, with one set of measures (the guide's page on
the helper). It carries Roboto and its license. The pages of "Set up
server" have Disko and his server at the left and the words at the right. From the choice
of the source or of the way to a handheld until the copying is done every page has the same bar: from where, to where, and Disko on the
line between them with one count. The bar has no frame. Under it is one lighter workspace over the
whole width. It stays, and only its content changes: what comes next slides in from the right, and
on "Back" from the left. While games are copied he is as far
along the line as they are, so there is no other progress bar. The icons are the app's own.

**Mouse and keyboard, no controller.** Nothing is marked when a page opens, unlike in the app.
The frame for the keyboard comes with the first press of Tab and goes with the next click.

## PR-PROJECT-3 What is promised was tested

**The README and the app name the same kinds of game file.** Each kind of save the app
looks after says which game files it is checked with (`SaveSources`, `gameFiles`). The README
has a block for each emulator, and the two are compared before a release
(`docs/RELEASING.md`).

**New versions of RomM are tried first.** `server/romm-version.txt` names the RomM
version that was last tried; it is the version PixelRelay Helper installs. `server/try-romm.py`
starts a throwaway server of a given version, with the settings PixelRelay Helper writes, and
runs the app's own server code against it.

**The release report.** `android/qa/check.sh` runs the checks and prints one report for
the build in hand; `docs/RELEASING.md` is the checklist. `docs/TEST-PLAN.md` names, for
each requirement line, the test case that proves it.

## PR-PROJECT-4 The app keeps itself up to date

**Where it asks.** The latest release of the project on GitHub, by GitHub's public interface
and without a sign-in: at most once a day as the app is looked at, and as About is opened, never
while a game runs. The request carries nothing about the device. A release marked as a
prerelease is not the latest one there, so it is not offered. Two versions are compared by their
numbers, part by part. No answer is no news, and nothing is said.

**What is checked before a file is handed to Android.** All of these, on the file as it lies on
the device:

- its size and its SHA-256 are the ones GitHub names for it;
- its package is this app's;
- its version is higher than the one that runs;
- it is signed with the same certificate as the app that runs.

If one of them does not hold, the file is deleted, the card says "The file is not genuine", and
there is no way to try that file again.

**How it is installed.** With Android's `PackageInstaller`. The app asks Android to do it
without a question where Android allows that, and passes on Android's question where it does
not. Permission to install apps is asked for by Android at the first press of "Update". A sync
that is on its way ends first. Android ends the app for the update and tells the new version
that it was replaced (`MY_PACKAGE_REPLACED`), which starts it again; its records, folders, the
sign-in and Unlock are kept.

**Another address for tests** can be given to a development build only. The app users get asks
the project's page and nothing else.
