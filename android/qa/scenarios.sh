# The checks, one function each. Source lib.sh first. Each changes only the one save named by QA_SAVE
# (a path below QA_SAVES_DIR, the device's RetroArch saves folder) and the stand-in device's own folder.
#
# The stand-in device is "B"; the real one is "A".

a_save() { echo "$QA_SAVES_DIR/$QA_SAVE"; }
a_line() { q_status "$QA_SAVE" | head -1; }
# The mark at the end of the save: its last four bytes, so a change can be made and then told apart.
a_byte() { q_sh "tail -c 4 '$(a_save)' | od -An -tx1" | tr -d ' \r\n'; }
b_byte() { tail -c 4 "$QA_WORK/saves/$QA_SAVE" | od -An -tx1 | tr -d ' \r\n'; }
b_touch() { l_mark "$QA_WORK/saves/$QA_SAVE" "$1"; }
a_touch() { q_mark "$(a_save)" "$1"; }

# A second device joins with an empty saves folder: every save comes down into the folder it went up from.
s_join() {
    q_begin "A second device joins with nothing"
    rm -rf "$QA_WORK/saves" "$QA_WORK/line-ledger"; mkdir -p "$QA_WORK/saves"
    local out; out=$(b_sync)
    q_expect "saves arrive on the second device" "$out" "RECEIVED: [1-9][0-9]*"
    q_expect "nothing is sent, nothing clashes" "$(echo "$out" | grep -cE '^(SENT|CONFLICT|FAILED)')" "^0$"
    q_expect "the test save is in the same folder, and is the same save" "$(b_data "$QA_SAVE")" "^$(q_data "$(a_save)")$"
    q_expect "a second pass moves nothing" "$(b_sync | grep -cE '^(SENT|RECEIVED|CONFLICT|FAILED)')" "^0$"
    q_done
}

# A save changes on the device and reaches the other device.
s_up() {
    q_begin "A save changes on the device"
    local to; to=$(q_fresh); a_touch $to; q_pass
    q_expect "the device says it is sent or up to date" "$(a_line)" "SENT|IN_SYNC"
    q_expect "the second device receives it" "$(b_sync)" "RECEIVED: 1"
    q_expect "both hold the same save" "$(b_md5 "$QA_SAVE")" "^$(q_md5 "$(a_save)")$"
    q_done
}

# A save changes on the other device and reaches this one, with its emulator closed.
s_down() {
    q_begin "A save changes on another device"
    local to; to=$(q_fresh); b_touch $to
    q_expect "the second device sends it" "$(b_sync)" "SENT: 1"
    q_pass
    q_expect "the device says it was updated or is up to date" "$(a_line)" "RECEIVED|IN_SYNC"
    q_expect "the device holds the new save" "$(a_byte)" "^$to$"
    q_expect "both hold the same save" "$(q_md5 "$(a_save)")" "^$(b_md5 "$QA_SAVE")$"
    q_done
}

# Both devices change the same save: neither is overwritten, and the person is asked.
s_clash() {
    q_begin "Both devices change the same save"
    local mine theirs; mine=$(q_fresh); theirs=$(q_fresh)
    # The device is off while the other one sends: on, it would fetch that save within half a minute, and what was
    # changed after it would be progress, not a clash.
    q_off; q_expect "the device is off" "$(q_power)" "^off$"
    b_touch $theirs; b_sync >/dev/null; a_touch $mine; q_pass
    q_expect "the device asks instead of choosing" "$(a_line)" "CONFLICT"
    q_expect "the device's own save is untouched" "$(a_byte)" "^$mine$"
    q_open home 10; q_shot clash-home
    q_done
}

# The person keeps this device's save in a clash: it is sent, and the other device takes it.
# Run after s_clash.
s_clash_keep() {
    q_begin "The person keeps this device's save"
    local mine; mine=$(a_byte)
    q_open "game|$QA_GAME" 10; q_shot clash-pick; q_keep_mine 12
    q_expect "the device's save is sent" "$(a_line)" "SENT|IN_SYNC"
    q_expect "the other device takes it" "$(b_sync)" "RECEIVED: 1"
    q_expect "both hold the save that was kept" "$(b_byte)" "^$mine$"
    q_done
}

# RetroArch is turned off in its own settings: nothing moves until it is on again, in the folder it had.
s_pause() {
    q_begin "Sync off for one emulator"
    q_open "link|retroarch" 9; q_press Sync 1 4
    q_expect "it is kept off" "$(q_pref 'skip:retroarch')" 'value="true"'
    a_touch $(q_fresh) >/dev/null; q_pass
    q_expect "nothing reaches the other device" "$(b_sync | grep -c RECEIVED)" "^0$"
    q_open "link|retroarch" 9; q_press Sync 1 30
    q_expect "on again" "$(q_pref 'skip:retroarch')" 'value="false"'
    q_expect "the change reaches the other device" "$(b_sync)" "RECEIVED: 1"
    q_done
}

