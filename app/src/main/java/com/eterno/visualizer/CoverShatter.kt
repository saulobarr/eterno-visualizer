package com.eterno.visualizer

import kotlin.math.roundToInt

/**
 * Cover shatter on the drop (1.29.0).
 *
 * On each analysed drop the cover breaks into glass shards that fly out in 3D and fall
 * back into place. Everything comes from the media time and the drop list: the shards
 * are computed in the vertex shader from their index, the drop's seed and one spread
 * value, so the preview and the MP4 draw the same frame. While the shards are out the
 * stage pass hides the cover (and its shadow, halo, border and reflection); during the
 * first [CRACK_SEC] the stage keeps the cover and this pass only draws the cracks.
 * Square covers only: the record, CD and cassette are drawn by the stage itself.
 */
internal object CoverShatter {
    const val MIN_GRID = 3
    const val MAX_GRID = 9
    /** The cracks show this long (s) on the drop before the shards part. */
    const val CRACK_SEC = .08f

    /** Whole effect length in seconds (out, hold, back). */
    fun lengthSec(c: CoverStageControls): Float = .9f + 1.6f * c.shatterTime.coerceIn(0f, 1f)

    /** Shards per side; each grid cell makes two triangles. */
    fun grid(c: CoverStageControls): Int =
        MIN_GRID + (c.shatterPieces.coerceIn(0f, 1f) * (MAX_GRID - MIN_GRID)).roundToInt()

    fun vertexCount(c: CoverStageControls): Int = grid(c) * grid(c) * 6

    /** The effect applies to this cover: shown, square, outside the Shorts player. */
    fun applies(c: CoverStageControls): Boolean =
        c.coverVisible && !c.playerOn && c.coverShape == CoverShape.SQUARE

    /** How far the shards are out at progress [p] (0..1): fast burst, short hold, eased return. */
    fun spread(p: Float): Float = when {
        p <= 0f || p >= 1f -> 0f
        p < .4f -> { val k = 1f - p / .4f; 1f - k * k * k }
        p < .55f -> 1f
        else -> { val k = (p - .55f) / .45f; 1f - k * k * (3f - 2f * k) }
    }

    /**
     * State at [mediaUs] for the oldest drop still in flight (a drop that lands while the
     * shards are out does not snap them back): out[0] age (s), out[1] spread, out[2] seed
     * (per drop, so every drop breaks differently). False when the cover is whole.
     */
    fun state(c: CoverStageControls, mediaUs: Long, dropsUs: LongArray, out: FloatArray): Boolean {
        if (!c.shatterEnabled || !applies(c) || dropsUs.isEmpty()) return false
        val len = lengthSec(c).toDouble()
        var best = -1.0
        var index = -1
        for (i in dropsUs.indices) {
            val a = (mediaUs - dropsUs[i]) / 1_000_000.0
            if (a < 0.0 || a >= len) continue
            if (a > best) { best = a; index = i }
        }
        if (index < 0) return false
        out[0] = best.toFloat()
        out[1] = spread(((best - CRACK_SEC) / (len - CRACK_SEC)).toFloat())
        out[2] = ((index * 0.618034) % 1.0).toFloat() * 17f + 1f
        return true
    }
}

