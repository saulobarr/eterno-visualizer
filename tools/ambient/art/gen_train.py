"""Eterno original toy train set: locomotive, wagons, caboose, oval track and rug.

Writes SVGs next to this file. Track and rug are drawn in design pixels (1600x900
space) around their centre so the Kotlin ORBIT radii match exactly:
TRACK_RX / TRACK_RY are the rail centre line used by the cars.

Usage: python3 -I tools/ambient/art/gen_train.py
"""
import math, os, random

HERE = os.path.dirname(os.path.abspath(__file__))
TRACK_RX, TRACK_RY = 320.0, 74.0          # rail centre line, design px
K = TRACK_RY / TRACK_RX                   # perspective squash of the floor circle

DEFS = """
  <linearGradient id="enamelRed" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#D8473C"/><stop offset=".45" stop-color="#A82A22"/><stop offset="1" stop-color="#5E1410"/>
  </linearGradient>
  <linearGradient id="enamelGreen" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3E8A64"/><stop offset=".5" stop-color="#1F5C42"/><stop offset="1" stop-color="#0E2F21"/>
  </linearGradient>
  <linearGradient id="boiler" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#4A4F55"/><stop offset=".22" stop-color="#2A2E33"/><stop offset=".7" stop-color="#15181B"/><stop offset="1" stop-color="#08090A"/>
  </linearGradient>
  <linearGradient id="brass" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#F3DDA0"/><stop offset=".5" stop-color="#C9A25A"/><stop offset="1" stop-color="#7A5A26"/>
  </linearGradient>
  <linearGradient id="roof" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#2B2F33"/><stop offset="1" stop-color="#0E1012"/>
  </linearGradient>
  <radialGradient id="glow" cx="50%" cy="50%" r="60%">
    <stop offset="0" stop-color="#FFF1C4"/><stop offset=".6" stop-color="#F7C66A"/><stop offset="1" stop-color="#C9822E"/>
  </radialGradient>
  <radialGradient id="wheel" cx="40%" cy="35%" r="70%">
    <stop offset="0" stop-color="#D8473C"/><stop offset=".7" stop-color="#8E211B"/><stop offset="1" stop-color="#4A0F0C"/>
  </radialGradient>
"""

def svg(w, h, body, note):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}">\n'
            f'<!-- Eterno original: {note} -->\n<defs>{DEFS}</defs>\n{body}\n</svg>\n')

def wheel(cx, cy, r, spokes=8):
    out = [f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#121416"/>',
           f'<circle cx="{cx}" cy="{cy}" r="{r*.86:.1f}" fill="url(#wheel)"/>']
    for i in range(spokes):
        a = math.pi * 2 * i / spokes + .2
        out.append(f'<line x1="{cx}" y1="{cy}" x2="{cx + math.cos(a)*r*.8:.1f}" y2="{cy + math.sin(a)*r*.8:.1f}" '
                   f'stroke="#5E1410" stroke-width="{max(1.5, r*.09):.1f}"/>')
    out.append(f'<circle cx="{cx}" cy="{cy}" r="{r*.86:.1f}" fill="none" stroke="url(#brass)" stroke-width="{max(1.5, r*.07):.1f}"/>')
    out.append(f'<circle cx="{cx}" cy="{cy}" r="{r*.2:.1f}" fill="url(#brass)"/>')
    # highlight on the rim, upper-left (warm key light from the tree side)
    out.append(f'<path d="M{cx - r*.75:.1f} {cy - r*.3:.1f} A{r*.8:.1f} {r*.8:.1f} 0 0 1 {cx - r*.1:.1f} {cy - r*.8:.1f}" '
               f'stroke="#FFD9B0" stroke-width="{max(1, r*.06):.1f}" fill="none" opacity=".5"/>')
    return "\n".join(out)

def pinstripe(x0, y0, x1, y1, r=6):
    return (f'<rect x="{x0}" y="{y0}" width="{x1-x0}" height="{y1-y0}" rx="{r}" fill="none" '
            f'stroke="#E8C987" stroke-width="2" opacity=".85"/>')

