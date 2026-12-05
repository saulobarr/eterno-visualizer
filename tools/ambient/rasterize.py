"""Rasterize Eterno Ambient artwork (SVG sources) into app assets.

Each sprite gets a subtle print grain inside its own alpha, so vector shapes
read as an illustrated print rather than glossy clip-art. Deterministic seed.

Usage: python3 -I tools/ambient/rasterize.py [names...]
"""
import os, sys, random
import cairosvg
from PIL import Image, ImageChops, ImageFilter

ROOT = os.path.dirname(os.path.abspath(__file__))
ART = os.path.join(ROOT, "art")
OUT = os.path.join(ROOT, "..", "..", "app", "src", "main", "assets", "ambient", "elements")
# name -> output width in px (height follows the SVG aspect)
SIZES = {"room": 1920, "santa": 900, "tree": 900, "garland": 1400, "fireplace": 760,
         "village_far": 1920, "village_mid": 1920, "ground": 1920, "window_view": 420,
         "bell": 360, "bow": 420, "bauble": 260, "gifts": 640, "logs": 440, "stocking": 200,
         "candle": 140, "star": 260, "lamp": 120,
         "holly": 420, "artist_placeholder": 700,
         "locomotive": 420, "wagon_gifts": 300, "wagon_tree": 300, "caboose": 300, "track": 1100, "rug": 1200}

def grain(img, amount=10, seed=7):
    """Monochrome noise multiplied into RGB only where the sprite is opaque."""
    rnd = random.Random(seed)
    w, h = img.size
    noise = Image.effect_noise((w, h), 32).filter(ImageFilter.GaussianBlur(.6))
    rgb = img.convert("RGB")
    lo = Image.eval(noise, lambda v: 255 - int(abs(v - 128) * amount / 64))
    rgb = ImageChops.multiply(rgb, Image.merge("RGB", (lo, lo, lo)))
    out = rgb.convert("RGBA"); out.putalpha(img.getchannel("A"))
    return out

def render(name, width):
    src = os.path.join(ART, name + ".svg")
    tmp = os.path.join(OUT, name + ".tmp.png")
    cairosvg.svg2png(url=src, write_to=tmp, output_width=width)
    img = Image.open(tmp).convert("RGBA"); os.remove(tmp)
    img = grain(img)
    img.save(os.path.join(OUT, name + ".png"), optimize=True)
    return img.size

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    names = sys.argv[1:] or [f[:-4] for f in sorted(os.listdir(ART)) if f.endswith(".svg")]
    for n in names:
        print(n, render(n, SIZES.get(n, 700)))
