# PixelRelay

Save sync for Android gaming handhelds, through a RomM server you host yourself.

PixelRelay is an Android app. It keeps your emulator saves in step between
handhelds: save on one device, and the save is on the others before you open
the game there. Your saves pass through your own [RomM](https://romm.app)
server, which also keeps earlier versions. You keep the launcher and emulators
you already use: PixelRelay is not a launcher and never sits on top of a game.

> **Status: pre-alpha.** There is no release yet; you build the app yourself.
> It has been tested on one handheld, against RomM 5.5.2. Read "What is not
> proven yet" before trusting it with saves you care about.

## What it does

- **Syncs by itself.** A save is sent about a minute after the game stops
  writing it. A newer save from another device is put in place when the device
  wakes, connects, or hears another PixelRelay on the network announce a change.
  Nothing asks for confirmation when the change is clean.
- **RetroArch saves** (`.srm`). It finds the saves folder itself, on internal
  storage or an SD card, whichever way RetroArch sorts saves into folders.
- **PlayStation 2 memory cards** in ARMSX2 and AetherSX2, after a one-time
  pairing (see "Protected saves"). One card holds many games; RomM keeps each
  game's saves separately and puts one game back into a card without touching
  the others. PixelRelay checks the card RomM returns before it replaces yours.
- **Holds a save back and asks you** only when something looks wrong:
  - the save was wiped, shrank, or was almost completely rewritten, as when a
    new game is started over an old one;
  - the save went back to an earlier version;
  - two devices both changed it;
  - it is no longer on the device.

  Other games carry on syncing. Both sides are kept whatever you choose.
- **Pause** sync for the whole device or for one emulator. Changes are still
  recorded while paused.
- **Works away from home.** Changes are recorded on the device and sent when
  the server can be reached again.
- **Shows its work.** Each emulator has a tile saying whether its saves can be
  synced and where they are. Every game has a page with its state and earlier
  versions, and there is a plain log of everything the app did.

## What it does not do

- Save states are not synced.
- Other emulators are recognised and shown, but not synced: PPSSPP, Dolphin,
  Azahar, Eden, DuckStation, melonDS and others.
- A save for a game that is not in your RomM library has nowhere to go and
  stays on the device.
- It reaches your server only where your server can be reached, normally your
  home network. It talks plain HTTP if that is the address you give it.

## What is not proven yet

- A PS2 memory card written back by the app on a real device. The steps were
  proven by hand and the app's own code is tested against copies of a card, but
  the app has not yet replaced a real card unattended.
- The announcement between two devices on one network.
- Behaviour after long sleep, on other handhelds, and on Android versions
  other than 13.
- Pairing for protected saves as a first-time user sees it.

## What you need

- An Android handheld or phone running Android 13 or newer.
- A RomM server with your games scanned in. PixelRelay is written against
  RomM 5.5.2. For PS2, RomM must have read each game's code from its disc,
  which it does when it scans.
- RetroArch with saves in shared storage or on an SD card, and/or ARMSX2.

## Build and install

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

## Run

Open PixelRelay on the handheld. The setup has five short pages:

1. **Welcome.**
2. **Connect to RomM.** Type your server's address, for example
   `http://192.168.1.20:8080`. The app shows a code and a link. Open the link
   in a browser where you are signed in to RomM, check the code and approve it.
   The app never sees your RomM password.
3. **Allow access.** File access is needed. Notifications, background running,
   "usage access" (so a save is never changed under a running game) and the
   small "synced" note over other apps are optional.
4. **Your emulators.** One tile per emulator found. Confirm the RetroArch
   saves folder it shows, or pick a different one.
5. **Ready to go.** Check the summary and start.

After that the home screen shows how things stand: saves in sync, anything
that needs you, each emulator with its pause switch, and buttons for the games
list, the activity log and settings. Sync carries on in the background with
one silent notification, which has "Sync now" and "Pause".

### Protected saves

Some emulators keep saves in a folder Android hides from other apps
(`Android/data/...`). ARMSX2 is one. To sync those, PixelRelay pairs once with
the device's own Wireless debugging, using the six-digit code Android shows.
No cable or computer is involved. Open the emulator's tile on the home screen
and follow "Set up protected saves".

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

## Tests

The part of the app that makes the decisions is plain Kotlin and has its own
tests, including two simulated devices syncing through a simulated server.
They run without the Android SDK:

```powershell
cd android
.\gradlew :core:test
```

## Layout of this repository

| Path | What it is |
| --- | --- |
| `android/core` | Finding saves, matching them to games, the sync decisions, the hold rules, the PS2 card reader and the RomM client. Plain Kotlin. |
| `android/app` | The Android app: setup, screens, the background service and protected-folder access. |
| `src`, `tests`, `pyproject.toml` | An earlier Python prototype from when PixelRelay was planned as a Windows program. It is kept as a reference for the save rules and the emulator map, and is not part of the app. |

## Versioning

The app's version lives in one place: `versionName` in
[android/app/build.gradle.kts](android/app/build.gradle.kts). Changes are
recorded in [CHANGELOG.md](CHANGELOG.md), and releases are tagged `vX.Y.Z`.

## Licence

PixelRelay is released under the [MIT License](LICENSE).

The app bundles three typefaces under the
[SIL Open Font License](https://openfontlicense.org), with their licence texts
in `android/app/src/main/assets/licenses`:

- [Silkscreen](https://fonts.google.com/specimen/Silkscreen)
- [VT323](https://fonts.google.com/specimen/VT323)
- [Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P)

It uses [Kadb](https://github.com/flyfishxu/Kadb), licensed Apache-2.0, to
talk to the device's debugging service.

PixelRelay talks to these projects but does not include or modify their code:

- [RomM](https://github.com/rommapp/romm), licensed AGPL-3.0. PixelRelay uses
  its web API.
- [RetroArch](https://www.retroarch.com). PixelRelay reads and writes the save
  files it uses.
- ARMSX2. PixelRelay reads and writes its memory card files.

PixelRelay is an independent project and is not affiliated with or endorsed by
any of them.
