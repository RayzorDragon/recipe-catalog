#!/bin/sh
# Writes the git-ignored Firebase config files the apps need to build:
# from the GOOGLE_SERVICES_JSON and GOOGLE_SERVICE_INFO_PLIST secrets when
# they are set, otherwise from the placeholders in .github/firebase/.
set -eu

cd "$(dirname "$0")/../.."

write() {
  value=$1
  placeholder=$2
  target=$3
  if [ -n "$value" ]; then
    printf '%s\n' "$value" > "$target"
    echo "Wrote $target from its secret."
  else
    cp "$placeholder" "$target"
    echo "Wrote $target from the placeholder; signing in won't work in this build."
  fi
}

write "${GOOGLE_SERVICES_JSON:-}" .github/firebase/google-services.json app/androidApp/google-services.json
write "${GOOGLE_SERVICE_INFO_PLIST:-}" .github/firebase/GoogleService-Info.plist app/iosApp/iosApp/GoogleService-Info.plist
