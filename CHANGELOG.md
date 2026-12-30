# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Releases are tagged
`vX.Y.Z`.

## [0.2.1]

### Changed: the look

- **Everything is larger.** Every page is laid out for a shorter screen, so words, cards
  and pictures grow together, on wide and on nearly square handhelds alike.
- **One clean look.** The handheld's own typeface, rounded cards, and plates tinted from
  the picture on them. Pixel type is kept for the app's name, and pixel pictures for
  Disko and the consoles.
- **An emulator's page opens as a list** with the game's details beside it, or as a grid.
  View switches between them, for every emulator at once.
- **A game's details say where everything is:** the game, its saves and its save states,
  each with its storage and every folder on the way. When one is moved, the page follows.
- **A game without a cover shows its console's picture** instead of an empty field.
- **Played is in the order you played,** the other two tabs are in the order of the names.
- **One B closes Search,** also while the keyboard is up.
- **Settings, an emulator's settings, the folder browser, Activity, setup and Unlock**
  are made of the same rows, buttons and switches. Minus, plus and the colors are large
  enough for a finger.

### Changed: a save is said in one way

- **What it is and when, then the device and the size,** such as "Save · Today, 6:50 AM" and
  "This device · 79 KB", on every page and at Disko. The file's name is on a game's page.
- **"Also in" leads to the game itself:** from a list to the other emulator's list, with that
  game in the middle and marked for a moment.
- **Two games of one name** in a list are told apart by their folders, or by what differs in
  their files' names.

### Added: an emulator that is not installed

- **Its card turns gray and says "Not installed".** The minus on its corner hides it. Nothing
  is deleted, here or on the server, and nothing else in the app leads to it.
- **Installed again, it is back by itself** with its history, and the saves it is missing come
  from the server, also when it was given another folder.
- **Its last save is not lost with it.** Where Android deletes the emulator's own storage, a save
  that had not reached the server goes up from the version the app kept.

### Changed: one status, and a calm one

- **One place decides how a save stands,** and every page, the bottom card, Disko and the
  notification show the same. "Synced" is said only when the server has that very save.
- **The status changes only when something has changed.** A look in the background and a short
  break of the connection are not shown.
- **A choice between two saves made without the server is kept** and carried out when it is back.
  An empty save of the server's can be chosen as well.
- **A choice is shown at once** as on its way, on every page and at Disko.
- **After "Restore" the highlight stays on the save that was restored.**
- **A PS2 memory card that cannot be read** is "Not synced". No other folder is asked for.
- **Saves of which it is not known whether they are the ones in use** are "Not synced" on Home and
  on the game too, as at Disko, until the next save in the game.
- **A folder you picked for one game in Peanuts Native before PixelRelay came** is found by the save in
  it. While its game is not known, no save it could concern is called synced.
- **Another folder picked inside PPSSPP or Azahar is followed at once,** before anything is saved
  there, and so is the way back.
- **A copy of PPSSPP's or Azahar's folder that you keep** is not taken for the one in use, and
  nothing is written in it. This needs Unlock.
- **A notification says when file access is off,** and leads to where it is allowed.
- **A save of which it is not known where it was made** names no device.

### Changed: a save from another device waits for no other emulator

- **Only the emulator it belongs to is looked at,** also when the other device's message was not
  heard and the save is found in the server's list.
- **What this device sends itself** starts no further look.

### Added: updates

- **PixelRelay finds a newer version of itself.** Home and About say so, and "Update"
  downloads and installs it. A file that is not the project's own is never installed.

### Added: Help, and the way of each save

- **Settings has Help:** questions and answers, which open in the browser, and the logs with
  Share. About has the version and the license.
- **The app always keeps the way of each save:** noticed, sent, confirmed by the server,
  received, put in place, or why it stopped. There is nothing to switch on, and it stays on the
  handheld until you press Share.
- **What you share begins with a summary** and with the saves whose last step was not an
  arrival.
- **The address of a server you were connected to earlier** is taken out of what you share, as
  that of the one you use now is.

### Added: "Not supported"

- **A game whose saves cannot be synced says "Not supported"** in its emulator's list, on its
  page and at Disko, and that its saves stay on this device. The README lists them in a table.

### Added: the game library, by console

- **"Set up game library" shows your games as consoles you can tick.** What your server
  has and this handheld lacks is one group, with the count and the size of each console
  against the room there is. What is missing on the server is the other.
- **"Download" brings the ticked consoles,** and they go on arriving while you finish
  setup. Unticking a console stops its games and no others.
- **With no server yet, the app fetches PixelRelay Helper** into the handheld's internal
  storage, to be copied to the PC. The app carries no copy of its own, and
  without internet it uses the one it fetched earlier.
- **A folder of games whose console is not known** is asked about in that step, and can
  be left as it is.
- **The same page opens from Settings,** under Games, to get more games later.

### Fixed: where a game is listed

- **A console's games stand with an emulator that is synced,** also when one that is not is
  installed beside it.
- **A deleted game is under "On server" alone,** also when it was played and has a save.
- **In the grid the highlight stays in its column** however fast up and down are pressed, and is
  seen all the time while one of them is held.

### Fixed: the right save in the right place

- **What you choose is what you get:** the save you were shown is the one that is kept, also after the
  game's file was renamed. One made since is never written over; you are asked again.
- **An earlier save is restored into the file the emulator reads,** also after a rename.
- **A renamed game opens with its save the first time,** also when it was renamed without a connection.
- **A save made in a folder where another one lay** no longer goes over the newer one: you are asked.
- **By touch only "Restore" restores.** The rest of the row scrolls.
- **Switching quickly between two emulators** no longer gives one the other's saves, and a folder that
  went to the wrong one goes back by itself.
- **A save that is there is never written over as a missing one.**
- **A PlayStation 2 memory card that is missing is made again with its own saves,** whatever the other
  slot holds.
- **A save state of another RetroArch core is never put over yours,** also where RetroArch
  does not sort its states by core. One that arrives lies where your RetroArch reads it.

### Fixed: a game's first save

- **The first real save of a game goes up without a question,** whatever the emulator made as the game
  was started for the first time. Only a game that was also started on another device without a
  connection can bring one question.
- **A file with nothing in it but its filling** is no save, and is not sent.

### Added: PixelRelay Helper, for the PC

- **One small Windows program for your server and your games:** "Set up server", "Connect
  server" and "Transfer games".
- **"Set up server" makes your own RomM server.** It lists the steps before it begins, each
  with its reason, and asks all it has to know first. After a restart it goes on where it
  was. A server or a Docker that is there already is used as it is.
- **"Connect server" uses a RomM server you have,** on a NAS or another PC: its address and its
  games folder, both checked before they are used.
- **When something is in the way it is said by its name,** with what you can do about it.
- **"Add to server" brings your games to the server,** from a folder, a drive or the network. It
  tells the console from what is in the file, and puts each game into the right folder.
- **Copy or move, as you choose.** A move deletes a game from its old folder only once its copy
  was compared and is the same. Nothing on the server is replaced, and no save is touched.
- **"Sync with handheld" shows what is missing where,** and you upload or download. A handheld is
  reached by cable, or over Wi-Fi with PixelRelay where the server runs on that PC.
- **It takes the place of the server setup file and the game organizer script.** One download
  for the PC does it all.

### Changed: "I need a server" and "Use helper"

- **"Use helper" has one page for every way games can go.** You choose the way and the consoles
  on the PC. The ticks in "Set up game library" are for the download.
- **The page says how it stands:** the helper sees this handheld, works with another one, copies,
  is complete, stopped, or could not copy some games. Setup goes on whenever you like.
- **"I need a server" says when the account is still missing** on the new server.
- **Short labels in place of sentences** on both pages and in PixelRelay Helper.

### Added: the bottom card

- **One card at the foot of a page says the one thing that needs you,** with one button
  at most: two saves to pick from, Restart for a newer save, Connect, Unlock, Choose,
  Download, Cancel or Retry. The most pressing matter is shown first.
- **A save that moves is shown by its game,** and the card says
  "Synced" for a moment when it has arrived.

### Added: notifications

- **A save that needs a decision is a notification,** with the game's name and what the
  matter is. A press opens the game's page.
- **An emulator that needs you is a notification** where Disko cannot be shown over it.

### Changed: one frame, three tabs

- **Every page has the same frame:** a slim bar of floating pieces on top, with Disko,
  the tabs Home, Activity and Settings, and the page's few controls. Nothing is fixed at
  the bottom.
- **One round mark** says how a save stands, the same on a game and on its emulator.
- **One highlight** marks what the controller is on, and glides from one thing to the
  next. A control that has a button of its own shows the button's letter.
- **One warning** comes up before something that cannot be undone, with Cancel first.

### Changed: Home

- **Home is the emulators.** One wide card, Last played, with the game's cover; then one
  upright card for each emulator with its logo, its name and its mark. A card keeps its
  place whatever its saves are doing.
