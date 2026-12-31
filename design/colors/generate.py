"""Generates the app's light and dark Material 3 color schemes (RC-109) from a few seed colors.

Run from the repository root:  python3 design/colors/generate.py
It writes the two schemes in designsystem/Theme.kt and the launch screens' copies of the theme's
background, and needs nothing but Python 3. See README.md.

The method is Material 3's own: every role is a tone (0 black to 100 white) of one of six
palettes, and a palette is one hue and chroma in HCT, the color space Material uses (hue and
chroma from CAM16, tone from CIE L*). `self_test` checks it against Material's published colors.
"""
import json
import math
import re
from pathlib import Path
from types import SimpleNamespace

ROOT = Path(__file__).resolve().parents[2]
THEME = ROOT / "app/designsystem/src/commonMain/kotlin/io/github/rayzordragon/recipecatalog/designsystem/Theme.kt"
ANDROID_LAUNCH = {"values": 0, "values-night": 1}
IOS_LAUNCH = ROOT / "app/iosApp/iosApp/Assets.xcassets/LaunchBackground.colorset/Contents.json"
WEB_PAGE = ROOT / "server/src/main/resources/web/shared-recipe.css"
WEB_ROLES = ("background", "onBackground", "onSurfaceVariant", "primary", "secondaryContainer", "onSecondaryContainer",
             "tertiaryContainer", "onTertiaryContainer", "outlineVariant")

# --- The brand ("Basil on a yellowed index card") ------------------------------------------------
#
# Each palette is a hue (0 to 360 degrees) and a chroma (0 is gray) in HCT.
ACCENTS = {
    "P": (142, 32),  # primary, basil green: buttons, links, the selected state
    "S": (112, 22),  # secondary, olive: picture tiles and selected chips
    "T": (45, 38),   # tertiary, terracotta
}
LIGHT = {**ACCENTS, "N": (94, 19), "V": (96, 16)}  # neutrals: an old index card's yellow
DARK = {**ACCENTS, "N": (90, 9), "V": (94, 11)}    # the same in the dark: a warm brown-black

# Material's light tones are for near-white paper. The card is a little darker, so everything on
# the light side, and the colors used as text on it, are this many tones darker too. That keeps
# the contrast ColorContrastTest asks for.
LIGHT_SHIFT = -2

# --- HCT ---------------------------------------------------------------------------------------

XYZ_FROM_RGB = ((0.41233895, 0.35762064, 0.18051042), (0.2126, 0.7152, 0.0722), (0.01932141, 0.11916382, 0.95034478))
RGB_FROM_XYZ = ((3.2413774792388685, -1.5376652402851851, -0.49885366846268053),
                (-0.9691452513005321, 1.8758853451067872, 0.04156585616912061),
                (0.05562093689691305, -0.20395524564742123, 1.0571799111220335))
CAT16 = ((0.401288, 0.650173, -0.051461), (-0.250268, 1.204414, 0.045854), (-0.002079, 0.048952, 0.953127))
CAT16_INVERSE = ((1.8620678, -1.0112547, 0.14918678), (0.38752654, 0.62144744, -0.00897398),
                 (-0.01584150, -0.03412294, 1.0499644))
WHITE = (95.047, 100.0, 108.883)


def times(matrix, vector):
    return tuple(sum(m * v for m, v in zip(row, vector)) for row in matrix)


def y_from_tone(tone):
    f = (tone + 16) / 116
    return 100 * (f ** 3 if f ** 3 > 216 / 24389 else (116 * f - 16) / (24389 / 27))


def tone_from_y(y):
    y /= 100
    return 116 * (y ** (1 / 3) if y > 216 / 24389 else ((24389 / 27) * y + 16) / 116) - 16


