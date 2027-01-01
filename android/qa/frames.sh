#!/usr/bin/env bash
# How smoothly the app moves, measured on a handheld by Android's own record of every frame.
# Use after lib.sh:   . android/qa/lib.sh; . android/qa/frames.sh
#   s_perf                 every important move, ten times each, and the table of them in QA_PERF_OUT
#   s_perf_path            one step of the highlight on Home: a recording, and pictures taken during the step
#   s_perf_reference       another app's tab changes, measured the same way, for a number to hold ours against
#   q_move "<name>" "<where it must end>" KEY...     one measured move, one line in the file of runs
#   q_place                where the player is: tab, page, what is marked as chosen, what the highlight is on
# Another handheld: QA_MODEL=<its model> [QA_DISPLAY=<its display>] before lib.sh is read.
#
# WHAT IS MEASURED. A key sent over the cable takes up to a second to arrive, so the time from the PC's key to the
# screen's answer says nothing. What the display did is measured instead: for every frame of a move, how long it waited
# from the moment the display asked for it to the moment it was finished. A frame is late when it waited longer than one
# refresh of the display (read from the handheld: 16.7 ms at 60 a second, 8.3 ms at 120). The longest wait is what the
# eye meets as a stutter. "Answer" is Android's own time of the key to the first frame finished after it.
#
# WHAT A MOVE MUST DO TO COUNT. The page and the highlighted thing are read before and after. A move that did not end
# where it had to is written down as thrown away, its frames are not counted, and that move does not pass: the table names the
# page and the thing each move ended on. A move that was never tried is in the table too, as not measured. No key is sent unless the app is in
# front: the check is made on the handheld in the same breath as the key.
#
# WHAT IS PRESSED. Direction keys, LB and RB, B, and A on a card of Home (which opens that emulator's page). Never A on a
# game, never anything in Settings. An emulator's page is asked for by its id (QA_PERF_EMULATOR, default retroarch).
#
# Keys are a controller's: UP DOWN LEFT RIGHT A B X Y L1 R1 START SELECT. "RIGHTx6@50" is the key six times, 50 ms apart,
# counted on the handheld: a held direction as Android repeats it. "TAP:300,40" is a finger at that place.

QA_PERF_OUT=${QA_PERF_OUT:-$QA_ROOT/private/qa/out/perf}
QA_PERF_RUNS=${QA_PERF_RUNS:-10}
QA_FRAMES_PY="$QA_ROOT/android/qa/frames.py"

q_code() { case $1 in UP) echo 19;; DOWN) echo 20;; LEFT) echo 21;; RIGHT) echo 22;; A) echo 96;; B) echo 97;; X) echo 99;; Y) echo 100;; L1) echo 102;; R1) echo 103;; START) echo 108;; SELECT) echo 109;; *) echo "$1";; esac; }

# The app must be in front: a key goes to whatever is, and this must never press a key in another app.
q_in_front() { q_sh "dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity'" | grep -q " ${1:-$QA_PKG}/"; }

q_place() { q_dump | python -I -X utf8 "$QA_FRAMES_PY" place "$QA_PKG" | tr -d '\r'; }
# The display's refreshes a second, asked once for a run.
q_hz() { [ -n "$QA_HZ" ] || QA_HZ=$(q_sh "dumpsys display" | tr -d '\r' | python -I "$QA_FRAMES_PY" rate); echo "$QA_HZ"; }
# The handheld by its model, and the build by what Android says of it: "debug", or "quick" for the code players get.
q_model() { q_sh "getprop ro.product.model" | tr -d '\r' | tr ' ' '_'; }
q_build() { if q_sh "dumpsys package $QA_PKG" | grep -m1 'flags=' | grep -q DEBUGGABLE; then echo debug; else echo quick; fi; }

