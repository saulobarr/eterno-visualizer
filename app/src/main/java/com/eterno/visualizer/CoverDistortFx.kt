package com.eterno.visualizer

/** 1.38.0: mirror the background (photo or the creator's media) around the frame centre. */
enum class CoverMirror(val label: String, val subtitle: String, val shaderValue: Float) {
    OFF("Desligado", "O fundo como ele é", 0f),
    SIDES("Lados", "A metade esquerda se repete invertida na direita", 1f),
    TOP("Cima e baixo", "A metade de cima se repete invertida embaixo", 2f),
    QUAD("4 cantos", "Um canto se repete nos quatro, como um caleidoscópio simples", 3f),
}

/** 1.38.0 background distortions (each 0..1, 0 = off). [kick] makes every distortion grow on the kick. */
data class CoverDistortFx(
    val ripple: Float = 0f,
    val kaleido: Float = 0f,
    val lens: Float = 0f,
    val slices: Float = 0f,
    val mirror: CoverMirror = CoverMirror.OFF,
    val kick: Float = 0f,
) {
    fun sanitized() = copy(ripple = ripple.unit01(), kaleido = kaleido.unit01(), lens = lens.unit01(),
        slices = slices.unit01(), kick = kick.unit01())

    private fun Float.unit01() = if (isFinite()) coerceIn(0f, 1f) else 0f
}
