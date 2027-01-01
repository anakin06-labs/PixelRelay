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
#   QA_DISPLAY the display to take pictures of, as `dumpsys SurfaceFlinger --display-id` names it: only for a device with two
#   QA_SCREEN  the screen's size as "across down", when `wm size` does not say it as the app is held
#
# A device needs a debug build of the app, so its own files can be read with run-as.
#
# WHAT A CHECK MAY DO. The device is somebody's own, with their saves and their games on it. These rules are kept by the
# helpers below, and every scenario is written to them:
#   1. Never pressed, by any scenario: "Sign out", "Erase" and "Erase everything", "Test crash", "Keep fewer", "Move games",
#      "Lock", any "Disconnect", "Select" and "Remove" in the folder browser, "Create", "Add", "Scan", "Connect", "Type",
#      "Set up", "Turn on", "Restart", "Allow", and the rows of the Unlock page. On the pages where a whole row is pressed
#      and one of these is among the rows (Settings' "More", Developer tools, the Unlock page) nothing is pressed but Back.
#   2. "Delete", "Download", "Retry" and "Cancel" are pressed only for a small test game whose name begins "PixelRelay test
#      game": the scenario names it in QA_MINE for that one press, the page must name it too, and for anything but "Download"
#      it must be a game the kit itself downloaded (they are listed in QA_OUT/.downloaded as they arrive).
#      q_press refuses everything else, and says why.
#   3. No save is changed but the test game's (QA_SAVE, and each emulator's own in QA_SOURCES, QA_CARDS and QA_STATE, which
#      their owner named for this). A copy is put aside before the first change (a_keep, q_keep_file), and the save is put
#      back as it was at the end (s_tidy; `s_one <scenario>` does both for a scenario run by itself).
#   4. A scenario that opens a page of setup with q_open_setup leaves setup again with q_setup_leave: opening it that way
#      marks the device as not set up, and saves are not synced until setup is done.
#   5. Paths on the device begin with a slash: MSYS_NO_PATHCONV, set below, keeps Git Bash from rewriting them.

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

