#!/bin/sh
# Writes a consistent dump of the recipe database to backups/db/ next to this
# file. Run nightly by a DSM scheduled task as root (see README.md), before
# Hyper Backup copies that folder off site. Safe to run by hand from here too.
#
# A non-zero exit makes the DSM task email the owner (AC4 of RC-102).
#
# Environment (optional):
#   BACKUP_DIR       where dumps go (default: ./backups/db)
#   KEEP_LOCAL_DAYS  local dumps older than this are deleted (default: 14).
#                    Older versions live in Hyper Backup, not here.
set -eu
cd "$(dirname "$0")"

BACKUP_DIR="${BACKUP_DIR:-$(pwd)/backups/db}"
KEEP_LOCAL_DAYS="${KEEP_LOCAL_DAYS:-14}"
DB=recipe_catalog
DB_USER=recipe_catalog

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

stamp=$(date -u +%Y-%m-%dT%H%M%SZ)
final="$BACKUP_DIR/$DB-$stamp.dump"
partial="$final.partial"
trap 'rm -f "$partial"' EXIT

# pg_dump runs inside the db container, so its version always matches the
# server's. It reads one snapshot, so the dump is consistent while the app runs.
# Custom format (-Fc) is compressed and restores with pg_restore.
docker compose exec -T db pg_dump -U "$DB_USER" -d "$DB" -Fc > "$partial"

# A dump that pg_restore can't read is a failed backup, not a backup.
if ! docker compose exec -T db pg_restore --list < "$partial" > /dev/null; then
    echo "backup-db: the new dump is unreadable: $partial" >&2
    exit 1
fi
if ! docker compose exec -T db pg_restore --list < "$partial" | grep -q 'TABLE DATA public recipes'; then
    echo "backup-db: the new dump has no recipes table data" >&2
    exit 1
fi

chmod 600 "$partial"
mv "$partial" "$final"
echo "backup-db: wrote $final ($(($(wc -c < "$final"))) bytes)"

# Keep a short local history; Hyper Backup keeps the long one off site.
find "$BACKUP_DIR" -name "$DB-*.dump" -type f -mtime +"$KEEP_LOCAL_DAYS" -print -delete
