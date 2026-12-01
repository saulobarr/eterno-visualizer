"""Renders review frames of the Ambient Christmas collections.

Input: app/build/ambient-preview/<name>.json, written by AmbientFramePlanExportTest
(the app's own motion math: element poses, light levels, particle states).
This script mirrors AmbientCompositor's draw order with the same sprites. It is a
review aid: Android's Skia rasterizer and system fonts differ in small details
(fonts here are DejaVu/Liberation stand-ins for Android serif / sans-serif-medium).

Usage: python3 -I tools/ambient/preview.py <out_dir> [name ...]
"""
import json, math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
PLANS = os.path.join(ROOT, "app", "build", "ambient-preview")
SPRITES = os.path.join(ROOT, "app", "src", "main", "assets", "ambient", "elements")
W, H = 1600, 900
SERIF = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"
SANS = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
_cache = {}

def argb(v):
    v &= 0xFFFFFFFF
    return ((v >> 16) & 255, (v >> 8) & 255, v & 255, (v >> 24) & 255)

def hexcol(s, fallback=(0, 0, 0)):
    s = (s or "").lstrip("#")
    try:
        return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4)) if len(s) == 6 else tuple(int(s[i:i + 2], 16) for i in (2, 4, 6))
    except ValueError:
        return fallback

def sprite(name):
    if name not in _cache:
        _cache[name] = Image.open(os.path.join(SPRITES, name + ".png")).convert("RGBA")
    return _cache[name]

class Canvas:
    """Float RGBA (premultiplied) canvas with normal / screen / add blending."""
    def __init__(self):
        self.a = np.zeros((H, W, 4), np.float32)
    def layer(self, img, x, y, mode="normal", alpha=1.0):
        x, y = int(round(x)), int(round(y))
        src = np.asarray(img, np.float32) / 255.0
        h, w = src.shape[:2]
        x0, y0, x1, y1 = max(0, x), max(0, y), min(W, x + w), min(H, y + h)
        if x1 <= x0 or y1 <= y0: return
        s = src[y0 - y:y1 - y, x0 - x:x1 - x]
        sa = s[..., 3:4] * alpha
        rgb = s[..., :3] * sa
        d = self.a[y0:y1, x0:x1]
        if mode == "normal":
            d[..., :3] = rgb + d[..., :3] * (1 - sa); d[..., 3:4] = sa + d[..., 3:4] * (1 - sa)
        elif mode == "screen":
            d[..., :3] = 1 - (1 - d[..., :3]) * (1 - rgb)
        else:
            d[..., :3] = np.minimum(1, d[..., :3] + rgb)
    def image(self):
        return Image.fromarray((np.clip(self.a[..., :3], 0, 1) * 255).astype(np.uint8), "RGB")

def soft_dot(size, color, alpha):
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    r = np.hypot(xx - size / 2 + .5, yy - size / 2 + .5) / (size / 2)
    a = np.interp(r, [0, .3, .65, 1], [1, 150 / 255, 40 / 255, 0]).astype(np.float32) * alpha
    img = np.zeros((size, size, 4), np.float32)
    img[..., 0], img[..., 1], img[..., 2] = color[0], color[1], color[2]
    img[..., 3] = a * 255
    return Image.fromarray(img.clip(0, 255).astype(np.uint8), "RGBA")

def draw_soft(cv, x, y, rx, ry, color, alpha, mode="normal"):
    w, h = max(2, int(rx * 2)), max(2, int(ry * 2))
    dot = soft_dot(64, color, 1).resize((w, h), Image.BILINEAR)
    cv.layer(dot, x - w / 2, y - h / 2, mode, alpha)

