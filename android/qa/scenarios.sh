# The checks, one function each. Source lib.sh first. Each changes only the one save named by QA_SAVE
# (a path below QA_SAVES_DIR, the device's RetroArch saves folder) and the stand-in device's own folder; the few that
# use another emulator's own test save, a memory card or a save state say so, and take them from the private settings.
# What a check may do, and may never press, is at the top of lib.sh.
#
# The stand-in device is "B"; the real one is "A".

a_save() { echo "$QA_SAVES_DIR/$QA_SAVE"; }
a_line() { q_status "$QA_SAVE" | head -1; }
# The mark at the end of the save: its last four bytes, so a change can be made and then told apart.
a_byte() { q_sh "tail -c 4 '$(a_save)' | od -An -tx1" | tr -d ' \r\n'; }
b_byte() { tail -c 4 "$QA_WORK/saves/$QA_SAVE" | od -An -tx1 | tr -d ' \r\n'; }
b_touch() { l_mark "$QA_WORK/saves/$QA_SAVE" "$1"; }
# A copy of the test save as it was before the checks, put aside once, before the first of them changes it: s_tidy puts it back.
a_keep() { [ -n "${QA_KEPT:-}" ] && [ -f "$QA_KEPT" ] && return 0; QA_KEPT=$(q_keep_file "$(a_save)" save) && [ -n "$QA_KEPT" ]; }
# The first line of every scenario that changes the test save, on the device or by way of the other one. Without a copy nothing is changed.
a_kept() { a_keep && return 0; q_expect "a copy of the test save is put aside first" "none" "^kept$"; return 1; }
a_touch() { a_keep || { echo "no copy of the test save could be put aside: it was not changed" >&2; return 1; }; q_mark "$(a_save)" "$1"; }
# Said loudly at the end of a scenario that left the test save waiting for an answer: nothing syncs for that game until a
# person picks a save on the bottom card. It counts as a failure of its own.
a_settled() {
    a_line | grep -qE 'HELD|CONFLICT' || return 0
    QA_FAILS=$((QA_FAILS + 1))
    q_say "  FAIL  STILL HELD: settle it on the handheld. Open the test game's page and pick a save on the bottom card."
    echo "STILL HELD: the test save waits for an answer. Settle it on the handheld: open the game's page and pick a save on the bottom card." >&2
    return 1
}
# One scenario by itself, with the test save put back after it: s_one s_up
s_one() { "$@"; s_tidy; }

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
    a_kept || return
    local to; to=$(q_fresh); a_touch $to; q_pass
    q_expect "the device says it is sent or up to date" "$(a_line)" "SENT|IN_SYNC"
    q_expect "the second device receives it" "$(b_sync)" "RECEIVED: 1"
    q_expect "both hold the same save" "$(b_md5 "$QA_SAVE")" "^$(q_md5 "$(a_save)")$"
    q_done
}

# A save changes on the other device and reaches this one, with its emulator closed.
s_down() {
    q_begin "A save changes on another device"
    a_kept || return
    local to; to=$(q_fresh); b_touch $to
    q_expect "the second device sends it" "$(b_sync)" "SENT: 1"
    q_pass
    q_expect "the device says it was updated or is up to date" "$(a_line)" "RECEIVED|IN_SYNC"
    q_expect "the device holds the new save" "$(a_byte)" "^$to$"
    q_expect "both hold the same save" "$(q_md5 "$(a_save)")" "^$(b_md5 "$QA_SAVE")$"
    q_done
}

# Both devices change the same save: neither is overwritten, and the person is asked, on the bottom card, with the
# two saves to pick from (PR-SCREEN-4).
s_clash() {
    q_begin "Both devices change the same save"
    a_kept || return
    local mine theirs card; mine=$(q_fresh); theirs=$(q_fresh)
    # The device is off while the other one sends: on, it would fetch that save within half a minute, and what was
    # changed after it would be progress, not a clash.
    q_off; q_expect "the device is off" "$(q_power)" "^off$"
    b_touch $theirs; b_sync >/dev/null; a_touch $mine; q_pass
    q_expect "the device asks instead of choosing" "$(a_line)" "CONFLICT"
    q_expect "the device's own save is untouched" "$(a_byte)" "^$mine$"
    q_open home 10; q_shot clash-home
    # On the game's own page the card is that game's, whatever else waits on the device.
    q_open "game|$QA_GAME" 10; q_shot clash-card; card=$(q_bottom)
    q_expect "the bottom card says there are two different saves, and asks which to keep" "$(head -1 <<< "$card")" "\. Two different saves\. Pick the one to keep$"
    q_expect "it has this device's save and the other's to pick from, and no button" "$(tail -n +2 <<< "$card" | grep -c 'from ') $(grep -c 'from this device' <<< "$card") $(grep -cxE 'Download|Unlock|Choose|Restart|Connect|Allow|Retry|Cancel|Turn on' <<< "$card")" "^2 1 0$"
    q_done
}

# The person keeps this device's save in a clash: it is sent, and the other device takes it.
# Run after s_clash.
s_clash_keep() {
    q_begin "The person keeps this device's save"
    local mine; mine=$(a_byte)
    q_open "game|$QA_GAME" 10; q_shot clash-pick; q_keep_mine 12
    q_expect "the device's save is sent" "$(a_line)" "SENT|IN_SYNC"
    q_expect "the card is gone once it is answered" "$(q_bottom | grep -c 'Two different saves')" "^0$"
    q_expect "the other device takes it" "$(b_sync)" "RECEIVED: 1"
    q_expect "both hold the save that was kept" "$(b_byte)" "^$mine$"
    a_settled
    q_done
}

