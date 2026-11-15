#!/usr/bin/env python3
"""Measures audio/video sync in an exported MP4 (sync audit, idea 397/581).

Audio side: onsets of the kicks (energy rise in the 30-200 Hz band).
Video side: frames where the mean luminance jumps (the template's impact).
Each audio onset is paired with the nearest luminance jump within +-250 ms.
Positive offset = the picture reacts AFTER the sound.

It also reports the container facts the validator should check: video frame
count and duration, audio duration, first timestamps and leading audio silence.

Usage: python3 measure_sync.py video.mp4 [--times kicks.txt]
Requires ffmpeg/ffprobe and numpy.
"""
import json
import subprocess
import sys

import numpy as np


def probe(path):
    r = subprocess.run(["ffprobe", "-v", "error", "-show_streams", "-show_format",
                        "-of", "json", path], capture_output=True, text=True, check=True)
    return json.loads(r.stdout)


def audio(path, rate=11025):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-vn", "-ac", "1",
                          "-ar", str(rate), "-f", "f32le", "-"],
                         capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype=np.float32), rate


def luma(path, fps):
    w, h = 36, 64
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-an", "-vf",
                          f"scale={w}:{h}", "-pix_fmt", "gray", "-f", "rawvideo", "-"],
                         capture_output=True, check=True).stdout
    frames = np.frombuffer(raw, dtype=np.uint8).reshape(-1, h, w).astype(np.float32)
    return frames.mean(axis=(1, 2)) / 255.0


def audio_onsets(x, rate):
    # Low band energy in 2 ms hops, then rises above an adaptive floor.
    hop = max(1, int(rate * 0.002))
    k = np.exp(-np.arange(int(rate * 0.004)) / (rate * 0.0015))
    env = np.convolve(np.abs(x), k / k.sum(), mode="same")
    e = env[::hop]
    thr = max(0.02, 0.25 * np.percentile(e, 99.5))
    onsets, armed = [], True
    for i, v in enumerate(e):
        if armed and v > thr:
            # Walk back to where the rise started (10% of the local peak).
            peak = e[i:i + 25].max()
            j = i
            while j > 0 and e[j - 1] > 0.1 * peak:
                j -= 1
            t = j * hop / rate
            if not onsets or t - onsets[-1] > 0.15:   # one kick = one onset
                onsets.append(t)
            armed = False
        elif not armed and v < 0.3 * thr:
            armed = True
    return onsets


def video_jumps(l, fps):
    d = np.diff(l, prepend=l[0])
    thr = max(0.01, 0.35 * np.percentile(d, 99.5))
    return [i / fps for i in range(1, len(d)) if d[i] > thr and d[i] >= d[i - 1]
            and (i + 1 >= len(d) or d[i] >= d[i + 1])]


def leading_silence_ms(x, rate):
    peak = np.abs(x).max() or 1.0
    idx = np.argmax(np.abs(x) > 0.01 * peak)
    return 1000.0 * idx / rate


def main():
    path = sys.argv[1]
    info = probe(path)
    v = next(s for s in info["streams"] if s["codec_type"] == "video")
    a = next((s for s in info["streams"] if s["codec_type"] == "audio"), None)
    num, den = (int(p) for p in v["avg_frame_rate"].split("/"))
    fps = num / den
    x, rate = audio(path)
    l = luma(path, fps)
    print(f"Arquivo: {path}")
    print(f"Vídeo: {v['width']}x{v['height']}, {fps:.3f} FPS, {len(l)} quadros, "
          f"início {float(v.get('start_time', 0))*1000:.1f} ms, duração {float(v.get('duration', 0)):.3f} s")
    if a:
        print(f"Áudio: {a['codec_name']} {a.get('sample_rate')} Hz, início "
              f"{float(a.get('start_time', 0))*1000:.1f} ms, duração {float(a.get('duration', 0)):.3f} s")
    print(f"Silêncio no começo do áudio: {leading_silence_ms(x, rate):.1f} ms")
    ons = audio_onsets(x, rate)
    jumps = video_jumps(l, fps)
    pairs = []
    for t in ons:
        if not jumps:
            break
        j = min(jumps, key=lambda q: abs(q - t))
        if abs(j - t) <= 0.25:
            pairs.append(j - t)
    print(f"Batidas no áudio: {len(ons)}, saltos de brilho no vídeo: {len(jumps)}, pares: {len(pairs)}")
    if pairs:
        p = np.array(pairs) * 1000
        frame = 1000 / fps
        print(f"Desvio imagem - som: mediana {np.median(p):+.1f} ms, p95 |desvio| "
              f"{np.percentile(np.abs(p), 95):.1f} ms (1 quadro = {frame:.1f} ms)")
        print("Dentro da meta (<= 1 quadro): " + ("SIM" if np.percentile(np.abs(p), 95) <= frame else "NÃO"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
