# Reusable on-device checks for PixelRelay. Source this file from a POSIX shell (Git Bash on Windows):
#   . android/qa/lib.sh
#
# Nothing about a person's devices or server is written here. Settings come from the environment, or from
# a private file named by QA_CONFIG (default: private/qa/config.sh, which is not in version control):
#   QA_ADB     adb to use (default: adb on the PATH)
#   QA_MODEL   the device's model as `adb devices -l` shows it; empty when one device is plugged in
#   QA_SERVER  the server's address, for the stand-in second device
#   QA_WORK    a folder for the stand-in device's files and its sign-in; keep it out of version control
#   QA_OUT     where pictures and the report go (default: private/qa/out)
#
# A device needs a debug build of the app, so its own files can be read with run-as.

export MSYS_NO_PATHCONV=1
QA_ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && (pwd -W 2>/dev/null || pwd))
[ -f "${QA_CONFIG:-$QA_ROOT/private/qa/config.sh}" ] && . "${QA_CONFIG:-$QA_ROOT/private/qa/config.sh}"
QA_ADB=${QA_ADB:-adb}
QA_OUT=${QA_OUT:-$QA_ROOT/private/qa/out}
QA_PKG=${QA_PKG:-io.github.anakin06labs.pixelrelay}
# The app's own screen, whichever copy of the app it is in: QA_PKG=...pixelrelay.fresh is the second, empty copy.
QA_ACT=io.github.anakin06labs.pixelrelay.app.MainActivity
mkdir -p "$QA_OUT"

# The device: looked up by its model each time, never written down.
q_serial() { if [ -n "$QA_MODEL" ]; then "$QA_ADB" devices -l </dev/null | grep "model:$QA_MODEL" | awk '{print $1}' | head -1; else "$QA_ADB" devices </dev/null | awk 'NR>1 && $2=="device"{print $1}' | head -1; fi; }
# With no serial, adb would pick whatever device is there: a device not found is refused, never swapped for another.
q_adb() {
    local serial; serial=$(q_serial)
    if [ -z "$serial" ]; then echo "The test device is not connected. Nothing was sent." >&2; return 1; fi
    timeout "${QA_TIMEOUT:-60}" "$QA_ADB" -s "$serial" "$@" </dev/null
}
q_sh() { q_adb shell "$@"; }
# The app's own files, read as the app.
q_own() { q_sh "run-as $QA_PKG $*"; }

q_wake() { q_sh "svc power stayon usb; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard" >/dev/null 2>&1; }
q_rest() { q_sh "input keyevent KEYCODE_HOME; svc power stayon false" >/dev/null 2>&1; }