- **A carousel or a grid,** switched with View. It opens as the carousel.
- **Search on Home** looks through the games of every emulator, played games first.

### Changed: an emulator's page

- **Three tabs: Played, On device and On server.** Games are downloaded under On server,
  one or several at once, with Search and View.
- **"Remove" is "Delete",** and asks first. The game goes only when the server holds the
  same contents; its save stays.
- **An emulator's settings are one page of rows:** Sync, Saves, Save states and Access. A
  folder row is found, waiting, or needs you, with one button: Unlock or Choose.
- **"Not synced" with Choose.** An emulator that was opened five times with no new save
  says "Not synced" on its card, on the bottom card and in its settings, and one press
  leads to the folder browser.
- **The folder browser** lists the places to start from and, inside a folder, what the
  app finds in each folder. The folder stood in is the bottom card, with Select.

### Changed: a game's page

- **One game in one emulator.** Its details are on top; below is one list of its saves and
  save states, the newest first, each with its time, device, size and file
  name.
- **The save in use says "In use";** an earlier one has Restore. A restore that cannot
  start because the game is running says "Game still open".
- **A game in several discs** says how many are here and has Download for the rest.

### Changed: a game the server lacks

- **It is not looked after at all.** It is shown gray with the badge "Missing on server"
  and has nothing to press. Its saves are not synced, not listed and not kept in
  versions, and the app cannot delete it. From the moment the server has the game, it is
  looked after like any other.
- **Its emulator's card says nothing of it.** Disko says that it is not on your server while
  it is played.

### Changed: Disko over an emulator

- **He is gray and see-through at rest,** with one small mark at most: turning when a save
  is found, an arrow while it moves, a check once it has arrived, gray for a game that
  cannot be synced, and red when something needs you. At the edge he is a see-through strip
  that shows the same.
- **One bubble, opened by a tap.** While a game is known it shows that game's save.
  Otherwise it shows up to three cards for the emulator: what needs you on top, then the
  saves synced last.
- **Sync is in the bubble:** for this game only while a game is played, for the whole
  emulator otherwise.
- **A choice is made in the bubble:** Restart for a newer save, or a tap on the save to
  keep.
- **He is opened, answered and closed by touch only.**
- **He names the game however it was started,** in the emulator or from a front end, before it
  has made a save. When he cannot tell which game it is, or its folder was taken out of the
  app, he says so, and never names another game's save.
- **He is back by himself** when Android ends the app in the middle of a game.
- **His list at an emulator's menu is whole on every screen,** with nothing to scroll.
- **He leaves five seconds after the emulator,** or once its save is synced, and speaks of
  nothing else in between.
- **At the edge he stands clear of the middle,** where many handhelds have a menu of their
  own, and any touch brings him out.
- **A page of his own in Settings:** shown or not, his side, how he starts, his size and how
  see-through he is.

### Changed: setup, and Unlock

- **Setup has six steps:** Welcome, Access, Server, Set up game library, Appearance and
  Your saves.
- **A page never moves on by itself.** When what you waited for has happened, a button
  lights up.
- **Setup remembers.** Going back and forward repeats no work, and setup opened again
  from Settings shows what is already known.
- **The last step starts nothing by itself.** It lists the emulators found, and the first
  sync begins with Sync.
- **"I need a server"** fetches PixelRelay Helper and waits until the new server is found on
  the network.
- **The Unlock page has four numbered steps,** each ticked as Android reports it, and
  says what Unlock is used for.

### Changed: Activity and Settings

- **Activity is rows, by day:** one row for each save uploaded, downloaded or restored,
  each game downloaded or deleted, each folder chosen, followed or added, and each problem. It
  is narrowed to Saves or Games, and keeps thirty days. A press on a row opens what it is
  about, and B leads back to it.
- **Games folders are found by themselves,** also those you did not name. Each is added once
  and said in Activity, one you remove stays removed, and nothing in it is changed. The same
  file in two folders is one game.
- **Settings has six parts:** Server, Emulators, Games, Appearance, Permissions and More.
  Permissions always lists all five, and "Use another" beside the server's address moves to
  another server.
- **Sign out forgets the server and leaves the app where it is.** It no longer goes back
  to setup. Sign out and Reset app each say first what goes and what stays.
- **The notification that is always there** names the last save that moved, by its game,
  with Pause or Resume.

### Removed

- **The Games page and the Queue page.** Games are downloaded and deleted inside an
  emulator's page, and a download is followed on the bottom card.
- **The section "Not on server".** A game the server lacks is marked on the game itself.
- **The status line, the list of latest moves and the Sync button on Home.**
- **"Lock" on the Unlock page.** Reset app forgets Unlock.
- **The QR code on the server step's code page.**
- **Developer tools** are no longer in the app users get. The logs stay, under Help.

### Fixed

- **A save put on a PS2 memory card is not undone** when the emulator had ended in the middle of
  a write before.
- **An emulator whose folder was changed is followed whole.** One save in the new folder is
  enough, and its save states go with it. The same holds for one that was installed again.
- **When Unlock was taken away in Android's settings,** the emulators behind it say so, and
  Unlock is offered again.
- **Setup goes on by itself** once a server that was not reached answers.
- **"Last played" is there from the start,** and nothing moves under your hand on Home and in
  Activity.
- **Down and up lead over any number of games** that are missing on the server.
- **The time beside "Synced"** is that of the save in use.
- **Disko speaks only of the open emulator's games.** He names a game also when it was started
  while the emulator was still reading its list, knows it again after Android ended the app, and
  does not name a game that was closed in RetroArch.

## [0.2.0] - 2026-12-27

### Added: the product specification (2026-12-27)

- **Requirements with IDs.** Every requirement is `PR-AREA-n`, and each of its lines has
  its own number, such as `PR-SETUP-2.1`. A requirement is a feature; what a screen shows
  is in the UXR guide.
- **The UX flow and the UXR guide,** in `docs/ux`: every screen as a drawing, every press
  and what it leads to, and the written statements for each page.
- **The Master Test Plan,** `docs/TEST-PLAN.md`, in place of the list of checks: test
  suites with an objective, precondition, steps and expected result, and test cases with
  IDs that name the requirement line they prove.

### Changed: words (2026-12-27)

- **American spelling** in the app, the documents and the code.
- **A save that waits for an answer** is said as "needs your decision" on the emulator's
  card and on the home line.

### Changed: a save follows you in seconds (2026-12-25)

- **Only the emulator that saved is looked at.** A save written, an emulator left or
  opened, and a save another device sent are each seen to for that emulator alone; the
  others are not gone through. The save that changed goes first.
- **Shorter waits.** A save is read one second after its emulator is left and two
  seconds after it is written while the emulator stays open. The app's own notice of
  the write counts as well as the file's time.
- **The other devices are told as the save goes up,** and which emulator's it is.
- **Save states travel as saves do.** They are looked at for that emulator alone, at the
  same time as its saves, and the other devices are told whose state went.
- **Restart is one press, and goes first.** The button for a newer save or save state is
  called Restart. It fetches for its emulator alone, ahead of any other look.

### Fixed: never backwards, never untrue (2026-12-25)

- **An older save state never goes over a newer one.** One found in a folder the
  emulator was pointed back to, or put back by hand, is known by what the slot held
  before. The newer one comes to it; the older is kept once.
- **A second screen does not end the game.** An app that comes up on a second screen
  while an emulator is still shown on the first has not taken its place.
- **Disko says nothing by himself.** He goes with the emulator. He says "Checking", not
  "Uploading", until something goes up, and does not call a game synced while a newer
  save state waits on the server. He gives no counts.
- **Setup's last step shows its work,** the emulator in hand and how far, and ends once,
  with a sentence. The home page opens as it will stay.
- **A switched saves folder is followed as the emulator is left.**
- **Covers are shown again.** A game's picture is the cover the server has for it.

### Fixed: whose a folder is (2026-12-25)

- **One decision, by evidence.** A folder is an emulator's when it is in that
  emulator's own app storage, named by its settings, given to it in Android's folder
  picker, or seen to be saved in. A folder of another emulator inside RetroArch's saves
  folder is no longer read as RetroArch's.
- **A save beside a game is not taken for another emulator's** while RetroArch keeps its
  saves beside the games.
- **A memory card save on the server is no longer listed as RetroArch's** on a game's page.

### Changed: setup (2026-12-25)

- **Setup ends on one page, Ready.** It counts the games on the server and on the
  handheld, and says for each emulator that its saves were found, that it starts at its
  first save, or that it needs Unlock. Nothing is shown there that cannot be settled
  there.
- **The games folder is asked for only when none is found,** and the step counter says
  how many steps there really are.
- **Access waits only for Files and Background,** and says what Android is about to
  ask. Unlock is offered where an emulator's saves are locked, with its two presses in
  Android's settings as two steps.
