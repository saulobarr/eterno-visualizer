package com.eterno.visualizer

/** Transition identities are stored by stable enum name in schema v3 projects. */
enum class StudioTransitionKind(val label: String) {
    GLITCH("Glitch / fatiamento"),
    ZOOM_BLUR("Zoom blur"),
    TWIRL("Espiral"),
    LIQUIFY("Derretimento"),
    PIXELATE("Pixelização"),
    MASK_WIPE("Wipe com máscara"),
    NOISE_DISSOLVE("Dissolver por ruído"),
    PARTICLE_REFORM("Partículas reagrupadas"),
    MIRROR("Espelhamento"),
    KALEIDOSCOPE("Caleidoscópio"),
    RIPPLE("Onda circular"),
    FLIP_3D("Virar 3D"),
    LUMA_WIPE("Luma wipe"),
    LIGHT_LEAK("Vazamento de luz"),
    RGB_DISTORT("Distorção RGB")
}