def locomotive():
    W, H = 420, 260
    b = []
    # chassis
    b.append('<rect x="28" y="188" width="356" height="24" rx="4" fill="#15181B"/>')
    b.append('<rect x="28" y="188" width="356" height="5" fill="#3A3F45"/>')
    # cab (rear, left)
    b.append('<rect x="36" y="66" width="120" height="126" rx="6" fill="url(#enamelRed)"/>')
    b.append('<path d="M24 60 Q96 40 168 60 L168 74 L24 74 Z" fill="url(#roof)"/>')
    b.append('<rect x="58" y="88" width="76" height="52" rx="7" fill="url(#glow)"/>')
    b.append('<rect x="58" y="88" width="76" height="52" rx="7" fill="none" stroke="#4A0F0C" stroke-width="5"/>')
    b.append('<line x1="96" y1="88" x2="96" y2="140" stroke="#4A0F0C" stroke-width="4"/>')
    b.append(pinstripe(46, 150, 146, 184))
    # boiler
    b.append('<rect x="150" y="106" width="214" height="84" rx="38" fill="url(#boiler)"/>')
    b.append('<rect x="150" y="110" width="214" height="10" rx="5" fill="#6B7178" opacity=".45"/>')
    for x in (196, 252, 308):
        b.append(f'<rect x="{x}" y="104" width="9" height="88" rx="3" fill="url(#brass)"/>')
    # dome and sand box
    b.append('<path d="M226 108 Q226 80 252 80 Q278 80 278 108 Z" fill="url(#brass)"/>')
    b.append('<path d="M232 104 Q234 88 248 86" stroke="#FFF1C4" stroke-width="3" fill="none" opacity=".6"/>')
    # smokestack (flared), top at y ~ 44
    b.append('<path d="M318 108 L324 66 L310 46 L362 46 L348 66 L354 108 Z" fill="url(#boiler)"/>')
    b.append('<rect x="306" y="42" width="60" height="9" rx="3" fill="url(#brass)"/>')
    # smoke box front + headlamp
    b.append('<rect x="352" y="112" width="20" height="74" rx="6" fill="#0E1012"/>')
    b.append('<circle cx="374" cy="100" r="13" fill="url(#brass)"/>')
    b.append('<circle cx="377" cy="100" r="8" fill="url(#glow)"/>')
    # cow-catcher
    b.append('<path d="M366 192 L408 242 L358 242 Z" fill="url(#enamelRed)"/>')
    for i in range(4):
        x = 368 + i * 9
        b.append(f'<line x1="{x}" y1="196" x2="{x + 6 + i*2}" y2="240" stroke="#5E1410" stroke-width="2"/>')
    # wheels: three drivers + pony wheel, bottoms on y = 252
    for x in (98, 176, 254):
        b.append(wheel(x, 218, 34))
    b.append(wheel(334, 232, 20, 6))
    b.append('<line x1="98" y1="226" x2="254" y2="226" stroke="url(#brass)" stroke-width="7" stroke-linecap="round"/>')
    b.append('<circle cx="98" cy="226" r="5" fill="#7A5A26"/><circle cx="176" cy="226" r="5" fill="#7A5A26"/><circle cx="254" cy="226" r="5" fill="#7A5A26"/>')
    # wreath on the smoke box door: a small holly ring
    b.append('<circle cx="362" cy="150" r="12" fill="none" stroke="#1F5C42" stroke-width="6"/>')
    b.append('<circle cx="356" cy="160" r="3.2" fill="#D8473C"/><circle cx="363" cy="162" r="3.2" fill="#D8473C"/>')
    return svg(W, H, "\n".join(b), "toy locomotive, facing right. Rails at y=252; chimney top centre (336, 46).")