# What the handheld does for one move, in one call: check the app is in front, forget the old frames, send the keys,
# wait for the movement to end, hand back the frames. q_burst <package> <seconds to wait> KEY...
q_burst() {
    local pkg=$1 settle=$2 keys="" k; shift 2
    for k in "$@"; do
        if [[ $k =~ ^([A-Z0-9]+)x([0-9]+)@([0-9]+)$ ]]; then
            keys="$keys i=0; while [ \$i -lt ${BASH_REMATCH[2]} ]; do K $(q_code "${BASH_REMATCH[1]}"); sleep 0.$(printf '%03d' "${BASH_REMATCH[3]}"); i=\$((i+1)); done;"
        elif [[ $k == TAP:* ]]; then k=${k#TAP:}; keys="$keys cmd input tap ${k/,/ };"
        else keys="$keys K $(q_code "$k");"; fi
    done
    q_sh "P=$pkg; K() { cmd input keyevent \$1 2>/dev/null || input keyevent \$1; }
F() { dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -q \" \$P/\"; }
F || { echo '#NOTFRONT'; exit 0; }
dumpsys gfxinfo \$P reset >/dev/null 2>&1
echo '#MARK'; dumpsys gfxinfo \$P framestats
echo \"#T0 \$(date +%s%N)\"
$keys
echo \"#T1 \$(date +%s%N)\"
sleep $settle
echo '#AFTER'; dumpsys gfxinfo \$P framestats
F && echo '#FRONT yes' || echo '#FRONT no'"
}

# One measured move. The line it adds to QA_PERF_RAW says whether it ended where it had to; it fails (2) when the app
# is not in front, and then nothing more may be pressed.
q_move() {
    local name=$1 expect=$2 before after ended got; shift 2
    before=${QA_PLACE:-$(q_place)}
    got=$(q_burst "$QA_PKG" "${QA_PERF_SETTLE:-0.7}" "$@")
    if grep -q '#NOTFRONT\|#FRONT no' <<< "$got"; then echo "$name: the app is not in front. Stopped." >&2; QA_PLACE=; return 2; fi
    after=$(q_place)
    ended=$(python -I "$QA_FRAMES_PY" check "$before" "$after" "$expect")
    python -I "$QA_FRAMES_PY" burst "$(q_hz)" "$name" "$ended" "$after" <<< "$got" >> "$QA_PERF_RAW"
    QA_PLACE=$after
    [ "$ended" = yes ] || echo "  thrown away: $name: $ended" >&2
    [ "$ended" = yes ]
}

# Puts the highlight on the page. A direction key after the app was opened from outside lands on the bar first, so Down
# is pressed until a thing of the page is highlighted, three times at most. Fails when none is.
q_onto_page() {
    local n; QA_PLACE=
    for n in 1 2 3; do
        python -I "$QA_FRAMES_PY" check "" "$(q_place)" "lit=some" | grep -qx yes && return 0
        q_in_front || return 2
        q_sh "input keyevent 20"; sleep 1
    done
    python -I "$QA_FRAMES_PY" check "" "$(q_place)" "lit=some" | grep -qx yes
}

# Opens the app where a player finds it, without the debug build's shortcuts, so both builds are driven the same way. It is
# left by Back first, page by page, and opened again: started over itself, two of its screens would live for a moment.
q_perf_home() {
    local n; QA_PLACE=; q_wake
    for n in 1 2 3 4 5; do q_in_front || break; q_sh "input keyevent 4"; sleep 1; done
    sleep 1.5; q_sh "am start -n $QA_PKG/$QA_ACT" >/dev/null 2>&1; sleep "${1:-6}"; [ "$(q_section)" = Home ]
}
q_perf_emulator() { QA_PLACE=; q_sh "am start --activity-single-top -n $QA_PKG/$QA_ACT --es open 'emu|${QA_PERF_EMULATOR:-retroarch}'" >/dev/null 2>&1; sleep "${1:-4}"; }

# Home as a grid: the carousel, where one card stands in the middle, is switched to the grid. What it was is kept in
# QA_WAS_CAROUSEL, and q_perf_view_back puts it back, so the player finds the view they chose.
q_perf_grid() { if q_ui | grep -qE '^Card [0-9]+ of [0-9]+ *\|'; then QA_WAS_CAROUSEL=1; q_in_front || return 2; q_sh "input keyevent 109"; sleep 2; fi; QA_PLACE=; }
q_perf_view_back() { [ -n "$QA_WAS_CAROUSEL" ] || return 0; q_perf_home && q_in_front && q_sh "input keyevent 109"; QA_WAS_CAROUSEL=; sleep 2; }

# The head of a table: which handheld, which build, which display.
q_perf_head() {
    local build=$1 hz; hz=$(q_hz)
    echo "How the app moves. Handheld: $(q_model). $(date '+%Y-%m-%d %H:%M')."
    if [ "$build" = debug ]; then echo "Build: the debug build, which runs the screens several times slower than the build players get: its numbers are not judged against the bar."
    else echo "Build: quick (the code players get, signed with the test key). Compiled as: $(q_sh "dumpsys package $QA_PKG" | tr -d '\r' | grep -m1 -oE 'status=[a-z-]+' || echo unknown)."; fi
    echo "App: $(q_sh "dumpsys package $QA_PKG" | tr -d '\r' | grep -m1 -oE 'versionName=[^ ]+'), installed $(q_sh "dumpsys package $QA_PKG" | tr -d '\r' | grep -m1 -oE 'lastUpdateTime=.*')."
    echo "Display: $hz refreshes a second, a frame's time $(python -I -c "print('%.1f' % (1000/float('$hz' or 1)))") ms."
}

# Every important move. Ends on Home. The table is QA_PERF_OUT/<handheld>-<build>.txt; every run is in the .runs file beside it.
s_perf() {
    local build model i a; build=$(q_build); model=$(q_model)
    mkdir -p "$QA_PERF_OUT"; QA_PERF_RAW="$QA_PERF_OUT/$model-$build.runs"; : > "$QA_PERF_RAW"
    local QA_OUT=$QA_PERF_OUT
    q_perf_home || { echo "Home did not open. Nothing measured." >&2; return 1; }
    q_perf_grid || return 2

    # Once through every page unmeasured, then the build players get is compiled as it is from the second day on.
    for a in R1 R1 L1 L1; do q_in_front || return 2; q_sh "input keyevent $(q_code $a)"; sleep 1.5; done
    q_perf_emulator; for a in R1 R1 L1 L1 B; do q_in_front || return 2; q_sh "input keyevent $(q_code $a)"; sleep 1.5; done
    if [ "$build" = quick ]; then q_sh "cmd package compile -m speed-profile -f $QA_PKG" >/dev/null 2>&1; q_perf_home || return 1; fi

    # LB and RB between Home, Activity and Settings.
    for i in $(seq "$QA_PERF_RUNS"); do
        q_move "Home to Activity (RB)" "tab=Activity" R1; [ $? = 2 ] && return 2
        q_move "Activity to Settings (RB)" "tab=Settings" R1; [ $? = 2 ] && return 2
        q_move "Settings to Activity (LB)" "tab=Activity" L1; [ $? = 2 ] && return 2
        q_move "Activity to Home (LB)" "tab=Home" L1; [ $? = 2 ] && return 2
    done
    q_shot "$model-$build-home"

    # The highlight on Home's cards: one step each way, then held.
    if q_onto_page; then
        q_shot "$model-$build-home-card-lit"
        for i in $(seq "$QA_PERF_RUNS"); do
            q_move "Home: highlight one step right" "tab=Home;lit=moved" RIGHT; [ $? = 2 ] && return 2
            q_move "Home: highlight one step left" "tab=Home;lit=moved" LEFT; [ $? = 2 ] && return 2
        done
        for i in $(seq "$QA_PERF_RUNS"); do
            q_move "Home: highlight one step down" "tab=Home;lit=moved" DOWN; [ $? = 2 ] && return 2
            q_move "Home: highlight one step up" "tab=Home;lit=moved" UP; [ $? = 2 ] && return 2
        done
        for i in $(seq "$QA_PERF_RUNS"); do
            QA_PERF_SETTLE=0.5 q_move "Home: right held (6 steps, 50 ms apart)" "tab=Home;lit=moved" RIGHTx6@50; [ $? = 2 ] && return 2
            QA_PERF_SETTLE=0.5 q_move "Home: left held (6 steps, 50 ms apart)" "tab=Home;lit=moved" LEFTx6@50; [ $? = 2 ] && return 2
        done
        # An emulator's page from its card, and back.
        for i in $(seq "$QA_PERF_RUNS"); do
            q_onto_page || break
            q_move "Home: open an emulator (A)" "page=other;tab=" A; a=$?; [ $a = 2 ] && return 2
            [ $a = 0 ] && q_shot "$model-$build-emulator-opened"
            [ "$(q_section)" = Home ] && continue
            q_move "Emulator: back to Home (B)" "tab=Home" B; [ $? = 2 ] && return 2
        done
    else
        echo "  no card of Home could be highlighted: the highlight's moves and opening an emulator were not measured" >&2
    fi

    # The three tabs inside an emulator's page.
    q_perf_home && q_perf_emulator
    if [ -z "$(q_section)" ] && q_selected | grep -qxF "Played"; then
        for i in $(seq "$QA_PERF_RUNS"); do
            q_move "Emulator: Played to On device (RB)" "chosen=On device" R1; [ $? = 2 ] && return 2
            q_move "Emulator: On device to On server (RB)" "chosen=On server" R1; [ $? = 2 ] && return 2
            q_move "Emulator: On server to On device (LB)" "chosen=On device" L1; [ $? = 2 ] && return 2
            q_move "Emulator: On device to Played (LB)" "chosen=Played" L1; [ $? = 2 ] && return 2
        done
        q_shot "$model-$build-emulator-tabs"
        # A game's page from its card under Played, and back. The page opens with the highlight on a save: nothing but B is pressed there.
        # In the list A leads to the game's details, where "Delete" stands: the grid is shown for this, and the list put back after it.
        local was_list=0
        if q_ui | grep -q '^Delete |'; then was_list=1; q_sh "input keyevent 109"; sleep 1.5; QA_PLACE=; fi
        if ! q_ui | grep -q '^Delete |' && q_onto_page; then
            for i in $(seq "$QA_PERF_RUNS"); do
                q_move "Emulator: open a game (A)" "chosen=;lit=moved" A; a=$?; [ $a = 2 ] && return 2
                [ $a = 0 ] || break
                [ "$i" = 1 ] && q_shot "$model-$build-game"
                q_move "Game: back to the emulator (B)" "chosen=Played;lit=moved" B; a=$?; [ $a = 0 ] || break
            done
        fi
        if [ "$was_list" = 1 ] && [ "$(q_place | cut -f3)" = Played ]; then q_sh "input keyevent 109"; sleep 1.5; fi
        # A direction held for three seconds in the longest list, which scrolls under the highlight.
        q_perf_home && q_perf_emulator && q_in_front && q_sh "input keyevent 103"; sleep 2; QA_PLACE=
        if q_selected | grep -qxF "On device" && q_onto_page; then
            for i in $(seq "$(( (QA_PERF_RUNS + 1) / 2 ))"); do
                q_move "Emulator: one step down, the list scrolls" "chosen=On device;lit=moved" DOWN; [ $? = 2 ] && return 2
                q_move "Emulator: one step up" "chosen=On device;lit=moved" UP; [ $? = 2 ] && return 2
            done
            for i in $(seq "$(( (QA_PERF_RUNS + 1) / 2 ))"); do
                q_move "Emulator: down held (3 s, a long list)" "chosen=On device;lit=moved" DOWNx40@50; [ $? = 2 ] && return 2
                q_move "Emulator: up held (1.5 s, a long list)" "chosen=On device;lit=moved" UPx20@50; [ $? = 2 ] && return 2
            done
            q_shot "$model-$build-emulator-held"
        else
            echo "  no game under On device could be highlighted: the held direction was not measured" >&2
        fi
    else
        echo "  the emulator's page did not open on Played: its tabs were not measured" >&2
    fi

    q_perf_view_back; q_perf_home; q_shot "$model-$build-end"
    # It fails when a move ended anywhere but where it had to, was past the bar, or was never tried.
    python -I -X utf8 "$QA_FRAMES_PY" walk "$QA_PERF_RAW" "$(q_perf_head "$build")" | tee "$QA_PERF_OUT/$model-$build.txt"; return "${PIPESTATUS[0]}"
}

# One step of the highlight on Home, as the display showed it. Two records are made:
#   a recording of six steps (QA_PERF_OUT/<handheld>-<build>-step.mp4), for a person or a program that can read video;
#   pictures taken during single steps. A picture takes longer than the whole glide, so each step gives one picture, at a
#   moment that is not known exactly; taken over many steps they show where the outline is found on its way, and whether
#   it is ever past the card it left or the card it goes to. They cannot show the order of the positions within one glide.
# Nothing is left on the handheld.
s_perf_path() {
    local build model i n=${QA_PERF_PICTURES:-24} d at; build=$(q_build); model=$(q_model); at="$QA_PERF_OUT/$model-$build"
    mkdir -p "$QA_PERF_OUT/path-$model"
    q_perf_home && q_onto_page || { echo "No card of Home is highlighted. Nothing recorded." >&2; return 1; }
    local start; start=$(q_place)
    q_adb exec-out screencap ${QA_DISPLAY:+-d $QA_DISPLAY} > "$QA_PERF_OUT/path-$model/start.raw"
    q_in_front || return 2; q_sh "input keyevent 22"; sleep 1.2
    python -I "$QA_FRAMES_PY" check "$start" "$(q_place)" "tab=Home;lit=moved" | grep -qx yes || { echo "The highlight did not step right. Nothing recorded." >&2; return 1; }
    q_adb exec-out screencap ${QA_DISPLAY:+-d $QA_DISPLAY} > "$QA_PERF_OUT/path-$model/end.raw"
    q_sh "input keyevent 21"; sleep 1.2

    q_sh "F() { dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -q ' $QA_PKG/'; }; F || exit 0
(screenrecord --time-limit 6 ${QA_DISPLAY:+--display-id $QA_DISPLAY} /sdcard/pr-step.mp4 &) ; sleep 1
for k in 22 21 22 21 22 21; do cmd input keyevent \$k; sleep 0.7; done; sleep 2"
    q_adb pull /sdcard/pr-step.mp4 "$at-step.mp4" >/dev/null 2>&1; q_sh "rm -f /sdcard/pr-step.mp4"

    # Pictures: the key is sent a little after the picture is asked for, a little later each time, so the pictures fall
    # at different moments of the glide. Each step is taken back before the next.
    for i in $(seq "$n"); do
        q_in_front || return 2
        d=$(printf '0.%03d' $(( (i - 1) * 300 / n )))
        q_adb exec-out "(sleep $d; cmd input keyevent 22) >/dev/null 2>&1 & screencap ${QA_DISPLAY:+-d $QA_DISPLAY}" > "$QA_PERF_OUT/path-$model/step-$(printf '%02d' "$i")-after-$d.raw"
        sleep 0.8; q_sh "input keyevent 21"; sleep 0.8
    done
    python -I "$QA_FRAMES_PY" check "" "$(q_place)" "tab=Home" | grep -qx yes || echo "  the app is not on Home after the pictures" >&2
    { echo "The highlight's path on one step right on Home. Handheld: $model. Build: $build. $(date '+%Y-%m-%d %H:%M')."
      echo "Each picture was asked for, and the key sent so many seconds after (the name says how many). Where the outline was:"
      python -I "$QA_FRAMES_PY" path "$QA_PERF_OUT/path-$model/start.raw" "$QA_PERF_OUT/path-$model/end.raw" "$QA_PERF_OUT/path-$model"/step-*.raw
    } | tee "$at-path.txt"
}

# Another app's tab changes, measured the same way on the same handheld, to hold ours against. Nothing about that app
# is written here: QA_REFERENCE_PKG names it and QA_REFERENCE_TABS gives two or more places to press, "x,y x,y", which are
# its tabs (found on a picture of it). It must be in front already: this starts nothing and presses nothing but those places.
s_perf_reference() {
    local model i at look was tabs; model=$(q_model)
    [ -n "$QA_REFERENCE_PKG" ] && [ -n "$QA_REFERENCE_TABS" ] || { echo "QA_REFERENCE_PKG and QA_REFERENCE_TABS are not set. Nothing measured." >&2; return 1; }
    q_in_front "$QA_REFERENCE_PKG" || { echo "The reference app is not in front. Nothing pressed." >&2; return 1; }
    mkdir -p "$QA_PERF_OUT"; QA_PERF_RAW="$QA_PERF_OUT/$model-reference.runs"; : > "$QA_PERF_RAW"
    read -r -a tabs <<< "$QA_REFERENCE_TABS"
    was=$(q_look)
    for i in $(seq "$QA_PERF_RUNS"); do
        for at in "${tabs[@]:1}" "${tabs[0]}"; do
            local got; got=$(q_burst "$QA_REFERENCE_PKG" "${QA_PERF_SETTLE:-0.9}" "TAP:$at")
            grep -q '#NOTFRONT\|#FRONT no' <<< "$got" && { echo "The reference app is not in front. Stopped." >&2; return 2; }
            look=$(q_look)
            # Its pages cannot be read by name: a tab change counts when the picture is another one than before.
            python -I "$QA_FRAMES_PY" burst "$(q_hz)" "A reference app: tab change (finger)" "$([ "$look" != "$was" ] && echo yes || echo 'no: the picture did not change')" "$at" <<< "$got" >> "$QA_PERF_RAW"
            was=$look
        done
    done
    python -I -X utf8 "$QA_FRAMES_PY" table "$QA_PERF_RAW" "A reference app's tab changes, by finger. Handheld: $model. $(date '+%Y-%m-%d %H:%M'). Display: $(q_hz) refreshes a second." | tee "$QA_PERF_OUT/$model-reference.txt"
}
