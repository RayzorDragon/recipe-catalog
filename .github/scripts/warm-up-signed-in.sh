#!/bin/sh
# Does once what a signed-in cook does, right before the end-to-end flows
# start: signs in to the Auth Emulator as a test account, then adds, reads and
# edits a recipe on the server. RC-125: on a busy macOS runner the first
# sign-in took over 24 s and the first save up to 15 s, longer than a flow or
# the app waits; the ones after that were quick. Waits up to 2 minutes for each
# request and prints how long it took.
#
# Deletes the recipe again, so the flows see only the seeded recipes and the
# fixtures. Only for test databases, never the NAS. Needs psql on the PATH. The
# test accounts are the ones in deploy/dev/firebase/seed.
set -eu

accounts=http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts
recipes=http://localhost:8080/api/v1/recipes

# request <what, for the log> <curl arguments>: leaves the body in $answer.
request() {
  what=$1
  shift
  if ! answer=$(curl -fsS --max-time 120 -w '\n%{time_total}' -H 'Content-Type: application/json' "$@"); then
    echo "Warm-up failed: $what (no answer, an error, or over 2 minutes)" >&2
    exit 1
  fi
  echo "$what: $(printf '%s\n' "$answer" | tail -n 1) s"
  answer=$(printf '%s\n' "$answer" | sed '$d')
}

# field <name>: the first text field of that name in $answer.
field() {
  value=$(printf '%s' "$answer" | tr -d '\n' | grep -o "\"$1\": *\"[^\"]*\"" | head -n 1 | sed 's/.*: *"\(.*\)"/\1/')
  if [ -z "$value" ]; then
    echo "Warm-up failed: no $1 in the answer to: $what" >&2
    exit 1
  fi
}

# The two requests the app's sign-in makes. The emulator takes any API key.
request "Auth Emulator, sign in" "$accounts:signInWithPassword?key=warm-up" \
  -d '{"email":"test-cook-1@example.com","password":"test-password-1","returnSecureToken":true}'
field idToken
token=$value
request "Auth Emulator, look up the account" "$accounts:lookup?key=warm-up" -d "{\"idToken\":\"$token\"}"

recipe='"title":"Warm-up","servings":2,"ingredients":[{"name":"Bread"}],"steps":["Toast the bread."]'
request "Server, add a recipe" "$recipes" -H "Authorization: Bearer $token" -d "{\"id\":\"\",$recipe}"
field id
id=$value
request "Server, read it" "$recipes/$id" -H "Authorization: Bearer $token"
request "Server, edit it" "$recipes/$id" -X PUT -H "Authorization: Bearer $token" -d "{\"id\":\"$id\",\"version\":1,$recipe}"

echo "DELETE FROM recipes WHERE id = :'id';" |
  psql -h localhost -U recipe_catalog -d recipe_catalog -v ON_ERROR_STOP=1 -v id="$id" -q
