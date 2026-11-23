package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log
import kotlin.math.max

/**
 * Avee BlurEffect (AVRX 1.1.6 BlurEffectElement.onRender):
 *  1. radius > 0: separable 9-tap blur (blurh/blurv shaders) into two targets of
 *     screen / blurMultiplier; blurW = radius / sourceWidth * 2, blurH = radius /
 *     targetHeight; the vertical pass adds Color2 (the node's `color`):
 *     out = ((Color2.rgb + c.rgb * c.a) * c.a, c.a). radius == 0 uses the source as is.
 *  2. showUnblurredContentUnder: the source, alpha * (1 - mask.a), blendModeContent.
 *  3. Layers 3..1 with scale (sx, sy) != 0: the blurred texture magnified by the
 *     layer scale (uv cropped to 0.5 -/+ 0.5/scale), alpha * mask.a, node blend.
 *  4. showUnblurredContent: the source on top, blendModeContent.
 * The element's own position/scale/rotation are measured but unused by Avee.
 * Layer colours exist in the JSON but AVRX never reads them.
 */
internal class AveeGlesBlurPass {
    private class Target(val fbo: Int, val texture: Int, val w: Int, val h: Int)
    private var program = 0
    private var a: Target? = null
    private var b: Target? = null

    fun resetContext() { program = 0; a = null; b = null }
    fun release() {
        if (program > 0) GLES30.glDeleteProgram(program)
        program = 0
        listOfNotNull(a, b).forEach { destroy(it) }
        a = null; b = null
    }

    fun draw(
        node: AveeGraphNode, textureForComposition: (Int) -> Int,
        width: Int, height: Int, meter: AveeMeter
    ): Boolean {
        if (!node.visible || node.type != "BlurEffect") return false
        val ref = node.propertyValue("sourceCompositionIndex")?.toIntOrNull() ?: 1
        val source = textureForComposition(ref)
        if (source <= 0) return false
        if (program == 0) program = build()
        if (program <= 0) return false
        fun f(key: String, d: Float) = node.propertyValue(key)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: d
        val radius = f("blurRadius", 1f).coerceIn(0f, 100f)
        val multiplier = f("blurMultiplier", 4.1f).coerceIn(1f, 16f)
        val color = node.propertyValue("color")?.toLongOrNull()?.toInt() ?: 0xFF000000.toInt()
        val mask = maskOf(node, textureForComposition)
        val savedFb = IntArray(1); val savedVp = IntArray(4)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, savedFb, 0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, savedVp, 0)
        GLES30.glUseProgram(program)
        u1i("uSource", 0); u1i("uMask", 1)

