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
  <a href="https://github.com/anakin06-labs/PixelRelay/releases"><img alt="Latest version" src="https://img.shields.io/github/v/release/anakin06-labs/PixelRelay?label=version&style=flat-square&color=1A1A1A"></a>
  <a href="LICENSE"><img alt="GPL version 3 license" src="https://img.shields.io/badge/license-GPL--3.0-1A1A1A?style=flat-square"></a>
</p>

<p align="center">
  <img src="docs/img/home.png" alt="Home: a row of emulator cards, each with how its saves stand; ARMSX2 is highlighted" width="820">
</p>

<p align="center">
  <a href="#start-here">Start here</a> ·
  <a href="#supported-emulators">Supported emulators</a> ·
  <a href="#frequently-asked-questions">FAQ</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="docs/HELP.md">All questions and answers</a> ·
  <a href="CONTRIBUTING.md">Contributing</a>
</p>

---

## What it is

**PixelRelay syncs your saves without changing how you play.**

Keep your launcher, your folders and your emulators just as they are. Play on one
handheld, pick up another, and carry on where you left off.

- **It works with any setup.** Use any front end or none, and sort your games however
  you like.
- **It knows a game by its file.** Rename a game or move it, and its save still finds it.
- **It runs by itself.** Set it up once, and you won't need to open it again.

> [!NOTE]
> PixelRelay is an independent, unofficial companion to RomM. It is not made
> by, affiliated with or endorsed by the RomM project.

## Key features

- **Syncs however you play.** Open a game from any front end, or straight from
  the emulator. PixelRelay works quietly in the background.
- **Pick up where you left off.** Play on one handheld, carry on with another.
  They never have to be on at the same time.
- **Play from any folder,** with any launcher or none: PixelRelay recognizes the game and syncs its save.
  A folder it does not find by itself is added in **Settings**, **Games**, with **Add folder**.
- **Go back to an earlier save.** Several earlier versions of each save are kept. If two
  saves differ, you choose, and the other one is kept.