- **Games: Not on server stands apart** from Download and Remove, in gray, and the page
  opens on Download.

### Removed: uploading games from the handheld (2026-12-25)

- **The app no longer uploads games.** Games are added to the server on the PC. Upload,
  Later and the setting Upload played games are gone, and the app no longer asks the
  server for the right to add games.
- **A game already on the handheld is not downloaded again.** Once the server has the
  same file, the two are tied together and its save syncs.
- **A game the server lacks is listed in Games under Not on server.** Its saves stay on
  the handheld until the game is added on the PC, and are never called synced.

### Fixed: what is played while a sync is under way (2026-12-25)

- **A save made at the moment a newer one arrives is never written over.** The user is
  asked which one to keep, in every emulator. The same goes for save states.
- **What was played offline comes back** when its file goes missing, in place of the
  server's older save.
- **Only the games on the device count.** A save whose game is not here is not shown
  and not synced; its file is left alone.
- **PS2 cards:** versions kept on the device are in the history and can be restored,
  and more than 1000 PS2 games on the server are all seen.
- **Save states of two RetroArch cores** no longer replace each other on the server.

### Fixed: transfers (2026-12-25)

- **Connecting to another server** stops every transfer to the one before.
- **A game the server refuses** is said once, also after a restart, and is not sent
  again until you ask. The others in the queue wait.
- **While the server is away or refuses this device,** no emulator is called synced.
- **A game that was only opened** is not uploaded by itself.

### Changed: a game is known by what is in its file (2026-12-24)

- **A game and its save are matched by the file's contents, never by its name.** A
  renamed game keeps its save on every device. Two different files with the same name
  are two games, and their saves never mix.
- **A save waits until its game is known for certain.** For a disc image over 64 MB
  that is once the whole file has been read.
- **Another server gets every save and save state,** for every emulator, and nothing
  recorded for the old server is used there.
- **A downloaded game is compared with the server's** before it is put in place, and
  one that is still being copied to the device is not uploaded until it is complete.
- **Removing a game** compares the whole file with the server's first.

### Removed (2026-12-24)

- **Deleting saves.** The app cannot know every device that has a save, so it no
  longer offers to delete one. A save that is missing on a device is downloaded again.
- **Wii saves** are "Soon": they were not tested on a device.
- **Covers from a front end's own folders.**

### Fixed: saves on PS2 memory cards (2026-12-24)

- **They are protected like all others:** every version is kept, also while offline;
  an empty save never replaces a real one; a decision never replaces a newer save from
  another device; and one damaged save no longer stops the rest.
- **A card is replaced only when its emulator is known to be closed.** That needs
  Unlock or Usage access, and the emulator's card says so.

### Fixed: what the app says (2026-12-24)

- **An emulator is not called synced** when its folder cannot be reached, lost every
  save, or could not be read.
- **An emulator that needs Unlock says so,** in setup too, in place of "Save once to
  start".
- **Pause stops everything at once,** in the middle of a sync as well.
- **A failed upload stays in the queue with the reason,** and is tried again when you
  ask for it. Games on a card that is out keep their place.
- **Two saves made in the same second** are told apart, and the newest is used.

### Added: a game organizer for Windows (2026-12-24)

- **Puts the games on your PC into RomM's folders,** sorted or not. It shows a short
  summary before anything moves, never renames, replaces or deletes a game, and can
  undo the last run.
- **Checks every game first,** for each console: what to extract, rename or add is
  said before the move, and only games that pass every check are moved.

### Changed: what to do after the server is set up (2026-12-24)

- **The server helper ends with three steps:** the account, where RomM asks for
  your consoles, then the games, then the handheld. The README has the same.

### Fixed: games with a folder of their own (2026-12-24)

- **A game kept alone in a folder on the server is downloaded under its own file
  name.** Before, it took the folder's name and no emulator could open it, and a
  folder with a dot in its name was not shown.

### Fixed: saves that lost something (2026-12-24)

- **A save of several files that lost some of them is held** and the user is
  asked. Before, what was left was uploaded and replaced the whole save on other
  devices.
- **RetroArch saves kept beside the games follow RetroArch's sorting,** by core
  and by folder.
- **Going back to an earlier saves folder brings its saves up to date** without
  asking about them.
- **Two games of one name in different folders** each keep their own save.
- **A game's page stays open on its game** when the game is downloaded or removed.
- **Save history shows the name of the save itself** for 3DS and Nintendo 64.
- **Save history keeps the name of the device a save came from,** also when the
  server drops that device's copy.

### Changed: starting with an empty device (2026-12-23)

- **A device with no games yet can be filled from the server.** Setup offers a
  new games folder on the SD card or on internal storage, with the free space of
  each. Before, it was always made on internal storage.
- **Folders a front end made ahead are found while still empty.**
- **A downloaded game goes where games of its system already are,** whatever that
  folder is called: `gba`, `Game Boy Advance` and `Nintendo - Game Boy Advance`
  are the same system. A new one gets the short name in widest use, such as `gc`.

### Fixed: Search on Games (2026-12-23)

- **Search finds games that are only on the server,** and what it finds can be
  downloaded from there. Before, it only looked through games on the device.

### Removed: Flycast (2026-12-23)

- **Flycast is no longer listed or synced.** Its saves on the device and on the
  server are left as they are.

### Added: Peanuts Native (2026-12-23)

- **Saves of Peanuts Native sync,** each tied to its game by the number in the
  game's `.nup` file. The first user's saves are synced; those of a second user
  are left alone. Peanuts Native has no save states.

### Changed: a save is followed game by game (2026-12-23)

- **Each game's save is found where its emulator last saved it,** also when an
  emulator keeps some saves beside the games and some in a folder of its own.
- **PokeDaisy's saves are followed as `.sav` or `.srm`,** and a mix of the two.
- **"Synced" is shown only once the server is known to hold that save.** Until
  the games on the device have been read, nothing is claimed.
- **PlayStation 2 saves of games the server lacks are listed.** They were not
  shown before.
- **A newer PlayStation 2 save from another device is noticed** within half a
  minute, as other saves are.
- **A game file whose code cannot be read** is marked File type not supported.
- **Looking for changes takes about half the time,** and asks the server for
  each list once.

### Fixed: small things on the pages (2026-12-23)

- A save state in Activity is a line of its game, as a save is.
- Emulators keep their place on the home page unless one needs you.
- The time of the last save is never cut off, and Disko's words fit his bubble.
- Save files and save states kept beside games are no longer listed as games.
- Restore, and an answer to a save conflict, no longer wait behind the app's own
  looking. After an emulator was closed that could take most of a minute.
- Scan says on the page whether it found anything new.
- Disko is there within a second or two of an emulator opening, also when the
  server has yet to answer. Reopened right after a game, it could take 20.
- The search of the device for a save written elsewhere no longer holds up
  anything else, and leaves out what other apps keep.

### Changed: Disko is the save's status light (2026-12-22)

- **Disko is there while an emulator is open,** and shows how the save of the
  game being played stands: faded when it is safe, with an arrow while it moves,
  with a pause mark while it waits, bright when something needs you. He no longer
  pops up with words. Tap him for the game, its save and one button.
- **What is wrong with another game is no longer said over this one.** A game that
  is not on the server is asked about once.
- **Pushed to the edge, only a sliver of him stays;** pull it and he is back.
- **A save syncs a few seconds after the game writes it,** while the emulator is
  still open. It used to wait a minute.
- **A save made just before sleep is sent before the device sleeps,** with the
  game still open. It used to go on waking.
- **Nothing is shown over the home screen or other apps:** the pop-up at the top
  and Disko's reminder at the edge are gone. The notification has both.
- **An unexpected save change** is asked about on the same card as a save conflict.

### Changed: new icons, and a game's page that shows its saves (2026-12-22)

- **A set of icons of its own,** colored by meaning: a green check for synced,
  orange arrows for on its way, a red exclamation for a decision, a cloud struck
  through for not on the server. The mark stands under the name with the system
  and the time of the last save, and no longer on the cover.
- **An emulator's page has two tabs:** Played, with what needs you first and
  then the last played, and All games, A to Z.
- **A game's page is one history** of its saves and save states, each by its real
  file name with the emulator, the time, the device it came from and its size.
  An earlier save has Restore.
- **A game played on two devices asks which one to continue from,** and names the
  other device. The page is headed Save conflict under the game's own name, and
  both saves remain in Save history.
- **Marks stand beside what they are about,** the wording is formal throughout,
  and buttons look the same on every page.
- **The Server page names every device** that has sent a save. A device that was
  connected twice is listed once.
- **Sync on a game's own page** sends a game that is not on the server, and then
  its save. The Upload card on an emulator's page is gone.
- **Disko is at the top left of every page.** He speaks when something needs
  you, and pressing him then opens it.

