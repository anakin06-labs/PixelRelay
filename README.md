<p align="center">
  <img src="docs/img/banner.svg" alt="PixelRelay: Disko, a small save disk, carrying a parcel" width="820">
</p>

<h3 align="center">Your save follows you.</h3>

<p align="center">
  PixelRelay keeps your saves and your games in step across your Android handhelds,<br>
  through your own RomM server.<br>
  <b>Open source. No ads. No account. No analytics.</b>
</p>

<p align="center">
  <a href="https://github.com/anakin06-labs/PixelRelay/releases"><img alt="Latest version" src="https://img.shields.io/github/v/release/anakin06-labs/PixelRelay?include_prereleases&label=version&style=flat-square&color=1A1A1A"></a>
  <a href="LICENSE"><img alt="GPL version 3 licence" src="https://img.shields.io/badge/licence-GPL--3.0-1A1A1A?style=flat-square"></a>
</p>

---

## Key features

- **Syncs however you play.** Open a game from any launcher, or straight from
  the emulator. PixelRelay works quietly in the background.
- **Pick up where you left off.** Play on one handheld, carry on with another.
  They never have to be on at the same time.
- **Never lose progress.** Every save is kept with its history. If two saves
  differ, you choose, and the other one is kept.
- **Save states too.** Not only for RetroArch.
- **Finds your saves by itself.** Even when two handhelds use different
  RetroArch cores, each save goes where the game will look for it.
