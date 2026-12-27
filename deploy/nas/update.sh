#!/bin/sh
# Pulls the latest images and restarts what changed. Run by a DSM scheduled task
# as root (see README.md); safe to run by hand from this folder too.
set -eu
cd "$(dirname "$0")"
# The server keeps recipe photos here (RC-29) as the image's unprivileged user.
mkdir -p images
if [ "$(id -u)" -eq 0 ]; then
    chown 10001:10001 images
    chmod 700 images
fi
docker compose pull --quiet
docker compose up -d --remove-orphans
# Remove this project's superseded server images only, not other containers' images.
docker image prune -f --filter "label=org.opencontainers.image.source=https://github.com/RayzorDragon/recipe-catalog"