# A save that goes back to an earlier one is held, not sent (PR-SAFE-3), and the bottom card shows it with its two
# saves: the one on this device, and the one last synced. Kept on the person's word, it is sent.
s_held() {
    q_begin "A save that went back to an earlier one is held, with its two saves on the bottom card"
    a_kept || return
    local one two card
    one=$(q_fresh); a_touch "$one"; q_pass; two=$(q_fresh); a_touch "$two"; q_pass
    q_expect "two changes went up, one after the other" "$(a_line)" "SENT|IN_SYNC"
    b_sync >/dev/null; a_touch "$one"; q_pass
    q_expect "gone back to the earlier one, the save is held" "$(a_line)" "HELD"
    q_expect "and the other device is sent nothing" "$(b_sync | grep -c RECEIVED) $(b_byte)" "^0 $two$"
    q_open "game|$QA_GAME" 10; q_shot held-card; card=$(q_bottom)
    q_expect "the bottom card says why it was held, and asks which to keep" "$(head -1 <<< "$card")" "\. (Older save|Major change|Smaller save|Different format)\. Pick the one to keep$"
    q_expect "one of its two saves is this device's" "$(grep -c 'from this device' <<< "$card")" "^1$"
    q_expect "the other is the one last synced" "$(grep -c 'last synced' <<< "$card")" "^1$"
    q_expect "it has no button: the two saves are what is pressed" "$(grep -cxE 'Download|Unlock|Choose|Restart|Connect|Allow|Retry|Cancel|Turn on' <<< "$card")" "^0$"
    a_line | grep -q HELD && q_keep_mine 14
    # Once more where the first press did not take: the save is not left waiting for a person.
    a_line | grep -q HELD && { q_open "game|$QA_GAME" 10; q_keep_mine 14; }
    q_expect "kept on the person's word, it is sent" "$(a_line)" "SENT|IN_SYNC"
    q_expect "and the card is gone" "$(q_bottom | grep -c 'Pick the one to keep')" "^0$"
    b_sync >/dev/null
    a_settled
    q_done
}

# RetroArch is turned off by the Sync row of its own settings: nothing moves until it is on again, in the folder it had.
s_pause() {
    q_begin "Sync off for one emulator"
    a_kept || return
    sync_row() { q_ui | cut -d'|' -f1 | sed 's/ *$//' | grep '^Sync\. '; }
    q_open "link|retroarch" 9
    q_expect "its Sync row is a switch, and it is on" "$(sync_row)" "^Sync\. Saves( and save states)?\. On$"
    q_press Sync 1 4
    q_expect "it is kept off" "$(q_pref 'skip:retroarch')" 'value="true"'
    q_expect "the row says so" "$(sync_row)" "\. Off$"
    a_touch $(q_fresh) >/dev/null; q_pass
    q_expect "nothing reaches the other device" "$(b_sync | grep -c RECEIVED)" "^0$"
    q_open "link|retroarch" 9; q_press Sync 1 30
    q_expect "on again" "$(q_pref 'skip:retroarch')" 'value="false"'
    # Never left off: a press that did not take is made once more.
    q_pref 'skip:retroarch' | grep -q 'value="true"' && { q_open "link|retroarch" 9; q_press Sync 1 30; }
    q_expect "the change reaches the other device" "$(b_sync)" "RECEIVED: 1"
    q_done
}

# A save from another device arrives while this one is awake and idle, with the app closed. The stand-in device
# does not tell other devices that it sent something, so this is the case where that message was lost.
s_idle() {
    q_begin "A newer save arrives on an idle device that was not told"
    a_kept || return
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
    a_kept || return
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
    a_kept || return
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

# Puts the test save back as it was before the checks, byte for byte, from the copy that was put aside, and settles what
# that raises. A save going back to an earlier version is held, as it should be, so the person's answer is given: keep it.
s_tidy() {
    q_begin "The test save is put back as it was"
    local kept=${QA_KEPT:-}
    if [ -n "$kept" ] && [ -f "$kept" ]; then
        q_adb push "$kept" /data/local/tmp/qa.tmp >/dev/null 2>&1; q_sh "cp /data/local/tmp/qa.tmp '$(a_save)'; touch -d @\$(( \$(date +%s) - 300 )) '$(a_save)'; rm /data/local/tmp/qa.tmp"
    else
        # No scenario of this run changed it: only its mark is set to the one it had.
        q_mark "$(a_save)" ${QA_ORIGINAL_MARK:-ffffffff} >/dev/null
    fi
    q_pass
    q_expect "going back to an earlier save is held, not sent" "$(a_line)" "HELD|IN_SYNC"
    if a_line | grep -q HELD; then q_open "game|$QA_GAME" 10; q_keep_mine 14; fi
    if a_line | grep -q HELD; then q_open "game|$QA_GAME" 10; q_keep_mine 14; fi
    q_expect "kept on the person's word, and sent" "$(a_line)" "SENT|IN_SYNC"
    [ -n "$kept" ] && [ -f "$kept" ] && q_expect "the save is as it was before the checks, byte for byte" "$(q_md5 "$(a_save)")" "^$(md5sum < "$kept" | cut -c1-32)$"
    b_sync >/dev/null
    QA_KEPT=
    a_settled
    q_rest
    q_done
}

# The pages that are only read: nothing on the device is changed by them, but for setup's being opened and left again.
s_pages() { s_screens; s_controller; s_home; s_emulator_page; s_emulator_settings; s_activity; s_settings; s_unlock; s_library; s_setup; s_chosen; }

# The whole set that changes nothing but the test save. The clash is left for the person, or for s_clash_keep.
s_all() { s_join; s_up; s_down; s_idle; s_pause; s_clash; s_clash_keep; s_held; s_restore; s_two_cores; s_pages; s_tidy; q_say ""; q_say "Failures: $QA_FAILS"; }

# An earlier save is put back with the app's own Restore, on its row of the game's page, reaches the other device, and is put back again.
s_restore() {
    q_begin "An earlier save is put back, and that is undone"
    a_kept || return
    local one two; a_touch "$(q_fresh)"; q_pass; one=$(q_md5 "$(a_save)"); a_touch "$(q_fresh)"; q_pass; two=$(q_md5 "$(a_save)")
    # A save that still waits for an answer has no Restore, and its card lies over the rows: nothing is tried then.
    a_settled || { q_done; return; }
    q_open "game|$QA_GAME" 12
    q_expect "the save in use is marked In use" "$(q_current)" "."
    q_expect "an earlier save's row says Restore, and is pressed" "$(q_press_first Restore 2 && echo pressed)" "^pressed$"
    q_until 15 "^Restored" q_ui >/dev/null; q_shot restore-done
    q_expect "the earlier save is in place" "$(q_until 20 "^$one" q_md5 "$(a_save)")" "^[0-9]+$"
    b_sync >/dev/null
    q_expect "the other device gets it" "$(b_md5 "$QA_SAVE")" "^$one$"
    q_pass; q_expect "an ordinary look leaves it" "$(q_md5 "$(a_save)") $(a_line)" "^$one .*(SENT|IN_SYNC)"
    q_open "game|$QA_GAME" 12; q_press_first Restore 2
    q_expect "the one it replaced can be put back" "$(q_until 20 "^$two" q_md5 "$(a_save)")" "^[0-9]+$"
    b_sync >/dev/null; q_expect "and the other device follows" "$(b_md5 "$QA_SAVE")" "^$two$"
    q_done
}

# Every scenario, for a release. QA_CARDS holds a line for each PS2 emulator: id package card key
s_release() {
    QA_FAILS=0; s_join; s_up; s_down; s_idle; s_pause; s_clash; s_clash_keep; s_held; s_restore; s_two_cores; s_pages
    s_card_join armsx2 nethersx2; s_locked_screens; [ -n "${QA_EMULATOR:-}" ] && s_open_wait "$QA_EMULATOR"
    local id app card key; while read -r id app card key <&8; do [ -n "$id" ] && s_card_wait "$id" "$app" "$card" "$key"; done 8<<< "${QA_CARDS:-}"
    s_every_emulator; [ -n "${QA_EMULATOR:-}" ] && { s_disko "$QA_EMULATOR"; s_sleep "$QA_EMULATOR"; }; s_offline; [ -n "${QA_ROMS:-}" ] && s_games; [ -n "${QA_FETCH:-}" ] && s_fetch "$QA_FETCH"
    [ -n "${QA_STATE:-}" ] && s_states_azahar; s_states_held; s_closed; s_tidy
    q_say ""; q_say "Failures: $QA_FAILS"
}

# With a controller alone: a part opened from Settings and left again puts the controller, and the page, where they were.
# The fourth row down is Permissions: it lists what is still to allow, and nothing in it is pressed.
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
    # Each page, the name that must stand at its top, and a line that must be on it besides: a page under another name, or
    # none, is not the page that was asked for. A page opened from Settings is named on the right of its bar.
    local page name also
    while IFS='=' read -r page name also; do
        # The name is read once it is there: a page is not judged by the moment before it is drawn.
        q_open "$page" 8; q_until 10 "^$name" q_heading >/dev/null; q_shot "page-$(echo "$page" | tr '|' '-')"
        q_expect "$page is the page called $name" "$(q_heading)" "^$name"
        [ -n "$also" ] && q_expect "$page says \"$also\"" "$(q_ui | cut -d'|' -f1 | sed 's/ *$//')" "^$also$"
    done <<< "home=Home=
history=Activity=All
settings=Settings=Appearance
about=Settings=About
developer=Settings=Developer tools
server=ROMM SERVER=
library=SET UP GAME LIBRARY=
pairing=UNLOCK=
link|retroarch=RetroArch=Settings
emu|retroarch=RetroArch=Played
browse|retroarch=RetroArch=Saves folder"
    q_open home 5
    q_expect "no crash while looking" "$(q_crashes)" "^0$"
    q_done
}

