package pt.uptomar.dam2026.apisfield.ui.common

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Escala vertical de um gráfico: converte um valor (ex.: 34,8 °C) numa fração da altura.
 *
 * Não conhece píxeis nem o Canvas, por isso pode ser testada sem Android; é a [LineChartView]
 * que multiplica a fração pela altura disponível.
 *
 * @property ticks valores das linhas horizontais do eixo, de baixo para cima. São números
 * "redondos" (múltiplos de 1, 2 ou 5 × 10ⁿ), e a escala vai da primeira à última.
 */
data class ChartScale(val ticks: List<Double>) {

    /** Valor no fundo do gráfico. */
    val min: Double get() = ticks.first()

    /** Valor no topo do gráfico. */
    val max: Double get() = ticks.last()

    /** Posição de [value] na altura do gráfico: 0 é o fundo e 1 é o topo. */
    fun fraction(value: Double): Float = ((value - min) / (max - min)).toFloat()

    companion object {
        /** Margem acima do máximo e abaixo do mínimo, em fração da amplitude. */
        private const val MARGIN = 0.1

        /** Número de intervalos pretendido entre as marcas; o arredondamento pode dar mais um ou dois. */
        private const val INTERVALS = 4

        /** Folga para os erros de arredondamento dos `Double` (ex.: 35,0 / 0,1 = 349,99999...). */
        private const val TOLERANCE = 1e-9

        /**
         * Escala para [values], ignorando os dias sem dados (null).
         *
         * A escala não começa em zero: entre 34 e 36 °C a variação é que interessa, e a partir
         * do zero a linha pareceria plana.
         *
         * @param minStep a menor distância entre marcas. Deve corresponder às casas decimais
         * mostradas (0,1 para uma casa): com um passo menor, duas marcas arredondadas dariam o
         * mesmo texto (ex.: "35,1" duas vezes).
         * @return null se não houver nenhum valor para desenhar.
         */
        fun of(values: List<Double?>, minStep: Double = 1.0): ChartScale? {
            val withData = values.filterNotNull()
            if (withData.isEmpty()) return null

            val min = withData.min()
            val max = withData.max()

            // Com os valores todos iguais não há amplitude: uma marca para cada lado e a linha fica a meio.
            if (max == min) return ChartScale(listOf(min - minStep, min, min + minStep))

            val margin = (max - min) * MARGIN
            val step = maxOf(roundStep((max - min + 2 * margin) / INTERVALS), minStep)

            // As marcas são múltiplos inteiros do passo, para não acumularem erros de arredondamento.
            val first = floor((min - margin) / step + TOLERANCE).toLong()
            val last = ceil((max + margin) / step - TOLERANCE).toLong()
            return ChartScale((first..last).map { it * step })
        }

        /** O menor valor 1, 2 ou 5 × 10ⁿ que não é inferior a [raw] (ex.: 3 → 5, 9 → 10, 0,03 → 0,05). */
        internal fun roundStep(raw: Double): Double {
            val power = 10.0.pow(floor(log10(raw)))
            val factor = raw / power
            return power * when {
                factor <= 1 + TOLERANCE -> 1.0
                factor <= 2 + TOLERANCE -> 2.0
                factor <= 5 + TOLERANCE -> 5.0
                else -> 10.0
            }
        }

        /** Posição horizontal do dia [index] em [total] dias: 0 é a esquerda e 1 é a direita. */
        fun dayPosition(index: Int, total: Int): Float =
            if (total <= 1) 0.5f else index.toFloat() / (total - 1)
    }
}