- **Save states too,** for nine of the ten [supported emulators](#supported-emulators).
  A save state opens in the same version of the emulator that made it; the save itself
  has no such limit. Peanuts Native has no save states.
- **Finds your saves by itself.** You are asked for a folder only when they cannot be found. Even when two handhelds use different
  RetroArch cores, each save goes where the game will look for it.
- **Reaches hidden saves, without root.** Some emulators keep them where other
  apps cannot see. [Unlock](#protected-saves) them once.
- **PS2 memory cards, game by game.** One game's save moves, and the rest of
  the card is untouched.
- **Manages your games.** Download a game from your server, or delete one from
  your handheld to make room. [PixelRelay Helper](#add-your-games), on the PC,
  puts games into the right folders of your server, and of your handheld.

## Start here

<table>
  <tr>
    <td></td>
    <td align="center" valign="top" width="31%"><a href="#set-up-the-server"><img src="docs/img/step-1.svg" alt="Step 1: the server, on your PC" width="225"></a><br><b>Set up RomM server</b></td>
    <td align="center" valign="top" width="31%"><a href="#install-the-app"><img src="docs/img/step-2.svg" alt="Step 2: the app, on your handheld" width="225"></a><br><b>Install PixelRelay</b> - It syncs saves and manages games on your device.</td>
    <td align="center" valign="top" width="31%"><a href="#connect-the-app"><img src="docs/img/step-3.svg" alt="Step 3: the app on your handheld connects to the server on your PC" width="225"></a><br><b>Connect the app</b> to your server. It finds your games and your saves.</td>
  </tr>
  <tr>
    <td><b>What you need</b></td>
    <td valign="top">A Windows PC at home that is on, and signed in to Windows, when your handhelds sync. PixelRelay Helper checks whether it can run the server.<br><br>Or a RomM server <a href="#if-you-have-a-romm-server-already">you have already</a>, version 5.5 or newer.</td>
    <td valign="top">An Android handheld, on Android 13 or newer.<br><br>A <a href="#supported-emulators">supported emulator</a>.</td>
    <td valign="top">The handheld and the server on the same network.<br><br>Your games on the server. A save syncs once the server has its game.</td>
  </tr>
  <tr>
    <td><b>What you do</b></td>
    <td valign="top">1. Open PixelRelay Helper on the PC and choose <b>Set up server</b>.<br>2. Make your RomM account.<br>3. Choose <b>Transfer games</b>.<br><br><p align="center"><a href="#set-up-the-server"><img alt="Read the guide" height="52" src="docs/img/button-guide.svg"></a></p></td>
    <td valign="top">1. Download the APK on your handheld.<br>2. Allow the install when Android asks.</td>
    <td valign="top">1. Allow access.<br>2. Connect to RomM.<br>3. Set up the game library.<br>4. Press Sync.<br><br><p align="center"><a href="#connect-the-app"><img alt="Read the guide" height="52" src="docs/img/button-guide.svg"></a></p></td>
  </tr>
  <tr>
    <td><b>Get it</b></td>
    <td align="center"><a href="https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.exe"><img alt="Download PixelRelay Helper" height="68" src="docs/img/button-server.svg"></a></td>
    <td align="center"><a href="https://github.com/anakin06-labs/PixelRelay/releases/latest"><img alt="Download the APK" height="68" src="docs/img/button-download.svg"></a><br><a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D"><img alt="Get it on Obtainium" height="68" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png"></a></td>
    <td></td>
  </tr>
</table>

## Frequently asked questions

**Does it need root?**
No. For emulators whose saves Android hides, a one-time [Unlock](#protected-saves) is enough.

**Which devices does it run on?**
Android handhelds with Android 13 or newer. There is no version for iOS, Windows or Linux handhelds.

**Does it come with games?**
No. PixelRelay contains no games and no system files, and does not link to any. It works with the files
you already have.

**Can it lose my save?**
It is built not to. A save that looks wiped or much smaller is held back until you decide, the save
that is replaced is kept first, and the app has no option to delete one. No software is free of faults, so
keep a copy of your own of any save you could not bear to lose.

**What happens to the saves I already have?**
They stay where they are, and are sent to your server at the end of setup. If the server has a different
save of the same game, you choose which one to go on with, and the other one is kept as well.

**Do I have to use one front end or launcher?**
No. PixelRelay follows the emulators, so it does not matter how a game is started.

**I have a RomM server already. Is anything on it changed?**
Its settings stay as they are. PixelRelay adds the saves it syncs, and games only when you copy them.

**My emulator is not on the list. Can it be added?**
[Ask for it](https://github.com/anakin06-labs/PixelRelay/issues/new/choose). An emulator is added once a save of its own
has gone from one handheld to another and back.

**Who makes PixelRelay, and is AI used?**
One person, with an AI model as a coding partner. See [About the author](#about-the-author).

### More questions and answers

| | |
| --- | --- |
| **[Quick answers](docs/HELP.md#quick-answers)** | [My save did not arrive](docs/HELP.md#my-save-did-not-arrive-on-the-other-handheld) · [What "Not synced" means](docs/HELP.md#what-does-not-synced-mean) · [My game is not listed](docs/HELP.md#my-game-is-not-listed) · [Report a problem](docs/HELP.md#how-do-i-report-a-problem) |
| **[Start](docs/HELP.md#start)** | [What it costs](docs/HELP.md#what-does-it-cost) · [Do I need a PC?](docs/HELP.md#do-i-need-a-pc) · [Windows warns me about the helper](docs/HELP.md#windows-warns-me-about-pixelrelay-helper) · [Add a second handheld](docs/HELP.md#how-do-i-add-a-second-handheld) |
| **[Server](docs/HELP.md#server)** | [Does the PC have to stay on?](docs/HELP.md#does-the-pc-have-to-stay-on) · [Away from home](docs/HELP.md#what-happens-away-from-home) · [Server not reached](docs/HELP.md#the-app-says-server-not-reached) · [Update the server](docs/HELP.md#how-do-i-update-the-server) |
| **[Saves](docs/HELP.md#saves)** | [When a save is sent](docs/HELP.md#when-is-a-save-sent) · [Two different saves](docs/HELP.md#there-are-two-different-saves-which-one-do-i-choose) · [Get an earlier save back](docs/HELP.md#how-do-i-get-an-earlier-save-back) · [Save states](docs/HELP.md#do-save-states-sync) |
| **[Games](docs/HELP.md#games)** | [How games get onto the server](docs/HELP.md#how-do-games-get-onto-the-server) · [What "Missing on server" means](docs/HELP.md#what-does-missing-on-server-mean) · [Does deleting a game delete its save?](docs/HELP.md#does-deleting-a-game-delete-its-save) |
| **[Emulators](docs/HELP.md#emulators)** | [Why Unlock is needed](docs/HELP.md#why-does-an-emulator-need-unlock) · [Locked after a restart](docs/HELP.md#my-emulators-are-locked-after-a-restart) · [Stop syncing an emulator](docs/HELP.md#how-do-i-stop-syncing-an-emulator) |
| **[The app](docs/HELP.md#the-app)** | [What each permission is for](docs/HELP.md#what-is-each-permission-for) · [Why it keeps running](docs/HELP.md#why-does-the-app-keep-running) · [What a shared log contains](docs/HELP.md#what-does-a-shared-log-contain) |

## Set up the server

PixelRelay keeps your saves and games on [RomM](https://romm.app), a server you run
on a computer at home. If you have none, PixelRelay Helper, a small
program for a Windows PC, sets one up there. It is opened, used and closed.

1. **Get [`PixelRelay-Helper.exe`](https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.exe) onto the PC.**
   Download it there, with the PC's browser.
2. **Open it and choose Set up server.** It is not signed, so Windows may show
   **Windows protected your PC**: choose **More info**, then **Run anyway**. Where Windows'
   Smart App Control is on, it may not open at all.
3. **Choose where the server keeps your games and saves.** It looks whether the
   folder and the PC can do it, and says so when they cannot.
4. **Read the installation steps,** accept Docker's terms, and press **Install**.

| Step | What it is for |
| --- | --- |
| Enable virtualization | Docker needs it to run. Your PC may have to restart. |
| Install Docker | The program your server runs in. |
| Set up RomM | The server itself. It keeps your games and saves. |
| Create account | You sign in to your server with it. |

**Options** has **Start with Windows** and **Handheld access**. Leave both on, unless the
server is for this PC alone.

**After a restart,** open PixelRelay Helper again and choose **Set up server**. It goes on
where it was. The same goes for when you closed it.

**A server or a Docker that is there already** is used as it is. Nothing in it is changed.

The handhelds find the server by themselves. **Set up server** shows its address whenever you
need it. For your handhelds to sync, the PC has to be on and you have to be signed in to Windows.

### If you have a RomM server already

PixelRelay connects to it in the same way. It needs RomM 5.5 or newer. For your games, open
PixelRelay Helper on a Windows PC and choose **Connect server**. RomM on that PC is found by itself:
press **This PC**. For RomM on a NAS or another PC give the address you use in the browser, and RomM's
library folder. Nothing on that server is set up or changed.

> [!NOTE]
> PixelRelay was tried with RomM on a Windows PC. It was not tried with RomM on a NAS.

## Add your games

A save syncs once your server has its game. The app itself sends no game to the server, so
the games come from a PC: with **Transfer games** in PixelRelay Helper, or by your own copy into
[RomM's folders](https://docs.romm.app/latest/getting-started/folder-structure/).

**Add to server** takes games from a folder on the PC, a drive or the network.

1. Choose where your games are: **This PC**, **NAS or network** or **USB drive**. They need not be sorted: the helper tells the
   console from what is in the file.
2. Look at what was found, by console. **Show** has the files that are left out, each with its reason,
   and asks about a folder whose console it cannot tell.
3. Press **Copy**, or **Move**. A move deletes a game from its old folder only once its copy on the
   server was compared and is the same.

**Sync with handheld** compares a handheld with the server.

1. Choose **USB cable** or **Wi-Fi**, and then your handheld. **By cable:** connect it, unlock it,
   and choose **File transfer** on it. **Over Wi-Fi:** open **Use helper** in PixelRelay, under
   **Settings**, **Games**, **Set up game library**. Wi-Fi works on the PC your server runs on. With a server on
   a NAS or another PC, use the cable.
2. Press **Upload** for the games your server lacks, or **Download** for those your handheld lacks.

Games go both ways for every console PixelRelay Helper knows, also where no emulator for it is
synced. Saves are synced for the [supported emulators](#supported-emulators) alone.

Nothing on your server or your handheld is replaced or deleted, and no save is touched. RomM lists
new games after a scan. The app asks for one while **Set up game library** is open; without the app, start it in RomM.

**On a handheld,** download games in the app: whole consoles in **Set up game library**, or single
games under an emulator's tab **On server**. No game is ever downloaded by itself.

A game your server lacks is gray in the app, with the badge **Missing on server**. It stays on the
handheld as it is, and its saves are not synced until the server has the same file.

## Install the app

1. On your handheld, download the `.apk` file from the
   [newest release](https://github.com/anakin06-labs/PixelRelay/releases/latest). With [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D)
   you get updates too.
2. Open it. If Android asks, allow your browser or file manager to install
   apps.
3. Open PixelRelay and [connect it](#connect-the-app).

**Updates.** PixelRelay finds a newer version of itself. A card on Home says
**Update ready**, and **Settings, then More, then About** has it too: press
**Update**. The first time, Android asks whether PixelRelay may install apps.
The app checks that the file is the project's own before it is installed, and
your folders, saves and sign-in stay. You can also install the newest `.apk`
over the one you have, as in step 1.

The app is in English.

## Connect the app

Open PixelRelay on the handheld. Disko, the mascot, takes you through six
steps:

1. **Welcome.**
2. **Access.** Two things Android has to allow: **Files**, to read saves and
   games, and **Background**, to sync while you play. Three more are
   recommended, each with what it adds: **Notifications**, **Over other apps**
   and **Usage access**. Without **Usage access** PixelRelay is not told that you left a game:
   saves of every emulator but RetroArch then go up later, up to 15 minutes, unless you
   open PixelRelay.
3. **Server.** The app looks for your server on your network; you can also
   type its address. It shows a code. **Open here** opens RomM's page in the
   browser, or scan the QR code with your phone on the same Wi-Fi, with its VPN off; sign in there and approve the code. With no server yet, **I need a server** says
   what to do with [PixelRelay Helper](#set-up-the-server) on your PC, and finds the new server by itself.
4. **Games folder,** then **Set up game library.** The app lists the folders with games it finds, each
   with its full path. Pick your main one, or press **Browse** for another. Then the app compares its
   games with the server and shows your consoles: tick the ones you want here. Every
   download goes into the folder you picked. Both pages can be passed. After setup the app finds your
   other folders with games by itself.
5. **Appearance.** The theme and the accent color. Both can be changed later.
6. **Your saves.** The emulators found on the handheld. Press **Sync**: the
   app finds each emulator's saves and syncs them. Where Android locks an
   emulator's saves, **Unlock** is offered here, once for all of them.

Setup is the same on your first device and on every one you add. After it the app opens on Home,
and sync carries on in the background.

## Supported emulators

Ten emulators are synced: [RetroArch](#retroarch), [ARMSX2](#armsx2),
[NetherSX2](#nethersx2), [PPSSPP](#ppsspp), [Dolphin](#dolphin), [Azahar](#azahar),
[melonDS](#melonds), [Gopher64](#gopher64), [PokeDaisy](#pokedaisy) and
[Peanuts Native](#peanuts-native). Each has a block below with what is synced, from which
kinds of game file, and what is not supported.

### By system

| System | Synced | Recognized, not synced |
| --- | --- | --- |
| **NES, SNES, Game Boy, GBA, Mega Drive and other classics** | RetroArch |  |
| **Nintendo 64** | RetroArch<br>Gopher64 | Joey64<br>Mupen64Plus FZ |
| **Nintendo DS** | melonDS<br>WatermelonDS<br>RetroArch | DraStic<br>SeedlessDS |
| **Nintendo 3DS** | Azahar<br>Azahar RF |  |
| **GameCube** | Dolphin<br>RetroArch | Dolphin-MMJR2-VBI |
| **Wii** |  | Dolphin<br>RetroArch |
| **Wii U** |  | Cemu |
| **Nintendo Switch** | Peanuts Native | Eden<br>Eden Nightly<br>Eden Legacy<br>Citron<br>Lemon |
| **PlayStation** | RetroArch | ARMSX1<br>DuckStation |
| **PlayStation 2** | ARMSX2<br>NetherSX2 |  |
| **PlayStation 3** |  | ARMSX3<br>aPS3e<br>RPCSX |
| **PSP** | PPSSPP<br>RetroArch |  |
| **PS Vita** |  | Vita3K |
| **Sega CD and Sega Saturn** | RetroArch, [with some cores](#retroarch) | Yaba Sanshiro 2 (Saturn) |
| **Dreamcast** |  | RetroArch |
| **Xbox** |  | hakuX<br>xemu |
| **Xbox 360** |  | X360 Mobile<br>Xendroid |
| **Game Boy, Game Boy Color, GBA and Nintendo DS** | PokeDaisy |  |
| **Arcade** |  | RetroArch |
| **Other** |  | ScummVM<br>Pico8 Android<br>Kirikiroid2<br>Swiff |

The app knows the emulators in the last column and leaves their saves alone.
Missing yours?
[Ask for it](https://github.com/anakin06-labs/PixelRelay/issues/new/choose).

In the blocks below, "Any" means that a save is named after its game, so the kind of
file does not matter. With the other emulators the app reads a code out of the game
file, which it can do for the kinds that are named. A game marked **Not supported** in
the app is played, downloaded and deleted like any other, and its saves stay on the
handheld.

### RetroArch

| | |
| --- | --- |
| **Systems** | NES, SNES, Game Boy, Game Boy Color, GBA, Nintendo 64, Nintendo DS, Mega Drive, PlayStation, PSP, GameCube and other classics |
| **Game files** | Any. PSP: .iso, .chd, .cso. GameCube: .iso, .gcm, .rvz, .wia |
| **Saves** | Each game's own save, however RetroArch sorts them into folders, also beside the games. A Game Boy clock (`.rtc`) goes with its save |
| **Save states** | Yes. A state opens only in the core that made it |
| **Unlock** | Only where RetroArch saves in its own app storage |

**Not supported**

- **Dreamcast games.** The Flycast core keeps the saves of all games on shared memory cards, and an entry on them does not say for certain which game it is from. In the app such a game says **Not supported**.
- **Sega CD games played with the Genesis Plus GX core,** for the same reason: one memory for all games. In the app such a game says **Not supported**. Played with a core that keeps a save for each game, it is synced.
- **Saturn games played with the YabaSanshiro core,** for the same reason. Beetle Saturn keeps a save for each game, and that is synced.
- **Arcade games.** Their cores keep scores and progress in kinds of file the app does not read. In the app such a game says **Not supported**.
- **Wii games.** In the app such a game says **Not supported**.
- **PlayStation 2 and Nintendo 3DS games.** These cores are whole emulators with folders of their own, which the app does not read.
- **GameCube games in `.gcz` or `.ciso`.** In the app such a game says **Not supported**.
- **Folders set for one core or one game.** The app reads RetroArch's main settings alone.
- **A second RetroArch** on the same handheld. One of the two is synced.
- **One disc of a game opened by itself.** Open a game of several discs from its playlist (`.m3u`): a disc opened alone keeps a save of its own.
- **A Game Boy Advance save state between two setups of the console's BIOS.** One made without the BIOS file does not open where the file is there, and the other way around. The save itself does.

### ARMSX2

| | |
| --- | --- |
| **System** | PlayStation 2 |
| **Game files** | .iso, .chd, .cso |
| **Saves** | The memory cards in the two slots, one game at a time |
| **Save states** | Yes (`.p2s`) |
| **Unlock** | Needed |

**Not supported**

- **Folder cards.** Only card files (`.ps2`) are read.
- **One card for each game,** named after its disc.
- **A card your emulator's settings do not name.** The cards in its two slots are synced. Where the settings cannot be read, the standard ones are.
- **A `.chd` packed with Zstandard.** The app cannot read the game's code out of it.
- **A second version of ARMSX2** on the same handheld. One of them is synced.

### NetherSX2

| | |
| --- | --- |
| **System** | PlayStation 2 |
| **Game files** | .iso, .chd |
| **Saves** | The memory cards in the two slots, one game at a time |
| **Save states** | Yes (`.p2s`) |
| **Unlock** | Needed |

**Not supported**

- **`.cso` files.** NetherSX2 v2.1-4248 closes when it opens one.
- **A `.chd` made as a DVD image** (`chdman createdvd`). NetherSX2 v2.1-4248 closes when it opens one. One made with `chdman createcd` works.
- **Folder cards.** Only card files (`.ps2`) are read.
- **One card for each game,** named after its disc.
- **A card your emulator's settings do not name.** The cards in its two slots are synced. Where the settings cannot be read, the standard ones are.
- **A `.chd` packed with Zstandard.** The app cannot read the game's code out of it.
- **A second version of NetherSX2** on the same handheld. One of them is synced.

### PPSSPP

| | |
| --- | --- |
| **System** | PSP |
| **Game files** | .iso, .chd, .cso |
| **Saves** | All save folders of a game, together |
| **Save states** | Yes (`.ppst`) |
| **Unlock** | Not needed |

**Not supported**

- **Other kinds of game file,** such as `.pbp`. The app cannot read the game's code out of them.
- **A `.chd` packed with Zstandard,** for the same reason.
- **A copy of its folder as the only one there.** Without Unlock, a backup copy of PPSSPP's folder can be taken for the one in use when no other is on the handheld.

### Dolphin

| | |
| --- | --- |
| **System** | GameCube |
| **Game files** | .iso, .gcm, .rvz, .wia |
| **Saves** | One file for each save (`.gci`), which is Dolphin's default |
| **Save states** | Yes (`.s00` to `.s99`). Another version of Dolphin refuses them. Dolphin makes them once save states are switched on in its settings |
| **Unlock** | Needed |

**Not supported**

- **Wii games.** The app reads the GameCube saves alone. In the app such a game says **Not supported**.
- **`.gcz` and `.ciso` files.** The app cannot read the game's code out of them. In the app such a game says **Not supported**.
- **One memory card file for all games.** Leave Dolphin on its default, a folder of single files.

### Azahar

Azahar RF is synced as well.

| | |
| --- | --- |
| **System** | Nintendo 3DS |
| **Game files** | .3ds, .cci |
| **Saves** | Each game's save data, with its extra data |
| **Save states** | Yes (`.cst`). Another version of Azahar refuses them |
| **Unlock** | Not needed |

**Not supported**

- **`.cia`, `.cxi`, `.zcci`, `.zcxi` and `.zcia` files.** The app cannot read the game's number out of them. In the app such a game says **Not supported**.
- **A copy of its folder as the only one there.** Without Unlock, a backup copy of Azahar's folder can be taken for the one in use when no other is on the handheld.

### melonDS

WatermelonDS is synced as well.

| | |
| --- | --- |
| **System** | Nintendo DS |
| **Game files** | Any |
| **Saves** | Each game's `.sav` |
| **Save states** | Yes (`.ml0` to `.ml9`), kept beside the saves |
| **Unlock** | Not needed |

**Not supported**

- **A save state between two versions.** One made in WatermelonDS does not open in melonDS. The save itself does.

### Gopher64

| | |
| --- | --- |
| **System** | Nintendo 64 |
| **Game files** | .z64, .n64, .v64 |
| **Saves** | Each game's save files |
| **Save states** | Yes (`.state0` to `.state9`) |
| **Unlock** | Needed |

**Not supported**

- **Zipped games.** The app cannot tie a save to them. Unpack them first.

### PokeDaisy

Made for Pokémon games. Other games played in it are synced as well, and are listed under PokeDaisy.

| | |
| --- | --- |
| **Systems** | Game Boy, Game Boy Color, Game Boy Advance, Nintendo DS |
| **Game files** | Any |
| **Saves** | Each game's save |
| **Save states** | Yes (slots 0 to 9) |
| **Unlock** | Needed |

**Not supported**

- **3DS games.** How PokeDaisy keeps their saves is not known to the app. In the app such a game says **Not supported**.
- **The Vault.** The saves of your games are synced, and the Vault is not: a Pokémon put into it stays on that handheld.

### Peanuts Native

| | |
| --- | --- |
| **System** | Nintendo Switch |
| **Game files** | .nup |
| **Saves** | Each game's save folder, of the first user. A folder picked for one game is followed |
| **Save states** | It has none |
| **Unlock** | Needed |

**Not supported**

- **More than one user.** Only the first user's saves are synced.
- **Other kinds of game file.**

### In every emulator

- **A save state over 128 MB** stays on the handheld. The game's saves are synced.
- **A save state from another version of the emulator** may not open. The save does.
- **A folder for save states that was moved** inside an emulator other than RetroArch is not followed. Choose it in
  that emulator's settings in PixelRelay.
- **The newest save state of a slot** goes to every handheld, and nothing is asked. Earlier ones are not
  kept as earlier saves are.
- **Two emulators keep two saves** of the same game.
- **Emulators that need [Unlock](#protected-saves)** wait after a restart of the handheld until
  Wi-Fi has been on once.

New versions and forks of these emulators can be recognized without an update of the app.

### Tested on

| Handheld | Android | Screen |
| --- | --- | --- |
| Retroid Pocket Nova | 13 | 1280 x 960 |
| Retroid Pocket Duo | 16 | 1920 x 1080 |

| Emulator | Tested |
| --- | --- |
| RetroArch | 1.22.2 |
| ARMSX2 | 3.0.2, 3.0.3 |
| NetherSX2 | v2.1-4248 |
| PPSSPP | 2.0.2 |
| Dolphin | 2612 |
| Azahar | 2127.1.1, Azahar RF 333d9c782 |
| melonDS | 2.0.1, WatermelonDS 0.8.1 |
| Gopher64 | 1.2.4 |
| PokeDaisy | 1.7.2 |
| Peanuts Native | 0.2.3 |

Other versions and other handhelds can work as well, but were not tested. If an emulator saves differently, please
[tell us](https://github.com/anakin06-labs/PixelRelay/issues/new/choose).

## What not to do

1. Do not play one game in two different emulators and expect one save. melonDS on
   one handheld and RetroArch on the other keep two.
2. Do not expect a save to sync for a game the server lacks. Add the game to
   the server first.
3. Do not use a different copy of a game (another region, or a `.zip` against
   a `.7z`) on another handheld and expect one save. They are two games.
4. Do not rely on memory that all games share: Dolphin's single memory card
   file, folder cards on PlayStation 2, or the Dreamcast's card in RetroArch.
5. Do not keep disc images with a shared ending (`.iso`, `.chd`) loose in a
   folder that names no system. The app cannot tell their console there, and
   leaves them out.
6. Do not copy a save by hand into a second folder and expect both to sync.
   The save the emulator uses is the one that counts; a copy is left alone.

## Protected saves

Some emulators keep saves in a folder Android hides from other apps: ARMSX2,
NetherSX2, Dolphin, Gopher64, PokeDaisy and Peanuts Native. To reach those,
PixelRelay pairs once with the device's own Wireless debugging, using the
six-digit code Android shows. **No cable or computer is involved.** Unlock is
done once and opens every such emulator.

The Unlock page has four steps, each ticked as Android reports it:

1. **Enable Developer options.** Tap "Build number" seven times.
2. **Allow notifications.** The pairing code is typed in one.
3. **Enable Wireless debugging.** It needs Wi-Fi.
4. **Enter the pairing code.** Tap Wireless debugging, then "Pair device with
   pairing code", and type the code in the PixelRelay notification.

Unlock is used for:

- reading and writing the emulators' saves
- seeing which emulator runs, and restarting it when you press **Restart**
- keeping PixelRelay running once it is closed, on devices whose home app
  would stop it

**Unlock** is offered on the last step of setup, on the bottom card, in an
emulator's settings, and under **Settings**, **Emulators**.

After a restart of the device, the emulators behind Unlock wait until Wi-Fi
has been on once, and say so. When PixelRelay is taken off the paired devices in
Android's settings, Unlock is offered again.

**Use Unlock on networks you trust.** While one of these emulators is open and your server can be
reached, Android's debugging is on. Without the server it goes off after a moment. With USB
debugging on it can stay on until a restart. Other devices on the same Wi-Fi can see it. Keep
Android up to date: its May 2026 security update closes a known hole there (CVE-2026-0073).

## What it does

<table>
  <tr>
    <td width="50%"><img src="docs/img/games.png" alt="The games of an emulator on the device, each with a green check; beside them the highlighted game and its saves"></td>
    <td width="50%"><img src="docs/img/game.png" alt="One game: its save state, the save in use, and an earlier save with Restore beside it"></td>
  </tr>
  <tr>
    <td align="center">The games of an emulator. A green check: the save is synced</td>
    <td align="center">One game. An earlier save comes back with <b>Restore</b></td>
  </tr>
</table>

<details><summary>Dark theme</summary>

<p align="center"><img src="docs/img/home-dark.png" alt="Home in the dark theme: the same row of emulator cards, ARMSX2 highlighted" width="820"></p>

</details>

The games in these pictures are made up.

**It syncs by itself.** A save is sent when you leave the game, and a newer
save from another device is put in place when the device wakes or connects.
A clean change never asks for confirmation. Away from home, changes are
recorded and sent when the server is back in reach.

**A save goes where the game will look for it.** Your devices can play a
game with different RetroArch cores and sort saves into different folders.
PixelRelay reads RetroArch's own list of what you played, and puts the save in
the folder that device uses. A copy you made yourself is left alone.

**It stops when something looks wrong.** A save is held back, and you are
asked, when it looks wiped, shrank or lost some of its files, when it went back to
an earlier version, or when two devices both changed it. Every other game carries on syncing, and
both sides are kept whatever you choose. A new game you begin over an old save in the game itself
can go up without a question; the old save stays in the list.

**It keeps the versions.** Every game has a page with one list of its saves
and save states, on the device (five versions of each save, or more if you
choose) and on RomM: each with its time, the device it came from, its size and
its file name. An earlier save can be put back with **Restore**; the save it
replaces is kept first.

**It never deletes a save.** There is no button for it. A save that is missing
while its game is here is put back.

**A game is its file.** The same file on two handhelds is the same game, whatever it is called and
wherever it lies. A different copy of a game (another region, or a `.zip` against a `.7z`) is a
different game, and the two do not share a save.

### The marks on Home

One mark says how an emulator's saves stand:

| Mark | Means |
| --- | --- |
| A green check | Every save of this emulator is synced |
| Arrows, in the accent color | Saves are being checked, or a save is moving |
| A gray hourglass | The emulator waits: for its first save, for Wi-Fi once after a restart, or for its SD card |
| A gray pause sign | Sync is off for this emulator |
| A gray card, "Not installed" | The emulator was uninstalled. Its saves stay on your server; the minus hides the card |
| A gray cloud, struck through | The server is not reached, or a sync did not go through: the app tries again by itself. Or a game has several saves here, and which one is in use is not known yet |
| A red lock | Its saves are locked by Android: [Unlock](#protected-saves) |
| A red arrow down | A newer save was found. Close the emulator, or press **Restart**, which closes it for you, and it goes in |
| A red exclamation | Something needs you: open the emulator |

### While you play

Disko stands at the edge of the screen and shows how the save of your game stands. He never opens by
himself, and nothing pops up over your game. When his mark is red, tap him: he has the one thing to
press, such as **Restart** for a newer save.

[Questions and answers](docs/HELP.md) goes through every page of the app, and every mark of Disko.

## Meet Disko

Disko is the save disk with a face and two feet.
**Whatever Disko is doing, the app is doing.**

He stands at the top left of every page, and at the edge of the screen while
an emulator is open. In the app his mood shows how things stand, and he says
nothing: what is asked of you is on the bottom card. Every page is understood
without him.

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
    <td align="center"><b>Happy</b></td>
    <td align="center"><b>Syncing</b></td>
    <td align="center"><b>Carrying</b></td>
    <td align="center"><b>Done</b></td>
    <td align="center"><b>Decision needed</b></td>
    <td align="center"><b>Asleep</b></td>
  </tr>
</table>

## Privacy

- PixelRelay has no account of its own, no analytics and no ads.
- **Your saves and games go to your RomM server and nowhere else.** The app never
  sees your RomM password; you approve the device in RomM itself.
- The server that PixelRelay Helper sets up has one of RomM's online services switched on.
  When RomM scans your games, it sends checksums of the files to Hasheous, to find out which
  games they are. The games themselves and their file names are not sent to it.
- PixelRelay Helper, the small Windows program, talks to your handheld and your server at
  home. When you have it set up a server, it also fetches Docker and RomM, and asks this
  project's page which version of RomM to use. No game is copied or moved before you press
  the button for it.
- Once a day the app downloads the list of emulators it knows from this project's
  GitHub page. Nothing about you or your games is sent with that.
- Once a day at most, when you look at the app, and each time you open **About**, it asks the
  same page whether there is a newer version of PixelRelay. It downloads one only when you
  press **Update**, and sends nothing about you or your handheld.
- Crash reports and logs stay on the device unless you share them yourself.

## Help

[Questions and answers](docs/HELP.md) covers the most common ones, and every page of the app. **Settings**, **Help** in
the app opens it as well.

Found a problem? In the app, open **Settings, then Help**, and
choose **Share** beside **Logs**. It makes one file with what the app was
doing, with your server's address and sign-in taken out. Attach it to
[an issue](https://github.com/anakin06-labs/PixelRelay/issues).

## About the author

I am a software quality engineer, and I play retro games on several Android handhelds. Moving saves
between them by hand was slow and easy to get wrong. The tools I tried either left that work to me or
required one particular launcher. PixelRelay is what I was looking for: saves that follow the player,
with the emulators and the front end they already use.

I design PixelRelay, decide what goes into it, and test each release on my own handhelds. The code is
written with Claude, an AI model by Anthropic, as my coding partner.

I maintain the project in my spare time. A fault that can cost somebody a save comes before
everything else. Other fixes and improvements are collected into regular updates.

## Contributing

Bug reports, ideas and corrections are welcome. [Contributing](CONTRIBUTING.md) says what a report needs
and how a change gets in. Please report a security problem [in private](SECURITY.md).

## License and credits

PixelRelay is copyright © 2026 anakin06 and released under the
[GNU General Public License, version 3](LICENSE). You may use it, change it
and share it; if you share a changed version, its source must be shared under
the same license.

The app bundles one typeface, for its name, under the
[SIL Open Font License](https://openfontlicense.org):
[Silkscreen](https://fonts.google.com/specimen/Silkscreen).
It uses [Kadb](https://github.com/flyfishxu/Kadb) and
[ZXing](https://github.com/zxing/zxing), both licensed Apache-2.0.

PixelRelay is not affiliated with or endorsed by RomM, any emulator named
here, or any console maker. It contains no games and no way to get them: use
it with games you own.

<p align="center">
  <img src="docs/img/mascot-asleep.svg" width="56" alt="Disko, asleep">
</p>
