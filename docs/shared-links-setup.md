# Shared recipe links setup

One-time setup for sharing recipes (RC-44). Share in the app sends a link such as
`https://recipes.rayzordragon.com/r/buttermilk-pancakes`. A phone with the app opens
it there; everyone else gets a web page to read, which the same server makes.

Links people have sent must keep working, so never change the address or the `/r/` part.

## 1. The address (Cloudflare)

1. Open **Networking → Tunnels**, your tunnel, then the **Routes** tab.
2. Select **Add route → Published application**:
   - Subdomain `recipes`, domain `rayzordragon.com`.
   - Service URL `http://server:8080`, the same as for `api`.
3. Once the NAS runs a server with RC-44,
   `https://recipes.rayzordragon.com/r/buttermilk-pancakes` shows the recipe.

## 2. iPhones

The server tells Apple which app may open the links at
`/.well-known/apple-app-site-association`; there's nothing to set on the NAS. The app
says so too, in `iosApp.entitlements` (**Associated Domains**). Xcode turns that on for
the App ID the next time it signs a build for a real iPhone. If it can't, do it in
[Apple's developer site](https://developer.apple.com/account/resources/identifiers/list):
open the app's identifier, tick **Associated Domains** and save.

A phone reads the file, through Apple, when the app is installed or updated. So put the
address and the server up first, then install the app. Apple can take a day to see a change.

## 3. Android

Android opens links only in builds signed with a key the server lists.

1. Get the key's SHA-256 fingerprint. For debug builds from your computer:

   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android | grep SHA256
   ```

2. In `.env` on the NAS, set `ANDROID_CERT_SHA256` to it (`AB:CD:…`, without `SHA256:`).
   Put a comma between several. A fingerprint isn't a secret. The live server needs the
   release key's ([release-builds.md](release-builds.md), step 2) and not the debug key's.
3. Upload the new `docker-compose.yml` and run the `recipe-catalog update` task.
4. Install the app again. Phones ask Google, which can keep the old list for an hour after a
   change, so wait that long if a fingerprint was just replaced. This should say `verified`
   (`1024` means it failed):

   ```bash
   adb shell pm get-app-links io.github.rayzordragon.recipecatalog
   ```

Without the setting, links open the web page.

## Trying it

Send yourself a link in a message or a note and tap it. Typing or pasting it in the
browser's address bar always shows the web page, on both systems.

Debug builds share links to your own server, whose web pages show its own recipes, and
no app opens those. A debug build that opens a real link looks for the recipe on your own
server, and says it isn't available if it isn't there. To try opening one on the Android emulator:

```bash
adb shell am start -a android.intent.action.VIEW -d https://recipes.rayzordragon.com/r/buttermilk-pancakes -p io.github.rayzordragon.recipecatalog
```
