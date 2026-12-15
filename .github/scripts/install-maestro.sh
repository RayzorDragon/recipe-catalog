#!/bin/sh
# Installs the Maestro CLI used by the end-to-end workflow (e2e.yml) into
# ~/.maestro and puts it on the PATH of later steps.
#
# The version and checksum are pinned: to upgrade, change both. Maestro
# publishes no checksum file; take the SHA-256 that GitHub shows for the
# release asset:
#   gh api repos/mobile-dev-inc/maestro/releases/tags/cli-<version> \
#     --jq '.assets[] | select(.name=="maestro.zip") | .digest'
set -eu

MAESTRO_VERSION=2.14.0
MAESTRO_SHA256=8ec4d45b57d8fe1cabac5063fba93fe8badd1b0768a01918be2c192b28b96500

work=$(mktemp -d)
curl -fsSL -o "$work/maestro.zip" \
  "https://github.com/mobile-dev-inc/maestro/releases/download/cli-$MAESTRO_VERSION/maestro.zip"

actual=$(shasum -a 256 "$work/maestro.zip" | cut -d ' ' -f 1)
if [ "$actual" != "$MAESTRO_SHA256" ]; then
  echo "maestro.zip checksum mismatch: expected $MAESTRO_SHA256, got $actual" >&2
  exit 1
fi

unzip -q "$work/maestro.zip" -d "$work"
mkdir -p "$HOME/.maestro"
cp -R "$work/maestro/." "$HOME/.maestro/"
rm -rf "$work"

echo "$HOME/.maestro/bin" >> "$GITHUB_PATH"
"$HOME/.maestro/bin/maestro" --version
