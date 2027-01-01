<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/img/top.png">
    <source media="(prefers-color-scheme: light)" srcset="docs/img/top-light.png">
    <img src="docs/img/top-light.png" alt="PixelRelay. Your save follows you. Three pictures: you save on one handheld, Disko keeps the save safe on your server, and it is ready on the other handheld." width="100%">
  </picture>
</p>

<p align="center">
  <b>Open source. No ads. No account. No analytics.</b>
</p>

<p align="center">
  <a href="https://github.com/anakin06-labs/PixelRelay/releases"><img alt="Latest version" src="https://img.shields.io/github/v/release/anakin06-labs/PixelRelay?label=version&style=flat-square&color=1A1A1A"></a>
  <a href="LICENSE"><img alt="GPL version 3 license" src="https://img.shields.io/badge/license-GPL--3.0-1A1A1A?style=flat-square"></a>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/img/home-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="docs/img/home.png">
    <img src="docs/img/home.png" alt="Home: a row of emulator cards, each with its console's pixel picture and how its saves stand; ARMSX2 is highlighted" width="420">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/anakin06-labs/PixelRelay/releases/latest">Download</a> ·
  <a href="#start-here">Start here</a> ·
  <a href="#supported-emulators">Supported emulators</a> ·
  <a href="docs/HELP.md">FAQ</a> ·
  <a href="docs/GUIDE.md">User guide</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="CONTRIBUTING.md">Contributing</a>
</p>

---

<div align="center">
<table>
  <tr>
    <td align="left" width="1200">

<a name="what-it-is"></a>
**What it is**

**PixelRelay syncs your saves without changing how you play.**

Keep your launcher, your folders and your emulators just as they are. Play on one
handheld, pick up another, and carry on where you left off.

- **It works with any setup.** Use any front end or none, and sort your games however
  you like.
- **It knows a game by its file.** Rename a game or move it, and its save still finds it.
- **It runs by itself.** Set it up once, and you won't need to open it again.

**Note:** PixelRelay is an independent, unofficial companion to RomM. It is not made
by, affiliated with or endorsed by the RomM project.

<a name="key-features"></a>
**Key features**

- **No library to sort first.** Games scattered across a PC and several handhelds are
  gathered on the server, and each handheld gets the ones it is missing.
- **Handhelds don't have to match.** Each can have its own folders and its own emulator
  settings. A save is put where that handheld's game will look for it.
- **The save's status is shown over the game,** not in an app that has to be opened.
  Disko, the mascot, shows when the save is synced.
- **A sync never replaces a save.** Earlier versions stay, and any of them can be restored.
- **Nothing is decided behind your back.** When two handhelds have different saves, you
  choose, and the other one stays.
