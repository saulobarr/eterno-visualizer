/*
 * Circle geometry algorithm adapted from:
 * Copyright 2019 Avee Player
 * https://github.com/jhedev96/AveeOpenPlayer/blob/master/app/src/main/java/
 * com/aveeopen/comp/Visualizer/Elements/Segment/SegmentPathCircle.java
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Ported to Kotlin, using Eterno's normalized OpenGL coordinate system.
 */
package com.eterno.visualizer.render

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt

internal object AveeVizCircleGeometry {
    /**
     * Avee's SegmentPathCircle chooses the *minimum* dimension of the
     * measured rectangle. 5.6.0 used a .242f magic number independent of
     * viewport aspect ratio, making circles too large on portrait previews.
     */
    fun radiusPixels(
        screenWidth:Int,screenHeight:Int,scaleX:Float,scaleY:Float,
        pathRadius:Float
    ):Float{
        if(screenWidth<=0 || screenHeight<=0)return 0f
        val measuredWidth=screenWidth*scaleX.coerceAtLeast(0f)
        val measuredHeight=screenHeight*scaleY.coerceAtLeast(0f)
        return .5f*min(measuredWidth,measuredHeight)*
            pathRadius.coerceIn(.01f,5f)
    }
    fun normalizedRadius(
        screenWidth:Int,screenHeight:Int,scaleX:Float,scaleY:Float,
        pathRadius:Float
    ):Float = radiusPixels(
        screenWidth,screenHeight,scaleX,scaleY,pathRadius
    )/screenHeight.coerceAtLeast(1)

    fun angularPoint(index:Int,count:Int):FloatArray{
        val angle=(2.0*PI*(index.toDouble()/count.coerceAtLeast(1)))
        return floatArrayOf(
            kotlin.math.sin(angle).toFloat(),
            -kotlin.math.cos(angle).toFloat()
        )
    }
    fun preferredCount(
        screenWidth:Int,screenHeight:Int,scaleX:Float,scaleY:Float
    ):Int {
        val radius=radiusPixels(screenWidth,screenHeight,scaleX,scaleY,1f)
        return (2.0*PI*radius/18.0).roundToInt().coerceAtLeast(18)
    }
    fun normalizedMinBarHeight(
        screenWidth:Int,screenHeight:Int,minimumScale:Float
    ):Float =
        (minimumScale*min(screenWidth,screenHeight).coerceAtLeast(1))/
        screenHeight.coerceAtLeast(1)
}
