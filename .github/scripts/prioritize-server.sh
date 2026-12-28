#!/bin/sh
# Gives the server, Postgres and the Auth Emulator the same high priority, right
# before the end-to-end flows. On a busy macOS runner the iOS simulator leaves
# them so little processor time that saving a recipe took 10 to 13 s instead of
# well under one, close to or past the app's 15 s request timeout (RC-121).
# Programs that a workflow step starts seem to have a raised priority there
# already, but Postgres is started by the system, at 0. Needs sudo without a
# password, which GitHub's runners have.
set -eu

server=$(lsof -nP -t -iTCP:8080 -sTCP:LISTEN)
auth=$(lsof -nP -t -iTCP:9099 -sTCP:LISTEN)
# Every Postgres process: each connection has its own.
postgres=$(pgrep -x postgres)
pids=$(echo $server $auth $postgres | tr ' ' ',')

echo "Before:"
ps -o pid,nice,comm -p "$pids"
# Without -n, which would add to the priority a process already has.
# shellcheck disable=SC2086 # one argument per process id
sudo renice -10 -p $server $auth $postgres
echo "After:"
ps -o pid,nice,comm -p "$pids"
