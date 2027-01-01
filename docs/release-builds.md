# Signed release builds

How to sign the Android and iOS apps for people outside the team (RC-18). Release builds
talk to the live server. Keys and passwords stay on one Mac and in a password manager,
never in the repo or in CI, whose Android release build is unsigned.

## 1. Android: create the key (once)

This is the **upload key**. When the app goes on Google Play, Play App Signing keeps the key
that phones see and this one only proves an upload is ours, so Google can replace it if it's
lost. An app given out as a file is signed with this key itself, and phones accept updates
only with the same one.

1. Make up a long password of letters and digits in your password manager.
2. Create the keystore outside the repo. It asks for the password twice:

   ```bash
   keytool -genkeypair -storetype PKCS12 -keystore ~/.android/recipe-catalog-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Recipe Catalog"
   ```

3. Put the `.jks` file in the password manager, next to its password.
4. Add both to `local.properties`, which is git-ignored (full path, no `~`):

   ```properties
   recipeCatalog.releaseKeystore=/Users/<you>/.android/recipe-catalog-upload.jks
   recipeCatalog.releaseKeystorePassword=<the password>
   ```

   The variables `RELEASE_KEYSTORE` and `RELEASE_KEYSTORE_PASSWORD` do the same and win
   over the file. With neither, release builds are unsigned. The debug key never signs one.

## 2. Android: register its fingerprints (once)

```bash
keytool -list -v -keystore ~/.android/recipe-catalog-upload.jks -alias upload | grep SHA
```

Fingerprints aren't secret. They go in two places:

- **Firebase**, SHA-1 and SHA-256 ([sign-in-setup.md](sign-in-setup.md), step 2). Without
  them Google sign-in fails in release builds.
- **The server**, SHA-256 in `ANDROID_CERT_SHA256`
  ([shared-links-setup.md](shared-links-setup.md), step 3). Without it shared links open the
  web page instead of the app.

On Google Play, phones see Google's key instead. Then add the fingerprints from the Play
Console's **App signing** page to both places too.

## 3. Android: build

```bash
./gradlew :app:androidApp:assembleRelease   # an APK to install
./gradlew :app:androidApp:bundleRelease     # a bundle for Google Play
```

They're in `app/androidApp/build/outputs/apk/release/` and `…/bundle/release/`. A phone that
has a debug build refuses the APK until that one is uninstalled.

## 4. iOS

Needs the Apple Developer Program and Xcode signed in to it (**Settings → Accounts**).

```bash
xcodebuild -project app/iosApp/iosApp.xcodeproj -scheme app.iosApp -configuration Release -destination 'generic/platform=iOS' -archivePath build/ios-release/RecipeCatalog.xcarchive archive
```

```bash
xcodebuild -exportArchive -archivePath build/ios-release/RecipeCatalog.xcarchive -exportOptionsPlist app/iosApp/ExportOptions.plist -exportPath build/ios-release/export -allowProvisioningUpdates
```

The second one signs `Recipe Catalog.ipa` for App Store Connect and uploads nothing. Xcode
creates the distribution certificate and profile in the Apple account the first time, and
switches notifications to Apple's production service. Such a file installs only through
TestFlight or the App Store. For your own iPhone, run a Release build from Xcode, which signs
it with the development certificate.
