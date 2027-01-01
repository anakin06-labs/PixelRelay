# PixelRelay: requirements

What PixelRelay has to do, in one place. If the app does something else, the app
is wrong.

- Each subject has one home here. A new decision changes the requirement it
  belongs to; it is not added beside it.
- What does not hold everywhere is said beside the requirement, or in the table
  of emulators, or under the accepted limits. Nowhere else.
- [TEST-PLAN.md](TEST-PLAN.md) is the test register: the test cases that prove each requirement.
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
| Game | One game file, or a set of files that belong together (section 2, PR-MATCH-1 and PR-GAME-2) |
| Save | What a game writes when the player saves in it |
| Save state | A snapshot the emulator makes, at any moment |
| Signature | A short code worked out from what is inside a file, and from nothing else (PR-MATCH-1) |
| Unlock | A one-time step in Android's settings that lets PixelRelay reach saves that emulators keep in their own app storage |
| Conflict | Two saves of one game that both went on from an earlier one, or that have nothing in common |

## 2. Requirements

### Setup and server

#### PR-SETUP-1 Setup asks for three things and ends with the truth
**Requirement.** Setup asks for access, the server and the game library, in that
order, and its last step states what is ready for each emulator found.

**Description.** The player is asked only for what the app cannot work without, and
nothing about emulators or save folders. Setup ends by showing how each emulator's
saves stand, so the player starts from what is true.

