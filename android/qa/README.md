# Device checks

Scripts for checking PixelRelay on a real device, with a real server, the way a
person would use it. They drive the app over ADB, change real save files, and
use a second "device" that is the app's own sync code running on this computer.

Nothing about your devices or server is kept here. Put your settings in
`private/qa/config.sh`, which is not in version control:

```sh
QA_ADB=/path/to/adb
QA_MODEL=Your_Device_Model      # as `adb devices -l` shows it
QA_SERVER=http://your-server:8080
QA_WORK=/path/to/a/private/folder
```

The device needs a debug build of the app. The stand-in device is signed in
once with `b_pair`, which prints a code for you to approve on the server.

```sh
. android/qa/lib.sh         # helpers: q_open, q_ui, q_press, q_shot, q_pass, q_status, b_sync ...
. android/qa/scenarios.sh   # the checks, one function each
s_one s_restore             # run one that changes the test save, and put the save back after it
s_home                      # run one that only reads a page
```

A check reads a page as a person does: by the words on it, by what each thing is called for a screen reader, and
by what is marked as chosen. `ui.py` does the reading; `q_ui`, `q_heading`, `q_selected`, `q_bottom` and the others in
`lib.sh` ask it. A page is opened by its route (`q_open "emu|retroarch"`), and a page of setup by its number
(`q_open_setup 3`, left again with `q_setup_leave`).

`bash android/qa/check.sh --device` builds the app, installs it, runs all of them
and prints the ship report. See [docs/RELEASING.md](../../docs/RELEASING.md).

Each check says PASS or FAIL for every step and writes a line to
`report.txt` in `QA_OUT`, with pictures of the screens it looked at beside it.

The checks change save files. Point them at a game you keep for testing, and
keep a copy of your saves first. The kit puts a copy of each save aside before it changes it, and puts the test save
back at the end.

What a check may never do is written at the top of `lib.sh`, and `q_press` holds to it: it does not press "Sign out",
"Erase everything", "Test crash", "Move games" or anything else that changes what is yours, and it presses "Download"
and "Delete" only for a small test game whose name begins "PixelRelay test game".

More settings, each only for the scenario that names it:

```sh
QA_SAVES_DIR=/path/on/the/device/to/RetroArch/saves   # with QA_SAVE, the one save the checks change
QA_SAVE=core/Your test game.srm
QA_GAME="gba/Your test game.zip"                      # that game, as the app knows it
QA_EMULATOR=com.retroarch.aarch64                     # the emulator to open for s_open_wait, s_disko, s_sleep
QA_ROMS=/path/on/the/device/to/your/games             # for s_games; QA_GAMES_EMU names the emulator that plays its "gba" folder
QA_FETCH=retroarch                                    # for s_fetch: the emulator whose "On server" tab has a test game
QA_DISPLAY=...                                        # on a device with two displays: the one to take pictures of
```
