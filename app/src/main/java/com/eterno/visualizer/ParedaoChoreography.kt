package com.eterno.visualizer

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Paredão de Som etapa 2 (1.67.0): the musical decision layer.
 *
 * Pure functions of media time and the offline analysis (SectionMap,
 * intensity, kick/drop envelopes, beat phase). No frame history, no wall
 * clock: the preview and the frame-by-frame MP4 resolve the exact same
 * choreography at the same media time. The shader only draws what this
 * layer decided.
 */

/** Section weights (0..1 each) plus the virtual camera for one frame. */
internal data class ParedaoChoreoFrame(
    val intro: Float,
    val verse: Float,
    val build: Float,
    val drop: Float,
    val breakW: Float,
    /** Overall drive 0..1: how hard the wall is working right now. */
    val energy: Float,
    /** Camera zoom offset (negative = dolly out / farther). */
    val camZoom: Float,
    val camX: Float,
    val camY: Float,
    /** Camera roll in radians, always subtle. */
    val camRoll: Float,
    /** Beam sweep speed/energy multiplier. */
    val beam: Float,
    /** Smoke density multiplier for this section. */
    val smoke: Float,
    /** Ember rise speed/brightness multiplier for this section. */
    val embers: Float,
    /** LED chase rate multiplier (beat-locked in the shader). */
    val ledChase: Float,
    /** Cone calm factor: intro/break hold the cones back. */
    val coneCalm: Float,
    /** 1.69.0: elastic suction/tape-stop tension in the last 400 ms before a drop (0..1.5). */
    val preDrop: Float = 0f
)

internal object ParedaoChoreography {
    /** Seconds of build ramp before a drop boundary. */
    const val BUILD_WINDOW_SEC = 8f
    /** Seconds of tight pre-drop suction/tape-stop tension right before impact. */
    const val PRE_DROP_SEC = 0.42f
    /** Seconds the intro dolly/fade takes. */
    const val INTRO_SEC = 12f

    private fun smooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun finite(v: Float, fallback: Float = 0f) =
        if (v.isFinite()) v else fallback

    /**
     * Resolve the choreography at [timeUs].
     *
     * Sections come from the analysed [SectionMap] (calm vs heavy): a calm
     * stretch before the first drop is the intro, the last [BUILD_WINDOW_SEC]
     * before a drop boundary is the build, the drop envelope itself is the
     * drop, a calm stretch after a drop is the break, and everything else is
     * the verse. Without a section map (analysis not ready / flat track) the
     * wall simply plays the verse, driven by intensity — never frozen.
     */
    fun evaluate(
        map: SectionMap,
        timeUs: Long,
        intensity: Float,
        dropEnvelope: Float,
        kickEnvelope: Float,
        controls: ParedaoControls
    ): ParedaoChoreoFrame {
        val c = controls.sanitized()
        val t = (timeUs.coerceAtLeast(0L) / 1_000_000f)
        val inten = finite(intensity).coerceIn(0f, 1f)
        val drop = finite(dropEnvelope).coerceIn(0f, 1f)
        val kick = finite(kickEnvelope).coerceIn(0f, 1.5f)
        val heavy = map.heaviness(timeUs).coerceIn(0f, 1f)
        val hasSections = map.boundariesUs.isNotEmpty()

        // Distance to the next calm->heavy boundary (the next drop), and
        // whether a drop already happened before this moment.
        var toDropSec = Float.POSITIVE_INFINITY
        var droppedBefore = false
        if (hasSections) {
            for (j in map.boundariesUs.indices) {
                val isDrop = map.heavy[j + 1] && !map.heavy[j]
                if (!isDrop) continue
                val at = map.boundariesUs[j]
                if (at <= timeUs) droppedBefore = true
                else {
                    toDropSec = (at - timeUs) / 1_000_000f
                    break
                }
            }
        }

        val calm = 1f - heavy
        val intro = if (hasSections && !droppedBefore)
            calm * (1f - smooth(t / INTRO_SEC)) else 0f
        val build = if (toDropSec.isFinite() && toDropSec <= BUILD_WINDOW_SEC)
            smooth(1f - toDropSec / BUILD_WINDOW_SEC) * calm *
                (0.45f + 0.55f * inten) else 0f
        val preDrop = if (toDropSec.isFinite() && toDropSec in 0f..PRE_DROP_SEC)
            smooth(1f - toDropSec / PRE_DROP_SEC) * c.preDropSuction * c.choreography else 0f
        val breakW = if (droppedBefore)
            (calm * (1f - build) * (1f - drop)).coerceIn(0f, 1f) else 0f
        val verse = (1f - max(max(intro, build), max(drop, breakW)))
            .coerceIn(0f, 1f)
        val energy = (0.22f + 0.78f * max(inten, heavy * 0.88f) + 0.25f * drop)
            .coerceIn(0f, 1f)

        // Virtual camera: slow dolly-in through the intro, progressive push
        // and a whisper of roll in the build, a short punch on the drop/kick,
        // gentle float in the break. All scaled by the camera control and the
        // choreography master; zero on either means a locked-off wall.
        val cam = c.camera * c.choreography
        val dolly = -0.055f * intro * (1f - smooth(t / (INTRO_SEC * 0.85f)))
        val camZoom = (dolly + 0.045f * build + 0.020f * drop * kick +
            0.006f * energy * sin(t * 0.9f)) * cam
        val camX = (0.008f * sin(t * 0.11f) + 0.004f * build * sin(t * 0.7f) +
            0.010f * drop * kick * sin(t * 2.3f)) * cam
        val camY = (0.006f * cos(t * 0.09f) - 0.006f * kick * energy +
            0.004f * breakW * sin(t * 0.23f)) * cam
        val camRoll = (0.004f * sin(t * 0.07f) + 0.010f * build * sin(t * 0.5f) +
            0.006f * drop * kick * cos(t * 1.9f)) * cam

        return ParedaoChoreoFrame(
            intro = intro,
            verse = verse,
            build = build,
            drop = drop,
            breakW = breakW,
            energy = energy,
            camZoom = camZoom,
            camX = camX,
            camY = camY,
            camRoll = camRoll,
            beam = (0.35f + 0.65f * energy + 0.9f * build + 0.6f * drop)
                .coerceIn(0f, 2.2f),
            smoke = (0.55f + 0.85f * intro + 0.55f * breakW + 0.25f * build -
                0.45f * drop).coerceIn(0.1f, 1.8f),
            embers = (0.35f + 0.65f * energy + 0.8f * build + 1.1f * drop)
                .coerceIn(0f, 2.6f),
            ledChase = (0.35f + 0.65f * energy + 1.3f * build + 0.8f * drop)
                .coerceIn(0f, 3f),
            coneCalm = (1f - 0.55f * intro - 0.35f * breakW).coerceIn(0.3f, 1f),
            preDrop = preDrop.coerceIn(0f, 1.5f)
        )
    }
}

