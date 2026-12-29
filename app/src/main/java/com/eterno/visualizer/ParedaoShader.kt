package com.eterno.visualizer

/**
 * Paredão de Som: one procedural GLES 3.0 pass.
 *
 * Etapa 1/MVP (1.65.0): a wall of baile speaker cabinets drawn entirely with
 * SDFs (cabinet, woofer cone, tweeter, screws, LED strip per box), the
 * crowned SS monogram drawn procedurally in the centre module (or the song
 * cover, or both), halo/beam atmosphere and a reflective floor. No external
 * texture except the cover and the 64-band spectrum.
 *
 * Etapa 2 (1.67.0): section choreography resolved in Kotlin
 * ([ParedaoChoreography]: intro/verse/build/drop/break weights, virtual
 * camera with parallax, beam/smoke/ember/LED-chase multipliers), kick echo
 * rings from the recent-kick list, layered fog, a more convincing reflective
 * floor, rising embers and the TikTok-safe 9:16 layout ([ParedaoLayout],
 * passed in as geometry uniforms). Everything still animates from media
 * time and analysed audio uniforms, so preview and MP4 are the same frame.
 * No full-screen flash or strobe: the drop is light of the series colour
 * plus movement, never a white flash.
 *
 * Compiled lazily with a dark fallback in the renderer (Aura pattern): a
 * driver refusal never closes the app.
 */
internal object ParedaoShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;
uniform sampler2D uCover;
uniform vec2 uAspect;
uniform vec2 uCoverCrop;
uniform float uTime;
uniform float uKick;
uniform float uKickAge;
uniform float uKickStrength;
uniform float uHat;
uniform float uSnare;
uniform float uDrop;
uniform float uIntensity;
uniform float uSub;
uniform float uHigh;
uniform float uBeatPhase;
uniform float uOpen;
uniform float uConePush;
uniform float uLed;
uniform float uGlow;
uniform float uCenterMode;
uniform vec3 uColor0;
uniform vec3 uColor1;
// Etapa 2: choreography decided in Kotlin, geometry from ParedaoLayout.
uniform vec4 uSections;
uniform float uEnergy;
uniform vec4 uCamera;
uniform vec4 uEchoAge;
uniform vec4 uEchoStrength;
uniform float uChoreo;
uniform float uBeam;
uniform float uSmokeCtl;
uniform float uSmokeSec;
uniform float uEmberCtl;
uniform float uEmberSec;
uniform float uLedChase;
uniform float uConeCalm;
uniform float uDetail;
uniform vec2 uWallHalf;
uniform vec2 uWallC;
uniform vec2 uPanelHalf;
uniform vec2 uPanelC;
// 1.69.0: custom logo PNG, optical refraction shockwave, pre-drop suction, lens raindrops.
uniform sampler2D uLogo;
uniform float uHasLogo;
uniform float uLogoAspect;
uniform float uShockwave;
uniform float uPreDrop;
uniform float uLensRain;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
float sdBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
float sdSeg(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h);
}
// Stylised S as a stroked polyline, in a -1..1 box.
float sdS(vec2 p) {
    float d = 1e3;
    d = min(d, sdSeg(p, vec2(0.62, 0.72), vec2(0.10, 0.98)));
    d = min(d, sdSeg(p, vec2(0.10, 0.98), vec2(-0.55, 0.82)));
    d = min(d, sdSeg(p, vec2(-0.55, 0.82), vec2(-0.68, 0.38)));
    d = min(d, sdSeg(p, vec2(-0.68, 0.38), vec2(-0.18, 0.02)));
    d = min(d, sdSeg(p, vec2(-0.18, 0.02), vec2(0.42, -0.10)));
    d = min(d, sdSeg(p, vec2(0.42, -0.10), vec2(0.68, -0.48)));
    d = min(d, sdSeg(p, vec2(0.68, -0.48), vec2(0.28, -0.92)));
    d = min(d, sdSeg(p, vec2(0.28, -0.92), vec2(-0.58, -0.78)));
    return d;
}
// Crown outline (three points + base) as a stroked polyline, -1..1 in x.
float sdCrown(vec2 p) {
    float d = 1e3;
    d = min(d, sdSeg(p, vec2(-0.95, -0.55), vec2(-0.95, 0.45)));
    d = min(d, sdSeg(p, vec2(-0.95, 0.45), vec2(-0.45, -0.05)));
    d = min(d, sdSeg(p, vec2(-0.45, -0.05), vec2(0.0, 0.75)));
    d = min(d, sdSeg(p, vec2(0.0, 0.75), vec2(0.45, -0.05)));
    d = min(d, sdSeg(p, vec2(0.45, -0.05), vec2(0.95, 0.45)));
    d = min(d, sdSeg(p, vec2(0.95, 0.45), vec2(0.95, -0.55)));
    d = min(d, sdSeg(p, vec2(-0.95, -0.55), vec2(0.95, -0.55)));
    return d;
}
// Neon stroke: white-hot core, coloured body, soft halo. Returns rgb add.
vec3 neonStroke(float d, float width, vec3 col, float energy) {
    float core = 1.0 - smoothstep(width * 0.35, width * 0.75, d);
    float body = 1.0 - smoothstep(width * 0.75, width * 1.25, d);
    float halo = exp(-max(d - width, 0.0) * 9.0);
    return (vec3(1.0) * core * 0.9 + col * body * 1.15 + col * halo * 0.38) * energy;
}