### Changed: a game you played goes up with its save (2026-12-22)

- **Upload played games,** in Settings, is the new name of Automatic game upload.
  It is on, and a game with only a save state counts as played. The last step
  of setup says how many games will go and how large they are, before any does.
  Games you never saved in are not uploaded by themselves. A device where it was
  turned off stays off.
- A game you picked that was cut off goes on by itself once the server is back.

### Fixed: a save took over a minute to leave after a game was closed (2026-12-22)

- A save written as its emulator closes is looked at again in seconds. Between
  two handhelds on one network it now arrives in about 15 seconds.
- In the light theme, buttons can be told from the panel they stand on.

### Fixed: closing the app stopped syncing (2026-12-22)

- **Closed from the recent apps screen, PixelRelay goes on syncing.** The
  launcher on Retroid and AYN handhelds force-stopped it. An unlocked device now
  has PixelRelay on the launcher's own list of apps to leave alone.
- **"Syncing" is shown only while a save moves,** or when Sync was pressed. A
  look that finds nothing to do is no longer shown, and opening the app takes
  one look instead of two.

### Added: save states of every supported emulator (2026-12-22)

- **Save states sync for ARMSX2, NetherSX2, PPSSPP, Dolphin, melonDS,
  Gopher64 and PokeDaisy** as well as RetroArch and Azahar. The states folder
  is found from the saves folder; Azahar's no longer has to be pointed at.
- **States are read only when they change,** and one inside app storage is no
  longer copied into PixelRelay's own storage first.
- **A state made by another RetroArch core is never put over yours.** Two cores'
  states in one slot no longer take turns replacing each other.
- A game's page says which emulator each state is of, and which device made each
  earlier save.

### Changed: "not on server" is no longer a warning (2026-12-22)

- **A mark of its own:** a game that is not on the server and will not upload by
  itself has a struck-through cloud and "Not on server". The exclamation is kept
  for a decision or a failure.
- **One Upload for an emulator's missing games,** at the top of its page, with
  the size of each. Games with save states only are among them.
- **A decision stands directly under the game** on its page, above its save
  states, so it is seen without scrolling.

### Changed: games and the server (2026-12-21)

- **Setup has a Games step:** how many games your server holds, and which of
  this device's games it lacks, by the folder each goes in. Copy them on your
  PC and choose **Scan**, or carry on. The README says how to fill a server.
- **Games are uploaded and downloaded; only saves sync.** An emulator's card
  says "Uploading 2 games" or "Waiting for Wi-Fi", never "Sending".
- **An emulator's page has two parts:** Needs you, and Saves. The part "Going
  to your server" is gone; a save whose game is uploading carries its mark.
- **Labels are names, not sentences:** "Not on server", "Changed on both",
  "Blank save". The setting is now **Automatic game upload**.

### Changed: the redesign of 2026-12-20

PixelRelay is now an app you almost never open. Its face is Disko when an
emulator opens; the app behind him is a status page, Games, Activity and
Settings.

- **The app finds your saves.** Setup no longer asks where any emulator keeps
  its saves. After the games folder, PixelRelay looks for every emulator's
  saves, in the emulator's own storage and where your games are kept, and says
  what it found. An emulator whose saves it cannot find yet waits for your
  first save in it and is picked up then. Saves found in two folders are not
  asked about: the folder the emulator saves in next is the one. A folder
  changed inside an emulator is followed at the next save there. Setup is the
  same on a first device and on one you add.
- **The check mark is earned.** An emulator's folder counts as its own when
  PixelRelay found its saves there alone, or saw the emulator save there.
  Before that nothing of it is called synced.
- **No first-sync plan.** Saves move from the first look. A save that differs
  from your server's is asked about on its own, and nothing is overwritten.
- **A game you have saved in goes to your server by itself,** over Wi-Fi only,
  with its save after it, so the save can sync. The queue is kept across a
  restart, goes smallest first, and an upload that is cut off carries on from
  the last piece your server took. Before, such a save stayed on the device
  until you uploaded the game yourself.
- **The home page is a status page:** one tile per emulator with one of three
  marks (a check in a square, an exclamation in a diamond, an arrow in a
  circle), and the games played last. Games, Activity and Settings are named
  at the top. An emulator's page shows what needs you, then its saves; its other games are behind All games and its
  settings behind one button. "Transfer games" is now **Games**.
- **Disko over an emulator is one shape:** Disko with the mark on his corner
  and his words beside him. After answering he shrinks to the edge and fades.
  Drag him anywhere; drag him onto the X at the bottom to send him away. A new
  answer, "Save once", is for an emulator whose saves PixelRelay has not found
  yet. When such an emulator starts syncing, Disko says so for a few seconds
  and a notification stays.
- **Later**, in Games: picked games wait in a queue of their own and go up
  while the device charges on Wi-Fi, smallest first, so a large batch goes
  overnight and not on the battery.
- **Off and On** on an emulator's own page replace Remove and Do not sync.
  Only an emulator you turned off is off; one that an earlier setup merely did
  not pick is looked for again.

### Removed

- The first-sync plan and its Review on the home page.
- Being asked to set up each emulator found on the device, and the "Local
  only" line on the home page.

### Added

- Azahar's save states (`.cst`) sync, once its states folder is added on
  Azahar's page. The row is optional and can be added, changed or removed at
  any time; saves do not depend on it. Like RetroArch's states, the newest
  one wins and nothing is asked.
- Games on several discs. A game is its entry file and every file that names:
  a playlist (`.m3u`) names its discs, and a disc sheet (`.cue`, `.gdi`) its
  tracks. The whole set is one game, listed once, and is uploaded and
  downloaded whole, into one folder on RomM. A download becomes a game on the
  device only once every file has arrived; an upload that stopped halfway
  sends only what is missing the next time. Before, a game of several files
  could not be moved at all, and a playlist was shown disc by disc unless
  RomM already held it as one game.
- An emulator found on the device that could be synced and has not been set
  up is now said on the home page: Disko names it, it counts under Review, and
  its line on the rail is marked and opens its page. "Do not sync" on that
  page ends it. Before, it was a quiet line that was easy to miss, and an
  emulator nobody had set up looked like one that was broken.
- When an emulator opens, PixelRelay checks the server and Disko answers at
  the edge of the screen: a check mark when your saves are up to date, the
  game's name (or how many games) and "Load" when the server has newer saves,
  a waiting mark when the server cannot be reached. "Load" asks once more
  with "Restart",
  then closes the emulator, puts the save in place, opens the emulator again
  and says "Saves loaded". A swipe sends Disko away, and Settings has a
  switch for it. Before, nothing was said outside the app, and a newer save
  waited silently until the emulator was closed.
- The app finds an emulator's saves. A place you point at may be any level
  above them: the SD card, the emulator's top folder, or the exact folder. The
  app looks below it, by the emulator's own way of keeping saves, and says
  what it found. An emulator that keeps saves in its own app storage is added
  with one press and no folder to pick. Where there is no save yet, it says
  so and keeps looking; where saves are in more than one folder, it asks
  which. Before, the folder was taken exactly as given, and one level too
  high meant nothing synced and nothing was said.
- "Local only" on the home page opens a page of its own that lists every
  local-only game, whichever emulator it belongs to. Before, it opened the
  page of the one emulator with the most, and the others' games were counted
  on the button but not shown.
- A game played only on save states is listed under the emulator that made
  the states. Before, it was always listed under RetroArch.
- Sending a game of several files waits until the server has taken in the
  first file before sending the rest. Sent sooner, the server answered 500.
- A game that was uploaded is waited for up to five minutes to show in
  RomM's list. A server with a large folder takes longer than the 90 seconds
  allowed before, and the game's page went on saying it was not on the
  server.
- RetroArch: a Game Boy game's clock file (`.rtc`) goes with its save. It is
  sent when the save is sent and arrives when the save arrives, so the time
  in the game matches the save on every device.

### Changed

- Nintendo Switch emulators (Eden and its family) are listed as "Soon". A
  Switch save is filed under its game's title number, and most Switch game
  files give that number only with console keys, which the app does not
  carry. One that was added before is no longer looked after; its saves, on
  the device and on the server, stay as they are.
- Unlocking, step 4: the hint names both presses in Android's settings, the
  words "Wireless debugging" and then "Pair device with pairing code".
  Android opens its settings at that line and no further.

### Added

- Two versions of one emulator on a device, such as Eden and Eden Nightly, are
  each their own row, pointed at their own saves folder. They share one save
  for each game, on one device and across devices. Before, only the first one
  found was looked after. RetroArch's builds and the PS2 emulators' forks are
  still one to a device.
- The helper that sets up a server on a Windows PC asks whether RomM should
  start when you sign in to Windows, and then starts it itself at every
  sign-in. Run again by a double-click it only starts the server. It finds
  Docker Desktop wherever it was installed, and keeps a copy of itself beside
  the server.
