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
    q_expect "saves arrive on the second device" "$out" "RECEIVED: [0-9]+"
    q_expect "nothing is sent, nothing clashes" "$(echo "$out" | grep -cE '^(SENT|CONFLICT|FAILED)')" "^0$"
    q_expect "the test save is in the same folder, and is the same save" "$(b_data "$QA_SAVE")" "^$(q_data "$(a_save)")$"
    q_expect "a second pass moves nothing" "$(b_sync | grep -cE '^(SENT|RECEIVED|CONFLICT|FAILED)')" "^0$"
}

# A save changes on the device and reaches the other device.
s_up() {
    q_begin "A save changes on the device"
    local to; to=$(q_fresh); a_touch $to; q_pass
    q_expect "the device says it is sent or up to date" "$(a_line)" "SENT|IN_SYNC"
    q_expect "the second device receives it" "$(b_sync)" "RECEIVED: 1"
    q_expect "both hold the same save" "$(b_md5 "$QA_SAVE")" "^$(q_md5 "$(a_save)")$"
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
}

# Both devices change the same save: neither is overwritten, and the person is asked.
s_clash() {
    q_begin "Both devices change the same save"
    local mine theirs; mine=$(q_fresh); theirs=$(q_fresh)
    # The device is off while the other one sends: on, it would fetch that save within half a minute, and what was
    # changed after it would be progress, not a clash.
    q_sh "am force-stop $QA_PKG"
    b_touch $theirs; b_sync >/dev/null; a_touch $mine; q_pass
    q_expect "the device asks instead of choosing" "$(a_line)" "CONFLICT"
    q_expect "the device's own save is untouched" "$(a_byte)" "^$mine$"
    q_open home 10; q_shot clash-home
}

# The person keeps this device's save in a clash: it is sent, and the other device takes it.
# Run after s_clash. The tap is where "Keep" under "This device" is on a 1280x960 screen; set QA_KEEP_MINE for another.
s_clash_keep() {
    q_begin "The person keeps this device's save"
    local mine; mine=$(a_byte)
    q_open home 10; q_tap ${QA_PICK:-1155 452} 4; q_shot clash-pick; q_tap ${QA_KEEP_MINE:-385 595} 12
    q_expect "the device's save is sent" "$(a_line)" "SENT|IN_SYNC"
    q_expect "the other device takes it" "$(b_sync)" "RECEIVED: 1"
    q_expect "both hold the save that was kept" "$(b_byte)" "^$mine$"
}

# Sync is paused for RetroArch on its own page: a change is recorded and nothing moves until it is resumed.
# The tap is where the ON/PAUSED switch is on a 1280x960 screen; set QA_SWITCH for another.
s_pause() {
    q_begin "Sync paused for one emulator"
    q_open "emu|retroarch" 9; q_tap ${QA_SWITCH:-1195 120} 4
    q_expect "the pause is kept" "$(q_pref 'paused:retroarch')" 'value="true"'
    a_touch $(q_fresh) >/dev/null; q_pass
    q_expect "the change is recorded and waits" "$(a_line)" "PAUSED"
    q_expect "nothing reaches the other device" "$(b_sync | grep -c RECEIVED)" "^0$"
    q_open "emu|retroarch" 9; q_tap ${QA_SWITCH:-1195 120} 30
    q_expect "resumed" "$(q_pref 'paused:retroarch')" 'value="false"'
    q_expect "the change reaches the other device" "$(b_sync)" "RECEIVED: 1"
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
}

# A newer save arrives while the emulator is on screen: it waits, the save here is untouched, and it is put
# in place by itself as soon as the emulator is left. s_open_wait <the emulator's package>
s_open_wait() {
    q_begin "A newer save arrives while the emulator is on screen"
    q_wake; q_sh "monkey -p $1 -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1; sleep 8
    local to was; to=$(q_fresh); was=$(a_byte); b_touch $to; b_sync >/dev/null
    # Nothing tells the device from here, so it is asked to look, as another device's send would ask it.
    q_sh "am start-foreground-service -n $QA_PKG/$QA_PKG.app.SyncService -a io.github.anakin06labs.pixelrelay.SYNC" >/dev/null 2>&1; sleep 25
    q_expect "the save here is untouched while the emulator is on screen" "$(a_byte)" "^$was$"
    q_sh "input keyevent KEYCODE_HOME"; local left; left=$(date +%s)
    local waited=0; while [ $waited -lt 400 ] && [ "$(a_byte)" != "$to" ]; do sleep 3; waited=$(( $(date +%s) - left )); done
    q_expect "it arrives by itself after the emulator is left (took ${waited}s)" "$(a_byte)" "^$to$"
    q_expect "and within a minute" "$waited" "^([0-9]|[1-5][0-9])$"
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
}

# Puts the test save back as it was before the checks, and settles what that raises. A save going back to
# an earlier version is held, as it should be, so the person's answer is given: keep it.
# The taps are where "Pick" and the right-hand "Keep" are on a 1280x960 screen.
s_tidy() {
    q_begin "The test save is put back as it was"
    a_touch ${QA_ORIGINAL_MARK:-ffffffff} >/dev/null; q_pass
    q_expect "going back to an earlier save is held, not sent" "$(a_line)" "HELD|IN_SYNC"
    if a_line | grep -q HELD; then q_open home 10; q_tap ${QA_PICK:-1155 452} 4; q_tap ${QA_KEEP_CHANGED:-865 588} 14; fi
    q_expect "kept on the person's word, and sent" "$(a_line)" "SENT|IN_SYNC"
    b_sync >/dev/null
    q_rest
}

# The whole set that changes nothing but the test save. The clash is left for the person, or for s_clash_keep.
s_all() { s_join; s_up; s_down; s_idle; s_pause; s_clash; s_clash_keep; s_two_cores; s_screens; s_controller; q_say ""; q_say "Failures: $QA_FAILS"; }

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
}

# Every page a person can reach without changing anything, as pictures to look over.
s_screens() {
    q_begin "Pictures of every page"
    local page
    for page in home emulators settings folders history about "link|retroarch" "emu|retroarch" "browse|retroarch"; do
        q_open "$page" 8; q_shot "page-$(echo "$page" | tr '|' '-')"
    done
    q_expect "no crash while looking" "$(q_crashes)" "^0$"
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
}

# A PS2 emulator on the device, with a real game. The game is played by hand (or by taps written for that
# one game), because making a save is the game's own business:
#   1. start a game in the emulator and save in it; leave the emulator
#   2. q_status "@<emulator id>" shows the game SENT or IN_SYNC within a minute
#   3. b_card <emulator id> on a blank card (b_blank_card) receives it
#   4. change the second device's card, b_card again, and the device shows WAITING_FOR_EMULATOR until the
#      emulator is closed, then RECEIVED; the game then loads that save in the emulator
# What this proved for NetherSX2 and ARMSX2 is written down in the project's changelog.

# The pages as a device that was never unlocked shows them.
s_locked_screens() {
    q_begin "Pictures of the locked pages"
    local page
    for page in emulators home; do q_open_locked "$page" 10; q_shot "locked-$page"; done
    q_open home 5
    q_expect "no crash while looking" "$(q_crashes)" "^0$"
}
