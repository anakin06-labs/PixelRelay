# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Releases are tagged
`vX.Y.Z`.

## [Unreleased]

### Added

- An "About" page, behind the last line of Settings: the version and build,
  the licence, and a link to the source.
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

- Settings has "Theme" (dark or light) and "Colour" (the accent, from eight).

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
- More emulators from the Obtainium Emulation Pack are recognised: NetherSX2
  Turnip, Eden Duo, melonDS Nightly, WatermelonDS, Citron, Gopher64, Play!,
  aPS3e, RPCSX, Vita3K, xemu and ScummVM. The forks sync with the emulator
  they come from; the rest show as "Soon".
- RetroArch cores that are a whole emulator in themselves: PPSSPP and
  Dolphin. They keep that emulator's own folders inside RetroArch's saves
  folder, which were not read before. Their saves are RetroArch's, apart from
  the stand-alone emulator's, and RetroArch's page shows where each is.
- The emulators the app looks for are a list in a file, not code. The app
  checks the project's pages for a newer list once a day, so a fork under a
  new name is recognised without a new version of the app. A newer list can
  only add names; it cannot change how any save is handled. "Emulator list"
  in Settings turns the check off. Azahar RF and Cemu are now recognised.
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
- Saves with endings other than `.srm` are recognised (`.sav`, `.dsv`, `.mcr`,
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
  afterwards was refused and retried for ever. The device now tells RomM, and a
  device already stuck this way recovers on its next pass.
- The card for two saves that differ says what there is to choose by: whose
  save each is, when it was made, which is newer, and their sizes when those
  differ. After a choice it says what it is doing in place of greying its
  buttons, and it says the other save is kept under Versions.
- One mascot to a screen: on the home screen the header's own stands for the
  cards below it.
- The search for RomM covers the network's real size and gives a slow answer a
  second, longer chance. A typed "localhost" is explained, and an address
  typed without "http://" is accepted.
- After an upload the app waits for the game to appear in RomM's list, not for
  RomM's whole scan job, which goes on to look games up online and could hold
  "Checking" on screen for minutes.
- The gamepad highlight is one colour everywhere: orange, drawn thick. A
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
  a system is recognised whatever the server calls its folder.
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

- The licence is the GNU General Public License, version 3.

- A new look. The dark theme is true black, for OLED screens, with glass
  panels over a soft glow that takes its colour from the game last played.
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
- The moment before the app draws is black, not grey.
- "Needs you" is now a yellow mark of its own. Orange is no longer reserved
  for it, because the accent colour can be changed.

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
- A second save file for a game is labelled as an extra one that stays on the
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
  stop the emulator writing its own save afterwards. It is now handed back.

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
- PlayStation 2 memory cards in ARMSX2 and AetherSX2. The app reads the card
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
- Pixel-art look in dark grey, orange and white, with drawn pixel icons and an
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
- Layout detection: recognises saves kept on a removable SD card, and uses the
  core to settle a game name that exists under more than one system.
- Hub save record: keeps every version of every save, decides by lineage and
  never by file time whether a device's change becomes current, and holds for
  the user any change that clashes with another device, returns to an older
  save, or looks like a restart. Decisions are rechecked before they are
  applied, old versions can be restored, and per-game rules can be remembered
  and cleared.
