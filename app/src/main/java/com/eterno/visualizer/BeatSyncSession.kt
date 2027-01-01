package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import android.os.Process
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.Executors

internal enum class BeatSyncPhase { IDLE, ANALYZING, READY, FALLBACK }
internal data class BeatSyncStatus(
    val phase: BeatSyncPhase = BeatSyncPhase.IDLE,
    val progress: Int = 0,
    val kicks: Int = 0,
    val detail: String = "Escolha uma música para analisar"
)

/** The GL thread only reads atomic snapshots; it never calls ExoPlayer or performs I/O. */
internal class BeatSyncBridge {
    private data class PlaybackAnchor(val posUs: Long, val sampledAtNs: Long, val speed: Float, val playing: Boolean)
    private val anchor = AtomicReference(PlaybackAnchor(0L, System.nanoTime(), 1f, false))
    private val timeline = AtomicReference<BeatSyncTimeline?>(null)
    // Caches built from the playing timeline are stored with it and used only while it is
    // still the playing one (1.46.0): a cache built on the GL thread from the previous
    // timeline while the main thread swaps in a new one can never stick.
    private val bus = AtomicReference<Pair<BeatSyncTimeline, MusicEventBus>?>(null)
    private val flash = AtomicReference<Pair<BeatSyncTimeline, FlashPlan>?>(null)
    private val impact = AtomicReference<Pair<BeatSyncTimeline, FlashPlan>?>(null)
    private val overview = AtomicReference<Pair<BeatSyncTimeline, TimelineOverview>?>(null)
    private inline fun <T : Any> cached(ref: AtomicReference<Pair<BeatSyncTimeline, T>?>,
                                        current: BeatSyncTimeline, build: (BeatSyncTimeline) -> T): T {
        ref.get()?.let { if (it.first === current) return it.second }
        return build(current).also { ref.set(current to it) }
    }
    /** Phase 3 editor timeline (energy + kicks), built once per timeline. */
    fun overview(): TimelineOverview? {
        val current = timeline.get() ?: return null
        return cached(overview, current) { TimelineOverview.from(it) }
    }
    private val sections = AtomicReference<Pair<BeatSyncTimeline, SectionMap>?>(null)
    /**
     * Cover Stage 1.6.0: calm and heavy sections of the track. Keyed by the analysed
     * timeline itself: kick edits do not rebuild it (sections come from intensity and
     * the beat grid only), and a map can never outlive the track it was built from.
     */
    companion object {
        const val MAX_DISPLAY_LEAD_US = 50_000L
        /** Longest a touch may precede the anchor and still be extrapolated back to. */
        const val MAX_TAP_LAG_NS = 200_000_000L
        private val NO_TIMES = LongArray(0)
        private val NO_VALUES = FloatArray(0)

        /** Two refreshes at the measured frame interval, within 8..50 ms. */
        fun displayLeadUs(frameIntervalMs: Float): Long =
            (2f * frameIntervalMs).coerceIn(8f, 50f).times(1000f).toLong()
    }

    private val punch = AtomicReference<Pair<BeatSyncTimeline, PunchSignal>?>(null)
    /** Analisador 3.2 direct signal; null for an analysis cached before it existed. */
    fun punch(): PunchSignal? {
        val source = rawTimeline.get() ?: return null
        if (source.punch.isEmpty()) return null
        punch.get()?.let { if (it.first === source) return it.second }
        return PunchSignal(source.timesUs, source.punch).also { punch.set(source to it) }
    }

    fun sections(): SectionMap {
        val source = rawTimeline.get() ?: return SectionMap.NONE
        sections.get()?.let { if (it.first === source) return it.second }
        return SectionMap.from(source).also { sections.set(source to it) }
    }
    /** Item 507: the beat grid for snapping lyrics (empty until the analysis is ready). */
    fun beatGridUs(): LongArray = timeline.get()?.rhythm?.beatGridUs ?: LongArray(0)