def draw_element(cv, e, pose, loop, u):
    if not e["visible"] or e["opacity"] <= 0: return
    if e["asset"] == "proc:fire":
        return draw_fire(cv, e, u)
    name = e["asset"].replace("builtin:", "")
    img = sprite(name)
    angle, lift, scale_mul, alpha_mul = pose
    hd = e["scale"] * H * scale_mul
    k = hd / img.height
    im = img.resize((max(1, int(img.width * k)), max(1, int(img.height * k))), Image.LANCZOS)
    if e["flip"]: im = im.transpose(Image.FLIP_LEFT_RIGHT)
    px, py = e["pivotX"] * im.width, e["pivotY"] * im.height
    # rotate around the pivot (Android: positive = clockwise on screen)
    pad = int(math.hypot(im.width, im.height)) + 4
    big = Image.new("RGBA", (pad * 2, pad * 2))
    big.paste(im, (int(pad - px), int(pad - py)))
    big = big.rotate(-angle, resample=Image.BICUBIC, center=(pad, pad))
    X, Y = e["x"] * W, (e["y"] + lift) * H
    if e["shadow"] > 0:
        sh = np.asarray(big).copy(); sh[..., :3] = 0
        sh[..., 3] = (sh[..., 3] * e["opacity"] * e["shadow"] * 110 / 255).astype(np.uint8)
        cv.layer(Image.fromarray(sh, "RGBA"), X - pad + hd * .018, Y - pad + hd * .024)
    cv.layer(big, X - pad, Y - pad, "normal", e["opacity"] * alpha_mul)
    if e["glint"] > 0 and e["anim"] != "NONE":
        swing = (angle - e["rotation"]) / 16
        gx = im.width * (.38 + .22 * max(-1, min(1, swing))) - px
        gy = im.height * .42 - py
        a = math.radians(angle)
        mx, my = X + gx * math.cos(a) - gy * math.sin(a), Y + gx * math.sin(a) + gy * math.cos(a)
        r = hd * .085
        draw_soft(cv, mx, my, r, r * 1.4, (255, 244, 214), e["glint"] * (55 + 120 * min(1, abs(swing))) / 255 * e["opacity"], "screen")

def flicker(u, loop, speed, phase):
    k = max(1, round(loop * speed / 1.2))
    x = 2 * math.pi * k * u + phase
    n = (math.sin(x) + .6 * math.sin(3 * x + 1.1) + .35 * math.sin(7 * x + 2.3) + .2 * math.sin(13 * x + .4)) / 2.15
    return 1 + .18 * n

def draw_fire(cv, e, u):
    cx, base = e["x"] * W, e["y"] * H
    hgt = e["scale"] * H; wid = hgt * 1.25
    glow = flicker(u, 15, e["animSpeed"], e["animPhase"])
    draw_soft(cv, cx, base - hgt * .6, wid * 1.6, hgt * 1.1, (255, 138, 60), e["opacity"] * 70 * glow / 255, "screen")
    tongues, blobs = 7, 9
    for j in range(tongues):
        tx = cx + (j - (tongues - 1) / 2) / tongues * wid * .9
        tall = hgt * (.55 + .45 * (1 - abs(j - (tongues - 1) / 2) / tongues * 2))
        k = 2 + j % 3
        for b in range(blobs):
            life = (u * k * 3 + j * .137 + b / blobs) % 1.0
            y = base - life * tall
            wob = math.sin(2 * math.pi * (k * 2 * u + j * .31 + life * 1.7)) * wid * .05 * (.3 + life)
            r = wid * .11 * (1 - life * .75)
            col = (255, 231, 176) if life < .25 else (255, 165, 69) if life < .55 else (226, 69, 31)
            draw_soft(cv, tx + wob, y - r * .15, r, r * 1.35, col, e["opacity"] * 140 * (1 - life) * glow / 255, "add")