- **No save folders to enter.** The app locates each emulator's saves.
- **Not only RetroArch.** Standalone emulators are synced too. See the
  [supported emulators](#supported-emulators).
- **No root.** Emulators that lock their saves away are [unlocked](#protected-saves) once,
  on a stock handheld.
- **Save states, not only saves.** A save state opens in the same version of the emulator
  that made it.
- **Your RomM stays as it is.** Nothing is installed on the server, and nothing in it is
  changed.

<a name="pixelrelay-helper"></a>
**PixelRelay Helper**

A small program for a Windows PC that does the PC side for you. It is one file, with nothing to install.

<table>
  <tr>
    <td align="left" width="150"><b>Set up server</b></td>
    <td align="left" width="590">Installs RomM on your PC. No command line, no configuration files</td>
  </tr>
  <tr>
    <td align="left" width="150"><b>Connect server</b></td>
    <td align="left" width="590">Already have RomM, on a PC or a NAS? The helper finds it and connects it</td>
  </tr>
  <tr>
    <td align="left" width="150"><b>Transfer games</b></td>
    <td align="left" width="590">Brings games from a PC, a NAS, a USB drive or a handheld onto the server, sorted by console, and sends each handheld the ones it is missing</td>
  </tr>
</table>

<p align="center"><img src="docs/img/helper.png" alt="PixelRelay Helper's first page: Disko beside three choices, Set up server, Connect server and Transfer games" width="360"></p>

<p align="center"><a href="https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.exe">Download PixelRelay Helper</a> · <a href="#set-up-the-server">How to use it</a></p>

<a name="meet-disko"></a>
**Meet Disko**

Disko is the save disk with a face and two feet. **Whatever Disko is doing, the app is doing.**

<p align="center"><img src="docs/img/mascots.svg" alt="Disko in six states: Happy, Syncing, Carrying, Done, Decision needed, Asleep" width="540"></p>

</td>
</tr>
</table>
</div>

## Start here

Four steps, in this order.

<div align="center">
<table>
  <tbody>
  <tr>
    <td align="center" valign="top" width="300"><a href="#set-up-the-server"><img src="docs/img/step-1.svg" alt="Step 1: the server, on your PC" width="140"></a><br><b>1 · Server</b><br>On a Windows PC, open PixelRelay Helper and choose <b>Set up server</b>.</td>
    <td align="center" valign="top" width="300"><a href="#add-your-games"><img src="docs/img/step-2.svg" alt="Step 2: your games go onto the server" width="140"></a><br><b>2 · Games</b><br>In the Helper, choose <b>Transfer games</b>. It brings your games onto the server.</td>
    <td align="center" valign="top" width="300"><a href="#install-the-app"><img src="docs/img/step-3.svg" alt="Step 3: the app, on your handheld" width="140"></a><br><b>3 · App</b><br>Install PixelRelay on each handheld.</td>
    <td align="center" valign="top" width="300"><a href="#connect-the-app"><img src="docs/img/step-4.svg" alt="Step 4: the app on your handheld connects to the server on your PC" width="140"></a><br><b>4 · Connect</b><br>Open PixelRelay and follow its setup.</td>
  </tr>
  </tbody>
  <tbody>
  <tr>
    <td align="center"><a href="#set-up-the-server">Guide</a></td>
    <td align="center"><a href="#add-your-games">Guide</a></td>
    <td align="center"><a href="#install-the-app">Guide</a></td>
    <td align="center"><a href="#connect-the-app">Guide</a></td>
  </tr>
  <tr>
    <td align="center" colspan="4"><a href="https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.exe"><img alt="Download PixelRelay Helper" height="44" src="docs/img/button-server.svg"></a>&nbsp;&nbsp;<a href="https://github.com/anakin06-labs/PixelRelay/releases/latest"><img alt="Download the APK" height="44" src="docs/img/button-download.svg"></a>&nbsp;&nbsp;<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D"><img alt="Get it on Obtainium" height="44" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png"></a></td>
  </tr>
  </tbody>
  <tbody>
  <tr>
    <td colspan="4" align="left">

**Already have a RomM server?** Skip step 1. In step 2, choose **Connect server** first.

**You need:**

- A Windows PC at home that is on while your handhelds sync, or a RomM server you already have
- An Android handheld on Android 13 or newer
- Both on the same network

<a name="set-up-the-server"></a>
<details>
<summary><b>1 · Set up the server</b></summary>

PixelRelay keeps your saves and games on [RomM](https://romm.app), a server you run
on a computer at home. If you have none, PixelRelay Helper, a small
program for a Windows PC, sets one up there. It is opened, used and closed.

1. **Get [`PixelRelay-Helper.exe`](https://github.com/anakin06-labs/PixelRelay/releases/latest/download/PixelRelay-Helper.exe) onto the PC.**
   Download it there, with the PC's browser. Your browser may warn about the download, because the helper is new.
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

**Options** has **Start with Windows** and **Sync over Wi-Fi**. Leave both on, unless the
server is for this PC alone.

**After a restart,** open PixelRelay Helper again and choose **Set up server**. It goes on
where it was. The same goes for when you closed it.

**A server or a Docker that is there already** is used as it is. Nothing in it is changed.

The handhelds find the server by themselves. **Set up server** shows its address whenever you
need it. For your handhelds to sync, the PC has to be on and you have to be signed in to Windows.

<a name="if-you-have-a-romm-server-already"></a>
**If you have a RomM server already**

PixelRelay connects to it in the same way. It needs RomM 5.5 or newer. For your games, open
PixelRelay Helper on a Windows PC and choose **Connect server**. RomM on that PC is found by itself:
press **This PC**. For RomM on a NAS or another PC give the address you use in the browser, and RomM's
library folder. Nothing on that server is set up or changed.

**Note:** PixelRelay was tried with RomM on a Windows PC. It was not tried with RomM on a NAS.

</details>

<a name="add-your-games"></a>
<details>
<summary><b>2 · Add your games</b></summary>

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

</details>

<a name="install-the-app"></a>
<details>
<summary><b>3 · Install the app</b></summary>

1. On your handheld, download the `.apk` file from the
   [newest release](https://github.com/anakin06-labs/PixelRelay/releases/latest). Chrome says
   **File might be harmful**: choose **Download anyway**, then open the file from Chrome's menu,
   **Downloads**. With [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.anakin06labs.pixelrelay%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fanakin06-labs%2FPixelRelay%22%2C%22author%22%3A%22anakin06-labs%22%2C%22name%22%3A%22PixelRelay%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D)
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

</details>

<a name="connect-the-app"></a>
<details>
<summary><b>4 · Connect the app</b></summary>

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

</details>

</td>
</tr>
</tbody>
</table>
</div>

## Supported emulators

<div align="center">
<table>
  <thead>
  <tr>
    <th width="187" align="left">Emulator</th>
    <th width="132" align="left">Version tested</th>
    <th width="433" align="left">Supported</th>
    <th width="80" align="center">Save states</th>
    <th width="368" align="left">Not supported</th>
  </tr>
  </thead>
  <tbody>
  <tr>
    <td align="left"><b>RetroArch</b></td>
    <td align="left">1.22.2</td>
    <td align="left"><b>Systems:</b> NES, SNES, GB, GBC, GBA, N64, NDS, Mega Drive, PS1, PSP, GameCube<br><b>Saves:</b> one save file per game</td>
    <td align="center">✓</td>
    <td align="left"><ul><li><b>Files:</b> <code>.gcz</code> <code>.ciso</code>&nbsp;(GameCube)</li><li>Multi-disc game opened one disc at a time</li><li>GBA save state with and without BIOS</li></ul></td>
  </tr>
  <tr>
    <td align="left"><b>ARMSX2</b></td>
    <td align="left">3.0.2, 3.0.3</td>
    <td align="left"><b>Games:</b> <code>.iso</code> <code>.chd</code> <code>.cso</code><br><b>Saves:</b> memory card files (<code>.ps2</code>) in slots 1 and 2</td>
    <td align="center">✓</td>
    <td align="left"><b>Files:</b> <code>.chd</code>&nbsp;with&nbsp;Zstandard</td>
  </tr>
  <tr>
    <td align="left"><b>NetherSX2</b></td>
    <td align="left">v2.1-4248</td>
    <td align="left"><b>Games:</b> <code>.iso</code> <code>.chd</code><br><b>Saves:</b> memory card files (<code>.ps2</code>) in slots 1 and 2</td>
    <td align="center">✓</td>
    <td align="left"><b>Files:</b> <code>.cso</code> · <code>.chd</code>&nbsp;as&nbsp;DVD&nbsp;image · <code>.chd</code>&nbsp;with&nbsp;Zstandard</td>
  </tr>
  <tr>
    <td align="left"><b>PPSSPP</b></td>
    <td align="left">2.0.2</td>
    <td align="left"><b>Games:</b> <code>.iso</code> <code>.chd</code> <code>.cso</code><br><b>Saves:</b> the game's save folders</td>
    <td align="center">✓</td>
    <td align="left"><b>Files:</b> <code>.pbp</code> · <code>.chd</code>&nbsp;with&nbsp;Zstandard</td>
  </tr>
  <tr>
    <td align="left"><b>Dolphin</b></td>
    <td align="left">2612</td>
    <td align="left"><b>Games:</b> GameCube, <code>.iso</code> <code>.gcm</code> <code>.rvz</code> <code>.wia</code><br><b>Saves:</b> one file per save (<code>.gci</code>)</td>
    <td align="center">✓</td>
    <td align="left"><b>Files:</b> <code>.gcz</code> <code>.ciso</code></td>
  </tr>
  <tr>
    <td align="left"><b>Azahar</b></td>
    <td align="left">2127.1.1</td>
    <td align="left"><b>Games:</b> <code>.3ds</code> <code>.cci</code><br><b>Saves:</b> the game's save data and extra data</td>
    <td align="center">✓</td>
    <td align="left"><b>Files:</b> <code>.cia</code> <code>.cxi</code> <code>.zcci</code> <code>.zcxi</code> <code>.zcia</code></td>
  </tr>
  <tr>
    <td align="left"><b>Azahar RF</b></td>
    <td align="left">333d9c782</td>
    <td align="left"><b>Games:</b> <code>.3ds</code> <code>.cci</code><br><b>Saves:</b> the game's save data and extra data</td>
    <td align="center">✓</td>
    <td align="left"><b>Files:</b> <code>.cia</code> <code>.cxi</code> <code>.zcci</code> <code>.zcxi</code> <code>.zcia</code></td>
  </tr>
  <tr>
    <td align="left"><b>melonDS</b></td>
    <td align="left">2.0.1</td>
    <td align="left"><b>Games:</b> any file type<br><b>Saves:</b> <code>.sav</code> files</td>
    <td align="center">✓</td>
    <td align="left"></td>
  </tr>
  <tr>
    <td align="left"><b>WatermelonDS</b></td>
    <td align="left">0.8.1</td>
    <td align="left"><b>Games:</b> any file type<br><b>Saves:</b> <code>.sav</code> files</td>
    <td align="center">✓</td>
    <td align="left"></td>
  </tr>
  <tr>
    <td align="left"><b>Gopher64</b></td>
    <td align="left">1.2.4</td>
    <td align="left"><b>Games:</b> <code>.z64</code> <code>.n64</code> <code>.v64</code><br><b>Saves:</b> the game's save files</td>
    <td align="center">✓</td>
    <td align="left"><b>Files:</b> zipped games</td>
  </tr>
  <tr>
    <td align="left"><b>PokeDaisy</b></td>
    <td align="left">1.7.2</td>
    <td align="left"><b>Games:</b> GB, GBC, GBA, NDS<br><b>Saves:</b> one save per game</td>
    <td align="center">✓</td>
    <td align="left"></td>
  </tr>
  <tr>
    <td align="left"><b>Peanuts Native</b></td>
    <td align="left">0.2.3</td>
    <td align="left"><b>Games:</b> <code>.nup</code><br><b>Saves:</b> the game's save folder, first user profile</td>
    <td align="center"></td>
    <td align="left"><ul><li>Multiple user profiles</li><li>Custom save folder for one game</li></ul></td>
  </tr>
  <tr>
    <td colspan="5" align="left">

<a name="protected-saves"></a>
**Protected saves**

- ARMSX2, NetherSX2, Dolphin, Gopher64, PokeDaisy and Peanuts Native keep their saves where
  other apps cannot read them. A one-time Unlock in setup gives PixelRelay access.
- Use Unlock on networks you trust. While one of these emulators is open, Android's wireless
  debugging is on.

**For every emulator**

- A save syncs once the server has its game.
- A different copy of a game (another region, or `.zip` against `.7z`) is a different game,
  with its own save.
- Two emulators for the same system keep separate saves.
- A save state opens only in the same version of the emulator that made it.
- A save state larger than 128 MB is not synced. The game's saves are.

**Planned**

- **New emulators:** DraStic, SeedlessDS, Joey64, Eden, ARMSX1, hakuX
- **More RetroArch systems:** Dreamcast, arcade, Neo Geo, Sega Saturn, Sega CD, 32X,
  Master System, Game Gear, PC Engine, Atari 2600, Atari 7800, Lynx, Neo Geo Pocket,
  WonderSwan, Virtual Boy
- **Wii games in Dolphin**
- **Regular updates** for new versions of the emulators above

Any other emulator can be added by [pull request](CONTRIBUTING.md#change-the-code).

</td>
</tr>
</tbody>
</table>
</div>

## Good to know

- **Sync happens on your home network.** Away from home, saves wait on the handheld and sync
  when you are back.
- **The server has to be on.** If the PC is off or asleep, nothing syncs until it is on again.
- **The app is made for a handheld held sideways.**

## Privacy

PixelRelay has no account of its own, no analytics and no ads.

<div align="center">
<table>
  <thead>
  <tr>
    <th width="357" align="left">What</th>
    <th width="843" align="left">Where it goes</th>
  </tr>
  </thead>
  <tbody>
  <tr>
    <td align="left"><b>Your saves and games</b></td>
    <td align="left">To your own RomM server, and nowhere else. The app never sees your RomM password: you approve the device in RomM itself</td>
  </tr>
  <tr>
    <td align="left"><b>The list of known emulators</b></td>
    <td align="left">Downloaded once a day from this project's GitHub page. Nothing about you or your games is sent with it</td>
  </tr>
  <tr>
    <td align="left"><b>A check for a new version</b></td>
    <td align="left">Once a day at most, and when you open <b>About</b>, the app asks the same page. It downloads one only when you press <b>Update</b>, and sends nothing about you or your handheld</td>
  </tr>
  <tr>
    <td align="left"><b>Checksums of your game files</b></td>
    <td align="left">On a server set up by PixelRelay Helper, RomM sends them to Hasheous to find out which games they are. The games and their file names are not sent</td>
  </tr>
  <tr>
    <td align="left"><b>Docker and RomM</b></td>
    <td align="left">Fetched by PixelRelay Helper when it sets up a server. It asks this project's page which version of RomM to use. No game is copied or moved before you press the button for it</td>
  </tr>
  <tr>
    <td align="left"><b>Crash reports and logs</b></td>
    <td align="left">Stay on the device unless you share them yourself</td>
  </tr>
  </tbody>
</table>
</div>

## FAQ

The [frequently asked questions](docs/HELP.md) have a page of their own, and the
[User guide](docs/GUIDE.md) has every page of the app. **Settings**, **Help** in the app opens the
FAQ too.

Found a problem? In the app, open **Settings, then Help**, and
choose **Share** beside **Logs**. It makes one file with what the app was
doing, with your server's address and sign-in taken out. Attach it to
[an issue](https://github.com/anakin06-labs/PixelRelay/issues).

## About the author

I love retro handhelds, and I own more of them than I can justify. Keeping my saves in step
between them became a project of its own.

I tried folder-sync tools first, but they move folders, not saves: all the matching is left to
you. I also tried front ends with sync built in, but they only cover what is started inside them.

Nothing handled all of it, so I made PixelRelay.

I am a software QA engineer and work with Android every day. I designed PixelRelay around how it
feels to use, and I test every release on my own handhelds. It is built with Claude as my coding
partner.

I maintain the project in my spare time, on weekends.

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
