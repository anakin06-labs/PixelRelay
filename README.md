# PixelRelay

Save sync for Android gaming handhelds, through a RomM server you host yourself.

PixelRelay is an Android app. It keeps your emulator saves in step between
handhelds: save on one device, and the save is on the others before you open
the game there. Your saves pass through your own [RomM](https://romm.app)
server, which also keeps earlier versions. You keep the launcher and emulators
you already use: PixelRelay is not a launcher and never sits on top of a game.

> **Status: pre-alpha.** There is no release yet; you build the app yourself.
> It has been tested on one handheld, against RomM 5.5.2. Read "What is not
> proven yet" before trusting it with saves you care about.

## What it does

- **Works with or without a server.** With no server it watches your saves
  and keeps earlier versions on the device, so a wiped or overwritten save can
  be put back. Connect a RomM server, then or later, and it syncs between
  devices too.
- **Finds your server.** It looks for RomM on your network; you can also type
  the address. If RomM turns up at a new address on the same network, the app
  asks you to confirm it before using it.
- **Shows the first sync before it happens.** After connecting, nothing moves
  until the app has compared the device with the server. If saves would arrive
  on the device or differ, you see the list first and can skip any; otherwise
  it starts by itself.
- **Syncs by itself.** A save is sent about a minute after the game stops
  writing it. A newer save from another device is put in place when the device
  wakes, connects, or hears another PixelRelay on the network announce a change.
  Nothing asks for confirmation when the change is clean.
- **RetroArch saves.** It finds the saves folder itself, on internal storage
  or an SD card, whichever way RetroArch sorts saves into folders. `.srm` and
  the other usual endings (`.sav`, `.dsv`, `.mcr`, `.mcd`, `.eep`, `.sra`,
  `.fla`, `.mpk`, `.brm`, `.bkr`) are recognised.
- **RetroArch save states.** Every slot, and the automatic one. The newer
  state wins on every device and nothing is asked; they move on Wi-Fi only and
  can be switched off.
- **Other emulators, one way for all.** Each is described once: where its
  saves are and which game each save file belongs to. A game's save files then
  travel as one file per game, with the same versions, clashes and restores as
  any save. So far: PPSSPP, Azahar (3DS), PokeDaisy, Dolphin (GameCube and
  Wii), Eden (Switch), melonDS (DS), Flycast (Dreamcast) and Gopher64 (N64),
  with their forks, and RetroArch's own PPSSPP and
  Dolphin cores. Each was checked with a real save before it was switched on;
  an emulator that has not been is shown as "Soon". Saves an emulator keeps in a folder Android hides are reached through
  the same one-time unlock as PS2. Each emulator's saves are kept apart from
  every other's, on the device and on RomM.
- **PlayStation 2 memory cards** in ARMSX2 and AetherSX2, after a one-time
  pairing (see "Protected saves"). Both card slots are followed, read from the
  emulator's own settings. One card holds many games; RomM keeps each game's
  saves separately and puts one game back into a card without touching the
  others. PixelRelay checks the card RomM returns before it replaces yours.
- **Holds a save back and asks you** only when something looks wrong:
  - the save was wiped, shrank, or was almost completely rewritten, as when a
    new game is started over an old one;
  - the save went back to an earlier version;
  - two devices both changed it;
  - it is no longer on the device.

  Other games carry on syncing. Both sides are kept whatever you choose.
  Deleting a save from the server is a separate, confirmed step on the game's
  page.
- **Never writes over a file it cannot account for.** A save arriving for a
  game with no save here is only placed where no file exists, and only when
  one game has that name.
- **Pause** sync for the whole device or for one emulator. Changes are still
  recorded while paused.
- **Works away from home.** Changes are recorded on the device and sent when
  the server can be reached again.
- **You pick the emulators.** Setup shows every emulator it finds as a tile.
  You tap the ones to look after, and each shows what links it: a saves folder
  for RetroArch, the one-time pairing for a PS2 emulator. An emulator that has
  not made its saves yet is shown as needing to be opened once.
- **Manages the game files too.** It finds your games folder (the one holding
  a folder per system) by looking, and compares it with RomM by file name,
  then by contents for small files. The home screen is the library: emulator,
  then system, then game. A game only on the device can be uploaded to RomM; a
  game only on RomM can be downloaded into the folder the device already uses
  for that system. Games move only when you ask, on Wi-Fi, one after another.
- **Covers, when they exist.** RomM's cover for a game it has, or the picture
  ES-DE already downloaded. Nothing is shown in place of a missing one.
- **A page per game, with its versions.** Every game has a page with its file,
  its saves, and one timeline of the versions kept on the device and on RomM.
  Any of them can be put back; the save it replaces is kept first.
- **Lets you correct it.** When the app ties a game file to the wrong game on
  RomM, or to none, you can pick the right one, say "none", or hand the
  question back to the app.
- **Search.** One box on the home screen finds a game in any emulator; each
  emulator's page has its own.
- **Start over.** Settings can sign out of RomM and run setup again, keeping
  the versions on the device, or also erase everything the app has stored.
  Neither touches a save file or a game.
- **Shows its work.** There is a plain log of everything the app did.

## What it does not do

- Save states are synced for RetroArch only.
- Emulators outside RetroArch and the PS2 ones sync only with RomM connected.
  A game's file must be one the app can read the game's code from: `.iso` for
  PSP, `.3ds` or `.cci` for 3DS, a disc image or `.rvz` for GameCube and Wii,
  an `.nsp` with a ticket or any file with the title's number in square
  brackets for Switch. Dolphin is read in its default arrangement, one file
  per save; a single memory card file is not. Wii saves and RetroArch's
  Dolphin core follow the same rule but have not met a real game yet. Eden's
  saves are read from wherever Eden's own settings say they are. PPSSPP and
  Azahar keep that choice where no other app can read it, so a folder moved
  there is looked for in the usual places, and "Change" on the emulator's
  page points the app at it.
- The version history is on the device, inside the app's own storage. It is
  not a backup against losing the device or uninstalling the app.
- Other emulators are recognised and shown, but not synced: Cemu, DuckStation,
  Mupen64Plus and others. Flycast's shared memory cards are left alone; only
  the card it keeps for each game is synced. A Dreamcast game kept as a
  compressed image (`.chd`) cannot be matched to its save.
- A save for a game that is not in your RomM library has nowhere to go and
  stays on the device until the game is uploaded.
- Games made of several files (a `.cue` with its tracks, a folder) are listed
  but not uploaded or downloaded. The discs of a multi-disc game are shown
  as one game, and sent to RomM one disc at a time.
- Uploading needs a RomM account that may add games, and one more approval of
  the device in RomM if it was connected by an earlier version.
- It does not install RomM. Setup has a short guide for doing that on a
  computer.
- It reaches your server only where your server can be reached, normally your
  home network. It talks plain HTTP if that is the address you give it.

## What is not proven yet

- Everything below has been tried on one handheld only. On it, the app has
  replaced a real PS2 memory card to restore one game, on either card slot,
  and uploaded a game to RomM and downloaded one from it.
- Pairing for protected saves, and connecting to RomM, as a first-time user
  does them. The rest of first-time setup has been walked through on that one
  handheld from a cleared app.
- The announcement between two devices on one network.
- Behaviour after long sleep, on other handhelds, and on Android versions
  other than 13.
- Pairing for protected saves as a first-time user sees it.
- Following a server to a new address, and the warning shown when a newer
  save is waiting for a game that is open.

## What you need

- An Android handheld or phone running Android 13 or newer.
- Optional: a RomM server (5.5 or newer) with your games scanned in.
  PixelRelay is written against RomM 5.5.2. For PS2, RomM must have read each game's code from its disc,
  which it does when it scans.
- RetroArch with saves in shared storage or on an SD card, and/or ARMSX2.

## Build and install

You need JDK 17 and the Android SDK. Tell the build where the SDK is, either
with the `ANDROID_HOME` environment variable or with a file named
`android/local.properties` containing one line:

```
sdk.dir=C:\\path\\to\\android-sdk
```

Then build the app:

```powershell
git clone https://github.com/anakin06-labs/PixelRelay.git
cd PixelRelay\android
.\gradlew :app:assembleDebug
```

On Linux or macOS use `./gradlew` in place of `.\gradlew`.

The app is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
This is a test build: it is debuggable, so anyone with USB debugging access to
the device can read the app's data. For everyday use build a release signed
with your own key: put `storeFile`, `storePassword`, `keyAlias` and
`keyPassword` in `android/keystore.properties` (never committed) and run
`.\gradlew :app:assembleRelease`.

Copy the app to the handheld and open it to install, or install it over USB:

```powershell
adb install app\build\outputs\apk\debug\app-debug.apk
```

## Run

Open PixelRelay on the handheld. The setup has five short pages:

1. **Welcome.**
2. **Files.** Allow access, so the app can read your saves.
3. **Emulators.** One tile per emulator found. Tap the ones to look after.
4. **Link.** For each one picked, the saves and games folders the app found.
   Change any that is wrong.
5. **RomM.** The app looks for RomM on your network. Pick it or type
   its address, for example `http://192.168.1.20:8080`. The app shows a code
   and a link: open the link where you are signed in to RomM, check the code
   and approve. The app never sees your RomM password. Or skip this page and
   use the app with no server.

The home screen then shows how sync stands in one word at the top, a search
box, the games played most recently, and a tile per emulator. An emulator's
page lists its games: the ones played, all of them, or the ones not on RomM.
Settings has the server, folders, optional permissions and the two ways to
start over. Sync carries on in the background with one silent notification,
which has "Sync now" and "Pause".

### Protected saves

Some emulators keep saves in a folder Android hides from other apps
(`Android/data/...`). ARMSX2 is one. To sync those, PixelRelay pairs once with
the device's own Wireless debugging, using the six-digit code Android shows.
No cable or computer is involved. Tap "Unlock" beside the emulator on the home
screen and follow the four steps.

Know what this allows before you do it:

- Pairing gives PixelRelay the reach a computer has over USB debugging. It
  uses it only to read and write emulator save folders.
- After each restart the app needs Wi-Fi for a few seconds. It then keeps a
  debugging port open on the device so saves can be reached without Wi-Fi.
- That port needs Android's "USB debugging" setting to stay on. With it off,
  protected saves sync only while on Wi-Fi.
- A device that was never approved gets Android's "Allow USB debugging?"
  prompt, not access. Cancel any such prompt you did not expect, above all on
  public Wi-Fi.

## Tests

The part of the app that makes the decisions is plain Kotlin and has its own
tests, including two simulated devices syncing through a simulated server.
They run without the Android SDK:

```powershell
cd android
.\gradlew :core:test
```

## Layout of this repository

| Path | What it is |
| --- | --- |
| `android/core` | Finding saves, matching them to games, the sync decisions, the hold rules, the PS2 card reader and the RomM client. Plain Kotlin. |
| `android/app` | The Android app: setup, screens, the background service and protected-folder access. |
| `src`, `tests`, `pyproject.toml` | An earlier Python prototype from when PixelRelay was planned as a Windows program. It is kept as a reference for the save rules and the emulator map, and is not part of the app. |

## Versioning

The app's version lives in one place: `versionName` in
[android/app/build.gradle.kts](android/app/build.gradle.kts). Changes are
recorded in [CHANGELOG.md](CHANGELOG.md), and releases are tagged `vX.Y.Z`.

## Licence

PixelRelay is released under the [MIT License](LICENSE).

The app bundles three typefaces under the
[SIL Open Font License](https://openfontlicense.org), with their licence texts
in `android/app/src/main/assets/licenses`:

- [Silkscreen](https://fonts.google.com/specimen/Silkscreen)
- [VT323](https://fonts.google.com/specimen/VT323)
- [Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P)

It uses [Kadb](https://github.com/flyfishxu/Kadb), licensed Apache-2.0, to
talk to the device's debugging service.

PixelRelay talks to these projects but does not include or modify their code:

- [RomM](https://github.com/rommapp/romm), licensed AGPL-3.0. PixelRelay uses
  its web API.
- [RetroArch](https://www.retroarch.com). PixelRelay reads and writes the save
  files it uses.
- ARMSX2. PixelRelay reads and writes its memory card files.

PixelRelay is an independent project and is not affiliated with or endorsed by
any of them.
