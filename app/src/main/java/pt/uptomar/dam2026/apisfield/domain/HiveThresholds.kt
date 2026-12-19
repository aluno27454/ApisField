package pt.uptomar.dam2026.apisfield.domain

/**
 * Limiares a partir dos quais uma leitura está fora do normal.
 *
 * São os mesmos com que a API calcula o estado da colmeia (docs/CONTRATO.md da API). Aqui servem
 * para assinalar o sensor que causou o estado. O valor igual ao limite ainda é normal.
 */
object HiveThresholds {
    const val TEMPERATURE_MAX = 37
    const val CO2_MAX = 3500
    const val BATTERY_MIN = 20
    const val SIGNAL_MIN = 30

    /** Temperatura interior, em °C. Acima do limite há risco de sobreaquecimento da criação. */
    fun isTemperatureHigh(celsius: Double) = celsius > TEMPERATURE_MAX

    /** CO₂, em ppm (só no modelo Pro). */
    fun isCo2High(ppm: Double) = ppm > CO2_MAX

    /** Bateria, em %. */
    fun isBatteryLow(percentage: Int) = percentage < BATTERY_MIN

    /** Sinal de comunicação, em %. */
    fun isSignalWeak(percentage: Int) = percentage < SIGNAL_MIN
}
