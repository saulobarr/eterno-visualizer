package com.eterno.visualizer.scene

import android.opengl.GLES30
import android.util.Log
import kotlin.math.min

/**
 * GPU renderer of an [EternoScene] (bloco 2). Layers are drawn bottom-up into
 * an offscreen target; an Effect layer reads everything below it and writes
 * the other target (ping-pong, no copies). The final blit applies the scene
 * camera. Every value comes from [SceneEvaluator] at the media time, so the
 * preview and the MP4 are the same frame.
 *
 * Particles and Text layers are drawn from bloco 4 on; here they are skipped
 * (and the editor does not offer them yet).
 */
internal class SceneRenderer {
    private var vao = 0
    private var bgProgram = 0
    private var barsProgram = 0
    private var imageProgram = 0
    private var fxProgram = 0
    private var blitProgram = 0
    private var failed = false
    private val fbo = IntArray(2)
    private val tex = IntArray(2)
    private var targetW = 0
    private var targetH = 0
    /** Index of the target holding the composited image so far. */
    private var current = 0
    private val bars = FloatArray(MAX_BARS)
    private val savedFb = IntArray(1)

    /** The EGL context was recreated: every GL id is gone. */
    fun reset() {
        vao = 0; bgProgram = 0; barsProgram = 0; imageProgram = 0; fxProgram = 0; blitProgram = 0
        fbo.fill(0); tex.fill(0); targetW = 0; targetH = 0; failed = false
    }