internal object CoverShatterShader {
    const val VS = """#version 300 es
precision highp float;
precision highp int;
uniform float uCamScale; // block 80 continuous camera
uniform vec2 uCamOffset;
uniform float uAspect;       // frame width / height
uniform vec2 uCoverC;        // cover centre, frame-height units (centre 0, y up)
uniform float uCoverS;       // cover side
uniform float uCoverRot;     // in-plane rotation (rad)
uniform vec2 uTilt;          // 3D tilt (yaw, pitch), as the stage pass
uniform float uCoverH;       // outline height / side (cassette 0.64, else 1)
uniform int uGrid;           // shards per side
uniform float uSpread;       // 0 whole .. 1 fully out
uniform float uForce;        // 0..1
uniform float uSeed;         // per drop
out vec2 vLocal;
out vec3 vBary;
out float vShade;
out float vGlint;
float h(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
vec2 rot(vec2 p, float a) { float c = cos(a), s = sin(a); return vec2(c * p.x - s * p.y, s * p.x + c * p.y); }
// Jittered grid point in cover units; border points only slide along their border.
vec2 gridPoint(int i, int j) {
    float n = float(uGrid);
    vec2 g = vec2(float(i), float(j)) / n;
    if (i > 0 && i < uGrid) g.x += (h(float(i * 31 + j * 7) + uSeed) - 0.5) * 0.55 / n;
    if (j > 0 && j < uGrid) g.y += (h(float(i * 13 + j * 57) + uSeed + 3.1) - 0.5) * 0.55 / n;
    // The outer ring of points sits a hair outside, so the outline's AA ramp (masked in
    // the FS) is not cut in half.
    if (i == 0) g.x -= 0.004; else if (i == uGrid) g.x += 0.004;
    if (j == 0) g.y -= 0.004; else if (j == uGrid) g.y += 0.004;
    return vec2(g.x - 0.5, (g.y - 0.5) * uCoverH);
}
vec3 turn(vec3 v, vec3 ax, float c, float s) { return v * c + cross(ax, v) * s + ax * dot(ax, v) * (1.0 - c); }
void main() {
    int tri = gl_VertexID / 3;
    int k = gl_VertexID - tri * 3;
    int cell = tri / 2;
    int side = tri - cell * 2;
    int i = cell - (cell / uGrid) * uGrid;
    int j = cell / uGrid;
    vec2 a = gridPoint(i, j);
    vec2 b = gridPoint(i + 1, j);
    vec2 c = gridPoint(i, j + 1);
    vec2 d = gridPoint(i + 1, j + 1);
    vec2 p0; vec2 p1; vec2 p2;
    if (h(float(cell) * 1.7 + uSeed) > 0.5) {
        if (side == 0) { p0 = a; p1 = b; p2 = d; } else { p0 = a; p1 = d; p2 = c; }
    } else {
        if (side == 0) { p0 = a; p1 = b; p2 = c; } else { p0 = b; p1 = d; p2 = c; }
    }
    vec2 q = k == 0 ? p0 : (k == 1 ? p1 : p2);
    vBary = vec3(k == 0 ? 1.0 : 0.0, k == 1 ? 1.0 : 0.0, k == 2 ? 1.0 : 0.0);
    vLocal = q;
    vec2 cen = (p0 + p1 + p2) / 3.0;
    float sd = float(tri) * 3.17 + uSeed;
    float sp = uSpread;
    // Out from the centre with a little scatter; outer shards fly further.
    vec2 dir = normalize(cen + (vec2(h(sd), h(sd + 1.0)) - 0.5) * 0.35 + vec2(1e-4));
    float dist = uForce * (0.18 + 0.5 * h(sd + 2.0)) * (0.6 + 1.2 * length(cen));
    vec3 off = vec3(dir * dist, -(h(sd + 3.0) - 0.2) * uForce * 0.7) * sp;
    off.y -= 0.10 * uForce * sp * sp * h(sd + 4.0);
    // Tumble about a random axis (mostly in the plane, so the shards flip).
    float ang = (h(sd + 5.0) - 0.5) * 5.0 * (0.3 + uForce) * sp;
    vec3 ax = normalize(vec3(h(sd + 6.0) - 0.5, h(sd + 7.0) - 0.5, (h(sd + 8.0) - 0.5) * 0.6) + vec3(1e-4));
    float ca = cos(ang);
    float sa = sin(ang);
    vec3 L = vec3(cen, 0.0) + turn(vec3(q - cen, 0.0), ax, ca, sa) + off;
    vec3 nrm = turn(vec3(0.0, 0.0, 1.0), ax, ca, sa);
    L.xy = rot(L.xy, uCoverRot);
    // Same plane and pinhole as the stage pass (coverLocal), forwards.
    float F = 2.2;
    float cy = cos(uTilt.x);
    float sy = sin(uTilt.x);
    float cp = cos(uTilt.y);
    float spp = sin(uTilt.y);
    vec3 U = vec3(cy, 0.0, -sy);
    vec3 V = vec3(sy * spp, cp, cy * spp);
    vec3 N = cross(U, V);
    vec3 W = vec3(uCoverC, 0.0) + (L.x * U + L.y * V + L.z * N) * uCoverS;
    vec2 P = W.xy * F / max(W.z + F, 0.2);
    // Light: the face turned away is darker, a glint when a shard catches the light. The
    // normal turns with the cover (rotation and tilt), so the light stays on the screen.
    float flip = nrm.z;
    nrm.xy = rot(nrm.xy, uCoverRot);
    vec3 nw = nrm.x * U + nrm.y * V + nrm.z * N;
    vShade = mix(0.55, 1.0, abs(nw.z)) * (flip < 0.0 ? 0.65 : 1.0);
    float lit = dot(nw.xy, vec2(-0.6, 0.8));
    vGlint = exp(-(lit - 0.55) * (lit - 0.55) * 30.0) * sp;
    float camS = uCamScale < 0.01 ? 1.0 : clamp(uCamScale, 0.40, 1.35);
    vec2 camP = P * camS + vec2(uCamOffset.x * uAspect, uCamOffset.y);
    gl_Position = vec4(camP.x * 2.0 / uAspect, camP.y * 2.0, 0.0, 1.0);
}
"""

