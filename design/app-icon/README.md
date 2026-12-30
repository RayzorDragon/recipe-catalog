# App icon

The app icon is a recipe box with index cards (RC-60). One drawing in `generate.py` produces every
version:

| Output | Where | What it is |
| --- | --- | --- |
| Adaptive icon (Android 8+) | `app/androidApp/src/main/res/drawable/ic_launcher_{background,foreground}.xml` | Vector background and foreground layers |
| Themed icon (Android 13+) | `app/androidApp/src/main/res/drawable/ic_launcher_monochrome.xml` | One-colour layer; parts are separated by real gaps, since only its alpha is used |
| Notification icon (RC-41) | `app/androidApp/src/main/res/drawable/ic_notification.xml` | The themed icon's shape in white, 24 dp, for the status bar |
| Legacy icons (Android 7) | `app/androidApp/src/main/res/mipmap-*/ic_launcher{,_round}.png` | 48–192 px PNGs |
| iOS icon | `app/iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/` | 1024 px light, dark and tinted PNGs, no alpha channel |
| iOS launch screen icon (RC-61) | `app/iosApp/iosApp/Assets.xcassets/LaunchIcon.imageset/` | Light and dark SVGs with their own rounded corners; Xcode turns them into images |

Android's launch screen shows the launcher icon itself, so it needs no file of its own.

Colours are tones of the brand palettes in [`design/colors/generate.py`](../colors/generate.py)
(RC-109): a basil box holding yellowed index cards. The tinted iOS icon is grey, since iOS colours it.

## Changing the icon

1. Edit the palettes or paths in `generate.py`, then run it from the repository root:

   ```bash
   python3 design/app-icon/generate.py
   ```

   This rewrites the Android vector layers, the iOS launch screen icons and the SVG masters in
   `svg/`.

2. Serve the repository root (for example `python3 -m http.server`), open
   `design/app-icon/render.html`, and save each PNG at the path shown under it.

3. Remove the alpha channel from the three iOS PNGs; the App Store rejects icons that have one.
   For example, open each in Preview, choose File → Export and untick Alpha.

4. Build both apps and check that the asset catalog reports no warnings.
