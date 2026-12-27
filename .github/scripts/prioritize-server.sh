#!/bin/sh
# Gives the server, Postgres and the Auth Emulator priority over the iOS
# simulator, right before the end-to-end flows. On a busy macOS runner the
# simulator leaves them so little processor time that saving a recipe took
# 10 to 13 s instead of well under one, close to or past the app's 15 s request
# timeout (RC-121). Needs sudo without a password, which GitHub's runners have.
set -eu

server=$(lsof -nP -t -iTCP:8080 -sTCP:LISTEN)
auth=$(lsof -nP -t -iTCP:9099 -sTCP:LISTEN)
# Every Postgres process: each connection has its own.
postgres=$(pgrep -x postgres)

# shellcheck disable=SC2086 # one argument per process id
sudo renice -n -10 -p $server $auth $postgres
# shellcheck disable=SC2086
ps -o pid,nice,comm -p "$(echo $server $auth $postgres | tr ' ' ',')"
