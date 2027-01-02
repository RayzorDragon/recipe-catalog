# Recipe Catalog

[![CI](https://github.com/RayzorDragon/recipe-catalog/actions/workflows/ci.yml/badge.svg)](https://github.com/RayzorDragon/recipe-catalog/actions/workflows/ci.yml)

A recipe catalog app for **Android and iOS**, built with **Kotlin Multiplatform** and **Compose Multiplatform**, backed by a **Ktor** server. The client UI, the API models and the backend are all written in Kotlin, and the models are shared between the app and the server.

> **Status:** early development. The first milestone is an MVP that lists recipes fetched from the server.

## Tech stack

| Area | Technology |
| --- | --- |
| Shared UI | Compose Multiplatform, Material 3 |
| Platforms | Android, iOS (shared UI), JVM server |
| Backend | Ktor (Netty) |
| Notifications | Firebase Cloud Messaging, which delivers to iPhones through APNs; emails through Resend |
| Recipe translation | Claude API, through its Java SDK (in progress) |
| Sign-in | Firebase Authentication with Sign in with Apple and Google (native SDKs per platform) |
| Build | Gradle with Kotlin DSL and a version catalog |
| CI | GitHub Actions: tests and Android build on Linux, iOS tests on macOS |
| Project tracking | Jira (Kanban), one ticket per branch and PR |

## Architecture

```mermaid
flowchart LR
    android["app/androidApp<br/>Android entry point"] --> shared
    ios["app/iosApp<br/>iOS entry point (Xcode)"] --> shared
    shared["app/shared<br/>App root + navigation"] --> features["app/feature/…<br/>recipes, account, settings"]
    features --> layers["app/data, app/designsystem, app/platform<br/>shared layers"]
    layers --> core
    server["server<br/>Ktor backend"] --> core
    core["core<br/>Shared models"]
    layers -. "HTTP / JSON" .-> server
```

| Module | Purpose |
| --- | --- |
| [`core`](./core/src/commonMain/kotlin) | Code shared by the app and the server, such as the API models. Compiles for Android, iOS and the JVM. |
| [`app/shared`](./app/shared/src) | Puts the shared app together for Android and iOS: the app root, navigation and the one iOS framework. |
| [`app/feature`](./app/feature) | One module per feature (`recipes`, `account`, `settings`): Compose screens, ViewModels and strings. |
| [`app/data`](./app/data/src), [`app/designsystem`](./app/designsystem/src), [`app/platform`](./app/platform/src) | What features share: repositories and the HTTP client, the theme and components, and platform services. |
| [`app/testing`](./app/testing/src) | Fakes and screen-test helpers for the modules' tests. |
| [`build-logic`](./build-logic/src/main/kotlin) | Gradle convention plugins with the build settings the app modules share. |
| [`app/androidApp`](./app/androidApp) | Android application entry point. |
| [`app/iosApp`](./app/iosApp) | Xcode project and iOS entry point that hosts the shared UI. |
| [`server`](./server/src/main/kotlin) | Ktor server that serves the recipe API. |
| [`tools/translations`](./tools/translations/src/main/kotlin) | Developer tool that drafts the app's translations by machine and lets friends review them in a spreadsheet ([how](./translations/README.md)). |
| [`architecture-test`](./architecture-test) | Architecture tests ([Konsist](https://docs.konsist.lemonappdev.com/)) that check the source against the rules below. |

The design rules (how to handle platform-specific views, layering, modules, dependency injection and navigation) are written up as decision records in [`docs/architecture.md`](./docs/architecture.md).

## Getting started

**Requirements:** macOS with Xcode (for iOS), Android Studio with the Kotlin Multiplatform plugin, and JDK 17 or newer. Gradle provisions the JDK it runs on.

For iOS builds, make sure full Xcode is the active developer directory:

```bash
sudo xcode-select -s /Applications/Xcode.app/Contents/Developer
```

Sign-in uses Firebase, whose config files (`google-services.json`, `GoogleService-Info.plist`) are kept out of git, and the apps don't build without them. Get the real ones as described in [docs/sign-in-setup.md](./docs/sign-in-setup.md), or copy in placeholders (everything works except signing in):

```bash
.github/scripts/write-firebase-config.sh
```

### Run it

In Android Studio, pick a configuration from the run dropdown and press ▶:

- **app.androidApp:** the Android app on an emulator or device
- **app.iosApp:** the iOS app on a simulator
- **server:** the backend on <http://localhost:8080>

The server stores recipes in PostgreSQL. Start a local one in Docker first; it listens on `127.0.0.1:5432` only, and the server creates its tables and the sample recipes on first start:

```bash
docker compose -f deploy/dev/docker-compose.yml up -d
```

Or from the command line:

```bash
./gradlew :server:run                     # start the server
./gradlew :app:androidApp:assembleDebug   # build the Android APK
```

To run the iOS app outside Android Studio, open [`app/iosApp`](./app/iosApp) in Xcode.

### Run the server in Docker

The server ships as a Docker image for amd64 and arm64, published to [GitHub Container Registry](https://github.com/RayzorDragon/recipe-catalog/pkgs/container/recipe-catalog-server) on every merge to `main`.

It reads its config from the environment and keeps no state of its own:

| Variable | Meaning |
| --- | --- |
| `DATABASE_URL` | PostgreSQL JDBC URL, e.g. `jdbc:postgresql://db:5432/recipe_catalog` (required) |
| `DATABASE_USER` | Database user (required) |
| `DATABASE_PASSWORD` | Database password (optional for databases that trust local connections) |
| `PORT` | Port to listen on (default 8080) |
| `LOG_LEVEL` | Log level (default `INFO`) |
| `FIREBASE_PROJECT_ID` | Firebase project whose sign-in tokens are accepted on routes that change data (default: none, so those routes answer 401; reads always work) |
| `FCM_CREDENTIALS` | Key file of the account that sends notifications, or `default` for the account the server runs as (default: none, so no notifications; see [docs/push-notifications-setup.md](docs/push-notifications-setup.md)) |
| `RESEND_API_KEY`, `EMAIL_FROM`, `PUBLIC_URL` | Resend key, sender and the server's public address, for notifications by email (default: none, so no emails; all three are needed, see [docs/email-setup.md](docs/email-setup.md)) |
| `ANTHROPIC_API_KEY` | Claude API key for translating recipes when a reader asks (default: none, so no new translations; each one costs a little, see [docs/recipe-translations.md](docs/recipe-translations.md)) |
| `AI_MONTHLY_LIMIT_USD` | What translating may cost in a month, in US dollars, before new translations pause (default: `5`) |
| `ALERT_EMAIL` | Where the server's owner is told that this limit was reached (default: none; needs the email variables above) |
| `CLIENT_IP_HEADER` | Header the proxy in front puts the client's address in, e.g. `CF-Connecting-IP`; rate limits count per address (default: none, use the connection's address). Set it only when that proxy is the only way in |

To build it locally:

```bash
./gradlew :server:buildFatJar
docker build -t recipe-catalog-server server
```

### Deployment

For the MVP the server runs on a Synology NAS, reachable only through a Cloudflare Tunnel, next to its PostgreSQL database: no open ports, no mounted folders, and a Docker network with no route out. The NAS pulls new images from GHCR on a schedule. The database is dumped nightly and copied off site, encrypted, by Synology Hyper Backup. Setup steps, including backups and the quarterly restore test, are in [`deploy/nas/README.md`](./deploy/nas/README.md). Because the server is stateless and configured by environment variables, the same image can move to Google Cloud Run later.

Everything public goes over HTTPS: Cloudflare and the server both turn plain HTTP away, and release builds of the apps can't send it. CI scans every commit for secrets with [gitleaks](https://github.com/gitleaks/gitleaks); keys and passwords come from environment variables and git-ignored files.

Debug builds of the apps talk to the local dev server. Release builds use the public address set in `gradle.properties` (Android) and `app/iosApp/Configuration/Config.xcconfig` (iOS).

### Run the tests

```bash
./gradlew :server:test                         # server (needs Docker for its Postgres tests)
./gradlew :architecture-test:test             # architecture rules
./gradlew testAndroidHostTest                  # shared code on the JVM, every module
./gradlew iosSimulatorArm64Test                # shared code on the iOS simulator, every module
```

The shared tests include Compose UI tests of every screen ([ADR 7](docs/architecture.md#adr-7-ui-testing)).

### End-to-end tests

[Maestro](https://maestro.mobile.dev) flows in `app/maestro/` drive the installed debug apps against the local server. GitHub Actions runs them nightly on an Android emulator and an iOS simulator (`.github/workflows/e2e.yml`). To run them locally, install the [Maestro CLI](https://github.com/mobile-dev-inc/maestro#installing-maestro), then:

1. Start Postgres (see [Run it](#run-it)) and the Firebase Auth Emulator, whose test accounts the flows sign in with (see [docs/sign-in-setup.md](docs/sign-in-setup.md#8-test-accounts-auth-emulator)):

   ```bash
   deploy/dev/auth-emulator.sh
   ```

2. Start the server so it accepts the emulator's test accounts:

   ```bash
   FIREBASE_PROJECT_ID=demo-recipe-catalog FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 ./gradlew :server:run
   ```

3. Load the flows' test data (only into a local database): a pie crust and an apple pie that links to it, a recipe owned by a test account, a fruit tart with allergens and a dietary label, a roast chicken with related recipes, a quiche whose crust stays on an older version, a rice pudding to copy, and a lemon curd that its cook is removing:

   ```bash
   for f in app/maestro/fixtures/*.sql; do docker exec -i recipe-catalog-dev-db-1 psql -U recipe_catalog -d recipe_catalog < "$f"; done
   ```

4. Start an Android emulator or iOS simulator and install the debug app on it (run `app.androidApp` or `app.iosApp` from Android Studio).
5. Run the flows:

```bash
maestro test app/maestro                                                              # Android
maestro test -e APP_ID=io.github.rayzordragon.recipecatalog.RecipeCatalog app/maestro  # iOS
```

With both an emulator and a simulator running, pick one with `maestro --device <id> test …`.

## Roadmap

- [x] **MVP:** the server serves 3 recipes, and both apps list them with a detail screen
- [x] CI on every pull request (GitHub Actions)
- [x] Server packaged as a Docker image and self-hosted behind a Cloudflare Tunnel
- [ ] Structured recipes (ingredients, steps, servings) backed by Postgres
- [ ] Adding and editing recipes, with sign-in
- [ ] Custom theme and dark mode
- [ ] Localized UI, plus recipes available in multiple languages

## How this project is built

Work is planned as Jira tickets; each ticket gets its own branch (`RC-<n>-…`) and pull request, and commit messages start with the ticket key. [GitHub Actions](./.github/workflows/ci.yml) runs the tests and builds on every pull request and on `main`: the server, shared and Android checks on Linux, and the iOS tests and framework link on macOS.

This project is also practice in AI-assisted development with [Claude Code](https://www.anthropic.com/claude-code). [`CLAUDE.md`](./CLAUDE.md) gives Claude the project's build commands and conventions, and AI-assisted commits carry a `Co-Authored-By: Claude` trailer, so the history shows where AI helped.