# ---- The pages of the app, read as a person reads them: by the words on them and by what is marked as chosen. ----

# The words of a tab's page that are among these, from left to right, each once: l_across "All" "Saves" ... (the page's lines on standard input)
l_across() { awk -F' [|] ' -v want="$(printf '%s\034' "$@")" 'BEGIN { n = split(want, w, "\034") - 1; for (i = 1; i <= n; i++) is[w[i]] = 1 } is[$1] { print $2 "|" $1 }' | sort -n -s | cut -d'|' -f2 | uniq | tr '\n' ','; }
# Every mark there is, as it is said for a screen reader beside a name.
QA_MARKS='Synced|Checking|Uploading|Downloading|Waiting for a first save|Sync off|Not on server|Locked by Android|Not synced|Newer save found'

# Home (PR-SCREEN-5): the three tabs, and one card for each emulator with its name and its one mark. Nothing is pressed.
s_home() {
    q_begin "Home: the three tabs, and a card for each emulator with its mark"
    local lines cards
    q_open home 10; q_shot home; lines=$(q_ui)
    q_expect "it is the Home tab" "$(q_section)" "^Home$"
    q_expect "the three tabs stand in their order" "$(l_across Home Activity Settings <<< "$lines")" "^Home,Activity,Settings,$"
    cards=$(cut -d'|' -f1 <<< "$lines" | sed 's/ *$//' | grep -E ": ($QA_MARKS)$" | grep -v '^Last played: ' | sort -u)
    q_expect "each emulator's card says its name and its mark" "$(grep -c . <<< "$cards")" "^[1-9]"
    q_expect "Search and View are its controls" "$(cut -d'|' -f1 <<< "$lines" | sed 's/ *$//' | grep -cxE 'Search|View')" "^2$"
    q_expect "no crash" "$(q_crashes)" "^0$"
    q_done
}

