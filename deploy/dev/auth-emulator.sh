#!/bin/sh
# Starts the Firebase Auth Emulator (RC-122) with the test accounts in
# firebase/seed, for local development and the end-to-end tests:
#   deploy/dev/auth-emulator.sh
#
# Listens on 127.0.0.1:9099; the Android emulator reaches it at 10.0.2.2.
# Nothing is saved when it stops, so every start has just the seeded accounts.
# Ctrl-C stops it. Needs Node 22 or later and Java 11 or later.
#
# Its tokens name FIREBASE_PROJECT_ID (default demo-recipe-catalog; Firebase
# treats demo-* projects as emulator-only). Start the server with the same
# FIREBASE_PROJECT_ID and with FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099,
# or it turns the test accounts away with 401.
set -eu

cd "$(dirname "$0")/firebase"

[ -d node_modules ] || npm ci --no-fund --no-audit

exec npx firebase emulators:start --only auth \
  --project "${FIREBASE_PROJECT_ID:-demo-recipe-catalog}" \
  --import seed