def draw_particles(cv, cfg, frame, depth):
    layers = [p for p in cfg["particleLayers"] if p["visible"] and p["depth"] == depth]
    over = Image.new("RGBA", (W, H)); d = ImageDraw.Draw(over)
    for p in layers:
        col = argb(p["color"])
        soft = p["blur"] > .05 or p["kind"] == "BOKEH"
        for (x, y, r, a) in frame["particles"][p["id"]]:
            if a <= .01: continue
            if soft or p["kind"] in ("EMBERS",):
                rr = r * (1 + p["blur"] * 2.2)
                mode = "add" if p["kind"] in ("EMBERS", "GOLD_DUST") else "normal"
                draw_soft(cv, x, y, rr, rr, col[:3], a * (1 - p["blur"] * .45 if soft else 1), mode)
            elif p["kind"] == "SPARKLES" or (p["kind"] == "STARS" and r > 2.4):
                c = col[:3] + (int(a * 255),); s = r * 2.2
                d.line([(x - s, y), (x + s, y)], fill=c, width=max(1, int(r * .25)))
                d.line([(x, y - s), (x, y + s)], fill=c, width=max(1, int(r * .25)))
                d.ellipse([x - r * .45, y - r * .45, x + r * .45, y + r * .45], fill=c)
            else:
                d.ellipse([x - r, y - r, x + r, y + r], fill=col[:3] + (int(a * 255),))
    cv.layer(over, 0, 0)

def draw_lights(cv, cfg, frame):
    pal = {"WARM": [0xFFFFD9A0, 0xFFFFC07A, 0xFFFFE6BF], "VINTAGE": [0xFFE8574A, 0xFFF2B451, 0xFF5DBB86, 0xFF5B9BE0, 0xFFF3E6C8],
           "CANDLE": [0xFFFFB45E, 0xFFFF9A47], "ICE": [0xFFDDEBFF, 0xFFB9D6FF]}
    for l in cfg["lights"]:
        if not l["visible"]: continue
        cols = pal[l["palette"]]; pts = l["points"]
        for i, lv in enumerate(frame["lights"][l["id"]]):
            level = lv * l["intensity"]
            if level <= .01: continue
            x, y = pts[i * 2] * W, pts[i * 2 + 1] * H
            col = argb(cols[(i + l["seed"]) % len(cols)])[:3]
            halo = l["radius"] * (2.6 + 1.4 * level)
            draw_soft(cv, x, y, halo, halo, col, level * 150 / 255, "screen")
            if l["radius"] > 30: continue
            k = .55 * level
            core = tuple(int(c * (1 - k) + 255 * k) for c in col)
            r = l["radius"] * .42
            dot = Image.new("RGBA", (int(r * 2 + 4),) * 2); ImageDraw.Draw(dot).ellipse([2, 2, r * 2 + 2, r * 2 + 2], fill=core + (int(90 + 165 * min(1, level)),))
            cv.layer(dot, x - r - 2, y - r - 2)

def overlay(cv, cfg):
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    r = np.hypot(xx - W * .5, yy - H * .48) / (W * .7)
    vig = np.interp(r, [0, .55, 1, 2], [0, 0, 150 / 255, 150 / 255]).astype(np.float32)
    dim = cfg["dim"]
    cv.a[..., :3] *= (1 - dim)
    cv.a[..., :3] *= (1 - vig[..., None])
    if cfg["grain"] > 0:
        rnd = np.random.default_rng(51)
        n = rnd.normal(0, cfg["grain"] * .06, (H, W, 1)).astype(np.float32)
        cv.a[..., :3] = np.clip(cv.a[..., :3] + n, 0, 1)

def fit(draw, s, size, max_w, path):
    f = ImageFont.truetype(path, int(size))
    w = draw.textlength(s, font=f)
    if w > max_w: f = ImageFont.truetype(path, max(8, int(size * max_w / w)))
    return f

