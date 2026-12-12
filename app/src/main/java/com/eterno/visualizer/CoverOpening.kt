package com.eterno.visualizer

import kotlin.math.max

/** Looks of the opening title card (1.30.0). */
enum class CoverOpenStyle(val label: String, val subtitle: String, val shaderValue: Float) {
    CINEMA("Cinema", "Tela preta que abre do meio para as bordas, com o título surgindo do desfoque", 0f),
    GLASS("Vidro", "O vídeo escurecido atrás, o título subindo e uma linha de cor crescendo", 1f),
    NEON("Neon", "O título acende piscando como um letreiro, com brilho na cor escolhida", 2f),
    GLITCH("Glitch", "O título entra quebrado em fatias, com as cores separadas e linhas de TV", 3f),
    TYPE("Máquina de escrever", "O título é digitado letra por letra, com um cursor piscando", 4f),
    IMPACT("Impacto", "O título cai grande na tela e assenta com um clarão e um tranco", 5f),
    CURTAIN("Cortina", "Duas portas na cor de destaque se abrem para cima e para baixo", 6f),
    LUX("Luxo", "Título dourado com uma luz passando pelas letras e uma moldura fina", 7f),
}

/** Backdrop of the opening card (1.39.0). */
enum class CoverOpenBackdrop(val label: String, val shaderValue: Float) {
    AUTO("Do estilo", 0f), BLACK("Preto", 1f), DIM("Vídeo escurecido", 2f), ACCENT("Cor de destaque", 3f), NONE("Sem fundo", 4f),
}

/** How the card leaves at the end (1.39.0). */
enum class CoverOpenExit(val label: String, val shaderValue: Float) {
    AUTO("Do estilo", 0f), FADE("Some", 1f), ZOOM("Zoom", 2f), SLIDE("Sobe", 3f), WIPE("Cortina lateral", 4f),
}

/** Where the texts sit (1.39.0). */
enum class CoverOpenPlace(val label: String, val offset: Float) {
    CENTER("Centro", 0f), UPPER("Em cima", -.20f), LOWER("Embaixo", .24f),
}

/** Opening card settings (1.30.0 look, length and texts; 1.39.0 options), grouped: CoverStageControls is at the JVM constructor limit. */
data class CoverOpenFx(
    val style: CoverOpenStyle = CoverOpenStyle.CINEMA,
    val seconds: Float = 3.5f,
    /** Empty = the song title / artist. */
    val title: String = "",
    val subtitle: String = "",
    val kicker: String = "Nova música",
    val accentHex: String = "#FFD166",
    val backdrop: CoverOpenBackdrop = CoverOpenBackdrop.AUTO,
    val exit: CoverOpenExit = CoverOpenExit.AUTO,
    /** Text size, 0.7..1.4. */
    val size: Float = 1f,
    val place: CoverOpenPlace = CoverOpenPlace.CENTER,
    val line: Boolean = true,
) {
    fun sanitized() = copy(
        seconds = if (seconds.isFinite()) seconds.coerceIn(CoverOpening.MIN_SECONDS, CoverOpening.MAX_SECONDS) else 3.5f,
        title = title.replace('\n', ' ').trim().take(CoverOpening.MAX_TEXT),
        subtitle = subtitle.replace('\n', ' ').trim().take(CoverOpening.MAX_TEXT),
        kicker = kicker.replace('\n', ' ').trim().take(CoverOpening.MAX_KICKER),
        accentHex = StudioHex.safe(accentHex, "#FFD166"),
        size = if (size.isFinite()) size.coerceIn(MIN_SIZE, MAX_SIZE) else 1f,
    )

    companion object {
        const val MIN_SIZE = .7f
        const val MAX_SIZE = 1.4f
    }
}

/**
 * Opening title card (1.30.0): kicker, title, accent line and subtitle over the first
 * seconds of the video, then it opens onto the stage. Pure maths of the media time, so
 * the preview and the MP4 match; the pass is drawn still over the final frame.
 */
