# Sign-in setup (Firebase, Apple, Google)

One-time setup for sign-in (RC-33). The app signs in with Firebase Authentication
using Sign in with Apple or Google (decision in RC-32). Do the steps in this
order: the config files only contain the Google client IDs if Google sign-in is
turned on before you download them.

Values used below:

| What | Value |
| --- | --- |
| Android package | `io.github.rayzordragon.recipecatalog` |
| iOS bundle ID | `io.github.rayzordragon.recipecatalog.RecipeCatalog` |
| Apple Team ID | `Y5XFZAHW66` (also in `app/iosApp/Configuration/Config.xcconfig`) |

## 1. Firebase project

1. In the [Firebase console](https://console.firebase.google.com), **Create a
   project** named `Recipe Catalog`. Google Analytics isn't needed.
2. **Build → Authentication → Get started.**
3. **Sign-in method → Add new provider → Google**: turn it on, pick a support
   email, **Save**.

## 2. Android app

1. **Project settings → General → Add app → Android**, package
   `io.github.rayzordragon.recipecatalog`.
2. Add the SHA-1 and SHA-256 fingerprints of every key that signs the app
   (**Project settings → Your apps → Add fingerprint**). Google sign-in fails
   with a "developer error" for a key that isn't listed.
   - Debug key, on each developer's Mac:
     ```bash
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android | grep SHA
     ```
   - Release key: see [release-builds.md](release-builds.md), step 2.
3. Download `google-services.json` and put it at
   `app/androidApp/google-services.json`. Download it again whenever you add a
   fingerprint or provider.

## 3. iOS app

1. **Add app → iOS**, bundle ID `io.github.rayzordragon.recipecatalog.RecipeCatalog`,
   Team ID `Y5XFZAHW66`.
2. Download `GoogleService-Info.plist` and put it at
   `app/iosApp/iosApp/GoogleService-Info.plist`. Check that it has a
   `REVERSED_CLIENT_ID` key; if not, Google sign-in wasn't on yet (step 1.3), so
   turn it on and download the file again.

## 4. Sign in with Apple

In [Apple Developer → Certificates, Identifiers & Profiles](https://developer.apple.com/account/resources/identifiers/list):

1. **Identifiers → App IDs**: open (or create) the App ID for
   `io.github.rayzordragon.recipecatalog.RecipeCatalog` and tick **Sign in with
   Apple**. Xcode's automatic signing picks this up from the app's entitlements.
2. For Android, which signs in with Apple through a web page:
   1. **Identifiers → Services IDs → +**, identifier
      `io.github.rayzordragon.recipecatalog.signin`. Tick **Sign in with Apple →
      Configure**: primary App ID as above; domain `<project-id>.firebaseapp.com`;
      return URL `https://<project-id>.firebaseapp.com/__/auth/handler`.
      `<project-id>` stands for the **Project ID** in Firebase **Project
      settings → General**, not the project's name or number. The domain has no
      `https://`; the return URL is also shown on Firebase's Apple provider
      page. It's stored only after **Continue** and **Save** on the Services ID.
   2. **Keys → +**, tick **Sign in with Apple**, configure it with the App ID
      above, and download the `.p8` key. Note the Key ID. Apple lets you
      download it only once; keep it in your password manager, never in the repo.
      This is a different key from the one for notifications (APNs).
3. In Firebase, **Sign-in method → Add new provider → Apple**: turn it on, and
   for Android fill in the Services ID and, under **OAuth code flow**, the Team
   ID, Key ID and the whole `.p8` file with its BEGIN and END lines. **Save**.
   iPhones don't use these fields, so Apple sign-in can work there and still
   fail on Android with "Code flow is not enabled for Apple".

## 5. CI

The two config files are git-ignored. CI writes them with
`.github/scripts/write-firebase-config.sh`: from repository secrets when they
are set (**GitHub → Settings → Secrets and variables → Actions**), otherwise
from placeholders in `.github/firebase/`.

| Secret | Contents |
| --- | --- |
| `GOOGLE_SERVICES_JSON` | the whole of `google-services.json` |
| `GOOGLE_SERVICE_INFO_PLIST` | the whole of `GoogleService-Info.plist` |

The secrets are optional for now: CI only builds debug apps for tests, which
never sign in, so the placeholders are enough. Add them once CI builds apps
that people install. Update them whenever you download new copies of the files.

## 6. Server

The server accepts a sign-in token only if it was issued for this Firebase
project. Set `FIREBASE_PROJECT_ID` to the project ID (Firebase console →
**Project settings → General**) wherever the server runs: in the NAS `.env`
(see `deploy/nas/README.md`), or in your shell before `./gradlew :server:run`.
Without it, reading recipes works and every route that changes data answers
401. Checking tokens needs no service account or other Firebase key, only a way
out to `www.googleapis.com` for Google's public signing keys. Sending
notifications does need one: see
[push-notifications-setup.md](push-notifications-setup.md).

## 7. Trying it

Without the two files the apps don't build: the Android build fails in the
Google Services plugin, and the iOS build stops with "GoogleService-Info.plist
is missing". To build without the real project, run
`.github/scripts/write-firebase-config.sh` to copy in the placeholders.

- **iPhone:** connect it, open `app/iosApp/iosApp.xcodeproj` in Xcode, pick the
  phone and run. Automatic signing uses the team in `Config.xcconfig`. The
  phone must be signed in to an Apple Account for Sign in with Apple.
- **iOS simulator:** Google works. Apple needs an Apple Account signed in under
  the simulator's **Settings**; otherwise Apple's sheet asks you to sign in
  there and the app shows "Couldn't sign in".
- **Android emulator or phone:** Google shows the accounts on the device, or
  offers to add one. Apple opens a Chrome tab and needs steps 4.2 and 4.3.
  Changes to those need no new build. Both were checked on a real Samsung phone
  with Android 17 (RC-115).
- **Connecting an Android phone:** turn on **USB debugging** in **Developer
  options** (tap **Build number** seven times to show them). On a Samsung,
  **Auto Blocker** (**Security and privacy**) greys the switch out; turn it off
  for the test and back on afterwards. A debug build looks for a local server,
  so to use another one set `recipeCatalog.debugApiBaseUrl` in
  `local.properties` (see
  [push-notifications-setup.md](push-notifications-setup.md)).
- **Offline:** turn off Wi-Fi and mobile data, then tap a sign-in button. The
  app says "No internet connection" (Google's own sheet may say so first).

## 8. Test accounts (Auth Emulator)

For development and the end-to-end flows (RC-122), debug builds can sign in
to the local [Firebase Auth Emulator](https://firebase.google.com/docs/emulator-suite/connect_auth)
instead of Firebase, with two seeded accounts and no passwords to type:
**Test cook 1** (user id `test-cook-1`) and **Test cook 2** (`test-cook-2`).
They exist only in the emulator, never in the Firebase project.

1. Start the emulator. It needs Node 22 or later and Java; the first run
   installs the pinned Firebase CLI (`deploy/dev/firebase/package.json`) and
   downloads the emulator. It listens on `127.0.0.1:9099` and forgets every
   change when stopped.

   ```bash
   deploy/dev/auth-emulator.sh
   ```

2. Start the server with `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099`, which
   makes it accept the emulator's unsigned tokens too. **Never set it on the
   NAS or Cloud Run:** with it, anyone can sign in as anyone. The server logs
   a warning when it's on. The emulator and the server must use the same
   `FIREBASE_PROJECT_ID`; the emulator defaults to `demo-recipe-catalog`. To
   keep real sign-in working on the same server, start both with the real
   project ID:

   ```bash
   export FIREBASE_PROJECT_ID=<your project id> FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099
   deploy/dev/auth-emulator.sh        # in one terminal
   ./gradlew :server:run              # in another, with the same variables
   ```

3. Launch a debug build with the emulator flag. The Account screen then also
   shows **Sign in as Test cook 1** and **Sign in as Test cook 2**. A normal
   launch, and every release build, uses the real Firebase project.

   ```bash
   adb shell am start -n io.github.rayzordragon.recipecatalog/.MainActivity --ez authEmulator true
   xcrun simctl launch booted io.github.rayzordragon.recipecatalog.RecipeCatalog -authEmulator YES
   ```

   Maestro flows pass `arguments: { authEmulator: true }` to `launchApp`, and
   sign in with `app/maestro/subflows/signInAsTestCook.yaml`.

The switch lives only in debug code (`app/androidApp/src/debug/` and the
`#if DEBUG` file `app/iosApp/iosApp/Platform/AuthEmulator.swift`);
`ArchitectureTest` fails if it shows up anywhere else. On iOS, Firebase keeps
the session in the Keychain, so a test account can still be signed in after
the app is reinstalled; sign out before trying real sign-in again.

