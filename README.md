<p align="center">
  <img src="docs/img/banner.svg" alt="PixelRelay: Disko, a small save disk, carrying a parcel" width="820">
</p>

<h3 align="center">Save on one handheld. Carry on from another.</h3>

<p align="center">
  Emulator save sync for Android handhelds, through a
  <a href="https://romm.app">RomM</a> server you host yourself.<br>
  <b>Open source. No ads. No account. No analytics.</b>
</p>

<p align="center">
  <a href="https://github.com/anakin06-labs/PixelRelay/releases"><img alt="Download the APK" height="64" src="docs/img/button-download.svg"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Atrue%7D%22%7D"><img alt="Get it on Obtainium" height="64" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png"></a>
</p>

<p align="center">
  <a href="https://github.com/anakin06-labs/PixelRelay/releases"><img alt="Latest version" src="https://img.shields.io/github/v/release/anakin06-labs/PixelRelay?include_prereleases&label=version&style=flat-square&color=1A1A1A"></a>
  <a href="LICENSE"><img alt="GPL version 3 licence" src="https://img.shields.io/badge/licence-GPL--3.0-1A1A1A?style=flat-square"></a>
</p>

<p align="center">
  <a href="#what-it-does">What it does</a> ·
  <a href="#emulators">Emulators</a> ·
  <a href="#install">Install</a> ·
  <a href="#set-it-up">Set it up</a> ·
  <a href="#privacy">Privacy</a>
</p>

---

> **Hey, I'm Aniket.** I love retro handhelds, and I own more of them than I
> can justify.
>
> That's where the trouble started. I'd be deep into a game on one handheld,
> pick up a different one, and my save was back on the first. Copying saves
> around by hand got old fast.
>
> **I didn't want a new launcher. I wanted my saves to follow me.** So I built
> PixelRelay.

<details>
<summary>The longer story</summary>
<br>

I tried the usual answers: Syncthing, RomM, front ends with sync built in. The
front ends do the job, but only if you live inside their app, and I like my
setup the way it is.

PixelRelay also became the home for my game library, because each of my
handhelds carries a different set of games and I was tired of keeping track.

By day I'm a software QA engineer at a phone company, so breaking things until
they work is the day job too. PixelRelay is my weekend project: I design it,
test every release on my own handhelds, and build it with Claude as my coding
partner. Updates come in batches.

Android first. Linux handhelds are next, because the little Wi-Fi ones deserve
this too.

</details>

---

<p align="center">
  <img src="docs/img/screen-home.png" alt="PixelRelay's home screen: the game last played, Disko playing it on a small television, and the games played lately" width="900">
</p>

**PixelRelay keeps your emulator saves in step between handhelds.** Save on
one device, and the save is on the others before you open the game there.

- Your saves pass through your own RomM server, which keeps earlier versions
  too.
- You keep the launcher and the emulators you already use.
- It is not a launcher, and it never sits on top of a game.

> [!NOTE]
> PixelRelay is an independent, unofficial companion to RomM, maintained at
> weekends. It is not made by, affiliated with or endorsed by the RomM
> project.

## Meet Disko

Disko is the save disk with a face and two feet.
**Whatever Disko is doing, the app is doing.**

Left alone, he sits at a small television and plays the game you played last.

<table>
  <tr>
    <td align="center"><img src="docs/img/mascot-happy.svg" width="84" alt="Disko, blinking"></td>
    <td align="center"><img src="docs/img/mascot-working.svg" width="84" alt="Disko, trotting"></td>
    <td align="center"><img src="docs/img/mascot-carry.svg" width="84" alt="Disko, carrying a parcel"></td>
    <td align="center"><img src="docs/img/mascot-done.svg" width="84" alt="Disko, cheering"></td>
    <td align="center"><img src="docs/img/mascot-alert.svg" width="84" alt="Disko, hopping under an exclamation mark"></td>
    <td align="center"><img src="docs/img/mascot-asleep.svg" width="84" alt="Disko, asleep"></td>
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
    <td width="50%"><img src="docs/img/screen-setup.png" alt="The first page of setup, with Disko beside three short promises"></td>
  </tr>
  <tr>
    <td align="center"><b>Versions</b><br>Every earlier save, one press from being put back.</td>
    <td align="center"><b>Setup</b><br>Five short pages, led by Disko.</td>
  </tr>
</table>

**Dark is true black, for OLED screens.** There is a light theme too, and the
accent colour is yours to pick.

<p align="center">
  <img src="docs/img/screen-light.png" alt="The home screen in the light theme" width="640">
</p>

## What it does

**It syncs by itself.** A save is sent about a minute after the game stops
writing it, and a newer save from another device is put in place when the
device wakes or connects. A clean change never asks for confirmation. Away
from home, changes are recorded and sent when the server is back in reach.

**It stops when something looks wrong.** A save is held back, and you are
asked, when it was wiped or shrank, when it went back to an earlier version,
or when two devices both changed it. Every other game carries on syncing, and
both sides are kept whatever you choose.

**It keeps the versions.** Every game has a page with its file, its saves, and
one timeline of the versions kept on the device and on RomM. Any of them can
be put back; the save it replaces is kept first.

**It works without a server.** With no RomM it still watches your saves and
keeps earlier versions on the device. Connect a server then or later and it
syncs between devices too.

