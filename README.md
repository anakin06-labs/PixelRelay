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
- **Manages your games.** Download a game from your server, or remove one from
  your handheld to make room. Games are added to the server on the PC.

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
  <img src="docs/img/screen-home.png" alt="PixelRelay on a 4:3 handheld: a tile for each emulator, each with a mark for how its saves stand and the time of the last one" width="760">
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

One layout, fitted to the screen it is on. These are from a 16:9 handheld:

<table>
  <tr>
    <td width="50%"><img src="docs/img/screen-retroarch.png" alt="RetroArch's page: the covers of the games played, each with a green check and the time of its last save"></td>
    <td width="50%"><img src="docs/img/screen-game.png" alt="A game's page: its cover and its game file on the left, and its save history on the right, with a Restore button on each earlier save"></td>
  </tr>
  <tr>
    <td align="center"><b>An emulator</b><br>The games you played, last played first.</td>
    <td align="center"><b>A game</b><br>Its save history. An earlier save is one press away.</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/img/screen-games.png" alt="The Games page: Not on server, Download and Remove, with a tile for each system and how many games it has"></td>
    <td width="50%"><img src="docs/img/screen-setup.png" alt="The first page of setup: Disko between a handheld, a server and a second handheld"></td>
  </tr>
  <tr>
    <td align="center"><b>Games</b><br>Download and remove, by system.</td>
    <td align="center"><b>Setup</b><br>Six steps, led by Disko.</td>
  </tr>
</table>

And these from a 4:3 one:

<table>
  <tr>
    <td width="50%"><img src="docs/img/screen-disko.png" alt="Disko over a running game, saying that its save is synced and when"></td>
    <td width="50%"><img src="docs/img/screen-choose.png" alt="A game whose save was changed on two handhelds, with a Continue button for each save"></td>
  </tr>
  <tr>
    <td align="center"><b>In a game</b><br>Tap Disko to see how your save stands.</td>
    <td align="center"><b>Two different saves</b><br>You choose which one to continue from.</td>
  </tr>
</table>

There is a light theme too, and the accent colour is yours to pick.

<p align="center">
  <img src="docs/img/screen-light.png" alt="RetroArch's page in the light theme" width="640">
</p>

## Supported emulators

| System | Works now | Coming soon |
| --- | --- | --- |
| **NES, SNES, Game Boy, GBA, Mega Drive and other classics** | RetroArch |  |
| **Nintendo 64** | RetroArch<br>Gopher64 | Joey64<br>Mupen64Plus FZ |
| **Nintendo DS** | melonDS<br>WatermelonDS<br>RetroArch | DraStic<br>SeedlessDS |
| **Nintendo 3DS** | Azahar<br>Azahar RF |  |
| **GameCube** | Dolphin<br>RetroArch | Dolphin-MMJR2-VBI |
| **Wii** |  | Dolphin |
| **Wii U** |  | Cemu |
| **Nintendo Switch** | Peanuts Native | Eden<br>Eden Nightly<br>Eden Legacy<br>Citron<br>Lemon |
| **PlayStation** | RetroArch | ARMSX1<br>DuckStation |
| **PlayStation 2** | ARMSX2<br>NetherSX2 | Play! |
| **PlayStation 3** |  | ARMSX3<br>aPS3e<br>RPCSX |
| **PSP** | PPSSPP<br>RetroArch |  |
| **PS Vita** |  | Vita3K |
| **Sega Saturn** |  | Yaba Sanshiro 2 |
| **Xbox** |  | hakuX<br>xemu |
| **Xbox 360** |  | X360 Mobile<br>Xendroid |
| **Pokémon games** | PokeDaisy |  |
| **Arcade** |  | RetroArch |
| **Other** |  | ScummVM<br>Pico8 Android<br>Kirikiroid2<br>Swiff |

<details>
<summary>What is synced for each</summary>
<br>

