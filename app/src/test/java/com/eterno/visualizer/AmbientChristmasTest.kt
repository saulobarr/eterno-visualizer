package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

class AmbientChristmasTest {
    private val christmas = listOf(AmbientArt.SANTA, AmbientArt.FIREPLACE, AmbientArt.VILLAGE)
    private val end = 1.0 - 1e-7

    @Test fun everyMotionClosesTheLoopWithoutASeam() {
        for (art in christmas) {
            val cfg = AmbientConfig.preset(art)
            val a = FloatArray(4); val b = FloatArray(4)
            for (e in cfg.elements) {
                AmbientMotion.elementPose(e, 0.0, cfg.loopSeconds, a)
                AmbientMotion.elementPose(e, end, cfg.loopSeconds, b)
                for (k in 0..3) assertEquals("${art.name}/${e.id}[$k]", a[k], b[k], 1e-3f)
            }
            for (l in cfg.lights) for (i in 0 until l.count) assertEquals("${art.name}/${l.id}/$i",
                AmbientMotion.lightLevel(l.mode, i, l.count, 0.0, cfg.loopSeconds, l.speed, l.seed),
                AmbientMotion.lightLevel(l.mode, i, l.count, end, cfg.loopSeconds, l.speed, l.seed), 1e-3f)
            val s0 = FloatArray(5); val s1 = FloatArray(5)
            for (p in cfg.particleLayers) for (i in 0 until p.density) {
                AmbientMotion.particle(p, i, 0.0, cfg.loopSeconds, s0)
                AmbientMotion.particle(p, i, end, cfg.loopSeconds, s1)
                assertEquals("${art.name}/${p.id}/$i x", s0[0], s1[0], .05f)
                assertEquals("${art.name}/${p.id}/$i y", s0[1], s1[1], .05f)
                assertEquals("${art.name}/${p.id}/$i a", s0[3], s1[3], 1e-3f)
            }
        }
    }

    @Test fun fallingParticlesOnlyWrapOutsideTheFrame() {
        val st = FloatArray(5); val prev = FloatArray(5)
        for (kind in listOf(AmbientParticleKind.SNOW, AmbientParticleKind.SNOW_WIND, AmbientParticleKind.BLIZZARD, AmbientParticleKind.SNOW_NEAR)) {
            val layer = AmbientParticleLayer("t", kind, density = 60, sizeMin = 2f, sizeMax = 6f, seed = 5)
            for (i in 0 until layer.density) {
                AmbientMotion.particle(layer, i, 0.0, 15, prev)
                for (step in 1..900) {
                    AmbientMotion.particle(layer, i, step / 900.0, 15, st)
                    if (abs(st[1] - prev[1]) > 300f) { // a wrap: both ends must be off-screen
                        assertTrue("$kind/$i wrapped on screen at y=${prev[1]}→${st[1]}",
                            (prev[1] > AmbientDesign.H || prev[1] < 0f) && (st[1] < 0f || st[1] > AmbientDesign.H))
                    }
                    st.copyInto(prev)
                }
            }
        }
    }

    @Test fun chimeDecaysToRestAndSwingsStayBounded() {
        for (k in 0..200) {
            val u = k / 200.0
            val p = AmbientMotion.swingDegrees(AmbientAnim.PENDULUM, u, 15, 1f, 1f, 0f)
            assertTrue(abs(p) <= 12f * 1.18f + 1e-3f)
            assertTrue(abs(AmbientMotion.swingDegrees(AmbientAnim.CHIME, u, 15, 1f, 1f, 0f)) <= 16f)
        }
        assertEquals(0f, AmbientMotion.swingDegrees(AmbientAnim.CHIME, 0.0, 15, 1f, 1f, 0f), 1e-4f)
        assertEquals(0f, AmbientMotion.swingDegrees(AmbientAnim.CHIME, end, 15, 1f, 1f, 0f), 1e-3f)
        assertEquals(0f, AmbientMotion.swingDegrees(AmbientAnim.PENDULUM, .3, 15, 0f, 1f, 0f), 0f)
        // two bells with different phases are not in lockstep
        val b1 = AmbientMotion.swingDegrees(AmbientAnim.PENDULUM, .1, 15, .55f, .9f, 0f)
        val b2 = AmbientMotion.swingDegrees(AmbientAnim.PENDULUM, .1, 15, .55f, .95f, .95f)
        assertNotEquals(b1, b2, .5f)
    }

    @Test fun twinkleIsDeterministicAndBounded() {
        for (i in 0 until 30) for (k in 0..60) {
            val u = k / 60.0
            val v = AmbientMotion.lightLevel(AmbientLightMode.TWINKLE, i, 30, u, 15, 1f, 3)
            assertTrue(v in .3f..1f)
            assertEquals(v, AmbientMotion.lightLevel(AmbientLightMode.TWINKLE, i, 30, u, 15, 1f, 3), 0f)
        }
    }

    @Test fun christmasPresetsRoundTripAndOldDraftsStayClassic() {
        for (art in christmas) {
            val c = AmbientConfig.preset(art)
            assertTrue(c.layered)
            assertEquals(c, AmbientConfig.fromJson(c.json()))
        }
        val v1 = """{"v":1,"art":"POSTCARD","effect":"SNOW","title":"Old draft","density":50}"""
        val old = AmbientConfig.fromJson(v1)
        assertFalse(old.layered)
        assertEquals("Old draft", old.title)
        assertTrue(old.elements.isEmpty() && old.particleLayers.isEmpty())
    }

