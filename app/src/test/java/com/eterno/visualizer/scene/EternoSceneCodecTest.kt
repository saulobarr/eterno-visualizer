package com.eterno.visualizer.scene

import com.eterno.visualizer.Bezier
import com.eterno.visualizer.KeyEase
import com.eterno.visualizer.ParamKey
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EternoSceneCodecTest {
    private fun rich(): EternoScene {
        var s = EternoScene(background = SceneBackground(SceneBackgroundKind.IMAGE, 1, 2, "bg.jpg"))
        for ((i, kind) in SceneLayerKind.values().withIndex()) {
            val l = SceneLayer("l$i", "Camada $i", kind, visible = i % 2 == 0, blend = SceneBlend.values()[i % 4])
            s = s.add(l.withParam("opacity", l.param("opacity")!!.copy(base = .7f,
                reaction = SceneReaction(SceneSource.values()[i + 1], .3f, 5f, 400f),
                keys = listOf(ParamKey(0, .2f, KeyEase.LINEAR), ParamKey(800, .9f, KeyEase.SMOOTH, Bezier(.1f, .2f, .3f, .9f))))))
        }
        return s.replace(s.layer("l3")!!.withText("text", "Eterno ♪"))
    }

    @Test fun roundTripKeepsEverything() {
        val s = rich()
        assertEquals(s, EternoSceneCodec.decode(EternoSceneCodec.encode(s)))
        assertEquals(SceneTemplates.starter(), EternoSceneCodec.decode(EternoSceneCodec.encode(SceneTemplates.starter())))
    }

    @Test fun refusesNewerVersion() {
        val e = assertThrows(IllegalArgumentException::class.java) {
            EternoSceneCodec.decode("""{"version":99,"layers":[]}""")
        }
        assertEquals(EternoSceneCodec.NEWER_VERSION_MESSAGE, e.message)
    }

    @Test fun missingFieldsGetDefaultsAndUnknownsAreTolerated() {
        val s = EternoSceneCodec.decode("""{"layers":[
            {"kind":"SPECTRUM","blend":"HOLOGRAM","params":{"bars":{"base":64,"reaction":{"source":"LASER"}},"ghost":{"base":1}}},
            {"kind":"HOLOGRAM_3D","id":"future"},
            {"kind":"SPECTRUM","id":"layer-1"}],"surprise":true}""")
        assertEquals(2, s.layers.size)                       // unknown kind skipped
        val l = s.layers[0]
        assertEquals(SceneBlend.NORMAL, l.blend)
        assertEquals(64f, l.param("bars")!!.base, 0f)
        assertEquals(SceneSource.NONE, l.param("bars")!!.reaction!!.source)
        assertNull(l.param("ghost"))                         // unknown param ignored
        assertEquals(SceneParams.defaults(SceneLayerKind.SPECTRUM).keys, l.params.keys)
        assertNotEquals(s.layers[0].id, s.layers[1].id)      // ids stay unique
        assertEquals(SceneParams.camera(), s.camera)
    }

    @Test fun sanitizesHostileNumbers() {
        val raw = JSONObject(EternoSceneCodec.encode(rich()))
        val params = raw.getJSONArray("layers").getJSONObject(0).getJSONObject("params")
        params.put("opacity", JSONObject("""{"base":1e30,"min":-1e9,"max":1e9,
            "reaction":{"source":"KICK","gain":1e12,"attackMs":-5,"releaseMs":0},
            "keys":[{"t":-1,"v":0.5},{"t":100,"v":"NaN"},{"t":200,"v":9999}]}"""))
        val p = EternoSceneCodec.decode(raw.toString()).layers[0].param("opacity")!!
        assertEquals(0f, p.min, 0f); assertEquals(1f, p.max, 0f)   // ranges come from the app
        assertEquals(1f, p.base, 0f)
        assertEquals(100f, p.reaction!!.gain, 0f)
        assertEquals(0f, p.reaction!!.attackMs, 0f)
        assertEquals(1f, p.reaction!!.releaseMs, 0f)
        assertEquals(listOf(200L), p.keys.map { it.timeMs })
        assertEquals(1f, p.keys[0].value, 0f)
    }

    @Test fun layerCountIsCapped() {
        val layers = (0 until 100).joinToString(",") { """{"kind":"TEXT","id":"t$it"}""" }
        assertEquals(EternoSceneCodec.MAX_LAYERS, EternoSceneCodec.decode("""{"layers":[$layers]}""").layers.size)
    }
}
