package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

/**
 * Lyrics Studio renderer (GL thread only): background + text. The text uses a glyph
 * atlas whose channels hold fill (R), outline (G) and a soft copy (B, for shadow,
 * glow and blur), so colours, gradients, shadows and glow change without re-drawing
 * the letters. Preview and export share this class through [EternoGpuRenderer].
 */
internal class LyricsRenderer(private val context: Context?) {
    private var bgProgram = 0
    private var textProgram = 0
    private var atlasTex = 0
    private var atlasKey = ""
    private val cells = HashMap<Char, Int>()
    private var emAtlasPx = 1f
    /** Picture behind one background: an image texture, or a looping clip (1.67.0). */
    private inner class BgSlot {
        var imageTex = 0
        var imageUri = ""
        var imageAspect = 1f
        val media = CoverMediaLayer(context)
    }
    private val mainBg = BgSlot()
    // 1.67.0: the chorus background has its own picture.
    private val chorusSlot = BgSlot()
    private var secCueLines: List<LyricLine>? = null
    private var secSpans = LongArray(0)
    /** Export / thumbnail: wait for each exact frame of a background clip. */
    @Volatile var strictMedia = false
    /** Why an export could not read a Lyrics background clip, or null. */
    val mediaFailure: String? get() = mainBg.media.strictFailure ?: chorusSlot.media.strictFailure
    private var measureKey = ""
    private val advances = HashMap<Char, Float>()
    private var measurePaint: Paint? = null
    private var vao = 0
    private var vbo = 0
    /** Empty VAO for the background: no attribute arrays, so a stray enabled array
     *  left on the default VAO by another pass cannot cut the quad (seen on device:
     *  only one of the two triangles was drawn). */
    private var bgVao = 0
    private var partProgram = 0
    private var logoProgram = 0
    private var logoTex = 0
    private var logoUri = ""
    private var logoAspect = 1f
    /** Longest side of the logo texture in texels: the halo is sized in texels, not screen pixels. */
    private var logoSide = 1
    private var lastTexSide = 1
    private var instances: FloatBuffer = alloc(64)
    private var fadeProgram = 0
    // 1.62.0 camera: the frame is drawn into [postFbo], then moved onto the screen.
    private var postFbo = 0
    private var postTex = 0
    private var postW = 0
    private var postH = 0
    private var postProgram = 0
    // A size the driver refused: not retried every frame until the size changes or the context resets.
    private var postFailW = 0
    private var postFailH = 0
    private val camState = FloatArray(LyricCameraMath.SIZE)
    private var camCueLines: List<LyricLine>? = null
    private var camCues = LongArray(0)
    private val transState = FloatArray(LyricTransitionMath.SIZE)
    // 1.65.0 visualizer.
    private var vizProgram = 0
    private val vizSpec = FloatArray(64)
    private val vizBox = IntArray(4)
    // 1.66.0 cinema bars + light.
    private var cineProgram = 0
    private var cineCueLines: List<LyricLine>? = null
    private var cineSpans = LongArray(0)
    private val cinePhase = FloatArray(3)
    private var trCueLines: List<LyricLine>? = null
    private var trCueKey: LyricTransition? = null
    private var trCues = LongArray(0)
    private val logoMotion = FloatArray(LyricLogoMotion.SIZE)
    /** Uniform locations of the programs above (never deleted; cleared with the context). */
    private val uniforms = GlUniformCache()

    val measure = GlyphMeasure { c ->
        advances.getOrPut(c) {
            val p = measurePaint ?: return@getOrPut if (c == ' ') .28f else .58f
            p.measureText(c.toString()) / p.textSize
        }
    }

    fun reset() {
        bgProgram = 0; textProgram = 0; atlasTex = 0; atlasKey = ""; cells.clear(); atlasLines = null
        for (b in arrayOf(mainBg, chorusSlot)) { b.imageTex = 0; b.imageUri = ""; b.media.resetContext() }
        vao = 0; vbo = 0; bgVao = 0
        partProgram = 0; logoProgram = 0; logoTex = 0; logoUri = ""; fadeProgram = 0
        // The context is gone: its framebuffer and texture went with it.
        postFbo = 0; postTex = 0; postW = 0; postH = 0; postProgram = 0; postFailW = 0; postFailH = 0; vizProgram = 0; cineProgram = 0
        uniforms.clear()
    }

