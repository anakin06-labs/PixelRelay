# Releasing a version

A version is ready when one command, run on the exact code that will be shipped,
prints READY, and a person has then used the app and found nothing serious.

## Where changes come from

Everything lands in one list, whatever its source: a report or a wish on GitHub, a new version of an
emulator, a new version of RomM, or an idea of the project's own. The list is looked through once a week.

1. **Is there a situation in which a player runs into it?** Without one it is closed, with the reason.
2. **How bad is it?** A save lost or replaced comes before everything. Then what stops somebody from using
   the app, then what is untrue on a page, then the rest.
3. **Which version is it for?** See below. A report gets an answer that says so.

| Version | When | What is in it | What is tested |
| --- | --- | --- | --- |
| **Hotfix** | At once | One serious fault, such as a lost save, and nothing else | What is always run, and that situation |
| **Maintenance** (0.2.x) | When enough has gathered | Fixes, and new versions of emulators | What is always run, and all that changed |
| **Feature** (0.x) | When it is finished | New features and emulators | Everything about what is new, and what is always run |

A new version of an emulator often needs no version of PixelRelay: it is tested, and the column
**Version tested** of the README's table **Supported emulators** changes.

## When an emulator has a new version

Every emulator the app syncs stands in `android/app/src/main/resources/emulators.json` with its
`builds`: itself, and each fork that is tested apart. A build names where its versions are published
and which one was tested. A check refuses a synced emulator without them, and a README whose table
**Supported emulators** names other builds or other tested versions.

1. Once a day GitHub runs `tools/emulator_watch.py`. For each version that is newer than the tested one it
   opens one issue, with the label `emulator`: what the version's notes say about saves and folders, how they
   begin, and a list of what to test. Pre-releases and nightly builds are passed by. RomM is asked about
   the same way, with the label `romm`. A run that fails means that a source did not answer.
2. Read the notes first. A change of where or how it saves is tested before anything else.
3. Go through the list on a handheld whose saves were copied before.
4. **It passes:** add the version to `tested`, last in its line, and to **Version tested** in its row of the
   README's table **Supported emulators**; where the release has another name than the version, that is its `tag`. Close the issue. This needs no version of PixelRelay.
5. **It does not:** each fault becomes an issue of its own, and goes the way of every other. A save that is lost
   or replaced is a hotfix.

To look at any time: `python tools/emulator_watch.py` says the same on a PC. An emulator with no public
page has `"none"` with the reason in place of a source, and is looked up by hand.

## How a change gets in

1. `main` is what the next version is made from, and its checks are green at all times.
2. Each change is a branch of `main` and a pull request of its own, also the maintainer's. A small one is
   easier to check, and to take back.
3. It is merged when the checks on GitHub are green, and when what it touches about saves was tried on
   real handhelds. The pull request says how.
4. A change that turns out wrong is taken back with a new change. History is never rewritten.
5. A hotfix is a branch of the tag of the last version, so that nothing unfinished goes out with it. It is
   merged into `main` right after.

## While a version is being made

1. A new decision changes [REQUIREMENTS.md](REQUIREMENTS.md) first, at the
   requirement it belongs to. The test case that will prove it is added to the
   [test register](TEST-PLAN.md); a requirement without a test case keeps the
   build from being READY.
2. A bug gets a check that fails because of it, then the fix.
3. An emulator added to the app is added to `android/qa/emulators.txt`, and is
   proven with a real save of its own. It gets its `builds` in the list of emulators, so that its new
   versions are noticed.

That is all that has to be done for old features to be checked again in every
later version.

## When it seems finished

1. `bash android/qa/check.sh` runs the checks that need no device. Minutes.
   Then `python server/try-romm.py <version>` with the version in
   `server/romm-version.txt`, which is what PixelRelay Helper installs. A newer RomM goes
   into that file once it has passed here; every week GitHub tries the newest one.
2. Plug in the test device by USB, back up its saves, and run
   `bash android/qa/check.sh --device`. About an hour. It changes the saves
   named in your private configuration and puts them back.
3. Run the tests by hand that belong to this release, on two handhelds:
   - **always:** a save both ways in every synced emulator, two handhelds that played apart, an
     earlier save restored, and a new user's way to the first synced save;
   - **what changed:** the cases of every feature and emulator that a change since the last
     release touches. For PixelRelay Helper, only when it changed;
   - **everything,** when the change reaches the part that decides about every save.

   Each is played as a player plays it, and has two answers: does it work, and would a player complain. "It works, but" is no pass.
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
   `CHANGELOG.md`. This changes the build, so steps 1, 2, 4 and 5 are run once more, and of step 3
   what is always run.
2. Look through what will be public for addresses, names, serial numbers and keys.
   Compare the blocks of the emulators in the README with the app: the same emulators,
   each with the game file types and the limits that `Sources.kt` names for it.
3. Build the signed app and `PixelRelay-Helper.exe`, and run
   `python android/qa/apk-private.py --final` with the names of the very files that will be
   attached. It opens each one and refuses private data, names and folders of the computer it
   was built on, a debug or test build, and an app signed with the debug key. Anything but
   "nothing private" for every file stops the release. A file that is built again is searched again.
4. Commit, tag `vX.Y.Z`, push, and attach the signed app
   and one file for the PC to the release: `PixelRelay-Helper.exe`, which
   `server/windows/helper/build.cmd` makes. The README links to it by name. The release is the latest one and no prerelease:
   the app offers no other.
5. Get the app the way a user does: download it from the release on a device, and install it. Open
   the links of the README, and in the app **Settings**, **Help**, **Questions**.
6. Get the helper the same way: download `PixelRelay-Helper.exe` from the release with a browser, on a
   Windows PC that has the current Windows updates. Then open Windows Security, **Protection history**:
   it must name nothing about the file.
7. Where an earlier version was released: on a device that has it, press Update in the app. It must
   find this version, install that very file and come back by itself. Saves, folders and the sign-in
   must still be there.