**Details.**
- **PR-SETUP-1.1** Setup asks, in this order, for access (Android's permissions), for the
  server, and for the game library.
- **PR-SETUP-1.2** A player who has a server connects to it over the network. The app searches
  for it for as long as the page is open and none is found, so a server that is switched on
  meanwhile appears by itself. With no network it says that Wi-Fi has to be turned on.
- **PR-SETUP-1.3** A player who needs one sets it up with PixelRelay Helper on a Windows PC
  (PR-SETUP-4).
- **PR-SETUP-1.4** Setup asks which folder the games are in, before the game library page.
  It lists the folders it found with their full paths, and one that was found alone is
  picked already. Of the folders the player looked up, the last one alone is listed. The game
  library page then finds the games in the picked folder by itself, and in the first setup in
  that one alone. On a device that was set up, the main folder of before stays among its games
  folders, and one that was only tried does not.
- **PR-SETUP-1.5** A page never moves on by itself: when what the player waited for has
  happened, a button lights up and the player presses it.
- **PR-SETUP-1.6** It asks nothing about emulators and picks no folder for saves.
- **PR-SETUP-1.7** It does not finish without a server.
- **PR-SETUP-1.8** It waits only for the permissions it cannot work without, and says what
  each is for before Android asks. Settings always lists all of them, each allowed or to
  allow, and marks only one that is missing and that sync cannot work without.
- **PR-SETUP-1.9** The game library step states where the games stand and moves only what
  the player chooses (PR-SETUP-3).
- **PR-SETUP-1.10** The appearance step asks for nothing: the theme and the accent color can
  be chosen or left as they are.
- **PR-SETUP-1.11** Its last step says what is ready: for each emulator found on the device,
  that its saves were found, that it starts at its first save, or that it needs Unlock. It
  counts the saves that were synced, those that were passed over, and the games on this
  handheld that the server lacks, and offers the helper for those games. It says that all is
  set only when no save was passed over and no game is missing on the server. Where emulators
  are locked, Unlock comes first. Once the server has more of the games, Sync is offered again.
- **PR-SETUP-1.12** It shows nothing the user cannot settle there: a save that needs a
  decision is asked about on the home page, right after.
- **PR-SETUP-1.13** The last step starts nothing by itself: it shows the emulators found,
  and the first sync begins when the player presses it. One line says what that does: it uploads
  the saves from this handheld and downloads newer ones from the server.
- **PR-SETUP-1.14** Setup remembers.
- **PR-SETUP-1.15** What a step has settled or found stays settled and found: going back and
  forward between steps repeats no work, and opening setup again from Settings shows at once
  what is already known (the server, the permissions, the games folder, the emulators and
  their saves) and looks again only at what has changed since.
- **PR-SETUP-1.18** The handheld is approved in RomM, with a phone or on the handheld: the
  page shows the code, a QR code that a phone scans, and a button that opens the browser.
  Both lead to the same address, the server's as other devices reach it. No password is
  typed into the app.

**Exceptions.**
- **PR-SETUP-1.16** Unlock can be passed over.
- **PR-SETUP-1.17** It is offered where an emulator needs it, and the emulators that wait
  for it are named.

#### PR-SETUP-2 Unlock opens every locked emulator at once
**Requirement.** Unlock is done once and opens the saves of every emulator that keeps
them in its own app storage.

**Description.** The user does one step for all such emulators instead of one for
each. Until then an emulator states what it needs, so the user is not sent to try
something that cannot work.

**Details.**
- **PR-SETUP-2.1** Saves that an emulator keeps in its own app storage are read and written
  through Unlock. It is done once and opens all of them together. A wrong pairing
  code is told, and the field for it is offered again by itself.
- **PR-SETUP-2.2** Until it is done, such an emulator says that it needs Unlock, never that
  the user should save once.
- **PR-SETUP-2.3** The app says everything it uses Unlock for.
- **PR-SETUP-2.4** When Unlock is taken away in Android's settings, the emulators behind it
  need Unlock again, at every place that says so. The app takes that from the device alone,
  when it turns the app down twice, and never from Wi-Fi that is off. Unlocked again, what was
  saved meanwhile goes up by itself.
- **PR-SETUP-2.5** Unlock is offered as well when the device is on Wi-Fi and no connection to it
  has opened in several tries over some minutes, whatever the reason. A single failure, a
  restart, waking and missing Wi-Fi never lead there. The app goes on trying, though not of its
  own accord while an emulator is on the screen, and the offer goes by itself as soon as a
  connection opens.

#### PR-SETUP-3 Games are brought over by console, in setup
**Requirement.** The game library step of setup compares the games on the handheld
with the server. The consoles the player ticks are downloaded in the app. PixelRelay Helper on
a PC brings games from the handheld to the server and back, one way at a time, as the player
chooses there.

**Description.** A player can start with the games in place on both the handheld and the
server. The step is optional and can be done later. No game is downloaded or moved
unless the player asked for it.

**Details.**
- **PR-SETUP-3.1** Setup is separate from the app's everyday use: what a player needs in
  order to start, setup does itself.
- **PR-SETUP-3.2** The game library step finds the games on the handheld, compares them with
  the server and states, by console and one at a time: the games the server has and this
  handheld lacks, to download, and the games only this handheld has, to upload. The consoles and the numbers are those
  a count of the files gives, whatever a console's folder is called. A file that is no game is
  not counted.
- **PR-SETUP-3.3** Games on both need nothing: a console that is complete stands after the others
  and cannot be pressed.
- **PR-SETUP-3.4** The games the server alone has come to the handheld in two ways:
  downloaded in the app, over the network, or copied by PixelRelay Helper on the PC, over
  Wi-Fi or by cable. The games the server lacks go to the server with the helper.
- **PR-SETUP-3.5** Games are chosen by whole consoles, and nothing is chosen to start with.
- **PR-SETUP-3.6** What is chosen is shown with its count and its size, against the room
  where the games go, and nothing is downloaded that does not fit. That room stands at the
  foot of the page, and with consoles ticked it says what those take of it. In setup it
  is plain text, since the folder was picked on the page before. Opened from Settings, a
  press on it chooses another folder, on the SD card or on the device.
- **PR-SETUP-3.7** No time is promised.
- **PR-SETUP-3.8** With the helper the player chooses on the PC which way the games go and,
  to a handheld, which consoles (PR-PROJECT-2). The ticks in the app count for the download
  alone. A cable can be used and is not needed, and neither is a developer setting.
- **PR-SETUP-3.9** The handheld counts the games as they arrive whole, and shows how far a
  download is by how much has come, also within one game. A console whose download failed says so
  on its row, and can be tried again there. What goes by cable, or
  from the PC to the server, the app does not see, and it says nothing of it but how many new
  games the server has.
- **PR-SETUP-3.10** The step can be passed with nothing downloaded and nothing moved.
- **PR-SETUP-3.11** Setup uses no SD card reader.
- **PR-SETUP-3.12** The same page opens from Settings afterward, by itself, to get more
  games.
- **PR-SETUP-3.13** The server's own pages open in the browser, never inside the app.
- **PR-SETUP-3.14** The last step is for the saves. It lists the emulators the app found and
  starts nothing by itself: the player presses Sync.
- **PR-SETUP-3.15** Where saves are locked, Unlock is offered there, once for all emulators.
- **PR-SETUP-3.16** The home page that follows shows nothing that this step did not.
- **PR-SETUP-3.17** The step can be passed: "Skip" stands beside the one thing to do next, for
  as long as nothing is on its way and not every game is in place. Once games are on their way
  "Next" is what comes next, with "Use helper" beside it. The same page opens from Settings
  later. Single games are downloaded on an emulator's page (PR-GAME-5).
- **PR-SETUP-3.18** Downloads started in this step go on while the player goes on with
  setup, and the downloads of one console can be stopped on their own.
- **PR-SETUP-3.19** Games are brought over by console, whether an emulator on this handheld
  plays it or not, in the app and with the helper. Such a console is shown and chosen like any
  other. Saves are synced for the synced emulators alone (PR-FIND-4.2).
- **PR-SETUP-3.20** When no games folder was found and none was picked, the game library
  page offers to make one: a folder named ROMs on the SD card, or on internal storage when
  there is no card.
- **PR-SETUP-3.21** Over Wi-Fi the app finds the helper by itself where the helper is open on
  the PC the server runs on: the app knows that PC's address from the server. Nothing is
  typed, and it does not matter which of the two is opened first. The page names what is done
  on the PC in three steps, from where the helper is got to the choice of where the games are.
  It says when the helper sees this handheld, under which name the helper lists it, and when
  the helper works with another handheld, and then how the copying stands. With a server on
  another device the cable is the way (PR-PROJECT-2.9).
- **PR-SETUP-3.22** Setup never waits for the helper. The player can leave the helper's page
  at any time and go on with setup, also while games are copied, and the page shows how the
  copying stands when it is opened again. "Continue" stands there only once games have come,
  and leads to them, while Back leads to the three steps, for more.
- **PR-SETUP-3.25** The helper's page is the same for every way, also for a player whose
  games are in folders on the PC. While it is open the app asks the server again and again to
  look through its library, and says how many new games have come: only once their number has
  stood still, never in the middle of a copy, and not counting games that the server listed
  before the page was opened.
- **PR-SETUP-3.23** When the copying stops early, both sides keep the games that arrived
  whole, no game is left half written under its own name, and the next run copies what is
  left. A run that went to its end with some games not copied is told apart from one that
  stopped.
- **PR-SETUP-3.26** When the player comes back from the helper's page, the game library page
  reads and compares again.
- **PR-SETUP-3.27** While the helper's page is open the screen stays on. After a run the app
  looks for the helper again, with the games as they stand then, so that the next run can be
  started on the PC alone.
- **PR-SETUP-3.28** While the server is not reached, the game library step and the last step
  say so for as long as that is so, never that something is being read, and go on by
  themselves once it answers. What the last step says of the server and what its cards say
  never differ, also when it is opened again later. Once the first sync has gone through, a
  server that is away keeps nobody in setup.
- **PR-SETUP-3.29** While the game library page shows its consoles, the app asks the server to
  look through its folders, as the page opens and again and again. Games copied there on the
  PC come onto the page by themselves, and what is ticked stays ticked. The last step does the
  same while games are missing. Behind another app nothing is asked.

**Exceptions.**
- **PR-SETUP-3.24** Over Wi-Fi a game that is several files on the handheld is not taken to the
  server. The helper says so, and by cable it goes.

#### PR-SETUP-4 A server can be set up without knowing how
**Requirement.** PixelRelay Helper, a program for a Windows PC, sets up a RomM server on that PC,
and says before each step what it does and why. A server that is there already, on that PC, a
NAS or another PC, is used as it is.

**Description.** A player who has no server gets one without knowing how to set one up. A
player who has one connects the helper to it. What is there already is left as it is.

**Details.**
- **PR-SETUP-4.1** "Set up server" turns on what Windows needs, installs Docker and RomM,
  starts the server, and leads to the player's account, which is made in RomM itself. It
  starts the server again when somebody signs in to the PC, unless the player turned that
  off. It makes no game folders: RomM's own setup does that.
- **PR-SETUP-4.2** It is one of the three things PixelRelay Helper does (PR-PROJECT-2.7), and
  each can be used without the others. It is always about a server on this PC, and runs on the
  PC alone: nothing passes between it and the app.
- **PR-SETUP-4.3** When the PC has to restart, it says so and why. The player restarts it,
  opens the helper again and chooses "Set up server", and it goes on at the step it was at.
  The same holds after it was closed or stopped at any step. A restart of the PC between
  setting up the server and transferring games loses nothing.
- **PR-SETUP-4.4** The app says where PixelRelay Helper is got and what to choose in it. It is
  got on the PC: nothing is fetched to the handheld, and no cable is used.
- **PR-SETUP-4.7** The app does not follow the helper's work: it waits for the server to
  appear on the network, says when its account is still missing and when it is ready, and
  "Continue" then goes on to the code of that server. Where the network has several, the
  player chooses among them.
- **PR-SETUP-4.8** What Windows and Docker themselves ask is answered on the PC. The helper
  says that Windows will ask for permission before it does, and says so when it waits for an
  answer.
- **PR-SETUP-4.9** Before it changes anything it asks for all it has to know: the folder,
  whether the server starts with Windows, whether handhelds may connect, and the agreement to
  Docker's terms, which is never given beforehand and stands at Docker. The steps come on two
  pages: first virtualization and Docker, then RomM and the account. One press begins it, and
  the second page goes on by itself. Where nothing of the first page is left to do, it does
  not come. A step to come is named by what is done. While a step runs, its
  line says what goes on: downloading, installing or starting. Each option says what holds
  as it is set.
- **PR-SETUP-4.10** The server gets a folder of its own inside the one the player chose,
  unless a server is in it already. A folder the server cannot use is refused with its one
  reason before anything is installed, and so is a drive with less than 5 GB free, for the
  server or for Docker. A shortcut "RomM" on the Desktop opens the server on this PC. It is
  made once, and none is made for a server on a NAS or another PC.
- **PR-SETUP-4.11** What is there already is not installed or set up again. While a server
  runs on the PC, "Set up server" leads straight to its address, and one that is stopped is
  started with one press. No second one is offered beside it. Each part is said as it answers:
  Docker, RomM, the address. Of a server that is found only while the setup goes on, the
  player chooses whether it is used or another is set up beside it. Nothing in a server that
  is there is changed, and no other program's files, containers or data are touched or
  deleted. A server whose RomM is too old for the app is not called ready, wherever the helper
  found it, and no game is transferred to it: the page says which version is needed and which
  is there, opens the server's folder and RomM's own guide, and looks again when asked. A
  server that does not answer cannot be asked, and takes games all the same.
- **PR-SETUP-4.12** Only what Windows allows an administrator alone runs with those rights:
  turning on Windows' features, installing or updating Windows' own Linux layer, the restart
  into the PC's BIOS, the rule in the firewall and the kind of the network. All else, Docker
  and the server with it, belongs to the person who is signed in.
- **PR-SETUP-4.13** What stands in the way is said by its name, with what the player can do
  about it. For anything else it names the step and shows the log. Trying again begins at
  the step where it stopped. The player's games are never touched.
- **PR-SETUP-4.14** With handhelds allowed, devices on the home network reach the server;
  without, only this PC does. A network that Windows treats as public is changed only after
  the player has allowed it. While Windows keeps handhelds out, "Handheld access blocked" is
  the heading and "Allow" the one way on. After the press the page says that it waits for
  Windows, and the player can take it back.
- **PR-SETUP-4.15** "Set up server" ends on "Server ready", for a new server and for one that
  was ready before. The page shows the address of the server and says in one note what has to
  stay on for saves to sync, and "Done" leads back to the start page (PR-PROJECT-2.26). The
  options show the folder the server is in, which one press opens. All of it is the current
  one each time "Set up server" is chosen. When handhelds cannot reach the server it says so,
  with the reason. Whether it starts with Windows and whether handhelds may connect can be
  changed there, and while it is stopped.
- **PR-SETUP-4.16** It can be stopped at any step. It asks first, and says what stays and
  what goes on to its end by itself.
- **PR-SETUP-4.17** No installation that has begun is ever broken off, neither by "Stop" nor
  because it takes long. The PC stays awake until it is over.
- **PR-SETUP-4.18** Every press is answered at once. Where the helper has to look at the PC
  first, as with a Docker that was just started, a page says so and moves until the next page is
  known, and the player can go back. On every page a ring that stands for work turns for as long
  as the work goes on. Pages go over into each other without a jump, and none says more than is
  known.
- **PR-SETUP-4.19** "Connect server" uses a RomM server that is there, on this PC, a NAS or
  another PC. With none connected yet it first looks on this PC, and starts nothing for it.
  One that is there is offered beside another, and taken with one press and nothing typed
  (PR-SETUP-4.11). For any other the player gives its address and its games folder, and each is checked before it is used:
  that RomM answers, in a version the app can use and with an account, and that the folder is
  this server's library and can be written in. What does not fit is said with its one reason,
  and nothing is connected. Nothing on that server is set up or changed.
- **PR-SETUP-4.20** "Connect server" ends on "Server connected", which shows the server with
  its address, where its games folder is, and in one note what has to stay on for saves to
  sync. "Done" leads back to the start page (PR-PROJECT-2.26). The connected server is
  remembered, and another can be connected in its place, this PC's own among them. The sign-in to a folder in the network is Windows' own: the helper never asks for it,
  keeps it or writes it down.
- **PR-SETUP-4.21** When the connected server does not answer, the helper says so, for the
  address and for the folder each, and offers to try again or to connect another. The window
  never stands still while it waits for a server.
- **PR-SETUP-4.22** For setting RomM up on a NAS the helper opens RomM's own guide. It does
  not set one up there.

#### PR-SETUP-5 Another server gets everything
**Requirement.** After connecting to another server, the app sends every save and
save state on the device to it, for every emulator.

**Description.** A new server starts complete, and nothing that was true of the old
server keeps a save from it. The user knows what Sign out or Reset app removes before it
happens.

**Details.**
- **PR-SETUP-5.1** After connecting to another server, every save and save state on the
  device goes to it, for every emulator.
- **PR-SETUP-5.2** Nothing that was true of the old server is held against the new one.
- **PR-SETUP-5.3** Sign out and Reset app each say, before they are pressed for good, what
  will be gone from this device and what stays.
- **PR-SETUP-5.4** Another server is connected from where the address of this one stands, in
  Settings. The app signs out first, and asks before it does.
- **PR-SETUP-5.5** A server that no longer takes this device is not connected, and every page
  says so. Its address, its website and its devices stay in Settings, and another server can take
  its place. Connect asks for a code of that same server, and nothing else is asked again. Once
  approved it is connected; a save is called synced only after it was looked at again.

### Finding emulators and saves

#### PR-FIND-1 An emulator is found by itself
**Requirement.** The app adds a supported emulator that is installed by itself, as
soon as it knows where that emulator saves.

**Description.** The user ticks nothing and picks no folder. A folder is given to the
emulator that uses it, so saves are found wherever they are kept and under any name.

**Details.**
- **PR-FIND-1.1** A supported emulator that is installed is added as soon as the app knows
  where it saves.
- **PR-FIND-1.2** Nobody ticks anything or picks a folder.
- **PR-FIND-1.3** The app looks in the emulator's own storage and where the games are, and
  tells its saves by that emulator's own way of keeping them. It looks when a server is
  connected, when an emulator is installed, when Unlock is done, when the games folders
  change, and after an emulator that is still waiting was used.
- **PR-FIND-1.4** An emulator that was looked at too early is looked at again.
- **PR-FIND-1.5** Until its saves folder is known it is shown as waiting, and nothing is
  asked.
- **PR-FIND-1.6** Where a folder sits never says whose it is: an emulator's folder may be
  inside another emulator's, beside the games or anywhere else, under any name.
- **PR-FIND-1.7** A folder belongs to the emulator that uses it, by what that emulator
  itself wrote or says. A file counts as written by an emulator only when that one alone was
  open. A file in which another emulator's save is followed is never taken for it, unless the
  user pointed at the folder.
- **PR-FIND-1.14** A folder of RetroArch's that was taken for another emulator's goes back to
  RetroArch by itself. Nothing in it is moved or written, and nothing known of the other
  emulator's own saves is lost.
- **PR-FIND-1.8** Inside the folder RetroArch saves in, only what a core of RetroArch's
  keeps under its own name, or where RetroArch's own record shows that core was played, is
  RetroArch's.
- **PR-FIND-1.9** A folder that was moved or renamed is looked for again where it is now. One
  that was picked inside the emulator is known by its saves being exactly as they were, with
  Unlock and without: a copy with older saves is not taken for it. Where none is found, the
  emulator's next save tells where it is now. If nothing of it was ever synced, it is found as
  at the first setup.
- **PR-FIND-1.12** Of an emulator whose folder the user picks, only a folder that Android names
  as picked for it, or its own storage, is taken where Android can be asked (Unlock). One that
  only looks like it, such as a copy the user keeps, is not taken, and nothing is written in
  it. If Android names none, the emulator waits for its first save. Without Unlock, or where
  Android's answer cannot be read, the one folder that looks like the emulator's is taken as
  its own at the first setup.

**Exceptions.**
- **PR-FIND-1.10** Saves kept anywhere else can be pointed at by hand.
- **PR-FIND-1.11** The app then looks below the place given, and where that emulator makes its
  own folders in it: some make one of their own inside the folder that is picked.
- **PR-FIND-1.13** An exact copy that is up to date cannot be told from a folder that was
  renamed.

#### PR-FIND-2 A game's save is followed to where its emulator writes it
**Requirement.** The app takes as a game's save the file its emulator was last seen
to write, and follows the emulator when it saves in another folder.

**Description.** Syncing goes on when an emulator changes where it saves, without the
user setting anything. A folder picked for one game inside the emulator is still that
game's save.

**Details.**
- **PR-FIND-2.1** The save a game uses is the file its emulator was last seen to write, for
  that game alone.
- **PR-FIND-2.2** If an emulator starts to save in another folder, the app follows by itself.
  Where the emulator writes a file of its own in the folder it uses, as PPSSPP and Azahar do,
  the app follows by that file, before anything is saved there, and back again the same way.
  Where the emulator's own folders lie around the saves, that is where it lives now: all its
  saves are looked after there, and its save states with them. A place without them is that
  one game's own (PR-FIND-2.6).
- **PR-FIND-2.3** When an emulator was used and no new save appeared where one was expected,
  the rest of the device's storage is searched.
- **PR-FIND-2.4** RetroArch writes down where it saves; that is read and followed.
- **PR-FIND-2.5** Nothing recorded about the old folder is held against the new one: an empty
  folder is filled, and a different save there is a conflict. That holds for an emulator that
  was installed again and given another folder too: its saves are put there before it is
  played, and the old folder is left as it is. Until it is known which folder that is, the
  emulator waits for its first save at every place, its settings name no folder, and nothing
  of it is called synced. No other folder that lies on the storage is taken for it. The folder
  that is picked, or one save, tells where all its saves are now.
- **PR-FIND-2.6** A folder picked for one game inside the emulator, under whatever name and
  wherever it is, is that game's save: it is known by the game that was being played when
  the emulator wrote in it and by the file that emulator keeps beside every save folder,
  never by its name or its place. One that was picked before the app came is known by the
  save in it, where the emulator keeps such a file: the save is a version of exactly one
  game. If it differs from the server's newest, the user is asked.
- **PR-FIND-2.7** What an emulator saves in another folder than the one followed until then,
  picked for one game or for all, goes on from what lay in that folder before. Where that was
  the save in step with the server, as when the saves were copied there, it is the next version
  and goes up without a question. Where it was another one, or none, or was not seen, the user
  is asked, and until then nothing is sent and nothing written. So a folder that is picked
  inside an emulator and played from before the app has filled it brings one question. From
  then on the save is followed there, and one from another device comes there.
- **PR-FIND-2.8** On PS2 the memory cards that are followed are the ones the emulator's own
  settings name for its two slots, and the standard ones where its settings do not say or
  cannot be read. Any other card in the folder is left alone (section 4).
- **PR-FIND-2.9** When another card comes into use, a save on it that differs from the
  server's is asked about, as in another folder, and the card that was left stays as it is.

#### PR-FIND-3 A save lands where the emulator will open it
**Requirement.** The app puts a save that arrives in the folder, and under the name,
that the emulator on this device uses for that game.

**Description.** The emulator opens the save that arrived without the user moving or
renaming anything.

**Details.**
- **PR-FIND-3.1** A save that arrives is put in the folder, and under the name, that the
  emulator on this device uses for that game. When the game's file is renamed, its save goes
  along to the new name before the game is opened: also one that was not sent yet or waits for
  a choice, and also without a connection. The file under the old name stays and is not used
  any more.
- **PR-FIND-3.2** For RetroArch that is the folder of the core this very game was last played
  with here.
- **PR-FIND-3.3** Until then a save that lies on the device stays in its folder, and a newer
  one arrives there, as long as that folder's core was really used on this device for that
  console. Another game that is played, tried in another core or renamed changes nothing for
  it. A save that was deleted, or whose folder was emptied, comes back to where it last lay.
- **PR-FIND-3.4** Where that core was never used here for the console, as on a new handheld
  that has its saves before anything is played, and for a game that never had a save here, the
  save goes to the core the console is played with on this device.

#### PR-FIND-4 An emulator works fully, or it is not synced
**Requirement.** The app calls an emulator working only after a real save has gone
through it on a real device, and every other emulator is not synced.

**Description.** What is shown as working was seen to work, with the kinds of game
file named. A change is not built for some working emulators and left out for others.
Where an emulator cannot follow a change, the project's owner decides that case, and it
is written in section 3.

**Details.**
- **PR-FIND-4.1** An emulator is called working only after a real save has gone through it
  on a real device. The README lists every such emulator with the kinds of game file it was
  checked with.
- **PR-FIND-4.2** Every other emulator it recognizes is not synced, and its saves are left
  alone.
- **PR-FIND-4.3** A new version or fork of a working emulator is recognized without a new
  version of the app.
- **PR-FIND-4.4** For every synced emulator, and every fork that is tested apart, the list of
  emulators names where its versions are published and which one was tested. The README names
  the same versions. A newer one is noticed and tested (RELEASING.md).

#### PR-FIND-5 Two versions of one emulator share a save
**Requirement.** Each installed version of an emulator has its own card, and the
versions share one save for each game.

**Description.** A user who has two versions of an emulator carries on in either, as
between two devices. RetroArch and the PS2 emulators are in section 3.

**Details.**
- **PR-FIND-5.1** Each installed version of an emulator has its own card. They share one
  save for each game, by the same rules as two devices.

#### PR-FIND-6 One switch turns an emulator off
**Requirement.** One switch turns an emulator off, and the app then leaves its folder
and its saves exactly as they are.

**Description.** The user has one clear way to keep an emulator's saves out of sync,
and nothing is lost by using it. Turned on again, the emulator goes on where it was.

**Details.**
- **PR-FIND-6.1** Off, the app leaves its folder and its saves exactly as they are, on the
  device and on the server.
- **PR-FIND-6.2** On again, it goes on where it was.
- **PR-FIND-6.3** There is no other way to keep a save out of sync.

#### PR-FIND-7 A change inside an emulator does not go unnoticed
**Requirement.** When an emulator was opened five times and no save changed, the app
says "Not synced" for it and gives the one action that resolves it.

**Description.** A change of save folder made inside an emulator does not leave the
player believing that saves sync when they do not. The player reaches the page that
settles it with one press, wherever they are.

**Details.**
- **PR-FIND-7.1** When an emulator was opened five times, at least twelve hours apart, and
  no save changed, its saves are taken as not syncing.
- **PR-FIND-7.2** The app does not report that it noticed something: it says "Not synced"
  for that emulator and gives the one action that resolves it. This reaches the player
  wherever they are, one press away from the page where its save folder is set.
- **PR-FIND-7.3** Before that point nothing is shown.
- **PR-FIND-7.4** When an update of an emulator changes where it saves, the app follows
  (PR-FIND-2), and nothing there is called synced until the emulator was seen to write a
  save (PR-SYNC-5).
- **PR-FIND-7.5** A folder is asked for only where its storage is there and the folder is not.
  Where app storage opens again only once Wi-Fi was on after a restart, or the SD card is
  out, the app says what the saves wait for, in gray, and asks for nothing. Of a restart it
  speaks only when there was one since the storage was last open, and only without Wi-Fi;
  where the storage does not open for another reason it says that the saves cannot be reached.

#### PR-FIND-8 A game whose saves cannot be synced says so
**Requirement.** A game that an emulator plays and whose saves the app cannot sync is "Not
supported", wherever the game is shown.

**Description.** The user does not wait for a save that never comes. The game is played,
downloaded and deleted like any other, and its saves stay on the device. Nothing is asked.

**Details.**
- **PR-FIND-8.1** A game is "Not supported" where the app knows that no save of its own can be
  tied to it: by its emulator, its console, the core it is played with and its kind of file.
  Section 4 names these games.
- **PR-FIND-8.2** What is there comes first: a game that has a save of its own, or a save
  state the app syncs, is never "Not supported".
- **PR-FIND-8.3** Where the app does not know, the game has no save yet, and that is said.
- **PR-FIND-8.4** Such a game says that its saves stay on this device. It is not counted among
  the games that are synced or not synced, and its emulator's mark does not change because of
  it.
- **PR-FIND-8.5** A game the server lacks says that first (PR-GAME-3).
- **PR-FIND-8.6** The app says nothing else about what it does not support. The README lists it,
  with the reason for each.
- **PR-FIND-8.7** What a game is called is worked out each time and kept nowhere. Once the app
  can sync the saves of such a game, they are looked after like those of an emulator that is
  new to the app: found, sent, and asked about where two differ. No other game changes by it.

### Matching saves to games

#### PR-MATCH-1 A game is known by its signature, never by its name
**Requirement.** The app knows a game by the signature of its file, never by its
name.

**Description.** A save goes only to the same game file, whatever the file is called,
and the saves of different files never meet between devices. The user is never asked
which game a file is.

**Details.**
- **PR-MATCH-1.1** A game is its file. It is the same game on two devices, or on a device
  and the server, when the contents of the file are the same, whatever the file is called.
- **PR-MATCH-1.2** Different contents are different games, even with the same title: `.chd`
  and `.cso`, `.zip` and `.7z`, USA and Europe. Their saves never meet between devices.
- **PR-MATCH-1.3** The user is never asked which game a file is, and never asked to repair a
  match.
- **PR-MATCH-1.4** A short signature is worked out at once from the size and a few parts of
  the file; the full one follows in the background.
- **PR-MATCH-1.5** If the full one says they are different games after all, it wins, and no
  save is moved between the two: a save waits until the full one is known.
- **PR-MATCH-1.6** A file that is still being copied in is not a game yet: nothing is
  concluded from it, and it is not sent.
- **PR-MATCH-1.7** When a file is replaced, here or on the server, it is another game from
  then on, whatever its name or its number there.
- **PR-MATCH-1.9** A game whose file was renamed is the same game, with one save and one
  history, whatever happens in between: also while a games folder cannot be read. What is
  known of it stays known, such as the core it was last played with.
- **PR-MATCH-1.8** A name may be used to put a game on a page, or to look at the likely one
  first. It never decides.

#### PR-MATCH-2 A save belongs to the game its emulator made it for
**Requirement.** The app ties each save to the game its emulator made it for, by that
emulator's own way of saying which game a save is for.

**Description.** A save stays with its game, even when another file takes that game's
name, and is never given to another game. A save that cannot be tied to a game is a
fault of the app, not a task for the user.

**Details.**
- **PR-MATCH-2.1** Each emulator has its own way of saying which game a save is for: it
  names the save after the game file on this device, after a code inside the game, or after
  the game's own signature. That leads to the game file here, and the signature of that file
  leads to the game on the server.
- **PR-MATCH-2.2** The app remembers which game each save was made in, so a save stays with
  its game when another file takes that game's name.
- **PR-MATCH-2.3** Seeing the emulator write the save while that game is played settles it.
- **PR-MATCH-2.4** A save the app cannot tie to a game is not sent, and is never given to
  another game.
- **PR-MATCH-2.5** When its game is on this device, it is said to be not synced; nobody is
  asked. That is a fault to be solved in the app, not by the user.

**Exceptions.**
- **PR-MATCH-2.6** two different files that carry the same code, such as a game and its
  patched copy, have one save between them, the one the emulator itself keeps: it belongs to
  both, stands on the page of each and is synced once. On the server it is filed under one of
  them: the one it was recorded for stays, and else one the server has comes before one it
  lacks. A file the server lacks has no page (PR-GAME-3).
- **PR-MATCH-2.7** two files with the same name, where the emulator goes by that, share the one
  save the emulator keeps for both, on that device only.

#### PR-MATCH-3 A game has one save in each emulator
**Requirement.** A game has one save in each emulator, and the saves of two emulators
are never mixed.

**Description.** Each emulator's save keeps its own history, so a save made in one
emulator is not put over the save of another.

**Details.**
- **PR-MATCH-3.1** RetroArch counts as one emulator, whichever core plays the game.
- **PR-MATCH-3.2** The same game in two emulators has two saves, each with its own history,
  and neither is mixed into the other; ARMSX2 and NetherSX2 are two emulators.
- **PR-MATCH-3.3** A copy of a save that the user made is left alone.
- **PR-MATCH-3.4** What an emulator keeps beside a save and reads with it, such as a
  cartridge's clock, travels with it.

#### PR-MATCH-4 Only the games on the device count
**Requirement.** The app looks after the saves of the games that are on the device,
and of no others.

**Description.** The user sees and receives only the saves of games that are on the
device. A save whose game is not here is left where it is and is not deleted.

**Details.**
- **PR-MATCH-4.1** The game is what is on a device, and its save goes with it. A save alone
  does not make a game one of the device's.
- **PR-MATCH-4.2** The app looks after the saves of the games that are here, and of no
  others.
- **PR-MATCH-4.3** A save arrives only for a game whose file is here.
- **PR-MATCH-4.4** While the list of games cannot be read, no save arrives and none is taken
  for left over.
- **PR-MATCH-4.5** A save whose game is not here is left where it is: it is not shown,
  counted, asked about or sent, and the app does not delete it.
- **PR-MATCH-4.6** When a game is removed, what was last played in it still reaches the
  server, without a word.
- **PR-MATCH-4.7** With the game, its save comes back.

**Exceptions.**
- **PR-MATCH-4.8** a save without a known game that is still being written belongs to a game
  the app has not found.
- **PR-MATCH-4.9** It is said to be not synced (PR-MATCH-2).

#### PR-MATCH-5 Only the emulators on the device count
**Requirement.** The app looks after the saves of the emulators that are on the device,
and of no others.

**Description.** An emulator that was uninstalled leaves nothing half alive in the app, and
none of its saves is lost. Installed again, it goes on where it was.

**Details.**
- **PR-MATCH-5.1** The app looks after the saves of the emulators that are here, and of no
  others.
- **PR-MATCH-5.2** When an emulator is uninstalled, what was saved in it last still reaches
  the server, by itself (PR-MATCH-5.10).
- **PR-MATCH-5.3** Its card stays in its place, gray, and says that it is not installed. It
  is never shown as synced. It stays until the user hides it.
- **PR-MATCH-5.4** Uninstalling an emulator and hiding its card delete nothing, on the
  device or on the server.
- **PR-MATCH-5.5** Nothing is written for it: no save and no save state arrives.
- **PR-MATCH-5.6** Nothing in the app leads to it or counts it: not the way from a game to
  another emulator, not Search, no count, no mark, no card and no notification. An entry in
  Activity stays, and says that it is not installed.
- **PR-MATCH-5.7** Installed again, it is back by itself, hidden or not, with its history, and
  the saves it is missing come from the server. A last save that had not gone up yet is put
  back, and goes up without a question.
- **PR-MATCH-5.8** No other emulator is touched by any of this.

**Exceptions.**
- **PR-MATCH-5.9** What is not known is never taken for gone: a memory card that is out, a
  lock of Android's or an update of the emulator does not make it uninstalled.
- **PR-MATCH-5.10** Where Android deletes an emulator's own storage with it, a save that had
  not reached the server yet goes up from the version the app itself kept, once the server
  answers. A kept version that the server cannot take, because another device saved meanwhile,
  or that looks wrong (PR-SAFE-3), stays on this device in the app. Lost is only a save that
  the app never got to read before, and one whose kept version is removed by Reset app before
  the server is back. This holds for saves: of save states the app keeps no version of its own,
  and one that had not reached the server goes with the emulator's storage.
- **PR-MATCH-5.11** Where the emulator's sync was off, nothing goes up: its saves stay on
  the device, the app says so, and the card can be hidden like any other.
- **PR-MATCH-5.12** A last save that waits for a choice, that cannot be read, that fails or
  that the server cannot take is never said to be on the server. The app says that some saves
  may not be there, and the card can be hidden all the same.

### Syncing saves

#### PR-SYNC-1 Saves sync by themselves
**Requirement.** From the moment a server is connected, the app keeps every save of
every emulator that is on the same on all the user's devices, by itself.

**Description.** The user confirms nothing and is asked only where the decision is
theirs: a conflict, or a save that looks wrong.

**Details.**
- **PR-SYNC-1.1** From the moment a server is connected, every save of every emulator that
  is on is kept the same on all the user's devices.
- **PR-SYNC-1.2** Nothing is confirmed first.
- **PR-SYNC-1.3** The user is asked in two cases only: a conflict (PR-SAFE-2) and a save
  that looks wrong (PR-SAFE-3).
- **PR-SYNC-1.4** Pause stops everything, games too, until it is ended. While it lasts every
  page says so in the one card, which also ends it, and no emulator's own sync is called off.
  What answers the player's own press on a restore or an update is said all the same.

#### PR-SYNC-2 A save follows you in seconds
**Requirement.** A save is on the server, and Disko says so, under five seconds after
the player leaves a game.

**Description.** The player can put one device down and pick up another without
waiting. Only the emulator that saved is looked at, so no time is spent on the
others.

**Details.**
- **PR-SYNC-2.1** From leaving a game to its save being on the server, and Disko saying so:
  under five seconds. It is in place on another device that is awake on the same network a
  few seconds after that.
- **PR-SYNC-2.2** Only the emulator that saved is looked at for this, on the device it saved on
  and on the others alike; the rest are not gone through, and the save waits for none of them.
  Everything is looked at only where the server's list does not tell whose save it is.
- **PR-SYNC-2.3** A save is also sent while the emulator stays open.
- **PR-SYNC-2.4** Waking the device, its network coming back, or opening the app starts no
  look through every emulator: the server is asked whether a save changed, and a look
  follows only when one did.
- **PR-SYNC-2.8** Every save goes a few seconds after it was written, however soon it
  follows the one before.
- **PR-SYNC-2.9** A device that could not be told of a new save asks the server for one every
  half minute while its screen is on.
- **PR-SYNC-2.10** A save is noticed equally soon wherever it lies: in a folder of its own,
  beside the games, or in a folder that another emulator uses too.
- **PR-SYNC-2.11** Without "Usage access" the app is not told that an emulator was played, where
  Android does not tell it of that emulator's files either: every one but RetroArch in an
  ordinary folder. Such a save goes up when the app is opened, else within a few minutes while
  the screen is on, or as it goes off. Where Unlock cannot be used at that moment, it goes with
  the regular look, every quarter of an hour while the device is awake.

**Exceptions.**
- **PR-SYNC-2.5** a save that is still being written is left until it is finished.
- **PR-SYNC-2.6** A save that arrives waits while its emulator is on the screen.
- **PR-SYNC-2.7** A PS2 save goes up while its emulator is open. A newer save is put on the
  memory card once the emulator is closed (PR-CARD-3).

#### PR-SYNC-3 A save made just before sleep still goes
**Requirement.** The app keeps a device that is put to sleep right after a save awake
until the save is sent, and no longer than needed.

**Description.** A save made just before the device is put down is not left behind on
it.

**Details.**
- **PR-SYNC-3.1** A device put to sleep right after a save is kept awake until the save is
  sent, and no longer than needed.
- **PR-SYNC-3.2** Without a connection the save goes on waking.

#### PR-SYNC-4 Away from the server, nothing is lost and it is said
**Requirement.** The app finds out in seconds that the server cannot be reached, says
so once when it lasts, and sends the recorded saves when it is back.

**Description.** Playing away from the server loses nothing, and the user knows that
saves are waiting. An answer that cannot be understood is not mistaken for an empty
server.

**Details.**
- **PR-SYNC-4.1** The app finds out in seconds that the server cannot be reached, and asks
  again. An answer that is an error counts as none. Once the network is back it asks again
  within seconds, until everything had its answer. A short break of the connection is not
  shown: a save made in it stays on its way until it is through or the break has lasted. A
  break that lasts is said once, everywhere together, and so is its end. While the server is
  known to be away, a new save says so from the beginning. A press on Sync has its answer as
  soon as its own tries are over.
- **PR-SYNC-4.2** Saves are recorded and go when it is back. Of an emulator behind Unlock the
  last save goes: those made in between are not recorded one by one.
- **PR-SYNC-4.3** An answer that cannot be understood is never taken for an empty server.
- **PR-SYNC-4.4** While the app says that the server is away, it does not look into the folders
  behind Unlock by itself, and keeps nothing open for that through a game. In a short break it
  goes on: a save made then is noticed, and not called synced before it is up. How those emulators
  stood is kept, and they say what every other says then. As the server answers again a look
  follows by itself: the newest save goes up, or the user is asked (PR-SAFE-2).

#### PR-SYNC-5 "Synced" is only said when it is true
**Requirement.** The app calls a save synced only when that exact save, for that
exact game, is the newest on the server and is the file the emulator uses.

**Description.** The user can rely on the word in every place that says it. When the
app cannot look, it says that instead. The status is calm: it does not change back and
forth while nothing has happened.

**Details.**
- **PR-SYNC-5.1** A save is called synced only with proof: the server confirmed that exact
  save, for that exact game, or was asked and has the same one as its newest, and the app
  knows that it is the file the emulator uses. Without proof it is not called synced. Of a
  game with several saves here, of which none is known to be the one in use, none is called
  synced, and neither is its emulator. The same holds for a save whose game cannot be compared
  with the server's, and, as the app is opened, for an emulator whose saves it is not told of
  (PR-SYNC-2.11) until it was looked at.
- **PR-SYNC-5.2** When the folder, the server or the save cannot be looked at, that is said
  instead; of the server only when the break lasts (PR-SYNC-4.1). That Android gives the app
  no files is said at once.
- **PR-SYNC-5.3** One place in the app decides how a save, a save on a memory card and a save
  state stand. Every other place shows that decision and makes none of its own: a game, an
  emulator's card, an emulator's page, the bottom card, Disko, the notification and Activity.
- **PR-SYNC-5.4** What is seen changes only when the result has changed. A look in the
  background is not seen: that saves are being checked is shown only after the user's own
  press, where nothing is known yet, and for a save that is on its way. A save is on its way
  only while something of it really goes on.
- **PR-SYNC-5.5** Patience is for the connection alone, never for the save: "Synced" is taken
  away the moment the save changes on the device, and is never said early.
- **PR-SYNC-5.6** A transfer that failed is tried again before it is said. Until then the save
  is on its way.
- **PR-SYNC-5.7** While an emulator was not seen to write in the folder its saves are in, those
  saves are not synced at every place, in gray, and nothing is asked but what settles it, one
  save in the game: Home says so on the emulator, and the game on its page. The same holds while a folder is there that was picked for one game and it
  is not known which: for every game of that emulator that was not saved in the emulator's own
  folder since. One save in the game it was picked for settles it for all of them.

#### PR-SYNC-6 The app is light, and the user goes first
**Requirement.** A look asks the server for each list once, is over in seconds when
there is nothing to do, and never makes the user wait.

**Description.** The app stays light however many emulators there are, and what the
user presses does not wait behind the app's own work.

**Details.**
- **PR-SYNC-6.1** One look asks the server for each list once, however many emulators there
  are.
- **PR-SYNC-6.2** A look with nothing to do is over in seconds and is not shown as syncing.
- **PR-SYNC-6.3** What the user presses does not wait for a look under way.
- **PR-SYNC-6.4** A save the device sent itself is no news from the server and starts no look.

#### PR-SYNC-7 It keeps running
**Requirement.** Syncing goes on when the app is closed or has not been opened for
weeks.

**Description.** The user does not have to open the app for saves to sync. Where a
device stops an app that is closed, the app prevents that or tells the user.

**Details.**
- **PR-SYNC-7.1** Closing the app, or not opening it for weeks, does not stop syncing.
- **PR-SYNC-7.2** Some devices stop an app that is closed: once Unlock is done the app
  prevents that, and until then it tells the user.

**Exceptions.**
- **PR-SYNC-7.3** "Force stop" in Android's settings is the user's word.

### Keeping saves safe

#### PR-SAFE-1 No save is overwritten without a copy
**Requirement.** The app keeps a copy of a save before it replaces it, on the device
or on the server.

**Description.** A save that was replaced can be found again, and nothing done to the
folders destroys a save or gives it to another game.

**Details.**
- **PR-SAFE-1.1** Before a save is replaced, on the device or on the server, a copy is kept.
- **PR-SAFE-1.2** At least the last five versions of each save are kept on the device.
- **PR-SAFE-1.3** Whatever is done to the folders (renamed, moved, copied, emptied), no save
  is destroyed and no game's save ends up as another game's.
- **PR-SAFE-1.4** A save of several files is put in place whole.

#### PR-SAFE-2 In a conflict the user chooses
**Requirement.** When two saves of one game both changed, or have nothing in common,
the app overwrites nothing and the user chooses which to continue with.

**Description.** Progress made on two devices is not lost to a choice the app made.
Both saves stay in the history.

**Details.**
- **PR-SAFE-2.1** When two saves of one game both changed, or have nothing in common,
  nothing is overwritten. What an emulator saves goes on from the save that lay in that very
  folder before, and from no other (PR-FIND-2.7).
- **PR-SAFE-2.2** The user chooses which to continue with, and both stay in the history. A
  choice made while the server cannot be reached is kept and carried out when it is back. It is
  about the very save that was shown, known by its contents: that one goes up, and it is put
  where the emulator reads the game's save now. A save made since is neither sent in its place
  nor written over, and the user is asked again. The same holds for a save that is held
  (PR-SAFE-3).
- **PR-SAFE-2.4** The server's save can be chosen when it is empty, too. The one here is kept
  in the history first.
- **PR-SAFE-2.5** The choice is answered at once: from then on the save is on its way at every
  place that shows it, and nothing asks for the choice again while it is carried out. Then the
  save is shown as it stands.
- **PR-SAFE-2.3** When an emulator goes back to a folder it used before, an older save in it
  that the server already has from this device is not a conflict: it is brought up to date.
- **PR-SAFE-2.6** The first save of a game is no exception: where two devices each made one, the
  user is asked, also when both send it at the same moment.
- **PR-SAFE-2.7** A newer save is put in place while its game lies open in the background, and the
  emulator then writes its old progress over it: the user is asked, also when it writes only as
  it quits. Not when the emulator or the game was started between the two: it goes on from the
  newer save then. It is told as in PR-SAFE-5.7.

#### PR-SAFE-3 A save that looks wrong is held
**Requirement.** The app does not send a save that went back, was wiped, lost files
or was replaced by a new game until the user has decided.

**Description.** A save that went wrong on one device does not replace the good one
on the server. Ordinary progress is not held up by this.

**Details.**
- **PR-SAFE-3.1** A save in use that went back to an earlier version, was wiped, lost some
  of its files or was replaced by a new game is not sent until the user has decided. Only what
  the save held before can be lost: what is new in it is never a reason to hold it.
- **PR-SAFE-3.2** Ordinary progress is never held, and neither is a game's first real save,
  whatever the emulator or the game made at the first start: a file filled with one value, an
  empty card, a header. A file that is nothing but its filling is no save. It is not sent, and
  a real save goes over it without a question. A small file that a game itself fills evenly is
  a part of its save and is sent with it. One question can come at a first save: when the game
  was started on a device without a connection and saved in on another, both have a file with
  something in it (PR-SAFE-2).

#### PR-SAFE-4 PixelRelay never deletes a save
**Requirement.** The app has no option to delete a save, on a device or on the
server, and brings a missing save back without a question.

**Description.** No save is lost because one device no longer has it. After an
emulator was installed again, or in an empty folder or card, every game that is here
gets its save.

**Details.**
- **PR-SAFE-4.1** There is no option to delete a save, on a device or on the server, because
  no app can know every device that has it.
- **PR-SAFE-4.2** A save is missing only when its file is not there. One that is there is
  compared like any other and never written over as missing, also when the app did not expect
  it there. A save that is missing on a device comes back from the server, or from the
  copies kept here, without a question. That holds for one save and for all of them at once:
  after an emulator was installed again, whichever folder it was given, or in a new, empty
  folder or card, every game that is here gets its save.
- **PR-SAFE-4.3** A folder or a memory card that cannot be reached is waited for, and said.

**Exceptions.**
- **PR-SAFE-4.4** old versions beyond the number the user chose to keep are cleared from the
  device. Of saves made within minutes of each other the earlier ones go first, so that a
  game that saves all the time does not push out the saves of other days.
- **PR-SAFE-4.5** Before that number is made smaller, the app says which number it will be
  and that the earlier saves beyond it are cleared.

#### PR-SAFE-5 An earlier save can be put back
**Requirement.** Any version of a save that is kept can be restored, and the save it
replaces is kept first.

**Description.** The user can go back to an earlier save and undo that again. A
restore that failed is not mistaken for one that worked.

**Details.**
- **PR-SAFE-5.1** Any version that is kept can be restored. It is put where the emulator reads
  the game's save now, also after the game's file was renamed.
- **PR-SAFE-5.2** The save it replaces is kept first, so a restore can be undone.
- **PR-SAFE-5.3** A restore that failed says why and is never shown as done.
- **PR-SAFE-5.4** After a restore the highlight is on the save that was restored, whole on the
  screen, wherever it stands in the list then. A second press does nothing. A player who has
  moved on meanwhile is left where they are.
- **PR-SAFE-5.5** By touch only the button "Restore" restores. A finger anywhere else on the row
  of a save scrolls the list and does nothing more.
- **PR-SAFE-5.6** A restored save goes to the server as fast as any other (PR-SYNC-2.1), and the
  game says "Synced" as soon as the server has it.
- **PR-SAFE-5.7** When the game was still open behind the app during a restore and then saves
  its old progress over the restored save, the user is asked as for any two different saves
  (PR-SAFE-2). This is told by what the new save has in common with each of the two. A game
  that rewrites its whole save each time cannot be told apart: its save is taken for progress,
  and the restored one stays in the history.

#### PR-SAFE-6 One emulator's trouble stops no other
**Requirement.** A fault in one emulator or in one save leaves every other emulator
and every other save syncing.

**Description.** One folder that is gone or one damaged save does not stop the rest
of the user's saves from syncing.

**Details.**
- **PR-SAFE-6.1** A folder that is gone, a damaged save or an error in one emulator leaves
  the others syncing, and one bad save leaves the emulator's other saves syncing.
- **PR-SAFE-6.2** A memory card that is there and cannot be read makes its emulator "Not
  synced". No other folder is asked for, since none would help.

### PS2 memory cards

#### PR-CARD-1 One game moves, the rest of the card is untouched
**Requirement.** On a memory card file, the app replaces only the save of the game
that changed and leaves the other games on it as they are.

**Description.** Syncing one PS2 game does not change or damage the saves of the
other games on the same card.

**Details.**
- **PR-CARD-1.1** On a memory card file, only the save of the game that changed is replaced.
- **PR-CARD-1.2** The other games on it stay as they are, to the byte.
- **PR-CARD-1.3** A card that would come out damaged is refused.
- **PR-CARD-1.4** One damaged save on a card is said, and the others go on.
- **PR-CARD-1.5** A new, empty card takes the server's saves; an emulator that has made no
  card yet gets one. A card that is missing in a slot that is on is made again, whatever the
  other slot holds: each save goes back to the card it was on, and one that was on none to the
  first slot that is on. This waits until the emulator is closed, where it may be playing, and
  until then none of these saves is called synced. A card that cannot be reached is not missing
  (PR-SAFE-4.3).
- **PR-CARD-1.6** A card is read as the console will see it. A write that an emulator began
  and did not finish is taken into account, since the console finishes it at its next start:
  no save the app puts on the card is undone by it.
- **PR-CARD-1.7** Where it cannot be told what such a write was, nothing is written to the
  card and nothing on it is called synced, until a game was started with it.

#### PR-CARD-2 Saves on a card are as safe as any other
**Requirement.** Everything under "Keeping saves safe" holds for a save on a memory
card, one game at a time.

**Description.** A PS2 save is as safe as any other save, although it shares a card
with other games.

**Details.**
- **PR-CARD-2.1** Everything under "Keeping saves safe" holds for a save on a memory card,
  one game at a time: the copy before it is replaced, the save that looks wrong, the missing
  save, the older save the server already has.

#### PR-CARD-3 A card is replaced only while its emulator is closed
**Requirement.** The app puts a newer save on a memory card only once its emulator
has been closed.

**Description.** A running emulator keeps the card open, so the card is not changed
under it. While the app is not allowed to see whether the emulator is closed, the
save waits and the emulator's card says what it needs.

**Details.**
- **PR-CARD-3.1** A running emulator keeps the card open, so a newer save is put in once the
  emulator has been closed.
- **PR-CARD-3.2** While the app is not allowed to see that (Unlock or Usage access), the
  save waits.
- **PR-CARD-3.3** An emulator counts as closed only when the device's answer proves it. While
  the answer is cut off or cannot be read, the emulator counts as open: the card stays as it
  is, and no save is restored under it.

### Save states

#### PR-STATE-1 The newest save state wins
**Requirement.** The newest save state of each slot is the one on every device, and
nothing is asked.

**Description.** Save states follow the player as saves do. An older state never goes
over a newer one, and a state is never put over one that another emulator or core
made.

**Details.**
- **PR-STATE-1.1** The newest state of each slot is the one on every device, and nothing is
  asked.
- **PR-STATE-1.2** A state opens only in the emulator, and in RetroArch the core, that made
  it, so it is never put over another's, on a device or on the server.
- **PR-STATE-1.3** A state deleted on a device stays deleted there until a newer one is made
  in that slot.
- **PR-STATE-1.4** States travel as fast as saves.
- **PR-STATE-1.5** Which state is the newer one is told from what the slot held before and
  from when each was made, never from where a file lies: an older state found in a folder
  the emulator was pointed back to, or put back by hand, never goes over the newer one.
- **PR-STATE-1.6** The newer one comes to it instead, and the older is kept once.
- **PR-STATE-1.7** An older file of a slot beside the newer one is left as it is, and is no
  reason to call its game or its emulator not synced.
- **PR-STATE-1.8** Where it is not known of two states of a slot that one core made both,
  neither goes over the other. One whose core is known goes to the server beside the other.
  One whose core is not known stays on its device, and is "Not synced".

#### PR-STATE-2 Every emulator's save states are synced
**Requirement.** Where a supported emulator has save states, the app finds and syncs
them without anything being set.

**Description.** The player has save states on every device, in each emulator that
has them, with nothing to set.

**Details.**
- **PR-STATE-2.1** Where a supported emulator has save states, they are found and synced
  without anything being set.
- **PR-STATE-2.3** While RetroArch's settings do not say where its save states are, the app
  does not guess: they are held, RetroArch is "Not synced" with "Choose", and its saves go on.
  The folder the player chooses stands until the settings name one.
- **PR-STATE-2.4** Where RetroArch's settings say that it keeps save states beside the
  games, they are synced there, in every games folder, sorted as RetroArch sorts them, and
  nothing is asked. A state goes between a device that keeps them so and one that has a
  folder for them, both ways.
- **PR-STATE-2.5** While a games folder is out of reach, no state beside the games is sent,
  fetched, written over or taken for deleted.
- **PR-STATE-2.6** A state that arrives in RetroArch goes where this RetroArch reads it, by
  its own settings for sorting, however the other device sorts. Where that cannot be
  told, it goes into the folder it had there.

**Exceptions.**
- **PR-STATE-2.2** see section 3, and the size limit in section 4.

### Games

#### PR-GAME-1 Games are the files in the games folders
**Requirement.** The app finds the games folders itself and counts as games only the
files that an emulator of that system can open.

**Description.** The games are listed without the user sorting or naming anything for
the app. A downloaded game goes where that system's games already are.

**Details.**
- **PR-GAME-1.1** The app finds the games folders itself, also those the user did not name:
  one that any app on the device was given, one that lies in the storage, and the one a game
  was started from. One can be added by hand. Each is added once, and the app says so; one
  the user removes stays removed. In setup the player picks the main one (PR-SETUP-1.4), and
  nothing is added before setup is over.
- **PR-GAME-1.2** Only files that an emulator of that system can open are games.
- **PR-GAME-1.3** The folder says which system a game is for; in a folder that does not, the
  file's ending does, when only one system has it.
- **PR-GAME-1.4** Every new game goes into the main games folder, the one the player picked
  in setup or made there: a download from any page, and a game the helper brings over Wi-Fi.
  In it the console's folder is used, however its name is written, and one is made when it
  is missing. No new game goes into another games folder.
- **PR-GAME-1.5** No front end is asked for or treated differently.
- **PR-GAME-1.6** Nothing in a games folder the app found is moved or changed.
- **PR-GAME-1.7** The same file in two folders is one game in the lists.
- **PR-GAME-1.8** A console's games stand with an emulator that is synced. One that is not
  (PR-FIND-4.2) owns no games and takes none away from another.
- **PR-GAME-1.9** In setup a folder picked too high or too deep is put right: the games folder
  inside it is taken, or the folder above that of a single console. When there are several
  inside it, the player picks among them.
- **PR-GAME-1.11** When another folder is picked in the first setup while games come down, those
  on their way begin anew in the new folder, and no part of them is left in the old one.
- **PR-GAME-1.12** A game in another games folder is recognized and played where it lies.
  While the server has it its save syncs. One the server lacks is missing on the server like
  any other, and the helper can add it from there over Wi-Fi.

#### PR-GAME-2 A game of several files is one game
**Requirement.** A game of several files is listed, sent, fetched and removed as one
game.

**Description.** A playlist with its discs, or a disc sheet with its tracks, appears
once and stays whole.

**Details.**
- **PR-GAME-2.1** A playlist with its discs, or a disc sheet with its tracks, is listed,
  sent, fetched and removed as one game.
- **PR-GAME-2.2** Discs that no playlist names are separate games.

#### PR-GAME-3 The app does not upload games
**Requirement.** The app uploads no game to the server, and ties a game on the
device to the server's by what is in its file.

**Description.** The server is filled from a PC, and a game here syncs its save once
the server has the same file. A game the server lacks is shown as missing and is not
looked after, since the server keeps a save only under a game it has.

**Details.**
- **PR-GAME-3.1** The server is filled from a PC (PR-SETUP-3).
- **PR-GAME-3.2** A game on the device is known as the server's by what is in its file: once
  the server has the same file, the game here is tied to it and its save syncs, with nothing
  downloaded and nothing asked.
- **PR-GAME-3.3** A game the server lacks is not looked after at all: RomM keeps a save only
  under a game it has, so there is nothing the app can do for it. Its saves are not synced,
  not listed and not kept in versions, and the game cannot be deleted from the app. It stays
  on the device exactly as it is. That it is missing is said on the game, and by Disko while
  it is played (PR-DISKO-1.4).
- **PR-GAME-3.4** The moment the server is found to have the game, it is looked after like
  any other: its save syncs, and its history begins then.
- **PR-GAME-3.5** No game is downloaded or moved unless the player asked for it.
- **PR-GAME-3.6** A game goes from a handheld to the server over Wi-Fi or by cable, copied by
  PixelRelay Helper on a PC once the player has pressed Upload there (PR-PROJECT-2), or by the
  player's own copy to the server.
- **PR-GAME-3.7** The app uploads no game to the server: a game leaves the handheld only for
  the helper, and only after Upload was pressed there.

#### PR-GAME-4 A download that was started is finished
**Requirement.** Downloads wait in a queue that survives a lost connection, a closed
app and a restart, and go on from where they stopped.

**Description.** The user starts a download once and the game arrives. A download
that failed says why and is not tried again unasked.

**Details.**
- **PR-GAME-4.1** Downloads wait in a queue that survives a lost connection, a closed app
  and a restart, and go on from where they stopped.
- **PR-GAME-4.2** Each can be canceled for good on its own.
- **PR-GAME-4.3** One that failed stays, says why in plain words, and is tried again when
  the user asks for it, not by itself at every look.
- **PR-GAME-4.4** A game for a card that is out keeps its place, and one that is asked for
  meanwhile waits for the card as well.
- **PR-GAME-4.5** A file that arrives is compared with the server's before it is put in
  place.
- **PR-GAME-4.6** Pause holds them all.

#### PR-GAME-5 Games are moved on purpose in one place
**Requirement.** A game is downloaded inside an emulator's page, under its tab On
server, or brought over with its whole console on the game library page, and a game's
picture is the cover the server has for it.

**Description.** The user finds the games to fetch with the emulator that opens them,
or takes a whole console at once, and sees the room left on the device.

**Details.**
- **PR-GAME-5.1** The games the server has for an emulator that are not on this device are
  listed, each to be downloaded, with the room left on the device. Search inside an emulator
  looks through that emulator's games, played games first; search on the home page finds the
  same for every emulator. A game found there that is only on the server leads to it under On
  server, where it is downloaded.
- **PR-GAME-5.2** A game's picture is the cover the server has for it, and no other: the app
  looks for artwork nowhere else. A game the server has no cover for shows the app's own
  picture of its console.
- **PR-GAME-5.3** Whole consoles are brought to the device on the game library page, in
  setup and from Settings afterward (PR-SETUP-3): downloaded in the app, or copied over
  Wi-Fi or by cable by PixelRelay Helper on a PC. Single games are downloaded on an
  emulator's page.
- **PR-GAME-5.4** A tick on a game is there as long as it is seen: it goes, with its card, when
  the player leaves the tab, the grid, Search or the emulator. In the list nothing is ticked.

#### PR-GAME-6 A game is deleted only when the server holds the same one
**Requirement.** The app deletes a game from the device's storage only after checking
that the server holds the same contents.

**Description.** The user can make room without losing a game that the server does
not have. Its save stays, and nothing on the server is touched.

**Details.**
- **PR-GAME-6.1** A game can be deleted from the device's storage to make room.
- **PR-GAME-6.2** The app asks, checks that the server holds the same contents, and
  otherwise leaves the game and says why.
- **PR-GAME-6.3** Its save stays.
- **PR-GAME-6.4** Nothing on the server is touched.
- **PR-GAME-6.5** Afterward the game stands among the server's games alone, whatever save it
  left: it is neither among the games on the device nor among those played. It can be
  downloaded again, and its save is back with it.

### Disko

#### PR-DISKO-1 Disko is the save's status light
**Requirement.** While an emulator is on the screen, Disko is at its edge and shows
how the save of the game being played stands, and that he is at work on it.

**Description.** The player sees how the save stands without leaving the game. Disko
never opens his words by himself, and what he has to tell is kept until he is
pressed.

**Details.**
- **PR-DISKO-1.1** While an emulator is on the screen, Disko is at its edge and shows how
  the save of the game being played stands: safe, found, on its way, waiting, or
  needs you. A save that was just made and is not on the server yet, because the server is
  out of reach or the sending failed, has a mark on him until it is there. With no save
  waiting, a server out of reach shows nothing on him.
- **PR-DISKO-1.2** He changes; he does not pop up.
- **PR-DISKO-1.3** He has one button to sync by hand: this game only while a game is played,
  the whole emulator otherwise. It can be pressed at any moment, also while a game runs, and
  the press is answered at once.
- **PR-DISKO-1.4** When the game being played cannot be synced, because it is missing on the
  server, is not supported (PR-FIND-8), is in a folder the user took out, or is not
  recognized, he says so: a mark on him
  shows it without a tap, and pressed he says which it is. He does not open by himself for
  it. Once the game can be synced he speaks of its save as usual.
- **PR-DISKO-1.5** A newer save that arrives after an emulator was opened is never put in
  place by restarting the emulator unasked: he says so and offers to restart the emulator,
  and the user decides. Wherever a press closes an emulator, in the app or at Disko, that is
  said beside it before it is pressed. Where the app cannot restart it, before Unlock, it says
  to close the emulator instead, and has no button.
- **PR-DISKO-1.6** He never opens his words by himself and never comes up over anything but
  an emulator: what he has to tell is kept until he is pressed, and a small mark on him says
  that there is something.
- **PR-DISKO-1.7** In a game he speaks of that game alone: never of another game's save. He
  names it and says how its save stands before any save is made, whichever way the game was
  started: from the emulator's list, by any front end, or from a folder the app was not told
  of. That holds also when the emulator is handed the game on one screen and plays it on
  another, and after Android ended the app in the middle of the game and started it again:
  then he is back by himself, within seconds with that game and with a newer save that waits
  for it, however long the games and the saves take to be read. Another game's newer save is
  never said in its place. What
  names the game is what was seen of it, never a guess, and a game that was closed is not
  named any more, also in an emulator that shows its menu on the game's own screen where it
  notes that. He is never silent: when he cannot tell which game is played, he says that. The
  emulator's saves are listed only while no game is played in it.
- **PR-DISKO-1.8** He can be moved, pushed aside or turned off; syncing goes on. The user
  chooses his side, whether he starts as himself or as the strip at the edge, his size and
  how see-through he is. That a save needs the user is always shown.
- **PR-DISKO-1.9** From the moment a save is found until it is synced he shows that he is at
  work, without being pressed: that the save was found, that it is on its way, that it is
  there. He shows it also when he is pushed to the edge, and from the moment the player has
  chosen between two saves (PR-SAFE-2.5) or pressed "Restart" until it is over. A save that
  was written anew without a change is not a save found.
- **PR-DISKO-1.10** What he lists at an emulator's menu is whole on every screen, with nothing
  to scroll. Every bubble of his is whole wherever he stands, between Android's bars where they
  are on the screen.
- **PR-DISKO-1.11** Pushed to the edge, he stands clear of the middle of it, where many
  handhelds have a menu of their own, and any touch on him brings him out. That menu and
  Android's own gestures are left alone.
- **PR-DISKO-1.12** After an emulator is left he goes within a few seconds. With a save on
  its way he stays until it is there and said, but not for ever when the server does not
  answer. From the moment it is left he speaks of nothing but what he spoke of, and of that
  save.
- **PR-DISKO-1.13** He names the game within seconds of its start, wherever its saves lie.
  Until then, where a game is known to run, he says "Checking". That he cannot tell which
  game is played he says only once it has been on the screen for about ten seconds and
  nothing has named it.
- **PR-DISKO-1.14** That there is no save, of a game or of an emulator, he says only where it is
  known. Where the server is out of reach, sync is paused or off, or it is not known yet where
  the emulator saves, he says "Not synced" with that reason.

#### PR-DISKO-2 Nothing else is put over other apps
**Requirement.** Outside an emulator, the app shows only notifications and puts
nothing else over other apps.

**Description.** The app does not come up over anything else on the device. What
needs the user still reaches them, as a notification.

**Details.**
- **PR-DISKO-2.1** Outside an emulator, the app shows only notifications: one silent line
  that names the last save that moved, a save that needs a decision, and once for each
  emulator that it now syncs; and that Android gives the app no files, for as long as that is
  so.
- **PR-DISKO-2.2** Where Disko may not appear over an emulator, what needs the user is a
  notification.

**Exceptions.**
- **PR-DISKO-2.3** Disko stays for a moment after an emulator is left (PR-DISKO-1.12).

#### PR-DISKO-3 Inside the app he helps, and is not needed
**Requirement.** Disko is in the same corner of every page, and every page is
understood without him.

**Description.** A user who does not look at Disko misses nothing, since the page
itself says how things stand.

**Details.**
- **PR-DISKO-3.1** He is in the same corner of every page, and says nothing there. A press
  on him does nothing and moves nothing.
- **PR-DISKO-3.2** Every page is understood without him: how things stand is said by the
  page itself, where the eye is.

### Screens

#### PR-SCREEN-1 A newcomer understands every page
**Requirement.** Every page is understood by someone who was told nothing.

**Description.** A newcomer is not left to guess what a button or a number means.
Nothing is shown that does nothing or offers one answer only.

**Details.**
- **PR-SCREEN-1.1** A page is read by someone who was told nothing.
- **PR-SCREEN-1.2** A button does what its words say; a number beside a word is the number
  of things behind it.
- **PR-SCREEN-1.3** A button that does nothing, or a choice with one answer, is not shown.
- **PR-SCREEN-1.4** What the app cannot do for a save is said where the user meets it.

#### PR-SCREEN-2 Every page says the same, and it is so now
**Requirement.** All pages work from the same facts at the same moment, and a page
says only what is known now.

**Description.** The user never finds two pages that disagree, or a page that changes
although nothing has happened. How things stand is always one of four things.

**Details.**
- **PR-SCREEN-2.1** All pages work from the same facts at the same moment.
- **PR-SCREEN-2.2** What is not known yet is not said.
- **PR-SCREEN-2.3** A save or a state that arrived is as old as when it was made.
- **PR-SCREEN-2.4** A game's page finds what changed on the device and the server as it
  opens.
- **PR-SCREEN-2.5** Work that the user started, and work on a page that has nothing to show
  yet, is shown while it goes on. A look in the background changes only what has another
  result (PR-SYNC-5.4).
- **PR-SCREEN-2.6** A page does not move on, swap or jump by itself: when what the player
  waited for has happened, one line changes and a button lights up, and the player presses
  it.
- **PR-SCREEN-2.7** No page shows a time the app cannot know.
- **PR-SCREEN-2.8** How things stand is one of four things and no other: saves are being
  checked (PR-SYNC-5.4); a save is moving, by game; synced; or the one reason the app cannot
  go on, with one button when there is something to press. A part of Settings that has that
  button on a row of its own does not say it a second time.
- **PR-SCREEN-2.9** What is true of a game only, such as that the server does not have it,
  is said of that game alone: on the game, and by Disko while it is played (PR-DISKO-1.4).
- **PR-SCREEN-2.10** Every page loads in one way: what is known is shown at once, what is
  still being read says that it is being read, and that there is nothing is said only once
  it is known. When the server cannot be asked, that is said instead.
- **PR-SCREEN-2.11** What the app did is kept by the game and the emulator it was about, and
  never told by a name alone. What does not say which it was about is not shown, and each
  entry leads to what it is about, unless its emulator is not installed (PR-MATCH-5).

#### PR-SCREEN-3 One mark says how a save stands
**Requirement.** A game and an emulator carry the same mark, which says how a save
stands.

**Description.** The user reads how a save stands from one mark, in the same way on a
game and on an emulator. A game's card also says where the game is.

**Details.**
- **PR-SCREEN-3.1** A game and an emulator carry the same mark: synced, on its way, not on
  the server, needs you. An emulator that is not installed (PR-MATCH-5) and a game that is not
  supported (PR-FIND-8) carry none of these, and say what they are.
- **PR-SCREEN-3.2** Marks differ by shape and by color.
- **PR-SCREEN-3.3** An emulator carries what matters most of its games and their save states:
  first what needs the user, then what is on its way, then what is not synced.
- **PR-SCREEN-3.4** What the user can do nothing about is never shown as something to do.
- **PR-SCREEN-3.5** On an emulator's card and on a game's page the mark stands with its
  words, such as "Synced". Everywhere else the mark is not repeated in words, and in a list
  with the game beside it the mark is on the game's row only.
- **PR-SCREEN-3.6** A game's card also says where it is: the storage (a card that can be
  taken out, or the device itself). Two games of one name in one list are told apart wherever
  the name stands: by the folder each is in, or, in one folder, by the part of the file's
  name that differs.
