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

# Opens the app at one of its pages by route ("home", "queue", "settings", "link|<id>", "browse|<id>", "emu|<id>").
q_open() { q_wake; q_sh "am start -S --activity-clear-task -n $QA_PKG/$QA_ACT --es screen '$1'" >/dev/null 2>&1; sleep "${2:-6}"; }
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
# What the app's page says, one piece of text to a line: text | middle across | middle down. Only what is on screen.
q_ui() { q_sh "uiautomator dump --windows /sdcard/qa-ui.xml >/dev/null 2>&1; cat /sdcard/qa-ui.xml; rm -f /sdcard/qa-ui.xml" | python -I -X utf8 -c "
import sys,re,html
want=sys.argv[1]
for n in re.findall(r'<node [^>]*>', sys.stdin.buffer.read().decode('utf-8','replace')):
    at=dict(re.findall(r'([\w-]+)=\"([^\"]*)\"', n))
    if at.get('package')!=want or not (at.get('text') or at.get('content-desc')): continue
    a,b,c,d=map(int,re.findall(r'-?\d+', at['bounds']))
    print(html.unescape(at.get('text') or at['content-desc']).replace('\n',' ').replace('\xa0',' ')+' | %d | %d' % ((a+c)//2,(b+d)//2))" "$QA_PKG"; }
# Every control on the app's page that can be pressed, one to a line: its words | middle across | middle down | the number
# beside the words, if it shows one | every set of words inside it, parted by ';;'. A control's words are its own, or the
# first words inside it.
q_controls() { q_sh "uiautomator dump --windows /sdcard/qa-ui.xml >/dev/null 2>&1; cat /sdcard/qa-ui.xml; rm -f /sdcard/qa-ui.xml" | python -I -X utf8 -c "
import sys,re,xml.etree.ElementTree as ET
want=sys.argv[1]
root=ET.fromstring(sys.stdin.buffer.read().decode('utf-8','replace'))
def said(node): return (node.get('text') or node.get('content-desc') or '').replace('\\n',' ').strip()
for node in root.iter('node'):
    if node.get('package')!=want or node.get('clickable')!='true': continue
    words=[said(n) for n in node.iter('node') if said(n)]
    name=next((w for w in words if not re.fullmatch(r'[0-9!]+',w)),'')
    number=next((w for w in words if re.fullmatch(r'[0-9]+',w)),'')
    if not name: continue
    a,b,c,d=map(int,re.findall(r'-?\\d+',node.get('bounds')))
    print('%s | %d | %d | %s | %s' % (name,(a+c)//2,(b+d)//2,number,' ;; '.join(w for w in words if not re.fullmatch(r'[0-9!]+',w))))" "$QA_PKG"; }
# The section of the app on screen: the one in the bar along the top that cannot be pressed, being open. Nothing on a page without the bar.
q_section() { q_sh "uiautomator dump --windows /sdcard/qa-ui.xml >/dev/null 2>&1; cat /sdcard/qa-ui.xml; rm -f /sdcard/qa-ui.xml" | grep -oE '<node [^>]*>' | grep "package=\"$QA_PKG\"" | grep -oiE ' text="(Emulators|Recent|Games|Activity|Settings)"' | head -1 | cut -d'"' -f2; }
# The section in use is the one whose name is written out in the bar: the others are icons only.
# The words at the top of a page: its section's name in the bar, or the first on its top row that are not the way back, the app's own name, or a note for a check.
q_heading() { local at; at=$(q_section); [ -n "$at" ] && { echo "$at"; return; }
    q_ui | awk -F' [|] ' '$3<135 && tolower($1)!="back" && tolower($1)!="pixelrelay" && $1 !~ /^Disko/ && $1 !~ /^Games listed/ {print $2 "|" $1}' | sort -t'|' -k1 -n | head -1 | cut -d'|' -f2-; }
# Presses what says this, whole and in any case: q_press "Restore" [which one, from 1] [seconds to wait]. Fails when it is not on screen.
q_press() {
    local at; at=$(q_ui | awk -F' [|] ' -v want="$1" -v which="${2:-1}" 'tolower($1)==tolower(want) && ++n==which {print $2, $3}')
    [ -n "$at" ] || { echo "not on screen: $1 (${2:-1})" >&2; return 1; }
    q_tap $at "${3:-3}"
}
# Keeps this device's save on a page that asks: "Continue" in the row headed "This device", for a game played on two
# devices, or "Keep" in the column headed so, for a save and the one before it. It must be seen without scrolling (PR-SCREEN-5).
q_keep_mine() {
    local at; at=$(q_ui | awk -F' [|] ' 'function off(a,b) {return a<b ? b-a : a-b}
        tolower($1)=="this device" && $3+0>y {y=$3+0; x=$2+0} tolower($1)=="continue" {row[$3+0]=$2+0} tolower($1)=="keep" {col[$2+0]=$3+0}
        END {if (!y) exit; best=1e9; for (b in row) if (off(b+0,y)<best) {best=off(b+0,y); at=row[b] " " b} if (!at) for (b in col) if (off(b+0,x)<best) {best=off(b+0,x); at=b " " col[b]} print at}')
    [ -n "$at" ] || { echo "no Continue or Keep on screen" >&2; return 1; }
    q_tap $at "${1:-3}"
}
# Presses a button in the row that says something: q_press_row "Save · mGBA · 16 Dec, 1:53 AM · This device · 8 KB" Restore. Scrolls to it. Fails when there is none.
q_press_row() {
    local i at; for i in 1 2 3 4 5 6 7 8; do
        at=$(q_ui | awk -F' [|] ' -v row="$1" -v want="$2" '$1==row && !y {y=$3} tolower($1)==tolower(want) {x[$3]=$2} END {if (y) for (b in x) if (b-y<60 && y-b<60) print x[b], b}' | head -1)
        [ -n "$at" ] && { q_tap $at "${3:-2}"; return 0; }; q_swipe_up
    done; echo "no $2 beside $1" >&2; return 1
}
# What the row of the save in use says under its name, on a game's page: q_current [the emulator, for a game played in several]
q_current() { q_find '^Current' && q_ui | sed 's/ | [0-9]* | [0-9]*$//' | awk -v by="$1" '/^(Current|Restored)$/ && (by=="" || index(line, " · " by " · ")) {print line; exit} {line=$0}'; }
# Scrolls down until the page says this. Fails when it never does.
q_find() { local i; for i in 1 2 3 4 5 6 7 8; do q_ui | cut -d'|' -f1 | grep -qi -- "$1" && return 0; q_swipe_up; done; return 1; }
q_key() { local k; for k in "$@"; do q_sh "input keyevent KEYCODE_$k"; sleep 1; done; }
q_tap() { q_sh "input tap $1 $2"; sleep "${3:-2}"; }
q_back() { q_sh "input keyevent KEYCODE_BACK"; sleep "${1:-2}"; }
q_swipe_up() { q_sh "input swipe 640 760 640 300 300"; sleep 1; }

# When the app last finished a pass, as the time its record of every save was written.
q_stamp() { q_own "stat -c %Y files/status.json" 2>/dev/null | tr -d '\r'; }
# Some devices refuse to force-stop an app that asked to be left running (PR-SYNC-7), without a word. So the app ends its own
# process here, and "off" is its process standing still: ended, Android would start it again within seconds.
# The detailed log, which some checks read, turns itself off after an hour: on for the next hour, whatever it was. The app is not running after it.
q_detail() { q_kill; q_own "sed -i '/ui:detailUntil/d; s#</map>#<string name=\"ui:detailUntil\">$(( $(date +%s) + 3600 ))000</string></map>#' shared_prefs/pixelrelay.xml"; }
q_kill() { q_sh "am force-stop $QA_PKG; for p in \$(pidof $QA_PKG); do run-as $QA_PKG kill -9 \$p; done" >/dev/null 2>&1; }
q_off() { q_sh "am force-stop $QA_PKG; for p in \$(pidof $QA_PKG); do run-as $QA_PKG kill -STOP \$p; done" >/dev/null 2>&1; }
# "off" when the app is not running or stands still, "on" otherwise.
q_power() { q_sh "s=off; for p in \$(pidof $QA_PKG); do grep -q '^State:.*T' /proc/\$p/status || s=on; done; echo \$s" | tr -d '\r'; }
# Starts the app, which starts a pass, and waits until a pass newer than now has been written down.
q_pass() {
    local before; q_wake; q_kill; before=$(q_stamp); q_sh "am start -n $QA_PKG/$QA_ACT" >/dev/null 2>&1
    local waited=0; while [ $waited -lt "${1:-120}" ]; do sleep 4; waited=$((waited+4)); [ "$(q_stamp)" != "$before" ] && break; done
    # A pass that moved saves writes more than once: wait for it to go quiet.
    local last=; while [ "$last" != "$(q_stamp)" ]; do last=$(q_stamp); sleep 6; done
}
# How every save stands, one per line: key | state | path | detail. A word narrows it.
q_status() { q_own "cat files/status.json" | python -I -X utf8 -c "
import sys,json
want=sys.argv[1].lower() if len(sys.argv)>1 else ''
for s in json.loads(sys.stdin.read() or '[]'):
    line=' | '.join(str(s.get(k) or '') for k in ('key','state','title','path','detail'))
    if want in line.lower(): sys.stdout.buffer.write((line+'\n').encode('utf-8','replace'))" "$@"; }
q_count() { q_status | python -I -c "
import sys,collections
n=collections.Counter(l.split(' | ')[1] for l in sys.stdin if ' | ' in l)
print(' '.join('%s=%d' % kv for kv in sorted(n.items())))"; }
# Asks the app for a look, without opening it, as another device does that has just sent a save: the same message
# (Nudge.kt), given to the device itself so it does not depend on the network. Android lets nobody else start the service.
q_look_now() {
    local mark; mark=$(python -I -c "import sys,hashlib; print(hashlib.sha256(sys.argv[1].strip().rstrip('/').lower().encode()).hexdigest()[:12])" "$QA_SERVER")
    q_sh "printf 'pixelrelay-changed:$mark' | timeout 1 nc -u 127.0.0.1 47816" >/dev/null 2>&1; true
}
# How one save stands, by its key: its state alone.
q_state() { q_status | awk -F' [|] ' -v key="$1" '$1==key {print $2}'; }
# Waits until a command says what is wanted: q_until <seconds> <wanted, as a grep pattern> <command...>. Says how long it took, or fails.
q_until() { local most=$1 want=$2 from; shift 2; from=$(date +%s); while :; do "$@" 2>/dev/null | grep -qE "$want" && { echo $(( $(date +%s) - from )); return 0; }; [ $(( $(date +%s) - from )) -ge $most ] && { echo "not in ${most}"; return 1; }; sleep 2; done; }
# What the activity list says happened since a moment in milliseconds (q_now).
q_now() { q_sh "date +%s%3N" | tr -d '\r'; }
q_since() { q_own "tail -60 files/activity.log" | awk -F'\t' -v from="$1" '$1>=from {print $2}'; }
q_log() { q_own "tail -${1:-5} files/activity.log" | cut -c1-220; }
q_pref() { q_own "cat shared_prefs/pixelrelay.xml" | grep -v 'name="token"\|name="device"\|name="server"' | grep -E "$1"; }
q_md5() { q_sh "md5sum '$1'" | cut -c1-32; }
# How many crashes the device's log has of the app. "unknown" when there is no log to look in: no device is not a device without crashes.
q_crashes() { local log; log=$(q_adb logcat -d -t 3000 2>/dev/null) && [ -n "$log" ] || { echo unknown; return; }; echo "$log" | grep -c "FATAL EXCEPTION.*\|Process: $QA_PKG"; }

# Marks a file on the device with four bytes at its very end, as a small real change to a save, dated five
# minutes ago so it is read at once. The mark is eight hex digits. A save's last bytes are padding in the
# formats this is used on, so the game still reads it.
q_mark() {
    local tmp="$QA_OUT/.edit.tmp"; q_adb exec-out "cat '$1'" > "$tmp"; l_mark "$tmp" "$2"
    q_adb push "$tmp" /data/local/tmp/qa.tmp >/dev/null 2>&1; q_sh "cp /data/local/tmp/qa.tmp '$1'; touch -d @\$(( \$(date +%s) - 300 )) '$1'; rm /data/local/tmp/qa.tmp"; rm -f "$tmp"
}
l_mark() { python -I -c "
import sys
p=sys.argv[1]; d=bytearray(open(p,'rb').read())
# A core may write a small save with empty space behind it. The mark goes at the end of the save, not of the space.
end=next((n for n in (512,8192,32768) if n<len(d) and set(d[n:])=={255}),len(d))
d[end-4:end]=bytes.fromhex(sys.argv[2]); open(p,'wb').write(d)" "$1" "$2"; }
# A mark that has not been used before, so a change is never taken for a save going back to an earlier one.
# None of its four bytes is what a recent mark had in that place: by chance alike, a new change would look closer to an
# older save than to the last one, and the app rightly asks about that.
q_fresh() { python -I -c "
import os,sys
p=sys.argv[1]; old=[bytes.fromhex(l) for l in open(p).read().split()][-40:] if os.path.exists(p) else []
while True:
    m=os.urandom(4)
    if all(a!=b for o in old for a,b in zip(o,m)): break
open(p,'w').write('\n'.join([o.hex() for o in old]+[m.hex()])); print(m.hex())" "$QA_OUT/.marks"; }

# The stand-in second device: the app's own sync code run on this computer against the same server.
# It has to be signed in once, by a person: b_pair prints a code to approve on the server.
b_run() { (cd "$QA_ROOT/android" && ./gradlew -q :core:desktopCheck -PcheckArgs="$QA_SERVER|$QA_WORK|$1" 2>&1 | grep -v "^Platforms\|^ROMs on\|^Layout\|^Card games"); }
b_pair() { b_run "pair"; }
# One pass over a RetroArch saves folder on this computer; extra words are a decision (keepMine|takeTheirs <key>).
b_sync() { b_run "sync|$QA_WORK/saves${1:+|$1|$2}"; }
# One pass over one PS2 emulator's memory card file on this computer: b_card <emulator id> [sendMine <key>].
b_card() { b_run "card|$QA_WORK/card-$1.ps2|card-ledger-$1|$1${2:+|$2|$3}"; }
# What is on a memory card, one save folder to a line with its sum: l_card <file here>, q_card <file on the device>.
# Only those lines: what Java itself may say is not on the card.
l_card() { b_run "folders|$1" | tr -d '\r' | grep -E ' [0-9a-f]{64}$'; }
q_card() { local tmp="$QA_OUT/.card.tmp"; q_adb exec-out "cat '$1'" > "$tmp"; l_card "$tmp"; rm -f "$tmp"; }
b_md5() { md5sum "$QA_WORK/saves/$1" | cut -c1-32; }
# The sum of a save without the empty space at its end, which is not part of it (PR-SAFE-3): one core writes it, another not.
l_data() { python -I -c "
import sys,hashlib
d=open(sys.argv[1],'rb').read(); print(len(d.rstrip(b'\xff')), hashlib.md5(d.rstrip(b'\xff')).hexdigest())" "$1"; }
b_data() { l_data "$QA_WORK/saves/$1"; }
q_data() { local tmp="$QA_OUT/.data.tmp"; q_adb exec-out "cat '$1'" > "$tmp"; l_data "$tmp"; }

# The report: one line for each thing checked.
QA_FAILS=0
# Puts the debug build on the device and notes which build that is, so each result says what it was made on.
q_install() {
    # The note names the very file it was made for: an app built since by anything but check.sh would carry another build's name.
    local id sum; read -r id sum _ 2>/dev/null < "$QA_ROOT/android/build/apk-build.txt"
    [ -n "$sum" ] && [ "$sum" = "$(md5sum < "$QA_ROOT/android/app/build/outputs/apk/debug/app-debug.apk" | cut -c1-32)" ] || id=unnamed
    QA_TIMEOUT=240 q_adb install -r "$QA_ROOT/android/app/build/outputs/apk/debug/app-debug.apk" | tail -1 | grep -q Success || { echo "not installed" >&2; return 1; }
    echo "$id" > "$QA_OUT/build.txt"
}
q_say() { echo "$*" | tee -a "$QA_OUT/report.txt"; }
# Each scenario is headed by its own name, which is how docs/TEST-PLAN.md names it: see there and report.py.
q_begin() { q_say ""; q_say "== [${FUNCNAME[1]}] $* ($(date '+%Y-%m-%d %H:%M')) {$(cat "$QA_OUT/build.txt" 2>/dev/null)}"; }
# The last line of every scenario: one that stopped halfway is not a pass, however well it went until then.
q_done() { q_say "  END"; }
q_expect() { # q_expect "what" "<got>" "<wanted, as a grep pattern>"
    if echo "$2" | grep -qE "$3"; then q_say "  PASS  $1"; else QA_FAILS=$((QA_FAILS+1)); q_say "  FAIL  $1"; q_say "        wanted: $3"; q_say "        got:    $(echo "$2" | head -3)"; fi
}
