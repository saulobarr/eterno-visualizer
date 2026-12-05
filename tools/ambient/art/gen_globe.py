"""Eterno original snow globe: inner scene, glass (front layer) and turned wooden base.

The inner scene is square; rasterize.py cuts it to the globe circle (cairosvg does
not apply clipPath reliably). Globe circle: centre (300, 300), radius 290 in a 600x600
sprite. Cabin window centres are listed in WINDOWS for the light set in Kotlin.

Usage: python3 -I tools/ambient/art/gen_globe.py
"""
import math, os, random

HERE = os.path.dirname(os.path.abspath(__file__))
WINDOWS = [(262, 402), (300, 402), (348, 396)]

def pine(x, base, h, rnd, snow=True):
    out = [f'<rect x="{x-4:.0f}" y="{base-h*.12:.0f}" width="8" height="{h*.12:.0f}" fill="#3A281C"/>']
    tiers = 4
    for i in range(tiers):
        top = base - h + i * h * .2
        half = h * (.16 + .1 * i)
        bottom = top + h * .34
        g = ["#16382A", "#1B4232", "#204C3A", "#245541"][i]
        out.append(f'<path d="M{x} {top:.1f} L{x-half:.1f} {bottom:.1f} Q{x} {bottom + 6:.1f} {x+half:.1f} {bottom:.1f} Z" fill="{g}"/>')
        if snow:
            out.append(f'<path d="M{x} {top:.1f} L{x-half*.55:.1f} {top + h*.19:.1f} Q{x} {top + h*.15:.1f} {x+half*.4:.1f} {top + h*.17:.1f} Z" fill="#EEF4FA" opacity=".9"/>')
    return "\n".join(out)