# A save from another device arrives while this one is awake and idle, with the app closed. The stand-in device
# does not tell other devices that it sent something, so this is the case where that message was lost.
s_idle() {
    q_begin "A newer save arrives on an idle device that was not told"
    b_sync >/dev/null; q_wake; q_sh "input keyevent KEYCODE_HOME"; sleep 5
    local to sent waited=0; to=$(q_fresh); b_touch "$to"; b_sync >/dev/null; sent=$(date +%s)
    while [ $waited -lt 360 ] && [ "$(a_byte)" != "$to" ]; do sleep 3; waited=$(( $(date +%s) - sent )); done
    q_expect "it arrives by itself (took ${waited}s)" "$(a_byte)" "^$to$"
    q_expect "and within a minute" "$waited" "^([0-9]|[1-5][0-9])$"
    q_done
}

# A newer save arrives while the emulator is on screen: it waits, the save here is untouched, and it is put
# in place by itself as soon as the emulator is left. s_open_wait <the emulator's package>
s_open_wait() {
    q_begin "A newer save arrives while the emulator is on screen"
    q_wake; q_sh "monkey -p $1 -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1; sleep 8
    local to was; to=$(q_fresh); was=$(a_byte); b_touch $to; b_sync >/dev/null
    # The stand-in device does not say that it has sent something, so that is done here.
    q_look_now; sleep 25
    q_expect "the save here is untouched while the emulator is on screen" "$(a_byte)" "^$was$"
    q_sh "input keyevent KEYCODE_HOME"; local left; left=$(date +%s)
    local waited=0; while [ $waited -lt 400 ] && [ "$(a_byte)" != "$to" ]; do sleep 3; waited=$(( $(date +%s) - left )); done
    q_expect "it arrives by itself after the emulator is left (took ${waited}s)" "$(a_byte)" "^$to$"
    q_expect "and within a minute" "$waited" "^([0-9]|[1-5][0-9])$"
    q_done
}

# One save, two RetroArch cores: the second device plays the test game with another core, so its RetroArch keeps
# saves in another folder. The save goes back and forth, each device holding it where its own core looks.
s_two_cores() {
    q_begin "Two devices play one save with different cores"
    local name folder; name=$(basename "$QA_SAVE"); folder=${QA_OTHER_CORE:-gpSP}
    local theirs="$QA_WORK/saves/$folder/$name"
    printf '{"items":[{"path":"/ROMs/x/%s.zip","core_name":"x (%s)"}]}' "${name%.*}" "$folder" > "$QA_WORK/content_history.lpl"; mkdir -p "$QA_WORK/saves/$folder"
    b_sync >/dev/null
    q_expect "the second device has the save in its own core's folder" "$(md5sum "$theirs" | cut -c1-32)" "^$(q_md5 "$(a_save)")$"
    l_mark "$theirs" "$(q_fresh)"; q_expect "played on there, it is sent" "$(b_sync)" "SENT: 1"; q_pass
    q_expect "and arrives where this device's core looks" "$(q_md5 "$(a_save)")" "^$(md5sum "$theirs" | cut -c1-32)$"
    a_touch "$(q_fresh)"; q_pass; b_sync >/dev/null
    q_expect "played on here, it arrives in the other core's folder there" "$(md5sum "$theirs" | cut -c1-32)" "^$(q_md5 "$(a_save)")$"
    q_expect "no folder of the other core is made here" "$(q_sh "ls '$QA_SAVES_DIR'" | grep -cx "$folder")" "^0$"
    # The second device goes back to the core this one uses, for the checks after this.
    rm -r "$QA_WORK/content_history.lpl" "$QA_WORK/saves" "$QA_WORK/line-ledger"; mkdir -p "$QA_WORK/saves"; b_sync >/dev/null
    q_done
}

# Puts the test save back as it was before the checks, and settles what that raises. A save going back to
# an earlier version is held, as it should be, so the person's answer is given: keep it.
s_tidy() {
    q_begin "The test save is put back as it was"
    a_touch ${QA_ORIGINAL_MARK:-ffffffff} >/dev/null; q_pass
    q_expect "going back to an earlier save is held, not sent" "$(a_line)" "HELD|IN_SYNC"
    if a_line | grep -q HELD; then q_open "game|$QA_GAME" 10; q_keep_mine 14; fi
    q_expect "kept on the person's word, and sent" "$(a_line)" "SENT|IN_SYNC"
    b_sync >/dev/null
    q_rest
    q_done
}

