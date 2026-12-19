package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Testes do tempo relativo dos alertas ("há 5 min"), sobretudo dos limites entre unidades. */
class RelativeTimeTest {

    private val now = Instant.parse("2026-12-14T12:00:00Z")

    private fun ago(duration: Duration) = RelativeTime.between(now - duration, now)

    @Test
    fun lessThanAMinuteIsNow() {
        assertEquals(RelativeTime.Now, ago(Duration.ZERO))
        assertEquals(RelativeTime.Now, ago(Duration.ofSeconds(59)))
    }

    @Test
    fun futureInstantIsAlsoNow() {
        // O relógio do telemóvel pode estar uns segundos atrás do da API.
        assertEquals(RelativeTime.Now, ago(Duration.ofSeconds(-30)))
    }

    @Test
    fun minutesUpToOneHour() {
        assertEquals(RelativeTime.Minutes(1), ago(Duration.ofMinutes(1)))
        assertEquals(RelativeTime.Minutes(59), ago(Duration.ofMinutes(59).plusSeconds(59)))
    }

    @Test
    fun hoursUpToOneDay() {
        assertEquals(RelativeTime.Hours(1), ago(Duration.ofHours(1)))
        assertEquals(RelativeTime.Hours(23), ago(Duration.ofHours(23).plusMinutes(59)))
    }

    @Test
    fun daysAfterThat() {
        assertEquals(RelativeTime.Days(1), ago(Duration.ofDays(1)))
        assertEquals(RelativeTime.Days(12), ago(Duration.ofDays(12).plusHours(5)))
    }
}
