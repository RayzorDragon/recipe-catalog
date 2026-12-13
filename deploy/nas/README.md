# Deploy the server to a Synology NAS

The MVP server runs on a Synology NAS as a Container Manager project. A
Cloudflare Tunnel makes it reachable at `https://api.rayzordragon.com`, so the
router needs no port forwarding and the NAS never accepts inbound connections.

```text
App ──HTTPS──▶ Cloudflare ◀──outbound tunnel── cloudflared ──▶ server:8080
                                               (NAS, network "egress" + "internal")
```

Files in this folder:

| File | What it does |
| --- | --- |
| `docker-compose.yml` | The `server` (GHCR image) and `cloudflared` containers. |
| `.env.example` | Template for `.env`, which holds the tunnel token. `.env` is git-ignored. |
| `update.sh` | Pulls new images and restarts changed containers. Run weekly by DSM. |

## Isolation

- **No ports and no volumes.** Nothing on the NAS is mounted into either
  container, so they can't read personal shares, and nothing listens on the LAN.
- **Network.** The server is only on `internal`, a Docker network with no route
  out. `cloudflared` is on `internal` and `egress`, so it alone can reach Cloudflare.
- **Hardening.** Read-only root filesystems, all Linux capabilities dropped,
  `no-new-privileges`, memory limits, and a lower CPU priority than DSM's own
  services (Synology's kernel has no hard CPU caps or PID limits). The server
  image runs as an unprivileged user (uid 10001).
- **No CI on the NAS.** GitHub Actions publishes the image to GHCR; the NAS only
  pulls it. There's no self-hosted runner and no inbound deploy hook.

The server stays stateless and reads its config from environment variables, so
the same image can move to Google Cloud Run later without changes.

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
3. Create `.env` in the same folder from `.env.example` and set `TUNNEL_TOKEN`
   to the token from step 1. Keep this file off shared or synced folders.
   (File Station can't create text files; upload one made on your Mac, or use SSH.)
4. In **Container Manager → Project → Create**, set the path to that folder and
   choose **Use existing docker-compose.yml**. Skip the Web Station portal step.
5. Build. Both containers should start; `server` turns **healthy** after about
   20 seconds, then `cloudflared` connects.
6. In the Cloudflare dashboard the tunnel should show **Healthy**. Check from
   any machine:

   ```bash
   curl https://api.rayzordragon.com/health
   ```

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

## Troubleshooting

- **`cloudflared` exits right away:** the token in `.env` is missing or wrong.
  The project won't start at all without `TUNNEL_TOKEN`.
- **Tunnel healthy but the hostname returns 502:** the published application's
  service must be `http://server:8080`, not `localhost`.
- **Logs:** Container Manager → Container → select one → **Log**. Set
  `LOG_LEVEL=DEBUG` in `.env` and rebuild the project for more detail.