- **Reaches hidden saves, without root.** Some emulators keep them where other
  apps cannot see. [Unlock](#protected-saves) them once.
- **PS2 memory cards, game by game.** One game's save moves, and the rest of
  the card is untouched.
- **Manages your games.** Download a game from your server, or upload one from
  your handheld.

---

## Start here

<table>
  <tr>
    <td></td>
    <td align="center" valign="top" width="31%"><a href="#set-up-the-server"><img src="docs/img/step-1.svg" alt="Step 1: the server, on your PC" width="225"></a><br><b>Set up RomM server</b></td>
    <td align="center" valign="top" width="31%"><a href="#install-the-app"><img src="docs/img/step-2.svg" alt="Step 2: the app, on your handheld" width="225"></a><br><b>Install PixelRelay</b> - It syncs saves and manages games on your device.</td>
    <td align="center" valign="top" width="31%"><a href="#connect-the-app"><img src="docs/img/step-3.svg" alt="Step 3: the app on your handheld connects to the server on your PC" width="225"></a><br><b>Connect the app</b> to your server and point to your games folder. It finds your saves.</td>
  </tr>
  <tr>
    <td><b>What you need</b></td>
    <td valign="top">A PC at home, on Windows 10 or 11.</td>
    <td valign="top">An Android handheld, on Android 13 or newer.<br><br>A <a href="#supported-emulators">supported emulator</a>.</td>
    <td valign="top">The handheld and the server on the same network.<br><br>Your games on the handheld.</td>
  </tr>
  <tr>
    <td><b>Setup guide</b></td>
    <td valign="top">1. Run the auto-setup script.<br>2. Make your RomM account.<br>3. Add your games to RomM.<br><br><p align="center"><a href="#set-up-the-server"><img alt="Read the guide" height="52" src="docs/img/button-guide.svg"></a></p></td>
    <td valign="top">1. Download the APK on your handheld.<br>2. Allow the install when Android asks.</td>
    <td valign="top">1. Connect to RomM.<br>2. Point at your games folder.<br>3. PixelRelay finds your saves.<br><br><p align="center"><a href="#connect-the-app"><img alt="Read the guide" height="52" src="docs/img/button-guide.svg"></a></p></td>
  </tr>
  <tr>
    <td><b>Get it</b></td>
    <td align="center"><a href="https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Server-Setup.cmd"><img alt="Download the server setup" height="68" src="docs/img/button-server.svg"></a></td>
    <td align="center"><a href="https://github.com/anakin06-labs/PixelRelay/releases/latest"><img alt="Download the APK" height="68" src="docs/img/button-download.svg"></a><br><a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Atrue%7D%22%7D"><img alt="Get it on Obtainium" height="68" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png"></a></td>
    <td></td>
  </tr>
</table>

---

<p align="center">
  <img src="docs/img/screen-home.png" alt="PixelRelay's home screen on a 4:3 handheld: a rail of apps, the game last played with Disko playing it on a small television, and the games played lately" width="760">
</p>

- Your saves are kept on your own server, with earlier versions of each.
- You keep the launcher and the emulators you already use.
- Everything is kept by game: its saves, its save states and its file.

> [!NOTE]
> PixelRelay is an independent, unofficial companion to RomM. It is not made
> by, affiliated with or endorsed by the RomM project.

## Why I made it

> **Hey, I'm Aniket.** I love retro handhelds, and I own more of them than I
> can justify.
>
> That's where the trouble started. I'd be deep into a game on one handheld,
> pick up a different one, and my save was back on the first. Copying saves
> around by hand got old fast.
>
> **I didn't want a new launcher. I wanted my saves to follow me.** So I built
> PixelRelay.
>
> It's a passion project. I work on it at weekends, so updates come in
> batches.

<details>
<summary>The longer story</summary>
<br>

I tried the usual answers: Syncthing, RomM, front ends with sync built in. The
front ends do the job, but only if you live inside their app, and I like my
setup the way it is.

PixelRelay also became the home for my game library, because each of my
handhelds carries a different set of games and I was tired of keeping track.

By day I'm a software quality engineer, so breaking things until they work is
the day job too. I design PixelRelay, test every release on my own handhelds,
and build it with Claude as my coding partner.

Android first. Linux handhelds are next, because the little Wi-Fi ones deserve
this too.

</details>

## A look around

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
    <td width="50%"><img src="docs/img/screen-setup.png" alt="The first page of setup: Disko between a handheld and a server"></td>
  </tr>
  <tr>
    <td align="center"><b>Versions</b><br>Every earlier save, one press from being put back.</td>
    <td align="center"><b>Setup</b><br>Five steps, led by Disko.</td>
  </tr>
</table>

**Dark is true black, for OLED screens.** There is a light theme too, and the
accent colour is yours to pick.

<p align="center">
  <img src="docs/img/screen-light.png" alt="An emulator's page in the light theme" width="640">
</p>

## Supported emulators

| System | Works now | Coming soon |
| --- | --- | --- |
| **NES, SNES, Game Boy, GBA, Mega Drive, arcade and other classics** | RetroArch |  |
| **Nintendo 64** | RetroArch<br>Gopher64 | Joey64<br>Mupen64Plus FZ |
| **Nintendo DS** | melonDS<br>WatermelonDS<br>RetroArch | DraStic<br>SeedlessDS |
| **Nintendo 3DS** | Azahar<br>Azahar RF |  |
| **GameCube** | Dolphin<br>RetroArch | Dolphin-MMJR2-VBI |
| **Wii** |  | Dolphin |
| **Wii U** |  | Cemu |
| **Nintendo Switch** |  | Eden<br>Eden Nightly<br>Eden Legacy<br>Citron<br>Lemon<br>Peanuts Native |
| **PlayStation** | RetroArch | ARMSX1<br>DuckStation |
| **PlayStation 2** | ARMSX2<br>NetherSX2 | Play! |
| **PlayStation 3** |  | ARMSX3<br>aPS3e<br>RPCSX |
| **PSP** | PPSSPP<br>RetroArch |  |
| **PS Vita** |  | Vita3K |
| **Dreamcast** | Flycast |  |
| **Sega Saturn** |  | Yaba Sanshiro 2 |
| **Xbox** |  | hakuX<br>xemu |
| **Xbox 360** |  | X360 Mobile<br>Xendroid |
| **Pokémon games** | PokeDaisy |  |
| **Other** |  | ScummVM<br>Pico8 Android<br>Kirikiroid2<br>Swiff |

<details>
<summary>What is synced for each</summary>
<br>

| Emulator | System | What is synced | Game files |
| --- | --- | --- | --- |
| RetroArch | Many | Saves and save states, however RetroArch sorts them into folders | Any |
| RetroArch, PSP games | PSP | The folders PSP games keep inside RetroArch's saves folder | .iso |
| RetroArch, GameCube games | GameCube | The folders GameCube games keep inside RetroArch's saves folder | .iso, .gcm, .rvz, .wia |
| ARMSX2, NetherSX2 | PlayStation 2 | Memory cards, one game at a time; save states (`.p2s`) | .iso |
| PPSSPP | PSP | Each game's save folders; save states (`.ppst`) | .iso |
| Dolphin | GameCube | One file per save (Dolphin's default); save states (`.s00` to `.s99`) | .iso, .gcm, .rvz, .wia |
| Azahar, Azahar RF | Nintendo 3DS | Each game's save data; save states (`.cst`) | .3ds, .cci |
| melonDS, WatermelonDS | Nintendo DS | Each game's `.sav`; save states (`.ml0` to `.ml9`) kept beside it | Any |
| Flycast | Dreamcast | The memory card Flycast keeps for each game; save states (`.state`) | .gdi, .cdi |
| Gopher64 | Nintendo 64 | Each game's save files; save states (`.state0` to `.state9`) | .z64, .n64, .v64 |
| PokeDaisy | Pokémon games | Each game's save; save states (slots 0 to 9) of Game Boy, Advance and DS games | Any |

"Game files" are the kinds of game file a save can be tied to its game from.
"Any" means the save is named after its game, so the kind of file does not
matter.

</details>

New forks of these are recognised without an app update. Missing yours?
[Open an issue](https://github.com/anakin06-labs/PixelRelay/issues).

## Set up the server

PixelRelay keeps your saves on [RomM](https://romm.app), a free server you run
on a computer at home. If you have none, a helper sets one up on a Windows 10
or 11 PC.

1. **Get [`PixelRelay-Server-Setup.cmd`](https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Server-Setup.cmd)
   onto the PC.** Download it there, or in the app choose **Guide** on the
   server step and copy it across by USB.
2. **Double-click it.** Windows asks once for permission. The helper says what
   it is about to do and asks before it installs anything.
3. **Let it work.** It installs Docker Desktop if the PC has none; Windows may
   restart once, and the helper carries on by itself afterwards. If Docker
   asks you to sign in, skip that.
4. **Answer its last question.** It asks whether RomM should start when you
   sign in to Windows. Say yes, and the server is back after every restart.
5. **Make your account** on the page it opens when it is done.
6. **Add your games.** Copy them into the folder the helper names, one folder
   for each console, then choose Scan in RomM.
7. **Pick up your handheld.** PixelRelay finds the new server by itself.

### Your games on the server

Put your games on the server from your PC, all at once: copy them into its
games folder (`library/roms`), one folder for each console (`gba`, `snes`,
`psx`), then scan. This is the way RomM itself recommends, and the only one
that suits a large library. RomM can also upload games through its own page
(your account menu, then **Upload ROMs**), one console at a time, which is
fine for a few.

Copy the **same files** you play on your devices. A game is known by its file,
so a different copy (another region, or a `.zip` against a `.7z`) is a
different game on the server, and its saves do not meet the ones on your
handheld.

A game that is only on a handheld can be uploaded from it: pick it in **Games**,
or press **Upload** on its emulator's page. To have every game you save in go up
by itself, turn on **Automatic game upload** in Settings; it is off until you
do. Two devices with
different games need no first sync between them either; each settles its own
saves, and a save that differs from the server's is asked about on its own.

The helper sets the server up once and then leaves it to you. For your
handhelds to sync, the PC has to be on and you have to be signed in to
Windows. Server not answering? Double-click the helper again: it starts the
server and changes nothing else.

## Install the app

1. On your handheld, download the `.apk` file from the
   [newest release](https://github.com/anakin06-labs/PixelRelay/releases/latest). With [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Atrue%7D%22%7D)
   you get updates too.
2. Open it. If Android asks, allow your browser or file manager to install
   apps.
3. Open PixelRelay and [connect it](#connect-the-app).

You need:

- an Android handheld or phone, on Android 13 or newer;
- at least one emulator or app from the [list above](#supported-emulators);
- the [server](#set-up-the-server) on your home network: RomM, 5.5 or newer.

## Connect the app

Open PixelRelay on the handheld. Disko, the mascot, takes you through six
steps:

1. **Welcome.**
2. **Server.** The app looks for your server on your network; you can also
   type its address. It shows a code: approve it where you are signed in to
   RomM, by scanning it with your phone or opening the address on your PC.
   If the page will not load on your phone, turn off the phone's VPN and mobile
   data for this step.
3. **Access.** Two things Android has to allow: reading your files, and
   running in the background. Three more are offered, each with what it adds.
4. **Games folder.** The folders your games are in. It looks for them;
   **Scan** looks again and **Add** lets you show it one.
5. **Games.** How many games your server holds, and which of this device's
   games it lacks, with the folder each goes in on the server. Copy them on
   your PC and choose **Scan**, or carry on: each one uploads at its first
   save.
6. **Found.** PixelRelay looks for every emulator's saves, in the emulator's
   own storage and where your games are kept, and says what it found. You do
   not point at any saves folder. An emulator whose saves it cannot find yet
   waits: play and save once in it, and it is picked up then.

Setup is the same on your first device and on every one you add. Nothing is
asked about an emulator. RetroArch writes down where it saves, so its folder is
read from its own settings. App storage, where some emulators keep their saves,
is locked by Android; one **Unlock** opens it for all of them (see
[Protected saves](#protected-saves)), and PixelRelay looks there again once it
is open.

**Saves found in two folders** (a copy you made, say) are not asked about:
the folder the emulator saves in next is the one. **If you change where an
emulator saves**, PixelRelay follows it at your next save there. If the app
cannot find an emulator's saves at all because you keep them somewhere unusual,
point at that place on the emulator's own page. An emulator you do not want
synced is turned **Off** on its own page.

After setup the app opens on a status page, and sync carries on in the
background behind one silent notification.

### The status page

One tile for each emulator, with a mark: a check when it is synced, or a cloud that says why it is not:

| Mark | Means |
| --- | --- |
| A check | Every save of this emulator is synced |
| A cloud with an exclamation | Something needs you: open the emulator |
| A cloud with an arrow | On its way: a save syncing, or a game uploading ("Uploading 2 games", "Waiting for Wi-Fi") |
| A cloud struck through | Not on the server: these games, and so their saves, are only on this device |

A tile without a mark is dimmed: the emulator waits for its first save, is
paused, or is off. Tap a tile to see its saves in two parts: what needs you,
and the saves, each with its mark. A game that is not on the server and cannot
upload by itself (automatic upload is off, or the server takes no games from
this device) is not a fault, and nothing asks about it. The **Upload** card on
the emulator's page has all of them, with their size. Below the tiles are the games you
played last. **Games** at the top moves games between the device and your
server; **Activity** is everything the app did.

## Protected saves

Some emulators keep saves in a folder Android hides from other apps. The PS2
emulators, Dolphin, Flycast and Gopher64 are among them. To reach those,
PixelRelay pairs once with the device's own Wireless debugging, using the
six-digit code Android shows. **No cable or computer is involved:** tap
"Unlock" beside the emulator and follow the four steps.

Pairing gives PixelRelay the reach a computer has over USB debugging, and it
uses that only to read and write emulator save folders. Android's "USB
debugging" setting has to stay on for it to work away from Wi-Fi.

## What it does

**It syncs by itself.** A save is sent when you close the game, and a newer
save from another device is put in place when the device wakes or connects.
A clean change never asks for confirmation. Away from home, changes are
recorded and sent when the server is back in reach.

**A save goes where the game will look for it.** Your devices can play a
game with different RetroArch cores and sort saves into different folders.
PixelRelay reads RetroArch's own list of what you played, and puts the save in
the folder that device uses. A copy you made yourself is left alone.

**It stops when something looks wrong.** A save is held back, and you are
asked, when it was wiped or shrank, when it went back to an earlier version,
or when two devices both changed it. Every other game carries on syncing, and
both sides are kept whatever you choose.

**It keeps the versions.** Every game has a page with its file, its saves, and
one timeline of the versions kept on the device (five for each save, or more if
you choose) and on RomM. Any of them can
be put back; the save it replaces is kept first.

**It looks after the games as well.** It finds your games folder and compares
it with RomM. A save cannot sync until its game is on RomM. **Automatic game
upload** in Settings sends each game you have saved in, over Wi-Fi only, with
its save after it; it is off until you turn it on. A library belongs on the
server from your PC ([Your games on the server](#your-games-on-the-server)). An upload that is cut off carries on from where it stopped. Any
other game moves when you ask, on the **Games** page: a game only on the
device can be uploaded, and a game only on RomM downloaded into the folder the
device already uses for that system. Picked games can also wait: **Later**
sends them while the device charges on Wi-Fi, so a large batch goes overnight.
No game is ever downloaded by itself.

### When you open an emulator

Each time an emulator comes to the front, PixelRelay checks your server and
Disko appears at the edge of the screen, over the emulator. He always has
something to say, so you never have to open PixelRelay to find out whether you
can play.

| What you see | What it means | What you do |
| --- | --- | --- |
| Disko with a check mark | Every game of this emulator is in sync | Play |
| Disko with a yellow mark | Not everything of this emulator is in sync | Tap him: PixelRelay opens and says why |
| Disko, a game's name or a number of games, and **Load** | Your server has newer saves | Tap **Load**, then **Restart** |
| Disko with a waiting mark | Your server cannot be reached | Your saves may not be the latest |
| Disko and "Save once" | PixelRelay has not found this emulator's saves yet | Save once in any game: from then on its saves sync |

**The check mark means everything, or it is not shown.** The folder is the one
the emulator really saves in (PixelRelay found its saves there alone, or saw
the emulator save there), every game you have played in it is on your server
and matches it, and nothing is waiting, failed or in need of your decision. One
game short of that and you get the yellow mark instead. A game still on its way
to your server, a paused emulator, or a folder picked by hand that the
emulator has not saved into yet: each of these is the yellow mark.

**Load, then Restart.** A newer save cannot go in while the emulator is
open, because the emulator would write its own copy back over it. So Disko
asks once more with **Restart**. PixelRelay then closes the emulator, puts the
saves in place and opens the emulator again, and Disko says "Saves loaded".
Restart needs the Unlock (see [Protected saves](#protected-saves)); without it
Disko tells you to close the emulator, and the saves go in as soon as you do.

**He stays until you send him away.** After answering he shrinks to the edge
of the screen and fades, out of your way. Drag him anywhere; drag him onto the
**X** that appears at the bottom to send him away. While something needs you,
his words stay open. He also leaves when you leave the emulator. Tapping Disko
opens PixelRelay on that emulator. To switch him off altogether, use Settings,
"When an emulator opens".

**When an emulator starts syncing,** for one PixelRelay had to wait for, Disko
says so for a few seconds and leaves by himself, and a notification stays.

**What he needs.** "Usage", so PixelRelay can see an emulator open, and
"Appear on top", so Disko can be shown over it. Without "Appear on top" the
same answers come as Android's own short messages. Disko cannot be pressed
with a controller while an emulator has it; use the touchscreen.

<details>
<summary><b>More</b></summary>

- **Finds your server** on your network; you can also type its address.
- **Sends a save the moment you close a game,** once you allow "Usage". Without
  it, the save goes about a minute after it was last written.
- **Saves move from the first look.** Where a save here and the one on your
  server differ, you choose; nothing is overwritten.
- **Save states of every supported emulator,** slot by slot. Their folder is
  found from the saves folder, so there is nothing to set up.
- **PlayStation 2 memory cards,** every card in the folder you point at. One
  game can be put back into a card without touching the others.
- **Games on several discs.** A playlist (`.m3u`) and the discs it names, or a
  disc sheet (`.cue`, `.gdi`) and its tracks, are one game: listed once, and
  uploaded and downloaded whole, into one folder on RomM.
- **Game Boy clock files.** A game's clock (`.rtc`) goes with its save.
- **More than one emulator for a system.** Each keeps its own saves, with
  their own history on the server.
- **Pause** sync for the whole device or for one emulator.
- **Covers** from RomM, or the ones ES-DE already downloaded.
- **Search** across every emulator from the home screen.
- **A plain log** of everything the app did.

</details>

## Meet Disko

Disko is the save disk with a face and two feet.
**Whatever Disko is doing, the app is doing.**

Left alone, he sits at a small television and plays the game you played last.
When something needs a decision he says so. Press him and his tray opens, with
one thing to settle at a time.

<p align="center">
  <img src="docs/img/screen-tray.png" alt="Disko's tray: one game whose save was changed on two devices, with a Keep button under each" width="760">
</p>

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
- Saves carry across emulator versions. Save states do not always: a state
  made by one version of an emulator may not load in another, so keep an
  emulator on the same version on your devices if you share states.
  Azahar and Dolphin are the strictest: any other version refuses the state.
- A save state opens only in the emulator, and for RetroArch the core, that
  made it. The newest state of a slot wins on every device; nothing is asked.
- Each emulator's page shows its save states folder, where it can be changed.
- Save states moved by PixelRelay on real devices so far: RetroArch, Azahar,
  ARMSX2 and PokeDaisy. The others follow the emulator's own way of naming
  states and are checked by tests only.
- The layout scales to the screen's aspect ratio. It is checked on 4:3 (Retroid
  Pocket Nova) and 16:9 (AYN Odin 2 Portal).

## Coming later

- More apps: the ones listed as coming soon [above](#supported-emulators).

Two things are goals and are not solved yet:

- **A link between PixelRelay and the emulators.** Today, a save folder
  changed inside an emulator other than RetroArch has to be changed in
  PixelRelay by hand. The
  goal is for PixelRelay to follow it, in one way that works for every
  emulator. A separate piece of code for each emulator would be too much to
  build and keep working, so that is not the plan.
- **Reaching app storage without Wireless debugging.** The Unlock works, but
  it is a workaround for folders Android hides. The goal is a way that needs
  no debugging setting. None has been found yet.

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
It uses [Kadb](https://github.com/flyfishxu/Kadb) and
[ZXing](https://github.com/zxing/zxing), both licensed Apache-2.0.

PixelRelay is not affiliated with or endorsed by RomM, any emulator named
here, or any console maker. It contains no games and no way to get them: use
it with games you own.

<p align="center">
  <img src="docs/img/mascot-asleep.svg" width="56" alt="Disko, asleep">
</p>
