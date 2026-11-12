package com.eterno.visualizer

import android.opengl.GLES30
import java.nio.ByteBuffer

/**
 * The four centerline contours were extracted from transparent PNG wave assets
 * 9, 10, 6 and 7 inside the user-supplied Template_Aveeplayer.viz package.
 * Positions were alpha-weighted and sampled at 96 points, normalized to 8-bit.
 *
 * Unlike an approximate sine-wave shader, this preserves the characteristic
 * loops and sweeping silhouette of the user's actual visual reference.
 * Textures are uploaded once on the GL thread, then sampled at media time.
 * User-supplied data: no binary shader or executable code is imported.
 */
internal object AveeVizWaveMap {
    const val WIDTH = 96
    const val ROWS = 4
    private val rows: Array<IntArray> = arrayOf(
        intArrayOf(102,101,101,100,100,100,101,102,104,106,108,112,116,122,130,142,162,149,112,93,88,92,100,112,125,141,156,170,182,192,199,203,205,203,200,194,188,182,176,170,164,158,153,148,143,139,134,131,127,123,120,117,114,111,108,106,103,101,99,97,95,93,91,89,87,85,84,82,81,79,78,76,75,73,72,71,70,68,67,66,65,64,63,61,61,60,58,58,57,56,55,54,53,52,51,50),
        intArrayOf(114,116,118,120,122,125,129,135,145,164,174,168,159,151,145,143,143,148,158,172,189,201,207,211,212,212,211,209,206,204,201,197,194,190,186,183,179,175,172,168,164,161,157,154,150,147,144,141,137,135,131,128,126,123,120,118,115,112,110,108,105,103,101,98,96,94,92,90,88,86,85,83,81,79,78,76,74,73,71,70,68,67,65,64,62,61,60,58,57,56,55,53,52,51,50,49),
        intArrayOf(107,108,102,95,86,79,72,68,65,65,66,70,76,84,94,104,113,121,129,136,141,146,149,150,149,146,140,131,118,103,88,74,62,53,45,39,34,30,27,24,22,20,19,18,18,18,18,19,20,21,23,25,27,30,33,37,40,44,49,54,59,64,70,76,82,89,96,102,109,116,124,131,138,146,153,160,166,173,180,186,192,197,202,207,211,215,218,221,223,225,226,227,228,228,227,226),
        intArrayOf(133,135,132,128,125,123,121,121,121,123,125,128,132,137,142,147,150,152,151,148,143,135,126,117,108,100,94,89,85,83,81,81,81,81,83,85,87,90,93,96,100,104,107,110,113,117,119,122,124,126,128,130,132,134,135,137,138,139,140,141,142,142,143,143,144,144,145,145,145,145,145,145,145,145,145,145,145,144,144,144,144,143,143,143,142,142,141,141,140,140,139,139,138,138,137,136)
    )
    fun data(): ByteArray = ByteArray(WIDTH * ROWS) { index ->
        rows[index / WIDTH][index % WIDTH].toByte()
    }
    fun createTexture(): Int {
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val pixels = ByteBuffer.allocateDirect(WIDTH * ROWS).put(data())
        pixels.flip()
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8,
            WIDTH, ROWS, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, pixels)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        return id[0]
    }
}
