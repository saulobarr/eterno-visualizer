package com.eterno.visualizer

/**
 * Dimensions must be representable by the output codec and GPU. We never
 * silently transform the user's 1889x688 request into another file size.
 */
internal object EternoCustomDimensions {
    const val MIN_SIDE = 64
    const val MAX_SIDE = 8192
    const val MAX_PIXELS = 35_000_000L

    fun problem(width: Int?, height: Int?): String? {
        if (width == null || height == null) return "Informe largura e altura."
        if (width !in MIN_SIDE..MAX_SIDE || height !in MIN_SIDE..MAX_SIDE)
            return "Cada lado precisa ter entre $MIN_SIDE e $MAX_SIDE pixels."
        if (width.toLong() * height > MAX_PIXELS)
            return "A imagem excede o limite de ${MAX_PIXELS / 1_000_000L} MP desta versão."
        if (width % 2 != 0 || height % 2 != 0) {
            val w = if (width % 2 == 0) width else width + 1
            val h = if (height % 2 == 0) height else height + 1
            return "A codificação de vídeo 4:2:0 normalmente exige lados pares. " +
                "Experimente ${w} × ${h} pixels."
        }
        return null
    }

    fun nominalSize(size: ExportSize, custom: Boolean, width: Int?, height: Int?): Pair<Int,Int>? =
        if (!custom) size.width to size.height else if (problem(width,height) == null)
            width!! to height!! else null
}
