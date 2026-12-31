# Deploy the server to a Synology NAS

The MVP server runs on a Synology NAS as a Container Manager project. A
Cloudflare Tunnel makes it reachable at `https://api.rayzordragon.com`, so the
router needs no port forwarding and the NAS never accepts inbound connections.

```text
App ──HTTPS──▶ Cloudflare ◀──outbound tunnel── cloudflared ──▶ server:8080 ──▶ db:5432
                                               (NAS, network "egress" + "internal")
```

Files in this folder:

| File | What it does |
| --- | --- |
| `docker-compose.yml` | The `db` (Postgres 18), `server` (GHCR image) and `cloudflared` containers. |
| `.env.example` | Template for `.env`, which holds the tunnel token and the database password. `.env` is git-ignored. |
| `update.sh` | Creates the photo folder, pulls new images and restarts changed containers. Run weekly by DSM. |
| `backup-db.sh` | Writes a `pg_dump` of the database to `backups/db/`. Run nightly by DSM. |
| `restore-check.sh` | Restores a dump into a throwaway Postgres and lists its recipes. For restore tests. |

## Isolation

- **No ports, and two folders.** The only NAS folders mounted into a container
  are the project's own `images/`, where the server keeps recipe photos, and
  `secrets/` (read-only), with the key for sending notifications. So they
  can't read personal shares, and nothing listens on the LAN.
  The database keeps its files in `db-data`, a Docker volume of its own.
- **Network.** The database is only on `internal`, a Docker network with no
  route out. `cloudflared` and the server are also on `egress`: `cloudflared`
  to reach Cloudflare, and the server to reach Google, for the public keys that
  check sign-ins and to send notifications. `egress` limits nothing, so both
  could also open connections to the LAN; neither accepts any from it.
  Postgres is never published: only the server can connect to it, from inside
  the project.
