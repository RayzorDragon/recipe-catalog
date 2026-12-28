#!/bin/sh
# Tests decide-restart.sh on saved runs, and restart-jobs-without-runner.sh
# against a fake gh, without waiting (RC-131). Needs jq; takes seconds.
# The runs in restart-runs/ are real ones, trimmed to the fields that matter.
set -eu

here=$(cd "$(dirname "$0")" && pwd)
scripts=$(dirname "$here")
runs="$here/restart-runs"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
failures=0

# check <name> <expected> <actual>: the actual text must start with the expected.
check() {
  case "$3" in
    "$2"*) echo "ok   $1" ;;
    *) echo "FAIL $1: expected \"$2…\", got \"$3\""; failures=$((failures + 1)) ;;
  esac
}

# decide <name> <expected> <saved run> [jq change to it]
decide() {
  jq "${4:-.}" "$runs/$3.json" > "$tmp/changed.json"
  check "$1" "$2" "$("$scripts/decide-restart.sh" "$tmp/changed.json")"
}

decide decide_onlyJobsWithoutRunner_restarts "restart: 1 job" no-runner
decide decide_lastAllowedTry_stops "stop: 1 job" no-runner-fifth-try
decide decide_oneTryLeft_restarts "restart: 1 job" no-runner-fifth-try '.run.run_attempt = 4'
decide decide_jobRanAndFailed_leaves "leave: 1 job" failed-flows
decide decide_oneFailedAndOneWithoutRunner_leaves "leave: 1 job" no-runner \
  '.jobs[1] |= (.conclusion = "failure" | .annotations = [{annotation_level: "failure", message: "Process completed with exit code 1."}])'
decide decide_replacedBeforeRunner_leaves "leave: 2 job" replaced-by-newer-commit
decide decide_replacedWhileRunning_leaves "leave: 2 job" replaced-while-running
decide decide_cancelledWithoutMessage_leaves "leave: 1 job" no-runner '.jobs[0].annotations = []'
decide decide_jobWithRunnerWritesMessage_leaves "leave: 1 job" no-runner '.jobs[0].runner_id = 7'
decide decide_unfinishedRun_leaves "leave: the run has not" no-runner '.run.status = "in_progress"'

# A gh that answers from $FAKE/state.json: the run's try, and what happens
# during the wait. A restart adds a try, which gets a runner on try $RUNNER_ON.
mkdir "$tmp/bin"
cat > "$tmp/bin/gh" <<'GH'
#!/bin/sh
set -eu
case "$*" in
  *"--method POST"*rerun-failed-jobs*)
    echo restart >> "$FAKE/restarts"
    jq --argjson on "$RUNNER_ON" '.run.run_attempt += 1
      | if .run.run_attempt >= $on then .jobs[0] |= (.conclusion = "success" | .annotations = []) else . end' \
      "$FAKE/state.json" > "$FAKE/next.json"
    mv "$FAKE/next.json" "$FAKE/state.json" ;;
  *"/jobs "*) jq '{jobs: [.jobs[] | del(.annotations)]}' "$FAKE/state.json" ;;
  */annotations*)
    args=$*
    id=${args##*check-runs/}
    jq --argjson id "${id%%/*}" '.jobs[] | select(.id == $id) | .annotations' "$FAKE/state.json" ;;
  */pulls*) [ -z "${API_DOWN:-}" ] || exit 1; echo "$PULLS" ;;
  */matching-refs/*) echo "$REFS" ;;
  */actions/runs/*) jq '.run + {head_repository: {owner: {login: "someone"}}}' "$FAKE/state.json" ;;
  *) echo "unexpected: gh $*" >&2; exit 1 ;;
esac
GH
chmod +x "$tmp/bin/gh"

sha=$(jq -r .run.head_sha "$runs/no-runner.json")
# restart <name> <expected restarts> <expected last line> <jq change> [VAR=value…]
restart() {
  name=$1 expected="$2 restarts, $3" change=$4
  shift 4
  fake="$tmp/$name"
  mkdir "$fake"
  : > "$fake/restarts"
  jq "$change" "$runs/no-runner.json" > "$fake/state.json"
  env PATH="$tmp/bin:$PATH" FAKE="$fake" REPO=o/r RUN_ID=1 WAIT_SECONDS=0 POLL_SECONDS=0 \
    GITHUB_STEP_SUMMARY="$fake/summary" RUNNER_ON=99 \
    PULLS="[{\"head\": {\"sha\": \"$sha\"}}]" \
    REFS="[{\"ref\": \"refs/heads/main\", \"object\": {\"sha\": \"$sha\"}}]" \
    "$@" "$scripts/restart-jobs-without-runner.sh" > "$fake/log" 2>&1 || echo "- exit $?" >> "$fake/summary"
  before=$failures
  check "$name" "$expected" \
    "$(($(wc -l < "$fake/restarts"))) restarts, $(tail -n 1 "$fake/summary" | cut -c 3-)"
  if [ "$failures" -gt "$before" ]; then cat "$fake/log"; fi
}

pr='.run.event = "pull_request"'
restart restart_runnerOnSecondTry_restartsOnce 1 "leave: no job was unsuccessful" . RUNNER_ON=2
restart restart_neverARunner_stopsAfterFiveTries 4 "stop: 1 job" .
restart restart_openPullRequest_restarts 1 "leave: no job was unsuccessful" "$pr" RUNNER_ON=2
restart restart_pullRequestClosed_leaves 0 "leave: a newer commit" "$pr" 'PULLS=[]'
restart restart_newerCommitOnPullRequest_leaves 0 "leave: a newer commit" "$pr" 'PULLS=[{"head": {"sha": "new"}}]'
restart restart_newerCommitOnBranch_leaves 0 "leave: a newer commit" . \
  'REFS=[{"ref": "refs/heads/main", "object": {"sha": "new"}}]'
restart restart_onlySimilarBranchLeft_leaves 0 "leave: a newer commit" . \
  "REFS=[{\"ref\": \"refs/heads/main-2\", \"object\": {\"sha\": \"$sha\"}}]"
restart restart_apiDown_failsWithoutRestart 0 "exit 1" "$pr" API_DOWN=1
check restart_apiDown_failsAfterDeciding "- restart: 1 job" "$(head -n 1 "$tmp/restart_apiDown_failsWithoutRestart/summary")"
restart restart_jobFailed_leavesWithoutWaiting 0 "leave: 1 job" '.jobs[1].conclusion = "failure"' WAIT_SECONDS=999

if [ "$failures" -gt 0 ]; then echo "$failures failed" >&2; exit 1; fi
echo "All passed"