    private val lyricClock = AtomicReference<Pair<BeatSyncTimeline, Map<Float, LyricBeatClock>>?>(null)
    /** Lyrics Studio: kicks at least [threshold] strong (text and background may use different ones). */
    fun lyricClock(threshold: Float): LyricBeatClock {
        val current = timeline.get() ?: return LyricBeatClock.NONE
        val held = lyricClock.get()
        val cache = if (held != null && held.first === current) held.second else emptyMap()
        cache[threshold]?.let { return it }
        val clock = LyricBeatClock(current.kickTimesUs, current.kickStrengths, threshold)
        lyricClock.set(current to ((if (cache.size >= 4) emptyMap() else cache) + (threshold to clock)))
        return clock
    }

    /** Item 534: alive kick bursts at [timeUs] for the spark shader. */
    fun sparkBursts(timeUs: Long, age: FloatArray, strength: FloatArray, seed: FloatArray): Int {
        val current = timeline.get() ?: return 0
        return SparkBursts.collect(current.kickTimesUs, current.kickStrengths, timeUs, age, strength, seed)
    }
    /** Item 528: 1 while an impact frame is on screen. */
    fun impactAt(timeUs: Long): Float {
        val current = timeline.get() ?: return 0f
        val plan = cached(impact, current) { FlashPlan.impacts(it.kickTimesUs, it.kickStrengths) }
        return plan.held(timeUs, FlashPlan.IMPACT_HOLD_MS)
    }
    private val rawTimeline = AtomicReference<BeatSyncTimeline?>(null)
    private val kickEdits = AtomicReference(KickEdits.NONE)
    /** B2.1: the analysis before the hand edits (for the kick editor). */
    fun detectedTimeline(): BeatSyncTimeline? = rawTimeline.get()
    /** B2.1: the kicks as they play (after the hand edits). */
    fun editedTimeline(): BeatSyncTimeline? = timeline.get()
    /**
     * The kicks as performed: hand edits but no grid lock. Tap calibration measures the
     * sound against these, not against kicks moved for the picture.
     */
    fun heardTimeline(): BeatSyncTimeline? = rawTimeline.get()?.withKickEdits(kickEdits.get(), false)
    /**
     * Changes whenever the playing kicks are rebuilt (Compose state, so UI that caches
     * them recomposes: the grid lock rebuilds the kicks after the setting already changed).
     */
    private val version = androidx.compose.runtime.mutableIntStateOf(0)
    val timelineVersion: Int get() = version.intValue
    fun setKickEdits(edits: KickEdits) {
        if (kickEdits.getAndSet(edits) == edits) return
        replaceTimeline(rawTimeline.get())
    }
    private val gridLock = java.util.concurrent.atomic.AtomicBoolean(false)
    /** 1.46.0 "Travar na grade"; the export applies the same through withKickEdits. */
    fun setGridLock(on: Boolean) {
        if (gridLock.getAndSet(on) == on) return
        replaceTimeline(rawTimeline.get())
    }
    fun replaceTimeline(valueIn: BeatSyncTimeline?) {
        // Teste Sync: timeline kept whole; Avee modes ignore kicks in drive/shake.
        val value = AveeSyncTest.timeline(valueIn)
        rawTimeline.set(value)
        timeline.set(if (AveeSyncTest.enabled) value
            else value?.withKickEdits(kickEdits.get(), gridLock.get()))
        version.intValue++
        lyricClock.set(null)
        bus.set(null)
        flash.set(null)
        impact.set(null)
        overview.set(null)
    }
    /** Item 526: comfort-limited flash amount (0..1) at a media time. */
    fun flashAt(timeUs: Long): Float {
        val current = timeline.get() ?: return 0f
        val plan = cached(flash, current) { FlashPlan.from(it.kickTimesUs, it.kickStrengths) }
        return plan.sample(timeUs)
    }
    /** Typed musical events for this track, built once per timeline (Fase 1.1). */
    fun events(): MusicEventBus {
        val current = timeline.get() ?: return MusicEventBus.empty()
        return cached(bus, current) { MusicEventBus.from(it) }
    }
    fun hasTimeline(): Boolean = timeline.get() != null
    /**
     * Shorts player tape (1.13.0): the loudest musical intensity per tape bar around
     * [mediaUs]; returns the scroll phase. Pure function of media time.
     */
    fun playerTape(mediaUs: Long, out: FloatArray): Float {
        val t = timeline.get()
        if (t == null) return CoverPlayerMath.tape(NO_TIMES, NO_VALUES, mediaUs, out)
        val values = if (t.intensity.size == t.timesUs.size) t.intensity else t.bass
        return CoverPlayerMath.tape(t.timesUs, values, mediaUs, out)
    }
    /** Rodada C: one-shot fingerprint of the analyzed track, for the auto-preset. */
    fun profile(): MusicProfile? = timeline.get()?.let { MusicProfile.from(it) }
    /** Same analyzed audio duration in preview and fixed-time MP4 rendering. */
    /** Loudest clip of [clipMs] that opens on the drop, for one-tap TikTok export. */
    fun dropWindowMs(durationMs: Long, clipMs: Long): LongRange? =
        EternoTikTokExport.findDrop(timeline.get(), durationMs, clipMs)
    fun trackDurationSeconds(): Float =
        (timeline.get()?.durationUs ?: 0L)
            .coerceAtLeast(0L).toDouble().div(1_000_000.0).toFloat()
    /** Avee ears spectrum; false when the cached analysis predates it. */
    fun sampleLow(timeUs: Long, out: FloatArray): Boolean =
        timeline.get()?.sampleLow(timeUs, out) ?: run { java.util.Arrays.fill(out, 0f); false }
    fun sampleSpectrum(timeUs: Long, out: FloatArray) {
        val current = timeline.get()
        if (current != null) current.sampleSpectrum(timeUs, out)
        else java.util.Arrays.fill(out, 0f)
    }
    /**
     * Player positions arrive every ~25 ms with jitter of a few ms either way.
     * Using each raw reading makes the visuals stutter around the beat, so the
     * clock is slewed: small errors are corrected gradually, while seeks,
     * pauses and speed changes snap immediately. Main-thread only writer.
     */
    fun publishPlayback(positionMs: Long, playing: Boolean, speed: Float, hasMedia: Boolean = true) {
        val now = System.nanoTime()
        val measuredUs = positionMs.coerceAtLeast(0L) * 1000L
        val rate = speed.coerceIn(.1f, 4f)
        val previous = anchor.get()
        val next = if (playing && previous.playing && previous.speed == rate) {
            val predictedUs = previous.posUs + ((now - previous.sampledAtNs) / 1000.0 * rate).toLong()
            PlaybackClock.slewedUs(predictedUs, measuredUs)
        } else measuredUs
        anchor.set(PlaybackAnchor(next, now, rate, playing))
        // After the anchor: the GL thread never sees a song with the empty anchor.
        this.hasMedia = hasMedia
    }
    /** Exact-time renderer/export entry point: no wall-clock and no player reads. */
    fun sampleAt(positionUs: Long, sensitivity: Float, offsetMs: Int,
                 out: BeatSyncFrame, strictness: Float = .70f): Boolean {
        val current = timeline.get() ?: return false
        val mediaUs = MusicTimebase.adjustedUs(positionUs, offsetMs)
        out.mediaTimeUs = mediaUs
        current.sample(mediaUs, sensitivity, out, strictness)
        return true
    }