def wagon(kind):
    W, H = 300, 210
    b = []
    body = "url(#enamelGreen)" if kind == "gifts" else "url(#enamelRed)"
    b.append('<rect x="16" y="150" width="268" height="20" rx="4" fill="#15181B"/>')
    b.append(f'<rect x="24" y="96" width="252" height="60" rx="6" fill="{body}"/>')
    b.append(pinstripe(34, 106, 266, 146))
    b.append('<rect x="24" y="92" width="252" height="8" rx="3" fill="url(#brass)"/>')
    if kind == "gifts":
        boxes = [(44, 46, 70, 52, "#B8322A", "#F3DDA0"), (118, 28, 64, 70, "#F2EAD9", "#B8322A"),
                 (186, 52, 74, 46, "#1F5C42", "#E8C987"), (78, 12, 46, 36, "#C9A25A", "#8E211B")]
        for x, y, w, h, fill, ribbon in boxes:
            b.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="3" fill="{fill}"/>')
            b.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h*.18:.0f}" fill="#000" opacity=".12"/>')
            b.append(f'<rect x="{x + w/2 - 4:.0f}" y="{y}" width="8" height="{h}" fill="{ribbon}"/>')
            b.append(f'<path d="M{x + w/2:.0f} {y} q-14 -14 -18 -2 q4 8 18 2 q14 -14 18 -2 q-4 8 -18 2 Z" fill="{ribbon}"/>')
    else:  # a little fir tree with ornaments
        rnd = random.Random(5)
        b.append('<rect x="144" y="74" width="12" height="22" fill="#4A3020"/>')
        for i, (yy, half) in enumerate([(10, 26), (34, 42), (58, 58)]):
            g = ["#2A5E45", "#1F4B37", "#183D2D"][i]
            b.append(f'<path d="M150 {yy} L{150 - half} {yy + 40} Q150 {yy + 48} {150 + half} {yy + 40} Z" fill="{g}"/>')
        for _ in range(9):
            x = 150 + rnd.uniform(-44, 44); y = rnd.uniform(36, 92)
            if abs(x - 150) < (y - 8) * .62:
                b.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="4" fill="{rnd.choice(["#E8C987", "#D8473C", "#F2EAD9"])}"/>')
        b.append('<path d="M150 0 l4 9 l10 1 l-8 6 l3 10 l-9 -6 l-9 6 l3 -10 l-8 -6 l10 -1 Z" fill="url(#brass)"/>')
    for x in (66, 104, 196, 234):
        b.append(wheel(x, 186, 18, 6))
    b.append('<rect x="0" y="154" width="18" height="8" rx="3" fill="#3A3F45"/><rect x="282" y="154" width="18" height="8" rx="3" fill="#3A3F45"/>')
    return svg(W, H, "\n".join(b), f"toy wagon ({kind}), facing right. Rails at y=204.")

def caboose():
    W, H = 300, 230
    b = []
    b.append('<rect x="16" y="170" width="268" height="20" rx="4" fill="#15181B"/>')
    b.append('<rect x="30" y="74" width="240" height="102" rx="6" fill="url(#enamelRed)"/>')
    b.append('<path d="M20 70 Q150 50 280 70 L280 82 L20 82 Z" fill="url(#roof)"/>')
    b.append('<rect x="104" y="30" width="92" height="44" rx="4" fill="url(#enamelRed)"/>')
    b.append('<path d="M96 28 Q150 16 204 28 L204 36 L96 36 Z" fill="url(#roof)"/>')
    b.append('<rect x="118" y="42" width="26" height="22" rx="3" fill="url(#glow)"/><rect x="156" y="42" width="26" height="22" rx="3" fill="url(#glow)"/>')
    for x in (52, 128, 204):
        b.append(f'<rect x="{x}" y="96" width="44" height="40" rx="5" fill="url(#glow)"/>')
        b.append(f'<rect x="{x}" y="96" width="44" height="40" rx="5" fill="none" stroke="#4A0F0C" stroke-width="4"/>')
    b.append(pinstripe(40, 146, 260, 168))
    b.append('<circle cx="276" cy="120" r="7" fill="#D8473C"/><circle cx="276" cy="120" r="3.5" fill="#FFD0B8"/>')
    for x in (66, 104, 196, 234):
        b.append(wheel(x, 206, 18, 6))
    return svg(W, H, "\n".join(b), "toy caboose, facing right. Rails at y=224.")

def ellipse_pt(r, a, cx, cy):
    return cx + r * math.cos(a), cy + r * K * math.sin(a)

