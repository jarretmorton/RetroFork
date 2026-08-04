import os, subprocess
from PIL import Image  # pip install Pillow

RES = 'lemuroid-app/src/main/res'
SCRATCH = os.environ.get('RETROFORK_SCRATCH', '/tmp/retrofork-icons')

# Greys taken off the app's own neutral ramp (tools/gen_palette.py, hue 77) rather than being
# neutral. Drawn neutral originally, when the app had no palette to match; once the app's
# surfaces became warm the icon read cool and blue beside them on the home screen.
#
# Still one grey inverted between the two variants, not two different materials — that pairing
# was drawn and declined.
LIGHT_TOP, LIGHT_BOT, LIGHT_MID = '#FFFBF2E8', '#FFDFD6CC', '#EDE4DA'
DARK_TOP,  DARK_BOT,  DARK_MID  = '#FF433D35', '#FF2F2922', '#39332B'
SCR_TOP, SCR_BOT = '#FFFFB52E', '#FFF2900C'
FORK = '#FFC77406'

def rrect(x, y, w, h, r):
    return (f"M{x+r},{y} h{w-2*r} a{r},{r} 0 0 1 {r},{r} v{h-2*r} a{r},{r} 0 0 1 {-r},{r} "
            f"h{-(w-2*r)} a{r},{r} 0 0 1 {-r},{-r} v{-(h-2*r)} a{r},{r} 0 0 1 {r},{-r} z")

def circle(cx, cy, r):
    return f"M{cx-r},{cy} a{r},{r} 0 1 0 {2*r},0 a{r},{r} 0 1 0 {-2*r},0 z"

DEVICE = rrect(33, 24, 42, 60, 8)
SCREEN = rrect(38, 29, 32, 27, 3)

# The D-pad no longer sits in the middle: it moved left to make room for a face button, so the
# icon carries the same pair the bottom navigation bar does. Across the device's 42 of width that
# is 6 margin, 15 of D-pad, 7 of gap, 8 of button, 6 margin — symmetric to within a rounding.
DPAD_H = rrect(39, 65, 15, 5.4, 1.8)
DPAD_V = rrect(43.8, 60.2, 5.4, 15, 1.8)
BUTTON = circle(65, 67.7, 4)

# The git-fork glyph: two branches off one trunk.
FORK_ARMS = "M48.5,38.4 v1.6 a3,3 0 0 0 3,3 h5 a3,3 0 0 0 3,-3 v-1.6"
FORK_STEM = "M54,43.2 v4.6"
FORK_NODES = [(48.5, 36.6), (59.5, 36.6), (54, 49.4)]

def grad(top, bot, y0, y1):
    return (f'    <aapt:attr name="android:fillColor">\n'
            f'      <gradient android:type="linear" android:startX="54" android:startY="{y0}"\n'
            f'          android:endX="54" android:endY="{y1}">\n'
            f'        <item android:offset="0" android:color="{top}"/>\n'
            f'        <item android:offset="1" android:color="{bot}"/>\n'
            f'      </gradient>\n'
            f'    </aapt:attr>\n')

def foreground(device_top, device_bot, dpad_colour):
    p = ['<?xml version="1.0" encoding="utf-8"?>',
         '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
         '    xmlns:aapt="http://schemas.android.com/aapt"',
         '    android:width="108dp" android:height="108dp"',
         '    android:viewportWidth="108" android:viewportHeight="108">',
         '',
         '  <!-- Generated. See docs/status.md; edit the generator, not this file. -->',
         '',
         f'  <path android:pathData="{DEVICE}">',
         grad(device_top, device_bot, 24, 84).rstrip('\n'),
         '  </path>',
         f'  <path android:pathData="{SCREEN}">',
         grad(SCR_TOP, SCR_BOT, 29, 56).rstrip('\n'),
         '  </path>',
         f'  <path android:pathData="{FORK_ARMS}" android:strokeColor="{FORK}" android:strokeAlpha="0.62"',
         '      android:strokeWidth="1.9" android:strokeLineCap="round" android:strokeLineJoin="round"/>',
         f'  <path android:pathData="{FORK_STEM}" android:strokeColor="{FORK}" android:strokeAlpha="0.62"',
         '      android:strokeWidth="1.9" android:strokeLineCap="round"/>']
    for cx, cy in FORK_NODES:
        p.append(f'  <path android:pathData="{circle(cx, cy, 1.5)}" android:strokeColor="{FORK}"')
        p.append('      android:strokeAlpha="0.62" android:strokeWidth="1.9"/>')
    p.append(f'  <path android:pathData="{DPAD_H}" android:fillColor="{dpad_colour}"/>')
    p.append(f'  <path android:pathData="{DPAD_V}" android:fillColor="{dpad_colour}"/>')
    p.append(f'  <path android:pathData="{BUTTON}" android:fillColor="{dpad_colour}"/>')
    p.append('</vector>')
    return '\n'.join(p) + '\n'

