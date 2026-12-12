package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * App-private cache of analysis, keyed to URI, byte count and short content hash.
 * Never touches original audio, and never trusts unbounded cache payloads.
 * Must be called from the dedicated decoder dispatcher, not from UI/GL threads.
 */
internal object BeatSyncCache {
    private const val MAX_FILE_BYTES=64L*1024L*1024L

    fun fingerprint(context:Context,uri:Uri):String?=runCatching {
        val digest=MessageDigest.getInstance("SHA-256")
        fun add(text:String){digest.update(text.toByteArray(Charsets.UTF_8))}
        add(uri.toString())
        val size=runCatching {
            context.contentResolver.query(uri,arrayOf(OpenableColumns.SIZE),
                null,null,null)?.use { c ->
                if(c.moveToFirst()) c.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        add("|size=$size|")
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bytes=ByteArray(4096)
            var remaining=65536
            while(remaining>0) {
                val n=stream.read(bytes,0,minOf(bytes.size,remaining))
                if(n<=0)break
                digest.update(bytes,0,n)
                remaining-=n
            }
        } ?: return@runCatching null
        digest.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }
    }.onFailure {Log.w("BeatSyncCache","Não foi possível calcular chave",it)}
        .getOrNull()

    private fun cacheFile(context:Context,key:String):File? {
        if(key.length!=64 || !key.all { it in '0'..'9' || it in 'a'..'f' })return null
        return File(File(context.cacheDir,"beatsync-v14"),"$key.bin")
    }

    fun load(context:Context,key:String):BeatSyncTimeline? {
        val file=cacheFile(context,key) ?: return null
        if(!file.isFile || file.length() !in 8L..MAX_FILE_BYTES)return null
        return runCatching {
            DataInputStream(BufferedInputStream(file.inputStream())).use {
                BeatSyncTimelineCodec.read(it)
            }
        }.onFailure {
            Log.w("BeatSyncCache","Cache inválido descartado: "+it.message)
            file.delete()
        }.getOrNull()
    }

    fun save(context:Context,key:String,timeline:BeatSyncTimeline) {
        val file=cacheFile(context,key) ?: return
        // Analysis from older analyzers is obsolete (v5 = 3.0, v10 = 3.1, v11 = 3.2, v12 = 3.3, v13 = key, v14 = 3.4); free its space.
        for (old in listOf("beatsync-v2","beatsync-v3","beatsync-v4","beatsync-v5","beatsync-v6","beatsync-v7","beatsync-v8","beatsync-v9","beatsync-v10","beatsync-v11","beatsync-v12","beatsync-v13"))
            runCatching { File(context.cacheDir,old).deleteRecursively() }
        runCatching {
            file.parentFile?.mkdirs()
            val temp=File(file.parentFile, file.name+".tmp")
            try {
                DataOutputStream(BufferedOutputStream(temp.outputStream())).use {
                    BeatSyncTimelineCodec.write(it,timeline)
                }
                if(temp.length()>MAX_FILE_BYTES) {
                    temp.delete();return@runCatching
                }
                if(!temp.renameTo(file)) {
                    temp.copyTo(file,overwrite=true)
                    temp.delete()
                }
            } finally {
                if(temp.exists())temp.delete()
            }
        }.onFailure {Log.w("BeatSyncCache","Cache não salvo; prosseguindo",it)}
    }
}