    /**
     * Preview only: how long a frame drawn now takes to reach the screen (about two
     * refreshes on Android). The player's position is what is heard now, so without
     * this lead every reaction would show up that much late. The export never reads it.
     */
    /** Builds the direct signal on the caller's (analysis) thread, so the GL thread never does it. */
    fun preparePunch(source: BeatSyncTimeline) {
        if (source.punch.isNotEmpty()) punch.set(source to PunchSignal(source.timesUs, source.punch))
    }
    @Volatile var displayLeadUs: Long = 0L
    /** False while the player holds no song (empty editor). Main-thread writer. */
    @Volatile var hasMedia: Boolean = false
        private set

    /**
     * 1.45.0 tap calibration: the player position at [eventNs] (System.nanoTime base),
     * with no display lead and no offset, i.e. what the player reports as heard then.
     * The anchor is often republished between the touch and its handler (both on the
     * main thread), so the touch may be before the anchor: that side is extrapolated
     * backwards too (PlaybackClock clamps it to zero for drawing). Only at 1x speed, so
     * the measured delay is real time. NO_TIME while paused, at another speed or with no song.
     */
    fun heardUsAt(eventNs: Long): Long {
        val p = anchor.get()
        if (!hasMedia || !p.playing || p.speed != 1f) return PlaybackClock.NO_TIME
        val deltaNs = (eventNs - p.sampledAtNs).coerceIn(-MAX_TAP_LAG_NS, PlaybackClock.MAX_EXTRAPOLATION_NS)
        return p.posUs + deltaNs / 1000L
    }

