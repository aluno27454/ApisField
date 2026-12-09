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
 * @property marcas valores das linhas horizontais do eixo, de baixo para cima. São números
 * "redondos" (múltiplos de 1, 2 ou 5 × 10ⁿ), e a escala vai da primeira à última.
 */
data class ChartScale(val marcas: List<Double>) {

    /** Valor no fundo do gráfico. */
    val min: Double get() = marcas.first()

    /** Valor no topo do gráfico. */
    val max: Double get() = marcas.last()

    /** Posição de [valor] na altura do gráfico: 0 é o fundo e 1 é o topo. */
    fun fracao(valor: Double): Float = ((valor - min) / (max - min)).toFloat()

    companion object {
        /** Margem acima do máximo e abaixo do mínimo, em fração da amplitude. */
        private const val MARGEM = 0.1

        /** Número de intervalos pretendido entre as marcas; o arredondamento pode dar mais um ou dois. */
        private const val INTERVALOS = 4

        /** Folga para os erros de arredondamento dos `Double` (ex.: 35,0 / 0,1 = 349,99999...). */
        private const val FOLGA = 1e-9

        /**
         * Escala para [valores], ignorando os dias sem dados (null).
         *
         * A escala não começa em zero: entre 34 e 36 °C a variação é que interessa, e a partir
         * do zero a linha pareceria plana.
         *
         * @param passoMinimo a menor distância entre marcas. Deve corresponder às casas decimais
         * mostradas (0,1 para uma casa): com um passo menor, duas marcas arredondadas dariam o
         * mesmo texto (ex.: "35,1" duas vezes).
         * @return null se não houver nenhum valor para desenhar.
         */
        fun de(valores: List<Double?>, passoMinimo: Double = 1.0): ChartScale? {
            val comDados = valores.filterNotNull()
            if (comDados.isEmpty()) return null

            val min = comDados.min()
            val max = comDados.max()

            // Com os valores todos iguais não há amplitude: uma marca para cada lado e a linha fica a meio.
            if (max == min) return ChartScale(listOf(min - passoMinimo, min, min + passoMinimo))

            val margem = (max - min) * MARGEM
            val passo = maxOf(passoRedondo((max - min + 2 * margem) / INTERVALOS), passoMinimo)

            // As marcas são múltiplos inteiros do passo, para não acumularem erros de arredondamento.
            val primeira = floor((min - margem) / passo + FOLGA).toLong()
            val ultima = ceil((max + margem) / passo - FOLGA).toLong()
            return ChartScale((primeira..ultima).map { it * passo })
        }

        /** O menor valor 1, 2 ou 5 × 10ⁿ que não é inferior a [bruto] (ex.: 3 → 5, 9 → 10, 0,03 → 0,05). */
        internal fun passoRedondo(bruto: Double): Double {
            val potencia = 10.0.pow(floor(log10(bruto)))
            val fator = bruto / potencia
            return potencia * when {
                fator <= 1 + FOLGA -> 1.0
                fator <= 2 + FOLGA -> 2.0
                fator <= 5 + FOLGA -> 5.0
                else -> 10.0
            }
        }

        /** Posição horizontal do dia [indice] em [total] dias: 0 é a esquerda e 1 é a direita. */
        fun posicaoDia(indice: Int, total: Int): Float =
            if (total <= 1) 0.5f else indice.toFloat() / (total - 1)
    }
}
