# Recipe Catalog

Kotlin Multiplatform portfolio app: an Android and iOS client (shared Compose Multiplatform UI) that lists recipes served by a Ktor backend. Kotlin everywhere, including the server.

The MVP (Jira epic RC-1) is done: the server returns 3 recipes, each a single text blob, and both apps show them in a list and a detail screen. Current work is epic RC-12 (structured recipes); recipes are stored in PostgreSQL. Structured recipes, add/edit, login, theming, UI localization and recipe translations are planned epics (RC-12 to RC-17); don't build them early, but don't block them either (see Conventions).

## Modules

| Gradle path | What it is |
| --- | --- |
| `:core` | KMP library shared by the app **and** the server (targets: Android, iOS, JVM). Put the API models (`Recipe`, DTOs) here. |
| `:app:shared` | KMP library with the shared Compose UI, ViewModels and app logic. Depends on `:core`. Builds the `Shared` iOS framework. |
| `:app:androidApp` | Android application entry point (`MainActivity`). Depends on `:app:shared`. |
| `app/iosApp` | Xcode project, iOS entry point (not a Gradle module). Embeds the `Shared` framework. |
| `:server` | Ktor server on Netty (JVM). Depends on `:core`. Entry point `ApplicationKt.main`, port 8080. Stores recipes in PostgreSQL through `RecipeRepository` (Exposed, HikariCP); Flyway migrations in `server/src/main/resources/db/migration` run on startup. Packaged by `server/Dockerfile`; `.github/workflows/server-image.yml` publishes `ghcr.io/rayzordragon/recipe-catalog-server` from `main`. |

Package root for all modules: `io.github.rayzordragon.recipecatalog`.

## Commands

```bash
docker compose -f deploy/dev/docker-compose.yml up -d   # local Postgres for :server:run (127.0.0.1:5432, no password)
./gradlew :server:run                          # start the server on http://localhost:8080
./gradlew :server:test                         # server tests (Postgres tests use Testcontainers, so Docker must be running)
./gradlew :server:buildFatJar && docker build -t recipe-catalog-server server   # server Docker image
./gradlew :app:androidApp:assembleDebug        # build the Android debug APK
./gradlew :app:shared:testAndroidHostTest      # shared tests on the JVM (Android host)
./gradlew :app:shared:iosSimulatorArm64Test    # shared tests on the iOS simulator
./gradlew :app:shared:linkDebugFrameworkIosSimulatorArm64   # compile the iOS framework
```

In Android Studio, the run dropdown has `app.androidApp`, `app.iosApp` and `server` (shared config in `.run/server.run.xml`).

## Environment

- iOS builds need full Xcode selected: `xcode-select -p` must print `/Applications/Xcode.app/Contents/Developer`. If it points at `CommandLineTools`, Kotlin/Native fails with "Failed to build cache for … .klib".
- The Gradle daemon runs on JDK 21 (`gradle/gradle-daemon-jvm.properties`); compiled code targets JVM 11.
- The first build of a task downloads a lot; iOS framework links take about a minute.

## Conventions

- **Jira project RC.** Every change belongs to a ticket. Branch names: `RC-<n>-short-description`. Commit subjects start with the key: `RC-<n> Add …`.
- **Never commit to `main` directly.** Work on a branch, push, open a PR, and let the user review and merge.
- `.claude/settings.json` makes Claude Code ask before every `git push` and blocks force pushes, `git reset --hard` and `gh pr merge`. Merging is always the user's call.
- Dependabot opens weekly update PRs (`deps: …`) for Gradle and GitHub Actions. They're the one exception to the `RC-<n>` naming; review them like any other PR once CI passes.
- All user-facing strings go in Compose resources (`app/shared/src/commonMain/composeResources/values/strings.xml`) and are read with `stringResource(Res.string.…)`. No hard-coded UI text; localization is planned.
- Use `MaterialTheme` colors and typography, not hard-coded values; theming is planned.
- Server config comes from environment variables (`DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `PORT`, `LOG_LEVEL`), never NAS- or host-specific values or credentials in code. The server must stay stateless so the same Docker image runs on the Synology NAS (MVP) and Google Cloud Run (later).
- The server address is passed to `App(apiBaseUrl)` by each platform per build type: Android via `BuildConfig.API_BASE_URL` (release value from `recipeCatalog.releaseApiBaseUrl` in `gradle.properties`), iOS via the `ApiBaseUrl` Info.plist key set from `API_BASE_URL` in `Config.xcconfig`. Keep the two release values in step.
- The NAS deployment (Container Manager project with Postgres, Cloudflare Tunnel, update task, nightly `backup-db.sh` dump copied off site by Hyper Backup, `restore-check.sh` for restore tests) lives in `deploy/nas/`. Scripts there are POSIX `sh` run by DSM as root, and must keep working there. Its `.env` holds the tunnel token and the database password and is git-ignored.
- Schema changes are new Flyway migrations (`V<n>__description.sql`); never edit one that has been merged, since the NAS database has already run it. Postgres is pinned to major version 18 in the NAS compose file, the dev compose file and the tests; keep them in step.
- The Docker CLI is at `~/.docker/bin`; add it to `PATH` before running Docker or the server tests from a shell.
- The Android emulator reaches the host machine at `10.0.2.2`; the iOS simulator uses `localhost`. On Android 17+ that address needs the `ACCESS_LOCAL_NETWORK` runtime permission: debug builds declare it and `MainActivity` asks for it on first launch, so tap Allow. Release builds don't declare it.
- Never commit secrets, keystores or `local.properties`.