def scene():
    rnd = random.Random(3)
    b = ['<defs>',
         '<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0E1A33"/>'
         '<stop offset=".55" stop-color="#1F3557"/><stop offset="1" stop-color="#3B5679"/></linearGradient>',
         '<linearGradient id="snowA" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#F4F8FC"/><stop offset="1" stop-color="#B9CADD"/></linearGradient>',
         '<linearGradient id="snowB" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#DCE7F2"/><stop offset="1" stop-color="#8FA6C0"/></linearGradient>',
         '<linearGradient id="wall" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#7A3E2A"/><stop offset="1" stop-color="#4A2418"/></linearGradient>',
         '<radialGradient id="win" cx="50%" cy="50%" r="60%"><stop offset="0" stop-color="#FFF0C2"/><stop offset="1" stop-color="#F0A848"/></radialGradient>',
         '<radialGradient id="halo" cx="50%" cy="50%" r="50%"><stop offset="0" stop-color="#FFC56E" stop-opacity=".55"/><stop offset="1" stop-color="#FFC56E" stop-opacity="0"/></radialGradient>',
         '<radialGradient id="moon" cx="50%" cy="50%" r="50%"><stop offset="0" stop-color="#FFF6DE"/><stop offset=".6" stop-color="#F3E3B8"/><stop offset="1" stop-color="#F3E3B8" stop-opacity="0"/></radialGradient>',
         '</defs>',
         '<rect width="600" height="600" fill="url(#sky)"/>']
    for _ in range(40):
        x, y = rnd.uniform(40, 560), rnd.uniform(40, 300)
        b.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{rnd.uniform(.6, 1.6):.1f}" fill="#FFFFFF" opacity="{rnd.uniform(.35, .9):.2f}"/>')
    b.append('<circle cx="420" cy="150" r="46" fill="url(#moon)" opacity=".8"/><circle cx="420" cy="150" r="20" fill="#FFF6DE"/>')
    # far hills
    b.append('<path d="M0 360 Q120 300 230 340 Q330 290 450 332 Q540 300 600 330 L600 600 L0 600 Z" fill="url(#snowB)"/>')
    for x in (90, 140, 470, 520, 555):
        b.append(pine(x, 350 + rnd.uniform(-8, 8), rnd.uniform(46, 62), rnd))
    # cabin
    b.append('<rect x="236" y="364" width="140" height="70" fill="url(#wall)"/>')
    for yy in range(372, 434, 10):
        b.append(f'<line x1="236" y1="{yy}" x2="376" y2="{yy}" stroke="#2E160E" stroke-width="1.4" opacity=".55"/>')
    b.append('<path d="M222 370 L306 316 L390 370 Z" fill="#3A1F16"/>')
    b.append('<path d="M218 372 L306 312 L394 372 L380 372 Q306 330 232 372 Z" fill="url(#snowA)"/>')
    b.append('<rect x="340" y="318" width="16" height="34" fill="#4A2418"/><rect x="336" y="312" width="24" height="8" fill="#EEF4FA"/>')
    for x, y in WINDOWS:
        b.append(f'<circle cx="{x}" cy="{y}" r="34" fill="url(#halo)"/>')
    for x, y in WINDOWS[:2]:
        b.append(f'<rect x="{x-13}" y="{y-13}" width="26" height="26" fill="url(#win)" stroke="#2E160E" stroke-width="3"/>')
        b.append(f'<line x1="{x}" y1="{y-13}" x2="{x}" y2="{y+13}" stroke="#2E160E" stroke-width="2"/>')
    x, y = WINDOWS[2]
    b.append(f'<rect x="{x-12}" y="{y-20}" width="24" height="38" fill="url(#win)" stroke="#2E160E" stroke-width="3"/>')  # door
    b.append(f'<circle cx="{x-10}" cy="{y-26}" r="6" fill="none" stroke="#1F5C42" stroke-width="4"/>')
    # foreground snow, a sled and pines
    b.append('<path d="M0 430 Q150 410 300 436 Q450 456 600 424 L600 600 L0 600 Z" fill="url(#snowA)"/>')
    b.append('<path d="M0 470 Q200 452 330 474 Q470 496 600 470" stroke="#9FB4CC" stroke-width="3" fill="none" opacity=".6"/>')
    b.append(pine(170, 450, 120, rnd))
    b.append(pine(440, 456, 136, rnd))
    b.append(pine(498, 470, 96, rnd))
    b.append('<path d="M392 470 l40 0 q8 0 8 -8 M396 470 l0 -8 l36 0 l0 8" stroke="#8E211B" stroke-width="4" fill="none" stroke-linecap="round"/>')
    # lamp post with a warm lamp
    b.append('<rect x="206" y="380" width="5" height="64" fill="#1B1F24"/><circle cx="208.5" cy="378" r="7" fill="url(#win)"/>')
    b.append('<circle cx="208.5" cy="378" r="26" fill="url(#halo)"/>')
    # inner shading towards the glass edge (the circle cut happens in rasterize.py)
    b.append('<radialGradient id="edge" cx="50%" cy="50%" r="50%"><stop offset=".72" stop-color="#000" stop-opacity="0"/>'
             '<stop offset="1" stop-color="#050A18" stop-opacity=".55"/></radialGradient>')
    b.append('<circle cx="300" cy="300" r="292" fill="url(#edge)"/>')
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 600 600" width="600" height="600">\n'
            '<!-- Eterno original: snow globe inner scene. Circle (300,300) r=290; windows ' + str(WINDOWS) + ' -->\n'
            + "\n".join(b) + "\n</svg>\n")