    /**
     * [startMs] / [endMs]: media times of the first and last frame of the exported window
     * (the whole song in the preview); [endMs] <= [startMs] when the length is unknown,
     * which turns off the fade out and the logo's exit.
     */
    fun draw(track: LyricsTrack, timeMs: Long, width: Int, height: Int, startMs: Long = 0L, endMs: Long = 0L,
             withFade: Boolean = true, spectrum: FloatArray? = null, clockFor: (Float) -> LyricBeatClock) {
        val clock = clockFor(track.beat.threshold)
        val bgBeat = track.background.beat
        val bgClock = if (bgBeat.enabled) clockFor(bgBeat.threshold) else LyricBeatClock.NONE
        val cam = track.extras.camera
        val tr = track.extras.transition
        // 1.62.0 camera / 1.63.0 transitions: both work on the finished frame.
        val wantPost = cam.active || tr.active
        val post = wantPost && ensurePost(width, height)
        if (!wantPost) releasePost()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (post) postFbo else 0)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_BLEND)
        if (bgProgram == 0) bgProgram = runCatching { link(BG_VS, BG_FS) }.onFailure { Log.e(TAG, "Fundo: shader recusado", it) }.getOrDefault(-1)
        if (textProgram == 0) textProgram = runCatching { link(TEXT_VS, TEXT_FS) }.onFailure { Log.e(TAG, "Texto: shader recusado", it) }.getOrDefault(-1)
        if (partProgram == 0) partProgram = runCatching { link(PART_VS, PART_FS) }.onFailure { Log.e(TAG, "Partículas: shader recusado", it) }.getOrDefault(-1)
        if (logoProgram == 0) logoProgram = runCatching { link(LOGO_VS, LOGO_FS) }.onFailure { Log.e(TAG, "Logo: shader recusado", it) }.getOrDefault(-1)
        // Background world: its own beat reactions (independent from the text).
        val bgEnv = if (bgBeat.enabled) bgClock.env(timeMs, 220f) else 0f
        val isGenWorld = track.background.mode.legacyWorld
        val bgPulse = when {
            bgBeat.enabled -> bgEnv * (if (isGenWorld) 0.45f + 0.55f * bgBeat.pulse else bgBeat.pulse)
            isGenWorld -> clock.env(timeMs, 220f) * 0.45f
            else -> 0f
        }
        // 1.67.0: the chorus world crossfades over the main one (constant alpha, opaque shader).
        val sec = track.extras.chorusBg
        if (sec.active && track.lines !== secCueLines) { secCueLines = track.lines; secSpans = LyricCinemaMath.chorusSpans(track) }
        val secAmt = if (sec.active) LyricSectionMath.amount(secSpans, timeMs, sec.fadeSec * 1000f) else 0f
        // The hidden background's clip starts decoding a little before a swap (no black first frames).
        val warm = sec.active && LyricSectionMath.nearSwap(secSpans, timeMs, sec.fadeSec * 1000f)
        if (secAmt < 1f) drawBackground(track.background, mainBg, timeMs, width, height, bgPulse)
        else if (warm) warmClip(track.background, mainBg, timeMs)
        if (!sec.active) chorusSlot.release()
        if (secAmt > 0f) drawBackground(sec.background, chorusSlot, timeMs, width, height, bgPulse, alpha = secAmt)
        else if (warm) warmClip(sec.background, chorusSlot, timeMs)
        drawParticles(track.background, timeMs, width, height, bgClock, bgEnv)
        if (track.extras.viz.active) drawViz(track.extras.viz, spectrum, width, height)
        val logo = track.background.logo
        if (logo.enabled) {
            val kick = if (LyricLogoMotion.needsKick(logo)) clockFor(bgBeat.threshold).env(timeMs, 200f) else 0f
            LyricLogoMotion.compute(logo, timeMs, startMs, endMs, kick, logoMotion)
        }
        val logoPulse = 1f + .12f * bgEnv * bgBeat.logoPulse
        if (logo.enabled && !logo.front) drawLogo(logo, width, height, logoPulse, timeMs)
        drawLyrics(track, timeMs, width, height, clock)
        if (logo.enabled && logo.front) drawLogo(logo, width, height, logoPulse, timeMs)
        if (post) drawCamera(track, cam, tr, timeMs, width, height, clockFor)
        // After the camera: the bars and the lens stay still while the scene moves.
        if (track.extras.cinema.active) drawCinema(track, timeMs, width, height, clockFor)
        if (withFade) drawFade(track.background.fade, timeMs, startMs, endMs)
    }

    /* ----------------------------------------------------------- visualizer */

    /** 1.65.0: spectrum shapes behind the text, premultiplied, shaded only inside their box. */
    private fun drawViz(v: LyricViz, spectrum: FloatArray?, width: Int, height: Int) {
        LyricVizMath.scissor(v, width, height, vizBox)
        if (vizBox[2] <= 0 || vizBox[3] <= 0) return
        if (vizProgram == 0) vizProgram = runCatching { link(BG_VS, VIZ_FS) }.onFailure { Log.e(TAG, "Visualizador: shader recusado", it) }.getOrDefault(-1)
        val p = vizProgram
        if (p <= 0) return
        LyricVizMath.pack(spectrum, vizSpec)
        val aspect = width.toFloat() / height.coerceAtLeast(1)
        GLES30.glUseProgram(p)
        GLES30.glUniform4fv(uniforms.loc(p, "uSpec"), 16, vizSpec, 0)
        GLES30.glUniform1i(uniforms.loc(p, "uStyle"), v.style.shader)
        GLES30.glUniform1f(uniforms.loc(p, "uAspect"), aspect)
        GLES30.glUniform2f(uniforms.loc(p, "uPos"), v.x, v.y)
        GLES30.glUniform2f(uniforms.loc(p, "uSize"), v.width, v.height)
        GLES30.glUniform1f(uniforms.loc(p, "uBars"), v.bars.toFloat())
        GLES30.glUniform1f(uniforms.loc(p, "uMirror"), if (v.mirror) 1f else 0f)
        GLES30.glUniform1f(uniforms.loc(p, "uOpacity"), v.opacity)
        GLES30.glUniform1f(uniforms.loc(p, "uGlow"), v.glow)
        GLES30.glUniform1f(uniforms.loc(p, "uPx"), 1f / height.coerceAtLeast(1))
        GLES30.glUniform1f(uniforms.loc(p, "uRing"), LyricVizMath.ringRadius(v, aspect))
        GLES30.glUniform3f(uniforms.loc(p, "uC1"), ((v.color1 shr 16) and 255) / 255f, ((v.color1 shr 8) and 255) / 255f, (v.color1 and 255) / 255f)
        GLES30.glUniform3f(uniforms.loc(p, "uC2"), ((v.color2 shr 16) and 255) / 255f, ((v.color2 shr 8) and 255) / 255f, (v.color2 and 255) / 255f)
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glScissor(vizBox[0], vizBox[1], vizBox[2], vizBox[3])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        if (bgVao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); bgVao = ids[0] }
        GLES30.glBindVertexArray(bgVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
    }

    /* --------------------------------------------------------------- cinema */

    /** 1.66.0: cinema bars, light rays and lens flare over the finished frame, premultiplied. */
    private fun drawCinema(track: LyricsTrack, timeMs: Long, width: Int, height: Int, clockFor: (Float) -> LyricBeatClock) {
        val c = track.extras.cinema
        if (track.lines !== cineCueLines) { cineCueLines = track.lines; cineSpans = LyricCinemaMath.chorusSpans(track) }
        val needKick = c.hasLight && c.beat > 0f || c.bars == LyricCinemaBars.KICK
        val kick = if (needKick) clockFor(track.background.beat.threshold).env(timeMs, 220f) else 0f
        val bar = LyricCinemaMath.barHeight(c, timeMs, cineSpans, kick)
        if (bar <= 0f && !c.hasLight) return
        if (cineProgram == 0) cineProgram = runCatching { link(BG_VS, CINEMA_FS) }.onFailure { Log.e(TAG, "Cinema: shader recusado", it) }.getOrDefault(-1)
        val p = cineProgram
        if (p <= 0) return
        LyricCinemaMath.phases(timeMs, cinePhase)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(p)
        GLES30.glUniform1f(uniforms.loc(p, "uAspect"), width.toFloat() / height.coerceAtLeast(1))
        GLES30.glUniform1f(uniforms.loc(p, "uPx"), 1f / height.coerceAtLeast(1))
        GLES30.glUniform2f(uniforms.loc(p, "uSrc"), c.lightX, c.lightY)
        GLES30.glUniform3f(uniforms.loc(p, "uLight"), c.rays, c.flare, kick * c.beat)
        GLES30.glUniform3f(uniforms.loc(p, "uPhase"), cinePhase[0], cinePhase[1], cinePhase[2])
        GLES30.glUniform3f(uniforms.loc(p, "uLightC"), ((c.lightColor shr 16) and 255) / 255f, ((c.lightColor shr 8) and 255) / 255f, (c.lightColor and 255) / 255f)
        GLES30.glUniform1f(uniforms.loc(p, "uBar"), bar)
        GLES30.glUniform3f(uniforms.loc(p, "uBarC"), ((c.barColor shr 16) and 255) / 255f, ((c.barColor shr 8) and 255) / 255f, (c.barColor and 255) / 255f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        if (bgVao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); bgVao = ids[0] }
        GLES30.glBindVertexArray(bgVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /* --------------------------------------------------------------- camera */

    private fun ensurePost(w: Int, h: Int): Boolean {
        if (w <= 0 || h <= 0) return false
        if (postFbo != 0 && postW == w && postH == h) return true
        if (w == postFailW && h == postFailH) return false
        releasePost()
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0); postTex = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, postTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glGenFramebuffers(1, ids, 0); postFbo = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, postFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, postTex, 0)
        val ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (!ok) { Log.e(TAG, "Câmera: framebuffer incompleto (${w}x$h)"); releasePost(); postFailW = w; postFailH = h; return false }
        postW = w; postH = h
        return true
    }

    /** Frees the camera's full-frame target (another scene is on screen). Cheap when there is none. */
    fun releaseCamera() = releasePost()

    private fun releasePost() {
        if (postFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(postFbo), 0)
        if (postTex != 0) GLES30.glDeleteTextures(1, intArrayOf(postTex), 0)
        postFbo = 0; postTex = 0; postW = 0; postH = 0
    }

    /** Moves the finished frame (in [postTex]) onto the screen through the camera. */
    private fun drawCamera(track: LyricsTrack, cam: LyricCamera, tr: LyricTransition, timeMs: Long, width: Int, height: Int,
                           clockFor: (Float) -> LyricBeatClock) {
        if (track.lines !== camCueLines) { camCueLines = track.lines; camCues = LyricCameraMath.partCues(track) }
        if (track.lines !== trCueLines || tr != trCueKey) {
            trCueLines = track.lines; trCueKey = tr; trCues = LyricTransitionMath.cues(track, tr)
        }
        LyricTransitionMath.evaluate(tr, trCues, timeMs, transState)
        val kick = if (cam.punch > 0f) clockFor(cam.threshold).env(timeMs, 170f) else 0f
        val strong = if (cam.shake > 0f) clockFor(maxOf(cam.threshold, LyricCameraMath.STRONG)).env(timeMs, 240f) else 0f
        LyricCameraMath.compute(cam, timeMs, kick, strong, camCues, width.toFloat() / height.coerceAtLeast(1), camState)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_BLEND)
        if (postProgram == 0) postProgram = runCatching { link(BG_VS, CAMERA_FS) }.onFailure { Log.e(TAG, "Câmera: shader recusado", it) }.getOrDefault(-1)
        val p = postProgram
        if (p <= 0) {
            // No camera shader: show the frame as it is rather than a black screen.
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, postFbo)
            GLES30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            return
        }
        GLES30.glUseProgram(p)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, postTex)
        GLES30.glUniform1i(uniforms.loc(p, "uScene"), 0)
        GLES30.glUniform1f(uniforms.loc(p, "uAspect"), width.toFloat() / height.coerceAtLeast(1))
        // Glitch and whip read up to ~0.08 outside the frame: a little extra zoom while they play
        // keeps the clamped edge column from stretching in.
        val trStyle = transState[LyricTransitionMath.STYLE]
        val edgeZoom = if (trStyle == 4f || trStyle == 5f) 1f + .09f * transState[LyricTransitionMath.AMOUNT] else 1f
        GLES30.glUniform4f(uniforms.loc(p, "uCam"), camState[LyricCameraMath.ZOOM] * edgeZoom, camState[LyricCameraMath.ROT],
            camState[LyricCameraMath.X], camState[LyricCameraMath.Y])
        GLES30.glUniform4f(uniforms.loc(p, "uTrans"), transState[LyricTransitionMath.STYLE], transState[LyricTransitionMath.AMOUNT],
            transState[LyricTransitionMath.PHASE], transState[LyricTransitionMath.SEED])
        if (bgVao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); bgVao = ids[0] }
        GLES30.glBindVertexArray(bgVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
    }

    /**
     * 1.61.0: the fade alone, over whatever the scene drew after [draw] with `withFade = false`
     * (opening card, subscribe button, countdown), so it fades out with the rest of the frame.
     */
    fun drawFadeOver(track: LyricsTrack, timeMs: Long, width: Int, height: Int, startMs: Long, endMs: Long) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        drawFade(track.background.fade, timeMs, startMs, endMs)
    }

    /* ----------------------------------------------------------------- fade */

    private fun drawFade(fade: LyricFade, timeMs: Long, startMs: Long, endMs: Long) {
        val cover = LyricFadeMath.cover(fade, timeMs, startMs, endMs)
        if (cover <= .001f) return
        if (fadeProgram == 0) fadeProgram = runCatching { link(BG_VS, FADE_FS) }.onFailure { Log.e(TAG, "Fade: shader recusado", it) }.getOrDefault(-1)
        if (fadeProgram <= 0) return
        val p = fadeProgram
        GLES30.glUseProgram(p)
        GLES30.glUniform4f(uniforms.loc(p, "uColor"), ((fade.color shr 16) and 255) / 255f * cover,
            ((fade.color shr 8) and 255) / 255f * cover, (fade.color and 255) / 255f * cover, cover)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        if (bgVao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); bgVao = ids[0] }
        GLES30.glBindVertexArray(bgVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * Block 9: only the lyrics, over a frame another scene already drew (the Cover
     * Stage), into the framebuffer and viewport bound now: the scene's own target, so
     * the frame's final composite (preview and export) carries the text. No background,
     * particles or logo; the text blends premultiplied as in the Lyrics scene.
     */
    fun drawOverlay(track: LyricsTrack, timeMs: Long, width: Int, height: Int, clockFor: (Float) -> LyricBeatClock) {
        if (!track.enabled || track.lines.isEmpty() || width <= 0 || height <= 0) return
        GLES30.glDisable(GLES30.GL_BLEND)
        if (textProgram == 0) textProgram = runCatching { link(TEXT_VS, TEXT_FS) }.onFailure { Log.e(TAG, "Texto: shader recusado", it) }.getOrDefault(-1)
        drawLyrics(track, timeMs, width, height, clockFor(track.beat.threshold))
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawLyrics(track: LyricsTrack, timeMs: Long, width: Int, height: Int, clock: LyricBeatClock) {
        if (!track.enabled || track.lines.isEmpty() || textProgram <= 0) return
        prepareFont(track)
        val aspect = width.toFloat() / height.coerceAtLeast(1)
        val frame = LyricsMotion.frame(track, timeMs, aspect, measure, clock)
        if (frame.glyphs.isEmpty() && frame.boxes.isEmpty()) return
        prepareAtlas(track)
        if (atlasTex == 0) return
        // Effect stack: each effect's strength, optionally boosted by strong kicks.
        val fxEnv = if (track.fx.any { it.enabled && it.beat > 0f }) clock.env(timeMs, 200f) else 0f
        fun fx(type: LyricFxType): LyricFx? = track.fx.firstOrNull { it.enabled && it.type == type }
        fun amt(f: LyricFx?) = if (f == null) 0f else (f.amount * (1f + f.beat * fxEnv * 1.5f)).coerceIn(0f, 2f)
        // Motion Blur and Eco: the same scene evaluated slightly earlier (real temporal samples).
        val trails = ArrayList<Pair<LyricsFrame, Float>>()
        fx(LyricFxType.MOTION_BLUR)?.let { f ->
            val a = amt(f); val shutterMs = (.25f + .75f * f.p1) * 33f
            for (i in 1..5) trails.add(LyricsMotion.frame(track, timeMs - (shutterMs * i / 5f).toLong(), aspect, measure, clock) to
                .38f * a * (1f - i / 6f))
        }
        fx(LyricFxType.ECHO)?.let { f ->
            val a = amt(f); val count = 1 + (f.p1 * 5).toInt(); val gap = 40f + f.p2 * 260f
            for (i in 1..count) trails.add(LyricsMotion.frame(track, timeMs - (gap * i).toLong(), aspect, measure, clock) to
                .6f * a * Math.pow(.65, i.toDouble()).toFloat())
        }
        val look = FxLook(
            split = amt(fx(LyricFxType.RGB_SPLIT)),
            glow = amt(fx(LyricFxType.DEEP_GLOW)), glowReach = fx(LyricFxType.DEEP_GLOW)?.p1 ?: .5f,
            sweep = amt(fx(LyricFxType.LIGHT_SWEEP)),
            sweepPos = fx(LyricFxType.LIGHT_SWEEP)?.let { ((timeMs / 1000f) * (.2f + f2(it.p1) * 1.2f)) % 1.8f - .4f } ?: 0f,
            sweepWidth = fx(LyricFxType.LIGHT_SWEEP)?.let { .05f + it.p2 * .3f } ?: .1f,
            warp = amt(fx(LyricFxType.LIQUID_WARP)),
            warpFreq = fx(LyricFxType.LIQUID_WARP)?.let { 4f + it.p1 * 18f } ?: 8f,
            warpPhase = fx(LyricFxType.LIQUID_WARP)?.let { timeMs / 1000f * (1f + it.p2 * 8f) } ?: 0f,
            shadowAmt = amt(fx(LyricFxType.LONG_SHADOW)),
            shadowLen = fx(LyricFxType.LONG_SHADOW)?.let { 1f + it.p1 * 9f } ?: 1f,
            scanAmt = amt(fx(LyricFxType.SCAN_LINES)),
            scanDensity = fx(LyricFxType.SCAN_LINES)?.let { .4f + it.p1 * 1.2f } ?: .7f,
            // 1.60.0 effects: all from media time (and the kick envelope through amt()).
            holo = amt(fx(LyricFxType.HOLOGRAM)).coerceAtMost(1f),
            holoDensity = fx(LyricFxType.HOLOGRAM)?.let { .5f + it.p1 * 1.5f } ?: 1f,
            holoPhase = fx(LyricFxType.HOLOGRAM)?.let { timeMs / 1000f * (.3f + it.p2 * 2f) } ?: 0f,
            flicker = fx(LyricFxType.NEON_FLICKER)?.let { f -> neonFlicker(amt(f), f.p1, timeMs) } ?: 1f,
            flow = amt(fx(LyricFxType.GRADIENT_FLOW)).coerceAtMost(1f),
            flowPhase = fx(LyricFxType.GRADIENT_FLOW)?.let { (timeMs / 1000f * (.05f + it.p1 * .6f)) % 1f } ?: 0f,
            flowRainbow = (fx(LyricFxType.GRADIENT_FLOW)?.p2 ?: 0f) >= .5f,
            chrome = amt(fx(LyricFxType.CHROME)).coerceAtMost(1f),
            chromeShine = fx(LyricFxType.CHROME)?.p1 ?: .5f,
            pixel = fx(LyricFxType.PIXELATE)?.let { if (it.amount <= 0f) 0f else (.15f + .85f * it.p1) * amt(it).coerceAtMost(1f) } ?: 0f,
            fire = amt(fx(LyricFxType.FIRE)).coerceAtMost(1f),
            firePhase = fx(LyricFxType.FIRE)?.let { (timeMs / 1000f * (.5f + it.p1 * 2.5f)) % FIRE_WRAP } ?: 0f,
            blocks = amt(fx(LyricFxType.GLITCH_BLOCKS)).coerceAtMost(1.5f),
            blockSeed = fx(LyricFxType.GLITCH_BLOCKS)?.let { kotlin.math.floor(timeMs / 1000f * (4f + it.p1 * 16f)) % 997f } ?: 0f)
        drawText(track.style, frame, trails, look, height)
    }

    private fun f2(x: Float) = x * x

    /** Neon flicker: per time step, sometimes dim, sometimes almost off (media time only). */
    private fun neonFlicker(amount: Float, freq: Float, timeMs: Long): Float {
        val step = kotlin.math.floor(timeMs / 1000f * (8f + freq * 20f)).toInt()
        val r = LyricLogoMotion.hash(step * 7 + 3)
        val a = amount.coerceAtMost(1.5f)
        return when {
            r < .12f * a -> .1f + .4f * LyricLogoMotion.hash(step + 19)
            r < .25f * a -> .7f
            else -> 1f
        }
    }

    private class FxLook(val split: Float, val glow: Float, val glowReach: Float, val sweep: Float,
                         val sweepPos: Float, val sweepWidth: Float, val warp: Float, val warpFreq: Float, val warpPhase: Float,
                         val shadowAmt: Float = 0f, val shadowLen: Float = 1f, val scanAmt: Float = 0f, val scanDensity: Float = .7f,
                         val holo: Float = 0f, val holoDensity: Float = 1f, val holoPhase: Float = 0f, val flicker: Float = 1f,
                         val flow: Float = 0f, val flowPhase: Float = 0f, val flowRainbow: Boolean = false,
                         val chrome: Float = 0f, val chromeShine: Float = .5f, val pixel: Float = 0f,
                         val fire: Float = 0f, val firePhase: Float = 0f, val blocks: Float = 0f, val blockSeed: Float = 0f)

    /* ------------------------------------------------------------ background */

    private fun BgSlot.release() {
        if (imageTex != 0) GLES30.glDeleteTextures(1, intArrayOf(imageTex), 0)
        imageTex = 0; imageUri = ""
        media.release()
    }

    /** Decodes a hidden background's clip without GPU work, so it is ready when it shows. */
    private fun warmClip(bg: LyricBackground, slot: BgSlot, timeMs: Long) {
        if (bg.mode != LyricBackgroundMode.VIDEO || bg.videoUri.isBlank()) return
        slot.media.update(bg.videoUri, true, timeMs * 1000L, bg.videoSpeed, strict = false, visible = false, mips = false)
    }

    /** Frees the background clips' decoders and pictures (another scene is on screen). GL thread. */
    fun releaseMedia() { mainBg.release(); chorusSlot.release() }

    /** Gives the clips' hardware decoders back; any thread (the editor closing). */
    fun releaseMediaDecoders() { mainBg.media.releaseDecoder(); chorusSlot.media.releaseDecoder() }

    private fun drawBackground(bg: LyricBackground, slot: BgSlot, timeMs: Long, width: Int, height: Int, pulse: Float,
                               alpha: Float = 1f) {
        if (bgProgram <= 0) { GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        if (bg.mode == LyricBackgroundMode.IMAGE && bg.imageUri != slot.imageUri) {
            if (slot.imageTex != 0) GLES30.glDeleteTextures(1, intArrayOf(slot.imageTex), 0)
            val (tex, aspect) = loadTexture(bg.imageUri, 2048)
            slot.imageTex = tex; slot.imageUri = bg.imageUri; if (tex != 0) slot.imageAspect = aspect
        }
        // 1.67.0: a looping clip, brought to the media time (exact frame in an export).
        var picture = if (bg.mode == LyricBackgroundMode.IMAGE) slot.imageTex else 0
        var pictureAspect = slot.imageAspect
        if (bg.mode == LyricBackgroundMode.VIDEO && bg.videoUri.isNotBlank()) {
            // Levels only for the blur (textureLod); the texture is complete without them.
            if (slot.media.update(bg.videoUri, true, timeMs * 1000L, bg.videoSpeed, strictMedia, visible = true, mips = bg.blur > .001f)) {
                picture = slot.media.texture
                pictureAspect = slot.media.width.toFloat() / slot.media.height.coerceAtLeast(1)
            }
        } else if (bg.mode != LyricBackgroundMode.VIDEO) slot.media.release()
        if (bg.mode != LyricBackgroundMode.IMAGE && slot.imageTex != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(slot.imageTex), 0); slot.imageTex = 0; slot.imageUri = ""
        }
        // Blend only after the clip's frame conversion above (its own pass must not blend).
        if (alpha < 1f) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendColor(0f, 0f, 0f, alpha)
            GLES30.glBlendFunc(GLES30.GL_CONSTANT_ALPHA, GLES30.GL_ONE_MINUS_CONSTANT_ALPHA)
        } else GLES30.glDisable(GLES30.GL_BLEND)
        val p = bgProgram
        GLES30.glUseProgram(p)
        fun u(n: String) = uniforms.loc(p, n)
        GLES30.glUniform1i(u("uMode"), bg.mode.shaderMode)
        color3(u("uC1"), bg.color1); color3(u("uC2"), bg.color2); color3(u("uC3"), bg.color3)
        GLES30.glUniform1f(u("uAngle"), Math.toRadians(bg.angle.toDouble()).toFloat())
        GLES30.glUniform1f(u("uTime"), timeMs / 1000f * bg.speed)
        GLES30.glUniform1f(u("uClock"), timeMs / 1000f)
        GLES30.glUniform1f(u("uDim"), bg.dim)
        GLES30.glUniform1f(u("uBlur"), bg.blur)
        GLES30.glUniform1f(u("uVignette"), bg.vignette)
        GLES30.glUniform1f(u("uGrain"), bg.grain)
        GLES30.glUniform1f(u("uPulse"), pulse)
        GLES30.glUniform2f(u("uRes"), width.toFloat(), height.toFloat())
        GLES30.glUniform1f(u("uImageAspect"), pictureAspect)
        GLES30.glUniform1i(u("uHasImage"), if (picture != 0) 1 else 0)
        GLES30.glUniform1f(u("uKen"), bg.kenBurns)
        GLES30.glUniform1f(u("uSat"), bg.saturation)
        color3(u("uTint"), bg.tint)
        GLES30.glUniform1f(u("uTintAmt"), bg.tintAmount)
        GLES30.glUniform1f(u("uLeak"), bg.lightLeak)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, picture)
        GLES30.glUniform1i(u("uImage"), 0)
        if (bgVao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); bgVao = ids[0] }
        GLES30.glBindVertexArray(bgVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /* ------------------------------------------------------------ particles */

    private fun drawParticles(bg: LyricBackground, timeMs: Long, width: Int, height: Int, clock: LyricBeatClock, env: Float) {
        val layers = bg.particles.filter { it.enabled && it.opacity > 0f }
        if (layers.isEmpty() || partProgram <= 0) return
        val p = partProgram
        GLES30.glUseProgram(p)
        fun u(n: String) = uniforms.loc(p, n)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        if (bgVao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); bgVao = ids[0] }
        GLES30.glBindVertexArray(bgVao)
        val beat = bg.beat
        // Musical time: runs faster after strong kicks only when the background follows the beat.
        val phase = clock.phase(timeMs, if (beat.enabled) beat.particleSpeed else 0f).toFloat()
        for (l in layers) {
            GLES30.glUniform1i(u("uType"), l.type.ordinal)
            GLES30.glUniform1f(u("uTime"), phase * (.25f + 1.75f * l.speed))
            GLES30.glUniform1f(u("uClock"), timeMs / 1000f)
            GLES30.glUniform1f(u("uDensity"), l.density)
            GLES30.glUniform1f(u("uSize"), (l.size + if (beat.enabled) beat.particleSize * env * .6f else 0f).coerceIn(0f, 1.6f))
            GLES30.glUniform1f(u("uOpacity"), l.opacity)
            color3(u("uColor"), l.color)
            GLES30.glUniform1f(u("uAngle"), Math.toRadians(l.angle.toDouble()).toFloat())
            GLES30.glUniform1f(u("uDepth"), l.depth)
            GLES30.glUniform1f(u("uFlash"), if (beat.enabled) beat.particleFlash * env else 0f)
            GLES30.glUniform2f(u("uRes"), width.toFloat(), height.toFloat())
            val aspect = width.toFloat() / height.coerceAtLeast(1)
            GLES30.glUniform2f(u("uCenter"), (l.centerX - .5f) * aspect, l.centerY - .5f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /* ----------------------------------------------------------------- logo */

    private fun drawLogo(logo: LyricLogo, width: Int, height: Int, pulse: Float, timeMs: Long) {
        if (logoProgram <= 0) return
        if (logo.uri != logoUri) {
            if (logoTex != 0) GLES30.glDeleteTextures(1, intArrayOf(logoTex), 0)
            val loaded = loadTexture(logo.uri, 1024)
            logoTex = loaded.first; logoAspect = loaded.second; logoUri = logo.uri; logoSide = lastTexSide
        }
        if (logoTex == 0) return
        val m = logoMotion
        val opacity = logo.opacity * m[LyricLogoMotion.ALPHA]
        if (opacity <= .001f || m[LyricLogoMotion.SCALE] <= .001f) return
        val p = logoProgram
        GLES30.glUseProgram(p)
        fun u(n: String) = uniforms.loc(p, n)
        val pad = LyricLogoMotion.pad(logo)
        val w = logo.size * width * pulse * m[LyricLogoMotion.SCALE]
        val h = w / logoAspect.coerceAtLeast(.05f)
        GLES30.glUniform2f(u("uCenter"), (logo.x + m[LyricLogoMotion.DX]) * width, (logo.y + m[LyricLogoMotion.DY]) * height)
        GLES30.glUniform2f(u("uHalf"), w / 2f * (1f + 2f * pad), h / 2f * (1f + 2f * pad))
        GLES30.glUniform1f(u("uRot"), Math.toRadians(logo.rotation.toDouble()).toFloat() + m[LyricLogoMotion.ROT])
        GLES30.glUniform2f(u("uFrame"), width.toFloat(), height.toFloat())
        GLES30.glUniform1f(u("uOpacity"), opacity)
        GLES30.glUniform1f(u("uPad"), pad)
        // Halo and shadow softness from the mip chain: a mip texel ~4% of the logo, counted in
        // texture texels, so the look is the same at any image size and any export size.
        val lod = (kotlin.math.ln(max(1f, logoSide * .04f)) / kotlin.math.ln(2f)).coerceIn(0f, 7f)
        GLES30.glUniform1f(u("uSoftLod"), lod)
        GLES30.glUniform1f(u("uGlow"), logo.glow)
        color3(u("uGlowColor"), logo.glowColor)
        GLES30.glUniform1f(u("uShadow"), logo.shadow)
        GLES30.glUniform1f(u("uShine"), if (m[LyricLogoMotion.SHINE] >= -.5f) logo.shine else 0f)
        GLES30.glUniform1f(u("uShinePos"), m[LyricLogoMotion.SHINE])
        GLES30.glUniform1f(u("uSplit"), m[LyricLogoMotion.SPLIT])
        // Soft-focus entrance: up to ~1.3x the halo's mip, proportional to the logo like the halo.
        GLES30.glUniform1f(u("uBlurLod"), (lod + 1.5f) * (m[LyricLogoMotion.BLUR] / 5f))
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, logoTex)
        GLES30.glUniform1i(u("uTex"), 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        if (bgVao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); bgVao = ids[0] }
        GLES30.glBindVertexArray(bgVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** Decodes an image (content://) into a mipmapped texture; returns (texture, width/height). */
    private fun loadTexture(uriString: String, maxSide: Int): Pair<Int, Float> {
        val ctx = context ?: return 0 to 1f
        if (uriString.isBlank()) return 0 to 1f
        return runCatching {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val opts = BitmapFactory.Options().apply { inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / maxSide) }
            val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@runCatching 0 to 1f
            val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
            lastTexSide = max(bmp.width, bmp.height).coerceAtLeast(1)
            val ids = IntArray(1); GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            bmp.recycle()
            ids[0] to aspect
        }.onFailure { Log.w(TAG, "Imagem inacessível", it) }.getOrDefault(0 to 1f)
    }

    /* ------------------------------------------------------------------ text */

    private fun typeface(style: LyricTextStyle): Typeface {
        if (style.font == LyricFont.CUSTOM && style.customFontPath.isNotBlank()) {
            runCatching { Typeface.createFromFile(File(style.customFontPath)) }.getOrNull()?.let { return it }
        }
        if (style.font.resId != 0) {
            context?.let { runCatching { androidx.core.content.res.ResourcesCompat.getFont(it, style.font.resId) }.getOrNull() }
                ?.let { return it }
        }
        return Typeface.create(style.font.family, if (style.font.bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun prepareFont(track: LyricsTrack) {
        val key = "${track.style.font}|${track.style.customFontPath}"
        if (key == measureKey && measurePaint != null) return
        measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = typeface(track.style); textSize = 100f }
        advances.clear(); measureKey = key
    }

    private var atlasLines: List<LyricLine>? = null
    private var atlasStyleKey = ""
    private var atlasTranslation = false

    private fun prepareAtlas(track: LyricsTrack) {
        val style = track.style
        // Cheap check first: same lines object and same style key → nothing to rebuild.
        val trOn = track.translation.enabled
        if (atlasTex != 0 && track.lines === atlasLines && style.atlasKey() == atlasStyleKey && trOn == atlasTranslation) return
        atlasLines = track.lines; atlasStyleKey = style.atlasKey(); atlasTranslation = trOn
        val chars = LinkedHashSet<Char>()
        track.lines.forEach { l -> (if (style.uppercase) l.text.uppercase() else l.text).forEach { if (it != ' ' && it != '*') chars.add(it) } }
        LyricsMotion.SCRAMBLE_SET.forEach { chars.add(it) }
        // 1.15.0: the translation's letters last and only when it is on, so a long script
        // (e.g. Japanese) can never push the phrase's own letters out of the atlas.
        if (trOn) track.lines.forEach { l ->
            l.translation?.let { t -> (if (style.uppercase) t.uppercase() else t).forEach { if (it != ' ') chars.add(it) } }
        }
        if (chars.size > COLS * COLS - 1)
            Log.w(TAG, "Atlas cheio: ${chars.size - (COLS * COLS - 1)} letras da tradução ficam de fora")
        val key = style.atlasKey() + "|" + trOn + "|" + chars.joinToString("")
        if (key == atlasKey && atlasTex != 0) return
        if (atlasTex != 0) GLES30.glDeleteTextures(1, intArrayOf(atlasTex), 0)
        atlasTex = 0; cells.clear(); atlasKey = key
        val list = chars.take(COLS * COLS - 1)
        val cell = CELL_PX
        val em = cell / LyricsMotion.CELL_EM
        emAtlasPx = em
        val size = COLS * cell
        val fill = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        val stroke = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        val soft = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        val tf = typeface(style)
        val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = em; textAlign = Paint.Align.CENTER }
        val pStroke = Paint(pFill).apply {
            this.style = Paint.Style.STROKE; strokeWidth = max(0f, style.strokeWidth * em * 2); strokeJoin = Paint.Join.ROUND
        }
        val blurPx = max(2f, (if (style.shadowBlur > 0f) style.shadowBlur else .05f) * em)
        val pSoft = Paint(pFill).apply { maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL) }
        val fm = pFill.fontMetrics
        val cf = Canvas(fill); val cs = Canvas(stroke); val cb = Canvas(soft)
        list.forEachIndexed { i, c ->
            val col = i % COLS; val row = i / COLS
            val cx = col * cell + cell / 2f
            val cy = row * cell + cell / 2f - (fm.ascent + fm.descent) / 2f
            val str = c.toString()
            cf.drawText(str, cx, cy, pFill)
            if (style.strokeWidth > 0f) cs.drawText(str, cx, cy, pStroke)
            cb.drawText(str, cx, cy, pSoft)
            cells[c] = i
        }
        // Last cell: a rounded box for the line background (all channels solid).
        val boxIdx = COLS * COLS - 1
        val bx = (boxIdx % COLS) * cell.toFloat(); val by = (boxIdx / COLS) * cell.toFloat()
        val rect = RectF(bx + 6, by + 6, bx + cell - 6, by + cell - 6)
        val pBox = Paint(Paint.ANTI_ALIAS_FLAG)
        cf.drawRoundRect(rect, cell * .18f, cell * .18f, pBox)
        val a = ByteArray(size * size); val b = ByteArray(size * size); val s = ByteArray(size * size)
        fill.copyPixelsToBuffer(ByteBuffer.wrap(a)); stroke.copyPixelsToBuffer(ByteBuffer.wrap(b)); soft.copyPixelsToBuffer(ByteBuffer.wrap(s))
        fill.recycle(); stroke.recycle(); soft.recycle()
        val rgba = ByteBuffer.allocateDirect(size * size * 4)
        for (i in 0 until size * size) { rgba.put(a[i]); rgba.put(b[i]); rgba.put(s[i]); rgba.put(-1) }
        rgba.position(0)
        val ids = IntArray(1); GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, size, size, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, rgba)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        atlasTex = ids[0]
    }

    private fun drawText(style: LyricTextStyle, frame: LyricsFrame, trails: List<Pair<LyricsFrame, Float>>, look: FxLook,
                         targetHeightPx: Int) {
        if (vao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0); vao = ids[0]
            GLES30.glGenBuffers(1, ids, 0); vbo = ids[0]
        }
        val p = textProgram
        GLES30.glUseProgram(p)
        fun u(n: String) = uniforms.loc(p, n)
        GLES30.glUniform2f(u("uFrame"), frame.width, frame.height)
        GLES30.glUniform1f(u("uCols"), COLS.toFloat())
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlasTex)
        GLES30.glUniform1i(u("uAtlas"), 0)
        color4(u("uFill"), style.fill); color4(u("uFill2"), style.fill2)
        GLES30.glUniform1i(u("uGradient"), style.gradient.ordinal)
        color4(u("uStroke"), style.strokeColor)
        GLES30.glUniform1f(u("uStrokeOn"), if (style.strokeWidth > 0f) 1f else 0f)
        color4(u("uShadow"), style.shadowColor)
        GLES30.glUniform1f(u("uShadowOpacity"), style.shadowOpacity)
        color4(u("uGlowColor"), style.glowColor)
        GLES30.glUniform1f(u("uGlow"), style.glow)
        color4(u("uHighlight"), style.highlight)
        color4(u("uBox"), style.boxColor)
        GLES30.glUniform1f(u("uBoxOpacity"), style.boxOpacity)
        GLES30.glUniform1f(u("uAlphaMul"), 1f)
        GLES30.glUniform1f(u("uSplit"), look.split * .8f)
        GLES30.glUniform1f(u("uSweepAmt"), look.sweep)
        GLES30.glUniform1f(u("uSweepPos"), look.sweepPos)
        GLES30.glUniform1f(u("uSweepWidth"), look.sweepWidth)
        GLES30.glUniform1f(u("uWarpAmt"), look.warp)
        GLES30.glUniform1f(u("uWarpFreq"), look.warpFreq)
        GLES30.glUniform1f(u("uWarpPhase"), look.warpPhase)
        GLES30.glUniform1f(u("uGlowAmt"), look.glow)
        GLES30.glUniform1f(u("uScanAmt"), look.scanAmt)
        GLES30.glUniform1f(u("uScanDensity"), look.scanDensity)
        // Scan lines count against the real target height (gl_FragCoord is in target pixels), so a
        // half-size preview target and a native export draw the same number of lines.
        GLES30.glUniform1f(u("uScanPx"), targetHeightPx.toFloat())
        GLES30.glUniform1f(u("uGlowLod"), 1.5f + 2.5f * look.glowReach)
        GLES30.glUniform1f(u("uHolo"), look.holo)
        GLES30.glUniform1f(u("uHoloDensity"), look.holoDensity)
        GLES30.glUniform1f(u("uHoloPhase"), look.holoPhase)
        GLES30.glUniform1f(u("uFlicker"), look.flicker)
        GLES30.glUniform1f(u("uFlow"), look.flow)
        GLES30.glUniform1f(u("uFlowPhase"), look.flowPhase)
        GLES30.glUniform1f(u("uFlowRainbow"), if (look.flowRainbow) 1f else 0f)
        GLES30.glUniform1f(u("uChrome"), look.chrome)
        GLES30.glUniform1f(u("uChromeShine"), look.chromeShine)
        GLES30.glUniform1f(u("uPixel"), look.pixel)
        GLES30.glUniform1f(u("uFire"), look.fire)
        GLES30.glUniform1f(u("uFirePhase"), look.firePhase)
        GLES30.glUniform1f(u("uBlocks"), look.blocks)
        GLES30.glUniform1f(u("uBlockSeed"), look.blockSeed)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        val boxCell = (COLS * COLS - 1).toFloat()
        // Pass 2 = line boxes, 0 = shadows, 1 = letters (glow, outline, fill).
        if (frame.boxes.isNotEmpty()) {
            begin(frame.boxes.size)
            frame.boxes.forEach { b ->
                put(b.cx, b.cy, b.w / 2, b.h / 2, b.rot, b.alpha, 0f, 0f, 0f, 0f, .5f, .5f, boxCell, 0)
            }
            flush(p, 2)
        }
        val half = LyricsMotion.CELL_EM / 2
        // Motion Blur / Eco samples, behind everything else.
        for ((f, w) in trails) {
            if (w <= .003f) continue
            begin(f.glyphs.size)
            f.glyphs.forEach { g ->
                val cell = cells[g.ch] ?: return@forEach
                put(g.x, g.y, half * g.em * g.sx, half * g.em * g.sy, g.rot, g.alpha, g.blur, g.glitch,
                    g.highlight, g.glow, g.u, g.v, cell.toFloat(), g.tint)
            }
            GLES30.glUniform1f(u("uAlphaMul"), w.coerceIn(0f, 1f))
            flush(p, 1)
        }
        GLES30.glUniform1f(u("uAlphaMul"), 1f)
        if (style.shadowOpacity > .001f || look.shadowAmt > .001f) {
            val shadowOp = minOf(1f, maxOf(style.shadowOpacity, look.shadowAmt * .9f))
            val len = if (look.shadowAmt > .001f) look.shadowLen else 1f
            val sdx = (if (style.shadowOpacity > .001f) style.shadowDx else .02f) * len
            val sdy = (if (style.shadowOpacity > .001f) style.shadowDy else .02f) * len
            GLES30.glUniform1f(u("uShadowOpacity"), shadowOp)
            begin(frame.glyphs.size)
            frame.glyphs.forEach { g ->
                val cell = cells[g.ch] ?: return@forEach
                put(g.x + sdx * g.em, g.y + sdy * g.em, half * g.em * g.sx, half * g.em * g.sy,
                    g.rot, g.alpha, g.blur, 0f, 0f, 0f, g.u, g.v, cell.toFloat(), 0)
            }
            flush(p, 0)
        }
        if (look.glow > .001f) {
            // Deep Glow: a wider, softer copy (lower mip of the soft channel on a larger quad).
            val grow = 1.2f + .5f * look.glowReach
            begin(frame.glyphs.size)
            frame.glyphs.forEach { g ->
                val cell = cells[g.ch] ?: return@forEach
                put(g.x, g.y, half * g.em * g.sx * grow, half * g.em * g.sy * grow, g.rot, g.alpha, 0f, 0f,
                    0f, 0f, g.u, g.v, cell.toFloat(), 0)
            }
            flush(p, 3)
        }
        begin(frame.glyphs.size)
        frame.glyphs.forEach { g ->
            val cell = cells[g.ch] ?: return@forEach
            put(g.x, g.y, half * g.em * g.sx, half * g.em * g.sy, g.rot, g.alpha, g.blur, g.glitch,
                g.highlight, g.glow, g.u, g.v, cell.toFloat(), g.tint)
        }
        flush(p, 1)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private var count = 0

    private fun begin(n: Int) {
        if (instances.capacity() < n * STRIDE) instances = alloc(n + 32)
        instances.clear(); count = 0
    }

    private fun put(x: Float, y: Float, hw: Float, hh: Float, rot: Float, alpha: Float, blur: Float, glitch: Float,
                    hl: Float, glow: Float, u: Float, v: Float, cell: Float, tint: Int) {
        instances.put(x).put(y).put(hw).put(hh).put(rot).put(alpha).put(blur).put(glitch)
            .put(hl).put(glow).put(u).put(v).put(cell)
            .put(((tint shr 16) and 255) / 255f).put(((tint shr 8) and 255) / 255f).put((tint and 255) / 255f)
            .put(((tint ushr 24) and 255) / 255f)
        count++
    }

    private fun flush(p: Int, pass: Int) {
        if (count == 0) return
        instances.flip()
        GLES30.glUniform1i(uniforms.loc(p, "uPass"), pass)
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, count * STRIDE * 4, instances, GLES30.GL_STREAM_DRAW)
        val bytes = STRIDE * 4
        // a0 = centre+half, a1 = rot/alpha/blur/glitch, a2 = highlight/glow/u/v, a3 = cell, a4 = tint.
        attr(0, 4, bytes, 0); attr(1, 4, bytes, 16); attr(2, 4, bytes, 32); attr(3, 1, bytes, 48); attr(4, 4, bytes, 52)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, count)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun attr(loc: Int, size: Int, stride: Int, offset: Int) {
        GLES30.glEnableVertexAttribArray(loc)
        GLES30.glVertexAttribPointer(loc, size, GLES30.GL_FLOAT, false, stride, offset)
        GLES30.glVertexAttribDivisor(loc, 1)
    }

    private fun color3(loc: Int, c: Int) =
        GLES30.glUniform3f(loc, ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f)

    private fun color4(loc: Int, c: Int) =
        GLES30.glUniform4f(loc, ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f,
            ((c ushr 24) and 255) / 255f)

    private fun link(vs: String, fs: String): Int {
        fun shader(type: Int, src: String): Int {
            val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s)
            val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES30.glGetShaderInfoLog(s) }
            return s
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, shader(GLES30.GL_VERTEX_SHADER, vs))
        GLES30.glAttachShader(p, shader(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GLES30.glGetProgramInfoLog(p) }
        return p
    }

    companion object {
        /** Fire phase wraps at a whole number of 2π turns, so sin(phase·3/5/20) never jumps. */
        const val FIRE_WRAP = 402.12386f // 64 · 2π
        private const val TAG = "EternoLyrics"
        const val COLS = 14
        const val CELL_PX = 144
        const val STRIDE = 17
        private fun alloc(n: Int): FloatBuffer =
            ByteBuffer.allocateDirect(n * STRIDE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        const val BG_VS = """#version 300 es
precision highp float;
out vec2 vUv;
void main() {
    vec2 c = vec2((gl_VertexID & 1) == 1 ? 1.0 : -1.0, (gl_VertexID & 2) == 2 ? 1.0 : -1.0);
    vUv = c * 0.5 + 0.5;
    gl_Position = vec4(c, 0.0, 1.0);
}
"""
        const val BG_FS = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform int uMode;
uniform vec3 uC1;
uniform vec3 uC2;
uniform vec3 uC3;
uniform float uAngle;
uniform float uTime;
uniform float uClock;
uniform float uDim;
uniform float uBlur;
uniform float uVignette;
uniform float uGrain;
uniform float uPulse;
uniform vec2 uRes;
uniform float uImageAspect;
uniform int uHasImage;
uniform sampler2D uImage;
uniform float uKen;
uniform float uSat;
uniform vec3 uTint;
uniform float uTintAmt;
uniform float uLeak;
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float vnoise(vec2 p) {
    vec2 i = floor(p); vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float a = 0.5;
    float s = 0.0;
    // Four octaves: two of these per pixel must still hold 60 fps in the preview.
    for (int i = 0; i < 4; i++) { s += a * vnoise(p); p = p * 2.03 + vec2(1.7, 9.2); a *= 0.5; }
    return s;
}
// Stars on a fixed grid in frame units (never in pixels), so preview and export match.
float starField(vec2 uv, float aspect, float cells, float keep) {
    vec2 g = uv * vec2(aspect, 1.0) * cells;
    vec2 id = floor(g);
    float h = hash(id);
    if (h < keep) return 0.0;
    vec2 o = (vec2(hash(id + 3.1), hash(id + 7.7)) - 0.5) * 0.6;
    return smoothstep(0.14, 0.0, length(fract(g) - 0.5 - o)) * (0.6 + 0.4 * hash(id + 1.3));
}
vec3 ramp3(float t) { return t < 0.5 ? mix(uC1, uC2, t * 2.0) : mix(uC2, uC3, t * 2.0 - 1.0); }
float sdHexBg(vec2 p, float r) {
    const vec3 k = vec3(-0.866025404, 0.5, 0.577350269);
    p = abs(p);
    p -= 2.0 * min(dot(k.xy, p), 0.0) * k.xy;
    p -= vec2(clamp(p.x, -k.z * r, k.z * r), r);
    return length(p) * sign(p.y);
}
void main() {
    vec2 uv = vUv;
    // Ken Burns: slow zoom and drift (time-based, so export matches preview).
    float kz = 1.0 + 0.09 * uKen * (0.5 + 0.5 * sin(uClock * 0.07));
    uv = (uv - 0.5) / kz + 0.5 + uKen * 0.03 * vec2(sin(uClock * 0.05), cos(uClock * 0.043));
    // Beat pulse (only when enabled in the studio): a gentle zoom towards the centre.
    uv = (uv - 0.5) / (1.0 + 0.05 * uPulse) + 0.5;
    float aspect = uRes.x / max(uRes.y, 1.0);
    vec3 col;
    if (uMode == 0) {
        col = uC1;
    } else if (uMode == 1) {
        vec2 dir = vec2(cos(uAngle), sin(uAngle));
        float t = clamp(dot((uv - 0.5) * vec2(aspect, 1.0), dir) + 0.5, 0.0, 1.0);
        col = mix(uC1, uC2, t);
    } else if (uMode == 2) {
        vec2 p = (uv - 0.5) * vec2(aspect, 1.0);
        vec2 a = 0.38 * vec2(sin(uTime * 0.71), cos(uTime * 0.53));
        vec2 b = 0.42 * vec2(cos(uTime * 0.47 + 1.7), sin(uTime * 0.61 + 0.4));
        vec2 c = 0.35 * vec2(sin(uTime * 0.37 + 3.1), cos(uTime * 0.43 + 2.2));
        float wa = exp(-dot(p - a, p - a) * 4.0);
        float wb = exp(-dot(p - b, p - b) * 4.0);
        float wc = exp(-dot(p - c, p - c) * 5.0);
        col = (uC1 * 0.35 + uC2 * wb + uC3 * wc + uC1 * wa) / (0.35 + wa + wb + wc);
    } else if (uMode == 3 && uHasImage == 1) {
        vec2 iuv = uv - 0.5;
        if (aspect > uImageAspect) iuv.y *= uImageAspect / aspect; else iuv.x *= aspect / uImageAspect;
        iuv = vec2(iuv.x + 0.5, 0.5 - iuv.y);
        col = textureLod(uImage, iuv, uBlur * 6.0).rgb;
        col *= 1.0 - uDim;
    } else if (uMode == 5) {
        // Void Singularity generative backdrop for Lyrics Studio (auto-dimmed for crisp text contrast).
        vec2 p = (uv - 0.5) * 2.0 * vec2(aspect, 1.0);
        float r = length(p);
        float eventR = 0.28 + 0.06 * uPulse;
        vec2 dp = vec2(p.x, p.y * 2.5);
        float dr = length(dp);
        float da = atan(dp.y, dp.x);
        float w = vnoise(vec2(da * 2.0 - uClock * 0.8, dr * 4.0 - uClock * 0.4));
        float disk = exp(-pow((dr - eventR * 1.9) / 0.28, 2.0)) * (0.5 + w);
        float ring = exp(-pow((r - eventR * 1.08) / 0.025, 2.0)) * (0.9 + 0.8 * uPulse);
        col = uC1 * 0.35 + mix(uC2, uC3, w) * disk * (0.8 + 0.6 * uPulse) + mix(uC3, vec3(1.0), 0.4) * ring;
        col *= (1.0 - smoothstep(eventR + 0.015, eventR - 0.01, r));
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 6) {
        // Liquid Chrome domain-warped mercury backdrop for Lyrics Studio.
        vec2 p = (uv - 0.5) * 2.0 * vec2(aspect, 1.0);
        float w1 = vnoise(p * 2.4 + vec2(uClock * 0.25, -uClock * 0.18));
        float w2 = vnoise(p * 3.8 + vec2(w1 * 1.6, -w1 * 1.2) + uClock * 0.12);
        float spec = pow(clamp(w2, 0.0, 1.0), 3.0) * (0.8 + 0.7 * uPulse);
        col = mix(uC1 * 0.3, mix(uC2, uC3, w1), 0.65) + mix(uC3, vec3(1.0), 0.5) * spec;
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 7) {
        // Cyber Overdrive hexagonal SDF tunnel backdrop for Lyrics Studio.
        vec2 p = (uv - 0.5) * 2.0 * vec2(aspect, 1.0);
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float z = fract(float(i) / 8.0 - uClock * (0.28 + 0.15 * uPulse));
            float sc = mix(0.18, 2.4, z * z);
            float ca = cos(z * 1.4), sa = sin(z * 1.4);
            vec2 q = mat2(ca, -sa, sa, ca) * p;
            float d = abs(sdHexBg(q, sc));
            acc += mix(uC2, uC3, z) * exp(-d / (0.018 + 0.015 * uPulse)) * smoothstep(0.0, 0.25, z) * 0.35;
        }
        col = uC1 * 0.25 + acc;
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 8) {
        // VHS Analog Hell generative backdrop for Lyrics Studio.
        vec2 p = (uv - 0.5) * 2.0 * vec2(aspect, 1.0);
        float lane = floor(uv.y * 80.0);
        float rnd = hash(vec2(lane, floor(uClock * 16.0)));
        p.x += (rnd - 0.5) * 0.08 * step(0.86 - 0.12 * uPulse, rnd);
        float w1 = vnoise(p * 2.0 - vec2(0.0, uClock * 0.3));
        float w2 = vnoise(p * 3.0 + vec2(w1 * 1.8, uClock * 0.2));
        float sig = exp(-abs(sdHexBg(p, 0.45 + 0.08 * uPulse)) / 0.018) * (0.7 + 0.6 * uPulse);
        col = mix(uC1 * 0.2, mix(uC2, uC3, w2), 0.75) + mix(uC3, vec3(1.0), 0.4) * sig;
        col *= 0.85 + 0.15 * sin(uv.y * 460.0 + uClock * 6.0);
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 9) {
        // Aurora: three curtains of light over a dark sky, with faint stars.
        float px = (uv.x - 0.5) * aspect;
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float x = px * (1.2 + 0.4 * fi) + uTime * (0.15 + 0.05 * fi) + fi * 1.7;
            float curve = 0.58 + 0.11 * sin(x * 1.3) + 0.05 * sin(x * 3.1 + uTime * 0.4) + fi * 0.06;
            float d = uv.y - curve;
            float core = exp(-d * d * 500.0);
            float below = step(d, 0.0) * exp(d * 5.0);
            float rays = 0.55 + 0.45 * vnoise(vec2(px * 22.0 + fi * 5.0, uTime * 0.6));
            acc += mix(uC2, uC3, fi * 0.5) * (core * 0.7 + below * rays * 0.45) * (1.0 - 0.22 * fi);
        }
        col = mix(uC1 * 1.4, uC1 * 0.5, uv.y) + acc;
        col += vec3(starField(uv, aspect, 140.0, 0.97)) * 0.7 * uv.y;
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 10) {
        // Retro sun: striped sun on the horizon over a rolling neon grid.
        float hor = 0.40;
        // Grid coordinates and their derivatives outside the branch (derivatives need
        // uniform control flow); lines have a fixed width in grid units, fwidth only softens.
        float gy = min(uv.y, hor - 0.001);
        float z = 0.18 / (hor - gy + 0.001);
        float x = (uv.x - 0.5) * aspect * z * 6.0;
        float gz = z + uTime * 1.2;
        float fx = fwidth(x);
        float fz = fwidth(gz);
        if (uv.y >= hor) {
            vec3 sky = mix(uC2 * 0.8, uC1, smoothstep(hor, 1.0, uv.y));
            vec2 sp = vec2((uv.x - 0.5) * aspect, uv.y - hor - 0.15);
            float r = length(sp);
            float sun = smoothstep(0.21, 0.205, r);
            float stripes = step(0.0, sin((uv.y - hor) * 120.0 - uTime * 2.0) + (uv.y - hor) * 18.0 - 1.2);
            vec3 sunC = mix(uC2, uC3, smoothstep(hor, hor + 0.36, uv.y));
            col = sky + sunC * sun * stripes + uC3 * exp(-r * 4.0) * 0.3;
        } else {
            float dx = abs(fract(x + 0.5) - 0.5);
            float dz = abs(fract(gz + 0.5) - 0.5);
            float line = max(1.0 - smoothstep(0.03, 0.03 + fx, dx), 1.0 - smoothstep(0.03, 0.03 + fz, dz));
            float near = smoothstep(0.0, 0.2, hor - uv.y);
            col = uC1 * 0.6 + uC2 * 0.25 * (1.0 - near) + mix(uC2, uC3, 0.3) * line * (0.25 + 0.75 * near);
        }
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 11) {
        // Plasma: overlapping sine fields through the three colours.
        vec2 p = (uv - 0.5) * vec2(aspect, 1.0) * 3.0;
        float v = sin(p.x * 1.3 + uTime) + sin(p.y * 1.7 - uTime * 0.8) + sin((p.x + p.y) * 1.1 + uTime * 0.6)
            + sin(length(p + vec2(sin(uTime * 0.3), cos(uTime * 0.4))) * 2.2);
        col = ramp3(0.5 + 0.5 * sin(v * 1.2));
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 12) {
        // Nebula: two layers of drifting gas and twinkling stars.
        vec2 p = (uv - 0.5) * vec2(aspect, 1.0) * 2.5;
        float n1 = fbm(p + vec2(uTime * 0.05, uTime * 0.03));
        float n2 = fbm(p * 1.7 + n1 * 1.5 - vec2(uTime * 0.04, 0.0));
        col = uC1 * 0.4 + uC2 * smoothstep(0.35, 0.85, n1) * 0.9 + uC3 * pow(smoothstep(0.4, 0.95, n2), 2.0) * 1.1;
        float st = hash(floor(uv * vec2(aspect, 1.0) * 160.0));
        col += vec3(starField(uv, aspect, 160.0, 0.965)) * (0.55 + 0.45 * sin(uClock * 3.0 + st * 50.0));
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 13) {
        // Ocean at sunset: sky and sun glow above, moving waves with the sun's reflection below.
        float hor = 0.46;
        vec3 sunC = mix(uC3, vec3(1.0, 0.92, 0.75), 0.45);
        if (uv.y >= hor) {
            vec3 sky = mix(uC3, uC2, smoothstep(hor, 0.95, uv.y));
            float glow = exp(-length(vec2((uv.x - 0.5) * aspect, uv.y - hor - 0.07)) * 6.0);
            col = sky + sunC * glow * 0.9;
        } else {
            float depth = hor - uv.y;
            float z = 0.12 / (depth + 0.01);
            float px = (uv.x - 0.5) * aspect;
            float w = sin(px * z * 3.0 + uTime * 1.5 + z * 2.0) * 0.5 + vnoise(vec2(px * z * 2.0, z * 1.5 - uTime * 0.8));
            vec3 water = mix(uC1 * 1.3, uC1 * 0.45, smoothstep(0.0, 0.45, depth));
            float refl = exp(-abs(px) * (5.0 + 18.0 * depth)) * smoothstep(0.55, 1.1, w);
            col = water + sunC * refl * 0.9 + uC3 * 0.12 * w * (1.0 - depth * 2.0);
        }
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 14) {
        // Lava lamp: six slow blobs that merge and split.
        vec2 p = (uv - 0.5) * vec2(aspect, 1.0);
        float f = 0.0;
        for (int i = 0; i < 6; i++) {
            float fi = float(i);
            vec2 c = vec2(sin(uTime * (0.21 + 0.05 * fi) + fi * 2.1) * 0.35 * aspect, sin(uTime * (0.17 + 0.04 * fi) + fi * 1.3) * 0.42);
            float r = 0.09 + 0.03 * sin(fi * 3.7);
            f += r * r / max(dot(p - c, p - c), 1e-4);
        }
        float blob = smoothstep(0.9, 1.1, f);
        float rim = smoothstep(0.55, 1.0, f) - blob;
        col = mix(uC1 * (0.7 + 0.6 * uv.y), mix(uC2, uC3, clamp(f * 0.2, 0.0, 1.0)), blob) + uC3 * max(rim, 0.0) * 0.35;
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 15) {
        // Kaleidoscope: eight mirrored slices of flowing noise.
        vec2 p = (uv - 0.5) * vec2(aspect, 1.0);
        float r = length(p);
        float seg = 6.2831853 / 8.0;
        float a = mod(atan(p.y, p.x + 1e-6) + uTime * 0.1, seg);
        a = abs(a - seg * 0.5);
        vec2 q = vec2(cos(a), sin(a)) * r;
        float n = vnoise(q * 6.0 + vec2(uTime * 0.3, -uTime * 0.2));
        float n2 = vnoise(q * 13.0 - uTime * 0.25);
        col = ramp3(fract(n * 1.5 + n2 * 0.5 + r * 1.2 - uTime * 0.15));
        col *= 0.25 + 0.75 * smoothstep(1.2, 0.15, r);
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 16) {
        // Silk: five glossy ribbons waving across the frame.
        vec2 p = (uv - 0.5) * vec2(aspect, 1.0);
        vec3 acc = uC1 * (0.9 - 0.4 * uv.y);
        for (int i = 0; i < 5; i++) {
            float fi = float(i);
            float y = sin(p.x * (1.4 + 0.3 * fi) + uTime * (0.5 + 0.1 * fi) + fi) * 0.18 + (fi - 2.0) * 0.08
                + 0.05 * sin(p.x * 4.0 - uTime + fi * 2.0);
            float d = abs(p.y - y);
            acc += mix(uC2, uC3, fi * 0.25) * (exp(-d * d * 900.0) * 0.9 + exp(-d * 18.0) * 0.18) * 0.6;
        }
        col = acc;
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 17) {
        // Warp: star streaks rushing out of the centre.
        vec2 p = (uv - 0.5) * vec2(aspect, 1.0);
        float ang = atan(p.y, p.x + 1e-6) / 6.2831853 + 0.5;
        float r = length(p);
        vec3 acc = uC1 * 0.5;
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float lanes = 90.0 + 50.0 * fi;
            float id = floor(ang * lanes);
            float h = hash(vec2(id, fi * 7.0));
            float z = fract(h * 13.0 + uTime * (0.25 + 0.35 * h));
            float head = z * 1.3;
            float len = 0.06 + 0.25 * z * z;
            float on = smoothstep(head - len, head, r) * (1.0 - smoothstep(head, head + 0.01, r));
            float w = abs(fract(ang * lanes) - 0.5);
            acc += mix(uC2, uC3, h) * on * smoothstep(0.5, 0.1, w) * z * 1.4 * step(0.55, h);
        }
        col = acc + uC3 * exp(-r * 7.0) * 0.4;
        col *= 1.0 - uDim * 0.70;
    } else if (uMode == 18) {
        // Clouds: soft clouds drifting over a golden-hour sky.
        vec3 sky = mix(uC2, uC1, smoothstep(0.0, 1.0, uv.y));
        vec2 p = vec2(uv.x * aspect, uv.y) * 2.0;
        float n = fbm(p * vec2(1.0, 2.2) + vec2(uTime * 0.04, 0.0));
        float n2 = fbm(p * vec2(1.6, 3.0) + vec2(uTime * 0.07, 3.0));
        float cl = smoothstep(0.45, 0.75, n * 0.7 + n2 * 0.5);
        col = mix(sky, mix(uC3, vec3(1.0), 0.3 + 0.4 * n2), cl * 0.9);
        col *= 1.0 - uDim * 0.70;
    } else {
        col = vec3(0.0);
    }
    col *= 1.0 + 0.18 * uPulse;
    float lum = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(lum), col, uSat);
    col = mix(col, uTint * (lum * 1.5 + 0.08), uTintAmt);
    if (uLeak > 0.001) {
        vec2 q = (vUv - 0.5) * vec2(aspect, 1.0);
        vec2 l1 = vec2(-0.55 + 0.25 * sin(uClock * 0.11), 0.35 + 0.2 * cos(uClock * 0.09));
        vec2 l2 = vec2(0.6 + 0.2 * cos(uClock * 0.08), -0.3 + 0.25 * sin(uClock * 0.13));
        vec3 warm = mix(vec3(1.0, 0.55, 0.3), uTint, 0.35);
        col += warm * uLeak * (exp(-dot(q - l1, q - l1) * 3.0) + 0.7 * exp(-dot(q - l2, q - l2) * 4.0)) * 0.6;
    }
    float d = length((vUv - 0.5) * vec2(aspect, 1.0)) * 1.25;
    col *= 1.0 - uVignette * smoothstep(0.35, 1.05, d);
    col += (hash(floor(vUv * uRes) + floor(uClock * 24.0)) - 0.5) * uGrain;
    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
        const val PART_VS = """#version 300 es
precision highp float;
out vec2 vUv;
void main() {
    vec2 c = vec2((gl_VertexID & 1) == 1 ? 1.0 : -1.0, (gl_VertexID & 2) == 2 ? 1.0 : -1.0);
    vUv = c * 0.5 + 0.5;
    gl_Position = vec4(c, 0.0, 1.0);
}
"""
        /** Procedural background layers: rain, snow, stars, dust, bokeh, fireflies, embers. */
        const val PART_FS = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform int uType;