- **Hardening.** Read-only root filesystems, all Linux capabilities dropped,
  `no-new-privileges`, memory limits, and a lower CPU priority than DSM's own
  services (Synology's kernel has no hard CPU caps or PID limits). The server
  image runs as an unprivileged user (uid 10001), and Postgres as its image's
  `postgres` user (uid 999).
- **No CI on the NAS.** GitHub Actions publishes the image to GHCR; the NAS only
  pulls it. There's no self-hosted runner and no inbound deploy hook.

The server keeps nothing inside its container and reads its config from environment variables
(`DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `PORT`, `LOG_LEVEL`,
`CLIENT_IP_HEADER`, `FIREBASE_PROJECT_ID`, `IMAGES_DIR`, `FCM_CREDENTIALS`,
`ANDROID_CERT_SHA256`), so
the same image can move to Google Cloud Run with a managed Postgres later
without changes. On start it creates or updates the database tables itself
(Flyway migrations in `server/src/main/resources/db/migration`).

## 1. Create the tunnel (Cloudflare dashboard)

Needs a domain whose DNS is on Cloudflare.

Cloudflare moves these menus now and then. If a name below doesn't match, its
guide [Create a tunnel (dashboard)](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/get-started/create-remote-tunnel/)
has the current path.

1. In the main Cloudflare dashboard (not Zero Trust), open **Networking →
   Tunnels** and select **Create a tunnel**. Name it, e.g.
   `recipe-catalog-nas`, and select **Create Tunnel**.
2. When asked for the environment, choose **Docker** and copy the token: the
   long value after `--token` in the command shown. Don't run that command;
   the token goes in `.env` in step 2. Continue past the "waiting for
   connection" screen; the connector shows up once the NAS project runs.
3. Open the tunnel's **Routes** tab and select **Add route → Published
   application**:
   - Subdomain `api`, domain `rayzordragon.com`.
   - Service URL `http://server:8080` (`server` is the compose service name).
4. Select **Add route**. Cloudflare creates the DNS record and serves HTTPS on
   `api.rayzordragon.com`. Add a second route the same way with subdomain
   `recipes`, for the links people share (RC-44).
5. Leave the tunnel's page and open the domain itself, then **SSL/TLS → Edge
   Certificates** (RC-38). Both settings cover every address on the domain, not
   only `api`:
   - Turn on **Always Use HTTPS**, so plain HTTP is redirected before it
     reaches the NAS. The server turns it away too, in case this is ever off.
   - Set **Minimum TLS Version** to **TLS 1.2**. Every phone the apps support
     has it; older versions are no longer safe.

## 2. Create the project (Synology DSM)

1. In **File Station**, create the folder `docker/recipe-catalog` (on the
   `docker` shared folder Container Manager creates, or another share that
   holds no personal files).
2. Upload `docker-compose.yml`, `update.sh`, `backup-db.sh` and
   `restore-check.sh` there.
3. Create `.env` in the same folder from `.env.example`:
   - `TUNNEL_TOKEN`: the token from step 1.
   - `POSTGRES_PASSWORD`: a long random password, e.g. from
     `openssl rand -base64 32` on your Mac. Postgres keeps the password it was
     first created with, so set it before the first start and don't change it
     in `.env` afterwards.
   - `FIREBASE_PROJECT_ID`: the project ID from the Firebase console
     (**Project settings → General**). The server checks sign-in tokens
     against it; without it, adding or changing recipes is refused.

   Keep this file off shared or synced folders. Keep it plain ASCII: DSM's
   Text Editor may save in another encoding and break other characters. (File Station can't create
   text files; upload one made on your Mac, or use SSH.)
4. Create the folder `images` next to them, for recipe photos, and let the
   server's user write to it. As root, over SSH or as a one-off Task Scheduler
   script:

   ```bash
   mkdir -p /volume1/docker/recipe-catalog/images && chown 10001:10001 /volume1/docker/recipe-catalog/images
   ```

   Create the folder `secrets` too, in File Station. It can stay empty until
   you set up notifications (below).

5. In **Container Manager → Project → Create**, set the path to that folder and
   choose **Use existing docker-compose.yml**. Skip the Web Station portal step.
6. Build. `db` starts first and turns **healthy**, then `server` (about 20
   seconds), then `cloudflared` connects.
7. In the Cloudflare dashboard the tunnel should show **Healthy**. Check from
   any machine:

   ```bash
   curl https://api.rayzordragon.com/health
   ```

   Plain HTTP should answer 301 with an `https://` location, and TLS 1.1
   should fail with a handshake error:

   ```bash
   curl -sI http://api.rayzordragon.com/health
   curl --tlsv1.0 --tls-max 1.1 https://api.rayzordragon.com/health
   ```

### Adding the database to an existing project

The project ran without a database before RC-24. Once that change is merged
and the **Build server image** workflow has published the new image, update
the NAS before the weekly task pulls it (the new server won't start without a
database):

1. Upload the new `docker-compose.yml` over the old one.
2. Add `POSTGRES_PASSWORD` to `.env`, as in step 3 above.
3. In **Container Manager → Project**, select `recipe-catalog`, **Stop**, then
   **Build**.
4. Run the `recipe-catalog update` task (section 3) once by hand. **Build**
   reuses the `latest` server image already on the NAS, which may still be the
   old one; the task pulls the new image. On its first start the new server
   creates the tables and seeds the three MVP recipes.

To check which server is running, run the database backup (section 5) by
hand: it fails with "no recipes table data" while the old server is still in
place.

### Adding recipe photos to an existing project

Projects from before RC-29 have no folder for photos. Until this is done the
server works as before but refuses photo uploads (503):

1. Upload the new `docker-compose.yml` and `update.sh` over the old ones.
2. Run the `recipe-catalog update` task (section 3) once by hand. It creates
   `images/`, lets the server write to it, and restarts the server.
3. Add `docker/recipe-catalog/images` to the Hyper Backup task (section 6).

### Adding notifications to an existing project

Projects from before RC-41 have no route from the server to Google. It needs
one to check sign-ins, so do steps 2 to 4 even without notifications.

1. Get the server's key as in
   [docs/push-notifications-setup.md](../../docs/push-notifications-setup.md),
   steps 1 and 2.
2. In File Station, create the folder `secrets` in the project folder. Upload
   the key there as `fcm-service-account.json`, then delete it from your Mac's
   Downloads folder. Don't add `secrets` to the Hyper Backup task: a lost key
   is replaced with a new one.
3. Upload the new `docker-compose.yml` and `update.sh` over the old ones.
4. Run the `recipe-catalog update` task (section 3) once by hand. It lets only
   the server's user read the key, and restarts the server.
5. The server's log should say "Notifications are on".

### Adding emails to an existing project

Projects from before RC-42 send no emails. Until this is done the app doesn't
offer them:

1. Set up Resend as in [docs/email-setup.md](../../docs/email-setup.md), steps 1
   to 3.
2. In `.env` on the NAS, add `RESEND_API_KEY`, `EMAIL_FROM` and `PUBLIC_URL`, as
   in `.env.example`.
3. Upload the new `docker-compose.yml` over the old one.
4. Run the `recipe-catalog update` task (section 3) once by hand.
5. The server's log should say "Emails are on". If not, it names what's missing.

### Adding recipe translations to an existing project

Until this is done the server makes no new translations, and the app offers only
the ones it has. What they cost and how that's limited is in
[docs/recipe-translations.md](../../docs/recipe-translations.md#what-it-may-cost).

1. In the [Claude Console](https://platform.claude.com), create an API key for
   this server, and set a monthly spend limit as a second safety net.
2. In `.env` on the NAS, add `ANTHROPIC_API_KEY`, and `ALERT_EMAIL` with your own
   address. `AI_MONTHLY_LIMIT_USD` is 5 unless you set it.
3. Upload the new `docker-compose.yml` over the old one.
4. Run the `recipe-catalog update` task (section 3) once by hand.
5. Open a recipe in the app that isn't in your phone's language: it should offer
   to translate it.

### Adding shared recipe links to an existing project

Until this is done, links people share from the app lead nowhere. The steps are in
[docs/shared-links-setup.md](../../docs/shared-links-setup.md): a second route in the
tunnel for `recipes.rayzordragon.com`, and `ANDROID_CERT_SHA256` in `.env`.

## 3. Keep it updated (DSM Task Scheduler)

In **Control Panel → Task Scheduler → Create → Scheduled Task → User-defined
script**:

- **General:** name `recipe-catalog update`, user **root** (needed for Docker).
- **Schedule:** weekly, at a quiet hour.
- **Task Settings → Run command:**

  ```bash
  sh /volume1/docker/recipe-catalog/update.sh
  ```

  `sh` runs the script even if the upload dropped its execute permission.

  Adjust the volume and path to where you created the folder.

Run it once with **Run** to check it, then look at the task's result. A new
image on `main` reaches the NAS at the next run; to deploy sooner, run the task
by hand.

## 4. Email alerts (DSM)

Backup failures reach you by email, so DSM needs a way to send mail:
**Control Panel → Notification → Email**, add your address, set up the sender
(Synology's own mail service is easiest), and **Send a test email**. Under
**Rules**, keep Hyper Backup's failure events on.

## 5. Back up the database every night (DSM Task Scheduler)

A second scheduled task dumps the database to `backups/db/` in the project
folder. `pg_dump` reads one consistent snapshot while the app keeps running;
copying Postgres's data files instead would not be safe.

**Control Panel → Task Scheduler → Create → Scheduled Task → User-defined
script**:

- **General:** name `recipe-catalog database backup`, user **root**.
- **Schedule:** daily at 02:00.
- **Task Settings:** tick **Send run details by email**, your address, and
  **Send run details only when the script terminates abnormally**. Run command:

  ```bash
  sh /volume1/docker/recipe-catalog/backup-db.sh
  ```

**Run** it once and check that `backups/db/` now holds a
`recipe_catalog-<time>.dump`. The script fails, and so emails you, if the
database is down or the dump is unreadable or has no recipes in it. It keeps
14 days of dumps on the NAS; the long history is off site (next section).

## 6. Copy the backups off site (Hyper Backup)

RAID protects against a failed disk, not against a failed NAS, a fire or a
mistake, so the dumps also go to a third-party service, encrypted on the NAS
before upload. Install **Hyper Backup** from Package Center, then
**Hyper Backup → + → Data backup task**:

1. **Destination:** **Synology C2 Storage**, or **S3 Storage** for an
   S3-compatible service such as Backblaze B2 (server `s3.<region>.backblazeb2.com`
   and an application key limited to one bucket). Either is fine for a few
   megabytes of dumps; C2 needs no extra account setup, B2 is pay-per-use.
2. **Folders:** `docker/recipe-catalog/backups` and
   `docker/recipe-catalog/images` (recipe photos). Leave out the rest of the
   project folder: `.env` holds secrets, and the compose files are in git.
3. **Backup settings:**
   - **Enable client-side encryption** and set a password. Hyper Backup then
     offers an encryption key file (`.pem`): save it.
   - **Schedule:** daily at 03:00, an hour after the dump.
   - **Enable backup integrity check**, monthly.
   - Turn on notifications for failed backups.
4. **Rotation:** **Enable backup rotation → Customized retention policy**: keep
   daily versions for **30 days** and monthly versions for **12 months**.
5. **Back up now**, and check that the task ends as **Successful**.

**Keep these in your password manager, never in the repo or on the NAS alone:**
the Hyper Backup encryption password and `.pem` key, the C2 or B2 login (and
B2 application key), and `POSTGRES_PASSWORD`. Without the encryption password
or key, the off-site copy can't be restored; Synology can't recover them.

## 7. Restore test (every 3 months)

A backup only counts once it has been restored. Every 3 months (set a calendar
reminder), restore the latest **off-site** version, not the local dump:

1. In **Hyper Backup**, select the task → **Backup Explorer**, open the newest
   version, and copy the newest `recipe_catalog-<time>.dump` to a temporary
   folder, e.g. `docker/restore-test` (or restore with Hyper Backup's
   **Restore → Data** to that folder). It asks for the encryption password.
2. Check it, as root over SSH or as a one-off Task Scheduler script:

   ```bash
   sh /volume1/docker/recipe-catalog/restore-check.sh /volume1/docker/restore-test/recipe_catalog-<time>.dump
   ```

   It restores the dump into a new Postgres container with no network, prints
   the recipe count and titles, ends with `restore-check: OK`, and removes the
   container. The live database isn't touched. It also runs on a Mac with
   Docker, if you copy the dump there.
3. Delete the temporary folder, and note the date and result in RC-102 (or
   its follow-up ticket).

### Restoring for real

If the live database is lost: stop the `server` container, then restore the
dump into a new, empty database (for example after deleting the project's
`db-data` volume and building the project again, so Postgres starts empty):

```bash
docker compose exec -T db dropdb -U recipe_catalog --if-exists recipe_catalog
docker compose exec -T db createdb -U recipe_catalog recipe_catalog
docker compose exec -T db pg_restore -U recipe_catalog -d recipe_catalog --no-owner --exit-on-error < /path/to/recipe_catalog-<time>.dump
```

Run these from `docker/recipe-catalog` as root. Restore the photos too: copy
`images/` back from the same Hyper Backup version, then run
`chown -R 10001:10001 images`. Then start `server` again.

## 8. The apps' server address

Release builds read the server address from two places, both set to
`https://api.rayzordragon.com`:

- Android: `recipeCatalog.releaseApiBaseUrl` in the root `gradle.properties`.
- iOS: `API_BASE_URL` in `app/iosApp/Configuration/Config.xcconfig` (write
  `https:/$()/…`, since `//` starts a comment there).

Debug builds keep using the local dev server (`10.0.2.2:8080` on the Android
emulator, `localhost:8080` on the iOS simulator).

Shared links have their own address, also in two places (`recipeCatalog.shareBaseUrl`
and `SHARE_HOST`); see [docs/shared-links-setup.md](../../docs/shared-links-setup.md).

## The database

- **Data** lives in the `db-data` volume and survives updates, restarts and
  rebuilds. Deleting the project together with its volumes (or
  `docker compose down -v`) deletes every recipe; the backups in sections 5–7
  are the way back.
- **Postgres updates.** The weekly task pulls minor updates of `postgres:18`
  (bug and security fixes). A new major version (19, …) can't read version 18's
  files, so changing the tag needs a dump and restore; don't just edit it.
- **Recipe owners.** Only a recipe's owner can change or delete it. Recipes
  from before sign-in (the three seeded ones) have no owner, so nobody can.
  To make them yours, find your user UID in the Firebase console
  (**Authentication → Users**), then over SSH on the NAS run:

  ```bash
  sudo docker exec recipe-catalog-db-1 psql -U recipe_catalog -d recipe_catalog \
    -c "UPDATE recipes SET owner_id = 'YOUR-UID' WHERE owner_id IS NULL;"
  ```

  It prints `UPDATE 3`. Check the container's name in Container Manager if
  yours differs.

## Troubleshooting

- **`backup-db.sh` fails with "no recipes table data":** the server that's
  running is older than RC-24 and never created the tables. Run the update
  task by hand.
- **`backup-db.sh` fails with "service db is not running":** start the project
  in Container Manager; the dump needs the database up.

- **`server` keeps restarting with "Set the DATABASE_URL environment
  variable":** the NAS still has the old `docker-compose.yml`; see "Adding the
  database to an existing project".
- **`server` logs "password authentication failed":** `POSTGRES_PASSWORD` in
  `.env` changed after the database was created. Put the original back.

- **`server` logs "Can't write to IMAGES_DIR":** the `images` folder belongs to
  another user. Run the update task by hand; it sets the owner.
- **`server` doesn't start with "bind mount failed":** the `images` or `secrets`
  folder is missing. Run the update task by hand; it creates them.
- **`server` logs "Notifications are off":** the key is missing from `secrets/`,
  has another name, or isn't readable. Run the update task by hand after
  uploading it.
- **`cloudflared` exits right away:** the token in `.env` is missing or wrong.
  The project won't start at all without `TUNNEL_TOKEN`.
- **Tunnel healthy but the hostname returns 502:** the published application's
  service must be `http://server:8080`, not `localhost`.
- **Logs:** Container Manager → Container → select one → **Log**. Set
  `LOG_LEVEL=DEBUG` in `.env` and rebuild the project for more detail.