- The release check counts the server helper as part of the app, which carries
  a copy of it.
- RetroArch: a game has one save, whichever core plays it, and it is put in
  the folder that device opens it from. Two devices that play a game with
  different cores, or sort saves differently, now share its save. Before, the
  save came down into a folder the other device never looked in.
- RetroArch's saves and save states folders are followed by its own settings.
  Adding RetroArch opens at the right folder. When it changes, PixelRelay
  moves to it and the home page says from where, to where and why. When it
  cannot be reached, RetroArch waits; no other folder is used instead.
- An emulator that was opened without a new save no longer says "All good
  here". Its page shows when it was opened and when the last save was, beside
  the folder. After five openings in a row without one, at least 12 hours
  apart, the home page says so, so a folder changed inside the emulator does
  not go unnoticed.
- Settings has the number of earlier saves kept for each game: 5, 10, 20 or
  50. Developer tools has the two numbers the warning above goes by.
- Fixed: changing RetroArch to an empty saves folder stopped its sync when
  another emulator was synced too.
- Fixed: after changing the save states folder to an empty one, the states
  were taken for deleted and never came down again.
- Fixed: an earlier save that could not be put back was shown as restored. The
  page now says why, and a saves folder that is gone is not made again.
- Fixed: an error in RetroArch's part of a sync stopped every other emulator,
  and the app said it was offline.
- Fixed: an unreadable answer from the server was taken for a server with no
  saves and no games.
- Fixed: the app could close by itself when a game's page was open while its
  save was being synced.
- Fixed: being offline filled the activity list with the same line.
- Fixed: with the server out of reach, save states could add a line of their
  own to the activity list beside "Offline".
- Fixed: a game with saves in two emulators had no picture on one of them, and
  pictures missed while offline stayed missing.
- Fixed: an old save that differed from a kept version only in the empty
  space at its end could replace a newer one without being asked about.
- Fixed: ordinary play was held for a decision in games that encrypt or
  compress their saves, or write them as text. That is most Switch games and
  many PSP games.
- Fixed: a save written with or without the empty space at its end, as some
  cores do from one moment to the next, was taken for a changed, smaller or
  wiped save.
- Fixed: a save state took minutes to reach another device. It now goes when
  the game is left, as a save does.
- Fixed: a save or state that had only been downloaded was shown as played
  just now.
- Fixed: the folder browser counted folders that hold no saves, and missed
  3DS saves. The number on a folder now leads down to the saves in it.
- A line on the home page opens the games that are only on this device.
- Controller support on every page: coming back to a page, by controller or
  touch, finds it as it was left, and opening a folder stands on its first
  line.
- Every screen says less. One action has one word everywhere (Upload,
  Download, Restore, Keep), and a decision shows the choices and no
  explanation. The PC installer's text is shorter too.
- Fixed: removing a game from the device made its save look deleted, for
  emulators that file saves by a game's code (PSP, 3DS, GameCube, Wii,
  Switch, Dreamcast, N64). The save now keeps its name and goes on syncing.
- Fixed: a page forgot how far it was scrolled, and what was searched for,
  when a page opened from it was closed.
- Fixed: the number of games on the home page changed a moment after the app
  was opened.
- The notification says that games are being transferred, not only how far.
- A save that moves is shown by a small pop-up once the game is closed: an
  arrow up or down beside the game's name, which turns into a check mark.
  When the connection is lost it turns into a pause mark. Several saves are
  one pop-up with their number, and a save that moved during play is shown
  when the game is left.
- The notification names the last save that moved, and when, and shows how
  far along games being sent or fetched are.
- Without "On top", Android's own message says each of these at the same
  moment.
- Setup asks for your games first and your emulators second. The last two
  steps are now Games, then Saves.
- There is nothing to tick, save folders are no longer looked for, and the app
  no longer checks whether an emulator is set up. An emulator is added by
  pointing at its saves folder, which is taken exactly as given. Every
  emulator has the same row on the Saves page, with one button.
- The Saves page is laid out by where saves are. Emulators that save in a
  folder of yours are open from the start. Emulators that save in app
  storage are named behind one Unlock, which is optional and opens all of
  them at once.
- A folder browser of the app's own, the one place a saves folder is picked,
  for every emulator, locked or not. It opens ordinary storage, on the
  device and on the SD card, and app storage once the device is unlocked. It shows how many saves each folder holds,
  with those that hold some first. An emulator set to save somewhere other
  than its usual place is added the same way as any other.
- RetroArch's saves for a system are synced whatever other emulator on the
  device also plays that system.
- Fixed: the Pick button on the home page for an emulator whose folder had
  gone opened nothing.
- Fixed: a choice about a PS2 save was carried out by the first PS2 emulator
  added, whichever emulator the save belonged to.
- The home page no longer asks about emulators that have not been added.
  They are still listed at the side.
- NetherSX2 is supported, checked with a real game: a save made in it is
  sent within a minute of leaving the game, a newer save from another device
  waits while NetherSX2 is open and is put on its card once it is closed, and
  the game then loads it.
- Changing an emulator's saves folder is the same for every emulator. Only
  that emulator's saves are checked again, and the plan is shown before
  anything moves. Changing to an empty folder no longer stops sync.
- One emulator's folder being out of reach no longer stops the others.
- The home page says which emulator to close when a newer save is waiting
  for it.
- A game saved in two emulators is counted under each of them, and each
  emulator's page shows only its own save.
- Fixed: the plan for the first sync failed without saying so, which left
  "Ready for the first sync" on screen for saves kept by folder.
- Fixed: a save changed just after a newer one arrived was sometimes held as
  a clash when it was ordinary progress.
- Fixed: a memory card written a moment ago was shown as "waiting" until the
  next look, minutes later.
- RetroArch's saves and save states can be in its own app storage, which is
  where RetroArch keeps them by default when Android has not let it use
  shared storage. They are reached through the Unlock like any other
  emulator's, and the save states folder is picked in the same browser.
- A newer save is put in place as soon as its emulator is not on screen. It
  no longer waits ten minutes after the emulator was last used. If a game
  left open in the background then saves its old progress over it, that is
  caught as a clash and both are kept. Memory cards still wait until their
  emulator is closed, because a running emulator keeps the card open.
- A save waiting for its emulator is put in place the moment the emulator
  is left, not at the next regular look.
- The plan for the first sync is worked out once and kept. The home page
  says "Comparing with your server" until it is ready, and Start is at the
  top of the plan.
- A save PixelRelay has just put in place no longer shows as "saving".
- The app no longer reads RetroArch's own settings file anywhere.
- "Versions" is now "Earlier saves". Buttons that carried a count are one
  word.
- The list of emulators now follows the Obtainium Emulation Pack. Ten more
  are recognized and shown as "Soon": Dolphin MMJR2, DuckStation, Lemon,
  Play!, ScummVM, Pico8, Swiff, Kirikiroid2, X360 Mobile and Xendroid. Eden's
  nightly build and Peanuts Native are recognized under their newer names.
- The Saves page says that a folder changed inside an emulator has to be
  changed in PixelRelay too. The README lists following it automatically,
  and reaching app storage without Wireless debugging, as goals not solved
  yet.
- Simpler inside, with nothing a user would miss taken away:
  - The app no longer stops syncing an emulator because it "changed how it
    keeps saves" after an update. That was a guess.
  - It no longer reads ES-DE's game lists to decide which emulator a game is
    listed under. A game not played yet is listed under every added emulator
    that plays its system.
  - It no longer searches the network for a server that stopped answering.
    The address is changed in Settings.
  - The mode that worked with no server is gone. Setup has needed a server
    for some time, so nothing could reach it.
  - The earlier Python prototype, the old debug page for the Unlock, and the
    one-time carry-over from older builds are removed.
- Device checks: scripts in `android/qa` drive the app on a real device and
  use the app's own sync code on a computer as a second device.
- Several emulators for one system. Each PS2 emulator's memory cards are
  saves of their own, with their own history on the server, and a system's
  games are listed under every emulator added for it.
- PS2 memory cards are the card files in the folder you point at. The
  emulator's settings file is no longer read, and no card is put in place
  for an emulator that has none.
- Remove is on the emulator's own page.
- NetherSX2 replaces AetherSX2 in the list of emulators.
- A Scan button on the Games page looks for games folders again, with a
  progress bar.
- Fixed: Disko's speech bubble moved the home page when its words changed.
- ARMSX2's nightly and Play Store builds are recognized.
- Fixed: the list of emulators on the home screen flickered every few seconds.
- An arriving RetroArch save state goes in the folder it was sent from.
- A save state that fails to sync is written to the log in full.

- Setup is led by the mascot, Disko, in five steps: what the app is, the
  server, what Android has to allow, the emulators, and where each keeps its
  saves. Every step has Disko's stage on the left, where he acts out what the
  step is for, and the controls on the right.