internal object CoverOpening {
    const val STAGE_NOTE = "Aparece no começo do vídeo, parado (sem tremer), e depois abre para o palco. " +
        "Título e artista vazios usam os da música, quando preenchidos no projeto. A entrada do palco, " +
        "o nome da música e o player esperam o cartão abrir; o botão Inscreva-se espera ele terminar."
    const val LYRICS_NOTE = "Aparece no começo do vídeo, por cima do fundo, e depois abre para a letra. " +
        "Título e artista vazios usam os da música, quando preenchidos no projeto. Deixe a primeira frase " +
        "começar depois do cartão para não ficar escondida; o botão Inscreva-se espera ele terminar."
    const val MIN_SECONDS = 2f
    const val MAX_SECONDS = 8f
    const val MAX_TEXT = 60
    /** The atlas keeps 40 characters of the kicker row. */
    const val MAX_KICKER = 40
    /** Seconds the card takes to open at the end. */
    const val OUT = .8f
    const val STATE_SIZE = 7

    /**
     * Seconds the stage's intro (and what waits for it: song name, player entrance) is
     * pushed back, so the card opens onto the stage coming in instead of a black one.
     */
    fun delay(c: CoverStageControls): Float =
        if (c.openEnabled) (c.openSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS) - OUT).coerceAtLeast(0f) else 0f

    /** Media second the card is gone (0 when off): the subscribe button waits for it. */
    fun end(c: CoverStageControls): Float =
        if (c.openEnabled) c.openSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS) else 0f

    fun title(c: CoverStageControls, songTitle: String): String =
        c.openTitle.trim().ifEmpty { songTitle.trim() }

    fun subtitle(c: CoverStageControls, songArtist: String): String =
        c.openSubtitle.trim().ifEmpty { songArtist.trim() }

    /**
     * At media second [t]: out[0] kicker, [1] title, [2] line, [3] subtitle (0..1 each,
     * coming in), [4] backdrop (1 closed .. 0 open), [5] opening progress 0..1, [6] seconds since the title
     * landed (negative before; 1.39.0 impact flash and typewriter cursor). Returns
     * false when the card is not on screen.
     */
    fun state(c: CoverStageControls, t: Float, out: FloatArray): Boolean {
        out.fill(0f)
        if (!c.openEnabled) return false
        val len = c.openSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS)
        if (t < 0f || t >= len) return false
        // Short cards squeeze the entrances so the title is in before the card opens.
        val k = ((len - OUT) / 2.7f).coerceIn(.45f, 1f)
        out[0] = smooth((t - .15f * k) / (.5f * k))
        out[1] = smooth((t - .30f * k) / (.8f * k))
        out[2] = smooth((t - .55f * k) / (.6f * k))
        out[3] = smooth((t - .80f * k) / (.5f * k))
        out[5] = smooth((t - (len - OUT)) / OUT)
        out[4] = 1f - out[5]
        out[6] = t - 1.1f * k
        return true
    }

    /**
     * Layout for a frame of [aspect] (w/h), as frame-height fractions from the top:
     * out[0] kicker y, [1] kicker h, [2] title y, [3] title h, [4] line y,
     * [5] line half width (frame-width fraction), [6] subtitle y, [7] subtitle h.
     */
    fun layout(aspect: Float, out: FloatArray) {
        if (aspect < 1.2f) {
            val k = max(aspect / (9f / 16f), .6f).coerceAtMost(1.3f)
            out[0] = .405f; out[1] = .018f * k
            out[2] = .462f; out[3] = .052f * k
            out[4] = .505f; out[5] = .20f
            out[6] = .538f; out[7] = .026f * k
        } else {
            val k = (aspect / (16f / 9f)).coerceIn(.7f, 1f)
            out[0] = .350f; out[1] = .034f * k
            out[2] = .465f; out[3] = .11f * k
            out[4] = .552f; out[5] = .09f
            out[6] = .612f; out[7] = .046f * k
        }
    }

    /** Text size and place (1.39.0): heights and gaps scale around the title, then the block moves. */
    fun applyFx(fx: CoverOpenFx, out: FloatArray) {
        val k = fx.size.coerceIn(CoverOpenFx.MIN_SIZE, CoverOpenFx.MAX_SIZE)
        val ty = out[2]
        // Indices written out: this runs every frame and must not allocate.
        out[0] = ty + (out[0] - ty) * k
        out[4] = ty + (out[4] - ty) * k
        out[6] = ty + (out[6] - ty) * k
        out[1] *= k; out[3] *= k; out[7] *= k
        out[5] *= k
        // Keep the whole block inside the frame after the move.
        val top = out[0] - out[1]
        val bottom = out[6] + out[7]
        val shift = fx.place.offset.coerceIn(minOf(.06f - top, 0f), maxOf(.94f - bottom, 0f))
        out[0] += shift; out[2] += shift; out[4] += shift; out[6] += shift
    }

    private fun smooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Opening card pass: drawn over the finished frame, still, premultiplied (blend ONE,
 * ONE_MINUS_SRC_ALPHA). Text from a CoverPlayerText atlas: row 0 title, 1 subtitle,
 * 2 kicker (upper case, spaced). Explicit LODs only, no derivatives.
 */
