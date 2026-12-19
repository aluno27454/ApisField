package pt.uptomar.dam2026.apisfield.domain

import java.time.Duration
import java.time.Instant

/**
 * Há quanto tempo aconteceu alguma coisa, para mostrar "há 5 min" nos alertas.
 *
 * Só escolhe a unidade e arredonda para baixo; o texto de cada caso fica nos recursos da app,
 * com os plurais do português.
 */
sealed interface TempoRelativo {
    /** Há menos de um minuto. */
    data object Agora : TempoRelativo
    data class Minutos(val minutos: Int) : TempoRelativo
    data class Horas(val horas: Int) : TempoRelativo
    data class Dias(val dias: Int) : TempoRelativo

    companion object {
        /**
         * Tempo entre [instante] e [agora]. Um [instante] no futuro conta como agora: o relógio do
         * telemóvel pode estar uns segundos atrás do da API.
         */
        fun entre(instante: Instant, agora: Instant): TempoRelativo {
            val passou = Duration.between(instante, agora)
            return when {
                passou.toMinutes() < 1 -> Agora
                passou.toHours() < 1 -> Minutos(passou.toMinutes().toInt())
                passou.toDays() < 1 -> Horas(passou.toHours().toInt())
                else -> Dias(passou.toDays().toInt())
            }
        }
    }
}
