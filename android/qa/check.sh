#!/usr/bin/env bash
# The one command. Runs the checks and prints the ship report; docs/RELEASING.md says when to use which.
#
#   bash android/qa/check.sh            the PC checks: the rules, the app's engine, lint, and both builds
#   bash android/qa/check.sh --device   the same, then every device scenario on the device named in your config
#   bash android/qa/check.sh --walked home emulator game emulator-settings folders activity settings about setup unlock library disko
#                                       notes that a person has looked at these screens of this build, and found them right:
#                                       the light theme and the dark one, on a wide screen and a square one. All of them, or it does not count.
#                                       "emulator" is an emulator's page with its three tabs, "folders" the folder browser, "library" Set up game library
#   bash android/qa/check.sh --report   only the report, from the results there are
#   bash android/qa/check.sh --coverage how much of the code the automated tests run, as one table (android/qa/coverage.sh):
#                                       both suites are run again for it, so it is asked for by itself and is no part of the report
#
# The report lists every requirement in docs/REQUIREMENTS.md. It ends with READY only when every one has a check, and every check has
# passed on the app exactly as it is now: a result from an earlier build is not counted.
set -u
# On Windows as Windows writes it: lib.sh switches the conversion of paths off, and Python would not find "/c/...".
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && (pwd -W 2>/dev/null || pwd))
root=$(cd "$here/../.." && (pwd -W 2>/dev/null || pwd))
[ -f "${QA_CONFIG:-$root/private/qa/config.sh}" ] && . "${QA_CONFIG:-$root/private/qa/config.sh}"
python=$(command -v python3 >/dev/null && python3 -c 1 2>/dev/null && echo python3 || echo python)
mode=${1:-}

if [ "$mode" = "--coverage" ]; then shift; exec bash "$here/coverage.sh" "$@"; fi

if [ "$mode" = "--walked" ]; then
    shift; missing=""
    for page in home emulator game emulator-settings folders activity settings about setup unlock library disko; do case " $* " in *" $page "*) ;; *) missing="$missing $page";; esac; done
    [ -z "$missing" ] || { echo "Not looked at yet:$missing"; exit 1; }
    . "$here/lib.sh"; echo "$($python "$here/build-id.py") $(date '+%Y-%m-%d %H:%M') $*" > "$QA_OUT/walk.txt"
elif [ "$mode" != "--report" ]; then
    echo "== PC checks"
    id=$($python "$here/build-id.py")
    # Old results go first: a run that never started must not look like one that passed.
    rm -rf "$root/android/core/build/test-results" "$root/android/app/build/test-results" "$root/android/build/pc-build.txt" "$root/android/build/apk-build.txt"
    mkdir -p "$root/android/build"
    # The QA page follows the run while it goes on.
    running="$root/android/build/qa-running.txt"; echo "$id The computer tests are running." > "$running"
    trap 'rm -f "$running"; $python "$here/page.py" >/dev/null' EXIT
    $python "$here/page.py" --watch >/dev/null 2>&1 &
    # The tests, lint and builds need nothing from each other, so they run side by side. What fails is asked again below,
    # one kind at a time: what passed is not done twice, and each still has its own answer.
    (cd "$root/android" && ./gradlew -q :core:test :app:testDebugUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease --parallel --max-workers=8 --continue) >/dev/null 2>&1
    if (cd "$root/android" && ./gradlew -q :core:test :app:testDebugUnitTest --continue); then echo "$id" > "$root/android/build/pc-build.txt"
    else echo "$id" > "$root/android/build/pc-build.txt"; echo "A PC check failed: see the report below."; fi
    if (cd "$root/android" && ./gradlew -q :app:lintRelease :app:assembleDebug :app:assembleRelease); then echo "$id $(md5sum < "$root/android/app/build/outputs/apk/debug/app-debug.apk" | cut -c1-32)" > "$root/android/build/apk-build.txt"
    else echo "Lint or a build FAILED. Nothing below can make this ready."; exit 1; fi
    # What was built is opened and searched: a file nobody meant to publish does not show in the code (PR-PROJECT-1).
    # First the search itself: it has to find leaks that are planted. A signed app has to be the one that users get.
    signed="$root/android/app/build/outputs/apk/release/app-release.apk"
    { $python "$here/apk-private.py" --self-test && $python "$here/apk-private.py" "$root"/android/app/build/outputs/apk/debug/app-debug.apk "$root"/android/app/build/outputs/apk/release/app-release*.apk $(ls "$root"/server/windows/helper/bin/*.exe 2>/dev/null) &&
      { [ ! -f "$signed" ] || $python "$here/apk-private.py" --final "$signed"; }; } || { echo "Private data is in the built app. It is not to be published."; rm -f "$root/android/build/apk-build.txt"; exit 1; }
    # The report counts the app itself only with this word behind it.
    echo "$(cat "$root/android/build/apk-build.txt") searched" > "$root/android/build/apk-build.txt"
fi

if [ "$mode" = "--device" ]; then
    echo "== Device scenarios"
    . "$here/lib.sh"; . "$here/scenarios.sh"
    echo "$id The handheld tests are running." > "$running"
    q_install || exit 1
    s_release
fi

[ -n "${running:-}" ] && rm -f "$running"
$python "$here/page.py" | tail -1
echo
# The report is believed only while it says READY for nothing but a full set of results.
$python "$here/report-test.py" || { echo "The ship report itself is wrong: nothing it says counts."; exit 1; }
$python "$here/frames-test.py" || { echo "The measure of the movements is wrong: nothing it says counts."; exit 1; }
$python "$here/report.py" $([ "$mode" = "--device" ] || [ "$mode" = "--walked" ] && echo --strict)