# An emulator's page (PR-GAME-5): three tabs, Played first; each lists its games or says that it has none; a game the
# server lacks is among the games on the device and nowhere else. Nothing is pressed but the tabs. s_emulator_page [emulator id]
s_emulator_page() {
    local emu=${1:-retroarch} lines listed tab games none ok name at
    q_begin "An emulator's page: its three tabs, and what each lists ($emu)"
    # Opened from its card on Home, as a person opens it, it shows Played. Opened by its route alone it shows the tab it
    # showed last, for as long as the app has not been stopped.
    q_open "emu|$emu" 10; name=$(q_heading)
    q_open home 10; at=$(q_read node "$(sed 's/[][\\.*^$()+?{}|]/\\&/g' <<< "$name"): .*" 1 pressable)
    [ -n "$at" ] && q_tap $at 6
    q_shot "emulator-$emu"; lines=$(q_ui)
    q_expect "opened from its card on Home, it is the emulator's page" "${at:+card }$(q_heading)" "^card $name$"
    q_expect "it opens on Played" "$(q_selected | grep -cx Played)" "^1$"
    q_expect "its tabs are Played, On device and On server, in that order" "$(l_across Played "On device" "On server" <<< "$lines")" "^Played,On device,On server,$"
    q_expect "Search, Sort, View and Settings are its controls" "$(cut -d'|' -f1 <<< "$lines" | sed 's/ *$//' | grep -cxE 'Search|Sort|View|Settings')" "^4$"
    listed=$(sed -n 's/^Games listed: \([0-9]*\).*/\1/p' <<< "$lines" | head -1)
    q_expect "it says how many games Played lists" "${listed:-none}" "^[0-9]+$"
    for tab in "On device" "On server" "Played"; do
        q_tab "$tab" 3; games=$(q_read games); none=$(q_ui | grep -cE '^(No games played|No games found) ')
        q_shot "emulator-$emu-$(tr ' ' '-' <<< "$tab")"
        q_expect "$tab is shown when it is gone to" "$(q_selected | grep -cxF -- "$tab")" "^1$"
        # Under "On server" nothing is said while the server cannot be asked: nothing is known to be missing.
        ok='^[1-9][0-9]* 0$|^0 1$'; [ "$tab" = "On server" ] && ok="$ok|^0 0\$"
        q_expect "$tab lists games, or says that it has none" "$(grep -c . <<< "$games") $none" "$ok"
        case "$tab" in
            Played) q_expect "Played has as many as it says, and none the server lacks" "$([ "${listed:-0}" -gt 0 ] && echo some || echo none) $(grep -c . <<< "$games" | sed 's/^[1-9][0-9]*$/some/; s/^0$/none/') $(grep -c 'Missing on server' <<< "$games")" "^(some some|none none) 0$";;
            "On device") q_expect "a game the server lacks cannot be pressed there" "$(grep 'Missing on server' <<< "$games" | grep -c ' | pressable | ')" "^0$";;
            "On server") q_expect "every game there can be ticked, and none is one the server lacks" "$(grep -c ' | still | ' <<< "$games") $(grep -c 'Missing on server' <<< "$games")" "^0 0$";;
        esac
    done
    q_expect "no crash" "$(q_crashes)" "^0$"
    q_done
}

