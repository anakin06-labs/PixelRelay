# Releasing a version

A version is ready when one command, run on the exact code that will be shipped,
prints READY, and a person has then used the app and found nothing serious.

## While a version is being made

1. A new decision changes [REQUIREMENTS.md](REQUIREMENTS.md) first, at the
   requirement it belongs to. The test case that will prove it is added to the
   [Master Test Plan](TEST-PLAN.md); a requirement without a test case keeps the
   build from being READY.
2. A bug gets a check that fails because of it, then the fix.
3. An emulator added to the app is added to `android/qa/emulators.txt`, and is
   proven with a real save of its own.

That is all that has to be done for old features to be checked again in every
later version.

## When it seems finished

1. `bash android/qa/check.sh` runs the checks that need no device. Minutes.
   Then `python server/try-romm.py <version>` with the version in
   `server/romm-version.txt`, which is what the server setup installs. A newer RomM goes
   into that file once it has passed here; every week GitHub tries the newest one.
2. Plug in the test device by USB, back up its saves, and run
   `bash android/qa/check.sh --device`. About an hour. It changes the saves
   named in your private configuration and puts them back.
3. Run every test case of the [Master Test Plan](TEST-PLAN.md) on this build.
4. Look at every screen of this build as somebody who was told nothing. If it is
   right, `bash android/qa/check.sh --walked` with the names of the screens; without
   them it says which are left.
5. The report must end with **READY**. Any change to the app after this, however
   small, makes the results old, and the report says so.
6. Take the made-up game of `s_games` off the server.
7. A person uses the app for a while without a script. These stop a release:
   - a save lost, overwritten, or put in the wrong place;
   - something said that is not true, such as "synced" for a save that is not;
   - a crash, or a screen with no way on.

   Anything else goes on the list for the next version.

## Publishing

1. Set the version in `android/app/build.gradle.kts` and its date in
   `CHANGELOG.md`. This changes the build, so steps 1 to 5 are run once more.
2. Look through what will be public for addresses, names, serial numbers and keys.
   Compare the table of emulators in the README with the app: the same emulators,
   each with the game file types that `Sources.kt` names for it.
3. Build the signed app and `PixelRelay-Helper.exe`, and run
   `python android/qa/apk-private.py --final` with the names of the very files that will be
   attached, the server setup among them. It opens each one and refuses private data, names and folders of the computer it
   was built on, a debug or test build, and an app signed with the debug key. Anything but
   "nothing private" for every file stops the release. A file that is built again is searched again.
4. Commit, tag `vX.Y.Z`, push, and attach the signed app
   and two files for the PC to the release: `PixelRelay-Server-Setup.cmd` of
   `server/windows`, and `PixelRelay-Helper.exe`, which `server/windows/helper/build.cmd`
   makes. The README links to them by name. The release is the latest one and no prerelease:
   the app offers no other.
5. On a device that has the version before it, press Update in the app. It must find this
   version, install that very file and come back by itself. Saves, folders and the sign-in
   must still be there.
