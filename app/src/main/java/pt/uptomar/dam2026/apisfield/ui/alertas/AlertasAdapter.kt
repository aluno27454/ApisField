package pt.uptomar.dam2026.apisfield.ui.alertas

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.databinding.ItemAlertaBinding
import pt.uptomar.dam2026.apisfield.domain.TempoRelativo
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.domain.model.AlertType
import pt.uptomar.dam2026.apisfield.domain.model.Severity
import java.time.Instant

/**
 * Lista de alertas. Funciona como o ColmeiasAdapter do painel.
 *
 * @param aoTocar chamada com o alerta do cartão em que se tocou.
 */
class AlertasAdapter(private val aoTocar: (Alert) -> Unit) :
    ListAdapter<Alert, AlertasAdapter.AlertaViewHolder>(Diferenca) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        AlertaViewHolder(ItemAlertaBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: AlertaViewHolder, position: Int) {
        val alerta = getItem(position)
        holder.mostrar(alerta)
        holder.itemView.setOnClickListener { aoTocar(alerta) }
    }

    class AlertaViewHolder(private val binding: ItemAlertaBinding) : RecyclerView.ViewHolder(binding.root) {

        private val context = binding.root.context

        fun mostrar(alerta: Alert) {
            binding.tvColmeia.text = alerta.hiveName
            binding.tvMensagem.text = alerta.message
            binding.tvTempo.text = tempo(TempoRelativo.entre(alerta.timestamp, Instant.now()))

            binding.ivTipo.setImageResource(icone(alerta.type))
            binding.ivTipo.imageTintList = cores(cor(alerta.severity))
            binding.ivTipo.backgroundTintList = cores(corFundo(alerta.severity))

            // Por ler: fundo creme, título a negrito e o ponto. Lido: como os outros cartões da app.
            val porLer = !alerta.read
            binding.root.setCardBackgroundColor(ContextCompat.getColor(context, if (porLer) R.color.fundo_nao_lido else R.color.branco))
            binding.root.strokeColor = ContextCompat.getColor(context, if (porLer) R.color.mel_claro else R.color.borda)
            binding.tvColmeia.setTypeface(null, if (porLer) Typeface.BOLD else Typeface.NORMAL)
            binding.pontoPorLer.isVisible = porLer
            // O leitor de ecrã não vê o ponto nem o negrito: diz "Por ler" depois do texto do cartão.
            ViewCompat.setStateDescription(binding.root, if (porLer) context.getString(R.string.alerta_por_ler) else null)
        }

        private fun tempo(t: TempoRelativo): String {
            val res = context.resources
            return when (t) {
                TempoRelativo.Agora -> context.getString(R.string.tempo_agora)
                is TempoRelativo.Minutos -> res.getQuantityString(R.plurals.tempo_minutos, t.minutos, t.minutos)
                is TempoRelativo.Horas -> res.getQuantityString(R.plurals.tempo_horas, t.horas, t.horas)
                is TempoRelativo.Dias -> res.getQuantityString(R.plurals.tempo_dias, t.dias, t.dias)
            }
        }

        private fun cores(@ColorRes cor: Int) = ColorStateList.valueOf(ContextCompat.getColor(context, cor))
    }

    /** Diz ao ListAdapter se dois elementos são o mesmo alerta e se o conteúdo mudou. */
    private object Diferenca : DiffUtil.ItemCallback<Alert>() {
        override fun areItemsTheSame(antigo: Alert, novo: Alert) = antigo.id == novo.id
        override fun areContentsTheSame(antigo: Alert, novo: Alert) = antigo == novo
    }

    private companion object {
        /** O peso ainda não gera alertas (a API não tem limiar para ele): fica com o sino geral. */
        @DrawableRes
        fun icone(tipo: AlertType) = when (tipo) {
            AlertType.WASP -> R.drawable.ic_alerta_vespa
            AlertType.TEMPERATURE -> R.drawable.ic_alerta_temperatura
            AlertType.BATTERY -> R.drawable.ic_alerta_bateria
            AlertType.SIGNAL -> R.drawable.ic_alerta_sinal
            AlertType.CO2 -> R.drawable.ic_alerta_co2
            AlertType.WEIGHT -> R.drawable.ic_alertas
        }

        /** As mesmas cores dos estados das colmeias: perigo a vermelho, atenção a laranja. */
        @ColorRes
        fun cor(gravidade: Severity) = when (gravidade) {
            Severity.DANGER -> R.color.estado_perigo
            Severity.WARNING -> R.color.estado_atencao
        }

        @ColorRes
        fun corFundo(gravidade: Severity) = when (gravidade) {
            Severity.DANGER -> R.color.fundo_perigo
            Severity.WARNING -> R.color.fundo_atencao
        }
    }
}
