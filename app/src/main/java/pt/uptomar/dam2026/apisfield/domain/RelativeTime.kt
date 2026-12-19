package pt.uptomar.dam2026.apisfield.domain

import java.time.Duration
import java.time.Instant

/**
 * Há quanto tempo aconteceu alguma coisa, para mostrar "há 5 min" nos alertas.
 *
 * Só escolhe a unidade e arredonda para baixo; o texto de cada caso fica nos recursos da app,
 * com os plurais do português.
 */
sealed interface RelativeTime {
    /** Há menos de um minuto. */
    data object Now : RelativeTime
    data class Minutes(val minutes: Int) : RelativeTime
    data class Hours(val hours: Int) : RelativeTime
    data class Days(val days: Int) : RelativeTime

    companion object {
        /**
         * Tempo entre [instant] e [now]. Um [instant] no futuro conta como agora: o relógio do
         * telemóvel pode estar uns segundos atrás do da API.
         */
        fun between(instant: Instant, now: Instant): RelativeTime {
            val elapsed = Duration.between(instant, now)
            return when {
                elapsed.toMinutes() < 1 -> Now
                elapsed.toHours() < 1 -> Minutes(elapsed.toMinutes().toInt())
                elapsed.toDays() < 1 -> Hours(elapsed.toHours().toInt())
                else -> Days(elapsed.toDays().toInt())
            }
        }
    }
}