def viewing_conditions():
    """CAM16's default viewing conditions, as Material uses them."""
    la = 200 / math.pi * y_from_tone(50) / 100
    white = times(CAT16, WHITE)
    d = 1 - (1 / 3.6) * math.exp((-la - 42) / 92)
    rgb_d = tuple(d * (100 / w) + 1 - d for w in white)
    k = 1 / (5 * la + 1)
    fl = k ** 4 * la + 0.1 * (1 - k ** 4) ** 2 * (5 * la) ** (1 / 3)
    n = y_from_tone(50) / WHITE[1]
    nbb = 0.725 / n ** 0.2
    f = [(fl * d * w / 100) ** 0.42 for d, w in zip(rgb_d, white)]
    r, g, b = [400 * v / (v + 27.13) for v in f]
    return SimpleNamespace(c=0.69, nc=1.0, rgb_d=rgb_d, fl=fl, n=n, z=1.48 + math.sqrt(n), nbb=nbb,
                           aw=(2 * r + g + 0.05 * b) * nbb)


VIEW = viewing_conditions()


def hue_chroma(xyz):
    adapted = []
    for value, d in zip(times(CAT16, xyz), VIEW.rgb_d):
        f = (VIEW.fl * abs(value * d) / 100) ** 0.42
        adapted.append(math.copysign(400 * f / (f + 27.13), value))
    r, g, b = adapted
    a = (11 * r - 12 * g + b) / 11
    bb = (r + g - 2 * b) / 9
    u = (20 * r + 20 * g + 21 * b) / 20
    p2 = (40 * r + 20 * g + b) / 20
    hue = math.degrees(math.atan2(bb, a)) % 360
    j = 100 * (p2 * VIEW.nbb / VIEW.aw) ** (VIEW.c * VIEW.z)
    e = 0.25 * (math.cos(math.radians(hue + (360 if hue < 20.14 else 0)) + 2) + 3.8)
    t = 50000 / 13 * e * VIEW.nc * VIEW.nbb * math.hypot(a, bb) / (u + 0.305)
    return hue, t ** 0.9 * (1.64 - 0.29 ** VIEW.n) ** 0.73 * math.sqrt(j / 100)


def xyz_from_jch(j, chroma, hue):
    alpha = 0 if chroma == 0 or j == 0 else chroma / math.sqrt(j / 100)
    t = (alpha / (1.64 - 0.29 ** VIEW.n) ** 0.73) ** (1 / 0.9)
    h = math.radians(hue)
    e = 0.25 * (math.cos(h + 2) + 3.8)
    p1 = e * (50000 / 13) * VIEW.nc * VIEW.nbb
    p2 = VIEW.aw * (j / 100) ** (1 / VIEW.c / VIEW.z) / VIEW.nbb
    gamma = 23 * (p2 + 0.305) * t / (23 * p1 + 11 * t * math.cos(h) + 108 * t * math.sin(h))
    a, b = gamma * math.cos(h), gamma * math.sin(h)
    adapted = ((460 * p2 + 451 * a + 288 * b) / 1403, (460 * p2 - 891 * a - 261 * b) / 1403,
               (460 * p2 - 220 * a - 6300 * b) / 1403)
    rgb = []
    for value, d in zip(adapted, VIEW.rgb_d):
        base = max(0, 27.13 * abs(value) / (400 - abs(value)))
        rgb.append(math.copysign(100 / VIEW.fl * base ** (1 / 0.42), value) / d)
    return times(CAT16_INVERSE, rgb)


def channel(linear):
    v = linear / 100
    v = 12.92 * v if v <= 0.0031308 else 1.055 * v ** (1 / 2.4) - 0.055
    return min(255, max(0, round(v * 255)))


