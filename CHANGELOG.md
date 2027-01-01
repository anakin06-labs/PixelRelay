# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Releases are tagged
`vX.Y.Z`.

## [0.2.1] - 2026-12-31

The first public release: an app for Android handhelds, and PixelRelay Helper for a
Windows PC.

### Your saves

- **Saves sync by themselves** between your handhelds, through your own RomM server. A save
  goes up when you leave the game, and a newer one is put in place on the next handheld.
- **Ten emulators:** RetroArch, ARMSX2, NetherSX2, PPSSPP, Dolphin, Azahar, melonDS, Gopher64,
  PokeDaisy and Peanuts Native. The README names what is synced for each, and what is not
  supported.
- **Save states** of every one of them that has them.
- **PlayStation 2 memory cards, game by game.** The other saves on the card stay as they are.
- **Two different saves are never settled for you.** You choose, and the other one is kept. A save
  that looks wiped, or went back to an earlier version, is held until you have decided.
- **Earlier saves are kept,** on the handheld and on the server, and can be restored.
- **"Synced" means that your server has that very save.**
- **Saves that Android hides** are reached with Unlock, once for all emulators and without root.

### Your games

- **A game is known by what is in its file,** not by its name or its folder.
- **Download games** from your server, one by one or whole consoles, and delete them from a handheld
  to make room. A game is deleted only when the server has the same one.
- **Games in several discs** are one game.

### Disko

- **Disko stands at the edge of the screen while you play** and shows how your save stands. He never
  opens by himself.
- **A tap opens his bubble,** with Sync, Restart for a newer save, or the two saves to choose from.

### PixelRelay Helper, for a Windows PC

- **"Set up server"** makes your own RomM server on the PC, step by step.
- **"Connect server"** uses a RomM server that you have already.
- **"Transfer games"** puts your games into the right folders of your server, from a folder, a drive or
  the network, and compares a handheld with the server. By cable, or over Wi-Fi where the server runs
  on that PC.

### The app

- **Setup in six steps.** The app finds your server, your games and your emulators.
- **Home** shows each emulator with one mark that says how its saves stand. **Activity** lists what the
  app did.
- **Updates:** the app finds a newer version of itself, and installs it when you press Update.
- **Help** has questions and answers, and one file with the logs that you can share.
- **A dark and a light theme,** and eight colors.