- **PR-SCREEN-3.7** A game's details say where the game, its saves and its save states are:
  the storage, and every folder on the way. When one of them is moved, the open page says
  the place it moved to.
- **PR-SCREEN-3.8** A save is said in one way everywhere: whether it is a save or a save state
  and when it was made, then the device it came from, where that is known, and its size. Where
  it is not known, nothing else stands in its place. The time beside "Synced" is that of the
  save in use, also after an earlier one was put back. Last stands the name
  its file has on this device, where that is known, and never the one it has on another. A save
  on a PlayStation 2 memory card has no file of its own: only its game's page names
  one, that of the card.

#### PR-SCREEN-4 Plain words, few of them
**Requirement.** Text in the app is formal, short and clear, and each word means one
thing everywhere.

**Description.** The user reads little and is not misled by a word that changes its
meaning. What cannot be undone is said before it is done.

**Details.**
- **PR-SCREEN-4.1** Text is formal, short and clear; Disko alone is informal.
- **PR-SCREEN-4.2** A label is a name, a button is at most two words, and each word means
  one thing everywhere: games are downloaded, only saves sync, an earlier save is restored.
- **PR-SCREEN-4.3** What cannot be undone is said before it is done.
- **PR-SCREEN-4.4** An error is in the app's own words; the system's words go to the log.
- **PR-SCREEN-4.5** Text on a screen is a label. A title is a name or a state, in two to
  four words. A line is a label, a value or a short instruction, and its parts are divided
  by " · ". There are no full sentences, no "you", "your" or "it", and no question but one
  that asks to confirm and the helper's "Where are your games?". What a line has to explain
  stays: what it is, why, and what comes next. This holds for the app and for PixelRelay
  Helper. "Your" is said only where the player says where the games or the handheld are, and
  in "your PC" where the player goes on there.
