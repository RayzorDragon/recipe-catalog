#!/bin/sh
# Restores a dump from backup-db.sh into a fresh, throwaway Postgres container
# and checks that the recipes are there. Use it for the quarterly restore test
# (README.md, "Restore test"), on the NAS or on a Mac with Docker.
#
#   sh restore-check.sh path/to/recipe_catalog-<time>.dump
#
# The container has no network and is removed afterwards; nothing else on the
# machine is touched.
set -eu

dump="${1:?usage: sh restore-check.sh path/to/recipe_catalog-<time>.dump}"
[ -r "$dump" ] || { echo "restore-check: can't read $dump" >&2; exit 1; }

# Keep in step with the db image in docker-compose.yml.
IMAGE=postgres:18
name="recipe-catalog-restore-check-$$"
trap 'docker rm -f "$name" > /dev/null 2>&1 || true' EXIT

docker run -d --name "$name" --network none \
    -e POSTGRES_DB=recipe_catalog -e POSTGRES_USER=recipe_catalog \
    -e POSTGRES_HOST_AUTH_METHOD=trust \
    "$IMAGE" > /dev/null

# Wait for the server inside to accept connections (it restarts once after
# its first-run setup, so ask twice in a row).
ready=0
for _ in $(seq 1 60); do
    if docker exec "$name" pg_isready -q -U recipe_catalog -d recipe_catalog \
        && sleep 1 && docker exec "$name" pg_isready -q -U recipe_catalog -d recipe_catalog; then
        ready=1; break
    fi
    sleep 1
done
[ "$ready" = 1 ] || { echo "restore-check: Postgres didn't start" >&2; exit 1; }

docker exec -i "$name" pg_restore -U recipe_catalog -d recipe_catalog \
    --no-owner --exit-on-error < "$dump"

sql() { docker exec "$name" psql -U recipe_catalog -d recipe_catalog -Atc "$1"; }
count=$(sql "SELECT count(*) FROM recipes")
migration=$(sql "SELECT max(version::int) FROM flyway_schema_history WHERE success")

echo "restore-check: restored $count recipes, schema at migration V$migration"
sql "SELECT id || '  ' || title FROM recipes ORDER BY added_order" | sed 's/^/  /'
[ "$count" -gt 0 ] || { echo "restore-check: the dump has no recipes" >&2; exit 1; }
echo "restore-check: OK"
