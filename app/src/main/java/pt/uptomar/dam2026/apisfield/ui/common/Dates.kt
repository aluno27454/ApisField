package pt.uptomar.dam2026.apisfield.ui.common

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val DATE_AND_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm", Locale.ROOT)
private val TIME_AND_DATE = DateTimeFormatter.ofPattern("HH:mm 'de' dd/MM", Locale.ROOT)
private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT)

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

/** Data completa de [instant], no fuso [zone]: `24/11/2026, 10:05`. Para o histórico, que pode ter vários anos. */
fun dateAndTime(instant: Instant, zone: ZoneId): String = instant.atZone(zone).format(DATE_AND_TIME)

/** Só o dia de [instant], no fuso [zone]: `24/11/2026`. */
fun dateOnly(instant: Instant, zone: ZoneId): String = instant.atZone(zone).format(DATE)

/** Só a hora de [instant], no fuso [zone]: `10:05`. */
fun timeOnly(instant: Instant, zone: ZoneId): String = instant.atZone(zone).format(TIME)
