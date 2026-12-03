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
    if e.get("fade", 0) > 0:  # soft edges (bottom strongest, sides, a little top), in sprite space
        f = e["fade"]; a = np.asarray(im, np.float32).copy(); hh, ww = a.shape[:2]
        yy = np.linspace(0, 1, hh, dtype=np.float32)[:, None]; xx = np.linspace(0, 1, ww, dtype=np.float32)[None, :]
        m = np.clip((1 - yy) / max(1e-3, .42 * f), 0, 1) * np.clip(xx / max(1e-3, .3 * f), 0, 1) \
            * np.clip((1 - xx) / max(1e-3, .3 * f), 0, 1) * np.clip(yy / max(1e-3, .12 * f), 0, 1)
        a[..., 3] *= m
        im = Image.fromarray(a.clip(0, 255).astype(np.uint8), "RGBA")
        big = Image.new("RGBA", (pad * 2, pad * 2)); big.paste(im, (int(pad - px), int(pad - py)))
        big = big.rotate(-angle, resample=Image.BICUBIC, center=(pad, pad))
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

FONTS = os.path.join(ROOT, "app", "src", "main", "assets", "ambient", "fonts")
FACES = {  # AmbientTypeface -> (file, wght)
    "SYSTEM_SERIF": (SERIF, None), "SYSTEM_SANS": (SANS, None),
    "PLAYFAIR": ("playfair_display.ttf", 700), "PLAYFAIR_REGULAR": ("playfair_display.ttf", 450),
    "CINZEL": ("cinzel.ttf", 600), "CINZEL_DECORATIVE": ("cinzel_decorative_bold.ttf", None),
    "CORMORANT": ("cormorant_garamond.ttf", 600), "CORMORANT_LIGHT": ("cormorant_garamond.ttf", 400),
    "GREAT_VIBES": ("great_vibes.ttf", None), "DM_SERIF": ("dm_serif_display.ttf", None), "ABRIL": ("abril_fatface.ttf", None),
    "OSWALD": ("oswald.ttf", 500), "OSWALD_LIGHT": ("oswald.ttf", 300), "BASKERVILLE": ("libre_baskerville.ttf", 400),
    "BASKERVILLE_BOLD": ("libre_baskerville.ttf", 700), "BERKSHIRE": ("berkshire_swash.ttf", None), "BODONI": ("bodoni_moda.ttf", 600),
}

def font(face, size):
    f, wght = FACES.get(face, (SERIF, None))
    path = f if os.path.isabs(f) else os.path.join(FONTS, f)
    ft = ImageFont.truetype(path, max(6, int(size)))
    if wght:
        try:
            axes = ft.get_variation_axes()
            vals = [wght if a.get("name", b"") in (b"Weight", "Weight") else a["default"] for a in axes]
            ft.set_variation_by_axes(vals)
        except Exception:
            pass
    return ft

def text_w(d, s, ft, tracking):
    return d.textlength(s, font=ft) + tracking * ft.size * max(0, len(s) - 1)

def draw_text(d, xy, s, ft, fill, tracking=0, stroke=0, stroke_fill=None):
    if tracking == 0:
        d.text(xy, s, font=ft, fill=fill, stroke_width=stroke, stroke_fill=stroke_fill); return
    x, y = xy
    for ch in s:
        d.text((x, y), ch, font=ft, fill=fill, stroke_width=stroke, stroke_fill=stroke_fill)
        x += d.textlength(ch, font=ft) + tracking * ft.size

