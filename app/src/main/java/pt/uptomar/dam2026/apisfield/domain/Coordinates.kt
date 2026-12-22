package pt.uptomar.dam2026.apisfield.domain

import java.util.Locale

/** Conversão entre as coordenadas escritas num campo de texto e os graus decimais. */
object Coordinates {

    /** Sinal opcional, dígitos e, se houver, uma vírgula ou um ponto seguidos de mais dígitos. */
    private val FORMAT = Regex("^-?\\d+([.,]\\d+)?$")

    /**
     * Lê "39,6036" ou "39.6036" (o teclado português pode só ter a vírgula). Devolve `null` se o
     * texto não for um número nesse formato; recusa também "NaN", "Infinity" e a notação "1e2",
     * que o `toDouble()` aceitaria.
     */
    fun parse(text: String): Double? {
        val value = text.trim()
        if (!FORMAT.matches(value)) return null
        return value.replace(',', '.').toDouble()
    }

    /**
     * Escreve com ponto e 6 casas decimais (cerca de 10 cm), sempre igual seja qual for a língua
     * do telemóvel: mais casas do que isto o GPS não sabe.
     */
    fun format(degrees: Double): String = String.format(Locale.ROOT, "%.6f", degrees)
}