# The whole set that changes nothing but the test save. The clash is left for the person, or for s_clash_keep.
s_all() { s_join; s_up; s_down; s_idle; s_pause; s_clash; s_clash_keep; s_restore; s_two_cores; s_screens; s_controller; q_say ""; q_say "Failures: $QA_FAILS"; }

# An earlier save is put back with the app's own Restore button, reaches the other device, and is put back again.
s_restore() {
    q_begin "An earlier save is put back, and that is undone"
    local one two; a_touch "$(q_fresh)"; q_pass; one=$(q_md5 "$(a_save)"); a_touch "$(q_fresh)"; q_pass; two=$(q_md5 "$(a_save)")
    q_open "game|$QA_GAME" 12
    q_expect "the page offers earlier saves" "$(q_find '^Restore' && echo yes)" "^yes$"
    q_press Restore 1 2; q_until 15 "^Restored" q_ui >/dev/null; q_shot restore-done
    q_expect "the earlier save is in place" "$(q_until 20 "^$one" q_md5 "$(a_save)")" "^[0-9]+$"
    b_sync >/dev/null
    q_expect "the other device gets it" "$(b_md5 "$QA_SAVE")" "^$one$"
    q_pass; q_expect "an ordinary look leaves it" "$(q_md5 "$(a_save)") $(a_line)" "^$one .*(SENT|IN_SYNC)"
    q_open "game|$QA_GAME" 12; q_find '^Restore'; q_press Restore 1 2
    q_expect "the one it replaced can be put back" "$(q_until 20 "^$two" q_md5 "$(a_save)")" "^[0-9]+$"
    b_sync >/dev/null; q_expect "and the other device follows" "$(b_md5 "$QA_SAVE")" "^$two$"
    q_done
}

# Every scenario, for a release. QA_CARDS holds a line for each PS2 emulator: id package card key
s_release() {
    QA_FAILS=0; s_join; s_up; s_down; s_idle; s_pause; s_clash; s_clash_keep; s_restore; s_two_cores; s_screens; s_controller
    s_card_join armsx2 nethersx2; s_locked_screens; [ -n "${QA_EMULATOR:-}" ] && s_open_wait "$QA_EMULATOR"
    local id app card key; while read -r id app card key <&8; do [ -n "$id" ] && s_card_wait "$id" "$app" "$card" "$key"; done 8<<< "${QA_CARDS:-}"
    s_every_emulator; [ -n "${QA_EMULATOR:-}" ] && { s_disko "$QA_EMULATOR"; s_sleep "$QA_EMULATOR"; }; s_offline; [ -n "${QA_ROMS:-}" ] && s_games; [ -n "${QA_STATE:-}" ] && s_states_azahar; s_states_held; s_closed; s_tidy
    q_say ""; q_say "Failures: $QA_FAILS"
}

# With a controller alone: a page opened from Settings and left again puts the controller, and the page, where they were.
s_controller() {
    q_begin "A controller comes back to where it was"
    local top before away
    q_open settings 8; top=$(q_look)
    q_key DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN; before=$(q_look)
    q_expect "the controller moves the highlight" "$([ "$top" != "$before" ] && echo moved)" "^moved$"
    q_key BUTTON_A; sleep 3; away=$(q_look)
    q_expect "A opens the page" "$([ "$away" != "$before" ] && echo opened)" "^opened$"
    q_key BUTTON_B; sleep 3
    q_expect "B comes back to the same line" "$(q_look)" "^$before\$"
    q_done
}

# Every page a person can reach without changing anything, as pictures to look over.
s_screens() {
    q_begin "Pictures of every page"
    # Each page, and the name that must stand at its top. A page under another name, or none, is not the page that was asked for.
    local page name
    while IFS='=' read -r page name; do
        # The name is read once it is there: a page is not judged by the moment before it is drawn.
        q_open "$page" 8; q_until 10 "^$name" q_heading >/dev/null; q_shot "page-$(echo "$page" | tr '|' '-')"
        q_expect "$page is the page called $name" "$(q_heading)" "^$name"
    done <<< "home=Emulators
romm=Games
history=Activity
settings=Settings
queue=Queue
server=Server
folders=Games
about=About
link|retroarch=RetroArch
emu|retroarch=RetroArch
browse|retroarch=RetroArch"
    q_expect "no crash while looking" "$(q_crashes)" "^0$"
    q_done
}

# ---- PS2 memory cards. Each emulator's cards are a line of their own. ----