# Opens the app at one of its pages by route: "home", "history" (Activity), "settings", "emu|<id>" (an emulator's page), "link|<id>"
# (its settings), "browse|<id>" (the folder browser), "game|@<id>|<key>", "about", "developer", "server", "library", "pairing" (Unlock).
q_open() { q_wake; q_sh "am start -S --activity-clear-task -n $QA_PKG/$QA_ACT --es screen '$1'" >/dev/null 2>&1; sleep "${2:-6}"; }
# The same, as a device that was never unlocked shows it. Nothing about the real unlock is touched; it ends when the app restarts.
q_open_locked() { q_wake; q_sh "am start -S -n $QA_PKG/$QA_ACT --es screen '$1' --ez locked true" >/dev/null 2>&1; sleep "${2:-6}"; }
# Brings the app forward without restarting it.
q_front() { q_wake; q_sh "am start -n $QA_PKG/$QA_ACT" >/dev/null 2>&1; sleep "${1:-3}"; }
q_shot() { q_adb exec-out screencap ${QA_DISPLAY:+-d $QA_DISPLAY} -p > "$QA_OUT/$1.png"; }
# What the screen shows below the status bar, as a fingerprint: the same twice means the same picture.
q_look() { q_adb exec-out screencap ${QA_DISPLAY:+-d $QA_DISPLAY} | python -I -c "
import sys,hashlib,struct
d=sys.stdin.buffer.read(); w,h=struct.unpack('<II',d[:8]); p=d[len(d)-w*h*4:]
print(hashlib.md5(p[w*4*(h//12):w*4*(h-h//12)]).hexdigest())"; }

# ---- Reading the page. Android describes what is on the screen (the text, and what each thing is called for a screen
# reader); ui.py reads that. A reading is of the screen as it is now: each one asks the device again.
q_dump() { q_sh "uiautomator dump --windows /sdcard/qa-ui.xml >/dev/null 2>&1; cat /sdcard/qa-ui.xml; rm -f /sdcard/qa-ui.xml"; }
# Reads a page that was fetched already (on standard input): l_read lines, l_read lit Next ... See ui.py for every reading.
l_read() { python -I -X utf8 "$QA_ROOT/android/qa/ui.py" "$QA_PKG" "$@" | tr -d '\r'; }
q_read() { q_dump | l_read "$@"; }
# What the app's page says, one piece of text to a line: text | middle across | middle down. Only what is on screen.
q_ui() { q_read lines; }
# Every control on the app's page that can be pressed, one to a line: its words | middle across | middle down | the number
# beside the words, if it shows one | every set of words inside it, parted by ';;'. A control's words are its own, or the
# first words inside it. The letter of a controller's button on a control is no word of it.
q_controls() { q_read controls; }
# The tab of the app on screen: Home, Activity or Settings, the one marked as chosen in the bar. Nothing on a page without the tabs.
q_section() { q_read section; }
# The page's name: its tab; on a page opened from another, the name on its Back piece (an emulator's name, "Settings");
# on a page of setup and a page built like one (Server, Set up game library, Unlock), its heading in capitals.
q_heading() { q_read heading; }
# The words of what is marked as chosen on the page, one to a line: its tab, a choice in the open menu of Activity, a theme.
q_selected() { q_read selected; }
# Goes to a tab of the page by its word ("On server", "Activity"), unless it is the one shown. Fails when it is not shown after.
q_tab() { q_selected | grep -qxF -- "$1" || q_press "$1" 1 "${2:-3}"; q_selected | grep -qxF -- "$1"; }
# The bottom card: what it says ("<name>. <file>. <what is so>. <what to do>"), then everything on it, one to a line:
# its mark, the saves to pick from, its button. Nothing when no card is up.
q_bottom() { q_read card; }
# Whether the button with these words can be pressed (yes), is dim (no), or is not on the page (none).
q_lit() { q_read lit "$1"; }

# The words of a page from its top to its foot, one to a line, as they stand: what is on screen, and what one scroll brings
# up that was not there before. q_words [how far across the page to scroll, in hundredths]
l_down() { awk -F' [|] ' '{ print $3 "\t" $1 }' | sort -n -s | cut -f2- | sed 's/ *$//'; }
q_words() { local one; one=$(q_ui | l_down); q_swipe_up "${1:-50}"; echo "$one"; q_ui | l_down | grep -vxFf <(echo "$one"); return 0; }
# Whether these lines stand in this order among the words given on standard input: yes or no. q_words | l_in_order "Sync" "Saves"
l_in_order() { awk -v want="$(printf '%s\034' "$@")" 'BEGIN { n = split(want, w, "\034") - 1; at = 1 } at <= n && $0 == w[at] { at++ } END { print (at > n) ? "yes" : "no" }'; }

# ---- Pressing. Everything a scenario presses goes through q_press, which keeps rules 1 and 2 at the top of this file.
QA_NEVER='sign out|erase|erase everything|reset|reset app|use another|test crash|crash|keep fewer|move games|lock|disconnect|disconnect .*|select|remove|create|add|scan|connect|type|set up|turn on|restart|allow|open wireless debugging|pair device with pairing code'
QA_OWN='delete|download|retry|cancel'
QA_WHOLE='Sign out|Erase everything|Reset app|Use another|Test crash|UNLOCK'
# q_may_press <the words> <the page's lines>: says why not, and fails, for what a check may not press.
q_may_press() {
    local word said; word=$(tr 'A-Z' 'a-z' <<< "$1"); said=$(cut -d'|' -f1 <<< "$2" | sed 's/ *$//')
    if grep -qxE -- "$QA_NEVER" <<< "$word"; then echo "refused: \"$1\" is never pressed by a check" >&2; return 1; fi
    if grep -qxE -- "$QA_OWN" <<< "$word"; then
        case "${QA_MINE:-}" in "PixelRelay test game"*) ;; *) echo "refused: \"$1\" is pressed only for a test game named in QA_MINE" >&2; return 1;; esac
        if [ "$word" != download ] && ! grep -qxF -- "$QA_MINE" "$QA_OUT/.downloaded" 2>/dev/null; then echo "refused: \"$1\": the kit did not download \"$QA_MINE\" itself" >&2; return 1; fi
        if ! grep -qF -- "$QA_MINE" <<< "$said"; then echo "refused: \"$1\": the page does not name \"$QA_MINE\"" >&2; return 1; fi
    fi
    if grep -qxE -- "$QA_WHOLE" <<< "$said" && ! grep -qxE 'back|done' <<< "$word"; then echo "refused: \"$1\": nothing is pressed on this page but Back" >&2; return 1; fi
    return 0
}
# Presses what says this, whole and in any case: q_press "Restore" [which one, from 1] [seconds to wait]. Fails when it is
# not on screen, and when it is something a check may not press. For a test game of the kit's own: QA_MINE="<its name>" q_press Delete
q_press() {
    local page at; page=$(q_dump)
    q_may_press "$1" "$(l_read lines <<< "$page")" || return 1
    at=$(l_read word "$1" "${2:-1}" <<< "$page")
    [ -n "$at" ] || { echo "not on screen: $1 (${2:-1})" >&2; return 1; }
    q_tap $at "${3:-3}"
}
# Presses something inside something else, each by its words as a pattern: q_press_in "Delete .*[?]" "Delete" presses the
# warning's own button and not the one under it. The same rules as q_press.
q_press_in() {
    local page at; page=$(q_dump)
    q_may_press "$2" "$(l_read lines <<< "$page")" || return 1
    at=$(l_read inside "$1" "$2" <<< "$page")
    [ -n "$at" ] || { echo "not on screen: $2 in $1" >&2; return 1; }
    q_tap $at "${3:-3}"
}
# Keeps this device's save where the app asks which of two to keep (PR-SCREEN-4): the save "from this device" on the bottom
# card, for two different saves and for a save that was held. The card is on Home, on the emulator's page and on the game's.
q_keep_mine() {
    local at; at=$(q_read oncard '.*from this device.*')
    [ -n "$at" ] || { echo "no save of this device to keep on the bottom card" >&2; return 1; }
    q_tap $at "${1:-3}"
}
# The save in use on a game's page, as its row says it: "<when> from <device>. <file> · <made by> · <size>", without the
# "In use" at its end. q_current [what made it, for a game whose page lists saves of several cores]
q_current() {
    local i row
    for i in 1 2 3 4 5 6 7 8; do
        row=$(q_read rows | sed 's/ | [0-9-]* | [0-9-]*$//' | awk -v by="$1" '/^Save\. .*\. (In use|Restored)$/ && (by=="" || index($0, " · " by " · ")) {print; exit}')
        [ -n "$row" ] && { sed -E 's/^Save\. //; s/\. (In use|Restored)$//' <<< "$row"; return 0; }
        q_swipe_up 75
    done; return 1
}
# Presses a save's row on a game's page, by what q_current said of it and the word at its right end: q_press_row "$row" Restore.
# The row is pressed as a whole. Scrolls to it. Fails when there is none. A save's row says the same of it for as long as
# it is kept; where the day or the device is said otherwise since, it is known by its time of day and its file.
q_press_row() {
    local i at
    for i in 1 2 3 4 5 6 7 8; do
        at=$(q_read rows | awk -F' [|] ' -v row="$1" -v word="$2" '
            BEGIN { if (match(row, /[0-9]+:[0-9][0-9]( [AP]M)?/)) { clock = substr(row, RSTART, RLENGTH); file = substr(row, RSTART + RLENGTH); sub(/^[^.]*\. /, "", file) } }
            $1 == "Save. " row ". " word { print $2, $3; found = 1; exit }
            !loose && clock != "" && index($1, clock) && index($1, file) && substr($1, length($1) - length(word) - 1) == ". " word { loose = $2 " " $3 }
            END { if (!found && loose) print loose }')
        [ -n "$at" ] && { q_tap $at "${3:-2}"; return 0; }; q_swipe_up 75
    done; echo "no $2 on the row $1" >&2; return 1
}
# Presses the first save's row of a game's page that says this word at its right end, scrolling to it: q_press_first Restore.
# The row is pressed as a whole; one that lies under the bottom card is not there to be pressed. Fails when there is none.
q_press_first() {
    local i at
    for i in 1 2 3 4 5 6 7 8; do
        at=$(q_read rows | awk -F' [|] ' -v word="$1" 'substr($1, length($1) - length(word) - 1) == ". " word { print $2, $3; exit }')
        [ -n "$at" ] && { q_tap $at "${2:-2}"; return 0; }; q_swipe_up 75
    done; echo "no row that says $1" >&2; return 1
}
# Scrolls down until the page says this. Fails when it never does. q_find <pattern> [how far across the page to scroll, in hundredths]
q_find() { local i; for i in 1 2 3 4 5 6 7 8; do q_ui | cut -d'|' -f1 | grep -qi -- "$1" && return 0; q_swipe_up "${2:-50}"; done; return 1; }
q_key() { local k; for k in "$@"; do q_sh "input keyevent KEYCODE_$k"; sleep 1; done; }
# A press at a place on the screen. Scenarios press by words (q_press): this is for the helpers here, which have looked first.
q_tap() { q_sh "input tap $1 $2"; sleep "${3:-2}"; }
q_back() { q_sh "input keyevent KEYCODE_BACK"; sleep "${1:-2}"; }
# The screen's size as the app is held, wide: across down.
q_size() { [ -n "${QA_SCREEN:-}" ] && { echo "$QA_SCREEN"; return; }; q_sh "wm size" | tr -d '\r' | tail -1 | grep -oE '[0-9]+x[0-9]+' | awk -Fx '{ if ($1 < $2) print $2, $1; else print $1, $2 }'; }
# Scrolls a list up by a swipe: q_swipe_up [how far across the page, in hundredths: 75 for the saves of a game's page, which are on its right]
q_swipe_up() { local w h; read -r w h <<< "$(q_size)"; w=${w:-1920}; h=${h:-1080}; q_sh "input swipe $((w * ${1:-50} / 100)) $((h * 70 / 100)) $((w * ${1:-50} / 100)) $((h * 30 / 100)) 300"; sleep 1; }

# ---- Setup. Opening a page of it marks the device as not set up (the app's own debug extra does): q_setup_leave ends that.
# Opens setup at one of its six pages, counted from 0: Welcome, Access, Server, Set up game library, Appearance, Your saves.
q_open_setup() { q_wake; q_sh "am start -S --activity-clear-task -n $QA_PKG/$QA_ACT --ei setupPage $1" >/dev/null 2>&1; sleep "${2:-7}"; }
q_setup_done() { q_pref 'name="setupDone"' | grep -q 'value="true"'; }
# Leaves setup as a person does, and fails when that did not end it. First by B: on a device that was set up before, B on
# Welcome leads back to Settings and nothing is done over. Else through the steps, by their own buttons: Start, Next, Sync,
# Done, each when it is lit; nothing else is pressed. A device that is still not set up after that is marked as set up in
# the app's own settings, so it is never left without sync, and that is said.
q_setup_leave() {
    local i word page
    for i in 1 2 3 4 5 6 7 8; do q_setup_done && return 0; q_back 2; done
    for i in $(seq 1 60); do
        q_setup_done && return 0
        page=$(q_dump)
        for word in Done Sync Next Start; do
            [ "$(l_read lit "$word" <<< "$page")" = yes ] && { q_press "$word" 1 3; continue 2; }
        done
        # A page that reads, compares or syncs: its button lights up when it is through.
        sleep 4
    done
    q_setup_done && return 0
    q_kill; q_own "sed -i 's#<boolean name=\"setupDone\" value=\"false\" />#<boolean name=\"setupDone\" value=\"true\" />#' shared_prefs/pixelrelay.xml"
    echo "setup was not left by its own buttons: the device was marked as set up in the app's own settings" >&2; return 1
}

# When the app last finished a pass, as the time its record of every save was written.
q_stamp() { q_own "stat -c %Y files/status.json" 2>/dev/null | tr -d '\r'; }
# Some devices refuse to force-stop an app that asked to be left running (PR-SYNC-7), without a word. So the app ends its own
# process here, and "off" is its process standing still: ended, Android would start it again within seconds.
# The detailed log, which some checks read, turns itself off after an hour: on for the next hour, whatever it was. The app is not running after it.
q_detail() { q_kill; q_own "sed -i '/ui:detailUntil/d; s#</map>#<string name=\"ui:detailUntil\">$(( $(date +%s) + 3600 ))000</string></map>#' shared_prefs/pixelrelay.xml"; }
q_kill() { q_sh "am force-stop $QA_PKG; for p in \$(pidof $QA_PKG); do run-as $QA_PKG kill -9 \$p; done" >/dev/null 2>&1; }
# The home screen comes to the front first: Android calls an app "not responding" whose page is in front while it stands still.
q_off() { q_sh "input keyevent KEYCODE_HOME; sleep 1; am force-stop $QA_PKG; for p in \$(pidof $QA_PKG); do run-as $QA_PKG kill -STOP \$p; done" >/dev/null 2>&1; }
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
# Puts a copy of a file of the device aside before a check changes it, and says where: q_keep_file <its path there> <a name for the copy>.
# Says nothing, and fails, when the copy is not the file byte for byte: then nothing is to be changed.
q_keep_file() {
    local kept="$QA_WORK/kept-$2-$(date +%Y%m%d-%H%M%S)"; q_adb exec-out "cat '$1'" > "$kept"
    [ -s "$kept" ] && [ "$(md5sum < "$kept" | cut -c1-32)" = "$(q_md5 "$1")" ] && echo "$kept" || { rm -f "$kept"; return 1; }
}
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