| Emulator | System | What is synced | Game files |
| --- | --- | --- | --- |
| RetroArch | Many | Saves and save states, however RetroArch sorts them into folders | Any |
| RetroArch, PSP games | PSP | The folders PSP games keep inside RetroArch's saves folder | .iso, .chd, .cso |
| RetroArch, GameCube games | GameCube | The folders GameCube games keep inside RetroArch's saves folder | .iso, .gcm, .rvz, .wia |
| ARMSX2 | PlayStation 2 | Memory cards, one game at a time; save states (`.p2s`) | .iso, .chd, .cso |
| NetherSX2 | PlayStation 2 | Memory cards, one game at a time; save states (`.p2s`) | .iso, .chd |
| PPSSPP | PSP | Each game's save folders; save states (`.ppst`) | .iso, .chd, .cso |
| Dolphin | GameCube | One file per save (Dolphin's default); save states (`.s00` to `.s99`) | .iso, .gcm, .rvz, .wia |
| Azahar, Azahar RF | Nintendo 3DS | Each game's save data; save states (`.cst`) | .3ds, .cci |
| melonDS, WatermelonDS | Nintendo DS | Each game's `.sav`; save states (`.ml0` to `.ml9`) kept beside it | Any |
| Gopher64 | Nintendo 64 | Each game's save files; save states (`.state0` to `.state9`) | .z64, .n64, .v64 |
| Peanuts Native | Nintendo Switch | Each game's save folder, of the first user | .nup |
| PokeDaisy | Pokémon games | Each game's save; save states (slots 0 to 9) of Game Boy, Advance and DS games | Any |

"Game files" are the kinds of game file a save can be tied to its game from.
"Any" means the save is named after its game, so the kind of file does not
matter.

</details>

New forks of these are recognised without an app update. Missing yours?
[Open an issue](https://github.com/anakin06-labs/PixelRelay/issues).

## Set up the server

PixelRelay keeps your saves and games on [RomM](https://romm.app), a free server you run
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

### After the setup finishes

1. **Make your RomM account** on the page that opens. RomM first asks which
   consoles you have games for, and makes a folder for each.
2. **Add your games.** Put them in those folders, in `C:\RomM\library\roms`
   unless you chose another place, then choose **Scan** in RomM.
3. **Connect your handheld.** Open PixelRelay: it finds the new server by itself.

**To open RomM later,** use the **RomM** shortcut the helper puts on the PC's Desktop.

**For your handhelds to sync,** the PC has to be on and you have to be signed in to
Windows.

**Server not answering?** Double-click the helper again. It starts the server and
leaves your games, saves and account as they are.

### Your games on the server

A game is one file, or one folder with all its files in it: its discs, for
example. [RomM's folder guide](https://docs.romm.app/latest/getting-started/folder-structure/)
has the details.

**Have a large or unsorted collection on your PC?** The [game organizer](https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Game-Organizer.cmd)
puts it into RomM's folders for you. Download it, double-click it, and choose your
main game folders. The folders inside them are searched too.

- It tells the console from the file, so the games need not be sorted.
- It keeps discs with their playlist, and Switch updates and DLC with their game.
- It tells you what to fix first, such as an archive to extract or a missing disc.
- It moves only the games that pass every check, after you approve a short summary.
- It moves your games; it does not copy them, unless they are on another drive.
  Only the last run can be undone.
- What it cannot place, such as most arcade games, it asks about or lists for you.

Use the **same files** as on your handheld. A game is known by what is in its file,
so its name does not matter. A different copy (another region, or a `.zip` against
a `.7z`) is a different game, and the two do not share a save.

Games are added to the server on the PC; the app does not upload them. A game
already on a handheld is not downloaded again: once the server has the same
file, the app ties the two together and its save syncs. A game that is only on a
handheld is listed in **Games** under **Not on server**, and its saves stay on
the handheld until the game is added on the PC. Two devices with
different games need no first sync between them either; each settles its own
saves, and a save that differs from the server's is asked about on its own.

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
   your PC and choose **Scan**, or carry on and add them later.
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

One tile for each emulator, with a mark and the time of its last save:

| Mark | Means |
| --- | --- |
| A green check | Every save of this emulator is synced |
| A red exclamation | Something needs you: open the emulator |
| Two orange arrows | On its way: a save syncing |
| A cloud struck through | Not on the server: these games, and so their saves, are only on this device |

A tile without a mark is dimmed: the emulator waits for its first save, or
is off. Tap a tile for its games: **Played** has every game with a save or a
save state, what needs you first and then the last played; **All games** has the
rest as well, A to Z. A game that is not on the server keeps its saves on this
device until the game is added on the PC.
**Recent** at the top is what you played last, in any emulator.
**Games** at the top moves games between the device and your
server; **Activity** is everything the app did.

## Protected saves

Some emulators keep saves in a folder Android hides from other apps. The PS2
emulators, Dolphin and Gopher64 are among them. To reach those,
PixelRelay pairs once with the device's own Wireless debugging, using the
six-digit code Android shows. **No cable or computer is involved:** tap
"Unlock" beside the emulator and follow the four steps.

Pairing gives PixelRelay the reach a computer has over USB debugging. It uses that for:

- reading and writing emulator save folders, and seeing when an emulator writes there
- closing an emulator when you press **Restart**
- staying on when you close the app, on devices whose launcher would stop it
- keeping the pairing, which Android would otherwise forget after a week without use

Android's "USB debugging" setting has to stay on for it to work away from Wi-Fi.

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
asked, when it was wiped, shrank or lost some of its files, when it went back to
an earlier version, or when two devices both changed it. Every other game carries on syncing, and
both sides are kept whatever you choose.

**It keeps the versions.** Every game has a page with one history of its saves
and save states, on the device (five versions of each save, or more if you
choose) and on RomM: each by its file name, with the emulator, the time and the
device it came from. An earlier save can be put back with **Restore**; the save it
replaces is kept first.

**It looks after the games as well.** It finds your games folder and compares
it with RomM. A save cannot sync until its game is on RomM. Games are added to the
server from your PC ([Your games on the server](#your-games-on-the-server)); the app does not upload them.
A game moves only when you ask, on the **Games** page: a game only on RomM is
downloaded into the folder the device already uses for that system, and a
download that is cut off carries on from where it stopped. A game only on the
device is listed under **Not on server**; its saves stay on the device until
the game is added on the PC. **Queue** lists every download, each with Cancel,
and Retry for one that failed. **Remove** makes room: it takes a game off this device once the server
has confirmed it holds the same files, and leaves its save in place.
No game is ever downloaded by itself.

### When you open an emulator

While an emulator is open, Disko is at the edge of the screen. He shows how the
save of the game you are playing stands, and nothing pops up over your game.

| What you see | What it means | What you do |
| --- | --- | --- |
| Disko, faded | The save is safe | Play |
| Disko with a moving arrow | The save is uploading or downloading | Nothing |
| Disko with three grey dots | The save waits, for example because your server cannot be reached | Nothing: it goes by itself |
| Disko, bright, with a red mark | A newer save, a conflict, or a game that is not on your server | Tap him |

**Tap him** for the game's name, how its save stands and when it last synced,
with one button when there is something to do. The save syncs a few seconds after
the game writes it, while the emulator is still open.

**Load, then Restart.** A newer save cannot go in while the emulator is open,
because the emulator would write its own copy back over it. After **Load**, Disko
asks with **Restart**: PixelRelay closes the emulator, puts the save in place and
opens the emulator again. Restart needs the Unlock (see
[Protected saves](#protected-saves)); without it, close the emulator and the save
goes in.

**Move him** by dragging. Pushed to the edge, only a sliver stays, in the colour
of how things stand; pull it and he is back. He leaves when you leave the
emulator. To turn him off, use Settings, "Status overlay". Sync goes on either
way.

**What he needs.** "Usage", so PixelRelay can see an emulator open, and
"Appear on top", so Disko can be shown over it. Without "Appear on top", what
needs you is said in Android's own short messages. Disko is for the touchscreen.

<details>
<summary><b>More</b></summary>

- **Finds your server** on your network; you can also type its address.
- **Sends a save the moment you close a game,** once you allow "Usage". Without
  it, the save goes a few seconds after it was last written.
  A PlayStation 2 memory card needs "Usage" or the unlock: a newer save is put on it only
  when PixelRelay can see that the emulator is closed.
- **Saves move from the first look.** Where a save here and the one on your
  server differ, you choose; nothing is overwritten.
- **Save states of every supported emulator that has them,** slot by slot. Their folder is
  found from the saves folder, so there is nothing to set up.
- **PlayStation 2 memory cards,** every card file the emulator has. One game can
  be put back into a card without touching the others.
- **Games on several discs.** A playlist (`.m3u`) and the discs it names, or a
  disc sheet (`.cue`, `.gdi`) and its tracks, are one game: listed once, and
  downloaded and removed whole.
- **Game Boy clock files.** A game's clock (`.rtc`) goes with its save.
- **More than one emulator for a system.** Each keeps its own saves, with
  their own history on the server.
- **Pause** sync for the whole device, or turn it off for one emulator.
- **Covers** from RomM.
- **Search** across every emulator, from the home screen and from Games.
- **Activity** by day, narrowed to problems, saves or games.
- **Your devices**, each with when it last sent a save.

</details>

## Meet Disko

Disko is the save disk with a face and two feet.
**Whatever Disko is doing, the app is doing.**

He stands in the top corner of every page, and at the edge of the screen while
an emulator is open.
When something needs a decision he says so. Press him and his tray opens, with
one thing to settle at a time.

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
- Once a day the app downloads the list of emulators it knows from this project's
  GitHub page. Nothing about you or your games is sent with that.
- Crash reports and logs stay on the device unless you save or share them
  yourself.

## Good to know

- Syncing between devices needs your RomM server, which the app reaches on
  your home network.
- A save follows its game: the game has to be in your RomM library.
- Memory cards that several games share are synced for PlayStation 2 only, as
  card files. Dolphin's single memory card file, folder cards on PlayStation 2
  and the Dreamcast's shared card are not.
- Saves carry across emulator versions. Save states do not always: a state
  made by one version of an emulator may not load in another, so keep an
  emulator on the same version on your devices if you share states.
  Azahar and Dolphin are the strictest: any other version refuses the state.
- A save state opens only in the emulator, and for RetroArch the core, that
  made it. The newest state of a slot wins on every device; nothing is asked.
- Each emulator's page shows its save states folder, where it can be changed.
- Save states moved by PixelRelay on real devices so far: RetroArch, Azahar,
  ARMSX2, NetherSX2, PPSSPP, Dolphin, melonDS, Gopher64 and PokeDaisy.
  Peanuts Native has no save states.
- The layout scales to the screen's aspect ratio. It is checked on 4:3 (Retroid
  Pocket Nova) and 16:9 (AYN Odin 2 Portal).

## Coming later

- More apps: the ones listed as coming soon [above](#supported-emulators).

One thing is a goal and is not solved yet:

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
