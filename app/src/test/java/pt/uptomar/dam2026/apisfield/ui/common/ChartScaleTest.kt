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

    private val delta = 0.0001f

    @Test
    fun valuesStayInsideTheScaleWithoutTouchingTheEdges() {
        val scale = ChartScale.of(listOf(30.0, 35.0, 40.0))!!

        // Entre 30 e 40, com a margem, o eixo vai de 25 a 45 em passos de 5.
        assertTicks(listOf(25.0, 30.0, 35.0, 40.0, 45.0), scale)
        assertEquals(0.25f, scale.fraction(30.0), delta)
        assertEquals(0.5f, scale.fraction(35.0), delta)
        assertEquals(0.75f, scale.fraction(40.0), delta)
    }

    @Test
    fun smallVariationDoesNotRepeatAxisValues() {
        // Caso visto no telemóvel: com 0,1 °C de variação, o eixo mostrava "35,1 / 35,1 / 35,0".
        val scale = ChartScale.of(listOf(35.1, 35.0, 35.1, 35.0, 35.1, 35.0, 35.1), minStep = 0.1)!!

        assertTicks(listOf(34.9, 35.0, 35.1, 35.2), scale)
    }

    @Test
    fun co2TicksAreRoundNumbers() {
        val scale = ChartScale.of(listOf(1377.0, 1353.0, 1379.0, 1355.0, 1381.0, 1357.0, 1383.0))!!

        assertTicks(listOf(1350.0, 1360.0, 1370.0, 1380.0, 1390.0), scale)
    }

    @Test
    fun scaleGoesFromFirstToLastTick() {
        val scale = ChartScale.of(listOf(34.2, 34.9, 35.6), minStep = 0.1)!!

        assertEquals(scale.ticks.first(), scale.min, 0.0001)
        assertEquals(scale.ticks.last(), scale.max, 0.0001)
        assertTrue(scale.fraction(34.2) > 0f && scale.fraction(35.6) < 1f)
    }

    @Test
    fun equalValuesPutTheLineInTheMiddle() {
        val scale = ChartScale.of(listOf(38.4, 38.4, 38.4), minStep = 0.1)!!

        assertEquals(0.5f, scale.fraction(38.4), delta) // sem dividir por zero
        assertTicks(listOf(38.3, 38.4, 38.5), scale)
    }

    @Test
    fun daysWithoutDataDoNotCountForTheScale() {
        assertEquals(ChartScale.of(listOf(30.0, 40.0)), ChartScale.of(listOf(null, 30.0, null, 40.0)))
    }

    @Test
    fun noValuesMeansNoScale() {
        assertNull(ChartScale.of(emptyList()))
        assertNull(ChartScale.of(listOf(null, null)))
    }

    @Test
    fun noScaleWhenTheApiSendsOnlyZeros() {
        // No contrato, 0 quer dizer "sem dados"; o mapeador converte-o em null.
        val zeros = List(7) { SensorReadingDto("Seg", "2026-11-23", 0.0) }
        val history = HiveHistoryDto(zeros, zeros, emptyList()).toDomain()

        assertNull(ChartScale.of(history.temperature.map { it.value }))
    }

    @Test
    fun zeroInTheMiddleDoesNotPullTheScaleDown() {
        val days = listOf(34.0, 0.0, 36.0).map { SensorReadingDto("Seg", "2026-11-23", it) }
        val scale = ChartScale.of(HiveHistoryDto(days, days, days).toDomain().weight.map { it.value })

        assertNotNull(scale)
        assertTrue(scale!!.min >= 33) // com o zero, a escala começaria em 0
    }

    @Test
    fun daysAreEvenlySpread() {
        assertEquals(0f, ChartScale.dayPosition(0, 7), delta)
        assertEquals(0.5f, ChartScale.dayPosition(3, 7), delta)
        assertEquals(1f, ChartScale.dayPosition(6, 7), delta)
    }

    @Test
    fun singleDayIsInTheMiddle() {
        assertEquals(0.5f, ChartScale.dayPosition(0, 1), delta)
    }

    /** Compara as marcas do eixo com tolerância: 0,1 + 0,2 não dá exatamente 0,3 em `Double`. */
    private fun assertTicks(expectedTicks: List<Double>, scale: ChartScale) {
        assertEquals(expectedTicks.size, scale.ticks.size)
        expectedTicks.zip(scale.ticks).forEach { (expected, tick) -> assertEquals(expected, tick, 0.0001) }
    }
}
