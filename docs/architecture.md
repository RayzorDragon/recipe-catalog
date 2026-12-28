# Architecture

How the Recipe Catalog app and server are built, and why. Every change follows these rules; a change that needs to break one updates the ADR first, in its own pull request.

The rules that can be read from the source are checked by `ArchitectureTest` in the `:architecture-test` module (`./gradlew :architecture-test:test`), which CI runs on every pull request.

## Overview

```
Android (MainActivity)        iOS (iosApp, SwiftUI host)
        │  apiBaseUrl               │  apiBaseUrl, native view factory
        └──────────────┬────────────┘
                       ▼
:app:shared   App root ─ navigation ─ :app:feature:… (recipes, account, settings)
                                         │
              Route ─► Screen (stateless Compose)
                │
              ViewModel ── StateFlow<UiState> ──► Screen
                │  (use case, only when needed)
              Repository interface (:app:data) ─► Ktor client
                       │ HTTP + JSON (:core models)
                       ▼
:server       routes ─► (service, when needed) ─► repository ─► PostgreSQL
```

- `:core` is the contract between app and server: the serializable API models and pure logic both sides need.
- The `:app:…` modules hold the shared Compose UI, ViewModels and data layer for both apps, one per feature or shared layer (ADR 3). `:app:shared` puts them together and builds the one `Shared` iOS framework.
- The platform apps only start the shared app and pass in what differs per platform: the server address, and later native views and services (ADR 1).