/**
 * Wall/centre/title geometry per format, in the shader's short-side units
 * (x/y centred, short side = 1). Single source for the shader uniforms and
 * the title pass, so the TikTok safe-zone calibration is testable.
 *
 * 16:9 keeps the approved MVP composition exactly. 9:16 (etapa 2) pulls the
 * wall in from the right-hand button column, keeps the SS panel clear of the
 * top tabs and the buttons, and lifts the title/artist above the caption
 * zone (TikTok bottom band starts at 80% of the height).
 */
internal object ParedaoLayout {
    data class Frame(
        val wallHalfX: Float, val wallHalfY: Float,
        val wallCenterY: Float,
        val panelHalfX: Float, val panelHalfY: Float,
        val panelCenterY: Float,
        /** Title quad centre (short-side units) and TITLE_FS scale. */
        val titleCenterY: Float, val titleScale: Float
    )

    val LANDSCAPE = Frame(
        wallHalfX = 0.80f, wallHalfY = 0.40f, wallCenterY = 0.06f,
        panelHalfX = 0.24f, panelHalfY = 0.22f, panelCenterY = 0.07f,
        titleCenterY = -0.37f, titleScale = 1.45f
    )

    val PORTRAIT = Frame(
        wallHalfX = 0.44f, wallHalfY = 0.53f, wallCenterY = 0.23f,
        panelHalfX = 0.27f, panelHalfY = 0.26f, panelCenterY = 0.26f,
        titleCenterY = -0.42f, titleScale = 1.05f
    )

    fun frame(portrait: Boolean) = if (portrait) PORTRAIT else LANDSCAPE

    /**
     * Frame-fraction box (left, top, right, bottom; y down) of a centred
     * element with half-extents [halfX]/[halfY] at [centerY], for a frame of
     * [aspect] (w/h) in short-side units.
     */
    fun boxFrac(halfX: Float, halfY: Float, centerY: Float, aspect: Float): FloatArray {
        val longHalf = if (aspect >= 1f) aspect / 2f else 1f / (2f * aspect)
        val xHalf = if (aspect >= 1f) longHalf else 0.5f
        val yHalf = if (aspect >= 1f) 0.5f else longHalf
        return floatArrayOf(
            0.5f - halfX / (2f * xHalf),
            0.5f - (centerY + halfY) / (2f * yHalf),
            0.5f + halfX / (2f * xHalf),
            0.5f - (centerY - halfY) / (2f * yHalf)
        )
    }

    /**
     * Title text box (not the whole quad): the song-card texture draws the
     * title/artist inside the middle of the quad, at most ~92% of its width
     * and roughly the central 45% of its height, biased downwards.
     */
    fun titleTextBox(portrait: Boolean, aspect: Float): FloatArray {
        val f = frame(portrait)
        val halfX = 0.32f * f.titleScale * 0.92f
        val halfY = 0.16f * f.titleScale * 0.45f
        return boxFrac(halfX, halfY, f.titleCenterY - 0.03f * f.titleScale, aspect)
    }
}

/** Export quality decisions for the Paredão (etapa 2). */
internal object ParedaoQuality {
    const val SSAA_FACTOR = 1.5f
    /** Above this output size SSAA is skipped (4K-class exports stay 1x). */
    const val SSAA_MAX_OUTPUT_PIXELS = 2_800_000L

    /**
     * Spatial supersampling factor for the scene target. Only on export,
     * only in Máximo, only when the control is on, and only when the bigger
     * target fits the driver's max texture and a sane memory budget — the
     * encoder surface itself never changes size, the composite downsamples.
     * Every other path (preview included) renders at 1x, so editing stays
     * light and the MP4 size/codec are untouched.
     */
    fun ssaaFactor(
        isExport: Boolean,
        quality: RenderQuality,
        enabled: Boolean,
        width: Int,
        height: Int,
        maxTextureSize: Int
    ): Float {
        if (!isExport || !enabled || quality != RenderQuality.HIGH) return 1f
        if (width <= 0 || height <= 0) return 1f
        if (width.toLong() * height.toLong() > SSAA_MAX_OUTPUT_PIXELS) return 1f
        val needed = max(width, height) * SSAA_FACTOR
        if (maxTextureSize in 16 until needed.toInt() + 1) return 1f
        return SSAA_FACTOR
    }
}