- Setup helps someone who has no server yet. A helper for Windows
  (`server/windows/PixelRelay-Server-Setup.cmd`) installs Docker Desktop if it
  is missing, sets RomM up with passwords made on the spot, starts it and
  shows its address. The app hands the helper over by USB or by a code to
  scan, keeps looking while it runs, and notices a server that still waits
  for its first account.
- The code that approves this device can be scanned with a phone, typed on a
  PC, or opened on the handheld. The QR code is drawn by the app itself.
- Each permission is shown with what it gives: Disko shows what is missing
  before it is allowed and what is gained after.
- A save is sent as soon as its emulator leaves the screen, for every
  emulator, when "Usage" is allowed. Without it, the save is sent a minute
  after it was last written, as before.
- An emulator's page lists what is looked after for it, the same way for
  every emulator: its saves, its save states where they sync, and any system
  that keeps its own folders inside it. Each folder can be changed where
  Android lets it be; RetroArch's save states folder can now be picked too.
- A page for showing the app where an emulator keeps its saves, when it
  could not find them.

### Changed

- A server is needed. Setup no longer has "Skip", and the server is its
  second step. Before, only RetroArch worked with no server and nothing said
  so.
- Running in the background is asked for in setup, with file access.
- The home screen has a rail down the left: "Needs you" whenever there is
  anything, the games played lately, each emulator, and what could be added.
  The game last played, with Disko beside it, stays at the top, and the page
  itself only ever shows games.
- How things stand is always on Disko: his pose, the bar over his head and
  one line of words. Anything that needs more, or a decision, is in his tray,
  which opens over the page and shows one thing at a time: a held save with
  its two choices, the first sync, games on the move, something to allow or
  unlock. The cards that used to sit on the home page for these are gone.
- Pressing Disko always opens his tray. With nothing waiting it shows what he
  did lately, and the full log is one button further. The log's own button
  has left the top of the home page.
- On a squarer screen the home page shows less instead of the same things
  smaller: search folds into a button and the top card loses its second line.
- Setup's last step is "Library". It asks for the games first, then where
  each emulator keeps their saves, and says that everything is kept by game.
- The list of what is looked after is called "Apps", since not everything on
  it is an emulator. It now names ARMSX1, ARMSX3, Joey64, DraStic, SeedlessDS,
  hakuX, Yaba Sanshiro 2 and Peanuts Native as coming soon, and no longer
  names DuckStation, Play! or ScummVM.
- The app stays in landscape. It has no upright layout yet.
- The app says "server" where it used to say "RomM". The name is kept where
  it has to be known: when connecting, and when approving.
- The app looks for a server for as long as that page is open, and on two
  more ports.
- Save states and games move on any connection. Which network to use is the
  user's choice.
- The page for unlocking protected saves names the emulator it is for.
- The games folders page marks a folder in which no games were found.

### Fixed

- Away from the server, the app says so within seconds. It used to say
  "Syncing" for a minute or more.
- On opening, the games are shown at once from what was known last time.
- A save made of several files that is stopped halfway while being put in
  place is finished first, and is never sent back as if it were new.
- A plan for the first sync is made again when an emulator is added after it.
- After a decision about a save fails, the buttons come back and it is said.
- The home page names the right problem when a saves folder cannot be read.
- Wording: "1 save", "Got it" when a save only arrived, "earlier saves".
- The "More" mark no longer sits on top of a row's button.
- A failure with save states, or a full storage, no longer stops the app.
- A save made of several files is compared file by file. One file growing a
  little is no longer held as "most of the save changed".
- Nothing is called synced before the first sync has started.
- The home page counts games, as every list does, and says how many are
  still waiting.
- Setup can be finished without adding an emulator. One can be added later.
- A save state is read only when its file has changed, not on every pass.
- A file name sent by the server that could point outside its folder is
  never used.
- Putting an earlier save back says so when it fails.
- The folder browser shows the way walked as steps, outlines the folder you
  are in, and sets the folders inside it a step to the right.
- A pass on an app-storage folder that was cut short is finished on the next
  look, so a save that had arrived is not asked about.
- A saves folder spelled with other capitals than on the server is the same
  folder, not a second one.
- A memory card that already holds the server's newer save is no longer
  called a clash.
- One save that cannot be packed no longer stops that emulator's other saves.
- Going back to a page keeps its search and its place in the list.
- Start and View open Disko's tray at the thing they are about.
- The game page opens on the save of the emulator it was opened from, and
  says why a game of several files has no Get or Add.
- A paused emulator shows a pause mark on the home page.
- Every arriving save in the first-sync plan can be skipped, not only the
  first eight.
- Adding a games folder from a place that cannot be read as files says so.
- The browser says when app storage cannot be opened right now.
- With a controller: text below the last button can be reached, focus stays
  inside Disko's tray, and Done no longer takes focus after each Pick.
- Picture-only buttons are named for screen readers.
- The setup hint for a page that will not load is shorter, with what to do
  in color.
- The first-sync plan lists every game. Each count (to send, to fetch,
  match, differ) is a tab that shows its games, however many there are.
- After unlocking you are back on the Saves page, and the emulators it
  opened are first, outlined, with Disko holding the open padlock.
- The unlock steps open Android's settings at the line to press (Build
  number, Wireless debugging), lit up.
- A copy of a memory card in the emulator's backups folder is no longer taken
  for the card in a slot.
- Going between the home page and an emulator's page stuttered. The list of
  installed emulators and the list of games were being worked out again on
  every visit. Pages now fade into one another.

### Removed

- Disko standing at the screen's edge for as long as a save waits. He is
  there for a few seconds when a save needs a decision, and again when a
  game is closed or the device is woken, until it is settled. The yellow
  pop-up that said the same thing is gone, and he no longer carries games.
- Skip in the first-sync plan, the Off switch on a game's page, and Forget
  for a save that is gone. A folder you add is synced, all of it; there is
  no choice per game. A save you deleted on a device is brought back or
  deleted everywhere, memory-card saves included.
- The "Soon:" line at the end of the Saves page.
- The games folder is no longer looked up in a front end's settings. It is
  found by what it holds, or picked.
- "States: Soon" on emulators whose save states do not sync.
- The yellow outline on emulators that want something, and the mark on the
  settings button for permissions that are only nice to have.

### Added (earlier in this release)

- An "About" page, behind the last line of Settings: the version and build,
  the license, and a link to the source.
- Logs for when something goes wrong. A crash is written down before the app
  closes, and errors go into a technical log. "Save logs" puts one file in
  the device's Download folder and "Share logs" sends the same file with
  another app. The file also says how the app stands at that moment: what it
  is allowed to do, where it found each emulator's saves, every save with its
  state and the reason, RomM's version, and why Android last closed the app. The server's address, the sign-in and the names of the
  device's storage are taken out first. Nothing is sent unless the user
  shares it.
- Developer tools, off until switched on: detailed logging for an hour, a
  page showing every state of the mascot, replaying the first sync,
  reopening setup, and a test crash.

- Settings has "Theme" (dark or light) and "Color" (the accent, from eight).

- Eden (Nintendo Switch), and its Nightly and Legacy builds. A Switch
  emulator files a save under a profile number that is different on every
  device, so the save travels under names every device agrees on and lands in
  each device's own profile. A game's number is read from its file, or from
  the square brackets in its name.
- melonDS (DS), Flycast (Dreamcast) and Gopher64 (N64). melonDS keeps a
  `.sav` beside the game, or in its own folder when started from a front end;
  both are looked at. Flycast's memory card for each game, and Gopher64's save
  files, are told apart by a code read from the game file. Each was checked
  with a save the emulator itself made, from free homebrew.
- Citron is looked after as part of Eden's family: its saves are laid out the
  same way, and its own setting for a moved saves folder is read.
- A saves folder moved in Eden's own settings is followed: the app reads
  where Eden says its saves are, and shows that place.
- More emulators from the Obtainium Emulation Pack are recognized: NetherSX2
  Turnip, Eden Duo, melonDS Nightly, WatermelonDS, Citron, Gopher64, Play!,
  aPS3e, RPCSX, Vita3K, xemu and ScummVM. The forks sync with the emulator
  they come from; the rest show as "Soon".
- RetroArch cores that are a whole emulator in themselves: PPSSPP and
  Dolphin. They keep that emulator's own folders inside RetroArch's saves
  folder, which were not read before. Their saves are RetroArch's, apart from
  the stand-alone emulator's, and RetroArch's page shows where each is.
- The emulators the app looks for are a list in a file, not code. The app
  checks the project's pages for a newer list once a day, so a fork under a
  new name is recognized without a new version of the app. A newer list can
  only add names; it cannot change how any save is handled. "Emulator list"
  in Settings turns the check off. Azahar RF and Cemu are now recognized.
