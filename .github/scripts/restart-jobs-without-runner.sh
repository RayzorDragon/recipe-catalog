#!/bin/sh
# Restarts the jobs of a finished run that never got a runner, after a wait,
# until they get one or the run has been tried MAX_TRIES times (RC-131).
# decide-restart.sh makes the decision; this script collects what it needs,
# waits and restarts.
#
# It loops over the tries itself because GitHub starts no workflows for events
# caused by a workflow's own token, so the restarted run finishing can't be
# counted on to start this again. If it does, that finds nothing left to do.
#
# Needs gh and jq, and REPO (owner/name), RUN_ID and GH_TOKEN in the
# environment. Everything read from the run is data: it is never run, and
# never printed.
set -eu

: "${REPO:?}" "${RUN_ID:?}"
export MAX_TRIES="${MAX_TRIES:-5}"
WAIT_SECONDS="${WAIT_SECONDS:-1800}"
POLL_SECONDS="${POLL_SECONDS:-60}"
scripts=$(dirname "$0")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

report() {
  echo "$1"
  if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "- $1" >> "$GITHUB_STEP_SUMMARY"; fi
}

# Reads from the API, trying three times: one lost request shouldn't end hours
# of waiting.
read_api() {
  for pause in 1 2 0; do
    if gh api --method GET "$@"; then return 0; fi
    sleep $((pause * POLL_SECONDS / 6))
  done
  echo "Couldn't read from the GitHub API" >&2
  return 1
}

fetch_run() { read_api "repos/$REPO/actions/runs/$RUN_ID" > "$tmp/run.json"; }
run_field() { jq -r "$1" "$tmp/run.json"; }

# Puts the run, its jobs and their annotations in one file for decide-restart.sh.
collect() {
  read_api "repos/$REPO/actions/runs/$RUN_ID/attempts/$(run_field .run_attempt)/jobs" \
    -F per_page=100 > "$tmp/jobs.json"
  : > "$tmp/with-annotations"
  for id in $(jq '.jobs[].id' "$tmp/jobs.json"); do
    read_api "repos/$REPO/check-runs/$id/annotations" > "$tmp/annotations.json"
    jq --argjson id "$id" --slurpfile annotations "$tmp/annotations.json" \
      '.jobs[] | select(.id == $id) | . + {annotations: $annotations[0]}' \
      "$tmp/jobs.json" >> "$tmp/with-annotations"
  done
  jq -n --slurpfile run "$tmp/run.json" --slurpfile jobs "$tmp/with-annotations" \
    '{run: $run[0], jobs: $jobs}' > "$tmp/collected.json"
}

# Whether the run is still for the newest commit of an open pull request, or of
# its branch. Restarting an older one would be wasted, and would cancel the
# newer run, which shares its concurrency group. `set -e` is off inside a
# condition, so a failed read exits by hand rather than looking like a "no".
still_current() {
  sha=$(run_field .head_sha)
  branch=$(run_field .head_branch)
  if [ "$(run_field .event)" = pull_request ]; then
    owner=$(run_field .head_repository.owner.login)
    read_api "repos/$REPO/pulls" -f state=open -f head="$owner:$branch" > "$tmp/pulls.json" || exit 1
    jq -e --arg sha "$sha" 'any(.[]; .head.sha == $sha)' "$tmp/pulls.json" > /dev/null
  else
    # Lists every branch starting with this name; none when it was deleted.
    encoded=$(jq -r '.head_branch | split("/") | map(@uri) | join("/")' "$tmp/run.json")
    read_api "repos/$REPO/git/matching-refs/heads/$encoded" > "$tmp/refs.json" || exit 1
    jq -e --arg ref "refs/heads/$branch" --arg sha "$sha" \
      'any(.[]; .ref == $ref and .object.sha == $sha)' "$tmp/refs.json" > /dev/null
  fi
}

fetch_run
while :; do
  collect
  decision=$("$scripts/decide-restart.sh" "$tmp/collected.json")
  report "$decision"
  case "$decision" in
    restart:*) ;;
    *) exit 0 ;;
  esac

  attempt=$(run_field .run_attempt)
  sleep "$WAIT_SECONDS"

  fetch_run
  if [ "$(run_field '"\(.status) \(.run_attempt)"')" != "completed $attempt" ]; then
    report "leave: someone restarted the run during the wait"
    exit 0
  fi
  if ! still_current; then
    report "leave: a newer commit was pushed, or the pull request or branch was closed, during the wait"
    exit 0
  fi

  # "Failed" includes jobs that never got a runner; ones that passed are kept.
  gh api --method POST "repos/$REPO/actions/runs/$RUN_ID/rerun-failed-jobs" > /dev/null
  report "Restarted the jobs that never got a runner"

  # The run can still read as finished, with the old try, right after that.
  while :; do
    sleep "$POLL_SECONDS"
    fetch_run
    if [ "$(run_field ".status == \"completed\" and .run_attempt > $attempt")" = true ]; then break; fi
  done
done
