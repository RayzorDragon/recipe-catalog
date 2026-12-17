#!/bin/sh
# Loads the end-to-end flows' extra test data (app/maestro/fixtures/*.sql)
# into the job's Postgres. Run it after the server has started, so the
# migrations have created the tables. Needs psql on the PATH.
set -eu

for fixture in app/maestro/fixtures/*.sql; do
  psql -h localhost -U recipe_catalog -d recipe_catalog -v ON_ERROR_STOP=1 -q -f "$fixture"
done
echo "Fixtures loaded"