    const val FS = """#version 300 es
precision highp float;
in vec2 vLocal;
in vec3 vBary;
in float vShade;
in float vGlint;
uniform sampler2D uCover;
uniform vec2 uCoverCrop;
uniform float uShape;        // 0 square, 1 vinyl, 2 CD, 3 cassette
uniform float uRadius;       // square corner radius (cover units)
uniform float uSpread;
uniform float uCrack;        // crack flash right after the drop, 1 .. 0
uniform float uGain;         // the stage's kick brightening of the art
uniform vec2 uTransition;    // section transition, as the stage: white flash, black dip
uniform float uShow;         // intro/outro, as the stage
uniform vec4 uTint;          // 1.36.0: cover colour change (rgb, amount; 0 = original)
// 1.36.0: same colour change as the stage pass (keeps light and shade).
vec3 tintColor(vec3 c, vec4 tint) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float lt = max(dot(tint.rgb, vec3(0.2126, 0.7152, 0.0722)), 0.05);
    vec3 colored = clamp(tint.rgb * (l / lt), 0.0, 1.0);
    colored = mix(colored, vec3(1.0), smoothstep(lt, 1.0, l) * 0.6);
    return mix(c, colored, tint.a);
}
out vec4 frag;
float sdRoundBox(vec2 q, float r) {
    vec2 d = abs(q) - vec2(0.5 - r);
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
}
float sdRect(vec2 p, vec2 b, float r) {
    vec2 d = abs(p) - b + r;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
}
void main() {
    // Derivatives first, in uniform control flow.
    float e = min(vBary.x, min(vBary.y, vBary.z));
    float fe = max(fwidth(e), 1e-5);
    vec2 fl = fwidth(vLocal);
    float fw = max(max(fl.x, fl.y), 1e-5);
    vec2 uv = (clamp(vLocal + 0.5, 0.0, 1.0) - 0.5) * uCoverCrop + 0.5;
    vec3 art = texture(uCover, vec2(uv.x, 1.0 - uv.y)).rgb;
    if (uTint.a > 0.001) art = tintColor(art, uTint);
    float d = uShape > 2.5 ? sdRect(vLocal, vec2(0.5, 0.32), 0.035)
        : (uShape > 0.5 ? length(vLocal) - 0.5 : sdRoundBox(vLocal, uRadius));
    float inside = clamp(0.5 - d / fw, 0.0, 1.0);
    // Shard edges: hard seams only once the pieces part, so the whole cover has no gaps.
    float edgeA = mix(1.0, clamp(e / fe, 0.0, 1.0), clamp(uSpread * 8.0, 0.0, 1.0));
    float rim = exp(-e / (fe * 2.5));
    // Before the shards part the stage still draws the whole cover: only the cracks here.
    float whole = uSpread > 0.0 ? 1.0 : 0.0;
    float a = inside * mix(rim * 0.9 * uCrack, edgeA, whole);
    vec3 col = whole > 0.5 ? art * uGain * vShade + vec3(1.0) * (vGlint * 0.45 + rim * (0.25 * uSpread + 0.9 * uCrack))
        : vec3(1.0);
    // The stage's last steps, so a flash, a dip or the fades cover the shards too.
    col = mix(col, vec3(1.0), clamp(uTransition.x, 0.0, 1.0) * 0.85);
    col *= (1.0 - clamp(uTransition.y, 0.0, 1.0) * 0.92) * uShow;
    frag = vec4(col * a, a);
}
"""
}