# A memory card as an emulator first makes it: the right size, nothing on it.
b_blank_card() { python -I -c "
import sys
open(sys.argv[1],'wb').write(b'\xff'*8650752)" "$QA_WORK/card-$1.ps2"; rm -rf "$QA_WORK/card-ledger-$1" "$QA_WORK/card-$1.ps2.undo"; }

# A second device with one emulator's empty card gets that emulator's saves, and no other emulator's.
# s_card_join <the emulator with saves> <another emulator>
s_card_join() {
    [ -n "$2" ] || set -- armsx2 nethersx2
    q_begin "A second device joins with empty memory cards ($1, $2)"
    b_blank_card "$1"; b_blank_card "$2"
    local got; got=$(b_card "$1")
    q_expect "$1: its saves arrive on the empty card" "$got" "RECEIVED"
    q_expect "$1: a second pass moves nothing" "$(b_card "$1" | grep -cE 'RECEIVED|SENT|CONFLICT|FAILED')" "^0$"
    q_expect "$2: nothing of $1's arrives on its card" "$(b_card "$2" | grep -c "@$1\]")" "^0$"
    q_done
}

# A PS2 emulator on the device, with a real game. The game is played by hand (or by taps written for that
# one game), because making a save is the game's own business:
#   1. start a game in the emulator and save in it; leave the emulator
#   2. q_status "@<emulator id>" shows the game SENT or IN_SYNC within a minute
#   3. b_card <emulator id> on a blank card (b_blank_card) receives it
#   4. change the second device's card, b_card again, and the device shows WAITING_FOR_EMULATOR until the
#      emulator is closed, then RECEIVED; the game then loads that save in the emulator
# What this proved for NetherSX2 and ARMSX2 is written down in the project's changelog.

# A newer save for one game on a memory card: the card is left alone for as long as its emulator runs, on screen or
# behind it, and changed once it is closed. Then the same in return, which puts the card's save back as it was.
# s_card_wait <emulator id> <its package> <the card on the device> <the game's key>
s_card_wait() {
    q_begin "A memory card waits until its emulator is closed ($1)"
    local id=$1 app=$2 card=$3 key=$4 was now before other kept
    # A card holds real saves: a copy is put aside before anything is changed on it.
    kept="$QA_WORK/kept-$id-$(date +%Y%m%d-%H%M%S).ps2"; q_adb exec-out "cat '$card'" > "$kept"
    q_expect "a copy of the card is kept first" "$(md5sum "$kept" | cut -c1-32)" "^$(q_md5 "$card")$"
    [ "$(md5sum "$kept" | cut -c1-32)" = "$(q_md5 "$card")" ] || { q_done; return; }
    [ -f "$QA_WORK/card-$id.ps2" ] || b_blank_card "$id"; b_card "$id" >/dev/null; q_sh "am force-stop $app"; q_pass
    before=$(q_card "$card" | sort); was=$(q_md5 "$card")
    q_sh "monkey -p $app -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1; sleep 8
    q_expect "another device changes the save" "$(b_card "$id" swap "$key")" "swapped: SENT"
    q_look_now
    q_expect "the device says the save waits" "$(q_until 60 "^WAITING_FOR_EMULATOR$" q_state "$key")" "^[0-9]+$"
    q_expect "the card is untouched while the emulator is on screen" "$(q_md5 "$card")" "^$was$"
    q_sh "input keyevent KEYCODE_HOME"; sleep 5; q_look_now; sleep 25
    q_expect "the emulator still runs behind the home screen" "$(q_sh "pidof $app")" "[0-9]"
    q_expect "and the card is still untouched" "$(q_md5 "$card")" "^$was$"
    q_sh "am force-stop $app"
    q_expect "closed, the save is put on the card within a minute" "$(q_until 60 "^(RECEIVED|IN_SYNC)$" q_state "$key")" "^[0-9]+$"; sleep 3
    now=$(q_card "$card" | sort)
    q_expect "one save on the card changed, and no other" "$(diff <(echo "$before") <(echo "$now") | grep -c '^>')" "^1$"
    q_expect "it is the other device's save" "$(l_card "$QA_WORK/card-$id.ps2")" "$(diff <(echo "$before") <(echo "$now") | sed -n 's/^> //p' | tr -d '\r')"
    b_card "$id" swap "$key" >/dev/null; q_look_now; q_until 180 "^$(echo "$before" | md5sum | cut -c1-32)$" card_sum "$card" >/dev/null
    q_expect "changed back there, the card is as it was" "$(card_sum "$card")" "^$(echo "$before" | md5sum | cut -c1-32)$"
    q_done
}
card_sum() { q_card "$1" | sort | md5sum | cut -c1-32; }

# The app an emulator is installed as here, by the app's own list. A core is RetroArch.
q_app() { case $1 in *-core|retroarch) echo "$QA_EMULATOR";; *) python -I -c "
import json,sys
print('\n'.join(p for e in json.load(open(sys.argv[1],encoding='utf-8'))['emulators'] if e['id']==sys.argv[2] for p in e['packages']))" "$QA_ROOT/android/app/src/main/resources/emulators.json" "$1" | tr -d '\r' | while read -r p; do q_sh "pm path $p" </dev/null | grep -q package && { echo "$p"; break; }; done;; esac; }

