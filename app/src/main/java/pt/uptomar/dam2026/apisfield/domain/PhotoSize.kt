package pt.uptomar.dam2026.apisfield.domain

import kotlin.math.roundToInt

/** Regras das fotografias de uma visita, iguais às da API (docs/CONTRATO.md do repositório ApisField-API). */
object PhotoLimits {
    /** Fotografias por visita, no máximo. */
    const val MAX_PER_VISIT = 5

    /** Tamanho máximo de cada JPEG: 2 MB. */
    const val MAX_BYTES = 2 * 1024 * 1024

    /** Lado maior, em píxeis, com que se guarda uma fotografia: chega para ver os alvéolos de um quadro. */
    const val MAX_SIDE = 1920
}

/**
 * Medidas de uma imagem de [width] por [height] reduzida para o lado maior caber em [maxSide], sem a
 * deformar. Uma imagem que já caiba fica como está.
 */
fun fitWithin(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    val scale = maxSide.toDouble() / maxOf(width, height)
    if (scale >= 1) return width to height
    // Numa imagem muito comprida, o lado menor podia dar 0.
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}
