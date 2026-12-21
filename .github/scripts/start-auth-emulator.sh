#!/bin/sh
# Starts the Firebase Auth Emulator (deploy/dev/auth-emulator.sh) in the
# background for the end-to-end workflow and waits until it answers. Its log
# goes to auth-emulator.log, uploaded with the run's artifacts.
set -eu

(cd deploy/dev/firebase && npm ci --no-fund --no-audit)
nohup deploy/dev/auth-emulator.sh > auth-emulator.log 2>&1 &

i=0
until curl -fsS http://127.0.0.1:9099/ > /dev/null 2>&1; do
  i=$((i + 1))
  if [ "$i" -gt 60 ]; then
    echo "The Auth Emulator did not answer within 2 minutes:" >&2
    cat auth-emulator.log >&2
    exit 1
  fi
  sleep 2
done
echo "Auth Emulator is up"