# Every emulator that keeps save files, one after another, with a real save of its own: a save written while the emulator
# is open goes up once it is left, he says so over it (PR-FIND-2), and the app's Restore button puts the save back into that folder, byte for byte. QA_SOURCES holds a
# line for each: id | the save's key | one file of the save on the device | the game's page | the emulator as named there, if the game has saves of several
q_disko_said() { q_own "cat files/diag/tech.log" | awk -F'\t' -v from="$1" '$1>=from && /Disko shows/ {said=$2} END {print said}'; }
s_every_emulator() {
    q_begin "Every emulator: its save goes up and comes back"; q_detail
    local id key file page by was from date app emu
    while IFS='|' read -r id key file page by <&9; do
        [ -n "$id" ] || continue
        # Which of the versions listed is the one in use: that is the one to be put back, and it need not be the newest.
        # A game's page is one emulator's (PR-SCREEN-5): it is opened as that emulator's, and the save in use there is the one.
        case "$id" in *-core|retroarch) emu=retroarch;; *) emu=$id;; esac
        q_open "game|@$emu|$page" 12; date=$(q_current); app=$(q_app "$id")
        q_sh "monkey -p $app -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1; sleep 10
        was=$(q_md5 "$file"); from=$(q_now); q_mark "$file" "$(q_fresh)"; sleep 1; q_sh "input keyevent KEYCODE_HOME"
        q_expect "$id: the save is there, and was changed" "$was $(q_md5 "$file")" "^[0-9a-f]{32} [0-9a-f]{32}$"
        # A file that belongs to its emulator cannot be given an older date from here: the app then leaves it alone for a minute first.
        q_until 100 "uploaded" q_since "$from" >/dev/null; q_until 30 "^(SENT|IN_SYNC)$" q_state "$key" >/dev/null
        q_expect "$id: it goes up" "$(q_state "$key") $(q_since "$from")" "^(SENT|IN_SYNC) .*uploaded"
        q_sh "monkey -p $app -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1; sleep 7
        # He may first say that the server is being asked: what counts is what he says once it has answered.
        q_until 30 "SAFE.*[Ss]ynced" q_disko_said "$from" >/dev/null; q_expect "$id: he says it is synced" "$(q_disko_said "$from")" "SAFE.*[Ss]ynced"
        q_shot "disko-$id"; q_sh "input keyevent KEYCODE_HOME; am force-stop $app"
        q_open "game|@$emu|$page" 12
        q_press_row "$date" Restore
        q_expect "$id: put back, the file is as it was" "$(q_until 40 "^$was" q_md5 "$file")" "^[0-9]+$"
        q_shot "every-$id"
    done 9<<< "$QA_SOURCES"
    local missing; missing=$(grep -vE '^#|^$' "$QA_ROOT/android/qa/emulators.txt" | awk '$2=="files"{print $1}' | while read -r id; do grep -q "^$id|" <<< "$QA_SOURCES" || echo "$id"; done)
    q_expect "none the app calls working was left out" "${missing:-none}" "^none$"
    q_done
}

# The server out of reach: said within seconds, everything else keeps working, and what waited goes when it is back.
# The device is cut off by its own Wi-Fi switch, so this needs a USB cable.
s_offline() {
    q_begin "Away from the server"
    q_open home 8; q_sh "svc wifi disable"; sleep 4
    local to from; to=$(q_fresh); a_touch "$to"; from=$(q_now); q_kill; q_sh "am start -n $QA_PKG/$QA_ACT" >/dev/null 2>&1
    q_expect "it is said on the home page within 20 seconds" "$(q_until 20 "out of reach|Offline" q_ui)" "^[0-9]+$"
    q_shot offline-home; sleep 10
    q_expect "the save waits, and is not called synced" "$(a_line)" "WAITING_FOR_SERVER"
    q_open "game|$QA_GAME" 10; q_expect "the game's page opens, and says it too" "$(q_find 'Server cannot be reached' && echo yes)" "^yes$"; q_shot offline-game
    q_sh "svc wifi enable; input keyevent KEYCODE_HOME"
    q_expect "back, it goes by itself within a minute and a half" "$(q_until 90 "^(SENT|IN_SYNC)$" q_state "$(a_line | sed 's/ |.*//')")" "^[0-9]+$"
    b_sync >/dev/null; q_expect "and the other device has it" "$(b_byte)" "^$to$"
    from=$(q_now); q_pass; q_expect "the unlock still works" "$(q_sh 'settings get global wifi_on' | tr -d '\r')$(q_since "$from" | grep -c 'folder')" "^10$"
    q_open history 6; q_expect "the activity list does not repeat it" "$(q_ui | grep -ciE 'offline|could not be reached')" "^[01]$"
    q_done
}

