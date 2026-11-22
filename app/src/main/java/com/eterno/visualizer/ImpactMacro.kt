package com.eterno.visualizer

/**
 * E2 (doc do cofundador): macro "Intensidade dos impactos" do modo Simples.
 *
 * Um único controle move os quatro efeitos de impacto do kick juntos. Ele escreve
 * o valor nos próprios controles (não é um multiplicador escondido), então o que o
 * criador vê no modo Avançado é exatamente o que o renderer usa — nada de número
 * mágico por cima. Flash e quadro de impacto ficam de fora: o flash tem limite de
 * conforto e aviso de fotossensibilidade, e o quadro de impacto tem escala própria.
 */
internal object ImpactMacro {
    /** Os efeitos que o macro move, na ordem em que aparecem na pilha. */
    val MOVED = listOf(
        StackEffect.SHAKE,
        StackEffect.ZOOM,
        StackEffect.SPLIT,
        StackEffect.MOTION_BLUR
    )

    /** O valor mostrado no controle: o valor comum quando os quatro são iguais, senão a média. */
    fun level(stack: EffectStack): Float =
        MOVED.map { stack.level(it) }.average().toFloat().coerceIn(0f, EffectStack.MAX_LEVEL)

    /** True quando os quatro estão no mesmo valor (o controle representa todos). */
    fun isUniform(stack: EffectStack): Boolean {
        val first = stack.level(MOVED.first())
        return MOVED.all { kotlin.math.abs(stack.level(it) - first) <= 1e-3f }
    }

    /** Grava [level] nos quatro efeitos; liga/desliga, solo e os outros efeitos ficam intactos. */
    fun apply(stack: EffectStack, level: Float): EffectStack {
        val v = level.coerceIn(0f, EffectStack.MAX_LEVEL)
        return MOVED.fold(stack) { acc, effect -> acc.withLevel(effect, v) }
    }
}
