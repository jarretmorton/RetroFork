"""Material 3 tonal palettes from the icon's amber, generated rather than hand-picked.

Tones are L* in CIELAB, which tracks Material's tone closely enough for a UI and needs no
CAM16 implementation. Chroma is reduced until the colour is inside sRGB, which is what keeps
the light tones from clipping to something muddy.
"""
import math

def _srgb_to_linear(c):
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4

def _linear_to_srgb(c):
    return 12.92 * c if c <= 0.0031308 else 1.055 * (c ** (1 / 2.4)) - 0.055

WHITE = (0.95047, 1.0, 1.08883)

def rgb_to_lab(r, g, b):
    r, g, b = (_srgb_to_linear(v / 255) for v in (r, g, b))
    x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / WHITE[0]
    y = (0.2126 * r + 0.7152 * g + 0.0722 * b) / WHITE[1]
    z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / WHITE[2]
    f = lambda t: t ** (1 / 3) if t > 0.008856 else (7.787 * t + 16 / 116)
    fx, fy, fz = f(x), f(y), f(z)
    return 116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)

def lab_to_rgb(L, a, bb):
    fy = (L + 16) / 116
    fx, fz = fy + a / 500, fy - bb / 200
    g = lambda t: t ** 3 if t ** 3 > 0.008856 else (t - 16 / 116) / 7.787
    x, y, z = g(fx) * WHITE[0], g(fy) * WHITE[1], g(fz) * WHITE[2]
    r = 3.2406 * x - 1.5372 * y - 0.4986 * z
    gg = -0.9689 * x + 1.8758 * y + 0.0415 * z
    b = 0.0557 * x - 0.2040 * y + 1.0570 * z
    return [_linear_to_srgb(v) for v in (r, gg, b)]

def in_gamut(rgb):
    return all(-0.001 <= v <= 1.001 for v in rgb)

def tone(hue_deg, chroma, tone_value):
    """One stop on a tonal ramp, chroma-reduced until it fits in sRGB."""
    h = math.radians(hue_deg)
    c = chroma
    while c >= 0:
        rgb = lab_to_rgb(tone_value, c * math.cos(h), c * math.sin(h))
        if in_gamut(rgb):
            return "%02X%02X%02X" % tuple(max(0, min(255, round(v * 255))) for v in rgb)
        c -= 0.5
    return "%02X%02X%02X" % ((255, 255, 255) if tone_value > 50 else (0, 0, 0))

SEED = (0xFF, 0xB5, 0x2E)
L, a, b = rgb_to_lab(*SEED)
HUE = math.degrees(math.atan2(b, a)) % 360

# Chromas follow Material's defaults for a seeded scheme.
PALETTES = {
    "P": (HUE, 72),        # primary — the amber, saturated hard so it survives darkening
    "S": (HUE, 24),        # secondary — the same hue, quietened
    "T": (HUE + 60, 24),   # tertiary — a step round the wheel
    "N": (HUE, 4),         # neutral — warm, because the seed is warm
    "NV": (HUE, 8),        # neutral variant
    "E": (25, 84),         # error — Material's red, not derived from the seed
}

def t(palette, value):
    hue, chroma = PALETTES[palette]
    return tone(hue, chroma, value)

LIGHT = {
    "primary": t("P", 50), "onPrimary": t("P", 100),
    "primaryContainer": t("P", 90), "onPrimaryContainer": t("P", 10),
    "secondary": t("S", 40), "onSecondary": t("S", 100),
    "secondaryContainer": t("S", 90), "onSecondaryContainer": t("S", 10),
    "tertiary": t("T", 40), "onTertiary": t("T", 100),
    "tertiaryContainer": t("T", 90), "onTertiaryContainer": t("T", 10),
    "error": t("E", 40), "onError": t("E", 100),
    "errorContainer": t("E", 90), "onErrorContainer": t("E", 10),
    "background": t("N", 99), "onBackground": t("N", 10),
    "surface": t("N", 99), "onSurface": t("N", 10),
    "surfaceVariant": t("NV", 90), "onSurfaceVariant": t("NV", 30),
    "outline": t("NV", 50), "outlineVariant": t("NV", 80),
    "inverseSurface": t("N", 20), "inverseOnSurface": t("N", 95),
    "inversePrimary": t("P", 80), "surfaceTint": t("P", 50),
    "scrim": "000000", "shadow": "000000", "primaryInverse": t("P", 80),
    # The surface container family. Compose falls back to Material's baseline purple for any
    # role a scheme leaves unset, which is what put a lavender bar above a cream page.
    "surfaceDim": t("N", 87), "surfaceBright": t("N", 98),
    "surfaceContainerLowest": t("N", 100), "surfaceContainerLow": t("N", 96),
    "surfaceContainer": t("N", 94), "surfaceContainerHigh": t("N", 92),
    "surfaceContainerHighest": t("N", 90),
}

DARK = {
    "primary": t("P", 80), "onPrimary": t("P", 20),
    "primaryContainer": t("P", 30), "onPrimaryContainer": t("P", 90),
    "secondary": t("S", 80), "onSecondary": t("S", 20),
    "secondaryContainer": t("S", 30), "onSecondaryContainer": t("S", 90),
    "tertiary": t("T", 80), "onTertiary": t("T", 20),
    "tertiaryContainer": t("T", 30), "onTertiaryContainer": t("T", 90),
    "error": t("E", 80), "onError": t("E", 20),
    "errorContainer": t("E", 30), "onErrorContainer": t("E", 90),
    "background": t("N", 10), "onBackground": t("N", 90),
    "surface": t("N", 10), "onSurface": t("N", 90),
    "surfaceVariant": t("NV", 30), "onSurfaceVariant": t("NV", 80),
    "outline": t("NV", 60), "outlineVariant": t("NV", 30),
    "inverseSurface": t("N", 90), "inverseOnSurface": t("N", 20),
    "inversePrimary": t("P", 40), "surfaceTint": t("P", 80),
    "scrim": "000000", "shadow": "000000", "primaryInverse": t("P", 40),
    "surfaceDim": t("N", 6), "surfaceBright": t("N", 24),
    "surfaceContainerLowest": t("N", 4), "surfaceContainerLow": t("N", 10),
    "surfaceContainer": t("N", 12), "surfaceContainerHigh": t("N", 17),
    "surfaceContainerHighest": t("N", 22),
}

if __name__ == "__main__":
    print(f"seed #{'%02X%02X%02X' % SEED}  hue {HUE:.1f}  L* {L:.1f}")
    for name, table in (("light", LIGHT), ("dark", DARK)):
        print(f"-- {name}: primary #{table['primary']}  surface #{table['surface']}  "
              f"onSurface #{table['onSurface']}  surfaceVariant #{table['surfaceVariant']}")
