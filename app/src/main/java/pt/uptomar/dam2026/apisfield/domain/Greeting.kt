package pt.uptomar.dam2026.apisfield.domain

/** Saudação do painel, conforme a hora do dia. */
enum class Greeting {
    GOOD_MORNING, GOOD_AFTERNOON, GOOD_EVENING;

    companion object {
        /** Saudação para uma [hour] entre 0 e 23. */
        fun forHour(hour: Int): Greeting = when (hour) {
            in 6..12 -> GOOD_MORNING
            in 13..19 -> GOOD_AFTERNOON
            else -> GOOD_EVENING
        }
    }
}

/** Primeiro nome de um nome completo, para a saudação não ficar comprida. */
fun firstName(name: String): String = name.trim().substringBefore(' ')