internal object CoverOpeningShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uText;
uniform vec2 uRes;          // target size in pixels
uniform vec4 uIn;           // kicker, title, line, subtitle (0..1)
uniform vec2 uOut;          // backdrop (1 closed), opening progress
uniform float uStyle;       // CoverOpenStyle.shaderValue (0..7)
uniform vec4 uOpt;          // 1.39.0: backdrop, exit, line on, seconds since the title landed
uniform vec3 uAccent;
uniform float uTime;        // media seconds
uniform vec4 uLayA;         // kicker y, kicker h, title y, title h (frame heights, from top)
uniform vec4 uLayB;         // line y, line half width (frame widths), subtitle y, subtitle h
uniform vec4 uRowA;         // text width / height per atlas row
uniform vec4 uRowW;         // share of the atlas width per row

void over(inout vec4 o, vec3 c, float a) {
    a = clamp(a, 0.0, 1.0);
    o = vec4(c * a, a) + o * (1.0 - a);
}

float hash(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
// Sin-free hash for the 1.39.0 looks (same result on every GPU driver).
float hashf(float n) {
    n = fract(n * 0.1031);
    n *= n + 33.33;
    n *= n + n;
    return fract(n);
}

// Width in pixels of an atlas row drawn at line height h (the same clamp as textAt).
float rowWidth(int row, float h) {
    float a = uRowA[row];
    return a > 0.0 ? min(h, uRes.x * 0.86 / a) * a : 0.0;
}

// One atlas row centred at c (pixels, y down), line height h pixels, extra blur in mip
// levels. A blurred read reaches past the text box by the blur's own width, clamped to
// the row so it never picks up the next atlas row.
float textAt(int row, vec2 px, vec2 c, float h, float blur) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    h = min(h, uRes.x * 0.86 / a);
    float w = h * a;
    vec2 l = (px - (c - vec2(w, h) * 0.5)) / vec2(w, h);
    float lod = max(log2(160.0 / h), 0.0);
    float m = blur > 0.0 ? exp2(lod + blur) * 0.6 / 160.0 : 0.0;
    if (l.x < -m / a || l.y < -m || l.x > 1.0 + m / a || l.y > 1.0 + m) return 0.0;
    float hv = 0.5 / 640.0;
    vec2 uv = vec2(clamp(l.x * uRowW[row], 0.0, uRowW[row]),
                   clamp((float(row) + l.y) * 0.25, float(row) * 0.25 + hv, float(row + 1) * 0.25 - hv));
    // Outside the box the blurred read fades to nothing at the margin (no hard edge).
    float beyond = max(max(-l.x, l.x - 1.0) * a, max(-l.y, l.y - 1.0));
    float keep = m > 0.0 ? 1.0 - smoothstep(0.0, m, beyond) : 1.0;
    return textureLod(uText, uv, lod + blur).a * keep;
}

