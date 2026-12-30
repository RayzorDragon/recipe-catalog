#!/bin/sh
# Tests run-ios-flows.py (RC-135) on the output of real end-to-end runs, and
# with a fake maestro that hands out that output. Takes seconds.
# The runs in ios-flows-runs/ are trimmed: a report with one passed flow and
# the failed ones, and a few touch lines from each flow's simulator log.
set -eu

here=$(cd "$(dirname "$0")" && pwd)
script="$(dirname "$here")/run-ios-flows.py"
runs="$here/ios-flows-runs"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
failures=0

# check <name> <expected> <actual>: the actual text must contain the expected.
check() {
  case "$3" in
    *"$2"*) echo "ok   $1" ;;
    *) echo "FAIL $1: expected \"$2\", got \"$3\""; failures=$((failures + 1)) ;;
  esac
}

decide() { "$script" decide "$1"; }

check decide_cancelledTouch_rerunsTheFlow "rerun: the simulator cancelled a touch in 1 of the 1 failed flow(s)
app/maestro/recipeDetail_ingredientLinksToRecipe_opensItAndListsUsedIn.yaml" "$(decide "$runs/cancelled-touch")"
check decide_oneOfThreeWithoutCancelledTouch_rerunsAllThree "rerun: the simulator cancelled a touch in 2 of the 3 failed flow(s)
app/maestro/settings_testCook_turnsEmailsOnThenOff.yaml
app/maestro/account_signedOut_offersAppleAndGoogle.yaml
app/maestro/recipeDetail_otherCooksRecipe_offersNoEdit.yaml" "$(decide "$runs/cancelled-touch-and-knock-on")"
check decide_noCancelledTouch_leaves "leave: no cancelled touch in the logs of the 2 failed" "$(decide "$runs/no-cancelled-touch")"

cp -R "$runs/cancelled-touch" "$tmp/no-logs"
find "$tmp/no-logs" -name device-simulator.log -exec rm {} +
check decide_noLogs_leaves "leave: no cancelled touch in the logs of the 1 failed" "$(decide "$tmp/no-logs")"
mkdir "$tmp/empty"
check decide_noReport_leaves "leave: the report names no failed flow" "$(decide "$tmp/empty")"

# Only the flow that passed has the line.
cp -R "$runs/no-cancelled-touch" "$tmp/passed-flow"
cat "$runs"/cancelled-touch/*/"Recipe detail - ingredient"*/logs/device-simulator.log >> \
  "$(ls "$tmp"/passed-flow/*/"Settings - test cook"*/logs/device-simulator.log)"
check decide_cancelledTouchOnlyInPassedFlow_leaves "leave: no cancelled touch" "$(decide "$tmp/passed-flow")"

# A maestro that notes its arguments and gives the saved run $FIRST, then
# $SECOND ("passed": the first run's flows, all passed).
mkdir "$tmp/bin"
cat > "$tmp/bin/maestro" <<'M'
#!/bin/sh
set -eu
echo "$*" >> "$FAKE/calls"
while [ $# -gt 0 ]; do
  case "$1" in --test-output-dir) output=$2 ;; esac
  shift
done
run=$FIRST
[ "$(($(wc -l < "$FAKE/calls")))" -eq 1 ] || run=$SECOND
if [ "$run" = passed ]; then
  [ "$FIRST" = passed ] ||
    sed -e 's/status="ERROR"/status="SUCCESS"/' -e '/<failure>/d' "$FIRST/report.xml" > "$output/report.xml"
  exit 0
fi
cp -R "$run/." "$output"
exit 1
M
chmod +x "$tmp/bin/maestro"

# run <name> <first run> <second run>: sets $result and $fake.
run() {
  fake="$tmp/$1"
  mkdir "$fake"
  status=0
  env PATH="$tmp/bin:$PATH" FAKE="$fake" FIRST="$2" SECOND="$3" GITHUB_STEP_SUMMARY="$fake/summary" \
    "$script" run "$fake/output" --device phone test > "$fake/log" 2>&1 || status=$?
  touch "$fake/summary"
  result="exit $status after $(($(wc -l < "$fake/calls"))) run(s)"
}

run run_firstRunPasses_runsOnce passed passed
check run_firstRunPasses_runsOnce "exit 0 after 1 run(s)" "$result"

run run_secondRunPasses_passes "$runs/cancelled-touch-and-knock-on" passed
check run_secondRunPasses_passes "exit 0 after 2 run(s)" "$result"
check run_secondRun_hasOnlyTheFailedFlows "--device phone test app/maestro/settings_testCook_turnsEmailsOnThenOff.yaml app/maestro/account_signedOut_offersAppleAndGoogle.yaml app/maestro/recipeDetail_otherCooksRecipe_offersNoEdit.yaml --test-output-dir" "$(tail -n 1 "$fake/calls")"
check run_secondRunPasses_summaryGivesBothResults '| Account - signed out - offers Apple and Google | failed: Assertion is false: "Sign in to add and manage your own recipes." is visible | passed |' "$(cat "$fake/summary")"
check run_secondRunPasses_summarySaysWhy "because the simulator cancelled a touch in 2 of the 3" "$(cat "$fake/summary")"
check run_secondRunPasses_keepsBothOutputs "2" "$(find "$fake/output" -name report.xml | wc -l)"

run run_secondRunFails_failsWithoutAThird "$runs/cancelled-touch" "$runs/cancelled-touch"
check run_secondRunFails_failsWithoutAThird "exit 1 after 2 run(s)" "$result"
check run_secondRunFails_summaryGivesBothResults 'is visible | failed: Assertion' "$(cat "$fake/summary")"

run run_noCancelledTouch_failsWithoutASecond "$runs/no-cancelled-touch" passed
check run_noCancelledTouch_failsWithoutASecond "exit 1 after 1 run(s)" "$result"
check run_noCancelledTouch_summarySaysWhy "Not run again: no cancelled touch" "$(cat "$fake/summary")"

if [ "$failures" -gt 0 ]; then echo "$failures failed" >&2; exit 1; fi
echo "All passed"
