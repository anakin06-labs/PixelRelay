#!/usr/bin/env bash
# The one command. Runs every check there is and prints the ship report.
#
#   bash android/qa/check.sh            the two PC tiers: rules and the app's engine, lint, a build
#   bash android/qa/check.sh --device   the same, then the device tier on the device named in your config
#
# The report lists every rule in docs/RULES.md with a tick, a cross, or "not covered".
set -u
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
root=$(cd "$here/../.." && pwd)
[ -f "${QA_CONFIG:-$root/private/qa/config.sh}" ] && . "${QA_CONFIG:-$root/private/qa/config.sh}"

echo "== PC tiers"
(cd "$root/android" && ./gradlew -q :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug) || echo "A PC check failed: see the report below."

if [ "${1:-}" = "--device" ]; then
    echo "== Device tier"
    . "$here/lib.sh"; . "$here/scenarios.sh"
    QA_TIMEOUT=180 q_adb install -r "$root/android/app/build/outputs/apk/debug/app-debug.apk" | tail -1
    : > "$QA_OUT/report.txt"
    s_all; s_card_join armsx2 nethersx2; s_locked_screens
    [ -n "${QA_EMULATOR:-}" ] && s_open_wait "$QA_EMULATOR"
    s_tidy
fi

echo
python3 "$here/report.py" 2>/dev/null || python "$here/report.py"