void main() {
    vec2 px0 = vec2(vUv.x, 1.0 - vUv.y) * uRes;   // pixels, y down
    float op = uOut.y;
    float ex = uOpt.y;
    int look = int(uStyle + 0.5);
    vec2 ctr = 0.5 * uRes;
    // Exit (1.39.0): "auto" keeps each look's own opening; the others carry the whole card out.
    vec2 px = px0;
    float fade = 1.0 - op;
    float closed = uOut.x;
    if (ex > 0.5 && ex < 1.5) {
        // Fade: everything dissolves early and fast, without any move.
        fade = (1.0 - op) * (1.0 - op);
        closed = uOut.x * uOut.x;
    } else if (ex > 1.5 && ex < 2.5) {
        px = ctr + (px0 - ctr) / (1.0 + 1.6 * op * op);
    } else if (ex > 2.5) {
        if (ex < 3.5) px.y = px0.y + op * op * 1.02 * uRes.y;
        fade = 1.0;
        closed = 1.0;
    }
    // Impact: a short shake right after the title lands (media time only).
    float landed = uOpt.w;
    if (look == 5 && landed >= 0.0 && landed < 0.45) {
        float f = floor(landed * 40.0);
        px += (vec2(hashf(f + 1.0), hashf(f + 7.0)) - 0.5) * uLayA.w * uRes.y * 0.10 * exp(-landed * 9.0);
    }
    vec4 o = vec4(0.0);
    // The slide exit carries the vignette and halo up with the card.
    vec2 cv = ex > 2.5 && ex < 3.5 ? vec2(px.x / uRes.x, 1.0 - px.y / uRes.y) - 0.5 : vUv - 0.5;
    float bd = uOpt.x;
    float own = ex < 0.5 ? 1.0 : closed;     // the look's own backdrop while it is still closed
    float barOp = ex < 0.5 ? op : 0.0;
    // Backdrop.
    if (bd > 0.5) {
        if (bd < 1.5) over(o, vec3(0.0), 0.94 * closed);
        else if (bd < 2.5) over(o, vec3(0.0), (0.58 + 0.4 * dot(cv, cv)) * closed);
        else if (bd < 3.5) over(o, mix(uAccent * 0.42, uAccent * 0.06, clamp(length(cv) * 1.6, 0.0, 1.0)), 0.94 * closed);
    } else if (look == 0) {
        // Cinema: black that opens from the middle to the top and bottom edges.
        float dy = abs(px.y - 0.5 * uRes.y) - barOp * barOp * 0.5 * uRes.y * 1.04;
        over(o, vec3(0.0), clamp(dy + 0.5, 0.0, 1.0) * own);
    } else if (look == 6) {
        // Curtain: two doors in a dark accent slide up and down, with a bright edge.
        float gap = barOp * barOp * 0.52 * uRes.y;
        float dy = abs(px.y - 0.5 * uRes.y) - gap;
        vec3 door = mix(vec3(0.02), uAccent * 0.30, 0.55 + 0.45 * cv.x);
        over(o, door, clamp(dy + 0.5, 0.0, 1.0) * own);
        float edge = exp(-abs(dy) / max(0.004 * uRes.y, 1.0));
        over(o, uAccent, edge * 0.8 * step(0.001, barOp) * own);
    } else if (look == 3) {
        // Glitch: black with TV lines.
        float line = smoothstep(0.35, 0.5, abs(fract(vUv.y * 240.0) - 0.5));
        over(o, vec3(0.0), 0.90 * closed);
        over(o, uAccent, 0.05 * line * closed);
    } else if (look == 5 || look == 4) {
        over(o, vec3(0.0), (0.84 + 0.3 * dot(cv, cv)) * closed);
    } else if (look == 7) {
        over(o, vec3(0.0), (0.74 + 0.6 * dot(cv, cv)) * closed);
        over(o, uAccent, 0.07 * exp(-dot(cv, cv) * 5.0) * closed);
    } else {
        over(o, vec3(0.0), (0.70 + 0.5 * dot(cv, cv)) * closed);
        over(o, uAccent, 0.10 * exp(-dot(cv, cv) * 7.0) * closed);
    }
    float grow = ex < 0.5 ? 1.0 + 0.06 * op : 1.0;
    vec2 mid = vec2(0.5 * uRes.x, 0.0);
    // Luxury frame around the whole block, drawn with the line.
    if (look == 7 && uOpt.z > 0.5 && uIn.z > 0.0) {
        float top = (uLayA.x - uLayA.y * 1.8) * uRes.y;
        float bottom = (uLayB.z + uLayB.w * 1.6) * uRes.y;
        float hw = min(max(uLayB.y * 2.4, 0.18) * uRes.x, 0.46 * uRes.x) * uIn.z;
        float hy = 0.5 * (bottom - top);
        vec2 d = abs(px - vec2(0.5 * uRes.x, 0.5 * (top + bottom))) - vec2(hw, hy);
        float edge = abs(max(d.x, d.y));
        over(o, uAccent, clamp(1.2 - edge, 0.0, 1.0) * 0.65 * uIn.z * fade);
    }
    // Kicker: small, spaced, in the accent colour.
    float fk = uIn.x * fade;
    if (fk > 0.0) {
        vec2 c = mid + vec2(0.0, uLayA.x * uRes.y + (1.0 - uIn.x) * 0.012 * uRes.y);
        over(o, mix(uAccent, vec3(1.0), 0.25), textAt(2, px, c, uLayA.y * uRes.y * grow, 0.0) * fk);
    }
    // Title.
    float ft = uIn.y * fade;
    if (ft > 0.0) {
        float th = uLayA.w * uRes.y * grow;
        vec2 c = mid + vec2(0.0, uLayA.z * uRes.y);
        vec2 tp = px;
        float blur = 0.0;
        float alpha = ft;
        vec3 tc = vec3(1.0);
        bool shadow = true;
        if (look == 0) {
            blur = (1.0 - uIn.y) * 3.5;
        } else if (look == 1) {
            c.y += (1.0 - uIn.y) * 0.03 * uRes.y;
        } else if (look == 2) {
            // Neon: flickers on (from media time only), then holds.
            float f = step(0.35, hash(floor(uTime * 22.0)));
            alpha = (uIn.y < 0.999 ? mix(0.15, 1.0, f) * uIn.y : 1.0) * fade;
            float glow = textAt(0, px, c, th, 3.0) + 0.6 * textAt(0, px, c, th, 4.5);
            over(o, uAccent, glow * 0.85 * alpha);
            tc = mix(vec3(1.0), uAccent, 0.18);
            shadow = false;
        } else if (look == 3) {
            // Glitch: strips jump sideways and the colours split; it settles, then hiccups now and then.
            float tick = floor(uTime * 24.0 + 0.37);
            float g = (1.0 - uIn.y) + 0.7 * step(0.86, hashf(floor(uTime * 7.0 + 0.37) + 3.0)) * step(0.999, uIn.y);
            float rowId = floor(px.y / max(th * 0.14, 1.0));
            float on = step(0.55, hashf(rowId * 2.3 + tick));
            tp.x -= (hashf(rowId * 1.7 + tick * 3.1) - 0.5) * on * th * 0.5 * g;
            alpha = (uIn.y < 0.999 ? mix(step(0.3, hashf(floor(uTime * 30.0 + 0.37))), 1.0, uIn.y) : 1.0) * fade;
            float dx = th * (0.025 + 0.10 * g);
            over(o, vec3(1.0, 0.12, 0.25), textAt(0, tp + vec2(dx, 0.0), c, th, 0.0) * 0.75 * alpha);
            over(o, vec3(0.10, 0.90, 1.0), textAt(0, tp - vec2(dx, 0.0), c, th, 0.0) * 0.75 * alpha);
            shadow = false;
        } else if (look == 4) {
            // Typewriter: revealed in letter-sized steps, with a cursor that blinks once typed.
            float hh = min(th, uRes.x * 0.86 / max(uRowA[0], 1e-3));
            float w = rowWidth(0, th);
            float left = c.x - 0.5 * w;
            float steps = max(floor(uRowA[0] / 0.55 + 0.5), 1.0);
            // Even pace: undo the entrance's smoothstep to type at a steady rate.
            float lin = clamp(0.5 - sin(asin(clamp(1.0 - 2.0 * uIn.y, -1.0, 1.0)) / 3.0), 0.0, 1.0);
            float rev = floor(lin * steps + 0.001) / steps;
            float edgeX = left + rev * w;
            alpha = clamp(edgeX - px.x + 0.5, 0.0, 1.0) * fade;
            float blink = landed < 0.0 ? 1.0 : step(0.5, fract(landed * 1.6));
            float bar = clamp(hh * 0.035 - abs(px.x - edgeX - hh * 0.06), 0.0, 1.0)
                * clamp(hh * 0.42 - abs(px.y - c.y), 0.0, 1.0);
            over(o, uAccent, bar * blink * fade * step(1e-3, uRowA[0]));
        } else if (look == 5) {
            // Impact: the title falls in big and lands.
            float sc = 1.0 + 1.6 * (1.0 - uIn.y) * (1.0 - uIn.y);
            tp = c + (px - c) / sc;
            alpha = min(uIn.y * 1.6, 1.0) * fade;
        } else if (look == 7) {
            // Luxury: gold from the accent, lighter at the top, with a light sweeping the letters.
            float w = rowWidth(0, th);
            float k = clamp((px.y - (c.y - 0.5 * th)) / th, 0.0, 1.0);
            tc = mix(mix(uAccent, vec3(1.0), 0.55), uAccent * 0.85, k);
            float sx = c.x - 0.7 * w + fract(uTime * 0.35) * 1.4 * w;
            float x = (px.x - sx + (px.y - c.y) * 0.6) / max(0.12 * th, 1.0);
            tc += vec3(0.9 * exp(-x * x));
            c.y += (1.0 - uIn.y) * 0.02 * uRes.y;
        }
        vec2 off = vec2(0.03, 0.05) * th;
        if (shadow) over(o, vec3(0.0), textAt(0, tp - off, c, th, blur + 1.5) * 0.5 * alpha);
        over(o, min(tc, vec3(1.0)), textAt(0, tp, c, th, blur) * alpha);
    }
    // Accent line growing from the centre.
    float fl = uIn.z * fade;
    if (fl > 0.0 && uOpt.z > 0.5) {
        float hw = uLayB.y * uRes.x * uIn.z;
        float y = uLayB.x * uRes.y;
        float thick = max(0.0028 * uRes.y, 1.5);
        float dx = abs(px.x - 0.5 * uRes.x) - hw;
        float dy = abs(px.y - y) - thick * 0.5;
        float a = clamp(0.5 - dx, 0.0, 1.0) * clamp(0.5 - dy, 0.0, 1.0);
        over(o, uAccent, a * fl);
        if (look == 2 || look == 3) over(o, uAccent, exp(-max(dy, 0.0) / thick * 0.9) * clamp(0.5 - dx, 0.0, 1.0) * 0.35 * fl);
    }
    // Subtitle.
    float fs = uIn.w * fade;
    if (fs > 0.0) {
        vec2 c = mid + vec2(0.0, uLayB.z * uRes.y + (1.0 - uIn.w) * 0.015 * uRes.y);
        float sh = uLayB.w * uRes.y * grow;
        over(o, mix(vec3(1.0), uAccent, 0.35), textAt(1, px, c, sh, 0.0) * 0.92 * fs);
    }
    // Impact flash on landing.
    if (look == 5 && landed >= 0.0 && landed < 0.6) over(o, vec3(1.0), 0.38 * exp(-landed * 9.0) * fade);
    // Slide: the card leaves through the top edge. Wipe: a lit edge sweeps it away to the right.
    if (ex > 2.5 && ex < 3.5) o *= clamp(uRes.y - px.y + 0.5, 0.0, 1.0);
    if (ex > 3.5) {
        float edgeX = op * uRes.x * 1.15 - 0.08 * uRes.x;
        o *= clamp((px0.x - edgeX) / max(0.04 * uRes.x, 1.0), 0.0, 1.0);
        over(o, uAccent, exp(-abs(px0.x - edgeX) / max(0.006 * uRes.x, 1.0)) * 0.9 * step(0.001, op) * step(op, 0.999));
    }
    frag = o;
}
"""
}
