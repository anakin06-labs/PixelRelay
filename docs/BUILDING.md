# Building PixelRelay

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

This is a test build: it is debuggable, so anyone with USB debugging access to
the device can read the app's data. For everyday use build a release signed
with your own key: put `storeFile`, `storePassword`, `keyAlias` and
`keyPassword` in `android/keystore.properties` (never committed) and run
`.\gradlew :app:assembleRelease`.

## Tests

The part of the app that makes the decisions is plain Kotlin and has its own
tests, including two simulated devices syncing through a simulated server.
They run without the Android SDK:

```powershell
cd android
.\gradlew :core:test
```

## What is where

| Path | What it is |
| --- | --- |
| `android/core` | Finding saves, matching them to games, the sync decisions, the hold rules, the PS2 card reader and the RomM client. Plain Kotlin. |
| `android/app` | The Android app: setup, screens, the background service and protected-folder access. |
| `android/app/src/main/resources/emulators.json` | The list of emulators the app looks for, and of the versions that were tested. |
| `tools/emulator_watch.py` | Says which emulators have a newer version than the tested one. |
| `server/windows/helper` | PixelRelay Helper, the program for a Windows PC. `build.cmd` makes it. |
| `server/windows/tests` | Its tests. |
| `docs/img` | The pictures of the README. |
| `android/app/src/test` | Checks of the app's engine, run on a PC. |
| `android/qa` | Checks run on a real device, the one-command runner and the ship report. |
| `docs/REQUIREMENTS.md` | What the app has to do. |
| `docs/TEST-PLAN.md` | The test register: for each requirement, the test cases that prove it. |
| `docs/DESIGN.md` | How each requirement is built, and why that way. |
| `docs/HELP.md` | Questions and answers for users. The app's Help opens it. |
| `docs/GUIDE.md` | The user guide: every page of the app, its marks, and Disko. |
| `docs/ux` | The UX flow and the UXR guide: every page, drawn and described. |

The app's version lives in one place: `versionName` in
[android/app/build.gradle.kts](../android/app/build.gradle.kts). Changes are
recorded in [CHANGELOG.md](../CHANGELOG.md), and releases are tagged `vX.Y.Z`.