    /**
     * Preview only: the player's position for a frame drawn now (anchor + elapsed +
     * display lead), with the listener offset. Needs no analysis, so the preview
     * follows the song even before (or without) the PCM timeline. NO_TIME with no song
     * loaded, so an empty editor keeps its idle animation.
     */
    fun playbackUs(offsetMs: Int): Long {
        if (!hasMedia) return PlaybackClock.NO_TIME
        val p = anchor.get()
        val positionUs = PlaybackClock.positionUs(p.posUs, p.sampledAtNs, System.nanoTime(),
            p.speed, p.playing, displayLeadUs)
        return MusicTimebase.adjustedUs(positionUs, offsetMs)
    }

    fun sample(sensitivity: Float, offsetMs: Int, out: BeatSyncFrame, strictness: Float = .70f): Boolean {
        val current = timeline.get() ?: return false
        val p = anchor.get()
        val positionUs = PlaybackClock.positionUs(p.posUs, p.sampledAtNs, System.nanoTime(),
            p.speed, p.playing, displayLeadUs)
        out.mediaTimeUs = MusicTimebase.adjustedUs(positionUs, offsetMs)
        current.sample(out.mediaTimeUs, sensitivity, out, strictness)
        if (!p.playing) {
            // Keep the paused picture at the correct media time, without replaying a kick.
            out.kick = 0f; out.kickAgeMs = -1f; out.confidence = 0f
            out.snare = 0f; out.hat = 0f; out.drop = 0f
            out.recentKickCount = 0
        }
        return true
    }
}

/** Pure clock math shared by the preview paths (with and without analysis). */
internal object PlaybackClock {
    /** Longest gap trusted between player reports before the clock stops extrapolating. */
    const val MAX_EXTRAPOLATION_NS = 120_000_000L
    /** "No time" without boxing a Long? on the GL thread every frame. */
    const val NO_TIME = Long.MIN_VALUE

    fun positionUs(posUs: Long, sampledAtNs: Long, nowNs: Long, speed: Float,
                   playing: Boolean, displayLeadUs: Long): Long {
        if (!playing) return posUs
        val deltaNs = (nowNs - sampledAtNs).coerceIn(0L, MAX_EXTRAPOLATION_NS)
        val lead = displayLeadUs.coerceIn(0L, BeatSyncBridge.MAX_DISPLAY_LEAD_US)
        return posUs + (deltaNs / 1000.0 * speed).toLong() + (lead * speed).toLong()
    }