- When an emulator is updated and its saves are no longer where they were,
  its saves are left completely alone and its page says so, until a version of
  PixelRelay that understands the change. Nothing is sent, put back, or taken
  as deleted.
- The mascot peeks in from the edge of the screen, over whatever is open, for
  as long as a save is waiting for a decision. A tap opens the app at it; a
  long press sends it away until something new comes up. It needs "display
  over other apps", and stays away while a game is on screen.
- A save held for a decision now says what changed and shows both saves, the
  earlier one and the changed one, each with its time and its own button.
- A game's saves kept by different emulators are named for the emulator, not
  numbered.
- A 3DS game's extra data travels with its save.
- PokeDaisy's saves may be for any system: any file or folder in its saves
  folder is taken as the save of the game it is named for.
- Other emulators' save folders are watched, so a save made there is sent
  about a minute later with the app closed.
- One way to look after any emulator outside RetroArch. An emulator is added
  by describing it: where its saves are, which game each save file belongs to,
  and how a game file says which game it is. Each game's save files are packed
  into one bundle, and the ordinary save sync, with its versions, clashes and
  restores, works on the bundles. PPSSPP now runs on this, and three more were
  added through it: Azahar (3DS), PokeDaisy (a front end for Pokémon games of
  any system) and Dolphin (GameCube and Wii).
- Saves in a folder Android hides are read and written through the same unlock
  the PS2 emulators use, for any emulator that keeps them there.
- Each emulator's saves are recorded apart from every other's, on the device
  and on RomM. The same game played in two emulators has two saves, and
  neither emulator's pass sees or touches the other's.
- RetroArch's save states are synced. Each slot of each game is its own item:
  a change on one device goes to the others, and when two devices changed the
  same slot the newer one wins, without asking. What a fetch replaces on the
  device is kept once. They move on Wi-Fi only, after the saves, and can be
  switched off in Settings. A game's page lists its states, and an emulator's
  page has a States section. A game played only on states now counts as played.
- PPSSPP is supported. Its saves are folders named after the game's code; the
  code is read from each game's disc image, and a game's folders are packed
  into one file that is byte for byte the same on every device, so the ordinary
  save sync, its versions, its clashes and its restores all apply. A bundle
  the sync replaces is unpacked back over the game's folders.
- Setup has a guide down its left side: the mascot, what it says about the
  step, and the five steps ticked off as they are done. Each page says what it
  is for.
- Settings has two ways to start again. "Start over" signs out of RomM,
  forgets the emulators and folders picked, and opens setup at its first step;
  the versions kept on the device stay. "Start over and clear data" also erases
  everything the app has stored, undoes the unlock for hidden save folders, and
  restarts the app as if newly installed. Neither touches a save file or a game.
- Saves with endings other than `.srm` are recognized (`.sav`, `.dsv`, `.mcr`,
  `.mcd`, `.eep`, `.sra`, `.fla`, `.mpk`, `.brm`, `.bkr`). A file of the same
  name beside a game's `.srm` is treated as kept with it, not as a second save.
- The unlock page asks for notifications as its own step, since the pairing
  code is typed into one.
- Background sync starts for a device that only has a memory-card emulator.
- Setup can be finished with a RetroArch that has not saved a game yet; its
  saves folder is found when it appears. With no emulator installed, setup says
  so instead of showing a bare "0".
- A game file tied to the wrong game on RomM can be corrected by hand. From
  the game's page, a picker shows RomM's games for that system, the likeliest
  first, with a search. The file can be tied to a game, said to be none of
  them, or handed back to the app. Nothing on RomM changes.
- The home screen has a search box that finds a game in any emulator.
- The mascot does more: it leads each step of setup, carries a parcel while
  games move, cheers once when a sync has moved something, asks beside a save
  that needs a decision, and works beside an emulator's Sync switch while a
  pass runs. Two new poses, carrying and cheering.
- The search boxes and the RomM address box no longer hand typing to a
  full-screen keyboard, which hid the page and did not keep up with deleting.
- A saves folder taken while empty is given up for one that holds saves, when
  saves turn up somewhere else.
- Anything under way shows how far along it is. Games being sent or fetched
  have a bar that fills, on the transfers card, on the game's page and in the
  home header. Work with no known end (a sync pass, looking for RomM, the
  first comparison) has a bar that keeps moving.
- A finished transfer says "Done" for a few seconds and then clears, so it no
  longer looks like something still going on. One that failed stays.
- A game whose file is gone from the device but whose save is still here can
  be fetched again; before, it was never offered.
- An upload is not shown as finished until RomM lists the game. After the last
  byte the page says "Checking" with a moving bar; before, it offered Add
  again for the seconds RomM spent scanning.
- The home header says "Waiting", not "Synced", while a save was written too
  recently to be read, and counts beside "Synced" the played games whose saves
  are on this device only.
- A save that changes for a game RomM does not have is announced: "saved here
  only. Not on RomM". Before, nothing was said, which read as a missed sync.
- A device whose save already matched the server's can send its later changes.
  RomM only lets a device replace a save it knows the device has seen; a device
  that arrived with the same save was never noted, and every change it made
  afterward was refused and retried for ever. The device now tells RomM, and a
  device already stuck this way recovers on its next pass.
- The card for two saves that differ says what there is to choose by: whose
  save each is, when it was made, which is newer, and their sizes when those
  differ. After a choice it says what it is doing in place of graying its
  buttons, and it says the other save is kept under Versions.
- One mascot to a screen: on the home screen the header's own stands for the
  cards below it.
- The search for RomM covers the network's real size and gives a slow answer a
  second, longer chance. A typed "localhost" is explained, and an address
  typed without "http://" is accepted.
- After an upload the app waits for the game to appear in RomM's list, not for
  RomM's whole scan job, which goes on to look games up online and could hold
  "Checking" on screen for minutes.
- The gamepad highlight is one color everywhere: orange, drawn thick. A
  button that is itself orange is outlined in white.
- A device whose saves folder is still empty takes arriving saves at once when
  RetroArch's own settings say every save goes in the one folder. When they
  cannot be read, the home screen says the saves are waiting and what to do.
- A restore is refused with "Close the game first" while RetroArch still has
  the game open, when that can be told.

- ARMSX2's second memory card is synced. The cards in its slots are read from
  the emulator's own settings; a game is followed on the card its saves are on,
  a save arriving for a game on neither card goes to the first, and a save is
  only reported gone when it is on neither. The emulator's page and its links
  show each card with its games.
- Many more RetroArch cores are known, so a core that runs several systems
  (Genesis Plus GX with Master System and Game Gear, for one) matches each, and
  a system is recognized whatever the server calls its folder.
- A games folder is found on every storage, not only the fullest one, and
  storage is taken from Android's own list of what is mounted.
- The discs of a multi-disc game are one game: one tile, and one page listing
  each disc with where it is. One Add sends every disc RomM is missing, and a
  save made from any disc sits under the game. Discs are told by their names.
  A playlist (`.m3u`) is used as the game only where RomM holds it as one game.
- A save whose game is not on RomM has its versions kept on the device, as a
  synced save does. Before, a connected device kept none for it.
- A system RetroArch cannot run is no longer shown under RetroArch.
- Each emulator's page lists games, not saves. One row chooses which games are
  shown: the ones played, all of them, or the ones not on RomM. A search box
  finds any of the emulator's games by name, and a long list has letters down
  its edge to jump by.
- Saves whose game is nowhere are listed on the emulator's folder page, and no
  longer among the games.
- A page for each game, with its ROM on this device and on RomM, its saves, and
  every version of a save on one timeline. Each version shows when it was made,
  whether a copy is kept locally and on RomM, and can be restored.
- Restore works for PS2 memory-card saves: RomM rebuilds the card with the
  chosen version and every other game on the card is left as it was. If the
  restored card cannot be made current, the card is put back as it was.
- A restored version is pinned on RomM so it does not use up a place in RomM's
  limited history; the pin is released once that copy is no longer a duplicate.
- Versions made on another device are marked as such.

### Changed

- The license is the GNU General Public License, version 3.

- A new look. The dark theme is true black, for OLED screens, with glass
  panels over a soft glow that takes its color from the game last played.
  Panels keep their dark outline and blocky side. All text is in pixel type.
- The home screen is rebuilt: the game last played leads the page, the games
  played lately stand in a row with their name, system and time under each,
  and each emulator is one short line. Search is in the top line.
- The mascot has a name: Disko.
- The mascot lives in the home screen's top card. Left alone it sits at a
  small television and plays the game last played; when there is work it gets
  up, with its own progress bar over its head.
- Text is in three sizes of each typeface and no others, with headings larger
  than the text under them, the same on every screen.
- Setup's pages fill their space: the guide down the left is the mascot and
  what it says, and the welcome page's three promises share the page.
- A game's name is shown as it is said: "The Legend of Zelda", not "Legend of
  Zelda, The".
