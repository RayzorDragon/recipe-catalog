#!/bin/sh
# Signs in to the Auth Emulator once as a test account and looks the account
# up, the two requests the app's sign-in makes, right before the end-to-end
# flows start. RC-125: on a busy macOS runner the emulator took over 24 s to
# answer its first sign-in, longer than the first flow waited. Waits up to
# 2 minutes for each. The accounts are the ones in deploy/dev/firebase/seed.
set -eu

api=http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts

# post <method> <JSON body>: prints the answer, then the time on its own line.
# The emulator accepts any API key.
post() {
  if ! curl -fsS --max-time 120 -w '\n%{time_total}\n' \
      -H 'Content-Type: application/json' -d "$2" "$api:$1?key=warm-up"; then
    echo "The Auth Emulator did not answer accounts:$1 (no answer, an error, or over 2 minutes)" >&2
    exit 1
  fi
}

answer=$(post signInWithPassword \
  '{"email":"test-cook-1@example.com","password":"test-password-1","returnSecureToken":true}')
token=$(printf '%s\n' "$answer" | sed -n 's/.*"idToken": *"\([^"]*\)".*/\1/p')
if [ -z "$token" ]; then
  echo "The Auth Emulator's sign-in answer had no idToken" >&2
  exit 1
fi
echo "Auth Emulator signed in a test account in $(printf '%s\n' "$answer" | tail -n 1) s"

answer=$(post lookup "{\"idToken\":\"$token\"}")
echo "Auth Emulator looked the account up in $(printf '%s\n' "$answer" | tail -n 1) s"
