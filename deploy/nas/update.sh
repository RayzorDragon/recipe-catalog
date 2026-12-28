#!/bin/sh
# Pulls the latest images and restarts what changed. Run by a DSM scheduled task
# as root (see README.md); safe to run by hand from this folder too.
set -eu
cd "$(dirname "$0")"
# The server keeps recipe photos here (RC-29) as the image's unprivileged user.
mkdir -p images secrets
if [ "$(id -u)" -eq 0 ]; then
    chown 10001:10001 images
    chmod 700 images
    # The key for sending notifications (RC-41), once it's there: only the server's user may read it.
    chmod 755 secrets
    if [ -f secrets/fcm-service-account.json ]; then
        chown 10001:10001 secrets/fcm-service-account.json
        chmod 400 secrets/fcm-service-account.json
    fi
fi
docker compose pull --quiet
docker compose up -d --remove-orphans
# Remove this project's superseded server images only, not other containers' images.
docker image prune -f --filter "label=org.opencontainers.image.source=https://github.com/RayzorDragon/recipe-catalog"