# Disko over an emulator (PR-DISKO-1, PR-DISKO-2): there while one is open, nowhere else, and synced while it stays open.
q_window() { q_sh "dumpsys window windows | grep -c 'Window{.* $QA_PKG}'" | tr -d '\r'; }
s_disko() {
    q_begin "Disko is over an open emulator, and over nothing else"
    b_sync >/dev/null; q_wake; q_sh "input keyevent KEYCODE_HOME"; sleep 3
    a_touch "$(q_fresh)"; q_look_now; sleep 4
    q_expect "nothing is over the home screen when a save goes" "$(q_window)" "^0$"
    q_sh "monkey -p $1 -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1
    q_expect "he comes when an emulator opens" "$(q_until 12 "[1-9]" q_window)" "^[0-9]+$"
    q_shot disko-open; q_sh "input keyevent KEYCODE_HOME"
    q_expect "he goes when it is left" "$(q_until 6 "^0" q_window)" "^[0-9]+$"
    q_done
}

# The device is put to sleep with an emulator open and a save just written: the save goes without waking it, and then
# nothing keeps it awake. On a cable a device may not sleep deeply: unplugged, it is tried by hand. s_sleep <the emulator's package>
q_kept() { q_sh "dumpsys power" | grep -c "PARTIAL_WAKE_LOCK.*PixelRelay:save"; }
s_sleep() {
    q_begin "Put to sleep right after a save"
    b_sync >/dev/null; q_wake; q_sh "monkey -p $1 -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1; sleep 8
    local to from; to=$(q_fresh); a_touch "$to"; q_sh "input keyevent KEYCODE_SLEEP"; from=$(date +%s)
    q_expect "it is kept awake to send it" "$(q_until 5 "^1" q_kept)" "^[0-9]+$"
    while [ $(( $(date +%s) - from )) -lt 40 ] && [ "$(b_byte)" != "$to" ]; do b_sync >/dev/null; done
    q_expect "another device has it (after $(( $(date +%s) - from ))s)" "$(b_byte)" "^$to$"
    # PR-SYNC-3: at most two minutes from the moment it was put to sleep. How long it took is printed.
    q_until $((120 - $(date +%s) + from)) "^0" q_kept >/dev/null; q_expect "nothing keeps it awake after that ($(( $(date +%s) - from ))s after sleep, 120 at most)" "$(q_kept)" "^0"
    q_expect "it was asleep all along" "$(q_sh "dumpsys power" | grep -oE "mWakefulness=[A-Za-z]+")" "Asleep|Dozing"
    q_wake; q_sh "input keyevent KEYCODE_HOME"
    q_done
}
q_note() { q_sh "dumpsys notification --noredact" | grep -A40 "pkg=$QA_PKG" | grep -E 'android.text='; }

# Games: the folder is scanned when asked, and a game the server lacks is listed as not on the server, with nothing to
# press and nothing sent (PR-GAME-3). The game is made up, a few bytes, and is taken off the device again. QA_ROMS is the games folder.
s_games() {
    q_begin "Games: found by a scan, never sent"
    local name="PixelRelay test game $(q_fresh).gba" file from; file="$QA_ROMS/gba/$name"
    q_sh "head -c 4096 /dev/urandom > '$file'"; from=$(q_now)
    q_open folders 8; q_press Scan 1 2
    q_expect "the scan ends and says what it found" "$(q_until 60 "Nothing new|Updated" q_ui)" "^[0-9]+$"; q_shot games-scan
    q_pass; q_expect "nothing is sent by itself" "$(q_since "$from" | grep -cE 'game[s]? (up|down)loaded')" "^0$"
    # Where it is listed says that the server lacks it; its own page offers nothing that would send it.
    q_open romm 9; q_expect "the Games page lists what is not on the server, apart" "$(q_ui | grep -ci 'not on server')" "^[1-9]"
    q_open "game|gba/$name" 12; q_shot games-not-on-server
    q_expect "there is nothing to press that would send it" "$(q_ui | grep -cE '^(Sync|Upload|Send|Later) ')" "^0$"
    q_pass; q_expect "nothing was sent after its page was opened" "$(q_since "$from" | grep -cE 'game[s]? uploaded')" "^0$"
    q_sh "rm '$file'"; q_open folders 6; q_press Scan 1 20
    q_done
}

