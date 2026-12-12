# PixelRelay

Save backup for Android gaming handhelds, to a RomM server you host yourself.

PixelRelay is an Android app. It watches the folder where your emulator keeps
its saves, works out which game each save belongs to, and uploads a copy to
your own [RomM](https://romm.app) server. You keep the launcher and emulators
you already use: PixelRelay is not a launcher and never sits on top of a game.

> **Status: pre-alpha.** There is no release yet; you build the app yourself.
> It has been tested on one handheld, against RomM 5.5.2.

## What it does today

- Backs up RetroArch in-game saves (`.srm` files). It finds the saves folder
  itself, including on an SD card, whether or not saves are sorted into
  per-core folders.
- Matches each save to a game on your server by name, using the emulator core
  to tell apart games that exist on more than one system.
- Pairs with RomM by showing a code that you approve on your server. The app
  never sees or stores your RomM password.
- Keeps every version of a save on the device before anything is uploaded.
- Holds a save back and asks you first when it looks wrong: wiped, much
  smaller, or almost completely rewritten in one step, as happens when a new
  game is started over an old one.
- Runs a backup every 15 minutes in the background, and on demand.

## What it does not do yet

- It only uploads. It never changes a save on the device, so it does not yet
  carry progress from one handheld to another.
- No save states, and no standalone emulators (PPSSPP, PS2 emulators and
  others). RetroArch only.
- Home network only. It talks to your server over plain HTTP if that is the
  address you give it.

## What you need

- An Android handheld or phone running Android 13 or newer.
- A RomM server on your network with your games scanned in. PixelRelay is
  written against RomM 5.5.2.
- RetroArch, with saves kept in shared storage or on an SD card.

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
3. **Allow access.** File access is needed so the app can read the saves
   folder. Notifications and background running are optional.
4. **Find your saves.** The app shows the folder it found. Confirm it, or type
   a different one.
5. **Ready to go.** Check the summary and start.

After that the home screen shows how many saves are safe on the server, how
many are waiting for your decision, and how many have no matching game on the
server. Backups carry on by themselves; "Back up now" runs one straight away.

To see a backed-up save, open the game's page in RomM and look at its saves.

## Tests

The part of the app that makes the decisions is plain Kotlin and has its own
tests. They run without the Android SDK:

```powershell
cd android
.\gradlew :core:test
```

## Layout of this repository

| Path | What it is |
| --- | --- |
| `android/core` | Finding saves, matching them to games, version history, the hold rules, and the RomM client. Plain Kotlin. |
| `android/app` | The Android app: setup, home screen and background backup. |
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

PixelRelay talks to these projects but does not include or modify their code:

- [RomM](https://github.com/rommapp/romm), licensed AGPL-3.0. PixelRelay uses
  its web API.
- [RetroArch](https://www.retroarch.com). PixelRelay only reads the save files
  it writes.

PixelRelay is an independent project and is not affiliated with or endorsed by
either of them.
