#!/bin/sh
# Starts the server fat jar in the background for the end-to-end workflow
# and waits until /health answers. DATABASE_URL and DATABASE_USER come from
# the job's environment. The log goes to server.log, uploaded as an artifact.
set -eu

nohup java -jar server/build/libs/server-all.jar > server.log 2>&1 &

i=0
until curl -fsS http://localhost:8080/health > /dev/null 2>&1; do
  i=$((i + 1))
  if [ "$i" -gt 60 ]; then
    echo "Server did not answer /health within 2 minutes:" >&2
    cat server.log >&2
    exit 1
  fi
  sleep 2
done
echo "Server is up"