def color(hue, chroma, tone):
    """The sRGB color with this hue and tone and as much of the chroma as sRGB can show."""
    if tone <= 0:
        return "#000000"
    if tone >= 100:
        return "#FFFFFF"
    y = y_from_tone(tone)

    def linear_rgb(c):
        low, high = 0.0, 100.0
        for _ in range(60):
            j = (low + high) / 2
            xyz = xyz_from_jch(j, c, hue)
            low, high = (j, high) if xyz[1] < y else (low, j)
        rgb = times(RGB_FROM_XYZ, xyz)
        fits = abs(xyz[1] - y) < 0.01 and all(-0.01 <= v <= 100.01 for v in rgb)
        return rgb if fits else None

    best = linear_rgb(chroma)
    if best is None:
        low, high, best = 0.0, chroma, (y, y, y)
        for _ in range(40):
            middle = (low + high) / 2
            rgb = linear_rgb(middle)
            if rgb is None:
                high = middle
            else:
                low, best = middle, rgb
    return "#%02X%02X%02X" % tuple(channel(v) for v in best)


def hct(hex_color):
    def linear(v):
        v /= 255
        return 100 * (v / 12.92 if v <= 0.040449936 else ((v + 0.055) / 1.055) ** 2.4)
    xyz = times(XYZ_FROM_RGB, [linear(int(hex_color[i:i + 2], 16)) for i in (1, 3, 5)])
    return (*hue_chroma(xyz), tone_from_y(xyz[1]))


# --- Schemes -----------------------------------------------------------------------------------

# Role: (palette, light tone, dark tone), in the order of Compose's ColorScheme.
# P primary, S secondary, T tertiary, N neutral, V neutral variant, E error.
ROLES = {
    "primary": ("P", 40, 80), "onPrimary": ("P", 100, 20),
    "primaryContainer": ("P", 90, 30), "onPrimaryContainer": ("P", 30, 90),
    "inversePrimary": ("P", 80, 40),
    "secondary": ("S", 40, 80), "onSecondary": ("S", 100, 20),
    "secondaryContainer": ("S", 90, 30), "onSecondaryContainer": ("S", 30, 90),
    "tertiary": ("T", 40, 80), "onTertiary": ("T", 100, 20),
    "tertiaryContainer": ("T", 90, 30), "onTertiaryContainer": ("T", 30, 90),
    "background": ("N", 98, 6), "onBackground": ("N", 10, 90),
    "surface": ("N", 98, 6), "onSurface": ("N", 10, 90),
    "surfaceVariant": ("V", 90, 30), "onSurfaceVariant": ("V", 30, 80),
    "surfaceTint": ("P", 40, 80),
    "inverseSurface": ("N", 20, 90), "inverseOnSurface": ("N", 95, 20),
    "error": ("E", 40, 80), "onError": ("E", 100, 20),
    "errorContainer": ("E", 90, 30), "onErrorContainer": ("E", 30, 90),
    "outline": ("V", 50, 60), "outlineVariant": ("V", 80, 30), "scrim": ("N", 0, 0),
    "surfaceBright": ("N", 98, 24), "surfaceDim": ("N", 87, 6),
    "surfaceContainer": ("N", 94, 12), "surfaceContainerHigh": ("N", 92, 17),
    "surfaceContainerHighest": ("N", 90, 22), "surfaceContainerLow": ("N", 96, 10),
    "surfaceContainerLowest": ("N", 100, 4),
    "primaryFixed": ("P", 90, 90), "primaryFixedDim": ("P", 80, 80),
    "onPrimaryFixed": ("P", 10, 10), "onPrimaryFixedVariant": ("P", 30, 30),
    "secondaryFixed": ("S", 90, 90), "secondaryFixedDim": ("S", 80, 80),
    "onSecondaryFixed": ("S", 10, 10), "onSecondaryFixedVariant": ("S", 30, 30),
    "tertiaryFixed": ("T", 90, 90), "tertiaryFixedDim": ("T", 80, 80),
    "onTertiaryFixed": ("T", 10, 10), "onTertiaryFixedVariant": ("T", 30, 30),
}
ERROR = (25, 84)


