# Recipe Catalog

Kotlin Multiplatform portfolio app: an Android and iOS client (shared Compose Multiplatform UI) that lists recipes served by a Ktor backend. Kotlin everywhere, including the server.

The MVP (Jira epic RC-1) is done: the server returns 3 recipes, first stored as text blobs (since RC-23 structured, with the original text kept in `legacy_body`), and both apps show them in a list and a detail screen. Current work is epic RC-12 (structured recipes); recipes are stored in PostgreSQL. Structured recipes, add/edit, login, theming, UI localization and recipe translations are planned epics (RC-12 to RC-17); don't build them early, but don't block them either (see Conventions).

## Modules

| Gradle path | What it is |
| --- | --- |
| `:core` | KMP library shared by the app **and** the server (targets: Android, iOS, JVM). Put the API models (`Recipe`, DTOs) here. |
| `:app:shared` | KMP library with the shared Compose UI, ViewModels and app logic. Depends on `:core`. Builds the `Shared` iOS framework. |
| `:app:androidApp` | Android application entry point (`MainActivity`). Depends on `:app:shared`. |
| `app/iosApp` | Xcode project, iOS entry point (not a Gradle module). Embeds the `Shared` framework. |
| `:server` | Ktor server on Netty (JVM). Depends on `:core`. Entry point `ApplicationKt.main`, port 8080. Stores recipes in PostgreSQL through `RecipeRepository` (Exposed, HikariCP); Flyway migrations in `server/src/main/resources/db/migration` (SQL) and the `data.migration` package (Kotlin, for logic worth unit testing, like RC-23's text parser) run on startup. Packaged by `server/Dockerfile`; `.github/workflows/server-image.yml` publishes `ghcr.io/rayzordragon/recipe-catalog-server` from `main`. |
| `:architecture-test` | JVM test-only module. `ArchitectureTest` (Konsist) reads the whole repo's source and checks the rules in `docs/architecture.md`. |

Package root for all modules: `io.github.rayzordragon.recipecatalog`.

## Commands

```bash
docker compose -f deploy/dev/docker-compose.yml up -d   # local Postgres for :server:run (127.0.0.1:5432, no password)
deploy/dev/auth-emulator.sh                    # Firebase Auth Emulator with the test accounts (127.0.0.1:9099; RC-122)
./gradlew :server:run                          # start the server on http://localhost:8080
./gradlew :server:test                         # server tests (Postgres tests use Testcontainers, so Docker must be running)
./gradlew :architecture-test:test             # architecture rules (docs/architecture.md)
./gradlew :server:buildFatJar && docker build -t recipe-catalog-server server   # server Docker image
./gradlew :app:androidApp:assembleDebug        # build the Android debug APK
./gradlew :app:shared:testAndroidHostTest      # shared tests on the JVM (Android host)
./gradlew :app:shared:iosSimulatorArm64Test    # shared tests on the iOS simulator
./gradlew :app:shared:linkDebugFrameworkIosSimulatorArm64   # compile the iOS framework
maestro test app/maestro                       # end-to-end flows on a running emulator (iOS: add -e APP_ID=io.github.rayzordragon.recipecatalog.RecipeCatalog); needs the server and the Auth Emulator running
```

In Android Studio, the run dropdown has `app.androidApp`, `app.iosApp` and `server` (shared config in `.run/server.run.xml`).

## Architecture

Follow [docs/architecture.md](docs/architecture.md) (seven ADRs). To break a rule, change its ADR first, in its own PR. In short:

- **Compose first.** Go native only for a stated reason, at the lowest tier: platform service interface (no view) → native component via `expect` composable / Swift `NativeViewFactory` → native screen on a shared ViewModel. Never a second, native navigation stack.
- **ViewModels and UiState use no UI types** (no Compose UI/foundation/material, no resource lookups); screens turn state into UI.
- **Native views** get text from the shared Compose resources and colours/type from the shared theme, as parameters; logic stays in shared Kotlin.
- **Layers:** stateless `XScreen` ← `XRoute` (gets the ViewModel) → ViewModel → optional use case (only for shared or complex logic) → repository interface. Nothing above the repository knows about Ktor or HTTP.
- **One `StateFlow<XUiState>` per screen.** Events are public functions; one-off effects (navigate after save, snackbar) are fields in UiState, not Channels.
- **Errors:** the data layer maps failures to a sealed `DataError`; always rethrow `CancellationException`.
- **Packages in `:app:shared`:** `data`, `designsystem`, `platform`, `navigation`, and one package per feature (`recipes`, …). Features never import each other; only the app root and `navigation/` know every feature.
- **`:core`** holds the API models and pure logic shared with the server (e.g. validation); no Compose, Ktor, database or platform code.
- **Server:** routes (HTTP only) → service (only when there's logic) → repository.
- **DI:** constructor injection only; classes never call `get()`/`inject()`. Koin (runtime DSL, one module per package, `AppModulesTest` runs `verify()`) is started by `App`; the server wires by hand in `main`. Swift never touches Koin.
- **Navigation:** Navigation 3 (`navigation/AppNavigation.kt`). Each feature declares `@Serializable` keys that carry ids, not objects, plus its entries and `XRoute` composables; one back stack owned by the app root; features raise callbacks instead of pushing other features' keys. Register new keys in the feature's `…NavKeys()` so the back stack survives process death on iOS.
- **Planned pieces** (feature modules, RC-114) arrive with the ticket that first needs them; don't add them early.
- `./gradlew :architecture-test:test` checks the rules it can read from imports; CI runs it.

## Testing

Follow ADR 6 and ADR 7 in [docs/architecture.md](docs/architecture.md#adr-6-testing). In short:

- **Names:** `subject_situation_expectedResult`, three lowerCamelCase parts, e.g. `formatText_noTextProvided_returnsEmptyString`. The subject is the function, event or endpoint; the class name says which class. No backticked names.
- **Body:** arrange, act, assert as three blocks separated by blank lines, with one action.
- **Fakes, not mocks:** hand-written `FakeX` classes implementing our interfaces; no MockK, Mockito, Mokkery or Mockative. Ktor's `MockEngine` and `testApplication` are fine.
- **Where:** shared code (`:core`, ViewModels, use cases, the app data layer) is tested in `commonTest` so it runs on iOS too; server routes with `testApplication`; server repositories against Testcontainers Postgres.
- Every ViewModel, repository and route has tests. `./gradlew :architecture-test:test` checks names and mocking imports.
- **Screens (ADR 7):** every screen has Compose UI tests in `app/shared/src/commonTest`. They extend `ScreenTest` (Robolectric on Android, nothing on iOS), use `runComposeUiTest`, pass a UiState to the stateless `XScreen` and check what's shown and which callback fires. Find nodes by resource text (`getString(Res.string.…)`) or content description; `testTag` only when text won't do. They run in `testAndroidHostTest` and `iosSimulatorArm64Test`.
- **End-to-end (ADR 7):** Maestro flows in `app/maestro/`, one per user journey, named like tests. The `End-to-end` workflow runs them nightly, on demand, and on PRs that touch them; it isn't a required check. Flows that need a signed-in user sign in with an Auth Emulator test account (`subflows/signInAsTestCook.yaml`) and sign out at the end, since iOS keeps the session through `clearState`. A new journey (add/edit, sign in) adds a flow. Steps shared by flows, or that differ by platform, go in `app/maestro/subflows/` (run with `runFlow`; `maestro test app/maestro` doesn't run them on their own). Data a flow needs beyond the seeded recipes goes in `app/maestro/fixtures/*.sql`, which the workflow loads after the server starts (`.github/scripts/load-e2e-fixtures.sh`); never load it into the NAS. A flow's first wait after launch allows 60 s, since CI's macOS runners can be slow. Just before the flows the workflow asks the server for `/recipes` once (`.github/scripts/warm-up-server.sh`), so the app's first request isn't also the server's first; the app has a 15 s request timeout and doesn't retry on its own. The server logs each request with its time (not `/health`), which `server.log` in the run's artifacts shows.

## Environment

- iOS builds need full Xcode selected: `xcode-select -p` must print `/Applications/Xcode.app/Contents/Developer`. If it points at `CommandLineTools`, Kotlin/Native fails with "Failed to build cache for … .klib".
- The Gradle daemon runs on JDK 21 (`gradle/gradle-daemon-jvm.properties`); compiled code targets JVM 11.
- The first build of a task downloads a lot; iOS framework links take about a minute.

## Conventions

- **Jira project RC.** Every change belongs to a ticket. Branch names: `RC-<n>-short-description`. Commit subjects start with the key: `RC-<n> Add …`.
- **Never commit to `main` directly.** Work on a branch, push, open a PR, and let the user review and merge.
- **Ticket labels and order:** `needs-external` marks tickets that need an outside account, service, key or hosting change (developer accounts, Firebase, APNs/FCM, email, an AI API, app stores, the NAS, a domain). `needs-human` marks tickets that need a person's design, language skills or decision. Order comes from priority and the "blocks" links between tickets. Label new tickets that fit either description.
- **`/next-ticket`** (`.claude/skills/next-ticket/`) builds the next ticket: it finishes a merged ticket, picks the highest-priority unlabelled To Do ticket whose blockers are Done, builds it, opens a PR and stops. It handles one ticket at a time and never merges. `/next-ticket RC-<n>` builds a given ticket.
- `.claude/settings.json` makes Claude Code ask before every `git push` and blocks force pushes, `git reset --hard` and `gh pr merge`. Merging is always the user's call.
- Dependabot opens weekly update PRs (`deps: …`) for Gradle and GitHub Actions. They're the one exception to the `RC-<n>` naming; review them like any other PR once CI passes.
- All user-facing strings go in Compose resources (`app/shared/src/commonMain/composeResources/values/strings.xml`, English, the fallback) and are read with `stringResource` / `pluralStringResource`. No hard-coded text in composables and no joining resource text with `+`; pass values as format arguments. Placeholders are numbered (`%1$s`), and counts with words use `<plurals>`. Translations go in `values-<lang>/strings.xml` and must match English names and placeholders; a missing string falls back to English and CI lists it on the run's summary. `LocalizationTest` checks all of this; text no user sees (a test tag) can end its line with `// not translated: <reason>`.
- Users never see or type language codes (RC-108). Recipes store BCP 47 tags, but the app shows names from the platform's locale data through `platform/LanguageNames` (Android `Locale`, iOS `NSLocale`, passed to `App(…, languageNames)`); `LanguageLabel` gives a language's own name and its name in the app language ("Español / Spanish"). Pick a language with `designsystem/LanguageField`. The languages offered are `RECIPE_LANGUAGES` in `:core`; add one there.
- The app's own language (RC-66) is chosen apart from the phone's: in the phone's settings on iOS and Android 13+, which Settings → Language opens, and with a picker in the app on older Android, where `MainActivity.attachBaseContext` applies it. It goes through `platform/AppLanguage`. The setting stays hidden while the app has one language. Adding a language means a `composeResources/values-<lang>/` folder plus the same tag in `APP_LANGUAGES`, Android's `res/xml/locales_config.xml` and iOS's `CFBundleLocalizations`; `LocalizationTest` fails when they differ. A ViewModel outlives the change on Android, so one that keeps language names in its state has `refreshLanguageNames()`, called by its Route.
- App settings (RC-57, e.g. System/Light/Dark) are kept on the device, not synced, with DataStore Preferences behind `data/SettingsRepository`; each platform passes the file's path to `App(…, settingsPath)`. Unsaved recipe-form drafts (RC-53) share that file through `data/DraftRepository`, kept per signed-in user by `AuthUser.id` and never synced. The app root reads the theme choice and passes it to `RecipeCatalogTheme`; `designsystem/SystemBarsAppearance` makes the status bar (and on iOS, system sheets) match.
- Wrap UI in `RecipeCatalogTheme` (`designsystem/`). Screens use `MaterialTheme.colorScheme`, `.typography`, `.shapes` and `.spacing`, never hard-coded colors, `dp` or `sp` numbers, fonts or text styles; those are written only in `designsystem/`, and `ArchitectureTest` fails the build otherwise (Swift, Android `<color>` resources and iOS color sets included). The one exception is the launch screen's background (ADR 1), which the system draws before shared code runs: a copy of the theme's `background` in Android's `launch_colors.xml` and iOS's `LaunchBackground` color set. `LaunchBackgroundTest` fails when they differ from the theme. The light and dark schemes and the type scale (RC-58, in the phone's own font) are Material 3's baseline until brand colors and fonts are chosen. Both schemes meet WCAG AA contrast (RC-59: 4.5:1 text, 3:1 icons and outlines), which `designsystem/ColorContrastTest` checks for every text-on-surface pair; new colors must pass it. Never show meaning by color alone: an error, warning or label also says it in text or with a described icon. Text sizes are in `sp` so they follow the phone's text size; every screen's tests include one at 200% that calls `assertNoTextCutOff()` (`commonTest/LargeText.kt`), and new screens are also looked at on a device at 200% (Android font scale 2.0, iOS Dynamic Type `accessibility-large`).
- The app icon (Android adaptive, themed and legacy icons; iOS light, dark and tinted) is generated from one drawing in `design/app-icon/`; change it there and follow its README, never by editing the generated files. The launch screens (RC-61) show it on the theme's background: Android 12+ with the system splash screen (`values-v31/themes.xml`), older Android with `drawable/launch_screen.xml`, iOS with `UILaunchScreen` in `Info.plist`. On Android 12+ it follows the theme chosen in the app; elsewhere, the phone's setting.
- Server config comes from environment variables (`DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `PORT`, `LOG_LEVEL`, `CLIENT_IP_HEADER`, `FIREBASE_PROJECT_ID`, `FIREBASE_AUTH_EMULATOR_HOST`), never NAS- or host-specific values or credentials in code. The server must stay stateless so the same Docker image runs on the Synology NAS (MVP) and Google Cloud Run (later).
- The server address is passed to `App(apiBaseUrl)` by each platform per build type: Android via `BuildConfig.API_BASE_URL` (release value from `recipeCatalog.releaseApiBaseUrl` in `gradle.properties`), iOS via the `ApiBaseUrl` Info.plist key set from `API_BASE_URL` in `Config.xcconfig`. Keep the two release values in step.
- The NAS deployment (Container Manager project with Postgres, Cloudflare Tunnel, update task, nightly `backup-db.sh` dump copied off site by Hyper Backup, `restore-check.sh` for restore tests) lives in `deploy/nas/`. Scripts there are POSIX `sh` run by DSM as root, and must keep working there. Its `.env` holds the tunnel token and the database password and is git-ignored.
- Schema changes are new Flyway migrations (`V<n>__description.sql`); never edit one that has been merged, since the NAS database has already run it. Postgres is pinned to major version 18 in the NAS compose file, the dev compose file and the tests; keep them in step.
- The Docker CLI is at `~/.docker/bin`; add it to `PATH` before running Docker or the server tests from a shell.
- The Android emulator reaches the host machine at `10.0.2.2`; the iOS simulator uses `localhost`. On Android 17+ that address needs the `ACCESS_LOCAL_NETWORK` runtime permission: debug builds declare it and `MainActivity` asks for it on first launch, so tap Allow. Release builds don't declare it.
- Sign-in (RC-33) uses Firebase Auth through each platform's own SDKs behind `platform/AuthService` (ADR 1, tier 1): Kotlin in `app/shared/src/androidMain/.../platform/`, Swift in `app/iosApp/iosApp/Platform/`. Firebase's `google-services.json` and `GoogleService-Info.plist` are git-ignored and needed to build; `docs/sign-in-setup.md` says how to get them, and `.github/scripts/write-firebase-config.sh` copies in placeholders (what CI uses unless the secrets are set).
- The server (RC-35) checks Firebase ID tokens itself (Ktor JWT against Google's public keys, issuer and audience from `FIREBASE_PROJECT_ID`); no Firebase Admin SDK or service account. Reads are public; every route that changes data goes inside `requireSignIn { }` (`FirebaseAuth.kt`), gets the user from `call.firebaseUser`, and counts against the per-user write limit. Tests sign tokens with `FakeFirebaseKeys`.
- Test sign-in (RC-122): a debug build launched with the `authEmulator` flag (Android intent extra, iOS launch argument, Maestro `launchApp: arguments: { authEmulator: true }`) signs in to the local Firebase Auth Emulator (`deploy/dev/auth-emulator.sh`, Firebase CLI pinned in `deploy/dev/firebase/`) and the Account screen offers its seeded accounts, Test cook 1 and 2 (user ids `test-cook-1`, `test-cook-2`; `platform/TestAccount.kt` and `deploy/dev/firebase/seed` must match). The server accepts the emulator's unsigned tokens only when `FIREBASE_AUTH_EMULATOR_HOST` is set, which must never happen on the NAS or Cloud Run; the emulator and server must share `FIREBASE_PROJECT_ID` (`demo-recipe-catalog` in CI). The switch lives only in `app/androidApp/src/debug/` and the `#if DEBUG` file `Platform/AuthEmulator.swift`; `ArchitectureTest` checks this. Use the test accounts, not a person's sign-in, for device checks and flows that need a signed-in user.
- Recipes have an owner (RC-36): `owner_id` is set from `ownerId` the first time `RecipeRepository.save` adds a recipe and never changed after. `POST /recipes` (RC-45) gives each new recipe a random UUID id, whatever id the app sent, makes the signed-in user its owner, and rejects ingredient links that loop back to the recipe (`findLinkLoop`). The app sends writes with the Firebase ID token from `AuthService.idToken()`; `RecipeRepository.changes` tells screens to reload after one. Routes that change or delete a recipe call `call.requireOwner(recipes, id)` first (404 if missing, 403 if someone else's or unowned). Recipes from before sign-in have no owner and can't be changed through the API. Owner ids never leave the server: `GET /recipes/{id}` sets `canEdit` when the request's token belongs to the owner (`optionalFirebaseUser`, which never fails a read over a bad token), and the app shows Edit only then (RC-46). `PUT /recipes/{id}` (RC-46) replaces a recipe and must send the `version` it started from; each save adds 1, and a stale version gets 409 with the stored recipe, which the form offers to load or save over. The recipe form (`RecipeFormScreen`/`RecipeFormViewModel`) serves both new recipes and edits, and an edit keeps the fields the form doesn't show. The iOS project's Swift packages (Firebase, GoogleSignIn) are pinned in `project.xcworkspace/xcshareddata/swiftpm/Package.resolved`. If Xcode is open while you edit `project.pbxproj` from outside, it may write its own copy back; check the edit stuck.
- Never commit secrets, keystores or `local.properties`.