# The pages as a device that was never unlocked shows them.
s_locked_screens() {
    q_begin "Pictures of the locked pages"
    local page
    for page in settings home; do q_open_locked "$page" 10; q_shot "locked-$page"; q_expect "$page says that Unlock is needed" "$(q_ui | grep -ci unlock)" "^[1-9]"; done
    q_open home 5
    q_expect "no crash while looking" "$(q_crashes)" "^0$"
    q_done
}

# An emulator's own save states (PR-STATE-2), with a real state Azahar made. QA_STATE is "<the state's path on the device>|<its
# game's number on the server>"; the states folder has been given in the app. The state is put back as it was at the end.
s_states_azahar() {
    q_begin "Azahar's save states go up, come down, and are put back"
    local path=${QA_STATE%%|*} rom=${QA_STATE##*|} name tmp="$QA_OUT/.state.tmp" mine theirs
    name=${path##*/}
    q_expect "its states folder is given" "$(q_pref 'src:states:azahar' | grep -c "${path%/*}")" "^1$"
    q_adb exec-out "cat '$path'" > "$tmp"; mine=$(md5sum "$tmp" | cut -c1-32)
    q_pass; q_expect "the state is on the server as it is here" "$(QA_SERVER=$QA_SERVER QA_WORK=$QA_WORK python -I "$QA_ROOT/android/qa/state.py" sum "$rom" "$name")" "^$mine$"
    # Another device saves over the slot: the same state with one byte more.
    cp "$tmp" "$tmp.2"; printf 'x' >> "$tmp.2"
    theirs=$(QA_SERVER=$QA_SERVER QA_WORK=$QA_WORK python -I "$QA_ROOT/android/qa/state.py" put "$rom" "$name" "$tmp.2" azahar)
    q_pass; q_expect "another device's newer state arrives" "$(q_until 90 "^$theirs" q_md5 "$path")" "^[0-9]+$"
    # Put back as it was: written again now, it is the newer one and goes up.
    q_adb push "$tmp" "$path" >/dev/null 2>&1; q_sh "touch '$path'"; sleep 65
    q_pass; q_expect "put back, it goes up again" "$(q_until 120 "^$mine$" env QA_SERVER=$QA_SERVER QA_WORK=$QA_WORK python -I "$QA_ROOT/android/qa/state.py" sum "$rom" "$name")" "^[0-9]+$"
    q_expect "and the device holds the state it had" "$(q_md5 "$path")" "^$mine$"
    rm -f "$tmp" "$tmp.2"
    q_done
}

# Every state the app calls synced is on the server as it is here (PR-STATE-2), whichever emulators the device has. Nothing is
# changed. All states of the other emulators are compared, and five of RetroArch's.
s_states_held() {
    q_begin "A state called synced is the same on the device and the server"
    local rom source path here none=1
    while IFS='|' read -r rom source path <&7; do
        [ -n "$rom" ] || continue; none=0
        here=$(q_sh "find /storage/emulated/0 /storage/????-???? -type f -path '*/${path//\'/?}' -exec md5sum {} + 2>/dev/null" | cut -c1-32)
        q_expect "$source: ${path##*/}" "$(QA_SERVER=$QA_SERVER QA_WORK=$QA_WORK python -I "$QA_ROOT/android/qa/state.py" held "$rom" | tr -d '\r' | grep -cxF "${here:-missing}")" "^[1-9]"
    done 7<<< "$(q_own "cat files/states-last.json" | python -I -X utf8 -c "
import sys,json
held=[s for s in json.load(sys.stdin) if s['outcome'] in ('IN_SYNC','SENT','RECEIVED') and s.get('path')]
for s in [s for s in held if s.get('source')]+[s for s in held if not s.get('source')][:5]: print(s['romId'],s.get('source') or 'retroarch',s['path'],sep='|')" | tr -d '\r')"
    # Nothing to compare proves nothing: without its last line this counts as not run.
    [ $none = 0 ] || { q_say "  no synced state on this device"; return; }
    q_expect "no crash" "$(q_crashes)" "^0$"
    q_done
}

# Taken off the recent apps screen, the app goes on (PR-SYNC-7): the same process, still looking after saves. The card is
# swiped away as a person does it. Force-stopped by the launcher, there would be no process, or another one.
s_closed() {
    q_begin "Closed from the recent apps, the app goes on"
    local before w h t
    q_front 6; before=$(q_sh "pidof $QA_PKG" | tr -d '\r')
    read -r w h <<< "$(q_sh "wm size" | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr x ' ')"
    [ "$w" -lt "$h" ] && { t=$w; w=$h; h=$t; }
    q_sh "input keyevent KEYCODE_APP_SWITCH"; sleep 3; q_shot closed-recents
    # Again when the first one came too soon: the app's own card is the one in the middle for as long as it is there.
    for t in 1 2 3; do q_sh "input swipe $((w/2)) $((h/2)) $((w/2)) 10 200"; sleep 4; q_sh "dumpsys activity recents" | grep -q "Recent #0.*$QA_PKG" || break; done
    q_expect "its card is gone" "$(q_sh "dumpsys activity recents" | grep -c "Recent #.*$QA_PKG")" "^0$"
    q_expect "it was running" "${before:-none}" "^[0-9]+$"
    q_expect "the same process goes on" "$(q_sh "pidof $QA_PKG" | tr -d '\r')" "^${before:-none}$"
    q_expect "its service goes on" "$(q_sh "dumpsys activity services $QA_PKG" | grep -c 'isForeground=true')" "^[1-9]"
    q_rest; q_done
}

# Not part of the release run: run by hand (s_walk) when wanted. What it reports is for a person to weigh, not a verdict.
# A control does what its words say (PR-SCREEN-1). Nothing here knows which emulators, games or pages a device has. Every
# control on the home page is pressed, whatever it is called; and so is every control on the top row of each page that
# opens. Where a page opens, the words at its top must be words the control carries; where the control shows a number,
# the page must list that many. A control that opens no page (it does something, or opens a tray) is not judged here.
# Words that do something to saves, games or settings are never pressed: QA_NOT_PRESSED adds to them.
s_walk() {
    q_begin "A control opens the page its words name"
    local skip="^(BACK|ON|OFF|PAUSED|SYNC|RESUME|UPLOAD|DOWNLOAD|USE|REMOVE|KEEP|RESTORE|DELETE|DISCONNECT|SCAN|ADD|CHANGE|NONE|ALL|MANAGE|OPEN|VIEW|CLOSE|CONTINUE|DISKO.*${QA_NOT_PRESSED:+|$QA_NOT_PRESSED})\$"
    plain() { tr 'A-Z' 'a-z' <<< "$1" | tr -cd 'a-z0-9'; }
    # The controls of the page on screen that may be pressed: by their words alone, never by where they are.
    pressable() { q_controls | awk -F' [|] ' -v skip="$skip" 'toupper($1) !~ skip && !seen[$1]++' ; }
    words() { q_ui | cut -d'|' -f1 | sort | md5sum | cut -c1-12; }
    # Presses one control of the page on screen and judges the page it opens. Fails (quietly) when none opened.
    press() {
        local label=$1 x=$2 y=$3 number=$4 all=$5 before section heading listed b part ok=no
        section=$(q_section); before=$(words); q_tap "$x" "$y" 7
        # The same words as before, or neither a way back nor another section: no page was opened that has a name to hold to.
        if [ "$(words)" = "$before" ] || { ! q_ui | grep -qi '^BACK |' && [ "$(q_section)" = "$section" ]; }; then q_ui | grep -q '^CLOSE |' && q_press CLOSE 1 2; return 1; fi
        heading=$(q_heading); b=$(plain "$heading")
        while IFS= read -r part; do part=$(plain "$part"); [ -n "$part" ] && [ -n "$b" ] && { [[ "$part" == *"$b"* ]] || [[ "$b" == *"$part"* ]]; } && ok=yes; done <<< "${all//;;/$'\n'}"
        q_expect "\"$label\" opens a page called that (it is called \"$heading\")" "$ok" "^yes$"
        if [ -n "$number" ]; then
            listed=$(q_ui | sed -n 's/^Games listed: \([0-9]*\).*/\1/p' | head -1)
            [ -n "$listed" ] && q_expect "\"$label\" says $number, and its page lists as many" "$listed" "^$number$"
        fi
        return 0
    }
    field() { sed 's/^ *//; s/ *$//' <<< "$1"; }
    q_open home 14
    local home tops label x y number all tl tx ty tn ta count=0
    home=$(pressable)
    q_expect "the home page has controls to press" "$(grep -c . <<< "$home")" "^[1-9]"
    while IFS='|' read -r label x y number all <&7; do
        label=$(field "$label"); [ -n "$label" ] || continue
        q_open home 10
        press "$label" "$(field "$x")" "$(field "$y")" "$(field "$number")" "$all" || continue
        count=$((count + 1))
        # The controls along the top of the page that opened. Each is reached afresh, from the home page.
        tops=$(pressable | awk -F' [|] ' '$3<135')
        while IFS='|' read -r tl tx ty tn ta <&8; do
            tl=$(field "$tl"); [ -n "$tl" ] || continue
            q_open home 10; q_tap "$(field "$x")" "$(field "$y")" 7
            press "$label > $tl" "$(field "$tx")" "$(field "$ty")" "" "$ta"
        done 8<<< "$tops"
    done 7<<< "$home"
    q_expect "pages were opened" "$count" "^[1-9]"
    q_done
}
