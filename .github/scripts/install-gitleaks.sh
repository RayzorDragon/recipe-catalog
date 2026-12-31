#!/bin/sh
# Installs gitleaks, the secret scanner CI uses (scan-secrets.sh, RC-38), and
# puts it on the PATH of later steps.
#
# The version and checksum are pinned: to upgrade, change both. GitHub shows
# the SHA-256 of the release asset:
#   gh api repos/gitleaks/gitleaks/releases/tags/v<version> \
#     --jq '.assets[] | select(.name | endswith("linux_x64.tar.gz")) | .digest'
set -eu

GITLEAKS_VERSION=8.30.1
GITLEAKS_SHA256=551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb

work=$(mktemp -d)
curl -fsSL --retry 3 -o "$work/gitleaks.tar.gz" \
  "https://github.com/gitleaks/gitleaks/releases/download/v$GITLEAKS_VERSION/gitleaks_${GITLEAKS_VERSION}_linux_x64.tar.gz"

actual=$(shasum -a 256 "$work/gitleaks.tar.gz" | cut -d ' ' -f 1)
if [ "$actual" != "$GITLEAKS_SHA256" ]; then
  echo "gitleaks.tar.gz checksum mismatch: expected $GITLEAKS_SHA256, got $actual" >&2
  exit 1
fi

mkdir -p "$HOME/.gitleaks"
tar -xzf "$work/gitleaks.tar.gz" -C "$HOME/.gitleaks" gitleaks
rm -rf "$work"

echo "$HOME/.gitleaks" >> "$GITHUB_PATH"
"$HOME/.gitleaks/gitleaks" version
