# Questions and answers

What PixelRelay is and how to set it up is in the [README](../README.md). What is supported for each
emulator, and what is not, is under [Supported emulators](../README.md#supported-emulators).

**[Quick answers](#quick-answers)**

- [My save did not arrive on the other handheld](#my-save-did-not-arrive-on-the-other-handheld)
- [What does "Not synced" mean?](#what-does-not-synced-mean)
- [A game says "Not supported"](#a-game-says-not-supported)
- [My game is not listed](#my-game-is-not-listed)
- [How do I report a problem?](#how-do-i-report-a-problem)

**[Start](#start)**

- [What do I need?](#what-do-i-need)
- [What is RomM?](#what-is-romm)
- [Do I need a PC?](#do-i-need-a-pc)
- [How do I add a second handheld?](#how-do-i-add-a-second-handheld)

**[Server](#server)**

- [The app says "Server not reached"](#the-app-says-server-not-reached)
- [Does the PC have to stay on?](#does-the-pc-have-to-stay-on)
- [What happens away from home?](#what-happens-away-from-home)
- [How do I update the server?](#how-do-i-update-the-server)
- [The code is not accepted](#the-code-is-not-accepted)

**[Saves](#saves)**

- [When is a save sent?](#when-is-a-save-sent)
- [When does it arrive on my other handheld?](#when-does-it-arrive-on-my-other-handheld)
- [There are two different saves. Which one do I choose?](#there-are-two-different-saves-which-one-do-i-choose)
- [How do I get an earlier save back?](#how-do-i-get-an-earlier-save-back)
- [Do save states sync?](#do-save-states-sync)
- [Do two emulators share a save?](#do-two-emulators-share-a-save)
- [Can the app delete a save?](#can-the-app-delete-a-save)

**[Games](#games)**

- [How do games get onto the server?](#how-do-games-get-onto-the-server)
- [Where do I download a game?](#where-do-i-download-a-game)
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

## Quick answers

### My save did not arrive on the other handheld

Go through these in order:

1. **On the first handheld,** open the game's page in PixelRelay. A green check beside its name
   means that your server has the save. If there is none, see
   [What does "Not synced" mean?](#what-does-not-synced-mean)
2. **Is the game on your server?** A game with the badge **Missing on server** is not synced.
   [Add it to the server](../README.md#your-games-on-the-server).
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
**Connect**.

### A game says "Not supported"

PixelRelay cannot sync the saves of that game. You can play, download and delete it as always, and
its saves stay on this handheld. The README names the reason in the block of
[your emulator](../README.md#supported-emulators).

### My game is not listed

- **Is its folder in the app?** See **Settings**, **Games**. **Add folder** adds another.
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

- An Android handheld or phone, on Android 13 or newer.
- A [supported emulator](../README.md#supported-emulators).
- A RomM server, version 5.5 or newer, on your home network. PixelRelay Helper can set one up on a
  Windows PC.

### What is RomM?

[RomM](https://romm.app) is a free server for your own game collection. PixelRelay keeps your saves
and games on it. It is made by other people than PixelRelay.

### Do I need a PC?

You need a server that runs at home, and games on it. PixelRelay Helper sets the server up on a
Windows PC and puts your games on it. If you have a RomM server already, the app connects to it.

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

Press **Try again** in the app: it shows a new code. **Open** leads to RomM in the browser. Sign in
there with your RomM account and approve the code. PixelRelay never asks for your RomM password.

## Saves

### When is a save sent?

When you leave the game, with **Usage access** allowed. Without it, a few seconds after the emulator
wrote it. A save that is written while you go on playing is sent too.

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

### Do two emulators share a save?

No. The same game played in melonDS and in RetroArch has two saves. The line **Also in** on the game's
page leads from one to the other.

### Can the app delete a save?

No. It has no button for it. A save that is missing while its game is here is put back.

## Games

### How do games get onto the server?

From a PC, with [PixelRelay Helper](../README.md#transfer-games) or by your own copy into RomM's
folders. The helper can also bring games from a handheld. The app itself uploads none.

### Where do I download a game?

Open an emulator and choose the tab **On server**. Tick the games you want and press **Download**. For
whole consoles, open **Settings**, **Games**, **Set up game library**.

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

Disko is the small disk at the edge of the screen while an emulator is open. The README has
[a table of his marks](../README.md#when-you-open-an-emulator). In short: with no mark, nothing needs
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
| **Usage access** | To see that you left a game, so that its save goes at once |

### Why does the app keep running?

It has to notice when you save. **Pause** in its notification stops syncing until you press
**Resume**.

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