// Virtual camera with parallax: background moves less, embers move more.
vec2 camP(vec2 p, float parallax) {
    float roll = uCamera.w * parallax;
    float cs = cos(roll);
    float sn = sin(roll);
    vec2 q = mat2(cs, sn, -sn, cs) * p;
    q /= 1.0 + uCamera.x * parallax;
    q -= uCamera.yz * parallax;
    return q;
}
// One rising-ember layer: hashed grid cells, each with one drifting point.
float embers(vec2 p, float scale, float speed, float seed) {
    vec2 gp = p * scale + vec2(seed, -uTime * speed);
    vec2 cell = floor(gp);
    float rnd = hash21(cell + seed * 17.0);
    if (rnd > 0.42) return 0.0;
    vec2 centre = vec2(hash21(cell + 3.1), hash21(cell + 7.7));
    centre.x += sin(uTime * (0.6 + rnd) + rnd * 40.0) * 0.08;
    float d = length(fract(gp) - centre);
    float twinkle = 0.55 + 0.45 * sin(uTime * (2.0 + rnd * 3.0) + rnd * 60.0);
    return exp(-d * d * 160.0) * twinkle * (1.0 - smoothstep(0.10, 0.42, rnd));
}
// Refractive raindrop layer on the camera glass: returns vec3(refractX, refractY, glint).
vec3 lensRainLayer(vec2 p, float scale, float speed, float seed, float kickJump) {
    vec2 gp = p * vec2(scale, scale * 0.65) + vec2(seed * 3.7, uTime * speed + kickJump * 0.14);
    vec2 cell = floor(gp);
    float rnd = hash21(cell + seed * 29.0);
    if (rnd > 0.34) return vec3(0.0);
    vec2 f = fract(gp) - 0.5;
    float sway = sin(gp.y * 2.4 + rnd * 30.0) * 0.12;
    vec2 d = vec2(f.x - sway, (f.y - (hash21(cell + 5.1) - 0.5) * 0.45) * 0.72);
    float r = length(d);
    float radius = 0.11 + 0.13 * hash21(cell + 11.3);
    float drop = smoothstep(radius, radius * 0.25, r);
    vec2 nrm = d / max(radius, 1e-3);
    float glint = pow(max(0.0, dot(normalize(vec2(-nrm.x, nrm.y) + vec2(0.0, 0.001)), normalize(vec2(-0.5, 0.85)))), 6.0) * drop;
    return vec3(nrm * drop, glint);
}

