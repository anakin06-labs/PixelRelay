<p align="center">
  <img src="docs/img/banner.svg" alt="PixelRelay: a small orange save disk carrying a parcel" width="820">
</p>

<h3 align="center">Save on one handheld. Carry on from another.</h3>

<p align="center">
  Emulator save sync for Android handhelds, through a
  <a href="https://romm.app">RomM</a> server you host yourself.
</p>

<p align="center"><b>Open source. No ads. No account. No analytics.</b></p>

<p align="center">
  <img alt="Status: pre-alpha" src="https://img.shields.io/badge/status-pre--alpha-FF7A00?style=flat-square">
  <img alt="Android 13 or newer" src="https://img.shields.io/badge/Android-13%2B-1A1A1A?style=flat-square">
  <img alt="RomM 5.5 or newer" src="https://img.shields.io/badge/RomM-5.5%2B-1A1A1A?style=flat-square">
  <a href="LICENSE"><img alt="GPL version 3 licence" src="https://img.shields.io/badge/licence-GPL--3.0-1A1A1A?style=flat-square"></a>
</p>

<p align="center">
  <a href="#what-it-does">What it does</a> ·
  <a href="#emulators">Emulators</a> ·
  <a href="#get-it-running">Get it running</a> ·
  <a href="#limits">Limits</a> ·
  <a href="#build-from-source">Build</a>
</p>

> Hi, I'm Aniket, a senior QA engineer at a phone company and a retro handheld
> collector in my spare time.
>
> I got tired of feeling anxious every time I started a game on one handheld,
> knowing my progress was stuck there unless I moved the saves myself. I read
> up on Syncthing, RomM and how other people manage their saves, and tried
> front ends that sync saves for you. They work, but only inside their own
> app, and I didn't want to be locked into one ecosystem. I wanted to keep the
> setup I already like.
>
> Saves were only half of it. I also wanted one home for my ROM library, where
> each handheld can carry a different set of games. No single tool did all of
> this, so I built it for myself.
>
> Android comes first. Next I'm looking at Linux handhelds, because I don't
> want to carry a big Android device everywhere, and small Wi-Fi handhelds
> deserve the same.
>
> I designed PixelRelay, test every release on my own handhelds, and built it
> with Claude as my coding partner. I work on it on weekends, so updates come
> in batches.

<p align="center">
  <img src="docs/img/screen-home.png" alt="PixelRelay's home screen: the game last played, the mascot playing it on a small television, and the games played lately" width="900">
</p>

PixelRelay is an Android app. It watches the saves your emulators write and
keeps them in step between handhelds: save on one device, and the save is on
the others before you open the game there. The saves pass through your own
RomM server, which also keeps the earlier versions.

You keep the launcher and the emulators you already use. PixelRelay is not a
launcher, and it never sits on top of a game.

