# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Releases are tagged
`vX.Y.Z`.

## [Unreleased]

### Changed

- PixelRelay is now an Android app that backs up saves to a RomM server you
  host yourself. The earlier plan, a Windows program that set up Syncthing
  between devices, is dropped. The Python code from that plan stays in the
  repository as a reference and is not part of the app.
- The README is rewritten for the app: what it does, what it does not do yet,
  and how to build, install and run it.
- The app's version now lives in one place, `versionName` in
  `android/app/build.gradle.kts`.

### Added

- Android app, backup only: finds RetroArch `.srm` saves, including on an SD
  card and in per-core folders, matches each to a game on the server by name
  and core, and uploads a copy. It never changes a save on the device.
- Pairing with RomM by a code approved on the server, so no password is typed
  into or stored by the app. Written against RomM 5.5.2.
- Version history on the device: every version of a save is stored before it
  is judged or uploaded.
- Held changes: a save that is wiped, much smaller, or almost completely
  rewritten in one step is not uploaded until the user chooses to back it up
  or keep the previous backup. A first backup is never held, and a file with
  no data in it is ignored.
- A save the server already holds, for example from another device, counts as
  backed up and is not uploaded twice.
- Background backup every 15 minutes, and a "Back up now" button.
- Five-page setup (welcome, connect, permissions, saves folder, summary) and a
  home screen with counts of saves that are safe, held, or have no game on the
  server.
- Pixel-art look in dark grey, orange and white, with drawn pixel icons, laid
  out for 4:3, 16:9 and portrait screens.
- Bundled Silkscreen, VT323 and Press Start 2P typefaces under the SIL Open
  Font License.

- Debug builds only: an experiment (`android/app/src/debug`) that pairs the app
  with the device's own Wireless debugging, to read and write emulator folders
  that Android hides from ordinary apps. It is not part of release builds. It
  uses the Kadb library (Apache-2.0), one of whose dependencies is fetched from
  JitPack.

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
