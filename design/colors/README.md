# Brand colors

"Basil on a yellowed index card" (RC-109): basil green, olive and terracotta on the yellow of an old
recipe card, and on a warm brown-black in the dark.

`generate.py` makes both Material 3 color schemes from a few palettes, each a hue and a chroma (how
strong the color is) in HCT, Material's color space:

| Palette | Hue, chroma | Used for |
| --- | --- | --- |
| Primary, basil | 142, 32 | Buttons, links |
| Secondary, olive | 112, 22 | Picture tiles, selected chips |
| Tertiary, terracotta | 45, 38 | Accents |
| Error | 25, 84 | Errors and warnings (Material's own) |
| Neutral, light / dark | 94, 19 / 90, 9 | Backgrounds and text |
| Neutral variant, light / dark | 96, 16 / 94, 11 | Outlines and quieter text |

A color role is a palette at a tone (0 is black, 100 white). The tones are Material's, except that in
the light scheme everything but the text on top of a color is 2 darker, since the card is darker
than Material's near-white (`LIGHT_SHIFT`).

## Changing the colors

1. Edit the palettes at the top of `generate.py`, then run it from the repository root. It needs only
   Python 3.

   ```bash
   python3 design/colors/generate.py
   ```

   It writes `LightColors` and `DarkColors` in `designsystem/Theme.kt` and the launch screens' copies
   of the background (Android's `launch_colors.xml`, iOS's `LaunchBackground` color set), and the
   colors of a shared recipe's web page (`server/src/main/resources/web/shared-recipe.css`). It first
   checks its color math against known Material 3 colors.

2. Update the palette numbers in the comment in `Theme.kt` and in the table above.

3. Run the contrast and launch screen tests. If a pair is too low, change a palette's tone rather
   than the test:

   ```bash
   ./gradlew :app:designsystem:testAndroidHostTest
   ```

4. The app icon uses tones of the same palettes; see [`../app-icon/README.md`](../app-icon/README.md).

## Screenshots

Before (Material's baseline purple) and after RC-109: [the recipe list](screenshots/list-before-after.png)
and [a recipe](screenshots/detail-before-after.png).