| ADR | Decision |
| --- | --- |
| [1. Platform-specific views](#adr-1-platform-specific-views) | Compose first; four tiers when something must be native; ViewModels have no UI types |
| [2. Layering and presentation](#adr-2-layering-and-presentation) | Screen/Route → ViewModel → optional use case → repository; one `StateFlow<UiState>` per screen; typed `DataError` |
| [3. Modules and packages](#adr-3-modules-and-packages) | A Gradle module per feature and per shared layer, under one umbrella; features never depend on each other |
| [4. Dependency injection](#adr-4-dependency-injection) | Constructor injection always; Koin's runtime DSL with a `verify()` test, from the second ViewModel; manual wiring on the server |
| [5. Navigation](#adr-5-navigation) | Navigation 3 (Navigation Compose 2.10 as fallback); typed routes that carry ids; one back stack owned by the app root |
| [6. Testing](#adr-6-testing) | Names are `subject_situation_expectedResult`; arrange/act/assert; hand-written fakes, no mocking library; shared logic tested in `commonTest` |
| [7. UI testing](#adr-7-ui-testing) | Compose UI tests for every screen in `commonTest` (Robolectric on Android, simulator on iOS); a few Maestro end-to-end flows; no Cucumber or Appium |

Each ADR is marked **Accepted** with the date it was agreed. Parts marked *(planned)* describe code that arrives with the ticket that first needs it; until then the current code is correct as it is.

---

## ADR 1. Platform-specific views

**Status:** Accepted, 2026-12-15; launch screen color exception added 2026-12-22 (RC-61)

### Context

The UI is shared Compose Multiplatform code, but some things must be native to work or to feel right: system pickers and sheets, Sign in with Apple, maps, maybe a whole SwiftUI screen. Without a rule, each case would be solved differently, and UI types leaking into shared logic would make it impossible to move a screen to native later.

### Decision

**Compose is the default.** Something goes native only when Compose can't reasonably do it (camera, maps, Sign in with Apple), when users would notice and mind a non-native version (share sheet, photo picker), or for a measured accessibility, text input or performance problem. The ticket says which reason applies.

**Use the lowest tier that works:**

| Tier | What | How |
| --- | --- | --- |
| 0. Shared Compose | Everything by default | `commonMain` only. No `if (isIos)` branches in UI. |
| 1. Platform service | No view of its own: share sheet, photo/document picker, haptics, keychain, Credential Manager | An interface in `commonMain` (`interface ShareService`), implemented in `androidMain` and `iosMain` (Kotlin calling UIKit, or Swift), passed in by the platform entry point. |
| 2. Native component in a Compose screen | Sign in with Apple button, a map | `expect` composable in `commonMain`. Android `actual` in Compose or an Android View. iOS `actual` hosts a `UIViewController` from a `NativeViewFactory` interface that Swift implements (a `UIHostingController` around a SwiftUI view), using `UIKitViewController`. |
| 3. Native screen, shared ViewModel | A whole screen that must be SwiftUI | A navigation destination that wraps the SwiftUI screen in `UIKitViewController`. The SwiftUI view observes the shared ViewModel through a small hand-written wrapper in `iosMain` (`fun watch(onEach: (UiState) -> Unit): Closeable`). Rare. |

**ViewModels and their UiState use no UI types:** no Compose UI, foundation or material types (`Color`, `Painter`, `Modifier`, …) and no Compose resource lookups. Screens turn state into UI. This keeps every ViewModel usable from Compose, a wrapped UIKit view or SwiftUI. *Checked by `ArchitectureTest`.*

**Native views follow the shared conventions.** Their text comes from the shared Compose resources and their colours and type from the shared theme, passed in as parameters, so localization and theming have one source. They only display; logic stays in shared Kotlin and is tested in `commonTest`.

**One exception: the launch screen's background.** The system draws the launch screen before any of our code runs, so it can't take a color as a parameter. Each platform therefore keeps one copy of the theme's `background` color, light and dark, and nothing else: Android's `launch_background` in `app/androidApp/src/main/res/values/launch_colors.xml` and `values-night/launch_colors.xml`, and iOS's `LaunchBackground` color set in `Assets.xcassets`. The theme stays the source; a test fails when a copy differs from it. *`ArchitectureTest` checks that no other native color is defined.*

**Where the code lives:**

- `app/platform/src/commonMain/.../platform/`: service interfaces and `expect` composables
- `app/platform/src/androidMain/.../platform/` and `iosMain/.../platform/`: the `actual`s
- `app/iosApp/iosApp/Platform/`: Swift implementations of `NativeViewFactory` and services

There is never a second, native navigation stack (ADR 5).

### Alternatives considered

- **`expect`/`actual` only.** Works for UIKit, but Kotlin can't call SwiftUI, so SwiftUI components need the factory interface anyway.
- **SKIE or KMP-NativeCoroutines for Swift to observe flows.** Nicer Swift APIs, but both are tied to exact Kotlin versions and can delay Kotlin upgrades. In December 2026 no SKIE release for Kotlin 2.5 could be confirmed ([SKIE intro](https://skie.touchlab.co/intro), [kotlinlang Slack](https://slack-chats.kotlinlang.org/t/34424949/any-word-on-when-skie-will-add-support-for-kotlin-2-4-20-off)). Kotlin 2.5's Swift export is still Beta ([what's new in Kotlin 2.5](https://kotlinlang.org/docs/whatsnew25.html)) and may replace the wrapper later.
- **Fully native UI per platform.** Gives up the main benefit of Compose Multiplatform.

### Consequences

- Most roadmap items are Tier 1, not views: image picking (RC-50), sharing, Credential Manager.
- Compose 1.13 sizes embedded UIKit and SwiftUI views to their content without opt-in ([Compose 1.13](https://kotlinlang.org/docs/multiplatform/whats-new-compose-113.html)).
- The first Tier 2 or 3 view adds `NativeViewFactory` and a parameter to `MainViewController`, the same way `ApiBaseUrl` is passed today.

---

## ADR 2. Layering and presentation

**Status:** Accepted, 2026-12-15

### Context

The MVP has one screen with a ViewModel and a repository. Structured recipes, editing and login will add screens, error cases (offline vs. signed out) and logic shared between screens. We want one predictable shape without layers that only pass calls through.

### Decision

**App layers:**

```
Screen (stateless composable)  ◄── Route (gets the ViewModel, collects state)
          │ calls                        ▲ UiState
      ViewModel
          │
  [use case: only when needed]
          │
  Repository interface ─► implementations (Ktor today)
```

1. **Screen and Route.** `XScreen(uiState, onSomething, …)` is stateless and previewable. `XRoute` gets the ViewModel, collects its state with `collectAsStateWithLifecycle` and passes calls down.
2. **Use cases are optional.** Add one only when two or more ViewModels share logic or the logic deserves its own tests (scaling servings, converting units). Otherwise a ViewModel calls the repository directly.
3. **The repository is the boundary.** Nothing above it knows about Ktor, HTTP or a database. The app uses the `:core` models directly; if the API and the UI's needs diverge, the repository maps between them. A local cache, if ever added, goes behind it.
4. **Typed errors.** The data layer turns failures into one sealed `DataError` (`Network`, `NotFound`, `Unauthorized`, `TooManyRequests`, `Server`), thrown as a `DataException`, and a `runCatchingData { }` helper rethrows `CancellationException` in one place. ViewModels map `DataError` to UiState; screens pick the localized string. The app never retries on its own after an error; the user does, with a Retry button.

**Presentation:**

5. **One `StateFlow<XUiState>` per screen.** A sealed interface when states exclude each other (Loading / Success / Error); a data class when content and transient parts coexist (an edit form with fields, a saving flag and validation errors).
6. **Events are public functions** (`load()`, `onTitleChanged(…)`, `save()`), not a sealed `onEvent`. They're simpler and callable from Swift if a screen goes to Tier 3. State flows down, calls go up, and only the ViewModel changes its state.
7. **One-off effects are state.** "Navigate after save" or "show a snackbar" is a field in UiState (`savedRecipeId`); the Route reacts and calls `onSavedHandled()`. No `Channel` or `SharedFlow` effects, which lose events on rotation or in the background.
8. **ViewModels** have no UI types (ADR 1), launch work in `viewModelScope`, always rethrow `CancellationException`, and are tested in `commonTest` against a fake repository.

**Server:** `routes → service → repository`. Routes do HTTP only (parsing, status codes, auth). A service appears only for real logic (validation for add/edit, translation lookups); until then routes call `RecipeRepository` directly.

### Alternatives considered

- **Full Clean Architecture** (a use case for every call, separate domain models everywhere). More structure than the app needs; mostly pass-through code.
- **MVI with a sealed event type and a reducer.** Predictable, but more boilerplate, and sealed classes are awkward to use from Swift without SKIE (ADR 1).
- **`Channel`/`SharedFlow` for one-off effects.** Events can be lost when nothing is collecting; Google's guidance is to model them as state.

### Consequences

- `RecipeListViewModel` and `RecipeListScreen` already follow rules 5 to 8.
- The data layer may not use UI, ViewModel or feature code. *Checked by `ArchitectureTest`.*

---

## ADR 3. Modules and packages

**Status:** Accepted, 2026-12-15; rule 3 amended 2026-12-16 (RC-113); split into modules 2026-12-24 (RC-114)

### Context

Everything app-side was in one module, `:app:shared`, until a second feature existed. Feature modules give enforced boundaries and faster incremental builds but cost setup. One Kotlin/Native constraint shapes the choice: iOS should embed **one** Kotlin framework, since two frameworks each carry the Kotlin runtime and Swift sees their shared types as different types.

### Decision

1. **One Gradle module per feature and per shared layer** (since RC-114). Each holds one package, named like the module:

   ```
   app/
   ├── shared/         :app:shared            App.kt, navigation/: the only place that knows every feature;
   │                                         builds and exports the one iOS framework
   ├── feature/
   │   ├── recipes/    :app:feature:recipes   list, detail and form
   │   ├── account/    :app:feature:account   sign in and out
   │   └── settings/   :app:feature:settings  theme and app language
   ├── data/           :app:data              repositories, HTTP client, DataError
   ├── designsystem/   :app:designsystem      theme (the only place colors and sizes are written, except
   │                                         ADR 1's launch color) and shared components
   ├── platform/       :app:platform          Tier 1 services and Tier 2 expect composables (ADR 1)
   └── testing/        :app:testing           fakes and screen-test helpers, for tests only
   ```

   Each module owns its Compose resources and its Koin module (ADR 4). The settings they share are convention plugins in `build-logic/`: `recipecatalog.app-library`, `recipecatalog.app-compose` and `recipecatalog.app-feature`.

2. **Dependency rules.** Gradle enforces them, since code can't use a module its own doesn't depend on; `ArchitectureTest` checks the build files, so nobody can add a dependency that breaks them.

   | Module | May depend on |
   | --- | --- |
   | `:app:feature:…` | `:app:data`, `:app:designsystem`, `:app:platform`, `:core`; never another feature |
   | `:app:data`, `:app:designsystem` | `:app:platform`, `:core` |
   | `:app:platform` | `:core` |
   | `:app:shared` | all of them |
   | any module's tests | also `:app:testing` |

   Moving between features goes through navigation (ADR 5). `data` uses no UI. *Checked by `ArchitectureTest`.*
3. **A new feature is a new module** under `app/feature/`: a build file that applies `recipecatalog.app-feature`, a line in `settings.gradle.kts`, and its keys, entries and Koin module added in `:app:shared`. The iOS framework exports only `:app:platform`, whose types Swift uses by name; export another module only when Swift needs it. *History:* features were packages inside `:app:shared` until a second one existed (RC-113 chose that trigger; RC-114 did the split).
4. **`:core` is the contract.** It holds the serializable API models and pure logic both sides need, such as validation rules for add/edit, so app and server reject the same input. It never holds Compose, Ktor, database or platform code. *Checked by `ArchitectureTest`, both imports and `core/build.gradle.kts` dependencies.*
5. **The server stays one module**, with these packages:
   - The root package holds only `Application.kt`: the entry point, and the wiring in `module`.
   - `routes/` holds everything about HTTP: the routes (`Routes.kt`), reading requests, error answers, sign-in checks, rate limits and request logging.
   - `service/` holds logic that is neither HTTP nor storage: sending notifications (RC-41) and emails (RC-42).
   - `data/` holds the repositories, the database setup and the types they store, with the Kotlin migrations in `data/migration/`. It never imports from `routes/` or uses Ktor's server API. *Checked by `ArchitectureTest`.*

   Tests are in the same package as what they test. Test data and fakes that several packages use sit with the type they stand in for.

### Alternatives considered

- **Staying with packages in one module.** No setup cost, but only the architecture tests kept features apart, and any change rebuilt everything. Right until there was a second feature.
- **Modules by layer** (`:app:data`, `:app:ui`, `:app:domain`). Every feature touches every module, so changes ripple everywhere.
- **Several iOS frameworks.** Duplicated Kotlin runtime and incompatible types in Swift.

### Consequences

- A forbidden import doesn't compile, and a change to one feature doesn't recompile the others.
- Each module that shows text has its own `composeResources`; `LocalizationTest` checks every one, and that they all have the same languages. Text that several features show, like the Back button's, lives in `:app:designsystem` as part of a shared component.
- `:tools:translations` (RC-72) is a developer tool, not part of the app or server, and nothing depends on it. It writes each module's `values-<lang>/strings.xml` from `translations/<lang>.json`.
- `internal` now means one module. What several modules share has to be public.
- Each module links its own iOS test program, so the iOS tests take longer to build from scratch.

---

## ADR 4. Dependency injection

**Status:** Accepted, 2026-12-15

### Context

`App.kt` builds the HTTP client, repository and ViewModel by hand; the server's `main` builds the repository and passes it to `module(recipes)`. That works for one screen. Login (a shared, authenticated HTTP client), more repositories and a ViewModel per screen will need wiring that scales.

### Decision

1. **Constructor injection, always.** Classes get dependencies as constructor parameters and never call `get()`, `inject()` or a global. Only the composition root and Routes resolve objects. ViewModels and repositories stay plain Kotlin, tests build them with fakes, and the DI library can be swapped without touching feature code.
2. **App: Koin's runtime DSL**, one Koin module per package (`dataModule`, `platformModule`, `recipesModule`), defined in the Gradle module of the same name (ADR 3). A JVM test runs Koin's `verify()` over the whole graph so a missing binding fails CI, not the app.
3. **When:** at the first ticket that needs a second ViewModel, which is likely the detail screen loading a recipe by id (ADR 5). Until then the manual wiring in `App.kt` stays.
4. **The platform boundary stays plain parameters.** Swift never touches Koin: `MainViewController(authService)` and `MainActivity` pass values in (later a `nativeViewFactory` too), and Kotlin starts Koin with them.
5. **Server: manual wiring** in `main`. When services appear, group them in one `ServerDependencies` class that `module(…)` receives. Revisit Ktor's DI plugin or Koin-Ktor only if that gets unwieldy.

### Alternatives considered

- **Metro** (compile-time, Dagger-like). Excellent, but a compiler plugin with an unstable plugin API; in December 2026 its Kotlin 2.5 support was only a dev-build range ([Metro compatibility](https://zacsweers.github.io/metro/latest/compatibility), [changelog](https://zacsweers.github.io/metro/changelog/)).
- **Koin compiler plugin.** Checks the graph at build time, including on Kotlin/Native in recent versions ([Koin compile safety](https://insert-koin.io/docs/reference/koin-compiler/compile-safety), [releases](https://github.com/InsertKoinIO/koin-compiler-plugin/releases)), but is also tied to Kotlin versions. Can be adopted later once it supports the Kotlin version in use; rule 1 keeps that change small.
- **Manual wiring for the whole app.** Fine now; tedious with many screens and scoped dependencies.

### Consequences

- No compiler plugin stands between the project and a Kotlin upgrade.
- Missing bindings are caught by the `verify()` test instead of the compiler.

---

## ADR 5. Navigation

**Status:** Accepted, 2026-12-15

### Context

Navigation is hand-rolled in `App.kt`: a saved `selectedId`, a `NavigationBackHandler`, and the detail screen gets the whole `Recipe` from the list's state. That won't scale to an editor, login, settings and deep links.

### Decision

**Use Navigation 3**, after checking at the ticket that adds it that the multiplatform artifact (`org.jetbrains.androidx.navigation3`) is stable. If it isn't, use **Navigation Compose 2.10** with the same rules except rule 3's owned back stack.

1. **Routes are `@Serializable` keys that carry ids, never objects:** `RecipeDetail(recipeId: String)`. The detail screen gets its own ViewModel that loads by id. Deep links and process death then work without special cases.
2. **Features declare their own routes and entries and raise callbacks** (`recipesEntries(onOpenRecipe = …)`); they never push another feature's route. `navigation/` at the app root turns callbacks into back-stack changes. This keeps ADR 3's "features never import each other" rule.
3. **One back stack, owned by the app root**, saved across rotation and process death. Each destination has its own ViewModel scope, cleared when it's popped.
4. **Native screens (ADR 1, Tier 3) are ordinary destinations** wrapping a `UIKitViewController`. Never a second, native stack.
5. **Deep links and shared recipe links go through one parser** in `navigation/` that turns a URL into a back stack, added with the first ticket that needs it.

### Alternatives considered

- **Navigation Compose 2.x.** Mature, with iOS deep links built in ([deep links](https://kotlinlang.org/docs/multiplatform/compose-navigation-deep-links.html)), but the library owns the back stack and it's the older model. Kept as the fallback.
- **Voyager / Decompose.** Decompose is solid but replaces Jetpack ViewModels, conflicting with ADR 2.

Why Navigation 3: the back stack is plain state, which fits ADR 2 and can be tested as list operations; its scenes can show list and detail side by side on tablets and foldables; and the app already uses `androidx.navigationevent`, which it builds on. It has been stable on Android since November 2025 ([announcement](https://android-developers.googleblog.com/2025/11/jetpack-navigation-3-is-stable.html)); multiplatform support arrived as Alpha in Compose Multiplatform 1.10 ([CMP Navigation 3](https://kotlinlang.org/docs/multiplatform/compose-navigation-3.html), [CMP 1.10](https://kotlinlang.org/docs/multiplatform/whats-new-compose-110.html)), and its stability on iOS couldn't be confirmed in December 2026.

### Consequences

- Adding navigation also adds the detail ViewModel, the Route classes (ADR 2) and Koin (ADR 4); they belong in the same ticket.
- Route keys must be registered for serialization on iOS so the back stack survives process death.
- Navigation 3 has no built-in deep-link handling; rule 5's parser covers it.

---

## ADR 6. Testing

**Status:** Accepted, 2026-12-15

### Context

Test names were free-form sentences (`startsLoadingThenShowsTheRecipes`, `` `features do not import other features` ``). A reader had to open a test to find out what it covers, under which condition, and what it expects. Structured recipes, editing and login will add many tests, so we want names that read as a spec, one test layout, and one way to replace dependencies that works on every target.

### Decision

1. **Names are `subject_situation_expectedResult`:** exactly three lowerCamelCase parts joined by single underscores.
   - **Subject:** the function, event or endpoint under test (`load`, `getRecipes`, `portFrom`, `init` for what a ViewModel does when created). The class name already says which class, so it isn't repeated.
   - **Situation:** what is given (`noTextProvided`, `repositoryThrows`, `serverReturns500`).
   - **Expected result:** what should happen (`returnsEmptyString`, `showsError`, `throwsServerResponseException`).

   Example: `formatText_noTextProvided_returnsEmptyString`. A test report then reads `TextFormatterTest > formatText_noTextProvided_returnsEmptyString`. *Checked by `ArchitectureTest`.*
2. **Arrange / act / assert.** A test body has three blocks separated by blank lines: setup, one action, then the checks. When the behaviour is a sequence of states (Loading, then Success), the assert block may advance the test clock between checks. A block may be empty, such as no setup beyond the class's fields. *Checked in code review: the layout can't be read reliably from imports.*
3. **Hand-written fakes, no mocking library.** Replace a dependency with a small class that implements our own interface: `FakeRecipeRepository`, named `FakeX`. It is private to the test class until a second test class needs it, then it moves to its own file in the same test source set, or to `:app:testing` when tests in another app module need it. Fakes of other libraries' types are fine when the library ships them for testing, such as Ktor's `MockEngine` (a fake HTTP engine, despite its name) and `testApplication`. *No MockK, Mockito, Mokkery or Mockative import: checked by `ArchitectureTest`.*
4. **What is tested where:**

   | Code | Test source set | How |
   | --- | --- | --- |
   | `:core` models and logic | `core/src/commonTest` | Plain tests; they run on JVM, Android and iOS. |
   | ViewModels, use cases | `app/feature/<name>/src/commonTest` | Against fake repositories, with `StandardTestDispatcher` as `Dispatchers.Main`. |
   | App data layer | `app/data/src/commonTest` | The real Ktor client on a `MockEngine`. |
   | Screens | `app/feature/<name>/src/commonTest` | Compose UI tests (ADR 7). |
   | Server routes | `server/src/test` | `testApplication` with `FakeRecipeRepository`. |
   | Server repositories, migrations | `server/src/test` | A real Postgres 18 in Docker (Testcontainers), one empty database per test. |
   | Architecture rules | `architecture-test` | Konsist reading the whole repo. |

   Every ViewModel, repository implementation and route has tests. Shared code is tested in `commonTest`, not `androidHostTest` or `jvmTest`, so every test also runs on iOS.

### Alternatives considered

- **Backticked sentence names** (`` `formatText - no text provided - returns an empty string` ``). They read best, but Kotlin/Native rejects some characters in names: a comma fails to compile in `commonTest` for iOS (tested with Kotlin 2.5.0), while spaces and dashes compile. A rule that depends on avoiding the wrong punctuation is easy to break.
- **Given/when/then wording** (`` `formatText when no text then returns empty` ``). Clear, but longer, and it has the same backtick and character limits.
- **A mocking library.** JVM libraries (Mockito, MockK) generate classes at runtime, which Kotlin/Native can't do, so they can't be used in `commonTest` and those tests would not run on iOS. Multiplatform ones (Mokkery, Mockative) generate mocks at compile time through a compiler plugin or KSP tied to Kotlin versions: the same trade-off that ruled out SKIE (ADR 1) and Metro (ADR 4). Mocks also push tests towards checking which calls were made rather than what came out, so refactoring breaks them.

### Consequences

- The existing tests were renamed to this pattern and laid out as arrange/act/assert in RC-104; no test logic changed. `InMemoryRecipeRepository` became `FakeRecipeRepository`.
- Writing a fake costs a small class per interface. Keeping interfaces small (ADR 2) keeps fakes small.
- The name check counts the parts, not their meaning: a name like `a_b_c` passes. Code review checks that each part says something.

---

## ADR 7. UI testing

**Status:** Accepted, 2026-12-15

### Context

ViewModels and the data layer have tests (ADR 6), but nothing checked what the screens show or what a tap does. We wanted UI tests that run on both platforms without writing each one twice, and a way to check the installed apps against a real server. The options considered were Compose UI tests, XCUITest, Espresso, Maestro, Appium, Cucumber and screenshot tests.

### Decision

**Two layers.**

1. **Compose UI tests for every screen, in its module's `commonTest`.**
   - They test the stateless `XScreen`: set a UiState, check what is shown, tap, and check which callback fired and with what. No ViewModel, repository or fake is involved; ViewModels have their own tests (ADR 2, ADR 6).
   - Each test class extends `ScreenTest` and uses `runComposeUiTest` (`@OptIn(ExperimentalTestApi::class)`). `ScreenTest` is an `expect` class: on Android it runs the class with Robolectric (through `AndroidJUnit4`), which supplies the Android runtime Compose needs in a host test, in native graphics mode so text is measured and wraps as on a device; on iOS it does nothing.
   - Find nodes by the text the user sees, read from the shared string resources with `getString(Res.string.…)`, or by content description for icons. Add a `testTag` only where text is not unique or not stable (user-entered or translated content). Names follow ADR 6, with the subject being what is shown or tapped: `content_error_showsErrorMessageAndRetry`, `retryButton_tapped_callsOnRetryOnce`.
   - They run in each module's `testAndroidHostTest` and `iosSimulatorArm64Test` tasks. CI runs those by name in every module (`./gradlew testAndroidHostTest`), so a new module's tests run on both platforms with no change to the workflow.
2. **A few Maestro end-to-end flows**, one per user journey (browse, later add/edit and sign in), in `app/maestro/`, named like tests (`recipeList_serverHasRecipes_opensRecipeDetail.yaml`). They drive the installed debug apps on an Android emulator and an iOS simulator against the real server and Postgres. They are slow, so the `End-to-end` workflow (`.github/workflows/e2e.yml`) runs them nightly, on demand, and on pull requests that change the flows or the workflow; it isn't a required check, so a failure turns the run red without blocking a merge.
   - Android runs on a Linux runner (emulators need KVM) with Postgres 18 as a service container; iOS runs on a macOS runner with Postgres 18 from Homebrew, because macOS runners have no Docker. Both start the server's fat jar and upload Maestro's JUnit report, screenshots and the server log.
   - The apps have different IDs, so a flow names its app in `launchApp`: Android by default, iOS with `-e APP_ID=io.github.rayzordragon.recipecatalog.RecipeCatalog`. `launchApp` grants runtime permissions up front (`permissions: all: allow`), which covers Android 17's local network prompt.
   - The Maestro CLI version and its SHA-256 are pinned in `.github/scripts/install-maestro.sh`.

**XCUITest or Espresso** only for a native screen (ADR 1, Tier 3), which Compose tests can't reach.

**Spike results (December 2026)**, Compose Multiplatform 1.13.0, Kotlin 2.5.0:

- `runComposeUiTest` works in `commonTest` on the iOS simulator as it is, string resources included.
- On Android host tests it fails without Robolectric ("Method getMainLooper … not mocked"). It needs Robolectric 4.18.1 (which has an Android 17 runtime for compileSdk 37), `androidx.test.ext:junit` for the runner, and `androidx.compose.ui:ui-test-manifest` for the activity the test starts. The manifest's version must match the `androidx.compose.ui` version Compose Multiplatform resolves to on Android (1.13.0).
- Maestro 2.14.0 ran the same flow on a Pixel 9 emulator (Android 17) and an iPhone 17 simulator (iOS 27.2): it found the Compose list items and recipe text by their text, and the back icon by its content description, on both. The emulator must be awake and unlocked first (`adb shell input keyevent KEYCODE_WAKEUP`, `adb shell wm dismiss-keyguard`); otherwise Maestro sees a black screen. On a fresh Android install the local network prompt doesn't appear, because `launchApp` grants permissions.

### Alternatives considered

- **XCUITest and Espresso for everything.** Each covers one platform, so every UI test is written twice, in Swift and Kotlin. Kept only for native screens.
- **Android instrumented Compose tests** (on an emulator) instead of Robolectric. Closer to a real device, but they need an emulator in every CI run and only cover Android. Maestro covers the real-device check.
- **Cucumber (Gherkin).** No Kotlin/Native or iOS runner, and every step needs glue code per platform. Our Jira acceptance criteria are already Given/When/Then; each important one maps to a Compose UI test or a Maestro flow with a matching name instead.
- **Appium.** Covers both platforms, but needs a WebDriver server and drivers per platform, and is slow and prone to timing failures. Maestro covers the same ground with much less setup.
- **Screenshot tests** (Roborazzi, Paparazzi). They catch visual regressions but render only on the JVM, as Android. Revisit when theming (RC-15) arrives.

### Consequences

- `RecipeListScreen` and `RecipeDetailScreen` have Compose UI tests; every new screen gets them in the same ticket.
- The Compose test API is marked experimental, so a Compose Multiplatform upgrade may need small test changes.
- Robolectric must support the project's compileSdk. When compileSdk goes up, Robolectric may need to go up with it.
- Android UI tests run in Robolectric's simulated Android, not on a device. The Maestro flows are the check on real Android and iOS runtimes.
