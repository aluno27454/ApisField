package pt.uptomar.dam2026.apisfield.ui.common

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val TIME_AND_DATE = DateTimeFormatter.ofPattern("HH:mm 'de' dd/MM", Locale.ROOT)

/**
 * Hora de [instant] para mostrar ao utilizador: `10:05` se for de hoje, `10:05 de 24/11` se não for.
 *
 * As datas vêm da API em UTC; o dia e a hora são os do fuso [zone], o do telemóvel.
 */
fun timeOrDate(instant: Instant, now: Instant, zone: ZoneId): String {
    val date = instant.atZone(zone)
    val isToday = date.toLocalDate() == now.atZone(zone).toLocalDate()
    return date.format(if (isToday) TIME else TIME_AND_DATE)
}
