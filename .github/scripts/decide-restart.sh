#!/bin/sh
# Decides whether a finished workflow run should be restarted because jobs
# never got a runner (RC-131). Reads the run as JSON from the file given:
#   {"run": {"status", "run_attempt", …},
#    "jobs": [{"conclusion", "runner_id", "annotations": [{"annotation_level", "message"}]}]}
# and prints one line, "<answer>: <reason>", where the answer is
#   restart  only jobs that never got a runner are missing
#   stop     the same, but the run has been tried MAX_TRIES times (default 5)
#   leave    anything else, such as a job that ran and failed or was cancelled
# Saved runs to try it on are in test/restart-runs/.
#
# Job names and messages come from the run, which a pull request can change, so
# they are only compared, never printed.
set -eu

jq -r --argjson max "${MAX_TRIES:-5}" '
  # "cancelled" alone also covers runs that a person or a newer commit
  # cancelled; only the message tells them apart. A job with a runner could
  # write that message itself, so it must not have had one.
  def never_got_a_runner:
    (.runner_id // 0) == 0
    and ([.annotations[] | select(.annotation_level == "failure") | .message]
      | length > 0 and all(.[]; test("^The job was not acquired by Runner")));

  [.jobs[] | select(.conclusion | IN("success", "skipped", "neutral") | not)] as $unsuccessful
  | ($unsuccessful | map(select(never_got_a_runner)) | length) as $waiting
  | if .run.status != "completed" then
      "leave: the run has not finished"
    elif ($unsuccessful | length) == 0 then
      "leave: no job was unsuccessful"
    elif $waiting < ($unsuccessful | length) then
      "leave: \(($unsuccessful | length) - $waiting) job(s) failed or were cancelled for another reason than having no runner"
    elif .run.run_attempt >= $max then
      "stop: \($waiting) job(s) never got a runner, and the run has been tried \(.run.run_attempt) times (at most \($max))"
    else
      "restart: \($waiting) job(s) never got a runner on try \(.run.run_attempt) of \($max)"
    end
' "$1"