**It looks after the games as well.** It finds your games folder and compares
it with RomM. A game only on the device can be uploaded; a game only on RomM
can be downloaded into the folder the device already uses for that system.
Games move when you ask, on Wi-Fi.

<details>
<summary><b>More</b></summary>

- **Finds your server** on your network; you can also type its address.
- **Shows the first sync before it happens,** so you can look over what will
  move and skip anything.
- **RetroArch save states,** every slot and the automatic one, on Wi-Fi.
- **PlayStation 2 memory cards,** both slots. One game can be put back into a
  card without touching the others.
- **Follows a saves folder you moved,** or lets you point it at one.
- **Pause** sync for the whole device or for one emulator.
- **Covers** from RomM, or the ones ES-DE already downloaded.
- **Search** across every emulator from the home screen.
- **A plain log** of everything the app did.

</details>

## Emulators

An emulator is listed as working once a real save has gone the whole way
round on a device: out of the emulator, up to RomM, changed, and back.

| Emulator | System | What is synced |
| --- | --- | --- |
| RetroArch | Many | Saves and save states, however RetroArch sorts them into folders |
| RetroArch, PSP games | PSP | The folders PSP games keep inside RetroArch's saves folder |
| ARMSX2, AetherSX2, NetherSX2 | PlayStation 2 | Memory cards, one game at a time |
| PPSSPP | PSP | Each game's save folders |
| Dolphin | GameCube | One file per save (Dolphin's default) |
| Azahar, Azahar RF | Nintendo 3DS | Each game's save data |
| Eden, Eden Nightly, Eden Legacy, Citron | Nintendo Switch | Each game's save data |
| melonDS | Nintendo DS | Each game's `.sav` |
| Flycast | Dreamcast | The memory card Flycast keeps for each game |
| Gopher64 | Nintendo 64 | Each game's save files |
| PokeDaisy | Pokémon games | Each game's save |

**Coming soon:** Cemu · DuckStation · Mupen64Plus FZ · Play! · aPS3e · RPCSX ·
Vita3K · xemu · ScummVM

New forks of these emulators are recognised without an app update. Missing
your emulator? [Open an issue](https://github.com/anakin06-labs/PixelRelay/issues).

## Install

**Get the newest version from the
[Releases page](https://github.com/anakin06-labs/PixelRelay/releases)**, or
use the Obtainium button at the top of this page to get updates too.

1. On your handheld, download the `.apk` file from the newest release.
2. Open it. If Android asks, allow your browser or file manager to install
   apps.
3. Open PixelRelay and follow the setup below.

You need:

- an Android handheld or phone, on Android 13 or newer;
- at least one emulator from the [list above](#emulators);
- a RomM server, 5.5 or newer, to carry saves between devices.

No server yet? The app still keeps earlier versions of your saves on the
device, and you can connect one later.

## Set it up

Open PixelRelay on the handheld. Setup has five short pages:

1. **Welcome.**
2. **Files.** Allow access, so the app can read your saves.
3. **Emulators.** One tile for each emulator found. Tap the ones to look after.
4. **Link.** For each one picked, the saves and games folders the app found.
   Change any that is wrong.
5. **RomM.** The app looks for RomM on your network. Pick it, or type its
   address. The app shows a code and a link: open the link where you are
   signed in to RomM, check the code and approve. Or skip this page and use
   the app with no server.

After that the home screen is your library, and sync carries on in the
background behind one silent notification.

### Protected saves

Some emulators keep saves in a folder Android hides from other apps. The PS2
emulators, Dolphin, Flycast and Gopher64 are among them. To reach those,
PixelRelay pairs once with the device's own Wireless debugging, using the
six-digit code Android shows. **No cable or computer is involved:** tap
"Unlock" beside the emulator and follow the four steps.

Pairing gives PixelRelay the reach a computer has over USB debugging, and it
uses that only to read and write emulator save folders. Android's "USB
debugging" setting has to stay on for it to work away from Wi-Fi.

## Privacy

- PixelRelay has no account of its own, no analytics and no adverts.
- **Your saves and games go to your RomM server and nowhere else.** The app never
  sees your RomM password; you approve the device in RomM itself.
- Crash reports and logs stay on the device unless you save or share them
  yourself.

## Good to know

- Syncing between devices needs your RomM server, which the app reaches on
  your home network.
- A save follows its game: the game has to be in your RomM library.
- Save states sync for RetroArch.

## Help

Found a problem? In the app, open **Settings, then About, then "Save logs"**. It
writes one file with what the app was doing, with your server's address and
sign-in taken out. Attach it to
[an issue](https://github.com/anakin06-labs/PixelRelay/issues).

## Licence and credits

PixelRelay is copyright © 2026 anakin06 and released under the
[GNU General Public License, version 3](LICENSE). You may use it, change it
and share it; if you share a changed version, its source must be shared under
the same licence.

The app bundles three typefaces under the
[SIL Open Font License](https://openfontlicense.org):
[Silkscreen](https://fonts.google.com/specimen/Silkscreen),
[VT323](https://fonts.google.com/specimen/VT323) and
[Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P).
It uses [Kadb](https://github.com/flyfishxu/Kadb), licensed Apache-2.0.

PixelRelay is not affiliated with or endorsed by RomM, any emulator named
here, or any console maker. It contains no games and no way to get them: use
it with games you own.

<p align="center">
  <img src="docs/img/mascot-asleep.svg" width="56" alt="Disko, asleep">
</p>
