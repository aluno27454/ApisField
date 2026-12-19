package pt.uptomar.dam2026.apisfield.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.domain.model.SensorReading
import java.util.Locale
import kotlin.math.pow

/**
 * Gráfico de linha desenhado à mão, com o [Canvas] do Android: eixos, rótulos dos dias, linha e pontos.
 *
 * No XML escolhem-se a cor (`lineColor`), a unidade (`unit`) e as casas decimais (`decimals`).
 * Os dias sem dados não têm ponto, mas a linha passa por cima deles, de um dia com dados ao seguinte.
 *
 * Referência: https://developer.android.com/develop/ui/views/layout/custom-views/custom-drawing
 */
class LineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var readings: List<SensorReading> = emptyList()
    private var scale: ChartScale? = null

    private var unit = ""
    private var decimals = 0

    // Os objetos de desenho criam-se uma vez: o onDraw pode correr dezenas de vezes por segundo e
    // criá-los lá obrigaria o sistema a estar sempre a limpar memória.
    private val gridPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.border)
        strokeWidth = dp(1f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.medium)
        // Em sp, para respeitar o tamanho de letra escolhido no telemóvel.
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        context.withStyledAttributes(attrs, R.styleable.LineChartView) {
            val color = getColor(R.styleable.LineChartView_lineColor, ContextCompat.getColor(context, R.color.honey))
            linePaint.color = color
            dotPaint.color = color
            unit = getString(R.styleable.LineChartView_unit).orEmpty()
            decimals = getInt(R.styleable.LineChartView_decimals, 0)
        }
    }

    /** Mostra as leituras [newReadings], por ordem de dia. */
    fun show(newReadings: List<SensorReading>) {
        readings = newReadings
        // O passo mínimo das marcas acompanha as casas decimais (0,1 com uma casa), para não se repetirem.
        scale = ChartScale.of(newReadings.map { it.value }, minStep = 10.0.pow(-decimals))
        invalidate() // pede ao sistema que volte a chamar o onDraw
    }

    /**
     * Texto com todos os valores (ex.: "Seg 34,8 °C, Ter sem dados"), para o leitor de ecrã:
     * um desenho no Canvas não lhe diz nada.
     */
    fun summary(): String = readings.joinToString(", ") { reading ->
        val value = reading.value
        val text = if (value == null) context.getString(R.string.chart_no_data) else "${formatValue(value)} $unit"
        "${reading.label} $text"
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = scale ?: return

        // Retângulo da linha: o que sobra depois dos valores (à esquerda), da unidade (em cima)
        // e dos dias (em baixo).
        val textHeight = textPaint.fontSpacing
        val ticks = scale.ticks
        val valuesWidth = ticks.maxOf { textPaint.measureText(formatValue(it)) }
        val chartLeft = paddingLeft + valuesWidth + dp(8f)
        // Metade de um rótulo fica para cada lado do ponto, por isso o último dia precisa de espaço.
        val chartRight = width - paddingRight - dp(16f)
        val chartTop = paddingTop + textHeight * 2f
        val chartBottom = height - paddingBottom - textHeight * 1.5f

        // Conversão de valores em píxeis. No Canvas o y cresce para baixo: o valor mais alto
        // (fração 1) tem de ficar no topo, que é o y mais pequeno.
        fun y(value: Double) = chartBottom - scale.fraction(value) * (chartBottom - chartTop)

        // O primeiro e o último dia ficam um pouco para dentro das bordas.
        val firstDayX = chartLeft + dp(12f)
        fun x(day: Int) = firstDayX + ChartScale.dayPosition(day, readings.size) * (chartRight - firstDayX)

        drawAxes(canvas, ticks, chartLeft, chartRight, ::y)
        drawDays(canvas, ::x)
        drawSeries(canvas, ::x, ::y)
    }

    private fun drawAxes(canvas: Canvas, ticks: List<Double>, chartLeft: Float, chartRight: Float, y: (Double) -> Float) {
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(unit, paddingLeft.toFloat(), paddingTop - textPaint.ascent(), textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        // Desloca o texto para ficar centrado na linha; o drawText usa a linha de base, e não o meio.
        val centerOffset = -(textPaint.ascent() + textPaint.descent()) / 2
        ticks.forEach { tick ->
            canvas.drawLine(chartLeft, y(tick), chartRight, y(tick), gridPaint)
            canvas.drawText(formatValue(tick), chartLeft - dp(8f), y(tick) + centerOffset, textPaint)
        }
    }

    private fun drawDays(canvas: Canvas, x: (Int) -> Float) {
        textPaint.textAlign = Paint.Align.CENTER
        val baseline = height - paddingBottom - textPaint.descent()
        readings.forEachIndexed { day, reading -> canvas.drawText(reading.label, x(day), baseline, textPaint) }
    }

    private fun drawSeries(canvas: Canvas, x: (Int) -> Float, y: (Double) -> Float) {
        path.rewind()
        readings.forEachIndexed { day, reading ->
            val value = reading.value ?: return@forEachIndexed // sem dados: segue para o próximo dia
            if (path.isEmpty) path.moveTo(x(day), y(value)) else path.lineTo(x(day), y(value))
        }
        canvas.drawPath(path, linePaint)

        readings.forEachIndexed { day, reading ->
            reading.value?.let { canvas.drawCircle(x(day), y(it), dp(4f), dotPaint) }
        }
    }

    private fun formatValue(value: Double) = String.format(Locale.getDefault(), "%.${decimals}f", value)

    private fun dp(value: Float) = value * resources.displayMetrics.density
}