    fun release() {
        for (p in intArrayOf(bgProgram, barsProgram, imageProgram, fxProgram, blitProgram))
            if (p > 0) GLES30.glDeleteProgram(p)
        deleteTargets()
        if (vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        reset()
    }

    /**
     * Draws [scene] at [timeUs] into the currently bound default framebuffer
     * area of [width]×[height]. [spectrum] = 64 bands 0..1 for this frame.
     * [cover] = GL texture for Image layers without their own image (0 = none).
     * Returns false when the GPU path is unavailable.
     */
    fun draw(
        scene: EternoScene, timeUs: Long, width: Int, height: Int,
        spectrum: FloatArray, music: SceneMusic, cover: Int, coverAspect: Float = 1f
    ): Boolean {
        if (failed || width <= 0 || height <= 0) return false
        if (!ensurePrograms() || !ensureTargets(width, height)) { failed = true; return false }
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, savedFb, 0)
        val outFb = savedFb[0]
        GLES30.glBindVertexArray(vao)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        current = 0
        bindTarget(current, width, height)
        drawBackground(scene.background, width, height)
        val layers = scene.layers
        for (i in layers.indices) {
            val layer = layers[i]
            if (!layer.visible) continue
            when (layer.kind) {
                SceneLayerKind.SPECTRUM -> drawBars(layer, timeUs, width, height, spectrum, music)
                SceneLayerKind.IMAGE -> if (cover != 0) drawImage(layer, timeUs, width, height, music, cover, coverAspect)
                SceneLayerKind.EFFECT -> drawEffect(layer, timeUs, width, height, music)
                SceneLayerKind.PARTICLES, SceneLayerKind.TEXT -> Unit
            }
        }
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, outFb)
        GLES30.glViewport(0, 0, width, height)
        blit(scene, timeUs, width, height, music)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glBindVertexArray(0)
        GLES30.glUseProgram(0)
        return true
    }

    private fun v(layer: SceneLayer, id: String, timeUs: Long, music: SceneMusic, fallback: Float): Float {
        val p = layer.params[id] ?: return fallback
        return SceneEvaluator.value(p, timeUs, music)
    }

    private fun bindTarget(index: Int, w: Int, h: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[index])
        GLES30.glViewport(0, 0, w, h)
    }

    private fun blend(mode: SceneBlend) {
        GLES30.glEnable(GLES30.GL_BLEND)
        // Every pass writes premultiplied color.
        when (mode) {
            SceneBlend.NORMAL -> GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            SceneBlend.ADD -> GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
            SceneBlend.SCREEN -> GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_COLOR)
            SceneBlend.MULTIPLY -> GLES30.glBlendFunc(GLES30.GL_DST_COLOR, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
    }

    private fun drawBackground(bg: SceneBackground, w: Int, h: Int) {
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(bgProgram)
        color(bgProgram, "uTop", bg.colorTop)
        color(bgProgram, "uBottom", if (bg.kind == SceneBackgroundKind.COLOR) bg.colorTop else bg.colorBottom)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawBars(
        layer: SceneLayer, t: Long, w: Int, h: Int, spectrum: FloatArray, music: SceneMusic
    ) {
        val count = v(layer, "bars", t, music, 96f).toInt().coerceIn(8, MAX_BARS)
        val shape = SHAPES.firstOrNull { it.name == layer.text("shape") }
            ?: SceneSpectrumShape.CIRCLE
        SceneBarLevels.fill(spectrum, count, shape != SceneSpectrumShape.LINE, bars)
        blend(layer.blend)
        GLES30.glUseProgram(barsProgram)
        val p = barsProgram
        GLES30.glUniform4fv(loc(p, "uBars"), MAX_BARS / 4, bars, 0)
        GLES30.glUniform1i(loc(p, "uCount"), count)
        GLES30.glUniform1i(loc(p, "uShape"), shape.ordinal)
        transformUniforms(p, layer, t, music, w, h)
        GLES30.glUniform1f(loc(p, "uRadius"), v(layer, "radius", t, music, .3f))
        GLES30.glUniform1f(loc(p, "uHeight"), v(layer, "height", t, music, .5f))
        GLES30.glUniform1f(loc(p, "uThick"), v(layer, "thickness", t, music, .4f))
        val rgb = SceneColor.hsv(v(layer, "hue", t, music, 0f), v(layer, "saturation", t, music, 0f),
            v(layer, "brightness", t, music, 1f))
        GLES30.glUniform3f(loc(p, "uColor"), rgb[0], rgb[1], rgb[2])
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count * 6)
    }

    private fun drawImage(
        layer: SceneLayer, t: Long, w: Int, h: Int, music: SceneMusic, texture: Int, aspect: Float
    ) {
        blend(layer.blend)
        GLES30.glUseProgram(imageProgram)
        val p = imageProgram
        transformUniforms(p, layer, t, music, w, h)
        GLES30.glUniform1f(loc(p, "uSize"), v(layer, "size", t, music, .4f))
        GLES30.glUniform1f(loc(p, "uImageAspect"), if (aspect.isFinite() && aspect > 0f) aspect else 1f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glUniform1i(loc(p, "uImage"), 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawEffect(layer: SceneLayer, t: Long, w: Int, h: Int, music: SceneMusic) {
        val type = EFFECTS.firstOrNull { it.name == layer.text("effect") } ?: SceneEffectType.GLOW
        val amount = v(layer, "amount", t, music, .5f) * v(layer, "opacity", t, music, 1f)
        if (amount <= 0.001f) return
        val src = current
        val dst = 1 - current
        bindTarget(dst, w, h)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(fxProgram)
        val p = fxProgram
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[src])
        GLES30.glUniform1i(loc(p, "uSource"), 0)
        GLES30.glUniform1i(loc(p, "uMode"), type.ordinal)
        GLES30.glUniform1f(loc(p, "uAmount"), amount.coerceIn(0f, 1f))
        GLES30.glUniform2f(loc(p, "uPixel"), 1f / w, 1f / h)
        GLES30.glUniform2f(loc(p, "uCenter"), v(layer, "x", t, music, 0f), v(layer, "y", t, music, 0f))
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        current = dst
    }

    private fun blit(scene: EternoScene, t: Long, w: Int, h: Int, music: SceneMusic) {
        fun cam(id: String, fallback: Float) =
            scene.camera[id]?.let { SceneEvaluator.value(it, t, music) } ?: fallback
        GLES30.glUseProgram(blitProgram)
        val p = blitProgram
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[current])
        GLES30.glUniform1i(loc(p, "uSource"), 0)
        val shake = SceneCamera.shake(cam("shake", 0f), t)
        GLES30.glUniform2f(loc(p, "uOffset"), cam("x", 0f) + shake[0], cam("y", 0f) + shake[1])
        GLES30.glUniform1f(loc(p, "uZoom"), cam("zoom", 1f))
        GLES30.glUniform1f(loc(p, "uRotation"), Math.toRadians(cam("rotation", 0f).toDouble()).toFloat())
        GLES30.glUniform1f(loc(p, "uAspect"), w.toFloat() / h)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Position in screen units (-1..1), scale, rotation, opacity and the square-unit factor. */
    private fun transformUniforms(p: Int, layer: SceneLayer, t: Long, music: SceneMusic, w: Int, h: Int) {
        GLES30.glUniform2f(loc(p, "uCenter"), v(layer, "x", t, music, 0f), v(layer, "y", t, music, 0f))
        GLES30.glUniform1f(loc(p, "uScale"), v(layer, "scale", t, music, 1f))
        GLES30.glUniform1f(loc(p, "uRotation"),
            Math.toRadians(v(layer, "rotation", t, music, 0f).toDouble()).toFloat())
        GLES30.glUniform1f(loc(p, "uOpacity"), v(layer, "opacity", t, music, 1f))
        // One scene unit = half of the short side, so circles stay round.
        val short = min(w, h).toFloat()
        GLES30.glUniform2f(loc(p, "uUnit"), short / w, short / h)
    }

    private fun color(p: Int, name: String, argb: Int) {
        val a = ((argb ushr 24) and 255) / 255f
        GLES30.glUniform4f(loc(p, name), ((argb ushr 16) and 255) / 255f * a,
            ((argb ushr 8) and 255) / 255f * a, (argb and 255) / 255f * a, a)
    }

    private fun loc(p: Int, name: String) = GLES30.glGetUniformLocation(p, name)

    private fun ensureTargets(w: Int, h: Int): Boolean {
        if (targetW == w && targetH == h && tex[0] != 0) return true
        deleteTargets()
        GLES30.glGenTextures(2, tex, 0)
        GLES30.glGenFramebuffers(2, fbo, 0)
        for (i in 0..1) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[i])
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            for ((k, value) in listOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR,
                    GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR,
                    GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE,
                    GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE))
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, value)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[i])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, tex[i], 0)
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                Log.e(TAG, "Scene target incomplete ${w}x$h")
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                deleteTargets()
                return false
            }
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        targetW = w; targetH = h
        return true
    }

    private fun deleteTargets() {
        if (tex[0] != 0) GLES30.glDeleteTextures(2, tex, 0)
        if (fbo[0] != 0) GLES30.glDeleteFramebuffers(2, fbo, 0)
        tex.fill(0); fbo.fill(0); targetW = 0; targetH = 0
    }

    private fun ensurePrograms(): Boolean {
        if (blitProgram > 0) return true
        if (vao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); vao = ids[0] }
        bgProgram = link(FULLSCREEN_VS, BACKGROUND_FS)
        barsProgram = link(BARS_VS, BARS_FS)
        imageProgram = link(IMAGE_VS, IMAGE_FS)
        fxProgram = link(FULLSCREEN_VS, FX_FS)
        blitProgram = link(FULLSCREEN_VS, BLIT_FS)
        return bgProgram > 0 && barsProgram > 0 && imageProgram > 0 && fxProgram > 0 && blitProgram > 0
    }

    private fun link(vsSource: String, fsSource: String): Int {
        fun compile(type: Int, src: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, src); GLES30.glCompileShader(id)
            val ok = IntArray(1); GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] != 0) return id
            Log.e(TAG, "Scene shader: " + GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id); return 0
        }
        val vs = compile(GLES30.GL_VERTEX_SHADER, vsSource); if (vs == 0) return 0
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fsSource); if (fs == 0) { GLES30.glDeleteShader(vs); return 0 }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vs); GLES30.glAttachShader(p, fs); GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(vs); GLES30.glDeleteShader(fs)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] != 0) return p
        Log.e(TAG, "Scene link: " + GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p); return 0
    }

    companion object {
        private const val TAG = "EternoScene"
        private val SHAPES = SceneSpectrumShape.values()
        private val EFFECTS = SceneEffectType.values()
        const val MAX_BARS = 256

        const val FULLSCREEN_VS = """#version 300 es
precision highp float;
out vec2 vUv;
void main(){
  vec2 p=vec2((gl_VertexID&1)==0?-1.:1.,gl_VertexID<2?-1.:1.);
  vUv=p*.5+.5; gl_Position=vec4(p,0.,1.);
}"""

        const val BACKGROUND_FS = """#version 300 es
precision highp float;
in vec2 vUv; out vec4 frag;
uniform vec4 uTop,uBottom;
void main(){ frag=mix(uBottom,uTop,vUv.y); }"""

        /** One bar = 6 vertices; no attributes (own empty VAO). */
        const val BARS_VS = """#version 300 es
precision highp float;
uniform vec4 uBars[64];
uniform int uCount,uShape;
uniform vec2 uCenter,uUnit;
uniform float uScale,uRotation,uRadius,uHeight,uThick;
out vec2 vLocal;
out float vLevel;
float level(int i){ return uBars[i/4][i-(i/4)*4]; }
void main(){
  int bar=gl_VertexID/6; int c=gl_VertexID-bar*6;
  vec2 q=(c==0)?vec2(0.,0.):(c==1)?vec2(1.,0.):(c==2||c==3)?vec2(0.,1.):(c==4)?vec2(1.,0.):vec2(1.,1.);
  float v=clamp(level(bar),0.,1.);
  vLevel=v; vLocal=vec2(q.x-.5,q.y);
  float n=float(uCount);
  float h=max(v*uHeight,.006);
  vec2 p;
  if(uShape==1){
    float a=6.2831853*(float(bar)+.5)/n+1.5707963;
    vec2 dir=vec2(cos(a),sin(a)); vec2 perp=vec2(-dir.y,dir.x);
    float slot=6.2831853*max(uRadius,.02)/n;
    p=dir*(uRadius+q.y*h)+perp*(q.x-.5)*slot*max(uThick,.05);
  }else{
    float span=1.8; float slot=span/n;
    float x=-span*.5+(float(bar)+.5)*slot+(q.x-.5)*slot*max(uThick,.05);
    float y=(uShape==2)?(q.y-.5)*h*2.:q.y*h-uRadius;
    p=vec2(x,y);
  }
  float cr=cos(uRotation),sr=sin(uRotation);
  p=mat2(cr,sr,-sr,cr)*p*uScale;
  gl_Position=vec4(uCenter+p*uUnit,0.,1.);
}"""

        const val BARS_FS = """#version 300 es
precision highp float;
in vec2 vLocal; in float vLevel; out vec4 frag;
uniform vec3 uColor; uniform float uOpacity;
void main(){
  float edge=1.-smoothstep(.32,.5,abs(vLocal.x));
  float a=edge*uOpacity;
  vec3 c=uColor*(.82+.35*vLevel);
  frag=vec4(c*a,a);
}"""

        const val IMAGE_VS = """#version 300 es
precision highp float;
uniform vec2 uCenter,uUnit;
uniform float uScale,uRotation,uSize,uImageAspect;
out vec2 vUv;
void main(){
  vec2 q=vec2((gl_VertexID&1)==0?-1.:1.,gl_VertexID<2?-1.:1.);
  vUv=vec2(q.x*.5+.5,.5-q.y*.5);
  vec2 p=q*vec2(uSize*uImageAspect,uSize);
  float cr=cos(uRotation),sr=sin(uRotation);
  p=mat2(cr,sr,-sr,cr)*p*uScale;
  gl_Position=vec4(uCenter+p*uUnit,0.,1.);
}"""

        const val IMAGE_FS = """#version 300 es
precision highp float;
in vec2 vUv; out vec4 frag;
uniform sampler2D uImage; uniform float uOpacity;
void main(){ frag=texture(uImage,vUv)*uOpacity; }"""

        /** 0 GLOW, 1 BLUR, 2 RGB_SPLIT, 3 MIRROR, 4 PIXEL, 5 ZOOM (SceneEffectType order). */
        const val FX_FS = """#version 300 es
precision highp float;
in vec2 vUv; out vec4 frag;
uniform sampler2D uSource;
uniform int uMode;
uniform float uAmount;
uniform vec2 uPixel,uCenter;
vec4 src(vec2 uv){ return texture(uSource,clamp(uv,vec2(0.),vec2(1.))); }
vec4 blurAt(vec2 uv,float radiusPx){
  vec4 acc=src(uv); float wsum=1.;
  for(int i=0;i<12;i++){
    float a=float(i)*2.3999632; float r=sqrt((float(i)+.5)/12.)*radiusPx;
    float w=1.-float(i)/14.;
    acc+=src(uv+vec2(cos(a),sin(a))*r*uPixel)*w; wsum+=w;
  }
  return acc/wsum;
}
void main(){
  vec2 uv=vUv; vec4 base=src(uv); vec4 c=base;
  if(uMode==0){ vec4 g=blurAt(uv,6.+uAmount*40.); c=base+g*uAmount*1.6; }
  else if(uMode==1){ c=blurAt(uv,uAmount*28.); }
  else if(uMode==2){
    vec2 d=vec2(uAmount*.025,0.);
    vec4 r=src(uv+d),b=src(uv-d);
    c=vec4(r.r,base.g,b.b,max(base.a,max(r.a,b.a)));
  }
  else if(uMode==3){ vec2 m=vec2(uv.x<.5?uv.x:1.-uv.x,uv.y); c=mix(base,src(m),uAmount); }
  else if(uMode==4){
    vec2 cell=max(vec2(1.),vec2(2.+uAmount*46.))*uPixel;
    c=src((floor(uv/cell)+.5)*cell);
  }
  else if(uMode==5){
    vec2 center=uCenter*.5+.5; vec4 acc=vec4(0.);
    for(int i=0;i<10;i++){ float s=1.-uAmount*.12*float(i)/9.; acc+=src(center+(uv-center)*s); }
    c=acc/10.;
  }
  float a=clamp(c.a,0.,1.);
  frag=vec4(min(c.rgb,vec3(max(a,1.))),a);
}"""

        const val BLIT_FS = """#version 300 es
precision highp float;
in vec2 vUv; out vec4 frag;
uniform sampler2D uSource;
uniform vec2 uOffset;
uniform float uZoom,uRotation,uAspect;
void main(){
  vec2 p=(vUv-.5)*vec2(uAspect,1.);
  float cr=cos(-uRotation),sr=sin(-uRotation);
  p=mat2(cr,sr,-sr,cr)*p/max(uZoom,.05);
  vec2 uv=p/vec2(uAspect,1.)+.5-uOffset*.5;
  vec4 c=texture(uSource,clamp(uv,vec2(0.),vec2(1.)));
  float inside=step(0.,uv.x)*step(uv.x,1.)*step(0.,uv.y)*step(uv.y,1.);
  frag=vec4(c.rgb*inside,1.);
}"""
    }
}