def text(cv, cfg, names, plan, active=-1, u=0.0):
    from PIL import ImageFilter
    if not cfg["showText"]: return
    img = Image.new("RGBA", (W, H)); d = ImageDraw.Draw(img)
    glow = Image.new("RGBA", (W, H)); gd = ImageDraw.Draw(glow)
    acc, ink = hexcol(cfg["accent"]), hexcol(cfg["ink"])
    if cfg.get("frame"):
        d.rectangle([26, 26, W - 26, H - 26], outline=acc + (150,), width=2)
        d.rectangle([36, 36, W - 36, H - 36], outline=acc + (90,), width=1)
    dy = cfg["textY"] * H; dx = cfg["textX"] * W
    custom = cfg["textLeft"] >= 0 and cfg["textRight"] > cfg["textLeft"]
    centered = cfg["layout"] != "EDITORIAL"
    left = cfg["textLeft"] * W if custom else (90 if centered else 545)
    right = cfg["textRight"] * W if custom else (1510 if centered else 1535)
    x = (left + right) / 2 if centered else left
    maxw = right - left
    def put(s, yb, size, color, face, tracking=0, cx=centered, mw=maxw, xx=None, target=None, alpha=255, title=False):
        ft = font(face, size); w = text_w(d, s, ft, tracking)
        if w > mw: ft = font(face, size * mw / w); w = text_w(d, s, ft, tracking)
        xx = x if xx is None else xx
        asc = ft.getmetrics()[0]; X = (xx - w / 2 if cx else xx) + dx; Y = yb + dy - asc
        dd = target or d
        if title:
            if cfg.get("titleGlow", 0) > 0: draw_text(gd, (X, Y), s, ft, acc + (int(cfg["titleGlow"] * 200),), tracking)
            if cfg.get("titleShadow", 0) > 0: draw_text(dd, (X + 2.5, Y + 4), s, ft, (0, 0, 0, int(cfg["titleShadow"] * 170)), tracking)
            st = int(2 + cfg.get("titleOutline", 0) * 5) if cfg.get("titleOutline", 0) > 0 else 0
            base = hexcol(cfg["bg"]); sf = tuple(c // 2 for c in base) + (230,)
            if cfg.get("titleOutlineColor"): sf = hexcol(cfg["titleOutlineColor"]) + (230,)
            if cfg.get("titleColor"): color = hexcol(cfg["titleColor"])
            draw_text(dd, (X, Y), s, ft, color + (alpha,), tracking, st, sf)
        else:
            draw_text(dd, (X + 1, Y + 2), s, ft, (0, 0, 0, int(alpha * .5)), tracking)
            draw_text(dd, (X, Y), s, ft, color + (alpha,), tracking)
        return X, Y, w, ft
    put(cfg["brand"], 93, 25, acc, cfg.get("subtitleFont", "SYSTEM_SANS"), cfg.get("subtitleTracking", 0) * .8)
    put(cfg["title"], 226, 112 * cfg["titleScale"], ink, cfg.get("titleFont", "SYSTEM_SERIF"), cfg.get("titleTracking", 0), title=True)
    put(cfg["subtitle"], 292, 29, acc, cfg.get("subtitleFont", "SYSTEM_SANS"), cfg.get("subtitleTracking", 0))
    lx = left + 90 if centered else x
    x0, x1, yy = lx + dx, (right - 90 if centered else right - 55) + dx, 328 + dy
    div = cfg.get("divider", "LINE")
    if div == "LINE": d.line([(x0, yy), (x1, yy)], fill=acc + (160,), width=2)
    elif div == "DOUBLE": d.line([(x0, yy - 3), (x1, yy - 3)], fill=acc + (160,), width=2); d.line([(x0, yy + 3), (x1, yy + 3)], fill=acc + (110,), width=1)
    elif div == "ORNAMENT":
        m = (x0 + x1) / 2; d.line([(x0, yy), (m - 22, yy)], fill=acc + (150,), width=2); d.line([(m + 22, yy), (x1, yy)], fill=acc + (150,), width=2)
        d.polygon([(m, yy - 8), (m + 8, yy), (m, yy + 8), (m - 8, yy)], fill=acc + (220,))
        for o in (-15, 15): d.ellipse([m + o - 2.2, yy - 2.2, m + o + 2.2, yy + 2.2], fill=acc + (200,))
    elif div == "DOTS":
        n = max(3, int((x1 - x0) / 26))
        for i in range(n + 1): px = x0 + (x1 - x0) * i / n; d.ellipse([px - 1.8, yy - 1.8, px + 1.8, yy + 1.8], fill=acc + (170,))
    list_face = cfg.get("listFont", "SYSTEM_SANS")
    dynamic = cfg.get("highlight", "OFF") != "OFF"
    inactive = int(255 * (cfg.get("inactiveOpacity", 1) if dynamic else 1))
    act = hexcol(cfg.get("activeColor", "#F2CC7A"))
    rows_xy = []
    if plan:
        l0 = cfg["listLeft"] * W if cfg["listLeft"] >= 0 else lx
        single = plan["columns"] == 1 and centered and cfg["listLeft"] < 0
        avail = plan["columnWidth"] - 22
        f0 = font(list_face, plan["size"])
        widest = max(d.textlength(names[i], font=f0) for i in range(plan["shown"])) if plan["shown"] else 0
        size = max(25, plan["size"] * avail / widest) if widest > avail else plan["size"]
        spacing = min(plan["spacing"] * cfg.get("listSpacing", 1), (cfg["listBottom"] - cfg["listTop"]) * H / max(1, plan["rows"]))
        for i in range(plan["shown"]):
            col, row = i // plan["rows"], i % plan["rows"]
            xx = (l0 + right) / 2 if single else l0 + col * plan["columnWidth"]
            rows_xy.append((xx, cfg["listTop"] * H + plan["size"] + row * spacing, size, avail, single))
    else:
        cols = 2 if cfg["layout"] == "SPLIT" or len(names) > 10 else 1
        rows = max(1, (len(names) + cols - 1) // cols)
        space = min(53, 465 / rows) * cfg.get("listSpacing", 1); size = min(40 * cfg["trackScale"], space * .83)
        cw = ((maxw - 180) if centered else (maxw - 50)) / cols
        for i in range(len(names)):
            c, r = i // rows, i % rows
            rows_xy.append((W * .5 - dx if centered and cols == 1 else lx + c * cw, 385 + r * space, size, cw - 25, centered and cols == 1))
    pulse = .5 + .5 * math.sin(2 * math.pi * max(1, round(cfg["loop"] * cfg.get("highlightSpeed", 1) / 2.5)) * u)
    for i, (xx, yb, size, avail, cx) in enumerate(rows_xy):
        if i == active and dynamic:
            hl = cfg["highlight"]
            X, Y, w, ft = put(names[i], yb, size, act, list_face, cx=cx, mw=avail, xx=xx, target=Image.new("RGBA", (1, 1)) and ImageDraw.Draw(Image.new("RGBA", (W, H))), alpha=0)
            if hl == "SPOTLIGHT":
                draw_soft(cv, X + w / 2, Y + size * .55, max(w * .7, 60), size * 1.1, (255, 236, 200), .3 * cfg.get("highlightGlow", .5) * (.75 + .25 * pulse), "screen")
            if hl in ("GOLDEN", "NEON"):
                g = cfg.get("highlightGlow", .5) * (.8 if hl == "GOLDEN" else (.35 + .65 * pulse))
                draw_text(gd, (X, Y), names[i], ft, act + (int(255 * g),))
            if hl == "NOW_PLAYING":
                for b in range(3):
                    hgt = size * (.25 + .5 * (.5 + .5 * math.sin(2 * math.pi * (b + 1) * u * 6 + b * 1.7)))
                    d.rectangle([X - 34 + b * 8, yb + dy - hgt, X - 29 + b * 8, yb + dy], fill=act + (255,))
            if hl == "VINYL":
                cx0, cy0, r = X - 26, yb + dy - size * .34, size * .42
                d.ellipse([cx0 - r, cy0 - r, cx0 + r, cy0 + r], fill=(18, 16, 16, 255)); d.ellipse([cx0 - r * .32, cy0 - r * .32, cx0 + r * .32, cy0 + r * .32], fill=act + (255,))
            put(names[i], yb, size, act, list_face, cx=cx, mw=avail, xx=xx)
            if hl == "UNDERLINE": d.line([(X, yb + dy + size * .24), (X + w, yb + dy + size * .24)], fill=act + (230,), width=3)
        else:
            put(names[i], yb, size, ink, list_face, cx=cx, mw=avail, xx=xx, alpha=inactive)
    if cfg.get("artistName"):  # right-aligned name with outline, kicker above
        right, base, sz = cfg["artistX"] * W, cfg["artistY"] * H, 86 * cfg["artistScale"]
        ft = font(cfg["artistFont"], sz); w = d.textlength(cfg["artistName"], font=ft)
        mw = min(right - 40, W * .55)
        if w > mw: ft = font(cfg["artistFont"], sz * mw / w); w = d.textlength(cfg["artistName"], font=ft)
        asc = ft.getmetrics()[0]; X, Y = right - w, base - asc
        d.text((X + 3, Y + 5), cfg["artistName"], font=ft, fill=(0, 0, 0, 110))
        d.text((X, Y), cfg["artistName"], font=ft, fill=hexcol(cfg["artistColor"]) + (255,),
               stroke_width=max(1, int(ft.size * .035)), stroke_fill=hexcol(cfg["artistOutline"]) + (255,))
        if cfg.get("artistKicker"):
            k = cfg["artistKicker"]; kf = font(cfg.get("subtitleFont", "OSWALD"), sz * .34)
            kw = text_w(d, k, kf, .06)
            if kw > w: kf = font(cfg.get("subtitleFont", "OSWALD"), sz * .34 * w / kw); kw = text_w(d, k, kf, .06)
            ky = base - kf.size * .2 - sz * .82 - kf.getmetrics()[0]
            draw_text(d, (right - kw + 2, ky + 3), k, kf, (0, 0, 0, 110), .06)
            draw_text(d, (right - kw, ky), k, kf, hexcol(cfg["artistColor"]) + (235,), .06)
    if glow.getbbox():
        cv.layer(glow.filter(ImageFilter.GaussianBlur(10)), 0, 0, "screen")
    cv.layer(img, 0, 0)

def bars(cv, cfg, frame):
    from PIL import ImageFilter
    lv = frame.get("bars")
    if not cfg.get("barsEnabled") or lv is None: return
    n = len(lv); x0, x1 = cfg["barsX0"] * W, cfg["barsX1"] * W; base = cfg["barsY"] * H; hmax = cfg["barsHeight"] * H
    col = hexcol(cfg["barsColor"]); alpha = int(cfg["barsOpacity"] * 255); style = cfg["barsStyle"]
    img = Image.new("RGBA", (W, H)); d = ImageDraw.Draw(img)
    slot = (x1 - x0) / n
    pts = []
    for i, v in enumerate(lv):
        gap = 0 if style == "LINE" else (.3 if style == "DOTS" else .35)
        bx = x0 + i * slot + slot * gap / 2; bw = slot * (1 - gap); bh = max(3, v * hmax)
        if style == "LINE": pts.append((bx + bw / 2, base - max(2, v * hmax)))
        elif style == "DOTS":
            r = bw / 2
            for k in range(max(1, int(v * hmax / (bw * 1.35)))): d.ellipse([bx, base - 2 * r - k * bw * 1.35, bx + bw, base - k * bw * 1.35], fill=col + (alpha,))
        elif style == "BARS": d.rectangle([bx, base - bh, bx + bw, base], fill=col + (alpha,))
        else: d.rounded_rectangle([bx, base - bh, bx + bw, base], radius=bw / 2, fill=col + (alpha,))
        if cfg.get("barsReflection") and style != "LINE":
            d.rectangle([bx, base + 3, bx + bw, base + 3 + min(H - base, max(2, v * hmax * .35))], fill=col + (int(alpha * .22),))
    if pts: d.line(pts, fill=col + (alpha,), width=3, joint="curve")
    if cfg.get("barsGlow", 0) > 0:
        g = np.asarray(img.filter(ImageFilter.GaussianBlur(6 + cfg["barsGlow"] * 16)), np.float32)
        g[..., 3] *= cfg["barsGlow"] * .55 * 2
        cv.layer(Image.fromarray(g.clip(0, 255).astype(np.uint8), "RGBA"), 0, 0, "screen")
    cv.layer(img, 0, 0)


def hash2(x, y):
    p = np.stack([np.modf(x * 123.34)[0], np.modf(y * 456.21)[0]], -1)
    d = (p * (p + 45.32)).sum(-1, keepdims=True)
    p = p + d
    return np.modf(np.abs(p[..., 0] * p[..., 1]))[0]

def apply_filter(img, cfg, t):
    """Numpy port of AmbientFilterPass.AMBIENT_FILTER_FS (same formulas, review only)."""
    mode = cfg.get("filter", "NONE"); A = cfg.get("filterIntensity", .8)
    if mode == "NONE": return img
    a = np.asarray(img, np.float32) / 255; h, w = a.shape[:2]
    base = a.copy(); f = float(int(t * 30) % (cfg["loop"] * 30)); u = (t / cfg["loop"]) % 1.0
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32); uvx, uvy = xx / w, yy / h
    def sample(qx, qy):
        ix = np.clip((qx * w).astype(int), 0, w - 1); iy = np.clip((qy * h).astype(int), 0, h - 1); return a[iy, ix]
    luma = lambda c: c[..., 0] * .299 + c[..., 1] * .587 + c[..., 2] * .114
    def grade(c, lift, gain, sat):
        c = np.array(lift) + c * (np.array(gain) - np.array(lift)); l = luma(c)[..., None]; return l + (c - l) * sat
    def vign(k): d = (uvx - .5) ** 2 + (uvy - .5) ** 2; return np.clip(1 - d * k, 0, 1)[..., None]
    if mode == "VHS":
        band = (u * 3) % 1.0; inb = np.clip(1 - np.abs(uvy - band) / .06, 0, 1)
        wob = (hash2(np.floor(uvy * 240), np.full_like(uvy, f)) - .5) * .0016 + inb * .012 * np.sin(uvy * 900 + f)
        qx = uvx + wob * A
        y = sum(luma(sample(qx + i * 1.5 / w, uvy)) * .2 for i in range(-2, 3))
        ch = sum(sample(qx + i * 3.5 / w + .0025 * A, uvy) for i in range(-3, 4)) / 7
        chroma = ch - luma(ch)[..., None]
        c = y[..., None] + chroma * .85
        c = grade(c, (.04, .03, .05), (1, .97, .93), .82)
        c *= (.93 + .07 * np.sin(uvy * h * 1.5708))[..., None]
        c += ((hash2(uvx * w, uvy * h + f) - .5) * .09 * A)[..., None]
    elif mode == "CRT":
        dx, dy = uvx * 2 - 1, uvy * 2 - 1; k = 1 + (dx * dx + dy * dy) * .09 * A; qx, qy = dx * k * .5 + .5, dy * k * .5 + .5
        inside = ((qx >= 0) & (qx <= 1) & (qy >= 0) & (qy <= 1)).astype(np.float32)[..., None]
        c = sample(qx, qy); px = xx % 3
        mask = np.where((px < 1)[..., None], [1, .72, .72], np.where((px < 2)[..., None], [.72, 1, .72], [.72, .72, 1]))
        c = c * (1 + (mask - 1) * .55 * A)
        c *= (.82 + .18 * np.sin(qy * h * 3.14159))[..., None]
        c *= inside * vign(1.6)
        c += np.array([.09, .1, .12]) * np.clip(1 - np.hypot(uvx - .25, uvy - .2) / .55, 0, 1)[..., None] * A
    elif mode in ("SUPER8", "FILM16"):
        kk = 1 if mode == "SUPER8" else .45
        c = grade(a, (.05, .035, .02), (1.04, .98, .86), 1.15 if mode == "SUPER8" else 1.05)
        rng = np.random.default_rng(int(f)); c += (rng.random((h, w, 1)) - .5) * .11 * kk * A
        leak = np.clip(1 - (uvx + .15 * np.sin(6.283 * u + uvy * 2)) / .75, 0, 1) * (.5 + .5 * np.sin(6.283 * u * 2))
        c += np.array([.55, .22, .05]) * leak[..., None] * .35 * kk * A
        c *= 1 + (vign(2.2) - 1) * .85
    elif mode == "RETRO_FADE": c = grade(a, (.09, .07, .1), (.95, .93, .88), .72)
    elif mode == "WARM_CHRISTMAS": c = grade(a, (.03, 0, 0), (1.1, .97, .84), 1.12) * (1 + (vign(1.6) - 1) * .6)
    elif mode == "TECHNICOLOR": c = grade(a, (.02, 0, .03), (1.05, 1, .95), 1.45)
    else: c = a
    out = np.clip(base + (c - base) * A, 0, 1)
    return Image.fromarray((out * 255).astype(np.uint8), "RGB")

def stamp(img, cfg):
    if not cfg.get("stamp"): return img
    d = ImageDraw.Draw(img); ft = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf", 30)
    lines = cfg["stamp"].split("\n")[:2]
    for i, l in enumerate(lines):
        y = H - 64 - (len(lines) - 1 - i) * 40 - ft.getmetrics()[0]
        d.text((66, y + 2), l, font=ft, fill=(0, 0, 0)); d.text((64, y), l, font=ft, fill=(255, 255, 255))
    return img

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
    text(cv, cfg, plan["names"], plan.get("listPlan"), plan.get("demoActive", -1), u)
    draw_particles(cv, cfg, frame, "FRONT")
    bars(cv, cfg, frame)
    return apply_filter(stamp(cv.image(), cfg), cfg, frame["t"])

if __name__ == "__main__":
    out = sys.argv[1]; os.makedirs(out, exist_ok=True)
    names = sys.argv[2:] or [f[:-5] for f in sorted(os.listdir(PLANS)) if f.endswith(".json")]
    for n in names:
        plan = json.load(open(os.path.join(PLANS, n + ".json")))
        for i, fr in enumerate(plan["frames"][:2]):
            render(plan, fr).save(os.path.join(out, f"{n}_{i}.jpg"), quality=90)
            print(n, i)