# Opens the app at one of its pages by route ("home", "emulators", "settings", "link|<id>", "browse|<id>", "emu|<id>").
q_open() { q_wake; q_sh "am start -S -n $QA_PKG/$QA_ACT --es screen '$1'" >/dev/null 2>&1; sleep "${2:-6}"; }
# The same, as a device that was never unlocked shows it. Nothing about the real unlock is touched; it ends when the app restarts.
q_open_locked() { q_wake; q_sh "am start -S -n $QA_PKG/$QA_ACT --es screen '$1' --ez locked true" >/dev/null 2>&1; sleep "${2:-6}"; }
# Brings the app forward without restarting it.
q_front() { q_wake; q_sh "am start -n $QA_PKG/$QA_ACT" >/dev/null 2>&1; sleep "${1:-3}"; }
q_shot() { q_adb exec-out screencap -p > "$QA_OUT/$1.png"; }
# What the screen shows below the status bar, as a fingerprint: the same twice means the same picture.
q_look() { q_adb exec-out screencap | python -I -c "
import sys,hashlib,struct
d=sys.stdin.buffer.read(); w,h=struct.unpack('<II',d[:8]); p=d[len(d)-w*h*4:]
print(hashlib.md5(p[w*4*(h//12):w*4*(h-h//12)]).hexdigest())"; }
q_key() { local k; for k in "$@"; do q_sh "input keyevent KEYCODE_$k"; sleep 1; done; }
q_tap() { q_sh "input tap $1 $2"; sleep "${3:-2}"; }
q_back() { q_sh "input keyevent KEYCODE_BACK"; sleep "${1:-2}"; }
q_swipe_up() { q_sh "input swipe 640 760 640 300 300"; sleep 1; }

# When the app last finished a pass, as the time its record of every save was written.
q_stamp() { q_own "stat -c %Y files/status.json" 2>/dev/null | tr -d '\r'; }
# Starts the app, which starts a pass, and waits until a pass newer than now has been written down.
q_pass() {
    local before; before=$(q_stamp); q_wake; q_sh "am force-stop $QA_PKG; am start -n $QA_PKG/$QA_ACT" >/dev/null 2>&1
    local waited=0; while [ $waited -lt "${1:-120}" ]; do sleep 4; waited=$((waited+4)); [ "$(q_stamp)" != "$before" ] && break; done
    # A pass that moved saves writes more than once: wait for it to go quiet.
    local last=; while [ "$last" != "$(q_stamp)" ]; do last=$(q_stamp); sleep 6; done
}
# How every save stands, one per line: key | state | path | detail. A word narrows it.
q_status() { q_own "cat files/status.json" | python -I -c "
import sys,json
want=sys.argv[1].lower() if len(sys.argv)>1 else ''
for s in json.loads(sys.stdin.read() or '[]'):
    line=' | '.join(str(s.get(k) or '') for k in ('key','state','title','path','detail'))
    if want in line.lower(): sys.stdout.buffer.write((line+'\n').encode('utf-8','replace'))" "$@"; }
q_count() { q_status | python -I -c "
import sys,collections
n=collections.Counter(l.split(' | ')[1] for l in sys.stdin if ' | ' in l)
print(' '.join('%s=%d' % kv for kv in sorted(n.items())))"; }
q_log() { q_own "tail -${1:-5} files/activity.log" | cut -c1-220; }
q_pref() { q_own "cat shared_prefs/pixelrelay.xml" | grep -v 'name="token"\|name="device"\|name="server"' | grep -E "$1"; }
q_md5() { q_sh "md5sum '$1'" | cut -c1-32; }
q_crashes() { q_adb logcat -d -t 3000 | grep -c "FATAL EXCEPTION.*\|Process: $QA_PKG"; }

# Marks a file on the device with four bytes at its very end, as a small real change to a save, dated five
# minutes ago so it is read at once. The mark is eight hex digits. A save's last bytes are padding in the
# formats this is used on, so the game still reads it.
q_mark() {
    local tmp="$QA_OUT/.edit.tmp"; q_adb exec-out "cat '$1'" > "$tmp"; l_mark "$tmp" "$2"
    q_adb push "$tmp" /data/local/tmp/qa.tmp >/dev/null 2>&1; q_sh "cp /data/local/tmp/qa.tmp '$1'; touch -d @\$(( \$(date +%s) - 300 )) '$1'; rm /data/local/tmp/qa.tmp"; rm -f "$tmp"
}
l_mark() { python -I -c "
import sys
p=sys.argv[1]; d=bytearray(open(p,'rb').read()); d[-4:]=bytes.fromhex(sys.argv[2]); open(p,'wb').write(d)" "$1" "$2"; }
# A mark that has not been used before, so a change is never taken for a save going back to an earlier one.
q_fresh() { python -I -c "import os;print(os.urandom(4).hex())"; }

# The stand-in second device: the app's own sync code run on this computer against the same server.
# It has to be signed in once, by a person: b_pair prints a code to approve on the server.
b_run() { (cd "$QA_ROOT/android" && ./gradlew -q :core:desktopCheck -PcheckArgs="$QA_SERVER|$QA_WORK|$1" 2>&1 | grep -v "^Platforms\|^ROMs on\|^Layout\|^Card games"); }
b_pair() { b_run "pair"; }
# One pass over a RetroArch saves folder on this computer; extra words are a decision (keepMine|takeTheirs <key>).
b_sync() { b_run "sync|$QA_WORK/saves${1:+|$1|$2}"; }
# One pass over one PS2 emulator's memory card file on this computer: b_card <emulator id> [sendMine <key>].
b_card() { b_run "card|$QA_WORK/card-$1.ps2|card-ledger-$1|$1${2:+|$2|$3}"; }
b_md5() { md5sum "$QA_WORK/saves/$1" | cut -c1-32; }
# The sum of a save without the empty space at its end, which is not part of it (R30): one core writes it, another not.
l_data() { python -I -c "
import sys,hashlib
d=open(sys.argv[1],'rb').read(); print(len(d.rstrip(b'\xff')), hashlib.md5(d.rstrip(b'\xff')).hexdigest())" "$1"; }
b_data() { l_data "$QA_WORK/saves/$1"; }
q_data() { local tmp="$QA_OUT/.data.tmp"; q_adb exec-out "cat '$1'" > "$tmp"; l_data "$tmp"; }

# The report: one line for each thing checked.
QA_FAILS=0
q_say() { echo "$*" | tee -a "$QA_OUT/report.txt"; }
# Each scenario is headed by its own name, which is how the rules name it: see docs/RULES.md and report.py.
q_begin() { q_say ""; q_say "== [${FUNCNAME[1]}] $* ($(date '+%Y-%m-%d %H:%M'))"; }
q_expect() { # q_expect "what" "<got>" "<wanted, as a grep pattern>"
    if echo "$2" | grep -qE "$3"; then q_say "  PASS  $1"; else QA_FAILS=$((QA_FAILS+1)); q_say "  FAIL  $1"; q_say "        wanted: $3"; q_say "        got:    $(echo "$2" | head -3)"; fi
}
