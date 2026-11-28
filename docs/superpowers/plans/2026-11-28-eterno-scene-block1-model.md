# Eterno Scene — Bloco 1: modelo, reações e formato `.eterno`

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Kotlin-only scene model with music reactions evaluated deterministically by media time, plus the `.eterno` file format. No UI, no GL.

**Architecture:** New package `com.eterno.visualizer.scene`. Immutable data classes (`EternoScene` → `SceneLayer` → `SceneParam`), a pure `SceneEvaluator` that reads music through a `SceneMusic` interface (BeatSync adapter in production, fakes in tests), a JSON codec with version + migration, and a zip archive (`scene.json` + images).

**Tech Stack:** Kotlin, org.json (already a dependency), java.util.zip, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-22-eterno-scene-editor-design.md`

## Global Constraints

- Values depend only on media time; no state between frames (prévia = MP4).
- Final value = clamp(keyframes-or-base + level × gain, min, max).
- Keyframes reuse `ParamKey` / `Automation.valueAt` (existing curves).
- Reader never throws away a scene: unknown fields ignored, missing fields default, newer `version` refused with a clear message.
- Archive: zip, max 256 entries, 48 MiB per entry, 160 MiB total, `scene.json` ≤ 4 MiB; entry names never used as disk paths.
- Old projects unaffected: nothing in `VisualizerSettings` changes in this block.

## Review Focus

1. NaN/∞ or out-of-range numbers in a hand-edited `scene.json` → sanitized, never crash (Task 3 test `sanitizesHostileNumbers`).
2. Scene from a newer app (`version` > current) → refused with Portuguese message, not silently truncated (Task 3 `refusesNewerVersion`).
3. Seeking backwards / random-order evaluation → same value as in-order (Task 2 `evaluationOrderDoesNotMatter`).
4. No music analysis yet (no timeline) → reactions contribute 0, scene still renders base values (Task 2 `noMusicMeansBaseValues`).
5. Zip with path-traversal names or missing `scene.json` → rejected/ignored safely (Task 4 `rejectsArchiveWithoutScene`, `entryNamesNeverBecomePaths`).

---

### Task 1: Scene model

**Files:** Create `app/src/main/java/com/eterno/visualizer/scene/EternoScene.kt`; Test `app/src/test/java/com/eterno/visualizer/scene/EternoSceneModelTest.kt`

**Produces:**
- `enum class SceneLayerKind { SPECTRUM, IMAGE, PARTICLES, TEXT, EFFECT }`
- `enum class SceneSource { NONE, KICK, SNARE, HAT, DROP, BEAT, BASS, MID, HIGH, ENERGY, TRACK_POSITION, TIME }`
- `enum class SceneBlend { NORMAL, ADD, SCREEN, MULTIPLY }`
- `data class SceneReaction(source, gain=1f, attackMs=8f, releaseMs=220f)`
- `data class SceneParam(base: Float, min: Float, max: Float, reaction: SceneReaction? = null, keys: List<ParamKey> = emptyList())`
- `data class SceneLayer(id: String, name: String, kind, visible=true, blend=NORMAL, params: Map<String, SceneParam>)` with `param(id)` and `withParam(id, p)`
- `data class EternoScene(version=1, layers, background: SceneBackground, camera: Map<String, SceneParam>)`, ops `add`, `remove(id)`, `duplicate(id)`, `move(id, toIndex)`, `replace(layer)`
- `object SceneParams` — default parameter set per kind (ids and ranges: spectrum `bars` 8..256, `radius` 0..1, `height` 0..2, `thickness` 0..1, `x`/`y` -1..1, `scale` 0..4, `rotation` -360..360, `opacity` 0..1, `hue` 0..1; effect `amount` 0..1 + `effect` type stored as `SceneEffectType`).

- [ ] Tests: add/remove/duplicate (new id, name "… cópia") /move clamps index/replace; default params exist for every kind and lie within min..max.
- [ ] Implement; run `./gradlew :app:testDebugUnitTest --tests '*scene.EternoSceneModelTest'` → PASS; commit.

### Task 2: Music signals and evaluator

**Files:** Create `scene/SceneMusic.kt`, `scene/SceneEvaluator.kt`; Test `scene/SceneEvaluatorTest.kt`

**Consumes:** Task 1 types; `MusicEventBus.envelope`, `MusicEventBus.energy`, `BeatSyncTimeline.sample/sampleSpectrum`.

**Produces:**
- `interface SceneMusic { fun level(source: SceneSource, timeUs: Long, attackMs: Float, releaseMs: Float): Float }` and `object SceneMusic.Silent`.
- `class BeatSyncSceneMusic(bus: MusicEventBus, timeline: BeatSyncTimeline?)`: events via `bus.envelope(kind, t, Response(attack, release))`; BASS from `timeline.sample`; MID = mean of spectrum bands 16..39, HIGH = 40..63; ENERGY `bus.energy`; TRACK_POSITION t/duration; TIME seconds.
- `object SceneEvaluator { fun value(p: SceneParam, timeUs: Long, music: SceneMusic): Float; fun layer(l: SceneLayer, timeUs, music): Map<String, Float> }`

- [ ] Tests: `noMusicMeansBaseValues`; keyframes override base; reaction adds `level*gain`; clamped to min..max; `evaluationOrderDoesNotMatter` (fake music, evaluate 0..5 s forward vs shuffled → identical); NaN level treated as 0.
- [ ] Implement; run tests → PASS; commit.

### Task 3: JSON codec

**Files:** Create `scene/EternoSceneCodec.kt`; Test `scene/EternoSceneCodecTest.kt`

**Produces:** `object EternoSceneCodec { const val VERSION = 1; fun encode(s: EternoScene): String; fun decode(json: String): EternoScene }`

- [ ] Tests: round-trip equality of a scene with every kind, reaction and keys; unknown enum → layer kept with default (`NONE` source / `NORMAL` blend), unknown layer kind → layer dropped and counted (no crash); `sanitizesHostileNumbers`; `refusesNewerVersion` message "Esta cena foi feita numa versão mais nova do Eterno."; missing `version` = 1.
- [ ] Implement; run → PASS; commit.

### Task 4: `.eterno` archive + starter template

**Files:** Create `scene/EternoSceneArchive.kt`, `scene/SceneTemplates.kt`; Test `scene/EternoSceneArchiveTest.kt`

**Produces:**
- `object EternoSceneArchive { fun write(scene, images: Map<String, ByteArray>, out: OutputStream); fun read(input: InputStream, assetsDir: File): EternoSceneFile }`, `data class EternoSceneFile(scene, assets: Map<String, File>)`. Images stored as `assets/<sha256>.bin`, referenced by layer param-free string field `image` in `SceneLayer.text` map (`texts: Map<String,String>` added in Task 1).
- `object SceneTemplates { fun starter(): EternoScene }` — background gradient, circle spectrum reacting to BASS, center image slot, glow effect reacting to KICK.

- [ ] Tests: write→read round-trip (scene equal, image bytes equal); `rejectsArchiveWithoutScene`; `entryNamesNeverBecomePaths` (entry `../../evil` ends up hashed inside assetsDir); starter template passes codec round-trip and has 3 layers.
- [ ] Implement; run full `./gradlew --no-daemon -q :app:testDebugUnitTest :app:assembleDebug` → green; bump version, `ETERNO_STATE.md`, `CHANGELOG.md`; commit; push; draft PR.
