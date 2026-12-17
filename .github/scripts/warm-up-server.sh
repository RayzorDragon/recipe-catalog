#!/bin/sh
# Asks the server for the recipe list once, right before the end-to-end flows
# start. /health (start-server.sh) touches neither the database nor JSON, so
# without this the first app launch pays for that warm-up. On a busy CI
# runner it took over 15 s, the app's request timeout, and the first flow
# saw "Couldn't load recipes" (RC-119). Waits up to 2 minutes.
set -eu

# The time it took is printed, to show how slow the first request is.
if ! seconds=$(curl -fsS --max-time 120 -o /dev/null -w '%{time_total}' \
    http://localhost:8080/recipes); then
  echo "Server did not list recipes (no answer, an error, or over 2 minutes)" >&2
  exit 1
fi
echo "Server answered /recipes in $seconds s"