# A game ticked under "On server": the bottom card says "1 game chosen", with Download as its one button. The tick is
# taken away again and nothing is downloaded: Download is not pressed. The grid has the boxes to tick, so a device that
# shows the list is switched to the grid for this, and back. s_chosen [emulator id]
# The list is the view until another is chosen: only a stored "false" is the grid.
s_chosen() {
    local emu=${1:-retroarch} list game name from card
    q_begin "A game ticked under On server: the bottom card says 1 game chosen ($emu)"
    list=$(q_pref 'name="emu:list"' | grep -c 'value="false"' | tr 01 10); from=$(q_now)
    q_open "emu|$emu" 10; q_grid "$list"
    q_expect "On server is gone to" "$(q_tab "On server" 4 && echo there)" "^there$"
    game=$(q_read games | grep ' | pressable | ' | grep -vE ': (Downloading|.* · Waiting) \|' | head -1); name=${game##* | }
    # No game on the server that is not here: nothing to tick, and without its last line this counts as not run.
    [ -n "$name" ] || { q_say "  no game under On server on this device"; q_grid "$list"; return; }
    q_press "$name" 1 3; q_shot chosen-card; card=$(q_bottom)
    q_expect "the card says 1 game chosen, ready to download" "$(head -1 <<< "$card")" "^1 game chosen\. (.*\. )?Ready to download(\. They go to .+)?$"
    q_expect "its one button is Download" "$(grep -cxE 'Download|Unlock|Choose|Restart|Connect|Allow|Retry|Cancel|Turn on' <<< "$card") $(grep -cx Download <<< "$card")" "^1 1$"
    q_press "$name" 1 3
    q_expect "the tick taken away, the card goes" "$(q_bottom | grep -c 'chosen')" "^0$"
    q_expect "nothing was downloaded" "$(q_since "$from" | grep -c 'game downloaded')" "^0$"
    q_grid "$list"
    q_expect "the view is the one it was" "$(q_pref 'name="emu:list"' | grep -c 'value="false"' | tr 01 10)" "^$list$"
    q_done
}

# An emulator's settings (PR-FIND-6, PR-FIND-7): Sync, Saves, Save states where it has them, Access where it is unlocked or
# locked, in that order, each row in the one layout. Nothing is pressed. s_emulator_settings [emulator id]
s_emulator_settings() {
    local emu=${1:-retroarch} words rows
    q_begin "An emulator's settings: its rows, in their order ($emu)"
    q_open "link|$emu" 9; q_shot "emulator-settings-$emu"; words=$(q_words)
    rows=$(grep -E '^(Sync|Saves|Save states|Access)\. ' <<< "$words")
    q_expect "the page is named Settings, under the emulator's own name" "$(q_heading) $(grep -cx 'Settings' <<< "$words")" "^.+ [1-9]"
    q_expect "Sync comes first: a switch, with what it covers" "$(head -1 <<< "$rows")" "^Sync\. Saves( and save states)?\. (On|Off)$"
    q_expect "the rows stand in their order" "$(sed 's/\. .*//' <<< "$rows" | tr '\n' ',')" "^Sync,Saves,(Save states,)?(Access,)?$"
    q_expect "Saves says a folder, that it waits, or the one reason" "$(grep '^Saves\. ' <<< "$rows")" "^Saves\. .+"
    q_expect "a row that needs the player says the one reason" "$(grep -E '\. (Not synced|Locked by Android)(\.|$)' <<< "$rows" | grep -vcE 'Found in [0-9]+ folders|Cannot be reached|No new saves here|Locked by Android')" "^0$"
    q_expect "no row has two things to press" "$(grep -cE '\. (Unlock|Choose|Change|Manage)\. (Unlock|Choose|Change|Manage|On|Off)$' <<< "$rows")" "^0$"
    q_done
}

# Activity (PR-SCREEN-2): four choices, All first; under each only the rows that belong there, or "No activity". The
# choices are pressed and nothing else; All is chosen again at the end.
s_activity() {
    q_begin "Activity: its four choices, and what each lists"
    local one want rows all='Uploaded|Downloaded|Restored|Game downloaded|Game deleted|Not downloaded|Folder chosen|Folder followed|Sync off|Sync on|Connected|Not synced'
    # A row says: its name, the line under it, what happened (with how many times), the time.
    act_rows() { q_ui | cut -d'|' -f1 | sed 's/ *$//' | grep -E ", ($all)( ×[0-9]+)?, [^,]+$"; }
    q_open history 8; q_shot activity
    q_expect "it is the Activity tab" "$(q_section)" "^Activity$"
    q_expect "the four choices stand in their order" "$(q_ui | l_across All Saves Games Problems)" "^All,Saves,Games,Problems,$"
    q_expect "it opens on All" "$(q_selected | grep -cx All)" "^1$"
    q_expect "it has rows, or says that there is no activity" "$(act_rows | grep -c .) $(q_ui | grep -c '^No activity ')" "^[1-9][0-9]* 0$|^0 1$"
    while IFS='=' read -r one want; do
        q_tab "$one" 3; q_shot "activity-$one"; rows=$(act_rows)
        q_expect "$one is shown when it is chosen" "$(q_selected | grep -cxF -- "$one")" "^1$"
        q_expect "$one lists only what belongs under it" "$(grep -vcE ", ($want)( ×[0-9]+)?, [^,]+$" <<< "${rows:-, ${want%%|*}, now}")" "^0$"
    done <<< "Saves=Uploaded|Downloaded|Restored
Games=Game downloaded|Game deleted|Not downloaded
Problems=Not downloaded|Not synced"
    q_expect "All is chosen again" "$(q_tab All 3 && echo chosen)" "^chosen$"
    q_expect "no crash" "$(q_crashes)" "^0$"
    q_done
}

# Settings (PR-SCREEN-5): six rows, one for each part, and each part a page of rows of its own. A part is opened by its
# row and left by B; in "More", in About and in Developer tools the rows are read and none is pressed.
s_settings() {
    q_begin "Settings: its six rows, and the part each opens"
    local words part want need
    q_open settings 8; q_shot settings; words=$(q_words)
    q_expect "it is the Settings tab" "$(q_section)" "^Settings$"
    q_expect "its six rows stand in their order" "$(l_in_order Server Emulators Games Appearance Permissions More <<< "$words")" "^yes$"
    q_expect "each row says how its part stands" "$(grep -cE '^(Server|Emulators|Games|Appearance|Permissions|More), .+' <<< "$words")" "^6$"
    while IFS='=' read -r part want; do
        q_open settings 8; q_press "$part" 1 3; q_shot "settings-$part"
        q_expect "$part opens as a page of Settings, with B to go back" "$(q_heading)" "^Settings$"
        words=$(q_words); IFS=';' read -ra need <<< "$want"
        q_expect "$part is named on the right of its bar" "$(grep -cxF -- "$part" <<< "$words")" "^[1-9]"
        q_expect "$part has its rows: ${want//;/, }" "$(l_in_order "${need[@]}" <<< "$words")" "^yes$"
        q_back 3
        q_expect "B leads back from $part to the six rows" "$(q_section)" "^Settings$"
    done <<< "Server=Address
Emulators=Save states;Disko;Earlier saves
Games=Games folder
Appearance=Theme;Color
More=Setup;Sign out;Erase everything;About"
    # Permissions lists only what is still to allow: one row that says all is allowed, or a row with Allow for each.
    q_open settings 8; q_press Permissions 1 3; q_shot settings-Permissions; words=$(q_words)
    q_expect "Permissions says that all is allowed, or lists what is still to allow" "$(grep -cx 'All allowed' <<< "$words") $(grep -cxE 'Files|Background|Notifications|Over other apps|Usage access' <<< "$words")" "^[1-9][0-9]* 0$|^0 [1-9]"
    q_open about 8; q_shot settings-About
    q_expect "About has its four rows" "$(q_words | l_in_order PixelRelay License Logs "Developer tools")" "^yes$"
    q_open developer 8; q_shot settings-Developer-tools
    q_expect "Developer tools has its rows" "$(q_words | l_in_order "Detailed logging" "No new save: openings" "No new save: hours apart" Mascot Setup "Test crash")" "^yes$"
    q_open home 5
    q_expect "no crash" "$(q_crashes)" "^0$"
    q_done
}

# The Unlock page (PR-SETUP-2): five numbered rows and everything Unlock is used for. Its rows open Android's own pages
# and start the pairing, which is the owner's to do: nothing is pressed, and q_press would refuse.
s_unlock() {
    q_begin "The Unlock page: its five rows, and what Unlock is used for"
    local words
    q_open pairing 8; q_shot unlock; words=$(q_words 75)
    q_expect "it is the page called UNLOCK" "$(q_heading)" "^UNLOCK$"
    q_expect "it says that it is done once" "$(grep -cx 'Done once, for every emulator' <<< "$words")" "^1$"
    q_expect "its five rows stand in their order" "$(l_in_order "Developer options" "Wireless debugging" "Notifications" "Open Wireless debugging" "Pair device with pairing code" <<< "$words")" "^yes$"
    q_expect "it says everything Unlock is used for" "$(l_in_order "Unlock is used for" "Reading and writing the emulators' saves" "Seeing which emulator runs, and restarting it" "Keeping PixelRelay running once closed" <<< "$words")" "^yes$"
    q_expect "a press on a row is refused by the kit" "$(q_press "Open Wireless debugging" 2>&1 | grep -c refused)" "^1$"
    q_open home 5
    q_done
}

# Set up game library, opened by itself (PR-SETUP-3): the games on this device against the server, as rows. It reads the
# games and asks the server what it holds; nothing is chosen and nothing is moved.
s_library() {
    q_begin "Set up game library: where the games stand, as rows"
    local words
    q_open library 10
    q_expect "it is the page called SET UP GAME LIBRARY" "$(q_heading)" "^SET UP GAME LIBRARY$"
    q_expect "it comes to its rows (after $(q_until 180 '^(To move|Moved|No games folder found|Server not reached) ' q_ui)s)" "$(q_ui | grep -cE '^(To move|Moved|No games folder found|Server not reached) ')" "^[1-9]"
    q_shot library; words=$(q_words 75)
    q_expect "its rows stand in their order" "$(l_in_order "On this handheld" "In order" "On both" "To move" Upload Download <<< "$words")$(l_in_order "On this handheld" "In order" "On both" Moved <<< "$words")" "yes"
    q_expect "Upload and Download each say their number" "$(grep -cE '^(Nothing to upload|[0-9,]+ missing on server|Nothing to download|[0-9,]+ on server only|[0-9,]+ of [0-9,]+ · [0-9]+ systems?)$' <<< "$words")" "^2$|^0$"
    q_expect "opened by itself it has no Next and no step counter" "$(grep -cxE 'Next|[1-6] of 6' <<< "$words")" "^0$"
    q_expect "Move games is not pressed: the kit refuses" "$(q_press "Move games" 2>&1 | grep -c refused)" "^1$"
    q_open home 5
    q_done
}

# Setup (PR-SETUP-1): six pages, each under its own name and its place of six. Opening a page of setup marks the device as
# not set up, so setup is left again at the end, as a person leaves it; the last line fails when that did not end it.
s_setup() {
    q_begin "Setup: its six pages, each under its own name"
    local n name button words
    while IFS='=' read -r n name button; do
        q_open_setup "$n" 8; q_shot "setup-$((n + 1))"; words=$(q_ui | cut -d'|' -f1 | sed 's/ *$//')
        q_expect "page $((n + 1)) is the one that says \"$name\"" "$(grep -cxF -- "$name" <<< "$words")" "^[1-9]"
        q_expect "page $((n + 1)) says that it is $((n + 1)) of 6" "$(grep -cx "$((n + 1)) of 6" <<< "$words")" "^1$"
        q_expect "page $((n + 1)) has its main button, $button" "$(grep -cxE -- "$button" <<< "$words")" "^[1-9]"
    done <<< "0=Your save follows you.=Start
1=ACCESS=Next
2=ROMM SERVER=Next
3=SET UP GAME LIBRARY=Next|Move games
4=APPEARANCE=Next
5=YOUR SAVES=Sync|Syncing|Done"
    q_expect "setup is left again, and the device is set up" "$(q_setup_leave && echo left)" "^left$"
    q_open home 8
    q_expect "the app opens on Home after it" "$(q_section)" "^Home$"
    q_expect "no crash" "$(q_crashes)" "^0$"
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
# is open goes up once it is left, he says so over it (PR-FIND-2), and the app's Restore, on the save's row of the game's page, puts the
# save back into that folder, byte for byte. A copy of the file is put aside first. QA_SOURCES holds a line for each:
# id | the save's key | one file of the save on the device | the game's key among the games | (no longer read)
q_disko_said() { q_own "cat files/diag/tech.log" | awk -F'\t' -v from="$1" '$1>=from && /Disko shows/ {said=$2} END {print said}'; }
s_every_emulator() {
    q_begin "Every emulator: its save goes up and comes back"; q_detail
    local id key file page by was from row app emu kept
    while IFS='|' read -r id key file page by <&9; do
        [ -n "$id" ] || continue
        # Without a copy of it the save is not changed, and the emulator counts as failed.
        kept=$(q_keep_file "$file" "$id"); q_expect "$id: a copy of its save is put aside first" "${kept:+kept}" "^kept$"
        [ -n "$kept" ] || continue
        # Which of the saves listed is the one in use: that is the one to be put back, and it need not be the newest.
        # A game's page is one emulator's (PR-SCREEN-5): it is opened as that emulator's, and the save in use there is the one.
        case "$id" in *-core|retroarch) emu=retroarch;; *) emu=$id;; esac
        q_open "game|@$emu|$page" 12; row=$(q_current); app=$(q_app "$id")
        q_expect "$id: its page marks the save in use" "$row" "."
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
        q_press_row "$row" Restore
        q_expect "$id: put back, the file is as it was" "$(q_until 40 "^$was" q_md5 "$file")" "^[0-9]+$"
        q_shot "every-$id"
    done 9<<< "$QA_SOURCES"
    local missing; missing=$(grep -vE '^#|^$' "$QA_ROOT/android/qa/emulators.txt" | tr -d '\r' | awk '$2=="files"{print $1}' | while read -r id; do grep -q "^$id|" <<< "$QA_SOURCES" || echo "$id"; done)
    q_expect "none the app calls working was left out" "${missing:-none}" "^none$"
    q_done
}

