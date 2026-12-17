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
. android/qa/lib.sh         # helpers: q_open, q_shot, q_pass, q_status, b_sync ...
. android/qa/scenarios.sh   # the checks, one function each
s_restore                   # run one
```

`bash android/qa/check.sh --device` builds the app, installs it, runs all of them
and prints the ship report. See [docs/RELEASING.md](../../docs/RELEASING.md).

Each check says PASS or FAIL for every step and writes a line to
`report.txt` in `QA_OUT`, with pictures of the screens it looked at beside it.

The checks change save files. Point them at a game you keep for testing, and
keep a copy of your saves first.