> [!NOTE]
> **Pre-alpha, maintained on weekends.** There is no release yet; you build
> the app yourself. It has been tested on one handheld, against RomM 5.5.2.
> Read [Limits](#limits) before you trust it with a save you care about.
>
> PixelRelay is an independent, unofficial companion to RomM. It is not made
> by, affiliated with or endorsed by the RomM project.

## Meet the disk

The save disk is the app's status light. It has a face, two feet and,
so far, no name. Whatever it is doing, the app is doing.

<table>
  <tr>
    <td align="center"><img src="docs/img/mascot-happy.svg" width="84" alt="The disk, blinking"></td>
    <td align="center"><img src="docs/img/mascot-working.svg" width="84" alt="The disk, trotting"></td>
    <td align="center"><img src="docs/img/mascot-carry.svg" width="84" alt="The disk, carrying a parcel"></td>
    <td align="center"><img src="docs/img/mascot-done.svg" width="84" alt="The disk, cheering"></td>
    <td align="center"><img src="docs/img/mascot-alert.svg" width="84" alt="The disk, hopping under an exclamation mark"></td>
    <td align="center"><img src="docs/img/mascot-asleep.svg" width="84" alt="The disk, asleep"></td>
  </tr>
  <tr>
    <td align="center"><b>All synced</b><br>Nothing to do.</td>
    <td align="center"><b>Syncing</b><br>Saves on the move.</td>
    <td align="center"><b>Carrying</b><br>A game going to or from RomM.</td>
    <td align="center"><b>Done</b><br>What you asked for, finished.</td>
    <td align="center"><b>Needs you</b><br>A save is held back.</td>
    <td align="center"><b>Asleep</b><br>Paused, or the server is away.</td>
  </tr>
</table>

On the home screen it lives in the top card. Left alone, it sits at a small
television and plays the game you played last. A yellow mark means "this
wants you"; the app uses yellow for nothing else. Orange is only the default
accent, and Settings lets you change it, along with a dark or light theme.

## A look around

Every picture here is the real app, on a handheld.

<table>
  <tr>
    <td width="50%"><img src="docs/img/screen-retroarch.png" alt="An emulator's page: its systems down the left and its games as covers"></td>
    <td width="50%"><img src="docs/img/screen-game.png" alt="A game's page: its file on the device and on RomM, its save, and its save states"></td>
  </tr>
  <tr>
    <td align="center"><b>An emulator</b><br>Its systems, and the games played in each.</td>
    <td align="center"><b>A game</b><br>Its file, its saves and its save states.</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/img/screen-versions.png" alt="A game's versions: each earlier save with where it is kept and a Restore button"></td>
    <td width="50%"><img src="docs/img/screen-setup.png" alt="The first page of setup, with the mascot beside three short promises"></td>
  </tr>
  <tr>
    <td align="center"><b>Versions</b><br>Every earlier save, one press from being put back.</td>
    <td align="center"><b>Setup</b><br>Five short pages, led by the mascot.</td>
  </tr>
</table>

Dark is true black, for OLED screens. There is a light theme too, and the
accent colour is yours to pick.

<p align="center">
  <img src="docs/img/screen-light.png" alt="The home screen in the light theme" width="640">
</p>

## What it does

**It syncs by itself.**

- A save is sent about a minute after the game stops writing it.
- A newer save from another device is put in place when the device wakes,
  connects, or hears another PixelRelay on the network announce a change.
- A clean change never asks for confirmation.
- Away from home, changes are recorded on the device and sent when the server
  can be reached again.

**It stops when something looks wrong.** A save is held back, and you are
asked, only when:

- the save was wiped, shrank, or was almost completely rewritten, as when a
  new game is started over an old one;
- the save went back to an earlier version;
- two devices both changed it;
- it is no longer on the device.

Every other game carries on syncing, and both sides are kept whatever you
choose. PixelRelay never writes over a file it cannot account for.

**It keeps the versions.** Every game has a page with its file, its saves, and
one timeline of the versions kept on the device and on RomM. Any of them can
be put back; the save it replaces is kept first.

**It works without a server.** With no RomM it still watches your saves and
keeps earlier versions on the device, so a wiped save can be put back. Connect
a server then or later and it syncs between devices too.

**It looks after the games as well.** It finds your games folder by looking,
and compares it with RomM. A game only on the device can be uploaded; a game
only on RomM can be downloaded into the folder the device already uses for
that system. Games move only when you ask, on Wi-Fi, one after another.

<details>
<summary><b>The rest of the list</b></summary>

- **Finds your server.** It looks for RomM on your network; you can also type
  the address. If RomM turns up at a new address on the same network, the app
  asks you before using it.
- **Shows the first sync before it happens.** After connecting, nothing moves
  until the app has compared the device with the server. If saves would arrive
  on the device or differ, you see the list first and can skip any.
- **RetroArch save states.** Every slot, and the automatic one. The newer
  state wins on every device. They move on Wi-Fi only and can be switched off.
- **PlayStation 2 memory cards.** Both card slots are followed, read from the
  emulator's own settings. One card holds many games; RomM keeps each game's
  saves separately, and one game can be put back into a card without touching
  the others.
- **Follows a moved saves folder** where the emulator lets another app read
  its settings. Where it does not, "Change" on the emulator's page points the
  app at the folder.
- **Stops for an emulator that changed.** If an update moves an emulator's
  saves, PixelRelay leaves them completely alone and says so, until it
  recognises the layout again.
- **Pause** sync for the whole device or for one emulator. Changes are still
  recorded while paused.
- **Covers, when they exist.** RomM's cover for a game, or the picture ES-DE
  already downloaded. Nothing is shown in place of a missing one.
- **Lets you correct it.** When a game file is tied to the wrong game on RomM,
  you can pick the right one, say "none", or hand the question back.
- **Search.** One box on the home screen finds a game in any emulator.
- **Start over.** Settings can sign out of RomM and run setup again, or also
  erase everything the app has stored. Neither touches a save file or a game.
- **Shows its work.** There is a plain log of everything the app did. When
  something goes wrong, the About page can save one file of logs to send
  with a bug report, with the server's address and sign-in taken out.

</details>

## Emulators

An emulator is in one of two states: it **works**, or it is marked **Soon**.

"Works" means a real save went the whole way round on a device: out of the
emulator, up to RomM, changed, and back. Reading an emulator's source is not
enough to earn it. A fork that keeps its saves exactly as a tested emulator
does counts as working.

### Works

| Emulator | System | What is synced |
| --- | --- | --- |
| RetroArch | Many | Saves and save states, however RetroArch sorts them into folders |
| RetroArch, PSP and GameCube games | PSP, GameCube | The folders those two systems keep inside RetroArch's saves folder |
| ARMSX2, AetherSX2, NetherSX2 | PlayStation 2 | Memory cards, one game at a time |
| PPSSPP | PSP | Each game's save folders |
| Dolphin | GameCube, Wii | One file per save (Dolphin's default) |
| Azahar, Azahar RF | Nintendo 3DS | Each game's save data |
| Eden, Eden Nightly, Eden Legacy, Citron | Nintendo Switch | Each game's save data, into each device's own profile |
| melonDS | Nintendo DS | The `.sav` beside the game, or in melonDS's own folder |
| Flycast | Dreamcast | The memory card Flycast keeps for each game |
| Gopher64 | Nintendo 64 | Each game's save files |
| PokeDaisy | Pokémon games | Each game's save |

Each emulator's saves are kept apart from every other's, on the device and on
RomM. An emulator is shown under the name it is installed by, so a fork
appears as itself.

### Soon

These are recognised and shown, and their saves are not touched:

Cemu · DuckStation · Mupen64Plus FZ · Play! · aPS3e · RPCSX · Vita3K · xemu ·
ScummVM

The list of emulators is a [file](android/app/src/main/resources/emulators.json),
not code. The app checks this repository for a newer one once a day, so a fork
under a new name is recognised without a new version of the app. A newer list
can only add names; it cannot change how a save is handled. "Emulator list" in
Settings turns the check off.

Missing your emulator? [Open an issue](https://github.com/anakin06-labs/PixelRelay/issues).

## Get it running

You need:

- an Android handheld or phone running Android 13 or newer;
- at least one emulator from the list above;
- optional: a RomM server, 5.5 or newer, with your games scanned in.

There is no download yet. [Build the app](#build-from-source), copy it to the
handheld and open it. Setup has five short pages:

1. **Welcome.**
2. **Files.** Allow access, so the app can read your saves.
3. **Emulators.** One tile for each emulator found. Tap the ones to look after.
4. **Link.** For each one picked, the saves and games folders the app found.
   Change any that is wrong.
5. **RomM.** The app looks for RomM on your network. Pick it, or type its
   address, for example `http://192.168.1.20:8080`. The app shows a code and
   a link: open the link where you are signed in to RomM, check the code and
   approve. Or skip this page and use the app with no server.

After that the home screen is your library: the game you played last with the
mascot beside it saying how sync stands, a search box, the games played most
recently, and a line for each emulator.
Sync carries on in the background behind one silent notification, which has
"Sync now" and "Pause".

### Protected saves

Some emulators keep saves in a folder Android hides from other apps
(`Android/data/...`). The PS2 emulators, Dolphin, Flycast and Gopher64 are
among them. To reach those, PixelRelay pairs once with the device's own
Wireless debugging, using the six-digit code Android shows. No cable or
computer is involved. Tap "Unlock" beside the emulator and follow the four
steps.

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

## Privacy

- PixelRelay has no account of its own, no analytics and no adverts.
- Your saves and games go to your RomM server and nowhere else. The app never
  sees your RomM password; you approve the device in RomM itself.
- The only other thing it fetches is the emulator list from this repository,
  once a day, and that can be switched off.
- Crash reports and logs stay on the device. They go nowhere unless you save
  or share them yourself.
- It talks plain HTTP if that is the address you give it.

## Limits

**What it does not do**

- Save states are synced for RetroArch only.
- Emulators other than RetroArch and the PS2 ones sync only with RomM
  connected.
- The version history on the device lives inside the app's own storage. It is
  not a backup against losing the device or uninstalling the app.
- A save for a game that is not in your RomM library has nowhere to go and
  stays on the device until the game is uploaded.
- It does not install RomM. Setup has a short guide for doing that on a
  computer.
- It reaches your server only where your server can be reached, normally your
  home network.

<details>
<summary><b>Finer print, by emulator</b></summary>

- **Game files the app can match a save to.** `.iso` for PSP; `.3ds` or
  `.cci` for 3DS; a disc image or `.rvz` for GameCube and Wii; an `.nsp` with
  a ticket, or any file with the title's number in square brackets, for
  Switch. A Dreamcast game kept as `.chd` cannot be matched to its save.
- **Dolphin** is read in its default arrangement, one file per save. A single
  memory card file is not. Wii saves follow the same rule but have not met a
  real game yet.
- **RetroArch's GameCube games:** their saves are found, but none has yet
  gone the whole way round.
- **Flycast's** shared memory cards are left alone; only the card it keeps
  for each game is synced. Flycast lets nothing new be made in its folder, so
  a game must have been started once on a device before a save can be put
  there.
- **PPSSPP and Azahar** keep the choice of saves folder where no other app
  can read it. A moved folder is looked for in the usual places; "Change"
  points the app at it.
- **PS2:** RomM must have read each game's code from its disc, which it does
  when it scans.
- **Games made of several files** (a `.cue` with its tracks, a folder) are
  listed but not uploaded or downloaded. The discs of a multi-disc game are
  shown as one game and sent to RomM one disc at a time.
- **Uploading** needs a RomM account that may add games.

</details>

**What is not proven yet**

- Everything has been tried on one handheld only, on Android 13.
- melonDS, Flycast and Gopher64 were each tested with one free homebrew
  title, not a commercial game.
- Two devices announcing changes to each other on one network.
- Pairing for protected saves, and connecting to RomM, as a first-time user
  meets them.
- Behaviour after a long sleep.
- Two of the mascot's moves since the new look: its cheer when a job is done,
  and carrying a game at the screen's edge while the app is closed.
- Following a server to a new address, and the warning shown when a newer
  save is waiting for a game that is open.

## Build from source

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
Copy it to the handheld and open it to install, or install it over USB:

```powershell
adb install app\build\outputs\apk\debug\app-debug.apk
```

This is a test build: it is debuggable, so anyone with USB debugging access to
the device can read the app's data. For everyday use build a release signed
with your own key: put `storeFile`, `storePassword`, `keyAlias` and
`keyPassword` in `android/keystore.properties` (never committed) and run
`.\gradlew :app:assembleRelease`.

### Tests

The part of the app that makes the decisions is plain Kotlin and has its own
tests, including two simulated devices syncing through a simulated server.
They run without the Android SDK:

```powershell
cd android
.\gradlew :core:test
```

### What is where

| Path | What it is |
| --- | --- |
| `android/core` | Finding saves, matching them to games, the sync decisions, the hold rules, the PS2 card reader and the RomM client. Plain Kotlin. |
| `android/app` | The Android app: setup, screens, the background service and protected-folder access. |
| `android/app/src/main/resources/emulators.json` | The list of emulators the app looks for. |
| `docs/img` | The pictures on this page, drawn from the app's own pixels. |
| `src`, `tests`, `pyproject.toml` | An earlier Python prototype from when PixelRelay was planned as a Windows program. Kept as a reference; not part of the app. |

The app's version lives in one place: `versionName` in
[android/app/build.gradle.kts](android/app/build.gradle.kts). Changes are
recorded in [CHANGELOG.md](CHANGELOG.md), and releases are tagged `vX.Y.Z`.

## Licence and credits

PixelRelay is copyright © 2026 anakin06 and released under the
[GNU General Public License, version 3](LICENSE). You may use it, change it
and share it; if you share a changed version, its source must be shared under
the same licence. Versions published before this change were under the MIT
License, and stay so.

The app bundles three typefaces under the
[SIL Open Font License](https://openfontlicense.org), with their licence texts
in `android/app/src/main/assets/licenses`:
[Silkscreen](https://fonts.google.com/specimen/Silkscreen),
[VT323](https://fonts.google.com/specimen/VT323) and
[Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P).
It uses [Kadb](https://github.com/flyfishxu/Kadb), licensed Apache-2.0, to
talk to the device's debugging service.

PixelRelay talks to [RomM](https://github.com/rommapp/romm) through its web
API, and reads and writes the save files of the emulators listed above. It
does not include or modify any of their code.

PixelRelay is an independent project. It is not affiliated with or endorsed
by RomM, any emulator named here, or any console maker. It contains no games
and no way to get them: use it with games you own.

<p align="center">
  <img src="docs/img/mascot-asleep.svg" width="56" alt="The disk, asleep">
</p>
