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
| `update.sh` | Pulls new images and restarts changed containers. Run weekly by DSM. |

## Isolation

- **No ports and no shared folders.** No NAS folder is mounted into any
  container, so they can't read personal shares, and nothing listens on the LAN.
  The database keeps its files in `db-data`, a Docker volume of its own.
- **Network.** The server and the database are only on `internal`, a Docker
  network with no route out. `cloudflared` is on `internal` and `egress`, so it
  alone can reach Cloudflare. Postgres is never published: only the server can
  connect to it, from inside the project.
- **Hardening.** Read-only root filesystems, all Linux capabilities dropped,
  `no-new-privileges`, memory limits, and a lower CPU priority than DSM's own
  services (Synology's kernel has no hard CPU caps or PID limits). The server
  image runs as an unprivileged user (uid 10001), and Postgres as its image's
  `postgres` user (uid 999).
- **No CI on the NAS.** GitHub Actions publishes the image to GHCR; the NAS only
  pulls it. There's no self-hosted runner and no inbound deploy hook.

The server stays stateless and reads its config from environment variables
(`DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `PORT`, `LOG_LEVEL`), so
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
   `api.rayzordragon.com`.

## 2. Create the project (Synology DSM)

1. In **File Station**, create the folder `docker/recipe-catalog` (on the
   `docker` shared folder Container Manager creates, or another share that
   holds no personal files).
2. Upload `docker-compose.yml` and `update.sh` there.
3. Create `.env` in the same folder from `.env.example`:
   - `TUNNEL_TOKEN`: the token from step 1.
   - `POSTGRES_PASSWORD`: a long random password, e.g. from
     `openssl rand -base64 32` on your Mac. Postgres keeps the password it was
     first created with, so set it before the first start and don't change it
     in `.env` afterwards.

   Keep this file off shared or synced folders. (File Station can't create
   text files; upload one made on your Mac, or use SSH.)
4. In **Container Manager → Project → Create**, set the path to that folder and
   choose **Use existing docker-compose.yml**. Skip the Web Station portal step.
5. Build. `db` starts first and turns **healthy**, then `server` (about 20
   seconds), then `cloudflared` connects.
6. In the Cloudflare dashboard the tunnel should show **Healthy**. Check from
   any machine:

   ```bash
   curl https://api.rayzordragon.com/health
   ```

### Adding the database to an existing project

The project ran without a database before RC-24. Once that change is merged
and the **Build server image** workflow has published the new image, update
the NAS before the weekly task pulls it (the new server won't start without a
database):

1. Upload the new `docker-compose.yml` over the old one.
2. Add `POSTGRES_PASSWORD` to `.env`, as in step 3 above.
3. In **Container Manager → Project**, select `recipe-catalog`, **Stop**, then
   **Build**. The server seeds the three MVP recipes into the new database on
   its first start.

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

## 4. The apps' server address

Release builds read the server address from two places, both set to
`https://api.rayzordragon.com`:

- Android: `recipeCatalog.releaseApiBaseUrl` in the root `gradle.properties`.
- iOS: `API_BASE_URL` in `app/iosApp/Configuration/Config.xcconfig` (write
  `https:/$()/…`, since `//` starts a comment there).

Debug builds keep using the local dev server (`10.0.2.2:8080` on the Android
emulator, `localhost:8080` on the iOS simulator).

## The database

- **Data** lives in the `db-data` volume and survives updates, restarts and
  rebuilds. Deleting the project together with its volumes (or
  `docker compose down -v`) deletes every recipe. Off-site backups are RC-102.
- **Postgres updates.** The weekly task pulls minor updates of `postgres:18`
  (bug and security fixes). A new major version (19, …) can't read version 18's
  files, so changing the tag needs a dump and restore; don't just edit it.

## Troubleshooting

- **`server` keeps restarting with "Set the DATABASE_URL environment
  variable":** the NAS still has the old `docker-compose.yml`; see "Adding the
  database to an existing project".
- **`server` logs "password authentication failed":** `POSTGRES_PASSWORD` in
  `.env` changed after the database was created. Put the original back.

- **`cloudflared` exits right away:** the token in `.env` is missing or wrong.
  The project won't start at all without `TUNNEL_TOKEN`.
- **Tunnel healthy but the hostname returns 502:** the published application's
  service must be `http://server:8080`, not `localhost`.
- **Logs:** Container Manager → Container → select one → **Log**. Set
  `LOG_LEVEL=DEBUG` in `.env` and rebuild the project for more detail.
