# Push notifications setup (Firebase Cloud Messaging, APNs)

One-time setup for notifications (RC-41), after [sign-in-setup.md](sign-in-setup.md).
The server sends every notification to Firebase Cloud Messaging (FCM), which
delivers to Android phones itself and to iPhones through Apple's APNs. Without
this setup everything else works; the server only logs "Notifications are off".

## 1. Apple's key, for iPhones

1. In [Certificates, Identifiers & Profiles](https://developer.apple.com/account/resources/identifiers/list),
   open the app's identifier (`io.github.rayzordragon.recipecatalog.RecipeCatalog`),
   tick **Push Notifications** and save.
2. Under **Keys**, create a key with **Apple Push Notifications service (APNs)**
   turned on, for both the sandbox and production environments. Download the
   `.p8` file; Apple offers it only once. Note its Key ID.
3. In the Firebase console, open **Project settings → Cloud Messaging**. Under
   the iOS app's **APNs authentication key**, upload the `.p8` file with its
   Key ID and the Team ID `Y5XFZAHW66`, for development and for production.
4. Keep the `.p8` file in your password manager and delete the download.

## 2. The server's key

The server gets an account of its own that can send messages and nothing else.
Don't use the "Firebase Admin SDK" key the Firebase console offers: that one can
change the whole project.

1. In the [Google Cloud console](https://console.cloud.google.com), pick the
   Firebase project. Under **APIs & Services**, check that **Firebase Cloud
   Messaging API** is enabled.
2. **IAM & Admin → Service Accounts → Create service account**, named
   `recipe-catalog-push`. Give it the one role **Firebase Cloud Messaging API
   Admin**.
3. Open the account, then **Keys → Add key → Create new key → JSON**. The file
   that downloads is a secret: anyone who has it can send notifications to the
   app's users. Never commit it.

`FCM_CREDENTIALS` tells the server where the key is:

- **NAS:** follow "Adding notifications to an existing project" in
  [deploy/nas/README.md](../deploy/nas/README.md).
- **Your computer:** save it as `deploy/dev/secrets/fcm-service-account.json`
  (git-ignored) and start the server with
  `FCM_CREDENTIALS=$PWD/deploy/dev/secrets/fcm-service-account.json ./gradlew :server:run`.
- **Cloud Run (later):** no key file. Run the service as
  `recipe-catalog-push` and set `FCM_CREDENTIALS=default`. The server sends
  after it has answered, so the service needs instance-based billing.

If a key leaks, delete it under the account's **Keys**. That stops it at once.

## 3. A real phone with your own server

Debug builds talk to the server on this computer, at an address only the
emulator and the simulator can use. For a real phone on the same Wi-Fi, name
the computer in a git-ignored file. Its name is under **System Settings →
General → Sharing → Local hostname**; keep the `.local`.

- **Android:** in `local.properties`, add
  `recipeCatalog.debugApiBaseUrl=http://your-mac.local:8080`
- **iOS:** create `app/iosApp/Configuration/Local.xcconfig` with
  `API_BASE_URL[config=Debug] = http:/$()/your-mac.local:8080`
  (`$()` keeps `//` from starting a comment). iOS asks once whether the app may
  find devices on the local network.

Without the file, or without the line, nothing changes. Release builds ignore
both. The server accepts the phone's sign-in only with the real
`FIREBASE_PROJECT_ID` (see [sign-in-setup.md](sign-in-setup.md#6-server)).

## 4. Trying it

1. Start the server with `FCM_CREDENTIALS`; it logs "Notifications are on".
2. On the phone, sign in, open **Settings** and turn on **Recipe updates**.
   Allow notifications when the phone asks.
3. Add a recipe with an ingredient that's made from someone else's recipe.
4. As the other cook, edit that recipe. Test cook 1 and 2 will do for both
   sides (see [sign-in-setup.md](sign-in-setup.md#8-test-accounts-auth-emulator)).
5. The notification arrives within seconds; tapping it opens the first cook's
   recipe. More edits within the hour send nothing.

Emulators need an image with Google Play services. The iOS simulator gets real
pushes only on a Mac with Apple silicon. To try only the tap there, without a
server, send the simulator a notification of your own, with a recipe's id:

```bash
echo '{"aps":{"alert":{"title":"Pastry Cream was updated","body":"Your recipe Fruit Tart uses it."}},"recipeId":"1"}' | xcrun simctl push booted io.github.rayzordragon.recipecatalog.RecipeCatalog -
```