def track():
    m = 34
    W = int(2 * (TRACK_RX + m)); H = int(2 * (TRACK_RY + m))
    cx, cy = W / 2, H / 2
    b = []
    # soft contact shadow under the whole oval
    b.append(f'<ellipse cx="{cx}" cy="{cy + 6}" rx="{TRACK_RX + 24}" ry="{TRACK_RY + 24*K + 4:.1f}" fill="none" '
             f'stroke="#000" stroke-opacity=".22" stroke-width="30"/>')
    rnd = random.Random(11)
    n = 96
    for i in range(n):
        a = 2 * math.pi * i / n
        da = .028
        pts = [ellipse_pt(TRACK_RX - 22, a - da, cx, cy), ellipse_pt(TRACK_RX + 22, a - da * .93, cx, cy),
               ellipse_pt(TRACK_RX + 22, a + da * .93, cx, cy), ellipse_pt(TRACK_RX - 22, a + da, cx, cy)]
        shade = rnd.choice(["#5A3A26", "#4E3221", "#634330", "#47301F"])
        front = math.sin(a)  # front ties catch the light
        d = "M" + " L".join(f"{x:.1f} {y:.1f}" for x, y in pts) + " Z"
        b.append(f'<path d="{d}" fill="{shade}"/>')
        if front > .2:
            b.append(f'<path d="{d}" fill="#FFD9B0" opacity="{.08 * front:.3f}"/>')
    for r in (TRACK_RX - 11, TRACK_RX + 11):
        b.append(f'<ellipse cx="{cx}" cy="{cy}" rx="{r}" ry="{r*K:.1f}" fill="none" stroke="#2A2E33" stroke-width="5"/>')
        b.append(f'<ellipse cx="{cx}" cy="{cy - 1.2:.1f}" rx="{r}" ry="{r*K:.1f}" fill="none" stroke="#C9CED4" stroke-width="1.6" opacity=".8"/>')
    return svg(W, H, "\n".join(b), f"oval toy track. Centre ({cx},{cy}); rail centre line rx={TRACK_RX}, ry={TRACK_RY} design px.")

def rug():
    RX, RY = 560.0, 560.0 * K
    m = 10
    W = int(2 * (RX + m)); H = int(2 * (RY + m))
    cx, cy = W / 2, H / 2
    b = ['<radialGradient id="rugShade" cx="50%" cy="45%" r="55%"><stop offset="0" stop-color="#8E2A22"/>'
         '<stop offset=".7" stop-color="#5E1712"/><stop offset="1" stop-color="#360B08"/></radialGradient>']
    b.append(f'<ellipse cx="{cx}" cy="{cy}" rx="{RX}" ry="{RY:.1f}" fill="url(#rugShade)"/>')
    for k, col, sw in ((.93, "#E8D6B0", 7), (.89, "#1F5C42", 4), (.84, "#E8D6B0", 2)):
        b.append(f'<ellipse cx="{cx}" cy="{cy}" rx="{RX*k:.1f}" ry="{RY*k:.1f}" fill="none" stroke="{col}" stroke-width="{sw}" opacity=".75"/>')
    # small diamond motif ring
    for i in range(60):
        a = 2 * math.pi * i / 60
        x, y = cx + RX * .78 * math.cos(a), cy + RY * .78 * math.sin(a)
        s = 5 + 2 * math.sin(a)
        b.append(f'<path d="M{x:.1f} {y - s*K*2:.1f} L{x + s:.1f} {y:.1f} L{x:.1f} {y + s*K*2:.1f} L{x - s:.1f} {y:.1f} Z" fill="#E8C987" opacity=".55"/>')
    b.append(f'<ellipse cx="{cx}" cy="{cy}" rx="{RX}" ry="{RY:.1f}" fill="none" stroke="#000" stroke-opacity=".25" stroke-width="10"/>')
    return svg(W, H, "\n".join(b), "oval rug under the track (same perspective).")

if __name__ == "__main__":
    for name, fn in (("locomotive", locomotive), ("wagon_gifts", lambda: wagon("gifts")), ("wagon_tree", lambda: wagon("tree")),
                     ("caboose", caboose), ("track", track), ("rug", rug)):
        open(os.path.join(HERE, name + ".svg"), "w").write(fn())
        print(name)