uniform float uTime;
uniform float uClock;
uniform float uDensity;
uniform float uSize;
uniform float uOpacity;
uniform vec3 uColor;
uniform float uAngle;
uniform float uDepth;
uniform float uFlash;
uniform vec2 uRes;
uniform vec2 uCenter;
float h1(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
vec2 h2(vec2 p) { return fract(sin(vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)))) * 43758.5453); }
mat2 rot(float a) { float c = cos(a); float s = sin(a); return mat2(c, -s, s, c); }
// Per-piece colour for multicolour layers (confetti): mixed over uColor by gMix.
vec3 gTint = vec3(1.0);
float gMix = 0.0;
float heartSd(vec2 p, float s) {
    p /= s;
    vec2 q = vec2(abs(p.x), p.y - 0.1);
    float lobes = length(q - vec2(0.28, 0.12)) - 0.3;
    vec2 r = rot(0.785398) * vec2(p.x, p.y + 0.08);
    float sq = max(abs(r.x), abs(r.y)) - 0.32;
    return min(lobes, sq) * s;
}
float dots(vec2 q, float n, float layer, float radius, float keep) {
    vec2 id = floor(q * n);
    vec2 f = fract(q * n) - 0.5;
    vec2 r = h2(id + layer * 17.0);
    if (h1(id + layer * 3.1 + 5.0) > keep) return 0.0;
    vec2 pos = (r - 0.5) * 0.6;
    float d = length(f - pos);
    float rad = radius * (0.5 + r.y);
    return smoothstep(rad, rad * 0.25, d);
}
float layerValue(vec2 p, float L, float scale) {
    float t = uTime * (0.55 + 0.45 * scale);
    float keep = 0.12 + 0.78 * uDensity;
    float sz = 0.35 + uSize;
    if (uType == 0) {
        // Rain: thin streaks per column, head bright, tail fading upwards.
        vec2 q = rot(uAngle) * p;
        float cols = mix(22.0, 90.0, uDensity) / scale;
        float cx = floor(q.x * cols);
        float r = h1(vec2(cx, L * 13.0));
        float seg = (q.y + t * (2.4 + 1.2 * r)) * (1.2 + 0.6 * r) + r * 10.0;
        float cell = floor(seg);
        float f = fract(seg);
        float exist = step(h1(vec2(cx, cell + L * 7.0)), keep);
        float ox = 0.25 + 0.5 * h1(vec2(cx + 3.0, cell));
        float dx = abs(fract(q.x * cols) - ox);
        float len = 0.18 + 0.32 * min(sz, 1.0);
        float body = (1.0 - smoothstep(0.0, len, f)) * step(0.0, f);
        float w = 0.07 * sz;
        return exist * smoothstep(w, 0.0, dx) * body * (0.45 + 0.55 * scale);
    } else if (uType == 1) {
        // Snow: soft flakes drifting with a sway.
        vec2 q = rot(uAngle) * p + vec2(sin(t * 0.4 + L) * 0.04, t * 0.16);
        float n = mix(4.0, 13.0, uDensity) / scale;
        q.x += sin(q.y * 6.0 + t + L * 2.0) * 0.015;
        return dots(q, n, L, 0.09 * sz, keep) * (0.5 + 0.5 * scale);
    } else if (uType == 2) {
        // Stars: still, twinkling, with a small glint on the brightest.
        float n = mix(7.0, 26.0, uDensity) / scale;
        vec2 id = floor(p * n);
        vec2 f = fract(p * n) - 0.5;
        vec2 r = h2(id + L * 11.0);
        if (h1(id + L * 4.0) > keep) return 0.0;
        vec2 pos = (r - 0.5) * 0.7;
        float d = length(f - pos);
        float tw = 0.55 + 0.45 * sin(uClock * (1.0 + 3.0 * r.x) + r.y * 6.28);
        float core = smoothstep(0.06 * sz, 0.0, d);
        vec2 g = abs(f - pos);
        float glint = step(0.8, r.x) * (smoothstep(0.012, 0.0, g.x) + smoothstep(0.012, 0.0, g.y)) * smoothstep(0.3 * sz, 0.0, d);
        return (core + glint * 0.6) * tw;
    } else if (uType == 3) {
        // Dust: tiny motes rising slowly.
        vec2 q = p - vec2(sin(t * 0.3 + L * 3.0) * 0.03, t * 0.05);
        float n = mix(6.0, 18.0, uDensity) / scale;
        return dots(q, n, L, 0.045 * sz, keep) * 0.8;
    } else if (uType == 4) {
        // Bokeh: big soft discs with a brighter rim.
        vec2 q = p - vec2(t * 0.015, t * 0.02);
        float n = mix(1.6, 4.0, uDensity) / scale;
        vec2 id = floor(q * n);
        vec2 f = fract(q * n) - 0.5;
        vec2 r = h2(id + L * 21.0);
        if (h1(id + L * 2.0) > keep) return 0.0;
        float d = length(f - (r - 0.5) * 0.4);
        float rad = (0.16 + 0.14 * r.y) * min(sz, 1.2);
        float disc = smoothstep(rad, rad * 0.85, d);
        float rim = smoothstep(rad, rad * 0.9, d) - smoothstep(rad * 0.9, rad * 0.75, d);
        return (disc * 0.28 + rim * 0.25) * (0.6 + 0.4 * sin(uClock * 0.5 + r.x * 6.0));
    } else if (uType == 5) {
        // Fireflies: wandering glows that blink.
        float n = mix(2.5, 7.0, uDensity) / scale;
        vec2 id = floor(p * n);
        vec2 f = fract(p * n) - 0.5;
        vec2 r = h2(id + L * 9.0);
        if (h1(id + L * 6.0) > keep) return 0.0;
        vec2 pos = 0.3 * vec2(sin(t * 0.7 * (0.5 + r.x) + r.y * 6.0), cos(t * 0.6 * (0.5 + r.y) + r.x * 6.0));
        float d = length(f - pos);
        float blink = pow(0.5 + 0.5 * sin(t * 2.0 * (0.5 + r.x) + r.y * 9.0), 3.0);
        float rad = 0.05 * sz;
        return (exp(-d * d / (rad * rad)) + 0.35 * exp(-d * d / (rad * rad * 9.0))) * blink;
    } else if (uType == 7) {
        // Scanlines: thin bright rows rolling slowly, like a CRT.
        float rows = mix(60.0, 160.0, uDensity) / scale;
        float band = step(0.5, fract(p.y * rows + t * 0.8));
        return (0.15 + 0.85 * band) * 0.22 * sz * (0.7 + 0.3 * sin(uClock * 3.0 + L));
    } else if (uType == 8) {
        // Perspective grid: a floor of lines rolling towards the viewer.
        if (p.y > 0.0) return 0.0;
        float z = 0.25 / (-p.y + 0.02);
        float x = p.x * z;
        float dx = min(fract(x), 1.0 - fract(x));
        float zz = z - t * 0.6;
        float dz = min(fract(zz), 1.0 - fract(zz));
        float lines = max(1.0 - smoothstep(0.0, 0.04 * sz, dx), 1.0 - smoothstep(0.0, 0.035 * sz, dz));
        return lines * smoothstep(0.0, 0.5, -p.y) * 0.6 * (0.5 + 0.5 * scale);
    } else if (uType == 9) {
        // Light rays: soft beams fanning out from the centre, slowly turning.
        vec2 rp = p - uCenter;
        float ang = atan(rp.y, rp.x + 1e-5);
        float n = mix(6.0, 18.0, uDensity);
        float beam = pow(0.5 + 0.5 * sin(ang * n + t * 0.4 + L), 6.0);
        return beam * exp(-length(rp) * 1.8) * 0.5 * sz;
    } else if (uType == 10) {
        // Fog: slow soft noise drifting sideways.
        vec2 q = p * mix(1.5, 3.5, uDensity) / scale + vec2(t * 0.10, t * 0.04);
        vec2 i0 = floor(q);
        vec2 f0 = fract(q);
        vec2 u2 = f0 * f0 * (3.0 - 2.0 * f0);
        float v = mix(mix(h1(i0), h1(i0 + vec2(1.0, 0.0)), u2.x), mix(h1(i0 + vec2(0.0, 1.0)), h1(i0 + vec2(1.0, 1.0)), u2.x), u2.y);
        return smoothstep(0.45, 0.85, v) * 0.35 * sz * (0.6 + 0.4 * scale);
    } else if (uType == 11) {
        // Lightning: a jagged bolt that flashes a few times a second.
        float slot = floor(uClock * 2.0);
        float burst = step(fract(uClock * 2.0), 0.12);
        float jag = (h1(vec2(floor(p.x * 14.0), slot)) - 0.5) * 0.25 + (h1(vec2(floor(p.x * 40.0), slot + 3.0)) - 0.5) * 0.05;
        float yb = jag * 0.5 + sin(p.x * 3.0 + slot) * 0.1;
        float bolt = 1.0 - smoothstep(0.0, 0.01 * sz, abs(p.y - yb));
        return bolt * burst * (1.2 + uFlash);
    } else if (uType == 12) {
        // Petals: soft ovals tumbling down with the wind.
        vec2 q = rot(uAngle) * p + vec2(sin(t * 0.5 + L) * 0.05, t * 0.12);
        float n = mix(3.0, 9.0, uDensity) / scale;
        vec2 id = floor(q * n);
        vec2 f = fract(q * n) - 0.5;
        vec2 r = h2(id + L * 31.0);
        if (h1(id + L * 8.0) > keep) return 0.0;
        vec2 pos = (r - 0.5) * 0.5 + vec2(sin(t * 1.3 + r.x * 6.0) * 0.12, 0.0);
        vec2 d = rot(t * (1.0 + 2.0 * r.y) + r.x * 6.28) * (f - pos);
        float e = length(d * vec2(1.0, 2.2));
        float rad = 0.15 * sz * (0.7 + 0.6 * r.y);
        return smoothstep(rad, rad * 0.6, e) * 0.9;
    } else if (uType == 13) {
        // Confetti: little paper squares flipping as they fall, each with its own colour.
        vec2 q = rot(uAngle) * p + vec2(sin(t * 0.7 + L) * 0.04, t * 0.2);
        float n = mix(4.0, 12.0, uDensity) / scale;
        vec2 id = floor(q * n);
        vec2 f = fract(q * n) - 0.5;
        vec2 r = h2(id + L * 41.0);
        if (h1(id + L * 5.0) > keep) return 0.0;
        float spin = t * (2.0 + 4.0 * r.x) + r.y * 6.28;
        vec2 d = rot(spin) * (f - (r - 0.5) * 0.5);
        d.x /= max(abs(cos(spin * 1.7)), 0.15);
        float s = 0.11 * sz;
        float rect = (1.0 - smoothstep(s * 0.85, s, abs(d.x))) * (1.0 - smoothstep(s * 0.38, s * 0.45, abs(d.y)));
        gTint = 0.55 + 0.45 * cos(6.2831853 * (r.x + vec3(0.0, 0.33, 0.67)));
        gMix = 0.75;
        return rect;
    } else if (uType == 14) {
        // Bubbles: thin rings with a highlight, rising and wobbling.
        vec2 q = p - vec2(sin(t * 0.6 + L * 2.0) * 0.03, t * 0.1);
        float n = mix(2.5, 7.0, uDensity) / scale;
        vec2 id = floor(q * n);
        vec2 f = fract(q * n) - 0.5;
        vec2 r = h2(id + L * 13.0);
        if (h1(id + L * 9.0) > keep) return 0.0;
        vec2 pos = (r - 0.5) * 0.4 + vec2(sin(t * 2.0 + r.x * 9.0) * 0.05, 0.0);
        float d = length(f - pos);
        float rad = (0.08 + 0.1 * r.y) * min(sz, 1.3);
        float ring = smoothstep(rad, rad * 0.9, d) - smoothstep(rad * 0.85, rad * 0.7, d);
        float hl = smoothstep(rad * 0.3, 0.0, length(f - pos - vec2(-0.35, 0.35) * rad));
        return ring * 0.7 + hl * 0.8 + smoothstep(rad, 0.0, d) * 0.06;
    } else if (uType == 15) {
        // Digital rain: falling columns of blinking blocks with a bright head.
        float cols = mix(30.0, 80.0, uDensity) / scale;
        float cx = floor(p.x * cols);
        float r = h1(vec2(cx, L * 17.0));
        if (h1(vec2(cx, L * 29.0)) > keep * 0.6) return 0.0;
        float y = p.y * cols * 1.6 + t * (6.0 + 8.0 * r) + r * 100.0;
        float cell = floor(y);
        float fx = fract(p.x * cols);
        float fy = fract(y);
        float glyph = step(0.5, h1(vec2(cx, cell + floor(uClock * (2.0 + 4.0 * r)))));
        float block = step(0.15, fx) * step(fx, 0.85) * step(0.1, fy) * step(fy, 0.9);
        float b = fract(y / (16.0 + 24.0 * r));
        float tail = step(b, 0.6) * pow(max(1.0 - b / 0.6, 0.0), 1.5);
        return block * (tail * (0.35 + 0.65 * glyph) + step(b, 0.03) * 0.9) * (0.5 + 0.5 * min(sz, 1.0));
    } else if (uType == 16) {
        // Sparkles: four-point stars that pop in and out.
        float n = mix(5.0, 14.0, uDensity) / scale;
        vec2 id = floor(p * n);
        vec2 f = fract(p * n) - 0.5;
        vec2 r = h2(id + L * 23.0);
        if (h1(id + L * 3.3) > keep) return 0.0;
        vec2 d = f - (r - 0.5) * 0.6;
        float life = fract(uClock * (0.3 + 0.5 * r.x) + r.y);
        float pop = sin(life * 3.14159);
        pop = pop * pop * pop;
        vec2 g = abs(rot(0.785398 * step(0.5, r.y)) * d);
        float s = 0.32 * sz * pop + 1e-4;
        float star = max(smoothstep(0.012, 0.0, g.x) * smoothstep(s, 0.0, g.y), smoothstep(0.012, 0.0, g.y) * smoothstep(s, 0.0, g.x));
        return (star + smoothstep(0.08 * sz * pop + 1e-4, 0.0, length(d))) * pop;
    } else if (uType == 17) {
        // Hearts: rising and swaying, softly pulsing.
        vec2 q = p - vec2(sin(t * 0.5 + L) * 0.04, t * 0.1);
        float n = mix(2.5, 7.0, uDensity) / scale;
        vec2 id = floor(q * n);
        vec2 f = fract(q * n) - 0.5;
        vec2 r = h2(id + L * 19.0);
        if (h1(id + L * 7.7) > keep) return 0.0;
        vec2 pos = (r - 0.5) * 0.45 + vec2(sin(t * 1.5 + r.x * 6.0) * 0.06, 0.0);
        float s = (0.14 + 0.08 * r.y) * min(sz, 1.3);
        float d = heartSd(rot(sin(t * 1.2 + r.x * 6.0) * 0.3) * (f - pos), s);
        return smoothstep(0.01, -0.01, d) * (0.6 + 0.4 * sin(uClock * 2.0 + r.x * 6.0));
    } else {
        // Embers: sparks rising and flickering, fading towards the top.
        vec2 q = rot(uAngle) * p - vec2(sin(t * 0.8 + L) * 0.03, t * 0.22);
        float n = mix(5.0, 15.0, uDensity) / scale;
        vec2 id = floor(q * n);
        float flick = 0.6 + 0.4 * sin(uClock * 12.0 + h1(id) * 30.0);
        return dots(q, n, L, 0.05 * sz, keep) * flick * smoothstep(0.75, -0.4, p.y);
    }
}
void main() {
    float aspect = uRes.x / max(uRes.y, 1.0);
    vec2 p = vec2((vUv.x - 0.5) * aspect, vUv.y - 0.5);
    vec3 acc = vec3(0.0);
    float sum = 0.0;
    for (int i = 0; i < 3; i++) {
        float L = float(i);
        float scale = 1.0 - uDepth * 0.3 * L;
        gTint = vec3(1.0);
        gMix = 0.0;
        float v = layerValue(p + vec2(L * 0.37, L * 0.61), L, scale) * (1.0 - 0.25 * L);
        acc += mix(uColor, gTint, gMix) * v;
        sum += v;
    }
    // Scale the sum down to 1.5 (never per channel): single-colour layers get exactly the
    // old uColor * clamp(sum, 0, 1.5), and the hue never shifts.
    float k = sum > 1.5 ? 1.5 / sum : 1.0;
    frag = vec4(max(acc, 0.0) * k * uOpacity * (1.0 + 1.6 * uFlash), 0.0);
}
"""
        const val LOGO_VS = """#version 300 es