def light_scheme(palettes, shift=0):
    """Role to hex color. `palettes` maps P, S, T, N and V to (hue, chroma)."""
    def tone(role, normal):
        # Text on a strong color stays white, and "fixed" colors are the same in both schemes.
        fixed = role.startswith("on") or "Fixed" in role or normal < 40
        return normal if fixed else normal + shift
    palettes = {"E": ERROR, **palettes}
    return {role: color(*palettes[p], tone(role, light)) for role, (p, light, _) in ROLES.items()}


def dark_scheme(palettes):
    palettes = {"E": ERROR, **palettes}
    return {role: color(*palettes[p], dark) for role, (p, _, dark) in ROLES.items()}


def self_test():
    """Material's Tonal Spot scheme for the baseline seed #6750A4, as the Material Theme Builder gives it."""
    hue = hct("#6750A4")[0]
    baseline = {"P": (hue, 36), "S": (hue, 16), "T": (hue + 60, 24), "N": (hue, 6), "V": (hue, 8)}
    light, dark = light_scheme(baseline), dark_scheme(baseline)
    expected = [(light, "primary", "#65558F"), (light, "primaryContainer", "#E9DDFF"), (light, "secondary", "#625B71"),
                (light, "tertiary", "#7E5260"), (light, "error", "#BA1A1A"), (light, "surface", "#FDF7FF"),
                (light, "outline", "#7A757F"), (dark, "primary", "#CFBDFE"), (dark, "surface", "#141318")]
    for scheme, role, wanted in expected:
        off = max(abs(int(scheme[role][i:i + 2], 16) - int(wanted[i:i + 2], 16)) for i in (1, 3, 5))
        assert off <= 1, f"{role}: {scheme[role]}, expected {wanted}"


# --- Output ------------------------------------------------------------------------------------

def kotlin(name, function, scheme):
    lines = "".join(f"    {role} = Color(0xFF{value[1:]}),\n" for role, value in scheme.items())
    return f"internal val {name}: ColorScheme = {function}(\n{lines})\n"


def css(light, dark):
    """The recipe web page's colors (RC-44), as custom properties named after the roles it uses."""
    def properties(scheme, indent):
        return "".join(f"{indent}--{role}: {scheme[role]};\n" for role in WEB_ROLES)
    return (":root {\n" + properties(light, "  ") + "}\n@media (prefers-color-scheme: dark) {\n  :root {\n"
            + properties(dark, "    ") + "  }\n}\n")


def replace(path, pattern, new):
    text, count = re.subn(pattern, lambda _: new, path.read_text(), flags=re.DOTALL)
    assert count == 1, f"{path}: expected one place to write to, found {count}"
    path.write_text(text)


def main():
    self_test()
    light, dark = light_scheme(LIGHT, LIGHT_SHIFT), dark_scheme(DARK)
    replace(THEME, r"(?<=// Generated by design/colors/generate\.py\.\n).*?(?=// End of generated colors\.)",
            kotlin("LightColors", "lightColorScheme", light) + "\n" + kotlin("DarkColors", "darkColorScheme", dark))
    for folder, is_dark in ANDROID_LAUNCH.items():
        replace(ROOT / f"app/androidApp/src/main/res/{folder}/launch_colors.xml",
                r'(?<=name="launch_background">)#\w{6}', (light, dark)[is_dark]["background"])
    replace(WEB_PAGE, r"(?<=/\* Generated by design/colors/generate\.py\. \*/\n).*?(?=/\* End of generated colors\. \*/)",
            css(light, dark))
    ios = json.loads(IOS_LAUNCH.read_text())
    for entry in ios["colors"]:
        background = (dark if "appearances" in entry else light)["background"]
        for channel_name, i in (("red", 1), ("green", 3), ("blue", 5)):
            entry["color"]["components"][channel_name] = "0x" + background[i:i + 2]
    IOS_LAUNCH.write_text(json.dumps(ios, indent=2, separators=(",", " : ")) + "\n")


if __name__ == "__main__":
    main()
