#!/usr/bin/env bash
# How much of the code the automated tests run. Runs both suites with JaCoCo attached and prints one table:
# module, class group, lines %, branches %.
#
#   bash android/qa/coverage.sh             both suites, then the table
#   bash android/qa/coverage.sh --report    only the table, from the last run
#   bash android/qa/coverage.sh --files     the table with every source file under its group
#   bash android/qa/coverage.sh --lines Name.kt   the lines of one file no test runs
#   bash android/qa/coverage.sh --class Name      one class of a file that holds several, from the last run
#
# Also: bash android/qa/check.sh --coverage. A failing test does not stop the table: it is of what ran.
set -u
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && (pwd -W 2>/dev/null || pwd))
android=$(cd "$here/.." && (pwd -W 2>/dev/null || pwd))
python=$(command -v python3 >/dev/null && python3 -c 1 2>/dev/null && echo python3 || echo python)
if [ "${1:-}" != "--report" ] && [ "${1:-}" != "--lines" ] && [ "${1:-}" != "--class" ]; then
    rm -f "$android"/core/build/coverage/coverage.xml "$android"/app/build/coverage/coverage.xml
    rm -rf "$android"/core/build/jacoco "$android"/app/build/jacoco
    mkdir -p "$android/build"
    tasks=":core:test :core:coverageReport"
    { [ -f "$android/local.properties" ] || [ -n "${ANDROID_HOME:-}" ]; } && tasks="$tasks :app:testDebugUnitTest :app:coverageReport"
    (cd "$android" && ./gradlew -q --init-script qa/coverage.init.gradle $tasks --continue) > "$android/build/coverage.log" 2>&1 || echo "A test failed or a report could not be made: see android/build/coverage.log."
fi
$python "$here/coverage.py" "$android" "$@"