precision highp float;
uniform vec2 uCenter;
uniform vec2 uHalf;
uniform float uRot;
uniform vec2 uFrame;
out vec2 vUv;
void main() {
    vec2 c = vec2((gl_VertexID & 1) == 1 ? 1.0 : -1.0, (gl_VertexID & 2) == 2 ? 1.0 : -1.0);
    vec2 l = c * uHalf;
    vec2 p = uCenter + vec2(l.x * cos(uRot) - l.y * sin(uRot), l.x * sin(uRot) + l.y * cos(uRot));
    gl_Position = vec4(p.x / uFrame.x * 2.0 - 1.0, 1.0 - p.y / uFrame.y * 2.0, 0.0, 1.0);
    vUv = c * 0.5 + 0.5;
}
"""
        /**
         * Logo (premultiplied texture) with optional neon halo, drop shadow, light sweep,
         * RGB split and soft focus. The quad is grown by [uPad] so halo and shadow fit;
         * samples outside the logo read as transparent (the texture clamps to its edge).
         */
        const val LOGO_FS = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uTex;
uniform float uOpacity;
uniform float uPad;
uniform float uSoftLod;
uniform float uGlow;
uniform vec3 uGlowColor;
uniform float uShadow;
uniform float uShine;
uniform float uShinePos;
uniform float uSplit;
uniform float uBlurLod;
vec4 tap(vec2 uv, float lod) {
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) return vec4(0.0);
    return textureLod(uTex, uv, lod);
}
void main() {
    vec2 uv = (vUv - 0.5) * (1.0 + 2.0 * uPad) + 0.5;
    vec4 c = tap(uv, uBlurLod);
    if (uSplit > 0.001) {
        float o = 0.035 * uSplit;
        vec4 r = tap(uv + vec2(o, 0.0), uBlurLod);
        vec4 b = tap(uv - vec2(o, 0.0), uBlurLod);
        c = vec4(r.r, c.g, b.b, max(c.a, max(r.a, b.a)));
    }
    if (uShine > 0.001) {
        float d = (uv.x + (1.0 - uv.y) * 0.45) / 1.45 - uShinePos;
        c.rgb += vec3(c.a) * exp(-d * d / 0.0035) * uShine * 0.9;
    }
    vec4 under = vec4(0.0);
    if (uShadow > 0.001) {
        float s = tap(uv - vec2(0.035, 0.06), uSoftLod + 0.5).a * uShadow * 0.75;
        under = vec4(0.0, 0.0, 0.0, s);
    }
    if (uGlow > 0.001) {
        float g = tap(uv, uSoftLod).a * 0.6;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398;
            vec2 d = vec2(cos(a), sin(a)) * uPad;
            g += tap(uv + d * 0.35, uSoftLod).a * 0.25 + tap(uv + d * 0.7, uSoftLod + 1.0).a * 0.15;
        }
        float ga = clamp(g * uGlow, 0.0, 1.0);
        under = vec4(uGlowColor * ga, ga) + under * (1.0 - ga);
    }
    vec4 o = c + under * (1.0 - c.a);
    frag = vec4(min(o.rgb, vec3(1.0)), clamp(o.a, 0.0, 1.0)) * uOpacity;
}
"""
        /** 1.62.0: the finished frame through the camera (zoom, roll and shift about the centre). */
        const val CAMERA_FS = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uScene;
