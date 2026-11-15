package com.eterno.visualizer

import com.eterno.visualizer.render.AveeVizCircleGeometry

import android.opengl.GLES30
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI

class AveeVizLicensedAlgorithmsTest {
    @Test fun aveeCircleUsesSmallestMeasuredDimensionNotMagicRadius() {
        // Portrait preview: old shader's radius=.242 *height made circles
        // about 2.3x too large. Avee's SegmentPathCircle takes min dimension.
        val px=AveeVizCircleGeometry.radiusPixels(
            400,700,.37f,.37f,1f)
        assertEquals(74f,px,.001f)
        assertEquals(74f/700f,AveeVizCircleGeometry.normalizedRadius(
            400,700,.37f,.37f,1f),.0001f)
        assertEquals(199.8f,AveeVizCircleGeometry.radiusPixels(
            1080,1920,.37f,.37f,1f),.001f)
        assertEquals(18,AveeVizCircleGeometry.preferredCount(
            400,700,.10f,.10f))
    }

    @Test fun circlePathPointUsesAveeAngleDirection() {
        val start=AveeVizCircleGeometry.angularPoint(0,4)
        assertEquals(0f,start[0],.0001f)
        assertEquals(-1f,start[1],.0001f)
        val right=AveeVizCircleGeometry.angularPoint(1,4)
        assertEquals(1f,right[0],.0001f)
        assertEquals(0f,right[1],.0001f)
    }

    @Test fun premultipliedAdaptationMatchesAveeAlphaBlendFactors() {
        // RenderState.java of the Apache-licensed AveeOpenPlayer 1.0.34
        // used SRC_ALPHA,ONE_MINUS_SRC_ALPHA on straight-alpha output.
        // For already premultiplied RGB this maps to ONE,ONE_MINUS_SRC_ALPHA,
        // but alpha remains SRC_ALPHA as it was in Avee's blend call.
        // With the switch off this is exactly Avee's call; on (default) the alpha
        // channel stores real coverage so nested compositions do not darken.
        AveeVizBlendModes.alphaFix=false
        val alpha=AveeVizBlendModes.factors("Alpha")
        assertEquals(GLES30.GL_ONE,alpha.colorSrc)
        assertEquals(GLES30.GL_ONE_MINUS_SRC_ALPHA,alpha.colorDst)
        assertEquals(GLES30.GL_SRC_ALPHA,alpha.alphaSrc)
        assertEquals(GLES30.GL_ONE_MINUS_SRC_ALPHA,alpha.alphaDst)
        AveeVizBlendModes.alphaFix=true
        val fixed=AveeVizBlendModes.factors("Alpha")
        assertEquals(GLES30.GL_ONE,fixed.alphaSrc)
        assertEquals(GLES30.GL_ONE_MINUS_SRC_ALPHA,fixed.alphaDst)
        val pre=AveeVizBlendModes.factors("PreMulAlpha")
        assertEquals(GLES30.GL_ONE,pre.alphaSrc)
        assertEquals(GLES30.GL_ONE_MINUS_SRC_ALPHA,pre.alphaDst)
        val over=AveeVizBlendModes.factors("Over")
        assertEquals(GLES30.GL_ZERO,over.colorDst)
        assertEquals(GLES30.GL_ZERO,over.alphaDst)
        val screen=AveeVizBlendModes.factors("Screen")
        assertEquals(GLES30.GL_ONE_MINUS_SRC_COLOR,screen.colorDst)
        val add=AveeVizBlendModes.factors("Add")
        assertEquals(GLES30.GL_ONE,add.colorDst)
    }

    @Test fun algebraicAlphaOutputFromAveeIsDifferentFromPreMulAlpha() {
        val sourceAlpha=.4f
        val targetAlpha=.3f
        // SRC_ALPHA blend for straight source, not GL_ONE alpha.
        val aveeAlpha=sourceAlpha*sourceAlpha +
            targetAlpha*(1f-sourceAlpha)
        val preMulAlpha=sourceAlpha +
            targetAlpha*(1f-sourceAlpha)
        assertEquals(.34f,aveeAlpha,.0001f)
        assertEquals(.58f,preMulAlpha,.0001f)
    }

    @Test fun nineTapGaussianPortPreservesPremultipliedRGBAAndNotOnlyRgb(){
        fun file(path:String):String {
            val first=java.io.File("src/main/java/com/eterno/visualizer/$path")
            val root=if(first.isFile)first
                else java.io.File("app/src/main/java/com/eterno/visualizer/$path")
            return root.readText()
        }
        val gaussian=file("AveeGlesGaussianPass.kt")
        assertTrue(gaussian.contains("GPUImageGaussianBlurFilter.java"))
        assertTrue(gaussian.contains("vec4 sum=vec4(0.)"))
        assertTrue(gaussian.contains("sum+=texture"))
        assertTrue(gaussian.contains(".18"))
        assertTrue(gaussian.contains("glFramebufferTexture2D"))
        assertTrue(gaussian.contains("glBindFramebuffer(GLES30.GL_FRAMEBUFFER,stateFb[0])"))
        val effects=file("AveeGlesEffectPass.kt")
        assertTrue(effects.contains("gaussian.blur(input,width,height"))
        assertTrue(effects.contains("uGaussian"))
        assertTrue(effects.contains("uHasGaussian"))
    }

    @Test fun legalAndPerformanceGuardsAreExplicitInSource(){
        fun rootFile(name:String):String {
            val first=java.io.File("../$name")
            return if(first.isFile)first.readText() else
                java.io.File(name).readText()
        }
        val notices=rootFile("THIRD_PARTY_NOTICES.md")
        val license=rootFile("licenses/APACHE-2.0.txt")
        assertTrue(notices.contains("Avee Open Player"))
        assertTrue(notices.contains("GPUImage for Android"))
        assertTrue(license.contains("Apache License"))
        assertTrue(license.contains("Version 2.0"))
        assertTrue(license.length>10000)
    }
}
