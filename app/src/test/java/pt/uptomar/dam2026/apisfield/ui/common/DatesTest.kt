package pt.uptomar.dam2026.apisfield.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** Testes do texto da hora de uma leitura. Lisboa está em UTC no inverno e em UTC+1 no verão. */
class DatesTest {

    private val lisbon = ZoneId.of("Europe/Lisbon")

    private fun time(date: String, now: String) = timeOrDate(Instant.parse(date), Instant.parse(now), lisbon)

    @Test
    fun fullDateHasTheYearAndLocalTime() =
        assertEquals("01/07/2026, 00:30", dateAndTime(Instant.parse("2026-06-30T23:30:00Z"), lisbon))

    @Test
    fun sameDayShowsOnlyTheTime() {
        assertEquals("10:05", time("2026-11-25T10:05:40Z", "2026-11-25T18:00:00Z"))
    }

    @Test
    fun anotherDayAlsoShowsTheDate() {
        assertEquals("23:50 de 24/11", time("2026-11-24T23:50:00Z", "2026-11-25T00:10:00Z"))
    }

    @Test
    fun usesLocalTimeAndNotUtc() {
        assertEquals("11:05", time("2026-07-10T10:05:00Z", "2026-07-10T18:00:00Z"))
        // 23:30 UTC já é dia 11 em Lisboa, o mesmo dia de "agora".
        assertEquals("00:30", time("2026-07-10T23:30:00Z", "2026-07-11T08:00:00Z"))
    }

    @Test
    fun dayAndTimeApartAreAlsoLocal() {
        // 23:30 UTC de 10 de julho é 00:30 de 11 de julho em Lisboa.
        val instant = Instant.parse("2026-07-10T23:30:00Z")
        assertEquals("11/07/2026", dateOnly(instant, lisbon))
        assertEquals("00:30", timeOnly(instant, lisbon))
    }
}
