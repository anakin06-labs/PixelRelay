# User guide

Every page of the app, what its marks mean, and Disko. Questions and answers are in the
[FAQ](HELP.md). What PixelRelay is and how to set it up is in the [README](../README.md).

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

**[Disko](#disko)**

- [What do his looks mean?](#what-do-his-looks-mean)
- [How do I move or hide him?](#how-do-i-move-or-hide-him)

**[The app](#the-app)**

- [What is each permission for?](#what-is-each-permission-for)
- [Why does the app keep running?](#why-does-the-app-keep-running)
- [What do Sign out and Reset app remove?](#what-do-sign-out-and-reset-app-remove)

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
  has nothing to press. See [What does "Missing on server" mean?](HELP.md#what-does-missing-on-server-mean).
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

### What do Sign out and Reset app remove?

| | Forgotten | Stays |
| --- | --- | --- |
| **Sign out** | The server | Your saves, your games and the earlier saves on this handheld |
| **Reset app** | The server, the folders, Unlock and the earlier saves the app kept on this handheld | Your saves and games |

Neither deletes anything on your server.
