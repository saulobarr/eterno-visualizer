#!/usr/bin/env python3
"""Writes the sync-audit test track (WAV, 44.1 kHz stereo, 16-bit).

Phonk-style kicks (fast pitch drop 150->45 Hz, sharp attack) on irregular but
fixed intervals, so every kick is unambiguous when matched against the video.
Sections: 4 s silence, 40 kicks, 3 s silence, 20 soft kicks, 3 s silence.
Export it with any template whose impact reacts to the kick (Phonk Pulse is
ideal) and measure the MP4 with measure_sync.py.

Usage: python3 make_click_track.py [out.wav]
"""
import math
import struct
import sys
import wave

RATE = 44100


def kick(gain):
    n = int(0.22 * RATE)
    out = []
    phase = 0.0
    for i in range(n):
        t = i / RATE
        f = 45 + 105 * math.exp(-t / 0.035)
        phase += 2 * math.pi * f / RATE
        env = (1 - math.exp(-t / 0.0008)) * math.exp(-t / 0.07)
        click = math.exp(-t / 0.002) * 0.35 if t < 0.01 else 0.0
        out.append(gain * (env * math.sin(phase) + click))
    return out


def schedule():
    times, t = [], 4.0
    seed = 12345
    for i in range(60):
        seed = (seed * 1103515245 + 12345) & 0x7FFFFFFF
        if i == 40:
            t += 3.0
        times.append((round(t, 4), 0.95 if i < 40 else 0.35))
        t += 0.62 + (seed % 1000) / 1000 * 0.55
    return times, t + 3.0


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "eterno_sync_audit.wav"
    times, total = schedule()
    pcm = [0.0] * int(total * RATE)
    k_strong, k_soft = kick(0.95), kick(0.35)
    for t, g in times:
        k = k_strong if g > 0.5 else k_soft
        start = int(round(t * RATE))
        for i, v in enumerate(k):
            if start + i < len(pcm):
                pcm[start + i] += v
    with wave.open(out, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(RATE)
        frames = bytearray()
        for v in pcm:
            s = max(-32767, min(32767, int(v * 32767)))
            frames += struct.pack("<hh", s, s)
        w.writeframes(bytes(frames))
    with open(out + ".times.txt", "w") as fh:
        fh.write("\n".join(f"{t:.4f}" for t, _ in times) + "\n")
    print(f"{out}: {total:.1f} s, {len(times)} kicks (lista em {out}.times.txt)")


if __name__ == "__main__":
    main()
