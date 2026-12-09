package pt.uptomar.dam2026.apisfield.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.uptomar.dam2026.apisfield.data.remote.dto.HiveHistoryDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.SensorReadingDto
import pt.uptomar.dam2026.apisfield.data.remote.toDomain

/** Testes da escala do gráfico: conversão de valores e de dias em posições entre 0 e 1. */
class ChartScaleTest {

    private val tolerancia = 0.0001f

    @Test
    fun osValoresFicamDentroDaEscalaSemTocarNasBordas() {
        val escala = ChartScale.de(listOf(30.0, 35.0, 40.0))!!

        // Entre 30 e 40, com a margem, o eixo vai de 25 a 45 em passos de 5.
        assertMarcas(listOf(25.0, 30.0, 35.0, 40.0, 45.0), escala)
        assertEquals(0.25f, escala.fracao(30.0), tolerancia)
        assertEquals(0.5f, escala.fracao(35.0), tolerancia)
        assertEquals(0.75f, escala.fracao(40.0), tolerancia)
    }

    @Test
    fun umaVariacaoPequenaNaoRepeteValoresNoEixo() {
        // Caso visto no telemóvel: com 0,1 °C de variação, o eixo mostrava "35,1 / 35,1 / 35,0".
        val escala = ChartScale.de(listOf(35.1, 35.0, 35.1, 35.0, 35.1, 35.0, 35.1), passoMinimo = 0.1)!!

        assertMarcas(listOf(34.9, 35.0, 35.1, 35.2), escala)
    }

    @Test
    fun asMarcasDoCo2SaoNumerosRedondos() {
        val escala = ChartScale.de(listOf(1377.0, 1353.0, 1379.0, 1355.0, 1381.0, 1357.0, 1383.0))!!

        assertMarcas(listOf(1350.0, 1360.0, 1370.0, 1380.0, 1390.0), escala)
    }

    @Test
    fun aEscalaVaiDaPrimeiraAUltimaMarca() {
        val escala = ChartScale.de(listOf(34.2, 34.9, 35.6), passoMinimo = 0.1)!!

        assertEquals(escala.marcas.first(), escala.min, 0.0001)
        assertEquals(escala.marcas.last(), escala.max, 0.0001)
        assertTrue(escala.fracao(34.2) > 0f && escala.fracao(35.6) < 1f)
    }

    @Test
    fun comValoresTodosIguaisALinhaFicaAMeio() {
        val escala = ChartScale.de(listOf(38.4, 38.4, 38.4), passoMinimo = 0.1)!!

        assertEquals(0.5f, escala.fracao(38.4), tolerancia) // sem dividir por zero
        assertMarcas(listOf(38.3, 38.4, 38.5), escala)
    }

    @Test
    fun osDiasSemDadosNaoContamParaAEscala() {
        assertEquals(ChartScale.de(listOf(30.0, 40.0)), ChartScale.de(listOf(null, 30.0, null, 40.0)))
    }

    @Test
    fun semNenhumValorNaoHaEscala() {
        assertNull(ChartScale.de(emptyList()))
        assertNull(ChartScale.de(listOf(null, null)))
    }

    @Test
    fun seAApiEnviarTudoAZeroNaoHaEscala() {
        // No contrato, 0 quer dizer "sem dados"; o mapeador converte-o em null.
        val zeros = List(7) { SensorReadingDto("Seg", "2026-11-23", 0.0) }
        val historico = HiveHistoryDto(zeros, zeros, emptyList()).toDomain()

        assertNull(ChartScale.de(historico.temperature.map { it.value }))
    }

    @Test
    fun umZeroNoMeioNaoPuxaAEscalaParaBaixo() {
        val dias = listOf(34.0, 0.0, 36.0).map { SensorReadingDto("Seg", "2026-11-23", it) }
        val escala = ChartScale.de(HiveHistoryDto(dias, dias, dias).toDomain().weight.map { it.value })

        assertNotNull(escala)
        assertTrue(escala!!.min >= 33) // com o zero, a escala começaria em 0
    }

    @Test
    fun osDiasFicamEspalhadosPorIgual() {
        assertEquals(0f, ChartScale.posicaoDia(0, 7), tolerancia)
        assertEquals(0.5f, ChartScale.posicaoDia(3, 7), tolerancia)
        assertEquals(1f, ChartScale.posicaoDia(6, 7), tolerancia)
    }

    @Test
    fun umSoDiaFicaAMeio() {
        assertEquals(0.5f, ChartScale.posicaoDia(0, 1), tolerancia)
    }

    /** Compara as marcas do eixo com tolerância: 0,1 + 0,2 não dá exatamente 0,3 em `Double`. */
    private fun assertMarcas(esperadas: List<Double>, escala: ChartScale) {
        assertEquals(esperadas.size, escala.marcas.size)
        esperadas.zip(escala.marcas).forEach { (esperada, marca) -> assertEquals(esperada, marca, 0.0001) }
    }
}
