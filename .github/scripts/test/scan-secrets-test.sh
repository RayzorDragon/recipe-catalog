#!/bin/sh
# Tests .github/scripts/scan-secrets.sh in throwaway repos: it must fail on each
# kind of secret this project has, also one that a later commit removed, and
# never print it. The secrets are random and made here, so none is in the repo.
# Needs gitleaks on the PATH, like the script.
set -eu

root=$(cd "$(dirname "$0")/../../.." && pwd)
script="$root/.github/scripts/scan-secrets.sh"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# random <length>: letters and digits
random() {
  LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom 2>/dev/null | head -c "$1" || true
}

failures=0

# check <name> <pass|fail> <file content>
check() {
  repo="$work/$1"
  mkdir "$repo"
  cp "$root/.gitleaks.toml" "$repo/"
  (
    cd "$repo"
    git init -q
    git config user.name Test
    git config user.email test@example.com
    git config commit.gpgsign false
    printf '%s\n' "$3" > notes.txt
    git add . && git commit -qm "Add notes"
    # Removed again: it's still in the history.
    echo "nothing here" > notes.txt
    git commit -qam "Empty the notes"
  )
  if (cd "$repo" && "$script") > "$work/out" 2>&1; then result=pass; else result=fail; fi
  if [ "$result" = fail ] && ! grep -q "leaks found" "$work/out"; then result="error"; fi
  if [ "$result" != "$2" ]; then
    echo "FAILED $1: expected $2, got $result"
    failures=$((failures + 1))
  elif [ "$2" = fail ] && grep -qF "$4" "$work/out"; then
    echo "FAILED $1: the secret is in the output"
    failures=$((failures + 1))
  else
    echo "ok $1"
  fi
}

token=$(printf '{"a":"%s","t":"%s","s":"%s"}' "$(random 32)" "$(random 36)" "$(random 44)" | base64 | tr -d '\n')
check cloudflareTunnelToken fail "cloudflared tunnel run --token $token" "$token"

resend="re_$(random 8)_$(random 24)"
check resendKey fail "the key is $resend for now" "$resend"

claude="sk-ant-api03-$(random 93)AA"
check claudeKey fail "ANTHROPIC_API_KEY=$claude" "$claude"

password=$(random 24)
check releaseKeystoreProperty fail "recipeCatalog.releaseKeystorePassword=$password" "$password"
check releaseKeystoreVariable fail "export RELEASE_KEYSTORE_PASSWORD='$password'" "$password"
check releaseKeystoreYaml fail "RELEASE_KEYSTORE_PASSWORD: $password" "$password"
check releaseKeystoreDeclaration pass "val releaseKeystorePassword: String? = null"
check releaseKeystorePlaceholder pass "recipeCatalog.releaseKeystorePassword=<the password>"

key=$(random 64)
check privateKey fail "-----BEGIN PRIVATE KEY-----
$key
$(random 64)
-----END PRIVATE KEY-----" "$key"

check ordinaryText pass "DATABASE_PASSWORD comes from the environment; see re_exports_and_more."

[ "$failures" -eq 0 ] || exit 1