def text(cv, cfg, names, plan):
    if not cfg["showText"]: return
    img = Image.new("RGBA", (W, H)); d = ImageDraw.Draw(img)
    if cfg.get("frame"):
        a = hexcol(cfg["accent"])
        d.rectangle([26, 26, W - 26, H - 26], outline=a + (150,), width=2)
        d.rectangle([36, 36, W - 36, H - 36], outline=a + (90,), width=1)
    dy = cfg["textY"] * H; dx = cfg["textX"] * W
    custom = cfg["textLeft"] >= 0 and cfg["textRight"] > cfg["textLeft"]
    centered = cfg["layout"] != "EDITORIAL"
    left = cfg["textLeft"] * W if custom else (90 if centered else 545)
    right = cfg["textRight"] * W if custom else (1510 if centered else 1535)
    x = (left + right) / 2 if centered else left
    maxw = right - left
    ink, acc = hexcol(cfg["ink"]), hexcol(cfg["accent"])
    def put(s, yb, size, color, path, cx=centered, mw=maxw, xx=None):
        f = fit(d, s, size, mw, path); xx = x if xx is None else xx
        w = d.textlength(s, font=f); asc = f.getmetrics()[0]
        X = xx - w / 2 if cx else xx
        d.text((X + dx + 1, yb + dy - asc + 2), s, font=f, fill=(0, 0, 0, 130))
        d.text((X + dx, yb + dy - asc), s, font=f, fill=color + (255,))
    put(cfg["brand"], 93, 25, acc, SANS)
    put(cfg["title"], 226, 112 * cfg["titleScale"], ink, SERIF)
    put(cfg["subtitle"], 292, 29, acc, SANS)
    lx = left + 90 if centered else x
    d.line([(lx + dx, 328 + dy), ((right - 90 if centered else right - 55) + dx, 328 + dy)], fill=acc + (160,), width=2)
    if plan:
        l0 = cfg["listLeft"] * W if cfg["listLeft"] >= 0 else lx
        single = plan["columns"] == 1 and centered and cfg["listLeft"] < 0
        avail = plan["columnWidth"] - 22
        f0 = ImageFont.truetype(SANS, int(plan["size"]))
        widest = max(d.textlength(names[i], font=f0) for i in range(plan["shown"])) if plan["shown"] else 0
        size = max(25, plan["size"] * avail / widest) if widest > avail else plan["size"]
        plan = dict(plan, size=size)
        for i in range(plan["shown"]):
            col, row = i // plan["rows"], i % plan["rows"]
            xx = (l0 + right) / 2 if single else l0 + col * plan["columnWidth"]
            put(names[i], cfg["listTop"] * H + plan["size"] + row * plan["spacing"], plan["size"], ink, SANS,
                cx=single, mw=plan["columnWidth"] - 22, xx=xx)
    else:
        cols = 2 if cfg["layout"] == "SPLIT" or len(names) > 10 else 1
        rows = max(1, (len(names) + cols - 1) // cols)
        space = min(53, 465 / rows); size = min(40 * cfg["trackScale"], space * .83)
        cw = ((maxw - 180) if centered else (maxw - 50)) / cols
        for i, s in enumerate(names):
            c, r = i // rows, i % rows
            xx = W * .5 if centered and cols == 1 else lx + c * cw
            put(s, 385 + r * space, size, ink, SANS, cx=centered and cols == 1, mw=cw - 25, xx=xx)
    cv.layer(img, 0, 0)

def render(plan, frame):
    cfg = plan["config"]
    cv = Canvas()
    top = np.array(hexcol(cfg["bg"]), np.float32) / 255
    bottom = np.array(hexcol(cfg["bgBottom"]) if cfg.get("bgBottom") else tuple(c // 3 for c in hexcol(cfg["bg"])), np.float32) / 255
    t = np.linspace(0, 1, H, dtype=np.float32)[:, None, None]
    cv.a[..., :3] = top * (1 - t) + bottom * t; cv.a[..., 3] = 1
    u = (frame["t"] / cfg["loop"]) % 1.0
    draw_particles(cv, cfg, frame, "BACK")
    for e in cfg["elements"]:
        draw_element(cv, e, frame["elements"][e["id"]], cfg["loop"], u)
    draw_lights(cv, cfg, frame)
    draw_particles(cv, cfg, frame, "MID")
    overlay(cv, cfg)
    text(cv, cfg, plan["names"], plan.get("listPlan"))
    draw_particles(cv, cfg, frame, "FRONT")
    return cv.image()

if __name__ == "__main__":
    out = sys.argv[1]; os.makedirs(out, exist_ok=True)
    names = sys.argv[2:] or [f[:-5] for f in sorted(os.listdir(PLANS)) if f.endswith(".json")]
    for n in names:
        plan = json.load(open(os.path.join(PLANS, n + ".json")))
        for i, fr in enumerate(plan["frames"][:2]):
            render(plan, fr).save(os.path.join(out, f"{n}_{i}.jpg"), quality=90)
            print(n, i)
