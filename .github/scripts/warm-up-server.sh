#!/bin/sh
# Asks the server for the recipe list once, right before the end-to-end flows
# start, so the app's first request doesn't also pay for the server's first
# database query and JSON. /health (start-server.sh) touches neither. Waits up
# to 2 minutes. RC-119: on busy macOS runners some app requests got no answer
# within the app's 15 s timeout; the server's request log (server.log) shows
# whether the server was slow.
set -eu

# The time it took is printed, to show how slow the first request is.
if ! seconds=$(curl -fsS --max-time 120 -o /dev/null -w '%{time_total}' \
    http://localhost:8080/api/v1/recipes); then
  echo "Server did not list recipes (no answer, an error, or over 2 minutes)" >&2
  exit 1
fi
echo "Server answered /api/v1/recipes in $seconds s"