    @Test fun hostileCompositionJsonIsBounded() {
        val c = AmbientConfig.fromJson("""{"art":"SANTA","elements":[{"asset":"builtin:bell","x":99,"scale":-4,"anim":"WARP","animSpeed":1e9}],
            "particleLayers":[{"kind":"SNOW","density":99999,"sizeMin":9,"sizeMax":1,"area":[0,0]},{"kind":"LASER"}],
            "lights":[{"points":[0.5]},{"points":[0.1,0.2,0.3],"radius":1e6}]}""")
        val e = c.elements.single()
        assertEquals(1.5f, e.x, 0f); assertEquals(.01f, e.scale, 0f); assertEquals(AmbientAnim.NONE, e.anim); assertEquals(3f, e.animSpeed, 0f)
        val p = c.particleLayers.single()
        assertEquals(AmbientCompositionJson.MAX_PARTICLES, p.density)
        assertTrue(p.sizeMax >= p.sizeMin)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), p.area, 0f)
        val l = c.lights.single()
        assertEquals(2, l.points.size); assertEquals(160f, l.radius, 0f)
    }

    @Test fun everyBundledSpriteUsedByTheTemplatesExists() {
        val dir = File("src/main/assets/ambient/elements")
        val used = christmas.flatMap { AmbientConfig.preset(it).elements }.map { it.asset }
            .filter { it.startsWith("builtin:") }.map { it.removePrefix("builtin:") } + AmbientEdit.LIBRARY.map { it.asset }
        for (name in used.distinct()) assertTrue("missing sprite $name", File(dir, "$name.png").isFile)
    }

    @Test fun santaLeavesTheTextColumnFree() {
        val c = AmbientConfig.preset(AmbientArt.SANTA)
        val santa = c.elements.first { it.id == "santa" }
        val widthPx = santa.scale * AmbientDesign.H * 800f / 1200f
        val right = santa.x * AmbientDesign.W + widthPx / 2f
        assertTrue("Santa right edge $right enters text column", right < c.textLeft * AmbientDesign.W)
        val bells = c.elements.filter { it.asset == "builtin:bell" }
        assertEquals(2, bells.size)
        assertTrue(bells.all { it.x > c.textRight })
    }

    @Test fun lightsSitOnTheirObjects() {
        val c = AmbientConfig.preset(AmbientArt.FIREPLACE)
        val tree = c.elements.first { it.id == "tree" }
        val pts = c.lights.first { it.id == "tree-lights" }.points
        val (topX, topY) = AmbientChristmas.mapPoint(tree, 450f, 120f)
        val (_, baseY) = AmbientChristmas.mapPoint(tree, 450f, 1130f)
        for (i in 0 until pts.size / 2) {
            assertTrue(pts[i * 2 + 1] in topY..baseY)
            assertTrue(abs(pts[i * 2] - topX) < .2f)
        }
    }

    @Test fun trackListStaysLegible() {
        val one = AmbientText.layout(8, 380f, 840f, 700f)
        assertEquals(1, one.columns); assertEquals(0, one.hidden)
        assertTrue(one.size >= AmbientText.MIN_SIZE)
        val many = AmbientText.layout(40, 380f, 840f, 1300f)
        assertTrue(many.columns > 1); assertTrue(many.size >= AmbientText.MIN_SIZE)
        val overflow = AmbientText.layout(60, 300f, 420f, 300f)
        assertTrue(overflow.hidden > 0)
        assertEquals(AmbientText.MIN_SIZE, overflow.size, 0f)
        assertTrue(overflow.columnWidth >= AmbientText.MIN_SIZE * 9f || overflow.columns == 1)
        assertEquals(listOf("01  Silent Snow", "2. Kept", "03  Third"),
            AmbientText.trackLines("Silent Snow\n2. Kept\n\n Third ", true))
        assertEquals("Long t…", AmbientText.ellipsize("Long title here", 7f) { it.length.toFloat() })
    }

    @Test fun layerEditingOperations() {
        var c = AmbientConfig.preset(AmbientArt.SANTA)
        val n = c.elements.size
        c = AmbientEdit.duplicate(c, "bell")
        assertEquals(n + 1, c.elements.size)
        assertEquals(c.elements.size, c.elements.map { it.id }.toSet().size)
        assertEquals("bell", c.elements[c.elements.indexOfFirst { it.id == "bell" }].id)
        val before = c.elements.map { it.id }
        assertEquals(before, AmbientEdit.move(c, before.last(), +1).elements.map { it.id })
        assertEquals(before.first(), AmbientEdit.move(c, before.first(), +1).elements[1].id)
        c = AmbientEdit.remove(c, "santa")
        assertNull(c.elements.firstOrNull { it.id == "santa" })
        var full = c
        repeat(80) { full = AmbientEdit.add(full, AmbientEdit.LIBRARY[0]) }
        assertEquals(AmbientCompositionJson.MAX_ELEMENTS, full.elements.size)
        var layers = c
        repeat(10) { layers = AmbientEdit.addParticles(layers, AmbientParticleKind.BOKEH) }
        assertEquals(AmbientCompositionJson.MAX_PARTICLE_LAYERS, layers.particleLayers.size)
    }

    @Test fun silentExportsReuseTheLoopForLongDurations() {
        assertEquals(listOf(15, 30, 600, 1800, 3600, 7200, 10800, 14400, 16800), AmbientBetaExport.SILENT_SECONDS)
        assertEquals(108_000L, AmbientBetaExport.framesFor(3_600_000_000L))
        assertTrue(AmbientBetaExport.bitrateFor(2560) > AmbientBetaExport.bitrateFor(1920))
        assertTrue(AmbientBetaExport.bitrateFor(1920) > AmbientBetaExport.bitrateFor(1280))
    }
}