/** Bar heights from the 64-band spectrum, no allocation. */
internal object SceneBarLevels {
    /**
     * Resamples [spectrum] (64 bands, 0..1) into [count] bars of [out].
     * [mirrored]: bass in the middle of the shape and both halves equal
     * (circle and wave look balanced); otherwise bass on the left.
     */
    fun fill(spectrum: FloatArray, count: Int, mirrored: Boolean, out: FloatArray) {
        val n = count.coerceIn(1, out.size)
        val bands = spectrum.size
        if (bands == 0) { out.fill(0f); return }
        for (i in 0 until n) {
            val t = if (mirrored) {
                val half = (n - 1) / 2f
                if (half <= 0f) 0f else kotlin.math.abs(i - half) / half
            } else if (n == 1) 0f else i / (n - 1f)
            // t = 0 is the bass end: the middle of a mirrored shape, the left of a line.
            val pos = t * (bands - 1)
            val a = pos.toInt().coerceIn(0, bands - 1)
            val b = min(a + 1, bands - 1)
            val f = pos - a
            val value = spectrum[a] + (spectrum[b] - spectrum[a]) * f
            out[i] = if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
        }
        for (i in n until out.size) out[i] = 0f
    }
}

internal object SceneColor {
    private val rgb = FloatArray(3)

