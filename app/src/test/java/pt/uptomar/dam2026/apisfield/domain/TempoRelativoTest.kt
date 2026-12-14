package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Testes do tempo relativo dos alertas ("há 5 min"), sobretudo dos limites entre unidades. */
class TempoRelativoTest {

    private val agora = Instant.parse("2026-12-14T12:00:00Z")

    private fun ha(duracao: Duration) = TempoRelativo.entre(agora - duracao, agora)

    @Test
    fun menosDeUmMinutoEAgora() {
        assertEquals(TempoRelativo.Agora, ha(Duration.ZERO))
        assertEquals(TempoRelativo.Agora, ha(Duration.ofSeconds(59)))
    }

    @Test
    fun umInstanteNoFuturoTambemEAgora() {
        // O relógio do telemóvel pode estar uns segundos atrás do da API.
        assertEquals(TempoRelativo.Agora, ha(Duration.ofSeconds(-30)))
    }

    @Test
    fun minutosAteUmaHora() {
        assertEquals(TempoRelativo.Minutos(1), ha(Duration.ofMinutes(1)))
        assertEquals(TempoRelativo.Minutos(59), ha(Duration.ofMinutes(59).plusSeconds(59)))
    }

    @Test
    fun horasAteUmDia() {
        assertEquals(TempoRelativo.Horas(1), ha(Duration.ofHours(1)))
        assertEquals(TempoRelativo.Horas(23), ha(Duration.ofHours(23).plusMinutes(59)))
    }

    @Test
    fun diasDepoisDisso() {
        assertEquals(TempoRelativo.Dias(1), ha(Duration.ofDays(1)))
        assertEquals(TempoRelativo.Dias(12), ha(Duration.ofDays(12).plusHours(5)))
    }
}
