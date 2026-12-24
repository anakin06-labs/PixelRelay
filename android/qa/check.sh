#!/usr/bin/env bash
# The one command. Runs the checks and prints the ship report; docs/RELEASING.md says when to use which.
#
#   bash android/qa/check.sh            the PC checks: the rules, the app's engine, lint, and both builds
#   bash android/qa/check.sh --device   the same, then every device scenario on the device named in your config
#   bash android/qa/check.sh --walked   notes that a person has looked at every screen of this build, and found it right
#   bash android/qa/check.sh --report   only the report, from the results there are
#
# The report lists every rule in docs/RULES.md. It ends with READY only when every rule has a check, and every check has
# passed on the app exactly as it is now: a result from an earlier build is not counted.
set -u
# On Windows as Windows writes it: lib.sh switches the conversion of paths off, and Python would not find "/c/...".
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && (pwd -W 2>/dev/null || pwd))
root=$(cd "$here/../.." && (pwd -W 2>/dev/null || pwd))
[ -f "${QA_CONFIG:-$root/private/qa/config.sh}" ] && . "${QA_CONFIG:-$root/private/qa/config.sh}"
python=$(command -v python3 >/dev/null && python3 -c 1 2>/dev/null && echo python3 || echo python)
mode=${1:-}

if [ "$mode" = "--walked" ]; then
    . "$here/lib.sh"; echo "$($python "$here/build-id.py") $(date '+%Y-%m-%d %H:%M')" > "$QA_OUT/walk.txt"
elif [ "$mode" != "--report" ]; then
    echo "== PC checks"
    id=$($python "$here/build-id.py")
    # Old results go first: a run that never started must not look like one that passed.
    rm -rf "$root/android/core/build/test-results" "$root/android/app/build/test-results" "$root/android/build/pc-build.txt" "$root/android/build/apk-build.txt"
    mkdir -p "$root/android/build"
    # The tests, lint and builds need nothing from each other, so they run side by side. What fails is asked again below,
    # one kind at a time: what passed is not done twice, and each still has its own answer.
    (cd "$root/android" && ./gradlew -q :core:test :app:testDebugUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease --parallel --max-workers=8 --continue) >/dev/null 2>&1
    if (cd "$root/android" && ./gradlew -q :core:test :app:testDebugUnitTest --continue); then echo "$id" > "$root/android/build/pc-build.txt"
    else echo "$id" > "$root/android/build/pc-build.txt"; echo "A PC check failed: see the report below."; fi
    if (cd "$root/android" && ./gradlew -q :app:lintRelease :app:assembleDebug :app:assembleRelease); then echo "$id $(md5sum < "$root/android/app/build/outputs/apk/debug/app-debug.apk" | cut -c1-32)" > "$root/android/build/apk-build.txt"
    else echo "Lint or a build FAILED. Nothing below can make this ready."; exit 1; fi
fi

if [ "$mode" = "--device" ]; then
    echo "== Device scenarios"
    . "$here/lib.sh"; . "$here/scenarios.sh"
    q_install || exit 1
    s_release
fi

echo
$python "$here/report.py" $([ "$mode" = "--device" ] || [ "$mode" = "--walked" ] && echo --strict)