- **PR-SCREEN-4.6** Only Disko talks, in sentences of his own, and nothing that is needed is
  said by him alone.

#### PR-SCREEN-5 Every page has the same frame
**Requirement.** Every page has one frame that never moves: a slim bar on top, which is
fixed, and the content below it, with nothing fixed at the bottom.

**Description.** The user finds everything in the same place on every page. What
there is to show comes up in one card at the foot of the page and moves nothing.

**Details.**
- **PR-SCREEN-5.1** One frame on every page, and it never moves. The content ends below the
  bar: nothing is drawn under it, and nothing in it is cut or overlapped. Every part of a
  page keeps its place, whatever game is shown. Each page is alone on the screen: of a page
  that is not shown nothing is seen or pressed, however far it reaches.
- **PR-SCREEN-5.2** A game that several emulators open is in each of them; a game that no
  installed emulator opens is not shown.
- **PR-SCREEN-5.3** A game's page is one emulator's, the one it was opened from: another
  emulator's save of the same game is on that emulator's page.
- **PR-SCREEN-5.4** Home opens as the carousel, and an emulator opens as the list with the
  game beside it. The view the player chose is kept.
- **PR-SCREEN-5.5** From a game the player gets to the same game in another emulator that has
  a save of it, in the same view, with that game marked there, and back.
