/*
 * Blend modes reference:
 * Copyright 2019 Avee Player
 * https://github.com/jhedev96/AveeOpenPlayer/blob/master/app/src/main/java/
 * com/aveeopen/comp/Visualizer/Graphic/RenderState.java
 * Licensed under the Apache License, Version 2.0:
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Adapted for Eterno: the source's Alpha path renders straight-alpha pixels
 * with SRC_ALPHA, ONE_MINUS_SRC_ALPHA. Eterno's image/effect fragment output
 * is already premultiplied RGB, so the equivalent RGB source factor is ONE.
 * The destination alpha factor is retained from Avee's actual blend state.
 */
package com.eterno.visualizer

import android.opengl.GLES30

internal data class AveeBlendFactors(
    val colorSrc:Int, val colorDst:Int, val alphaSrc:Int, val alphaDst:Int
)

internal object AveeVizBlendModes {
    /**
     * Founder decision 15/11: fix behind a switch. With SRC_ALPHA on the alpha
     * channel an empty target stores a*a, and every nested composition squares it
     * again (0.80 -> 0.64 -> 0.41). ONE stores the real coverage.
     */
    @Volatile var alphaFix:Boolean = true

    fun factors(mode:String):AveeBlendFactors = when(mode){
        // Avee's Alpha uses straight RGB with SRC_ALPHA, but our GLSL has
        // already performed this multiplication. RGB uses ONE instead.
        "Alpha" -> AveeBlendFactors(
            GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA,
            if(alphaFix) GLES30.GL_ONE else GLES30.GL_SRC_ALPHA,GLES30.GL_ONE_MINUS_SRC_ALPHA)
        "PreMulAlpha" -> AveeBlendFactors(
            GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA,
            GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA)
        "Screen" -> AveeBlendFactors(
            GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_COLOR,
            GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA)
        "Add" -> AveeBlendFactors(
            GLES30.GL_ONE,GLES30.GL_ONE,GLES30.GL_ONE,GLES30.GL_ONE)
        // AddAlpha is present in newer .viz schemas, not the older OSS
        // RenderState; approximate its expected source-alpha-weighted add.
        "AddAlpha" -> AveeBlendFactors(
            GLES30.GL_ONE,GLES30.GL_ONE,
            GLES30.GL_SRC_ALPHA,GLES30.GL_ONE)
        "Over" -> AveeBlendFactors(
            GLES30.GL_ONE,GLES30.GL_ZERO,GLES30.GL_ONE,GLES30.GL_ZERO)
        else -> factors("Alpha")
    }
    fun apply(mode:String) {
        val f=factors(mode)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(
            f.colorSrc,f.colorDst,f.alphaSrc,f.alphaDst)
    }
}
