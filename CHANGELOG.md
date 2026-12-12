# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Releases are tagged
`vX.Y.Z`.

## [Unreleased]

### Changed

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
- MIT licence declared in the package metadata.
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