- **PR-SCREEN-5.6** Help is a part of Settings, one press from its first page. It holds the
  questions with their answers, which open in the browser, and the logs with Share. What
  cannot be opened or made says so on its own row.
- **PR-SCREEN-5.7** Nothing on a page moves under the hand. Home stands with its first cards
  as it stays, "Last played" among them, and the highlight stays on the thing it is on when
  something arrives above it.
- **PR-SCREEN-5.8** Back carries the name of a page only where it leads to that page. Else it
  is the arrow alone, and whose game or folder a page is about stands at the right of the bar.

#### PR-SCREEN-6 One look
**Requirement.** Every page has the same look, the same card for a game and an
emulator, and one scale worked out from the screen.

**Description.** The app looks the same throughout and fits a square and a wide
screen.

**Details.**
- **PR-SCREEN-6.1** Every page has the same look, the same card for a game and an emulator,
  and one scale worked out from the screen. It fits a square and a wide screen.
- **PR-SCREEN-6.2** The look is clean and rounded, in a light and a dark theme: the
  handheld's own typeface for all text, rounded cards with a soft shadow (in the dark theme
  dark gray and without one), and logos and covers on softly tinted plates. One accent
  color, the player's choice, marks the chosen tab, the highlight and the main button, and
  glows softly from the top edge of every page. Pixel graphics are kept for Disko, the
  app's name, the app's own small pictures and the corners of the highlight. The highlight
  is one flat outline in the accent color with a thin tint inside it, the same everywhere.