# The fork on its own, for use inside the app. Same geometry and the same 1.9 stroke as the glyph
# on the icon's screen, so the two cannot drift; the viewport is cropped to the glyph's bounding
# box (stroke included) and a group shifts it back to the origin, which is the only way to trim a
# vector drawable — there is no viewBox offset.
FORK_X0, FORK_Y0 = 46.05, 34.15
FORK_W, FORK_H = 15.9, 17.7

FORK_ONLY = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{FORK_W * 3:.1f}dp" android:height="{FORK_H * 3:.1f}dp"
    android:viewportWidth="{FORK_W}" android:viewportHeight="{FORK_H}">

  <!-- Generated. See docs/status.md; edit the generator, not this file. -->

  <group android:translateX="{-FORK_X0}" android:translateY="{-FORK_Y0}">
    <path android:pathData="{FORK_ARMS}" android:strokeColor="#FF000000"
        android:strokeWidth="1.9" android:strokeLineCap="round" android:strokeLineJoin="round"/>
    <path android:pathData="{FORK_STEM}" android:strokeColor="#FF000000"
        android:strokeWidth="1.9" android:strokeLineCap="round"/>
''' + '\n'.join(
    f'    <path android:pathData="{circle(cx, cy, 1.5)}" android:strokeColor="#FF000000"\n'
    f'        android:strokeWidth="1.9"/>' for cx, cy in FORK_NODES
) + '''
  </group>
</vector>
'''

MONO = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108"
    android:tint="?android:attr/colorControlNormal">

  <!-- Generated. One silhouette, tinted by the launcher for themed icons. -->

  <path android:pathData="{DEVICE}" android:fillColor="#FF000000"/>
  <path android:pathData="{SCREEN}" android:fillColor="#FF000000" android:fillAlpha="0"/>
  <path android:pathData="{SCREEN}" android:strokeColor="#FF000000" android:strokeWidth="0"/>
</vector>
'''

def adaptive(bg_colour_res, fg_res):
    return f'''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/{bg_colour_res}"/>
    <foreground android:drawable="@drawable/{fg_res}"/>
    <monochrome android:drawable="@drawable/ic_retrofork_mono"/>
</adaptive-icon>
'''

os.makedirs(SCRATCH, exist_ok=True)
os.makedirs(f'{RES}/drawable', exist_ok=True)
# "Dark" = dark background, light device. "Light" = light background, dark device.
open(f'{RES}/drawable/ic_retrofork_fg_dark.xml', 'w').write(
    foreground(LIGHT_TOP, LIGHT_BOT, '#FF3B352E'))
open(f'{RES}/drawable/ic_retrofork_fg_light.xml', 'w').write(
    foreground(DARK_TOP, DARK_BOT, '#FFE7E2DB'))
open(f'{RES}/drawable/ic_retrofork_mono.xml', 'w').write(MONO)
open(f'{RES}/drawable/ic_retrofork_fork.xml', 'w').write(FORK_ONLY)

os.makedirs(f'{RES}/mipmap-anydpi-v26', exist_ok=True)
open(f'{RES}/mipmap-anydpi-v26/ic_retrofork_dark.xml', 'w').write(
    adaptive('ic_retrofork_bg_dark', 'ic_retrofork_fg_dark'))
open(f'{RES}/mipmap-anydpi-v26/ic_retrofork_light.xml', 'w').write(
    adaptive('ic_retrofork_bg_light', 'ic_retrofork_fg_light'))

