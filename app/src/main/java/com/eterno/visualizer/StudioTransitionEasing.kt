package com.eterno.visualizer

/** Easing curves evaluated by canonical music time, independent of render order. */
enum class StudioTransitionEasing(val label:String) {
    LINEAR("Linear"), SMOOTH("Suave"), EASE_IN("Acelerar"),
    EASE_OUT("Desacelerar"), CUBIC("Cúbica");

    fun sample(t:Float):Float {
        val x=t.coerceIn(0f,1f)
        return when(this) {
            LINEAR -> x
            SMOOTH -> x*x*(3f-2f*x)
            EASE_IN -> x*x
            EASE_OUT -> 1f-(1f-x)*(1f-x)
            CUBIC -> if (x<.5f) 4f*x*x*x else 1f-4f*(1f-x)*(1f-x)*(1f-x)
        }
    }
}