    /** HSV → RGB, all 0..1. Returns a shared array (render thread only). */
    fun hsv(h: Float, s: Float, v: Float): FloatArray {
        val hh = ((h % 1f) + 1f) % 1f * 6f
        val c = v.coerceIn(0f, 1f) * s.coerceIn(0f, 1f)
        val x = c * (1f - kotlin.math.abs(hh % 2f - 1f))
        val m = v.coerceIn(0f, 1f) - c
        var r = 0f; var g = 0f; var b = 0f
        when (hh.toInt()) {
            0 -> { r = c; g = x }; 1 -> { r = x; g = c }; 2 -> { g = c; b = x }
            3 -> { g = x; b = c }; 4 -> { r = x; b = c }; else -> { r = c; b = x }
        }
        rgb[0] = r + m; rgb[1] = g + m; rgb[2] = b + m
        return rgb
    }
}

internal object SceneCamera {
    private val out = FloatArray(2)

    /** Deterministic shake offset (screen units) for [amount] 0..1 at [timeUs]. */
    fun shake(amount: Float, timeUs: Long): FloatArray {
        val a = if (amount.isFinite()) amount.coerceIn(0f, 1f) * .03f else 0f
        val t = timeUs / 1_000_000.0
        out[0] = (a * (kotlin.math.sin(t * 37.0) * .6 + kotlin.math.sin(t * 61.3 + 1.7) * .4)).toFloat()
        out[1] = (a * (kotlin.math.sin(t * 43.1 + .4) * .6 + kotlin.math.sin(t * 71.9 + 2.9) * .4)).toFloat()
        return out
    }
}
