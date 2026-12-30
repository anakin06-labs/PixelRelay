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
  <a href="LICENSE"><img alt="GPL version 3 license" src="https://img.shields.io/badge/license-GPL--3.0-1A1A1A?style=flat-square"></a>
</p>

---

## What it is

PixelRelay is an Android app for people who play retro games on more than one
handheld. It does two things:

- **It syncs your saves.** Save on one handheld, and carry on with that save on
  the next. Save states go along.
- **It manages your games.** Your collection is kept in one place, and each
  handheld downloads what you want on it.

Both go through [RomM](https://romm.app), a free server for your own games. It runs
on a computer at your home, and nobody else has your saves and games. You keep the front
end and the emulators you already use.

> [!NOTE]
> PixelRelay is an independent, unofficial companion to RomM. It is not made
> by, affiliated with or endorsed by the RomM project.

## Key features

- **Syncs however you play.** Open a game from any front end, or straight from
  the emulator. PixelRelay works quietly in the background.
- **Pick up where you left off.** Play on one handheld, carry on with another.
  They never have to be on at the same time.
- **Never lose progress.** Every save is kept with its earlier versions. If two
  saves differ, you choose, and the other one is kept.
- **Save states too,** for nine of the ten [supported emulators](#supported-emulators).
  Peanuts Native has none.
- **Finds your saves by itself.** You point at no folder. Even when two handhelds use different
  RetroArch cores, each save goes where the game will look for it.
- **Reaches hidden saves, without root.** Some emulators keep them where other
  apps cannot see. [Unlock](#protected-saves) them once.
- **PS2 memory cards, game by game.** One game's save moves, and the rest of
  the card is untouched.
- **Manages your games.** Download a game from your server, or delete one from
  your handheld to make room. [PixelRelay Helper](#pixelrelay-helper), on the PC,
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
    <td valign="top">A Windows PC at home. PixelRelay Helper looks whether it can run the server.<br><br>Or a RomM server <a href="#if-you-have-a-romm-server-already">you have already</a>, version 5.5 or newer.</td>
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
    <td align="center"><a href="https://github.com/anakin06-labs/PixelRelay/releases/latest"><img alt="Download the APK" height="68" src="docs/img/button-download.svg"></a><br><a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Atrue%7D%22%7D"><img alt="Get it on Obtainium" height="68" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png"></a></td>
    <td></td>
  </tr>
</table>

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

## Set up the server

PixelRelay keeps your saves and games on [RomM](https://romm.app), a server you run
on a computer at home. If you have none, [PixelRelay Helper](#pixelrelay-helper) sets one
up on your Windows PC.

1. **Get [`PixelRelay-Helper.exe`](https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.exe) onto the PC.**
   Download it there. Or, in the app, choose **Set up** under **I need a
   server**: the app downloads the newest one into the folder `PixelRelay` of
   the handheld's internal storage. Connect the handheld to the PC with **File
   transfer**, open it in File Explorer, and copy the file to the PC.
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

### After it is set up

1. **Add your games** with **Transfer games**, from folders on your PC or from a handheld. Or put
   them in RomM's folders yourself, in `C:\RomM\library\roms` unless you chose another
   place. Then choose **Scan** in RomM.
2. **Connect your handheld.** Open PixelRelay: it looks for the server by itself. If it does
   not find it, type the address. **Set up server** shows the current one.

**For your handhelds to sync,** the PC has to be on and you have to be signed in to
Windows.

### If you have a RomM server already

PixelRelay connects to it in the same way. It needs RomM 5.5 or newer. For your games, open
[PixelRelay Helper](#pixelrelay-helper) on a Windows PC and choose **Connect server**: give the
address you use in the browser, and RomM's library folder, on a NAS or another PC. Nothing on that
server is set up or changed.

> [!NOTE]
> PixelRelay was tried with RomM on a Windows PC. It was not tried with RomM on a NAS.

### Your games on the server

A game is one file, or one folder with all its files in it: its discs, for
example. [RomM's folder guide](https://docs.romm.app/latest/getting-started/folder-structure/)
has the details.

**Have a large or unsorted collection on your PC?** [PixelRelay Helper](#pixelrelay-helper)
puts it into RomM's folders for you.

Use the **same files** as on your handheld. A game is known by what is in its
file, so its name does not matter.

### Games the server lacks

The app itself sends no game to the server. A game reaches the server from a
PC, by your own copy or with [PixelRelay Helper](#pixelrelay-helper).

- A game already on a handheld is not downloaded again. Once the server has the
  same file, the app ties the two together and its save syncs.
- A game the server lacks is shown gray, with the badge **Missing on server**.
  It is not looked after: its saves are not synced, not listed and not kept in
  versions, and the app cannot delete it. It stays on the handheld exactly as
  it is.
- From the moment the server has the game, it is looked after like any other.

## PixelRelay Helper

One small program for your Windows PC. You open it, use it and close it.

| | |
| --- | --- |
| **Set up server** | Makes your own RomM server on this PC: [Set up the server](#set-up-the-server) |
| **Connect server** | Uses a RomM server you have already, on a NAS or another PC |
| **Transfer games** | Brings games to your server, and between your server and a handheld, each into the right folder for its console |

[Download `PixelRelay-Helper.exe`](https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.exe)

### Transfer games

| Task | What it does |
| --- | --- |
| **Add to server** | Copies or moves games from a folder on this PC, a drive or the network to your server, sorted or not |
| **Sync with handheld** | Shows what your server and your handheld lack. You press **Upload** or **Download** |

**Add to server**

1. Press **Browse** at the place your games are in. A USB drive appears by itself once it is
   connected. The folders inside yours are searched too, and **Add folder** adds another.
2. Look at what was found, by console. A folder whose console it cannot tell is asked about
   behind **Show**, and so are the files it leaves out, each with its reason.
3. Press **Copy**, or **Move**.

**Sync with handheld**

1. Pick your handheld.
   - **By cable:** connect it, unlock it, and choose **File transfer** on it. Then select
     its games folder.
   - **Over Wi-Fi:** press **Search**, and open **Use helper** in PixelRelay, in
     [Set up game library](#the-game-library). Choose **Allow** when Windows asks about the
     network. This works on the PC your server runs on. With a server on a NAS or another
     PC, use the cable.
2. Press **Upload** for the games your server lacks, or **Download** for those your handheld
   lacks. For a download you tick the consoles you want.

What it does:

- It tells the console from what is in the file, so your games need not be sorted.
- It keeps discs with their playlist, and updates and DLC with their game.
- **Copy** leaves your own files where they are. **Move** deletes a game from its old folder
  once its copy on the server was compared and is the same. Your saves and other files stay.
  It is there when the games and the server are both on drives of this PC.
- Nothing on your server or your handheld is replaced or deleted. It never touches a save.
- A game that is there already is passed over. One that cannot be copied does not
  end the run, and **Show** says why.
- After **Stop**, or a cable pulled out, the games that arrived whole stay, and
  the next run goes on with the rest.
- It never changes the settings or the database of a RomM that is there.

RomM shows new games once it has looked through its library. PixelRelay asks it to
while **Use helper** is open in the app; otherwise **Open RomM** leads to the page for it.

Over Wi-Fi a game that is several files on a handheld is not taken to the server. Use the
cable for it.

## Install the app

1. On your handheld, download the `.apk` file from the
   [newest release](https://github.com/anakin06-labs/PixelRelay/releases/latest). With [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Atrue%7D%22%7D)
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

You need:

- an Android handheld or phone, on Android 13 or newer;
- at least one emulator or app from the [list above](#supported-emulators);
- the [server](#set-up-the-server) on your home network: RomM, 5.5 or newer.

The app is in English.

## Connect the app

Open PixelRelay on the handheld. Disko, the mascot, takes you through six
steps:

1. **Welcome.**
2. **Access.** Two things Android has to allow: **Files**, to read saves and
   games, and **Background**, to sync while you play. Three more are
   recommended, each with what it adds: **Notifications**, **Over other apps**
   and **Usage access**.
3. **Server.** The app looks for your server on your network; you can also
   type its address. It shows a code, and **Open** opens RomM's page in the
   browser, where you sign in and approve the code. With no server yet, **I need a server** fetches
   [PixelRelay Helper](#set-up-the-server) and waits until the new server is found.
4. **Set up game library.** The app reads the games on the handheld, compares
   them with the server, and shows [your consoles](#the-game-library). Tick
   the ones you want here. The step is optional, and can be done later.
5. **Appearance.** The theme and the accent color. Both can be changed later.
6. **Your saves.** The emulators found on the handheld. Press **Sync**: the
   app finds each emulator's saves and syncs them. Where Android locks an
   emulator's saves, **Unlock** is offered here, once for all of them.

Setup is the same on your first device and on every one you add.

- **Nothing is asked about an emulator.** You do not point at any saves
  folder. RetroArch's folder is read from its own settings.
- **A page never moves on by itself.** When what you waited for has happened,
  a button lights up and you press it.
- **Setup remembers.** Going back and forward repeats no work. Opened again
  from Settings, it shows what is already known.
- **An emulator whose saves are not found yet waits.** Play and save once in
  it, and it is picked up then.
- **A save that needs a decision** is asked about on Home, right after setup.

**Saves found in two folders** are not guessed at: the emulator's settings in
the app say so, and **Choose** opens the folder browser. **If you change where
an emulator saves**, PixelRelay follows it at your next save there. When an
emulator was opened five times, at least twelve hours apart, and no save
changed, the app says **Not synced** for it, and one press of **Choose** leads
to the folder browser. An emulator you do not want synced is turned off with
the **Sync** switch in its settings.

After setup the app opens on Home, and sync carries on in the background
behind one silent notification.

### The game library

**Set up game library** is a step of setup, and opens later from **Settings**,
**Games**. It has two groups, by console:

- **On your server:** the games this handheld lacks. Tick the consoles you want.
  Their size is shown against the room there is, and what does not fit cannot be
  downloaded.
- **Missing on server:** the games only this handheld has. Their saves do not sync
  until the server has them.

**Download** brings the ticked consoles over your network. Go on with setup
meanwhile. Untick a console to stop it.

**Use helper** has [PixelRelay Helper](#pixelrelay-helper) on your PC bring games from this
handheld to the server and back. You choose the way, and the consoles, in the helper. The ticks on this page are for
**Download** alone.

A folder of games whose console the app cannot tell is asked about in this
step, and can be left as it is.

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
| **Wii** |  | Dolphin |
| **Wii U** |  | Cemu |
| **Nintendo Switch** | Peanuts Native | Eden<br>Eden Nightly<br>Eden Legacy<br>Citron<br>Lemon |
| **PlayStation** | RetroArch | ARMSX1<br>DuckStation |
| **PlayStation 2** | ARMSX2<br>NetherSX2 |  |
| **PlayStation 3** |  | ARMSX3<br>aPS3e<br>RPCSX |
| **PSP** | PPSSPP<br>RetroArch |  |
| **PS Vita** |  | Vita3K |
| **Sega Saturn** |  | Yaba Sanshiro 2 |
| **Xbox** |  | hakuX<br>xemu |
| **Xbox 360** |  | X360 Mobile<br>Xendroid |
| **Game Boy, Game Boy Color, GBA and Nintendo DS** | PokeDaisy |  |
| **Arcade** |  | RetroArch |
| **Other** |  | ScummVM<br>Pico8 Android<br>Kirikiroid2<br>Swiff |

The app knows the emulators in the last column and leaves their saves alone.
Missing yours?
[Open an issue](https://github.com/anakin06-labs/PixelRelay/issues).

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
- **A second RetroArch** on the same handheld. One of the two is looked after.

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
- **A second version of ARMSX2** on the same handheld. One of them is looked after.

### NetherSX2

| | |
| --- | --- |
| **System** | PlayStation 2 |
| **Game files** | .iso, .chd |
| **Saves** | The memory cards in the two slots, one game at a time |
| **Save states** | Yes (`.p2s`) |
| **Unlock** | Needed |

**Not supported**

- **`.cso` files.** NetherSX2 itself did not open them when it was tried.
- **Folder cards.** Only card files (`.ps2`) are read.
- **One card for each game,** named after its disc.
- **A card your emulator's settings do not name.** The cards in its two slots are synced. Where the settings cannot be read, the standard ones are.
- **A `.chd` packed with Zstandard.** The app cannot read the game's code out of it.
- **A second version of NetherSX2** on the same handheld. One of them is looked after.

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
| **Save states** | Yes (`.s00` to `.s99`). Another version of Dolphin refuses them |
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

- **`.cia`, `.cxi` and `.zcci` files.** The app cannot read the game's number out of them. In the app such a game says **Not supported**.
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

- **A save state between two versions.** One made in WatermelonDS did not open in melonDS. The save itself did.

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
- **Two emulators keep two saves** of the same game.
- **Emulators that need [Unlock](#protected-saves)** wait after a restart of the handheld until
  Wi-Fi has been on once.

New versions and forks of these emulators can be recognized without an update of the app.

## Setup guide: do and do not

Do:

1. Fill the server on the PC first, or copy your games there with
   [PixelRelay Helper](#pixelrelay-helper).
2. Use the same game files on the server and on every handheld.
3. Keep games in folders named after their system, such as `gba` or
   `Game Boy Advance`.
4. Allow **Files** and **Background**. Allow **Usage access** too, so a save
   goes the moment you leave a game.
5. Do the [Unlock](#protected-saves) once if you use ARMSX2, NetherSX2, Dolphin,
   Gopher64, PokeDaisy or Peanuts Native.
6. Keep an emulator on the same version on your devices if you share save
   states.
7. Leave the PC on, and signed in to Windows, when your handhelds are to sync.

Do not:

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

## The app

Every page has one frame. A slim bar is on top: Disko, three tabs (**Home**,
**Activity**, **Settings**), and the page's few controls. The content is under
it. Nothing is fixed at the bottom.

There is a dark and a light theme, and the accent color is yours to pick.

### Home

- **Last played**: one wide card with the cover and the name of the game you
  played last, its mark, and when that was.
- **One card for each emulator**: its logo, its name and one mark.
- **View** switches between a grid and a carousel.
- **Search** looks through the games of every emulator, played games first.

One mark says how an emulator's saves stand:

| Mark | Means |
| --- | --- |
| A green check | Every save of this emulator is synced |
| Arrows, in the accent color | Saves are being checked, or a save is moving |
| A gray hourglass | The emulator waits for its first save |
| A gray pause sign | Sync is off for this emulator |
| A gray card, "Not installed" | The emulator was uninstalled. Its saves stay on your server; the minus hides the card |
| A gray cloud, struck through | The server is not reached, or a sync did not go through: the app tries again by itself. Or a game has several saves here, and which one is in use is not known yet |
| A red lock | Its saves are locked by Android: [Unlock](#protected-saves) |
| A red exclamation | Something needs you: open the emulator |

### An emulator

An emulator's page lists that emulator's games under three tabs:

| Tab | Lists |
| --- | --- |
| **Played** | The games you played in this emulator, last played first |
| **On device** | Every game on this handheld that this emulator opens |
| **On server** | The games your server has for it that are not on this handheld |

- **Download** is under **On server**. Tick one game or several; the card at
  the foot of the page says how many, their size and the room left, and has
  the **Download** button.
- A download that is cut off carries on from where it stopped. One that failed
  stays, says why, and has **Retry**. The one that is running has **Cancel**.
- **Search** and **View** are in the bar. View switches between a list, with the
  game's details beside it, and a grid, for every emulator at once.
- The gear opens the emulator's settings: the **Sync** switch, its saves
  folder, its save states folder, and **Access**.
- A game your server lacks is gray, with the badge **Missing on server**. It
  has nothing to press. See [Games the server lacks](#games-the-server-lacks).
- A game whose saves cannot be synced says **Not supported**. It is played,
  downloaded and deleted like any other. See
  [Supported emulators](#supported-emulators).

### A game

A game's page is one game in one emulator.

- On top: its cover, its name with its mark, when it was last saved, its
  console and size, and the folders its file, its saves and its save states
  are in, each on the SD card or on the device.
- Under it: one list of its saves and save states in this emulator, the
  newest first. Each says when it was made, on which device, its size, and
  the file's own name.
- The save in use says **In use**. An earlier save has **Restore**. The save
  that a restore replaces is kept first.
- **Delete** takes the game off this handheld to make room. The app warns
  first, then checks that the server holds the same contents. If it does not,
  the game stays and the reason is said. The save stays in every case, and
  nothing on the server is touched. The game can be downloaded again.
- A game in several discs says how many are here, and has **Download** for
  the rest.
- When another emulator on this handheld saved the same game, one line,
  **Also in**, leads to the game there.

### The bottom card

When there is something to show, one card comes up at the foot of the page. It
says the one thing that needs you, and has one button at most.

| The card says | Its button |
| --- | --- |
| Two different saves, or a save that looks wrong | The two saves: pick the one to keep |
| Newer save found | **Restart** |
| Not synced: no server connected | **Connect** |
| Not synced: saves locked by Android | **Unlock** |
| Not synced: the save folder is to be chosen | **Choose** |
| Games chosen under On server | **Download** |
| Downloading | **Cancel** |
| Not downloaded | **Retry** |
| Server not reached, or a save uploading or downloading | None |
| Update ready: a newer version of PixelRelay | **Update** |

When several things wait, the most pressing one is shown first. The card never
comes up to say that everything is synced; after a save has moved it says
**Synced** for a moment and goes.

### Activity

Activity is what the app did, by day, newest first. A row is one thing: a save
uploaded, downloaded or restored, a game downloaded or deleted, a folder
chosen, followed or added, or a problem. A press on a row opens what it is
about. **Filter** narrows it to **Saves**
or **Games**. Rows are kept for thirty days.

### Settings

| Part | Holds |
| --- | --- |
| **Server** | The server's address, its website, and the devices that sync with it |
| **Emulators** | Unlock for app storage, save states on or off, how Disko looks and whether he shows, and how many earlier saves are kept (5, 10, 20 or 50) |
| **Games** | The games folders, and **Set up game library** |
| **Appearance** | The theme and the accent color |
| **Permissions** | What Android allows, and what is still to allow |
| **Help** | Questions and answers, which open in the browser, and the logs with **Share** |
| **More** | Setup again, Sign out, Reset app, and About |

**Sign out** and **Reset app** each say what goes and what stays before
anything is done. Your saves and games stay in both cases. To move to another
server, press **Change** beside the address, then **Use another**.

## What it does

**It syncs by itself.** A save is sent when you leave the game, and a newer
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

**It keeps the versions.** Every game has a page with one list of its saves
and save states, on the device (five versions of each save, or more if you
choose) and on RomM: each with its time, the device it came from, its size and
its file name. An earlier save can be put back with **Restore**; the save it
replaces is kept first.

**It never deletes a save.** There is no button for it. A save that is missing
while its game is here is put back.

**It looks after the games as well.** It finds your games folders and compares
them with RomM. A game moves only when you ask: downloaded under an emulator's
**On server** tab, deleted on its own page, or brought over by
console in **Set up game library**. No game
is ever downloaded by itself.

### When you open an emulator

While an emulator is open, Disko is at the edge of the screen. He shows how the
save of the game you are playing stands. He never opens by himself, and nothing
pops up over your game.

| What you see | What it means | What you do |
| --- | --- | --- |
| Disko, gray and see-through | Nothing needs you | Play |
| Disko with a turning mark | A save was found, and goes in a moment | Nothing |
| Disko with an arrow | A save of this emulator is uploading or downloading | Nothing |
| Disko with a check | A save has just arrived | Nothing |
| Disko with a gray mark | The game you are playing cannot be synced, or its save is not on the server yet | Tap him to read why |
| Disko with a red mark | A newer save, two different saves, a save held back, or an emulator whose saves cannot be reached | Tap him |

**Tap him** and one bubble opens.

- **While a game is played**: the game's cover and name, and how its save
  stands, such as "Synced" and the time. Its **Sync** button is for this game
  only.
- **A game that cannot be synced** is said to be so: it is not on your server,
  it is not supported, its folder was taken out of the app, or Disko cannot tell which game it is.
- **In the emulator's menu**: up to three cards for the emulator. What needs you is on top;
  under it are the saves synced last. Its **Sync** button is for the whole
  emulator.
- **A newer save** is shown with **Restart**.
- **Two different saves** are shown as two tiles: tap the one to keep.
- **An emulator that needs you** has one button, **Unlock** or **Choose**.

A tap anywhere else closes the bubble. It is the same whether you start a game
in the emulator or from a front end.

**Restart.** A newer save cannot go in while the emulator is open, because the
emulator would write its own copy back over it. With one press of **Restart**,
PixelRelay closes the emulator, puts the save in place and opens the emulator
again. Restart needs the Unlock (see [Protected saves](#protected-saves));
without it, close the emulator and the save goes in.

**Move him** by dragging. Pushed to the edge, a see-through strip stays, red
when something needs you; touch it and he is back. He leaves a few seconds
after you leave the emulator, or once its save is synced. His side, his size,
how see-through he is, and whether he starts at the edge are in **Settings**,
**Emulators**, **Disko**, where he can be turned off too. Sync goes on either way.

**What he needs.** "Usage access", so PixelRelay can see an emulator open, and
"Over other apps", so Disko can be shown over it. Without "Over other apps",
what needs you is a notification. Disko over an emulator is for the
touchscreen.

### Notifications

Outside the app and an open emulator, PixelRelay shows notifications and
nothing else. All are silent.

| Notification | When |
| --- | --- |
| The last save that moved, by its game, with **Pause** or **Resume** | Always, while the app runs |
| A game's name and what the matter is | A save needs your decision |
| "Saves sync from now on" | Once for each emulator, when the app starts syncing it |
| An emulator's name and what stands in the way | An emulator needs you and Disko cannot be shown |

<details>
<summary><b>More</b></summary>

- **Finds your server** on your network; you can also type its address.
- **Sends a save the moment you leave a game,** once you allow "Usage access".
  Without it, the save goes a few seconds after it was last written.
  A PlayStation 2 memory card needs "Usage access" or the Unlock: a newer save
  is put on it only when PixelRelay can see that the emulator is closed.
- **Saves move from the first sync.** Where a save here and the one on your
  server differ, you choose; nothing is overwritten.
- **Save states of every supported emulator that has them,** slot by slot. Their folder is
  found from the saves folder, so there is nothing to set up.
- **PlayStation 2 memory cards,** the ones in the emulator's two slots. One game
  can be put back into a card without touching the others.
- **Games on several discs.** A playlist (`.m3u`) and the discs it names, or a
  disc sheet (`.cue`, `.gdi`) and its tracks, are one game: listed once, and
  downloaded and deleted whole.
- **Game Boy clock files.** A game's clock (`.rtc`) goes with its save.
- **More than one emulator for a system.** Each keeps its own saves, with
  their own earlier versions on the server.
- **Pause** sync for the whole device, from the notification, or turn it off
  for one emulator.
- **Covers** from RomM, and from nowhere else.
- **Your devices**, each with when it last sent a save, under **Settings**,
  **Server**.

</details>

## How a save finds its game

PixelRelay never asks which game a save belongs to. It works that out from
four things.

| What | It says | Part of who the save is |
| --- | --- | --- |
| **Emulator** | Which emulator keeps the save | Yes |
| **Game** | Which game file it is for, known by what is in the file | Yes |
| **Unit** | Which piece it is: a file, a folder, or one game's entry on a memory card | Yes |
| **Location** | Where that piece lies on this handheld | No: only where to find it here |

**A game is its file.** A game is known by its contents, not by its name. The
same file on two handhelds is the same game, whatever it is called and
wherever it lies.

**A save is an emulator, its games and its unit.** Those three together say
which save it is.

**Where a save lies is never who it is.** A location belongs to one handheld.

What follows for you:

- Rename a game on one handheld, and its save still follows.
- Two different files with the same title never share a save.
- Each handheld can be laid out differently. A save lands where that
  handheld's emulator will open it.
- A saves folder can be moved or chosen anew, and its saves are found again.
- Two emulators that play the same game keep two saves.

One step is by name: RetroArch for most systems, melonDS and PokeDaisy name a
save after its game file. On one handheld that name leads to the game file,
and the file's contents decide from there.

A different copy of a game (another region, or a `.zip` against a `.7z`) is a
different game, and the two do not share a save.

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

## Good to know

- Syncing between devices needs your RomM server, which the app reaches on
  your home network.
- A save follows its game: the game has to be in your RomM library.
- Saves carry across emulator versions. Save states do not always: a state
  made by one version of an emulator may not load in another.
  Azahar and Dolphin are the strictest: any other version refuses the state.
- A save state opens only in the emulator, and for RetroArch the core, that
  made it. The newest state of a slot wins on every device; nothing is asked.
- An emulator's settings show its save states folder, where it can be changed.
- The app is laid out for a handheld held sideways. Home shows four emulator
  cards across on a wide screen, and three on a nearly square one.
- Unlock uses Android's Wireless debugging. It needs no root.

## Privacy

- PixelRelay has no account of its own, no analytics and no adverts.
- **Your saves and games go to your RomM server and nowhere else.** The app never
  sees your RomM password; you approve the device in RomM itself.
- PixelRelay Helper, the small Windows program, talks on the network only to your
  handheld and your server, at home, and fetches Docker and RomM when you have it set up a
  server. No game is copied or moved before you press the button for it.
- When you ask for a server in the app, it fetches PixelRelay Helper from this project's
  GitHub page.
- Once a day the app downloads the list of emulators it knows from this project's
  GitHub page. Nothing about you or your games is sent with that.
- Once a day at most, when you look at the app, it asks the same page whether there is
  a newer version of PixelRelay. It downloads one only when you press **Update**, and
  sends nothing about you or your handheld.
- Crash reports and logs stay on the device unless you save or share them
  yourself.

## Help

[Questions and answers](docs/HELP.md) has the most common ones.

Found a problem? In the app, open **Settings, then Help**, and
choose **Share** beside **Logs**. It makes one file with what the app was
doing, with your server's address and sign-in taken out. Attach it to
[an issue](https://github.com/anakin06-labs/PixelRelay/issues).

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