- **PR-SCREEN-6.3** The app is laid out for a handheld held sideways.

#### PR-SCREEN-7 A controller is enough
**Requirement.** Everything in the app can be reached and pressed with a controller
alone.

**Description.** A player does not need to touch the screen inside the app. A button
does the same thing on every page, and what the controller is on is always marked.

**Details.**
- **PR-SCREEN-7.1** Everything in the app can be reached and pressed with a controller alone,
  and what it is on is always marked. The highlight moves among the things of the page, and
  never into the bar or onto what belongs to it under the bar. On one page it glides from one
  thing to the next, and a press on the way sends it on from where it is. It passes over
  things that cannot be stood on, however many there are, to the next that can. Up and down in
  a grid move it at the press and keep to the column, however fast they are pressed. While a
  direction is held it is seen all the time, and in that column on the way as well. When another page, tab or section comes, it is on
  its thing from the start.
- **PR-SCREEN-7.2** A button does the same thing on every page, and Y does what the page has
  for finding something in its list: Search where games are listed, Filter on Activity.
  Everything in the bar has a button of its own, shows its letter on itself and can be
  tapped; there is no strip of hints. A letter stands on a control only where its button
  presses it from anywhere on the page, in setup as everywhere. What the highlight is on is
  pressed with A, and no letter says so.