        var blurred = source
        if (radius > 0f) {
            val tw = max(1, (width / multiplier).toInt()); val th = max(1, (height / multiplier).toInt())
            val ta = target(a, tw, th).also { a = it } ?: return restore(savedFb, savedVp)
            val tb = target(b, tw, th).also { b = it } ?: return restore(savedFb, savedVp)
            GLES30.glDisable(GLES30.GL_BLEND)
            pass(ta, source, 1, radius / width * 2f, 0f, color)
            pass(tb, ta.texture, 2, 0f, radius / th, color)
            blurred = tb.texture
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, savedFb[0])
            GLES30.glViewport(savedVp[0], savedVp[1], savedVp[2], savedVp[3])
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mask.texture)
        u1f("uMaskKind", mask.kind.toFloat())
        val content = node.propertyValue("blendModeContent") ?: "Add" // BlurEffectElement default: BlendMode 2
        if (node.propertyValue("showUnblurredContentUnder") == "1")
            composite(source, 1f, 1f, maskInverted = true, blend = content)
        for (layer in 3 downTo 1) {
            val s = AveeVizAnimation.pair(node.propertyValue("${layer}layerScale"),
                if (layer == 1) 1f else 0f, if (layer == 1) 1f else 0f)
            if (s[0] == 0f || s[1] == 0f) continue
            composite(blurred, s[0], s[1], maskInverted = false, blend = node.blendMode)
        }
        if (node.propertyValue("showUnblurredContent") == "1")
            composite(source, 1f, 1f, maskInverted = false, blend = content, unmasked = true)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDisable(GLES30.GL_BLEND)
        return true
    }

    private class Mask(val texture: Int, val kind: Int)

    /** kind 0: texture, 1: white/black (alpha 1), 2: transparent (alpha 0). */
    private fun maskOf(node: AveeGraphNode, textureForComposition: (Int) -> Int): Mask {
        val raw = node.propertyValue("MaskImage") ?: "internalres:transparent"
        return when {
            raw.startsWith("composition:") -> {
                val t = textureForComposition(raw.removePrefix("composition:").toIntOrNull() ?: -1)
                if (t > 0) Mask(t, 0) else Mask(0, 2)
            }
            raw == "internalres:transparent" || raw.isBlank() -> Mask(0, 2)
            // white/black and image masks: opaque (local image masks on blur are rare).
            else -> Mask(0, 1)
        }
    }

    private fun pass(target: Target, input: Int, mode: Int, bw: Float, bh: Float, color: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.fbo)
        GLES30.glViewport(0, 0, target.w, target.h)
        GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, input)
        // BlurEffectElement.setupFrameBuffer: mirrored repeat while blurring.
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_MIRRORED_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_MIRRORED_REPEAT)
        u1f("uMode", mode.toFloat()); u2f("uStep", bw, bh)
        GLES30.glUniform4f(GLES30.glGetUniformLocation(program, "uColor2"),
            ((color ushr 16) and 255) / 255f, ((color ushr 8) and 255) / 255f, (color and 255) / 255f, ((color ushr 24) and 255) / 255f)
        u2f("uScale", 1f, 1f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun composite(texture: Int, sx: Float, sy: Float, maskInverted: Boolean, blend: String, unmasked: Boolean = false) {
        AveeVizBlendModes.apply(blend)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        u1f("uMode", if (unmasked) 5f else if (maskInverted) 4f else 3f)
        u2f("uScale", sx, sy)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun restore(fb: IntArray, vp: IntArray): Boolean {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fb[0])
        GLES30.glViewport(vp[0], vp[1], vp[2], vp[3])
        return false
    }

    private fun target(old: Target?, w: Int, h: Int): Target? {
        if (old != null && old.w == w && old.h == h) return old
        old?.let { destroy(it) }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0); val tex = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glGenFramebuffers(1, ids, 0); val fbo = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0)
        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0); GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
            return null
        }
        return Target(fbo, tex, w, h)
    }
    private fun destroy(t: Target) {
        GLES30.glDeleteFramebuffers(1, intArrayOf(t.fbo), 0)
        GLES30.glDeleteTextures(1, intArrayOf(t.texture), 0)
    }
    private fun u1i(n: String, v: Int) = GLES30.glUniform1i(GLES30.glGetUniformLocation(program, n), v)
    private fun u1f(n: String, v: Float) = GLES30.glUniform1f(GLES30.glGetUniformLocation(program, n), v)
    private fun u2f(n: String, x: Float, y: Float) = GLES30.glUniform2f(GLES30.glGetUniformLocation(program, n), x, y)

    private fun build(): Int {
        fun shader(type: Int, text: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, text); GLES30.glCompileShader(id)
            val ok = IntArray(1); GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] != 0) return id
            Log.e("EternoViz", "Avee blur shader: " + GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id); return 0
        }
        val vs = shader(GLES30.GL_VERTEX_SHADER, VERT); if (vs == 0) return -1
        val fs = shader(GLES30.GL_FRAGMENT_SHADER, FRAG); if (fs == 0) { GLES30.glDeleteShader(vs); return -1 }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vs); GLES30.glAttachShader(p, fs); GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(vs); GLES30.glDeleteShader(fs)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] != 0) return p
        Log.e("EternoViz", "Avee blur link: " + GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p); return -1
    }

    companion object {
        /** Coverage-panel display only. Rendering takes vizAveeBlur as a render() parameter. */
        @Volatile var enabled = false
        private const val VERT = """#version 300 es
precision highp float;
out vec2 vUv;
void main(){
vec2 p=vec2((gl_VertexID&1)==0?-1.:1.,gl_VertexID<2?-1.:1.);
vUv=p*.5+.5;gl_Position=vec4(p,0.,1.);
}"""
        private const val FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uSource;
uniform sampler2D uMask;
uniform float uMode,uMaskKind;
uniform vec2 uStep,uScale;
uniform vec4 uColor2;
vec4 kernel(vec2 uv,vec2 d){
  return texture(uSource,uv-4.*d)*.063327+texture(uSource,uv-3.*d)*.093095
   +texture(uSource,uv-2.*d)*.122589+texture(uSource,uv-d)*.144599
   +texture(uSource,uv)*.152781+texture(uSource,uv+d)*.144599
   +texture(uSource,uv+2.*d)*.122589+texture(uSource,uv+3.*d)*.093095
   +texture(uSource,uv+4.*d)*.063327;
}
float maskAlpha(vec2 uv){
  if(uMaskKind>1.5) return 0.;
  if(uMaskKind>.5) return 1.;
  return texture(uMask,uv).a;
}
void main(){
  if(uMode<1.5){ frag=kernel(vUv,vec2(uStep.x,0.)); return; }
  if(uMode<2.5){
    vec4 s=kernel(vUv,vec2(0.,uStep.y));
    frag=vec4((uColor2.rgb+s.rgb*s.a)*s.a,s.a); return;
  }
  // Layer quad: drawFullscreenQuad with uv 0.5 -/+ 0.5/scale (fx_light shader,
  // vColor white, Color2 black, saturation 1).
  vec2 uv=.5+(vUv-.5)/max(abs(uScale),vec2(1e-4))*sign(uScale);
  vec4 c=texture(uSource,uv);
  // fx_light scales ONLY alpha (color1.a *= mask term); with premultiplied
  // blending a transparent mask therefore adds the layer as glow.
  if(uMode<3.5) c.a*=maskAlpha(uv);            // maskadd 0, maskmul 1
  else if(uMode<4.5) c.a*=1.-maskAlpha(uv);    // content under: maskadd 1, maskmul -1
  frag=c;
}"""
    }
}