# The server out of reach: said within seconds on the bottom card, everything else keeps working, and what waited goes when
# it is back. The device is cut off by its own Wi-Fi switch, which is switched on again: this needs a USB cable, and the
# owner's leave to switch the device's Wi-Fi off for a minute.
s_offline() {
    q_begin "Away from the server"
    a_kept || return
    q_open home 8; q_sh "svc wifi disable"; sleep 4
    local to from; to=$(q_fresh); a_touch "$to"; from=$(q_now); q_kill; q_sh "am start -n $QA_PKG/$QA_ACT" >/dev/null 2>&1
    # On the bottom card, and on the emulators' cards as their gray mark. Another card that needs the player comes before it.
    q_expect "it is said on the home page within 20 seconds" "$(q_until 20 "Server not reached|: Not on server \|" q_ui)" "^[0-9]+$"
    q_expect "the bottom card says it, with nothing to press, unless something more pressing is up" "$(q_bottom | head -1)" "Server not reached\. Saves sync when it is back$|Pick the one to keep$|Newer save found|Not synced\. "
    q_shot offline-home; sleep 10
    q_expect "the save waits, and is not called synced" "$(a_line)" "WAITING_FOR_SERVER"
    q_open "game|$QA_GAME" 10; # A page of the top bar (Home) has a section; a game's page has none and is headed by its own name.
    q_expect "the game's page opens, and says it too" "$(q_section | head -1)|$(q_heading | head -1)|$(q_bottom | grep -c 'Server not reached')" "^\|.+\|[1-9]"; q_shot offline-game
    q_sh "svc wifi enable; input keyevent KEYCODE_HOME"
    q_expect "back, it goes by itself within a minute and a half" "$(q_until 90 "^(SENT|IN_SYNC)$" q_state "$(a_line | sed 's/ |.*//')")" "^[0-9]+$"
    b_sync >/dev/null; q_expect "and the other device has it" "$(b_byte)" "^$to$"
    from=$(q_now); q_pass; q_expect "the unlock still works" "$(q_sh 'settings get global wifi_on' | tr -d '\r')$(q_since "$from" | grep -c 'folder')" "^10$"
    # In Activity it is one row: the same thing several times on end is said once, with how many times.
    q_open history 6; q_expect "the activity list does not repeat it" "$(q_ui | grep -c '^Server, It could not be reached, Not synced')" "^[01]$"
    q_done
}