- **PR-SCREEN-7.3** A page that is come back to is as it was left.

**Exceptions.**
- **PR-SCREEN-7.4** Disko over an emulator is opened, answered and closed by touch, since
  the game has every button there (PR-DISKO-1).

### The project

#### PR-PROJECT-1 Private things stay private
**Requirement.** No serial number, email address, Windows user name, token or key is
ever published.

**Description.** Private details do not leave through the repository, the built app
or a log that is shared. The README names what the app connects to. What the app keeps
about the way of a save stays on the device until the user shares it, and then shows how
far each save came.

**Details.**
- **PR-PROJECT-1.1** No serial number, email address, Windows user name, token or key is
  ever published: not in the repository, not in the built app, not in a log that is shared.
- **PR-PROJECT-1.2** The app connects to the user's server, to the public list of emulators,
  and to the project's page, for PixelRelay Helper and for a newer version of itself
  (PR-PROJECT-4); the README says so. The page of questions (PR-SCREEN-5.6) is opened by the
  browser when the user presses Open: the app itself fetches nothing from it.
- **PR-PROJECT-1.3** On the network PixelRelay Helper talks only to the handheld and to the
  player's server, at home, and to the sources of Docker and RomM while it sets up a server. It
  sends nothing about the player or the PC to anybody.
- **PR-PROJECT-1.4** The very files that are published are opened and searched before they
  are: for private data, for the name and the folders of the computer they were built on, and
  for anything that belongs to development. A debug or test build is never published, and the
  developer tools are in a development build only.
- **PR-PROJECT-1.5** The app always keeps the way of each save on the device: each step from
  noticed to confirmed by the server, from received to put in place, or the reason it stopped.
  Each step is written down at the moment it happens.
  It goes back several days within a fixed size, and the oldest goes first. The last step of a
  save whose way is not over stays known all the same. There is nothing to switch on.
- **PR-PROJECT-1.6** A report that is shared begins with a summary, and with the saves whose
  last step was not an arrival, each with its game, its emulator, that step and the reason. It
  says what happened and judges nothing.
- **PR-PROJECT-1.7** Routine lines, such as those on game files that were read, never push out
  the way of a save, an error or a crash, and together they cover an evening of play. A line
  that cannot be written stops no sync.
- **PR-PROJECT-1.8** Nothing of it leaves the device before the user presses Share
  beside the logs in Help (PR-SCREEN-5.6). The server's address, also that of a server
  connected earlier, the sign-in and whatever identifies the device are taken out. The names
  of games and saves stay.

#### PR-PROJECT-2 PixelRelay Helper puts every game in its right folder
**Requirement.** PixelRelay Helper brings games from a PC, a drive or the network to the
server, and between a handheld and the server, each into the folder of its console, told by
what is in the file and never by the rest of its name.

**Description.** Games reach the server and the handheld in the right folders without a
guess. Nothing is replaced anywhere, and nothing is deleted but the games the player chose to
move, once the server has them whole.

**Details.**
- **PR-PROJECT-2.1** The console of a game is told by what is in the file; where that says
  nothing, by an ending that only one console has; never by the rest of the name.
- **PR-PROJECT-2.2** What it cannot tell, it asks once for each folder or leaves. About a
  handheld's files it asks nothing: what cannot be told there is counted among the files that
  are not included.
- **PR-PROJECT-2.3** It shows what it found, by console, before it copies anything, how many
  folders need an answer, and how many files are not included, each with its one reason.
- **PR-PROJECT-2.4** A game RomM has already is known by its files, whatever its name;
  another game whose name is taken there is left for the user to rename.
- **PR-PROJECT-2.5** Games for the server are copied or moved, as the player chooses. A copy
  leaves what is in a folder of the player's own as it is. Between a handheld and the server
  games are always copied. Nothing is renamed or replaced, on the PC, on the server or on a
  handheld, and nothing is deleted but the games of a move (PR-PROJECT-2.23).
- **PR-PROJECT-2.6** Before it copies it says how many games it will copy. A game that is
  there already is passed over, is not among the files that are not included, and is counted.
  When every game is there already, it says so.
- **PR-PROJECT-2.7** PixelRelay Helper is a small program with one window and three things to
  do: "Set up server" and "Connect server" (PR-SETUP-4), and "Transfer games". It is opened,
  used and closed. It keeps nothing but what setting up the server needs to go on later, and
  the connected server's address and games folder.
- **PR-PROJECT-2.8** "Transfer games" has three ways. "Add to server" brings games from a folder
  on this PC, from the network or from a USB drive. The player first says which of the three,
  and each names what it takes: a folder, a shared folder, or a drive that is connected. A handheld is no source there. "Sync with handheld" compares a handheld with
  the server, and the player uploads what the server lacks or downloads what the handheld
  lacks, one way at a time. Games reach a handheld from the server alone. "Organize game
  folders" sorts the games of such a folder by console into a folder or drive the player
  chooses, which is not the server: they go below "roms" in it as in a RomM library, by Copy
  or Move as for the server, and the server's own games are neither searched nor moved by it.
  All three are offered where a server is set up or connected: without one the page leads to
  setting one up or connecting one.