def glass():
    b = ['<defs>',
         '<radialGradient id="tint" cx="50%" cy="50%" r="50%"><stop offset="0" stop-color="#BFD8FF" stop-opacity="0"/>'
         '<stop offset=".8" stop-color="#BFD8FF" stop-opacity=".05"/><stop offset=".97" stop-color="#DDEBFF" stop-opacity=".28"/>'
         '<stop offset="1" stop-color="#FFFFFF" stop-opacity=".0"/></radialGradient>',
         '<linearGradient id="spec" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFFFFF" stop-opacity=".55"/>'
         '<stop offset="1" stop-color="#FFFFFF" stop-opacity="0"/></linearGradient>',
         '<linearGradient id="warm" x1="1" y1="1" x2="0" y2="0"><stop offset="0" stop-color="#FFD39A" stop-opacity=".45"/>'
         '<stop offset="1" stop-color="#FFD39A" stop-opacity="0"/></linearGradient>',
         '</defs>',
         '<circle cx="300" cy="300" r="291" fill="url(#tint)"/>',
         '<circle cx="300" cy="300" r="290" fill="none" stroke="#E8F1FF" stroke-opacity=".35" stroke-width="2.5"/>',
         # big soft window reflection, upper left
         '<path d="M96 210 A220 220 0 0 1 250 64 Q200 96 170 140 Q136 186 120 246 Z" fill="url(#spec)"/>',
         '<path d="M150 118 A190 190 0 0 1 196 84" stroke="#FFFFFF" stroke-opacity=".7" stroke-width="6" stroke-linecap="round" fill="none"/>',
         '<circle cx="132" cy="166" r="7" fill="#FFFFFF" opacity=".75"/>',
         # warm reflection of the room light, lower right
         '<path d="M500 420 A230 230 0 0 1 380 548 Q440 520 470 476 Q494 444 500 420 Z" fill="url(#warm)"/>',
         '<path d="M86 400 A230 230 0 0 0 150 500" stroke="#FFFFFF" stroke-opacity=".18" stroke-width="10" stroke-linecap="round" fill="none"/>']
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 600 600" width="600" height="600">\n'
            '<!-- Eterno original: snow globe glass (front layer), same circle as the scene. -->\n' + "\n".join(b) + "\n</svg>\n")

def base():
    b = ['<defs>',
         '<linearGradient id="wood" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#2A140C"/><stop offset=".3" stop-color="#6B3A22"/>'
         '<stop offset=".45" stop-color="#8A5233"/><stop offset=".7" stop-color="#4E2716"/><stop offset="1" stop-color="#1E0E08"/></linearGradient>',
         '<linearGradient id="brass" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#6E5022"/><stop offset=".35" stop-color="#E9CD8A"/>'
         '<stop offset=".55" stop-color="#C9A25A"/><stop offset="1" stop-color="#5A3F18"/></linearGradient>',
         '<linearGradient id="plate" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#F0D898"/><stop offset="1" stop-color="#A47E3C"/></linearGradient>',
         '</defs>']
    # brass collar holding the glass (top ellipse), then the turned wood flaring out
    b.append('<ellipse cx="320" cy="34" rx="200" ry="24" fill="url(#brass)"/>')
    b.append('<path d="M120 34 L520 34 L520 58 Q320 84 120 58 Z" fill="url(#brass)"/>')
    b.append('<path d="M128 58 Q320 84 512 58 L560 168 Q320 206 80 168 Z" fill="url(#wood)"/>')
    b.append('<path d="M80 168 Q320 206 560 168 L580 196 Q320 238 60 196 Z" fill="url(#brass)"/>')
    b.append('<path d="M60 196 Q320 238 580 196 L590 222 Q320 266 50 222 Z" fill="url(#wood)"/>')
    b.append('<path d="M150 70 Q320 96 490 70" stroke="#C88F5E" stroke-width="2" fill="none" opacity=".35"/>')
    # plaque with a small holly ornament
    b.append('<path d="M250 108 L390 108 Q396 132 390 156 L250 156 Q244 132 250 108 Z" fill="url(#plate)"/>')
    b.append('<path d="M250 108 L390 108 Q396 132 390 156 L250 156 Q244 132 250 108 Z" fill="none" stroke="#6E5022" stroke-width="2"/>')
    b.append('<path d="M320 132 q-26 -16 -40 -4 q12 2 14 10 q10 -10 26 -6 Z" fill="#1F5C42"/>')
    b.append('<path d="M320 132 q26 -16 40 -4 q-12 2 -14 10 q-10 -10 -26 -6 Z" fill="#1F5C42"/>')
    b.append('<circle cx="314" cy="134" r="5" fill="#B8322A"/><circle cx="326" cy="134" r="5" fill="#B8322A"/><circle cx="320" cy="126" r="5" fill="#B8322A"/>')
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 270" width="640" height="270">\n'
            '<!-- Eterno original: snow globe base. Collar centre (320, 34), glass sits on it. -->\n' + "\n".join(b) + "\n</svg>\n")

if __name__ == "__main__":
    for name, fn in (("globe_scene", scene), ("globe_glass", glass), ("globe_base", base)):
        open(os.path.join(HERE, name + ".svg"), "w").write(fn())
        print(name)
