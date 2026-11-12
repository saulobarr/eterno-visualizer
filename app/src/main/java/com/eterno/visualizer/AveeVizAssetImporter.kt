package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Supported subset of the user-provided scene.json v10.
 * We DO NOT execute remote code or attempt to deserialize Java classes
 * from .viz. This reads only scene metadata and the two embedded image files
 * (the SS mark and the SAULO SONGS typographic logo).
 */
internal data class AveeVizImport(
    val profileLogo: String,
    val profileNameArt: String,
    val compositionCount: Int,
    val barsCount: Int
)

/**
 * Asset extraction for this exact reference VIZ, no executable/plugin import.
 * File names are checked literally, never used as untrusted output paths.
 * Only processed alpha PNGs are stored inside the app's private folder.
 */
internal object AveeVizAssetImporter {
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    private const val MAX_SCENE_BYTES = 5 * 1024 * 1024

    fun import(context: Context, uri: Uri): AveeVizImport {
        val photos = mutableMapOf<String, ByteArray>()
        var scene: ByteArray? = null
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Não foi possível abrir o arquivo .viz")
        input.use {
            ZipInputStream(it.buffered()).use { zip ->
                var count = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count++
                    require(count <= 256) { "Arquivo .viz contém entradas demais" }
                    val limit = if (entry.name == "scene.json") MAX_SCENE_BYTES else MAX_IMAGE_BYTES
                    when (entry.name) {
                        "scene.json", "1000993067", "1000993084" -> {
                            val bytes = ByteArrayOutputStream()
                            val chunk = ByteArray(32 * 1024)
                            var total = 0
                            while (true) {
                                val n = zip.read(chunk)
                                if (n == -1) break
                                total += n
                                require(total <= limit) { "Imagem ou cena muito grande" }
                                bytes.write(chunk, 0, n)
                            }
                            if (entry.name == "scene.json") scene = bytes.toByteArray()
                            else photos[entry.name] = bytes.toByteArray()
                        }
                        // Skip other graphics safely: they are reconstructed from
                        // source wave contours sampled in AveeVizWaveMap.
                        else -> Unit
                    }
                    zip.closeEntry()
                }
            }
        }
        val root = JSONObject(requireNotNull(scene) {
            "Este .viz não contém o scene.json"
        }.toString(Charsets.UTF_8))
        require(root.optString("objType") == "Root" &&
            root.optInt("ver") == 10) {
            "Suportamos, por enquanto, apenas a estrutura scene.json v10 desta referência"
        }
        val comps = root.optJSONArray("compositions")
            ?: error("Projeto Avee sem composições")
        val bars = comps.optJSONObject(7)?.optJSONArray("elements")
            ?.let { elements ->
                (0 until elements.length()).count {
                    elements.optJSONObject(it)?.optString("objType") == "Bars"
                }
            } ?: 0
        require(bars == 6 && comps.length() >= 20) {
            "Este arquivo .viz não corresponde ao template de seis espectros da referência"
        }
        val logoData = requireNotNull(photos["1000993067"]) {
            "O .viz não possui a arte do logotipo (1000993067)"
        }
        val nameData = requireNotNull(photos["1000993084"]) {
            "O .viz não possui a arte do nome (1000993084)"
        }
        val appFolder = File(context.filesDir, "eterno_reference_assets").apply { mkdirs() }
        val logoFile = processAndSave(appFolder, logoData, "logo", false)
        val nameFile = processAndSave(appFolder, nameData, "name", true)
        return AveeVizImport(
            Uri.fromFile(logoFile).toString(),
            Uri.fromFile(nameFile).toString(),
            comps.length(), bars
        )
    }

    private fun processAndSave(folder: File, bytes: ByteArray,
                               label: String, removeBlack: Boolean): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            .take(10).joinToString("") { "%02x".format(it) }
        val output = File(folder, "${label}_${digest}.png")
        if (output.exists() && output.length() > 0) return output
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096) {
            "Imagem de logotipo inválida ou excessiva"
        }
        val decode = BitmapFactory.Options().apply {
            inSampleSize = (maxOf(bounds.outWidth, bounds.outHeight) / 1600).coerceAtLeast(1)
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decode)
            ?: error("Imagem de logotipo não pode ser lida")
        try {
            val w = raw.width
            val h = raw.height
            val pixels = IntArray(w * h)
            raw.getPixels(pixels, 0, w, 0, 0, w, h)
            var left = w; var top = h; var right = 0; var bottom = 0
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val index = y*w+x
                    val color = pixels[index]
                    val luminance = (Color.red(color)*.2126f +
                        Color.green(color)*.7152f + Color.blue(color)*.0722f)
                    val alpha = if (removeBlack)
                        ((luminance-25f)*3f).toInt().coerceIn(0, 255)
                    else Color.alpha(color)
                    if (alpha >= 40) {
                        left = minOf(left,x);top=minOf(top,y)
                        right=maxOf(right,x);bottom=maxOf(bottom,y)
                    }
                    pixels[index] = Color.argb(alpha, 255,255,255)
                }
            }
            check(right>left && bottom>top) { "A imagem não contém logotipo visível" }
            val masked = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
            try {
                val crop = Rect(left, top, right+1, bottom+1)
                val pad = 16f
                val cw = 512f-2*pad;val ch=256f-2*pad
                val ratio = minOf(cw/crop.width(), ch/crop.height())
                val dw=crop.width()*ratio;val dh=crop.height()*ratio
                val target=Bitmap.createBitmap(512,256,Bitmap.Config.ARGB_8888)
                try {
                    Canvas(target).drawBitmap(masked,crop,
                        RectF(256f-dw/2f,128f-dh/2f,256f+dw/2f,128f+dh/2f),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    File(folder, output.name+".tmp").let { temp ->
                        temp.outputStream().use {
                            check(target.compress(Bitmap.CompressFormat.PNG,100,it))
                        }
                        if (!temp.renameTo(output)) {
                            temp.copyTo(output, overwrite=true)
                            temp.delete()
                        }
                    }
                } finally { target.recycle() }
            } finally { masked.recycle() }
        } finally { raw.recycle() }
        return output
    }
}