uniform float uAspect;
uniform vec4 uCam;   // zoom, roll (rad), shift x, shift y (frame-height units)
uniform vec4 uTrans; // 1.63.0: style, amount (0..1), phase (-1..1), seed + 8 × glitch steps
vec2 gCS;            // cos / sin of the roll, once per pixel
vec3 scene(vec2 uv) {
    vec2 p = (uv - 0.5) * vec2(uAspect, 1.0) - uCam.zw;
    p = mat2(gCS.x, gCS.y, -gCS.y, gCS.x) * p / max(uCam.x, 1.0);
    return texture(uScene, p / vec2(uAspect, 1.0) + 0.5).rgb;
}
// Integer hash: exact on every GPU (a sin hash loses precision on large arguments).
float hash(int a, int b) {
    uint n = uint(a) * 374761393u + uint(b) * 668265263u;
    n = (n ^ (n >> 13u)) * 1274126177u;
    return float(n >> 8u) / 16777216.0;
}
void main() {
    gCS = vec2(cos(uCam.y), sin(uCam.y));
    int st = int(uTrans.x + 0.5);
    float a = clamp(uTrans.y, 0.0, 1.0);
    float ph = clamp(uTrans.z, -1.0, 1.0);
    vec2 uv = vUv;
    vec3 col;
    if (st == 3 && a > 0.001) {
        // Zoom blur: taps from the pixel towards the centre.
        vec2 d = uv - 0.5;
        col = vec3(0.0);
        for (int i = 0; i < 12; i++) col += scene(0.5 + d * (1.0 - a * 0.22 * float(i) / 11.0));
        col /= 12.0;
    } else if (st == 5 && a > 0.001) {
        // Whip: sideways motion blur, its direction flips at the line.
        col = vec3(0.0);
        float dir = ph < 0.0 ? 1.0 : -1.0;
        for (int i = 0; i < 12; i++) col += scene(uv + vec2(dir * (float(i) / 11.0 - 0.5) * a * 0.16, 0.0));
        col /= 12.0;
    } else if (st == 4 && a > 0.001) {
        // Glitch: some horizontal slices slide, colours split; the pattern changes [steps] times per window.
        int seed = int(mod(uTrans.w, 8.0) + 0.5);
        float steps = max(floor(uTrans.w / 8.0), 1.0);
        int stp = int(min(floor((ph * 0.5 + 0.5) * steps), steps - 1.0));
        int band = int(floor(uv.y * 18.0));
        float h = hash(band, seed * 16 + stp);
        float on = step(0.55, hash(band + 101, seed * 16 + stp + 7));
        vec2 g = uv + vec2((h - 0.5) * 0.14 * a * on, 0.0);
        float sp = 0.012 * a;
        col = vec3(scene(g + vec2(sp, 0.0)).r, scene(g).g, scene(g - vec2(sp, 0.0)).b);
    } else {
        col = scene(uv);
    }
    if (st == 1) col = mix(col, vec3(1.0, 0.98, 0.94), a * 0.85);
    if (st == 2) {
        // A diagonal band of light crosses the frame during the window.
        float x = (uv.x * uAspect + uv.y) / (uAspect + 1.0);
        float d = x - (ph * 0.6 + 0.5);
        col += vec3(1.0, 0.95, 0.86) * exp(-d * d / 0.006) * a * 1.3;
        col = mix(col, col * 1.12 + 0.04, a * 0.35);
    }
    if (st == 6) col *= 1.0 - a;
    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
        /** 1.65.0: audio visualizer (bars, mirrored bars, wave, ring, dots), premultiplied. */
        const val VIZ_FS = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform vec4 uSpec[16]; // 64 bins, lows first
uniform int uStyle;
uniform float uAspect;
uniform vec2 uPos;      // x, y (0..1, y down)
uniform vec2 uSize;     // width (of the frame width), height (of the frame height)
uniform float uBars;
uniform float uMirror;
uniform float uOpacity;
uniform float uGlow;
uniform float uPx;      // one pixel, frame-height units
uniform float uRing;    // ring radius, frame-height units
uniform vec3 uC1;
uniform vec3 uC2;
float bin(int i) {
    // Component picked by comparison, not a dynamic vector index (shaky on some drivers).
    vec4 v = uSpec[i / 4];
    int k = i - (i / 4) * 4;
    return k == 0 ? v.x : (k == 1 ? v.y : (k == 2 ? v.z : v.w));
}
float specRaw(float x) {
    float f = clamp(x, 0.0, 1.0) * 63.0;
    int i = int(floor(f));
    return mix(bin(i), bin(min(i + 1, 63)), f - float(i));
}
float spec(float x) { return specRaw(uMirror > 0.5 ? abs(x * 2.0 - 1.0) : clamp(x, 0.0, 1.0)); }
// Distance to column k of a bar style (1 bars, 2 mirrored, 5 dots); fx = position in columns.
float barD(int st, float fx, float k, float n, float colW, float H, float up) {
    k = clamp(k, 0.0, n - 1.0);
    float cx = (fx - k - 0.5) * colW;
    float hgt = max(spec((k + 0.5) / n) * H, uPx * 2.0);
    if (st == 5) {
        // Dots: distance to the nearest lit dot of the column.
        float m = floor(hgt / colW + 0.5);
        if (m < 1.0) return 1e3;
        float r = clamp(floor(up / colW), 0.0, m - 1.0);
        return length(vec2(cx, up - (r + 0.5) * colW)) - colW * 0.34;
    }
    float dx = abs(cx) - colW * 0.34;
    float dy = st == 2 ? abs(up) - hgt * 0.5 : max(-up, up - hgt);
    return max(dx, dy);
}
float ringD(float a01, float k, float n, float rr, float H) {
    float kk = mod(k + n, n);
    float v = specRaw(abs((kk + 0.5) / n * 2.0 - 1.0));
    float arcW = 6.2831853 * max(rr, 1e-4) / n;
    float dx = abs(a01 * n - k - 0.5) * arcW - arcW * 0.34;
    float dy = max(uRing - rr, rr - (uRing + max(v * H, uPx * 2.0)));
    return max(dx, dy);
}
void main() {
    // Frame-height units, y down (as the panel's position).
    vec2 q = vec2(vUv.x * uAspect, 1.0 - vUv.y) - vec2(uPos.x * uAspect, uPos.y);
    float W = uSize.x * uAspect;
    float H = uSize.y;
    float n = max(uBars, 1.0);
    float up = -q.y;
    float d = 1e3;
    float t = 0.0;
    if (uStyle == 1 || uStyle == 2 || uStyle == 5) {
        // Own column and both neighbours, so the glow blends across columns and fades past the ends.
        float colW = W / n;
        float fx = (q.x / W + 0.5) * n;
        float idx = floor(fx);
        d = min(barD(uStyle, fx, idx, n, colW, H, up),
            min(barD(uStyle, fx, idx - 1.0, n, colW, H, up), barD(uStyle, fx, idx + 1.0, n, colW, H, up)));
        t = clamp(abs(up) / max(H, 1e-4), 0.0, 1.0);
    } else if (uStyle == 3) {
        float x01 = q.x / W + 0.5;
        float yv = spec(x01) * H * 0.5;
        d = min(abs(up - yv), abs(up + yv)) - (uPx * 1.5 + H * 0.01);
        d = max(d, max(-x01, x01 - 1.0) * W); // round fade past the ends
        t = clamp(x01, 0.0, 1.0);
    } else if (uStyle == 4) {
        float rr = length(q);
        float a01 = atan(q.x, -q.y + 1e-6) / 6.2831853 + 0.5;
        float idx = floor(a01 * n);
        d = min(ringD(a01, idx, n, rr, H), min(ringD(a01, idx - 1.0, n, rr, H), ringD(a01, idx + 1.0, n, rr, H)));
        t = clamp((rr - uRing) / max(H, 1e-4), 0.0, 1.0);
    }
    float core = 1.0 - smoothstep(-uPx, uPx, d);
    float glow = uGlow * exp(-max(d, 0.0) / (0.006 + 0.016 * uGlow)) * 0.55;
    float a = clamp(core + glow * (1.0 - core), 0.0, 1.0) * uOpacity;
    frag = vec4(mix(uC1, uC2, t) * a, a);
}
"""
        /**
         * 1.66.0: cinema bars + light rays + lens flare, premultiplied (light adds, bars cover).
         * Rays and flare are drawn from the light source alone (no scene sampling), so the pass
         * works with or without the camera's frame target.
         */
        const val CINEMA_FS = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform float uAspect;
uniform float uPx;      // one pixel, frame-height units
uniform vec2 uSrc;      // light source, 0..1 (y down)
uniform vec3 uLight;    // rays, flare, kick (already scaled by the beat amount)
uniform vec3 uPhase;    // slow ray phases, radians (wrapped on the CPU)
uniform vec3 uLightC;
uniform float uBar;     // bar height on each side, frame-height units
uniform vec3 uBarC;
void main() {
    vec2 p = vec2(vUv.x * uAspect, 1.0 - vUv.y);
    vec2 s = vec2(uSrc.x * uAspect, uSrc.y);
    vec2 d = p - s;
    float r = length(d);
    float k = uLight.z;
    vec3 light = vec3(0.0);
    if (uLight.x > 0.0) {
        // Beams: products of slow angular sines, sharpened; fade with distance.
        float a = atan(d.y, d.x + 1e-6);
        float b1 = 0.5 + 0.5 * sin(a * 7.0 + uPhase.x);
        float b2 = 0.5 + 0.5 * sin(a * 13.0 - uPhase.y + 1.3);
        float b3 = 0.5 + 0.5 * sin(a * 23.0 + uPhase.z + 2.1);
        float beams = b1 * b1 * b1 * (0.45 + 0.55 * b2) + 0.35 * b3 * b3 * b3 * b3;
        float fall = exp(-r * 1.6) * smoothstep(0.0, 0.05, r);
        light += uLightC * (beams * fall * 0.55 + exp(-r * 7.0) * 0.35) * uLight.x * (0.7 + 0.6 * k);
    }
    if (uLight.y > 0.0) {
        float f = uLight.y * (0.75 + 0.5 * k);
        // Anamorphic streak (a thin horizontal line through the source) and a hot core.
        float streak = exp(-abs(d.y) * 120.0) * exp(-abs(d.x) * 1.4);
        light += mix(uLightC, vec3(0.45, 0.65, 1.0), 0.45) * streak * f * 0.9;
        light += uLightC * (exp(-r * 30.0) * 0.9 + exp(-r * 8.0) * 0.25) * f;
        // Ghosts on the line through the frame centre, each a soft tinted disc.
        vec2 c = vec2(0.5 * uAspect, 0.5);
        vec2 g0 = c + (c - s) * 0.35;
        vec2 g1 = c + (c - s) * 0.8;
        vec2 g2 = c - (c - s) * 0.45;
        light += vec3(0.35, 0.6, 1.0) * smoothstep(0.045, 0.02, length(p - g0)) * 0.22 * f;
        light += vec3(1.0, 0.55, 0.3) * smoothstep(0.09, 0.05, length(p - g1)) * 0.15 * f;
        light += vec3(0.6, 1.0, 0.6) * smoothstep(0.03, 0.012, length(p - g2)) * 0.25 * f;
    }
    float bar = uBar > 0.0 ? max(1.0 - smoothstep(uBar - uPx, uBar + uPx, p.y),
        smoothstep(1.0 - uBar - uPx, 1.0 - uBar + uPx, p.y)) : 0.0;
    // Fixed (not time-based) dither of half a step where there is light: no banding in the long glows.
    vec2 fc = floor(gl_FragCoord.xy);
    float dz = fract(sin(dot(fc, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
    light = max(light + dz / 255.0 * step(1e-4, dot(light, vec3(1.0))), 0.0);
    light = min(light, vec3(1.0)) * (1.0 - bar);
    frag = vec4(light + uBarC * bar, bar);
}
"""
        /** Whole-frame fade colour (premultiplied). */
        const val FADE_FS = """#version 300 es
precision mediump float;
out vec4 frag;
uniform vec4 uColor;
void main() {
    frag = uColor;
}
"""
        const val TEXT_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec4 aBox;
layout(location = 1) in vec4 aMotion;
layout(location = 2) in vec4 aLook;
layout(location = 3) in float aCell;
layout(location = 4) in vec4 aTint;
uniform vec2 uFrame;
uniform float uCols;
out vec2 vUv;
out vec2 vLocal;
out vec4 vMotion;
out vec4 vLook;
out vec4 vTint;
void main() {
    vec2 c = vec2((gl_VertexID & 1) == 1 ? 1.0 : -1.0, (gl_VertexID & 2) == 2 ? 1.0 : -1.0);
    float r = aMotion.x;
    vec2 l = c * aBox.zw;
    vec2 p = aBox.xy + vec2(l.x * cos(r) - l.y * sin(r), l.x * sin(r) + l.y * cos(r));
    gl_Position = vec4(p.x / uFrame.x * 2.0 - 1.0, 1.0 - p.y / uFrame.y * 2.0, 0.0, 1.0);
    float col = mod(aCell, uCols);
    float row = floor(aCell / uCols);
    vLocal = c * 0.5 + 0.5;
    vUv = (vec2(col, row) + vLocal) / uCols;
    vMotion = aMotion;
    vLook = aLook;
    vTint = aTint;
}
"""
        // highp: uCols is shared with TEXT_VS, and GLSL ES refuses to link a uniform
        // declared with different precisions (the device drew no text at all).
        const val TEXT_FS = """#version 300 es
precision highp float;
in vec2 vUv;
in vec2 vLocal;
in vec4 vMotion;
in vec4 vLook;
in vec4 vTint;
out vec4 frag;
uniform sampler2D uAtlas;
uniform float uCols;
uniform int uPass;
uniform vec4 uFill;
uniform vec4 uFill2;
uniform int uGradient;
uniform vec4 uStroke;
uniform float uStrokeOn;
uniform vec4 uShadow;
uniform float uShadowOpacity;
uniform vec4 uGlowColor;
uniform float uGlow;
uniform vec4 uHighlight;
uniform vec4 uBox;
uniform float uBoxOpacity;
uniform float uAlphaMul;
uniform float uSplit;
uniform float uSweepAmt;
uniform float uSweepPos;
uniform float uSweepWidth;
uniform float uWarpAmt;
uniform float uWarpFreq;
uniform float uWarpPhase;
uniform float uGlowAmt;
uniform float uGlowLod;
uniform float uScanAmt;
uniform float uScanDensity;
uniform float uScanPx;
uniform float uHolo;
uniform float uHoloDensity;
uniform float uHoloPhase;
uniform float uFlicker;
uniform float uFlow;
uniform float uFlowPhase;
uniform float uFlowRainbow;
uniform float uChrome;
uniform float uChromeShine;
uniform float uPixel;
uniform float uFire;
uniform float uFirePhase;
uniform float uBlocks;
uniform float uBlockSeed;
void main() {
    float alpha = vMotion.y * uAlphaMul * uFlicker;
    float blur = vMotion.z;
    // Derivatives of the unbroken UV, taken in uniform control flow: the cell rewrite below makes uv
    // jump between steps, and plain texture() would pick a huge mip there and read neighbour glyphs.
    vec2 gx = dFdx(vUv);
    vec2 gy = dFdy(vUv);
    vec2 warp = vec2(0.0);
    if (uWarpAmt > 0.001) {
        vec2 l = vLocal;
        warp = vec2(sin(l.y * uWarpFreq + uWarpPhase), cos(l.x * uWarpFreq * 0.8 + uWarpPhase * 1.3)) * (uWarpAmt * 0.035 / uCols);
    }
    vec2 uv = vUv + warp;
    if ((uBlocks > 0.001 || uPixel > 0.001) && uPass != 2) {
        // Work in the glyph's own cell (0..1), kept off its edges so nothing reads the neighbour cell.
        // The line box (pass 2) keeps its clean shape.
        vec2 origin = vUv * uCols - vLocal;
        vec2 l = vLocal + warp * uCols;
        if (uBlocks > 0.001) {
            float band = floor(l.y * 6.0);
            float h = fract(sin(dot(vec2(band, uBlockSeed), vec2(12.9898, 78.233))) * 43758.5453);
            float on = step(h, 0.3 * min(uBlocks, 1.0));
            l.x = l.x + on * (fract(h * 17.0) - 0.5) * 0.3 * uBlocks;
        }
        if (uPixel > 0.001) {
            float n = mix(26.0, 5.0, uPixel);
            l = (floor(l * n) + 0.5) / n;
        }
        uv = (origin + clamp(l, 0.01, 0.99)) / uCols;
    }
    if (uPass == 3) {
        float ga = textureLod(uAtlas, uv, uGlowLod).b * uGlowAmt * 0.8 * uGlowColor.a * alpha;
        frag = vec4(uGlowColor.rgb * ga, ga * 0.7);
        return;
    }
    vec4 t = textureGrad(uAtlas, uv, gx, gy);
    if (uPass == 2) {
        float a = t.r * uBoxOpacity * uBox.a * alpha;
        frag = vec4(uBox.rgb * a, a);
        return;
    }
    if (uPass == 0) {
        float a = t.b * uShadowOpacity * uShadow.a * alpha;
        frag = vec4(uShadow.rgb * a, a);
        return;
    }
    float glitch = max(vMotion.w, uSplit);
    float fillCov = mix(t.r, t.b, blur);
    vec3 fringe = vec3(0.0);
    if (glitch > 0.001) {
        float off = 0.06 * glitch / uCols;
        float rr = textureGrad(uAtlas, uv + vec2(off, 0.0), gx, gy).r;
        float bb = textureGrad(uAtlas, uv - vec2(off, 0.0), gx, gy).r;
        fringe = vec3(rr, 0.0, bb) * glitch;
        fillCov = max(fillCov, max(rr, bb) * glitch * 0.6);
    }
    float g = uGradient == 1 ? vLook.w : uGradient == 2 ? vLook.z : uGradient == 3 ? (vLook.z + vLook.w) * 0.5 : 0.0;
    vec4 fill = uGradient == 0 ? uFill : mix(uFill, uFill2, g);
    if (uFlow > 0.001) {
        float ph = fract(vLook.z * 0.8 + vLook.w * 0.2 - uFlowPhase);
        vec3 fc = uFlowRainbow > 0.5 ? 0.5 + 0.5 * cos(6.2831853 * (ph + vec3(0.0, 0.33, 0.67)))
            : mix(uFill.rgb, uFill2.rgb, 0.5 + 0.5 * sin(ph * 6.2831853));
        fill.rgb = mix(fill.rgb, fc, uFlow);
    }
    if (uChrome > 0.001) {
        // Sky above the horizon, dark ground just below it, bright reflection at the bottom.
        float y = vLocal.y;
        vec3 metal = y < 0.5 ? mix(vec3(1.0), vec3(0.55, 0.6, 0.68), y * 2.0)
            : mix(vec3(0.12, 0.13, 0.16), vec3(0.85, 0.88, 0.92), (y - 0.5) * 2.0);
        float dy = (y - 0.5) * 30.0;
        metal += vec3(exp(-dy * dy)) * uChromeShine;
        fill.rgb = mix(fill.rgb, min(metal, vec3(1.0)), uChrome);
    }
    if (uFire > 0.001) {
        float n = sin(vLocal.x * 13.0 + uFirePhase * 3.0) * 0.5 + sin(vLocal.x * 29.0 - uFirePhase * 5.0 + vLook.z * 7.0) * 0.25;
        float h = clamp(vLocal.y + n * 0.15, 0.0, 1.0);
        vec3 fc = mix(vec3(0.85, 0.08, 0.02), vec3(1.0, 0.82, 0.2), smoothstep(0.25, 0.95, h));
        fc *= 0.85 + 0.15 * sin(uFirePhase * 20.0 + vLook.z * 30.0);
        fill.rgb = mix(fill.rgb, fc, uFire);
    }
    fill.rgb = mix(fill.rgb, vTint.rgb, vTint.a);
    fill.rgb = mix(fill.rgb, uHighlight.rgb, vLook.x);
    // Premultiplied "over": glow, then outline, then fill.
    float ga = clamp(t.b * (uGlow + vLook.y) * 0.9, 0.0, 1.0) * uGlowColor.a;
    vec3 c = uGlowColor.rgb * ga;
    float a = ga;
    float sa = t.g * uStrokeOn * uStroke.a * (1.0 - blur);
    c = uStroke.rgb * sa + c * (1.0 - sa);
    a = sa + a * (1.0 - sa);
    float fa = fillCov * fill.a;
    c = fill.rgb * fa + c * (1.0 - fa) + fringe * 0.6;
    if (uSweepAmt > 0.001) {
        float d = (vLook.z + vLook.w * 0.35) - uSweepPos;
        c += vec3(1.0) * exp(-d * d / max(uSweepWidth * uSweepWidth, 1e-4)) * uSweepAmt * fa * 0.85;
    }
    a = fa + a * (1.0 - fa);
    if (uScanAmt > 0.001) {
        float band = 0.5 + 0.5 * sin(gl_FragCoord.y / max(uScanPx, 1.0) * 360.0 * uScanDensity);
        c *= 1.0 - uScanAmt * 0.6 * (1.0 - band);
    }
    if (uHolo > 0.001) {
        // Cyan, see-through, with lines rolling up; in target-height units like the scan lines.
        float lines = 0.55 + 0.45 * sin(gl_FragCoord.y / max(uScanPx, 1.0) * 320.0 * uHoloDensity - uHoloPhase * 9.0);
        vec3 hc = min(vec3(0.35, 0.95, 1.0) * (dot(c, vec3(0.333)) * 0.6 + 0.55 * a), vec3(a));
        c = mix(c, hc, uHolo) * mix(1.0, lines, uHolo);
        float see = 1.0 - 0.3 * uHolo;
        c *= see;
        a *= see;
    }
    frag = vec4(min(c, vec3(1.0)), clamp(a, 0.0, 1.0)) * alpha;
}
"""
    }
}