# Disko over an emulator (PR-DISKO-1, PR-DISKO-2): there while one is open, nowhere else, and synced while it stays open.
q_window() { q_sh "dumpsys window windows | grep -c 'Window{.* $QA_PKG}'" | tr -d '\r'; }
s_disko() {
    q_begin "Disko is over an open emulator, and over nothing else"
    a_kept || return
    b_sync >/dev/null; q_wake; q_sh "input keyevent KEYCODE_HOME"; sleep 3
    a_touch "$(q_fresh)"; q_look_now; sleep 4
    q_expect "nothing is over the home screen when a save goes" "$(q_window)" "^0$"
    q_sh "monkey -p $1 -c android.intent.category.LAUNCHER 1" >/dev/null 2>&1
    q_expect "he comes when an emulator opens" "$(q_until 12 "[1-9]" q_window)" "^[0-9]+$"
    q_shot disko-open; q_sh "input keyevent KEYCODE_HOME"
    # He stays for three seconds after the emulator is left, and then goes.
    q_expect "he goes when it is left" "$(q_until 10 "^0" q_window)" "^[0-9]+$"
    q_done
}

# The device is put to sleep with an emulator open and a save just written: the save goes without waking it, and then
# nothing keeps it awake. On a cable a device may not sleep deeply: unplugged, it is tried by hand. s_sleep <the emulator's package>
q_kept() { q_sh "dumpsys power" | grep -c "PARTIAL_WAKE_LOCK.*PixelRelay:save"; }
s_sleep() {
    q_begin "Put to sleep right after a save"
    a_kept || return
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

# Brings a game of the tab that is shown into view, by its name or the beginning of it: in the grid, sorted by name, by the
# letter at the right edge and then by scrolling. Search is not used: it opens the keyboard, and the bottom card stands
# aside while the keyboard is open. Fails when the game is not found. q_to_game <name>
q_to_game() {
    local i; q_press "Letter $(cut -c1 <<< "$1" | tr 'a-z' 'A-Z')" 1 2 2>/dev/null
    for i in 1 2 3 4 5 6 7 8 9 10; do q_read games | grep -qF -- " | $1" && return 0; q_swipe_up; done; return 1
}
# The grid has the letters and the boxes to tick: a device that shows an emulator's games as a list is switched to the
# grid, and back by the same call. q_grid <1 when the list was shown>
q_grid() { [ "$1" = 1 ] && q_press View 1 3; return 0; }

# Games: a game the server lacks is listed where the games on the device are, grayed, with the badge "Missing on server";
# it has no page, nothing of it can be pressed, it is not tracked and nothing is sent (PR-GAME-3). The game is made up, a
# few bytes, and is taken off the device again. QA_ROMS is the games folder; QA_GAMES_EMU the emulator that plays its
# "gba" folder (RetroArch unless said).
s_games() {
    local emu=${QA_GAMES_EMU:-retroarch} mark name file from card list
    q_begin "Games: a game the server lacks is grayed, has no page, and is never sent"
    mark=$(q_fresh); name="PixelRelay test game $mark"; file="$QA_ROMS/gba/$name.gba"
    q_sh "head -c 4096 /dev/urandom > '$file'"; from=$(q_now)
    q_expect "the made-up game is on the device" "$(q_sh "ls '$file'" | grep -c 'PixelRelay test game')" "^1$"
    # Its own page is asked for. The app reads the games again as it opens one, finds the file, and has no page for it.
    q_open "game|@$emu|gba/$name.gba" 14; q_shot games-no-page
    q_expect "it has no page: the app is on Home" "$(q_heading)" "^Home$"
    list=$(q_pref 'name="emu:list"' | grep -c 'value="false"' | tr 01 10)
    q_open "emu|$emu" 10; q_grid "$list"; q_tab "On device" 3
    q_expect "it stands in its place among the games on the device" "$(q_to_game "$name" && echo found)" "^found$"
    q_shot games-missing; card=$(q_read games | grep -F -- "$name")
    q_expect "it is listed with the badge Missing on server, and no mark" "$(cut -d'|' -f1 <<< "$card" | sed 's/ *$//')" "^$name: Missing on server$"
    q_expect "its card cannot be pressed" "$(grep -c ' | still | ' <<< "$card")" "^1$"
    q_press "$name" 1 3
    q_expect "a press on it opens nothing: the emulator's games are still shown" "$(q_ui | grep -c '^Games listed: ')" "^1$"
    q_tab Played 3
    q_expect "no game the server lacks is among the games played" "$(q_read games | grep -c 'Missing on server')" "^0$"
    q_grid "$list"
    q_pass
    q_expect "nothing is sent or fetched by itself" "$(q_since "$from" | grep -cE 'game[s]? (up|down)loaded')" "^0$"
    q_expect "it is not tracked: the app keeps no state of it" "$(q_status "$name" | grep -c .)" "^0$"
    q_sh "rm '$file'"; q_open home 6
    q_expect "taken off again" "$(q_sh "ls '$file' 2>/dev/null" | grep -c 'PixelRelay test game')" "^0$"
    q_done
}

# A test game is downloaded from an emulator's "On server" tab and deleted again with the warning (PR-GAME-4, PR-GAME-6).
# Only a game whose name begins "PixelRelay test game" is ever ticked here, and only the one this scenario downloaded is
# deleted: q_press holds to that. Without such a game on the server nothing is done, and it counts as not run.
# s_fetch [emulator id]   QA_FETCH names the emulator for a release.
s_fetch() {
    local emu=${1:-${QA_FETCH:-retroarch}} list from game name took
    q_begin "A test game is downloaded, and deleted again after the warning ($emu)"
    list=$(q_pref 'name="emu:list"' | grep -c 'value="false"' | tr 01 10); from=$(q_now)
    q_open "emu|$emu" 10; q_grid "$list"; q_tab "On server" 4 >/dev/null; q_to_game "PixelRelay test game"
    game=$(q_read games | awk -F' [|] ' '$5 ~ /^PixelRelay test game/ && $4 == "pressable" && $1 !~ /Missing on server|Downloading|Waiting/' | head -1); name=${game##* | }
    # Without its last line this counts as not run: there was nothing it may download.
    [ -n "$name" ] || { q_say "  no test game under On server on this device: nothing was downloaded"; q_grid "$list"; return; }
    q_press "$name" 1 3
    q_expect "ticked, the card says 1 game chosen" "$(q_bottom | head -1)" "^1 game chosen\. "
    if ! QA_MINE="$name" q_press Download 1 3; then q_expect "Download is pressed for it" "not pressed" "^pressed$"; q_press "$name" 1 3; q_grid "$list"; return; fi
    echo "$name" >> "$QA_OUT/.downloaded"
    took=$(q_until 300 "PixelRelay test game.*game downloaded" q_since "$from") || { q_expect "it arrives within five minutes" "$took" "^[0-9]+$"; q_grid "$list"; return; }
    q_expect "it arrives (after ${took}s)" "$took" "^[0-9]+$"
    q_open "emu|$emu" 10; q_tab "On device" 4 >/dev/null
    q_expect "it is among the games on the device" "$(q_to_game "$name" && q_read games | grep -F -- " | $name" | grep -c ' | pressable | ')" "^1$"
    q_press "$name" 1 5; q_shot fetch-game
    q_expect "its page opens, with Delete on it" "$(q_ui | grep -cE '^(Console|Delete) ')" "^[2-9]"
    QA_MINE="$name" q_press Delete 1 3; q_shot fetch-warning
    q_expect "Delete asks first, naming the game" "$(q_ui | grep -cF -- "Delete $name?")" "^[1-9]"
    QA_MINE="$name" q_press Cancel 1 3
    q_expect "Cancel closes the warning, and the game stays" "$(q_ui | grep -cF -- "Delete $name?") $(q_since "$from" | grep -c 'removed from this device')" "^0 0$"
    QA_MINE="$name" q_press Delete 1 3; QA_MINE="$name" q_press_in 'Delete .*[?]' 'Delete' 6
    q_expect "deleted at the second word, it is gone from this device" "$(q_until 40 "PixelRelay test game.*removed from this device" q_since "$from")" "^[0-9]+$"
    q_expect "its page is left for the emulator's games" "$(q_ui | grep -c '^Games listed: ')" "^1$"
    q_open "emu|$emu" 10; q_tab "On server" 4 >/dev/null
    q_expect "and it is under On server again" "$(q_to_game "$name" && echo there)" "^there$"
    q_grid "$list"
    q_expect "the view is the one it was" "$(q_pref 'name="emu:list"' | grep -c 'value="false"' | tr 01 10)" "^$list$"
    q_expect "no crash" "$(q_crashes)" "^0$"
    q_done
}

# The pages as a device that was never unlocked shows them.
s_locked_screens() {
    q_begin "Pictures of the locked pages"
    local page
    for page in settings home; do q_open_locked "$page" 10; q_shot "locked-$page"; q_expect "$page says that Unlock is needed" "$(q_ui | grep -ciE 'unlock|locked by android|app storage locked')" "^[1-9]"; done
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
# opens. Where a page opens under another name, that name must be among the words the control carries. A control that
# opens no page (it does something, opens Search, or goes to a tab of the same page) is not judged here.
# Words that do something to saves, games or settings are never pressed, and nothing on the bottom card is: its two saves
# are an answer, not a way to a page. QA_NOT_PRESSED adds to them.
s_walk() {
    q_begin "A control opens the page its words name"
    local skip="^(BACK|ON|OFF|PAUSED|SYNC|RESUME|UPLOAD|DOWNLOAD|USE|REMOVE|KEEP|RESTORE|DELETE|DISCONNECT.*|SCAN|ADD|CHANGE|CHOOSE|NONE|ALL|MANAGE|OPEN|VIEW|SORT|SEARCH|CLOSE.*|CONTINUE|UNLOCK|SELECT|CONNECT|ALLOW|RETRY|CANCEL|RESTART|TURN ON|SIGN OUT|ERASE.*|TEST CRASH|CRASH|SETUP|MOVE GAMES|LETTER .*|CARD [0-9]+ OF [0-9]+|DISKO.*${QA_NOT_PRESSED:+|$QA_NOT_PRESSED})\$"
    plain() { tr 'A-Z' 'a-z' <<< "$1" | tr -cd 'a-z0-9'; }
    # The controls of the page on screen that may be pressed: by their words alone, never by where they are. What stands on the bottom card is left out.
    pressable() {
        local page; page=$(q_dump)
        l_read controls <<< "$page" | awk -F' [|] ' -v skip="$skip" -v card="$(l_read card <<< "$page" | tr '\n' '\034')" 'BEGIN { n = split(card, c, "\034"); for (i = 1; i <= n; i++) if (c[i] != "") on[c[i]] = 1 } toupper($1) !~ skip && !on[$1] && !seen[$1]++'
    }
    words() { q_ui | cut -d'|' -f1 | sort | md5sum | cut -c1-12; }
    # Presses one control of the page on screen and judges the page it opens. Fails (quietly) when none opened.
    press() {
        local label=$1 x=$2 y=$3 number=$4 all=$5 before section was heading listed b part ok=no
        q_may_press "$label" "" 2>/dev/null || return 1
        section=$(q_section); was=$(q_heading); before=$(words); q_tap "$x" "$y" 7
        heading=$(q_heading)
        # The same words as before, or the same name over the same tab: no page was opened that has another name to hold to.
        if [ "$(words)" = "$before" ] || { [ "$heading" = "$was" ] && [ "$(q_section)" = "$section" ]; }; then q_ui | grep -q '^Close search |' && q_back 2; return 1; fi
        b=$(plain "$heading")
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
    local home tops label x y number all tl tx ty tn ta count=0 w h
    read -r w h <<< "$(q_size)"; h=${h:-1080}
    home=$(pressable)
    q_expect "the home page has controls to press" "$(grep -c . <<< "$home")" "^[1-9]"
    while IFS='|' read -r label x y number all <&7; do
        label=$(field "$label"); [ -n "$label" ] || continue
        q_open home 10
        press "$label" "$(field "$x")" "$(field "$y")" "$(field "$number")" "$all" || continue
        count=$((count + 1))
        # The controls along the top of the page that opened: the pieces of its bar. Each is reached afresh, from the home page.
        tops=$(pressable | awk -F' [|] ' -v top="$((h * 12 / 100))" '$3 < top')
        while IFS='|' read -r tl tx ty tn ta <&8; do
            tl=$(field "$tl"); [ -n "$tl" ] || continue
            q_open home 10; q_tap "$(field "$x")" "$(field "$y")" 7
            press "$label > $tl" "$(field "$tx")" "$(field "$ty")" "" "$ta"
        done 8<<< "$tops"
    done 7<<< "$home"
    q_expect "pages were opened" "$count" "^[1-9]"
    q_done
}