void main() {
    float aspect = uAspect.x / max(1.0, uAspect.y);
    float portrait = step(aspect, 1.0);
    // Short side = 1: landscape x -0.89..0.89/y -0.5..0.5, portrait swapped.
    vec2 pRaw = (vUv - 0.5) * uAspect / max(1.0, min(uAspect.x, uAspect.y));
    // 1.69.0: pre-drop elastic suction (tightens inward right before drop impact).
    float preDrop = clamp(uPreDrop, 0.0, 1.5);
    if (preDrop > 0.001) {
        float rr = dot(pRaw, pRaw);
        pRaw *= 1.0 - 0.085 * preDrop + 0.10 * preDrop * rr;
    }
    // 1.69.0: lens rain refraction on the camera glass.
    float rainGlint = 0.0;
    if (uLensRain > 0.001) {
        vec3 r1 = lensRainLayer(pRaw, 7.5, 0.34, 1.0, uKick);
        vec3 r2 = uDetail > 0.5 ? lensRainLayer(pRaw, 13.0, 0.52, 4.0, uKick) : vec3(0.0);
        vec2 refractOff = (r1.xy * 0.022 + r2.xy * 0.014) * clamp(uLensRain, 0.0, 1.5);
        pRaw += refractOff;
        rainGlint = (r1.z + 0.7 * r2.z) * clamp(uLensRain, 0.0, 1.5);
    }
    vec2 p = camP(pRaw, 1.0);
    vec2 pBg = camP(pRaw, 0.42);
    vec2 pFg = camP(pRaw, 1.28);
    // 1.69.0: optical refraction shockwave ring expanding from the centre on strong kicks/drops.
    float shockGlow = 0.0;
    if (uShockwave > 0.001 && uKickAge >= 0.0 && uKickAge < 0.75) {
        vec2 sd = p - uPanelC;
        float sLen = max(length(sd), 1e-4);
        float waveR = 0.10 + uKickAge * 1.45;
        float waveBand = exp(-pow((sLen - waveR) * 14.0, 2.0)) * exp(-uKickAge * 4.2)
            * clamp(uKickStrength + uDrop * 0.6, 0.0, 1.5) * clamp(uShockwave, 0.0, 1.5);
        p -= (sd / sLen) * waveBand * 0.042;
        shockGlow = waveBand;
    }
    float kick = clamp(uKick, 0.0, 1.5);
    float coneCalm = mix(1.0, uConeCalm, clamp(uChoreo, 0.0, 1.0));
    float push = kick * uConePush * coneCalm;
    float introW = uSections.x * uChoreo;
    float buildW = uSections.y * uChoreo;
    float dropW = uSections.z * uChoreo;
    float breakW = uSections.w * uChoreo;

    // Wall and centre geometry per format (ParedaoLayout, same scene reframed).
    vec2 wallHalf = uWallHalf;
    vec2 wallC = uWallC;
    vec2 grid = mix(vec2(7.0, 4.0), vec2(4.0, 6.0), portrait);
    vec2 panelHalf = uPanelHalf;
    vec2 panelC = uPanelC;
    float floorY = wallC.y - wallHalf.y;

    // ---- Atmosphere: dark hall, centre halo, beams, layered fog. ----
    vec3 col = mix(vec3(0.004, 0.004, 0.010), vec3(0.010, 0.006, 0.020), vUv.y);
    float haloR = length((pBg - panelC) * vec2(0.85, 1.15));
    col += mix(uColor1, uColor0, 0.35) * exp(-haloR * haloR * 3.2)
        * (0.16 + 0.20 * uSub + 0.22 * push + 0.30 * uDrop)
        * (1.0 - 0.45 * introW) * uLed;
    float beamSwing = sin(uTime * (0.35 + 0.55 * uIntensity) * uBeam) * 0.45;
    for (int i = 0; i < 2; i++) {
        float side = i == 0 ? -1.0 : 1.0;
        // Beams ignite through the intro, converge in the build, tranco on snare.
        vec2 origin = vec2(side * (wallHalf.x + 0.10) + uSnare * 0.02 * side,
            wallC.y + wallHalf.y + 0.06);
        float converge = 0.55 + 0.35 * buildW;
        vec2 dir = normalize(vec2(-side * (converge + beamSwing * side), -1.0));
        vec2 rel = pBg - origin;
        float along = dot(rel, dir);
        float across = length(rel - dir * along);
        float beam = exp(-across * across * 90.0) * smoothstep(0.0, 0.25, along)
            * exp(-along * 0.85);
        float ignite = 1.0 - introW * (i == 0 ? 0.75 : 0.45);
        col += mix(uColor0, uColor1, 0.5) * beam * 0.20 * uLed * ignite
            * (0.30 + 0.35 * uBeam + 0.5 * uHat);
    }
    // Fog in layers: far haze, mid rolling smoke, low ground fog. The drop
    // pushes the centre clear; intro/break let it settle back in.
    float smokeCtl = uSmokeCtl * mix(1.0, uSmokeSec, clamp(uChoreo, 0.0, 1.0));
    float centreClear = 1.0 - 0.55 * dropW * exp(-haloR * haloR * 2.4);
    float fogFar = vnoise(pBg * vec2(1.6, 2.4) + vec2(uTime * 0.020, -uTime * 0.008));
    float fogMid = vnoise(pBg * vec2(3.1, 4.6) + vec2(uTime * 0.045, -uTime * 0.016));
    float fog = fogFar * 0.55 + fogMid * 0.45;
    if (uDetail > 0.5) {
        fog += 0.30 * vnoise(pBg * vec2(6.5, 9.0) - vec2(uTime * 0.030, uTime * 0.010));
    }
    col += mix(uColor1, vec3(0.5), 0.55) * fog * 0.050 * smokeCtl
        * centreClear * (1.15 - vUv.y);
    float groundFog = vnoise(vec2(pBg.x * 2.6 + uTime * 0.07, pBg.y * 7.0));
    col += mix(uColor0, vec3(0.45), 0.5) * groundFog
        * exp(-abs(pBg.y - floorY) * 7.5) * 0.055 * smokeCtl * centreClear;

    // ---- Floor: reflective strip, LED streaks, centre-panel reflection. ----
    if (p.y < floorY) {
        float depth = clamp((floorY - p.y) / max(0.08, floorY + 0.9), 0.0, 1.0);
        float wobble = sin(p.x * 34.0 + uTime * 1.6) * 0.006 * (0.4 + uSub)
            + sin(p.x * 90.0 - uTime * 2.6) * 0.0025 * (0.3 + uSub);
        float pools = 0.5 + 0.5 * sin((p.x + wobble) * grid.x * 3.14159 / max(wallHalf.x, 0.1));
        float streaks = pow(pools, 3.0);
        vec3 floorCol = vec3(0.006, 0.006, 0.012);
        vec3 grad = mix(uColor0, uColor1,
            clamp(p.x / max(wallHalf.x, 0.1) * 0.5 + 0.5, 0.0, 1.0));
        floorCol += grad * (pools * 0.55 + streaks * 0.85) * exp(-depth * 3.2)
            * (0.10 + 0.22 * push + 0.10 * uHat + 0.10 * uEnergy) * uLed;
        // The glowing centre module reflected under itself, rippling on the sub.
        float centreRefl = exp(-pow((p.x + wobble * 2.0) * 3.4, 2.0))
            * exp(-depth * 2.1);
        floorCol += mix(uColor0, uColor1, 0.4) * centreRefl
            * (0.10 + 0.18 * push + 0.16 * uDrop) * uLed;
        // Wet-floor shimmer lines travelling toward the viewer on the beat.
        float shimmer = 0.5 + 0.5 * sin(depth * 46.0 - uTime * 2.2
            + sin(p.x * 22.0) * 1.6);
        floorCol += grad * shimmer * shimmer * exp(-depth * 4.5)
            * 0.030 * (0.4 + uEnergy) * uLed;
        float horizon = exp(-abs(p.y - floorY) * 90.0);
        floorCol += mix(uColor0, uColor1, 0.5) * horizon * (0.35 + 0.5 * push) * uLed;
        col = mix(floorCol, col, smoothstep(floorY - 0.012, floorY + 0.012, p.y));
    }

    // ---- The wall: halves slide open on the drop, whole wall punches. ----
    vec2 wp = p - wallC;
    wp /= 1.0 + 0.018 * push + 0.012 * uSub;
    wp.x -= sign(p.x) * uOpen * 0.17;
    vec2 cellSize = (wallHalf * 2.0) / grid;
    vec2 gpos = (wp + wallHalf) / cellSize;
    vec2 cellId = floor(gpos);
    vec2 cellC = (cellId + 0.5) * cellSize - wallHalf;
    vec2 q = wp - cellC;
    // Build tension: edge cabinets tremble subpixel, faster as the drop nears.
    float edgeFactor = smoothstep(0.5, 1.0, abs(cellC.x) / max(wallHalf.x, 0.1));
    float jitterSeed = hash21(cellId + floor(uTime * 24.0) * 0.37);
    q += (vec2(jitterSeed, hash21(cellId + 9.2 + floor(uTime * 24.0) * 0.41)) - 0.5)
        * 0.007 * buildW * edgeFactor;
    float inWall = step(0.0, gpos.x) * step(gpos.x, grid.x)
        * step(0.0, gpos.y) * step(gpos.y, grid.y);
    if (inWall > 0.5) {
        float diag = clamp((cellC.x / wallHalf.x + cellC.y / wallHalf.y) * 0.25 + 0.5, 0.0, 1.0);
        vec3 neon = mix(uColor0, uColor1, diag);
        float distC = length(cellC);
        // Kick wave travelling out from the centre, from the kick age.
        float localAge = uKickAge - distC * 0.10;
        float wave = (uKickAge >= 0.0 && localAge >= 0.0)
            ? exp(-localAge * 7.0) * clamp(uKickStrength, 0.0, 1.5) : 0.0;
        float conePulse = max(kick * 0.65, wave) * uConePush * coneCalm;
        // Column band: lows in the centre, highs at the edges, subtle.
        float bandU = clamp(abs(cellId.x / max(grid.x - 1.0, 1.0) - 0.5) * 1.7 + 0.04, 0.0, 1.0);
        float band = texture(uBands, vec2(bandU, 0.5)).r;

        // Cabinet: graphite box, chamfered edge, top light, fine grain.
        float cab = sdBox(q, cellSize * 0.465, 0.016);
        float cabMask = 1.0 - smoothstep(-0.002, 0.002, cab);
        vec3 cabCol = mix(vec3(0.016, 0.017, 0.024), vec3(0.045, 0.047, 0.062),
            clamp(q.y / cellSize.y + 0.5, 0.0, 1.0));
        cabCol += vec3(0.05) * exp(-abs(cab + 0.006) * 160.0) * step(0.0, q.y);
        cabCol *= 0.92 + 0.16 * hash21(floor((wp + 2.0) * 420.0));
        cabCol += neon * (0.03 + 0.10 * conePulse + 0.05 * band);
        // The wall wakes through the intro and settles in the break.
        cabCol *= 1.0 - 0.35 * introW - 0.15 * breakW;
        vec3 box = cabCol;
        // Light leaking between cabinets on the kick.
        float leak = (1.0 - cabMask) * (0.25 + 0.75 * conePulse);
        box = mix(neon * leak * 0.55 * uLed, box, cabMask);

        // Woofer cone: surround ring, radial depth, dust cap pushed out.
        vec2 coneC = vec2(0.0, cellSize.y * 0.07);
        float coneR = min(cellSize.x, cellSize.y) * 0.345
            * (1.0 + 0.055 * conePulse + 0.025 * uSub);
        float cr = length(q - coneC) / max(coneR, 1e-4);
        float coneMask = 1.0 - smoothstep(0.97, 1.03, cr);
        vec3 coneCol = mix(vec3(0.055, 0.057, 0.072), vec3(0.012, 0.012, 0.018),
            smoothstep(0.15, 0.95, cr));
        coneCol += vec3(0.10) * exp(-pow((cr - 0.72) * 6.0, 2.0));
        coneCol += neon * exp(-pow((cr - 0.97) * 9.0, 2.0)) * (0.25 + 0.85 * conePulse);
        float capR = 0.34 + 0.05 * conePulse;
        float cap = 1.0 - smoothstep(capR - 0.06, capR + 0.06, cr);
        vec2 capLight = normalize(vec2(-0.45, 0.75));
        float capShade = 0.5 + 0.5 * dot(normalize(q - coneC + vec2(1e-4)), capLight);
        coneCol = mix(coneCol, vec3(0.030, 0.031, 0.042)
            + neon * (0.06 + 0.30 * conePulse) * capShade
            + vec3(0.16) * pow(capShade, 3.0) * (0.4 + 0.6 * conePulse), cap);
        box = mix(box, coneCol, coneMask * cabMask);

        // Tweeter in the top corner.
        vec2 twC = vec2(cellSize.x * 0.33, cellSize.y * 0.34);
        float twR = min(cellSize.x, cellSize.y) * 0.085;
        float tw = length(q - twC) / max(twR, 1e-4);
        vec3 twCol = mix(vec3(0.05), vec3(0.015), smoothstep(0.2, 1.0, tw));
        twCol += neon * exp(-pow((tw - 0.92) * 8.0, 2.0)) * (0.3 + 0.9 * uHigh);
        box = mix(box, twCol, (1.0 - smoothstep(0.95, 1.08, tw)) * cabMask);

        // Screws in the corners.
        vec2 screwQ = abs(q) - cellSize * vec2(0.40, 0.40);
        float screw = 1.0 - smoothstep(0.004, 0.008, length(screwQ));
        box = mix(box, vec3(0.16), screw * cabMask);

        // LED strip at the base: idle chase, beat-locked radial chase,
        // hat checker, kick wave. Build/drop run the chase harder.
        vec2 ledQ = q - vec2(0.0, -cellSize.y * 0.40);
        float ledD = sdBox(ledQ, vec2(cellSize.x * 0.36, cellSize.y * 0.028), 0.008);
        float checker = mod(cellId.x + cellId.y, 2.0);
        float idleChase = 0.5 + 0.5 * sin(uTime * 2.2 - (cellId.x + cellId.y) * 0.9);
        float beatChase = 0.5 + 0.5 * cos(6.28318 * (uBeatPhase - distC * 1.35));
        beatChase *= beatChase;
        float chase = mix(idleChase, beatChase, clamp(uEnergy, 0.0, 1.0));
        float ledLevel = 0.22 + 0.34 * chase * clamp(uLedChase, 0.0, 1.6)
                * (1.0 - uIntensity * 0.35)
            + uHat * mix(0.25, 1.0, checker) * (0.5 + uHigh)
            + wave * 1.1 + band * 0.35 + dropW * beatChase * 0.55;
        ledLevel *= (1.0 - 0.55 * clamp(uSnare, 0.0, 1.0));
        ledLevel *= 1.0 - 0.30 * introW;
        float ledCore = 1.0 - smoothstep(0.0, 0.006, ledD);
        float ledGlow = exp(-max(ledD, 0.0) * 55.0);
        box += (neon * ledCore * 1.5 + vec3(1.0) * ledCore * 0.35
            + neon * ledGlow * 0.35) * ledLevel * uLed * cabMask;

        col = mix(col, box, inWall);
    }

    // Kick echo rings: the last kicks leave delayed rings of series light
    // expanding from the centre (ages/strengths resolved in Kotlin).
    float echoDist = length(p - panelC);
    for (int i = 0; i < 4; i++) {
        float age = uEchoAge[i];
        if (age > 0.12 && age < 1.45) {
            float radius = 0.12 + age * 0.85;
            float ring = exp(-pow((echoDist - radius) * 11.0, 2.0))
                * exp(-age * 2.3) * clamp(uEchoStrength[i], 0.0, 1.0);
            col += mix(uColor0, uColor1, clamp(age, 0.0, 1.0)) * ring
                * 0.34 * uChoreo * uLed;
        }
    }

    // ---- Centre module: dark panel, neon frame, SS and/or cover. ----
    float pulse = 1.0 + 0.035 * push + 0.05 * uOpen;
    vec2 cp = (p - panelC) / (panelHalf * pulse);
    float panelD = sdBox(p - panelC, panelHalf * pulse, 0.035);
    float panelMask = 1.0 - smoothstep(-0.003, 0.003, panelD);
    vec3 panelCol = mix(vec3(0.008, 0.007, 0.016), vec3(0.020, 0.014, 0.034), vUv.y);
    panelCol += mix(uColor1, uColor0, 0.4) * exp(-length(cp) * 1.6)
        * (0.10 + 0.16 * push + 0.20 * uDrop) * uLed;
    col = mix(col, panelCol, panelMask);
    float frame = exp(-abs(panelD) * 70.0);
    col += mix(uColor0, uColor1, clamp(cp.x * 0.5 + 0.5, 0.0, 1.0))
        * frame * (0.55 + 0.65 * push + 0.4 * uDrop) * uLed;
    float ring = exp(-pow((length(cp * vec2(0.82, 1.0)) - 1.22) * 7.0, 2.0));
    col += uColor0 * ring * (0.10 + 0.30 * push) * uLed;

    float energy = (0.85 + 0.45 * push + 0.35 * uDrop) * max(uGlow, 0.25)
        * (1.0 - 0.25 * introW + 0.15 * buildW);
    if (uCenterMode > 2.5 && uHasLogo > 0.5) {
        // Custom transparent PNG logo inside the centre module, aspect-preserved.
        float la = max(uLogoAspect, 0.1);
        vec2 fit = la >= 1.0 ? vec2(0.84, 0.84 / la) : vec2(0.84 * la, 0.84);
        vec2 luv = (cp / max(fit, vec2(0.05))) * 0.5 + 0.5;
        if (luv.x >= 0.0 && luv.x <= 1.0 && luv.y >= 0.0 && luv.y <= 1.0) {
            vec4 lg = texture(uLogo, vec2(luv.x, 1.0 - luv.y));
            vec4 lgHalo = textureLod(uLogo, vec2(luv.x, 1.0 - luv.y), 2.5);
            vec3 logoLit = lg.rgb * (0.95 + 0.25 * push + 0.25 * uDrop);
            col += mix(uColor0, uColor1, 0.45) * lgHalo.a * 0.42 * energy * panelMask;
            col = mix(col, logoLit, lg.a * panelMask);
        }
    } else if (uCenterMode < 0.5 || uCenterMode > 2.5) {
        // SS big, crowned (also clean fallback if LOGO mode has no image yet).
        vec2 sp = vec2(cp.x, cp.y + 0.16) / 0.72;
        float d = min(sdS((sp - vec2(-0.42, 0.0)) / 0.52),
                      sdS((sp - vec2(0.42, 0.0)) / 0.52)) * 0.52;
        vec3 grad = mix(uColor0, uColor1, clamp(cp.y * 0.6 + 0.5, 0.0, 1.0));
        col += neonStroke(d * 0.72, 0.085, grad, energy) * panelMask;
        vec2 kp = (cp - vec2(0.0, 0.58)) / vec2(0.42, 0.18);
        col += neonStroke(sdCrown(kp) * 0.18, 0.045, uColor0, energy) * panelMask;
        float jewel = exp(-length(cp - vec2(0.0, 0.72)) * 26.0);
        col += vec3(1.0) * jewel * (0.5 + uHat) * panelMask;
    } else {
        // Cover square, with the SS crowning it in SS+CAPA mode.
        float both = step(1.5, uCenterMode);
        float coverHalf = mix(0.76, 0.54, both);
        vec2 coverC = vec2(0.0, mix(0.0, -0.26, both));
        vec2 cq = (cp - coverC) / coverHalf;
        float coverMask = step(max(abs(cq.x), abs(cq.y)), 1.0) * panelMask;
        vec2 cuv = cq * 0.5 + 0.5;
        cuv = 0.5 + (cuv - 0.5) * uCoverCrop;
        vec3 cover = texture(uCover, vec2(cuv.x, 1.0 - cuv.y)).rgb;
        cover *= 0.92 + 0.14 * push;
        col = mix(col, cover, coverMask);
        float coverFrame = exp(-abs(sdBox(cp - coverC, vec2(coverHalf), 0.03)) * 60.0);
        col += mix(uColor0, uColor1, clamp(cp.x * 0.5 + 0.5, 0.0, 1.0))
            * coverFrame * (0.6 + 0.6 * push) * uLed * panelMask;
        if (both > 0.5) {
            vec2 sp = (cp - vec2(0.0, 0.58)) / 0.34;
            float d = min(sdS((sp - vec2(-0.42, 0.0)) / 0.52),
                          sdS((sp - vec2(0.42, 0.0)) / 0.52)) * 0.52;
            col += neonStroke(d * 0.34, 0.055, uColor0, energy) * panelMask;
            vec2 kp = (cp - vec2(0.0, 0.88)) / vec2(0.26, 0.11);
            col += neonStroke(sdCrown(kp) * 0.11, 0.035, uColor0, energy) * panelMask;
        }
    }

    // Drop shockwave ring, series colour, no white flash.
    float shockR = (1.0 - clamp(uDrop, 0.0, 1.0)) * 1.35 + 0.08;
    float shock = exp(-pow((length(p - panelC) - shockR) * 14.0, 2.0))
        * clamp(uDrop, 0.0, 1.0) * uOpen;
    col += mix(uColor0, uColor1, 0.5) * (shock * 0.55 + shockGlow * 0.28) * uLed;
    if (rainGlint > 0.001) {
        col += mix(vec3(0.95), uColor0, 0.45) * rainGlint * 0.42;
    }

    // Rising embers in front of the wall (parallax layer), denser and
    // faster in the build, bursting on the drop, settling in the break.
    float emberCtl = uEmberCtl * mix(1.0, uEmberSec, clamp(uChoreo, 0.0, 1.0));
    if (emberCtl > 0.01) {
        float speed = 0.55 + 0.45 * uEmberSec;
        float e = embers(pFg, 7.0, 0.16 * speed, 1.0);
        if (uDetail > 0.5) e += 0.7 * embers(pFg, 13.0, 0.11 * speed, 5.0);
        vec3 emberCol = mix(uColor0, vec3(1.0, 0.72, 0.38), 0.45);
        col += emberCol * e * 0.38 * emberCtl * (0.45 + 0.55 * uEnergy);
    }

    // Grade: soft tonemap, vignette (tightens in build & pre-drop suction), dither.
    if (preDrop > 0.001) {
        float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
        col = mix(col, vec3(lum) * 0.85 + uColor0 * 0.08, 0.38 * clamp(preDrop, 0.0, 1.0));
    }
    col = 1.0 - exp(-max(col, 0.0) * 1.25);
    float vigAmt = 0.38 + 0.16 * buildW + 0.24 * clamp(preDrop, 0.0, 1.0);
    float vig = 1.0 - vigAmt * smoothstep(0.45, 1.25, length(pRaw * vec2(0.75, 1.0)));
    col *= vig;
    col += (hash21(floor(vUv * uAspect)) - 0.5) * (1.0 / 255.0);
    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
