#!/bin/sh
# Looks for secrets (keys, tokens, passwords) in every commit of the branch
# that's checked out, with gitleaks (RC-38). Fails when it finds one, and never
# prints it: the logs of a public repo are public. Needs gitleaks on the PATH
# (CI: install-gitleaks.sh; a Mac: `brew install gitleaks`) and the whole
# history (actions/checkout with fetch-depth: 0). The rules are in .gitleaks.toml.
#
# A secret it finds is out, even if a later commit removes it: replace it where
# it was issued first. For a false alarm, put `gitleaks:allow` in a comment on
# the line, or its fingerprint in .gitleaksignore.
set -eu

if [ "$(git rev-parse --is-shallow-repository)" = true ]; then
  echo "This checkout doesn't have the whole history, so the scan would miss commits." >&2
  exit 1
fi

gitleaks git --no-banner --no-color --redact=100 --verbose --log-opts="--full-history HEAD" .