- **PR-PROJECT-2.9** A handheld is reached by cable, with or without PixelRelay on it. Where
  the server runs on this PC, it is also reached over Wi-Fi while "Use helper" is open in the
  app: the app says which games the handheld has and lacks and how much room it has, and puts
  each game that comes into its console's folder in the main games folder itself, so no folder is
  asked for. With a
  server on another device games go by cable, and the page says so. The search over Wi-Fi
  begins as the player chooses Wi-Fi, and not before. When the handheld goes away, the helper
  says so and where to press in the app.
- **PR-PROJECT-2.10** No game is copied or moved before the player has pressed the button that
  names it: "Copy", "Move", "Upload" or "Download". "Upload" and "Download" are also the
  permission for the handheld the player picked, and for no other.
- **PR-PROJECT-2.11** On the server each game goes into its console's folder in either of RomM's
  two folder layouts, and on a handheld into the folder for that console. A folder that is
  there is used under any of the console's names. Where there is none, a new one is made when
  the console's first game is copied: with RomM's name for the console on the server, and on a
  handheld with the name the app gives such a folder. A save is never touched.
- **PR-PROJECT-2.12** RomM shows games that were brought to the server after a scan. The app
  asks the server for it when "Set up game library" is opened, and the helper asks the player
  for none. After a copy from the PC and after a way with a handheld the main button is
  "Done", which leads back to the start page (PR-PROJECT-2.26). The saves of those games then
  start to sync (PR-GAME-3.4).
- **PR-PROJECT-2.13** Before it copies, it checks the room where the games go. Where there is
  not enough it says so, with the free room and the size of the games, and copies nothing. It
  is said of what the player has picked, or of the one way that does not fit.
- **PR-PROJECT-2.14** Files that belong together stay together: the discs of a game with their
  list, and a game with its updates and add-ons.
- **PR-PROJECT-2.15** When it is stopped, the cable is pulled out or a folder is gone, the
  games that arrived whole stay, none is left half written under its own name, and the next
  run goes on with what is left. A handheld that has left the Wi-Fi is noticed within seconds,
  and one that is only slow is kept.
- **PR-PROJECT-2.16** By cable a handheld is reached in Android's "File transfer" mode, with
  no developer setting. The player first chooses the way, cable or Wi-Fi, and from then on the
  page is about that way alone. While no handheld is there it says what to do on the handheld.
  Then it lists the handhelds that are there, and the player picks one, also when there is
  only one. More can be connected at any time. By cable it offers the games folder it found, and the player selects it or another. For a handheld with none it says
  which new folder it would make, and where.
- **PR-PROJECT-2.17** It is used with the mouse and the keyboard, and everything in it can be
  done with the keyboard alone. Enter never moves games. It answers to no controller.
- **PR-PROJECT-2.18** For a download the player chooses whole consoles. Nothing is chosen to
  start with, and how many games and how much that is stands there before anything is copied.
- **PR-PROJECT-2.19** The server is an address and a games folder, wherever it runs. The
  helper finds the one it set up on this PC, remembers the one that was connected
  (PR-SETUP-4.20), and always shows which server the games go to. With both there it takes the
  one that was used last, and before that the connected one. A folder that is not there,
  or that is no RomM library, is said, and nothing is copied.
- **PR-PROJECT-2.20** A game that cannot be copied does not end the run. The others are copied,
  and at the end it says how many were, and of each that was not the one reason. With a
  handheld the page goes back to what is missing where, and what was not copied is counted
  there again, over Wi-Fi as well. The reasons are kept until the next run, also while the
  handheld calls again. Only a run that was broken off is called stopped.
- **PR-PROJECT-2.21** What the helper finds by itself, such as a drive or a handheld, fills a
  list. It opens no page, makes no choice and starts nothing. It says "Searching" only while
  something is searched for that is not there yet.
- **PR-PROJECT-2.22** Every text in the helper says only what it has measured itself, or
  what stays true when Docker, RomM or Windows change. It names no size, time or price of
  theirs. A page says each thing once: its heading is not said again under it, and a mark or
  an icon stands for what it can show.
- **PR-PROJECT-2.23** A move loses no game. A game is deleted in its old place only after its
  copy on the server was read again and is the same, and a game of several files only when
  that holds for each of them. Before it begins the helper asks once, and says that the games
  are deleted and that saves and other files remain. What was not copied, what the server had
  already and what cannot be compared stays, and is said. Wherever a move is broken off, every
  game is whole in at least one of the two places.
- **PR-PROJECT-2.24** Moving is offered only where the games and the server's folder are both
  on drives of this PC, a connected USB drive among them, and not for a folder that Windows
  keeps in OneDrive. Everywhere else there is only the copy. On one and the same drive a move
  needs room for the largest game only.
- **PR-PROJECT-2.25** A handheld and the server are compared before anything goes: how many
  games are missing on the server, how many are missing on the handheld, and how many are on
  both. A game counts once, by its contents, whichever way it goes. What cannot go is counted
  as well, with its reason, and no number says more than was looked at. A game of several
  files that the server lacks is counted as missing there over Wi-Fi too, beside those that can
  go, with "Use cable", and nowhere a second time. Nothing is called complete while a game is
  missing. After each way the numbers stand there
  anew.
- **PR-PROJECT-2.26** Each of the three things ends on a page of its own, and "Done" there
  leads back to the start page. No end page leads into another of the three. On the start
  page a tick says what is done: at "Set up server" while a server on this PC is ready for
  the handhelds it is meant for, and at "Connect server" while a connected server answers.
  "Transfer games" has none, since games can always be transferred again.

#### PR-PROJECT-3 What is promised was tested
**Requirement.** The README and the app promise only what was seen to work, by
emulator and kind of game file.

**Description.** A user can rely on what is promised. A version is released only when
every test and named check passed on that exact build.

**Details.**
- **PR-PROJECT-3.1** The README and the app promise only what was seen to work, by emulator
  and kind of game file.
- **PR-PROJECT-3.2** New versions of RomM are tried with the settings PixelRelay Helper
  writes before users meet them. The project is told of it by itself, both when a
  new version does not work and when one can be taken.
- **PR-PROJECT-3.3** Every requirement here has a test. Whatever has one definite expected
  result is tested by automation: what a page shows, where a press or a controller button
  leads, the layout at each supported screen size, and how smoothly the pages move. A measured
  movement counts only when it ended on the page and the thing it had to. A check by a person
  is kept for what needs a person's judgment or a hand on the device.
- **PR-PROJECT-3.4** A version passes three gates, in this order, on that exact build before
  it is released. First, every automated test passes. Second, every page and every move
  between pages is looked at on a handheld by a reviewer who did not build it: against the
  guide, as a newcomer meets it, and for missing steps and poor design. Third, a person's
  final test.

#### PR-PROJECT-4 The app keeps itself up to date
**Requirement.** The app finds a newer version of itself, says so, and installs it when the
user presses Update.

**Description.** The user does not have to look for new versions. Nothing is installed that is
not the project's own, and nothing in the app is lost by it.

**Details.**
- **PR-PROJECT-4.1** The app asks the project's page for the newest released version at most
  once a day, when the app is looked at, and when About is opened: never while a game runs. It
  sends nothing about the device or the user. A version is newer by its number, and one that is
  still being tried is not offered.
- **PR-PROJECT-4.2** A newer version is offered in the app: on Home, after everything that
  needs the user and at most once a day, and in About. It is no notification, and Disko does
  not speak of it.
- **PR-PROJECT-4.3** Nothing is downloaded or installed before the user presses Update. The
  download can be canceled.
- **PR-PROJECT-4.4** Before a file is handed to Android it is checked: its size and its
  checksum are those the project's page names, it is this app, its version is higher, and it
  is signed by the one who signed the app that runs. A file that fails one of these is deleted
  and never installed.
- **PR-PROJECT-4.5** Where Android asks before it installs, the user answers there. The
  permission for it is asked for at the first press of Update, not in setup, and is no part of
  Permissions.
- **PR-PROJECT-4.6** A sync that is on its way ends first. After the update the app is back by
  itself, with everything it kept.
- **PR-PROJECT-4.7** With no answer from the project's page nothing is said. An update that
  failed says so with its one reason, and can be tried again unless the file is not genuine.

## 3. The emulators

Every requirement above holds for each of these, except where this table says
otherwise.

| Emulator | A save says its game by | Kinds of game file | Save states | Where it differs |
| --- | --- | --- | --- | --- |
| RetroArch | The game file's name on this device; for the PSP and GameCube cores, the game's code | Any; PSP .iso .chd .cso; GameCube .iso .gcm .rvz .wia | Yes, by core | One installed RetroArch is looked after. Folders set for one core or one game are not found. Arcade, Dreamcast and Wii games are not supported (PR-FIND-8) |
| ARMSX2 | The disc's code, on the memory card | .iso .chd .cso | Yes | Memory card rules (CARD). One PS2 emulator of a kind is looked after |
| NetherSX2 | The disc's code, on the memory card | .iso .chd | Yes | As ARMSX2 |
| PPSSPP | The game's code | .iso .chd .cso | Yes | A game may keep several save folders; together they are one save |
| Dolphin | The game's code | .iso .gcm .rvz .wia | Yes | GameCube only, one file for each save. Wii games are not supported (PR-FIND-8) |
| Azahar | The game's number | .3ds .cci | Yes | |
| melonDS | The game file's name on this device | Any | Yes, beside the save | |
| Gopher64 | The game's own full signature | .z64 .n64 .v64 | Yes | |
| PokeDaisy | The game file's name on this device | Any | Yes, for Game Boy, Advance and DS games | Plays other Game Boy, Advance and DS games than Pokémon too. May keep a folder for each game, which is followed. 3DS games are not supported (PR-FIND-8) |
| Peanuts Native | The game's number | .nup | It has none | The first user's saves |

Recognized versions of these (forks and builds under another name) are treated as
the emulator they come from.

Every other emulator the app recognizes is not synced (PR-FIND-4.2): it has no card, and its
saves are left alone. The README lists them. Play!, and Flycast outside RetroArch, are not
supported and not recognized.

## 4. Accepted limits

What the app does not do. The README names what a user has to know before setting up.
Where a line says **Not supported**, each such game says so in the app (PR-FIND-8). Of the
others the app cannot tell beforehand, and they have no save yet. The README gives the reason
for each.

- **Memory shared by all games**: Dreamcast in RetroArch, and Sega CD where RetroArch played
  the game with a core that keeps one memory for all (Genesis Plus GX): **Not supported**.
  Saturn in RetroArch where the core does the same (YabaSanshiro).
- **Cards the app does not read**: Dolphin's single memory card file, folder cards on PS2.
- **Arcade games in RetroArch, Wii games in RetroArch and Dolphin, 3DS games in PokeDaisy**:
  **Not supported**.
- **PS2 memory cards of the player's own**: a card under a name of the player's own that the
  emulator's settings do not name, or in an emulator whose settings cannot be read, and one
  card for each game.
- **PS2 and 3DS games in RetroArch**: not synced. Their cores are whole emulators. PS1
  games are synced.
- **Save states** over 128 MB are not sent. A state made by another version of an
  emulator may not open.
- **An older save state** opened after a newer save takes the game back; the app
  cannot stop that.
- **Files the app cannot read the game's code from**: the kinds missing from the table (.gcz and
  .ciso in Dolphin; .cia, .cxi, .zcci, .zcxi and .zcia in Azahar): **Not supported**. Encrypted Switch files
  need the console's keys, which the app does not carry.
- **App storage** needs Unlock, which uses Android's wireless debugging. After a restart
  of the device, the emulators behind it wait until Wi-Fi has been on once, and say so.
- **A game the server lacks** is not uploaded by the app. Its
  saves stay on the device until the game is added to the server from a PC.
- **Different copies of one game are different games** (PR-MATCH-1), so their saves do
  not meet.