# Legacy raster icons for API 23-25, which predate adaptive icons.
def master_svg(bg_top, bg_bot, dev_top, dev_bot, dpad):
    nodes = '\n'.join(
        f'<circle cx="{cx}" cy="{cy}" r="1.5" fill="none" stroke="{FORK[3:] and "#"+FORK[3:]}" '
        f'stroke-opacity="0.62" stroke-width="1.9"/>' for cx, cy in FORK_NODES)
    f = '#' + FORK[3:]
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108">
<defs>
<linearGradient id="bg" x1="0" y1="0" x2="0" y2="1">
<stop offset="0" stop-color="#{bg_top[3:]}"/><stop offset="1" stop-color="#{bg_bot[3:]}"/></linearGradient>
<linearGradient id="dev" x1="0" y1="0" x2="0" y2="1">
<stop offset="0" stop-color="#{dev_top[3:]}"/><stop offset="1" stop-color="#{dev_bot[3:]}"/></linearGradient>
<linearGradient id="scr" x1="0" y1="0" x2="0" y2="1">
<stop offset="0" stop-color="#{SCR_TOP[3:]}"/><stop offset="1" stop-color="#{SCR_BOT[3:]}"/></linearGradient>
<clipPath id="m"><rect width="108" height="108" rx="24"/></clipPath>
</defs>
<g clip-path="url(#m)">
<rect width="108" height="108" fill="url(#bg)"/>
<path d="{DEVICE}" fill="url(#dev)"/>
<path d="{SCREEN}" fill="url(#scr)"/>
<path d="{FORK_ARMS}" fill="none" stroke="{f}" stroke-opacity="0.62" stroke-width="1.9"
  stroke-linecap="round" stroke-linejoin="round"/>
<path d="{FORK_STEM}" fill="none" stroke="{f}" stroke-opacity="0.62" stroke-width="1.9" stroke-linecap="round"/>
{nodes}
<path d="{DPAD_H}" fill="#{dpad[3:]}"/>
<path d="{DPAD_V}" fill="#{dpad[3:]}"/>
<path d="{BUTTON}" fill="#{dpad[3:]}"/>
</g>
</svg>
'''

variants = {
    'ic_retrofork_dark': master_svg(DARK_TOP, DARK_BOT, LIGHT_TOP, LIGHT_BOT, '#FF3B352E'),
    'ic_retrofork_light': master_svg(LIGHT_TOP, LIGHT_BOT, DARK_TOP, DARK_BOT, '#FFE7E2DB'),
}
densities = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}

for name, svg in variants.items():
    svg_path = f'{SCRATCH}/{name}.svg'
    open(svg_path, 'w').write(svg)
    for density, px in densities.items():
        out_dir = f'{RES}/mipmap-{density}'
        os.makedirs(out_dir, exist_ok=True)
        html = f'{SCRATCH}/{name}_{density}.html'
        open(html, 'w').write(
            f'<!doctype html><html><head><meta charset="utf-8"><style>html,body{{margin:0;padding:0;'
            f'background:transparent;overflow:hidden}}img{{display:block;width:{px}px;height:{px}px}}'
            f'</style></head><body><img src="{name}.svg"></body></html>')

        # This headless build's viewport comes out 87px shorter than --window-size, and it paints
        # only the viewport — which silently truncated every one of these icons to its top 55% for
        # eight builds. Render tall and crop rather than trusting the number: the page is anchored
        # top-left, so the first px rows are the icon however much overhead the window carries.
        shot = f'{SCRATCH}/{name}_{density}.png'
        subprocess.run([
            '/opt/pw-browsers/chromium-1194/chrome-linux/chrome', '--headless', '--disable-gpu',
            '--no-sandbox', '--hide-scrollbars', '--default-background-color=00000000',
            f'--window-size={px},{px + 200}', f'--screenshot={shot}',
            f'file://{html}'], capture_output=True)

        icon = Image.open(shot).convert('RGBA').crop((0, 0, px, px))
        if icon.getbbox() != (0, 0, px, px):
            raise SystemExit(f'{name} {density}: rendered short, got {icon.getbbox()}')
        icon.save(f'{out_dir}/{name}.png')
print("generated")
