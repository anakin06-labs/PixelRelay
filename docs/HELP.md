# Questions and answers

What PixelRelay is and how to set it up is in the [README](../README.md). What is supported for each
emulator, and what is not, is under [Supported emulators](../README.md#supported-emulators).

**[Quick answers](#quick-answers)**

- [My save did not arrive on the other handheld](#my-save-did-not-arrive-on-the-other-handheld)
- [What does "Not synced" mean?](#what-does-not-synced-mean)
- [A game says "Not supported"](#a-game-says-not-supported)
- [Which folder do I pick in setup?](#which-folder-do-i-pick-in-setup)
- [My game is not listed](#my-game-is-not-listed)
- [How do I report a problem?](#how-do-i-report-a-problem)

**[Start](#start)**

- [What do I need?](#what-do-i-need)
- [What is RomM?](#what-is-romm)
- [Do I need a PC?](#do-i-need-a-pc)
- [What does it cost?](#what-does-it-cost)
- [Windows warns me about PixelRelay Helper](#windows-warns-me-about-pixelrelay-helper)
- [How do I add a second handheld?](#how-do-i-add-a-second-handheld)

**[Server](#server)**

- [The app says "Server not reached"](#the-app-says-server-not-reached)
- [Does the PC have to stay on?](#does-the-pc-have-to-stay-on)
- [What happens away from home?](#what-happens-away-from-home)
- [How do I update the server?](#how-do-i-update-the-server)
- [The code is not accepted](#the-code-is-not-accepted)

**[Saves](#saves)**

- [When is a save sent?](#when-is-a-save-sent)
- [Why does a save go up late?](#why-does-a-save-go-up-late)
- [When does it arrive on my other handheld?](#when-does-it-arrive-on-my-other-handheld)
- [There are two different saves. Which one do I choose?](#there-are-two-different-saves-which-one-do-i-choose)
- [How do I get an earlier save back?](#how-do-i-get-an-earlier-save-back)
- [Do save states sync?](#do-save-states-sync)
- [What happens when no save is found?](#what-happens-when-no-save-is-found)
- [Do two emulators share a save?](#do-two-emulators-share-a-save)
- [Can the app delete a save?](#can-the-app-delete-a-save)

**[Games](#games)**

- [How do games get onto the server?](#how-do-games-get-onto-the-server)
- [What does PixelRelay Helper do with my files?](#what-does-pixelrelay-helper-do-with-my-files)
- [Where do I download a game?](#where-do-i-download-a-game)
- [Where do downloaded games go?](#where-do-downloaded-games-go)
- [Why are two copies of a game two games?](#why-are-two-copies-of-a-game-two-games)
- [What does "Missing on server" mean?](#what-does-missing-on-server-mean)
- [Does deleting a game delete its save?](#does-deleting-a-game-delete-its-save)

**[Emulators](#emulators)**

- [Why does an emulator need Unlock?](#why-does-an-emulator-need-unlock)
- [My emulators are locked after a restart](#my-emulators-are-locked-after-a-restart)
- [I moved the saves folder of an emulator](#i-moved-the-saves-folder-of-an-emulator)
- [I uninstalled an emulator](#i-uninstalled-an-emulator)
- [How do I stop syncing an emulator?](#how-do-i-stop-syncing-an-emulator)

**[Disko](#disko)**

- [What do his looks mean?](#what-do-his-looks-mean)
- [How do I move or hide him?](#how-do-i-move-or-hide-him)

**[The app](#the-app)**

- [What is each permission for?](#what-is-each-permission-for)
- [Why does the app keep running?](#why-does-the-app-keep-running)
- [How do I update the app?](#how-do-i-update-the-app)
- [What does a shared log contain?](#what-does-a-shared-log-contain)
- [What do Sign out and Reset app remove?](#what-do-sign-out-and-reset-app-remove)

**[The pages of the app](#the-pages-of-the-app)**

- [Home](#home)
- [An emulator](#an-emulator)
- [A game](#a-game)
- [The bottom card](#the-bottom-card)
- [Activity](#activity)
- [Settings](#settings)
- [Set up game library](#set-up-game-library)
- [Disko while an emulator is open](#disko-while-an-emulator-is-open)
- [Notifications](#notifications)

## Quick answers

### My save did not arrive on the other handheld

Go through these in order:

1. **On the first handheld,** open the game's page in PixelRelay. A green check beside its name
   means that your server has the save. If there is none, see
   [What does "Not synced" mean?](#what-does-not-synced-mean)
2. **Is the game on your server?** A game with the badge **Missing on server** is not synced.
   [Add it to the server](../README.md#add-your-games).
3. **Is it the same file on both handhelds?** Another region, or a `.zip` against a `.7z`, is
   another game with a save of its own.
4. **Is it the same emulator on both?** Two emulators keep two saves.
5. **Was the emulator open on the second handheld?** A newer save goes in once the emulator is
   closed. Press **Restart** at Disko, or close the emulator yourself.
6. **Is the server on?** The PC has to be on, and you have to be signed in to Windows.

### What does "Not synced" mean?

A save on this handheld is not on your server. Where the mark is a gray cloud, struck through,
the app tries again by itself, and you need to do nothing. Where it is red, open the emulator or
press the card at the foot of the page: it has one button, such as **Unlock**, **Choose** or
**Connect**. A gray hourglass waits for something of the handheld: Wi-Fi once after a restart, or the SD card.

### A game says "Not supported"

PixelRelay cannot sync the saves of that game. You can play, download and delete it as always, and
its saves stay on this handheld. The README names the reason in the block of
[your emulator](../README.md#supported-emulators).

### Which folder do I pick in setup?

The one that has most of your games. It is the main games folder: every game you download goes there. After setup you play from any folder, with any launcher or none:
PixelRelay recognizes the game and syncs its save. When a folder is not found by itself, see
[My game is not listed](#my-game-is-not-listed).

### My game is not listed

- **Is its folder in the app?** **Settings**, **Games** has a row for each folder. PixelRelay finds most by
  itself: those near the top of the SD card or the internal storage, and the one RetroArch starts a game
  from. With [Unlock](../README.md#protected-saves) it also finds those that your emulators and your
  launcher use. A folder that lies deep inside others can stay unseen without Unlock. Press **Choose**
  beside **Add folder**, open that folder and press **Select**. A folder you took out with **Remove** comes
  back only this way.
- **Does the folder's name say the system,** such as `gba` or `Game Boy Advance`? Disc images like
  `.iso` or `.chd` are left out where it does not.
- **Is an emulator for it installed?** A game is listed with the emulators that open it.

### How do I report a problem?

1. In the app, open **Settings**, then **Help**.
2. Press **Share** beside **Logs**. It makes one file.
3. Attach it to [an issue](https://github.com/anakin06-labs/PixelRelay/issues), and say what you did
   and what you saw.

An issue is public. See [What does a shared log contain?](#what-does-a-shared-log-contain) first.

## Start

### What do I need?

- An Android handheld, on Android 13 or newer.
- A [supported emulator](../README.md#supported-emulators).
- A RomM server, version 5.5 or newer, on your home network. PixelRelay Helper can set one up on a
  Windows PC.

### What is RomM?

[RomM](https://romm.app) is a free server for your own game collection. PixelRelay keeps your saves
and games on it. It is made by other people than PixelRelay.

### Do I need a PC?

You need a server that runs at home, and games on it. PixelRelay Helper sets the server up on a
Windows PC and puts your games on it. If you have a RomM server already, the app connects to it.

### What does it cost?

PixelRelay is free and open source, and so is RomM. There are no ads and nothing to buy in the app.
Docker, which runs the server, has terms of its own: PixelRelay Helper leads to them before it installs
anything.

### Windows warns me about PixelRelay Helper

The program is not signed, so Windows may show **Windows protected your PC**. Choose **More info**, then
**Run anyway**. Download it only from
[this project's page](https://github.com/anakin06-labs/PixelRelay/releases/latest).

### How do I add a second handheld?

Install the app on it and go through the same setup. It finds the same server, and you approve a new
code. The saves of the games on that handheld then arrive by themselves. Games come when you
download them.

## Server

### The app says "Server not reached"

1. Is the PC on, and are you signed in to Windows?
2. Is the handheld on the same network as the server?
3. On the PC, open PixelRelay Helper and choose **Set up server**. It says whether the server runs,
   and shows its address.
4. In the app, open **Settings**, then **Server**. If the address is another one, press **Change**.

Saves you make meanwhile are kept, and go up when the server is back.

### Does the PC have to stay on?

Only while your handhelds are to sync. A save made while it is off waits on the handheld.

### What happens away from home?

You play as always. What you save is kept on the handheld and goes up when the server is in reach
again.

### How do I update the server?

PixelRelay Helper sets RomM up and does not change a server that is there. Updating is done as
[RomM's own guide](https://docs.romm.app/latest/) describes.

### The code is not accepted

Press **Try again** in the app: it shows a new code. **Open here** leads to RomM in the browser, and
the QR code to the same page on your phone, on the same Wi-Fi. Sign in
there with your RomM account and approve the code. PixelRelay never asks for your RomM password.

## Saves

### When is a save sent?

When you leave the game, with **Usage access** allowed. A save that is written while you go on playing is
sent too. Without **Usage access** it can go up later: see
[Why does a save go up late?](#why-does-a-save-go-up-late)

### Why does a save go up late?

- **Usage access is not allowed.** PixelRelay is then not told that you left a game. Saves of every emulator
  but RetroArch go up within a few minutes while the screen is on, or up to 15 minutes later. Those of
  emulators that need [Unlock](../README.md#protected-saves) take longest. Open PixelRelay, and it looks at
  once. To allow it, open **Settings**, then **Permissions**.
- **The server was not in reach.** The save waits on the handheld, and goes up when the server is back.
- **The handheld was asleep, or had no Wi-Fi.** The save goes up when it is awake and connected.

### When does it arrive on my other handheld?

While that handheld is awake and reaches the server, it is put in place by itself. A handheld that
was asleep or away gets it when it is back. If the emulator is open there, the save waits until it is
closed, and Disko offers **Restart**.

### There are two different saves. Which one do I choose?

This comes up when you played the same game on two handhelds before they could sync. Each save shows
when it was made, on which device, and its size. Choose the one you want to go on with. The other one
is kept: you find it on the game's page, among the earlier saves.

### How do I get an earlier save back?

Close the game. Open its page in PixelRelay, and press **Restore** at the save you want. The save that
is in use now is kept first, so you can go back again.

### Do save states sync?

Yes, for every synced emulator that has them. A state opens only in the emulator that made it, and in
RetroArch only in the same core. One that was made in another version of the emulator may not open. The
newest state of a slot goes to every handheld, and nothing is asked.

A state holds the game as it was then. If you load an old one, the game goes back to its older save as
well.

### What happens when no save is found?

An emulator whose saves are not found yet waits. Play and save once in it, and it is picked up then.
It is the same after you chose its folder: the app says **Save once in the game** until it has seen a save there.

Saves found in two folders are not guessed at: the emulator's settings in the app say so, and **Choose**
opens the folder browser. When an emulator was opened five times, at least twelve hours apart, and no
save changed, the app says **Not synced** for it, and **Choose** leads to the folder browser.

### Do two emulators share a save?

No. The same game played in melonDS and in RetroArch has two saves. The line **Also in** on the game's
page leads from one to the other.

### Can the app delete a save?

No. It has no button for it. A save that is missing while its game is here is put back.

## Games

### How do games get onto the server?

From a PC, with [PixelRelay Helper](../README.md#add-your-games) or by your own copy into RomM's
folders. The helper can also bring games from a handheld. The app itself uploads none.

### What does PixelRelay Helper do with my files?

- **Copy** leaves your own files where they are. **Move** deletes a game from its old folder once its
  copy on the server was compared and is the same. Your saves and other files stay. **Move** is offered
  only when the games and the server are both on drives of this PC.
- Discs stay with their playlist, and updates and DLC with their game.
- A game that is there already is passed over. One that cannot be copied does not end the run, and
  **Show** says why.
- After **Stop**, or a cable pulled out, the games that arrived whole stay, and the next run goes on
  with the rest.
- Over Wi-Fi a game that is several files on a handheld is not taken to the server. Use the cable for it.
- It never changes the settings or the database of a RomM that is there.

### Where do I download a game?

Open an emulator and choose the tab **On server**. Tick the games you want and press **Download**. For
whole consoles, open **Settings**, **Games**, **Set up game library**.

### Where do downloaded games go?

Into the games folder you picked in setup, each into the folder of its console. A console that has no
folder there yet gets one. Games in your other folders stay where they are: PixelRelay knows them there
and syncs their saves while your server has the same game.

### Why are two copies of a game two games?

PixelRelay knows a game by what is in its file. A save from one version of a game may not work in
another, so different files never share a save. The name of the file does not matter.

### What does "Missing on server" mean?

This handheld has the game, and your server does not. Its saves are not synced until the server has the
same file.

### Does deleting a game delete its save?

No. **Delete** takes the game off this handheld, after the app has checked that your server has the same
one. The save stays, and nothing on the server is touched.

## Emulators

### Why does an emulator need Unlock?

Some emulators keep their saves where Android lets no other app look. Unlock lets PixelRelay reach them
through Android's own Wireless debugging. It is done once, for all of them, without a cable and without
root. The [steps are in the README](../README.md#protected-saves).

### My emulators are locked after a restart

Turn Wi-Fi on once. PixelRelay needs it after each restart of the handheld to reach those emulators
again. You do not have to unlock anew.

### I moved the saves folder of an emulator

Play and save once. PixelRelay follows the emulator to its new folder. If the app says **Not synced**,
press **Choose** and pick the folder.

### I uninstalled an emulator

Its card on Home turns gray and says **Not installed**. Its saves stay on your server. Install it again,
and they come back. The minus on the card hides it.

### How do I stop syncing an emulator?

Open the emulator in PixelRelay, open its settings with the gear, and turn **Sync** off.

## Disko

### What do his looks mean?

Disko is the small disk at the edge of the screen while an emulator is open. There is
[a table of his marks](#disko-while-an-emulator-is-open). In short: with no mark, nothing needs
you. With a red one, tap him.

### How do I move or hide him?

Drag him. Pushed to the edge he becomes a thin strip, and a touch brings him back. His side, his size
and how see-through he is are in **Settings**, **Emulators**, **Disko**. **Show Disko** turns him off
there, and syncing goes on.

## The app

### What is each permission for?

| Permission | What it is for |
| --- | --- |
| **Files** | To read and write saves and games. Required |
| **Background** | To sync while you play. Required |
| **Notifications** | To tell you when a save needs you |
| **Over other apps** | To show Disko while an emulator is open |
| **Usage access** | To see that you left a game, so that its save goes at once. Without it, saves of every emulator but RetroArch go up later, up to 15 minutes, unless you open PixelRelay |

### Why does the app keep running?

It has to notice when you save. **Pause** in its notification stops syncing until you press
**Resume**, there or on the card at the foot of every page.

### How do I update the app?

When a newer version is there, Home says **Update ready**. Press **Update**. **Settings**, **More**,
**About** has it too. Your folders, saves and sign-in stay.

### What does a shared log contain?

What the app did: which saves it noticed, sent and received, and what went wrong. The names of your games
and saves are in it. The address of your server, your sign-in and what identifies your handheld are taken
out. Nothing leaves the handheld before you press **Share**.

### What do Sign out and Reset app remove?

| | Forgotten | Stays |
| --- | --- | --- |
| **Sign out** | The server | Your saves, your games and the earlier saves on this handheld |
| **Reset app** | The server, the folders, Unlock and the earlier saves the app kept on this handheld | Your saves and games |

Neither deletes anything on your server.

## The pages of the app

### Home

One mark says how an emulator's saves stand:

| Mark | Means |
| --- | --- |
| A green check | Every save of this emulator is synced |
| Arrows, in the accent color | Saves are being checked, or a save is moving |
| A gray hourglass | The emulator waits: for its first save, for Wi-Fi once after a restart, or for its SD card |
| A gray pause sign | Sync is off for this emulator |
| A gray card, "Not installed" | The emulator was uninstalled. Its saves stay on your server; the minus hides the card |
| A gray cloud, struck through | The server is not reached, or a sync did not go through: the app tries again by itself. Or a game has several saves here, and which one is in use is not known yet |
| A red lock | Its saves are locked by Android: [Unlock](../README.md#protected-saves) |
| A red arrow down | A newer save was found. Close the emulator, or press **Restart**, which closes it for you, and it goes in |
| A red exclamation | Something needs you: open the emulator |

- **Last played**: one wide card with the cover and the name of the game you
  played last, its mark, and when that was.
- **One card for each emulator**: its logo, its name and one mark.
- **View** switches between a grid and a carousel.
- **Search** looks through the games of every emulator, played games first.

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
  has nothing to press. See [What does "Missing on server" mean?](#what-does-missing-on-server-mean).
- A game whose saves cannot be synced says **Not supported**. It is played,
  downloaded and deleted like any other. See
  [Supported emulators](../README.md#supported-emulators).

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

Some of what it says:

| The card says | Its button |
| --- | --- |
| Two different saves, or a save that looks wrong | The two saves: pick the one to play. Both are kept |
| Newer save found | **Restart**, which closes the emulator to load it. Without [Unlock](../README.md#protected-saves) there is no button: close the emulator yourself |
| Paused | **Resume** |
| Not synced: no server connected | **Connect** |
| Not synced: saves locked by Android | **Unlock** |
| Not synced: the save folder is to be chosen | **Choose** |
| Not synced: turn Wi-Fi on once, after a restart of the handheld | None |
| Not synced: SD card not found | None |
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

### Set up game library

This page is a step of setup, and opens later from **Settings**,
**Games**. It has two sides, by console:

- **Download:** the games this handheld lacks. Tick the consoles you want.
  The storage at the foot shows where downloads go and the room there. Opened from **Settings**, press
  it to choose another folder, on the SD card or on the handheld. What does not fit cannot be
  downloaded.
- **Upload:** the games only this handheld has. **Use helper** brings them to the server. Their saves do not sync
  until the server has them.

**Download** brings the ticked consoles over your network. Go on with setup
meanwhile. Untick a console to stop it.

**Use helper** has [PixelRelay Helper](../README.md#add-your-games) on your PC bring games from this
handheld to the server and back. You choose the way, and the consoles, in the helper. The ticks on this page are for
**Download** alone.

A folder of games whose console the app cannot tell is asked about in this
step, and can be left as it is.

### Disko while an emulator is open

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
- **A newer save** is shown with **Restart**, which closes the emulator to load it. Without Unlock he
  asks you to close it.
- **Two different saves** are shown as two tiles: tap the one to play. Both are kept. When the
  emulator has to be closed for it, he says so.
- **An emulator that needs you** has one button, **Unlock** or **Choose**.

A tap anywhere else closes the bubble. It is the same whether you start a game
in the emulator or from a front end.

**Restart.** A newer save cannot go in while the emulator is open, because the
emulator would write its own copy back over it. With one press of **Restart**,
PixelRelay closes the emulator, puts the save in place and opens the emulator
again. Restart needs the Unlock (see [Protected saves](../README.md#protected-saves));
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
