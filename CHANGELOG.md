# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Releases are tagged
`vX.Y.Z`.

## [Unreleased]

### Added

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