    /**
     * The one media time a frame is drawn at. Analysis time wins (it already holds the
     * player position or the export time); then a host-requested time (export, loop,
     * thumbnail); then the live player. NO_TIME only when no song is loaded at all.
     */
    /**
     * Anchor correction between player reports. The old error/6 slew took ~150 ms
     * to catch up with a steady report lag, so the picture trailed the sound;
     * error/3 with a 70 ms snap follows within a couple of reports while still
     * smoothing the few-ms jitter between them.
     */
    fun slewedUs(predictedUs: Long, measuredUs: Long): Long {
        val errorUs = measuredUs - predictedUs
        return if (kotlin.math.abs(errorUs) > 70_000L) measuredUs
            else predictedUs + errorUs / 3
    }

    fun frameUs(analysisUs: Long, requestedUs: Long, playbackUs: Long): Long = when {
        analysisUs != NO_TIME -> analysisUs.coerceAtLeast(0L)
        requestedUs != NO_TIME -> requestedUs.coerceAtLeast(0L)
        playbackUs != NO_TIME -> playbackUs.coerceAtLeast(0L)
        else -> NO_TIME
    }
}

internal class BeatSyncSession(private val context: Context) {
    val bridge = BeatSyncBridge()
    val status = MutableStateFlow(BeatSyncStatus())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val analysisThread = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "Eterno-BeatSync-PCM")
    }
    private val analysisDispatcher = analysisThread.asCoroutineDispatcher()
    private var job: Job? = null
    private var lastUri: Uri? = null

    /** Re-runs the analysis of the current song, ignoring the cached timeline. */
    fun reanalyze() {
        lastUri?.let { open(it, force = true) }
    }

    fun open(uri: Uri, force: Boolean = false) {
        lastUri = uri
        job?.cancel()
        bridge.replaceTimeline(null)
        status.value = BeatSyncStatus(BeatSyncPhase.ANALYZING, 0, 0,
            if (AveeSyncTest.enabled) "Preparando sincronização..." else "Analisando kicks e graves...")
        job = scope.launch {
            try {
                val timeline = withContext(analysisDispatcher) {
                    val key=BeatSyncCache.fingerprint(context,uri)
                    val cached=if (force) null else key?.let { BeatSyncCache.load(context,it) }
                    // Cached or fresh, the direct signal is built here on the analysis thread.
                    (cached ?: BeatSyncDecoder.analyze(context, uri) { value ->
                        val progress = (value * 100f).toInt().coerceIn(0, 100)
                        if (progress % 5 == 0) {
                            status.value = BeatSyncStatus(BeatSyncPhase.ANALYZING, progress, 0,
                                "Analisando áudio PCM...")
                        }
                    }.also { ready ->
                        if(key!=null)BeatSyncCache.save(context,key,ready)
                    }).also { bridge.preparePunch(it) }
                }
                bridge.replaceTimeline(timeline)
                status.value = if (AveeSyncTest.enabled)
                    BeatSyncStatus(BeatSyncPhase.READY, 100, 0,
                        "Laboratório de sincronização pronto")
                else BeatSyncStatus(BeatSyncPhase.READY, 100, timeline.kickTimesUs.size,
                    "Kick + ritmo · ${timeline.kickTimesUs.size} impactos · " +
                    "${timeline.rhythm.bpm.toInt()} BPM")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("EternoBeatSync", "Fallback para analisador 5.0", error)
                bridge.replaceTimeline(null)
                status.value = BeatSyncStatus(BeatSyncPhase.FALLBACK, 0, 0,
                    "Áudio offline indisponível; usando motor 5.0")
            }
        }
    }

    /** Stops the previous song when switching workspace projects. */
    fun clear() {
        job?.cancel()
        job = null
        lastUri = null
        bridge.replaceTimeline(null)
        status.value = BeatSyncStatus()
    }

    fun close() {
        job?.cancel()
        scope.cancel()
        analysisDispatcher.close()
        bridge.replaceTimeline(null)
    }
}