- While games are being sent or fetched and the app is not on screen, the
  mascot comes to the edge of the screen carrying its own progress bar.
- The moment before the app draws is black, not gray.
- "Needs you" is now a yellow mark of its own. Orange is no longer reserved
  for it, because the accent color can be changed.

- An emulator is shown under the installed app's own name. A fork such as
  Eden Nightly or NetherSX2 is shown as itself, not under the name of the
  emulator it comes from.
- The switch that turns sync on or off for one save, or pauses one emulator,
  reads "On", not "Sync", so it is not taken for a button that syncs.
- A save is brought to a device only when the game's file is on that device.
  A save for a game the device does not have stays on RomM, and follows by
  itself once the game is there. With no games folder linked, every save is
  taken as before. The same holds for PS2 memory cards.
- The unlock, RomM and first-sync screens say less, and every button on them
  is one word.
- The home screen's header is its own band, with a larger app name. Its
  headings read "Recently played" and "Emulators".
- A second save file for a game is labeled as an extra one that stays on the
  device, with a line saying why.
- Removing a save from RomM "everywhere" removes its synced history when RomM
  will not remove the save by itself; RomM keeps the current save as a backup.

### Fixed

- With no server, the home screen said the last game's save was "Synced". It
  now says it is kept on this device.
- Setup's RomM page showed the mascot twice while looking for a server.

- The home screen no longer says nothing has been played, with every count at
  nought, for the moment it takes to read the games after the app opens.

- A save could not be put back into an emulator's folder that lets nothing
  new be made in it (Flycast's). It is now written into the save that is
  already there; when there is none, the app says to start the game once.

- A save put back into an emulator's hidden folder was left belonging to the
  unlock instead of the emulator, which on storage that keeps owners could
  stop the emulator writing its own save afterward. It is now handed back.

- Adding a large game failed after every byte had been sent, because RomM
  takes longer than half a minute to put a game of a few GB together. The app
  now waits for it, and adding again a game RomM already holds finishes the job.
- A game that could not be added or fetched says so, and why, on its page.
- A version restored while offline is sent when the server returns, not held.
- Restoring with a full history no longer drops the version being restored.
- A save another device sent, and this device had not fetched yet, is kept in
  history before a restore replaces it.
- A game stays in Recent after an older version of its save is restored.

### Changed

- The app is redesigned around the whole journey: a four-page setup, a home
  screen with one state at the top, a games grid, and short settings. Orange
  now marks only things that ask something of you.
- A server is optional. With none, saves are watched and earlier versions kept
  on the device; a deleted save is noticed and can be put back.
- Decisions are asked in plain words, with the two sides of a clash side by
  side. Deleting a save from the server moved to the game's page behind a
  confirmation.
- A save arriving for a game with no save on the device is never written over
  an existing file, and only when one game has that name.
- Changing the saves folder, or a damaged record, shows the first-sync plan
  again before anything moves.
- "Lock again" for PS2 saves now undoes everything the unlock set up.

- PixelRelay is now an Android app that syncs emulator saves between handhelds
  through a RomM server you host yourself. The earlier plan, a Windows program
  that set up Syncthing between devices, is dropped. The Python code from that
  plan stays in the repository as a reference and is not part of the app.
- The README is rewritten for the app: what it does, what it does not do, what
  is not proven yet, and how to build, install and run it.
- The app's version now lives in one place, `versionName` in
  `android/app/build.gradle.kts`.
- A save is followed by its game, not by where its file sits, so changing a
  RetroArch folder setting or core does not make a save look new.
- "Almost completely rewritten" is measured over the bytes that hold data, so
  a new game started over a small save in a large, mostly empty file is caught.
- A game of the same name on a system the save's core cannot run is no longer
  matched.
- Only a few versions of each save are kept on the device (five), never
  dropping the one the server holds or one waiting for a decision.

### Added

- The home screen is the game library, by emulator, then system, then game,
  with Activity (the log) as its own tab.
- Setup lets you pick emulators from tiles, finds the games folder, and names
  RomM with a short guide to setting one up.
- Games only on the device can be uploaded to RomM, and games only on RomM
  downloaded, one at a time or a system at a time.
- Covers from RomM or from ES-DE's downloaded artwork.
- The app's background now runs under the status and gesture bars.
- The app looks for RomM on the network, and offers a new address for you to
  confirm if the server moves on the same network.
- A first-sync plan: what would be sent and fetched, shown before anything
  moves, with a way to skip arriving saves.
- A warning when a newer save is waiting for a game that is open.
- A game that saves its old progress over a save fetched underneath it is
  held as a clash instead of being sent as progress.
- A release build type, signed from a key file kept outside the repository.

- Two-way sync for RetroArch `.srm` saves. For each game the app compares the
  save on the device, the save on the server and what the two last agreed on:
  it sends when only the device changed, fetches when only the server changed,
  and holds for the user when both changed. Nothing asks for confirmation when
  the change is clean. File times never decide which save is newer.
- Saves are found on internal storage or an SD card, up to three folders deep,
  and matched to a game on the server by name and core.
- Held changes: a save that is wiped, much smaller, almost completely
  rewritten, or back at an earlier version is not sent until the user chooses.
  A first upload is never held, and a file with no data in it is ignored.
- A save that disappears from a folder that is still there is asked about
  once: bring it back, leave it off this device, or delete it everywhere (two
  taps). A missing folder or SD card is an error, never a set of deletions.
- A newer save is written beside the old one, checked, then moved into place,
  with the version it replaces kept first. It is not written while the
  emulator is on screen, when the user has allowed the app to know that.
- PlayStation 2 memory cards in ARMSX2 and NetherSX2. The app reads the card
  to tell which game changed, sends the card to RomM, which keeps that game's
  saves, and has RomM put one game back into a card. The returned card is
  refused unless the game is on it and every other game is unchanged. The card
  is replaced only while the emulator is not running, and one copy of the card
  as it was is kept.
- Protected saves: a one-time pairing with the device's own Wireless
  debugging, entered from a notification, lets the app reach emulator folders
  Android hides from other apps. It reconnects by itself after a restart.
- Pairing with RomM by a code approved on the server, so no password is typed
  into or stored by the app. Written against RomM 5.5.2.
- A background service with one silent notification ("Sync now", "Pause"). It
  syncs shortly after a save file changes, when the screen turns on, when a
  network appears, and when another PixelRelay on the network announces a
  change.
- Pause for the whole device or for one emulator. Changes are still recorded.
- Saves are recorded on the device when the server cannot be reached, using a
  game list kept from the last time it could, and sent later.
- Setup in five pages (welcome, connect, permissions, your emulators, summary)
  with a tile for every emulator found, saying plainly whether its saves can
  be synced.
- Home screen with cards for saves that need the user, counts, emulator tiles
  and pause switches; a games list; a page per game with its earlier versions
  and "Put back"; an activity log in plain words; settings.
- A two-second "synced" note over other apps when allowed, an ordinary toast
  when not. It is never shown over a game.
- Pixel-art look in dark gray, orange and white, with drawn pixel icons and an
  app icon, laid out for 4:3, 16:9 and portrait screens.
- Bundled Silkscreen, VT323 and Press Start 2P typefaces under the SIL Open
  Font License. Uses the Kadb library (Apache-2.0); one of its dependencies is
  fetched from JitPack.
- Debug builds only: hooks to open a setup page or screen directly, and the
  original Wireless debugging experiment.

### Added earlier, in the Python prototype

- Python package scaffold for the PixelRelay Hub with a `pixelrelay` command
  that reports its version.
- README describing the project, its parts and the scope of the first version.
- Emulator map: one data file (`src/pixelrelay/data/emulator_map.json`) of save
  folders and file names for RetroArch, PPSSPP, ARMSX2, PokeDaisy, MinUI,
  NextUI, KNULLI and MustardOS, with a JSON Schema, a loader and tests. Entries
  were written from each project's own source or documentation and are not yet
  tested on devices.
- Conflict detection: finds Syncthing conflict copies of saves and compares
  them with the kept file by content hash, never by file time. It reports only
  and changes no files.
- Layout detection: reads RetroArch's and NextUI's settings files and folders to
  work out how a device lays out its saves, maps ROM folder names to systems
  through an alias table, and resolves a save's system from its game. It asks a
  question only when the device cannot settle a point.
- Emulator map: system aliases, settings file locations, a table of libretro
  cores and the systems they run, and a RetroArch layout for saves written
  beside the ROMs.
- Layout detection: recognizes saves kept on a removable SD card, and uses the
  core to settle a game name that exists under more than one system.
- Hub save record: keeps every version of every save, decides by lineage and
  never by file time whether a device's change becomes current, and holds for
  the user any change that clashes with another device, returns to an older
  save, or looks like a restart. Decisions are rechecked before they are
  applied, old versions can be restored, and per-game rules can be remembered
  and cleared.
